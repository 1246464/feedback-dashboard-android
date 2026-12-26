const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const http = require("node:http");
const vm = require("node:vm");
const { JSDOM } = require("jsdom");
const { initializeApp, deleteApp } = require("firebase-admin/app");
const { createCensusApi, demoStore, sheetsAccounts, readGoogleSheet, firebaseStore, censusDatabaseUrl, sendAccessEmail } = require("../scripts/lib/censo-painel");
const { fixture } = require("./realtime-browser-server.cjs");
const { firebasePreviewStore } = require("../scripts/lib/censo-preview-store");

async function start(t, store = demoStore(), assumeExpress = false) {
  const api = createCensusApi(store);
  const server = http.createServer(async (req, res) => {
    if (assumeExpress && req.method === "POST") {
      const chunks = [];
      for await (const chunk of req) chunks.push(chunk);
      req.rawBody = Buffer.concat(chunks);
      req.body = JSON.parse(req.rawBody);
    }
    return api(req, res, req.url.split("?")[0].split("/").pop());
  });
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

test("Maternidade reconhece leitos no plural e importa os blocos ativos sem coluna de dieta", async (t) => {
  const store = demoStore();
  const identify = store.identify;
  store.identify = async () => ({ ...await identify(), demo: false });
  store.readRows = async () => ({ publicLink: true, rows: [
    ["Data"], ["ALOJAMENTO CONJUNTO"], [],
    ["LEITOS", "NOME DA PACIENTE", "ID"],
    ["201-1", "INTERDITADO"], ["201-2", "Pessoa fictícia A"], ["202-1", ""],
    ["CPN"], ["Leito", "Paciente", "ID"],
    ["209-1", "Pessoa fictícia B"], ["209-2", "Fechado"],
    ["Altas", "Pessoa fictícia de alta"], ["300-1", "Pessoa fora do bloco"]
  ] });
  const { send } = await start(t, store);
  const { body: { source } } = await send("test", {
    tipo: "google_sheets", nome: "Maternidade fictícia",
    link: "https://docs.google.com/spreadsheets/d/ficticia/edit?gid=0"
  });
  assert.equal(source.status, "Pronta", source.message);
  assert.equal(source.headerRow, 4);
  const { status, body: preview } = await send("preview", {
    ...mapping, id: source.id, columns: { leito: 0, nome: 1 },
    dietMode: "padrao", defaultDiet: "Geral", defaultMeals: ["Almoço"],
    endMarker: "Altas", ignoredLabels: "Fechado"
  });
  assert.equal(status, 200, preview.message);
  assert.deepEqual(preview.items.map(({ leito, dieta }) => [leito, dieta]), [
    ["201-2", "Geral"], ["209-1", "Geral"]
  ]);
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

test("gestor envia CSV em Integrações, mapeia no Censo e publica após revisar", async (t) => {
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
  sourceForm.elements.tipo.value = "csv_arquivo";
  sourceForm.elements.tipo.dispatchEvent(new window.Event("change"));
  const file = new window.File([
    "Leito;Pessoa;ID;Dieta;Almoço\n101-1;Paciente fictício A;F1;Pastosa;X"
  ], "censo.csv", { type: "text/csv" });
  Object.defineProperty(sourceForm.elements.upload, "files", { value: [file] });
  sourceForm.dispatchEvent(new window.Event("submit", { cancelable: true }));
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

test("Excel enviado usa a aba escolhida e guarda apenas a configuração", async (t) => {
  const { send } = await start(t);
  const arquivo = fs.readFileSync(path.join(__dirname, "fixtures", "censo-teste.xlsx"), "base64");
  const rejected = await send("test", { nome: "Excel fictício", tipo: "excel_arquivo", headerRow: 2, aba: "Inexistente", arquivo });
  assert.equal(rejected.status, 422);
  assert.match(rejected.body.message, /nome da aba/);
  const { body: { source } } = await send("test", { nome: "Excel fictício", tipo: "excel_arquivo", headerRow: 2, aba: "Setor Teste", arquivo });
  assert.equal(source.tipo, "excel_arquivo");
  assert.equal(source.headers[3], "Regime");
  assert.doesNotMatch(JSON.stringify(source), /Pessoa A|arquivo":/);
  const draft = {
    ...mapping, id: source.id, columns: { nome: 0, leito: 2, dieta: 3, identificador: 1, almoco: 4 }
  };
  assert.equal((await send("preview", draft)).status, 400);
  const { body: preview } = await send("preview", { ...draft, arquivo });
  assert.equal(preview.count, 1);
  assert.equal(preview.items[0].nomeExibicao, "Pessoa A");
  const { body: result } = await send("publish", { token: preview.token });
  assert.equal(result.records[0].origem, "EXCEL_ARQUIVO");
  assert.equal(result.records[0].identificadorOrigem, "001");
  const list = await send("sources");
  assert.equal(list.body.sources.length, 1);
  assert.doesNotMatch(JSON.stringify(list), /Pessoa A|arquivo":/);
});

test("reenvio com cabeçalho diferente exige rever as colunas antes de publicar", async (t) => {
  const { send } = await start(t);
  const arquivo = Buffer.from("Leito;Pessoa;ID;Dieta;Almoço\n101-1;Paciente fictício;A1;Geral;X").toString("base64");
  const novo = Buffer.from("Leito;Paciente;ID;Dieta;Almoço\n101-1;Paciente fictício;A1;Geral;X").toString("base64");
  const { body: { source } } = await send("test", { nome: "CSV fictício", tipo: "csv_arquivo", headerRow: 1, delimitador: ";", arquivo });
  const draft = { ...mapping, id: source.id, arquivo };
  const { body: preview } = await send("preview", draft);
  assert.equal((await send("publish", { token: preview.token })).status, 200);
  assert.equal((await send("preview", { ...draft, arquivo: novo })).status, 409);
  const updated = await send("test", { id: source.id, arquivo: novo });
  assert.equal(updated.status, 200);
  assert.equal(updated.body.source.mapping.unidadeId, "matriz");
  assert.equal(updated.body.source.mapping.columns, undefined);
  const invalid = await send("test", { id: source.id, arquivo: "x".repeat(2_796_208) });
  assert.equal(invalid.status, 413);
});

test("o conector do painel lê um Google Sheets fictício por link e preserva o estado de autorização", async (t) => {
  const store = demoStore();
  const identify = store.identify;
  store.identify = async () => ({ ...await identify(), demo: false });
  let shared = false;
  store.readRows = (source) => readGoogleSheet(source, {}, {
    token: async () => "ficticio",
    request: async (url, options) => {
      assert.equal(new URL(url).hostname, "sheets.googleapis.com");
      assert.match(url, /planilha_ficticia\/values\//);
      assert.equal(options.headers.authorization, "Bearer ficticio");
      return shared ? Response.json({ values: [
        ["Leito", "Pessoa", "ID", "Dieta", "Almoço"], ["101-1", "Pessoa fictícia", "A1", "Pastosa", "X"]
      ] }) : new Response(null, { status: 403 });
    }
  });
  const { send } = await start(t, store);
  const { body: { source } } = await send("test", {
    nome: "Sheets fictício", tipo: "google_sheets", headerRow: 1,
    link: "https://docs.google.com/spreadsheets/d/planilha_ficticia/edit", range: "'Censo'!A1:E20"
  });
  assert.equal(source.status, "Aguardando autorização");
  shared = true;
  assert.equal((await send("test", { id: source.id })).body.source.status, "Pronta");
  const { body: preview } = await send("preview", { ...mapping, id: source.id });
  assert.equal(preview.items[0].dieta, "Pastosa");
});

test("confirma o arquivo revisado após trocar a instância sem guardar dados da planilha", async (t) => {
  const entries = new Map();
  function ref(key) {
    return {
      child: (segment) => ref(`${key}/${segment}`),
      async transaction(update) {
        const current = entries.get(key) || null;
        const value = update(structuredClone(current));
        if (value !== undefined) entries.set(key, value);
        return { committed: value !== undefined, snapshot: { val: () => structuredClone(value) } };
      }
    };
  }
  const store = demoStore();
  store.previewStore = firebasePreviewStore({ ref });
  const first = await start(t, store, true);
  const second = await start(t, store, true);
  const arquivo = Buffer.from("Leito;Pessoa;ID;Dieta;Almoço\n101-1;Pessoa fictícia;A1;Geral;X").toString("base64");
  const altered = Buffer.from("Leito;Pessoa;ID;Dieta;Almoço\n101-1;Pessoa fictícia;A1;Pastosa;X").toString("base64");
  const { body: { source } } = await first.send("test", { nome: "CSV fictício", tipo: "csv_arquivo", headerRow: 1, arquivo });
  const { body: preview } = await first.send("preview", { ...mapping, id: source.id, arquivo });
  assert.equal(preview.reenviarArquivo, true);
  assert.doesNotMatch(JSON.stringify([...entries.values()]), /Pessoa fictícia|101-1|arquivo/);
  assert.equal((await second.send("publish", { token: preview.token, arquivo: altered })).status, 409);
  const result = await second.send("publish", { token: preview.token, arquivo });
  assert.equal(result.status, 200);
  assert.equal(result.body.records[0].dieta, "Geral");
  assert.equal((await first.send("publish", { token: preview.token, arquivo })).status, 409);
});

test("o censo inicializa sem depender de um segredo Google Sheets bem-formado", async (t) => {
  const app = initializeApp({
    projectId: "demo-menugestor-censo",
    databaseURL: "https://demo-menugestor-censo-default-rtdb.firebaseio.com"
  }, "censo-google-invalido");
  t.after(() => deleteApp(app));
  const warnings = [];
  const store = firebaseStore({ CENSO_CONTAS_PLANILHAS_JSON: "valor fictício inválido" }, {
    runtimeApp: app, warn: (message) => warnings.push(message),
    sheetsRequest: async () => new Response(null, { status: 403 })
  });
  await assert.rejects(store.identify({ headers: {} }), { status: 401 });
  assert.deepEqual(store.sheetsIdentity({ company: "teste" }), { status: "pendente" });
  await assert.rejects(store.readRows({ spreadsheetId: "ficticio" }, { company: "teste" }), { status: 422 });
  assert.equal(warnings.length, 1);
  assert.doesNotMatch(warnings[0], /valor fictício inválido/);
});

test("cadastra e relê duas abas públicas pelo gid sem conta de leitura", async (t) => {
  const app = initializeApp({ databaseURL: "https://demo-censo-publico.firebaseio.com" }, "censo-abas-publicas");
  t.after(() => deleteApp(app));
  let diet = "Geral";
  const sheets = firebaseStore({}, { runtimeApp: app, sheetsRequest: async (url, options) => {
    assert.equal(options.redirect, "manual");
    assert.equal(options.headers, undefined);
    const gid = url.searchParams.get("gid");
    if (url.hostname === "docs.google.com") {
      assert.equal(url.pathname, "/spreadsheets/d/planilha_ficticia/export");
      assert.equal(url.searchParams.get("format"), "csv");
      if (gid === "789") return Response.redirect("https://accounts.google.com/ServiceLogin", 302);
      return Response.redirect(`https://doc-0g-1c-sheets.googleusercontent.com/export?gid=${gid}`, 307);
    }
    assert.equal(url.hostname, "doc-0g-1c-sheets.googleusercontent.com");
    if (!["0", "123"].includes(gid)) return new Response(null, { status: 400 });
    return new Response(`Setor fictício\nLeito,Pessoa,ID,"- DIETA -\nSNE / GTT",Almoço\n101-1,"Pessoa, ${gid}",A1,${gid === "0" ? diet : "Pastosa"},X`, {
      headers: { "content-type": "text/csv; charset=utf-8" }
    });
  } });
  const store = demoStore();
  const identify = store.identify;
  store.identify = async () => ({ ...await identify(), demo: false });
  store.readRows = sheets.readRows;
  const { send } = await start(t, store);
  const create = async (gid) => (await send("test", {
    nome: "", tipo: "google_sheets",
    link: `https://docs.google.com/spreadsheets/d/planilha_ficticia/edit#gid=${gid}`
  })).body.source;
  const first = await create(0);
  const second = await create(123);
  assert.notEqual(first.id, second.id);
  for (const [source, gid] of [[first, 0], [second, 123]]) {
    assert.equal(source.status, "Pronta");
    assert.match(source.message, /Link público verificado/);
    assert.equal(source.headerRow, 2);
    assert.equal(source.gid, gid);
    assert.doesNotMatch(JSON.stringify(source), /Pessoa, /);
  }
  diet = "Leve";
  const firstPreview = await send("preview", { ...mapping, id: first.id });
  const secondPreview = await send("preview", { ...mapping, id: second.id });
  assert.equal(firstPreview.body.items[0].dieta, "Leve");
  assert.equal(secondPreview.body.items[0].dieta, "Pastosa");
  assert.equal((await create(456)).status, "Falha no teste");
  assert.equal((await create(789)).status, "Aguardando autorização");
});

test("solicita acesso somente para uma fonte pendente da própria empresa", async (t) => {
  const store = demoStore();
  const identify = store.identify;
  store.identify = async () => ({ ...await identify(), demo: false });
  store.readRows = async () => { throw Object.assign(new Error("Autorização pendente"), { status: 403 }); };
  let delivery;
  store.requestAccess = async (ctx, source, owner) => {
    delivery = { company: ctx.company, id: source.spreadsheetId, owner };
  };
  const { send } = await start(t, store);
  const { body: { source } } = await send("test", {
    nome: "Fonte privada", tipo: "google_sheets", link: "https://docs.google.com/spreadsheets/d/ficticia_privada/edit?gid=0"
  });
  assert.equal((await send("request-access", { id: source.id, email: "errado" })).status, 400);
  assert.equal((await send("request-access", { id: "aaaaaaaa-0000-4000-a000-000000000000", email: "dono@example.test" })).status, 409);
  assert.equal(delivery, undefined);
  assert.equal((await send("request-access", { id: source.id, email: "dono@example.test" })).status, 200);
  assert.deepEqual(delivery, { company: "demo_empresa", id: "ficticia_privada", owner: "dono@example.test" });
  assert.equal((await send("sources")).body.sources[0].status, "Aguardando autorização");
});

test("envio usa o destinatário indicado e só pede concessão de Leitor", async () => {
  await sendAccessEmail({ from: "aviso@example.test", apiKey: "chave-ficticia" }, {
    owner: "dono@example.test", reader: "conta@example.test", spreadsheetId: "ficticia", company: "demo", now: 1000
  }, async (url, options) => {
    assert.equal(url, "https://api.resend.com/emails");
    assert.equal(options.redirect, "error");
    assert.match(options.headers["idempotency-key"], /^censo-acesso-[a-f0-9]{64}$/);
    const email = JSON.parse(options.body);
    assert.deepEqual(email.to, ["dono@example.test"]);
    assert.match(email.text, /compartilhe a planilha como Leitor com conta@example\.test/);
    assert.doesNotMatch(options.body, /chave-ficticia/);
    return new Response(null, { status: 200 });
  });
});

test("recusa redirecionamento fora do download do Google e respostas que não são CSV", async (t) => {
  const app = initializeApp({ databaseURL: "https://demo-censo-publico.firebaseio.com" }, "censo-redirect-publico");
  t.after(() => deleteApp(app));
  const ctx = { company: "teste" };
  let calls = 0;
  const store = firebaseStore({}, { runtimeApp: app, sheetsRequest: async (url) => {
    calls++;
    if (url.searchParams.get("gid") === "0") return Response.redirect("https://example.test/export", 307);
    return new Response("<html>Resposta fictícia</html>", { headers: { "content-type": "text/html" } });
  } });
  await assert.rejects(store.readRows({ spreadsheetId: "ficticia", gid: 0 }, ctx), /endereço de download válido/);
  assert.equal(calls, 1);
  await assert.rejects(store.readRows({ spreadsheetId: "ficticia", gid: 1 }, ctx), /não retornou o CSV/);
});

test("lista três abas públicas e cadastra somente as escolhidas sem duplicar fontes", async (t) => {
  const app = initializeApp({ databaseURL: "https://demo-censo-publico.firebaseio.com" }, "censo-lista-abas");
  t.after(() => deleteApp(app));
  const sheets = firebaseStore({}, { runtimeApp: app, sheetsRequest: async (url, options) => {
    assert.equal(url.hostname, "docs.google.com");
    assert.match(url.pathname, /\/planilha_ficticia\/htmlview$/);
    assert.equal(options.redirect, "manual");
    assert.equal(options.headers, undefined);
    return new Response([
      'items.push({name: "Emergência", pageUrl: "https://docs.google.com/", gid: "123",initialSheet: false});',
      'items.push({name: "Interna\\xE7\\xE3o", pageUrl: "https://docs.google.com/", gid: "0",initialSheet: false});',
      'items.push({name: "Apoio", pageUrl: "https://docs.google.com/", gid: "789",initialSheet: false});'
    ].join(""), { headers: { "content-type": "text/html" } });
  } });
  const store = demoStore();
  const identify = store.identify;
  store.identify = async () => ({ ...await identify(), demo: false });
  store.listTabs = sheets.listTabs;
  const { url, send } = await start(t, store);
  const link = "https://docs.google.com/spreadsheets/d/planilha_ficticia/edit?gid=123#gid=123";
  const { body: discovered } = await send("tabs", { link });
  assert.deepEqual(discovered.tabs, [{ gid: 123, name: "Emergência" }, { gid: 0, name: "Internação" }, { gid: 789, name: "Apoio" }]);
  assert.equal(discovered.selectedGid, 123);
  assert.equal((await send("tabs", { link: "https://example.test/spreadsheets/d/ficticia" })).status, 400);

  const dom = new JSDOM('<div id="body"></div>', { url, runScripts: "outside-only" });
  t.after(() => dom.window.close());
  const window = dom.window;
  Object.assign(window, {
    AbortSignal,
    isDemoMode: () => false, currentAuthUser: () => ({ getIdToken: async () => "ficticio" }),
    fetch: (input, options) => fetch(new URL(input, url), options),
    backendBaseUrl: url, escapeHtml: (value) => String(value ?? "")
  });
  window.eval(fs.readFileSync(path.join(__dirname, "../site-menugestor/censo-painel.js"), "utf8"));
  const body = window.document.querySelector("#body");
  window.renderCensusIntegration(body, [], {});
  const form = body.querySelector("form");
  form.elements.link.value = link;
  form.requestSubmit(form.querySelector("[data-census-source-submit]"));
  const until = async (condition) => {
    for (let attempt = 0; attempt < 80; attempt++) {
      if (condition()) return;
      await new Promise((resolve) => setTimeout(resolve, 15));
    }
    assert.fail(body.textContent);
  };
  await until(() => body.querySelectorAll("[name=censusTab]").length === 3);
  assert.equal(body.querySelector("[name=censusTab]:checked").value, "123");
  body.querySelector('[name=censusTab][value="0"]').checked = true;
  form.requestSubmit(form.querySelector("[data-census-source-submit]"));
  await until(() => body.textContent.includes("2 aba(s) pronta(s)"));
  const { body: { sources } } = await send("sources");
  assert.deepEqual(sources.map(({ nome, gid }) => [nome, gid]), [["Emergência", 123], ["Internação", 0]]);
  const { body: repeated } = await send("test", {
    tipo: "google_sheets", nome: "Duplicada", link, abaSelecionada: true
  });
  assert.equal(repeated.source.id, sources[0].id);
  assert.equal(repeated.source.nome, "Emergência");
  const { body: checked } = await send("tabs", { link });
  assert.deepEqual(checked.tabs.map((tab) => Boolean(tab.sourceId)), [true, true, false]);
  for (const source of sources) {
    const preview = await send("preview", { ...mapping, id: source.id, setorNome: source.nome });
    assert.equal(preview.body.count, 3);
    assert.equal((await send("publish", { token: preview.body.token })).status, 200);
  }
  const records = await store.published(null, mapping.data);
  assert.equal(records.length, 6);
  assert.deepEqual([...new Set(records.map((item) => item.setorNome))].sort(), ["Emergência", "Internação"]);
});

test("usa o endereço conhecido apenas para o projeto de produção", () => {
  const app = { options: { projectId: "insights-cardapio" } };
  assert.equal(censusDatabaseUrl({}, app).origin, "https://insights-cardapio-default-rtdb.firebaseio.com");
  assert.equal(censusDatabaseUrl({ CENSO_DATABASE_URL: "https://teste.firebaseio.com" }, app).origin, "https://teste.firebaseio.com");
  assert.throws(() => censusDatabaseUrl({}, { options: { projectId: "projeto-desconhecido" } }), {
    code: "CENSO_DATABASE_URL_INVALIDA"
  });
});

test("reconhece o PS Central pelo gid e encontra o cabeçalho abaixo do título", async (t) => {
  const store = demoStore();
  const identify = store.identify;
  store.identify = async () => ({ ...await identify(), demo: false });
  let calls = 0;
  store.readRows = (source) => readGoogleSheet(source, {}, {
    token: async () => { calls++; return "ficticio"; },
    request: async (url) => {
      const endpoint = new URL(url);
      if (endpoint.searchParams.has("fields")) {
        return Response.json({ sheets: [
          { properties: { sheetId: 0, title: "Maternidade", index: 0, gridProperties: { rowCount: 100, columnCount: 20 } } },
          { properties: { sheetId: 123, title: "PS Central", index: 1, gridProperties: { rowCount: 100, columnCount: 20 } } }
        ] });
      }
      assert.match(decodeURIComponent(endpoint.pathname), /'PS Central'!A1:T100$/);
      return Response.json({ values: [
        ["CONTROLE DE PACIENTES PS CENTRAL"],
        ["Leito", "Nome completo do paciente", "ID", "Dieta - SNE/GTT", "Almoço"],
        ["101-1", "Pessoa fictícia", "A1", "Pastosa", "X"]
      ] });
    }
  });
  const { send } = await start(t, store);
  const request = { nome: "", tipo: "google_sheets", link: "https://docs.google.com/spreadsheets/d/tabela_ficticia/edit#gid=123" };
  const response = await send("test", request);
  assert.equal(response.status, 200);
  const { source } = response.body;
  assert.equal(source.status, "Pronta");
  assert.equal(source.nome, "PS Central");
  assert.equal(source.gid, 123);
  assert.equal(source.headerRow, 2);
  assert.equal(calls, 1);
  const preview = await send("preview", { ...mapping, id: source.id });
  assert.equal(preview.body.items[0].dieta, "Pastosa");
  const missing = await send("test", { ...request, link: request.link.replace("123", "234") });
  assert.equal(missing.body.source.status, "Falha no teste");
  assert.match(missing.body.source.message, /aba do link não foi encontrada/);
});

test("explica como importar um arquivo Excel aberto pelo Google Drive", async () => {
  await assert.rejects(readGoogleSheet({ spreadsheetId: "excel_ficticio" }, {}, {
    token: async () => "ficticio",
    request: async () => Response.json({ error: { message: "This operation is not supported for this document" } }, { status: 400 })
  }), /Arquivo Excel/);
});

test("fonte sem coluna de dieta exige revisão manual ou permite dieta padrão com exceções", async (t) => {
  const store = demoStore();
  store.readRows = async () => [
    ["", "Nome da paciente"], ["201-1", "Pessoa fictícia A"], ["", "Nome da paciente"],
    ["202-2", "Pessoa fictícia B"], ["Altas"], ["203-3", "Não incluir"]
  ];
  const { send } = await start(t, store);
  const { body: { source } } = await send("test", { nome: "Maternidade fictícia", tipo: "demo", headerRow: 1 });
  const fields = { ...mapping, id: source.id, columns: { nome: 1, leito: 0 }, defaultMeals: ["Almoço"], endMarker: "Altas" };
  const manual = await send("preview", { ...fields, dietMode: "manual" });
  assert.equal(manual.body.count, 2);
  assert.equal((await send("publish", { token: manual.body.token })).status, 400);
  const standard = await send("preview", { ...fields, dietMode: "padrao", defaultDiet: "Geral" });
  const example = standard.body.items[0];
  const { body: published } = await send("publish", { token: standard.body.token, diets: { [example.pessoaKey]: "Pastosa" } });
  assert.equal(published.count, 2);
  assert.deepEqual(published.records.map((row) => row.dieta).sort(), ["Geral", "Pastosa"]);
  assert.equal((await send("sources")).body.sources[0].mapping.endMarker, "Altas");
});

test("a prévia do dia não cria café ou almoço para uma admissão após o meio-dia", async (t) => {
  t.mock.method(Date, "now", () => Date.parse("2026-12-14T15:01:00Z"));
  const store = demoStore();
  const identify = store.identify;
  store.identify = async () => ({ ...await identify(), demo: false, zone: "America/Sao_Paulo" });
  const { send } = await start(t, store);
  const { body: { source } } = await send("test", { nome: "Setor", tipo: "google_sheets", headerRow: 1,
    link: "https://docs.google.com/spreadsheets/d/planilha_ficticia/edit?gid=0" });
  const result = await send("preview", { ...mapping, data: "2026-12-14", id: source.id,
    columns: { leito: 0, nome: 1, dieta: 3 }, defaultMeals: ["Café da manhã", "Almoço", "Lanche", "Jantar", "Ceia"] });
  assert.equal(result.status, 200);
  assert.deepEqual([...new Set(result.body.items.map((item) => item.refeicao))], ["Lanche", "Jantar", "Ceia"]);
  assert.equal((await send("publish", { token: result.body.token })).body.count, 9);
});

test("uma linha incompleta vira pendência e mantém as demais refeições válidas", async (t) => {
  const { send } = await start(t);
  const arquivo = Buffer.from("Leito;Pessoa;Dieta\n101;Pessoa A;Geral\n102;Pessoa B;\n;Pessoa C;Pastosa\n103;;Pastosa\n104;;").toString("base64");
  const { body: { source } } = await send("test", { nome: "Setor fictício", tipo: "csv_arquivo", headerRow: 1, arquivo });
  const { body: preview } = await send("preview", { ...mapping, id: source.id, arquivo,
    columns: { leito: 0, nome: 1, dieta: 2 }, defaultMeals: ["Almoço"] });
  assert.deepEqual(preview.items.map((record) => [record.leito, record.status, record.dadosFaltantes]),
    [["101", "PENDENTE", []], ["102", "DADOS_PENDENTES", ["dieta"]], ["", "DADOS_PENDENTES", ["leito"]],
      ["103", "DADOS_PENDENTES", ["nomeExibicao"]]]);
  const { body: published } = await send("publish", { token: preview.token });
  assert.equal(published.count, 4);
  assert.equal(published.records[1].dieta, "");
});

test("teste por link detecta o cabeçalho mesmo sem dieta e pode deixar a confirmação para o aplicativo", async (t) => {
  const store = demoStore();
  const identify = store.identify;
  store.identify = async () => ({ ...await identify(), demo: false });
  store.readRows = async () => [["Leito", "Paciente"], ["101-1", "Pessoa A"]];
  const { send } = await start(t, store);
  const { body: { source } } = await send("test", { tipo: "google_sheets",
    link: "https://docs.google.com/spreadsheets/d/ficticia/edit?gid=0" });
  assert.equal(source.status, "Pronta");
  const { body: preview } = await send("preview", { ...mapping, id: source.id,
    columns: { leito: 0, nome: 1 }, defaultMeals: ["Almoço"], dietMode: "copeira", monitor: "automatico" });
  assert.equal(preview.items[0].status, "DADOS_PENDENTES");
  assert.equal((await send("publish", { token: preview.token })).body.count, 1);
});
