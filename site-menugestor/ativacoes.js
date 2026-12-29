const queue = document.getElementById("activationQueue");
const statusLine = document.getElementById("activationStatus");
const timestamp = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" });
let version = 0;

function requestCard(request) {
  const card = document.createElement("article");
  card.className = "cadastro-note";
  const title = document.createElement("h2");
  title.textContent = request.companyName;
  const details = document.createElement("dl");
  details.className = "cadastro-summary";
  for (const [label, value] of [
    ["Pacote", cadastroPlanos[request.plan]?.nome || request.plan], ["Situação", "Pendente"],
    ["CNPJ", request.companyDocument], ["Cidade", request.companyCity], ["Responsável", request.ownerName],
    ["Telefone", request.ownerPhone], ["E-mail", request.email], ["Solicitado em", timestamp.format(request.criadoEm)]
  ]) {
    const name = document.createElement("dt");
    const description = document.createElement("dd");
    name.textContent = label;
    description.textContent = value;
    details.append(name, description);
  }
  card.append(title, details);
  return card;
}

initFirebase().then(() => firebase.auth().onAuthStateChanged(async user => {
  const check = ++version;
  queue.replaceChildren();
  statusLine.textContent = "Verificando seu acesso…";
  try {
    const token = user?.emailVerified ? await user.getIdTokenResult() : null;
    if (check !== version) return;
    if (token?.claims.platformAdmin !== true) {
      statusLine.textContent = "Entre com uma conta verificada da administração do MenuGestor.";
      return;
    }
    const snapshot = await firebase.database().ref("solicitacoesAtivacaoMenuGestor").get();
    if (check !== version) return;
    const requests = Object.values(snapshot.val() || {}).sort((a, b) => b.criadoEm - a.criadoEm);
    statusLine.textContent = requests.length ? `${requests.length} — pendentes de análise` : "Nenhum pedido recebido.";
    queue.replaceChildren(...requests.map(requestCard));
  } catch {
    if (check === version) statusLine.textContent = "Não foi possível carregar os pedidos. Tente recarregar a página.";
  }
})).catch(() => { statusLine.textContent = "Não foi possível conectar ao Firebase."; });
