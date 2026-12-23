const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const source = fs.readFileSync('site-menugestor/dashboard.js', 'utf8');
const start = source.indexOf('async function writeMenuPlan(');
const end = source.indexOf('\nfunction createMenuDraft(', start);

test('cardápio confirma mudanças da mesma unidade e preserva outro cardápio quando há conflito ou falha', async () => {
  const values = { dataIso: '2026-10-21', turno: 'Almoço', prato: 'Arroz', guarnicao: 'Feijão', unidadeId: 'u1' };
  const menu = {};
  const stored = new Map();
  const messages = [];
  let connectionFailure = false;
  const context = {
    currentEmpresaId: 'empresa',
    currentData: { units: [{ id: 'u1', nome: 'A' }, { id: 'u2', nome: 'B' }] },
    root: { querySelector: () => ({}) },
    selectedMenu: () => menu,
    FormData: class { get(key) { return values[key] || ''; } },
    normalizeTurno: () => 'TARDE',
    formatDatePt: value => value,
    menuFirebasePayload: (value, extra) => ({ ...value, ...extra }),
    isDemoMode: () => false,
    render() {},
    showToast: message => messages.push(message)
  };
  const database = () => ({
    ref: path => ({
      async transaction(update) {
        if (connectionFailure) throw new Error('permission_denied');
        const next = update(stored.get(path));
        if (next !== undefined) stored.set(path, next);
        return { committed: next !== undefined };
      }
    })
  });
  database.ServerValue = { TIMESTAMP: 1 };
  context.firebase = { database };

  vm.createContext(context);
  vm.runInContext(source.slice(start, end), context);
  await context.saveMenuPlan();
  const path = 'empresas/empresa/cardapios/2026-10-21';
  assert.equal(stored.get(path).tarde.unidadeId, 'u1');
  values.prato = 'Macarrão';
  await context.saveMenuPlan();
  assert.equal(stored.get(path).tarde.prato, 'Macarrão');

  values.unidadeId = 'u2';
  await assert.rejects(context.saveMenuPlan(), /Outra unidade/);
  assert.equal(menu.unidadeId, 'u1');
  assert.equal(stored.get(path).tarde.unidadeId, 'u1');

  menu.unidadeId = 'u2';
  await assert.rejects(context.publishMenu(), /Outra unidade/);
  assert.equal(stored.get(path).tarde.publicadoEm, undefined);
  assert.equal(messages.length, 2);

  menu.unidadeId = 'u1';
  values.unidadeId = 'u1';
  values.prato = 'Risoto';
  connectionFailure = true;
  await assert.rejects(context.saveMenuPlan(), /permission_denied/);
  assert.equal(menu.prato, 'Macarrão');
  assert.equal(messages.length, 2);
});

test('a transação preserva a outra refeição e permite editar cardápios antigos da mesma unidade', async () => {
  let day = { unidadeId: 'u1', tarde: { pratoPrincipal: 'Arroz' }, noite: { pratoPrincipal: 'Sopa' } };
  const context = {
    currentEmpresaId: 'empresa',
    normalizeTurno: () => 'TARDE',
    firebase: { database: () => ({ ref: () => ({
      async transaction(update) {
        const next = update(day);
        if (next !== undefined) day = next;
        return { committed: next !== undefined };
      }
    }) }) }
  };
  vm.createContext(context);
  vm.runInContext(source.slice(start, end), context);
  await context.writeMenuPlan({ dataIso: '2026-10-21' }, { unidadeId: 'u1', pratoPrincipal: 'Feijão' });
  assert.equal(day.tarde.pratoPrincipal, 'Feijão');
  assert.equal(day.noite.pratoPrincipal, 'Sopa');
});
