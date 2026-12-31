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

async function sendAccountLink(send, url) {
  try {
    await send({ url });
  } catch (error) {
    // Additional Firebase Hosting domains may need to be authorized for a custom return URL.
    if (error.code !== "auth/unauthorized-continue-uri") throw error;
    await send();
  }
}

function signInWithGoogle({ chooseAccount = false } = {}) {
  const provider = new firebase.auth.GoogleAuthProvider();
  if (chooseAccount) provider.setCustomParameters({ prompt: "select_account" });
  return firebase.auth().signInWithPopup(provider);
}

function googleSignInMessage(error) {
  if (error?.code === "auth/account-exists-with-different-credential") {
    return "Este e-mail já está vinculado a outra forma de acesso. Entre por e-mail e senha.";
  }
  if (error?.code === "auth/popup-blocked") return "Permita a janela do Google no navegador e tente novamente.";
  if (error?.code === "auth/popup-closed-by-user" || error?.code === "auth/cancelled-popup-request") {
    return "A janela do Google foi fechada. Você pode tentar de novo.";
  }
  if (["auth/operation-not-allowed", "auth/unauthorized-domain"].includes(error?.code)) {
    return "O login com Google está indisponível neste endereço. Você pode continuar por e-mail.";
  }
  return "Não foi possível entrar com Google. Tente novamente.";
}
