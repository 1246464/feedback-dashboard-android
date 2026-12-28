const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const { snapshot } = require('../site-menugestor/access-policy');

const source = fs.readFileSync('site-menugestor/dashboard.js', 'utf8');
const start = source.indexOf('function menuSlot(');
const end = source.indexOf('\nfunction createMenuDraft(', start);
const parseStart = source.indexOf('function normalizeMenuText(');
const parseEnd = source.indexOf('\nfunction parseFirebaseProducts(', parseStart);

test('duas unidades publicam a mesma refeição e editar o rascunho mantém o publicado', async () => {
  const values = { dataIso: '2026-10-21', turno: 'Almoço', prato: 'Arroz', guarnicao: 'Feijão', unidadeId: 'u1' };
  const currentData = { units: [{ id: 'u1', nome: 'A' }, { id: 'u2', nome: 'B' }], menus: [{rascunhoLocal: true}] };
  const stored = new Map();
  const messages = [];
  let connectionFailure = false;
  const context = {
    currentEmpresaId: 'empresa', currentData, selectedRows: {},
    root: { querySelector: () => ({}) }, selectedMenu: () => currentData.menus[0],
    FormData: class { get(key) { return values[key] || ''; } },
    normalizeTurno: value => ['noite', 'Jantar'].includes(value) ? 'NOITE' : 'TARDE',
    formatDatePt: value => value,
    menuFirebasePayload: (value, extra) => ({ ...value, ...extra }),
    isDemoMode: () => false, render() {}, showToast: message => messages.push(message)
  };
  const apply = updates => {
    if (connectionFailure) throw new Error('permission_denied');
    for (const [path, value] of Object.entries(updates)) {
      if (value === null) stored.delete(path);
      else stored.set(path, value);
    }
  };
  const database = () => ({ ref: path => ({ set: value => apply({[path]: value}), update: apply }) });
  database.ServerValue = { TIMESTAMP: 1 };
  context.firebase = { database };

  vm.createContext(context);
  vm.runInContext(source.slice(start, end), context);
  const publicPath = unit => `empresas/empresa/cardapiosPublicados/${unit}/2026-10-21/tarde`;
  const draftPath = unit => `empresas/empresa/cardapiosRascunhos/${unit}/2026-10-21/tarde`;
  await context.saveMenuPlan();
  assert.equal(stored.get(draftPath('u1')).status, 'Rascunho');
  assert.equal(stored.has(publicPath('u1')), false);
  await context.publishMenu();
  assert.equal(stored.get(publicPath('u1')).prato, 'Arroz');
  assert.equal(stored.has(draftPath('u1')), false);

  values.unidadeId = 'u2';
  values.prato = 'Macarrão';
  await context.publishMenu();
  assert.equal(stored.get(publicPath('u1')).prato, 'Arroz');
  assert.equal(stored.get(publicPath('u2')).prato, 'Macarrão');
  assert.equal(currentData.menus.length, 2);

  values.prato = 'Risoto';
  values.status = 'Aprovado';
  await context.saveMenuPlan();
  assert.equal(stored.get(draftPath('u2')).prato, 'Risoto');
  assert.equal(stored.get(draftPath('u2')).status, 'Rascunho');
  assert.equal(stored.get(publicPath('u2')).prato, 'Macarrão');

  connectionFailure = true;
  await assert.rejects(context.publishMenu(), /permission_denied/);
  assert.equal(stored.get(publicPath('u2')).prato, 'Macarrão');
  assert.equal(stored.get(draftPath('u2')).prato, 'Risoto');
  assert.equal(messages.length, 4);
});

test('painel mantém ambos os horários e unidades e evita duplicar cardápios legados', () => {
  const date = '2026-10-21';
  const context = vm.createContext({
    normalizeTurno: v => ['noite', 'Jantar'].includes(v) ? 'NOITE' : 'TARDE',
    formatDatePt: v => v
  });
  vm.runInContext(source.slice(start, end) + source.slice(parseStart, parseEnd), context);
  const legacy = snapshot({ [date]: { unidadeId: 'A', tarde: { prato: 'Antigo' }, noite: { prato: 'Sopa' } } });
  const published = snapshot({
    u1: { [date]: { tarde: { prato: 'Frango', status: 'Aprovado' } } },
    u2: { [date]: { tarde: { prato: 'Peixe', status: 'Aprovado' } } }
  });
  const drafts = snapshot({u2: { [date]: { tarde: { prato: 'Risoto', status: 'Rascunho' } } }});
  const menus = context.parseFirebaseMenus(legacy, null, [{id:'u1', codigo:'A'}, {id:'u2', codigo:'B'}], published, drafts);
  assert.equal(menus.length, 3);
  assert.equal(new Set(menus.map(menu => menu.id)).size, 3);
  assert.equal(menus.find(menu => menu.unidadeId === 'u1' && menu.turno === 'Almoço').prato, 'Frango');
  assert.equal(menus.find(menu => menu.unidadeId === 'u1' && menu.turno === 'Jantar').prato, 'Sopa');
  assert.equal(menus.find(menu => menu.unidadeId === 'u2').prato, 'Risoto');
});
