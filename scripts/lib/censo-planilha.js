const crypto = require("crypto");

const DEFAULT_ALIASES = {
  leito: ["leito", "quarto", "sala"],
  nome: ["nome", "nome completo", "paciente", "acompanhante"],
  dieta: ["dieta", "tipo dieta", "alimentacao", "alimentação"],
  identificador: ["id", "codigo", "código", "prontuario", "prontuário"],
  plantao: ["plantao", "plantão", "turno"],
  cafe: ["cafe", "café", "cafe da manha", "café da manhã", "desjejum"],
  almoco: ["almoco", "almoço"],
  lanche: ["lanche", "cafe da tarde", "café da tarde"],
  jantar: ["jantar"],
  ceia: ["ceia"]
};

const { meals: MEALS } = require("../../functions/census-clock");

function normalize(value) {
  return String(value ?? "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .trim()
    .toLowerCase()
    .replace(/\s+/g, " ");
}

function slug(value) {
  return normalize(value).replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "");
}

function findColumn(headers, aliases) {
  const normalizedHeaders = headers.map(normalize);
  for (const alias of aliases || []) {
    const index = normalizedHeaders.indexOf(normalize(alias));
    if (index >= 0) return index;
  }
  return -1;
}

function activeMarker(value) {
  const marker = normalize(value);
  if (!marker || value === false) return false;
  return !["-", "n", "nao", "não", "0", "false", "falso", "suspenso", "suspensa", "jejum", "npo"].includes(marker);
}

function suspendedDiet(value) {
  const diet = normalize(value);
  return diet.includes("suspens") || /^(?:em )?(?:jejum|npo)\b/.test(diet) || diet.includes("zero");
}

const censusFields = ["nomeExibicao", "leito", "dieta"];

function censusValue(value) {
  const label = String(value ?? "").trim();
  return ["", "-", "—", "n/a", "nao informado", "a confirmar"].includes(normalize(label)) ? "" : label;
}

function withCensusCompleteness(record) {
  const missing = censusFields.filter((field) => !censusValue(record[field]));
  return { ...record, dadosFaltantes: missing,
    status: missing.length ? "DADOS_PENDENTES" : suspendedDiet(record.dieta) ? "SUSPENSO" : "PENDENTE",
    observacaoOperacional: missing.length ? "Confirme os dados faltantes antes de servir."
      : suspendedDiet(record.dieta) ? "Dieta suspensa" : "" };
}

function stableId(parts) {
  return crypto.createHash("sha256").update(parts.join("|")).digest("hex").slice(0, 24);
}

function mergeAliases(config = {}) {
  const aliases = {};
  for (const [key, defaults] of Object.entries(DEFAULT_ALIASES)) {
    const custom = config.columns?.[key];
    aliases[key] = custom ? (Array.isArray(custom) ? custom : [custom]) : defaults;
  }
  return aliases;
}

function resolveMeals(row, indexes, source) {
  const configured = Array.isArray(source.defaultMeals) ? source.defaultMeals : [];
  const foundColumns = MEALS.filter(([, key]) => indexes[key] >= 0);
  if (!foundColumns.length) {
    return MEALS.filter(([label]) => configured.some((item) => normalize(item) === normalize(label)));
  }
  return foundColumns.filter(([, key]) => activeMarker(row[indexes[key]]));
}

function censusHeaders(values, source) {
  const headerRow = Math.max(0, Number(source.headerRow || 1) - 1);
  const headers = values[headerRow] || [];
  if (!headers.some(normalize)) throw new Error(`${source.id}: cabeçalho ausente na linha ${headerRow + 1}.`);
  return headers;
}

function buildCensusRecords(values, source, options = {}) {
  const headerRow = Math.max(0, Number(source.headerRow || 1) - 1);
  const headers = censusHeaders(values, source);
  const aliases = mergeAliases(source);
  const indexes = source.columnIndexes || Object.fromEntries(Object.entries(aliases).map(([key, names]) => [key, findColumn(headers, names)]));
  for (const [key, names] of Object.entries(source.columnIndexes ? {} : aliases)) {
    const matchingColumns = headers.filter((header) => normalize(header) && names.some((name) => normalize(name) === normalize(header)));
    const chosenColumn = headers[indexes[key]];
    if (matchingColumns.filter((header) => normalize(header) === normalize(chosenColumn)).length > 1) {
      throw new Error(`${source.id}: cabeçalho repetido para o campo ${key}.`);
    }
    if (source.columns?.[key] != null && names.length && indexes[key] < 0) {
      throw new Error(`${source.id}: coluna mapeada para ${key} não encontrada.`);
    }
  }
  if (!MEALS.some(([label, key]) => indexes[key] >= 0 || source.defaultMeals?.some((meal) => normalize(meal) === normalize(label)))) {
    throw new Error(`${source.id}: mapeie uma coluna de refeição ou configure refeições padrão.`);
  }
  if (indexes.nome < 0) throw new Error(`${source.nome || source.setorNome}: coluna de nome não encontrada.`);

  const syncTime = Number(options.syncTime || Date.now());
  const date = String(options.date || new Date(syncTime).toISOString().slice(0, 10));
  const records = [];

  values.slice(headerRow + 1).forEach((row, offset) => {
    const rawName = String(row[indexes.nome] || "").trim();
    const rawBed = indexes.leito >= 0 ? String(row[indexes.leito] || "").trim() : "";
    const sourceId = indexes.identificador >= 0 ? censusValue(row[indexes.identificador]) : "";
    const name = source.acceptIncomplete ? censusValue(rawName) : rawName;
    const bed = source.acceptIncomplete ? censusValue(rawBed) : rawBed;
    const explicitDiet = indexes.dieta >= 0 ? censusValue(row[indexes.dieta]) : "";
    if (!name && !(source.acceptIncomplete && (sourceId || (bed && explicitDiet)))) return;
    const diet = source.acceptIncomplete
      ? (indexes.dieta >= 0 ? explicitDiet : censusValue(source.defaultDiet))
      : indexes.dieta >= 0 ? String(row[indexes.dieta] || "Geral").trim() || "Geral" : source.defaultDiet || "Geral";
    const shift = indexes.plantao >= 0 ? String(row[indexes.plantao] || source.plantao || "").trim() : String(source.plantao || "");
    const personType = String(source.pessoaTipo || "PACIENTE").toUpperCase();
    const meals = resolveMeals(row, indexes, source);

    const legacyIdentity = !source.tipo || (source.tipo === "google_sheets" && !source.usarIdentidadeDaPessoa);
    const identity = sourceId || (legacyIdentity ? bed || offset + headerRow + 2 : `pessoa:${normalize(name)}:${normalize(bed)}`);
    const person = `${source.nome || source.setorId}:${identity}`;
    options.onPerson?.(person);
    meals.forEach(([meal, , defaultTime]) => {
      const sourceKey = `${person}:${meal}`;
      const id = stableId([source.empresaId, source.unidadeId, date, sourceKey]);
      const record = {
        id,
        empresaId: source.empresaId,
        unidadeId: source.unidadeId,
        unidadeNome: source.unidadeNome || "Unidade",
        data: date,
        setorId: source.setorId,
        setorNome: source.setorNome || source.nome || "Setor",
        leito: bed,
        pessoaTipo: personType,
        nomeExibicao: name.slice(0, 80),
        identificadorOrigem: sourceId,
        refeicao: meal,
        horarioPrevisto: source.horarios?.[meal] || defaultTime,
        plantao: shift,
        dieta: diet.slice(0, 80),
        observacaoOperacional: suspendedDiet(diet) ? "Dieta suspensa na origem" : "",
        status: suspendedDiet(diet) ? "SUSPENSO" : "PENDENTE",
        origem: !source.tipo ? "GOOGLE_SHEETS" : source.tipo.toUpperCase(),
        chaveOrigem: sourceKey,
        fonteId: source.id || slug(source.nome || source.setorId),
        sincronizadoEm: syncTime
      };
      records.push(source.acceptIncomplete ? withCensusCompleteness(record) : record);
    });
  });
  return records;
}

function reconcileCensus(existing = {}, incoming = [], syncTime = Date.now(), syncedSources) {
  const result = {};
  const terminalStatuses = new Set(["SERVIDO", "NAO_SERVIDO", "CANCELADO", "TRANSFERIDO"]);
  for (const record of incoming) {
    const current = existing[record.id];
    result[record.id] = current && terminalStatuses.has(current.status)
      ? current
      : record;
  }
  for (const [id, current] of Object.entries(existing || {})) {
    if (result[id]) continue;
    const synced = syncedSources
      ? syncedSources.has(current.fonteId) && ["GOOGLE_SHEETS", "EXCEL_URL", "EXCEL_MICROSOFT365", "EXCEL_ARQUIVO", "CSV_ARQUIVO"].includes(current.origem)
      : current.origem === "GOOGLE_SHEETS";
    result[id] = synced && !terminalStatuses.has(current.status)
      ? { ...current, status: "ALTA", sincronizadoEm: syncTime, observacaoOperacional: "Não encontrado na última sincronização" }
      : current;
  }
  return result;
}

module.exports = { buildCensusRecords, reconcileCensus, normalize, stableId, censusHeaders, DEFAULT_ALIASES, MEALS, suspendedDiet, censusValue, censusFields, withCensusCompleteness };
