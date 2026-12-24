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

test("envia dados sem conteúdo pessoal e ignora a repetição de evento concluído", async () => {
  const devices = {
    a: { uid: "one", token: "token-unidade-um", sequence: 1 },
    b: { uid: "two", token: "token-unidade-dois", sequence: 1 }
  };
  let receipt;
  let sent;
  const db = { ref(path) {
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
});
