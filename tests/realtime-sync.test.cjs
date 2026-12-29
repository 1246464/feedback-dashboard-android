const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const sync = require('../site-menugestor/realtime-sync.js');
function clock() {
  let id = 0; const jobs = new Map();
  return { schedule(fn) { jobs.set(++id, fn); return id; }, cancel(id) { jobs.delete(id); },
    run() { const batch = [...jobs.values()]; jobs.clear(); batch.forEach(fn => fn()); } };
}
class Ref {
  constructor(value) { this.value = value; this.listeners = new Set(); this.detached = []; }
  get() { return Promise.resolve(this.value); }
  on(type, callback, failed) { this.listeners.add({callback, failed}); callback(this.value); }
  off(type, callback) { this.detached.push(callback); this.listeners.forEach(l => { if (l.callback === callback) this.listeners.delete(l); }); }
  emit(value) { this.value = value; [...this.listeners].forEach(l => l.callback(value)); }
  fail(error) { [...this.listeners].forEach(l => l.failed?.(error)); }
}
function setup() {
  const timer = clock(), company = new Ref({stock: 10}), optional = new Ref({requests: 2});
  const data = [], errors = [];
  const stop = sync.subscribe({sources: [{key:'company', ref:company, required:true}, {key:'optional', label:'Solicitações', ref:optional}],
    onData: (snapshots,warnings) => data.push({snapshots,warnings}), onError: e => errors.push(e), schedule:timer.schedule, cancel:timer.cancel});
  return {timer,company,optional,data,errors,stop};
}
test('recebe carga inicial e mudanças do aplicativo sem nova leitura', () => {
  const h=setup(); h.timer.run(); assert.equal(h.data[0].snapshots.company.stock,10);
  h.company.emit({stock:4}); h.timer.run(); assert.equal(h.data[1].snapshots.company.stock,4);
});
test('exclusões e eventos simultâneos produzem uma atualização consistente', () => {
  const h=setup(); h.timer.run(); h.company.emit({stock:3}); h.company.emit({}); h.optional.emit({requests:8});
  h.timer.run(); assert.equal(h.data.length,2); assert.deepEqual(h.data[1].snapshots,{company:{},optional:{requests:8}});
});
test('logout remove listeners, timers e ignora callbacks já enfileirados', () => {
  const h=setup(); h.stop(); h.timer.run(); h.company.detached[0]({stock:99}); h.timer.run();
  assert.equal(h.data.length,0); assert.equal(h.company.listeners.size,0); assert.equal(h.optional.listeners.size,0);
});
test('erro opcional remove dados antigos e mantém as demais fontes', () => {
  const h=setup(); h.timer.run(); h.optional.fail(new Error('permission_denied')); h.timer.run();
  assert.equal(h.data[1].snapshots.optional,null); assert.deepEqual(h.data[1].warnings,['Solicitações']);
  assert.equal(h.company.listeners.size,1);
});
test('revogação de acesso principal encerra todas as fontes', () => {
  const h=setup(); h.timer.run(); h.company.emit({stock:2}); h.company.fail(new Error('permission_denied')); h.timer.run();
  assert.equal(h.errors.length,1); assert.equal(h.data.length,1); assert.equal(h.optional.listeners.size,0);
});
function controller() {
  const source=fs.readFileSync(require('node:path').join(__dirname,'../site-menugestor/dashboard.js'),'utf8');
  const names=['activeMenuDemandDate','stopRealtimeData','realtimeEditing','updateRealtimeHeader','flushRealtimeUpdate','loadFirebaseData','loadCensusDate'];
  const functions=names.map(name => {
    const match=new RegExp('(?:async )?function '+name+'\\(').exec(source);
    const rest=source.slice(match.index); const next=/\n(?:async )?function /.exec(rest.slice(1));
    return next ? rest.slice(0,next.index+1) : rest;
  }).join('\n');
  const timer=clock(), refs=new Map(), user={uid:'u1', emailVerified:true};
  const snapshot=value=>({val:()=>value});
  const context={currentPage:'censo',watchedMenuDemandDate:'',realtimeGeneration:0, stopRealtimeSubscription:null,settleRealtimeLoad:null,pendingRealtimeUpdate:null,realtimeEditorDirty:false,realtimeConnected:null,
    currentEmpresaId:'a', currentData:{sourceLabel:'real'}, dashboardFilters:{censo:{data:'2026-10-13'}}, headerSource:{textContent:''}, modal:false,
    document:{activeElement:{matches:()=>false},querySelector:()=>context.modal ? {} : null},
    firebase:{auth:()=>({currentUser:user}),database:()=>({ref: path=>{if(!refs.has(path)) refs.set(path,new Ref(snapshot(path==='.info/connected' ? true : path==='usuarios/u1' ? {ativo:true,tipo:'admin',cargo:'GERENTE',empresaId:'a',unidadeId:'u1'} : path==='assinaturasMenuGestor/a' ? null : {path}))); return refs.get(path);}})},
    resolveEmpresaId:async()=> 'a', isDemoMode:()=>false, dateIsoFromToday:()=> '2026-10-13',
    MenuGestorAccess:require('../site-menugestor/access-policy.js'), currentAccessProfile:null,
    MenuGestorRealtime:{subscribe:args=>sync.subscribe({...args,schedule:timer.schedule,cancel:timer.cancel})},
    applyRealtimeSnapshots:(id,snaps)=>{context.applied.push({id,value:snaps.empresaSnap.val(),census:snaps.censusSnap?.val()});},
    applied:[],renders:0,sessions:0, render:()=>{context.renders++;}, scheduleSessionTimeout:()=>{context.sessions++;},
    buildEmptyCompanyData:data=>data,closeEmployeeModal:()=>{},closeOperationalModal:()=>{}};
  vm.createContext(context); vm.runInContext(functions,context);
  return {context,timer,refs,user,start:async()=>{const loading=context.loadFirebaseData(user); await new Promise(setImmediate); timer.run(); await loading;}};
}
test('integração: atualização automática não renova o tempo de inatividade',async()=>{
  const h=controller(); await h.start(); h.refs.get('empresas/a/ingredientes').emit({val:()=>({stock:5})}); h.timer.run();
  assert.equal(h.context.applied.at(-1).value.ingredientes.stock,5); assert.equal(h.context.renders,2); assert.equal(h.context.sessions,1);
});
test('integração: formulário aberto preserva edição e aplica o último evento ao fechar',async()=>{
  const h=controller(); await h.start(); h.context.modal=true;
  h.refs.get('empresas/a/ingredientes').emit({val:()=>({stock:8})}); h.timer.run();
  h.refs.get('empresas/a/ingredientes').emit({val:()=>({stock:7})}); h.timer.run();
  assert.equal(h.context.renders,1); assert.match(h.context.headerSource.textContent,/conclua a edição/);
  h.context.modal=false; h.context.flushRealtimeUpdate(); assert.equal(h.context.applied.at(-1).value.ingredientes.stock,7);
});
test('integração: rascunho mantém estado mesmo depois que o campo perde foco',async()=>{
  const h=controller(); await h.start(); h.context.realtimeEditorDirty=true;
  h.refs.get('empresas/a/ingredientes').emit({val:()=>({stock:8})}); h.timer.run(); h.context.flushRealtimeUpdate();
  assert.equal(h.context.renders,1); assert.ok(h.context.pendingRealtimeUpdate);
});
test('integração: trocar data do censo remove a assinatura da data anterior',async()=>{
  const h=controller(); await h.start(); const old=h.refs.get('censosAlimentaresEmpresas/a/2026-10-13');
  const pending=h.context.loadCensusDate('2026-10-12'); await new Promise(setImmediate); h.timer.run(); await pending;
  assert.equal(old.listeners.size,0); assert.equal(h.refs.get('censosAlimentaresEmpresas/a/2026-10-12').listeners.size,1);
  assert.equal(h.context.applied.at(-1).census.path,'censosAlimentaresEmpresas/a/2026-10-12');
});
test('integração: resolução antiga da empresa não reabre sessão encerrada',async()=>{
  const h=controller(); let resolve; h.context.resolveEmpresaId=()=>new Promise(r=>{resolve=r;});
  const loading=h.context.loadFirebaseData(h.user); h.context.stopRealtimeData(); resolve('antiga'); await loading;
  assert.equal(h.refs.size,0); assert.equal(h.context.applied.length,0);
});
test('integração: conexão perdida é sinalizada e novos eventos chegam após retorno',async()=>{
  const h=controller(); await h.start(); const connected=h.refs.get('.info/connected');
  connected.emit({val:()=>false}); assert.match(h.context.headerSource.textContent,/Sem conexão/);
  connected.emit({val:()=>true}); h.refs.get('empresas/a/ingredientes').emit({val:()=>({stock:1})}); h.timer.run();
  assert.equal(h.context.applied.at(-1).value.ingredientes.stock,1);
});
