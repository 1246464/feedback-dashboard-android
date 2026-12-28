const assert = require("node:assert/strict");
const { test } = require("node:test");
const { createAccountService } = require("./accounts");

function fixture() {
  const profiles = {
    manager: { ativo: true, tipo: "admin", empresaId: "acme" },
    denied: { ativo: true, tipo: "admin", empresaId: "acme", permissoes: { usuarios: false } },
    other: { ativo: true, tipo: "usuario", empresaId: "other" }
  };
  const store = { usuarios: profiles, empresas: { acme: { nome: "Acme", unidades: { u1: { nome: "Matriz" } } } } };
  const accounts = new Map();
  const events = [];
  const read = path => path.split("/").filter(Boolean).reduce((value, key) => value?.[key], store);
  const write = (path, value) => {
    const parts = path.split("/");
    const field = parts.pop();
    const parent = parts.reduce((node, item) => node[item] ??= {}, store);
    if (value === null) delete parent[field];
    else parent[field] = value;
  };
  const ref = (path = "") => ({
    get: async () => ({ val: () => read(path) }),
    update: async updates => {
      for (const [field, value] of Object.entries(updates)) write(field, value);
      events.push("persist");
    },
    orderByChild: () => ({ equalTo: () => ({ get: async () => ({ forEach: () => {} }) }) })
  });
  const auth = {
    async createUser(account) {
      if (accounts.has(account.uid)) throw { code: "auth/uid-already-exists" };
      accounts.set(account.uid, { ...account });
      events.push("create");
      return accounts.get(account.uid);
    },
    async getUser(uid) {
      if (!accounts.has(uid)) throw { code: "auth/user-not-found" };
      return accounts.get(uid);
    },
    async updateUser(uid, fields) {
      Object.assign(await this.getUser(uid), fields);
      events.push(fields.disabled ? "disable" : "enable");
    },
    async revokeRefreshTokens(uid) {
      await this.getUser(uid);
      events.push("revoke");
    },
    async deleteUser(uid) {
      accounts.delete(uid);
      events.push("delete");
    }
  };
  const input = {
    operationId: "5a3eae45-56d9-4104-8b76-912abf7d4db6", email: "new@example.test",
    nome: "Funcionário", senha: "example-only", unidadeId: "u1", cargo: "Cozinheiro"
  };
  const request = (uid, data = input) => ({ auth: { uid, token: { email_verified: true } }, data });
  return { auth, request, read, write, input, events, accounts, service: createAccountService({ ref }, auth) };
}

test("autoriza a gestão com base no perfil e na unidade da empresa", async () => {
  const f = fixture();
  await assert.rejects(f.service.create(f.request("denied")), { code: "permission-denied" });
  await assert.rejects(f.service.create(f.request("manager", { ...f.input, unidadeId: "exterior" })), { code: "invalid-argument" });
  await assert.rejects(f.service.remove(f.request("manager", { uid: "other" })), { code: "not-found" });
  assert.deepEqual(f.events, []);
});

test("habilita a conta depois de gravar o perfil e repete o cadastro com o mesmo UID", async () => {
  const f = fixture();
  const first = await f.service.create(f.request("manager"));
  assert.deepEqual(f.events, ["create", "persist", "enable", "persist"]);
  assert.deepEqual(await f.service.create(f.request("manager")), first);
  assert.equal(f.accounts.size, 1);
  assert.equal(f.read(`usuarios/${first.uid}`).empresaId, "acme");
  assert.equal(f.read(`empresas/acme/funcionarios/${first.uid}`).unidadeId, "u1");
  assert.equal(f.read(`usuarios/${first.uid}`).senha, undefined);
});

test("revoga o acesso antes de excluir o Auth e limpa os perfis e o histórico", async () => {
  const f = fixture();
  const { uid } = await f.service.create(f.request("manager"));
  f.write(`notificationInbox/${uid}/acme/evento`, { criadaEm: 1 });
  f.events.length = 0;
  await f.service.remove(f.request("manager", { uid }));
  assert.deepEqual(f.events, ["persist", "disable", "revoke", "delete", "persist"]);
  assert.deepEqual(f.read(`usuarios/${uid}`),
    { empresaId: "acme", ativo: false, excluido: true, exclusaoDefinitiva: true });
  assert.equal(f.read(`empresas/acme/funcionarios/${uid}`), undefined);
  assert.equal(f.read(`notificationInbox/${uid}`), undefined);
  assert.equal(f.read(`empresas/acme/solicitacoesExclusao/${uid}`).status, "CONCLUIDA");
  await f.service.remove(f.request("manager", { uid }));
  assert.equal(f.accounts.size, 0);
});

test("retoma a exclusão pelo trabalho persistido se o Auth falhar", async () => {
  const f = fixture();
  const { uid } = await f.service.create(f.request("manager"));
  const original = f.auth.deleteUser;
  f.auth.deleteUser = async () => { throw new Error("Falha temporária"); };
  await assert.rejects(f.service.remove(f.request("manager", { uid })), /temporária/);
  assert.equal(f.read(`usuarios/${uid}`).ativo, false);
  const job = f.read(`accountDeletions/${uid}`);
  assert.equal(job.uid, uid);
  f.auth.deleteUser = original;
  await f.service.finishDeletion(job);
  assert.equal(f.read(`accountDeletions/${uid}`), undefined);
  assert.equal(f.accounts.has(uid), false);
});
