const { getApp, initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getDatabase } = require("firebase-admin/database");
const { getMessaging } = require("firebase-admin/messaging");
const { HttpsError, onCall, onRequest } = require("firebase-functions/v2/https");
const { onValueCreated, onValueWritten } = require("firebase-functions/v2/database");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const logger = require("firebase-functions/logger");
const { createAccountService, active, key, normalize } = require("./accounts");
const { createNotificationService, shift } = require("./notifications");
const { operationalClock } = require("./census-schedule");
const { createDeliveryStockService, DeliveryStockError } = require("./stock-deliveries");

initializeApp();
const db = getDatabase();
const accounts = createAccountService(db, getAuth());
const notifications = createNotificationService(db, getMessaging(), accounts);
const receiveDelivery = createDeliveryStockService(db);

let censusHandler;
exports.censoApi = onRequest({
  region: "us-central1",
  minInstances: 0,
  maxInstances: 1,
  concurrency: 1,
  cpu: "gcf_gen1",
  memory: "256MiB",
  timeoutSeconds: 60,
  invoker: "public",
  secrets: ["CENSO_CONTAS_PLANILHAS_JSON"]
}, (req, res) => {
  const route = /^\/api\/censo-painel\/(sources|tabs|test|preview|publish|request-access)$/.exec(req.path);
  if (!route) return res.status(404).set("Cache-Control", "no-store").json({ message: "Rota do censo indisponível." });
  if (!censusHandler) {
    let phase = "carregar pacote";
    try {
      const { createCensusApi, firebaseStore } = require("./generated-censo/scripts/lib/censo-painel");
      phase = "configurar Firebase";
      censusHandler = createCensusApi(firebaseStore(process.env, {
        runtimeApp: getApp(), warn: (message) => logger.warn(message)
      }));
    } catch (error) {
      const code = ["MODULE_NOT_FOUND", "CENSO_DATABASE_URL_INVALIDA"].includes(error?.code)
        ? error.code : "CENSO_INICIALIZACAO";
      logger.error("Falha na inicialização do censo.", { phase, code });
      return res.status(503).set("Cache-Control", "no-store").json({
        message: "O serviço do censo ainda precisa ser configurado.", code
      });
    }
  }
  return censusHandler(req, res, route[1]);
});

exports.createManagedAccount = onCall(accounts.create);
exports.deleteManagedAccount = onCall(accounts.remove);
exports.registerPushDevice = onCall(notifications.register);
exports.sendDeliveryToStock = onCall({ region: "us-central1" }, async request => {
  try {
    return await receiveDelivery(request);
  } catch (error) {
    if (error instanceof DeliveryStockError) throw new HttpsError(error.code, error.message);
    throw error;
  }
});

const trigger = ref => ({ ref, retry: true, timeoutSeconds: 90 });

exports.completeAccountDeletion = onValueCreated(trigger("/accountDeletions/{uid}"),
  event => accounts.finishDeletion(event.data.val()));

exports.retryAccountDeletions = onSchedule("every 15 minutes", async () => {
  const pending = await db.ref("accountDeletions").orderByChild("solicitadoEm")
    .startAt(1).endAt(Date.now() - 5 * 60_000).limitToFirst(25).get();
  const jobs = Object.values(pending.val() || {});
  const results = await Promise.allSettled(jobs.map(accounts.finishDeletion));
  const failed = results.filter(result => result.status === "rejected").length;
  if (failed) throw new Error(`Falha ao retomar ${failed} operação(ões) de exclusão.`);
});

exports.notifyReservation = onValueCreated(trigger("/empresas/{empresaId}/reservas/{date}/{id}"), async event => {
  const record = event.data.val();
  if (record?.statusReserva !== "ATIVA" || !key(record.userId)) return;
  const owner = (await db.ref(`usuarios/${record.userId}`).get()).val();
  if (!active(owner) || owner.empresaId !== event.params.empresaId) return;
  await notifications.send(event, { kind: "reserva", unit: owner.unidadeId || owner.unidadeCodigo,
    exceptUid: record.userId, title: "Nova reserva", body: "Consulte a lista de reservas no MenuGestor." });
});

async function sendMenuNotification(event) {
  const before = event.data.before.val();
  const menu = event.data.after.val();
  const meal = shift(event.params.meal);
  if (!meal || !menu?.pratoPrincipal || !menu.publicadoEm || menu.publicadoEm === before?.publicadoEm) return;
  const settings = db.ref(`empresas/${event.params.empresaId}/configuracoes`);
  const [enabled, reference] = await Promise.all([
    settings.child("notificacoes/cardapioPublicado").get(), settings.child("plantaoReferencia").get()
  ]);
  if (enabled.val() === false) return;
  const scope = event.params.unit;
  const unit = scope ? (scope === "_todas" ? "" : scope) : menu.unidadeId;
  await notifications.send(event, { kind: "cardapio", unit, shift: meal,
    date: event.params.date, reference: reference.val(),
    title: "Cardápio atualizado", body: "Consulte o cardápio do seu turno no MenuGestor." });
}

exports.notifyMenu = onValueWritten(trigger("/empresas/{empresaId}/cardapios/{date}/{meal}"), sendMenuNotification);
exports.notifyUnitMenu = onValueWritten(
  trigger("/empresas/{empresaId}/cardapiosPublicados/{unit}/{date}/{meal}"), sendMenuNotification);


exports.notifyHandoff = onValueCreated(trigger("/empresas/{empresaId}/passagemTurno/{id}"), async event => {
  const record = event.data.val();
  if (!record?.unidadeId) return;
  const specific = record.tipoAtribuicao === "FUNCIONARIO_ESPECIFICO";
  const role = record.tipoAtribuicao === "CARGO_ESPECIFICO" ? normalize(record.cargoDestinatario) : null;
  if ((specific && !key(record.funcionarioDestinatarioUid))
      || (record.tipoAtribuicao === "CARGO_ESPECIFICO" && !role)) return;
  const target = normalize(record.turnoDestino);
  const duty = /^(plantao_)?[ab]$/.test(target) ? target.slice(-1) : null;
  await notifications.send(event, { kind: "passagem", unit: record.unidadeId, shift: shift(record.turnoDestino),
    duty, role, recipientUid: specific ? record.funcionarioDestinatarioUid : null,
    title: "Passagem de turno", body: "Há um novo registro na passagem de turno." });
});

exports.notifyLowStock = onValueWritten(trigger("/empresas/{empresaId}/ingredientes/{id}"), async event => {
  const low = status => ["FALTANDO", "PARCIAL"].includes(status);
  const record = event.data.after.val();
  if (!record?.unidadeId || !low(record.status) || low(event.data.before.val()?.status)) return;
  await notifications.send(event, { kind: "estoque", unit: record.unidadeId,
    title: "Alerta de estoque", body: "Há um ingrediente que precisa de atenção no MenuGestor." });
});

exports.notifyMealRequest = onValueWritten(trigger("/solicitacoesRefeicaoEmpresas/{empresaId}/{id}"), async event => {
  const record = event.data.after.val();
  if (!record?.unidadeId || !["PENDENTE_APROVACAO", "APROVADA"].includes(record.status)
      || record.status === event.data.before.val()?.status) return;
  const reference = record.status === "APROVADA"
    ? (await db.ref(`empresas/${event.params.empresaId}/configuracoes/plantaoReferencia`).get()).val() : null;
  await notifications.send(event, { kind: "refeicao", unit: record.unidadeId, status: record.status,
    duty: record.plantao, serviceDate: record.dataServico, meal: record.refeicao, reference,
    title: "Solicitação de refeição", body: "Há uma atualização operacional no MenuGestor." });
});

exports.completeCensusData = onCall({ region: "us-central1" }, async (request) => {
  const { firebaseStore } = require("./generated-censo/scripts/lib/censo-painel");
  try {
    return await firebaseStore(process.env, { runtimeApp: getApp() }).completeData(request);
  } catch (error) {
    const code = { 400: "invalid-argument", 401: "unauthenticated", 403: "permission-denied", 409: "failed-precondition" }[error?.status];
    if (code) throw new HttpsError(code, error.message);
    throw new HttpsError("internal", "Não foi possível salvar os dados do censo.");
  }
});

exports.monitorCensus = onSchedule({
  schedule: "every 2 minutes", region: "us-central1", maxInstances: 1, timeoutSeconds: 90,
  secrets: ["CENSO_CONTAS_PLANILHAS_JSON"]
}, async () => {
  const { firebaseStore } = require("./generated-censo/scripts/lib/censo-painel");
  const store = firebaseStore(process.env, { runtimeApp: getApp(), warn: (message) => logger.warn(message) });
  await store.checkMonitors(operationalClock, () => logger.warn("Falha ao verificar uma fonte de censo."));
});

exports.notifyCensus = onValueCreated(trigger("/censosAlimentaresEmpresas/{empresaId}/{date}/{id}"), async (event) => {
  const record = event.data.val();
  const now = Date.now();
  if (!record?.alertaCensoEm || now - record.alertaCensoEm > 300_000 || record.status !== "PENDENTE") return;
  const { empresaId, date, id } = event.params;
  const live = (await db.ref(`censosAlimentaresEmpresas/${empresaId}/${date}/${id}`).get()).val();
  if (live?.status !== "PENDENTE") return;

  const settings = db.ref(`empresas/${event.params.empresaId}/configuracoes`);
  const [enabled, reference, zone] = await Promise.all([
    settings.child("notificacoes/censoAtualizado").get(),
    settings.child("plantaoReferencia").get(),
    settings.child("operacao/fusoHorario").get()
  ]);
  if (enabled.val() === false) return;
  await notifications.send(event, {
    kind: "censo", unit: record.unidadeId, sector: record.setorId, duty: record.plantao,
    date: event.params.date, meal: record.refeicao, reference: reference.val(), zone: zone.val(),
    title: "Novo atendimento no censo", body: "Abra o censo alimentar para consultar a atualização."
  });
});

exports.clearOldPushReceipts = onSchedule("every 24 hours", async () => {
  const old = await db.ref("pushDeliveries").orderByChild("processadoEm")
    .startAt(1).endAt(Date.now() - 7 * 86_400_000).limitToFirst(10000).get();
  const updates = {};
  old.forEach(child => { updates[child.key] = null; });
  if (Object.keys(updates).length) await db.ref("pushDeliveries").update(updates);
});
