// Diagnostic assertions documenting current defects, not the intended behavior.
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync('site-menugestor/dashboard.js','utf8');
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
