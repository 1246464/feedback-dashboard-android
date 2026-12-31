const portalLoginForm = document.querySelector("#portalLoginForm");
const portalEmail = document.querySelector("#portalEmail");
const portalPassword = document.querySelector("#portalPassword");
const portalMessage = document.querySelector("#portalMessage");
const portalDashboard = document.querySelector("#portalDashboard");
const portalStatus = document.querySelector("#portalStatus");
const portalCompanyName = document.querySelector("#portalCompanyName");
const portalPlan = document.querySelector("#portalPlan");
const portalActivationCode = document.querySelector("#portalActivationCode");
const portalUnitsCount = document.querySelector("#portalUnitsCount");
const portalActiveUsers = document.querySelector("#portalActiveUsers");
const portalCompanyStatus = document.querySelector("#portalCompanyStatus");
const portalUnitsList = document.querySelector("#portalUnitsList");
const portalUsersList = document.querySelector("#portalUsersList");
const portalSummaryList = document.querySelector("#portalSummaryList");
const portalQuickActions = document.querySelector("#portalQuickActions");
const portalCodeInput = document.querySelector("#portalCodeInput");
const downloadPortalData = document.querySelector("#downloadPortalData");
const portalLogout = document.querySelector("#portalLogout");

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
let portalSnapshot = {
  contratacao: null,
  empresa: null,
  unidades: [],
  usuarios: []
};

const demoPortalSnapshot = {
  contratacao: {
    codigo: "MG-SABO-482913",
    empresaNome: "Restaurante Sabor Central",
    plano: "Profissional",
    valorPlano: "297",
    statusEmpresa: "empresa_criada_no_app",
    empresaId: "demo_empresa",
    criadoEm: "2026-07-24T12:00:00.000Z"
  },
  empresa: {
    nome: "Restaurante Sabor Central",
    ativo: true
  },
  unidades: [
    {
      id: "matriz",
      nome: "Matriz",
      unidadeCodigo: "SABORMATRIZ482913",
      tipo: "principal",
      ativo: true
    },
    {
      id: "filial-centro",
      nome: "Filial Centro",
      unidadeCodigo: "SABORCENTRO741208",
      tipo: "filial",
      ativo: true
    },
    {
      id: "cozinha-eventos",
      nome: "Cozinha Eventos",
      unidadeCodigo: "SABOREVENTOS630455",
      tipo: "produção",
      ativo: true
    }
  ],
  usuarios: [
    {
      id: "u1",
      nome: "Mariana Lopes",
      email: "mariana@saborcentral.com",
      cargo: "GERENTE",
      unidadeNome: "Matriz",
      ativo: true
    },
    {
      id: "u2",
      nome: "Paulo Mendes",
      email: "paulo@saborcentral.com",
      cargo: "ESTOQUISTA",
      unidadeNome: "Matriz",
      ativo: true
    },
    {
      id: "u3",
      nome: "Renata Alves",
      email: "renata@saborcentral.com",
      cargo: "TECNICA",
      unidadeNome: "Filial Centro",
      ativo: true
    },
    {
      id: "u4",
      nome: "Carlos Silva",
      email: "carlos@saborcentral.com",
      cargo: "COZINHEIRO",
      unidadeNome: "Cozinha Eventos",
      ativo: false
    }
  ]
};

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

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#039;");
}

function normalizeItems(snapshot) {
  const items = [];
  snapshot.forEach((child) => {
    items.push({ id: child.key, ...child.val() });
  });
  return items;
}

async function carregarPortal(user) {
  if (!user) {
    portalDashboard.classList.add("hidden");
    return;
  }

  portalMessage.textContent = "Carregando seus dados...";
  const clienteSnap = await firebase.database().ref(`clientes/${user.uid}/contratacoes`).limitToLast(1).get();
  let contratacao = null;
  clienteSnap.forEach((child) => {
    contratacao = { codigo: child.key, ...child.val() };
  });

  if (!contratacao) {
    portalDashboard.classList.add("hidden");
    portalMessage.textContent = "Nenhuma contratação encontrada para este login.";
    return;
  }

  const codigoAtualizadoSnap = await firebase.database().ref(`codigosAtivacao/${contratacao.codigo}`).get();
  if (codigoAtualizadoSnap.exists()) {
    contratacao = { ...contratacao, ...codigoAtualizadoSnap.val(), codigo: contratacao.codigo };
  }

  let empresa = null;
  let unidades = [];
  let usuarios = [];

  if (contratacao.empresaId) {
    const empresaSnap = await firebase.database().ref(`empresas/${contratacao.empresaId}`).get();
    if (empresaSnap.exists()) {
      empresa = empresaSnap.val();
      const unidadesSnap = await firebase.database().ref(`empresas/${contratacao.empresaId}/unidades`).get();
      const usuariosSnap = await firebase.database().ref(`empresas/${contratacao.empresaId}/usuarios`).get();
      unidades = normalizeItems(unidadesSnap);
      usuarios = normalizeItems(usuariosSnap);
    }
  }

  portalSnapshot = { contratacao, empresa, unidades, usuarios };
  renderPortal();
}

async function carregarPortalPorCodigo(codigo) {
  const activationCode = String(codigo || "").trim();
  if (!activationCode) {
    portalMessage.textContent = "Informe o código de ativação da empresa.";
    return;
  }

  portalMessage.textContent = "Buscando a empresa pelo código...";
  const codeSnap = await firebase.database().ref(`codigosAtivacao/${activationCode}`).get();
  if (!codeSnap.exists()) {
    portalDashboard.classList.add("hidden");
    portalMessage.textContent = "Código não encontrado. Verifique o código da empresa.";
    return;
  }

  const contratacao = { codigo: activationCode, ...codeSnap.val() };
  let empresa = null;
  let unidades = [];
  let usuarios = [];

  if (contratacao.empresaId) {
    const empresaSnap = await firebase.database().ref(`empresas/${contratacao.empresaId}`).get();
    if (empresaSnap.exists()) {
      empresa = empresaSnap.val();
      const unidadesSnap = await firebase.database().ref(`empresas/${contratacao.empresaId}/unidades`).get();
      const usuariosSnap = await firebase.database().ref(`empresas/${contratacao.empresaId}/usuarios`).get();
      unidades = normalizeItems(unidadesSnap);
      usuarios = normalizeItems(usuariosSnap);
    }
  }

  portalSnapshot = { contratacao, empresa, unidades, usuarios };
  renderPortal();
}

function renderPortal() {
  const { contratacao, empresa, unidades, usuarios } = portalSnapshot;
  if (!contratacao) return;

  const empresaCriada = Boolean(contratacao.empresaId && empresa);
  const ativos = usuarios.filter((usuario) => usuario.ativo !== false).length;

  portalDashboard.classList.remove("hidden");
  portalStatus.textContent = empresaCriada ? "Empresa ativa" : "Aguardando criação";
  portalStatus.classList.toggle("active", empresaCriada);
  portalCompanyName.textContent = empresa?.nome || contratacao.empresaNome || "Empresa";
  portalPlan.textContent = `Plano ${contratacao.plano || "Profissional"} - R$ ${contratacao.valorPlano || "297"}/mês`;
  portalActivationCode.textContent = contratacao.codigo || contratacao.code;
  portalUnitsCount.textContent = String(unidades.length);
  portalActiveUsers.textContent = String(ativos);
  portalCompanyStatus.textContent = empresaCriada ? "Dados carregados pelo código de ativação" : "Aguardando criação da empresa";
  portalMessage.textContent = empresaCriada
    ? "Dashboard operacional carregado com sucesso. Use o código para abrir a visão rápida da empresa."
    : "O código foi reconhecido, mas a empresa ainda precisa ser criada no app para liberar todos os dados.";

  renderSummary(contratacao, empresa, unidades, usuarios);
  renderUnits(unidades);
  renderUsers(usuarios, contratacao.empresaId);
  renderQuickActions(contratacao, contratacao.empresaId);
}

function renderDemoPortal() {
  portalSnapshot = demoPortalSnapshot;
  renderPortal();
  if (portalMessage) {
    portalMessage.textContent = "Modo demonstração ativo. O acesso agora é feito pelo código de ativação da empresa.";
  }
}

function renderUnits(unidades) {
  if (!unidades.length) {
    portalUnitsList.className = "data-list empty-state";
    portalUnitsList.textContent = "Nenhuma unidade carregada ainda.";
    return;
  }

  portalUnitsList.className = "data-list";
  portalUnitsList.innerHTML = unidades.map((unidade) => `
    <div class="data-row">
      <div>
        <strong>${escapeHtml(unidade.nome || "Unidade")}</strong>
        <span>${escapeHtml(unidade.unidadeCodigo || "sem código")} · ${escapeHtml(unidade.tipo || "filial")}</span>
      </div>
      <span>${escapeHtml(unidade.ativo === false ? "Bloqueada" : "Ativa")}</span>
    </div>
  `).join("");
}

function renderUsers(usuarios, empresaId) {
  if (!usuarios.length) {
    portalUsersList.className = "data-list empty-state";
    portalUsersList.textContent = "Nenhum usuário carregado ainda.";
    return;
  }

  portalUsersList.className = "data-list";
  portalUsersList.innerHTML = usuarios.map((usuario) => {
    const ativo = usuario.ativo !== false;
    const label = ativo ? "Bloquear" : "Reativar";
    return `
      <div class="data-row">
        <div>
          <strong>${escapeHtml(usuario.nome || usuario.email || "Usuário")}</strong>
          <span>${escapeHtml(usuario.cargo || usuario.tipo || "Equipe")} · ${escapeHtml(usuario.unidadeNome || "sem unidade")}</span>
        </div>
        <button class="button secondary user-status-button" type="button" data-empresa-id="${escapeHtml(empresaId || "")}" data-uid="${escapeHtml(usuario.id)}" data-active="${ativo}">
          ${label}
        </button>
      </div>
    `;
  }).join("");
}

function renderQuickActions(contratacao, empresaId) {
  const actions = [
    { label: "Copiar código", action: "copy-code" },
    { label: "Abrir painel completo", action: "open-dashboard" },
    { label: "Recarregar dados", action: "reload" }
  ];

  if (portalQuickActions) {
    portalQuickActions.className = "data-list";
    portalQuickActions.innerHTML = actions.map((item) => `
      <div class="data-row">
        <div>
          <strong>${escapeHtml(item.label)}</strong>
          <span>${escapeHtml(item.action === "copy-code" ? "Copia o código de ativação" : item.action === "open-dashboard" ? "Vai para o painel completo" : "Atualiza o dashboard atual")}</span>
        </div>
        <button class="button secondary" type="button" data-portal-action="${escapeHtml(item.action)}">${escapeHtml(item.label)}</button>
      </div>
    `).join("");
  }
}

function renderSummary(contratacao, empresa, unidades, usuarios) {
  const empresaCriada = Boolean(contratacao?.empresaId && empresa);
  const ativos = usuarios.filter((usuario) => usuario.ativo !== false).length;
  const itens = [
    ["Status da empresa", empresaCriada ? "Empresa ativa" : "Aguardando criação"],
    ["Plano", `${contratacao?.plano || "Profissional"} · R$ ${contratacao?.valorPlano || "297"}`],
    ["Unidades", `${unidades.length} cadastradas`],
    ["Equipe", `${ativos} usuários ativos`]
  ];

  if (portalSummaryList) {
    portalSummaryList.className = "data-list";
    portalSummaryList.innerHTML = itens.map(([label, value]) => `
      <div class="data-row">
        <div>
          <strong>${escapeHtml(label)}</strong>
          <span>${escapeHtml(value)}</span>
        </div>
      </div>
    `).join("");
  }
}

async function atualizarStatusUsuario(empresaId, uid, ativoAtual) {
  if (!empresaId || !uid) return;
  const novoStatus = !ativoAtual;
  const usuarioAtual = (portalSnapshot?.usuarios || []).find((item) => item.id === uid || item.uid === uid) || {};
  const cargo = usuarioAtual.cargo || usuarioAtual.tipo || usuarioAtual.role || "Usuário comum";
  const payload = {
    id: uid,
    nome: usuarioAtual.nome || usuarioAtual.email || "Usuário",
    email: usuarioAtual.email || "",
    cargo,
    unidadeNome: usuarioAtual.unidadeNome || usuarioAtual.unidade || "sem unidade",
    unidadeId: usuarioAtual.unidadeId || "",
    ativo: novoStatus,
    funcionario: String(cargo).trim().toLowerCase() !== "usuário comum" && String(cargo).trim().toLowerCase() !== "usuario comum",
    ultimaAtualizacao: Date.now()
  };

  const updates = {};
  updates[`usuarios/${uid}`] = payload;
  updates[`funcionarios/${uid}`] = payload;
  updates[`empresas/${empresaId}/usuarios/${uid}`] = payload;
  updates[`empresas/${empresaId}/funcionarios/${uid}`] = payload;

  portalMessage.textContent = "Atualizando acesso do usuário...";
  await firebase.database().ref().update(updates);
  await carregarPortal(firebase.auth().currentUser);
}

function baixarDadosPortal() {
  const data = JSON.stringify(portalSnapshot, null, 2);
  const blob = new Blob([data], { type: "application/json" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = `menugestor-${portalSnapshot.contratacao?.codigo || "dados"}.json`;
  link.click();
  URL.revokeObjectURL(url);
}

portalLoginForm?.addEventListener("submit", async (event) => {
  event.preventDefault();
  try {
    await initFirebase();
    const code = String(portalCodeInput?.value || "").trim();
    await carregarPortalPorCodigo(code);
  } catch (error) {
    portalMessage.textContent = "Não foi possível abrir o dashboard. Confira o código de ativação.";
  }
});

portalUsersList?.addEventListener("click", async (event) => {
  const button = event.target.closest(".user-status-button");
  if (!button) return;
  if (button.dataset.empresaId === "demo_empresa") {
    const user = portalSnapshot.usuarios.find((item) => item.id === button.dataset.uid);
    if (user) {
      user.ativo = !(button.dataset.active === "true");
      renderPortal();
    }
    return;
  }
  try {
    const ativoAtual = button.dataset.active === "true";
    await atualizarStatusUsuario(button.dataset.empresaId, button.dataset.uid, ativoAtual);
  } catch (error) {
    portalMessage.textContent = "Não foi possível alterar esse usuário. Verifique se a empresa já foi criada no app.";
  }
});

downloadPortalData?.addEventListener("click", baixarDadosPortal);

portalLogout?.addEventListener("click", async () => {
  try {
    await firebase.auth().signOut();
  } catch (error) {
    // Falha de logout não interrompe o fluxo local.
  }
  portalDashboard.classList.add("hidden");
  portalMessage.textContent = "Você saiu do dashboard.";
});

portalDashboard?.addEventListener("click", async (event) => {
  const actionButton = event.target.closest("[data-portal-action]");
  if (!actionButton) return;

  const action = actionButton.dataset.portalAction;
  if (action === "copy-code") {
    const code = portalSnapshot?.contratacao?.codigo || portalActivationCode?.textContent || "";
    try {
      await navigator.clipboard.writeText(code);
      portalMessage.textContent = "Código copiado para a área de transferência.";
    } catch (error) {
      portalMessage.textContent = "Não foi possível copiar o código.";
    }
    return;
  }

  if (action === "open-dashboard") {
    window.location.href = "./dashboard.html";
    return;
  }

  if (action === "reload") {
    const code = portalSnapshot?.contratacao?.codigo || portalCodeInput?.value || "";
    await carregarPortalPorCodigo(code);
  }
});

if (portalDashboard) {
  renderDemoPortal();
}
