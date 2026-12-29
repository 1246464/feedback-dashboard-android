const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const {JSDOM, VirtualConsole} = require('jsdom');
const {fixture} = require('./realtime-browser-server.cjs');
const root = path.join(__dirname,'../site-menugestor');
const pause = () => new Promise(resolve => setTimeout(resolve,180));
async function open({ verified = true } = {}) {
  const errors=[]; const console=new VirtualConsole();
  console.on('jsdomError',e=>errors.push(e.message)); console.on('error',(...args)=>errors.push(args.join(' ')));
  const html=fs.readFileSync(path.join(root,'dashboard.html'),'utf8').replace(/<script[^>]*>[\s\S]*?<\/script>/g,'');
  const dom=new JSDOM(html,{url:'https://example.invalid/dashboard.html#produtos',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:console});
  dom.window.scrollTo=()=>{}; dom.window.HTMLElement.prototype.scrollIntoView=()=>{}; dom.window.HTMLElement.prototype.scrollTo=()=>{}; dom.window.eval(fixture);
  dom.window.firebase.auth().currentUser.emailVerified = verified;
  for(const file of ['operational-planning.js','realtime-sync.js','access-policy.js','censo-painel.js','dashboard.js']) vm.runInContext(fs.readFileSync(path.join(root,file),'utf8'), dom.getInternalVMContext(), { filename: file });
  const deadline = Date.now() + 5000;
  const expected = verified ? 'atualização automática' : 'Confirmação de e-mail pendente';
  while (Date.now() < deadline && !dom.window.document.querySelector('#headerSource')?.textContent.includes(expected)) await pause();
  return {dom,document:dom.window.document,errors};
}
test('painel bloqueia administrador com e-mail pendente e oferece reenvio', async () => {
  const h = await open({ verified: false });
  try {
    const root = h.document.querySelector('#dashboardRoot');
    assert.match(root.textContent, /Confirme seu e-mail/);
    assert.ok(!h.dom.window.fixtureListenerPaths().length);
    let sent = 0;
    h.dom.window.firebase.auth().currentUser.sendEmailVerification = async () => { sent++; };
    root.querySelector('[data-email-verification="send"]').click();
    await pause();
    assert.equal(sent, 1);
    assert.match(root.textContent, /Link enviado/);
  } finally { h.dom.window.close(); }
});
test('painel completo atualiza estoque e exclusão sem recarregar a página',async()=>{
  const h=await open(); try {
    const root=h.document.querySelector('#dashboardRoot');
    assert.match(root.textContent,/Arroz teste/); assert.match(root.textContent,/10 kg/);
    h.document.querySelector('#simulate-stock').click(); await pause();
    assert.match(root.textContent,/26 kg/); assert.equal(h.document.querySelector('#dashboardRoot'),root);
    h.document.querySelector('#simulate-delete').click(); await pause();
    assert.doesNotMatch(root.textContent,/Arroz teste/); assert.deepEqual(h.errors,[]);
  } finally {h.dom.window.close();}
});
test('painel completo mantém formulário aberto e mostra atualização ao cancelar',async()=>{
  const h=await open(); try {
    h.dom.window.eval('openCatalogModal("produto")');
    const input=h.document.querySelector('[data-catalog-form] input'); input.value='Rascunho preservado'; input.focus();
    h.document.querySelector('#simulate-stock').click(); await pause();
    assert.equal(input.value,'Rascunho preservado'); assert.equal(input.isConnected,true);
    assert.match(h.document.querySelector('#headerSource').textContent,/conclua a edição/);
    h.document.querySelector('[data-close-operational]').click(); await pause();
    assert.match(h.document.querySelector('#dashboardRoot').textContent,/26 kg/); assert.deepEqual(h.errors,[]);
  } finally {h.dom.window.close();}
});

test('revogação de estoque limpa dados e fecha o editor sem aguardar o formulário',async()=>{
  const h=await open(); try {
    assert.ok(!h.dom.window.fixtureListenerPaths().includes('empresas/teste'));
    h.dom.window.eval('openCatalogModal("produto")');
    h.dom.window.fixtureProfile({empresaId:'teste',ativo:true,tipo:'admin',cargo:'GERENTE',unidadeId:'matriz',permissoes:{estoque:false}});
    for(let i=0;i<20 && !h.document.querySelector('#dashboardRoot').textContent.includes('Acesso não autorizado');i++) await pause();
    assert.equal(h.document.querySelector('[data-operational-modal]'),null);
    assert.match(h.document.querySelector('#dashboardRoot').textContent,/Acesso não autorizado/);
    assert.doesNotMatch(h.document.querySelector('#dashboardRoot').textContent,/Arroz teste/);
    assert.ok(!h.dom.window.fixtureListenerPaths().includes('empresas/teste/ingredientes'));
    assert.deepEqual(h.errors,[]);
  } finally {h.dom.window.close();}
});

test('troca de cargo remove os módulos do cargo anterior com o painel aberto', async () => {
  const h = await open();
  try {
    const { window } = h.dom;
    const root = h.document.querySelector('#dashboardRoot');
    assert.match(root.textContent, /Arroz teste/);
    window.fixtureProfile({ empresaId: 'teste', ativo: true, tipo: 'usuario', cargo: 'Copeira', unidadeId: 'matriz' });
    for (let attempt = 0; attempt < 20 && !root.textContent.includes('Acesso não autorizado'); attempt++) await pause();
    assert.doesNotMatch(root.textContent, /Arroz teste/);
    assert.match(root.textContent, /Acesso não autorizado/);
    assert.ok(!window.fixtureListenerPaths().includes('empresas/teste/ingredientes'));
    assert.ok(window.fixtureListenerPaths().includes('solicitacoesRefeicaoEmpresas/teste'));
    assert.deepEqual(h.errors, []);
  } finally { h.dom.window.close(); }
});

test('bloqueio do usuário elimina os dados já carregados',async()=>{
  const h=await open(); try {
    h.dom.window.fixtureProfile({empresaId:'teste',ativo:false,tipo:'admin',cargo:'GERENTE',unidadeId:'matriz'});
    for(let i=0;i<20 && !h.document.querySelector('#dashboardRoot').textContent.includes('inativo');i++) await pause();
    assert.match(h.document.querySelector('#dashboardRoot').textContent,/inativo/);
    assert.doesNotMatch(h.document.querySelector('#dashboardRoot').textContent,/Arroz teste/);
    assert.deepEqual(h.errors,[]);
  } finally {h.dom.window.close();}
});

test('prévia de cardápio respeita horário, plantão, referência e opção de notificações', async () => {
  const h = await open();
  try {
    const result = h.dom.window.eval(`(() => {
      isMenuInSevenDayWindow = () => true;
      const usuario = { active: true, funcionario: true, role: "Cozinheiro", horario: "06:00-18:00", plantao: "Plantão B" };
      currentData.settings.plantaoReferencia = { data: "2026-12-13", plantao: "B" };
      dashboardFilters.cardapios = { unidade: "todas", cargo: "todos" };
      const domingo = { turno: "Almoço", dataIso: "2026-12-13" };
      const segunda = { turno: "Almoço", dataIso: "2026-12-14" };
      const cincoPorDois = { ...usuario, horario: "07:00-17:00" };
      currentData.users = [{ ...usuario, permissions: { notificacoes: false } }];
      return JSON.stringify([
        normalizePlantao("Plantão B"), normalizeHorario("06:00-18:00"),
        canUserSeeMenu(usuario, domingo), canUserSeeMenu(usuario, segunda),
        canUserSeeMenu(usuario, { ...domingo, turno: "Jantar" }),
        canUserSeeMenu(cincoPorDois, domingo), canUserSeeMenu(cincoPorDois, segunda),
        getMenuReach(domingo).users.length,
        normalizeRole({ cargo: "Copeira" }), normalizeRole({ cargo: "Médico" }),
        normalizeRole({ cargo: "Líder de Cozinha" })
      ]);
    })()`);
    assert.deepEqual(JSON.parse(result), ['B', '06:00-18:00', true, false, false, false, true, 0, 'Copeira', 'Médico', 'Líder de Cozinha']);
    assert.deepEqual(h.errors, []);
  } finally { h.dom.window.close(); }
});

test('gestor cadastra setor de solicitações e o usuário comum pode seguir o setor', async () => {
  const h = await open();
  try {
    const { window } = h.dom;
    window.eval('currentEmpresaId = "demo_empresa"; currentData = buildDemoData(); openMealRequestConfigModal()');
    const form = h.document.querySelector('[data-meal-request-config-form]');
    form.elements.novoSetor.value = 'Pediatria';
    await window.eval('saveMealRequestConfig(document.querySelector("[data-meal-request-config-form]"))');
    const result = JSON.parse(window.eval('JSON.stringify([currentData.mealRequestConfig.setores.pediatria, buildUserPermissions("Usuário comum")])'));
    assert.deepEqual(result[0], { nome: 'Pediatria', criar: true, ativo: true });
    assert.equal(Object.hasOwn(result[1], 'solicitacoesRefeicaoCriar'), false);
    window.eval('openEmployeeModal()');
    assert.equal(h.document.querySelector('#employeeSectorOptions option[value="Pediatria"]').value, 'Pediatria');
    assert.deepEqual(h.errors, []);
  } finally { h.dom.window.close(); }
});

test('Destinos atualiza a demanda de outra data e conserva o total servido após a saída', async () => {
  const h = await open();
  try {
    const { window } = h.dom;
    await window.eval(`(async () => {
      const data = "2026-12-16";
      const record = { data, unidadeId: "matriz", unidadeNome: "Matriz", setorId: "maternidade",
        setorNome: "Maternidade", refeicao: "Almoço", dieta: "Pastosa", nomeExibicao: "Nome fictício reservado" };
      window.fixtureCensus(data, {
        servido: { ...record, id: "servido", status: "SERVIDO" },
        pendente: { ...record, id: "pendente", status: "PENDENTE" },
        dados: { ...record, id: "dados", status: "DADOS_PENDENTES" },
        jantar: { ...record, id: "jantar", refeicao: "Jantar", status: "PENDENTE" },
        suspenso: { ...record, id: "suspenso", status: "SUSPENSO" }
      });
      currentPage = "destinos";
      await loadCensusDate(data, "destinos");
    })()`);
    const section = () => h.document.querySelector('[aria-label="Demanda do censo"]');
    const rows = () => [...section().querySelectorAll('tbody tr')].map(row => [...row.cells].map(td => td.textContent.trim()));
    assert.deepEqual(rows(), [['Matriz', 'Maternidade', 'Pastosa', '1', '1', '1']]);
    assert.doesNotMatch(section().textContent, /Nome fictício reservado/);
    const records = JSON.parse(window.eval('JSON.stringify(currentData.censusRecords)'));
    const current = Object.fromEntries(records.map((record) => [record.id, record]));
    current.pendente.status = 'SAIU_CENSO';
    window.fixtureCensus('2026-12-16', current);
    for (let attempt = 0; attempt < 20 && rows()[0]?.[3] !== '0'; attempt++) await pause();
    assert.deepEqual(rows(), [['Matriz', 'Maternidade', 'Pastosa', '0', '1', '1']]);
    assert.ok(window.fixtureListenerPaths().includes('censosAlimentaresEmpresas/teste/2026-12-16'));
    assert.deepEqual(h.errors, []);
  } finally { h.dom.window.close(); }
});

test('Produção e Destinos somam só a parte automática que falta no mapa', async () => {
  const h = await open();
  try {
    const { window } = h.dom;
    window.eval(`
      currentEmpresaId = "demo_empresa";
      currentData = buildDemoData();
      const dia = "2026-12-18";
      const record = { data: dia, unidadeId: "matriz", setorNome: "Maternidade",
        refeicao: "Almoço", dieta: "Geral", status: "PENDENTE" };
      currentData.productionPlans = [{ id: "manual", dataIso: dia, unidadeId: "matriz", destino: "Maternidade",
        refeicao: "Almoço", dieta: "Geral", publico: "Paciente local", quantidade: 1, marmitas: 1 }];
      currentData.censusRecords = [{ ...record, id: "pessoa_a" }, { ...record, id: "pessoa_b" }];
      currentData.mealRequests = [{ ...record, id: "extra_a", dataServico: dia, status: "APROVADA", quantidadeRefeicoes: 2 }];
      dashboardFilters.destinos = { data: dia, refeicao: "Almoço" };
      currentPage = "destinos";
      render();
    `);
    const root = h.document.querySelector('#dashboardRoot');
    const destinationMap = root.querySelector('button[data-edit-production-plan="manual"]').closest('tbody');
    assert.equal(destinationMap.rows.length, 3);
    assert.deepEqual([...destinationMap.rows].map(row => Number(row.cells[4].textContent.trim())), [1, 1, 2]);
    assert.equal(destinationMap.querySelectorAll('[data-edit-production-plan]').length, 1);
    window.eval('currentPage = "producao"; render()');
    const rows = [...root.querySelectorAll('tbody tr[data-row-type="producao"]')];
    assert.deepEqual(rows.map(row => Number(row.cells[6].textContent.trim())), [1, 1, 2]);
    assert.match(root.textContent, /refeições planejadas/);
    assert.deepEqual(h.errors, []);
  } finally { h.dom.window.close(); }
});

test('piloto do censo mantém a dieta de cada entrega e separa paciente de acompanhante', async () => {
  const h = await open();
  try {
    const { window } = h.dom;
    window.eval('currentEmpresaId = "demo_empresa"; currentData = buildDemoData(); currentPage = "censo"; render()');
    const detail = () => h.document.querySelector('.census-detail').textContent;
    const select = (id) => h.document.querySelector(`[data-row-type="censo"][data-row-id="${id}"]`).click();
    const action = async (type) => {
      h.document.querySelector(`[data-census-pilot="${type}"]`).click();
      await new Promise((resolve) => setImmediate(resolve));
    };

    window.confirm = () => false;
    await action('ENTREGA');
    assert.match(detail(), /0 entregas/);

    window.confirm = () => true;
    await action('ENTREGA');
    assert.match(detail(), /1 entrega\b/);
    window.prompt = () => 'Pastosa';
    await action('DIETA');
    await action('ENTREGA');
    window.prompt = () => 'Preparo indisponível';
    await action('NAO_ENTREGUE');
    assert.match(detail(), /2 entregas/);
    assert.match(detail(), /Entrega registrada · Geral/);
    assert.match(detail(), /Entrega registrada · Pastosa/);
    assert.match(detail(), /Preparo indisponível/);

    select('censo_demo_4');
    assert.match(detail(), /0 entregas/);
    await action('ENTREGA');
    assert.match(detail(), /1 entrega\b/);
    assert.doesNotMatch(detail(), /Pastosa/);

    window.eval('currentData = buildDemoData(); render()');
    select('censo_demo_3');
    assert.match(detail(), /2 entregas/);
    assert.match(detail(), /Entrega registrada · Geral/);
    assert.match(detail(), /Entrega registrada · Pastosa/);
    const stored = JSON.parse(window.localStorage.getItem('menugestor.censo-piloto.v1'));
    assert.deepEqual(stored.censo_demo_3.filter((event) => event.tipo === 'ENTREGA').map((event) => event.dieta), ['Geral', 'Pastosa']);
    assert.equal(stored.censo_demo_4.length, 1);

    window.eval('currentEmpresaId = "empresa_real"; render()');
    assert.equal(h.document.querySelector('[data-census-pilot]'), null);
    assert.deepEqual(h.errors, []);
  } finally {
    h.dom.window.close();
  }
});

test('censo separa extras pendentes da fila e abre o pedido para aprovação', async () => {
  const h = await open();
  try {
    const { window } = h.dom;
    window.eval(`currentEmpresaId = "demo_empresa"; currentData = buildDemoData();
      currentPage = "censo";
      dashboardFilters.censo.unidade = "matriz";
      dashboardFilters.censo.refeicao = "Almoço";
      render()`);
    const dashboard = h.document.querySelector('#dashboardRoot');
    assert.match(dashboard.textContent, /Pedidos de refeição extra/);
    assert.match(dashboard.textContent, /Paciente demonstração[\s\S]*Aguardando aprovação/);
    assert.doesNotMatch(dashboard.textContent, /Paciente observação/);
    const snapshot = () => JSON.parse(window.eval('JSON.stringify(filteredCensusExtras(censusMealExtras()).map(item => item.status))'));
    assert.deepEqual(snapshot(), ['PENDENTE_APROVACAO', 'APROVADA', 'SERVIDA']);

    window.confirm = () => true;
    h.document.querySelector('[data-action="abrir-extra-censo"][data-id="solicitacao_1"]').click();
    assert.match(dashboard.querySelector('.meal-request-detail').textContent, /SR-2608-001/);
    h.document.querySelector('[data-meal-request-status="APROVADA"]').click();
    await new Promise((resolve) => setImmediate(resolve));
    window.eval('currentPage = "censo"; render()');
    assert.deepEqual(snapshot(), ['APROVADA', 'APROVADA', 'SERVIDA']);

    window.eval(`currentData = buildDemoData(); currentEmpresaId = "empresa_real";
      currentAccessProfile = {ativo:true,cargo:"Copeira",unidadeId:"matriz",plantao:"Plantão B"};`);
    assert.deepEqual(snapshot(), ['APROVADA']);
    assert.deepEqual(h.errors, []);
  } finally {
    h.dom.window.close();
  }
});

test('Cardápios acompanha a demanda da data selecionada sem alterar o filtro de Destinos', async () => {
  const h = await open();
  try {
    const { window } = h.dom;
    const dates = ['2026-12-20', '2026-12-21'];
    const menus = Object.fromEntries(dates.map(date => [date, {tarde: {
      pratoPrincipal: 'Arroz teste', proteinaPaciente: 'Frango', unidadeId: 'matriz', status: 'Aprovado'
    }}]));
    window.fixtureMenus(menus);
    dates.forEach((date, i) => window.fixtureCensus(date, Object.fromEntries(
      Array.from({length: i + 2}, (_, n) => [`pessoa_${n}`, {
        id: `pessoa_${n}`, data: date, unidadeId: 'matriz', setorNome: 'Maternidade',
        refeicao: 'Almoço', dieta: 'Geral', status: 'PENDENTE'
      }])
    )));
    window.eval('currentPage = "cardapios"; dashboardFilters.destinos.data = "2026-12-19"; render()');
    for (let i = 0; i < dates.length; i++) {
      const date = dates[i];
      window.eval(`selectedRows.cardapios = "${date}_tarde"; render()`);
      for (let attempt = 0; attempt < 20; attempt++) {
        if (window.eval(`currentData.demandSources.dates.includes("${date}")`)) break;
        await pause();
      }
      assert.equal(window.eval('estimateProduction(selectedMenu()).total'), i + 2);
      assert.ok(window.fixtureListenerPaths().includes(`censosAlimentaresEmpresas/teste/${date}`));
      assert.equal(window.eval('dashboardFilters.destinos.data'), '2026-12-19');
    }
    assert.ok(!window.fixtureListenerPaths().includes(`censosAlimentaresEmpresas/teste/${dates[0]}`));
    assert.deepEqual(h.errors, []);
  } finally { h.dom.window.close(); }
});

test('pacote aplicado retira o estoque do painel aberto e reabilita o módulo ao editar o catálogo', async () => {
  const h = await open();
  try {
    const root = h.document.querySelector('#dashboardRoot');
    const stock = h.document.querySelector('a[data-page="produtos"]');
    const menu = h.document.querySelector('a[data-page="cardapios"]');
    assert.equal(stock.hidden, false);
    h.dom.window.fixturePackage('basico', { nome: 'Básico', modulos: { cardapios: true } });
    const plan = h.document.querySelector('#sidebarPlanName');
    for (let attempt = 0; attempt < 20 && plan.textContent !== 'Plano Básico'; attempt++) await pause();
    assert.match(root.textContent, /Acesso não autorizado/);
    assert.doesNotMatch(root.textContent, /Arroz teste/);
    assert.equal(stock.hidden, true);
    assert.equal(menu.hidden, false);
    assert.equal(h.document.querySelector('#sidebarPlanName').textContent, 'Plano Básico');
    assert.ok(!h.dom.window.fixtureListenerPaths().includes('empresas/teste/ingredientes'));

    h.dom.window.fixturePackage('basico', { nome: 'Básico', modulos: { cardapios: true, estoque: true } });
    for (let attempt = 0; attempt < 20 && stock.hidden; attempt++) await pause();
    assert.equal(stock.hidden, false);
    assert.match(root.textContent, /Arroz teste/);
    assert.deepEqual(h.errors, []);
  } finally { h.dom.window.close(); }
});

test('administração da plataforma salva os módulos marcados e aplica o pacote à empresa', async () => {
  const html = fs.readFileSync(path.join(root, 'gerenciar-pacotes.html'), 'utf8');
  const dom = new JSDOM(html, { url: 'https://example.invalid/gerenciar-pacotes.html?empresaId=teste',
    runScripts: 'outside-only' });
  try {
    const { window } = dom;
    const { document } = window;
    const catalog = {};
    const assignments = {};
    let catalogListener;
    let authListener;
    window.firebase = {
      initializeApp() {},
      auth: () => ({ onAuthStateChanged: listener => { authListener = listener; } }),
      database: () => ({ ref: path => ({
        get: async () => ({ val: () => assignments[path] ?? null }),
        on: (event, listener) => { catalogListener = listener; listener({ val: () => catalog }); },
        off: () => { catalogListener = null; },
        set: async value => {
          if (path.startsWith('pacotesMenuGestor/')) {
            catalog[path.split('/')[1]] = value;
            catalogListener({ val: () => catalog });
          } else assignments[path] = value;
        }
      }) })
    };
    for (const file of ['access-policy.js', 'gerenciar-pacotes.js']) {
      vm.runInContext(fs.readFileSync(path.join(root, file), 'utf8'), dom.getInternalVMContext(), { filename: file });
    }
    const workspace = document.querySelector('#package-content');
    await authListener({ emailVerified: true, getIdTokenResult: async () => ({ claims: {} }) });
    assert.equal(workspace.hidden, true);
    await authListener({ emailVerified: true, getIdTokenResult: async () => ({ claims: { platformAdmin: true } }) });
    assert.equal(workspace.hidden, false);

    const editor = document.querySelector('#package-editor');
    editor.elements.nome.value = 'Básico';
    editor.querySelector('input[value="cardapios"]').checked = true;
    editor.requestSubmit(editor.querySelector('button'));
    await pause();
    const [id] = Object.keys(catalog);
    assert.ok(id);
    assert.deepEqual(JSON.parse(JSON.stringify(catalog[id])), { nome: 'Básico', modulos: { cardapios: true } });

    const assignment = document.querySelector('#package-assignment');
    assignment.elements.pacote.value = id;
    assignment.requestSubmit(assignment.querySelector('button'));
    await pause();
    assert.equal(assignments['assinaturasMenuGestor/teste'], id);
    assert.match(document.querySelector('#package-current').textContent, /Básico/);
  } finally { dom.window.close(); }
});
