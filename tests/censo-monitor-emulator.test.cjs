const { test } = require("node:test");
const assert = require("node:assert/strict");
const { initializeApp, deleteApp } = require("firebase-admin/app");
const { getDatabase } = require("firebase-admin/database");
const { firebaseStore } = require("../scripts/lib/censo-painel");

test("monitor encontra a inclusão, aguarda revisão ou publica sem substituir o atendimento anterior", async (t) => {
  assert.equal(process.env.FIREBASE_DATABASE_EMULATOR_HOST, "127.0.0.1:9105");
  const company = "teste_monitoramento";
  const date = "2026-12-14";
  const id = "a4eb76d1-098f-43aa-87db-eddf3728efbc";
  const app = initializeApp({ projectId: "demo-menugestor-rules",
    databaseURL: "https://demo-menugestor-rules-default-rtdb.firebaseio.com" }, "censo-monitor-teste");
  const db = getDatabase(app);
  t.after(async () => {
    await db.ref().update({ [`empresas/${company}`]: null, [`censoMonitores/${id}`]: null,
      [`integracoesCensoPainel/${company}`]: null, [`censosAlimentaresEmpresas/${company}`]: null });
    await deleteApp(app);
  });

  let spreadsheet = "Leito,Pessoa\n201-1,Pessoa fictícia A";
  let reads = 0;
  const store = firebaseStore({}, { runtimeApp: app, sheetsRequest: async () => {
    reads++;
    return new Response(spreadsheet, { headers: { "content-type": "text/csv" } });
  } });
  const ctx = { company };
  const scope = { unidadeId: "u1", unidadeNome: "Matriz", setorId: "mat", setorNome: "Maternidade",
    pessoaTipo: "PACIENTE", data: date };
  const source = { id, tipo: "google_sheets", gid: 0, nome: "Alojamento teste", spreadsheetId: "ficticio",
    status: "Pronta", version: "versao-1", headerRow: 1, headers: ["Leito", "Pessoa"],
    mapping: { ...scope, columns: { leito: 0, nome: 1 }, defaultMeals: ["Almoço"],
      dietMode: "padrao", defaultDiet: "Geral", endMarker: "Altas", monitor: "revisao" } };
  const monitor = db.ref(`censoMonitores/${id}`);
  const day = db.ref(`censosAlimentaresEmpresas/${company}/${date}`);
  let observed = { date, meal: "Almoço", minute: 700 };
  const clock = () => observed;
  const poll = async () => {
    await monitor.child("dueAt").set(Date.now() - 1);
    await store.checkMonitors(clock, () => assert.fail("Falha na fonte fictícia"));
  };

  await db.ref(`empresas/${company}/unidades/u1`).set({ nome: "Matriz", ativo: true });
  await store.set(ctx, source);
  await poll();
  const { classifyAdditions } = require("../scripts/lib/censo-monitor");
  // Seed the previously approved meal using the same identity format as the importer.
  const { recordsForSource } = require("../scripts/sincronizar-censo");
  const [before] = recordsForSource([["Leito", "Pessoa"], ["201-1", "Pessoa fictícia A"]], {
    ...source, ...scope, empresaId: company, nome: id, usarIdentidadeDaPessoa: true,
    columnIndexes: { leito: 0, nome: 1, dieta: -1 }, defaultMeals: ["Almoço"], defaultDiet: "Geral"
  }, { date });
  await day.set({ [before.id]: { ...before, status: "SERVIDO", servidoEm: 100 } });
  spreadsheet += "\n202-1,Pessoa fictícia B\nAltas,\n203-1,Pessoa que saiu";
  await poll();
  const endingReview = (await monitor.get()).val();
  assert.equal(endingReview?.pending, 1, JSON.stringify(endingReview));
  assert.equal(Object.keys((await day.get()).val()).length, 1);
  source.version = "versao-2";
  source.mapping.monitor = "automatico";
  await store.set(ctx, source);
  await poll();
  const published = (await day.get()).val();
  assert.equal(Object.keys(published).length, 2);
  assert.equal(published[before.id].servidoEm, 100);
  const [added] = classifyAdditions({ [before.id]: published[before.id] }, Object.values(published)).additions;
  assert.equal(added.leito, "202-1");
  assert.equal(added.dieta, "Geral");
  assert.ok(added.alertaCensoEm);
  await poll();
  assert.deepEqual((await day.get()).val(), published);

  const later = recordsForSource([["Leito", "Pessoa"], ["202-1", "Pessoa fictícia B"]], {
    ...source, ...scope, empresaId: company, nome: id, usarIdentidadeDaPessoa: true,
    columnIndexes: { leito: 0, nome: 1, dieta: -1 }, defaultMeals: ["Lanche", "Jantar"], defaultDiet: "Geral"
  }, { date });
  for (const record of later) await day.child(record.id).set(record);
  spreadsheet = "Leito,Pessoa\n201-1,Pessoa fictícia A";
  observed = { date, meal: "Lanche", minute: 900 };
  await poll();
  const afterDeparture = (await day.get()).val();
  assert.equal(afterDeparture[before.id].status, "SERVIDO");
  assert.equal(afterDeparture[before.id].servidoEm, 100);
  assert.deepEqual(afterDeparture[added.id], added);
  for (const record of later) assert.equal(afterDeparture[record.id].status, "SAIU_CENSO");

  const nextDate = "2026-12-15";
  const nextDay = day.parent.child(nextDate);
  source.version = "versao-3";
  source.mapping.monitor = "revisao";
  source.mapping.dailyStart = "05:00";
  await store.set(ctx, source);
  spreadsheet = "Leito,Pessoa\n209-1,Pessoa fictícia do novo dia";
  observed = { date: nextDate, meal: null, minute: 299 };
  const beforeStart = reads;
  await poll();
  assert.equal(reads, beforeStart);
  assert.equal((await monitor.child("waiting").get()).val(), true);
  assert.equal((await nextDay.get()).val(), null);

  observed.minute = 300;
  await poll();
  assert.equal((await monitor.child("checkedDate").get()).val(), nextDate);
  assert.equal((await monitor.child("pending").get()).val(), 1);
  assert.equal((await nextDay.get()).val(), null);

  source.version = "versao-4";
  source.mapping.monitor = "automatico";
  await store.set(ctx, source);
  await poll();
  const newCensus = (await nextDay.get()).val();
  const [newMeal] = Object.values(newCensus);
  assert.equal(Object.keys(newCensus).length, 1);
  assert.equal(newMeal.leito, "209-1");
  assert.equal(newMeal.data, nextDate);
  assert.equal(newMeal.alertaCensoEm, undefined);
  assert.equal((await store.get(ctx, id)).mapping.data, date);
  assert.deepEqual((await day.get()).val(), afterDeparture);
  await poll();
  assert.deepEqual((await nextDay.get()).val(), newCensus);
});

test("copeira completa uma pendência da própria unidade com registro de autoria", async (t) => {
  const { operationalClock } = require("../functions/census-clock");
  const { buildCensusRecords } = require("../scripts/lib/censo-planilha");
  assert.equal(process.env.FIREBASE_DATABASE_EMULATOR_HOST, "127.0.0.1:9105");
  const company = "teste_completude";
  const staff = "copeira_completude";
  const outsider = "copeira_outra_unidade";
  const { date, meal } = operationalClock(Date.now(), "America/Sao_Paulo");
  const app = initializeApp({ projectId: "demo-menugestor-rules",
    databaseURL: "https://demo-menugestor-rules-default-rtdb.firebaseio.com" }, "censo-completude-teste");
  const db = getDatabase(app);
  const day = `censosAlimentaresEmpresas/${company}/${date}`;
  t.after(async () => {
    await db.ref().update({ [day]: null, [`usuarios/${staff}`]: null, [`usuarios/${outsider}`]: null });
    await deleteApp(app);
  });
  const [record] = buildCensusRecords([["Nome", "Leito", "Dieta"], ["Pessoa fictícia", "101-2", ""]], {
    id: "maternidade", nome: "maternidade", tipo: "google_sheets", empresaId: company, unidadeId: "u1",
    setorId: "maternidade", acceptIncomplete: true, defaultMeals: [meal || "Café da manhã"]
  }, { date });
  await db.ref().update({
    [`${day}/${record.id}`]: record,
    [`usuarios/${staff}`]: { empresaId: company, unidadeId: "u1", ativo: true, cargo: "Copeira" },
    [`usuarios/${outsider}`]: { empresaId: company, unidadeId: "u2", ativo: true, cargo: "Copeira" }
  });
  const store = firebaseStore({}, { runtimeApp: app });
  const complete = (uid, email_verified = true) => store.completeData({ auth: { uid, token: { email_verified } },
    data: { data: date, id: record.id, campos: { dieta: "Geral" } } });
  await assert.rejects(complete(staff, false), { status: 401 });
  await assert.rejects(complete(outsider), { status: 403 });
  assert.deepEqual(await complete(staff), { pendente: false });
  const updated = (await db.ref(`${day}/${record.id}`).get()).val();
  assert.equal(updated.complementoCenso.uid, staff);
  assert.equal(updated.nomeExibicao, record.nomeExibicao);
  assert.equal(updated.status, "PENDENTE");
  assert.equal(updated.dieta, "Geral");
});
