const { describe, test } = require("node:test");
const assert = require("node:assert/strict");
const { buildCensusRecords, reconcileCensus } = require("../scripts/lib/censo-planilha");

const source = {
  id: "ps_central", nome: "PS Central", empresaId: "empresa_a", unidadeId: "unidade_a",
  unidadeNome: "Unidade A", setorId: "ps", setorNome: "PS Central", pessoaTipo: "PACIENTE"
};

describe("normalização do censo vindo de planilha", () => {
  test("gera uma linha por pessoa e refeição marcada", () => {
    const values = [
      ["Leito", "Nome completo", "ID", "Dieta", "Almoço", "Jantar"],
      ["101", "Paciente de Teste", "P-1", "Geral", "X", "X"]
    ];
    const records = buildCensusRecords(values, source, { date: "2026-08-31", syncTime: 1000 });
    assert.equal(records.length, 2);
    assert.deepEqual(records.map((item) => item.refeicao), ["Almoço", "Jantar"]);
    assert.ok(records.every((item) => item.status === "PENDENTE"));
  });

  test("não copia colunas não autorizadas nem assinatura", () => {
    const values = [
      ["Leito", "Nome", "Dieta", "Almoço", "Diagnóstico", "Assinatura"],
      ["102", "Paciente Seguro", "HAS", "S", "texto clínico", "imagem-assinatura"]
    ];
    const [record] = buildCensusRecords(values, source, { date: "2026-08-31", syncTime: 1000 });
    assert.equal(record.nomeExibicao, "Paciente Seguro");
    assert.equal(record.diagnostico, undefined);
    assert.equal(record.assinatura, undefined);
  });

  test("marca jejum ou dieta suspensa sem colocar na fila pendente", () => {
    const values = [
      ["Leito", "Nome", "Dieta", "Almoço"],
      ["103", "Paciente Suspenso", "Jejum", "X"]
    ];
    const [record] = buildCensusRecords(values, source, { date: "2026-08-31", syncTime: 1000 });
    assert.equal(record.status, "SUSPENSO");
  });

  test("mantém identificador estável entre sincronizações", () => {
    const values = [["Leito", "Nome", "Dieta", "Almoço"], ["104", "Paciente Estável", "Geral", "X"]];
    const first = buildCensusRecords(values, source, { date: "2026-08-31", syncTime: 1000 })[0];
    const second = buildCensusRecords(values, source, { date: "2026-08-31", syncTime: 2000 })[0];
    assert.equal(first.id, second.id);
  });

  test("preserva serviço registrado e marca ausência posterior como alta", () => {
    const existing = {
      servido: { id: "servido", origem: "GOOGLE_SHEETS", status: "SERVIDO", servidoPor: "copeira", servidoEm: 1500 },
      ausente: { id: "ausente", origem: "GOOGLE_SHEETS", status: "PENDENTE", nomeExibicao: "Alta" }
    };
    const result = reconcileCensus(existing, [{ id: "servido", origem: "GOOGLE_SHEETS", status: "PENDENTE" }], 2000);
    assert.equal(result.servido.status, "SERVIDO");
    assert.equal(result.servido.servidoPor, "copeira");
    assert.equal(result.ausente.status, "ALTA");
  });

  test("preserva auditoria de servido e não servido na próxima sincronização", () => {
    const incoming = buildCensusRecords([
      ["Leito", "Nome", "Dieta", "Almoço"],
      ["8", "Pessoa teste", "Geral", "X"]
    ], source, { date: "2026-08-28", syncTime: 1000 });
    const served = {
      ...incoming[0],
      status: "SERVIDO",
      atualizadoPor: "copeira_1",
      atualizadoEm: 1100,
      servidoPor: "copeira_1",
      servidoPorNome: "Equipe A",
      servidoEm: 1100
    };
    const nextServed = reconcileCensus({ [served.id]: served }, incoming, 1200)[served.id];
    assert.equal(nextServed.servidoPorNome, "Equipe A");

    const notServed = {
      ...incoming[0],
      status: "NAO_SERVIDO",
      atualizadoPor: "copeira_2",
      atualizadoEm: 1300,
      motivoNaoServido: "Paciente em exame",
      naoServidoPorNome: "Equipe B"
    };
    const nextNotServed = reconcileCensus({ [notServed.id]: notServed }, incoming, 1400)[notServed.id];
    assert.equal(nextNotServed.motivoNaoServido, "Paciente em exame");
    assert.equal(nextNotServed.naoServidoPorNome, "Equipe B");
  });
});

test("monitoramento insere apenas novidades e preserva entregas e leitos em conflito", () => {
  const { addToCensus, classifyAdditions } = require("../scripts/lib/censo-monitor");
  const existing = { servido: { id: "servido", unidadeId: "u1", setorId: "mat", pessoaTipo: "PACIENTE",
    refeicao: "Almoço", leito: "101", nomeExibicao: "Pessoa A", status: "SERVIDO", servidoEm: 123, dieta: "Pastosa" } };
  const record = { ...existing.servido, id: "novo", leito: "102", nomeExibicao: "Pessoa B", status: "PENDENTE" };
  const collision = { ...record, id: "colisao", leito: "101", nomeExibicao: "Pessoa C" };
  const { result, conflicts } = addToCensus(existing, [record, collision], 5000);
  assert.deepEqual(result.servido, existing.servido);
  assert.deepEqual(conflicts.map(({ id }) => id), ["colisao"]);
  assert.equal(result.novo.alertaCensoEm, 5000);
  assert.equal(addToCensus(result, [record], 6000).result, undefined);
  assert.equal(classifyAdditions(existing, [record]).additions.length, 1);
  assert.equal(existing.novo, undefined);
});

test("saída durante o almoço retira o paciente das próximas filas e preserva o almoço servido", () => {
  const { operationalClock } = require("../functions/census-clock");
  const { addToCensus } = require("../scripts/lib/censo-monitor");
  const rows = [["Leito", "Pessoa", "Dieta"], ["101-1", "Pessoa A", "Geral"]];
  const records = buildCensusRecords(rows, { ...source, columns: { nome: ["Pessoa"] },
    defaultMeals: ["Almoço", "Lanche", "Jantar", "Ceia"] });
  records[0].status = "SERVIDO";
  records[0].servidoEm = 250;
  const original = Object.fromEntries(records.map((record) => [record.id, record]));
  const now = Date.parse("2026-12-14T17:25:00Z");
  const clock = operationalClock(now, "America/Sao_Paulo");
  const result = addToCensus(original, [], now, clock.meal, { sourceId: source.id, people: new Set(), clock }).result;
  assert.deepEqual(result[records[0].id], records[0]);
  for (const record of records.slice(1)) assert.equal(result[record.id].status, "SAIU_CENSO");
  assert.equal(addToCensus(result, [], now + 120000, clock.meal, { sourceId: source.id, people: new Set(), clock }).result, undefined);
});

test("completar a dieta é restrito à pendência e o valor resiste à releitura", () => {
  const { addToCensus, applyCensusCompletion, observeComplements } = require("../scripts/lib/censo-monitor");
  const scope = { ...source, acceptIncomplete: true,
    columns: { nome: ["Pessoa"] }, defaultMeals: ["Almoço", "Jantar"] };
  const rows = [["Leito", "Pessoa", "Dieta"], ["101", "Pessoa A", ""]];
  const [first, later] = buildCensusRecords(rows, scope);
  const current = { [first.id]: first, [later.id]: later };
  assert.equal(first.status, "DADOS_PENDENTES");
  assert.throws(() => applyCensusCompletion(current, first.id, { dieta: "Geral" }, "atende", 10, null, () => false),
    { status: 403 });
  assert.throws(() => applyCensusCompletion(current, first.id, { leito: "999" }, "atende", 10, null, () => true),
    { status: 409 });
  const filled = applyCensusCompletion(current, first.id, { dieta: "Jejum absoluto" }, "atende", 10, null, () => true);
  assert.equal(filled[first.id].status, "SUSPENSO");
  assert.equal(filled[later.id].dieta, "Jejum absoluto");
  const observed = observeComplements(filled, [first, later]);
  assert.ok(observed.records.every((record) => record.dieta === "Jejum absoluto" && record.status === "SUSPENSO"));
  assert.equal(addToCensus(filled, [first, later], 20).result, undefined);
});

test("a planilha completada encontra a pendência já corrigida sem duplicar a pessoa", () => {
  const { addToCensus, applyCensusCompletion, personIdentity } = require("../scripts/lib/censo-monitor");
  const scope = { ...source, tipo: "google_sheets", usarIdentidadeDaPessoa: true, acceptIncomplete: true,
    defaultMeals: ["Almoço"], columns: { nome: ["Pessoa"] } };
  const [pending] = buildCensusRecords([["Pessoa", "Leito", "Dieta"], ["", "101-1", "Geral"]], scope);
  const fixed = applyCensusCompletion({ [pending.id]: pending }, pending.id, { nomeExibicao: "Pessoa A" }, "copeira", 10, null, () => true);
  const [updated] = buildCensusRecords([["Pessoa", "Leito", "Dieta"], ["Pessoa A", "101-1", "Geral"]], scope);
  assert.notEqual(pending.id, updated.id);
  const sync = addToCensus(fixed, [updated], 20, "Almoço", {
    sourceId: scope.id, people: new Set([personIdentity(updated)])
  });
  assert.equal(sync.result, undefined);
  assert.deepEqual(sync.conflicts, []);
});

test("monitor atualiza dieta, suspende e reabre somente as refeições em aberto", () => {
  const { addToCensus, personIdentity } = require("../scripts/lib/censo-monitor");
  const mapping = { ...source, tipo: "google_sheets", usarIdentidadeDaPessoa: true, acceptIncomplete: true,
    defaultMeals: ["Café da manhã", "Almoço", "Lanche", "Jantar"] };
  const mealsFor = (diet, syncTime) => buildCensusRecords([
    ["Leito", "Nome", "Dieta"], ["101-1", "Paciente fictício", diet]
  ], mapping, { date: "2026-08-31", syncTime });
  const [breakfast, lunch, snack, dinner] = mealsFor("Geral", 100);
  const served = { ...lunch, status: "SERVIDO", servidoEm: 150, servidoPor: "copeira_teste" };
  let current = { [breakfast.id]: breakfast, [lunch.id]: served, [snack.id]: snack, [dinner.id]: dinner };
  const scope = { sourceId: source.id, people: new Set([personIdentity(lunch)]), clock: { minute: 905, meal: "Lanche" } };

  current = addToCensus(current, mealsFor("Pastosa", 200), 200, "Lanche", scope).result;
  assert.deepEqual(current[breakfast.id], breakfast);
  assert.deepEqual(current[lunch.id], served);
  assert.equal(current[snack.id].dieta, "Pastosa");
  assert.equal(current[dinner.id].dieta, "Pastosa");

  current = addToCensus(current, mealsFor("Jejum", 300), 300, "Lanche", scope).result;
  assert.equal(current[snack.id].status, "SUSPENSO");
  assert.equal(current[dinner.id].status, "SUSPENSO");
  assert.equal(addToCensus(current, mealsFor("Jejum", 301), 301, "Lanche", scope).result, undefined);

  current = addToCensus(current, mealsFor("Geral", 400), 400, "Lanche", scope).result;
  assert.equal(current[snack.id].status, "PENDENTE");
  assert.equal(current[dinner.id].status, "PENDENTE");
  assert.deepEqual(current[lunch.id], served);
});
