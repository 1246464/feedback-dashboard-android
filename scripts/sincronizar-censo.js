const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const readline = require("node:readline/promises");
const { buildCensusRecords, reconcileCensus } = require("./lib/censo-planilha");
const { readSourceRows, validateSources } = require("./lib/censo-fontes");
const { mapCensusColumns } = require("./lib/censo-mapeamento");

function base64url(value) {
  return Buffer.from(value).toString("base64url");
}

const SHEETS_READ_SCOPE = "https://www.googleapis.com/auth/spreadsheets.readonly";

async function accessToken(credentials, scope = `${SHEETS_READ_SCOPE} https://www.googleapis.com/auth/firebase.database https://www.googleapis.com/auth/userinfo.email`) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64url(JSON.stringify({
    iss: credentials.client_email,
    scope,
    aud: credentials.token_uri || "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600
  }));
  const unsigned = `${header}.${claims}`;
  const signature = crypto.sign("RSA-SHA256", Buffer.from(unsigned), credentials.private_key).toString("base64url");
  const response = await fetch(credentials.token_uri || "https://oauth2.googleapis.com/token", {
    method: "POST",
    signal: AbortSignal.timeout(30_000),
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${unsigned}.${signature}` })
  });
  if (!response.ok) throw new Error(`Falha ao autenticar conta de serviço: ${response.status}`);
  return (await response.json()).access_token;
}

async function databaseRequest(token, databaseUrl, relativePath, method, headers, body) {
  const url = `${databaseUrl.replace(/\/$/, "")}/${relativePath}.json`;
  return fetch(url, {
    method,
    signal: AbortSignal.timeout(30_000),
    redirect: "error",
    headers: { authorization: `Bearer ${token}`, "content-type": "application/json", ...headers },
    body: body === undefined ? undefined : JSON.stringify(body)
  });
}

function reconcileForPublication(existing, records, syncTime, sourceIds, validateExisting) {
  validateExisting(existing);
  if (Object.values(existing).some((record) => sourceIds.has(record.fonteId) && record.sincronizadoEm > syncTime)) {
    throw new Error("Uma sincronização mais recente já foi publicada para estas fontes.");
  }
  return reconcileCensus(existing, records, syncTime, sourceIds);
}

async function saveCensus(request, censusPath, allRecords, syncTime, sourceIds, validateExisting = () => {}, reconcile = reconcileForPublication) {
  for (let attempt = 0; attempt < 5; attempt++) {
    const current = await request(censusPath, "GET", { "X-Firebase-ETag": "true" });
    const etag = current.headers.get("etag");
    if (!current.ok || !etag) throw new Error(`Firebase GET: HTTP ${current.status}, sem versão confirmada.`);
    const existing = await current.json() || {};
    const reconciled = reconcile(existing, allRecords, syncTime, sourceIds, validateExisting);
    const result = await request(censusPath, "PUT", { "If-Match": etag }, reconciled);
    if (result.ok) {
      await result.body?.cancel();
      return;
    }
    await result.body?.cancel();
    if (result.status !== 412) throw new Error(`Firebase PUT: HTTP ${result.status}.`);
  }
  throw new Error("O censo mudou durante a sincronização. Execute novamente.");
}

function recordsForSource(values, source, options) {
  const records = buildCensusRecords(values, source, options);
  if (new Set(records.map((record) => record.id)).size !== records.length) {
    throw new Error(`Fonte ${source.id}: há pessoas/refeições com a mesma chave. Confira duplicatas ou mapeie um identificador único.`);
  }
  return records;
}

function loadJson(filePath) {
  return JSON.parse(fs.readFileSync(path.resolve(filePath), "utf8"));
}

function dateInTimeZone(timestamp, timeZone) {
  const parts = new Intl.DateTimeFormat("en", {
    timeZone: timeZone || "America/Sao_Paulo",
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).formatToParts(new Date(timestamp));
  const value = Object.fromEntries(parts.map((item) => [item.type, item.value]));
  return `${value.year}-${value.month}-${value.day}`;
}

async function main() {
  const args = process.argv.slice(2);
  const configArg = args.indexOf("--config");
  const configPath = process.env.CENSO_CONFIG_PATH || (configArg < 0 ? args.find((item) => item.endsWith(".json")) : args[configArg + 1]);
  if (!configPath) throw new Error("Defina CENSO_CONFIG_PATH com o arquivo de fontes.");
  const config = loadJson(configPath);
  validateSources(config.sources);
  if (typeof config.empresaId !== "string" || !config.empresaId.trim() || /[.#$\[\]/\u0000-\u001f\u007f]/.test(config.empresaId)) {
    throw new Error("Preencha empresaId com o ID da empresa no Firebase.");
  }

  let tokenPromise;
  function googleToken() {
    const credentialsPath = process.env.GOOGLE_APPLICATION_CREDENTIALS;
    if (!credentialsPath) throw new Error("Defina GOOGLE_APPLICATION_CREDENTIALS com a conta de serviço.");
    tokenPromise ??= accessToken(loadJson(credentialsPath));
    return tokenPromise;
  }

  const context = { configPath, googleToken, request: fetch, env: process.env };
  const syncTime = Date.now();
  const date = process.env.CENSO_DATA || dateInTimeZone(syncTime, config.timeZone);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || Number.isNaN(Date.parse(date)) || new Date(date).toISOString().slice(0, 10) !== date) {
    throw new Error("CENSO_DATA deve ser uma data válida no formato yyyy-MM-dd.");
  }

  const mapArg = args.indexOf("--mapear");
  if (mapArg !== -1) {
    const index = config.sources.findIndex((source) => source.id === args[mapArg + 1]);
    if (index === -1) throw new Error("Informe o ID da fonte após --mapear.");
    const source = config.sources[index];
    const values = await readSourceRows(source, context);
    const prompt = readline.createInterface({ input: process.stdin, output: process.stdout });
    try {
      const mapped = await mapCensusColumns(values, source, prompt.question.bind(prompt), console.log);
      const records = recordsForSource(values, { ...mapped, empresaId: config.empresaId }, { date, syncTime });
      const answer = await prompt.question(`${records.length} registros de refeição. Salvar o mapeamento local? [s/N] `);
      if (!/^s(im)?$/i.test(answer.trim())) return;
      config.sources[index] = mapped;
      const temp = `${configPath}.${crypto.randomUUID()}.tmp`;
      try {
        fs.writeFileSync(temp, `${JSON.stringify(config, null, 2)}\n`, { flag: "wx", mode: 0o600 });
        fs.renameSync(temp, configPath);
      } finally {
        fs.rmSync(temp, { force: true });
      }
      console.log("Mapeamento salvo. Execute com --dry-run para conferir todas as fontes.");
    } finally {
      prompt.close();
    }
    return;
  }

  const dryRun = args.includes("--dry-run");
  const companyId = encodeURIComponent(config.empresaId);
  async function request(relativePath, method, headers, body) {
    const databaseUrl = new URL(config.databaseUrl);
    if (databaseUrl.protocol !== "https:" || !/\.(firebaseio\.com|firebasedatabase\.app)$/.test(databaseUrl.hostname)
        || databaseUrl.username || databaseUrl.password || databaseUrl.search || databaseUrl.hash || databaseUrl.pathname !== "/") {
      throw new Error("Informe a URL HTTPS do Realtime Database em databaseUrl.");
    }
    return databaseRequest(await googleToken(), databaseUrl.origin, relativePath, method, headers, body);
  }

  async function logIntegration(logId, status, event, count) {
    try {
      const log = await request(`empresas/${companyId}/logsIntegracoes/${logId}`, "PUT", {}, {
        id: logId, integracao: "Censo alimentar", status, registros: count,
        evento: event, dataReferencia: date, criadoEm: syncTime
      });
      await log.body?.cancel();
      if (!log.ok) throw new Error(`HTTP ${log.status}`);
    } catch (error) {
      console.warn(`O log da integração não foi salvo no Firebase. ${error.message}`);
    }
  }

  const allRecords = [];
  const porFonte = Object.create(null);
  for (const source of config.sources) {
    let values;
    try {
      values = await readSourceRows(source, context);
    } catch (error) {
      if (!dryRun && error.code === "AGUARDANDO_AUTORIZACAO") {
        await logIntegration("censo_autorizacao", "Aguardando autorização", error.message, 0);
      }
      throw error;
    }
    const records = recordsForSource(values, { ...source, empresaId: config.empresaId }, { date, syncTime });
    allRecords.push(...records);
    porFonte[source.id] = records.length;
  }
  if (new Set(allRecords.map((record) => record.id)).size !== allRecords.length) {
    throw new Error("As fontes têm registros com a mesma chave. Confira se setor, nome da fonte ou identificador estão duplicados.");
  }

  if (dryRun) {
    console.log(JSON.stringify({ data: date, registros: allRecords.length, porFonte }, null, 2));
    return;
  }

  const censusPath = `censosAlimentaresEmpresas/${companyId}/${date}`;
  await saveCensus(request, censusPath, allRecords, syncTime, new Set(config.sources.map((source) => source.id)));
  await logIntegration(`censo_${syncTime}`, "Sucesso", `${allRecords.length} registros de refeição sincronizados`, allRecords.length);
  console.log(`Censo sincronizado: ${allRecords.length} registros em ${date}.`);
}

function run() {
  return main().catch((error) => {
    const pending = error.code === "AGUARDANDO_AUTORIZACAO";
    console.error(`${pending ? "Aguardando autorização. " : ""}${error.message}`);
    process.exitCode = pending ? 2 : 1;
  });
}

if (require.main === module) run();
module.exports = { run, saveCensus, recordsForSource, accessToken, SHEETS_READ_SCOPE, reconcileForPublication };
