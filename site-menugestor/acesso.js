const registerForm = document.querySelector("#registerForm");
const loginForm = document.querySelector("#loginForm");
const accessMessage = document.querySelector("#accessMessage");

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

function setMessage(message) {
  if (accessMessage) accessMessage.textContent = message;
}

function saveLead(formData) {
  const lead = {
    companyName: String(formData.get("companyName") || "").trim(),
    companyDocument: String(formData.get("companyDocument") || "").trim(),
    ownerName: String(formData.get("ownerName") || "").trim(),
    ownerEmail: String(formData.get("ownerEmail") || "").trim(),
    ownerPhone: String(formData.get("ownerPhone") || "").trim(),
    createdAt: new Date().toISOString()
  };
  localStorage.setItem("menugestor_lead", JSON.stringify(lead));
  return lead;
}

async function createOrSignIn(email, password) {
  await initFirebase();
  try {
    return await firebase.auth().createUserWithEmailAndPassword(email, password);
  } catch (error) {
    if (error && error.code === "auth/email-already-in-use") {
      return firebase.auth().signInWithEmailAndPassword(email, password);
    }
    throw error;
  }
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

registerForm?.addEventListener("submit", async (event) => {
  event.preventDefault();
  const formData = new FormData(registerForm);
  const ownerEmail = String(formData.get("ownerEmail") || "").trim();
  const ownerPassword = String(formData.get("ownerPassword") || "").trim();

  if (ownerPassword.length < 6) {
    setMessage("A senha precisa ter pelo menos 6 caracteres.");
    return;
  }

  try {
    setMessage("Criando acesso da empresa...");
    const lead = saveLead(formData);
    const credential = await createOrSignIn(ownerEmail, ownerPassword);
    if (!credential.user.emailVerified) {
      await credential.user.sendEmailVerification();
      setMessage("Enviamos um link de confirmação. Abra o link e envie este formulário de novo para continuar.");
      return;
    }
    await credential.user.getIdToken(true);
    await saveClientDraft(credential.user.uid, lead);
    window.location.href = "./pacotes.html";
  } catch (error) {
    setMessage("Não foi possível criar esse acesso. Confira os dados e tente novamente.");
  }
});

loginForm?.addEventListener("submit", async (event) => {
  event.preventDefault();
  const formData = new FormData(loginForm);
  const email = String(formData.get("loginEmail") || "").trim();
  const password = String(formData.get("loginPassword") || "").trim();

  try {
    setMessage("Entrando no painel...");
    await initFirebase();
    await firebase.auth().signInWithEmailAndPassword(email, password);
    window.location.href = "./dashboard.html";
  } catch (error) {
    setMessage("Não foi possível entrar. Confira e-mail e senha.");
  }
});
