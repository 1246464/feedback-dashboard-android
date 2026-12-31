import fs from 'node:fs';
import {before, beforeEach, after, test} from 'node:test';
import {initializeTestEnvironment, assertSucceeds, assertFails} from '@firebase/rules-unit-testing';
import {ref, set, get, update, remove, query, orderByChild, equalTo} from 'firebase/database';
import policy from '../site-menugestor/access-policy.js';
let env;
const profile = extra => ({empresaId:'a',ativo:true,excluido:false,tipo:'usuario',cargo:'ESTOQUISTA',funcionario:true,unidadeId:'u1',email:'test@example.test',...extra});
const db = uid => env.authenticatedContext(uid,{email:'test@example.test', email_verified:true}).database();
before(async()=>{
  if(process.env.FIREBASE_DATABASE_EMULATOR_HOST!=='127.0.0.1:9105') throw Error('Local emulator required');
  env=await initializeTestEnvironment({projectId:'demo-menugestor-rules',database:{host:'127.0.0.1',port:9105,rules:fs.readFileSync('database.rules.json','utf8')}});
});
beforeEach(async()=>env.withSecurityRulesDisabled(async ctx=>{
  await env.clearDatabase();
  const data={usuarios:{stock:profile(),common:profile({cargo:'USUARIO_COMUM',funcionario:false}),
    manager:profile({tipo:'admin',cargo:'GERENTE'}), blocked:profile({ativo:false}),
    denied:profile({tipo:'admin',cargo:'GERENTE',permissoes:Object.fromEntries(Object.keys(policy.defaults).map(k=>[k,false]))}),
    legacy:profile({permissions:{estoque:false}}),canonical:profile({permissions:{estoque:true},permissoes:{estoque:false}}),
    multi:profile({unidadesAcesso:{u2:true,u3:false}}),foreign:profile({empresaId:'b'}),
    granted:profile({cargo:'USUARIO_COMUM',funcionario:false,permissoes:{estoque:true}})},empresas:{a:{nome:'A',usuarios:{},unidades:{u1:{nome:'U1'},u2:{nome:'U2'}}}}};
  for(const node of Object.keys(policy.collections))data.empresas.a[node]={one:{unidadeId:'u1',nome:'One'},two:{unidadeId:'u2',nome:'Two'},legacy:{nome:'Legacy'}};
  await set(ref(ctx.database()),data);
}));
after(async()=>env?.cleanup());

test('painel não pode ler a raiz da empresa para contornar restrições dos módulos',async()=>{
  for(const uid of ['stock','manager','denied','common','foreign'])await assertFails(get(ref(db(uid),'empresas/a')));
  await assertSucceeds(get(ref(db('manager'),'empresas/a/nome')));
});
test('estoquista consulta somente a unidade autorizada, inclusive por chave direta',async()=>{
  const base=ref(db('stock'),'empresas/a/ingredientes');
  await assertFails(get(base));
  await assertSucceeds(get(query(base,orderByChild('unidadeId'),equalTo('u1'))));
  await assertFails(get(query(base,orderByChild('unidadeId'),equalTo('u2'))));
  await assertSucceeds(get(ref(db('stock'),'empresas/a/ingredientes/one')));
  await assertFails(get(ref(db('stock'),'empresas/a/ingredientes/two')));
  await assertFails(get(query(base,orderByChild('unidadeId'),equalTo(null))));
});
test('unidades adicionais exigem concessão explícita e perdem acesso após revogação',async()=>{
  const q=query(ref(db('multi'),'empresas/a/ingredientes'),orderByChild('unidadeId'),equalTo('u2'));
  await assertSucceeds(get(q));
  await assertSucceeds(update(ref(db('multi'),'empresas/a/ingredientes/two'),{nome:'Updated'}));
  await assertFails(get(query(ref(db('multi'),'empresas/a/ingredientes'),orderByChild('unidadeId'),equalTo('u3'))));
  await env.withSecurityRulesDisabled(ctx=>update(ref(ctx.database(),'usuarios/multi/unidadesAcesso'),{u2:false}));
  await assertFails(get(q));
  await assertFails(update(ref(db('multi'),'empresas/a/ingredientes/two'),{nome:'Denied'}));
});
test('não permite criar, apagar, mover ou capturar registro de outra unidade',async()=>{
  const d=db('stock'),base='empresas/a/ingredientes/';
  await assertFails(set(ref(d,base+'new'),{unidadeId:'u2'}));
  await assertFails(update(ref(d,base+'one'),{unidadeId:'u2'}));
  await assertFails(update(ref(d,base+'two'),{unidadeId:'u1'}));
  await assertFails(remove(ref(d,base+'two')));
  await assertFails(set(ref(d,base+'new'),{nome:'Missing unit'}));
  await assertSucceeds(set(ref(d,base+'new'),{unidadeId:'u1'}));
  await assertSucceeds(remove(ref(d,base+'new')));
});
test('usuário comum, bloqueado e outra empresa não leem estoque, mesmo com filtro',async()=>{
  for(const uid of ['common','blocked','foreign']) {
    await assertFails(get(query(ref(db(uid),'empresas/a/ingredientes'),orderByChild('unidadeId'),equalTo('u1'))));
    await assertFails(get(ref(db(uid),'empresas/a/ingredientes/one')));
  }
  await assertSucceeds(get(query(ref(db('granted'),'empresas/a/ingredientes'),orderByChild('unidadeId'),equalTo('u1'))));
});
test('negação explícita bloqueia leitura e escrita em todos os módulos operacionais, inclusive gestor',async()=>{
  for(const node of Object.keys(policy.collections)){
    await assertFails(get(ref(db('denied'),`empresas/a/${node}`)));
    await assertFails(get(ref(db('denied'),`empresas/a/${node}/one`)));
    await assertFails(update(ref(db('denied'),`empresas/a/${node}/one`),{nome:'Denied'}));
    await assertSucceeds(get(ref(db('manager'),`empresas/a/${node}`)));
  }
  for(const uid of ['legacy','canonical']) await assertFails(get(query(ref(db(uid),'empresas/a/ingredientes'),orderByChild('unidadeId'),equalTo('u1'))));
});
test('registros antigos sem unidade ficam restritos ao gestor até classificação',async()=>{
  await assertFails(get(ref(db('stock'),'empresas/a/ingredientes/legacy')));
  await assertFails(update(ref(db('stock'),'empresas/a/ingredientes/legacy'),{unidadeId:'u1'}));
  await assertSucceeds(update(ref(db('manager'),'empresas/a/ingredientes/legacy'),{unidadeId:'u1'}));
  await assertSucceeds(get(ref(db('stock'),'empresas/a/ingredientes/legacy')));
});
test('estoque autorizado não contorna compras explicitamente desabilitadas',async()=>{
  await env.withSecurityRulesDisabled(ctx=>update(ref(ctx.database(),'usuarios/stock'),{permissoes:{estoque:true,compras:false}}));
  await assertFails(set(ref(db('stock'),'empresas/a/listaCompras/week/item'),{empresaId:'a',periodo:'week',nome:'Arroz',status:'PENDENTE',unidadeId:'u1'}));
  await assertFails(set(ref(db('stock'),'empresas/a/pedidos/new'),{unidadeId:'u1'}));
});

test('planejamento usa o caminho da unidade e não expõe o histórico da empresa',async()=>{
  const base='empresas/a/planejamentoDesperdicio', own=base+'/2026-10-22/TARDE/unidades/u1';
  await assertSucceeds(set(ref(db('stock'),own),{unidadeId:'u1',pessoas:10}));
  await assertSucceeds(get(ref(db('stock'),own)));
  await assertFails(get(ref(db('stock'),base)));
  await assertFails(get(ref(db('stock'),base+'/2026-10-22/TARDE/unidades/u2')));
  await assertFails(set(ref(db('stock'),own),{unidadeId:'u2',pessoas:10}));
  await assertFails(set(ref(db('denied'),own),{unidadeId:'u1',pessoas:10}));
});

test('gestor sem permissão de usuários não acessa terceiros nem se concede privilégios',async()=>{
  await assertFails(get(ref(db('denied'),'usuarios/stock')));
  await assertFails(get(ref(db('denied'),'empresas/a/usuarios/stock')));
  await assertFails(update(ref(db('denied'),'usuarios/stock'),{cargo:'GERENTE'}));
  await assertFails(update(ref(db('denied'),'usuarios/denied/permissoes'),{usuarios:true}));
  await assertSucceeds(update(ref(db('denied'),'usuarios/denied'),{nome:'Meu nome'}));
});
