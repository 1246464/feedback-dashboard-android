import fs from 'node:fs';
import vm from 'node:vm';
import assert from 'node:assert/strict';
import { before, beforeEach, after, test } from 'node:test';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { ref, set, get, update, remove, push, runTransaction, serverTimestamp } from 'firebase/database';

let env;
const company = 'stage1_company';
const profile = (extra = {}) => ({ empresaId: company, email: 'user@example.test',
  ativo: true, excluido: false, tipo: 'usuario', cargo: 'USUARIO_COMUM', funcionario: false,
  unidadeId: 'unit_a', permissoes: {}, ...extra });
const reservation = (userId) => ({ userId, data: '2026-10-22', statusReserva: 'ATIVA' });
const reservationPath = `empresas/${company}/reservas/2026-10-22`;
const stockPath = `empresas/${company}/ingredientes/arroz`;
const movementPath = `empresas/${company}/movimentacoesEstoque/2026-10-22/event`;
const paths = uid => [`usuarios/${uid}`, `empresas/${company}/usuarios/${uid}`];
const db = uid => env.authenticatedContext(uid, { email: 'user@example.test', email_verified: true }).database();

before(async () => {
  if (process.env.FIREBASE_DATABASE_EMULATOR_HOST !== '127.0.0.1:9105') throw new Error('Use the local emulator');
  env = await initializeTestEnvironment({ projectId: 'demo-menugestor-rules', database: {
    host: '127.0.0.1', port: 9105, rules: fs.readFileSync('database.rules.json', 'utf8') } });
});
beforeEach(async () => {
  await env.clearDatabase();
  const users = {
    owner: profile(), other: profile(),
    admin: profile({ tipo: 'admin', cargo: 'GERENTE', funcionario: true }),
    adminDenied: profile({ tipo: 'admin', cargo: 'GERENTE', funcionario: true, permissoes: { estoque: false } }),
    stock: profile({ cargo: 'ESTOQUISTA', funcionario: true }),
    stockDenied: profile({ cargo: 'ESTOQUISTA', funcionario: true, permissoes: { estoque: false } }),
    stockLegacyDenied: profile({ cargo: 'ESTOQUISTA', funcionario: true, permissions: { estoque: false } }),
    stockCanonicalAllowed: profile({ cargo: 'ESTOQUISTA', funcionario: true,
      permissoes: { estoque: true }, permissions: { estoque: false } }),
    granted: profile({ permissoes: { estoque: true } }),
    blocked: profile({ ativo: false, cargo: 'ESTOQUISTA', permissoes: { estoque: true } }),
    outsider: profile({ empresaId: 'another', tipo: 'admin' })
  };
  await env.withSecurityRulesDisabled(ctx => set(ref(ctx.database()), {
    usuarios: users,
    codigosEmpresa: { JOIN: { empresaId: company, ativo: true }, DISABLED: { empresaId: company, ativo: false } },
    empresas: { [company]: { usuarios: users, ingredientes: { arroz: { unidadeId: 'unit_a', quantidadeNumero: 10 } },
      reservas: { '2026-10-22': { owned: reservation('owner'), someoneElse: reservation('other') } } } }
  }));
});
after(async () => { await env?.cleanup(); });

test('e-mail pendente bloqueia dados e operações até para o administrador', async () => {
  for (const uid of ['owner', 'admin']) {
    const pending = env.authenticatedContext(uid, { email: 'user@example.test', email_verified: false,
      platformAdmin: uid === 'admin' }).database();
    await assertFails(get(ref(pending, 'usuarios/' + uid)));
    await assertFails(get(ref(pending, stockPath)));
    await assertFails(set(ref(pending, 'usuarios/' + uid + '/nome'), 'Nome novo'));
  }
  await assertSucceeds(get(ref(db('admin'), stockPath)));
});

test('cadastro dos dois fluxos Android mantém perfil comum e grava cópia da empresa', async () => {
  for (const tipo of ['comum', 'usuario']) {
    const uid = 'new_' + tipo;
    const p = profile({ tipo, codigoCadastro: 'JOIN', perfil: 'COMUM', papel: 'COMUM', validado: true });
    await assertSucceeds(update(ref(db(uid)), Object.fromEntries(paths(uid).map(path => [path, p]))));
    await assertSucceeds(get(ref(db(uid), `usuarios/${uid}`)));
    await assertFails(get(ref(db(uid), `empresas/${company}`)));
    await assertFails(set(ref(db(uid), stockPath), { unidadeId: 'unit_a', quantidadeNumero: 99 }));
  }
});

test('cadastro rejeita variações de cargos privilegiados em cada cópia do perfil', async () => {
  for (const cargo of ['Gerente', 'GERENTE', 'gerente', 'Administrador', 'admin', 'ESTOQUISTA', 'Médico', 'TECNICA']) {
    for (const path of paths('newuser')) {
      await assertFails(set(ref(db('newuser'), path), profile({ codigoCadastro: 'JOIN', cargo })));
    }
  }
});

test('cadastro rejeita privilégios explícitos, aliases de acesso e perfil de funcionário', async () => {
  const attempts = [
    { permissoes: { estoque: true } }, { permissoes: { usuarios: true } },
    { permissions: { estoque: true } }, { unidadesAcesso: { other: true } },
    { unitAccess: { other: true } }, { role: 'Gerente' }, { tipo: 'Admin' },
    { papel: 'GESTOR' }, { perfil: 'FUNCIONARIO' }, { funcionario: true }, { excluido: true }
  ];
  for (const extra of attempts) {
    for (const path of paths('newuser')) {
      await assertFails(set(ref(db('newuser'), path), profile({ codigoCadastro: 'JOIN', ...extra })));
    }
  }
});

test('cadastro exige código ativo, empresa correspondente e e-mail autenticado', async () => {
  for (const extra of [{ codigoCadastro: 'DISABLED' }, { codigoCadastro: 'ABSENT' },
    { empresaId: 'another' }, { email: 'another@example.test' }]) {
    await assertFails(set(ref(db('newuser'), 'usuarios/newuser'), profile({ codigoCadastro: 'JOIN', ...extra })));
  }
});

test('cadastro multipath não permite perfil comum na raiz e gestor na cópia', async () => {
  await assertFails(update(ref(db('newuser')), {
    'usuarios/newuser': profile({ codigoCadastro: 'JOIN' }),
    [`empresas/${company}/usuarios/newuser`]: profile({ codigoCadastro: 'JOIN', cargo: 'Gerente' })
  }));
});

test('perfil próprio permite nome/token, mas não alterar aliases de autorização', async () => {
  await env.withSecurityRulesDisabled(async ctx => {
    await update(ref(ctx.database()), Object.fromEntries(paths('owner').map(path =>
      [path + '/permissoes', { usuarios: false, reservas: true }])));
  });
  for (const path of paths('owner')) {
    await assertSucceeds(update(ref(db('owner'), path), { nome: 'Nome atualizado', fcmToken: 'test-token' }));
    const saved = await get(ref(db('owner'), path));
    assert.deepEqual(saved.child('permissoes').val(), { usuarios: false, reservas: true });
    for (const extra of [{ permissions: { estoque: true } }, { role: 'admin' },
      { unitAccess: { another: true } }, { unitId: 'another' }, { active: true }, { deleted: false }]) {
      await assertFails(update(ref(db('owner'), path), extra));
    }
  }
});

test('administrador continua atribuindo cargo e permissões na própria empresa', async () => {
  await assertSucceeds(update(ref(db('admin')), Object.fromEntries(paths('owner').map(path => [path,
    profile({ cargo: 'ESTOQUISTA', funcionario: true, permissoes: { estoque: true } })]))));
  await assertSucceeds(set(ref(db('owner'), stockPath), { unidadeId: 'unit_a', quantidadeNumero: 12 }));
  await assertFails(update(ref(db('outsider'), 'usuarios/owner'), { cargo: 'GERENTE' }));
});

test('estoque explicitamente negado bloqueia criar, atualizar, excluir e registrar movimento', async () => {
  for (const uid of ['stockDenied', 'adminDenied', 'stockLegacyDenied', 'blocked']) {
    await assertFails(set(ref(db(uid), stockPath + '_new'), { unidadeId: 'unit_a', quantidadeNumero: 1 }));
    await assertFails(update(ref(db(uid), stockPath), { unidadeId: 'unit_a', quantidadeNumero: 20 }));
    await assertFails(remove(ref(db(uid), stockPath)));
    await assertFails(set(ref(db(uid), movementPath), { empresaId: company, unidadeId: 'unit_a', timestamp: 1 }));
  }
});

test('estoque mantém permissão explícita, padrão do cargo e precedência da chave canônica', async () => {
  for (const uid of ['admin', 'stock', 'granted', 'stockCanonicalAllowed']) {
    await assertSucceeds(update(ref(db(uid), stockPath), { unidadeId: 'unit_a', quantidadeNumero: 11 }));
    await assertSucceeds(set(ref(db(uid), movementPath), { empresaId: company, unidadeId: 'unit_a', timestamp: 1 }));
  }
  await assertFails(update(ref(db('other'), stockPath), { unidadeId: 'unit_a', quantidadeNumero: 20 }));
  await assertFails(update(ref(db('outsider'), stockPath), { unidadeId: 'unit_a', quantidadeNumero: 20 }));
});

test('titular pode criar, cancelar e excluir a própria reserva', async () => {
  const d = db('owner');
  await assertSucceeds(set(ref(d, `${reservationPath}/new`), reservation('owner')));
  await assertSucceeds(update(ref(d, `${reservationPath}/owned`), { statusReserva: 'CANCELADA' }));
  await assertSucceeds(remove(ref(d, `${reservationPath}/owned`)));
});

test('usuário não captura, cancela nem apaga reserva de outra pessoa', async () => {
  const target = ref(db('owner'), `${reservationPath}/someoneElse`);
  await assertFails(set(target, reservation('owner')));
  await assertFails(update(target, { userId: 'owner', statusReserva: 'CANCELADA' }));
  await assertFails(update(target, { statusReserva: 'CANCELADA' }));
  await assertFails(remove(target));
  await assertFails(set(ref(db('owner'), `${reservationPath}/forOther`), reservation('other')));
});

test('proprietário permanece imutável e administrador pode gerenciar a reserva', async () => {
  await assertFails(update(ref(db('owner'), `${reservationPath}/owned`), { userId: 'other' }));
  await assertFails(update(ref(db('admin'), `${reservationPath}/owned`), { userId: 'other' }));
  await assertSucceeds(update(ref(db('admin'), `${reservationPath}/owned`), { statusReserva: 'UTILIZADA' }));
  await assertSucceeds(remove(ref(db('admin'), `${reservationPath}/owned`)));
  await assertSucceeds(set(ref(db('admin'), `${reservationPath}/managed`), reservation('other')));
});


test('dois clientes criam reservas independentes e acompanham mudança de status', async () => {
  const firstClient = db('owner');
  const secondClient = db('other');
  const first = push(ref(firstClient, reservationPath));
  const second = push(ref(secondClient, reservationPath));

  await Promise.all([
    assertSucceeds(set(first, reservation('owner'))),
    assertSucceeds(set(second, reservation('other')))
  ]);

  assert.notEqual(first.key, second.key);
  const before = await get(ref(secondClient, reservationPath));
  assert.equal(before.child(first.key).child('userId').val(), 'owner');
  assert.equal(before.child(second.key).child('userId').val(), 'other');
  assert.equal(before.child('owned').child('statusReserva').val(), 'ATIVA');

  await assertSucceeds(update(first, { statusReserva: 'CANCELADA' }));
  const after = await get(ref(secondClient, reservationPath));
  assert.equal(after.child(first.key).child('statusReserva').val(), 'CANCELADA');
  assert.equal(after.child(second.key).child('statusReserva').val(), 'ATIVA');
});

const stockSource = fs.readFileSync('site-menugestor/dashboard.js', 'utf8');
const stockMath = vm.createContext({});
vm.runInContext(stockSource.slice(stockSource.indexOf('function stockBalance('), stockSource.indexOf('async function saveStockMovement(')), stockMath);

function recordStockMove(client, id, changes = {}) {
  const context = { type: 'entrada', amount: 5, unit: 'unit_a', measure: 'kg',
    company, key: 'arroz', uid: 'stock', responsible: 'Estoquista',
    reason: 'Conferência', timestamp: serverTimestamp(), ...changes };
  return runTransaction(ref(client, stockPath),
    (item) => stockMath.applyStockMovement(item, id, context), { applyLocally: false });
}

test('duas movimentações concorrentes mantêm o saldo e os dois registros', async () => {
  await env.withSecurityRulesDisabled(ctx => update(ref(ctx.database(), stockPath), { unidade:'kg' }));
  const clientA = db('stock');
  const clientB = env.authenticatedContext('stock', { email:'second@example.test', email_verified: true }).database();
  const results = await Promise.all([
    recordStockMove(clientA,'entradaA'),
    recordStockMove(clientB,'entradaB')
  ]);
  assert.ok(results.every(result => result.committed));

  const saved = (await get(ref(clientA, stockPath))).val();
  assert.equal(saved.quantidadeNumero,20);
  const movements = Object.values(saved.movimentos);
  assert.equal(movements.length,2);
  assert.deepEqual(movements.map(item => item.quantidadeAnterior).sort((a,b)=>a-b),[10,15]);
  assert.ok(movements.every(item => item.quantidadeInformada === 5 && typeof item.timestamp === 'number'));

  await recordStockMove(clientB,'entradaB');
  assert.equal((await get(ref(clientA, stockPath))).val().quantidadeNumero,20);
  await assertFails(set(ref(clientA,stockPath),{unidadeId:'unit_a',quantidadeNumero:1}));
});

test('estoque insuficiente e histórico inválido não alteram o saldo', async () => {
  await env.withSecurityRulesDisabled(ctx => update(ref(ctx.database(), stockPath), { unidade:'kg' }));
  const client = db('stock');
  await get(ref(client,stockPath));
  const insufficient = await recordStockMove(client,'excesso',{type:'saida',amount:11});
  assert.equal(insufficient.committed,false);
  await assertFails(recordStockMove(client,'invalido',{uid:'outra-pessoa'}));
  const item = (await get(ref(client,stockPath))).val();
  assert.equal(item.quantidadeNumero,10);
  assert.equal(item.movimentos,undefined);
});

test('publica cardápios no mesmo horário por unidade e mantém o rascunho restrito à equipe', async () => {
  const date = '2026-10-22';
  const root = `empresas/${company}`;
  const path = (node, unit) => `${root}/${node}/${unit}/${date}/tarde`;
  const published = unit => path('cardapiosPublicados', unit);
  const draft = unit => path('cardapiosRascunhos', unit);
  await env.withSecurityRulesDisabled(ctx => set(ref(ctx.database(), 'usuarios/branch_reader'),
    profile({ unidadeId: 'unit_b' })));
  const payload = (unidadeId, pratoPrincipal, status) => ({ unidadeId, pratoPrincipal, status });

  await assertSucceeds(set(ref(db('stock'), draft('unit_a')), payload('unit_a', 'Arroz', 'Rascunho')));
  await assertFails(get(ref(db('owner'), draft('unit_a'))));
  await assertSucceeds(update(ref(db('stock')), {
    [published('unit_a')]: { ...payload('unit_a', 'Arroz', 'Aprovado'), publicadoEm: serverTimestamp() },
    [draft('unit_a')]: null
  }));
  await assertSucceeds(set(ref(db('admin'), published('unit_b')),
    { ...payload('unit_b', 'Peixe', 'Aprovado'), publicadoEm: serverTimestamp() }));

  const currentA = await assertSucceeds(get(ref(db('owner'), published('unit_a'))));
  const currentB = await assertSucceeds(get(ref(db('branch_reader'), published('unit_b'))));
  assert.equal(currentA.val().pratoPrincipal, 'Arroz');
  assert.equal(currentB.val().pratoPrincipal, 'Peixe');
  await assertFails(get(ref(db('owner'), published('unit_b'))));
  await assertFails(set(ref(db('stock'), draft('unit_b')), payload('unit_b', 'Peixe', 'Rascunho')));
  await assertSucceeds(set(ref(db('stock'), draft('unit_a')), payload('unit_a', 'Frango', 'Rascunho')));
  assert.equal((await get(ref(db('owner'), published('unit_a')))).val().pratoPrincipal, 'Arroz');

  await assertSucceeds(set(ref(db('admin'), published('_todas')),
    { ...payload('', 'Sopa', 'Aprovado'), publicadoEm: serverTimestamp() }));
  await assertSucceeds(get(ref(db('owner'), published('_todas'))));
  await assertFails(get(ref(db('outsider'), published('_todas'))));
});

test('histórico de notificações é privado e permite ao titular marcar a leitura', async () => {
  const list = `notificationInbox/owner/${company}`;
  const item = `${list}/evento1`;
  await env.withSecurityRulesDisabled(async context => {
    const store = context.database();
    await set(ref(store, item), { criadaEm: 100, tipo: 'cardapio', titulo: 'Cardápio', mensagem: 'Consulte o app.' });
    await set(ref(store, 'notificationInbox/owner/outra_empresa/evento1'), { criadaEm: 90 });
  });
  await assertSucceeds(get(ref(db('owner'), list)));
  await assertFails(get(ref(db('owner'), 'notificationInbox/owner/outra_empresa')));
  await assertFails(get(ref(db('other'), list)));
  await assertFails(get(ref(db('admin'), list)));
  await assertFails(set(ref(db('other'), `${item}/lida`), true));
  await assertFails(set(ref(db('owner'), `${item}/titulo`), 'Novo título'));
  await assertFails(set(ref(db('owner'), `${list}/inventado/lida`), true));
  await assertSucceeds(set(ref(db('owner'), `${item}/lida`), true));
  await assertFails(set(ref(db('owner'), `${item}/lida`), false));
  await env.withSecurityRulesDisabled(ctx =>
    set(ref(ctx.database(), 'usuarios/owner/permissoes/notificacoes'), false));
  await assertFails(get(ref(db('owner'), list)));
});

test('solicitação de ativação é única, exige e-mail verificado e pode ser lida pelo solicitante e pela plataforma', async () => {
  const applicant = db('applicant');
  const requestPath = 'solicitacoesAtivacaoMenuGestor/applicant';
  const request = { companyName: 'Cozinha Teste', companyDocument: '12345678000100', companyCity: 'São Paulo',
    ownerName: 'Gestora Teste', ownerPhone: '11900000000', email: 'user@example.test', plan: 'inicial',
    status: 'pendente', criadoEm: serverTimestamp() };
  const unverified = env.authenticatedContext('applicant', { email: request.email, email_verified: false }).database();
  const platform = env.authenticatedContext('platform', {
    email: 'platform@example.test', email_verified: true, platformAdmin: true
  }).database();

  await assertFails(set(ref(unverified, requestPath), request));
  await assertFails(set(ref(applicant, requestPath), { ...request, email: 'other@example.test' }));
  await assertFails(set(ref(applicant, requestPath), { ...request, plan: 'gratuito' }));
  await assertFails(set(ref(applicant, requestPath), { ...request, status: 'ativado' }));
  await assertFails(set(ref(applicant, requestPath), { ...request, companyName: '    ' }));
  await assertFails(set(ref(applicant, requestPath), { ...request, payment: 'test-only' }));
  await assertFails(set(ref(db('admin'), 'solicitacoesAtivacaoMenuGestor/admin'), request));

  await assertSucceeds(set(ref(applicant, requestPath), request));
  await assertSucceeds(get(ref(applicant, requestPath)));
  await assertSucceeds(get(ref(platform, 'solicitacoesAtivacaoMenuGestor')));
  await assertFails(get(ref(unverified, requestPath)));
  await assertFails(get(ref(db('admin'), requestPath)));
  await assertFails(get(ref(applicant, 'solicitacoesAtivacaoMenuGestor')));
  await assertFails(set(ref(applicant, requestPath), { ...request, plan: 'operacao' }));
});
