const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const {JSDOM, VirtualConsole} = require('jsdom');
const {fixture} = require('./realtime-browser-server.cjs');
const root = path.join(__dirname,'../site-menugestor');
const pause = () => new Promise(resolve => setTimeout(resolve,180));
async function open() {
  const errors=[]; const console=new VirtualConsole();
  console.on('jsdomError',e=>errors.push(e.message)); console.on('error',(...args)=>errors.push(args.join(' ')));
  const html=fs.readFileSync(path.join(root,'dashboard.html'),'utf8').replace(/<script[^>]*>[\s\S]*?<\/script>/g,'');
  const dom=new JSDOM(html,{url:'https://example.invalid/dashboard.html#produtos',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:console});
  dom.window.scrollTo=()=>{}; dom.window.HTMLElement.prototype.scrollIntoView=()=>{}; dom.window.HTMLElement.prototype.scrollTo=()=>{}; dom.window.eval(fixture);
  for(const file of ['operational-planning.js','realtime-sync.js','access-policy.js','dashboard.js']) vm.runInContext(fs.readFileSync(path.join(root,file),'utf8'), dom.getInternalVMContext(), { filename: file });
  const deadline = Date.now() + 5000;
  while (Date.now() < deadline && !dom.window.document.querySelector('#headerSource')?.textContent.includes('atualização automática')) await pause();
  return {dom,document:dom.window.document,errors};
}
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
