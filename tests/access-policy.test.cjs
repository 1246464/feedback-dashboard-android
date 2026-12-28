const {test} = require('node:test');
const assert = require('node:assert/strict');
const policy = require('../site-menugestor/access-policy.js');
const profile = extra => ({ativo:true,tipo:'usuario',cargo:'ESTOQUISTA',unidadeId:'u1',...extra});
test('negação explícita precede cargo e alias, sem converter texto em privilégio',()=>{
  assert.equal(policy.allowed(profile({tipo:'admin',permissoes:{estoque:false}}),'estoque'),false);
  assert.equal(policy.allowed(profile({permissions:{estoque:false}}),'estoque'),false);
  assert.equal(policy.allowed(profile({permissions:{estoque:true},permissoes:{estoque:false}}),'estoque'),false);
  assert.equal(policy.allowed(profile({permissoes:{estoque:'true'}}),'estoque'),false);
  assert.equal(policy.allowed(profile({ativo:false,permissoes:{estoque:true}}),'estoque'),false);
});
test('concessão de unidade exige booleano verdadeiro e não concede módulos',()=>{
  const p=profile({cargo:'USUARIO_COMUM',unidadesAcesso:{u2:true,u3:false,u4:'true'}});
  assert.deepEqual(policy.units(p),['u1','u2']);
  assert.equal(policy.allowed(p,'estoque'),false);
});
test('consultas restritas usam filtros no servidor e não pedem a raiz da empresa',()=>{
  const db={ref:path=>({path,orderByChild(field){return {...this,field,equalTo(value){return {...this,value};}};}})};
  const p=profile({permissoes:{compras:false},unidadesAcesso:{u2:true}});
  const sources=policy.sources(db,'a',p,'2026-10-22');
  assert.ok(!sources.some(s=>s.ref.path==='empresas/a'));
  const stock=sources.filter(s=>s.ref.path==='empresas/a/ingredientes');
  assert.deepEqual(stock.map(s=>[s.ref.field,s.ref.value]),[['unidadeId','u1'],['unidadeId','u2']]);
  assert.ok(!sources.some(s=>s.ref.path==='empresas/a/pedidos'));
  assert.ok(!sources.some(s=>s.ref.path==='empresas/a/usuarios'));
  const assembled=policy.assemble(stock,Object.fromEntries(stock.map((s,i)=>[s.key,policy.snapshot({['item'+i]:{unidadeId:s.ref.value}})])));
  assert.deepEqual(Object.keys(assembled.empresaSnap.child('ingredientes').val()),['item0','item1']);
});

test('cardápios do painel reúnem publicações das unidades autorizadas sem incluir seus rascunhos para leitores', () => {
  const db = { ref: path => ({ path, orderByChild: () => ({ equalTo: () => ({ path }) }) }) };
  const reader = profile({ cargo: 'USUARIO_COMUM', unidadesAcesso: { u2: true, u3: false } });
  const sources = policy.sources(db, 'a', reader, '2026-10-22')
    .filter(source => source.ref.path.includes('cardapiosPublicados') || source.ref.path.includes('cardapiosRascunhos'));
  assert.deepEqual(sources.map(source => source.scopeKey), ['_todas', 'u1', 'u2']);
  const snapshots = Object.fromEntries(sources.map(source => [
    source.key, policy.snapshot({ '2026-10-22': { tarde: { pratoPrincipal: source.scopeKey } } })
  ]));
  const assembled = policy.assemble(sources, snapshots).empresaSnap.child('cardapiosPublicados');
  assert.equal(assembled.child('u1/2026-10-22/tarde/pratoPrincipal').val(), 'u1');
  assert.equal(assembled.child('u2/2026-10-22/tarde/pratoPrincipal').val(), 'u2');
  assert.equal(assembled.child('u3').exists(), false);
});
