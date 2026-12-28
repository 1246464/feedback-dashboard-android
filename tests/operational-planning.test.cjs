const test = require('node:test');
const assert = require('node:assert/strict');
const p = require('../site-menugestor/operational-planning.js');
const today = '2026-09-23';
const product = { nome: 'Frango', unidade: 'kg', unidadeId: 'a', estoqueNumero: 10, dataValidade: '2026-10-01' };
const component = { name: 'Frango', unit: 'kg', needed: 8, label: 'Colaboradores' };
const delivery = { item: 'Frango', unidade: 'kg', unidadeId: 'a', qtdPedida: 10, qtdEntregue: 2, status: 'Confirmada', dataIso: today, dataValidade: '2026-10-01' };
test('soma componentes e usa o saldo uma vez', () => {
  const [r] = p.supply([component, { ...component, label: 'Pacientes' }], [product], [], 'a', today, today);
  assert.equal(r.needed, 16); assert.equal(r.buy, 6); assert.equal(r.stock, 10);
});
test('não mistura unidades, medidas ou nomes parecidos', () => {
  const [r] = p.supply([component], [{...product, unidadeId: 'b'}, {...product, unidade: 'g'}, {...product, nome: 'Frango empanado'}], [], 'a', today, today);
  assert.equal(r.buy, null); assert.equal(r.confidence, 'Baixa');
});
test('exclui vencidos, canceladas, atrasadas, não confirmadas e entregas tardias', () => {
  const [r] = p.supply([component], [{...product, dataValidade: '2026-09-22'}], [
    {...delivery, status: 'Cancelada'}, {...delivery, status: 'Aguardando'},
    {...delivery, dataIso: '2026-09-22'}, {...delivery, dataIso: '2026-09-24'}
  ], 'a', today, today);
  assert.equal(r.buy, 8);
});
test('desconta somente a parcela pendente confirmada', () => {
  const [r] = p.supply([component], [{...product, estoqueNumero: 1}], [{...delivery, qtdEntregue: 7}], 'a', today, today);
  assert.equal(r.incoming, 3); assert.equal(r.buy, 4);
});
test('escopo ausente não vira compra zero', () => {
  const [r] = p.supply([component], [product], [], '', today, today);
  assert.equal(r.buy, null); assert.equal(r.status, 'Revisar dados');
});
test('cronologia diária e validade impedem saldo antecipado', () => {
  const r = p.purchase([{date: today, quantity: 8}, {date: '2026-09-24', quantity: 8}],
    [{available: '2026-09-24', expires: '2026-09-24', quantity: 10, incoming: true}]);
  assert.equal(r.buy, 8); assert.equal(r.incomingUsed, 8);
});
test('quantidades e datas inválidas são rejeitadas', () => {
  assert.throws(() => p.purchase([{date: today, quantity: NaN}], []));
  assert.equal(p.validDate('2026-02-31'), false);
});

 test('ficha aprovada escala ingredientes pelo público real e agrega repetições', () => {
   const sheets = [{id: 'f1', nome: 'Frango ao molho', unidadeId: 'a', status: 'Aprovada', rendimentoPorcoes: 100, ingredientes: 'Frango 10 kg; Óleo 1 L'}];
   const demands = p.recipeDemands([{name: 'Frango ao molho', portions: 200, needed: 30, unit: 'kg', label: 'Almoço'}], sheets, 'a');
   assert.equal(demands[0].needed, 20); assert.equal(demands[1].needed, 2);
 });
 test('ficha incompleta não inventa quantidade', () => {
   const demands = p.recipeDemands([{...component, portions: 100}], [{nome: 'Frango', unidadeId: 'a', status: 'Aprovada', rendimentoPorcoes: 100, ingredientes: 'Frango 10 kg; temperos'}], 'a');
   assert.equal(p.supply(demands, [product], [], 'a', today, today)[0].buy, null);
 });
 test('saldo parcial sem confirmação não reduz compra', () => {
   const r = p.supply([component], [{...product, estoqueNumero: 1}], [{...delivery, status: 'Entregue parcial', confirmada: false}], 'a', today, today)[0];
   assert.equal(r.buy, 7);
 });

function dashboardContext(data) {
  const fs = require('node:fs');
  const vm = require('node:vm');
  const source = fs.readFileSync(require('node:path').join(__dirname, '../site-menugestor/dashboard.js'), 'utf8');
  const names = ['demandSourceWarnings', 'productionDemandPlans', 'destinationPlansForSelection', 'destinationAudienceSummary',
    'destinationPerCapitaProjection', 'menuForProduction', 'estimateProduction', 'menuDemandComponents',
    'menuSupplyAnalysis', 'generatePurchaseOrder'];
  const functions = names.map(name => {
    return source.match(new RegExp(`^(?:async )?function ${name}\\([\\s\\S]*?^}`, 'm'))[0];
  }).join('\n');
  const context = { currentData: { demandSources: {dates: [today], extras: true, map: true}, ...data }, censusPilotRecord: x => x, OperationalPlanning: p, dateIso: v => v || '', dateIsoFromToday: () => today,
    dashboardFilters: {destinos: {data: today, refeicao: "Almoço"}}, productionPlanDateIso: p => p.dataIso,
    normalizeTurno: p.normalize, slugify: v => p.normalize(v).replace(/\s+/g, '_'), parseNumber: Number, isDemoMode: () => false };
  vm.createContext(context); vm.runInContext(functions, context);
  return context;
}
test('integração do painel consolida almoço e jantar sem duplicar estoque', () => {
  const menus = ['Almoço', 'Jantar'].map((turno, i) => ({id: String(i), unidadeId: 'a', dataIso: today, turno, prato: 'Arroz'}));
  const current = dashboardContext({menus, destinations: [], technicalSheets: [], deliveries: [],
    products: [{...product, nome: 'Arroz', estoqueNumero: 6}],
    perCapitas: [{item: 'Arroz', valor: .1, publico: 'Todos'}],
    productionPlans: menus.map(m => ({unidadeId: 'a', dataIso: today, refeicao: m.turno, quantidade: 50, publico: 'Colaborador'}))});
  const rows = current.menuSupplyAnalysis(menus[0]);
  assert.equal(rows.length, 1); assert.equal(rows[0].needed, 10); assert.equal(rows[0].buy, 4);
});
test('integração da previsão não soma público de outra unidade ou data', () => {
  const menu = {id: '1', unidadeId: 'a', dataIso: today, turno: 'Almoço', prato: 'Arroz'};
  const current = dashboardContext({menus: [menu], destinations: [], technicalSheets: [], deliveries: [], products: [],
    perCapitas: [{item: 'Arroz', valor: .1, publico: 'Todos'}], productionPlans: [
      {unidadeId: 'a', dataIso: today, refeicao: 'Almoço', quantidade: 50, publico: 'Colaborador'},
      {unidadeId: 'b', dataIso: today, refeicao: 'Almoço', quantidade: 900, publico: 'Colaborador'},
      {unidadeId: 'a', dataIso: '2026-09-24', refeicao: 'Almoço', quantidade: 900, publico: 'Colaborador'}]});
  assert.equal(current.estimateProduction(menu).total, 50);
});

 test('lista de destinos filtra data e refeição sem depender de cardápio aberto', () => {
   const current = dashboardContext({productionPlans: [
     {id: 'certo', dataIso: today, refeicao: 'Almoço'},
     {id: 'outro', dataIso: today, refeicao: 'Jantar'}], mealRequests: []});
   const rows = current.destinationPlansForSelection();
   assert.equal(rows.length, 1); assert.equal(rows[0].id, 'certo');
 });

test('desconta a cobertura manual do censo e dos extras na mesma refeição', () => {
  const census = Array.from({ length: 12 }, (_, i) => ({
    id: "paciente" + i, data: today, unidadeId: "A01", setorNome: "Maternidade", refeicao: "Almoço",
    dieta: "Geral", status: i === 0 ? "SERVIDO" : "PENDENTE"
  }));
  const extra = { id: "extra1", dataServico: today, unidadeId: "a", setorNome: "Maternidade",
    refeicao: "Almoço", dieta: "Geral", quantidadeRefeicoes: 3, status: "APROVADA" };
  const manual = { id: "manual", dataIso: today, unidadeId: "a", setorDemanda: "Maternidade",
    destino: "Alojamento", refeicao: "Tarde", dieta: "geral", publico: "Paciente local", quantidade: 10, marmitas: 10 };
  const plans = [manual, { ...manual, id: "manual-extra", publico: "Extra", quantidade: 1, marmitas: 1 }];
  const others = [
    { ...census[0], id: "acompanhante", pessoaTipo: "ACOMPANHANTE" },
    { ...census[0], id: "outra-dieta", dieta: "Pastosa" },
    { ...census[0], id: "outra-unidade", unidadeId: "b" },
    { ...census[0], id: "saida", status: "SAIU_CENSO" },
    { ...census[0], id: "pendencia", status: "DADOS_PENDENTES" }
  ];
  const args = { plans, census: [...census, ...others, census[0]],
    extras: [extra, extra, { ...extra, id: "pendente", status: "PENDENTE_APROVACAO" }],
    units: [{ id: "a", codigo: "A01" }] };
  const rows = p.consolidatedMeals(args);
  assert.deepEqual(rows.slice(2).map(row => [row.origemDemanda, row.unidadeId, row.publico, row.dieta, row.quantidade]), [
    ["Censo", "a", "Paciente local", "Geral", 2], ["Censo", "a", "Acompanhante local", "Geral", 1],
    ["Censo", "a", "Paciente local", "Pastosa", 1], ["Censo", "b", "Paciente local", "Geral", 1],
    ["Extra aprovado", "a", "Extra", "Geral", 2]
  ]);
  assert.equal(plans[0].quantidade, 10);
  assert.equal(p.consolidatedMeals({ ...args, plans: [{ ...manual, adicionalAoCenso: true }] })[1].quantidade, 12);
});

test('Destinos e a previsão de Produção usam a mesma quantidade consolidada', () => {
  const menu = { unidadeId: "a", dataIso: today, turno: "Almoço", proteinaPaciente: "Frango" };
  const manual = { id: "manual", dataIso: today, unidadeId: "a", destino: "Maternidade",
    refeicao: "Almoço", dieta: "Geral", publico: "Paciente local", quantidade: 1, marmitas: 1 };
  const census = { data: today, unidadeId: "a", setorNome: "Maternidade", refeicao: "Almoço", dieta: "Geral", status: "PENDENTE" };
  const current = dashboardContext({ destinations: [], productionPlans: [manual],
    censusRecords: [{ ...census, id: "um" }, { ...census, id: "dois" }],
    mealRequests: [{ ...census, id: "extra", dataServico: today, quantidadeRefeicoes: 2, status: "APROVADA" }],
    perCapitas: [{ item: "Frango", publico: "Paciente", valor: 0.15 }] });
  const rows = current.destinationPlansForSelection();
  assert.equal(current.destinationAudienceSummary(rows).marmitas, 4);
  const estimate = current.estimateProduction(menu);
  assert.equal(estimate.total, 4);
  assert.equal(estimate.proteinaPaciente, 0.6);
});

test('Produção, Destinos e o pedido de Compras usam a mesma demanda mesmo com outra data no filtro', async () => {
  const date = '2026-09-24';
  const menu = { id: 'menu_a', unidadeId: 'a', dataIso: date, turno: 'Almoço', proteinaPaciente: 'Frango' };
  const manual = { id: 'mapa', unidadeId: 'a', dataIso: date, destino: 'Maternidade',
    refeicao: 'Almoço', publico: 'Paciente local', dieta: 'Geral', quantidade: 7 };
  const row = { data: date, unidadeId: 'a', setorNome: 'Maternidade', refeicao: 'Almoço', dieta: 'Geral', status: 'PENDENTE' };
  const censusRecords = [
    ...Array.from({length: 10}, (_, i) => ({...row, id: String(i)})),
    {...row, id: 'cafe', refeicao: 'Café da manhã'},
    {...row, id: 'outra-unidade', unidadeId: 'b'},
    {...row, id: 'outro-dia', data: today}
  ];
  const extra = {...row, id: 'extra', dataServico: date, status: 'APROVADA', quantidadeRefeicoes: 2};
  const current = dashboardContext({
    menus: [menu], destinations: [], technicalSheets: [], deliveries: [],
    products: [{...product, id: 'frango', estoqueNumero: 3}],
    productionPlans: [manual], censusRecords, mealRequests: [extra, {...extra, id: 'nao-aprovada', status: 'PENDENTE_APROVACAO'}],
    demandSources: {dates: [date], extras: true, map: true},
    perCapitas: [{item: 'Frango', publico: 'Paciente', valor: 0.5}], orders: []
  });
  current.dashboardFilters.destinos.data = date;
  const destinationPlans = current.destinationPlansForSelection();
  assert.equal(current.destinationAudienceSummary(destinationPlans).total, 13);
  assert.equal(current.destinationAudienceSummary(destinationPlans.filter(plan => plan.unidadeId === 'a')).total, 12);
  assert.equal(current.destinationPerCapitaProjection(destinationPlans)[0].quantity, 6);
  assert.equal(current.estimateProduction(menu).total, 12);
  assert.equal(current.menuSupplyAnalysis(menu)[0].buy, 3);

  const persisted = [];
  const messages = [];
  Object.assign(current, {
    currentEmpresaId: 'empresa', selectedMenu: () => menu, selectedProductionPlan: () => manual,
    firebase: {database: () => ({ref: () => ({set: async order => persisted.push(order)})})},
    showToast: message => messages.push(message), render() {}, selectedRows: {}, window: {location: {}}, formatDatePt: date => date
  });
  for (const page of ['cardapios', 'producao']) {
    current.currentPage = page;
    current.dashboardFilters.destinos.data = page === 'cardapios' ? today : date;
    current.currentData.orders = [];
    await current.generatePurchaseOrder();
  }
  assert.equal(persisted.length, 2);
  assert.deepEqual(persisted[0].produtos, persisted[1].produtos);
  assert.equal(persisted[0].produtos[0].quantidade, 3);

  current.currentData.demandSources.extras = false;
  current.currentPage = 'cardapios';
  await current.generatePurchaseOrder();
  assert.equal(persisted.length, 2);
  assert.match(messages.at(-1), /Demanda parcial.*refeições extras/);
});
