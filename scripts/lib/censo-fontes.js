const fs = require("node:fs/promises");
const path = require("node:path");
const readXlsx = require("read-excel-file/node").default;
const { parse } = require("csv-parse/sync");

const MAX_BYTES = 10 * 1024 * 1024;
const MAX_PUBLIC_SHEET_BYTES = 2 * 1024 * 1024;

class AuthorizationPending extends Error {
  constructor(message) {
    super(message);
    this.code = "AGUARDANDO_AUTORIZACAO";
  }
}

async function downloadExcel(link, request, headers) {
  let url = new URL(link);
  const signal = AbortSignal.timeout(30_000);
  for (let redirects = 0; redirects <= 5; redirects++) {
    if (url.protocol !== "https:" || url.username || url.password) {
      throw new Error("Use um link HTTPS de download sem credenciais no endereço.");
    }
    const response = await request(url, { redirect: "manual", signal, headers });
    if ([301, 302, 303, 307, 308].includes(response.status) && response.headers.has("location")) {
      await response.body?.cancel();
      url = new URL(response.headers.get("location"), url);
      headers = undefined;
      continue;
    }
    if ([401, 403, 404].includes(response.status) && headers?.authorization) {
      await response.body?.cancel();
      throw new AuthorizationPending("Confira a permissão de leitura do arquivo e os IDs no Microsoft 365.");
    }
    if ([401, 403].includes(response.status)) {
      await response.body?.cancel();
      throw new AuthorizationPending("Confira se o link ainda permite o acesso ao arquivo.");
    }
    if (!response.ok || !response.body || Number(response.headers.get("content-length")) > MAX_BYTES) {
      await response.body?.cancel();
      throw new Error(`O download retornou HTTP ${response.status} ou excedeu 10 MB.`);
    }
    const chunks = [];
    let size = 0;
    for await (const chunk of response.body) {
      size += chunk.length;
      if (size > MAX_BYTES) throw new Error("O arquivo excede 10 MB.");
      chunks.push(chunk);
    }
    return Buffer.concat(chunks, size);
  }
  throw new Error("O link tem redirecionamentos demais.");
}

async function readLocal(file, configPath) {
  const filePath = path.resolve(path.dirname(configPath), file);
  if ((await fs.stat(filePath)).size > MAX_BYTES) throw new Error("O arquivo excede 10 MB.");
  return fs.readFile(filePath);
}

async function excelRows(bytes, source) {
  try {
    return await readXlsx(bytes, { sheet: source.aba || 1 });
  } catch {
    throw new Error("Confira se o arquivo é .xlsx e se o nome da aba está correto.");
  }
}

async function requestGoogleSheet(endpoint, { googleToken, request }) {
  const token = await googleToken();
  const response = await request(endpoint, {
    headers: { authorization: `Bearer ${token}` },
    signal: AbortSignal.timeout(30_000)
  });
  if (!response.ok) {
    const body = await response.json().catch(() => null);
    const apiDisabled = body?.error?.details?.some((detail) => detail.reason === "SERVICE_DISABLED")
      || body?.error?.errors?.some((detail) => detail.reason === "accessNotConfigured");
    const unsupportedDocument = /not supported for this document/i.test(body?.error?.message || "");
    throw Object.assign(new Error(`Google Sheets retornou HTTP ${response.status}.`), {
      providerStatus: response.status, apiDisabled, unsupportedDocument
    });
  }
  return response.json();
}

function googleSheetTabs(spreadsheetId, context) {
  const endpoint = new URL(`https://sheets.googleapis.com/v4/spreadsheets/${encodeURIComponent(spreadsheetId)}`);
  endpoint.searchParams.set("fields", "sheets(properties(sheetId,title,index,sheetType,hidden,gridProperties(rowCount,columnCount)))");
  return requestGoogleSheet(endpoint.toString(), context);
}

async function publicSheetBytes(response, tooLarge) {
  const oversized = () => Object.assign(new Error(tooLarge), { status: 413 });
  if (Number(response.headers.get("content-length")) > MAX_PUBLIC_SHEET_BYTES) {
    await response.body.cancel();
    throw oversized();
  }
  const chunks = [];
  let size = 0;
  for await (const chunk of response.body) {
    size += chunk.length;
    if (size > MAX_PUBLIC_SHEET_BYTES) throw oversized();
    chunks.push(chunk);
  }
  return Buffer.concat(chunks, size);
}

function googleLoginRedirect(response, url) {
  const next = URL.parse(response.headers.get("location") || "", url);
  return next?.origin === "https://accounts.google.com" ||
    (next?.origin === "https://docs.google.com" && next.pathname.startsWith("/accounts/"));
}

const redirectsGoogle = new Set([301, 302, 303, 307, 308]);
const googleAccessErrors = new Set([401, 403, 404]);

async function publicGoogleSheetTabs(spreadsheetId, request) {
  const url = new URL("https://docs.google.com/spreadsheets/d/" + encodeURIComponent(spreadsheetId) + "/htmlview");
  const response = await request(url, { redirect: "manual", signal: AbortSignal.timeout(12_000) });
  if (!response.ok || !response.body || !/^text\/html\b/i.test(response.headers.get("content-type") || "")) {
    await response.body?.cancel();
    if (googleAccessErrors.has(response.status) ||
        (redirectsGoogle.has(response.status) && googleLoginRedirect(response, url))) return null;
    throw Object.assign(new Error("O Google não mostrou a lista de abas. Use Somente a aba do link para testar a aba aberta."), { status: 422 });
  }
  const html = (await publicSheetBytes(response, "A lista de abas é grande demais. Use Somente a aba do link.")).toString("utf8");
  // Read only the HTML viewer's tab navigation metadata. The viewer is never executed.
  const entries = html.matchAll(/items\.push\(\{\s*name:\s*("(?:[^"\\\r\n]|\\.)*"),\s*pageUrl:\s*"(?:[^"\\\r\n]|\\.)*",\s*gid:\s*"([0-9]+)"/g);
  const tabs = new Map();
  for (const [, label, id] of entries) {
    // Google emits JavaScript string literals. Accept JSON escapes and normalize its hexadecimal escapes.
    const jsonLabel = label.replace(/\\(?:x([\da-f]{2})|([\s\S]))/gi, (escape, hex, other) =>
      hex ? "\\u00" + hex : other === "'" ? "'" : escape);
    let name;
    try { name = JSON.parse(jsonLabel); } catch { continue; }
    const gid = Number(id);
    if (Number.isSafeInteger(gid) && name.trim()) tabs.set(gid, { gid, name });
  }
  if (tabs.size) return [...tabs.values()];
  // A generic HTML response can be a Google sign-in wall, so try the authenticated connector.
  return null;
}

async function publicGoogleSheetRows({ spreadsheetId, gid }, request) {
  let url = new URL(`https://docs.google.com/spreadsheets/d/${encodeURIComponent(spreadsheetId)}/export?format=csv`);
  if (gid != null) url.searchParams.set("gid", gid);
  const signal = AbortSignal.timeout(12_000);
  const error = (message, status = 422) => Object.assign(new Error(message), { status });
  for (let redirects = 0; redirects <= 3; redirects++) {
    const response = await request(url, { redirect: "manual", signal });
    if (redirectsGoogle.has(response.status)) {
      await response.body?.cancel();
      const next = URL.parse(response.headers.get("location") || "", url);
      if (googleLoginRedirect(response, url)) return null;
      // Google supplies a signed download URL. Never follow a user-supplied host or send credentials.
      if (!next || next.protocol !== "https:" || next.username || next.password || next.port ||
          !/^doc-[a-z0-9-]+-sheets\.googleusercontent\.com$/.test(next.hostname)) {
        throw error("O Google não retornou um endereço de download válido para a aba.");
      }
      url = next;
      continue;
    }
    const contentType = response.headers.get("content-type") || "";
    if (!response.ok || !response.body || !/^text\/csv\b/i.test(contentType)) {
      await response.body?.cancel();
      if (googleAccessErrors.has(response.status)) return null;
      if (response.status === 400 && gid != null) throw error("A aba do link não foi encontrada. Abra a aba correta e copie o link novamente.");
      throw error("O Google não retornou o CSV da aba. Confira se o link é de uma planilha do Google e permite download.");
    }
    const tooLarge = "A aba pública excede o limite de 2 MB, 5.000 linhas ou 80 colunas. Separe os dados em uma aba menor.";
    const bytes = await publicSheetBytes(response, tooLarge);
    let rows;
    try {
      const csv = new TextDecoder("utf-8", { fatal: true }).decode(bytes);
      rows = parse(csv, { relax_column_count: true, to: 5001 });
    } catch {
      throw error("O Google retornou um CSV inválido para esta aba.");
    }
    if (rows.length > 5000 || rows.some((row) => row.length > 80)) throw error(tooLarge, 413);
    return rows;
  }
  throw error("O download da aba teve redirecionamentos demais. Tente novamente.");
}

const providers = {
  async google_sheets(source, context) {
    const endpoint = `https://sheets.googleapis.com/v4/spreadsheets/${encodeURIComponent(source.spreadsheetId)}/values/${encodeURIComponent(source.range)}?majorDimension=ROWS`;
    return (await requestGoogleSheet(endpoint, context)).values || [];
  },
  async excel_url(source, { request, env }) {
    const link = env[source.urlEnv];
    if (!link) throw new Error(`Defina a variável ${source.urlEnv} com o link de download.`);
    let bytes;
    try {
      bytes = await downloadExcel(link, request);
    } catch (error) {
      if (error instanceof TypeError || error.name === "TimeoutError") {
        throw new Error("Não foi possível baixar o Excel. Confira o link e o acesso à rede.");
      }
      throw error;
    }
    return excelRows(bytes, source);
  },
  async excel_microsoft365(source, { request, env }) {
    const secret = env[source.clientSecretEnv];
    if (!secret) throw new AuthorizationPending(`Defina ${source.clientSecretEnv} após autorizar o aplicativo.`);
    const tokenUrl = `https://login.microsoftonline.com/${encodeURIComponent(source.tenantId)}/oauth2/v2.0/token`;
    const auth = await request(tokenUrl, {
      method: "POST",
      redirect: "error",
      signal: AbortSignal.timeout(30_000),
      body: new URLSearchParams({
        client_id: source.clientId,
        client_secret: secret,
        grant_type: "client_credentials",
        scope: "https://graph.microsoft.com/.default"
      })
    });
    if ([400, 401, 403].includes(auth.status)) {
      await auth.body?.cancel();
      throw new AuthorizationPending("Confira as credenciais e o consentimento no Microsoft Entra ID.");
    }
    if (!auth.ok) throw new Error(`Microsoft Entra retornou HTTP ${auth.status}.`);
    const { access_token: token } = await auth.json();
    if (!token) throw new Error("O Microsoft Entra não retornou um token de acesso.");
    const endpoint = `https://graph.microsoft.com/v1.0/drives/${encodeURIComponent(source.driveId)}/items/${encodeURIComponent(source.itemId)}/content`;
    return excelRows(await downloadExcel(endpoint, request, { authorization: `Bearer ${token}` }), source);
  },
  async excel_arquivo(source, { configPath }) {
    return excelRows(await readLocal(source.arquivo, configPath), source);
  },
  async csv_arquivo(source, { configPath }) {
    const bytes = await readLocal(source.arquivo, configPath);
    try {
      return parse(bytes, { bom: true, delimiter: source.delimitador || ",", relax_column_count: true });
    } catch {
      throw new Error("Confira o formato do CSV e o delimitador configurado.");
    }
  }
};

const requiredFields = {
  google_sheets: ["spreadsheetId", "range"],
  excel_url: ["urlEnv"],
  excel_microsoft365: ["tenantId", "clientId", "clientSecretEnv", "driveId", "itemId"],
  excel_arquivo: ["arquivo"],
  csv_arquivo: ["arquivo"]
};

function validateSources(sources) {
  if (!Array.isArray(sources) || !sources.length) throw new Error("Configure pelo menos uma fonte de censo.");
  const seen = new Set();
  for (const source of sources) {
    const type = source.tipo ?? "google_sheets";
    if (!Object.hasOwn(providers, type)) throw new Error(`Tipo de fonte desconhecido: ${type}.`);
    for (const field of ["id", "unidadeId", "setorId", ...requiredFields[type]]) {
      if (typeof source[field] !== "string" || !source[field].trim()) {
        throw new Error(`Preencha ${field} na fonte ${source.id || "sem ID"}.`);
      }
    }
    if (seen.has(source.id)) throw new Error(`ID de fonte repetido: ${source.id}.`);
    seen.add(source.id);
    if (source.headerRow != null && (!Number.isInteger(Number(source.headerRow)) || Number(source.headerRow) < 1)) {
      throw new Error(`A linha do cabeçalho da fonte ${source.id} deve ser um inteiro positivo.`);
    }
  }
}

async function readSourceRows(source, context) {
  try {
    return await providers[source.tipo ?? "google_sheets"](source, context);
  } catch (error) {
    const message = error instanceof AuthorizationPending ? error.message : error.code || error.message;
    const wrapped = new Error(`Fonte ${source.id}: ${message}`);
    wrapped.code = error.code;
    wrapped.providerStatus = error.providerStatus;
    wrapped.apiDisabled = error.apiDisabled;
    wrapped.unsupportedDocument = error.unsupportedDocument;
    throw wrapped;
  }
}

module.exports = { readSourceRows, validateSources, googleSheetTabs, publicGoogleSheetRows, publicGoogleSheetTabs };
