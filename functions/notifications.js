const { allowsPackage } = require("./package-access");
const { createHash } = require("node:crypto");
const { HttpsError } = require("firebase-functions/v2/https");
const { active, manager, normalize, permission } = require("./accounts");
const { censusWindow, dateNumber, dutyCode, workHours } = require("./census-schedule");
const { meals } = require("./census-clock");

const lead = ["tecnica", "tecnica_em_nutricao", "lider_cozinha", "lider_de_cozinha"];
const kitchen = [
  ...lead,
  "cozinheiro", "auxiliar", "auxiliar_de_cozinha", "meio_oficial_plantao", "meio_oficial_5x2"
];
const service = ["copeira", "copeira_5x2", "copeiro_noturno"];
const operationalRoles = [...kitchen, ...service];
const managed = (p, roles) => manager(p) || roles.includes(normalize(p.cargo));
const sameUnit = (p, unit) => manager(p) || (unit && (
  p.unidadeId === unit || p.unidadeCodigo === unit
  || (Object.hasOwn(p.unidadesAcesso || {}, unit) && p.unidadesAcesso[unit] === true)
));

function shift(value) {
  const label = normalize(value);
  if (/^(?:18_00|18_0?6|noite|noturno|noiturno|janta|jantar)/.test(label)) return "noite";
  if (/^(?:0?6_00|0?7_00|0?6_18|0?7_17|manha|diurno|tarde|almoco|5x2)/.test(label)) return "tarde";
  return null;
}

function menuMatchesSchedule(profile, alert) {
  const schedule = profile.horario || profile.turno;
  if (shift(schedule) !== alert.shift) return false;
  if (!alert.date) return true;
  const date = new Date(`${alert.date}T00:00:00Z`);
  if (!Number.isFinite(date.getTime())) return false;
  const weekday = date.getUTCDay();
  if (/^(?:5x2|0?7_17|0?7_00_17_00)$/.test(normalize(schedule))) return weekday >= 1 && weekday <= 5;

  const duty = normalize(profile.plantao).match(/^(?:plantao_)?([ab])$/)?.[1];
  if (!duty) return true;
  const referenceDuty = normalize(alert.reference?.plantao).match(/^(?:plantao_)?([ab])$/)?.[1];
  const referenceDate = new Date(`${alert.reference?.data}T00:00:00Z`);
  if (referenceDuty && Number.isFinite(referenceDate.getTime())) {
    const sameDuty = ((date - referenceDate) / 86_400_000) % 2 === 0;
    return (duty === referenceDuty) === sameDuty;
  }
  return weekday !== 0 && duty === (weekday % 2 ? "a" : "b");
}

function mealRequestMatchesDuty(profile, alert) {
  const hours = workHours(profile.horario || profile.turno);
  const time = meals.find(([meal]) => normalize(meal) === normalize(alert.meal))?.[2];
  if (!hours || !time) return false;
  const [hour, minute] = time.split(":").map(Number);
  const serviceAt = hour * 60 + minute;
  const overnight = hours.start > hours.end;
  const afterMidnight = overnight && serviceAt < hours.end;
  if (!afterMidnight && !(serviceAt >= hours.start && (overnight || serviceAt < hours.end))) return false;

  const requestedDuty = dutyCode(alert.duty);
  const requestedHours = workHours(alert.duty);
  const staffDuty = dutyCode(profile.plantao);
  const fiveByTwo = normalize(profile.escala) === "5x2" || normalize(profile.cargo) === "copeira_5x2"
    || (hours.start === 420 && hours.end === 1020);
  const explicitFive = normalize(alert.duty) === "5x2";

  if (requestedDuty) return !fiveByTwo && requestedDuty === staffDuty;
  if (!requestedHours && !explicitFive) return false;
  if (requestedHours && (requestedHours.start !== hours.start || requestedHours.end !== hours.end)) return false;

  const dutyDay = dateNumber(alert.serviceDate) - (afterMidnight ? 1 : 0);
  if (!Number.isFinite(dutyDay)) return false;
  if (fiveByTwo) {
    const weekday = new Date(dutyDay * 86_400_000).getUTCDay();
    return weekday >= 1 && weekday <= 5;
  }
  if (explicitFive) return false;

  // A time range alone does not distinguish Plantão A from Plantão B.
  const reference = dutyCode(alert.reference?.plantao);
  const referenceDay = dateNumber(alert.reference?.data);
  return Boolean(staffDuty && reference && Number.isFinite(referenceDay)
    && ((dutyDay - referenceDay) % 2 === 0) === (staffDuty === reference));
}

function accepts(profile, empresaId, alert) {
  if (!active(profile) || profile.empresaId !== empresaId || !permission(profile, "notificacoes", true)) return false;
  if (alert.exceptUid && alert.exceptUid === profile.uid) return false;
  if (alert.kind === "cardapio") {
    const isCommon = !manager(profile) && profile.funcionario === false;
    const isUnit = !alert.unit || alert.unit === "todas" || sameUnit(profile, alert.unit);
    return isUnit && permission(profile, "cardapios", true)
      && (manager(profile) || (isCommon && alert.shift === "tarde")
        || menuMatchesSchedule(profile, alert));
  }
  if (alert.kind === "reserva") return sameUnit(profile, alert.unit)
    && managed(profile, operationalRoles) && permission(profile, "reservas", true);
  if (alert.kind === "passagem") return sameUnit(profile, alert.unit)
    && permission(profile, "passagemTurno", managed(profile, kitchen))
    && (!alert.recipientUid || profile.uid === alert.recipientUid)
    && (!alert.role || normalize(profile.cargo) === alert.role)
    && (!alert.duty || normalize(profile.plantao).replace(/^plantao_/, "") === alert.duty)
    && (!alert.shift || shift(profile.horario || profile.turno) === alert.shift);
  if (alert.kind === "censo") {
    const sector = normalize(alert.sector);
    return Boolean(sector && !manager(profile) && sameUnit(profile, alert.unit) && service.includes(normalize(profile.cargo))
      && normalize(profile.setor) === sector
      && permission(profile, "censoAlimentar", true) && permission(profile, "censoAlimentarAtender", true)
      && censusWindow(profile, alert, alert.now) > 0);
  }
  if (alert.kind === "estoque") return sameUnit(profile, alert.unit)
    && permission(profile, "estoque", managed(profile, [...kitchen, "estoquista"]));
  if (alert.kind === "refeicao") {
    const group = profile.permissoes?.solicitacoesRefeicao ?? profile.permissions?.solicitacoesRefeicao;
    if (group !== undefined && group !== null && group !== true) return false;
    const role = normalize(profile.cargo);
    if (alert.status === "PENDENTE_APROVACAO") {
      return sameUnit(profile, alert.unit) &&
        (permission(profile, "solicitacoesRefeicaoAprovar", manager(profile) || ["medico", "doutor"].includes(role))
        || permission(profile, "solicitacoesRefeicaoGerenciar", manager(profile) || lead.includes(role)));
    }
    return alert.status === "APROVADA" && Boolean(alert.unit)
      && (profile.unidadeId || profile.unidadeCodigo) === alert.unit
      && service.includes(role) && permission(profile, "solicitacoesRefeicaoAtender", true)
      && mealRequestMatchesDuty(profile, alert);
  }
  return false;
}

const alertModules = {
  cardapio: "cardapios", reserva: "reservas", passagem: "passagemTurno",
  censo: "censoAlimentar", estoque: "estoque", refeicao: "solicitacoesRefeicao"
};
const invalidTokens = new Set(["messaging/registration-token-not-registered", "messaging/invalid-registration-token"]);

function createNotificationService(db, messaging, accounts) {
  async function register(request) {
    const { uid, empresaId } = await accounts.actor(request, false);
    const { installation, sequence, token } = request.data || {};
    if (typeof installation !== "string" || !/^[a-f0-9-]{36}$/i.test(installation)
        || !Number.isSafeInteger(sequence) || sequence < 1
        || (token !== null && (typeof token !== "string" || !/^[^\s]{20,4096}$/.test(token)))) {
      throw new HttpsError("invalid-argument", "Registro do aparelho inválido.");
    }
    await db.ref(`pushDevices/${installation}`).transaction(previous => {
      if (previous?.sequence >= sequence || (token === null && previous?.uid !== uid)) return;
      return token === null ? { sequence } : { uid, empresaId, sequence, token };
    });
    return { empresaId };
  }

  async function send(event, alert) {
    const { empresaId } = event.params;
    const createdAt = Date.parse(event.time);
    if (!Number.isFinite(createdAt) || Date.now() - createdAt > 3_600_000) return;
    if (!await allowsPackage(db, empresaId, alertModules[alert.kind])) return;
    const eventId = createHash("sha256").update(event.id).digest("hex");
    const receipt = db.ref(`pushDeliveries/${eventId}`);
    const now = Date.now();
    const claim = await receipt.transaction(value =>
      value?.status === "ENVIADO" || value?.until > now ? undefined : { until: now + 120_000, processadoEm: now });
    if (!claim.committed) {
      if (claim.snapshot.val()?.status === "ENVIADO") return;
      throw new Error("Envio já em andamento.");
    }

    try {
      const devices = await db.ref("pushDevices").orderByChild("empresaId").equalTo(empresaId).get();
      const registrations = Object.entries(devices.val() || {});
      const users = [...new Set(registrations.map(([, v]) => v.uid))];
      const profiles = new Map(await Promise.all(users.map(async uid =>
        [uid, (await db.ref(`usuarios/${uid}`).get()).val()])));
      const candidates = registrations.filter(([, v]) =>
        v.token && accepts({ ...profiles.get(v.uid), uid: v.uid }, empresaId, alert));
      const deliveries = [...new Map(candidates.map(entry => [entry[1].token, entry])).values()];
      for (let i = 0; i < deliveries.length; i += 500) {
        const dispatch = Date.now();
        const batch = deliveries.slice(i, i + 500).flatMap(([id, entry]) => {
          const ttl = alert.kind === "censo"
            ? Math.min(60_000, censusWindow(profiles.get(entry.uid), alert, dispatch)) : 3_600_000;
          return ttl > 0 ? [[id, entry, ttl]] : [];
        });
        if (!batch.length) continue;
        const recipients = new Set(batch.map(([, entry]) => entry.uid));
        const item = { tipo: alert.kind, titulo: alert.title, mensagem: alert.body, criadaEm: createdAt };
        // Store one entry per account and event, preserving read state on FCM retries.
        await Promise.all([...recipients].map(uid =>
          db.ref(`notificationInbox/${uid}/${empresaId}/${eventId}`)
            .transaction(current => current == null ? item : undefined)));
        const result = await messaging.sendEach(batch.map(([, entry, ttl]) => ({
          token: entry.token,
          data: { eventId, targetUid: entry.uid, empresaId, tipo: alert.kind, titulo: alert.title, mensagem: alert.body },
          android: { priority: "high", ttl }
        })));
        let retry = false;
        await Promise.all(result.responses.map(async (response, index) => {
          if (response.success) return;
          const [id, previous] = batch[index];
          if (invalidTokens.has(response.error?.code)) {
            await db.ref(`pushDevices/${id}`).transaction(current =>
              current?.token === previous.token && current?.sequence === previous.sequence
                ? { sequence: previous.sequence } : undefined);
          } else {
            retry = true;
          }
        }));
        if (retry) throw new Error("Falha transitória durante envio FCM.");
      }
      await receipt.set({ status: "ENVIADO", processadoEm: Date.now() });
    } catch (error) {
      await receipt.remove();
      throw error;
    }
  }

  return { register, send };
}

module.exports = { accepts, shift, createNotificationService };
