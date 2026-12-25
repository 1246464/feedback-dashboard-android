// CORRIGIDO cases are security regressions; AUDIT cases reproduce remaining issues.
// Run only inside the local Firebase emulator. No production connection is allowed.
import fs from 'node:fs';
import { before, beforeEach, after, test } from 'node:test';
import { initializeTestEnvironment, assertSucceeds, assertFails } from '@firebase/rules-unit-testing';
import { ref, set, get, update, remove } from 'firebase/database';
let env;
const profile = (extra = {}) => ({empresaId:'a', email:'test@example.test', ativo:true,
  excluido:false, tipo:'usuario', cargo:'USUARIO_COMUM', funcionario:false,
  unidadeId:'u1', permissoes:{}, ...extra});
before(async () => {
  if (process.env.FIREBASE_DATABASE_EMULATOR_HOST !== '127.0.0.1:9105') throw new Error('Local emulator required');
  env = await initializeTestEnvironment({projectId:'demo-menugestor-rules', database:{
    host:'127.0.0.1', port:9105, rules:fs.readFileSync('database.rules.json','utf8')}});
});
beforeEach(async () => {
  await env.clearDatabase();
  await env.withSecurityRulesDisabled(async ctx => set(ref(ctx.database()), {
    codigosEmpresa:{JOIN:{ativo:true,empresaId:'a'}},
    usuarios:{common:profile(), other:profile(), admin:profile({tipo:'admin',cargo:'GERENTE',funcionario:true}),
      stock:profile({cargo:'ESTOQUISTA',funcionario:true,permissoes:{estoque:false}}),
      tech:profile({cargo:'TECNICA',funcionario:true,permissoes:{cardapios:true}})},
    empresas:{a:{nome:'Company A',usuarios:{other:profile()}, ingredientes:{secret:{unidadeId:'u2',estoque:20}},
      notifications:{mudancas:{event:{titulo:'Original'}}}, reservas:{'2026-10-21':{r1:{userId:'other',data:'2026-10-21',statusReserva:'ATIVA'}}}},b:{nome:'Company B'}}
  }));
});
after(async () => { await env?.cleanup(); });
const db = uid => env.authenticatedContext(uid,{email:'test@example.test', email_verified:true}).database();
test('CORRIGIDO etapa 1: cadastro com cargo Gerente misto é bloqueado', async () => {
  const d=db('newuser');
  await assertFails(set(ref(d,'usuarios/newuser'),profile({cargo:'Gerente',codigoCadastro:'JOIN'})));
  await assertFails(get(ref(d,'empresas/a')));
});
test('CORRIGIDO etapa 1: cadastro comum não aceita autoatribuição de permissões', async () => {
  const d=db('newuser');
  await assertFails(set(ref(d,'usuarios/newuser'),profile({codigoCadastro:'JOIN',permissoes:{estoque:true}})));
  await assertFails(set(ref(d,'empresas/a/ingredientes/new'),{unidadeId:'u2',estoque:99}));
});
test('CORRIGIDO etapa 1: estoque false revoga escrita do cargo ESTOQUISTA', async () => {
  await assertFails(update(ref(db('stock'),'empresas/a/ingredientes/secret'),{estoque:99}));
});
test('CORRIGIDO etapa 2: funcionário autorizado publica sem ler raiz da empresa', async () => {
  await assertFails(get(ref(db('tech'),'empresas/a')));
  await assertSucceeds(set(ref(db('tech'),'empresas/a/cardapios/2026-10-21/tarde'),{prato:'Arroz'}));
});
test('CORRIGIDO etapa 2: usuário comum não lê estoque de outra unidade', async () => {
  await assertFails(get(ref(db('common'),'empresas/a/ingredientes/secret')));
  await assertFails(get(ref(db('common'),'empresas/b')));
});
test('CORRIGIDO etapa 1: usuário comum não pode tomar a reserva de outro', async () => {
  await assertFails(set(ref(db('common'),'empresas/a/reservas/2026-10-21/r1'),{
    userId:'common',data:'2026-10-21',statusReserva:'CANCELADA'}));
});
test('AUDIT: permissão cardapios permite criar e apagar eventos sem validação do destinatário', async () => {
  await assertSucceeds(set(ref(db('tech'),'empresas/a/notifications/cardapioWeb/test'),{
    status:'pendente_envio',criadoPor:'other',destinatarios:['outside'],topicos:['empresa_b_todos']}));
  await assertSucceeds(remove(ref(db('tech'),'empresas/a/notifications/mudancas/event')));
});
