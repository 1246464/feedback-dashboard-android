const { allowsPackage } = require("../../functions/package-access");
const { createHash, randomUUID } = require("node:crypto");
const { readFileSync } = require("node:fs");
const { initializeApp, cert } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getDatabaseWithUrl } = require("firebase-admin/database");
const access = require("../../site-menugestor/access-policy");
const { normalize, DEFAULT_ALIASES, MEALS, reconcileCensus, withCensusCompleteness, censusFields, censusValue } = require("./censo-planilha");
const { classifyAdditions, addToCensus, personIdentity, leavingCensus, markWithdrawals, observeComplements, applyCensusCompletion } = require("./censo-monitor");
const { operationalClock, upcomingMeal } = require("../../functions/census-clock");
const { readSourceRows, googleSheetTabs, publicGoogleSheetRows, publicGoogleSheetTabs } = require("./censo-fontes");
const { isFileSource, uploadedRows, MAX_REQUEST } = require("./censo-upload");
const { firebasePreviewStore } = require("./censo-preview-store");
const { saveCensus, recordsForSource, accessToken, SHEETS_READ_SCOPE, reconcileForPublication } = require("../sincronizar-censo");

const demoRows = [
  ["Leito", "Pessoa", "ID", "Dieta", "Almoço", "Jantar", "Coluna ignorada"],
  ["201-1", "Paciente fictício A", "P1", "Geral", "X", "X", "Excluída da publicação"],
  ["201-2", "Paciente fictício B", "P2", "Pastosa", "X", "", "Excluída da publicação"],
  ["202-1", "Paciente fictício C", "P3", "Jejum", "X", "X", "Excluída da publicação"]
];
const demoUnits = { matriz: { nome: "Matriz" }, centro: { nome: "Unidade Centro" } };
const previewTTL = 10 * 60 * 1000;
const monitorIntervals = [2, 4, 6, 10];
const monitorTick = 120_000;
const emailAddress = /^[^\s@<>(),;:\\]+@[^\s@<>(),;:\\]+\.[^\s@<>(),;:\\]+$/;

function fail(message, status = 400) {
  throw Object.assign(new Error(message), { status });
}

function text(value, length, field) {
  if (typeof value !== "string" || !value.trim() || value.trim().length > length) fail(`Confira ${field}.`);
  return value.trim();
}

function headersFor(rows, headerRow) {
  const headers = (rows[headerRow - 1] || []).map((value) => String(value ?? "").trim());
  if (headers.some((header) => header.length > 160)) fail("Confira se a linha escolhida contém os títulos das colunas.");
  if (!headers.some(Boolean)) fail("O cabeçalho está vazio. Confira o intervalo e a linha informada.");
  return headers;
}

function sourceFields(body, demo) {
  const sheets = body.tipo === "google_sheets";
  const headerAutomatico = sheets && (body.headerRow === "" || body.headerRow == null);
  const nomeAuto = sheets && !String(body.nome || "").trim();
  const nome = nomeAuto ? "Google Sheets" : text(body.nome, 80, "o nome da fonte");
  const headerRow = Number(body.headerRow);
  if (!headerAutomatico && (!Number.isInteger(headerRow) || headerRow < 1 || headerRow > 5000)) {
    fail("Indique a linha do cabeçalho dentro do intervalo.");
  }
  if (demo && body.tipo === "demo") return { nome, headerRow, tipo: "demo" };
  if (body.tipo === "csv_arquivo") {
    const delimitador = body.delimitador || ";";
    if (![",", ";", "\t"].includes(delimitador)) fail("Selecione um separador válido para o CSV.");
    return { nome, headerRow, tipo: body.tipo, delimitador };
  }
  if (body.tipo === "excel_arquivo") {
    const aba = body.aba ? text(body.aba, 31, "o nome da aba") : "";
    return { nome, headerRow, tipo: body.tipo, aba };
  }
  if (demo || body.tipo !== "google_sheets") fail("Selecione uma fonte disponível.");
  let url;
  try {
    url = new URL(body.link);
  } catch {
    fail("Cole o link do Google Sheets.");
  }
  const sheet = /^\/spreadsheets\/d\/([A-Za-z0-9_-]+)(?:\/|$)/.exec(url.pathname);
  if (url.origin !== "https://docs.google.com" || !sheet) fail("Cole o link do Google Sheets.");
  const gid = url.searchParams.get("gid") ?? new URLSearchParams(url.hash.slice(1)).get("gid");
  if (gid !== null && (!/^\d+$/.test(gid) || !Number.isSafeInteger(Number(gid)))) fail("Confira o link da aba no Google Sheets.");
  const source = { nome, nomeAuto, headerAutomatico, tipo: "google_sheets", spreadsheetId: sheet[1] };
  if (!headerAutomatico) source.headerRow = headerRow;
  if (gid !== null) source.gid = Number(gid);
  if (body.range == null || (typeof body.range === "string" && !body.range.trim())) return source;
  const range = text(body.range, 140, "o intervalo da aba");
  const bounds = /^.+!([A-Z]{1,2})([1-9][0-9]*):([A-Z]{1,2})([1-9][0-9]*)$/i.exec(range);
  const column = (label) => [...label.toUpperCase()].reduce((number, letter) => number * 26 + letter.charCodeAt(0) - 64, 0);
  if (!bounds || Number(bounds[4]) < Number(bounds[2]) || Number(bounds[4]) - Number(bounds[2]) >= 5000
      || column(bounds[3]) < column(bounds[1]) || column(bounds[3]) - column(bounds[1]) >= 80) {
    fail("Informe uma aba e um intervalo com início e fim, por exemplo 'PS CENTRAL'!A2:L40.");
  }
  return { ...source, range };
}

function dailyStartMinute(value) {
  if (typeof value !== "string" || !/^(?:[01][0-9]|2[0-3]):[0-5][0-9]$/.test(value)) return null;
  const [hours, minutes] = value.split(":").map(Number);
  return hours * 60 + minutes;
}

const bedHeading = /^(?:leitos?|quartos?|salas?|box(?:es)?)\b/;
const personHeading = /^(?:pacientes?|pessoas?|acompanhantes?|nome)\b/;
const heading = (value) => normalize(value).replace(/^[^a-z0-9]+/, "");

function mappedRows(rows, source, body, scope, company, now, allowEmpty = false) {
  const headers = headersFor(rows, source.headerRow);
  if (JSON.stringify(headers) !== JSON.stringify(source.headers)) fail("O cabeçalho mudou. Teste a fonte novamente em Integrações.", 409);
  const { unidadeId, setorNome, pessoaTipo, data } = scope;
  const used = new Set();
  const columnIndexes = Object.fromEntries(Object.keys(DEFAULT_ALIASES).map((field) => {
    const column = body.columns?.[field];
    if (column === "" || column == null) return [field, -1];
    if (!Number.isInteger(column) || column < 0 || column >= headers.length || used.has(column)) fail("Escolha uma coluna diferente para cada campo.");
    used.add(column);
    return [field, column];
  }));
  const dietMode = body.dietMode || "coluna";
  if (!["coluna", "padrao", "manual", "copeira"].includes(dietMode)) fail("Escolha como informar a dieta.");
  const defaultDiet = dietMode === "padrao" ? text(body.defaultDiet, 80, "a dieta padrão") : "";
  if (dietMode !== "coluna") columnIndexes.dieta = -1;
  const monitor = body.monitor || "desligado";
  if (!["desligado", "revisao", "automatico"].includes(monitor) ||
      (monitor !== "desligado" && source.tipo !== "google_sheets") ||
      (monitor === "automatico" && dietMode === "manual")) fail("Escolha um monitoramento compatível com a fonte e a dieta.");
  const dailyStart = body.dailyStart || "";
  if (dailyStart && (monitor === "desligado" || dailyStartMinute(dailyStart) == null)) {
    fail("Escolha um horário válido e mantenha o monitoramento ligado para iniciar o censo diariamente.");
  }
  const monitorMinutes = Number(body.monitorMinutes || 2);
  if (!monitorIntervals.includes(monitorMinutes)) fail("Escolha um intervalo válido para o monitoramento.");
  const endMarker = body.endMarker ? text(body.endMarker, 80, "o marcador de fim") : "";
  const ignoredLabels = body.ignoredLabels ? text(body.ignoredLabels, 300, "os rótulos a ignorar") : "";
  const ignored = new Set(["interditado", "interditada", ...ignoredLabels.split(",").map(heading).filter(Boolean)]);
  const rowLimit = body.rowLimit ? Number(body.rowLimit) : 5000;
  if (!Number.isInteger(rowLimit) || rowLimit <= source.headerRow || rowLimit > 5000) fail("Confira a última linha que deve ser lida.");
  const mealNames = MEALS.map(([label]) => label);
  const defaultMeals = Array.isArray(body.defaultMeals)
    ? mealNames.filter((name) => body.defaultMeals.includes(name)) : [];
  if (columnIndexes.nome < 0 || columnIndexes.leito < 0 || (dietMode === "coluna" && columnIndexes.dieta < 0)) fail("Mapeie nome, leito e a origem da dieta.");
  const hasMealColumns = MEALS.some(([, key]) => columnIndexes[key] >= 0);
  if (hasMealColumns === Boolean(defaultMeals.length)) fail("Escolha colunas de marcação ou refeições fixas para todas as pessoas.");
  const filtered = rows.slice(0, source.headerRow);
  for (const row of rows.slice(source.headerRow, rowLimit)) {
    if (endMarker && row.some((cell) => normalize(cell) === normalize(endMarker))) break;
    const name = heading(row[columnIndexes.nome]);
    const bed = heading(row[columnIndexes.leito]);
    const headerRepeated = name && name === heading(headers[columnIndexes.nome]);
    if (headerRepeated || (personHeading.test(name) && bedHeading.test(bed)) ||
        ignored.has(name) || ignored.has(bed) || bed === "altas") continue;
    filtered.push(row);
  }
  const people = new Set();
  const records = recordsForSource(filtered, {
    ...source, nome: source.id, empresaId: company, unidadeId, unidadeNome: scope.unidadeNome,
    setorId: scope.setorId, setorNome, pessoaTipo, columnIndexes, defaultMeals, acceptIncomplete: true,
    defaultDiet: dietMode === "manual" ? "A confirmar" : defaultDiet,
    tipo: source.tipo === "demo" ? "google_sheets" : source.tipo, usarIdentidadeDaPessoa: true
  }, { date: data, syncTime: now, onPerson: (person) => people.add(person) });
  if (!allowEmpty && !records.length) fail("Nenhuma refeição encontrada. Confira as marcações e o intervalo.");
  if (records.length > 1000) fail("Divida a fonte em intervalos menores, com até 1000 registros por prévia.");
  return { records, people: [...people], mapping: { ...scope, columns: body.columns, defaultMeals, dietMode, defaultDiet, endMarker, ignoredLabels, rowLimit, monitor, monitorMinutes, dailyStart } };
}

function personKey(record) {
  return createHash("sha256").update(personIdentity(record)).digest("hex").slice(0, 24);
}

function applyDiets(records, submitted, required) {
  const overrides = submitted || {};
  const keys = new Set(records.map(personKey));
  if (typeof overrides !== "object" || Array.isArray(overrides) || Object.keys(overrides).some((key) => !keys.has(key))) {
    fail("As dietas enviadas não correspondem à prévia. Gere-a novamente.");
  }
  return records.map((record) => {
    const value = overrides[personKey(record)];
    if (!required && value == null) return record;
    const dieta = text(value, 80, "a dieta de cada pessoa");
    return withCensusCompleteness({ ...record, dieta });
  });
}

function sheetsAccounts(env, firebaseCredentials, load = (file) => JSON.parse(readFileSync(file, "utf8")), hostedAccounts) {
  const configured = hostedAccounts ?? JSON.parse(env.CENSO_CONTAS_PLANILHAS || "{}");
  const legacy = firebaseCredentials ? JSON.parse(env.CENSO_PLANILHAS_AUTORIZADAS || "{}") : {};
  if (!configured || typeof configured !== "object" || Array.isArray(configured)) {
    throw new Error("CENSO_CONTAS_PLANILHAS deve associar empresas a arquivos de credenciais.");
  }

  const accounts = new Map();
  const emails = new Set(firebaseCredentials ? [firebaseCredentials.client_email.toLowerCase()] : []);
  for (const [company, value] of Object.entries(configured)) {
    if (!/^[a-zA-Z0-9_-]+$/.test(company) || (!hostedAccounts && (typeof value !== "string" || !value.trim()))) {
      throw new Error("Confira a associação entre empresas e credenciais de planilhas.");
    }
    const account = hostedAccounts ? value : load(value);
    if (account?.type !== "service_account" || !account.private_key || typeof account.client_email !== "string" || !account.client_email.trim()) {
      throw new Error(`A credencial de planilhas da empresa ${company} precisa ser uma conta de serviço.`);
    }
    const email = account.client_email.toLowerCase();
    if (emails.has(email)) throw new Error("Use uma conta de leitura diferente para cada empresa e para o Firebase.");
    emails.add(email);
    accounts.set(company, account);
  }

  function legacyList(company) {
    return Object.hasOwn(legacy, company) && Array.isArray(legacy[company]) ? legacy[company] : [];
  }
  return {
    identity(company) {
      const email = accounts.get(company)?.client_email;
      if (email) return { status: "configurada", email };
      if (legacyList(company).length) return { status: "legado", email: firebaseCredentials.client_email };
      return { status: "pendente" };
    },
    credentials(company, spreadsheetId) {
      const account = accounts.get(company);
      if (account) return account;
      if (legacyList(company).includes(spreadsheetId)) return firebaseCredentials;
      if (legacyList(company).length) fail("Aguardando autorização. A lista antiga ainda não inclui esta planilha.", 403);
      fail("Aguardando autorização. A conta de integração da empresa ainda precisa ser ativada.", 403);
    }
  };
}

function demoStore() {
  const sources = new Map();
  const days = new Map();
  return {
    identify: async () => ({ company: "demo_empresa", uid: "demo", demo: true, units: demoUnits }),
    list: async () => [...sources.values()],
    sheetsIdentity: () => ({ status: "demo" }),
    published: async (_, date) => Object.values(days.get(date) || {}),
    get: async (_, id) => sources.get(id),
    set: async (_, source) => { sources.set(source.id, source); },
    readRows: async () => demoRows,
    publish: async (_, { mapping, source, records, now }) => {
      days.set(mapping.data, reconcileCensus(days.get(mapping.data), records, now, new Set([source.id])));
      return Object.values(days.get(mapping.data));
    }
  };
}

function detectCensusHeader(rows) {
  const index = rows.slice(0, 30).findIndex((row) => {
    const fields = row.map(heading);
    return fields.some((field) => bedHeading.test(field)) &&
      fields.some((field) => personHeading.test(field));
  });
  if (index < 0) fail("Não encontrei uma linha com os cabeçalhos de nome e leito. Em Opções avançadas, informe a linha do cabeçalho.", 422);
  return index + 1;
}

function columnLabel(count) {
  let label = "";
  while (count > 0) {
    count--;
    label = String.fromCharCode(65 + (count % 26)) + label;
    count = Math.floor(count / 26);
  }
  return label;
}

function googleReadError(error) {
  if (error.status) throw error;
  if (error.apiDisabled) fail("A API do Google Sheets precisa ser ativada no projeto da conta de leitura.", 422);
  if (error.unsupportedDocument) fail("O Google não permite ler este arquivo como planilha nativa. Use Arquivo Excel (.xlsx) para enviar uma cópia autorizada.", 422);
  if ([401, 403, 404].includes(error.providerStatus)) fail("Aguardando autorização. Compartilhe a planilha ou a pasta como Leitor com a conta de integração exibida no painel.", 403);
  fail("A leitura falhou. Confira o link, as opções da aba e a configuração da conta de serviço.", 422);
}

async function sheetGrids(spreadsheetId, context) {
  const result = await googleSheetTabs(spreadsheetId, context);
  return (result.sheets || []).map((tab) => tab.properties)
    .filter((tab) => tab?.gridProperties).sort((a, b) => a.index - b.index);
}

async function readGoogleSheet(source, reader, { request = fetch, token = accessToken } = {}) {
  let bearer;
  const context = { googleToken: () => bearer ??= token(reader, SHEETS_READ_SCOPE), request };
  try {
    if (source.range) return { rows: await readSourceRows(source, context) };
    const tabs = await sheetGrids(source.spreadsheetId, context);
    const tab = source.gid == null ? tabs.find((item) => !item.hidden) : tabs.find((item) => item.sheetId === source.gid);
    if (!tab) fail("A aba do link não foi encontrada. Abra a aba correta e copie o link novamente.", 422);
    const rawRows = tab.gridProperties.rowCount;
    const rawCols = tab.gridProperties.columnCount;
    const title = tab.title.replace(/'/g, "''");
    const range = `'${title}'!A1:${columnLabel(Math.min(rawCols, 80))}${Math.min(rawRows, 5000)}`;
    const rows = await readSourceRows({ ...source, range }, context);
    if (rawRows > 5000 && rows.length >= 5000) {
      fail("A leitura automática chegou ao limite de 5.000 linhas. Use Opções avançadas para informar o intervalo.", 422);
    }
    return { rows, sheetName: tab.title, sheetId: tab.sheetId };
  } catch (error) {
    googleReadError(error);
  }
}

async function listLinkedTabs(source, credentials, request) {
  try {
    const visible = await publicGoogleSheetTabs(source.spreadsheetId, request);
    if (visible) return visible;
    const reader = credentials();
    const grids = await sheetGrids(source.spreadsheetId, {
      request, googleToken: () => accessToken(reader, SHEETS_READ_SCOPE)
    });
    return grids.filter((tab) => !tab.hidden).map((tab) => ({ name: tab.title, gid: tab.sheetId }));
  } catch (error) {
    if (error.status === 403) {
      fail("Libere o acesso à planilha para listar as abas. Você também pode usar Somente a aba do link para cadastrar a fonte enquanto aguarda.", 403);
    }
    googleReadError(error);
  }
}

function matchingSheetSource(sources, { spreadsheetId, gid }) {
  return sources.find((item) => item.tipo === "google_sheets" && !item.range &&
    item.spreadsheetId === spreadsheetId && item.gid === gid);
}

function linkedTabId(company, source) {
  const hex = createHash("sha256").update(JSON.stringify([company, source.spreadsheetId, source.gid])).digest("hex");
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20, 32)].join("-");
}

async function readLinkedSheet(source, credentials, request) {
  if (!source.range) {
    let rows;
    try {
      rows = await publicGoogleSheetRows(source, request);
    } catch (error) {
      if (error.status) throw error;
      fail("Não foi possível consultar o Google Sheets. Tente novamente em instantes.", 502);
    }
    if (rows) return { rows, publicLink: true };
  }
  return readGoogleSheet(source, credentials(), { request });
}

function hostedSheetsAccounts(env, warn) {
  const secret = env.CENSO_CONTAS_PLANILHAS_JSON?.trim();
  try {
    const accounts = secret ? JSON.parse(secret) : {};
    if (!accounts) throw new Error("Configuração do Google Sheets inválida.");
    if (Object.hasOwn(accounts, "$email")) delete accounts.$email;
    return sheetsAccounts({}, null, undefined, accounts);
  } catch {
    warn("Configuração da conta para links privados do Google Sheets inválida.");
    return {
      identity: () => ({ status: "pendente" }),
      credentials: () => fail("A configuração da conta de leitura do Google Sheets precisa ser revisada.", 422)
    };
  }
}

function accessEmailConfig(env) {
  try {
    const config = env.CENSO_CONTAS_PLANILHAS_JSON
      ? JSON.parse(env.CENSO_CONTAS_PLANILHAS_JSON)?.$email
      : { from: env.CENSO_EMAIL_REMETENTE, apiKey: env.CENSO_EMAIL_API_KEY };
    if (typeof config?.from === "string" && emailAddress.test(config.from) &&
        typeof config.apiKey === "string" && config.apiKey.trim()) return config;
  } catch {
    // Email delivery is optional for installations using public links or file uploads.
  }
  return null;
}

async function sendAccessEmail(config, { owner, reader, spreadsheetId, company, now }, request = fetch) {
  const key = createHash("sha256").update(JSON.stringify([
    company, spreadsheetId, reader, owner, Math.floor(now / 600_000)
  ])).digest("hex");
  const response = await request("https://api.resend.com/emails", {
    method: "POST",
    redirect: "error",
    signal: AbortSignal.timeout(10_000),
    headers: {
      authorization: `Bearer ${config.apiKey}`, "content-type": "application/json",
      "idempotency-key": `censo-acesso-${key}`
    },
    body: JSON.stringify({
      from: config.from, to: [owner],
      subject: "MenuGestor: pedido de acesso à planilha do censo",
      text: `O gestor da sua empresa pediu acesso de Leitor para o MenuGestor. Se reconhecer a solicitação, abra https://docs.google.com/spreadsheets/d/${spreadsheetId}/edit e compartilhe a planilha como Leitor com ${reader}. Se não reconhecer o pedido, ignore este e-mail.`
    })
  });
  await response.body?.cancel();
  if (!response.ok) fail("O serviço de e-mail não confirmou o envio. Confira a configuração e tente novamente.", 502);
}

function censusDatabaseUrl(env, runtimeApp) {
  const options = runtimeApp?.options || {};
  const knownDefault = options.projectId === "insights-cardapio"
    ? "https://insights-cardapio-default-rtdb.firebaseio.com" : undefined;
  const databaseUrl = URL.parse(env.CENSO_DATABASE_URL || options.databaseURL || knownDefault);
  if (!databaseUrl || databaseUrl.protocol !== "https:" ||
      !/\.(firebaseio\.com|firebasedatabase\.app)$/.test(databaseUrl.hostname) ||
      databaseUrl.username || databaseUrl.password || databaseUrl.pathname !== "/" || databaseUrl.search || databaseUrl.hash) {
    throw Object.assign(new Error("Configure CENSO_DATABASE_URL com a URL HTTPS do Realtime Database."),
      { code: "CENSO_DATABASE_URL_INVALIDA" });
  }
  return databaseUrl;
}

function firebaseStore(env, { runtimeApp, warn = console.warn, sheetsRequest = fetch } = {}) {
  const databaseUrl = censusDatabaseUrl(env, runtimeApp);
  const credentials = runtimeApp ? null : JSON.parse(readFileSync(env.GOOGLE_APPLICATION_CREDENTIALS, "utf8"));
  const app = runtimeApp || initializeApp({ credential: cert(credentials), databaseURL: databaseUrl.origin }, "censo-painel");
  const db = getDatabaseWithUrl(databaseUrl.origin, app);
  const sheets = runtimeApp ? hostedSheetsAccounts(env, warn) : sheetsAccounts(env, credentials);
  const emailConfig = accessEmailConfig(env);
  const settings = (company) => db.ref(`integracoesCensoPainel/${company}`);
  const get = async (ref) => (await ref.get()).val();
  return {
    previewStore: runtimeApp ? firebasePreviewStore(db) : null,
    async identify(req) {
      const token = /^Bearer (\S+)$/.exec(req.headers.authorization || "")?.[1];
      if (!token) fail("Entre no painel para gerenciar o censo.", 401);
      let user;
      try {
        user = await getAuth(app).verifyIdToken(token, true);
      } catch {
        fail("Sessão inválida. Entre novamente no painel.", 401);
      }
      if (user.email_verified !== true) fail("Confirme o e-mail da sua conta para gerenciar o censo.", 403);
      const profile = await get(db.ref("usuarios").child(user.uid));
      if (!access.manager(profile) || !access.allowed(profile, "censoAlimentarGerenciar") || !/^[a-zA-Z0-9_-]+$/.test(profile.empresaId || "")) {
        fail("Sua conta não tem permissão para gerenciar o censo.", 403);
      }
      if (!await allowsPackage(db, profile.empresaId, "censoAlimentar")) fail("O pacote da empresa não inclui o censo.", 403);
      const configured = await get(db.ref(`empresas/${profile.empresaId}/unidades`)) || {};
      const units = Object.fromEntries(Object.entries(configured).flatMap(([key, unit]) => {
        if (!unit || unit.ativo === false) return [];
        const id = unit.id || unit.unidadeId || key;
        if (!access.unitAllowed(profile, id) && !access.unitAllowed(profile, unit.codigo || unit.unidadeCodigo)) return [];
        return [[id, { nome: unit.nome || unit.unidadeNome || id }]];
      }));
      const zone = await get(db.ref(`empresas/${profile.empresaId}/configuracoes/operacao/fusoHorario`));
      return { company: profile.empresaId, uid: user.uid, demo: false, units, zone };
    },
    async list(ctx) {
      const sources = Object.values(await get(settings(ctx.company)) || {});
      return Promise.all(sources.map(async (source) => {
        if (!runtimeApp || !["revisao", "automatico"].includes(source.mapping?.monitor)) return source;
        const job = await get(db.ref(`censoMonitores/${source.id}`));
        return { ...source, monitorInfo: job?.version === source.version
          ? { checkedAt: job.checkedAt || 0, checkedDate: job.checkedDate || "", pending: job.pending || 0,
            failed: job.failed === true, ended: job.ended === true, waiting: job.waiting === true }
          : null };
      }));
    },
    sheetsIdentity(ctx) { return sheets.identity(ctx.company); },
    async requestAccess(ctx, source, owner) {
      if (!emailConfig) fail("Configure o serviço de e-mail do MenuGestor para enviar o pedido de acesso.", 503);
      const reader = sheets.credentials(ctx.company, source.spreadsheetId).client_email;
      const now = Date.now();
      const result = await db.ref(`censoAccessEmailRate/${ctx.company}`).transaction((last) =>
        now - (Number(last) || 0) >= 60_000 ? now : undefined);
      if (!result.committed) fail("Aguarde um minuto antes de enviar outro pedido pela empresa.", 429);
      try {
        await sendAccessEmail(emailConfig, { owner, reader, spreadsheetId: source.spreadsheetId, company: ctx.company, now });
      } catch (error) {
        if (error.status) throw error;
        fail("O serviço de e-mail não respondeu. Tente novamente em instantes.", 502);
      }
    },
    async get(ctx, id) { return get(settings(ctx.company).child(id)); },
    async set(ctx, source) {
      if (!runtimeApp) return settings(ctx.company).child(source.id).set(source);
      const { mapping } = source;
      const enabled = source.status === "Pronta" && source.tipo === "google_sheets" && mapping?.columns &&
        ["revisao", "automatico"].includes(mapping.monitor);
      await db.ref().update({
        [`integracoesCensoPainel/${ctx.company}/${source.id}`]: source,
        [`censoMonitores/${source.id}`]: enabled ? {
          company: ctx.company, version: source.version, interval: mapping.monitorMinutes || 2,
          dueAt: Math.floor(Date.now() / monitorTick) * monitorTick + monitorTick
        } : null
      });
    },
    async checkMonitors(clock, onError) {
      const due = await db.ref("censoMonitores").orderByChild("dueAt").startAt(1).endAt(Date.now()).limitToFirst(20).get();
      await Promise.all(Object.entries(due.val() || {}).map(async ([id, scheduled]) => {
        const job = db.ref(`censoMonitores/${id}`);
        const time = Date.now();
        const interval = monitorIntervals.includes(scheduled.interval) ? scheduled.interval : 2;
        const nextDue = Math.floor(time / monitorTick) * monitorTick + interval * 60_000;
        const claim = await job.transaction((value) => {
          // RTDB may call the updater with null before it loads the server value.
          if (value == null) return null;
          if (value.version !== scheduled.version || value.dueAt <= 0 || value.dueAt > time) return undefined;
          return { ...value, dueAt: nextDue };
        });
        if (!claim.committed || claim.snapshot.val()?.dueAt !== nextDue) return;
        const finish = (changes) => job.transaction((value) => {
          if (value == null) return null;
          return value.version === scheduled.version ? { ...value, ...changes } : undefined;
        });
        try {
          if (!await allowsPackage(db, scheduled.company, "censoAlimentar")) return;
          const ctx = { company: scheduled.company };
          const source = await get(settings(ctx.company).child(id));
          if (!source || source.version !== scheduled.version || source.status !== "Pronta") return;
          const { mapping } = source;
          const company = db.ref(`empresas/${ctx.company}`);
          const [zone, unit] = await Promise.all([
            get(company.child("configuracoes/operacao/fusoHorario")), get(company.child("unidades").child(mapping.unidadeId))
          ]);
          const observedClock = clock(time, zone);
          const { date, meal } = observedClock;
          const dailyStart = dailyStartMinute(mapping.dailyStart);
          const newDay = mapping.data !== date;
          if (!unit || unit.ativo === false || (newDay && dailyStart == null)) {
            await finish({ dueAt: 0, ended: true });
            return;
          }
          if (newDay && (mapping.data > date || observedClock.minute < dailyStart)) {
            const wait = mapping.data > date ? 1440 - observedClock.minute + dailyStart : dailyStart - observedClock.minute;
            await finish({ dueAt: Math.floor(time / 60_000) * 60_000 + wait * 60_000, waiting: true,
              pending: 0, failed: false });
            return;
          }
          const { rows } = await readLinkedSheet(source, () => sheets.credentials(ctx.company, source.spreadsheetId), sheetsRequest);
          const scope = { ...mapping, data: date };
          const { records, people } = mappedRows(rows, source, mapping, scope, ctx.company, time, true);
          const observation = { sourceId: id, people: new Set(people), clock: observedClock };
          const currentSource = await get(settings(ctx.company).child(id).child("version"));
          if (currentSource !== scheduled.version || clock(Date.now(), zone).date !== date) return;
          const day = db.ref(`censosAlimentaresEmpresas/${ctx.company}/${date}`);
          let pending;
          if (mapping.monitor === "automatico") {
            await day.transaction((current) => {
              const firstCheck = newDay && claim.snapshot.val()?.checkedDate !== date;
              const next = addToCensus(current, records, time, firstCheck ? null : meal || null, observation);
              pending = next.conflicts.length;
              // An empty local cache must not skip withdrawals from the server snapshot.
              return current == null ? next.result ?? null : next.result;
            }, undefined, false);
          } else {
            const previous = await get(day);
            const change = observeComplements(previous, records, observation.people);
            const { additions, conflicts } = classifyAdditions(previous, change.records, observedClock);
            pending = additions.length + conflicts.length + leavingCensus(previous, id, change.people, observedClock).length;
          }
          await finish({ checkedAt: time, checkedDate: date, pending: pending || 0, failed: false, waiting: false });
        } catch {
          await finish({ checkedAt: time, failed: true, waiting: false });
          onError?.();
        }
      }));
    },
    async completeData(request) {
      const uid = request.auth?.uid;
      if (!uid || request.auth.token?.email_verified !== true) fail("Entre com um e-mail confirmado.", 401);
      const profile = await get(db.ref("usuarios").child(uid));
      if (!access.allowed(profile, "censoAlimentarAtender") ||
          !/^[a-zA-Z0-9_-]+$/.test(profile.empresaId || "")) fail("Você não pode atender este censo.", 403);
      if (!await allowsPackage(db, profile.empresaId, "censoAlimentar")) fail("O pacote da empresa não inclui o censo.", 403);
      const { data, id, campos } = request.data || {};
      if (!/^[a-f0-9]{24}$/.test(id || "") || typeof campos !== "object" || !campos || Array.isArray(campos) ||
          !Object.keys(campos).length || Object.keys(campos).some((field) => !censusFields.includes(field))) {
        fail("Confira os campos informados.");
      }
      const fields = Object.fromEntries(Object.entries(campos).map(([field, value]) => {
        const cleaned = censusValue(text(value, 80, "os dados do atendimento"));
        if (!cleaned) fail("Informe dados confirmados para o atendimento.");
        return [field, cleaned];
      }));
      const zone = await get(db.ref(`empresas/${profile.empresaId}/configuracoes/operacao/fusoHorario`));
      const now = Date.now();
      const clock = operationalClock(now, zone);
      if (data !== clock.date) fail("Complete somente uma pendência do censo de hoje.", 409);
      const day = db.ref(`censosAlimentaresEmpresas/${profile.empresaId}/${data}`);
      let rejected;
      const result = await day.transaction((current) => {
        if (current == null) return null;
        try {
          return applyCensusCompletion(current, id, fields, uid, now, clock, (record) =>
            record.empresaId === profile.empresaId && access.unitAllowed(profile, record.unidadeId));
        } catch (error) {
          rejected = error;
          return undefined;
        }
      }, undefined, false);
      if (!result.committed && rejected) throw rejected;
      const record = result.snapshot.val()?.[id];
      if (!result.committed || !record) fail("Não foi possível salvar a pendência.", 409);
      return { pendente: record.status === "DADOS_PENDENTES" };
    },
    async readRows(source, ctx) {
      return readLinkedSheet(source, () => sheets.credentials(ctx.company, source.spreadsheetId), sheetsRequest);
    },
    async listTabs(source, ctx) {
      return listLinkedTabs(source, () => sheets.credentials(ctx.company, source.spreadsheetId), sheetsRequest);
    },
    async publish(ctx, { source, mapping, records, now, clock, people }) {
      const day = `censosAlimentaresEmpresas/${ctx.company}/${mapping.data}`;
      const sourceIds = new Set([source.id]);
      const validateExisting = (existing) => {
        if (Object.values(existing).some((record) => record.fonteId === source.id && record.unidadeId !== mapping.unidadeId)) {
          fail("Esta fonte já tem registros de outra unidade nesta data.", 409);
        }
        if (records.some((record) => existing[record.id] && existing[record.id].fonteId !== source.id)) {
          fail("A prévia coincide com um registro de outra fonte.", 409);
        }
      };
      const dailyJob = runtimeApp && source.mapping?.dailyStart
        ? await get(db.ref(`censoMonitores/${source.id}`)) : null;
      const reviewed = ["revisao", "automatico"].includes(source.mapping?.monitor) &&
        (source.mapping.data === mapping.data || (dailyJob?.version === source.version && dailyJob.checkedDate === mapping.data));
      const reconcile = (previous, incoming, time, synced, validate) => {
        const observed = observeComplements(previous, incoming, people);
        incoming = observed.records;
        if (!clock) return reconcileForPublication(previous, incoming, time, synced, validate);
        // Skip blanket removal of past or filtered meals and retain completed attendance as-is.
        const next = reconcileForPublication(previous, incoming, time, new Set(), () => {
          validate(previous);
          if (Object.values(previous).some((record) => synced.has(record.fonteId) && record.sincronizadoEm > time)) {
            fail("O censo foi atualizado. Gere uma nova prévia.", 409);
          }
        });
        if (reviewed) {
          for (const record of incoming) {
            if (!previous[record.id] && record.status === "PENDENTE" && record.refeicao === clock.meal) {
              next[record.id].alertaCensoEm = time;
            }
          }
        }
        markWithdrawals(next, leavingCensus(previous, source.id, observed.people, clock), time);
        return next;
      };
      if (runtimeApp) {
        const result = await db.ref(day).transaction((existing) =>
          JSON.parse(JSON.stringify(reconcile(existing || {}, records, now, sourceIds, validateExisting))), undefined, false);
        if (!result.committed) fail("O Firebase não confirmou a publicação. Tente novamente.", 409);
      } else {
        const token = await accessToken(credentials);
        const request = (relative, method, headers, body) => fetch(`${databaseUrl.origin}/${relative}.json`, {
          method, headers: { ...headers, authorization: `Bearer ${token}`, "content-type": "application/json" },
          body: body ? JSON.stringify(body) : undefined, signal: AbortSignal.timeout(30_000), redirect: "error"
        });
        await saveCensus(request, day, records, now, sourceIds, validateExisting, reconcile);
      }
      try {
        const logId = `censo_painel_${randomUUID()}`;
        await db.ref(`empresas/${ctx.company}/logsIntegracoes/${logId}`).set({
          id: logId, integracao: "Censo alimentar", status: "Sucesso",
          evento: `${records.length} registros de refeição publicados pelo painel`,
          registros: records.length, dataReferencia: mapping.data, criadoEm: Date.now()
        });
      } catch {
        // A publicação do censo já foi confirmada. A falha do log não exige uma nova publicação.
      }
      return undefined;
    }
  };
}

async function payload(req, limit) {
  const parts = [];
  let size = 0;
  if (Number(req.headers["content-length"]) > limit) fail("Formulário muito grande. Envie arquivos de até 2 MB.", 413);
  if (Buffer.isBuffer(req.rawBody)) {
    if (req.rawBody.length > limit) fail("Formulário muito grande. Envie arquivos de até 2 MB.", 413);
    return req.body;
  }
  for await (const part of req.iterator({ destroyOnReturn: false })) {
    size += part.length;
    if (size > limit) fail("Formulário muito grande. Envie arquivos de até 2 MB.", 413);
    parts.push(part);
  }
  try {
    return JSON.parse(Buffer.concat(parts));
  } catch {
    fail("Confira os campos do formulário.");
  }
}

function recordsDigest(records) {
  return createHash("sha256").update(JSON.stringify(records)).digest("hex");
}

function createCensusApi(store, { allowedOrigin } = {}) {
  const previews = new Map();
  const persisted = store.previewStore;
  const publishing = new Set();
  async function readInput(source, ctx, body) {
    const input = isFileSource(source.tipo) ? await uploadedRows(source, body.arquivo) : await store.readRows(source, ctx);
    return Array.isArray(input) ? { rows: input } : input;
  }
  return async (req, res, action) => {
    const send = (status, body) => {
      res.writeHead(status, { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" });
      res.end(JSON.stringify(body));
    };
    if (allowedOrigin && req.headers.origin === allowedOrigin) {
      res.setHeader("access-control-allow-origin", allowedOrigin);
      res.setHeader("vary", "Origin");
      res.setHeader("access-control-allow-methods", "GET, POST, OPTIONS");
      res.setHeader("access-control-allow-headers", "Authorization, Content-Type");
    }
    if (req.method === "OPTIONS") return send(200, {});
    try {
      const ctx = await store.identify(req);
      if (req.method === "GET" && action === "sources") {
        return send(200, { sources: await store.list(ctx), units: ctx.units, sheetsIdentity: store.sheetsIdentity(ctx),
          today: operationalClock(Date.now(), ctx.zone).date });
      }
      if (req.method === "GET" && action === "demo-published" && ctx.demo) {
        const date = new URL(req.url, "http://localhost").searchParams.get("data");
        return send(200, { records: await store.published(ctx, date) });
      }
      if (req.method !== "POST") fail("Operação indisponível.", 405);
      if (!/^application\/json(?:;|$)/i.test(req.headers["content-type"] || "")) fail("Envie o formulário em JSON.", 415);
      const acceptsFile = ["test", "preview", "publish"].includes(action);
      const body = await payload(req, acceptsFile ? MAX_REQUEST : 16_384);
      if (!body || typeof body !== "object" || Array.isArray(body)) fail("Confira os campos do formulário.");
      if (body.id != null && (typeof body.id !== "string" || !/^[a-f0-9-]{36}$/.test(body.id))) fail("Fonte inválida.");
      const cacheKey = `${ctx.company}/${ctx.uid}`;
      if (action === "tabs") {
        if (ctx.demo || !store.listTabs) fail("A listagem de abas está disponível para fontes do Google Sheets.", 422);
        const source = sourceFields({ tipo: "google_sheets", link: body.link }, false);
        const tabs = await store.listTabs(source, ctx);
        if (!tabs.length) fail("Nenhuma aba visível foi encontrada nesta planilha.", 422);
        const sources = await store.list(ctx);
        return send(200, { tabs: tabs.map((tab) => {
          const current = matchingSheetSource(sources, { ...source, gid: tab.gid });
          return { ...tab, ...(current && { sourceId: current.id }) };
        }), selectedGid: source.gid ?? null });
      }
      if (action === "request-access") {
        const source = body.id && await store.get(ctx, body.id);
        if (!source || source.tipo !== "google_sheets" || source.status !== "Aguardando autorização" ||
            !/^[a-zA-Z0-9_-]+$/.test(source.spreadsheetId) || !store.requestAccess) {
          fail("Teste um link privado que esteja aguardando autorização antes de pedir acesso.", 409);
        }
        const owner = text(body.email, 254, "o e-mail do responsável pela planilha").toLowerCase();
        if (!emailAddress.test(owner)) fail("Confira o e-mail do responsável pela planilha.");
        await store.requestAccess(ctx, source, owner);
        return send(200, { message: "Pedido enviado. Quando o responsável liberar a leitura, teste a fonte novamente." });
      }
      if (action === "test") {
        const previous = body.id ? await store.get(ctx, text(body.id, 80, "a fonte")) : null;
        if (body.id && !previous) fail("Fonte não encontrada.", 404);
        if (previous && publishing.has(`${ctx.company}/${previous.id}`)) fail("A fonte está sendo publicada. Tente novamente depois.", 409);
        const changes = body.nome != null;
        if (changes && previous?.mapping) fail("Cadastre outra fonte para mudar o intervalo de uma fonte já publicada.", 409);
        const source = {
          ...(changes || !previous ? sourceFields(body, ctx.demo) : previous),
          id: previous?.id || randomUUID(), version: randomUUID()
        };
        if (!previous && body.abaSelecionada === true) {
          if (source.tipo !== "google_sheets" || source.gid == null || source.range) fail("Selecione uma aba da lista.");
          source.id = linkedTabId(ctx.company, source);
          const existing = matchingSheetSource(await store.list(ctx), source) || await store.get(ctx, source.id);
          if (existing) return send(200, { source: existing });
        }
        let status = "Pronta";
        let publicLink;
        try {
          const result = await readInput(source, ctx, body);
          const { rows, sheetName, sheetId } = result;
          publicLink = result.publicLink;
          if (publicLink && source.nomeAuto && source.gid != null) source.nome = `Google Sheets · aba ${source.gid}`;
          if (sheetName) {
            source.sheetName = sheetName;
            source.gid = sheetId;
            if (source.nomeAuto) source.nome = sheetName.slice(0, 80);
          }
          if (source.headerAutomatico) source.headerRow = detectCensusHeader(rows);
          const headers = headersFor(rows, source.headerRow);
          if (source.mapping && JSON.stringify(source.headers) !== JSON.stringify(headers)) {
            delete source.mapping.columns;
            delete source.mapping.defaultMeals;
          }
          source.headers = headers;
        } catch (error) {
          if (isFileSource(source.tipo)) throw error;
          if (!source.mapping) source.headers = [];
          status = error.status === 403 ? "Aguardando autorização" : "Falha no teste";
          source.message = error.status ? error.message : "Confira a conexão e a configuração da planilha.";
        }
        if (status === "Pronta") {
          if (publicLink) source.message = `Link público verificado. Cabeçalho na linha ${source.headerRow}. Selecione as colunas no Censo alimentar.`;
          else if (source.sheetName) source.message = `Aba ${source.sheetName}, cabeçalho na linha ${source.headerRow}. Selecione as colunas no Censo alimentar.`;
          else source.message = "Cabeçalhos lidos. Selecione as colunas no Censo alimentar.";
        }
        source.status = status;
        await store.set(ctx, source);
        previews.delete(cacheKey);
        return send(200, { source });
      }
      if (action === "preview") {
        const source = await store.get(ctx, text(body.id, 80, "a fonte"));
        if (!source || source.status !== "Pronta") fail("Teste a fonte em Integrações antes de gerar a prévia.");
        const unidadeId = text(body.unidadeId, 80, "a unidade");
        if (!Object.hasOwn(ctx.units, unidadeId)) fail("Selecione uma unidade autorizada.", 403);
        const setorNome = text(body.setorNome, 80, "o setor");
        const setorId = normalize(setorNome).replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "");
        if (!setorId) fail("Informe um setor com letras ou números.");
        const pessoaTipo = body.pessoaTipo;
        if (!["PACIENTE", "ACOMPANHANTE"].includes(pessoaTipo)) fail("Selecione paciente ou acompanhante.");
        const data = body.data;
        if (typeof data !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(data) || !Number.isFinite(Date.parse(data))
            || new Date(data).toISOString().slice(0, 10) !== data) fail("Informe uma data válida.");
        if (source.mapping && ["unidadeId", "setorId", "pessoaTipo"].some((key) => source.mapping[key] !== { unidadeId, setorId, pessoaTipo }[key])) {
          fail("Cadastre outra fonte para usar uma unidade, setor ou tipo de pessoa diferente.");
        }
        const now = Date.now();
        const scope = { unidadeId, unidadeNome: ctx.units[unidadeId].nome, setorNome, setorId, pessoaTipo, data };
        const observedClock = operationalClock(now, ctx.zone);
        const clock = !ctx.demo && observedClock.date === data ? observedClock : null;
        const followUp = Boolean(clock && ["revisao", "automatico"].includes(source.mapping?.monitor) &&
          (source.mapping.data === data || (source.mapping.dailyStart && source.mapping.data < data)));
        const scanned = mappedRows((await readInput(source, ctx, body)).rows, source, body, scope, ctx.company, now, followUp);
        const { mapping, people } = scanned;
        const records = scanned.records.filter((record) => upcomingMeal(record.refeicao, clock));
        if (!records.length && !followUp) fail("Nenhuma refeição prevista para as próximas horas nesta prévia.");
        const preview = { token: randomUUID(), expires: now + previewTTL, now, mapping, ...(clock && { clock }) };
        if (persisted) {
          const saved = await persisted.save(ctx, {
            ...preview, sourceId: source.id, version: source.version, digest: recordsDigest([records, people])
          });
          if (!saved) fail("Aguarde a publicação atual antes de gerar outra prévia.", 409);
        } else {
          for (const [key, value] of previews) if (value.expires <= now) previews.delete(key);
          if (!previews.has(cacheKey) && previews.size >= 50) fail("Há prévias em andamento. Tente em alguns minutos.", 503);
          previews.set(cacheKey, { ...preview, sourceId: source.id, version: source.version, records, people });
        }
      const items = records.map((record) => {
        const { nomeExibicao, leito, dieta, refeicao, status } = record;
        return { nomeExibicao, leito, dieta, refeicao, status, dadosFaltantes: record.dadosFaltantes,
          pessoaKey: personKey(record) };
      });
        return send(200, { token: preview.token, count: records.length, items, mapping,
          reenviarArquivo: Boolean(persisted && isFileSource(source.tipo)) });
      }
      if (action === "publish") {
        if (typeof body.token !== "string" || !/^[a-f0-9-]{36}$/.test(body.token)) fail("Gere uma nova prévia antes de publicar.", 409);
        const preview = persisted ? await persisted.claim(ctx, body.token) : previews.get(cacheKey);
        if (!preview || preview.token !== body.token || preview.expires <= Date.now() || preview.saving) {
          if (persisted && preview) await persisted.finish(ctx, preview, false);
          fail("Gere uma nova prévia antes de publicar.", 409);
        }
        const sourceKey = `${ctx.company}/${preview.sourceId}`;
        let locked = false;
        let completed = false;
        try {
          if (publishing.has(sourceKey)) fail("Já existe uma publicação em andamento para esta fonte.", 409);
          publishing.add(sourceKey);
          preview.saving = true;
          locked = true;
          if (!Object.hasOwn(ctx.units, preview.mapping.unidadeId)) fail("A unidade deixou de estar disponível para sua conta.", 403);
          const source = await store.get(ctx, preview.sourceId);
          if (!source || source.version !== preview.version) fail("A fonte mudou. Gere uma nova prévia.", 409);
          let prepared = preview.records;
          let people = preview.people;
          if (persisted) {
            const { mapping, now, clock } = preview;
            const scanned = mappedRows((await readInput(source, ctx, body)).rows, source, mapping, mapping, ctx.company, now, Boolean(clock));
            prepared = scanned.records.filter((record) => upcomingMeal(record.refeicao, clock));
            people = scanned.people;
            if (recordsDigest([prepared, people]) !== preview.digest) fail("Os dados da fonte mudaram. Gere uma nova prévia.", 409);
          }
          if (preview.clock) {
            const current = operationalClock(Date.now(), ctx.zone);
            if (current.date !== preview.mapping.data || prepared.some((record) => !upcomingMeal(record.refeicao, current))) {
              fail("O horário da refeição mudou. Gere uma nova prévia.", 409);
            }
            preview.clock = current;
          }
          prepared = applyDiets(prepared, body.diets, preview.mapping.dietMode === "manual");
          const records = await store.publish(ctx, { ...preview, source, records: prepared, people });
          completed = true;
          previews.delete(cacheKey);
          let mappingSaved = true;
          try {
            await store.set(ctx, { ...source, mapping: preview.mapping, version: randomUUID() });
          } catch {
            mappingSaved = false;
          }
          return send(200, { count: prepared.length, data: preview.mapping.data, records, mappingSaved });
        } finally {
          if (locked) {
            preview.saving = false;
            publishing.delete(sourceKey);
          }
          if (persisted) await persisted.finish(ctx, preview, completed).catch(() => {});
        }
      }
      fail("Operação indisponível.", 404);
    } catch (error) {
      return send(error.status || 500, { message: error.status ? error.message : "O servidor não conseguiu concluir a operação." });
    }
  };
}

module.exports = { createCensusApi, demoStore, firebaseStore, sheetsAccounts, readGoogleSheet, censusDatabaseUrl, sendAccessEmail };
