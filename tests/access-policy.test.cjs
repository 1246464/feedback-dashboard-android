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

test('Destinos só recebe a segunda data quando o perfil tem as permissões necessárias', () => {
  const db = { ref: path => ({ path, orderByChild(field) {
    return { path, field, equalTo: value => ({ path, field, value }) };
  } }) };
  const date = '2026-12-16';
  const other = '2026-12-17';
  const p = profile({ permissoes: { censoAlimentarAtender: true, producao: true } });
  const destinationSource = policy.sources(db, 'a', p, date, other).find(source => source.target === 'destinationCensusSnap');
  assert.deepEqual(destinationSource.ref, {
    path: 'censosAlimentaresEmpresas/a/2026-12-17', field: 'unidadeId', value: 'u1'
  });
  assert.ok(!policy.sources(db, 'a', p, date, date).some(source => source.target === 'destinationCensusSnap'));
  assert.ok(!policy.sources(db, 'a', profile({ permissoes: { producao: true } }), date, other)
    .some(source => source.ref.path.startsWith('censosAlimentaresEmpresas/')));
});

test('censo segue a data do cardápio de Compras com a mesma regra de acesso e sem assinar a data duas vezes', () => {
  const db = {ref: path => ({path, orderByChild: () => ({equalTo: unit => ({path, unit})})})};
  const base = '2026-12-16';
  const destinationDate = '2026-12-17';
  const menuDate = '2026-12-18';
  const p = profile({permissoes: {censoAlimentarAtender: true, producao: true}});
  const source = policy.sources(db, 'a', p, base, destinationDate, menuDate).find(s => s.target === 'menuCensusSnap');
  assert.deepEqual(source.ref, {path: 'censosAlimentaresEmpresas/a/2026-12-18', unit: 'u1'});
  assert.equal(policy.sources(db, 'a', p, base, destinationDate, destinationDate)
    .filter(s => s.ref.path.endsWith(destinationDate)).length, 1);
  assert.ok(!policy.sources(db, 'a', profile(), base, destinationDate, menuDate)
    .some(s => s.target === 'menuCensusSnap'));
});

test('pacote restringe módulos sem conceder novas permissões individuais', () => {
  const { allowed } = require('../site-menugestor/access-policy.js');
  const profile = { ativo: true, tipo: 'admin', packageId: 'basico',
    companyPackage: { modulos: { cardapios: true, solicitacoesRefeicao: true } },
    permissoes: { solicitacoesRefeicaoGerenciar: false, estoque: true } };
  assert.equal(allowed(profile, 'cardapios'), true);
  assert.equal(allowed(profile, 'estoque'), false);
  assert.equal(allowed(profile, 'solicitacoesRefeicaoGerenciar'), false);
  assert.equal(allowed(profile, 'solicitacoesRefeicaoAtender'), true);
  assert.equal(allowed(profile, 'configuracoes'), true);
  assert.equal(allowed({ ...profile, packageId: null }, 'estoque'), true);
});
