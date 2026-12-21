const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const http = require("node:http");
const vm = require("node:vm");
const { JSDOM } = require("jsdom");
const { createCensusApi, demoStore, sheetsAccounts } = require("../scripts/lib/censo-painel");
const { fixture } = require("./realtime-browser-server.cjs");

async function start(t, store = demoStore()) {
  const api = createCensusApi(store);
  const server = http.createServer((req, res) => api(req, res, req.url.split("?")[0].split("/").pop()));
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  t.after(() => new Promise((resolve) => server.close(resolve)));
  const url = `http://127.0.0.1:${server.address().port}`;
  const send = async (action, body) => {
    const response = await fetch(`${url}/api/censo-painel/${action}`, body ? {
      method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify(body)
    } : {});
    return { status: response.status, body: await response.json() };
  };
  return { url, send };
}

const sourceData = { nome: "Setor fictício", tipo: "demo", headerRow: 1 };
const mapping = {
  unidadeId: "matriz", setorNome: "Maternidade", pessoaTipo: "PACIENTE", data: "2026-10-30",
  columns: { nome: 1, leito: 0, dieta: 3, identificador: 2, almoco: 4 }
};

test("publica somente a prévia confirmada, usando a unidade e as colunas escolhidas", async (t) => {
  const { send } = await start(t);
  const { body: { source } } = await send("test", sourceData);
  assert.equal(source.status, "Pronta");
  assert.equal(source.headers[3], "Dieta");
  assert.equal((await send("preview", { ...mapping, id: source.id, unidadeId: "outra_empresa" })).status, 403);
  assert.equal((await send("preview", { ...mapping, id: source.id, columns: { nome: 1, leito: 0, dieta: 1 } })).status, 400);
  assert.equal((await send("publish", { token: "sem-previa" })).status, 409);
  const { body: preview } = await send("preview", { ...mapping, id: source.id });
  assert.equal(preview.count, 3);
  assert.equal(preview.items[2].status, "SUSPENSO");
  assert.ok(preview.items.every((record) => record.refeicao === "Almoço"));
  assert.doesNotMatch(JSON.stringify(preview.items), /Excluída da publicação/);
  const { body: { sources } } = await send("sources");
  assert.equal(sources[0].mapping, undefined);
  const { body: result } = await send("publish", { token: preview.token });
  assert.equal(result.records.length, 3);
  assert.ok(result.records.every((record) => record.unidadeId === "matriz" && record.setorId === "maternidade"));
  assert.equal((await send("publish", { token: preview.token })).status, 409);
  assert.equal((await send("demo-published?data=2026-10-30")).body.records.length, 3);
  assert.equal((await send("sources")).body.sources[0].mapping.columns.almoco, 4);
});

test("reteste invalida prévia e fonte sem autorização fica pendente", async (t) => {
  const store = demoStore();
  const original = store.readRows;
  let authorized = false;
  store.readRows = async (source) => {
    if (!authorized) throw Object.assign(new Error("Aguardando autorização de leitura."), { status: 403 });
    return original(source);
  };
  const { send } = await start(t, store);
  const { body: { source } } = await send("test", sourceData);
  assert.equal(source.status, "Aguardando autorização");
  assert.equal((await send("preview", { ...mapping, id: source.id })).status, 400);
  authorized = true;
  assert.equal((await send("test", { id: source.id })).body.source.status, "Pronta");
  const { body: preview } = await send("preview", { ...mapping, id: source.id });
  await send("test", { id: source.id });
  assert.equal((await send("publish", { token: preview.token })).status, 409);
});

test("gestor abre Integrações, mapeia no Censo, revisa e publica pelo painel", async (t) => {
  const { url } = await start(t);
  const root = path.join(__dirname, "../site-menugestor");
  const html = fs.readFileSync(path.join(root, "dashboard.html"), "utf8").replace(/<script[^>]*>[\s\S]*?<\/script>/g, "");
  const dom = new JSDOM(html, { url: `${url}/dashboard.html?demo=1#integracoes`, runScripts: "outside-only", pretendToBeVisual: true });
  t.after(() => dom.window.close());
  const window = dom.window;
  const doc = window.document;
  window.scrollTo = () => {};
  window.HTMLElement.prototype.scrollIntoView = () => {};
  window.AbortSignal = AbortSignal;
  window.fetch = (input, init) => fetch(new URL(input, url), init);
  window.eval(fixture);
  for (const file of ["operational-planning.js", "realtime-sync.js", "access-policy.js", "censo-painel.js", "dashboard.js"]) {
    vm.runInContext(fs.readFileSync(path.join(root, file), "utf8"), dom.getInternalVMContext(), { filename: file });
  }
  const find = async (selector) => {
    for (let attempt = 0; attempt < 80; attempt++) {
      const element = doc.querySelector(selector);
      if (element) return element;
      await new Promise((resolve) => setTimeout(resolve, 15));
    }
    assert.fail(`Elemento não encontrado: ${selector}\n${doc.querySelector("[data-census-panel-body]")?.textContent || ""}`);
  };
  for (let attempt = 0; attempt < 80 && !doc.querySelector("#headerSource").textContent.includes("Demonstração solicitada"); attempt++) {
    await new Promise((resolve) => setTimeout(resolve, 15));
  }
  (await find('[data-action="fonte-censo"]')).click();
  const sourceForm = await find("[data-census-source-form]");
  sourceForm.elements.nome.value = "PS fictício";
  sourceForm.requestSubmit();
  (await find("[data-census-next]")).click();
  const form = await find("[data-census-mapping-form]");
  form.elements.unidadeId.value = "matriz";
  form.elements.setorNome.value = "Maternidade piloto";
  form.elements["col-nome"].value = "1";
  form.elements["col-leito"].value = "0";
  form.elements["col-dieta"].value = "3";
  form.elements["col-identificador"].value = "2";
  form.elements["col-almoco"].value = "4";
  form.requestSubmit();
  const preview = await find("[data-census-preview-form]");
  assert.match(preview.textContent, /Paciente fictício A/);
  assert.match(preview.textContent, /Pastosa/);
  assert.doesNotMatch(doc.querySelector("#dashboardRoot").textContent, /Paciente fictício A/);
  preview.requestSubmit();
  for (let attempt = 0; attempt < 80 && !doc.querySelector("#dashboardRoot").textContent.includes("Paciente fictício A"); attempt++) {
    await new Promise((resolve) => setTimeout(resolve, 15));
  }
  assert.match(doc.querySelector("#dashboardRoot").textContent, /Paciente fictício A/);
  assert.equal(doc.querySelector("[data-census-preview-form]"), null);
});

test("conta dedicada libera novas planilhas e permanece restrita à empresa vinculada", () => {
  const firebase = { client_email: "firebase@projeto.test" };
  const read = (file) => ({ type: "service_account", client_email: `${file}@projeto.test`, private_key: "ficticia" });
  const accounts = sheetsAccounts({
    CENSO_CONTAS_PLANILHAS: '{"empresa_a":"conta-a","empresa_b":"conta-b"}',
    CENSO_PLANILHAS_AUTORIZADAS: '{"legado":["planilha-registrada"]}'
  }, firebase, read);
  assert.deepEqual(accounts.identity("empresa_a"), { status: "configurada", email: "conta-a@projeto.test" });
  assert.equal(accounts.credentials("empresa_a", "novo-link").client_email, "conta-a@projeto.test");
  assert.equal(accounts.credentials("empresa_b", "novo-link").client_email, "conta-b@projeto.test");
  assert.deepEqual(accounts.identity("outra"), { status: "pendente" });
  assert.throws(() => accounts.credentials("outra", "novo-link"), { status: 403 });
  assert.equal(accounts.credentials("legado", "planilha-registrada"), firebase);
  assert.throws(() => accounts.credentials("legado", "novo-link"), { status: 403 });
  assert.throws(() => sheetsAccounts({
    CENSO_CONTAS_PLANILHAS: '{"empresa_a":"compartilhada","empresa_b":"compartilhada"}'
  }, firebase, read), /conta de leitura diferente/);
  assert.throws(() => sheetsAccounts({
    CENSO_CONTAS_PLANILHAS: '{"empresa_a":"firebase"}'
  }, firebase, read), /conta de leitura diferente/);
});

test("a API de fontes expõe somente o endereço da conta de leitura", async (t) => {
  const store = demoStore();
  store.sheetsIdentity = () => ({ status: "configurada", email: "censo@empresa.test" });
  const { send } = await start(t, store);
  const result = await send("sources");
  assert.deepEqual(result.body.sheetsIdentity, { status: "configurada", email: "censo@empresa.test" });
});
