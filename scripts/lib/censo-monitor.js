const { normalize } = require("./censo-planilha");
const { upcomingMeal, currentOrFutureMeal } = require("../../functions/census-clock");

const inactive = new Set(["ALTA", "CANCELADO", "TRANSFERIDO", "SAIU_CENSO"]);

function personIdentity(record) {
  return record.chaveOrigem?.slice(0, -(record.refeicao.length + 1));
}

function classifyAdditions(existing, incoming, clock) {
  const present = Object.values(existing || {}).filter((item) => !inactive.has(item.status));
  const additions = [];
  const conflicts = [];
  for (const record of incoming) {
    if (!upcomingMeal(record.refeicao, clock)) continue;
    const previous = existing?.[record.id];
    if (previous && previous.status !== "SAIU_CENSO") continue;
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

function leavingCensus(current, sourceId, people, clock) {
  if (!people || !sourceId) return [];
  return Object.values(current || {}).filter((record) => record.fonteId === sourceId && record.status === "PENDENTE"
    && personIdentity(record) && !people.has(personIdentity(record)) && currentOrFutureMeal(record.refeicao, clock));
}

function markWithdrawals(result, withdrawals, now) {
  for (const record of withdrawals) {
    result[record.id] = { ...record, status: "SAIU_CENSO", sincronizadoEm: now,
      observacaoOperacional: "Saiu da lista da fonte" };
  }
}

function addToCensus(current, records, now, notifyMeal = undefined, scope = {}) {
  const withdrawals = leavingCensus(current, scope.sourceId, scope.people, scope.clock);
  const result = { ...current };
  markWithdrawals(result, withdrawals, now);
  const { additions, conflicts } = classifyAdditions(result, records, scope.clock);
  if (!additions.length && !withdrawals.length) return { result: undefined, conflicts };
  for (const record of additions) {
    const shouldNotify = !current?.[record.id] && record.status === "PENDENTE" &&
      (notifyMeal === undefined || record.refeicao === notifyMeal);
    result[record.id] = shouldNotify ? { ...record, alertaCensoEm: now } : record;
  }
  return { result, conflicts };
}

module.exports = { classifyAdditions, addToCensus, personIdentity, leavingCensus, markWithdrawals };
