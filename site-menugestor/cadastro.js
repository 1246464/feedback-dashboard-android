const field = id => document.getElementById(id);
const stages = ["stepAccount", "stepPlan", "stepCompany", "stepReview", "stepResult"];
const companyFields = {
  companyName: "Empresa", companyDocument: "CNPJ", companyCity: "Cidade",
  ownerName: "Responsável", ownerPhone: "Telefone"
};
const emailForm = field("emailForm");
const companyForm = field("companyForm");
const planForm = field("planForm");
const switchAccount = field("switchAccount");
const selectedFromLink = new URLSearchParams(location.search).get("pacote");
const requestPath = uid => `solicitacoesAtivacaoMenuGestor/${uid}`;
const storageKey = uid => `menugestor_cadastro/${uid}`;
let currentUser;
let state = {};
let stage = 0;
let accountReady = false;
let lookupGeneration = 0;
let checkingEmail = false;
let signingIn = false;
let sendingRequest = false;

function showMessage(message = "", error = false) {
  const status = field("flowMessage");
  status.textContent = message;
  status.dataset.error = String(error);
}

function showStage(index, focus = true) {
  stage = index;
  stages.forEach((id, i) => { field(id).hidden = i !== index; });
  field("progress").hidden = index === 4;
  [...field("progress").children].forEach((item, i) => {
    if (i === index) item.setAttribute("aria-current", "step");
    else item.removeAttribute("aria-current");
  });
  showMessage();
  if (focus) field(stages[index]).querySelector("h2").focus();
}

function localValue(key) {
  try { return JSON.parse(localStorage.getItem(key)); }
  catch { return null; }
}

function loadState(user) {
  const saved = localValue(storageKey(user.uid));
  const prior = localValue(`menugestor_cadastro_pendente/${user.uid}`) || localValue("menugestor_lead");
  const matchingPrior = prior && (!prior.uid || prior.uid === user.uid) &&
    typeof prior.ownerEmail === "string" && prior.ownerEmail.toLowerCase() === user.email?.toLowerCase() ? prior : {};
  const values = saved?.company || matchingPrior;
  const company = Object.fromEntries(Object.keys(companyFields).map(key => [
    key, typeof values[key] === "string" ? values[key] : ""
  ]));
  company.ownerName ||= user.displayName || "";
  return { plan: Object.hasOwn(cadastroPlanos, selectedFromLink) ? selectedFromLink : saved?.plan, company };
}

function saveState() {
  if (!currentUser) return;
  try { localStorage.setItem(storageKey(currentUser.uid), JSON.stringify(state)); }
  catch { /* The in-page draft is still available. */ }
}

function clearState() {
  try { localStorage.removeItem(storageKey(currentUser.uid)); }
  catch { /* The request is stored in Firebase. */ }
}

for (const [id, plan] of Object.entries(cadastroPlanos)) {
  const row = document.createElement("label");
  row.className = "cadastro-plan";
  const radio = document.createElement("input");
  radio.type = "radio";
  radio.name = "plan";
  radio.value = id;
  radio.required = true;
  const title = document.createElement("strong");
  title.textContent = plan.nome;
  const description = document.createElement("span");
  description.textContent = plan.descricao;
  const list = document.createElement("ul");
  for (const item of plan.itens) {
    const li = document.createElement("li");
    li.textContent = item;
    list.append(li);
  }
  row.append(radio, title, description, list);
  field("planOptions").append(row);
}

function showResult(existing, linked = false) {
  field("resultTitle").textContent = linked ? "Sua conta já está vinculada" : "Solicitação enviada";
  field("resultMessage").textContent = linked
    ? "Use esta conta para entrar no painel da sua empresa."
    : `Recebemos o pedido de ${existing.companyName} para o pacote ${cadastroPlanos[existing.plan]?.nome || existing.plan}. A ativação está pendente de análise.`;
  field("resultLink").textContent = linked ? "Entrar no painel" : "Voltar para Acesso";
  field("resultLink").href = linked ? "./dashboard.html" : "./acesso.html";
  showStage(4);
}

function showAccountPanels({ verified = false, pending = false, retry = false } = {}) {
  field("accountChoice").hidden = Boolean(currentUser);
  field("verifyAccount").hidden = !pending;
  field("confirmedAccount").hidden = !verified;
  field("retryAccount").hidden = !retry;
}

async function loadAccount(user, { next = true } = {}) {
  const lookup = ++lookupGeneration;
  const changed = currentUser?.uid !== user?.uid;
  if (changed || !accountReady) showStage(0, false);
  if (changed) state = user ? loadState(user) : {};
  currentUser = user;
  switchAccount.hidden = !user;
  accountReady = false;
  if (!user) {
    showAccountPanels();
    if (changed) {
      emailForm.reset();
      setEmailMode(false);
      emailForm.elements.email.focus();
    }
    return;
  }
  if (!user.emailVerified) {
    saveState();
    field("verificationAddress").textContent = user.email;
    showAccountPanels({ pending: true });
    return;
  }
  showAccountPanels();
  try {
    await user.getIdToken(true);
    const db = firebase.database();
    const [profile, request] = await Promise.all([
      db.ref(`usuarios/${user.uid}/empresaId`).get(), db.ref(requestPath(user.uid)).get()
    ]);
    if (lookup !== lookupGeneration) return;
    if (profile.exists() || request.exists()) {
      showResult(request.val(), profile.exists());
      return;
    }
    accountReady = true;
    field("confirmedAddress").textContent = `Conta conectada: ${user.email}`;
    showAccountPanels({ verified: true });
    if (next) openPlan();
  } catch {
    if (lookup !== lookupGeneration) return;
    showAccountPanels({ retry: true });
    showMessage("Não foi possível carregar seu cadastro. Tente novamente.", true);
  }
}

function openPlan() {
  if (!accountReady) return;
  for (const radio of planForm.querySelectorAll("input")) radio.checked = radio.value === state.plan;
  showStage(1);
}

async function sendVerification(user) {
  await sendAccountLink(settings => user.sendEmailVerification(settings),
    new URL("./cadastro.html", location.href).href);
}

function setEmailMode(existing) {
  signingIn = existing;
  field("emailSubmit").textContent = existing ? "Entrar com e-mail" : "Criar conta com e-mail";
  field("emailMode").textContent = existing ? "Quero criar uma conta" : "Já tenho conta por e-mail";
  field("emailRecovery").hidden = !existing;
  const password = emailForm.elements.password;
  password.autocomplete = existing ? "current-password" : "new-password";
  if (existing) password.removeAttribute("minlength");
  else password.minLength = 6;
}

field("emailMode").addEventListener("click", () => {
  if (field("emailSubmit").disabled) return;
  setEmailMode(!signingIn);
  showMessage();
  emailForm.elements.email.focus();
});

emailForm.addEventListener("submit", async event => {
  event.preventDefault();
  const submit = field("emailSubmit");
  if (submit.disabled) return;
  submit.disabled = true;
  try {
    const email = emailForm.elements.email.value.trim();
    const password = emailForm.elements.password.value;
    const auth = firebase.auth();
    if (signingIn) {
      await auth.signInWithEmailAndPassword(email, password);
    } else {
      const { user } = await auth.createUserWithEmailAndPassword(email, password);
      await sendVerification(user);
      if (currentUser?.uid === user.uid && !currentUser.emailVerified) {
        showMessage("Link enviado. Confira também a caixa de spam.");
      }
    }
    emailForm.reset();
  } catch (error) {
    if (!signingIn && error?.code === "auth/email-already-in-use") {
      setEmailMode(true);
      showMessage("Este e-mail já tem conta. Entre com sua senha ou solicite a recuperação.", true);
    } else {
      showMessage(signingIn ? "Não foi possível entrar. Confira o e-mail e a senha."
        : "Não foi possível concluir esta ação. Confira os dados ou tente reenviar o link.", true);
    }
  } finally { submit.disabled = false; }
});

field("useGoogle").addEventListener("click", async event => {
  const button = event.currentTarget;
  button.disabled = true;
  try { await signInWithGoogle({ chooseAccount: true }); }
  catch (error) { showMessage(googleSignInMessage(error), true); }
  finally { button.disabled = false; }
});

async function recheckEmail({ send = false, announce = false } = {}) {
  const user = currentUser;
  if (!user || user.emailVerified || checkingEmail) return;
  checkingEmail = true;
  field("verifyAgain").disabled = true;
  field("sendAgain").disabled = true;
  try {
    await user.reload();
    if (currentUser?.uid !== user.uid) return;
    if (user.emailVerified) await loadAccount(user);
    else if (send) {
      await sendVerification(user);
      if (currentUser?.uid === user.uid) showMessage("Link reenviado. Confira também a caixa de spam.");
    } else if (announce) showMessage("A confirmação ainda está pendente. Confira o link no e-mail.");
  } catch {
    if ((send || announce) && currentUser?.uid === user.uid) {
      showMessage("Não foi possível conferir seu e-mail agora. Tente novamente.", true);
    }
  } finally {
    checkingEmail = false;
    field("verifyAgain").disabled = false;
    field("sendAgain").disabled = false;
  }
}

field("verifyAgain").addEventListener("click", () => void recheckEmail({ announce: true }));
field("sendAgain").addEventListener("click", () => void recheckEmail({ send: true }));
field("retryAccount").addEventListener("click", () => void loadAccount(currentUser));
field("continueAccount").addEventListener("click", openPlan);
window.addEventListener("focus", () => void recheckEmail());
window.addEventListener("pageshow", () => void recheckEmail());
document.addEventListener("visibilitychange", () => {
  if (!document.hidden) void recheckEmail();
});
switchAccount.addEventListener("click", async () => {
  if (switchAccount.disabled) return;
  switchAccount.disabled = true;
  try {
    await firebase.auth().signOut();
  } catch {
    showMessage("Não foi possível sair desta conta. Tente novamente.", true);
  } finally {
    switchAccount.disabled = false;
  }
});

function openCompany() {
  for (const key of Object.keys(companyFields)) companyForm.elements[key].value = state.company[key] || "";
  showStage(2);
}

planForm.addEventListener("change", () => {
  state.plan = planForm.elements.plan.value;
  saveState();
});
planForm.addEventListener("submit", event => {
  event.preventDefault();
  if (stage !== 1 || !accountReady) return;
  state.plan = planForm.elements.plan.value;
  if (!Object.hasOwn(cadastroPlanos, state.plan)) return;
  saveState();
  openCompany();
});

function recordCompany(formData) {
  state.company = Object.fromEntries(Object.keys(companyFields).map(key => [key, formData.get(key).trim()]));
  saveState();
}
companyForm.addEventListener("input", () => recordCompany(new FormData(companyForm)));
companyForm.addEventListener("submit", event => {
  event.preventDefault();
  if (stage !== 2 || !accountReady) return;
  recordCompany(new FormData(companyForm));
  if (Object.values(state.company).some(value => !value)) {
    showMessage("Preencha todos os dados da empresa.", true);
    return;
  }
  const summary = field("reviewSummary");
  summary.replaceChildren();
  for (const [label, value] of [
    ["E-mail", currentUser.email], ["Pacote", cadastroPlanos[state.plan].nome],
    ...Object.entries(companyFields).map(([key, label]) => [label, state.company[key]])
  ]) {
    const term = document.createElement("dt");
    term.textContent = label;
    const description = document.createElement("dd");
    description.textContent = value;
    summary.append(term, description);
  }
  showStage(3);
});

document.querySelectorAll("[data-back]").forEach(button => button.addEventListener("click", () => {
  if (!accountReady || sendingRequest) return;
  const target = Number(button.dataset.back);
  if (target === 1) openPlan();
  else if (target === 2) openCompany();
  else showStage(0);
}));

field("requestActivation").addEventListener("click", async event => {
  if (stage !== 3 || !accountReady || sendingRequest) return;
  const user = currentUser;
  const button = event.currentTarget;
  sendingRequest = true;
  button.disabled = true;
  switchAccount.disabled = true;
  showMessage("Enviando sua solicitação…");
  const db = firebase.database();
  const ref = db.ref(requestPath(user.uid));
  const request = {
    ...state.company, plan: state.plan, email: user.email,
    status: "pendente", criadoEm: firebase.database.ServerValue.TIMESTAMP
  };
  try {
    try { await ref.set(request); }
    catch (error) {
      const saved = await ref.get();
      if (!saved.exists()) throw error;
      Object.assign(request, saved.val());
    }
    if (currentUser?.uid === user.uid) {
      clearState();
      showResult(request);
    }
  } catch {
    if (currentUser?.uid === user.uid) showMessage("Não foi possível enviar a solicitação. Seus dados continuam nesta página.", true);
  } finally {
    sendingRequest = false;
    button.disabled = false;
    switchAccount.disabled = false;
  }
});

initFirebase().then(() => {
  let restoringSession = true;
  firebase.auth().onAuthStateChanged(user => {
    const hasDraft = user && (localValue(storageKey(user.uid)) ||
      localValue(`menugestor_cadastro_pendente/${user.uid}`));
    const next = !restoringSession || Boolean(hasDraft);
    restoringSession = false;
    void loadAccount(user, { next });
  }, () => {
    showMessage("Não foi possível conectar sua conta. Recarregue a página e tente novamente.", true);
  });
}).catch(() => showMessage("Não foi possível conectar ao cadastro. Recarregue a página e tente novamente.", true));
