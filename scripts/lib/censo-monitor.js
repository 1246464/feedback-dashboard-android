const { normalize } = require("./censo-planilha");

const terminal = new Set(["ALTA", "CANCELADO", "TRANSFERIDO"]);

function classifyAdditions(existing, incoming) {
  const present = Object.values(existing || {}).filter((item) => !terminal.has(item.status));
  const additions = [];
  const conflicts = [];
  for (const record of incoming) {
    if (existing?.[record.id]) continue;
    const overlaps = present.some((item) => item.unidadeId === record.unidadeId &&
      item.setorId === record.setorId && item.pessoaTipo === record.pessoaTipo && item.refeicao === record.refeicao &&
      (normalize(item.leito) === normalize(record.leito) || normalize(item.nomeExibicao) === normalize(record.nomeExibicao)));
    if (overlaps) conflicts.push(record);
    else {
      additions.push(record);
      present.push(record);
    }
  }
  return { additions, conflicts };
}

function addToCensus(current, records, now, notifyMeal = undefined) {
  const { additions, conflicts } = classifyAdditions(current, records);
  if (!additions.length) return { result: undefined, conflicts };
  const result = { ...current };
  for (const record of additions) {
    const shouldNotify = record.status === "PENDENTE" && (notifyMeal === undefined || record.refeicao === notifyMeal);
    result[record.id] = shouldNotify ? { ...record, alertaCensoEm: now } : record;
  }
  return { result, conflicts };
}

module.exports = { classifyAdditions, addToCensus };
