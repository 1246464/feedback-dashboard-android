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

const MEALS = [
  ["Café da manhã", "cafe", "07:00"],
  ["Almoço", "almoco", "11:30"],
  ["Lanche", "lanche", "15:00"],
  ["Jantar", "jantar", "18:00"],
  ["Ceia", "ceia", "21:00"]
];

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
  if (!marker) return false;
  return !["-", "n", "nao", "não", "0", "suspenso", "suspensa", "jejum", "npo"].includes(marker);
}

function suspendedDiet(value) {
  const diet = normalize(value);
  return diet.includes("suspens") || diet === "jejum" || diet === "npo" || diet.includes("zero");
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

function buildCensusRecords(values, source, options = {}) {
  if (!Array.isArray(values) || !values.length) return [];
  const headerRow = Math.max(0, Number(source.headerRow || 1) - 1);
  const headers = values[headerRow] || [];
  const aliases = mergeAliases(source);
  const indexes = Object.fromEntries(Object.entries(aliases).map(([key, names]) => [key, findColumn(headers, names)]));
  if (indexes.nome < 0) throw new Error(`${source.nome || source.setorNome}: coluna de nome não encontrada.`);

  const syncTime = Number(options.syncTime || Date.now());
  const date = String(options.date || new Date(syncTime).toISOString().slice(0, 10));
  const records = [];

  values.slice(headerRow + 1).forEach((row, offset) => {
    const name = String(row[indexes.nome] || "").trim();
    if (!name) return;
    const bed = indexes.leito >= 0 ? String(row[indexes.leito] || "").trim() : "";
    const diet = indexes.dieta >= 0 ? String(row[indexes.dieta] || "Geral").trim() || "Geral" : "Geral";
    const sourceId = indexes.identificador >= 0 ? String(row[indexes.identificador] || "").trim() : "";
    const shift = indexes.plantao >= 0 ? String(row[indexes.plantao] || source.plantao || "").trim() : String(source.plantao || "");
    const personType = String(source.pessoaTipo || "PACIENTE").toUpperCase();
    const meals = resolveMeals(row, indexes, source);

    meals.forEach(([meal, , defaultTime]) => {
      const sourceKey = `${source.nome || source.setorId}:${sourceId || bed || offset + headerRow + 2}:${meal}`;
      const id = stableId([source.empresaId, source.unidadeId, date, sourceKey]);
      records.push({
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
        origem: "GOOGLE_SHEETS",
        chaveOrigem: sourceKey,
        fonteId: source.id || slug(source.nome || source.setorId),
        sincronizadoEm: syncTime
      });
    });
  });
  return records;
}

function reconcileCensus(existing = {}, incoming = [], syncTime = Date.now()) {
  const result = {};
  const terminalStatuses = new Set(["SERVIDO", "NAO_SERVIDO", "CANCELADO"]);
  for (const record of incoming) {
    const current = existing[record.id];
    result[record.id] = current && terminalStatuses.has(current.status)
      ? {
          ...record,
          status: current.status,
          atualizadoPor: current.atualizadoPor,
          atualizadoEm: current.atualizadoEm,
          servidoPor: current.servidoPor,
          servidoPorNome: current.servidoPorNome,
          servidoEm: current.servidoEm,
          motivo: current.motivo,
          motivoNaoServido: current.motivoNaoServido,
          naoServidoPorNome: current.naoServidoPorNome
        }
      : record;
  }
  for (const [id, current] of Object.entries(existing || {})) {
    if (result[id]) continue;
    result[id] = current.origem === "GOOGLE_SHEETS" && !terminalStatuses.has(current.status)
      ? { ...current, status: "ALTA", sincronizadoEm: syncTime, observacaoOperacional: "Não encontrado na última sincronização" }
      : current;
  }
  return result;
}

module.exports = { buildCensusRecords, reconcileCensus, normalize, stableId };
