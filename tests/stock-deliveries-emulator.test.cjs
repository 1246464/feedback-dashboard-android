const { test } = require("node:test");
const assert = require("node:assert/strict");
const { initializeApp, deleteApp } = require("firebase-admin/app");
const { getDatabase } = require("firebase-admin/database");
const { createDeliveryStockService } = require("../functions/stock-deliveries");

test("entrega grava saldo, movimento e confirmação juntos e aceita reenvio seguro", async (t) => {
  assert.equal(process.env.FIREBASE_DATABASE_EMULATOR_HOST, "127.0.0.1:9105");
  const company = "estoque_entregas_teste";
  const uid = "estoquista_teste";
  const app = initializeApp({ projectId: "demo-menugestor-rules",
    databaseURL: "https://demo-menugestor-rules-default-rtdb.firebaseio.com" }, company);
  const db = getDatabase(app);
  const base = db.ref(`empresas/${company}`);
  const profile = db.ref(`usuarios/${uid}`);
  t.after(async () => {
    await Promise.all([base.remove(), profile.remove()]);
    await deleteApp(app);
  });
  const transfer = createDeliveryStockService(db);
  const receipt = { unidadeId: "u1", item: "Arroz", unidade: "quilo", qtdEntregue: 5, status: "Entregue parcial" };
  await profile.set({ nome: "Estoquista fictício", ativo: true, cargo: "ESTOQUISTA", empresaId: company, unidadeId: "u1" });
  await base.set({
    unidades: { u1: { nome: "Matriz" }, u2: { nome: "Filial" } },
    ingredientes: { arroz: { nomeIngrediente: "Arroz", unidade: "kg", unidadeId: "u1", quantidade: "10 kg" } },
    entregas: { pedido_a: receipt, pedido_b: { ...receipt, qtdEntregue: 2 },
      sem_acesso: { ...receipt, unidadeId: "u2" } }
  });
  const send = (entregaId, unidadeId = "u1") => transfer({
    auth: { uid, token: { email_verified: true } }, data: { empresaId: company, entregaId, unidadeId }
  });
  const read = async () => (await base.get()).val();

  const initial = await read();
  await assert.rejects(send("sem_acesso", "u2"), { code: "permission-denied" });
  await profile.child("permissoes/estoque").set(false);
  await assert.rejects(send("pedido_a"), { code: "permission-denied" });
  assert.deepEqual(await read(), initial);
  await profile.child("permissoes").remove();

  const responses = await Promise.all([send("pedido_a"), send("pedido_a"), send("pedido_b")]);
  assert.equal(responses.slice(0, 2).filter(result => !result.jaEnviada).length, 1);
  let state = await read();
  assert.equal(state.ingredientes.arroz.quantidadeNumero, 17);
  assert.equal(state.entregas.pedido_a.qtdEnviadaEstoque, 5);
  assert.equal(state.entregas.pedido_b.qtdEnviadaEstoque, 2);
  assert.equal(await send("pedido_a").then(result => result.jaEnviada), true);
  assert.deepEqual(await read(), state);

  // A conferência antiga pode sobrescrever o marcador exibido na entrega.
  await base.child("entregas/pedido_a").set({ ...receipt, qtdEntregue: 8 });
  assert.deepEqual(await send("pedido_a"), { quantidadeEnviada: 8, jaEnviada: false });
  state = await read();
  assert.equal(state.ingredientes.arroz.quantidadeNumero, 20);
  assert.equal(state.entregas.pedido_a.qtdEnviadaEstoque, 8);
  assert.deepEqual(Object.values(state.ingredientes.arroz.movimentos).map(move => move.quantidadeInformada).sort(), [2, 3, 5]);

  await base.child("entregas/antiga").set(receipt);
  await base.child("movimentacoesEstoque/2026-08-31/antiga").set({ tipo: "ENTRADA", entregaId: "antiga", quantidadeInformada: 5 });
  const beforeLegacyRetry = await read();
  await assert.rejects(send("antiga"), { code: "failed-precondition" });
  assert.deepEqual(await read(), beforeLegacyRetry);

  await base.child("entregas/item_novo").set({ ...receipt, item: "Feijão", unidade: "kg", dataValidade: "2026-12-01" });
  await Promise.all([send("item_novo"), send("item_novo")]);
  const beans = Object.values((await read()).ingredientes).filter(item => item.nomeIngrediente === "Feijão");
  assert.equal(beans.length, 1);
  assert.equal(beans[0].quantidadeNumero, 5);
  assert.equal(Object.keys(beans[0].movimentos).length, 1);
});
