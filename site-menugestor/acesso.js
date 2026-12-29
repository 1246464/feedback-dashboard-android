const registerForm = document.querySelector("#registerForm");
const loginForm = document.querySelector("#loginForm");
const recovery = document.querySelector("#passwordRecovery");
const resetForm = document.querySelector("#resetForm");
const pendingRegistration = document.querySelector("#pendingRegistration");
const checkVerification = document.querySelector("#checkVerification");
const resendVerification = document.querySelector("#resendVerification");

const firebaseConfig = window.MENUGESTOR_CONFIG?.firebase || {
  apiKey: "AIzaSyDXZImk3GSK6nFfrxddpTbdacdjITrKFj0",
  authDomain: "insights-cardapio.firebaseapp.com",
  databaseURL: "https://insights-cardapio-default-rtdb.firebaseio.com",
  projectId: "insights-cardapio",
  storageBucket: "insights-cardapio.firebasestorage.app",
  messagingSenderId: "978548207212",
  appId: "1:978548207212:web:4f0d4c6278b9143714c237"
};

let firebaseReady = null;

function initFirebase() {
  if (!firebaseReady) {
    firebaseReady = Promise.resolve().then(() => {
      if (!firebase.apps.length) {
        firebase.initializeApp(firebaseConfig);
      }
      return firebase;
    });
  }
  return firebaseReady;
}

const checkoutLeadKey = "menugestor_lead";
const draftKey = uid => `menugestor_cadastro_pendente/${uid}`;
const verificationReturn = new URL("./acesso.html?cadastro=retomar", window.location.href);
let reviewing = false;
let leaving = false;

function setMessage(id, message, error = false) {
  const status = document.getElementById(id);
  status.dataset.error = String(error);
  status.textContent = message;
}

function readLead(key, user) {
  try {
    const lead = JSON.parse(localStorage.getItem(key));
    if (!lead || typeof lead.ownerEmail !== "string" || !user?.email ||
        lead.ownerEmail.toLowerCase() !== user.email.toLowerCase()) return null;
    return lead;
  } catch {
    return null;
  }
}

async function sendAccountLink(send, url) {
  try {
    await send({ url });
  } catch (error) {
    // Additional Firebase Hosting domains may need to be authorized for a custom return URL.
    if (error.code !== "auth/unauthorized-continue-uri") throw error;
    await send();
  }
}

function showPending(user, focus = false) {
  document.getElementById("verificationEmail").textContent = user.email;
  registerForm.hidden = true;
  pendingRegistration.hidden = false;
  if (focus) document.getElementById("verifyHeading").focus();
}

async function saveClientDraft(uid, lead) {
  await firebase.database().ref(`clientes/${uid}`).update({
    uid,
    nomeResponsavel: lead.ownerName,
    email: lead.ownerEmail,
    telefone: lead.ownerPhone,
    empresaNome: lead.companyName,
    documento: lead.companyDocument,
    status: "cadastro_iniciado",
    atualizadoEm: new Date().toISOString(),
    criadoEm: lead.createdAt
  });
}

async function resumeRegistration(user, { send = false, announce = false } = {}) {
  if (!user) return false;
  const draft = readLead(draftKey(user.uid), user);
  // Previous versions saved an unbound draft. Only consider it for the matching verified account.
  const oldLead = draft ? null : readLead(checkoutLeadKey, user);
  const legacy = oldLead && !oldLead.uid ? oldLead : null;
  if (!draft && !legacy) return false;
  if (reviewing || leaving) return true;

  reviewing = true;
  checkVerification.disabled = true;
  resendVerification.disabled = true;
  let handled = Boolean(draft);
  try {
    await user.reload();
    if (firebase.auth().currentUser?.uid !== user.uid) return false;
    if (draft) showPending(user, send || announce || pendingRegistration.hidden);
    if (!user.emailVerified) {
      if (!draft) return false;
      if (send) {
        await sendAccountLink(settings => user.sendEmailVerification(settings), verificationReturn.href);
        setMessage("registrationMessage", "Link enviado. Confira também a caixa de spam.");
      } else if (announce) {
        setMessage("registrationMessage", "A confirmação ainda está pendente. Abra o link do e-mail e tente novamente.");
      }
      return true;
    }

    await user.getIdToken(true);
    if (legacy) {
      const db = firebase.database();
      const [profile, client] = await Promise.all([
        db.ref(`usuarios/${user.uid}`).get(), db.ref(`clientes/${user.uid}`).get()
      ]);
      const status = client.val()?.status;
      if (profile.exists() || (status && status !== "cadastro_iniciado")) return false;
      handled = true;
    }
    if (firebase.auth().currentUser?.uid !== user.uid) return false;

    const lead = draft || legacy;
    setMessage("registrationMessage", "E-mail confirmado. Salvando seu cadastro…");
    await saveClientDraft(user.uid, lead);
    localStorage.setItem(checkoutLeadKey, JSON.stringify({ ...lead, uid: user.uid }));
    localStorage.removeItem(draftKey(user.uid));
    leaving = true;
    window.location.assign("./pacotes.html");
    return true;
  } catch (error) {
    if (!handled) return false;
    showPending(user, announce);
    setMessage("registrationMessage", error.code === "auth/too-many-requests"
      ? "Muitas tentativas. Aguarde um pouco antes de pedir outro link."
      : "Não foi possível continuar agora. Tente novamente nesta página.", true);
    return true;
  } finally {
    reviewing = false;
    checkVerification.disabled = false;
    resendVerification.disabled = false;
  }
}

registerForm.addEventListener("submit", async event => {
  event.preventDefault();
  const button = registerForm.querySelector("button[type=submit]");
  if (button.disabled) return;
  const fields = new FormData(registerForm);
  const lead = Object.fromEntries(["companyName", "companyDocument", "ownerName", "ownerEmail", "ownerPhone"]
    .map(key => [key, fields.get(key).trim()]));
  if (Object.values(lead).some(value => !value)) {
    setMessage("registrationMessage", "Preencha todos os campos para criar a conta.", true);
    return;
  }
  button.disabled = true;
  try {
    setMessage("registrationMessage", "Criando sua conta…");
    await initFirebase();
    const { user } = await firebase.auth().createUserWithEmailAndPassword(lead.ownerEmail, fields.get("ownerPassword"));
    localStorage.setItem(draftKey(user.uid), JSON.stringify({ ...lead, createdAt: new Date().toISOString() }));
    registerForm.elements.ownerPassword.value = "";
    await resumeRegistration(user, { send: true });
  } catch (error) {
    setMessage("registrationMessage", error.code === "auth/email-already-in-use"
      ? "Já existe uma conta com este e-mail. Entre no painel ou recupere a senha."
      : "Não foi possível criar a conta. Confira os dados e tente novamente.", true);
  } finally {
    button.disabled = false;
  }
});

loginForm.addEventListener("submit", async event => {
  event.preventDefault();
  const button = loginForm.querySelector("button[type=submit]");
  if (button.disabled) return;
  const fields = new FormData(loginForm);
  button.disabled = true;
  try {
    setMessage("loginMessage", "Entrando no painel…");
    await initFirebase();
    const { user } = await firebase.auth().signInWithEmailAndPassword(fields.get("loginEmail").trim(), fields.get("loginPassword"));
    if (await resumeRegistration(user, { announce: true })) {
      setMessage("loginMessage", "");
      return;
    }
    leaving = true;
    window.location.assign("./dashboard.html");
  } catch {
    setMessage("loginMessage", "Não foi possível entrar. Confira o e-mail e a senha.", true);
  } finally {
    button.disabled = false;
  }
});

recovery.addEventListener("toggle", () => {
  if (recovery.open && !resetForm.elements.resetEmail.value) {
    resetForm.elements.resetEmail.value = loginForm.elements.loginEmail.value;
  }
});

resetForm.addEventListener("submit", async event => {
  event.preventDefault();
  const button = resetForm.querySelector("button[type=submit]");
  if (button.disabled) return;
  button.disabled = true;
  const sent = "Se existir uma conta com esse e-mail, você receberá um link para redefinir a senha.";
  try {
    setMessage("resetMessage", "Solicitando link…");
    await initFirebase();
    const email = resetForm.elements.resetEmail.value.trim();
    await sendAccountLink(settings => firebase.auth().sendPasswordResetEmail(email, settings),
      new URL("./acesso.html", location.href).href);
    setMessage("resetMessage", sent);
  } catch (error) {
    if (error.code === "auth/user-not-found") setMessage("resetMessage", sent);
    else setMessage("resetMessage", "Não foi possível solicitar o link agora. Tente novamente em instantes.", true);
  } finally {
    button.disabled = false;
  }
});

const checkSession = () => initFirebase().then(() => resumeRegistration(firebase.auth().currentUser));
checkVerification.addEventListener("click", () => void resumeRegistration(firebase.auth().currentUser, { announce: true }));
resendVerification.addEventListener("click", () => void resumeRegistration(firebase.auth().currentUser, { send: true }));
const checkOnReturn = () => void checkSession().catch(() => {});
window.addEventListener("focus", checkOnReturn);
window.addEventListener("pageshow", checkOnReturn);
document.addEventListener("visibilitychange", () => {
  if (!document.hidden) checkOnReturn();
});
initFirebase().then(() => {
  firebase.auth().onAuthStateChanged(user => {
    if (loginForm.querySelector("button[type=submit]").disabled) return;
    registerForm.hidden = false;
    pendingRegistration.hidden = true;
    if (user) void resumeRegistration(user);
    else if (new URLSearchParams(location.search).get("cadastro") === "retomar") {
      setMessage("loginMessage", "Entre com a conta do cadastro no navegador em que você começou.");
    }
  });
}).catch(() => {});
