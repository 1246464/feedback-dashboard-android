// Diagnostic assertions documenting current defects, not the intended behavior.
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync('site-menugestor/dashboard.js','utf8');
function context(extra={}) {
  const c={...extra}; vm.createContext(c);
  for(const name of ['normalizeRole','normalizePlantao','normalizeHorario','buildUserPermissions','normalizeUserRecord','canUserSeeMenu','normalizeTurno','parsePtDate','isMenuInSevenDayWindow','getMenuReach','slugify']) {
    const match = source.match(new RegExp('(?:async )?function '+name+'\\('));
    const start = match.index;
    const tail=source.slice(start+match[0].length);
    const next=tail.search(/\n(?:async )?function /);
    vm.runInContext(source.slice(start,start+match[0].length+next),c);
  }
  return c;
}
test('AUDIT: normalização perde cargo de copeira, médico e líder',()=>{
  const c=context();
  assert.equal(c.normalizeRole({cargo:'Copeira'}),'Usuário comum');
  assert.equal(c.normalizeRole({cargo:'Médico'}),'Usuário comum');
  assert.equal(c.normalizeRole({cargo:'Líder de Cozinha'}),'Cozinheiro');
});
test('AUDIT: Plantão B vira A e horário 06:00-18:00 vira noturno',()=>{
  const c=context();
  assert.equal(c.normalizePlantao('Plantão B'),'A');
  assert.equal(c.normalizeHorario('06:00-18:00'),'18:00-06:00');
});
test('AUDIT: destinatário com notificações desativadas continua no alcance',()=>{
  const c=context({currentEmpresaId:'a', currentData:{users:[],units:[]},dashboardFilters:{cardapios:{unidade:'todas',cargo:'todos'}}});
  c.currentData.users=[{id:'worker',active:true,funcionario:true,role:'Cozinheiro',horario:'18:00-06:00',permissions:{notificacoes:false}}];
  c.isMenuInSevenDayWindow=()=>true;
  assert.equal(c.getMenuReach({turno:'Jantar',dataIso:'2026-10-21'}).users.length,1);
});
test('AUDIT: o salvamento de duas unidades usa a mesma chave de cardápio',async()=>{
  // Execute the real saveMenuPlan with fake Firebase and a minimal form.
  const start=source.indexOf('async function saveMenuPlan(');
  const end=source.indexOf('\nfunction createMenuDraft(',start);
  const writes=[];
  const values={dataIso:'2026-10-21',turno:'Almoço',prato:'Arroz',guarnicao:'Feijão',unidadeId:'u1'};
  const menu={};
  const c={currentEmpresaId:'a',currentData:{units:[{id:'u1',nome:'A'},{id:'u2',nome:'B'}]},
    root:{querySelector:()=>({})}, selectedMenu:()=>menu,
    FormData:class {get(k){return values[k]||'';}}, normalizeTurno:()=> 'TARDE', formatDatePt:value=>value,
    menuFirebasePayload:m=>({...m}),firebase:{database:()=>({ref:path=>({set:async value=>writes.push({path,value})})})},
    render:()=>{},showToast:()=>{}};
  vm.createContext(c); vm.runInContext(source.slice(start,end),c);
  await c.saveMenuPlan(); values.unidadeId='u2'; await c.saveMenuPlan();
  assert.equal(writes[0].path,writes[1].path);
  assert.notEqual(writes[0].value.unidadeId,writes[1].value.unidadeId);
});
