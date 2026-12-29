// Local browser smoke fixture. Never included in Firebase Hosting.
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const root=path.resolve(__dirname,'../site-menugestor');
const fixture = `
const fixtureData = {empresas:{teste:{nome:'Empresa de teste local',unidades:{matriz:{nome:'Matriz',ativo:true}},usuarios:{teste:{nome:'Teste local',cargo:'Administrador',unidadeId:'matriz',ativo:true}},ingredientes:{arroz:{nomeIngrediente:'Arroz teste',unidade:'kg',unidadeId:'matriz',quantidade:'10 kg',quantidadeNumero:10,quantidadeMinima:5,status:'DISPONIVEL',dataValidade:'2027-01-01'}}}},usuarios:{teste:{empresaId:'teste',ativo:true,tipo:'admin',cargo:'GERENTE',unidadeId:'matriz'}}};
const fixtureRefs=new Map();
function valueAt(p) { return p.split('/').filter(Boolean).reduce((o,k)=>o?.[k],fixtureData) ?? null; }
class Snapshot {
 constructor(value,key='') { this.value=value; this.key=key; }
 val(){return this.value;}
 exists(){return this.value!==null && this.value!==undefined;}
 child(k){return new Snapshot(k.split('/').reduce((o,x)=>o?.[x],this.value) ?? null,k);}
 forEach(fn){Object.entries(this.value||{}).forEach(([k,v])=>fn(new Snapshot(v,k)));}
}
class Ref {
 constructor(p,field=null,equals=null){this.p=p;this.field=field;this.equals=equals;this.listeners=new Set();}
 child(k){return ref(this.p+'/'+k);}
 limitToLast(){return this;}
 orderByChild(field){return ref(this.p,field,this.equals);}
 equalTo(value){return ref(this.p,this.field,value);}
 get(){return Promise.resolve(this.snapshot());}
 snapshot(){let value=this.p==='.info/connected' ? true : JSON.parse(JSON.stringify(valueAt(this.p)));if(this.field)value=Object.fromEntries(Object.entries(value||{}).filter(([k,v])=>v?.[this.field]===this.equals));return new Snapshot(value,this.p.split('/').pop());}
 on(event,fn){this.listeners.add(fn);queueMicrotask(()=>{if(this.listeners.has(fn))fn(this.snapshot());});}
 off(event,fn){this.listeners.delete(fn);}
}
function ref(p='',field=null,equals=null){const key=JSON.stringify([p,field,equals]);if(!fixtureRefs.has(key))fixtureRefs.set(key,new Ref(p,field,equals));return fixtureRefs.get(key);}
function notifyFixture(){fixtureRefs.forEach(r=>r.listeners.forEach(fn=>fn(r.snapshot())));}
window.fixtureProfile=(profile)=>{fixtureData.usuarios.teste=profile;notifyFixture();};
window.fixturePackage = (id, pack) => {
  fixtureData.assinaturasMenuGestor = { teste: id };
  fixtureData.pacotesMenuGestor = { [id]: pack };
  notifyFixture();
};
window.fixtureCensus=(date,records)=>{
  fixtureData.censosAlimentaresEmpresas ??= {teste:{}};
  fixtureData.censosAlimentaresEmpresas.teste[date]=records;
  notifyFixture();
};
window.fixtureMenus=(menus)=>{fixtureData.empresas.teste.cardapios=menus;notifyFixture();};
window.fixtureListenerPaths=()=>[...fixtureRefs.values()].filter(r=>r.listeners.size).map(r=>r.p);
const fixtureUser={uid:'teste',email:'teste@example.invalid',emailVerified:true,displayName:'Teste local'};
const fixtureAuth={currentUser:fixtureUser,onAuthStateChanged(fn){queueMicrotask(()=>fn(fixtureUser));},signOut(){return Promise.resolve();}};
window.firebase={apps:[{}],auth:()=>fixtureAuth,database:()=>({ref}),initializeApp(){}};
document.addEventListener('DOMContentLoaded',()=>{
 const toolbar=document.createElement('div');toolbar.style='position:fixed;bottom:12px;left:250px;z-index:99999;background:white;padding:12px;border:2px solid blue';
 toolbar.innerHTML='<button id="simulate-stock">Simular estoque do app: 26 kg</button> <button id="simulate-delete">Simular exclusão no app</button>';
 document.body.append(toolbar);
 document.getElementById('simulate-stock').onclick=()=>{fixtureData.empresas.teste.ingredientes.arroz.quantidadeNumero=26;fixtureData.empresas.teste.ingredientes.arroz.quantidade='26 kg';notifyFixture();};
 document.getElementById('simulate-delete').onclick=()=>{delete fixtureData.empresas.teste.ingredientes.arroz;notifyFixture();};
});
`;
module.exports = {fixture};
if (require.main === module) http.createServer((req,res)=>{
 let pathname=new URL(req.url,'http://localhost').pathname;
 if(pathname==='/__fixture.js'){res.setHeader('Content-Type','text/javascript');res.end(fixture);return;}
 if(pathname==='/')pathname='/dashboard.html';
 const file=path.resolve(root,'.'+pathname);
 if(!file.startsWith(root+path.sep)){res.writeHead(403);res.end();return;}
 try {
  let body=fs.readFileSync(file);
  const ext=path.extname(file);
  if(ext==='.html') body=body.toString().replace(/<script src="https:\/\/www.gstatic.com\/firebasejs[^" ]+"><\/script>/g,'').replace('<script src="./config.js"></script>','<script src="/__fixture.js"></script>');
  res.setHeader('Content-Type',({'.html':'text/html; charset=utf-8','.js':'text/javascript; charset=utf-8','.css':'text/css','.svg':'image/svg+xml','.png':'image/png'})[ext]||'application/octet-stream');res.end(body);
 }catch{res.writeHead(404);res.end();}
}).listen(5502,'127.0.0.1',()=>console.log('Realtime smoke fixture: http://127.0.0.1:5502/dashboard.html#produtos'));
