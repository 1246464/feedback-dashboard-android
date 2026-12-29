"use strict";

const packageEditor = document.querySelector("#package-editor");
const assignment = document.querySelector("#package-assignment");
const editorSelect = document.querySelector("#package-select");
const assignmentSelect = document.querySelector("#package-assignment-select");
const moduleList = document.querySelector("#package-modules");
const statusLine = document.querySelector("#package-status");
const workspace = document.querySelector("#package-content");
const currentPackageLine = document.querySelector("#package-current");
const companyField = assignment.elements.empresa;
const catalogPath = "pacotesMenuGestor";
const assignmentsPath = "assinaturasMenuGestor";
let packages = {};
let generation = 0;
let assignmentRead = 0;

const packageFirebaseConfig = window.MENUGESTOR_CONFIG?.firebase || {
  apiKey: "AIzaSyDXZImk3GSK6nFfrxddpTbdacdjITrKFj0",
  authDomain: "insights-cardapio.firebaseapp.com",
  databaseURL: "https://insights-cardapio-default-rtdb.firebaseio.com",
  projectId: "insights-cardapio",
  storageBucket: "insights-cardapio.firebasestorage.app",
  messagingSenderId: "978548207212",
  appId: "1:978548207212:web:4f0d4c6278b9143714c237"
};
firebase.initializeApp(packageFirebaseConfig);
const db = firebase.database();
companyField.value = new URLSearchParams(location.search).get("empresaId") || "";

for (const [key, label] of Object.entries(MenuGestorAccess.planModules)) {
  const row = document.createElement("label");
  const checkbox = document.createElement("input");
  checkbox.name = "modulo";
  checkbox.type = "checkbox";
  checkbox.value = key;
  row.append(checkbox, label);
  moduleList.append(row);
}

function options(select, placeholder) {
  const previous = select.value;
  select.replaceChildren(new Option(placeholder, ""));
  for (const [id, pkg] of Object.entries(packages)) {
    select.add(new Option(pkg.nome, id));
  }
  if (Object.hasOwn(packages, previous)) select.value = previous;
}

function editSelected() {
  const current = packages[editorSelect.value];
  packageEditor.elements.nome.value = current?.nome || "";
  for (const input of moduleList.querySelectorAll("input")) input.checked = current?.modulos?.[input.value] === true;
}

async function loadAssignment() {
  const sequence = ++assignmentRead;
  const company = companyField.value.trim();
  currentPackageLine.textContent = "";
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(company)) return;
  try {
    const id = (await db.ref(`${assignmentsPath}/${company}`).get()).val();
    if (sequence !== assignmentRead) return;
    currentPackageLine.textContent = id ? `Pacote atual · ${packages[id]?.nome || id}` : "A empresa está sem pacote atribuído.";
    assignmentSelect.value = id || "";
  } catch {
    if (sequence === assignmentRead) currentPackageLine.textContent = "Não foi possível consultar o pacote da empresa.";
  }
}

const catalog = db.ref(catalogPath);
let listener;
firebase.auth().onAuthStateChanged(async user => {
  const attempt = ++generation;
  assignmentRead++;
  workspace.hidden = true;
  if (listener) catalog.off("value", listener);
  if (!user?.emailVerified) {
    statusLine.textContent = "Entre pelo painel com uma conta verificada da administração do MenuGestor.";
    return;
  }
  const token = await user.getIdTokenResult().catch(() => null);
  if (attempt !== generation) return;
  if (token?.claims?.platformAdmin !== true) {
    statusLine.textContent = "A configuração de pacotes é restrita à administração do MenuGestor.";
    return;
  }
  listener = snapshot => {
    if (attempt !== generation) return;
    packages = snapshot.val() || {};
    options(editorSelect, "Novo pacote");
    options(assignmentSelect, "Selecione um pacote");
    if (workspace.hidden) {
      workspace.hidden = false;
      statusLine.textContent = "";
      void loadAssignment();
    }
  };
  catalog.on("value", listener, () => {
    if (attempt !== generation) return;
    workspace.hidden = true;
    statusLine.textContent = "Não foi possível carregar os pacotes.";
  });
});

editorSelect.addEventListener("change", editSelected);
companyField.addEventListener("change", loadAssignment);

packageEditor.addEventListener("submit", async event => {
  event.preventDefault();
  const button = event.submitter;
  const nome = packageEditor.elements.nome.value.trim();
  if (!nome) { statusLine.textContent = "Informe o nome do pacote."; return; }
  const id = editorSelect.value || crypto.randomUUID();
  const modulos = Object.fromEntries(new FormData(packageEditor).getAll("modulo").map(key => [key, true]));
  button.disabled = true;
  try {
    await db.ref(`${catalogPath}/${id}`).set({ nome, modulos });
    editorSelect.value = id;
    statusLine.textContent = "Pacote salvo.";
    void loadAssignment();
  } catch {
    statusLine.textContent = "Não foi possível salvar o pacote.";
  } finally { button.disabled = false; }
});

assignment.addEventListener("submit", async event => {
  event.preventDefault();
  const button = event.submitter;
  const company = companyField.value.trim();
  const id = assignmentSelect.value;
  if (!/^[A-Za-z0-9_-]{1,128}$/.test(company) || !Object.hasOwn(packages, id)) {
    statusLine.textContent = "Informe um ID de empresa válido e selecione um pacote.";
    return;
  }
  button.disabled = true;
  try {
    await db.ref(`${assignmentsPath}/${company}`).set(id);
    statusLine.textContent = "Pacote aplicado à empresa.";
    void loadAssignment();
  } catch {
    statusLine.textContent = "Não foi possível aplicar o pacote. Confira se o ID da empresa existe.";
  } finally { button.disabled = false; }
});
