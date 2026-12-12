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
  const names = ['destinationPlansForSelection', 'menuForProduction', 'estimateProduction', 'menuDemandComponents', 'menuSupplyAnalysis'];
  const functions = names.map(name => {
    const start = source.indexOf(`function ${name}(`);
    const end = source.indexOf('\nfunction ', start + 1);
    return source.slice(start, end);
  }).join('\n');
  const context = { currentData: data, OperationalPlanning: p, dateIso: v => v || '', dateIsoFromToday: () => today,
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
