const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const { JSDOM, VirtualConsole } = require('jsdom');

const site = file => path.join(__dirname, '../site-menugestor', file);
const email = 'gestora@example.test';
const uid = 'uid-ficticio';
const requestPath = `solicitacoesAtivacaoMenuGestor/${uid}`;
const key = `menugestor_cadastro/${uid}`;
const flush = () => new Promise(resolve => setImmediate(resolve));
const company = { companyName: 'Cozinha Exemplo', companyDocument: '12345678000100',
  companyCity: 'São Paulo', ownerName: 'Gestora Exemplo', ownerPhone: '11900000000' };

function fixture(page, start = () => {}) {
  const console = new VirtualConsole();
  const errors = [];
  console.on('jsdomError', error => errors.push(error.message));
  const dom = new JSDOM(fs.readFileSync(site(page + '.html'), 'utf8'), {
    url: `https://menugestor.example.test/${page}.html`, runScripts: 'outside-only', virtualConsole: console
  });
  const { window } = dom;
  const calls = { mail: [], reset: [], google: 0, writes: [], reads: [], records: {} };
  const user = { uid, email, emailVerified: false, displayName: null, verifiedRemotely: false,
    async reload() { this.emailVerified = this.verifiedRemotely; },
    async getIdToken() {},
    async sendEmailVerification(settings) { calls.mail.push(settings?.url || null); }
  };
  let listener;
  const auth = {
    currentUser: null,
    onAuthStateChanged(callback) { listener = callback; queueMicrotask(() => listener(this.currentUser)); },
    async createUserWithEmailAndPassword() { this.currentUser = user; listener(this.currentUser); return { user }; },
    async signInWithEmailAndPassword() { this.currentUser = user; listener?.(user); return { user }; },
    async signInWithPopup(provider) {
      calls.google++;
      calls.googleParameters = provider.parameters;
      user.emailVerified = user.verifiedRemotely = true;
      user.displayName = 'Nome do Google';
      this.currentUser = user;
      listener?.(user);
      return { user };
    },
    async sendPasswordResetEmail(address, settings) { calls.reset.push({ address, url: settings?.url }); },
    async signOut() { this.currentUser = null; listener(this.currentUser); }
  };
  window.firebase = { apps: [{}] };
  window.firebase.auth = Object.assign(() => auth, { GoogleAuthProvider: class { setCustomParameters(parameters) { this.parameters = parameters; } } });
  window.firebase.database = Object.assign(() => ({ ref: ref => ({
    get: async () => {
      calls.reads.push(ref);
      return { exists: () => calls.records[ref] != null, val: () => calls.records[ref] ?? null };
    },
    set: async data => {
      calls.writes.push({ ref, data });
      if (calls.offline) throw Error('offline');
      calls.records[ref] = data;
    }
  }) }), { ServerValue: { TIMESTAMP: { '.sv': 'timestamp' } } });
  start({ auth, user, window, calls });
  for (const file of ['conta-firebase', ...(page === 'acesso' ? [] : ['cadastro-planos']), page]) {
    vm.runInContext(fs.readFileSync(site(file + '.js'), 'utf8'), dom.getInternalVMContext(), { filename: file + '.js' });
  }
  return { window, auth, user, calls, errors, storage: window.localStorage, document: window.document,
    element: id => window.document.getElementById(id) };
}

const submit = form => form.requestSubmit(form.querySelector('button[type=submit]') || form.querySelector('button:not([type])'));
const fill = (form, values) => {
  for (const [name, value] of Object.entries(values)) form.elements[name].value = value;
};
function pickPlan(h, packageId) {
  const form = h.element('planForm');
  form.elements.plan.value = packageId;
  submit(form);
}

test('Google aproveita o nome e o e-mail, permite revisar e registra um único pedido pendente sem dados de cobrança', async () => {
  const h = fixture('cadastro');
  try {
    await flush();
    h.element('useGoogle').click();
    await flush();
    assert.equal(h.calls.google, 1);
    assert.equal(h.calls.googleParameters.prompt, "select_account");
    assert.equal(h.element('stepPlan').hidden, false);
    pickPlan(h, 'profissional');
    assert.equal(h.element('companyForm').elements.ownerName.value, 'Nome do Google');
    fill(h.element('companyForm'), company);
    submit(h.element('companyForm'));
    assert.equal(h.element('stepReview').hidden, false);
    assert.match(h.element('reviewSummary').textContent, /gestora@example.test/);
    assert.match(h.element('reviewSummary').textContent, /Profissional/);
    assert.match(h.element('reviewSummary').textContent, /Cozinha Exemplo/);
    h.document.querySelector('[data-back="2"]').click();
    assert.equal(h.element('companyForm').elements.companyName.value, 'Cozinha Exemplo');
    submit(h.element('companyForm'));
    h.element('requestActivation').click();
    h.element('requestActivation').click();
    await flush();
    assert.equal(h.calls.writes.length, 1);
    assert.equal(h.calls.writes[0].ref, requestPath);
    assert.deepEqual(JSON.parse(JSON.stringify(h.calls.writes[0].data)), {
      ...company, plan: 'profissional', email, status: 'pendente', criadoEm: { '.sv': 'timestamp' }
    });
    assert.equal(h.element('stepResult').hidden, false);
    assert.equal(h.storage.getItem(key), null);
    assert.deepEqual(h.errors, []);
  } finally { h.window.close(); }
});

test('conta criada por e-mail confirma pelo retorno, com reenvio padrão quando o domínio extra não está autorizado', async () => {
  const h = fixture('cadastro', ({ user, calls, window }) => {
    user.sendEmailVerification = async settings => {
      calls.mail.push(settings?.url || null);
      if (settings) throw { code: 'auth/unauthorized-continue-uri' };
    };
    window.localStorage.setItem(`menugestor_cadastro_pendente/${uid}`, JSON.stringify({ ...company, ownerEmail: email }));
  });
  try {
    await flush();
    fill(h.element('emailForm'), { email, password: 'senha-de-teste' });
    submit(h.element('emailForm'));
    await flush();
    assert.deepEqual(h.calls.mail, ['https://menugestor.example.test/cadastro.html', null]);
    assert.equal(h.element('verifyAccount').hidden, false);
    assert.equal(h.element('stepPlan').hidden, true);
    assert.doesNotMatch(h.storage.getItem(key), /senha-de-teste|password/);
    h.user.verifiedRemotely = true;
    h.window.dispatchEvent(new h.window.Event('focus'));
    await flush();
    assert.equal(h.element('stepPlan').hidden, false);
    pickPlan(h, 'inicial');
    assert.equal(h.element('companyForm').elements.companyName.value, 'Cozinha Exemplo');
    assert.equal(h.calls.writes.length, 0);
  } finally { h.window.close(); }
});

test('rascunho de outra conta fica separado e uma solicitação anterior aparece sem nova gravação', async () => {
  const h = fixture('cadastro', ({ user, auth, window, calls }) => {
    user.emailVerified = true;
    auth.currentUser = user;
    window.localStorage.setItem('menugestor_cadastro/outra-conta', JSON.stringify({ company, plan: 'inicial' }));
    calls.records[requestPath] = { ...company, plan: 'operacao', email };
  });
  try {
    await flush();
    assert.equal(h.element('stepResult').hidden, false);
    assert.match(h.element('resultMessage').textContent, /Operação/);
    assert.equal(h.calls.writes.length, 0);
    assert.equal(h.storage.getItem(key), null);
    assert.ok(h.storage.getItem('menugestor_cadastro/outra-conta'));
  } finally { h.window.close(); }
});

test('erro de envio deixa a revisão aberta para tentar de novo', async () => {
  const h = fixture('cadastro', ({ user, auth, window, calls }) => {
    user.emailVerified = true;
    auth.currentUser = user;
    window.localStorage.setItem(key, JSON.stringify({ company, plan: 'inicial' }));
    calls.offline = true;
  });
  try {
    await flush();
    submit(h.element('planForm'));
    submit(h.element('companyForm'));
    h.element('requestActivation').click();
    await flush();
    assert.equal(h.element('stepReview').hidden, false);
    assert.match(h.element('flowMessage').textContent, /Não foi possível enviar/);
    assert.ok(h.storage.getItem(key));
    h.calls.offline = false;
    h.element('requestActivation').click();
    await flush();
    assert.equal(h.element('stepResult').hidden, false);
    assert.equal(h.storage.getItem(key), null);
  } finally { h.window.close(); }
});

test('recuperação de senha usa o Firebase e dá a mesma resposta para e-mail desconhecido', async () => {
  const h = fixture('acesso');
  try {
    const form = h.element('resetForm');
    fill(form, { resetEmail: email });
    submit(form);
    await flush();
    assert.deepEqual(h.calls.reset, [{ address: email, url: 'https://menugestor.example.test/acesso.html' }]);
    const message = h.element('resetMessage').textContent;
    h.auth.sendPasswordResetEmail = async () => { throw { code: 'auth/user-not-found' }; };
    submit(form);
    await flush();
    assert.match(message, /Se existir uma conta/);
    assert.equal(h.element('resetMessage').textContent, message);
  } finally { h.window.close(); }
});

test('quem já tem conta pode entrar por e-mail no próprio cadastro', async () => {
  const h = fixture('cadastro', ({ user, calls }) => {
    user.emailVerified = true;
    calls.records[`usuarios/${uid}/empresaId`] = 'empresa-exemplo';
  });
  try {
    await flush();
    h.element('emailMode').click();
    assert.equal(h.element('emailSubmit').textContent, 'Entrar com e-mail');
    fill(h.element('emailForm'), { email, password: 'senha-de-teste' });
    submit(h.element('emailForm'));
    await flush();
    assert.equal(h.element('stepResult').hidden, false);
    assert.match(h.element('resultTitle').textContent, /já está vinculada/);
    assert.equal(h.calls.writes.length, 0);
  } finally { h.window.close(); }
});

test('a fila só é carregada para a conta da administração da plataforma', async () => {
  for (const platformAdmin of [false, true]) {
    const h = fixture('ativacoes', ({ user, auth, calls }) => {
      user.emailVerified = true;
      user.getIdTokenResult = async () => ({ claims: { platformAdmin } });
      auth.currentUser = user;
      calls.records.solicitacoesAtivacaoMenuGestor = {
        ficticio: { ...company, email, status: 'pendente', plan: 'inicial', criadoEm: 1735516800000 }
      };
    });
    try {
      await flush();
      assert.equal(h.calls.reads.length, platformAdmin ? 1 : 0);
      assert.equal(h.element('activationQueue').children.length, platformAdmin ? 1 : 0);
    } finally { h.window.close(); }
  }
});

test('cadastro aberto com uma conta já vinculada permite sair e criar um novo acesso', async () => {
  const h = fixture('cadastro', ({ user, auth, calls }) => {
    user.emailVerified = true;
    auth.currentUser = user;
    calls.records[`usuarios/${uid}/empresaId`] = 'empresa-exemplo';
  });
  try {
    await flush();
    assert.equal(h.element('stepResult').hidden, false);
    assert.equal(h.element('switchAccount').hidden, false);

    h.element('switchAccount').click();
    await flush();
    assert.equal(h.auth.currentUser, null);
    assert.equal(h.element('accountChoice').hidden, false);
    assert.equal(h.element('switchAccount').hidden, true);
    assert.equal(h.element('emailSubmit').textContent, 'Criar conta com e-mail');

    const form = h.element('emailForm');
    fill(form, { email: 'novo@example.test', password: 'senha-de-teste' });
    Object.assign(h.user, { uid: 'novo-uid', email: 'novo@example.test', emailVerified: false });
    submit(form);
    await flush();
    assert.equal(h.element('verifyAccount').hidden, false);
    assert.equal(h.element('verificationAddress').textContent, 'novo@example.test');
    assert.equal(h.calls.mail.length, 1);
  } finally { h.window.close(); }
});

test('uma sessão reaberta sem rascunho espera a escolha da conta antes de avançar', async () => {
  const h = fixture('cadastro', ({ user, auth }) => {
    user.emailVerified = true;
    auth.currentUser = user;
  });
  try {
    await flush();
    assert.equal(h.element('stepPlan').hidden, true);
    assert.equal(h.element('confirmedAccount').hidden, false);
    assert.match(h.element('confirmedAddress').textContent, /gestora@example.test/);
    h.element('continueAccount').click();
    assert.equal(h.element('stepPlan').hidden, false);
    assert.equal(h.element('switchAccount').hidden, false);
  } finally { h.window.close(); }
});
