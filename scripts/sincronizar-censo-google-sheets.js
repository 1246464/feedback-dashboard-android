const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const { buildCensusRecords, reconcileCensus } = require("./lib/censo-planilha");

function base64url(value) {
  return Buffer.from(value).toString("base64url");
}

async function accessToken(credentials) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = base64url(JSON.stringify({
    iss: credentials.client_email,
    scope: "https://www.googleapis.com/auth/spreadsheets.readonly https://www.googleapis.com/auth/firebase.database https://www.googleapis.com/auth/userinfo.email",
    aud: credentials.token_uri || "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600
  }));
  const unsigned = `${header}.${claims}`;
  const signature = crypto.sign("RSA-SHA256", Buffer.from(unsigned), credentials.private_key).toString("base64url");
  const response = await fetch(credentials.token_uri || "https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${unsigned}.${signature}` })
  });
  if (!response.ok) throw new Error(`Falha ao autenticar conta de serviço: ${response.status}`);
  return (await response.json()).access_token;
}

async function sheetsValues(token, source) {
  const url = `https://sheets.googleapis.com/v4/spreadsheets/${encodeURIComponent(source.spreadsheetId)}/values/${encodeURIComponent(source.range)}?majorDimension=ROWS`;
  const response = await fetch(url, { headers: { authorization: `Bearer ${token}` } });
  if (!response.ok) throw new Error(`Falha ao ler ${source.nome}: ${response.status} ${await response.text()}`);
  return (await response.json()).values || [];
}

async function databaseJson(token, databaseUrl, relativePath, method = "GET", body) {
  const url = `${databaseUrl.replace(/\/$/, "")}/${relativePath}.json`;
  const response = await fetch(url, {
    method,
    headers: { authorization: `Bearer ${token}`, "content-type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body)
  });
  if (!response.ok) throw new Error(`Firebase ${method} ${relativePath}: ${response.status} ${await response.text()}`);
  return response.status === 204 ? null : response.json();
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
  const configPath = process.env.CENSO_CONFIG_PATH || process.argv.find((item) => item.endsWith(".json"));
  const credentialsPath = process.env.GOOGLE_APPLICATION_CREDENTIALS;
  if (!configPath) throw new Error("Defina CENSO_CONFIG_PATH com o arquivo de fontes.");
  if (!credentialsPath) throw new Error("Defina GOOGLE_APPLICATION_CREDENTIALS com a conta de serviço.");
  const config = loadJson(configPath);
  const credentials = loadJson(credentialsPath);
  const token = await accessToken(credentials);
  const syncTime = Date.now();
  const date = process.env.CENSO_DATA || dateInTimeZone(syncTime, config.timeZone);
  const allRecords = [];

  for (const source of config.sources || []) {
    const values = await sheetsValues(token, source);
    allRecords.push(...buildCensusRecords(values, { ...source, empresaId: config.empresaId }, { date, syncTime }));
  }

  const grouped = Object.fromEntries(allRecords.map((item) => [item.id, item]));
  if (process.argv.includes("--dry-run")) {
    const porFonte = allRecords.reduce((result, item) => {
      result[item.fonteId] = (result[item.fonteId] || 0) + 1;
      return result;
    }, {});
    console.log(JSON.stringify({ data: date, registros: allRecords.length, porFonte }, null, 2));
    return;
  }

  const censusPath = `censosAlimentaresEmpresas/${config.empresaId}/${date}`;
  const existing = await databaseJson(token, config.databaseUrl, censusPath) || {};
  const reconciled = reconcileCensus(existing, Object.values(grouped), syncTime);
  await databaseJson(token, config.databaseUrl, censusPath, "PUT", reconciled);
  const logId = `censo_${syncTime}`;
  await databaseJson(token, config.databaseUrl, `empresas/${config.empresaId}/logsIntegracoes/${logId}`, "PUT", {
    id: logId, integracao: "Google Sheets - Censo", status: "Sucesso", registros: allRecords.length,
    dataReferencia: date, criadoEm: syncTime
  });
  console.log(`Censo sincronizado: ${allRecords.length} registros em ${date}.`);
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
