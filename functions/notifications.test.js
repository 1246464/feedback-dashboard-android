const assert = require("node:assert/strict");
const { test } = require("node:test");
const { accepts, shift, createNotificationService } = require("./notifications");

const cook = { ativo: true, empresaId: "acme", unidadeId: "u1", cargo: "Cozinheiro", horario: "18:00-06:00", uid: "one" };

test("reserva notifica a equipe da unidade e respeita bloqueios", () => {
  const notice = { kind: "reserva", unit: "u1", exceptUid: "responsavel" };
  assert.equal(accepts(cook, "acme", notice), true);
  assert.equal(accepts(cook, "other", notice), false);
  assert.equal(accepts({ ...cook, unidadeId: "u2" }, "acme", notice), false);
  assert.equal(accepts({ ...cook, permissoes: { notificacoes: false } }, "acme", notice), false);
  assert.equal(accepts({ ...cook, permissoes: { reservas: false } }, "acme", notice), false);
  assert.equal(accepts({ ...cook, ativo: false }, "acme", notice), false);
  assert.equal(accepts({ ...cook, uid: "responsavel" }, "acme", notice), false);
});

test("cardápio e passagem são filtrados pelo horário, plantão e destinatário", () => {
  assert.equal(shift("Cozinha"), null);
  assert.equal(shift("Almoço"), "tarde");
  assert.equal(accepts(cook, "acme", { kind: "cardapio", shift: "tarde" }), false);
  assert.equal(accepts(cook, "acme", { kind: "cardapio", shift: "noite" }), true);
  const duty = { kind: "passagem", unit: "u1", duty: "a", recipientUid: "one" };
  assert.equal(accepts({ ...cook, plantao: "Plantão A" }, "acme", duty), true);
  assert.equal(accepts({ ...cook, plantao: "Plantão B" }, "acme", duty), false);
  assert.equal(accepts({ ...cook, plantao: "Plantão A", uid: "two" }, "acme", duty), false);
});

test("cardápio respeita a escala publicada para a data e a jornada 5x2", () => {
  const menu = { kind: "cardapio", shift: "tarde", date: "2026-12-13",
    reference: { data: "2026-12-13", plantao: "B" } };
  const profile = { ...cook, horario: "06:00-18:00", plantao: "Plantão B" };
  assert.equal(accepts(profile, "acme", menu), true);
  assert.equal(accepts(profile, "acme", { ...menu, date: "2026-12-14" }), false);
  assert.equal(accepts(profile, "acme", { ...menu, date: "2026-12-15" }), true);
  assert.equal(accepts(profile, "acme", { ...menu, reference: null }), false);
  const weekday = { ...profile, horario: "07:00-17:00" };
  assert.equal(accepts(weekday, "acme", menu), false);
  assert.equal(accepts(weekday, "acme", { ...menu, date: "2026-12-14" }), true);
});

test("o registro atrasado da conta anterior não sobrescreve o aparelho", async () => {
  let stored;
  const db = { ref: () => ({ transaction: async fn => {
    const result = fn(stored);
    if (result !== undefined) stored = result;
  } }) };
  const accounts = { actor: async r => ({ uid: r.auth.uid, empresaId: "acme" }) };
  const push = createNotificationService(db, {}, accounts);
  const installation = "5a3eae45-56d9-4104-8b76-912abf7d4db6";
  const request = (uid, sequence, token) => ({ auth: { uid, token: { email_verified: true } }, data: { installation, sequence, token } });
  await push.register(request("new", 3, "simulated-notification-token"));
  await push.register(request("old", 2, "simulated-notification-token"));
  await push.register(request("old", 4, null));
  assert.equal(stored.uid, "new");
  await push.register(request("new", 5, null));
  assert.deepEqual(stored, { sequence: 5 });
});

function inboxMock(entries, path) {
  return {
    async transaction(update) {
      const next = update(entries.get(path) ?? null);
      if (next !== undefined) entries.set(path, next);
    }
  };
}

test("envia dados sem conteúdo pessoal e ignora a repetição de evento concluído", async () => {
  const devices = {
    a: { uid: "one", token: "token-unidade-um", sequence: 1 },
    b: { uid: "two", token: "token-unidade-dois", sequence: 1 }
  };
  const inbox = new Map();
  let receipt;
  let sent;
  const db = { ref(path) {
    if (path.startsWith("assinaturasMenuGestor/")) return { get: async () => ({ val: () => null }) };
    if (path.startsWith("notificationInbox/")) return inboxMock(inbox, path);
    if (path === "pushDevices") return {
      orderByChild: () => ({ equalTo: () => ({ get: async () => ({ val: () => devices }) }) })
    };
    if (path.startsWith("usuarios/")) return {
      get: async () => ({ val: () => path.endsWith("/one") ? cook : { ...cook, unidadeId: "u2" } })
    };
    return {
      transaction: async fn => {
        const value = fn(receipt);
        if (value !== undefined) receipt = value;
        return { committed: value !== undefined, snapshot: { val: () => receipt } };
      },
      set: async value => { receipt = value; }
    };
  } };
  const messaging = { sendEach: async deliveries => {
    assert.equal(sent, undefined);
    sent = deliveries;
    return { responses: deliveries.map(() => ({ success: true })) };
  } };
  const service = createNotificationService(db, messaging, {});
  const event = { id: "demo-reserva", time: new Date().toISOString(), params: { empresaId: "acme" } };
  const notice = { kind: "reserva", unit: "u1", title: "Nova reserva", body: "Consulte o aplicativo." };
  await service.send(event, notice);
  await service.send(event, notice);
  assert.deepEqual(sent.map(message => message.token), [devices.a.token]);
  assert.equal(sent[0].data.targetUid, "one");
  assert.equal(sent[0].notification, undefined);
  assert.equal(receipt.status, "ENVIADO");
  assert.deepEqual([...inbox], [[`notificationInbox/one/acme/${sent[0].data.eventId}`,
    { tipo: "reserva", titulo: "Nova reserva", mensagem: "Consulte o aplicativo.", criadaEm: Date.parse(event.time) }]]);
});

test("censo só notifica a copeira do setor, unidade, refeição e horário de trabalho", () => {
  const notice = { kind: "censo", unit: "u1", sector: "internacao", date: "2026-12-14", meal: "Almoço",
    now: Date.parse("2026-12-14T15:50:00Z"), zone: "America/Sao_Paulo",
    reference: { data: "2026-12-14", plantao: "A" } };
  const staff = { ...cook, cargo: "COPEIRA", setor: "Internação", horario: "06:00-18:00", plantao: "A" };
  assert.equal(accepts(staff, "acme", notice), true);
  for (const changes of [{ plantao: "B" }, { horario: "18:00-06:00" }, { unidadeId: "u2" },
    { setor: "Emergência" }, { setor: "" }, { cargo: "cozinheiro" }, { permissoes: { censoAlimentar: false } }]) {
    assert.equal(accepts({ ...staff, ...changes }, "acme", notice), false);
  }
  assert.equal(accepts(staff, "acme", { ...notice, meal: "Jantar" }), false);
  assert.equal(accepts(staff, "acme", { ...notice, duty: "Plantão B" }), false);
  assert.equal(accepts(staff, "acme", { ...notice, reference: null }), false);
  assert.equal(accepts(staff, "acme", { ...notice, now: Date.parse("2026-12-14T21:00:00Z"), meal: "Jantar" }), false);
  const five = { ...staff, cargo: "COPEIRA_5X2", horario: "07:00-17:00", plantao: "N/A" };
  assert.equal(accepts(five, "acme", notice), true);
  assert.equal(accepts(five, "acme", { ...notice, date: "2026-12-13", now: Date.parse("2026-12-13T15:50:00Z") }), false);
  const night = { ...staff, cargo: "COPEIRO_NOTURNO", horario: "18:00-06:00" };
  assert.equal(accepts(night, "acme", { ...notice, meal: "Jantar", now: Date.parse("2026-12-14T22:00:00Z") }), true);
  assert.equal(accepts(night, "acme", { ...notice, date: "2026-12-15", meal: "Café da manhã", now: Date.parse("2026-12-15T07:00:00Z") }), false);
});

test("envio do censo usa apenas o aparelho em serviço e não duplica a mesma atualização", async (t) => {
  const now = Date.parse("2026-12-14T20:59:57Z");
  t.mock.method(Date, "now", () => now);
  const day = { ...cook, cargo: "COPEIRA", setor: "Maternidade", horario: "06:00-18:00", plantao: "A" };
  const profiles = { day, night: { ...day, horario: "18:00-06:00" }, wrongSector: { ...day, setor: "Emergência" } };
  const devices = Object.fromEntries(Object.keys(profiles).map((uid) => [uid, { uid, token: uid }]));
  const inbox = new Map();
  let receipt;
  const sent = [];
  const db = { ref(path) {
    if (path.startsWith("assinaturasMenuGestor/")) return { get: async () => ({ val: () => null }) };
    if (path.startsWith("notificationInbox/")) return inboxMock(inbox, path);
    if (path === "pushDevices") return {
      orderByChild: () => ({ equalTo: () => ({ get: async () => ({ val: () => devices }) }) })
    };
    if (path.startsWith("usuarios/")) return { get: async () => ({ val: () => profiles[path.split("/")[1]] }) };
    return {
      transaction: async (update) => {
        const next = update(receipt);
        if (next !== undefined) receipt = next;
        return { committed: next !== undefined, snapshot: { val: () => receipt } };
      },
      set: async (value) => { receipt = value; }
    };
  } };
  const service = createNotificationService(db, { sendEach: async (batch) => {
    sent.push(...batch);
    return { responses: batch.map(() => ({ success: true })) };
  } }, {});
  const event = { id: "admissao-ficticia", time: new Date(now).toISOString(), params: { empresaId: "acme" } };
  const alert = { kind: "censo", unit: "u1", sector: "maternidade", date: "2026-12-14", meal: "Lanche",
    reference: { data: "2026-12-14", plantao: "A" }, title: "Censo", body: "Confira o aplicativo." };
  await service.send(event, alert);
  await service.send(event, alert);
  assert.deepEqual(sent.map((message) => [message.token, message.android.ttl]), [["day", 3000]]);
  assert.deepEqual(Object.keys(sent[0].data).sort(), ["empresaId", "eventId", "mensagem", "targetUid", "tipo", "titulo"]);
});

test("histórico permanece único por conta em dois aparelhos e preserva leitura após falha de FCM", async () => {
  const inbox = new Map();
  const devices = {
    a: { uid: "one", token: "token-telefone" },
    b: { uid: "one", token: "token-tablet" }
  };
  let receipt;
  let sends = 0;
  const db = { ref(path) {
    if (path.startsWith("assinaturasMenuGestor/")) return { get: async () => ({ val: () => null }) };
    if (path.startsWith("notificationInbox/")) return inboxMock(inbox, path);
    if (path === "pushDevices") return {
      orderByChild: () => ({ equalTo: () => ({ get: async () => ({ val: () => devices }) }) })
    };
    if (path === "usuarios/one") return { get: async () => ({ val: () => cook }) };
    return {
      async transaction(update) {
        receipt = update(receipt);
        return { committed: true };
      },
      async set(value) { receipt = value; },
      async remove() { receipt = null; }
    };
  } };
  const messaging = { sendEach: async messages => {
    sends++;
    assert.equal(messages.length, 2);
    return { responses: messages.map(() => sends === 1
      ? { success: false, error: { code: "messaging/server-unavailable" } } : { success: true }) };
  } };
  const service = createNotificationService(db, messaging, {});
  const event = { id: "reserva-repetida", time: new Date().toISOString(), params: { empresaId: "acme" } };
  const notice = { kind: "reserva", unit: "u1", title: "Nova reserva", body: "Consulte o aplicativo." };
  await assert.rejects(service.send(event, notice), /Falha transitória/);
  assert.equal(inbox.size, 1);
  const entry = [...inbox.values()][0];
  entry.lida = true;
  await service.send(event, notice);
  assert.equal(inbox.size, 1);
  assert.equal([...inbox.values()][0].lida, true);
  assert.equal(sends, 2);
});

test("extra aprovado só avisa copeiragem da unidade e do plantão que cobre a refeição", () => {
  const lunch = { kind: "refeicao", status: "APROVADA", unit: "u1", duty: "Plantão A",
    meal: "Almoço", serviceDate: "2026-12-14" };
  const day = { ...cook, cargo: "Copeira", plantao: "A", horario: "06:00-18:00" };
  const night = { ...day, cargo: "COPEIRO_NOTURNO", horario: "18:00-06:00" };
  assert.equal(accepts(day, "acme", lunch), true);
  assert.equal(accepts(night, "acme", { ...lunch, meal: "Jantar" }), true);
  for (const changes of [
    { plantao: "Plantão B" },
    { horario: "18:00-06:00" },
    { unidadeId: "u2", unidadesAcesso: { u1: true } },
    { empresaId: "outra" },
    { cargo: "Gerente", tipo: "admin" },
    { cargo: "Cozinheiro", permissoes: { solicitacoesRefeicaoAtender: true } },
    { permissoes: { solicitacoesRefeicaoAtender: false } }
  ]) assert.equal(accepts({ ...day, ...changes }, "acme", lunch), false, JSON.stringify(changes));
  assert.equal(accepts(day, "acme", { ...lunch, meal: "Jantar" }), false);
  assert.equal(accepts(day, "acme", { ...lunch, duty: "Não informado" }), false);

  const five = { ...day, cargo: "Copeira (5x2)", horario: "07:00-17:00", plantao: "N/A" };
  assert.equal(accepts(five, "acme", { ...lunch, duty: "5x2" }), true);
  assert.equal(accepts(five, "acme", { ...lunch, duty: "5x2", serviceDate: "2026-12-13" }), false);
  assert.equal(accepts(day, "acme", { ...lunch, duty: "5x2" }), false);
  const hours = { ...lunch, duty: "06:00-18:00", reference: { data: "2026-12-14", plantao: "A" } };
  assert.equal(accepts(day, "acme", hours), true);
  assert.equal(accepts(day, "acme", { ...hours, reference: null }), false);
  assert.equal(accepts({ ...day, plantao: "B" }, "acme", hours), false);
  assert.equal(accepts({ ...day, plantao: "B" }, "acme", { ...hours, serviceDate: "2026-12-15" }), true);
});

test("pedido pendente segue para aprovação clínica, mesmo sem identificar o plantão de atendimento", () => {
  const pending = { kind: "refeicao", status: "PENDENTE_APROVACAO", unit: "u1" };
  const doctor = { ...cook, cargo: "Médico" };
  assert.equal(accepts(doctor, "acme", pending), true);
  assert.equal(accepts({ ...doctor, unidadeId: "u2" }, "acme", pending), false);
  assert.equal(accepts({ ...cook, cargo: "Copeira" }, "acme", pending), false);
});

test("aviso de refeição extra fica no histórico e no aparelho apenas da copeira selecionada", async () => {
  const day = { ...cook, cargo: "COPEIRA", horario: "06:00-18:00", plantao: "A" };
  const profiles = {
    a: day,
    b: { ...day, plantao: "B" },
    noite: { ...day, horario: "18:00-06:00" },
    filial: { ...day, unidadeId: "u2" },
    gerente: { ...day, cargo: "Gerente", tipo: "admin" }
  };
  const devices = Object.fromEntries(Object.keys(profiles).map(uid => [uid, { uid, token: uid }]));
  const inbox = new Map();
  const sent = [];
  const receipts = new Map();
  const db = { ref(path) {
    if (path.startsWith("assinaturasMenuGestor/")) return { get: async () => ({ val: () => null }) };
    if (path.startsWith("notificationInbox/")) return inboxMock(inbox, path);
    if (path === "pushDevices") return {
      orderByChild: () => ({ equalTo: () => ({ get: async () => ({ val: () => devices }) }) })
    };
    if (path.startsWith("usuarios/")) return { get: async () => ({ val: () => profiles[path.split("/")[1]] }) };
    return {
      async transaction(update) {
        const value = update(receipts.get(path));
        if (value !== undefined) receipts.set(path, value);
        return { committed: value !== undefined, snapshot: { val: () => receipts.get(path) } };
      },
      async set(value) { receipts.set(path, value); }
    };
  } };
  const service = createNotificationService(db, { sendEach: async batch => {
    sent.push(...batch);
    return { responses: batch.map(() => ({ success: true })) };
  } }, {});
  const alert = { kind: "refeicao", unit: "u1", status: "APROVADA", duty: "A",
    serviceDate: "2026-12-14", meal: "Almoço", title: "Solicitação de refeição", body: "Consulte o aplicativo." };
  const event = id => ({ id, time: new Date().toISOString(), params: { empresaId: "acme" } });
  await service.send(event("extra-a"), alert);
  await service.send(event("extra-sem-plantao"), { ...alert, duty: "Não informado" });
  assert.deepEqual(sent.map(message => message.token), ["a"]);
  assert.deepEqual([...inbox.keys()], [`notificationInbox/a/acme/${sent[0].data.eventId}`]);
});
