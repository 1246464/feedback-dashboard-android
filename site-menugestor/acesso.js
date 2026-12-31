const loginForm = document.querySelector("#loginForm");
const recovery = document.querySelector("#passwordRecovery");
const resetForm = document.querySelector("#resetForm");
const googleLogin = document.querySelector("#googleLogin");

function setMessage(id, message, error = false) {
  const status = document.getElementById(id);
  status.dataset.error = String(error);
  status.textContent = message;
}

async function openAccount(user) {
  if (user.emailVerified) {
    const profile = await firebase.database().ref(`usuarios/${user.uid}/empresaId`).get();
    if (profile.exists()) {
      window.location.assign("./dashboard.html");
      return;
    }
  } else if (!localStorage.getItem(`menugestor_cadastro_pendente/${user.uid}`) &&
      !localStorage.getItem(`menugestor_cadastro/${user.uid}`)) {
    // Existing accounts still use the dashboard's e-mail verification flow.
    window.location.assign("./dashboard.html");
    return;
  }
  window.location.assign("./cadastro.html");
}

if (new URLSearchParams(location.search).get("cadastro") === "retomar" || location.hash === "#cadastro") {
  window.location.replace("./cadastro.html");
}

googleLogin.addEventListener("click", async () => {
  googleLogin.disabled = true;
  try {
    await initFirebase();
    const { user } = await signInWithGoogle();
    await openAccount(user);
  } catch (error) {
    setMessage("loginMessage", googleSignInMessage(error), true);
  } finally {
    googleLogin.disabled = false;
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
    await openAccount(user);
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
