const { createHash } = require("node:crypto");
const { HttpsError } = require("firebase-functions/v2/https");

const managers = new Set(["gerente", "admin", "administrador"]);
const roles = new Set([
  "gerente", "admin", "administrador", "tecnica", "tecnica_em_nutricao", "lider_cozinha",
  "lider_de_cozinha", "cozinheiro", "auxiliar", "auxiliar_de_cozinha", "meio_oficial_plantao",
  "meio_oficial_5x2", "estoquista", "copeira", "copeira_5x2", "copeiro_noturno",
  "medico", "doutor", "usuario", "usuario_comum"
]);
const key = value => typeof value === "string" && value.length <= 128 && /^[^.#$\[\]/\u0000-\u001f\u007f]+$/.test(value);
const normalize = value => String(value ?? "").normalize("NFD").replace(/\p{Diacritic}/gu, "")
  .trim().toLowerCase().replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "");
const active = profile => profile?.ativo === true && profile.excluido !== true;
const manager = profile => profile?.tipo === "admin" || managers.has(normalize(profile?.cargo));
const permission = (profile, field, fallback) =>
  (profile?.permissoes?.[field] ?? profile?.permissions?.[field] ?? fallback) === true;

function createAccountService(db, auth) {
  const read = async path => (await db.ref(path).get()).val();

  async function actor(request, management = true) {
    const uid = request.auth?.uid;
    if (!key(uid)) throw new HttpsError("unauthenticated", "Entre na sua conta.");
    if (request.auth.token?.email_verified !== true) {
      throw new HttpsError("permission-denied", "Confirme o e-mail da sua conta.");
    }
    const profile = await read(`usuarios/${uid}`);
    if (!active(profile) || !key(profile.empresaId)
        || (management && (!manager(profile) || !permission(profile, "usuarios", true)))) {
      throw new HttpsError("permission-denied", "Sua conta não tem permissão para esta operação.");
    }
    if (request.data?.empresaId !== undefined && request.data.empresaId !== profile.empresaId) {
      throw new HttpsError("permission-denied", "Empresa fora do escopo da sessão.");
    }
    return { uid, empresaId: profile.empresaId };
  }

  async function create(request) {
    const { uid: actorUid, empresaId } = await actor(request);
    const d = request.data || {};
    const email = text(d.email, 254).toLowerCase();
    const nome = text(d.nome, 120);
    const cargo = text(d.cargo, 60);
    const role = normalize(cargo);
    if (!nome || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || !roles.has(role)
        || !key(d.unidadeId) || typeof d.senha !== "string" || d.senha.length < 6 || d.senha.length > 128
        || !key(d.operationId) || !/^[a-f0-9-]{36}$/i.test(d.operationId)) {
      throw new HttpsError("invalid-argument", "Confira nome, e-mail, senha, cargo e unidade.");
    }
    const base = `empresas/${empresaId}`;
    const [unit, company] = await Promise.all([
      read(`${base}/unidades/${d.unidadeId}`), read(`${base}/nome`)
    ]);
    if (!unit || unit.ativo === false) throw new HttpsError("invalid-argument", "Selecione uma unidade ativa da empresa.");

    const uid = "mg_" + createHash("sha256").update(JSON.stringify([empresaId, actorUid, d.operationId])).digest("hex");
    let account;
    try {
      account = await auth.createUser({ uid, email, password: d.senha, displayName: nome, disabled: true });
    } catch (error) {
      if (!["auth/uid-already-exists", "auth/email-already-exists"].includes(error.code)) throw error;
      account = await auth.getUser(uid).catch(e => {
        if (e.code === "auth/user-not-found") throw new HttpsError("already-exists", "O e-mail já está em uso.");
        throw e;
      });
      if (account.email !== email) throw new HttpsError("already-exists", "Inicie um novo cadastro para este e-mail.");
    }

    const provisioningPath = `accountProvisioning/${uid}`;
    const existing = await read(`usuarios/${uid}`);
    if (existing && !active(existing)) throw new HttpsError("failed-precondition", "Esta operação pertence a uma conta excluída.");
    if (!existing) {
      const now = Date.now();
      const funcionario = !["usuario", "usuario_comum"].includes(role);
      const profile = {
        nome, email, cargo, empresaId, empresaNome: company || "Empresa",
        tipo: managers.has(role) ? "admin" : "usuario",
        perfil: funcionario ? "FUNCIONARIO" : "COMUM", funcionario, ativo: true,
        unidadeId: d.unidadeId, unidadeNome: unit.nome || "", unidadeCodigo: unit.codigo || "",
        setor: text(d.setor, 100), turno: text(d.turno, 30), horario: text(d.horario, 40),
        plantao: text(d.plantao, 40), dataRegistro: now, dataAdmissao: now, criadoPor: actorUid
      };
      const staff = { ...profile, cpf: text(d.cpf, 18), telefone: text(d.telefone, 30) };
      // Auth permanece desativado até todos os perfis estarem persistidos.
      await db.ref().update({
        [provisioningPath]: { empresaId },
        [`usuarios/${uid}`]: profile,
        [`funcionarios/${uid}`]: staff,
        [`${base}/usuarios/${uid}`]: profile,
        [`${base}/funcionarios/${uid}`]: staff,
        [`${base}/auditoriaUsuarios/criacao_${uid}`]: {
          action: "USUARIO_CRIADO", actorUid, targetUid: uid, createdAt: now, empresaId
        }
      });
    }
    if (account.disabled) {
      if (!(await read(provisioningPath)) || !active(await read(`usuarios/${uid}`))) {
        throw new HttpsError("failed-precondition", "A conta está desativada.");
      }
      await auth.updateUser(uid, { disabled: false });
    }
    if (await read(provisioningPath)) await db.ref().update({ [provisioningPath]: null });
    return { uid };
  }

  async function remove(request) {
    const { uid: actorUid, empresaId } = await actor(request);
    const target = request.data?.uid;
    if (!key(target) || target === actorUid) throw new HttpsError("invalid-argument", "Selecione outra conta.");
    const profile = await read(`usuarios/${target}`);
    if (profile?.empresaId !== empresaId) throw new HttpsError("not-found", "Conta não encontrada nesta empresa.");

    const base = `empresas/${empresaId}`;
    const statusPath = `${base}/solicitacoesExclusao/${target}`;
    const deletion = await read(statusPath);
    if (deletion?.status === "CONCLUIDA") return { uid: target };
    const now = Date.now();
    // Revoga primeiro pelas regras, preservando um marcador para repetição segura.
    const job = { uid: target, empresaId, actorUid, solicitadoEm: now };
    await db.ref().update({
      [`accountDeletions/${target}`]: job,
      [`accountProvisioning/${target}`]: null,
      [`usuarios/${target}`]: { empresaId, ativo: false, excluido: true, exclusaoDefinitiva: true },
      [`funcionarios/${target}`]: null,
      [`${base}/usuarios/${target}`]: null,
      [`${base}/funcionarios/${target}`]: null,
      [statusPath]: { uid: target, empresaId, status: "PROCESSANDO", solicitadoPor: actorUid, solicitadoEm: now }
    });
    await finishDeletion(job);
    return { uid: target };
  }

  async function finishDeletion({ uid: target, empresaId, actorUid, solicitadoEm: now }) {
    const base = `empresas/${empresaId}`;
    const statusPath = `${base}/solicitacoesExclusao/${target}`;
    const ignoreMissingAuth = async operation => {
      try { await operation(); } catch (error) {
        if (error.code !== "auth/user-not-found") throw error;
      }
    };
    await ignoreMissingAuth(() => auth.updateUser(target, { disabled: true }));
    await ignoreMissingAuth(() => auth.revokeRefreshTokens(target));
    await ignoreMissingAuth(() => auth.deleteUser(target));
    const devices = await db.ref("pushDevices").orderByChild("uid").equalTo(target).get();
    const cleanup = [];
    devices.forEach(device => {
      cleanup.push(device.ref.transaction(current => current?.uid === target ? null : undefined));
    });
    await Promise.all(cleanup);
    await db.ref().update({
      [`accountDeletions/${target}`]: null,
      [`${statusPath}/status`]: "CONCLUIDA",
      [`${statusPath}/processadoEm`]: Date.now(),
      [`${base}/auditoriaUsuarios/exclusao_${target}`]: {
        action: "USUARIO_EXCLUIDO", actorUid, targetUid: target, createdAt: now, empresaId
      }
    });
    return { uid: target };
  }

  return { actor, create, remove, finishDeletion };
}

function text(value, max) {
  return typeof value === "string" ? value.trim().slice(0, max) : "";
}

module.exports = { createAccountService, active, key, manager, normalize, permission };
