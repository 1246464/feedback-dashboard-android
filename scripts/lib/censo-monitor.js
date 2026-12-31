const { normalize, censusValue, censusFields, withCensusCompleteness } = require("./censo-planilha");
const { upcomingMeal, currentOrFutureMeal } = require("../../functions/census-clock");

const inactive = new Set(["ALTA", "CANCELADO", "TRANSFERIDO", "SAIU_CENSO"]);

function personIdentity(record) {
  return record.chaveOrigem?.slice(0, -(record.refeicao.length + 1));
}

const actionable = new Set(["PENDENTE", "DADOS_PENDENTES"]);
const monitored = new Set([...actionable, "SUSPENSO"]);
const samePlace = (a, b) => a.unidadeId === b.unidadeId && a.setorId === b.setorId &&
  a.pessoaTipo === b.pessoaTipo && a.refeicao === b.refeicao;
const sameField = (a, b, key) => Boolean(censusValue(a[key]) && normalize(a[key]) === normalize(b[key]));

function observeComplements(existing, incoming, people) {
  const known = Object.values(existing || {}).filter((record) => record.complementoCenso);
  const observed = new Set(people || []);
  const records = incoming.map((record) => {
    const matches = known.filter((item) => item.fonteId === record.fonteId && samePlace(item, record) &&
      sameField(record, item, "nomeExibicao") && sameField(record, item, "leito"));
    const current = existing?.[record.id] || (matches.length === 1 ? matches[0] : null);
    if (!current?.complementoCenso) return record;
    observed.add(personIdentity(current));
    const filled = Object.fromEntries(Object.entries(current.complementoCenso.campos || {})
      .filter(([field, value]) => censusFields.includes(field) && censusValue(value) && !censusValue(record[field])));
    return withCensusCompleteness({ ...record, ...filled, id: current.id, chaveOrigem: current.chaveOrigem,
      complementoCenso: current.complementoCenso });
  });
  return { records, people: observed };
}

function applyCensusCompletion(existing, id, fields, uid, now, clock, authorize) {
  const target = existing?.[id];
  if (!target || !authorize(target)) throw Object.assign(new Error("Atendimento não encontrado na sua unidade."), { status: 403 });
  if (target.status !== "DADOS_PENDENTES" || !currentOrFutureMeal(target.refeicao, clock)) {
    throw Object.assign(new Error("Esta pendência já mudou. Reabra a fila do censo."), { status: 409 });
  }
  if (Object.keys(fields).some((field) => censusValue(target[field]))) {
    throw Object.assign(new Error("Um dos campos já foi preenchido. Reabra a pendência."), { status: 409 });
  }
  const person = personIdentity(target);
  if (!person) throw Object.assign(new Error("Esta pendência não tem associação com a fonte."), { status: 409 });
  const result = { ...existing };
  let changes = 0;
  for (const record of Object.values(existing)) {
    if (record.fonteId !== target.fonteId || record.unidadeId !== target.unidadeId ||
        record.pessoaTipo !== target.pessoaTipo || record.status !== "DADOS_PENDENTES" ||
        personIdentity(record) !== person || !currentOrFutureMeal(record.refeicao, clock)) continue;
    const supplied = Object.fromEntries(Object.entries(fields).filter(([key]) => !censusValue(record[key])));
    if (!Object.keys(supplied).length) continue;
    const updated = withCensusCompleteness({ ...record, ...supplied, complementoCenso: { uid, em: now,
      campos: { ...record.complementoCenso?.campos, ...supplied } } });
    if (Object.values(existing).some((other) => other.id !== record.id && !inactive.has(other.status) &&
        samePlace(updated, other) && sameField(updated, other, "nomeExibicao") && sameField(updated, other, "leito"))) {
      throw Object.assign(new Error("Já existe um atendimento com estes dados. Peça a revisão do gestor."), { status: 409 });
    }
    result[record.id] = updated;
    changes++;
  }
  if (!changes) throw Object.assign(new Error("Os campos informados já foram preenchidos."), { status: 409 });
  return result;
}

function classifyAdditions(existing, incoming, clock) {
  const present = Object.values(existing || {}).filter((item) => !inactive.has(item.status));
  const additions = [];
  const conflicts = [];
  for (const record of incoming) {
    if (!upcomingMeal(record.refeicao, clock)) continue;
    const previous = existing?.[record.id];
    if (previous && previous.status !== "SAIU_CENSO") continue;
    const overlaps = present.some((item) => samePlace(item, record) &&
      (sameField(item, record, "leito") || sameField(item, record, "nomeExibicao")));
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
  return Object.values(current || {}).filter((record) => record.fonteId === sourceId && monitored.has(record.status)
    && personIdentity(record) && !people.has(personIdentity(record)) && currentOrFutureMeal(record.refeicao, clock));
}

function markWithdrawals(result, withdrawals, now) {
  for (const record of withdrawals) {
    result[record.id] = { ...record, status: "SAIU_CENSO", sincronizadoEm: now,
      observacaoOperacional: "Saiu da lista da fonte" };
  }
}

function addToCensus(current, records, now, notifyMeal = undefined, scope = {}) {
  const observed = observeComplements(current, records, scope.people);
  const withdrawals = leavingCensus(current, scope.sourceId, observed.people, scope.clock);
  const result = { ...current };
  markWithdrawals(result, withdrawals, now);
  let changed = false;
  for (const record of observed.records) {
    const previous = result[record.id];
    if (!monitored.has(previous?.status) || !monitored.has(record.status)
        || previous.fonteId !== record.fonteId || !currentOrFutureMeal(record.refeicao, scope.clock)) continue;
    // Older mappings may keep the same ID when a different person takes the bed.
    const sameOriginId = sameField(record, previous, "identificadorOrigem");
    if (!sameOriginId && censusValue(record.nomeExibicao) && censusValue(previous.nomeExibicao)
        && !sameField(record, previous, "nomeExibicao")) continue;
    if (previous.status === record.status && censusFields.every((field) => previous[field] === record[field])) continue;
    result[record.id] = { ...previous, ...record };
    changed = true;
  }
  const { additions, conflicts } = classifyAdditions(result, observed.records, scope.clock);
  if (!changed && !additions.length && !withdrawals.length) return { result: undefined, conflicts };
  for (const record of additions) {
    const shouldNotify = !current?.[record.id] && record.status === "PENDENTE" &&
      (notifyMeal === undefined || record.refeicao === notifyMeal);
    result[record.id] = shouldNotify ? { ...record, alertaCensoEm: now } : record;
  }
  return { result, conflicts };
}

module.exports = { classifyAdditions, addToCensus, personIdentity, leavingCensus, markWithdrawals, observeComplements, applyCensusCompletion };
