const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { JSDOM, VirtualConsole } = require('jsdom');

const site = file => path.join(__dirname, '../site-menugestor', file);
const draftKey = 'menugestor_cadastro_pendente/uid-ficticio';
const checkoutLead = 'menugestor_lead';
const email = 'gestora@example.test';
const flush = () => new Promise(resolve => setImmediate(resolve));

function fixture(start = () => {}) {
  const virtualConsole = new VirtualConsole();
  const navigations = [];
  virtualConsole.on('jsdomError', error => { navigations.push(error.message); });
  const dom = new JSDOM(fs.readFileSync(site('acesso.html'), 'utf8'), {
    url: 'https://menugestor.example.test/acesso.html', runScripts: 'outside-only', virtualConsole
  });
  const { window } = dom;
  const calls = { mail: [], reset: [], reads: [], writes: [], refresh: [] };
  const user = {
    uid: 'uid-ficticio', email, emailVerified: false, verifiedRemotely: false,
    async reload() { this.emailVerified = this.verifiedRemotely; },
    async getIdToken(forceRefresh) { calls.refresh.push(forceRefresh); },
    async sendEmailVerification(settings) { calls.mail.push(settings.url); }
  };
  const auth = {
    currentUser: null,
    onAuthStateChanged(listener) { queueMicrotask(() => listener(this.currentUser)); },
    async createUserWithEmailAndPassword() { this.currentUser = user; return { user }; },
    async signInWithEmailAndPassword() { this.currentUser = user; return { user }; },
    async sendPasswordResetEmail(address, settings) { calls.reset.push({ address, url: settings.url }); }
  };
  window.firebase = { apps: [{}], auth: () => auth, database: () => ({
    ref: ref => ({
      update: async data => { calls.writes.push({ ref, data }); },
      get: async () => {
        calls.reads.push(ref);
        const record = calls.records?.[ref];
        return { exists: () => Boolean(record), val: () => record };
      }
    })
  }) };
  start({ auth, user, window, calls });
  window.eval(fs.readFileSync(site('acesso.js'), 'utf8'));
  return { dom, window, auth, user, calls, navigations, document: window.document,
    element: id => window.document.getElementById(id), storage: window.localStorage };
}

const fillRegistration = form => {
  for (const [key, val] of Object.entries({
    companyName: 'Cozinha Exemplo', companyDocument: '12345', ownerName: 'Gestora Exemplo',
    ownerEmail: email, ownerPhone: '11900000000', ownerPassword: 'senha-de-teste'
  })) form.elements[key].value = val;
};
const submit = form => form.requestSubmit(form.querySelector('button[type=submit]'));

test('cadastro confirma e-mail ao voltar para a página e prepara os dados para os pacotes', async () => {
  const h = fixture();
  try {
    await flush();
    const form = h.element('registerForm');
    fillRegistration(form);
    submit(form);
    await flush();
    assert.equal(form.hidden, true);
    assert.equal(h.element('pendingRegistration').hidden, false);
    assert.equal(h.calls.mail[0], 'https://menugestor.example.test/acesso.html?cadastro=retomar');
    assert.equal(h.calls.writes.length, 0);
    assert.equal(JSON.parse(h.storage.getItem(draftKey)).companyName, 'Cozinha Exemplo');
    assert.doesNotMatch(h.storage.getItem(draftKey), /senha-de-teste|ownerPassword/);
    assert.equal(form.elements.ownerPassword.value, '');

    h.element('checkVerification').click();
    await flush();
    assert.match(h.element('registrationMessage').textContent, /pendente/);
    h.element('resendVerification').click();
    await flush();
    assert.equal(h.calls.mail.length, 2);

    h.user.verifiedRemotely = true;
    h.window.dispatchEvent(new h.window.Event('focus'));
    h.window.dispatchEvent(new h.window.Event('pageshow'));
    await flush();
    assert.equal(h.calls.writes.length, 1);
    assert.equal(h.calls.writes[0].ref, 'clientes/uid-ficticio');
    assert.equal(h.calls.writes[0].data.status, 'cadastro_iniciado');
    assert.deepEqual(h.calls.refresh, [true]);
    assert.equal(h.storage.getItem(draftKey), null);
    assert.equal(JSON.parse(h.storage.getItem(checkoutLead)).uid, h.user.uid);
    assert.equal(h.navigations.length, 1);
  } finally { h.window.close(); }
});

test('abertura pelo link retoma rascunho guardado e considera só a conta autenticada', async () => {
  const h = fixture(({ auth, user, window }) => {
    user.verifiedRemotely = true;
    auth.currentUser = { ...user, uid: 'outra-conta', email: 'outra@example.test' };
    window.localStorage.setItem(draftKey, JSON.stringify({ companyName: 'Empresa Exemplo', ownerEmail: email }));
  });
  try {
    await flush();
    assert.equal(h.calls.writes.length, 0);
    assert.equal(h.element('pendingRegistration').hidden, true);
    const login = h.element('loginForm');
    login.elements.loginEmail.value = email;
    login.elements.loginPassword.value = 'senha-de-teste';
    submit(login);
    await flush();
    assert.equal(h.calls.writes.length, 1);
    assert.equal(h.calls.writes[0].data.empresaNome, 'Empresa Exemplo');
  } finally { h.window.close(); }
});

test('recuperação de senha usa o Firebase e dá a mesma resposta para e-mail desconhecido', async () => {
  const h = fixture();
  try {
    const form = h.element('resetForm');
    form.elements.resetEmail.value = email;
    submit(form);
    await flush();
    assert.deepEqual(h.calls.reset, [{ address: email, url: 'https://menugestor.example.test/acesso.html' }]);
    const first = h.element('resetMessage').textContent;
    h.auth.sendPasswordResetEmail = async () => { throw { code: 'auth/user-not-found' }; };
    submit(form);
    await flush();
    assert.match(first, /Se existir uma conta/);
    assert.equal(h.element('resetMessage').textContent, first);
  } finally { h.window.close(); }
});

test('cadastro anterior com contrato ativo segue para login sem regravar os dados', async () => {
  const h = fixture(({ user, window, calls }) => {
    user.verifiedRemotely = true;
    window.localStorage.setItem(checkoutLead, JSON.stringify({ companyName: 'Empresa Exemplo', ownerEmail: email }));
    calls.records = { 'clientes/uid-ficticio': { status: 'ativo' } };
  });
  try {
    await flush();
    const login = h.element('loginForm');
    login.elements.loginEmail.value = email;
    login.elements.loginPassword.value = 'senha-de-teste';
    submit(login);
    await flush();
    assert.equal(h.calls.writes.length, 0);
    assert.equal(h.navigations.length, 1);
  } finally { h.window.close(); }
});

test('se o Firebase falhar ao salvar após a confirmação, o rascunho continua disponível para tentar de novo', async () => {
  const h = fixture(({ auth, user, window }) => {
    user.verifiedRemotely = true;
    auth.currentUser = user;
    window.localStorage.setItem(draftKey, JSON.stringify({ companyName: 'Empresa Exemplo', ownerEmail: email }));
  });
  try {
    const database = h.window.firebase.database;
    h.window.firebase.database = () => ({ ref: () => ({ update: async () => { throw new Error('offline'); } }) });
    await flush();
    assert.match(h.element('registrationMessage').textContent, /Tente novamente/);
    assert.ok(h.storage.getItem(draftKey));
    assert.equal(h.storage.getItem(checkoutLead), null);

    h.window.firebase.database = database;
    h.element('checkVerification').click();
    await flush();
    assert.equal(h.calls.writes.length, 1);
    assert.equal(h.storage.getItem(draftKey), null);
  } finally { h.window.close(); }
});

test('checkout reaproveita os dados apenas para a conta verificada que iniciou o cadastro', async () => {
  const dom = new JSDOM(fs.readFileSync(site('pacotes.html'), 'utf8'), {
    url: 'https://menugestor.example.test/pacotes.html', runScripts: 'outside-only'
  });
  try {
    const { window } = dom;
    const uid = 'uid-ficticio';
    const form = window.document.getElementById('checkoutForm');
    let notify;
    window.localStorage.setItem(checkoutLead, JSON.stringify({ uid, ownerEmail: email, companyName: 'Empresa Exemplo' }));
    window.firebase = { apps: [{}], auth: () => ({ onAuthStateChanged(listener) { notify = listener; } }) };
    window.eval(fs.readFileSync(site('app.js'), 'utf8'));
    await flush();
    notify({ uid: 'outra-conta', email, emailVerified: true });
    assert.equal(form.elements.companyName.value, '');
    notify({ uid, email, emailVerified: false });
    assert.equal(form.elements.companyName.value, '');
    notify({ uid, email, emailVerified: true });
    assert.equal(form.elements.companyName.value, 'Empresa Exemplo');
    assert.equal(form.elements.ownerEmail.value, email);
    assert.equal(form.elements.ownerPassword.value, '');
  } finally { dom.window.close(); }
});

test('envia a confirmação padrão do Firebase quando o domínio de retorno exige autorização', async () => {
  const h = fixture(({ user, calls }) => {
    user.sendEmailVerification = async settings => {
      calls.mail.push(settings?.url ?? null);
      if (settings) throw { code: 'auth/unauthorized-continue-uri' };
    };
  });
  try {
    await flush();
    const form = h.element('registerForm');
    fillRegistration(form);
    submit(form);
    await flush();
    assert.deepEqual(h.calls.mail, ['https://menugestor.example.test/acesso.html?cadastro=retomar', null]);
    assert.match(h.element('registrationMessage').textContent, /Link enviado/);
  } finally { h.window.close(); }
});
