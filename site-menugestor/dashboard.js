const firebaseConfig = window.MENUGESTOR_CONFIG?.firebase || {
  apiKey: "AIzaSyDXZImk3GSK6nFfrxddpTbdacdjITrKFj0",
  authDomain: "insights-cardapio.firebaseapp.com",
  databaseURL: "https://insights-cardapio-default-rtdb.firebaseio.com",
  projectId: "insights-cardapio",
  storageBucket: "insights-cardapio.firebasestorage.app",
  messagingSenderId: "978548207212",
  appId: "1:978548207212:web:4f0d4c6278b9143714c237"
};

const root = document.querySelector("#dashboardRoot");
const sideNav = document.querySelector("#sideNav");
const loginForm = document.querySelector("#dashboardLogin");
const logoutButton = document.querySelector("#dashboardLogout");
const headerCompany = document.querySelector("#headerCompany");
const headerSource = document.querySelector("#headerSource");
const adminName = document.querySelector("#adminName");
const adminAvatar = document.querySelector("#adminAvatar");

let firebaseReady = null;
let realtimeGeneration = 0;
let stopRealtimeSubscription = null;
let watchedMenuDemandDate = "";
let settleRealtimeLoad = null;
let pendingRealtimeUpdate = null;
let realtimeEditorDirty = false;
let realtimeConnected = null;
let currentAccessProfile = null;
const backendBaseUrl = String(window.MENUGESTOR_CONFIG?.backendUrl || "").replace(/\/$/, "");
let currentPage = "dashboard";
let currentEmpresaId = "demo_empresa";
let currentData = null;
let settingsTab = "empresa";
let sessionTimeoutHandle = null;
let userDetailsOpen = false;
let userDetailsClosed = false;
let selectedRows = {
  cardapios: "menu_0",
  cardapioRotativo: "rotativo_0",
  produtos: "produto_0",
  pedidos: "PED-2026-0185",
  producao: "producao_0",
  entregas: "entrega_0",
  notas: "nota_0",
  percapita: "percapita_0",
  destinos: "central",
  solicitacoes: "solicitacao_1",
  censo: "censo_demo_3",
  fichasTecnicas: "ficha_frango_mostarda",
  desperdicios: "desperdicio_0",
  apuracoesCusto: "custo_0",
  auditoriasQualidade: "auditoria_0",
  clientes: "cliente_0",
  usuarios: "amanda_dias_menugestor_com_br",
  unidades: "matriz",
  integracoes: "Stripe"
};
let dashboardFilters = {
  dashboard: {
    unidade: "todas"
  },
  analises: {
    periodo: "30",
    unidade: "todas"
  },
  cardapios: {
    unidade: "todas",
    cargo: "todos",
    turno: "todos",
    status: "todos",
    busca: ""
  },
  produtos: {
    unidade: "todas",
    categoria: "todas",
    status: "todos",
    busca: ""
  },
  pedidos: {
    status: "todos",
    categoria: "todas",
    busca: ""
  },
  entregas: {
    categoria: "todas",
    status: "todos",
    busca: ""
  },
  notas: {
    mes: "todos",
    categoria: "todas",
    status: "todos",
    busca: ""
  },
  clientes: {
    unidade: "todas",
    status: "todos"
  },
  relatorios: {
    periodo: "30",
    unidade: "todas",
    tipo: "estoque",
    status: "todos",
    busca: "",
    campos: {}
  },
  usuarios: {
    unidade: "todas",
    cargo: "todos",
    status: "todos",
    aba: "equipe",
    busca: "",
    pagina: 1,
    porPagina: 10
  },
  destinos: {
    data: dateIsoFromToday(0),
    refeicao: "Almoço"
  },
  solicitacoes: {
    unidade: "todas",
    status: "todos",
    refeicao: "todas",
    busca: ""
  },
  censo: {
    data: dateIsoFromToday(0),
    unidade: "todas",
    setor: "todos",
    refeicao: "todas",
    status: "todos"
  },
  qualidade: {
    aba: "visao-geral",
    unidade: "todas",
    periodo: "30"
  }
};

const employeeRoles = [
  "Gerente",
  "Técnica em Nutrição",
  "Médico",
  "Doutor",
  "Líder de Cozinha",
  "Estoquista",
  "Cozinheiro",
  "Auxiliar de Cozinha",
  "Meio Oficial (Plantão)",
  "Meio Oficial (5x2)",
  "Copeira",
  "Copeira (5x2)",
  "Copeiro Noturno",
  "Usuário"
];

const userPermissionCatalog = [
  ["cardapios", "Cardápios", "Consultar o cardápio diário e suas alterações."],
  ["planejamentoSemanal", "Planejamento semanal", "Consultar a programação futura da unidade."],
  ["producao", "Produção e pré-preparo", "Acompanhar tarefas, mapas e andamento da produção."],
  ["passagemTurno", "Passagem de turno", "Registrar e consultar pendências entre equipes."],
  ["estoque", "Estoque", "Consultar e movimentar ingredientes da unidade."],
  ["compras", "Compras e pedidos", "Consultar listas de compras e solicitações."],
  ["entregas", "Entregas", "Acompanhar conferências, faltas e atrasos."],
  ["reservas", "Reservas e demanda", "Consultar reservas e quantidades previstas."],
  ["solicitacoesRefeicaoCriar", "Criar refeição extra", "Abrir solicitações para o setor autorizado."],
  ["solicitacoesRefeicaoAprovar", "Aprovar dieta clínica", "Validar ou recusar solicitações que exigem autorização."],
  ["solicitacoesRefeicaoAtender", "Atender refeição extra", "Receber a fila do plantão e registrar preparo, serviço ou cancelamento."],
  ["solicitacoesRefeicaoGerenciar", "Gerenciar refeições extras", "Configurar setores e acompanhar toda a operação."],
  ["censoAlimentarAtender", "Atender censo alimentar", "Consultar e registrar as refeições do próprio plantão e unidade."],
  ["censoAlimentarGerenciar", "Gerenciar censo alimentar", "Consultar todas as unidades e acompanhar a sincronização das planilhas."],
  ["qualidade", "Qualidade", "Acessar fichas, desperdício e aferições."],
  ["relatorios", "Relatórios", "Consultar indicadores e relatórios permitidos."],
  ["notificacoes", "Notificações", "Receber avisos operacionais e comunicados."]
];

function defaultUnitOperationalRules() {
  return {
    refeicoes: {
      almoco: {
        servicoInicio: "11:00",
        servicoFim: "14:00",
        reservaInicio: "06:00",
        reservaFim: "14:00",
        avaliacaoInicio: "11:30",
        avaliacaoFim: "15:00",
        retiradaLimite: "18:00"
      },
      jantar: {
        servicoInicio: "18:00",
        servicoFim: "22:00",
        reservaInicio: "19:00",
        reservaFim: "22:00",
        avaliacaoInicio: "18:30",
        avaliacaoFim: "23:00",
        retiradaLimite: "00:00"
      }
    }
  };
}

function normalizeUnitOperationalRules(source = {}) {
  const defaults = defaultUnitOperationalRules();
  const meals = source.refeicoes || source.horariosRefeicao || source;
  return {
    ...defaults,
    ...source,
    refeicoes: {
      almoco: { ...defaults.refeicoes.almoco, ...(meals.almoco || {}) },
      jantar: { ...defaults.refeicoes.jantar, ...(meals.jantar || meals.janta || {}) }
    }
  };
}

function defaultMealRequestConfig(source = {}) {
  const defaultSectors = {
    maternidade: { nome: "Maternidade", criar: true, ativo: true },
    recepcao: { nome: "Recepção", criar: false, ativo: true },
    pronto_atendimento: { nome: "Pronto atendimento", criar: false, ativo: true }
  };
  const sourceSectors = source.setores || source.setoresHabilitados || {};
  return {
    ativo: source.ativo !== false,
    exigirAprovacaoClinica: source.exigirAprovacaoClinica !== false,
    dietas: Array.isArray(source.dietas) ? source.dietas : Object.values(source.dietas || {}).filter(Boolean).length
      ? Object.values(source.dietas).filter(Boolean)
      : ["Geral", "HAS", "DM", "HAS/DM", "Branda", "Pastosa", "Líquida"],
    setores: Object.fromEntries(Object.entries({ ...defaultSectors, ...sourceSectors }).map(([id, value]) => [id, {
      nome: value?.nome || value?.setorNome || id.replaceAll("_", " "),
      criar: value === true || value?.criar === true || value?.habilitado === true,
      ativo: value?.ativo !== false
    }]))
  };
}

const purchaseCategories = [
  "Estocáveis",
  "Descartáveis e Limpeza",
  "Hortifruti",
  "Arroz, Feijão e Alho",
  "Perecíveis"
];

const pageTitles = {
  dashboard: ["Dashboard", "Visão geral da operação, pendências, reservas e desempenho das unidades."],
  analises: ["Análises", "Indicadores estratégicos da empresa, comparativos entre unidades e prioridades da operação."],
  cardapios: ["Cardápios", "Planeje cardápios por dia, turno e unidade, com aprovação e publicação."],
  producao: ["Produção", "Mapa diário por refeição, destino, dieta, marmitas, granel e previsão de insumos."],
  produtos: ["Estoque", ""],
  pedidos: ["Pedidos", "Acompanhe compras, solicitações, aprovações e entregas por unidade."],
  entregas: ["Entregas", "Confira pedidos item a item, atrasos, entregas parciais e divergências."],
  notas: ["Notas fiscais", "Controle recebimento, vencimento, OC, categorias, chaves de acesso e lançamento."],
  percapita: ["Per capita", "Configure rendimentos, cardápio rotativo e cálculos automáticos de produção."],
  destinos: ["Destinos", "Planeje públicos, dietas, distribuição e insumos por destino e refeição."],
  solicitacoes: ["Solicitações de refeições", "Controle refeições extras por setor, aprovação clínica, plantão e atendimento."],
  censo: ["Censo alimentar", "Pacientes e acompanhantes previstos por unidade, setor, refeição e plantão."],
  qualidade: ["Qualidade e custos", "Controle fichas técnicas, alergênicos, desperdício, custos e auditorias sanitárias."],
  financeiro: ["Financeiro", "Gerencie plano, faturas, gastos de compras e pagamentos."],
  clientes: ["Clientes", "Acompanhe reservas, preferências, avaliações e restrições alimentares."],
  relatorios: ["Relatórios", "Monte relatórios específicos por unidade, período, informação e campos."],
  usuarios: ["Usuários", "Controle acessos, cargos, permissões e status dos usuários."],
  unidades: ["Unidades", "Gerencie unidades, códigos de acesso, responsáveis e sincronização."],
  configuracoes: ["Configurações", "Ajuste dados da empresa, segurança, notificações e plano."],
  integracoes: ["Integrações", "Configure Firebase, Stripe, WhatsApp, e-mail e distribuição do app."]
};

currentData = buildDemoData();

function defaultCompanySettings() {
  return {
    operacao: {
      fusoHorario: "America/Sao_Paulo",
      inicioSemana: "segunda",
      refeicaoPadrao: "Almoço",
      percentualEstoqueCritico: 20,
      percentualAlertaDesperdicio: 10,
      exigirUnidadeNosRegistros: true
    },
    seguranca: {
      tempoSessaoMinutos: 60,
      confirmarAcoesCriticas: true,
      registrarAtividades: true
    },
    notificacoes: {
      cardapioPublicado: true,
      estoqueCritico: true,
      entregaAtrasada: true,
      avaliacaoRecebida: true,
      auditoriaPendente: true,
      faturaVencendo: true,
      resumoDiarioEmail: false
    },
    backup: {
      ultimoBackupEm: 0,
      ultimoBackupPor: ""
    }
  };
}

function mergeCompanySettings(source = {}) {
  const defaults = defaultCompanySettings();
  return {
    ...defaults,
    ...source,
    operacao: { ...defaults.operacao, ...(source.operacao || {}) },
    seguranca: { ...defaults.seguranca, ...(source.seguranca || {}) },
    notificacoes: { ...defaults.notificacoes, ...(source.notificacoes || {}) },
    backup: { ...defaults.backup, ...(source.backup || {}) }
  };
}

function defaultCompanyProfile(overrides = {}) {
  return {
    nome: "Empresa Principal",
    razaoSocial: "",
    documento: "",
    inscricaoEstadual: "",
    responsavel: "",
    email: "",
    telefone: "",
    cidade: "",
    estado: "SP",
    ...overrides
  };
}

function dateIsoFromToday(days) {
  const date = new Date();
  date.setHours(0, 0, 0, 0);
  date.setDate(date.getDate() + days);
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function buildDemoData() {
  const d0 = dateIsoFromToday(0);
  const d1 = dateIsoFromToday(1);
  const d2 = dateIsoFromToday(2);
  const users = [
    user("Amanda Dias", "amanda.dias@menugestor.com.br", "Administrador", "Matriz", true, "Hoje, 08:45"),
    user("Rafael Costa", "rafael.costa@menugestor.com.br", "Estoquista", "Matriz", true, "Ontem, 16:30"),
    user("Fernanda Lima", "fernanda.lima@menugestor.com.br", "Técnica", "Unidade Sul", true, "Hoje, 07:50"),
    user("João Pereira", "joao.pereira@menugestor.com.br", "Cozinheiro", "Unidade Norte", true, "Ontem, 14:10"),
    user("Larissa Santos", "larissa.santos@menugestor.com.br", "Usuário comum", "Unidade Sul", true, "24/05/2026"),
    user("Marco Mendes", "marco.mendes@menugestor.com.br", "Cozinheiro", "Unidade Norte", false, "15/05/2026"),
    user("Tatiane Barbosa", "tatiane.barbosa@menugestor.com.br", "Auxiliar de Cozinha", "Matriz", false, "10/05/2026")
  ];

  const units = [
    { id: "matriz", nome: "Matriz", codigo: "EMPRESAPRINCIPALMATRIZ", responsavel: "Amanda Dias", usuarios: 12, status: "Ativa", cidade: "São Paulo - SP", tipo: "Principal", atualizado: "Hoje, 10:32", operationalRules: normalizeUnitOperationalRules() },
    { id: "centro", nome: "Filial Centro", codigo: "FILIALCENTRO", responsavel: "Carlos Mendes", usuarios: 8, status: "Ativa", cidade: "São Paulo - SP", tipo: "Filial", atualizado: "Ontem, 18:20", operationalRules: normalizeUnitOperationalRules({ refeicoes: { almoco: { servicoInicio: "13:00", servicoFim: "15:30", reservaFim: "15:30", avaliacaoInicio: "13:30", avaliacaoFim: "16:30" } } }) },
    { id: "eventos", nome: "Cozinha Eventos", codigo: "COZINHAEVENTOS", responsavel: "Mariana Oliveira", usuarios: 4, status: "Bloqueada", cidade: "Guarulhos - SP", tipo: "Produção", atualizado: "23/05/2026", operationalRules: normalizeUnitOperationalRules() }
  ];

  users.forEach((item) => {
    const unit = units.find((candidate) => candidate.nome === item.unit);
    if (unit) {
      item.unitId = unit.id;
      item.unitAccess = { [unit.id]: true };
    }
  });
  const demoSectors = ["Administração", "Almoxarifado", "Nutrição", "Cozinha", "Maternidade", "Cozinha", "Cozinha"];
  users.forEach((item, index) => {
    item.sector = demoSectors[index];
    item.sectorId = slugify(demoSectors[index]);
  });

  return {
    company: "Empresa Principal",
    sourceLabel: "Modo demonstração",
    activationCode: "EMPPRINCIPAL",
    plan: "Profissional",
    planValue: "297",
    companyProfile: defaultCompanyProfile({
      nome: "Empresa Principal",
      razaoSocial: "Empresa Principal Alimentação Ltda.",
      documento: "12.345.678/0001-90",
      responsavel: "Amanda Dias",
      email: "contato@empresa.com.br",
      telefone: "(11) 99876-5432",
      cidade: "São Paulo",
      estado: "SP"
    }),
    settings: defaultCompanySettings(),
    mealRequestConfig: defaultMealRequestConfig(),
    users,
    units,
    mealRequests: [
      { id: "solicitacao_1", protocolo: "SR-2608-001", empresaId: "demo_empresa", unidadeId: "matriz", unidadeNome: "Matriz", setorId: "maternidade", setorNome: "Maternidade", plantao: "Plantão B", refeicao: "Almoço", dataServico: d0, beneficiarioNome: "Paciente demonstração", beneficiarioIdade: 32, localTipo: "Leito", local: "Maternidade 12", dieta: "HAS/DM", acompanhante: true, acompanhanteNome: "Acompanhante demonstração", acompanhanteIdade: 35, quantidadeRefeicoes: 2, status: "PENDENTE_APROVACAO", criadoPor: users[4].id, criadoPorNome: users[4].name, criadoEm: Date.now() - 22 * 60000, observacao: "Sem açúcar na sobremesa", aprovacaoObrigatoria: true },
      { id: "solicitacao_2", protocolo: "SR-2608-002", empresaId: "demo_empresa", unidadeId: "matriz", unidadeNome: "Matriz", setorId: "maternidade", setorNome: "Maternidade", plantao: "Plantão B", refeicao: "Almoço", dataServico: d0, beneficiarioNome: "Atendimento recepção", beneficiarioIdade: 58, localTipo: "Sala", local: "Recepção 2", dieta: "Pastosa", acompanhante: false, quantidadeRefeicoes: 1, status: "APROVADA", criadoPor: users[4].id, criadoPorNome: users[4].name, criadoEm: Date.now() - 55 * 60000, aprovadoPorNome: "Dra. Helena Prado", aprovadoEm: Date.now() - 38 * 60000, aprovacaoObrigatoria: true },
      { id: "solicitacao_3", protocolo: "SR-2608-003", empresaId: "demo_empresa", unidadeId: "centro", unidadeNome: "Filial Centro", setorId: "pronto_atendimento", setorNome: "Pronto atendimento", plantao: "Plantão A", refeicao: "Jantar", dataServico: d0, beneficiarioNome: "Paciente observação", beneficiarioIdade: 71, localTipo: "Leito", local: "Observação 4", dieta: "Geral", acompanhante: true, acompanhanteNome: "Acompanhante", acompanhanteIdade: 44, quantidadeRefeicoes: 2, status: "EM_PREPARO", criadoPorNome: "Recepção Centro", criadoEm: Date.now() - 95 * 60000, aprovadoPorNome: "Dr. Paulo Reis", aprovadoEm: Date.now() - 80 * 60000, atendidoPorNome: "Copeiragem Centro", atendimentoEm: Date.now() - 12 * 60000, aprovacaoObrigatoria: true },
      { id: "solicitacao_4", protocolo: "SR-2608-004", empresaId: "demo_empresa", unidadeId: "matriz", unidadeNome: "Matriz", setorId: "maternidade", setorNome: "Maternidade", plantao: "Plantão A", refeicao: "Almoço", dataServico: d0, beneficiarioNome: "Alta programada", beneficiarioIdade: 27, localTipo: "Leito", local: "Maternidade 8", dieta: "Geral", acompanhante: false, quantidadeRefeicoes: 1, status: "SERVIDA", criadoPorNome: "Maternidade", criadoEm: Date.now() - 180 * 60000, aprovadoPorNome: "Dra. Helena Prado", aprovadoEm: Date.now() - 165 * 60000, servidoPorNome: "Copeira Plantão A", servidoEm: Date.now() - 45 * 60000, aprovacaoObrigatoria: true }
    ],
    censusRecords: [
      { id: "censo_demo_1", empresaId: "demo_empresa", unidadeId: "matriz", unidadeNome: "Matriz", data: d0, setorId: "ps_central", setorNome: "PS Central", leito: "102-1", pessoaTipo: "PACIENTE", nomeExibicao: "Paciente 102-1", refeicao: "Almoço", horarioPrevisto: "11:30", plantao: "07:00-19:00", dieta: "Geral", status: "PENDENTE", origem: "GOOGLE_SHEETS", fonteId: "ps_central", sincronizadoEm: Date.now() - 4 * 60000 },
      { id: "censo_demo_2", empresaId: "demo_empresa", unidadeId: "matriz", unidadeNome: "Matriz", data: d0, setorId: "ps_central", setorNome: "PS Central", leito: "103-2", pessoaTipo: "PACIENTE", nomeExibicao: "Paciente 103-2", refeicao: "Almoço", horarioPrevisto: "11:30", plantao: "07:00-19:00", dieta: "HAS/DM", status: "SERVIDO", origem: "GOOGLE_SHEETS", fonteId: "ps_central", sincronizadoEm: Date.now() - 4 * 60000, servidoPorNome: "Copeira Plantão A", servidoEm: Date.now() - 18 * 60000 },
      { id: "censo_demo_3", empresaId: "demo_empresa", unidadeId: "matriz", unidadeNome: "Matriz", data: d0, setorId: "maternidade", setorNome: "Maternidade", leito: "201-1", pessoaTipo: "PACIENTE", nomeExibicao: "Paciente fictício", pilotoEntregas: true, refeicao: "Almoço", horarioPrevisto: "11:30", plantao: "07:00-19:00", dieta: "Geral", status: "PENDENTE", origem: "GOOGLE_SHEETS", fonteId: "maternidade", sincronizadoEm: Date.now() - 6 * 60000 },
      { id: "censo_demo_4", empresaId: "demo_empresa", unidadeId: "matriz", unidadeNome: "Matriz", data: d0, setorId: "maternidade", setorNome: "Maternidade", leito: "201-1", pessoaTipo: "ACOMPANHANTE", nomeExibicao: "Acompanhante fictício", pilotoEntregas: true, refeicao: "Almoço", horarioPrevisto: "11:30", plantao: "07:00-19:00", dieta: "Geral", status: "PENDENTE", origem: "GOOGLE_SHEETS", fonteId: "maternidade_acompanhantes", sincronizadoEm: Date.now() - 6 * 60000 },
      { id: "censo_demo_5", empresaId: "demo_empresa", unidadeId: "centro", unidadeNome: "Filial Centro", data: d0, setorId: "internacao", setorNome: "Internação", leito: "206-2", pessoaTipo: "PACIENTE", nomeExibicao: "Paciente 206-2", refeicao: "Jantar", horarioPrevisto: "18:00", plantao: "13:00-22:00", dieta: "Pastosa", status: "SUSPENSO", origem: "GOOGLE_SHEETS", fonteId: "internacao", sincronizadoEm: Date.now() - 8 * 60000 }
    ],
    menus: [
      { id: "demo_almoco_hoje", data: formatDatePt(d0), dataIso: d0, turno: "Almoço", unidadeId: "matriz", unidadeNome: "Matriz", prato: "Frango grelhado ao molho mostarda", proteinaPaciente: "Frango desfiado", guarnicao: "Arroz branco", guarnicaoPaciente: "Abóbora sauté", salada: "Salada verde", sobremesaLocal: "Gelatina", sobremesaJacira: "Laranja", status: "Aprovado" },
      { id: "demo_jantar_hoje", data: formatDatePt(d0), dataIso: d0, turno: "Jantar", unidadeId: "centro", unidadeNome: "Filial Centro", prato: "Carne moída refogada", proteinaPaciente: "Carne moída à primavera", guarnicao: "Purê de batata", guarnicaoPaciente: "Cenoura sauté", salada: "Beterraba ralada", sobremesaLocal: "Doce de bar", sobremesaJacira: "Doce de bar", status: "A vencer" },
      { id: "demo_almoco_amanha", data: formatDatePt(d1), dataIso: d1, turno: "Almoço", unidadeId: "eventos", unidadeNome: "Cozinha Eventos", prato: "Peixe assado com ervas", proteinaPaciente: "Cação cozido", guarnicao: "Arroz integral", guarnicaoPaciente: "Cenoura sauté", salada: "Repolho com cenoura", sobremesaLocal: "Melancia", sobremesaJacira: "Melancia", status: "Aprovado" },
      { id: "demo_jantar_amanha", data: formatDatePt(d1), dataIso: d1, turno: "Jantar", unidadeId: "matriz", unidadeNome: "Matriz", prato: "Lasanha à bolonhesa", proteinaPaciente: "Carne moída com cenoura", guarnicao: "Virado de couve", guarnicaoPaciente: "Abobrinha sauté", salada: "Salada verde", sobremesaLocal: "Pudim sabores", sobremesaJacira: "Pudim sabores", status: "Alteração" },
      { id: "demo_almoco_semana", data: formatDatePt(d2), dataIso: d2, turno: "Almoço", unidadeId: "matriz", unidadeNome: "Matriz", prato: "Iscas de frango empanadas", proteinaPaciente: "Frango desfiado", guarnicao: "Farofa de cenoura", guarnicaoPaciente: "Chuchu sauté", salada: "Alface e rúcula", sobremesaLocal: "Banana", sobremesaJacira: "Banana", status: "Rascunho" }
    ],
    products: [
      { id: "arroz_matriz", nome: "Arroz branco", categoria: "Secos", unidade: "kg", unidadeId: "matriz", unidadeNome: "Matriz", estoque: "25,0", estoqueNumero: 25, minimo: "10,0", minimoNumero: 10, custo: "R$ 5,20", validade: dateIsoFromToday(40), fornecedor: "Secos & Cia", responsavel: "Rafael Costa", atualizado: "Hoje, 09:20", status: "DISPONIVEL" },
      { id: "frango_matriz", nome: "Frango", categoria: "Carnes", unidade: "kg", unidadeId: "matriz", unidadeNome: "Matriz", estoque: "8,5", estoqueNumero: 8.5, minimo: "15,0", minimoNumero: 15, custo: "R$ 13,80", validade: dateIsoFromToday(5), fornecedor: "Frigosul Carnes", responsavel: "Rafael Costa", atualizado: "Ontem, 16:30", status: "DISPONIVEL" },
      { id: "tomate_sul", nome: "Tomate", categoria: "Hortifruti", unidade: "kg", unidadeId: "centro", unidadeNome: "Filial Centro", estoque: "0", estoqueNumero: 0, minimo: "10,0", minimoNumero: 10, custo: "R$ 4,50", validade: dateIsoFromToday(3), fornecedor: "Hortifruti São José", responsavel: "Fernanda Lima", atualizado: "Hoje, 07:45", status: "FALTANDO" },
      { id: "leite_sul", nome: "Leite", categoria: "Laticínios", unidade: "L", unidadeId: "centro", unidadeNome: "Filial Centro", estoque: "24,0", estoqueNumero: 24, minimo: "20,0", minimoNumero: 20, custo: "R$ 3,60", validade: dateIsoFromToday(1), fornecedor: "Laticínios Vale", responsavel: "Fernanda Lima", atualizado: "Hoje, 08:15", status: "DISPONIVEL" },
      { id: "marmita_eventos", nome: "Embalagem marmita", categoria: "Descartáveis", unidade: "un", unidadeId: "eventos", unidadeNome: "Cozinha Eventos", estoque: "120", estoqueNumero: 120, minimo: "50", minimoNumero: 50, custo: "R$ 0,65", validade: "", fornecedor: "Embalagens BH", responsavel: "Mariana Oliveira", atualizado: "23/07/2026", status: "DISPONIVEL" }
    ],
    orders: [
      { id: "pedido_0185", pedido: "PED-2026-0185", categoria: "Hortifruti", fornecedor: "Hortifruti São José", unidade: "Matriz", itens: 24, valor: "R$ 2.560,00", entrega: "15/07/2026", status: "Pendente" },
      { id: "pedido_0184", pedido: "PED-2026-0184", categoria: "Perecíveis", fornecedor: "Frigosul Carnes", unidade: "Matriz", itens: 18, valor: "R$ 5.870,00", entrega: "15/07/2026", status: "Pendente" },
      { id: "pedido_0183", pedido: "PED-2026-0183", categoria: "Arroz, Feijão e Alho", fornecedor: "Secos & Cia", unidade: "Matriz", itens: 35, valor: "R$ 2.340,00", entrega: "16/07/2026", status: "Pendente" },
      { id: "pedido_0182", pedido: "PED-2026-0182", categoria: "Descartáveis e Limpeza", fornecedor: "Embalagens BH", unidade: "Matriz", itens: 22, valor: "R$ 1.250,00", entrega: "14/07/2026", status: "Atrasado" },
      { id: "pedido_0181", pedido: "PED-2026-0181", categoria: "Hortifruti", fornecedor: "Hortifruti São José", unidade: "Filial Centro", itens: 16, valor: "R$ 1.980,00", entrega: "14/07/2026", status: "Entregue" }
    ],
    productionPlans: [
      { id: "producao_0", data: formatDatePt(d0), tipoDia: "Dia útil", refeicao: "Almoço", destino: "Central", publico: "Colaborador local", modalidade: "Local", dieta: "Geral", quantidade: 110, marmitas: 0, granel: 110, responsavel: "Cozinha central", status: "Planejado" },
      { id: "producao_1", data: formatDatePt(d0), tipoDia: "Dia útil", refeicao: "Almoço", destino: "Jacira", publico: "Colaborador externo", modalidade: "Transporte", dieta: "Geral", quantidade: 55, marmitas: 17, granel: 55, responsavel: "Jacira Cubas", status: "Separação" },
      { id: "producao_2", data: formatDatePt(d0), tipoDia: "Dia útil", refeicao: "Jantar", destino: "Central", publico: "Colaborador local", modalidade: "Local", dieta: "Geral", quantidade: 55, marmitas: 0, granel: 55, responsavel: "Cozinha central", status: "Planejado" },
      { id: "producao_3", data: formatDatePt(d1), tipoDia: "Sábado/feriado", refeicao: "Almoço", destino: "Jacira", publico: "Paciente externo", modalidade: "Transporte", dieta: "Geral", quantidade: 16, marmitas: 32, granel: 40, responsavel: "Jacira Cubas", status: "Separação" },
      { id: "producao_4", data: formatDatePt(d2), tipoDia: "Domingo", refeicao: "Jantar", destino: "Jacira", publico: "Paciente externo", modalidade: "Transporte", dieta: "Geral", quantidade: 10, marmitas: 10, granel: 30, responsavel: "Jacira Cubas", status: "Planejado" }
    ],
    productionItems: [
      { componente: "Arroz", refeicao: "Almoço", destino: "Jacira Cubas", quantidade: "9,350 kg", percapita: "0,170", status: "Calcular estoque" },
      { componente: "Feijão", refeicao: "Almoço", destino: "Jacira Cubas", quantidade: "8,800 kg", percapita: "0,160", status: "Calcular estoque" },
      { componente: "Prato principal", refeicao: "Almoço", destino: "Jacira Cubas", quantidade: "8,800 kg", percapita: "0,160", status: "Produzir" },
      { componente: "Guarnição", refeicao: "Jantar", destino: "Jacira Cubas", quantidade: "3,500 kg", percapita: "0,100", status: "Produzir" }
    ],
    destinations: [
      { id: "central", nome: "Central", tipo: "Local", distribuicao: "Granel/cuba", responsavel: "Cozinha central", ativo: true, observacao: "Consumo interno" },
      { id: "jacira", nome: "Jacira", tipo: "Transporte", distribuicao: "Misto", responsavel: "Jacira Cubas", ativo: true, observacao: "Marmitas e granel" },
      { id: "gcm", nome: "GCM", tipo: "Transporte", responsavel: "A definir", ativo: false, observacao: "Destino flexível, pode voltar" },
      { id: "samu", nome: "SAMU", tipo: "Transporte", responsavel: "A definir", ativo: false, observacao: "Usar quando houver contrato/rota" }
    ],
    deliveries: [
      { id: "entrega_0", data: "12/06/2026", pedido: "PEDIDO GENIAL 673", categoria: "Estocáveis", item: "Biscoito maisena sachê", qtdPedida: 180, unidade: "un", qtdEntregue: 180, fornecedor: "Genial", status: "Entregue", obs: "Conferido" },
      { id: "entrega_1", data: "12/06/2026", pedido: "PEDIDO GENIAL 673", categoria: "Estocáveis", item: "Açúcar refinado", qtdPedida: 60, unidade: "kg", qtdEntregue: 22, fornecedor: "Genial", status: "Entregue parcial", obs: "Entregue 22 kg" },
      { id: "entrega_2", data: "19/06/2026", pedido: "PEDIDO GENIAL 681", categoria: "Descartáveis", item: "Copo descartável 180 ml", qtdPedida: 150000, unidade: "un", qtdEntregue: 0, fornecedor: "Genial", status: "Atrasado", obs: "Aguardando fornecedor" },
      { id: "entrega_3", data: "24/06/2026", pedido: "PEDIDO GENIAL 729", categoria: "Limpeza", item: "Detergente 500 ml", qtdPedida: 160, unidade: "un", qtdEntregue: 0, fornecedor: "Genial", status: "Atrasado", obs: "Faltou 1 cx" },
      { id: "entrega_4", data: "27/07/2026", pedido: "GENERAL PEDIDO 859", categoria: "Perecíveis", item: "Carne moída", qtdPedida: 74, unidade: "kg", qtdEntregue: 46, fornecedor: "Frigosul", status: "Entregue parcial", obs: "Entregue 46 kg" }
    ],
    invoices: [
      { id: "nota_0", recebimento: "01/07/2026", mes: "Julho/2026", numero: "8406", fornecedor: "Guede's Hortifruti Ltda.", resumo: "Hort variado", valor: "R$ 1.800,65", parcelas: "1x", vencimento: "31/07/2026", categoria: "Hortifruti", chave: "3526073469831800010055001000008406", correcao: "OK", status: "Lançada", oc: "4448" },
      { id: "nota_1", recebimento: "02/07/2026", mes: "Julho/2026", numero: "248.318", fornecedor: "C.C.R Indústria de Carnes", resumo: "Coxão duro, sassami e carne moída", valor: "R$ 6.396,00", parcelas: "1x", vencimento: "29/07/2026", categoria: "Perecíveis", chave: "35260739011320001945500100248318", correcao: "OK", status: "Lançada", oc: "3892" },
      { id: "nota_2", recebimento: "03/07/2026", mes: "Julho/2026", numero: "000.000.760", fornecedor: "De Paula Comércio de Gás", resumo: "Consumo de água e gás", valor: "R$ 3.130,00", parcelas: "1x", vencimento: "10/07/2026", categoria: "Água", chave: "3526070951153900018055001000000760", correcao: "OK", status: "Lançada", oc: "Criar" },
      { id: "nota_3", recebimento: "08/07/2026", mes: "Julho/2026", numero: "144606", fornecedor: "Platina Estoque Online", resumo: "Estocáveis variados", valor: "R$ 2.266,10", parcelas: "1x", vencimento: "03/08/2026", categoria: "Estocáveis", chave: "3526073685012300016955000000144606", correcao: "OK", status: "Pendente OC", oc: "4724" }
    ],
    perCapitas: [
      { id: "percapita_0", grupo: "Bovinos", item: "Coxão duro", preparo: "Cubos integral", valor: "0,140", publico: "Colaborador", ativo: true },
      { id: "percapita_1", grupo: "Aves", item: "Filé de peito", preparo: "Iscas integral", valor: "0,140", publico: "Colaborador", ativo: true },
      { id: "percapita_2", grupo: "Peixes", item: "Postas cação", preparo: "Assado integral", valor: "0,240", publico: "Colaborador", ativo: true },
      { id: "percapita_3", grupo: "Suínos", item: "Bacon defumado", preparo: "Cubos integral", valor: "0,060", publico: "Colaborador", ativo: true },
      { id: "percapita_4", grupo: "Produção", item: "Arroz", preparo: "Granel/cuba", valor: "0,170", publico: "Todos", ativo: true },
      { id: "percapita_5", grupo: "Produção", item: "Guarnição", preparo: "Granel/cuba", valor: "0,100", publico: "Todos", ativo: true }
    ],
    rotatingMenus: [
      { id: "rotativo_0", data: "04/11/2026", proxima: "04/08/2026", proteina: "Picadinho de carne ao molho suculento", proteinaPaciente: "Picadinho de carne ao molho suculento", guarnicao: "Farofa simples", guarnicaoPaciente: "Abóbora sauté", salada: "Salada de acelga com cenoura", sobremesaLocal: "Gelatina", sobremesaJacira: "Laranja" },
      { id: "rotativo_1", data: "05/11/2026", proxima: "05/08/2026", proteina: "Almôndega ao molho", proteinaPaciente: "Carne moída à primavera", guarnicao: "Macarrão alho e óleo", guarnicaoPaciente: "Abobrinha sauté", salada: "Salada de repolho", sobremesaLocal: "Doce de bar", sobremesaJacira: "Doce de bar" },
      { id: "rotativo_2", data: "06/11/2026", proxima: "06/08/2026", proteina: "Sobrecoxa assada", proteinaPaciente: "Frango desfiado", guarnicao: "Polenta cremosa", guarnicaoPaciente: "Cenoura sauté", salada: "Salada de beterraba ralada", sobremesaLocal: "Melancia", sobremesaJacira: "Melancia" }
    ],
    technicalSheets: [
      { id: "ficha_frango_mostarda", nome: "Frango grelhado ao molho mostarda", categoria: "Proteína", unidadeId: "matriz", unidadeNome: "Matriz", rendimentoPorcoes: 100, pesoPorcao: 150, calorias: 286, proteinas: 31, carboidratos: 7, gorduras: 13, fibras: 1.2, sodio: 410, custoTotal: 486, custoPorcao: 4.86, alergenicos: ["Mostarda", "Leite"], ingredientes: "Peito de frango 15 kg; mostarda 1,2 kg; creme de leite 2 L; temperos", modoPreparo: "Temperar, grelhar e finalizar com o molho. Manter acima de 60 °C até a distribuição.", status: "Aprovada", responsavel: "Fernanda Lima", atualizadoEm: Date.now() - 86400000 },
      { id: "ficha_carne_moida", nome: "Carne moída refogada", categoria: "Proteína", unidadeId: "centro", unidadeNome: "Filial Centro", rendimentoPorcoes: 100, pesoPorcao: 150, calorias: 318, proteinas: 27, carboidratos: 8, gorduras: 19, fibras: 1.8, sodio: 372, custoTotal: 592, custoPorcao: 5.92, alergenicos: [], ingredientes: "Carne bovina moída 15 kg; tomate 2 kg; cebola 1,5 kg; temperos", modoPreparo: "Refogar os temperos, adicionar a carne e cozinhar até atingir temperatura segura.", status: "Aprovada", responsavel: "Fernanda Lima", atualizadoEm: Date.now() - 2 * 86400000 },
      { id: "ficha_lasanha", nome: "Lasanha à bolonhesa", categoria: "Prato principal", unidadeId: "matriz", unidadeNome: "Matriz", rendimentoPorcoes: 80, pesoPorcao: 280, calorias: 462, proteinas: 25, carboidratos: 44, gorduras: 21, fibras: 3.1, sodio: 690, custoTotal: 624, custoPorcao: 7.8, alergenicos: ["Glúten", "Leite", "Ovos"], ingredientes: "Massa 8 kg; carne moída 9 kg; molho 10 L; queijo 4 kg", modoPreparo: "Montar em camadas, assar e controlar temperatura no centro geométrico.", status: "Em revisão", responsavel: "Amanda Dias", atualizadoEm: Date.now() - 3 * 86400000 }
    ],
    wasteRecords: [
      { id: "desperdicio_0", data: formatDatePt(d0), dataIso: d0, unidadeId: "matriz", unidadeNome: "Matriz", refeicao: "Almoço", producaoKg: 168, sobraLimpaKg: 5.2, restoKg: 3.1, refeicoesServidas: 110, custoKg: 18.4, motivo: "Oscilação de público", responsavel: "Amanda Dias" },
      { id: "desperdicio_1", data: formatDatePt(dateIsoFromToday(-1)), dataIso: dateIsoFromToday(-1), unidadeId: "centro", unidadeNome: "Filial Centro", refeicao: "Almoço", producaoKg: 132, sobraLimpaKg: 7.8, restoKg: 5.4, refeicoesServidas: 86, custoKg: 17.9, motivo: "Aceitação abaixo do esperado", responsavel: "Fernanda Lima" },
      { id: "desperdicio_2", data: formatDatePt(dateIsoFromToday(-2)), dataIso: dateIsoFromToday(-2), unidadeId: "eventos", unidadeNome: "Cozinha Eventos", refeicao: "Jantar", producaoKg: 98, sobraLimpaKg: 2.1, restoKg: 1.7, refeicoesServidas: 72, custoKg: 21.2, motivo: "Demanda variável", responsavel: "Mariana Oliveira" },
      { id: "desperdicio_3", data: formatDatePt(dateIsoFromToday(-6)), dataIso: dateIsoFromToday(-6), unidadeId: "matriz", unidadeNome: "Matriz", refeicao: "Jantar", producaoKg: 84, sobraLimpaKg: 1.9, restoKg: 1.2, refeicoesServidas: 55, custoKg: 19.1, motivo: "Dentro da meta", responsavel: "Amanda Dias" }
    ],
    costRecords: [
      { id: "custo_0", competencia: new Date().toISOString().slice(0, 7), unidadeId: "matriz", unidadeNome: "Matriz", ingredientes: 18420, maoObra: 22600, utilidades: 4380, outros: 2150, refeicoesServidas: 6840, status: "Fechado", responsavel: "Amanda Dias" },
      { id: "custo_1", competencia: new Date().toISOString().slice(0, 7), unidadeId: "centro", unidadeNome: "Filial Centro", ingredientes: 12180, maoObra: 16400, utilidades: 3210, outros: 1480, refeicoesServidas: 4320, status: "Em apuração", responsavel: "Fernanda Lima" }
    ],
    qualityAudits: [
      { id: "auditoria_0", data: formatDatePt(d0), dataIso: d0, unidadeId: "matriz", unidadeNome: "Matriz", modelo: "RDC 216 - Boas práticas", auditor: "Fernanda Lima", itensConformes: 46, itensAvaliados: 50, criticas: 0, naoConformidades: 4, planoAcao: "Revisar identificação de produtos fracionados e registro de temperatura.", prazo: formatDatePt(dateIsoFromToday(5)), status: "Plano em andamento" },
      { id: "auditoria_1", data: formatDatePt(dateIsoFromToday(-4)), dataIso: dateIsoFromToday(-4), unidadeId: "centro", unidadeNome: "Filial Centro", modelo: "Checklist operacional", auditor: "Amanda Dias", itensConformes: 37, itensAvaliados: 42, criticas: 1, naoConformidades: 5, planoAcao: "Corrigir armazenamento de químicos e atualizar etiquetas.", prazo: formatDatePt(dateIsoFromToday(2)), status: "Ação urgente" },
      { id: "auditoria_2", data: formatDatePt(dateIsoFromToday(-12)), dataIso: dateIsoFromToday(-12), unidadeId: "eventos", unidadeNome: "Cozinha Eventos", modelo: "RDC 216 - Boas práticas", auditor: "Mariana Oliveira", itensConformes: 39, itensAvaliados: 40, criticas: 0, naoConformidades: 1, planoAcao: "Registrar manutenção preventiva do equipamento.", prazo: formatDatePt(dateIsoFromToday(-2)), status: "Concluída" }
    ],
    clients: [
      { nome: "Mariana Souza", contato: "(11) 98765-4321", unidade: "Matriz", reservas: 12, preferencia: "Sem lactose", status: "Ativo" },
      { nome: "Rafael Lima", contato: "(11) 91234-5678", unidade: "Filial Centro", reservas: 8, preferencia: "Vegetariano", status: "Ativo" },
      { nome: "Juliana Pereira", contato: "(11) 99876-1234", unidade: "Matriz", reservas: 5, preferencia: "Normal", status: "Ativo" },
      { nome: "Carlos Alberto", contato: "(11) 97654-3210", unidade: "Cozinha Eventos", reservas: 15, preferencia: "Sem lactose", status: "Ativo" },
      { nome: "Beatriz Oliveira", contato: "(11) 93456-7890", unidade: "Filial Centro", reservas: 3, preferencia: "Vegetariano", status: "Inativo" }
    ],
    evaluations: [
      { id: "avaliacao_0", uid: users[0].id, data: d0, nivel: "Ótimo", setor: "Matriz", horario: "MANHÃ", comentario: "Cardápio muito bom" },
      { id: "avaliacao_1", uid: users[2].id, data: d0, nivel: "Bom", setor: "Filial Centro", horario: "5X2", comentario: "Boa variedade" },
      { id: "avaliacao_2", uid: users[3].id, data: dateIsoFromToday(-1), nivel: "Regular", setor: "Cozinha Eventos", horario: "NOITE", comentario: "A entrega poderia chegar antes" },
      { id: "avaliacao_3", uid: users[1].id, data: dateIsoFromToday(-1), nivel: "Ótimo", setor: "Matriz", horario: "MANHÃ", comentario: "Temperatura ideal" },
      { id: "avaliacao_4", uid: users[4].id, data: dateIsoFromToday(-3), nivel: "Bom", setor: "Filial Centro", horario: "5X2", comentario: "Refeição bem servida" },
      { id: "avaliacao_5", uid: users[3].id, data: dateIsoFromToday(-3), nivel: "Ruim", setor: "Cozinha Eventos", horario: "NOITE", comentario: "Porção abaixo do esperado" },
      { id: "avaliacao_6", uid: users[0].id, data: dateIsoFromToday(-7), nivel: "Bom", setor: "Matriz", horario: "MANHÃ", comentario: "Boa apresentação" },
      { id: "avaliacao_7", uid: users[2].id, data: dateIsoFromToday(-8), nivel: "Regular", setor: "Filial Centro", horario: "5X2", comentario: "Acompanhamento poderia variar" },
      { id: "avaliacao_8", uid: users[3].id, data: dateIsoFromToday(-10), nivel: "Bom", setor: "Cozinha Eventos", horario: "NOITE", comentario: "Serviço dentro do horário" }
    ],
    reservations: [
      { data: d0, setor: "Matriz", turno: "ALMOÇO", statusReserva: "ATIVA", escolhaPrato: "Prato principal" },
      { data: d0, setor: "Matriz", turno: "JANTA", statusReserva: "ATIVA", escolhaPrato: "Prato principal" },
      { data: d0, setor: "Filial Centro", turno: "ALMOÇO", statusReserva: "ATIVA", escolhaPrato: "Ovo" },
      { data: d1, setor: "Filial Centro", turno: "JANTA", statusReserva: "ATIVA", escolhaPrato: "Prato principal" },
      { data: d1, setor: "Cozinha Eventos", turno: "ALMOÇO", statusReserva: "ATIVA", escolhaPrato: "Prato principal" },
      { data: d2, setor: "Matriz", turno: "ALMOÇO", statusReserva: "ATIVA", escolhaPrato: "Prato principal" }
    ],
    choices: [
      { id: "escolha_0", uid: users[0].id, data: d0, setor: "Matriz", horario: "MANHÃ", escolha: "Prato principal" },
      { id: "escolha_1", uid: users[1].id, data: d0, setor: "Matriz", horario: "MANHÃ", escolha: "Prato principal" },
      { id: "escolha_2", uid: users[2].id, data: d0, setor: "Filial Centro", horario: "5X2", escolha: "Ovo" },
      { id: "escolha_3", uid: users[3].id, data: dateIsoFromToday(-1), setor: "Cozinha Eventos", horario: "NOITE", escolha: "Prato principal" },
      { id: "escolha_4", uid: users[4].id, data: dateIsoFromToday(-3), setor: "Filial Centro", horario: "5X2", escolha: "Prato principal" },
      { id: "escolha_5", uid: users[0].id, data: dateIsoFromToday(-7), setor: "Matriz", horario: "MANHÃ", escolha: "Prato principal" },
      { id: "escolha_6", uid: users[2].id, data: dateIsoFromToday(-8), setor: "Filial Centro", horario: "5X2", escolha: "Ovo" }
    ],
    analyticsHistory: [
      { label: "Sem 1", producao: 1090, reservas: 830, custo: 12100 },
      { label: "Sem 2", producao: 1160, reservas: 895, custo: 11840 },
      { label: "Sem 3", producao: 1135, reservas: 920, custo: 12480 },
      { label: "Sem 4", producao: 1220, reservas: 970, custo: 11990 },
      { label: "Sem 5", producao: 1280, reservas: 1040, custo: 12650 },
      { label: "Atual", producao: 1340, reservas: 1115, custo: 12340 }
    ],
    suggestions: [
      { data: d0, unidade: "Matriz", texto: "Ampliar as opções sem lactose", status: "Nova" },
      { data: d1, unidade: "Filial Centro", texto: "Revisar o horário de entrega", status: "Em análise" }
    ],
    billing: [
      { id: "fat_demo_1", numero: "2026-0056", plano: "Profissional", vencimento: formatDatePt(dateIsoFromToday(15)), valor: 297, status: "Em aberto" },
      { id: "fat_demo_2", numero: "2026-0055", plano: "Profissional", vencimento: formatDatePt(dateIsoFromToday(-15)), valor: 297, status: "Paga" },
      { id: "fat_demo_3", numero: "2026-0054", plano: "Profissional", vencimento: formatDatePt(dateIsoFromToday(-45)), valor: 297, status: "Paga" }
    ],
    integrations: [
      { nome: "Firebase", desc: "Banco de dados e autenticação", status: "Conectada", sync: "Hoje, 09:41" },
      { nome: "Censo alimentar", desc: "Google Sheets por link ou arquivo CSV ou Excel", status: "Aguardando configuração", sync: "Sem registro" },
      { nome: "Stripe", desc: "Pagamentos e assinaturas", status: "Conectada", sync: "Hoje, 09:35" },
      { nome: "WhatsApp", desc: "Mensagens e notificações", status: "Conectada", sync: "Hoje, 09:30" },
      { nome: "E-mail SMTP", desc: "E-mails transacionais", status: "Conectada", sync: "Hoje, 09:28" },
      { nome: "Google Play", desc: "Distribuição Android", status: "Pendente", sync: "-" },
      { nome: "App Store", desc: "Distribuição iOS", status: "Pendente", sync: "-" }
    ],
    integrationLogs: [
      { data: "Hoje", integracao: "Firebase", evento: "Sincronização concluída", status: "Sucesso" }
    ],
    userAudit: [
      { id: "audit_demo_1", targetUid: users[0].id, targetName: users[0].name, action: "LOGIN_APP", detail: "Entrou no aplicativo", createdAt: Date.now() - 18 * 60000, actorName: users[0].name },
      { id: "audit_demo_2", targetUid: users[1].id, targetName: users[1].name, action: "ESTOQUE_ATUALIZADO", detail: "Atualizou a quantidade de Frango", createdAt: Date.now() - 52 * 60000, actorName: users[1].name },
      { id: "audit_demo_3", targetUid: users[2].id, targetName: users[2].name, action: "CARDAPIO_EDITADO", detail: "Revisou o cardápio da Unidade Sul", createdAt: Date.now() - 95 * 60000, actorName: users[2].name }
    ],
    deletionRequests: []
  };
}

function buildEmptyCompanyData(overrides = {}) {
  const demo = buildDemoData();
  return {
    ...demo,
    company: "Empresa",
    sourceLabel: "Aguardando dados do Firebase",
    activationCode: "",
    plan: "Não informado",
    planValue: "0",
    users: [],
    units: [],
    mealRequests: [],
    censusRecords: [],
    mealRequestConfig: defaultMealRequestConfig(),
    menus: [],
    products: [],
    orders: [],
    productionPlans: [],
    productionItems: [],
    destinations: [],
    deliveries: [],
    invoices: [],
    billing: [],
    perCapitas: [],
    rotatingMenus: [],
    technicalSheets: [],
    wasteRecords: [],
    costRecords: [],
    qualityAudits: [],
    clients: [],
    evaluations: [],
    reservations: [],
    choices: [],
    suggestions: [],
    analyticsHistory: [],
    integrations: [],
    integrationLogs: [],
    userAudit: [],
    deletionRequests: [],
    connectionError: "",
    accessWarnings: [],
    ...overrides
  };
}

function isDemoMode() {
  return currentEmpresaId === "demo_empresa";
}

function buildUserPermissions(role) {
  const normalized = String(role || "").trim().toLowerCase();
  const permissions = Object.fromEntries(userPermissionCatalog
    .filter(([key]) => key !== "solicitacoesRefeicaoCriar").map(([key]) => [key, false]));
  permissions.cardapios = true;
  permissions.notificacoes = true;
  if (normalized.includes("admin") || normalized.includes("gerente")) {
    return Object.fromEntries(userPermissionCatalog.map(([key]) => [key, true]));
  }
  if (normalized.includes("técn") || normalized.includes("tecnica")) {
    return { ...permissions, planejamentoSemanal: true, producao: true, passagemTurno: true, estoque: true, compras: true, entregas: true, reservas: true, qualidade: true, relatorios: true, solicitacoesRefeicaoGerenciar: true, censoAlimentarGerenciar: true };
  }
  if (normalized.includes("médic") || normalized.includes("medic") || normalized.includes("doutor")) return { ...permissions, solicitacoesRefeicaoAprovar: true };
  if (normalized.includes("líder") || normalized.includes("lider")) {
    return { ...permissions, planejamentoSemanal: true, producao: true, passagemTurno: true, estoque: true, compras: true, entregas: true, reservas: true, qualidade: true, relatorios: true };
  }
  if (normalized.includes("estoq")) {
    return { ...permissions, planejamentoSemanal: true, estoque: true, compras: true, entregas: true, qualidade: true, relatorios: true };
  }
  if (normalized.includes("coz") || normalized.includes("auxiliar") || normalized.includes("oficial")) {
    return { ...permissions, producao: true, passagemTurno: true, estoque: true, qualidade: true };
  }
  if (normalized.includes("copeir")) {
    return { ...permissions, reservas: true, qualidade: true, solicitacoesRefeicaoAtender: true, censoAlimentarAtender: true };
  }
  return { ...permissions, reservas: true };
}

function user(name, email, role, unit, active, lastAccess) {
  const normalizedRole = String(role || "Usuário comum").trim();
  return {
    id: slugify(email || name || `usuario_${Date.now()}`),
    name,
    email,
    role: normalizedRole,
    unit,
    active,
    lastAccess,
    funcionario: normalizedRole !== "Usuário comum",
    horario: normalizedRole === "Cozinheiro" ? "18:00-06:00" : "07:00-17:00",
    plantao: normalizedRole === "Cozinheiro" ? "Plantão A" : "Plantão B",
    permissions: buildUserPermissions(normalizedRole),
    unitAccess: {}
  };
}

function normalizeUserRecord(item, fallbackUnit = null) {
  const role = normalizeRole(item);
  const unitName = item.unidadeNome || item.unit || item.unidade || fallbackUnit?.nome || "Matriz";
  const unitId = item.unidadeId || item.unitId || fallbackUnit?.id || "";
  const isFuncionario = item.funcionario !== false && role !== "Usuário";
  return {
    id: item.id || item.uid || slugify(item.email || item.nome || `${role}_${Date.now()}`),
    name: item.nome || item.name || item.email || "Usuário",
    email: item.email || "",
    phone: item.telefone || item.phone || "",
    sector: item.setor || item.sector || "Não informado",
    sectorId: item.setorId || item.sectorId || slugify(item.setor || item.sector || "nao_informado"),
    role,
    unit: unitName,
    unitId,
    active: item.active !== false && item.ativo !== false,
    lastAccess: item.lastAccess || formatLastAccess(item),
    lastAccessAt: Number(item.ultimoAcesso || item.lastAccessAt || item.ultimaAtualizacao || 0),
    joinedAt: Number(item.dataAdmissao || item.dataRegistro || 0),
    shift: item.turno || item.shift || "Não informado",
    funcionario: isFuncionario,
    horario: item.horario || item.turno || "",
    plantao: item.plantao || "",
    permissions: { ...buildUserPermissions(role), ...(item.permissions || {}), ...(item.permissoes || {}) },
    unitAccess: { ...(unitId ? { [unitId]: true } : {}), ...(item.unitAccess || item.unidadesAcesso || {}) },
    deleted: item.excluido === true || item.deleted === true,
    deletionRequestedAt: Number(item.exclusaoSolicitadaEm || 0)
  };
}

async function saveUserToFirebase(user) {
  if (!user?.id || currentEmpresaId === "demo_empresa") return;
  const role = user.role || "Usuário comum";
  const normalizedRole = String(role).toLowerCase();
  const isManager = normalizedRole.includes("gerente") || normalizedRole.includes("admin");
  const isEmployee = user.funcionario !== false && role !== "Usuário comum" && role !== "Usuário";
  const unit = currentData.units.find((item) => item.id === user.unitId || item.nome === user.unit);
  const payload = {
    id: user.id,
    nome: user.name || user.nome || user.email || "Usuário",
    email: user.email || "",
    empresaId: currentEmpresaId,
    empresaNome: currentData.company || "Empresa",
    telefone: user.phone || "",
    setor: user.sector || "",
    setorId: user.sectorId || slugify(user.sector || "nao_informado"),
    cargo: role,
    tipo: isManager ? "admin" : "usuario",
    perfil: isEmployee ? "FUNCIONARIO" : "COMUM",
    papel: isEmployee ? "FUNCIONARIO" : "COMUM",
    turno: user.shift || "",
    unidadeId: user.unitId || "",
    unidadeNome: user.unit || "",
    unidadeCodigo: unit?.codigo || "",
    ativo: user.active !== false,
    funcionario: isEmployee,
    ultimoAcesso: user.lastAccessAt || null,
    horario: user.horario || "",
    plantao: user.plantao || "",
    dataAdmissao: user.joinedAt || Date.now(),
    excluido: user.deleted === true,
    exclusaoSolicitadaEm: user.deletionRequestedAt || null,
    permissoes: user.permissions || buildUserPermissions(user.role || "Usuário comum"),
    unidadesAcesso: user.unitAccess || (user.unitId ? { [user.unitId]: true } : {}),
    ultimaAtualizacao: Date.now()
  };
  const updates = {};
  const paths = [
    `usuarios/${user.id}`,
    `funcionarios/${user.id}`,
    `empresas/${currentEmpresaId}/usuarios/${user.id}`,
    `empresas/${currentEmpresaId}/funcionarios/${user.id}`
  ];
  paths.forEach((basePath) => {
    Object.entries(payload).forEach(([field, value]) => {
      updates[`${basePath}/${field}`] = value;
    });
  });
  if (!Object.hasOwn(payload.permissoes, "solicitacoesRefeicaoCriar")) {
    paths.forEach((basePath) => { updates[`${basePath}/permissions/solicitacoesRefeicaoCriar`] = null; });
  }
  await firebase.database().ref().update(updates);
}

async function logUserAudit(action, target, detail) {
  if (currentData.settings?.seguranca?.registrarAtividades === false) return;
  const actor = currentAuthUser();
  const entry = {
    action,
    detail: detail || userActivityLabel(action),
    targetUid: target?.id || target?.uid || "",
    targetName: target?.name || target?.nome || target?.email || "Usuário",
    actorUid: actor?.uid || "demo_admin",
    actorName: currentAdminLabel(),
    createdAt: Date.now(),
    empresaId: currentEmpresaId
  };
  currentData.userAudit = [entry, ...(currentData.userAudit || [])];
  if (!isDemoMode()) {
    await firebase.database().ref(`empresas/${currentEmpresaId}/auditoriaUsuarios`).push().set(entry);
  }
}

function employeeModalTemplate(userData = null) {
  const editing = Boolean(userData?.id);
  const configuredSectors = Object.values(currentData.mealRequestConfig?.setores || {})
    .filter((sector) => sector.ativo !== false).map((sector) => sector.nome);
  const unitOptions = currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${userData?.unitId === unit.id || userData?.unit === unit.nome ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`).join("");
  const roleOptions = employeeRoles.map((role) => `<option value="${escapeHtml(role)}" ${userData?.role === role ? "selected" : ""}>${escapeHtml(role)}</option>`).join("");
  return `
    <div class="employee-modal-backdrop" data-employee-modal>
      <section class="employee-modal" role="dialog" aria-modal="true" aria-labelledby="employeeModalTitle">
        <header><div><h2 id="employeeModalTitle">${editing ? "Editar funcionário" : "Novo funcionário"}</h2><p>${editing ? "Atualize dados de trabalho e acesso." : "Crie a conta e defina onde a pessoa trabalhará."}</p></div><button class="icon-button" type="button" data-close-employee aria-label="Fechar">×</button></header>
        <form data-employee-form data-user-id="${escapeHtml(userData?.id || "")}">
          <div class="employee-form-grid">
            <label>Nome completo<input name="name" required minlength="3" value="${escapeHtml(userData?.name || "")}"></label>
            <label>E-mail<input name="email" required type="email" value="${escapeHtml(userData?.email || "")}" ${editing ? "readonly" : ""}></label>
            ${editing ? "" : '<label>Senha inicial<input name="password" required type="password" minlength="8" autocomplete="new-password"></label>'}
            <label>Telefone<input name="phone" value="${escapeHtml(userData?.phone || "")}" placeholder="(00) 00000-0000"></label>
            <label>Cargo<select name="role" required>${roleOptions}</select></label>
            <label>Unidade<select name="unitId" required><option value="">Selecione</option>${unitOptions}</select></label>
            <label>Setor<input name="sector" value="${escapeHtml(userData?.sector || "")}" placeholder="Cozinha, estoque, administrativo..." list="employeeSectorOptions"></label>
            <datalist id="employeeSectorOptions">${configuredSectors.map((sector) => `<option value="${escapeHtml(sector)}"></option>`).join("")}</datalist>
            <label>Turno<select name="shift"><option value="MANHA" ${userData?.shift === "MANHA" ? "selected" : ""}>Manhã</option><option value="NOITE" ${userData?.shift === "NOITE" ? "selected" : ""}>Noite</option><option value="5X2" ${userData?.shift === "5X2" ? "selected" : ""}>5x2</option><option value="12X36" ${userData?.shift === "12X36" ? "selected" : ""}>12x36</option></select></label>
            <label>Horário<input name="schedule" value="${escapeHtml(userData?.horario || "07:00-17:00")}" placeholder="07:00-17:00"></label>
            <label>Plantão<select name="plantao"><option value="">Não se aplica</option><option value="Plantão A" ${userData?.plantao === "Plantão A" ? "selected" : ""}>Plantão A</option><option value="Plantão B" ${userData?.plantao === "Plantão B" ? "selected" : ""}>Plantão B</option></select></label>
          </div>
          <div class="employee-form-note"><strong>Acesso automático</strong><span>As permissões iniciais serão definidas pelo cargo e poderão ser ajustadas depois.</span></div>
          <footer><button class="secondary-button" type="button" data-close-employee>Cancelar</button><button class="primary-button" type="submit">${editing ? "Salvar alterações" : "Criar funcionário"}</button></footer>
        </form>
      </section>
    </div>
  `;
}

function openEmployeeModal(userData = null) {
  document.querySelector("[data-employee-modal]")?.remove();
  document.body.insertAdjacentHTML("beforeend", employeeModalTemplate(userData));
  document.querySelector("[data-employee-form] input[name='name']")?.focus();
}

function closeEmployeeModal() {
  document.querySelector("[data-employee-modal]")?.remove();
  window.setTimeout(flushRealtimeUpdate, 0);
}

function destinationModalTemplate(destination = null) {
  const editing = Boolean(destination?.id);
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal" role="dialog" aria-modal="true" aria-labelledby="destinationModalTitle">
        <header><div><h2 id="destinationModalTitle">${editing ? "Editar destino" : "Novo destino"}</h2><p>Cadastre locais internos ou pontos de entrega que poderão receber refeições.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-destination-form data-destination-id="${escapeHtml(destination?.id || "")}">
          <div class="employee-form-grid">
            <label>Nome do destino<input name="nome" required minlength="2" value="${escapeHtml(destination?.nome || "")}" placeholder="Ex.: Jacira, SAMU, Escritório"></label>
            <label>Tipo<select name="tipo" required><option value="Local" ${destination?.tipo === "Local" ? "selected" : ""}>Local</option><option value="Transporte" ${destination?.tipo !== "Local" ? "selected" : ""}>Transporte</option></select></label>
            <label>Responsável<input name="responsavel" value="${escapeHtml(destination?.responsavel || "")}" placeholder="Equipe ou pessoa responsável"></label>
            <label>Distribuição padrão<select name="distribuicao"><option value="Granel/cuba" ${destination?.distribuicao === "Granel/cuba" ? "selected" : ""}>Granel/cuba</option><option value="Marmita" ${destination?.distribuicao === "Marmita" ? "selected" : ""}>Marmita</option><option value="Misto" ${!destination?.distribuicao || destination?.distribuicao === "Misto" ? "selected" : ""}>Misto</option></select></label>
            <label class="form-span-2">Observação<input name="observacao" value="${escapeHtml(destination?.observacao || "")}" placeholder="Rota, horário, contrato ou orientação operacional"></label>
            <label class="operational-checkbox"><input name="ativo" type="checkbox" ${destination?.ativo !== false ? "checked" : ""}> Destino ativo</label>
          </div>
          <div class="employee-form-note"><strong>Destino flexível</strong><span>Desativar preserva o histórico e permite reativar o destino se o atendimento voltar.</span></div>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">${editing ? "Salvar destino" : "Criar destino"}</button></footer>
        </form>
      </section>
    </div>`;
}

function productionPlanModalTemplate(plan = null) {
  const filters = dashboardFilters.destinos;
  const destinationOptions = currentData.destinations
    .filter((item) => item.ativo !== false || item.id === plan?.destinoId)
    .map((item) => `<option value="${escapeHtml(item.id)}" ${item.id === plan?.destinoId || item.nome === plan?.destino ? "selected" : ""}>${escapeHtml(item.nome)}</option>`)
    .join("");
  const hasDestination = Boolean(destinationOptions);
  const dateValue = productionPlanDateIso(plan) || filters.data || dateIsoFromToday(0);
  const editing = Boolean(plan?.id);
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal" role="dialog" aria-modal="true" aria-labelledby="productionPlanModalTitle">
        <header><div><h2 id="productionPlanModalTitle">${editing ? "Editar atendimento" : "Novo atendimento"}</h2><p>Informe o público servido; o painel recalculará automaticamente a previsão por per capita.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-production-plan-form data-plan-id="${escapeHtml(plan?.id || "")}">
          <div class="employee-form-grid">
            <label>Unidade operacional<select name="unidadeId" required><option value="">Selecione</option>${qualityUnitOptions(plan?.unidadeId)}</select></label>
            <label>Data<input name="dataIso" type="date" required value="${escapeHtml(dateValue)}"></label>
            <label>Refeição<select name="refeicao">${OperationalPlanning.mealNames.map((meal) => `<option value="${meal}" ${(plan?.refeicao || filters.refeicao) === meal ? "selected" : ""}>${meal}</option>`).join("")}</select></label>
            <label>Tipo de dia<select name="tipoDia"><option value="Dia útil" ${plan?.tipoDia === "Dia útil" ? "selected" : ""}>Dia útil</option><option value="Sábado/feriado" ${plan?.tipoDia === "Sábado/feriado" ? "selected" : ""}>Sábado/feriado</option><option value="Domingo" ${plan?.tipoDia === "Domingo" ? "selected" : ""}>Domingo</option></select></label>
            <label>Destino<select name="destinoId" required><option value="">${hasDestination ? "Selecione" : "Cadastre um destino primeiro"}</option>${destinationOptions}</select></label>
            <label>Setor de origem da demanda<input name="setorDemanda" maxlength="80" value="${escapeHtml(plan?.setorDemanda || "")}" placeholder="Em branco, usa o nome do destino"></label>
            <label>Público<select name="publico"><option value="Colaborador local" ${plan?.publico === "Colaborador local" ? "selected" : ""}>Colaborador local</option><option value="Colaborador externo" ${plan?.publico === "Colaborador externo" ? "selected" : ""}>Colaborador externo</option><option value="Paciente local" ${plan?.publico === "Paciente local" ? "selected" : ""}>Paciente local</option><option value="Paciente externo" ${plan?.publico === "Paciente externo" ? "selected" : ""}>Paciente externo</option><option value="Acompanhante local" ${plan?.publico === "Acompanhante local" ? "selected" : ""}>Acompanhante local</option><option value="Extra" ${plan?.publico === "Extra" ? "selected" : ""}>Extra</option></select></label>
            <label>Dieta<select name="dieta">${["Geral", "HAS", "HAS/DM", "Leve", "Branda", "Pastosa", "Líquida"].map((item) => `<option value="${item}" ${plan?.dieta === item ? "selected" : ""}>${item}</option>`).join("")}</select></label>
            <label>Modalidade<select name="modalidade"><option value="Local" ${plan?.modalidade === "Local" ? "selected" : ""}>Local</option><option value="Transporte" ${plan?.modalidade !== "Local" ? "selected" : ""}>Transporte</option></select></label>
            <label>Pessoas servidas<input name="quantidade" type="number" min="0" step="1" required value="${escapeHtml(plan?.quantidade ?? 0)}"></label>
            <label>Marmitas a montar<input name="marmitas" type="number" min="0" step="1" value="${escapeHtml(plan?.marmitas ?? 0)}"></label>
            <label>Refeições em granel/cuba<input name="granel" type="number" min="0" step="1" value="${escapeHtml(plan?.granel ?? 0)}"></label>
            <label>Responsável<input name="responsavel" value="${escapeHtml(plan?.responsavel || "")}" placeholder="Cozinha ou equipe responsável"></label>
            <label>Status<select name="status"><option value="Planejado" ${plan?.status === "Planejado" ? "selected" : ""}>Planejado</option><option value="Separação" ${plan?.status === "Separação" ? "selected" : ""}>Separação</option><option value="Concluído" ${plan?.status === "Concluído" ? "selected" : ""}>Concluído</option></select></label>
          </div>
          <div class="employee-form-note"><strong>${hasDestination ? "Como o cálculo funciona" : "Destino necessário"}</strong><span>${hasDestination ? "Pessoas servidas alimenta a previsão de insumos. Marmitas e granel registram como essa produção será distribuída." : "Cadastre um destino no painel Destinos antes de adicionar o atendimento."}</span></div>
          <label><input type="checkbox" name="adicionalAoCenso" ${plan?.adicionalAoCenso ? "checked" : ""}> Somar este lançamento além da demanda automática</label>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit" ${hasDestination ? "" : "disabled"}>${editing ? "Salvar atendimento" : "Adicionar atendimento"}</button></footer>
        </form>
      </section>
    </div>`;
}

function openDestinationModal(destination = null) {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", destinationModalTemplate(destination));
  document.querySelector("[data-destination-form] input[name='nome']")?.focus();
}

function openProductionPlanModal(plan = null) {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", productionPlanModalTemplate(plan));
  document.querySelector("[data-production-plan-form] input[name='quantidade']")?.focus();
}

function catalogModalTemplate(kind) {
  const unitOptions = currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}">${escapeHtml(unit.nome)}</option>`).join("");
  const definitions = {
    produto: {
      title: "Novo produto",
      description: "Cadastre o item que será acompanhado no estoque e nas compras.",
      fields: `<label>Produto<input name="nome" required></label><label>Categoria<input name="categoria" required></label><label>Unidade de medida<input name="unidade" required placeholder="kg, un, lt"></label><label>Unidade operacional<select name="unidadeId" required>${unitOptions}</select></label><label>Estoque atual<input name="estoque" type="number" min="0" step="0.001" value="0"></label><label>Estoque mínimo<input name="minimo" type="number" min="0" step="0.001" value="0"></label><label>Validade<input name="validade" type="date"></label><label>Fornecedor<input name="fornecedor"></label>`
    },
    percapita: {
      title: "Novo per capita",
      description: "Defina a quantidade por pessoa usada na previsão da produção.",
      fields: `<label>Grupo<input name="grupo" required placeholder="Bovinos, aves, guarnição"></label><label>Item<input name="item" required></label><label>Preparo<input name="preparo" required placeholder="Cubos integral"></label><label>Valor por pessoa<input name="valor" type="number" min="0" step="0.001" required value="0.150"></label><label>Público<select name="publico"><option>Todos</option><option>Colaborador</option><option>Paciente</option></select></label><label class="operational-checkbox"><input name="ativo" type="checkbox" checked> Regra ativa</label>`
    },
    unidade: {
      title: "Nova unidade",
      description: "Crie uma unidade e gere seu código de cadastro.",
      fields: `<label>Nome da unidade<input name="nome" required></label><label>Cidade<input name="cidade"></label><label>Tipo<select name="tipo"><option>Filial</option><option>Matriz</option><option>Cozinha central</option><option>Posto de atendimento</option></select></label><label>Responsável<input name="responsavel"></label>`
    }
  };
  const definition = definitions[kind];
  return `<div class="employee-modal-backdrop" data-operational-modal><section class="employee-modal operational-modal" role="dialog" aria-modal="true"><header><div><h2>${definition.title}</h2><p>${definition.description}</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header><form data-catalog-form data-catalog-kind="${kind}"><div class="employee-form-grid">${definition.fields}</div><footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">Salvar</button></footer></form></section></div>`;
}

function openCatalogModal(kind) {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", catalogModalTemplate(kind));
  document.querySelector("[data-catalog-form] input")?.focus();
}

function generateUnitCode(name) {
  const prefix = String(name || "UNIDADE").normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^A-Za-z0-9]/g, "").toUpperCase().slice(0, 8).padEnd(4, "X");
  return `${prefix}${Math.random().toString(36).slice(2, 8).toUpperCase()}`;
}

function productFirebasePayload(item) {
  return {
    nomeIngrediente: item.nomeIngrediente || item.nome,
    categoria: item.categoria || "Geral",
    quantidade: item.quantidade || item.estoque || "0",
    quantidadeNumero: Number(item.quantidadeNumero ?? item.estoqueNumero) || 0,
    unidade: item.unidade || "un",
    quantidadeMinima: Number(item.quantidadeMinima ?? item.minimoNumero) || 0,
    status: item.status || "DISPONIVEL",
    dataValidade: item.dataValidade || item.validade || "",
    dataCardapio: item.dataCardapio || dateIsoFromToday(0),
    fornecedor: item.fornecedor || "",
    observacao: item.observacao || "",
    responsavelVerificacao: item.responsavelVerificacao || currentAuthUser()?.displayName || "Painel web",
    timestampVerificacao: Number(item.timestampVerificacao || item.atualizadoEm) || Date.now(),
    unidadeId: item.unidadeId || "",
    unidadeNome: item.unidadeNome || ""
  };
}

async function saveCatalogForm(form) {
  const values = Object.fromEntries(new FormData(form).entries());
  const kind = form.dataset.catalogKind;
  const id = `${kind}_${Date.now()}`;
  if (kind === "produto") {
    const unit = currentData.units.find((item) => item.id === values.unidadeId);
    const quantidadeNumero = Number(values.estoque) || 0;
    const quantidadeMinima = Number(values.minimo) || 0;
    const medida = values.unidade.trim();
    const item = { id, nome: values.nome.trim(), nomeIngrediente: values.nome.trim(), categoria: values.categoria.trim(), unidade: medida, unidadeId: unit?.id || "", unidadeNome: unit?.nome || "Todas", estoqueNumero: quantidadeNumero, quantidadeNumero, minimoNumero: quantidadeMinima, quantidadeMinima, estoque: `${quantidadeNumero} ${medida}`, quantidade: `${quantidadeNumero} ${medida}`, minimo: String(quantidadeMinima), validade: values.validade || "", dataValidade: values.validade || "", fornecedor: values.fornecedor?.trim() || "Não informado", atualizadoEm: Date.now(), timestampVerificacao: Date.now(), status: "DISPONIVEL" };
    currentData.products.unshift(item);
    if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/ingredientes/${id}`).set(productFirebasePayload(item));
    selectedRows.produtos = id;
  } else if (kind === "percapita") {
    const rule = { id, grupo: values.grupo.trim(), item: values.item.trim(), preparo: values.preparo.trim(), valor: Number(values.valor).toFixed(3).replace(".", ","), publico: values.publico || "Todos", ativo: values.ativo === "on", atualizadoEm: Date.now() };
    currentData.perCapitas.unshift(rule);
    if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/perCapitas/${id}`).set(rule);
    selectedRows.percapita = id;
  } else if (kind === "unidade") {
    const code = generateUnitCode(values.nome);
    const unit = { id: slugify(values.nome) + "_" + String(Date.now()).slice(-5), nome: values.nome.trim(), cidade: values.cidade?.trim() || "Não informada", tipo: values.tipo || "Filial", responsavel: values.responsavel?.trim() || "A definir", codigo: code, unidadeCodigo: code, usuarios: 0, status: "Ativa", ativo: true, operationalRules: defaultUnitOperationalRules(), atualizadoEm: Date.now(), atualizado: "Agora" };
    currentData.units.unshift(unit);
    if (!isDemoMode()) {
      const updates = {};
      const persistedUnit = { ...unit, regrasOperacionais: unit.operationalRules };
      delete persistedUnit.operationalRules;
      updates[`empresas/${currentEmpresaId}/unidades/${unit.id}`] = persistedUnit;
      updates[`codigosUnidades/${code}`] = { empresaId: currentEmpresaId, unidadeId: unit.id, unidadeCodigo: code, unidadeNome: unit.nome, ativo: true, criadoEm: Date.now(), criadoPor: currentAuthUser()?.uid || "admin_web" };
      await firebase.database().ref().update(updates);
    }
    selectedRows.unidades = unit.id;
  }
  closeOperationalModal();
  render();
  showToast("Registro salvo e disponível no painel.");
}

function closeOperationalModal() {
  const modal = document.querySelector("[data-operational-modal]");
  if (modal?.tagName === "DIALOG") modal.close();
  modal?.remove();
  window.setTimeout(flushRealtimeUpdate, 0);
}

function mealRequestModalTemplate() {
  const config = currentData.mealRequestConfig || defaultMealRequestConfig();
  const defaultUnit = currentData.units.find((unit) => unit.status !== "Bloqueada") || currentData.units[0] || { id: "matriz", nome: "Matriz" };
  const sectors = Object.entries(config.setores || {}).filter(([, value]) => value.ativo !== false);
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal meal-request-modal" role="dialog" aria-modal="true" aria-labelledby="mealRequestModalTitle">
        <header><div><h2 id="mealRequestModalTitle">Nova solicitação de refeição</h2><p>Registre somente os dados necessários para produção, aprovação clínica e entrega.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-meal-request-form>
          <div class="employee-form-grid">
            <label>Nome completo do beneficiário<input name="beneficiarioNome" required autocomplete="off"></label>
            <label>Idade<input name="beneficiarioIdade" type="number" min="0" max="130" required></label>
            <label>Unidade<select name="unidadeId" required>${currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${unit.id === defaultUnit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`).join("")}</select></label>
            <label>Setor solicitante<select name="setorId" required>${sectors.map(([id, sector]) => `<option value="${escapeHtml(id)}">${escapeHtml(sector.nome)}</option>`).join("")}</select></label>
            <label>Tipo do local<select name="localTipo"><option>Sala</option><option>Leito</option><option>Recepção</option><option>Outro</option></select></label>
            <label>Sala ou leito<input name="local" required placeholder="Ex.: Maternidade 12"></label>
            <label>Refeição<select name="refeicao"><option>Almoço</option><option>Jantar</option></select></label>
            <label>Data do serviço<input name="dataServico" type="date" value="${dateIsoFromToday(0)}" required></label>
            <label>Plantão<select name="plantao"><option>Plantão A</option><option>Plantão B</option><option>5x2</option><option>Não informado</option></select></label>
            <label>Dieta<select name="dieta">${config.dietas.map((diet) => `<option>${escapeHtml(diet)}</option>`).join("")}</select></label>
            <label class="form-span-2 checkbox-form-label"><input name="acompanhante" type="checkbox"><span>Também solicitar refeição para acompanhante</span></label>
            <label>Nome completo do acompanhante<input name="acompanhanteNome" autocomplete="off"></label>
            <label>Idade do acompanhante<input name="acompanhanteIdade" type="number" min="0" max="130"></label>
            <label class="form-span-2">Observação alimentar<textarea name="observacao" rows="3" placeholder="Informe apenas o necessário para a preparação"></textarea></label>
          </div>
          <div class="employee-form-note"><strong>Aprovação clínica</strong><span>${config.exigirAprovacaoClinica ? "A solicitação será enviada como pendente e só entrará na produção após aprovação autenticada." : "A configuração atual permite liberação direta, mas todas as ações continuarão auditadas."}</span></div>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">Enviar solicitação</button></footer>
        </form>
      </section>
    </div>`;
}

function mealRequestConfigModalTemplate() {
  const config = currentData.mealRequestConfig || defaultMealRequestConfig();
  const sectorsFromUsers = (currentData.users || []).map((user) => ({ id: user.sectorId || slugify(user.sector), nome: user.sector })).filter((item) => item.id && item.nome && item.nome !== "Não informado");
  const sectors = new Map(Object.entries(config.setores || {}).map(([id, value]) => [id, { id, ...value }]));
  sectorsFromUsers.forEach((sector) => { if (!sectors.has(sector.id)) sectors.set(sector.id, { ...sector, criar: false, ativo: true }); });
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal meal-request-config-modal" role="dialog" aria-modal="true" aria-labelledby="mealRequestConfigTitle">
        <header><div><h2 id="mealRequestConfigTitle">Configurar solicitações</h2><p>Escolha quais setores liberam a função automaticamente para seus usuários.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-meal-request-config-form>
          <div class="meal-request-config-options">
            <label><input type="checkbox" name="ativo" ${config.ativo ? "checked" : ""}><span><strong>Módulo ativo</strong><small>Permite novas solicitações nas unidades da empresa.</small></span></label>
            <label><input type="checkbox" name="exigirAprovacaoClinica" ${config.exigirAprovacaoClinica ? "checked" : ""}><span><strong>Exigir aprovação clínica</strong><small>Impede que a demanda entre na produção antes da validação.</small></span></label>
          </div>
          <div class="meal-request-sector-config"><h3>Setores</h3>
            <label class="meal-request-sector-new"><span><strong>Adicionar setor habilitado</strong><small>Use o mesmo nome no cadastro dos usuários do setor.</small></span><input type="text" name="novoSetor" maxlength="80" placeholder="Ex.: Pediatria"></label>${[...sectors.values()].map((sector) => `<label><input type="checkbox" name="setor_${escapeHtml(sector.id)}" data-meal-sector-id="${escapeHtml(sector.id)}" data-meal-sector-name="${escapeHtml(sector.nome)}" data-meal-sector-active="${sector.ativo !== false}" ${sector.criar ? "checked" : ""}><span><strong>${escapeHtml(sector.nome)}</strong><small>${sector.criar ? "Usuários do setor veem a função" : "Função oculta por padrão"}</small></span></label>`).join("")}</div>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">Salvar configuração</button></footer>
        </form>
      </section>
    </div>`;
}

function openMealRequestModal() {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", mealRequestModalTemplate());
  document.querySelector("[data-meal-request-form] input")?.focus();
}

function openMealRequestConfigModal() {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", mealRequestConfigModalTemplate());
}

function invoiceModalTemplate(invoice = null) {
  const editing = Boolean(invoice?.id);
  const receivedIso = dateIso(invoice?.recebimento) || dateIsoFromToday(0);
  const dueIso = dateIso(invoice?.vencimento) || dateIsoFromToday(30);
  const value = parseNumber(invoice?.valor);
  const categories = ["Hortifruti", "Perecíveis", "Água", "Estocáveis", "Panificação", "Descartáveis", "Limpeza", "Gás", "Serviços", "Outros"];
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal invoice-modal" role="dialog" aria-modal="true" aria-labelledby="invoiceModalTitle">
        <header><div><h2 id="invoiceModalTitle">${editing ? "Editar nota fiscal" : "Nova nota fiscal"}</h2><p>Registre os mesmos dados usados na conferência da planilha e acompanhe OC, vencimento e lançamento.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-invoice-form data-invoice-id="${escapeHtml(invoice?.id || "")}">
          <div class="employee-form-grid">
            <label>Data de recebimento<input name="recebimento" type="date" required value="${escapeHtml(receivedIso)}"></label>
            <label>Número da nota<input name="numero" required value="${escapeHtml(invoice?.numero || "")}" placeholder="Ex.: 248318"></label>
            <label class="form-span-2">Fornecedor<input name="fornecedor" required value="${escapeHtml(invoice?.fornecedor || "")}" placeholder="Razão social do fornecedor"></label>
            <label>CNPJ<input name="cnpj" value="${escapeHtml(invoice?.cnpj || "")}" inputmode="numeric" placeholder="00.000.000/0000-00"></label>
            <label>Categoria<select name="categoria">${categories.map((category) => `<option value="${category}" ${invoice?.categoria === category ? "selected" : ""}>${category}</option>`).join("")}</select></label>
            <label class="form-span-2">Conteúdo / resumo<input name="resumo" required value="${escapeHtml(invoice?.resumo || "")}" placeholder="Produtos ou serviço descritos na nota"></label>
            <label>Valor da NF (R$)<input name="valor" type="number" min="0" step="0.01" required value="${value || ""}"></label>
            <label>Número de parcelas<input name="parcelas" type="number" min="1" max="60" step="1" required value="${parseInt(invoice?.parcelas, 10) || 1}"></label>
            <label>Vencimento<input name="vencimento" type="date" required value="${escapeHtml(dueIso)}"></label>
            <label>Status do lançamento<select name="status"><option value="Pendente OC" ${!invoice?.status || invoice?.status === "Pendente OC" ? "selected" : ""}>Pendente OC</option><option value="Pendente lançamento" ${invoice?.status === "Pendente lançamento" ? "selected" : ""}>Pendente lançamento</option><option value="Lançada" ${invoice?.status === "Lançada" ? "selected" : ""}>Lançada</option></select></label>
            <label>Correção da OC<select name="correcao"><option value="Pendente" ${invoice?.correcao !== "OK" ? "selected" : ""}>Pendente</option><option value="OK" ${invoice?.correcao === "OK" ? "selected" : ""}>OK</option><option value="Divergente" ${invoice?.correcao === "Divergente" ? "selected" : ""}>Divergente</option></select></label>
            <label>Número da OC<input name="oc" value="${escapeHtml(String(invoice?.oc || "").toLowerCase() === "criar" ? "" : invoice?.oc || "")}" placeholder="Informe após criar/vincular a OC"></label>
            <label class="form-span-2">Chave de acesso<input name="chave" value="${escapeHtml(invoice?.chave || "")}" inputmode="numeric" maxlength="44" placeholder="44 dígitos da NF-e"></label>
            <label class="form-span-2">Observações<input name="observacao" value="${escapeHtml(invoice?.observacao || "")}" placeholder="Divergências, datas de envio ou retorno do financeiro"></label>
          </div>
          ${invoice?.itensXml?.length ? `<section class="invoice-import-summary"><div><strong>${invoice.itensXml.length} itens lidos do XML</strong><span>Os itens serão preservados junto com a nota fiscal.</span></div><ul>${invoice.itensXml.slice(0, 6).map((item) => `<li><span>${escapeHtml(item.nome)}</span><b>${escapeHtml(`${item.quantidade} ${item.unidade}`)}</b><strong>${currencyPt(item.valorTotal)}</strong></li>`).join("")}</ul>${invoice.itensXml.length > 6 ? `<small>Mais ${invoice.itensXml.length - 6} item(ns) serão incluídos.</small>` : ""}</section>` : ""}
          <div class="employee-form-note"><strong>Controles independentes</strong><span>Lançamento, número da OC e correção são acompanhados separadamente. Pendências continuam visíveis mesmo depois do lançamento.</span></div>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">${editing ? "Salvar nota" : "Cadastrar nota"}</button></footer>
        </form>
      </section>
    </div>`;
}

function openInvoiceModal(invoice = null) {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", invoiceModalTemplate(invoice));
  const form = document.querySelector("[data-invoice-form]");
  if (form) form._importedItems = invoice?.itensXml || [];
  document.querySelector("[data-invoice-form] input[name='numero']")?.focus();
}

function qualityUnitOptions(selectedId = "") {
  return currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${selectedId === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`).join("");
}

function technicalSheetModalTemplate(sheet = null) {
  const allergens = ["Glúten", "Leite", "Ovos", "Soja", "Peixes", "Crustáceos", "Amendoim", "Castanhas", "Mostarda", "Gergelim"];
  const selectedAllergens = new Set(Array.isArray(sheet?.alergenicos) ? sheet.alergenicos : String(sheet?.alergenicos || "").split(",").map((item) => item.trim()).filter(Boolean));
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal quality-form-modal" role="dialog" aria-modal="true" aria-labelledby="technicalSheetTitle">
        <header><div><h2 id="technicalSheetTitle">${sheet ? "Editar ficha técnica" : "Nova ficha técnica"}</h2><p>Padronize rendimento, custo, composição nutricional, alergênicos e preparo.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-technical-sheet-form data-record-id="${escapeHtml(sheet?.id || "")}">
          <div class="employee-form-grid">
            <label class="form-span-2">Preparação<input name="nome" required value="${escapeHtml(sheet?.nome || "")}" placeholder="Nome da preparação"></label>
            <label>Categoria<input name="categoria" required value="${escapeHtml(sheet?.categoria || "Proteína")}"></label>
            <label>Unidade<select name="unidadeId" required><option value="">Selecione</option>${qualityUnitOptions(sheet?.unidadeId)}</select></label>
            <label>Rendimento (porções)<input name="rendimentoPorcoes" type="number" min="1" step="1" required value="${escapeHtml(sheet?.rendimentoPorcoes || 100)}"></label>
            <label>Peso da porção (g)<input name="pesoPorcao" type="number" min="1" step="0.1" required value="${escapeHtml(sheet?.pesoPorcao || 150)}"></label>
            <label>Custo total (R$)<input name="custoTotal" type="number" min="0" step="0.01" required value="${escapeHtml(sheet?.custoTotal || 0)}"></label>
            <label>Calorias/porção (kcal)<input name="calorias" type="number" min="0" step="0.1" value="${escapeHtml(sheet?.calorias || 0)}"></label>
            <label>Proteínas (g)<input name="proteinas" type="number" min="0" step="0.1" value="${escapeHtml(sheet?.proteinas || 0)}"></label>
            <label>Carboidratos (g)<input name="carboidratos" type="number" min="0" step="0.1" value="${escapeHtml(sheet?.carboidratos || 0)}"></label>
            <label>Gorduras (g)<input name="gorduras" type="number" min="0" step="0.1" value="${escapeHtml(sheet?.gorduras || 0)}"></label>
            <label>Fibras (g)<input name="fibras" type="number" min="0" step="0.1" value="${escapeHtml(sheet?.fibras || 0)}"></label>
            <label>Sódio (mg)<input name="sodio" type="number" min="0" step="0.1" value="${escapeHtml(sheet?.sodio || 0)}"></label>
            <label>Status<select name="status"><option value="Em revisão" ${sheet?.status === "Em revisão" ? "selected" : ""}>Em revisão</option><option value="Aprovada" ${sheet?.status === "Aprovada" ? "selected" : ""}>Aprovada</option><option value="Inativa" ${sheet?.status === "Inativa" ? "selected" : ""}>Inativa</option></select></label>
            <label class="form-span-2">Ingredientes e quantidades<textarea name="ingredientes" required placeholder="Um ingrediente por linha ou separado por ponto e vírgula">${escapeHtml(sheet?.ingredientes || "")}</textarea></label>
            <label class="form-span-2">Modo de preparo e controles críticos<textarea name="modoPreparo" required placeholder="Etapas, temperaturas e cuidados">${escapeHtml(sheet?.modoPreparo || "")}</textarea></label>
          </div>
          <fieldset class="quality-check-fieldset"><legend>Alergênicos presentes</legend><div class="quality-check-grid">${allergens.map((item) => `<label><input type="checkbox" name="alergenicos" value="${item}" ${selectedAllergens.has(item) ? "checked" : ""}><span>${item}</span></label>`).join("")}</div></fieldset>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">Salvar ficha</button></footer>
        </form>
      </section>
    </div>`;
}

function wasteModalTemplate(record = null) {
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal quality-form-modal" role="dialog" aria-modal="true" aria-labelledby="wasteModalTitle">
        <header><div><h2 id="wasteModalTitle">${record ? "Editar desperdício" : "Registrar desperdício"}</h2><p>Meça sobra limpa, resto-ingestão, custo e quantidade efetivamente servida.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-waste-form data-record-id="${escapeHtml(record?.id || "")}"><div class="employee-form-grid">
          <label>Data<input name="data" type="date" required value="${escapeHtml(dateIso(record?.dataIso || record?.data) || dateIsoFromToday(0))}"></label>
          <label>Unidade<select name="unidadeId" required><option value="">Selecione</option>${qualityUnitOptions(record?.unidadeId)}</select></label>
          <label>Refeição<select name="refeicao"><option>Almoço</option><option ${record?.refeicao === "Jantar" ? "selected" : ""}>Jantar</option></select></label>
          <label>Refeições servidas<input name="refeicoesServidas" type="number" min="1" step="1" required value="${escapeHtml(record?.refeicoesServidas || 1)}"></label>
          <label>Produção total (kg)<input name="producaoKg" type="number" min="0.001" step="0.001" required value="${escapeHtml(record?.producaoKg || 0)}"></label>
          <label>Sobra limpa (kg)<input name="sobraLimpaKg" type="number" min="0" step="0.001" required value="${escapeHtml(record?.sobraLimpaKg || 0)}"></label>
          <label>Resto dos pratos (kg)<input name="restoKg" type="number" min="0" step="0.001" required value="${escapeHtml(record?.restoKg || 0)}"></label>
          <label>Custo médio do alimento (R$/kg)<input name="custoKg" type="number" min="0" step="0.01" required value="${escapeHtml(record?.custoKg || 0)}"></label>
          <label class="form-span-2">Motivo / observação<input name="motivo" required value="${escapeHtml(record?.motivo || "")}" placeholder="Causa provável e ação imediata"></label>
        </div><footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">Registrar medição</button></footer></form>
      </section>
    </div>`;
}

function costModalTemplate(record = null) {
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal quality-form-modal" role="dialog" aria-modal="true" aria-labelledby="costModalTitle">
        <header><div><h2 id="costModalTitle">${record ? "Editar apuração" : "Nova apuração de custo"}</h2><p>Consolide os componentes usados no custo real por refeição da unidade.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-cost-form data-record-id="${escapeHtml(record?.id || "")}"><div class="employee-form-grid">
          <label>Competência<input name="competencia" type="month" required value="${escapeHtml(record?.competencia || new Date().toISOString().slice(0, 7))}"></label>
          <label>Unidade<select name="unidadeId" required><option value="">Selecione</option>${qualityUnitOptions(record?.unidadeId)}</select></label>
          <label>Ingredientes (R$)<input name="ingredientes" type="number" min="0" step="0.01" required value="${escapeHtml(record?.ingredientes || 0)}"></label>
          <label>Mão de obra (R$)<input name="maoObra" type="number" min="0" step="0.01" required value="${escapeHtml(record?.maoObra || 0)}"></label>
          <label>Água, energia e gás (R$)<input name="utilidades" type="number" min="0" step="0.01" required value="${escapeHtml(record?.utilidades || 0)}"></label>
          <label>Outros custos (R$)<input name="outros" type="number" min="0" step="0.01" required value="${escapeHtml(record?.outros || 0)}"></label>
          <label>Refeições servidas<input name="refeicoesServidas" type="number" min="1" step="1" required value="${escapeHtml(record?.refeicoesServidas || 1)}"></label>
          <label>Status<select name="status"><option value="Em apuração" ${record?.status !== "Fechado" ? "selected" : ""}>Em apuração</option><option value="Fechado" ${record?.status === "Fechado" ? "selected" : ""}>Fechado</option></select></label>
        </div><div class="employee-form-note"><strong>Fórmula transparente</strong><span>(Ingredientes + mão de obra + utilidades + outros custos) ÷ refeições servidas.</span></div><footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">Salvar apuração</button></footer></form>
      </section>
    </div>`;
}

function auditModalTemplate(record = null) {
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal quality-form-modal" role="dialog" aria-modal="true" aria-labelledby="auditModalTitle">
        <header><div><h2 id="auditModalTitle">${record ? "Editar auditoria" : "Nova auditoria"}</h2><p>Registre o resultado do checklist, não conformidades e plano de ação.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-audit-form data-record-id="${escapeHtml(record?.id || "")}"><div class="employee-form-grid">
          <label>Data<input name="data" type="date" required value="${escapeHtml(dateIso(record?.dataIso || record?.data) || dateIsoFromToday(0))}"></label>
          <label>Unidade<select name="unidadeId" required><option value="">Selecione</option>${qualityUnitOptions(record?.unidadeId)}</select></label>
          <label>Modelo<select name="modelo"><option ${record?.modelo?.includes("RDC 216") ? "selected" : ""}>RDC 216 - Boas práticas</option><option ${record?.modelo === "Checklist operacional" ? "selected" : ""}>Checklist operacional</option><option ${record?.modelo === "APPCC - Pontos críticos" ? "selected" : ""}>APPCC - Pontos críticos</option></select></label>
          <label>Auditor<input name="auditor" required value="${escapeHtml(record?.auditor || currentAdminLabel())}"></label>
          <label>Itens avaliados<input name="itensAvaliados" type="number" min="1" step="1" required value="${escapeHtml(record?.itensAvaliados || 50)}"></label>
          <label>Itens conformes<input name="itensConformes" type="number" min="0" step="1" required value="${escapeHtml(record?.itensConformes || 0)}"></label>
          <label>Não conformidades<input name="naoConformidades" type="number" min="0" step="1" required value="${escapeHtml(record?.naoConformidades || 0)}"></label>
          <label>Não conformidades críticas<input name="criticas" type="number" min="0" step="1" required value="${escapeHtml(record?.criticas || 0)}"></label>
          <label>Prazo do plano<input name="prazo" type="date" required value="${escapeHtml(dateIso(record?.prazo) || dateIsoFromToday(7))}"></label>
          <label>Status<select name="status"><option value="Plano em andamento" ${record?.status === "Plano em andamento" ? "selected" : ""}>Plano em andamento</option><option value="Ação urgente" ${record?.status === "Ação urgente" ? "selected" : ""}>Ação urgente</option><option value="Concluída" ${record?.status === "Concluída" ? "selected" : ""}>Concluída</option></select></label>
          <label class="form-span-2">Plano de ação<textarea name="planoAcao" required placeholder="Descreva correção, responsável e evidência esperada">${escapeHtml(record?.planoAcao || "")}</textarea></label>
        </div><footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">Salvar auditoria</button></footer></form>
      </section>
    </div>`;
}

function openQualityModal(type, record = null) {
  closeOperationalModal();
  const templates = { ficha: technicalSheetModalTemplate, desperdicio: wasteModalTemplate, custo: costModalTemplate, auditoria: auditModalTemplate };
  const template = templates[type];
  if (!template) return;
  document.body.insertAdjacentHTML("beforeend", template(record));
  document.querySelector("[data-operational-modal] input:not([type='hidden']), [data-operational-modal] select")?.focus();
}

function importInvoiceXml() {
  const input = document.createElement("input");
  input.type = "file";
  input.accept = ".xml,text/xml,application/xml";
  input.addEventListener("change", async () => {
    const file = input.files?.[0];
    if (!file) return;
    try {
      const xml = new DOMParser().parseFromString(await file.text(), "application/xml");
      if (xml.querySelector("parsererror")) throw new Error("O XML não pôde ser lido.");
      const text = (selector, parent = xml) => parent.querySelector(selector)?.textContent?.trim() || "";
      const accessId = xml.querySelector("infNFe")?.getAttribute("Id") || "";
      const emission = text("dhEmi") || text("dEmi");
      const key = (accessId.replace(/^NFe/, "") || text("chNFe")).replace(/\D/g, "");
      if (key && currentData.invoices.some((item) => String(item.chave || "").replace(/\D/g, "") === key)) throw new Error("Esta NF-e já está cadastrada pela mesma chave de acesso.");
      const itensXml = Array.from(xml.querySelectorAll("det")).map((node, index) => ({
        numero: node.getAttribute("nItem") || String(index + 1),
        codigo: text("cProd", node),
        nome: text("xProd", node) || `Item ${index + 1}`,
        ncm: text("NCM", node),
        cfop: text("CFOP", node),
        quantidade: parseNumber(text("qCom", node)),
        unidade: text("uCom", node) || "un",
        valorUnitario: parseNumber(text("vUnCom", node)),
        valorTotal: parseNumber(text("vProd", node))
      }));
      const itemNames = itensXml.map((item) => item.nome).join(", ");
      const category = purchaseCategory("", itemNames);
      openInvoiceModal({
        recebimento: emission ? emission.slice(0, 10) : dateIsoFromToday(0),
        numero: text("nNF"),
        fornecedor: text("emit xNome"),
        cnpj: text("emit CNPJ"),
        resumo: itensXml.slice(0, 4).map((item) => item.nome).join(", ") || "Itens importados da NF-e",
        valor: text("ICMSTot vNF"),
        parcelas: Math.max(xml.querySelectorAll("dup").length, 1),
        vencimento: text("dup dVenc") || dateIsoFromToday(30),
        categoria: category,
        chave: key,
        correcao: "Pendente",
        status: "Pendente OC",
        oc: "",
        itensXml
      });
      showToast(`XML lido com ${itensXml.length} item(ns). Confira os campos antes de cadastrar.`);
    } catch (error) {
      showToast(error?.message || "Não foi possível importar o XML.");
    }
  }, { once: true });
  input.click();
}

function purchaseCategory(value, itemName = "") {
  const category = String(value || "").toLowerCase();
  const item = String(itemName || "").toLowerCase();
  if (category.includes("descart") || category.includes("limpeza")) return "Descartáveis e Limpeza";
  if (category.includes("hort")) return "Hortifruti";
  if (category.includes("perec")) return "Perecíveis";
  if (category.includes("arroz") || category.includes("feijão") || category.includes("feijao") || /\barroz\b|\bfeij[aã]o\b|\balho\b/.test(item)) return "Arroz, Feijão e Alho";
  return "Estocáveis";
}

function purchaseCategoryOptions(selected = "") {
  const normalized = purchaseCategory(selected);
  return purchaseCategories.map((category) => `<option value="${escapeHtml(category)}" ${normalized === category ? "selected" : ""}>${escapeHtml(category)}</option>`).join("");
}

function orderModalTemplate(order = null) {
  const editing = Boolean(order?.pedido || order?.id);
  const unitOptions = currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${order?.unidadeId === unit.id || order?.unidade === unit.nome ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`).join("");
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal purchase-modal" role="dialog" aria-modal="true" aria-labelledby="orderModalTitle">
        <header><div><h2 id="orderModalTitle">${editing ? "Editar pedido" : "Novo pedido"}</h2><p>Cadastre o pedido e os itens usando as mesmas categorias das abas da planilha.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-order-form data-order-id="${escapeHtml(order?.id || order?.pedido || "")}">
          <div class="employee-form-grid">
            <label>Número / justificativa<input name="pedido" required ${editing ? "readonly" : ""} value="${escapeHtml(order?.pedido || `PED-${new Date().getFullYear()}-${String(Date.now()).slice(-4)}`)}" placeholder="Ex.: PEDIDO GENIAL 673"></label>
            <label>Unidade<select name="unidadeId" required><option value="">Selecione</option>${unitOptions}</select></label>
            <label class="form-span-2">Fornecedor<input name="fornecedor" required value="${escapeHtml(order?.fornecedor || "")}" placeholder="Fornecedor responsável"></label>
            <label>Entrega prevista<input name="entrega" type="date" required value="${escapeHtml(dateIso(order?.entrega || order?.dataEntrega) || dateIsoFromToday(7))}"></label>
            <label>Categoria<select name="categoria">${purchaseCategoryOptions(order?.categoria)}</select></label>
            <label>Status<select name="status"><option value="Pendente" ${!order?.status || order?.status === "Pendente" ? "selected" : ""}>Pendente</option><option value="Aprovado" ${order?.status === "Aprovado" ? "selected" : ""}>Aprovado</option><option value="Entrega parcial" ${order?.status === "Entrega parcial" ? "selected" : ""}>Entrega parcial</option><option value="Atrasado" ${order?.status === "Atrasado" ? "selected" : ""}>Atrasado</option><option value="Entregue" ${order?.status === "Entregue" ? "selected" : ""}>Entregue</option><option value="Reprovado" ${order?.status === "Reprovado" ? "selected" : ""}>Reprovado</option></select></label>
            <label>Solicitante<input name="solicitante" value="${escapeHtml(order?.solicitante || currentAdminLabel())}"></label>
          </div>
          <fieldset class="purchase-item-fieldset"><legend>${editing ? "Adicionar item ao pedido (opcional)" : "Primeiro item do pedido"}</legend><div class="employee-form-grid">
            <label class="form-span-2">Item<input name="item" ${editing ? "" : "required"} placeholder="Nome completo do produto"></label>
            <label>Quantidade<input name="quantidade" type="number" min="0" step="0.001" value="0"></label>
            <label>Unidade<select name="unidade"><option value="kg">kg</option><option value="un">un</option><option value="L">L</option><option value="cx">cx</option><option value="pct">pct</option><option value="gl">gl</option></select></label>
            <label>Valor unitário (R$)<input name="valorUnitario" type="number" min="0" step="0.01" value="0"></label>
            <label>Total calculado<input name="valorCalculado" readonly value="Preenchido ao salvar"></label>
          </div></fieldset>
          <label class="purchase-wide-label">Observações<input name="observacao" value="${escapeHtml(order?.observacao || order?.obs || "")}" placeholder="Motivo, contrato, contato ou orientação"></label>
          <div class="employee-form-note"><strong>Integração automática</strong><span>Cada item incluído no pedido também aparece na tela Entregas para conferência individual.</span></div>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">${editing ? "Salvar pedido" : "Criar pedido"}</button></footer>
        </form>
      </section>
    </div>`;
}

function deliveryModalTemplate(delivery = null) {
  const editing = Boolean(delivery?.id);
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal purchase-modal" role="dialog" aria-modal="true" aria-labelledby="deliveryModalTitle">
        <header><div><h2 id="deliveryModalTitle">${editing ? "Conferir entrega" : "Nova conferência"}</h2><p>Registre o que foi pedido, o que chegou e o que ainda falta.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-delivery-form data-delivery-id="${escapeHtml(delivery?.id || "")}">
          <div class="employee-form-grid">
            <label>Unidade operacional<select name="unidadeId" required><option value="">Selecione</option>${qualityUnitOptions(delivery?.unidadeId)}</select></label>
            <label>Validade do lote<input name="dataValidade" type="date" value="${escapeHtml(delivery?.dataValidade || "")}"></label>
            <label class="operational-checkbox"><input name="confirmada" type="checkbox" ${delivery?.confirmada ? "checked" : ""}>Fornecedor confirmou a entrega do saldo na data informada</label>
            <label>Data de entrega<input name="data" type="date" required value="${escapeHtml(dateIso(delivery?.data) || dateIsoFromToday(0))}"></label>
            <label>Pedido / justificativa<input name="pedido" required value="${escapeHtml(delivery?.pedido || "")}" placeholder="Ex.: PEDIDO GENIAL 673"></label>
            <label>Categoria<select name="categoria">${purchaseCategoryOptions(delivery?.categoria)}</select></label>
            <label>Fornecedor<input name="fornecedor" value="${escapeHtml(delivery?.fornecedor || "")}" placeholder="Fornecedor"></label>
            <label class="form-span-2">Item<input name="item" required value="${escapeHtml(delivery?.item || "")}"></label>
            <label>Quantidade pedida<input name="qtdPedida" type="number" min="0" step="0.001" required value="${escapeHtml(delivery?.qtdPedida ?? 0)}"></label>
            <label>Quantidade entregue<input name="qtdEntregue" type="number" min="0" step="0.001" required value="${escapeHtml(delivery?.qtdEntregue ?? 0)}"></label>
            <label>Unidade<select name="unidade">${["kg", "un", "L", "cx", "pct", "gl"].map((unit) => `<option value="${unit}" ${String(delivery?.unidade || "").toLowerCase() === unit.toLowerCase() ? "selected" : ""}>${unit}</option>`).join("")}</select></label>
            <label>Status<select name="status"><option value="Confirmada" ${delivery?.status === "Confirmada" ? "selected" : ""}>Confirmada pelo fornecedor</option><option value="Em transporte" ${delivery?.status === "Em transporte" ? "selected" : ""}>Em transporte</option><option value="Aguardando" ${!delivery?.status || delivery?.status === "Aguardando" ? "selected" : ""}>Aguardando</option><option value="Atrasado" ${delivery?.status === "Atrasado" ? "selected" : ""}>Atrasado</option><option value="Entregue parcial" ${delivery?.status === "Entregue parcial" ? "selected" : ""}>Entregue parcial</option><option value="Entregue" ${delivery?.status === "Entregue" ? "selected" : ""}>Entregue</option></select></label>
            <label class="form-span-2">Observação<input name="obs" value="${escapeHtml(delivery?.obs || "")}" placeholder="Ex.: faltou 1 caixa, entregou 22 kg"></label>
          </div>
          <div class="employee-form-note"><strong>Entrada segura no estoque</strong><span>O sistema enviará somente a quantidade nova, descontando o que já foi lançado em conferências anteriores.</span></div>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">Salvar conferência</button></footer>
        </form>
      </section>
    </div>`;
}

function openOrderModal(order = null) {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", orderModalTemplate(order));
  document.querySelector("[data-order-form] input[name='fornecedor']")?.focus();
}

function openDeliveryModal(delivery = null) {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", deliveryModalTemplate(delivery));
  document.querySelector("[data-delivery-form] input[name='qtdEntregue']")?.focus();
}

function rotationModalTemplate(rotation = null) {
  const editing = Boolean(rotation?.id);
  return `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal rotation-modal" role="dialog" aria-modal="true" aria-labelledby="rotationModalTitle">
        <header><div><h2 id="rotationModalTitle">${editing ? "Editar linha rotativa" : "Nova linha rotativa"}</h2><p>Defina a composição completa e o próximo ciclo desta combinação.</p></div><button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button></header>
        <form data-rotation-form data-rotation-id="${escapeHtml(rotation?.id || "")}">
          <div class="employee-form-grid">
            <label>Data base<input name="dataBase" type="date" required value="${escapeHtml(dateIso(rotation?.proxima) || dateIsoFromToday(0))}"></label>
            <label>Próxima rotação<input name="proximaRotacao" type="date" required value="${escapeHtml(dateIso(rotation?.data) || dateIsoFromToday(90))}"></label>
            <label class="form-span-2">Proteína colaborador<input name="proteina" required value="${escapeHtml(rotation?.proteina || "")}"></label>
            <label class="form-span-2">Proteína paciente<input name="proteinaPaciente" required value="${escapeHtml(rotation?.proteinaPaciente || "")}"></label>
            <label>Guarnição colaborador<input name="guarnicao" required value="${escapeHtml(rotation?.guarnicao || "")}"></label>
            <label>Guarnição paciente<input name="guarnicaoPaciente" required value="${escapeHtml(rotation?.guarnicaoPaciente || "")}"></label>
            <label class="form-span-2">Salada<input name="salada" required value="${escapeHtml(rotation?.salada || "")}"></label>
            <label>Sobremesa local<input name="sobremesaLocal" value="${escapeHtml(rotation?.sobremesaLocal || "")}"></label>
            <label>Sobremesa transporte<input name="sobremesaJacira" value="${escapeHtml(rotation?.sobremesaJacira || "")}"></label>
          </div>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button><button class="primary-button" type="submit">Salvar linha</button></footer>
        </form>
      </section>
    </div>`;
}

function openRotationModal(rotation = null) {
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", rotationModalTemplate(rotation));
  document.querySelector("[data-rotation-form] input[name='proteina']")?.focus();
}

function currentAuthUser() {
  try {
    return window.firebase?.auth?.().currentUser || null;
  } catch (_) {
    return null;
  }
}

async function callFirebaseFunction(name, data) {
  await initFirebase();
  const user = currentAuthUser();
  if (!user) throw new Error("Entre novamente para continuar.");
  const token = await user.getIdToken();
  const response = await fetch(`https://us-central1-${firebaseConfig.projectId}.cloudfunctions.net/${name}`, {
    method: "POST",
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
    body: JSON.stringify({ data })
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok || !payload.result) {
    throw new Error(payload.error?.message || "Não foi possível confirmar a operação no Firebase.");
  }
  return payload.result;
}

async function saveEmployeeForm(form) {
  const data = new FormData(form);
  const editingId = form.dataset.userId;
  const unit = currentData.units.find((item) => item.id === data.get("unitId"));
  const role = String(data.get("role") || "Usuário");
  const sector = String(data.get("sector") || "").trim() || "Não informado";
  const existing = editingId ? currentData.users.find((item) => item.id === editingId) : null;
  const email = String(data.get("email") || "").trim().toLowerCase();
  const name = String(data.get("name") || "").trim();
  if (!name || !email || !unit) throw new Error("Preencha nome, e-mail e unidade.");
  if (!existing && currentData.users.some((item) => item.email.toLowerCase() === email)) throw new Error("Já existe uma conta com este e-mail.");

  let uid = existing?.id;
  if (!uid) {
    if (isDemoMode()) uid = `demo_user_${Date.now()}`;
    else {
      form.dataset.operationId ||= crypto.randomUUID();
      ({ uid } = await callFirebaseFunction("createManagedAccount", {
        operationId: form.dataset.operationId, empresaId: currentEmpresaId,
        nome: name, email, senha: String(data.get("password") || ""), cargo: role,
        unidadeId: unit.id, telefone: String(data.get("phone") || "").trim(),
        setor: sector,
        turno: String(data.get("shift") || ""), horario: String(data.get("schedule") || ""),
        plantao: String(data.get("plantao") || "")
      }));
    }
  }
  const employee = {
    ...(existing || {}),
    id: uid,
    name,
    email,
    phone: String(data.get("phone") || "").trim(),
    role,
    unitId: unit.id,
    unit: unit.nome,
    sector,
    sectorId: existing?.sector === sector ? existing.sectorId : slugify(sector),
    shift: String(data.get("shift") || "Não informado"),
    horario: String(data.get("schedule") || "").trim(),
    plantao: String(data.get("plantao") || ""),
    active: existing ? existing.active !== false : true,
    funcionario: role !== "Usuário",
    permissions: existing && existing.role === role
      ? { ...buildUserPermissions(role), ...(existing.permissions || {}) }
      : buildUserPermissions(role),
    unitAccess: { ...(existing?.unitAccess || {}), [unit.id]: true },
    joinedAt: existing?.joinedAt || Date.now(),
    lastAccess: existing?.lastAccess || "Nunca acessou",
    lastAccessAt: existing?.lastAccessAt || 0
  };
  if (existing && !isDemoMode()) await saveUserToFirebase(employee);
  if (existing) Object.assign(existing, employee);
  else if (!currentData.users.some(item => item.id === uid)) currentData.users.unshift(employee);
  selectedRows.usuarios = uid;
  if (existing) await logUserAudit("USUARIO_EDITADO", employee, "Dados profissionais e permissões foram atualizados");
  closeEmployeeModal();
  render();
  showToast(existing ? "Funcionário atualizado." : "Funcionário criado e pronto para acessar.");
}

async function createUserFromPrompt() {
  if (!isDemoMode()) return openEmployeeModal();
  const name = window.prompt("Nome do funcionário", "");
  if (name === null) return;
  const email = window.prompt("E-mail", "");
  if (email === null) return;
  const role = window.prompt("Cargo", "Usuário comum");
  if (role === null) return;
  const unit = window.prompt("Unidade", currentData.units[0]?.nome || "Matriz");
  if (unit === null) return;

  const normalizedRole = String(role).trim() || "Usuário comum";
  const newUser = {
    id: slugify(email || name || `usuario_${Date.now()}`),
    name: String(name).trim() || "Novo usuário",
    email: String(email).trim(),
    role: normalizedRole,
    unit: String(unit).trim() || currentData.units[0]?.nome || "Matriz",
    active: true,
    lastAccess: "Agora",
    funcionario: normalizedRole !== "Usuário comum",
    horario: normalizedRole === "Cozinheiro" ? "18:00-06:00" : "07:00-17:00",
    plantao: normalizedRole === "Cozinheiro" ? "Plantão A" : "Plantão B",
    permissions: buildUserPermissions(normalizedRole)
  };

  currentData.users.unshift(newUser);
  selectedRows.usuarios = newUser.id;
  currentPage = "usuarios";
  window.location.hash = currentPage;
  if (currentEmpresaId !== "demo_empresa") {
    await saveUserToFirebase(newUser);
  }
  render();
  showToast("Usuário criado e incluído no painel.");
}

async function saveUserPermissions() {
  const user = currentData.users.find((item) => item.id === selectedRows.usuarios) || currentData.users[0];
  if (!user) return;

  const role = window.prompt("Cargo", user.role || "Usuário comum");
  if (role === null) return;
  const unit = window.prompt("Unidade", user.unit || currentData.units[0]?.nome || "Matriz");
  if (unit === null) return;

  const normalizedRole = String(role).trim() || user.role || "Usuário comum";
  user.role = normalizedRole;
  user.unit = String(unit).trim() || user.unit || currentData.units[0]?.nome || "Matriz";
  user.funcionario = normalizedRole !== "Usuário comum";
  user.horario = normalizedRole === "Cozinheiro" ? "18:00-06:00" : (user.horario || "07:00-17:00");
  user.plantao = normalizedRole === "Cozinheiro" ? "Plantão A" : (user.plantao || "Plantão B");
  user.permissions = buildUserPermissions(normalizedRole);

  if (currentEmpresaId !== "demo_empresa") {
    await saveUserToFirebase(user);
  }
  await logUserAudit("USUARIO_EDITADO", user, `Cargo alterado para ${user.role} e unidade para ${user.unit}`);
  render();
  showToast("Permissões do usuário atualizadas.");
}

async function saveUserDrawerPermissions() {
  const user = currentData.users.find((item) => item.id === selectedRows.usuarios) || currentData.users[0];
  if (!user) return;
  const currentUid = currentAuthUser()?.uid || "";
  const activeField = document.querySelector('[data-user-permission="active"]');
  const nextActive = activeField?.checked !== false;
  if (user.id === currentUid && !nextActive) throw new Error("Você não pode bloquear sua própria conta.");

  user.active = nextActive;
  user.ativo = nextActive;
  const nextPermissions = { ...(user.permissions || {}) };
  const creation = document.querySelector("[data-meal-request-create-mode]")?.value || "setor";
  if (creation === "setor") delete nextPermissions.solicitacoesRefeicaoCriar;
  else nextPermissions.solicitacoesRefeicaoCriar = creation === "permitir";
  userPermissionCatalog.filter(([key]) => key !== "solicitacoesRefeicaoCriar").forEach(([key]) => {
    nextPermissions[key] = document.querySelector(`[data-user-permission="${key}"]`)?.checked === true;
  });
  user.permissions = nextPermissions;
  user.unitAccess = {};
  document.querySelectorAll("[data-user-unit-access]").forEach((field) => {
    if (field.checked) user.unitAccess[field.dataset.userUnitAccess] = true;
  });
  if (user.unitId) user.unitAccess[user.unitId] = true;
  if (currentEmpresaId !== "demo_empresa") await saveUserToFirebase(user);
  await logUserAudit("USUARIO_EDITADO", user, "Permissões e configurações de acesso atualizadas");
  render();
  showToast("Permissões salvas.");
}

async function restoreRolePermissions() {
  const user = currentData.users.find((item) => item.id === selectedRows.usuarios) || currentData.users[0];
  if (!user) return;
  user.permissions = buildUserPermissions(user.role);
  if (currentEmpresaId !== "demo_empresa") await saveUserToFirebase(user);
  await logUserAudit("USUARIO_EDITADO", user, `Permissões restauradas conforme o cargo ${user.role}`);
  render();
  showToast("Permissões restauradas conforme o cargo.");
}

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#039;");
}

function initials(value) {
  return String(value || "AD")
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0])
    .join("")
    .toUpperCase() || "AD";
}

function slugify(value) {
  return normalizedSlug(value) || "item";
}

function normalizedSlug(value) {
  return String(value || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "_")
    .replace(/^_+|_+$/g, "");
}

// Small inline SVG icons used in exec-style KPIs and bottom nav
function svgIcon(name) {
  const icons = {
    orders: '<svg viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M3 3h18v2H3V3zM5 7h14l-1 11a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 7z" stroke="currentColor" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    stock: '<svg viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><rect x="3" y="3" width="18" height="6" rx="2" stroke="currentColor" stroke-width="1.2"/><rect x="3" y="13" width="18" height="8" rx="2" stroke="currentColor" stroke-width="1.2"/></svg>',
    cart: '<svg viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M6 6h15l-1.5 9h-11L6 6z" stroke="currentColor" stroke-width="1.2" stroke-linejoin="round"/><circle cx="10" cy="20" r="1" fill="currentColor"/><circle cx="18" cy="20" r="1" fill="currentColor"/></svg>',
    admin: '<svg viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M12 2a3 3 0 0 1 3 3v1a3 3 0 1 1-6 0V5a3 3 0 0 1 3-3z" stroke="currentColor" stroke-width="1.2"/><path d="M4 20a8 8 0 0 1 16 0" stroke="currentColor" stroke-width="1.2" stroke-linecap="round"/></svg>',
    home: '<svg viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><path d="M3 11.5L12 4l9 7.5" stroke="currentColor" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round"/><path d="M5 21V12h14v9" stroke="currentColor" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round"/></svg>'
  };
  return icons[name] || '';
}

function itemId(prefix, value, index) {
  return value?.id || value?.pedido || value?.nome || value?.name || value?.email || `${prefix}_${index}`;
}

function isSelected(page, id, index) {
  const fallback = `${page}_${index}`;
  return (selectedRows[page] || fallback) === String(id || fallback);
}

function actionName(label) {
  return slugify(label).replaceAll("_", "-");
}

function chip(status) {
  const normalized = String(status || "").toLowerCase();
  const cls = normalized.includes("bloque") || normalized.includes("crít") || normalized.includes("atras") || normalized.includes("erro")
    ? "danger"
    : normalized.includes("pend") || normalized.includes("aten") || normalized.includes("vencer") || normalized.includes("rascunho")
      ? "warn"
      : normalized.includes("normal") || normalized.includes("inativo")
        ? "neutral"
        : "";
  return `<span class="chip ${cls}">${escapeHtml(status)}</span>`;
}

function pageHead(page, actions = "") {
  const [title, subtitle] = pageTitles[page] || pageTitles.dashboard;
  return `
    <section class="page-head">
      <div>
        <h1>${title}</h1>
        ${subtitle ? `<p>${subtitle}</p>` : ""}
      </div>
      <div class="page-actions">${actions}</div>
    </section>
  `;
}

function kpi(icon, value, label, hint = "") {
  return `
    <article class="kpi-card">
      <span class="kpi-icon">${icon}</span>
      <div>
        <strong>${escapeHtml(value)}</strong>
        <small>${escapeHtml(label)}</small>
        ${hint ? `<em>${escapeHtml(hint)}</em>` : ""}
      </div>
    </article>
  `;
}

function kpiGrid(items) {
  return `<section class="kpi-grid">${items.map((item) => kpi(...item)).join("")}</section>`;
}

function panel(title, subtitle, body, extra = "") {
  return `
    <section class="panel">
      <div class="panel-head">
        <div>
          <h2>${escapeHtml(title)}</h2>
          ${subtitle ? `<span>${escapeHtml(subtitle)}</span>` : ""}
        </div>
        ${extra}
      </div>
      ${body}
    </section>
  `;
}

function emptyState(title, text) {
  return `<div class="empty-state"><strong>${escapeHtml(title)}</strong><p>${escapeHtml(text)}</p></div>`;
}

function table(headers, rows) {
  return `
    <div class="table-wrap">
      <table>
        <thead><tr>${headers.map((header) => `<th>${escapeHtml(header)}</th>`).join("")}</tr></thead>
        <tbody>${rows.join("")}</tbody>
      </table>
    </div>
  `;
}

function entity(name, subtitle, avatarText) {
  return `
    <div class="entity">
      <span class="avatar">${escapeHtml(avatarText || initials(name))}</span>
      <div>
        <strong>${escapeHtml(name)}</strong>
        <span>${escapeHtml(subtitle || "")}</span>
      </div>
    </div>
  `;
}

function render({automatic = false} = {}) {
  const user = currentAuthUser();
  if (user && !user.emailVerified && getQueryParam("demo") !== "1") {
    updateHeader();
    root.innerHTML = `<section class="card">
      <h1>Confirme seu e-mail</h1>
      <p>Envie um link para <strong>${escapeHtml(user.email || "")}</strong>. Depois de abrir o link, confirme aqui para entrar.</p>
      <button type="button" class="primary-button" data-email-verification="send">Enviar ou reenviar link</button>
      <button type="button" class="secondary-button" data-email-verification="check">Já confirmei</button>
      <p role="status" data-email-verification-message></p>
    </section>`;
    return;
  }
  if (!automatic) {
    realtimeEditorDirty = false;
    if (pendingRealtimeUpdate && !document.querySelector("[data-operational-modal], [data-employee-modal]")) {
      const apply = pendingRealtimeUpdate;
      pendingRealtimeUpdate = null;
      apply();
    }
  }
  if (!automatic) document.body.classList.remove("menu-open");
  document.body.classList.remove("exec-style");
  document.body.classList.toggle("dashboard-page", currentPage === "dashboard");
  document.body.classList.toggle("users-page", currentPage === "usuarios");
  document.body.classList.toggle("user-details-open", currentPage === "usuarios" && userDetailsOpen);
  document.body.classList.toggle("user-details-closed", currentPage === "usuarios" && userDetailsClosed);
  updateNav();
  updateHeader();

  const renderers = {
    dashboard: renderDashboard,
    analises: renderAnalises,
    cardapios: renderCardapios,
    producao: renderProducao,
    produtos: renderProdutos,
    pedidos: renderPedidos,
    entregas: renderEntregas,
    notas: renderNotas,
    percapita: renderPerCapita,
    destinos: renderDestinos,
    solicitacoes: renderMealRequests,
    censo: renderCensus,
    qualidade: renderQuality,
    financeiro: renderFinanceiro,
    clientes: renderClientes,
    relatorios: renderRelatorios,
    usuarios: renderUsuarios,
    unidades: renderUnidades,
    configuracoes: renderConfiguracoes,
    integracoes: renderIntegracoes
  };

  let pageContent = "";
  try {
    pageContent = pageAllowed(currentPage) ? (renderers[currentPage] || renderDashboard)()
      : emptyState("Acesso não autorizado", "Seu perfil não tem permissão para este módulo.");
  } catch (error) {
    console.error(`Falha ao renderizar ${currentPage}:`, error);
    pageContent = `<section class="data-status-banner error" role="alert"><div><strong>Não foi possível montar este painel.</strong><span>${escapeHtml(error?.message || "Erro de renderização")}</span></div><button class="secondary-button" type="button" data-action="recarregar-dados">Tentar novamente</button></section>`;
  }
  root.innerHTML = `${dataStatusBanner()}${pageContent}`;
  document.querySelectorAll("[data-page-link]").forEach(link => {
    link.hidden = !pageAllowed(link.dataset.pageLink);
  });
  const menuDemandDate = activeMenuDemandDate();
  if (stopRealtimeSubscription && menuDemandDate && menuDemandDate !== watchedMenuDemandDate) {
    const generation = realtimeGeneration;
    queueMicrotask(() => {
      if (generation === realtimeGeneration && activeMenuDemandDate() === menuDemandDate
          && menuDemandDate !== watchedMenuDemandDate) {
        void loadFirebaseData(currentAuthUser()).catch(error => showToast(error.message));
      }
    });
  }
  window.lucide?.createIcons({ attrs: { "stroke-width": 1.8 } });
  // attach bottom navigation handlers for the exec-style preview
  attachExecNavHandlers();
  if (!automatic) root.focus({ preventScroll: true });
  updateRealtimeHeader();
}

function dataStatusBanner() {
  if (isDemoMode() && !currentData.connectionError) return "";
  if (currentData.connectionError) {
    return `
      <section class="data-status-banner error" role="alert">
        <div><strong>Os dados reais não puderam ser carregados.</strong><span>${escapeHtml(currentData.connectionError)}</span></div>
        <button class="secondary-button" type="button" data-action="recarregar-dados">Tentar novamente</button>
      </section>
    `;
  }
  if (currentData.accessWarnings?.length) {
    return `
      <section class="data-status-banner warning" role="status">
        <div><strong>Dados carregados parcialmente</strong><span>Sem permissão para: ${escapeHtml(currentData.accessWarnings.join(", "))}. Publique as regras atualizadas para liberar esses módulos.</span></div>
        <button class="secondary-button" type="button" data-action="recarregar-dados">Verificar novamente</button>
      </section>
    `;
  }
  return `
    <section class="data-status-banner" role="status">
      <div><strong>Conectado ao Firebase</strong><span>As listas vazias indicam que ainda não existem registros para esta empresa.</span></div>
    </section>
  `;
}

function attachExecNavHandlers() {
  const nav = document.querySelector('.exec-bottom-nav');
  if (!nav) return;
  nav.querySelectorAll('a[data-page-link]').forEach((a) => {
    a.removeEventListener('click', execNavClickHandler);
    a.addEventListener('click', execNavClickHandler);
  });
}

function execNavClickHandler(e) {
  e.preventDefault();
  const page = e.currentTarget.dataset.pageLink;
  if (page) {
    currentPage = page;
    window.location.hash = page;
    render();
  }
}

function updateNav() {
  sideNav.querySelectorAll("a").forEach((link) => {
    link.hidden = !pageAllowed(link.dataset.page);
    link.classList.toggle("active", link.dataset.page === currentPage);
  });
  const planLabel = document.querySelector("#sidebarPlanName");
  if (planLabel) planLabel.textContent = currentData.plan ? `Plano ${currentData.plan}` : "Plano da empresa";
  const activeLink = sideNav.querySelector("a.active");
  requestAnimationFrame(() => activeLink?.scrollIntoView({ block: "nearest", inline: "nearest" }));
}

function pageAllowed(page) {
  if (isDemoMode()) return true;
  if (!MenuGestorAccess.active(currentAccessProfile)) return false;
  const keys = {cardapios:['cardapios'],producao:['producao'],produtos:['estoque'],pedidos:['compras'],
    entregas:['entregas'],notas:['financeiro'],percapita:['planejamentoSemanal'],destinos:['producao'],
    solicitacoes:['solicitacoesRefeicaoCriar','solicitacoesRefeicaoAprovar','solicitacoesRefeicaoAtender','solicitacoesRefeicaoGerenciar'],
    censo:['censoAlimentarAtender','censoAlimentarGerenciar'],qualidade:['qualidade'],financeiro:['financeiro'],
    clientes:['usuarios'],usuarios:['usuarios'],relatorios:['relatorios'],analises:['relatorios'],
    unidades:['configuracoes'],configuracoes:['configuracoes'],integracoes:['configuracoes']};
  return page === 'dashboard' || (keys[page] || []).some(key => MenuGestorAccess.allowed(currentAccessProfile,key));
}

function headerAlerts() {
  const alerts = [];
  const stock = pageAllowed("produtos") ? currentData.products.filter(productNeedsPurchase).length : 0;
  if (stock) alerts.push({ page: "produtos", label: "Itens de estoque que precisam de compra", count: stock });
  const open = ["PENDENTE_APROVACAO", "APROVADA", "EM_PREPARO"];
  const requests = pageAllowed("solicitacoes")
    ? currentData.mealRequests.filter((request) => open.includes(request.status)).length : 0;
  if (requests) alerts.push({ page: "solicitacoes", label: "Solicitações de refeição em aberto", count: requests });
  return alerts;
}

function updateHeader() {
  headerCompany.textContent = currentPage === "usuarios" ? "Usuários" : currentData.company;
  headerSource.textContent = currentPage === "usuarios" ? "" : currentData.sourceLabel;
  const badge = document.getElementById("headerAlertCount");
  if (badge) {
    const count = headerAlerts().reduce((total, alert) => total + alert.count, 0);
    badge.textContent = count;
    badge.classList.toggle("hidden", !count);
    document.getElementById("headerNotifications").setAttribute("aria-label",
      count ? `Notificações operacionais: ${count}` : "Notificações");
  }
}

function openHeaderDialog(kind) {
  const dialog = document.getElementById("headerDialog");
  const title = document.getElementById("headerDialogTitle");
  const content = document.getElementById("headerDialogContent");
  if (kind === "notifications") {
    title.textContent = "Notificações operacionais";
    const alerts = headerAlerts();
    content.innerHTML = alerts.length
      ? `<ul>${alerts.map(({ page, label, count }) => `<li><a href="#${page}">${label} (${count})</a></li>`).join("")}</ul>`
      : "<p>Você não tem pendências operacionais no painel.</p>";
  } else {
    title.textContent = "Ajuda";
    content.innerHTML = "<p>Use o menu para abrir os módulos disponíveis para seu perfil. Se um módulo estiver indisponível, confira suas permissões com o administrador da empresa.</p>"
      + "<p>Para atualizar os indicadores, abra o Dashboard e toque em Atualizar.</p>";
  }
  dialog.showModal();
}

document.getElementById("headerNotifications")?.addEventListener("click", () => openHeaderDialog("notifications"));
document.getElementById("headerHelp")?.addEventListener("click", () => openHeaderDialog("help"));
document.getElementById("headerDialogContent")?.addEventListener("click", (event) => {
  if (event.target.closest("a")) document.getElementById("headerDialog").close();
});

function menuId(item, index = 0) {
  return item?.id || `${item?.dataIso || item?.data || "menu"}_${slugify(item?.turno || "turno")}_${index}`;
}

function normalizeTurno(value) {
  const text = String(value || "").trim().toUpperCase();
  if (text.includes("ALMO") || text.includes("TARDE")) return "TARDE";
  if (text.includes("JANT") || text.includes("NOITE")) return "NOITE";
  return text || "TARDE";
}

function normalizeHorario(value) {
  const label = slugify(value);
  if (/^(?:5x2|0?7_17|0?7_00_17_00)$/.test(label)) return "07:00-17:00";
  if (/^(?:noite|noturno|18_0?6|18_00_0?6_00)$/.test(label)) return "18:00-06:00";
  if (/^(?:manha|diurno|0?6_18|0?6_00_18_00)$/.test(label) || !String(value || "").trim()) return "06:00-18:00";
  return "";
}

function normalizePlantao(value) {
  return slugify(value).match(/^(?:plantao_)?([ab])$/)?.[1].toUpperCase() || "";
}

function plantaoOnDate(date, reference) {
  const plantao = normalizePlantao(reference?.plantao);
  const referenceDate = parsePtDate(reference?.data);
  if (plantao && !Number.isNaN(referenceDate.getTime())) {
    const dayNumber = (value) => Date.UTC(value.getFullYear(), value.getMonth(), value.getDate()) / 86_400_000;
    return (dayNumber(date) - dayNumber(referenceDate)) % 2 === 0 ? plantao : (plantao === "A" ? "B" : "A");
  }
  const weekday = date.getDay();
  return weekday === 0 ? "" : (weekday % 2 ? "A" : "B");
}

function parsePtDate(value) {
  const text = String(value || "");
  if (/^\d{4}-\d{2}-\d{2}$/.test(text)) return new Date(`${text}T00:00:00`);
  const match = text.match(/^(\d{2})\/(\d{2})\/(\d{4})$/);
  if (match) return new Date(`${match[3]}-${match[2]}-${match[1]}T00:00:00`);
  return new Date(text);
}

function formatDatePt(value) {
  if (!value) return "A definir";
  const date = parsePtDate(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return date.toLocaleDateString("pt-BR");
}

function dateIso(value) {
  if (!value) return "";
  const date = value instanceof Date ? value : parsePtDate(value);
  if (!date || Number.isNaN(date.getTime())) return "";
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function isMenuInSevenDayWindow(menu) {
  const date = parsePtDate(menu?.dataIso || menu?.data);
  if (Number.isNaN(date.getTime())) return true;
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  const limit = new Date(today);
  limit.setDate(limit.getDate() + 7);
  return date >= today && date <= limit;
}

function canUserSeeMenu(userData, menu) {
  if (!userData?.active || userData.deleted || userData.funcionario === false
      || ["Usuário", "Usuário comum"].includes(userData.role)) return false;
  const gestor = ["Gerente", "Administrador"].includes(userData.role);
  const unit = menu?.unidadeId;
  if (!gestor && unit && unit !== "todas"
      && unit !== userData.unitId && unit !== userData.unidadeId && userData.unitAccess?.[unit] !== true) return false;
  if (!gestor && !unit && menu?.unidadeNome && menu.unidadeNome !== "Todas" && menu.unidadeNome !== userData.unit) return false;

  const turno = normalizeTurno(menu?.turno);
  if (gestor) return isMenuInSevenDayWindow(menu);
  if (!userData.horario) return false;
  const horario = normalizeHorario(userData.horario);
  const turnoOk = (horario === "18:00-06:00" && turno === "NOITE")
    || ((horario === "06:00-18:00" || horario === "07:00-17:00") && turno === "TARDE");
  if (!turnoOk) return false;

  const date = parsePtDate(menu?.dataIso || menu?.data);
  if (Number.isNaN(date.getTime()) || !isMenuInSevenDayWindow(menu)) return false;
  if (horario === "07:00-17:00") return date.getDay() >= 1 && date.getDay() <= 5;

  const plantao = normalizePlantao(userData.plantao);
  return !plantao || plantao === plantaoOnDate(date, currentData.settings?.plantaoReferencia);
}

function getFilteredMenus() {
  const filters = dashboardFilters.cardapios;
  const search = String(filters.busca || "").trim().toLowerCase();
  return currentData.menus.filter((menu) => {
    if (filters.unidade !== "todas" && menu.unidadeId && menu.unidadeId !== filters.unidade) return false;
    if (filters.turno !== "todos" && normalizeTurno(menu.turno) !== normalizeTurno(filters.turno)) return false;
    if (filters.status !== "todos" && menu.status !== filters.status) return false;
    if (filters.cargo !== "todos" && !getMenuReach(menu).users.some((userData) => userData.role === filters.cargo)) return false;
    if (search && ![menu.data, menu.unidadeNome, menu.turno, menu.prato, menu.proteinaPaciente, menu.guarnicao, menu.guarnicaoPaciente, menu.salada, menu.sobremesaLocal, menu.sobremesaJacira].join(" ").toLowerCase().includes(search)) return false;
    return true;
  });
}

function getMenuReach(menu) {
  if (!menu) return { users: [] };
  const filters = dashboardFilters.cardapios;
  const users = currentData.users.filter((userData) => {
    const unitId = userData.unitId || userData.unidadeId;
    if (filters.unidade !== "todas" && unitId && unitId !== filters.unidade
        && userData.unitAccess?.[filters.unidade] !== true) return false;
    if (filters.unidade !== "todas" && !unitId) {
      const unit = currentData.units.find((item) => item.id === filters.unidade);
      if (unit && userData.unit !== unit.nome) return false;
    }
    if (filters.cargo !== "todos" && userData.role !== filters.cargo) return false;
    return userData.permissions?.notificacoes !== false
      && userData.permissions?.cardapios !== false && canUserSeeMenu(userData, menu);
  });
  return { users };
}

function daysUntil(value) {
  if (!value) return Number.POSITIVE_INFINITY;
  const date = parsePtDate(value);
  if (Number.isNaN(date.getTime())) return Number.POSITIVE_INFINITY;
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  return Math.floor((date.getTime() - today.getTime()) / 86400000);
}

function productStatus(product) {
  const raw = String(product?.status || "").toUpperCase();
  if (raw === "FALTANDO" || raw === "PARCIAL") return raw;
  const validade = daysUntil(product?.validade);
  if (validade < 0) return "VENCIDO";
  if (validade <= 7) return "VENCENDO";
  const estoque = product?.estoqueNumero ?? parseNumber(product?.estoque);
  const minimo = product?.minimoNumero ?? parseNumber(product?.minimo);
  if (minimo > 0 && estoque < minimo) return "BAIXO";
  return "DISPONIVEL";
}

function productStatusLabel(status) {
  const map = {
    DISPONIVEL: "Disponível",
    FALTANDO: "Faltando",
    PARCIAL: "Parcial",
    BAIXO: "Baixo",
    VENCENDO: "Vencendo",
    VENCIDO: "Vencido"
  };
  return map[status] || status || "Disponível";
}

function productNeedsPurchase(product) {
  return ["FALTANDO", "PARCIAL", "BAIXO", "VENCENDO", "VENCIDO"].includes(productStatus(product));
}

function purchaseSuggestion(product) {
  const status = productStatus(product);
  const estoque = product?.estoqueNumero ?? parseNumber(product?.estoque);
  const minimo = product?.minimoNumero ?? parseNumber(product?.minimo);
  const unidade = product?.unidade || "";
  if (status === "BAIXO" && minimo > 0) return `repor ${Math.max(minimo - estoque, 0).toLocaleString("pt-BR")} ${unidade}`.trim();
  if (status === "FALTANDO") return minimo > 0 ? `repor ${minimo.toLocaleString("pt-BR")} ${unidade}`.trim() : "repor estoque";
  if (status === "PARCIAL") return minimo > 0 ? `completar até ${minimo.toLocaleString("pt-BR")} ${unidade}`.trim() : "verificar compra";
  if (status === "VENCENDO") return "avaliar validade";
  if (status === "VENCIDO") return "substituir item";
  return "sem compra";
}

function productId(item, index = 0) {
  return item?.id || `${slugify(item?.nome || "produto")}_${index}`;
}

function currentAdminLabel() {
  try {
    return firebase.auth().currentUser?.email?.split("@")[0] || "Admin";
  } catch (error) {
    return "Admin";
  }
}

function parseNumber(value) {
  if (typeof value === "number") return value;
  if (typeof value === "string") {
    const normalized = value.replace(/[^0-9,.-]/g, "").replace(/\./g, "").replace(",", ".");
    const parsed = Number(normalized);
    return Number.isFinite(parsed) ? parsed : 0;
  }
  return 0;
}

function getFilteredProducts() {
  const filters = dashboardFilters.produtos;
  const search = filters.busca.trim().toLocaleLowerCase("pt-BR");
  return currentData.products.filter((product) => {
    if (filters.unidade !== "todas" && product.unidadeId && product.unidadeId !== filters.unidade) return false;
    if (filters.unidade !== "todas" && !product.unidadeId) {
      const unit = currentData.units.find((item) => item.id === filters.unidade);
      if (unit && product.unidadeNome !== unit.nome) return false;
    }
    if (filters.categoria !== "todas" && product.categoria !== filters.categoria) return false;
    if (filters.status !== "todos" && productStatus(product) !== filters.status) return false;
    if (search) {
      const fields = [product.nome, product.categoria, product.unidadeNome, product.estoque, product.minimo,
        product.validade ? formatDatePt(product.validade) : "", productStatusLabel(productStatus(product)), purchaseSuggestion(product)];
      return fields.join(" ").toLocaleLowerCase("pt-BR").includes(search);
    }
    return true;
  });
}

function menuField(menu, key, fallback = "") {
  return menu?.[key] || fallback;
}

function formatEstimate(value) {
  return Number.isFinite(Number(value)) ? `${Number(value).toFixed(2).replace(".", ",")} kg` : "--";
}

function menuPlannerForm(menu) {
  const canShare = isDemoMode() || MenuGestorAccess.manager(currentAccessProfile);
  const units = canShare ? currentData.units
    : currentData.units.filter(unit => MenuGestorAccess.unitAllowed(currentAccessProfile, unit.id));
  const unitOptions = units.map((unit) => `
    <option value="${escapeHtml(unit.id)}" ${menu?.unidadeId === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>
  `).join("");
  const perCapitaRows = currentData.perCapitas.filter((item) => item.ativo !== false).slice(0, 6).map((item) => `
    <li><strong>${escapeHtml(item.item)}</strong> · ${escapeHtml(item.preparo)} · ${escapeHtml(item.valor)} ${escapeHtml(item.publico || "Todos")}</li>
  `).join("");
  const statusOptions = ["Rascunho", "A vencer", "Alteração", "Aprovado"].map((status) => `
    <option value="${escapeHtml(status)}" ${menu?.status === status ? "selected" : ""} ${status === "Aprovado" ? "disabled" : ""}>${escapeHtml(status)}</option>
  `).join("");
  const sheetOptions = currentData.technicalSheets.map((sheet) => `<option value="${escapeHtml(sheet.id)}" ${menu?.fichaTecnicaId === sheet.id || (!menu?.fichaTecnicaId && slugify(menu?.prato) === slugify(sheet.nome)) ? "selected" : ""}>${escapeHtml(sheet.nome)} · ${currencyPt(sheet.custoPorcao)}/porção</option>`).join("");
  return `
    <form class="planner-form" data-menu-form>
      <label>Data
        <input name="dataIso" type="date" value="${escapeHtml(menuField(menu, "dataIso", dateIsoFromToday(0)))}">
      </label>
      <label>Unidade
        <select name="unidadeId">${canShare ? '<option value="">Todas as unidades</option>' : ""}${unitOptions}</select>
      </label>
      <label>Refeição
        <select name="turno">
          ${["Almoço", "Jantar"].map((turno) => `<option value="${turno}" ${menu?.turno === turno ? "selected" : ""}>${turno}</option>`).join("")}
        </select>
      </label>
      <label>Status
        <select name="status">${statusOptions}</select>
      </label>
      <label>Ficha técnica vinculada
        <select name="fichaTecnicaId"><option value="">Sem ficha vinculada</option>${sheetOptions}</select>
      </label>
      <label>Alergênicos do cardápio
        <input name="alergenicos" value="${escapeHtml(Array.isArray(menu?.alergenicos) ? menu.alergenicos.join(", ") : menuField(menu, "alergenicos"))}" placeholder="Ex.: Glúten, leite, ovos">
      </label>
      <label>Proteína colaborador
        <input name="prato" value="${escapeHtml(menuField(menu, "prato"))}">
      </label>
      <label>Proteína paciente
        <input name="proteinaPaciente" value="${escapeHtml(menuField(menu, "proteinaPaciente", menuField(menu, "prato")))}">
      </label>
      <label>Guarnição colaborador
        <input name="guarnicao" value="${escapeHtml(menuField(menu, "guarnicao"))}">
      </label>
      <label>Guarnição paciente
        <input name="guarnicaoPaciente" value="${escapeHtml(menuField(menu, "guarnicaoPaciente", menuField(menu, "guarnicao")))}">
      </label>
      <label>Salada
        <input name="salada" value="${escapeHtml(menuField(menu, "salada"))}">
      </label>
      <label>Sobremesa local
        <input name="sobremesaLocal" value="${escapeHtml(menuField(menu, "sobremesaLocal"))}">
      </label>
      <label>Sobremesa Jacira/transporte
        <input name="sobremesaJacira" value="${escapeHtml(menuField(menu, "sobremesaJacira"))}">
      </label>
      <label>Observações
        <input name="observacao" value="${escapeHtml(menuField(menu, "observacao"))}">
      </label>
      <div class="planner-actions">
        <button class="primary-button" type="button" data-action="salvar-cardapio">Salvar planejamento</button>
        <button class="secondary-button" type="button" data-action="aplicar-rotativo">Aplicar rotativo</button>
      </div>
      <div class="planner-percapita">
        <h4>Regras de per capita aplicáveis</h4>
        <ul>${perCapitaRows || '<li>Nenhuma regra cadastrada ainda.</li>'}</ul>
      </div>
    </form>
  `;
}

function overviewCard(page, icon, title, value, subtitle, lines) {
  if (!pageAllowed(page)) return "";
  return `
    <article class="overview-card">
      <div class="overview-head">
        <span>${escapeHtml(icon)}</span>
        <button type="button" data-page-link="${escapeHtml(page)}">Abrir</button>
      </div>
      <strong>${escapeHtml(value)}</strong>
      <h3>${escapeHtml(title)}</h3>
      <p>${escapeHtml(subtitle)}</p>
      <div class="overview-lines">
        ${lines.map(([label, detail]) => `
          <div>
            <span>${escapeHtml(label)}</span>
            <b>${escapeHtml(detail)}</b>
          </div>
        `).join("")}
      </div>
    </article>
  `;
}

function dashboardRecordUnitFields(record) {
  const candidates = [record?.unidadeId, record?.unitId, record?.unidadeNome, record?.unitName, record?.setor]
    .filter(Boolean)
    .map((value) => slugify(value));
  [record?.unidade, record?.unit, record?.destino].filter(Boolean).forEach((value) => {
    const normalized = slugify(value);
    const isKnownUnit = currentData.units.some((unit) => normalized === slugify(unit.id) || normalized === slugify(unit.nome));
    if (isKnownUnit) candidates.push(normalized);
  });
  return candidates;
}

function dashboardMatchesUnit(record, unit) {
  if (!unit) return true;
  const candidates = dashboardRecordUnitFields(record);
  if (!candidates.length) return unit.id === currentData.units[0]?.id;
  return candidates.includes(slugify(unit.id)) || candidates.includes(slugify(unit.nome));
}

function dashboardDateIso(record) {
  const date = analyticsDate(record);
  return date && !Number.isNaN(date.getTime()) ? dateIso(date) : "";
}

function dashboardUnitMetrics(unit) {
  const today = dateIsoFromToday(0);
  const reservations = currentData.reservations.filter((item) => dashboardMatchesUnit(item, unit)
    && dashboardDateIso(item) === today
    && String(item.statusReserva || item.status || "ATIVA").toUpperCase() !== "CANCELADA");
  const production = currentData.productionPlans
    .filter((item) => dashboardMatchesUnit(item, unit) && dashboardDateIso(item) === today)
    .reduce((sum, item) => sum + Number(item.quantidade || item.total || 0), 0);
  const stockAlerts = currentData.products.filter((item) => dashboardMatchesUnit(item, unit) && productNeedsPurchase(item)).length;
  const openOrders = currentData.orders.filter((item) => {
    const status = slugify(item.status || "");
    return dashboardMatchesUnit(item, unit) && !status.includes("entreg") && !status.includes("reprov") && !status.includes("cancel");
  }).length;
  const delayedDeliveries = currentData.deliveries.filter((item) => dashboardMatchesUnit(item, unit) && slugify(item.status || "").includes("atras")).length;
  const pendingMenus = currentData.menus.filter((item) => dashboardMatchesUnit(item, unit) && item.status !== "Aprovado").length;
  const activeUsers = currentData.users.filter((item) => dashboardMatchesUnit(item, unit) && item.active).length;
  const ratings = currentData.evaluations
    .filter((item) => dashboardMatchesUnit(item, unit))
    .map((item) => analyticsRatingValue(item.nivel || item.rating || item.avaliacao))
    .filter(Boolean);
  const satisfaction = ratings.length
    ? Math.round(ratings.reduce((sum, value) => sum + value, 0) / ratings.length * 20)
    : 0;
  const blocked = slugify(unit.status || "").includes("bloque");
  const penalty = Math.min(stockAlerts * 10, 30)
    + Math.min(openOrders * 5, 20)
    + Math.min(delayedDeliveries * 12, 24)
    + Math.min(pendingMenus * 4, 12)
    + (satisfaction && satisfaction < 80 ? Math.min(Math.round((80 - satisfaction) / 2), 10) : 0);
  const score = blocked ? Math.min(35, Math.max(0, 100 - penalty)) : Math.max(0, 100 - penalty);
  const status = blocked ? "Bloqueada" : score < 70 ? "Crítica" : score < 85 ? "Atenção" : "Operacional";
  const issueCount = stockAlerts + openOrders + delayedDeliveries + pendingMenus;
  const mainIssue = delayedDeliveries ? `${delayedDeliveries} entrega(s) atrasada(s)`
    : stockAlerts ? `${stockAlerts} item(ns) de estoque`
      : openOrders ? `${openOrders} pedido(s) em aberto`
        : pendingMenus ? `${pendingMenus} cardápio(s) para revisar`
          : "Operação sem pendências";
  return { unit, reservations: reservations.length, production, stockAlerts, openOrders, delayedDeliveries, pendingMenus, activeUsers, satisfaction, ratings: ratings.length, score, status, issueCount, mainIssue };
}

function unitHealthChart(metrics) {
  return `
    <div class="unit-status-chart">
      ${metrics.map((metric) => `
          <div class="unit-status-row">
            <div>
              <strong>${escapeHtml(metric.unit.nome)}</strong>
              <span>${escapeHtml(metric.mainIssue)}</span>
            </div>
            <div class="unit-bar ${analyticsScoreTone(metric.score)}" aria-label="${escapeHtml(metric.unit.nome)} ${metric.score}%">
              <span style="--w:${metric.score}%"></span>
            </div>
            <b>${metric.score}%</b>
          </div>
        `).join("")}
    </div>
  `;
}

function satisfactionChart(metrics) {
  return `
    <div class="satisfaction-chart">
      ${metrics.map((metric) => `
          <div class="satisfaction-item">
            <span class="satisfaction-ring" style="--p:${metric.satisfaction * 3.6}deg" data-score="${metric.satisfaction}%"></span>
            <div>
              <strong>${escapeHtml(metric.unit.nome)}</strong>
              <p class="muted">${metric.ratings ? `${metric.satisfaction >= 90 ? "Excelente" : metric.satisfaction >= 80 ? "Boa" : "Acompanhar"} · ${metric.ratings} avaliação(ões)` : "Sem avaliações"}</p>
            </div>
          </div>
        `).join("")}
    </div>
  `;
}

function renderDashboard() {
  const today = dateIsoFromToday(0);
  const selectedUnitId = dashboardFilters.dashboard.unidade;
  const selectedUnit = selectedUnitId === "todas" ? null : currentData.units.find((unit) => unit.id === selectedUnitId);
  const allMetrics = currentData.units.map(dashboardUnitMetrics);
  const visibleMetrics = selectedUnit ? allMetrics.filter((item) => item.unit.id === selectedUnit.id) : allMetrics;
  const inScope = (items) => selectedUnit ? items.filter((item) => dashboardMatchesUnit(item, selectedUnit)) : items;
  const reservasHoje = visibleMetrics.reduce((sum, item) => sum + item.reservations, 0);
  const producaoHoje = visibleMetrics.reduce((sum, item) => sum + item.production, 0);
  const usuariosCount = visibleMetrics.reduce((sum, item) => sum + item.activeUsers, 0);
  const estoqueAlert = visibleMetrics.reduce((sum, item) => sum + item.stockAlerts, 0);
  const pendingOrders = visibleMetrics.reduce((sum, item) => sum + item.openOrders, 0);
  const delayedDeliveries = visibleMetrics.reduce((sum, item) => sum + item.delayedDeliveries, 0);
  const pendingMenus = visibleMetrics.reduce((sum, item) => sum + item.pendingMenus, 0);
  const cardapiosAtivos = inScope(currentData.menus).filter((item) => item.status === "Aprovado").length;
  const todayMenus = inScope(currentData.menus).filter((item) => dashboardDateIso(item) === today);
  const activeDestinations = currentData.destinations.filter((item) => item.ativo).length;
  const invoicePending = currentData.invoices.filter((item) => slugify(item.status || "").includes("pend") || slugify(item.oc || "") === "criar").length;
  const reservationDays = Array.from({ length: 7 }, (_, index) => {
    const day = new Date();
    day.setHours(0, 0, 0, 0);
    day.setDate(day.getDate() - (6 - index));
    const iso = dateIso(day);
    const label = day.toLocaleDateString("pt-BR", { weekday: "short" }).replace(".", "");
    const count = inScope(currentData.reservations).filter((item) => dashboardDateIso(item) === iso && String(item.statusReserva || item.status || "ATIVA").toUpperCase() !== "CANCELADA").length;
    return [label, count];
  });
  const unitOptions = [`<option value="todas">Todas as unidades</option>`, ...currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${selectedUnitId === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`)].join("");
  const unitCards = visibleMetrics.map((metric) => `
    <article class="dashboard-unit-card ${analyticsScoreTone(metric.score)}">
      <div class="dashboard-unit-head">
        <div><span class="avatar">${escapeHtml(initials(metric.unit.nome))}</span><div><h3>${escapeHtml(metric.unit.nome)}</h3><p>${escapeHtml(metric.unit.cidade || metric.unit.tipo || "Unidade")}</p></div></div>
        ${chip(metric.status)}
      </div>
      <div class="dashboard-unit-score"><strong>${metric.score}%</strong><span>saúde operacional</span></div>
      <div class="dashboard-unit-stats">
        <div><strong>${metric.production}</strong><span>refeições</span></div>
        <div><strong>${metric.reservations}</strong><span>reservas</span></div>
        <div><strong>${metric.activeUsers}</strong><span>usuários</span></div>
        <div><strong>${metric.issueCount}</strong><span>pendências</span></div>
      </div>
      <button class="dashboard-unit-link" type="button" data-open-unit="${escapeHtml(metric.unit.id)}">Ver detalhes <i data-lucide="arrow-right"></i></button>
    </article>
  `).join("");
  const priorities = [
    delayedDeliveries && ["entregas", "triangle-alert", "Entregas atrasadas", `${delayedDeliveries} item(ns) fora do prazo`, "Urgente"],
    estoqueAlert && ["produtos", "package-search", "Estoque em atenção", `${estoqueAlert} item(ns) precisam de reposição`, "Estoque"],
    pendingMenus && ["cardapios", "clipboard-check", "Cardápios para revisar", `${pendingMenus} planejamento(s) não publicado(s)`, "Hoje"],
    pendingOrders && ["pedidos", "shopping-cart", "Pedidos em aberto", `${pendingOrders} compra(s) aguardam andamento`, "Compras"],
    invoicePending && ["notas", "receipt-text", "Notas pendentes", `${invoicePending} documento(s) exigem conferência`, "Fiscal"]
  ].filter(Boolean);
  const priorityHtml = priorities.length ? `<div class="dashboard-priority-list">${priorities.map(([page, icon, title, detail, meta]) => `
    <button type="button" class="dashboard-priority" data-page-link="${page}">
      <i data-lucide="${icon}"></i><span><strong>${escapeHtml(title)}</strong><small>${escapeHtml(detail)}</small></span><b>${escapeHtml(meta)}</b><i data-lucide="chevron-right"></i>
    </button>
  `).join("")}</div>` : emptyState("Operação em dia", "Nenhuma prioridade foi identificada nos dados atuais.");
  const menuSummary = todayMenus.length ? todayMenus.map((menu) => `<div><strong>${escapeHtml(menu.turno || "Refeição")}</strong><span>${escapeHtml(menu.prato || "Cardápio ainda sem prato principal")}</span></div>`).join("") : `<div><strong>Sem cardápio publicado</strong><span>Planeje as refeições do dia para liberar a produção.</span></div>`;

  return `
    ${pageHead("dashboard", `<button class="secondary-button" type="button" data-action="dashboard-refresh"><i data-lucide="refresh-cw"></i> Atualizar</button><button class="primary-button" type="button" data-page-link="analises"><i data-lucide="chart-no-axes-combined"></i> Ver análises</button>`)}
    <section class="dashboard-controlbar">
      <label><span>Visão por unidade</span><select data-filter-page="dashboard" data-filter-key="unidade">${unitOptions}</select></label>
      <div class="dashboard-source ${currentData.sourceLabel?.toLowerCase().includes("firebase") ? "live" : ""}"><span></span><div><strong>${escapeHtml(currentData.sourceLabel || "Dados locais")}</strong><small>Indicadores recalculados agora</small></div></div>
      <div class="dashboard-quick-actions">
        <button type="button" data-action="dashboard-novo-cardapio"><i data-lucide="calendar-plus"></i><span>Planejar cardápio</span></button>
        <button type="button" data-action="dashboard-nova-producao"><i data-lucide="cooking-pot"></i><span>Registrar produção</span></button>
        <button type="button" data-action="dashboard-nova-entrega"><i data-lucide="package-check"></i><span>Conferir entrega</span></button>
        <button type="button" data-action="dashboard-nova-nota"><i data-lucide="file-plus-2"></i><span>Lançar nota</span></button>
      </div>
    </section>
    ${kpiGrid([
      ["▣", producaoHoje, "refeições planejadas", `${reservasHoje} reservas hoje`],
      ["▤", cardapiosAtivos, "cardápios aprovados", `${todayMenus.length} refeições hoje`],
      ["◎", usuariosCount, "usuários ativos", `${visibleMetrics.length} unidade(s) na visão`],
      ["!", estoqueAlert + pendingOrders + delayedDeliveries, "pendências operacionais", `${delayedDeliveries} atrasadas · ${estoqueAlert} de estoque`]
    ])}
    ${panel("Situação das unidades", "Indicadores calculados com estoque, pedidos, entregas, cardápios e satisfação", `<div class="dashboard-unit-grid">${unitCards || emptyState("Nenhuma unidade cadastrada", "Cadastre uma unidade para iniciar o acompanhamento.")}</div>`)}
    <section class="dashboard-insight-grid">
      ${panel("Saúde operacional", "Pontuação baseada nas pendências reais de cada unidade", unitHealthChart(visibleMetrics))}
      ${panel("Satisfação dos usuários", "Avaliações registradas por unidade", satisfactionChart(visibleMetrics))}
    </section>
    <section class="dashboard-work-grid">
      ${panel("Operação de hoje", "Cardápio, demanda e produção no mesmo lugar", `<div class="today-operation"><div class="today-menu-list">${menuSummary}</div><div class="today-operation-stats"><div><i data-lucide="cooking-pot"></i><strong>${producaoHoje}</strong><span>refeições planejadas</span></div><div><i data-lucide="map-pin"></i><strong>${activeDestinations}</strong><span>destinos ativos</span></div><div><i data-lucide="users"></i><strong>${reservasHoje}</strong><span>reservas confirmadas</span></div></div><div class="dashboard-demand-chart"><h3>Reservas nos últimos 7 dias</h3>${barChart(reservationDays.map(([label]) => label), reservationDays.map(([, value]) => value))}</div></div>`)}
      ${panel("Prioridades", "Acesse diretamente o ponto que exige decisão", priorityHtml)}
    </section>
    <section class="overview-grid dashboard-overview-bottom">
      ${overviewCard("cardapios", "▤", "Cardápios", `${cardapiosAtivos} aprovados`, "Planejamento e rotatividade", [["Hoje", `${todayMenus.length} refeições`], ["Revisar", `${pendingMenus} pendentes`]])}
      ${overviewCard("producao", "◫", "Produção", `${producaoHoje} refeições`, "Separação local e transporte", [["Destinos", `${activeDestinations} ativos`], ["Reservas", `${reservasHoje} hoje`]])}
      ${overviewCard("produtos", "□", "Estoque", `${estoqueAlert} alertas`, "Saldos, mínimos e validade", [["Produtos", `${inScope(currentData.products).length} cadastrados`], ["Reposição", `${estoqueAlert} itens`]])}
      ${overviewCard("pedidos", "⇄", "Compras e entregas", `${pendingOrders} abertas`, "Acompanhe fornecedores e prazos", [["Atrasadas", `${delayedDeliveries}`], ["Entregas", `${currentData.deliveries.length} registros`]])}
      ${overviewCard("usuarios", "◎", "Equipe", `${usuariosCount} ativos`, "Acessos, bloqueios e atividades", [["Unidades", `${visibleMetrics.length}`], ["Cadastrados", `${inScope(currentData.users).length}`]])}
      ${overviewCard("qualidade", "✓", "Qualidade e custos", `${currentData.qualityAudits.filter((item) => item.status !== "Concluída").length} planos abertos`, "Fichas, desperdício e auditorias", [["Fichas", `${currentData.technicalSheets.length}`], ["Medições", `${currentData.wasteRecords.length}`]])}
      ${overviewCard("notas", "$", "Financeiro e notas", `${invoicePending} pendentes`, "Documentos, OCs e vencimentos", [["Notas", `${currentData.invoices.length}`], ["Plano", currentData.plan || "Não informado"]])}
    </section>
  `;
}

function analyticsRatingValue(value) {
  const normalized = String(value || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase();
  if (normalized.includes("otimo") || normalized.includes("excelente")) return 5;
  if (normalized.includes("bom")) return 4;
  if (normalized.includes("regular")) return 3;
  if (normalized.includes("ruim") && !normalized.includes("pessimo")) return 2;
  if (normalized.includes("pessimo")) return 1;
  return 0;
}

function analyticsDate(record) {
  const raw = record?.data || record?.dataIso || record?.timestamp || record?.timestampReserva
    || record?.dataServico || record?.criadoEm || record?.recebimento || record?.dataEntrega
    || record?.entrega || record?.vencimento;
  if (typeof raw === "number") return new Date(raw);
  return parsePtDate(raw);
}

function analyticsInPeriod(record, days) {
  const date = analyticsDate(record);
  if (!date || Number.isNaN(date.getTime())) return true;
  const limit = new Date();
  limit.setHours(23, 59, 59, 999);
  const start = new Date(limit);
  start.setDate(start.getDate() - Math.max(1, Number(days || 30)));
  return date >= start && date <= limit;
}

function analyticsMatchesUnit(record, unit) {
  return dashboardMatchesUnit(record, unit);
}

function analyticsCurrency(value) {
  return Number(value || 0).toLocaleString("pt-BR", { style: "currency", currency: "BRL", maximumFractionDigits: 0 });
}

function currencyPt(value, decimals = 2) {
  return Number(value || 0).toLocaleString("pt-BR", {
    style: "currency",
    currency: "BRL",
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals
  });
}

function recordStatus(record, fallback = "Não informado") {
  return record?.status || record?.situacao || record?.statusPagamento || fallback;
}

function analyticsNumber(value) {
  return Number(value || 0).toLocaleString("pt-BR");
}

function analyticsScoreTone(score) {
  if (score >= 85) return "good";
  if (score >= 70) return "watch";
  return "risk";
}

function analyticsAppRatingValue(value) {
  const normalized = slugify(value || "");
  if (normalized.includes("otimo") || normalized.includes("excelente")) return 4;
  if (normalized.includes("bom")) return 3;
  if (normalized.includes("regular")) return 2;
  if (normalized.includes("ruim") || normalized.includes("pessimo")) return 1;
  return 0;
}

function analyticsRatingLabel(value) {
  const rating = analyticsAppRatingValue(value);
  return rating === 4 ? "Ótimo" : rating === 3 ? "Bom" : rating === 2 ? "Regular" : rating === 1 ? "Ruim" : "Não informado";
}

function analyticsChoiceLabel(record) {
  const raw = record?.escolha || record?.escolhaPrato || record?.pratoEscolhido || record?.opcao || "";
  const normalized = slugify(raw);
  if (normalized.includes("ovo")) return "Ovo";
  if (normalized.includes("principal") || normalized.includes("prato")) return "Prato principal";
  return raw ? String(raw) : "Outra opção";
}

function analyticsScheduleLabel(record) {
  const normalized = slugify(record?.horario || record?.turno || record?.periodo || "");
  if (normalized.includes("noite") || normalized.includes("janta") || normalized.includes("18-00") || normalized.includes("18h")) return "NOITE";
  if (normalized.includes("5x2")) return "5X2";
  if (normalized.includes("manha") || normalized.includes("almoco") || normalized.includes("07-00") || normalized.includes("06-00")) return "MANHÃ";
  return "OUTROS";
}

function analyticsGroupLabel(record) {
  return record?.setor || record?.unidadeNome || record?.nomeUnidade || record?.unidade || record?.unit || "Sem unidade";
}

function analyticsAverageEntries(records, labelForRecord) {
  const totals = new Map();
  records.forEach((record) => {
    const rating = analyticsAppRatingValue(record.nivel || record.rating || record.avaliacao);
    if (!rating) return;
    const label = labelForRecord(record);
    const current = totals.get(label) || { sum: 0, count: 0 };
    current.sum += rating;
    current.count += 1;
    totals.set(label, current);
  });
  return Array.from(totals.entries())
    .map(([label, value]) => ({ label, average: value.sum / value.count, count: value.count }))
    .sort((a, b) => b.average - a.average);
}

function calculateAnalytics(unitId = "todas", period = "30") {
  const unit = unitId === "todas" ? null : currentData.units.find((item) => item.id === unitId);
  const inScope = (items) => (items || []).filter((item) => analyticsMatchesUnit(item, unit));
  const inPeriod = (items) => inScope(items).filter((item) => analyticsInPeriod(item, period));
  const products = inScope(currentData.products);
  const menus = inPeriod(currentData.menus);
  const orders = inPeriod(currentData.orders);
  const evaluations = inPeriod(currentData.evaluations);
  const reservations = inPeriod(currentData.reservations).filter((item) => String(item.statusReserva || item.status || "ATIVA").toUpperCase() !== "CANCELADA");
  const choiceSource = currentData.choices?.length ? currentData.choices : currentData.reservations;
  const choices = inPeriod(choiceSource);
  const deliveries = inPeriod(currentData.deliveries);
  const productions = inPeriod(currentData.productionPlans);
  const invoices = inPeriod(currentData.invoices);
  const users = inScope(currentData.users).filter((item) => item.active !== false && item.ativo !== false);

  const criticalProducts = products.filter(productNeedsPurchase);
  const approvedMenus = menus.filter((item) => String(item.status || "").toLowerCase().includes("aprov")).length;
  const fullDeliveries = deliveries.filter((item) => String(item.status || "").toLowerCase() === "entregue").length;
  const partialDeliveries = deliveries.filter((item) => String(item.status || "").toLowerCase().includes("parcial")).length;
  const delayedDeliveries = deliveries.filter((item) => String(item.status || "").toLowerCase().includes("atras")).length;
  const ratings = evaluations.map((item) => analyticsAppRatingValue(item.nivel || item.rating || item.avaliacao)).filter(Boolean);
  const satisfaction = ratings.length ? ratings.reduce((sum, value) => sum + value, 0) / ratings.length : 0;
  const productionTotal = productions.reduce((sum, item) => sum + Number(item.quantidade || item.total || item.refeicoes || 0), 0);
  const clientReservations = inScope(currentData.clients).reduce((sum, item) => sum + Number(item.reservas || 0), 0);
  const reservationTotal = Math.max(reservations.length, clientReservations);
  const invoiceCost = invoices.reduce((sum, item) => sum + parseNumber(item.valor), 0);
  const orderCost = orders.reduce((sum, item) => sum + parseNumber(item.valor), 0);
  const costTotal = invoiceCost || orderCost;
  const stockScore = products.length ? Math.round(((products.length - criticalProducts.length) / products.length) * 100) : 0;
  const menuScore = menus.length ? Math.round((approvedMenus / menus.length) * 100) : 0;
  const deliveryScore = deliveries.length ? Math.round(((fullDeliveries + partialDeliveries * 0.5) / deliveries.length) * 100) : 0;
  const satisfactionScore = satisfaction ? Math.round(satisfaction * 25) : 0;
  const satisfactionDistribution = ["Ótimo", "Bom", "Regular", "Ruim"].map((label) => ({
    label,
    count: evaluations.filter((item) => analyticsRatingLabel(item.nivel || item.rating || item.avaliacao) === label).length
  }));
  const respondentIds = new Set(evaluations.map((item, index) => item.uid || item.userId || item.usuarioId || item.email || item.id || `resposta_${index}`));
  const participationRate = users.length ? Math.min(100, Math.round((respondentIds.size / users.length) * 100)) : 0;
  const choiceSummary = choices.reduce((summary, item) => {
    const label = analyticsChoiceLabel(item);
    if (label === "Prato principal") summary.main += 1;
    else if (label === "Ovo") summary.egg += 1;
    else summary.other += 1;
    return summary;
  }, { main: 0, egg: 0, other: 0 });
  const choicesByGroupMap = new Map();
  choices.forEach((item) => {
    const label = analyticsGroupLabel(item);
    const current = choicesByGroupMap.get(label) || { main: 0, egg: 0, other: 0 };
    const choice = analyticsChoiceLabel(item);
    if (choice === "Prato principal") current.main += 1;
    else if (choice === "Ovo") current.egg += 1;
    else current.other += 1;
    choicesByGroupMap.set(label, current);
  });
  const choicesByGroup = Array.from(choicesByGroupMap.entries()).map(([label, values]) => ({ label, ...values }));
  const satisfactionByGroup = analyticsAverageEntries(evaluations, analyticsGroupLabel);
  const satisfactionBySchedule = analyticsAverageEntries(evaluations, analyticsScheduleLabel);
  const menuRankingMap = new Map();
  choices.forEach((choice) => {
    const choiceDate = dashboardDateIso(choice);
    const menu = menus.find((item) => dashboardDateIso(item) === choiceDate && (!unit || analyticsMatchesUnit(item, unit)));
    if (!menu?.prato) return;
    const dateLabel = choiceDate ? choiceDate.slice(5).split("-").reverse().join("/") : "sem data";
    const key = `${menu.prato} · ${dateLabel}`;
    menuRankingMap.set(key, (menuRankingMap.get(key) || 0) + 1);
  });
  const menuRanking = Array.from(menuRankingMap.entries())
    .map(([label, votes]) => ({ label, votes }))
    .sort((a, b) => b.votes - a.votes)
    .slice(0, 8);
  const satisfactionTrend = analyticsAverageEntries(evaluations, (record) => dashboardDateIso(record) || "Sem data")
    .filter((item) => item.label !== "Sem data")
    .sort((a, b) => a.label.localeCompare(b.label))
    .slice(-10);
  const scopedEvaluations = inScope(currentData.evaluations);
  const now = new Date();
  now.setHours(23, 59, 59, 999);
  const rangeAverage = (startDaysAgo, endDaysAgo) => {
    const rangeRatings = scopedEvaluations.filter((item) => {
      const date = analyticsDate(item);
      if (!date || Number.isNaN(date.getTime())) return false;
      const age = Math.floor((now.getTime() - date.getTime()) / 86400000);
      return age >= startDaysAgo && age <= endDaysAgo;
    }).map((item) => analyticsAppRatingValue(item.nivel || item.rating || item.avaliacao)).filter(Boolean);
    return rangeRatings.length ? rangeRatings.reduce((sum, value) => sum + value, 0) / rangeRatings.length : 0;
  };
  const currentWeekSatisfaction = rangeAverage(0, 6);
  const previousWeekSatisfaction = rangeAverage(7, 13);
  const weeklyDelta = previousWeekSatisfaction ? ((currentWeekSatisfaction - previousWeekSatisfaction) / previousWeekSatisfaction) * 100 : null;
  const weightedSignals = [
    products.length && [stockScore, 0.28],
    menus.length && [menuScore, 0.22],
    deliveries.length && [deliveryScore, 0.25],
    ratings.length && [satisfactionScore, 0.25]
  ].filter(Boolean);
  const operationScore = weightedSignals.length
    ? Math.round(weightedSignals.reduce((sum, [score, weight]) => sum + score * weight, 0) / weightedSignals.reduce((sum, [, weight]) => sum + weight, 0))
    : 0;

  return {
    unit,
    products,
    menus,
    orders,
    evaluations,
    reservations,
    choices,
    users,
    deliveries,
    productions,
    invoices,
    criticalProducts,
    approvedMenus,
    delayedDeliveries,
    satisfaction,
    satisfactionDistribution,
    participationRate,
    respondentCount: respondentIds.size,
    choiceSummary,
    choicesByGroup,
    satisfactionByGroup,
    satisfactionBySchedule,
    menuRanking,
    satisfactionTrend,
    currentWeekSatisfaction,
    previousWeekSatisfaction,
    weeklyDelta,
    productionTotal,
    reservationTotal,
    costTotal,
    costPerMeal: productionTotal > 0 ? costTotal / productionTotal : 0,
    stockScore,
    menuScore,
    deliveryScore,
    satisfactionScore,
    operationScore
  };
}

function analyticsTrendChart(history) {
  const values = (history || []).slice(-6);
  if (!values.length) {
    return '<div class="analytics-empty"><strong>Histórico em formação</strong><p>O gráfico será preenchido à medida que a produção e as reservas forem registradas.</p></div>';
  }
  const max = Math.max(...values.flatMap((item) => [Number(item.producao || 0), Number(item.reservas || 0)]), 1);
  return `
    <div class="analytics-bars" role="img" aria-label="Comparação entre produção e reservas">
      ${values.map((item) => `
        <div class="analytics-bar-group">
          <div class="analytics-bar-values">
            <span class="analytics-bar production" style="--bar:${Math.max(8, Number(item.producao || 0) / max * 100)}%" title="Produção: ${analyticsNumber(item.producao)}"></span>
            <span class="analytics-bar reservations" style="--bar:${Math.max(8, Number(item.reservas || 0) / max * 100)}%" title="Reservas: ${analyticsNumber(item.reservas)}"></span>
          </div>
          <strong>${escapeHtml(item.label)}</strong>
        </div>
      `).join("")}
    </div>
    <div class="analytics-legend"><span class="production">Produção</span><span class="reservations">Reservas</span></div>
  `;
}

function analyticsUnitRows(period) {
  return currentData.units.map((unit) => {
    const metrics = calculateAnalytics(unit.id, period);
    const hasSpecificData = metrics.products.length || metrics.menus.length || metrics.reservations.length || metrics.evaluations.length;
    const calculatedScore = hasSpecificData ? metrics.operationScore : 0;
    const score = slugify(unit.status || "").includes("bloque") ? Math.min(35, calculatedScore) : calculatedScore;
    const satisfaction = metrics.satisfaction;
    const issue = unit.status === "Bloqueada"
      ? "Unidade bloqueada"
      : !hasSpecificData
        ? "Sem dados no período"
        : metrics.criticalProducts.length
        ? `${metrics.criticalProducts.length} item(ns) de estoque`
        : metrics.delayedDeliveries
          ? `${metrics.delayedDeliveries} entrega(s) atrasada(s)`
          : "Sem alerta crítico";
    return { unit, metrics, score, satisfaction, issue };
  }).sort((a, b) => b.score - a.score);
}

function analyticsDistributionChart(distribution) {
  const total = distribution.reduce((sum, item) => sum + item.count, 0);
  if (!total) return '<div class="analytics-empty"><strong>Sem avaliações</strong><p>A distribuição aparecerá quando os usuários avaliarem as refeições.</p></div>';
  return `<div class="analytics-distribution">
    ${distribution.map((item) => {
      const percent = Math.round((item.count / total) * 100);
      return `<div class="analytics-distribution-row ${slugify(item.label)}"><span><strong>${escapeHtml(item.label)}</strong><b>${item.count} · ${percent}%</b></span><i><em style="--distribution:${percent}%"></em></i></div>`;
    }).join("")}
  </div>`;
}

function analyticsChoicesChart(metrics) {
  const total = metrics.choiceSummary.main + metrics.choiceSummary.egg + metrics.choiceSummary.other;
  if (!total) return '<div class="analytics-empty"><strong>Sem escolhas registradas</strong><p>O comparativo será preenchido com as escolhas feitas no aplicativo.</p></div>';
  return `<div class="analytics-choice-summary">
    <div><span>Prato principal</span><strong>${metrics.choiceSummary.main}</strong><small>${Math.round(metrics.choiceSummary.main / total * 100)}% das escolhas</small></div>
    <div><span>Ovo</span><strong>${metrics.choiceSummary.egg}</strong><small>${Math.round(metrics.choiceSummary.egg / total * 100)}% das escolhas</small></div>
  </div>
  <div class="analytics-choice-groups">
    ${metrics.choicesByGroup.slice(0, 6).map((item) => {
      const groupTotal = item.main + item.egg + item.other || 1;
      return `<div><span><strong>${escapeHtml(item.label)}</strong><b>${groupTotal} voto(s)</b></span><i><em class="main" style="--choice:${item.main / groupTotal * 100}%"></em><em class="egg" style="--choice:${item.egg / groupTotal * 100}%"></em><em class="other" style="--choice:${item.other / groupTotal * 100}%"></em></i></div>`;
    }).join("")}
  </div>
  <div class="analytics-choice-legend"><span class="main">Prato principal</span><span class="egg">Ovo</span>${metrics.choiceSummary.other ? '<span class="other">Outras</span>' : ""}</div>`;
}

function analyticsSatisfactionRows(entries, emptyTitle) {
  if (!entries.length) return `<div class="analytics-empty"><strong>${escapeHtml(emptyTitle)}</strong><p>Não há avaliações suficientes para este recorte.</p></div>`;
  return `<div class="analytics-score-list">${entries.slice(0, 8).map((item) => {
    const percent = Math.round(item.average / 4 * 100);
    return `<div><span><strong>${escapeHtml(item.label)}</strong><b>${item.average.toFixed(1).replace(".", ",")}/4 · ${item.count}</b></span><i><em class="${analyticsScoreTone(percent)}" style="--score-row:${percent}%"></em></i></div>`;
  }).join("")}</div>`;
}

function analyticsEvolutionChart(entries) {
  if (!entries.length) return '<div class="analytics-empty"><strong>Histórico em formação</strong><p>A evolução precisa de avaliações registradas em datas diferentes.</p></div>';
  return `<div class="analytics-evolution" role="img" aria-label="Evolução da satisfação em escala de 1 a 4">
    ${entries.map((item) => `<div class="analytics-evolution-point"><div><span style="--evolution:${Math.max(8, item.average / 4 * 100)}%"><b>${item.average.toFixed(1).replace(".", ",")}</b></span></div><small>${escapeHtml(item.label.slice(5).split("-").reverse().join("/"))}</small></div>`).join("")}
  </div>`;
}

function analyticsMenuRanking(entries) {
  if (!entries.length) return '<div class="analytics-empty"><strong>Ranking em formação</strong><p>Os cardápios aparecerão quando houver escolhas vinculadas às datas de publicação.</p></div>';
  const max = Math.max(...entries.map((item) => item.votes), 1);
  return `<div class="analytics-menu-ranking">${entries.map((item, index) => `<button type="button" data-page-link="cardapios"><span>${index + 1}</span><div><strong>${escapeHtml(item.label)}</strong><i><em style="--ranking:${item.votes / max * 100}%"></em></i></div><b>${item.votes}</b></button>`).join("")}</div>`;
}

function analyticsWeeklyComparison(metrics) {
  const current = metrics.currentWeekSatisfaction;
  const previous = metrics.previousWeekSatisfaction;
  const delta = metrics.weeklyDelta;
  return `<div class="analytics-weekly-comparison">
    <div><span>Semana anterior</span><strong>${previous ? previous.toFixed(1).replace(".", ",") : "--"}<small>${previous ? "/4" : ""}</small></strong></div>
    <div><span>Semana atual</span><strong>${current ? current.toFixed(1).replace(".", ",") : "--"}<small>${current ? "/4" : ""}</small></strong></div>
    <p class="${delta === null ? "neutral" : delta >= 0 ? "good" : "risk"}">${delta === null ? "Histórico insuficiente para comparar" : `${delta >= 0 ? "+" : ""}${delta.toFixed(1).replace(".", ",")}% em relação à semana anterior`}</p>
  </div>`;
}

function renderAnalises() {
  const filters = dashboardFilters.analises;
  const metrics = calculateAnalytics(filters.unidade, filters.periodo);
  const unitRows = analyticsUnitRows(filters.periodo);
  const sourceReal = currentData.sourceLabel.toLowerCase().includes("firebase");
  const history = (currentData.analyticsHistory || []).slice(filters.periodo === "7" ? -3 : filters.periodo === "90" ? -6 : -5);
  const recentHistory = history.slice(-2);
  const efficiencyDelta = recentHistory.length === 2 && Number(recentHistory[0].producao)
    ? ((Number(recentHistory[1].producao || 0) - Number(recentHistory[0].producao || 0)) / Number(recentHistory[0].producao) * 100)
    : null;
  const totalSignals = metrics.products.length + metrics.menus.length + metrics.orders.length + metrics.deliveries.length + metrics.evaluations.length + metrics.reservations.length + metrics.choices.length;
  const categoryTotals = new Map();
  metrics.invoices.forEach((invoice) => categoryTotals.set(invoice.categoria || "Outros", (categoryTotals.get(invoice.categoria || "Outros") || 0) + parseNumber(invoice.valor)));
  if (!categoryTotals.size) metrics.orders.forEach((order) => categoryTotals.set(order.fornecedor || "Compras", (categoryTotals.get(order.fornecedor || "Compras") || 0) + parseNumber(order.valor)));
  const costEntries = Array.from(categoryTotals.entries()).sort((a, b) => b[1] - a[1]).slice(0, 4);
  const costMax = Math.max(...costEntries.map((item) => item[1]), 1);
  const priorities = [
    metrics.criticalProducts.length && { level: "Crítica", title: "Regularizar estoque", text: `${metrics.criticalProducts.length} item(ns) precisam de reposição ou revisão de validade.`, page: "produtos" },
    metrics.delayedDeliveries && { level: "Crítica", title: "Cobrar entregas atrasadas", text: `${metrics.delayedDeliveries} entrega(s) estão fora do prazo combinado.`, page: "entregas" },
    metrics.menuScore < 80 && { level: "Atenção", title: "Concluir cardápios", text: `${metrics.menus.length - metrics.approvedMenus} cardápio(s) ainda aguardam aprovação ou publicação.`, page: "cardapios" },
    metrics.satisfaction > 0 && metrics.satisfaction < 3.2 && { level: "Atenção", title: "Analisar satisfação", text: `A média do período está em ${metrics.satisfaction.toFixed(1).replace(".", ",")} de 4.`, page: "clientes" },
    metrics.participationRate < 60 && { level: "Atenção", title: "Aumentar participação", text: `Apenas ${metrics.participationRate}% da equipe respondeu no período analisado.`, page: "usuarios" },
    metrics.costPerMeal > 0 && { level: "Oportunidade", title: "Revisar custo por refeição", text: `O custo estimado está em ${analyticsCurrency(metrics.costPerMeal)} por refeição produzida.`, page: "notas" }
  ].filter(Boolean).slice(0, 5);
  if (!priorities.length) priorities.push({ level: "Estável", title: "Operação sob controle", text: "Nenhuma prioridade crítica foi identificada neste período.", page: "dashboard" });

  const unitOptions = [
    '<option value="todas">Todas as unidades</option>',
    ...currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${filters.unidade === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`)
  ].join("");

  return `
    ${pageHead("analises", '<button class="secondary-button" type="button" data-action="exportar-analise"><i data-lucide="download"></i> Exportar CSV</button><button class="primary-button" type="button" data-action="gerar-relatorio"><i data-lucide="file-chart-column"></i> Gerar relatório</button>')}
    <section class="analytics-filterbar">
      <div class="analytics-filter-group">
        <label>Período
          <select data-filter-page="analises" data-filter-key="periodo">
            <option value="7" ${filters.periodo === "7" ? "selected" : ""}>Últimos 7 dias</option>
            <option value="30" ${filters.periodo === "30" ? "selected" : ""}>Últimos 30 dias</option>
            <option value="90" ${filters.periodo === "90" ? "selected" : ""}>Últimos 90 dias</option>
          </select>
        </label>
        <label>Unidade<select data-filter-page="analises" data-filter-key="unidade">${unitOptions}</select></label>
      </div>
      <div class="analytics-source ${sourceReal ? "live" : "demo"}">
        <span></span>
        <div><strong>${sourceReal ? "Dados sincronizados" : "Visualização demonstrativa"}</strong><small>${totalSignals} registros considerados</small></div>
      </div>
    </section>

    <section class="analytics-summary-grid">
      <article class="health-score-card ${analyticsScoreTone(metrics.operationScore)}">
        <div class="health-score-ring" style="--score:${metrics.operationScore * 3.6}deg"><strong>${metrics.operationScore}</strong><span>/100</span></div>
        <div><span>Índice de saúde da operação</span><h2>${metrics.operationScore >= 85 ? "Operação saudável" : metrics.operationScore >= 70 ? "Pontos para acompanhar" : "Ação necessária"}</h2><p>Combina estoque, cardápios, entregas e satisfação.</p></div>
      </article>
      <article class="analytics-metric-card"><span class="metric-icon cost">$</span><div><small>Custo no período</small><strong>${analyticsCurrency(metrics.costTotal)}</strong><em>${metrics.costPerMeal ? `${analyticsCurrency(metrics.costPerMeal)} por refeição` : "aguardando produção"}</em></div></article>
      <article class="analytics-metric-card"><span class="metric-icon meals">▤</span><div><small>Produção planejada</small><strong>${analyticsNumber(metrics.productionTotal)}</strong><em>${analyticsNumber(metrics.reservationTotal)} reservas vinculadas</em></div></article>
      <article class="analytics-metric-card"><span class="metric-icon rating">★</span><div><small>Satisfação média</small><strong>${metrics.satisfaction ? metrics.satisfaction.toFixed(1).replace(".", ",") : "--"}<b>${metrics.satisfaction ? "/4" : ""}</b></strong><em>${metrics.evaluations.length} avaliações no período</em></div></article>
      <article class="analytics-metric-card"><span class="metric-icon participation"><i data-lucide="users-round"></i></span><div><small>Participação da equipe</small><strong>${metrics.participationRate}%</strong><em>${metrics.respondentCount} de ${metrics.users.length} usuário(s) ativos</em></div></article>
    </section>

    <section class="analytics-section-heading"><div><span>Experiência das refeições</span><h2>Comportamento e percepção dos usuários</h2></div><p>Escala de satisfação compatível com o aplicativo móvel.</p></section>

    <section class="analytics-experience-grid">
      ${panel("Satisfação geral", "Distribuição das avaliações no período", analyticsDistributionChart(metrics.satisfactionDistribution))}
      ${panel("Escolhas do cardápio", "Prato principal, ovo e distribuição por unidade", analyticsChoicesChart(metrics))}
      ${panel("Comparação semanal", "Mudança da satisfação entre as duas últimas semanas", analyticsWeeklyComparison(metrics))}
    </section>

    <section class="analytics-behavior-grid">
      ${panel(filters.unidade === "todas" ? "Satisfação por unidade" : "Satisfação por setor", "Média e volume de respostas", analyticsSatisfactionRows(metrics.satisfactionByGroup, "Sem satisfação por unidade"))}
      ${panel("Satisfação por horário", "Comparação entre manhã, noite e equipe 5x2", analyticsSatisfactionRows(metrics.satisfactionBySchedule, "Sem horários identificados"))}
    </section>

    <section class="analytics-insight-grid">
      ${panel("Evolução da satisfação", "Últimas datas com avaliações no período", analyticsEvolutionChart(metrics.satisfactionTrend))}
      ${panel("Cardápios mais escolhidos", "Ranking calculado com as escolhas registradas no app", analyticsMenuRanking(metrics.menuRanking))}
    </section>

    <section class="analytics-section-heading operational"><div><span>Gestão empresarial</span><h2>Operação, custos e desempenho das unidades</h2></div><p>Visão consolidada para decisões administrativas.</p></section>

    <section class="analytics-main-grid">
      <div class="stack">
        ${panel("Produção e demanda", "Evolução semanal da empresa", analyticsTrendChart(history), efficiencyDelta === null ? '<span class="analytics-delta">Histórico em formação</span>' : `<span class="analytics-delta">${efficiencyDelta >= 0 ? "+" : ""}${efficiencyDelta.toFixed(1).replace(".", ",")}% produção</span>`)}
        ${panel("Desempenho por unidade", "Ranking calculado a partir dos indicadores disponíveis", `
          <div class="unit-ranking-list">
            ${unitRows.map((row, index) => `
              <button class="unit-ranking-row" type="button" data-analytics-unit="${escapeHtml(row.unit.id)}">
                <span class="ranking-position">${index + 1}</span>
                <span class="ranking-unit"><strong>${escapeHtml(row.unit.nome)}</strong><small>${escapeHtml(row.issue)}</small></span>
                <span class="ranking-satisfaction"><small>Satisfação</small><strong>${row.satisfaction ? row.satisfaction.toFixed(1).replace(".", ",") : "--"}</strong></span>
                <span class="ranking-progress"><i style="--progress:${row.score}%"></i></span>
                <span class="ranking-score ${analyticsScoreTone(row.score)}">${row.score}</span>
              </button>
            `).join("")}
          </div>
        `)}
      </div>
      <div class="stack">
        ${panel("Prioridades inteligentes", "O que merece atenção agora", `
          <div class="analytics-priority-list">
            ${priorities.map((item) => `
              <button type="button" data-page-link="${escapeHtml(item.page)}" class="analytics-priority ${slugify(item.level)}">
                <span class="priority-dot"></span>
                <span><small>${escapeHtml(item.level)}</small><strong>${escapeHtml(item.title)}</strong><p>${escapeHtml(item.text)}</p></span>
                <b>›</b>
              </button>
            `).join("")}
          </div>
        `)}
        ${panel("Composição dos custos", "Notas fiscais e compras do período", costEntries.length ? `
          <div class="cost-breakdown">
            ${costEntries.map(([label, value]) => `
              <div><span><strong>${escapeHtml(label)}</strong><b>${analyticsCurrency(value)}</b></span><i><em style="--cost:${value / costMax * 100}%"></em></i></div>
            `).join("")}
          </div>
        ` : '<div class="analytics-empty"><strong>Sem custos neste período</strong><p>As notas e compras aparecerão aqui quando forem registradas.</p></div>')}
      </div>
    </section>

    <section class="analytics-health-grid">
      ${[
        ["Estoque", metrics.stockScore, `${metrics.criticalProducts.length} itens exigem atenção`, "produtos"],
        ["Cardápios", metrics.menuScore, `${metrics.approvedMenus} de ${metrics.menus.length} aprovados`, "cardapios"],
        ["Entregas", metrics.deliveryScore, `${metrics.delayedDeliveries} atrasadas`, "entregas"],
        ["Satisfação", metrics.satisfactionScore, `${metrics.evaluations.length} respostas`, "clientes"]
      ].map(([label, score, description, page]) => `
        <button type="button" class="health-area-card" data-page-link="${page}">
          <span><strong>${label}</strong><b class="${analyticsScoreTone(score)}">${score}%</b></span>
          <i><em style="--health:${score}%"></em></i>
          <small>${description}</small>
        </button>
      `).join("")}
    </section>
  `;
}

function renderCardapios() {
  const filters = dashboardFilters.cardapios;
  const filteredMenus = getFilteredMenus();
  const selected = selectedMenu(filteredMenus) || {};
  const selectedReach = getMenuReach(selected);
  const selectedTechnicalSheet = currentData.technicalSheets.find((item) => item.id === selected.fichaTecnicaId)
    || currentData.technicalSheets.find((item) => slugify(item.nome) === slugify(selected.prato));
  const selectedAllergens = Array.isArray(selected.alergenicos) ? selected.alergenicos : String(selected.alergenicos || selectedTechnicalSheet?.alergenicos || "").split(",").map((item) => item.trim()).filter(Boolean);
  const estimate = estimateProduction(selected);
  const supply = menuSupplyAnalysis(selected);
  const supplyReviews = supply.filter((item) => item.buy === null || item.buy > 0 || item.confidence === "Baixa").length;
  const selectedRotation = currentData.rotatingMenus.find((item, index) => isSelected("cardapioRotativo", item.id || `rotativo_${index}`, index)) || currentData.rotatingMenus[0] || {};
  const unidadeOptions = [
    `<option value="todas">Todas as unidades</option>`,
    ...currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${filters.unidade === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`)
  ].join("");
  const cargoOptions = ["todos", ...Array.from(new Set(currentData.users.map((item) => item.role).filter(Boolean)))];
  const turnos = ["todos", "Almoço", "Jantar", "Tarde", "Noite"];
  const statusList = ["todos", "Aprovado", "A vencer", "Alteração", "Rascunho"];
  return `
    ${demandStatus(dateIso(selected.dataIso || selected.data))}
    ${pageHead("cardapios", '<button class="secondary-button" type="button" data-action="nova-rotacao">Nova linha rotativa</button><button class="primary-button" type="button" data-action="novo-cardapio">Novo cardápio</button>')}
    ${kpiGrid([
      ["▤", filteredMenus.length, "cardápios filtrados", `${currentData.menus.length} no total`],
      ["▦", estimate.total, "refeições previstas", estimate.origem],
      ["□", supplyReviews, "itens para revisar", supplyReviews ? "confira dados e necessidade de compra" : supply.length ? "abastecimento coberto" : "sem demanda calculada"],
      ["◷", currentData.menus.filter((item) => ["A vencer", "Alteração", "Rascunho"].includes(item.status)).length, "pendências", "revisar antes de publicar"]
    ])}
    <section class="filter-panel menu-filter-panel">
      <label>Unidade
        <select data-filter-page="cardapios" data-filter-key="unidade">${unidadeOptions}</select>
      </label>
      <label>Cargo
        <select data-filter-page="cardapios" data-filter-key="cargo">
          ${cargoOptions.map((role) => `<option value="${escapeHtml(role)}" ${filters.cargo === role ? "selected" : ""}>${escapeHtml(role === "todos" ? "Todos os cargos" : role)}</option>`).join("")}
        </select>
      </label>
      <label>Turno
        <select data-filter-page="cardapios" data-filter-key="turno">
          ${turnos.map((turno) => `<option value="${escapeHtml(turno)}" ${filters.turno === turno ? "selected" : ""}>${escapeHtml(turno === "todos" ? "Todos os turnos" : turno)}</option>`).join("")}
        </select>
      </label>
      <label>Status
        <select data-filter-page="cardapios" data-filter-key="status">
          ${statusList.map((status) => `<option value="${escapeHtml(status)}" ${filters.status === status ? "selected" : ""}>${escapeHtml(status === "todos" ? "Todos os status" : status)}</option>`).join("")}
        </select>
      </label>
      <label>Busca<input type="search" value="${escapeHtml(filters.busca)}" placeholder="Data, preparação ou sobremesa" data-menu-search></label>
    </section>
    <section class="dashboard-grid menu-dashboard-grid">
      <div class="stack">
        ${panel("Cardápios planejados", "Composição completa por data, unidade e refeição", table(
          ["Data", "Unidade", "Refeição", "Proteína colab.", "Proteína paciente", "Guarnição colab.", "Guarnição paciente", "Salada", "Sobremesa local", "Sobremesa transporte", "Status"],
          filteredMenus.map((item, index) => `
            <tr class="${isSelected("cardapios", menuId(item, index), index) ? "selected" : ""}" data-row-type="cardapios" data-row-id="${escapeHtml(menuId(item, index))}">
              <td>${escapeHtml(item.data)}</td>
              <td>${escapeHtml(item.unidadeNome || "Todas")}</td>
              <td>${escapeHtml(item.turno)}</td>
              <td>${escapeHtml(item.prato)}</td>
              <td>${escapeHtml(item.proteinaPaciente || item.prato || "-")}</td>
              <td>${escapeHtml(item.guarnicao)}</td>
              <td>${escapeHtml(item.guarnicaoPaciente || item.guarnicao || "-")}</td>
              <td>${escapeHtml(item.salada)}</td>
              <td>${escapeHtml(item.sobremesaLocal || "-")}</td>
              <td>${escapeHtml(item.sobremesaJacira || "-")}</td>
              <td>${chip(item.status)}</td>
            </tr>
          `)
        ))}
        ${panel("Necessidade e abastecimento", `Demanda consolidada dos cardápios da unidade neste dia. Refeições sem cardápio entram na contagem de Produção e Destinos. ${estimate.resumo}`, supply.length ? table(
          ["Componente", "Preparação", "Necessidade", "Estoque utilizado", "Entrega utilizada", "Compra e justificativa"],
          supply.map((item) => `<tr><td>${escapeHtml(item.label)}</td><td><strong>${escapeHtml(item.name)}</strong></td><td>${item.needed.toLocaleString("pt-BR")} ${escapeHtml(item.unit)}</td><td>${item.stock.toLocaleString("pt-BR")}</td><td>${item.incoming.toLocaleString("pt-BR")}</td><td>${chip(item.status)}<strong>${item.buy == null ? "Não calculada" : `${item.buy.toLocaleString("pt-BR")} ${escapeHtml(item.unit)}`}</strong><small>Confiança: ${escapeHtml(item.confidence)}</small><p>${escapeHtml(item.explanation)}</p></td></tr>`)
        ) : emptyState("Sem componentes calculáveis", "Preencha o cardápio e o mapa de produção para analisar estoque e compras."), '<button class="secondary-button" type="button" data-page-link="pedidos">Revisar pedidos</button>')}
      </div>
      ${detailPanel("Detalhe do cardápio", selected?.prato || "Sem cardápio", `${selected?.data || "-"} - ${selected?.turno || "-"}`, [
        ["Proteína paciente", selected.proteinaPaciente || selected.prato || "-"],
        ["Guarnição", selected.guarnicao || "-"],
        ["Guarnição paciente", selected.guarnicaoPaciente || selected.guarnicao || "-"],
        ["Salada", selected.salada || "-"],
        ["Sobremesa local", selected.sobremesaLocal || "-"],
        ["Sobremesa transporte", selected.sobremesaJacira || "-"],
        ["Unidade", selected.unidadeNome || "Todas"],
        ["Ficha técnica", selectedTechnicalSheet?.nome || "Não vinculada"],
        ["Alergênicos", selectedAllergens.join(", ") || "Nenhum declarado"],
        ["Refeições previstas", estimate.total],
        ["Origem da demanda", estimate.origem],
        ["Funcionários no alcance", selectedReach.users.length],
        ["Status", selected.status || "Sem registro"]
      ], ["Editar", "Duplicar", "Publicar"])}
    </section>
    ${panel("Ficha técnica, nutrição e alergênicos", selectedTechnicalSheet ? "Dados da preparação vinculada ao cardápio" : "Vincule uma ficha técnica para liberar a análise", selectedTechnicalSheet ? `<div class="menu-nutrition-summary"><div><span>Custo por porção</span><strong>${currencyPt(selectedTechnicalSheet.custoPorcao)}</strong></div><div><span>Valor energético</span><strong>${escapeHtml(selectedTechnicalSheet.calorias)} kcal</strong></div><div><span>Proteínas</span><strong>${escapeHtml(selectedTechnicalSheet.proteinas)} g</strong></div><div><span>Sódio</span><strong>${escapeHtml(selectedTechnicalSheet.sodio)} mg</strong></div><div class="allergen-summary"><span>Alergênicos declarados</span><strong>${escapeHtml(selectedAllergens.join(", ") || "Nenhum")}</strong></div></div>` : emptyState("Cardápio sem ficha técnica", "Crie uma ficha no módulo Qualidade e selecione-a no planejamento."), '<button class="secondary-button" type="button" data-page-link="qualidade">Abrir Qualidade</button>')}
    ${panel("Planejar e editar cardápio", "Selecione uma linha planejada ou aplique uma combinação do rotativo", menuPlannerForm(selected))}
    ${panel("Cardápio rotativo", `Linha selecionada: ${selectedRotation.proteina || "nenhuma"}`, currentData.rotatingMenus.length ? table(
      ["Data base", "Próxima rotação", "Proteína colab.", "Proteína paciente", "Guarnição colab.", "Guarnição paciente", "Salada", "Sobremesa local", "Sobremesa transporte", "Ações"],
      currentData.rotatingMenus.map((item, index) => {
        const id = item.id || `rotativo_${index}`;
        return `<tr class="${isSelected("cardapioRotativo", id, index) ? "selected" : ""}" data-row-type="cardapioRotativo" data-row-id="${escapeHtml(id)}"><td>${escapeHtml(item.proxima || "-")}</td><td><strong>${escapeHtml(item.data || "-")}</strong></td><td>${escapeHtml(item.proteina || "-")}</td><td>${escapeHtml(item.proteinaPaciente || "-")}</td><td>${escapeHtml(item.guarnicao || "-")}</td><td>${escapeHtml(item.guarnicaoPaciente || item.guarnicao || "-")}</td><td>${escapeHtml(item.salada || "-")}</td><td>${escapeHtml(item.sobremesaLocal || "-")}</td><td>${escapeHtml(item.sobremesaJacira || "-")}</td><td><div class="row-actions"><button class="small-action" type="button" data-apply-rotation="${escapeHtml(id)}">Aplicar</button><button class="icon-menu" type="button" data-edit-rotation="${escapeHtml(id)}" aria-label="Editar linha rotativa">⋮</button></div></td></tr>`;
      })
    ) : emptyState("Rotativo vazio", "Cadastre a primeira combinação para reutilizá-la no planejamento."), '<button class="secondary-button" type="button" data-action="nova-rotacao">Nova linha</button>')}
    ${panel("Prévia de notificação", "Funcionários elegíveis pelos filtros, escala e permissões", `
      <div class="notification-preview">
        ${selectedReach.users.slice(0, 8).map((item) => entity(item.name, `${item.role} · ${item.unit} · ${item.horario || "sem turno"}`, initials(item.name))).join("") || '<p class="muted">Nenhum funcionário ativo combina com os filtros atuais.</p>'}
      </div>
    `)}
  `;
}

function stockBalanceLabel(item) {
  const balance = String(item.estoque ?? "").trim();
  if (!balance) return "—";
  return item.unidade && /^[+-]?[\d.,\s]+$/.test(balance) ? `${balance} ${item.unidade}` : balance;
}

function renderProdutos() {
  const filters = dashboardFilters.produtos;
  const products = getFilteredProducts();
  const active = [
    filters.unidade !== "todas" ? currentData.units.find((unit) => unit.id === filters.unidade)?.nome : "",
    filters.categoria !== "todas" ? filters.categoria : "",
    filters.status !== "todos" ? productStatusLabel(filters.status) : ""
  ].filter(Boolean);

  return `
    ${pageHead("produtos", '<button class="secondary-button" type="button" data-stock-drawer="actions" aria-haspopup="dialog">Ações do estoque</button>')}
    <section class="panel stock-list" aria-label="Lista de estoque">
      <div class="stock-list-toolbar">
        <label class="stock-search"><span>Buscar produto</span>
          <input type="search" placeholder="Nome do produto" value="${escapeHtml(filters.busca)}" data-stock-search>
        </label>
        <button class="secondary-button" type="button" data-stock-drawer="filters" aria-haspopup="dialog">Filtros${active.length ? ` (${active.length})` : ""}</button>
      </div>
      <p class="stock-list-summary">${products.length} ${products.length === 1 ? "item" : "itens"}${active.length ? ` · ${escapeHtml(active.join(" · "))}` : ""}</p>
      ${products.length ? table(["Produto", "Saldo", "Status"], products.map((item) => `
        <tr data-row-type="produtos" data-row-id="${escapeHtml(productId(item, item.id ? 0 : currentData.products.indexOf(item)))}">
          <td>
            <button type="button" class="stock-item-link" data-stock-drawer="item" aria-haspopup="dialog">
              <strong>${escapeHtml(item.nome)}</strong>
              <small>${escapeHtml([item.unidadeNome || "Todas", item.categoria].filter(Boolean).join(" · "))}</small>
            </button>
          </td>
          <td class="stock-balance">${escapeHtml(stockBalanceLabel(item))}</td>
          <td data-stock-status="${escapeHtml(productStatus(item))}">${chip(productStatusLabel(productStatus(item)))}</td>
        </tr>`)) : '<p class="stock-list-empty">Nenhum produto neste recorte.</p>'}
    </section>`;
}

function stockFilterFields() {
  const filters = dashboardFilters.produtos;
  const categories = Array.from(new Set(currentData.products.map((item) => item.categoria).filter(Boolean)));
  const statuses = ["DISPONIVEL", "FALTANDO", "PARCIAL", "BAIXO", "VENCENDO", "VENCIDO"];
  const option = (value, label, selected) =>
    `<option value="${escapeHtml(value)}"${value === selected ? " selected" : ""}>${escapeHtml(label)}</option>`;
  return `
    <form data-stock-filter-form>
      <label>Unidade <select name="unidade">
        ${option("todas", "Todas as unidades", filters.unidade)}
        ${currentData.units.map((unit) => option(unit.id, unit.nome, filters.unidade)).join("")}
      </select></label>
      <label>Categoria <select name="categoria">
        ${option("todas", "Todas as categorias", filters.categoria)}
        ${categories.map((name) => option(name, name, filters.categoria)).join("")}
      </select></label>
      <label>Status <select name="status">
        ${option("todos", "Todos os status", filters.status)}
        ${statuses.map((status) => option(status, productStatusLabel(status), filters.status)).join("")}
      </select></label>
      <button class="primary-button" type="submit">Aplicar filtros</button>
    </form>`;
}

function openStockDrawer(kind, trigger) {
  if (currentPage !== "produtos" || !pageAllowed("produtos")) return;
  let title;
  let body;
  if (kind === "filters") {
    title = "Filtros do estoque";
    body = stockFilterFields();
  } else if (kind === "item") {
    const id = trigger.closest("[data-row-id]").dataset.rowId;
    const item = currentData.products.find((product, index) => productId(product, index) === id);
    if (!item) return;
    selectedRows.produtos = id;
    title = item.nome;
    const details = [
      ["Unidade", item.unidadeNome || "Todas"],
      ["Categoria", item.categoria || "—"],
      ["Saldo", stockBalanceLabel(item)],
      ["Estoque mínimo", item.minimo || "—"],
      ["Status", productStatusLabel(productStatus(item))],
      ["Validade", item.validade ? formatDatePt(item.validade) : "Sem validade"],
      ["Fornecedor", item.fornecedor || "Não informado"],
      ["Sugestão de compra", purchaseSuggestion(item)],
      ["Última verificação", item.atualizado || "Sem registro"],
      ["Responsável", item.responsavel || "Não informado"]
    ];
    body = `
      <div class="stock-drawer-actions">
        <button class="primary-button" type="button" data-action="entrada">Entrada</button>
        <button class="secondary-button" type="button" data-action="saida">Saída</button>
      </div>
      <dl class="stock-drawer-details">${details.map(([label, value]) => `<div><dt>${label}</dt><dd>${escapeHtml(value)}</dd></div>`).join("")}</dl>`;
  } else {
    title = "Ações do estoque";
    const estimate = currentData.menus[0] ? estimateProduction(currentData.menus[0]) : null;
    const products = getFilteredProducts();
    const attention = currentData.products.filter(productNeedsPurchase).length;
    const critical = currentData.products.filter((item) => ["FALTANDO", "VENCIDO", "BAIXO"].includes(productStatus(item))).length;
    const reviewCount = products.filter((item) =>
      (item.estoqueNumero ?? parseNumber(item.estoque)) < (item.minimoNumero ?? parseNumber(item.minimo))).length;
    body = `
      <div class="stock-drawer-actions">
        <button class="primary-button" type="button" data-action="novo-produto">Novo produto</button>
        <button class="secondary-button" type="button" data-action="importar-produtos">Importar produtos</button>
        <button class="secondary-button" type="button" data-action="exportar">Exportar CSV</button>
      </div>
      <h3>Resumo do estoque</h3>
      <dl class="stock-drawer-details">
        <div><dt>Total de itens cadastrados</dt><dd>${currentData.products.length}</dd></div>
        <div><dt>Itens críticos</dt><dd>${critical}</dd></div>
        <div><dt>Itens em atenção</dt><dd>${attention}</dd></div>
        <div><dt>Sugestões de compra neste recorte</dt><dd>${products.filter(productNeedsPurchase).length}</dd></div>
      </dl>
      <h3>Necessidade de compra</h3>
      <dl class="stock-drawer-details">
        <div><dt>Proteína</dt><dd>${escapeHtml(formatEstimate(estimate?.proteina))}</dd></div>
        <div><dt>Arroz</dt><dd>${escapeHtml(formatEstimate(estimate?.arroz))}</dd></div>
        <div><dt>Feijão</dt><dd>${escapeHtml(formatEstimate(estimate?.feijao))}</dd></div>
        <div><dt>Itens abaixo do mínimo neste recorte</dt><dd>${reviewCount}</dd></div>
      </dl>`;
  }
  closeOperationalModal();
  document.body.insertAdjacentHTML("beforeend", `
    <dialog class="stock-drawer" data-operational-modal data-stock-drawer-panel aria-labelledby="stockDrawerTitle">
      <header class="stock-drawer-header">
        <h2 id="stockDrawerTitle">${escapeHtml(title)}</h2>
        <button class="secondary-button" type="button" data-close-operational>Fechar</button>
      </header>
      ${body}
    </dialog>`);
  const drawer = document.querySelector("[data-stock-drawer-panel]");
  drawer.addEventListener("cancel", (event) => {
    event.preventDefault();
    closeOperationalModal();
  });
  drawer.showModal();
}

function renderProducao() {
  const date = dashboardFilters.destinos.data;
  const plans = productionDemandPlans(date);
  const totalRefeicoes = plans.reduce((sum, item) => sum + (Number(item.quantidade) || 0), 0);
  const marmitas = plans.reduce((sum, item) => sum + (Number(item.marmitas) || 0), 0);
  const transporte = plans.filter((item) => item.modalidade === "Transporte").reduce((sum, item) => sum + (Number(item.quantidade) || 0), 0);
  const granel = plans.reduce((sum, item) => sum + (Number(item.granel) || 0), 0);
  const selected = plans.find((item, index) => isSelected("producao", item.id, index)) || plans[0] || null;
  const productionMenu = menuForProduction(selected);
  const estimate = productionMenu ? estimateProduction(productionMenu, plans) : null;
  const hasEstimate = Number(estimate?.total) > 0;
  const productionRows = [
    { componente: "Proteína", quantidade: formatEstimate(estimate?.proteina), percapita: "Base do cardápio", status: hasEstimate ? "Planejado" : "Sem previsão" },
    { componente: "Arroz", quantidade: formatEstimate(estimate?.arroz), percapita: "Regra cadastrada", status: hasEstimate ? "Planejado" : "Sem previsão" },
    { componente: "Feijão", quantidade: formatEstimate(estimate?.feijao), percapita: "Regra cadastrada", status: hasEstimate ? "Planejado" : "Sem previsão" },
    { componente: "Guarnição", quantidade: formatEstimate(estimate?.guarnicao), percapita: "Regra cadastrada", status: hasEstimate ? "Planejado" : "Sem previsão" },
    { componente: "Salada", quantidade: formatEstimate(estimate?.salada), percapita: "Regra cadastrada", status: hasEstimate ? "Planejado" : "Sem previsão" },
    { componente: "Sobremesa", quantidade: `${Number(estimate?.sobremesa || 0).toLocaleString("pt-BR")} porções`, percapita: "Porções previstas", status: hasEstimate ? "Planejado" : "Sem previsão" }
  ];

  return `
    ${demandStatus(date)}
    ${pageHead("producao", '<button class="secondary-button" type="button" data-action="importar-producao">Importar mapa</button><button class="primary-button" type="button" data-action="novo-mapa">Novo mapa</button>')}
    <section class="filter-panel destination-filter-panel">
      <label>Data<input type="date" value="${escapeHtml(date)}" data-filter-page="destinos" data-filter-key="data"></label>
    </section>
    ${kpiGrid([
      ["▧", totalRefeicoes, "refeições planejadas", "mapa, censo e extras aprovados"],
      ["▣", marmitas, "marmitas a montar", "local e transporte"],
      ["⇄", transporte, "transportadas", "destinos flexíveis"],
      ["◫", granel, "granel/cuba", "produção em cuba"]
    ])}
    <section class="dashboard-grid">
      <div class="stack">
        ${panel("Mapa diário de produção", "Por refeição, público, destino e modalidade", table(
          ["Data", "Tipo", "Refeição", "Destino", "Público", "Modalidade", "Qtd", "Marmitas", "Granel", "Status"],
          plans.map((item, index) => `
            <tr class="${isSelected("producao", item.id, index) ? "selected" : ""}" data-row-type="producao" data-row-id="${escapeHtml(item.id)}">
              <td>${escapeHtml(item.data || formatDatePt(item.dataIso))}</td>
              <td>${escapeHtml(item.tipoDia || item.origemDemanda || "—")}</td>
              <td>${escapeHtml(item.refeicao)}</td>
              <td>${escapeHtml(item.destino)}</td>
              <td>${escapeHtml(item.publico)}</td>
              <td>${escapeHtml(item.modalidade)}</td>
              <td>${escapeHtml(item.quantidade)}</td>
              <td>${escapeHtml(item.marmitas)}</td>
              <td>${escapeHtml(item.granel)}</td>
              <td>${chip(item.status)}</td>
            </tr>
          `)
        ))}
        ${panel("Itens calculados para separação", "Per capita aplicado aos componentes do cardápio", table(
          ["Componente", "Refeição", "Destino", "Quantidade", "Per capita", "Status"],
          productionRows.map((item) => `
            <tr>
              <td>${escapeHtml(item.componente)}</td>
              <td>${escapeHtml(selected?.refeicao || "—")}</td>
              <td>${escapeHtml(selected?.destino || "—")}</td>
              <td>${escapeHtml(item.quantidade)}</td>
              <td>${escapeHtml(item.percapita)}</td>
              <td>${chip(item.status)}</td>
            </tr>
          `)
        ))}
      </div>
      ${detailPanel("Mapa selecionado", selected?.destino || "Nenhum atendimento", selected ? `${selected.data || formatDatePt(selected.dataIso)} · ${selected.refeicao || "Sem refeição"}` : "Cadastre o primeiro mapa de produção", [
        ["Tipo de dia", selected?.tipoDia || "Não informado"],
        ["Público", selected?.publico || "Não informado"],
        ["Modalidade", selected?.modalidade || "Não informada"],
        ["Quantidade", selected?.quantidade ?? 0],
        ["Marmitas", selected?.marmitas ?? 0],
        ["Granel/cuba", selected?.granel ?? 0],
        ["Responsável", selected?.responsavel || "Não informado"],
        ["Status", selected?.status || "Sem registro"],
        ["Previsão", estimate?.resumo || "Sem regra de per capita"]
      ], selected?.origemDemanda ? ["Gerar compra", "Exportar"] : selected ? ["Editar", "Gerar compra", "Exportar"] : [])}
    </section>
  `;
}

function filteredDeliveries() {
  const filters = dashboardFilters.entregas;
  const search = String(filters.busca || "").trim().toLowerCase();
  return currentData.deliveries.filter((item) => {
    const category = purchaseCategory(item.categoria, item.item);
    if (filters.categoria !== "todas" && category !== filters.categoria) return false;
    if (filters.status !== "todos" && slugify(item.status || "Aguardando") !== filters.status) return false;
    if (search && ![item.pedido, item.item, item.fornecedor, item.obs].join(" ").toLowerCase().includes(search)) return false;
    return true;
  });
}

function renderPurchaseCategoryTabs(page, selectedCategory) {
  return `<div class="tabs purchase-category-tabs"><button class="${selectedCategory === "todas" ? "active" : ""}" type="button" data-filter-page="${page}" data-filter-key="categoria" data-filter-value="todas">Todas</button>${purchaseCategories.map((category) => `<button class="${selectedCategory === category ? "active" : ""}" type="button" data-filter-page="${page}" data-filter-key="categoria" data-filter-value="${escapeHtml(category)}">${escapeHtml(category)}</button>`).join("")}</div>`;
}

function renderEntregas() {
  const filters = dashboardFilters.entregas;
  const deliveries = filteredDeliveries();
  const atrasadas = currentData.deliveries.filter((item) => item.status === "Atrasado").length;
  const parciais = currentData.deliveries.filter((item) => item.status === "Entregue parcial").length;
  const entregues = currentData.deliveries.filter((item) => item.status === "Entregue").length;
  const incompleteItems = deliveries.filter((item) => (Number(item.qtdEntregue) || 0) < (Number(item.qtdPedida) || 0)).length;
  const selected = currentData.deliveries.find((item, index) => isSelected("entregas", item.id, index)) || deliveries[0] || currentData.deliveries[0] || {};
  const statuses = [...new Set(currentData.deliveries.map((item) => item.status).filter(Boolean))];
  const alreadyStocked = Number(selected.qtdEnviadaEstoque) || (selected.enviadoAoEstoque ? Number(selected.qtdEntregue) || 0 : 0);
  return `
    ${pageHead("entregas", '<button class="secondary-button" type="button" data-action="exportar">Exportar</button><button class="primary-button" type="button" data-action="nova-conferencia">Nova conferência</button>')}
    ${renderPurchaseCategoryTabs("entregas", filters.categoria)}
    <section class="filter-panel purchase-filter-panel">
      <label>Status<select data-filter-page="entregas" data-filter-key="status"><option value="todos">Todos os status</option>${statuses.map((status) => `<option value="${slugify(status)}" ${filters.status === slugify(status) ? "selected" : ""}>${escapeHtml(status)}</option>`).join("")}</select></label>
      <label class="purchase-search-field">Busca<input type="search" value="${escapeHtml(filters.busca)}" placeholder="Pedido, item, fornecedor ou observação" data-purchase-search="entregas"></label>
    </section>
    ${kpiGrid([
      ["⇄", deliveries.length, "itens exibidos", `${currentData.deliveries.length} monitorados`],
      ["!", atrasadas, "atrasados", "precisam cobrança"],
      ["◷", parciais, "entregas parciais", `${incompleteItems} itens ainda incompletos`],
      ["✓", entregues, "entregues", "aptos para o estoque"]
    ])}
    <section class="dashboard-grid purchase-dashboard-grid">
      <div class="stack">
        ${panel("Conferência item a item", "Controle de entrega, falta e divergência conforme as planilhas", deliveries.length ? table(
          ["Data", "Categoria", "Item", "Qtd.", "UN", "Pedido / justificativa", "Entregue", "Faltante", "Status", "Fornecedor", "Obs."],
          deliveries.map((item) => {
            const missingItem = Math.max((Number(item.qtdPedida) || 0) - (Number(item.qtdEntregue) || 0), 0);
            return `<tr class="${item.id === selected.id ? "selected" : ""}" data-row-type="entregas" data-row-id="${escapeHtml(item.id)}"><td>${escapeHtml(item.data)}</td><td>${chip(purchaseCategory(item.categoria, item.item))}</td><td><strong>${escapeHtml(item.item)}</strong></td><td>${escapeHtml(item.qtdPedida)}</td><td>${escapeHtml(item.unidade)}</td><td>${escapeHtml(item.pedido)}</td><td>${escapeHtml(item.qtdEntregue || 0)}</td><td>${missingItem.toLocaleString("pt-BR")}</td><td>${chip(item.status)}</td><td>${escapeHtml(item.fornecedor || "A definir")}</td><td>${escapeHtml(item.obs || "-")}</td></tr>`;
          })
        ) : '<div class="operational-empty"><strong>Nenhum item encontrado</strong><span>Ajuste a categoria ou registre uma nova conferência.</span><button class="primary-button" type="button" data-action="nova-conferencia">Nova conferência</button></div>')}
      </div>
      ${detailPanel("Item selecionado", selected.item || "Sem item", selected.pedido || "Sem pedido", [
        ["Categoria", purchaseCategory(selected.categoria, selected.item)],
        ["Fornecedor", selected.fornecedor || "A definir"],
        ["Quantidade pedida", `${selected.qtdPedida || 0} ${selected.unidade || ""}`],
        ["Quantidade entregue", `${selected.qtdEntregue || 0} ${selected.unidade || ""}`],
        ["Faltante", `${Math.max(Number(selected.qtdPedida || 0) - Number(selected.qtdEntregue || 0), 0).toLocaleString("pt-BR")} ${selected.unidade || ""}`],
        ["Já enviado ao estoque", `${alreadyStocked.toLocaleString("pt-BR")} ${selected.unidade || ""}`],
        ["Status", selected.status || "Aguardando"],
        ["Observação", selected.obs || "Sem observação"]
      ], ["Editar", "Marcar entregue", "Registrar parcial", "Enviar ao estoque"])}
    </section>`;
}

function invoiceDueState(invoice) {
  if (invoice?.status === "Lançada") return { label: "Concluída", tone: "ok", days: null };
  const due = parsePtDate(invoice?.vencimento);
  if (Number.isNaN(due.getTime())) return { label: "Sem vencimento", tone: "warning", days: null };
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  const days = Math.ceil((due.getTime() - today.getTime()) / 86400000);
  if (days < 0) return { label: `Vencida há ${Math.abs(days)} dia(s)`, tone: "danger", days };
  if (days === 0) return { label: "Vence hoje", tone: "danger", days };
  if (days <= 7) return { label: `Vence em ${days} dia(s)`, tone: "warning", days };
  return { label: "No prazo", tone: "ok", days };
}

function filteredInvoices() {
  const filters = dashboardFilters.notas;
  const search = String(filters.busca || "").trim().toLowerCase();
  return currentData.invoices.filter((invoice) => {
    if (filters.mes !== "todos" && invoice.mes !== filters.mes) return false;
    if (filters.categoria !== "todas" && invoice.categoria !== filters.categoria) return false;
    const due = invoiceDueState(invoice);
    if (filters.status === "pendentes" && invoice.status === "Lançada") return false;
    if (filters.status === "lancadas" && invoice.status !== "Lançada") return false;
    if (filters.status === "vencidas" && due.tone !== "danger") return false;
    if (filters.status === "sem-oc" && invoice.oc && String(invoice.oc).toLowerCase() !== "criar") return false;
    if (search) {
      const haystack = [invoice.numero, invoice.fornecedor, invoice.cnpj, invoice.resumo, invoice.chave, invoice.oc].join(" ").toLowerCase();
      if (!haystack.includes(search)) return false;
    }
    return true;
  });
}

function renderNotas() {
  const invoices = filteredInvoices();
  const abertas = currentData.invoices.filter((item) => item.status !== "Lançada").length;
  const vencidas = currentData.invoices.filter((item) => invoiceDueState(item).tone === "danger").length;
  const semOc = currentData.invoices.filter((item) => !item.oc || String(item.oc).toLowerCase() === "criar").length;
  const total = invoices.reduce((sum, item) => sum + parseNumber(item.valor), 0);
  const selected = currentData.invoices.find((item, index) => isSelected("notas", item.id, index)) || invoices[0] || currentData.invoices[0] || {};
  const months = [...new Set(currentData.invoices.map((item) => item.mes).filter(Boolean))];
  const categories = [...new Set(currentData.invoices.map((item) => item.categoria).filter(Boolean))].sort();
  const selectedDue = invoiceDueState(selected);
  return `
    ${pageHead("notas", '<button class="secondary-button" type="button" data-action="importar-xml">Importar XML</button><button class="primary-button" type="button" data-action="nova-nota">Nova nota</button>')}
    <section class="filter-panel invoice-filter-panel">
      <label>Mês<select data-filter-page="notas" data-filter-key="mes"><option value="todos">Todos</option>${months.map((month) => `<option value="${escapeHtml(month)}" ${dashboardFilters.notas.mes === month ? "selected" : ""}>${escapeHtml(month)}</option>`).join("")}</select></label>
      <label>Categoria<select data-filter-page="notas" data-filter-key="categoria"><option value="todas">Todas</option>${categories.map((category) => `<option value="${escapeHtml(category)}" ${dashboardFilters.notas.categoria === category ? "selected" : ""}>${escapeHtml(category)}</option>`).join("")}</select></label>
      <label>Status<select data-filter-page="notas" data-filter-key="status"><option value="todos">Todos</option><option value="pendentes" ${dashboardFilters.notas.status === "pendentes" ? "selected" : ""}>Pendentes</option><option value="lancadas" ${dashboardFilters.notas.status === "lancadas" ? "selected" : ""}>Lançadas</option><option value="vencidas" ${dashboardFilters.notas.status === "vencidas" ? "selected" : ""}>Vencidas</option><option value="sem-oc" ${dashboardFilters.notas.status === "sem-oc" ? "selected" : ""}>Sem OC</option></select></label>
      <label class="invoice-search-field">Busca<input type="search" value="${escapeHtml(dashboardFilters.notas.busca)}" placeholder="NF, fornecedor, CNPJ, chave ou OC" data-invoice-search></label>
    </section>
    ${kpiGrid([
      ["▥", invoices.length, "notas exibidas", `${currentData.invoices.length} cadastradas`],
      ["$", `R$ ${total.toLocaleString("pt-BR", { minimumFractionDigits: 2 })}`, "valor filtrado", "soma das notas exibidas"],
      ["!", vencidas, "vencidas pendentes", "exigem prioridade"],
      ["▣", semOc, "sem OC vinculada", `${abertas} pendentes no fluxo`]
    ])}
    <section class="invoice-workflow-strip">
      <article><span>1</span><div><strong>Dados da NF</strong><small>Recebimento, fornecedor e chave</small></div></article>
      <article><span>2</span><div><strong>Controle da OC</strong><small>Número e correção acompanhados</small></div></article>
      <article><span>3</span><div><strong>Lançamento</strong><small>Status financeiro independente da OC</small></div></article>
    </section>
    <section class="dashboard-grid invoice-dashboard-grid">
      <div class="stack">
        ${panel("Controle de notas fiscais", "Recebimento, vencimento, OC, correção e lançamento", invoices.length ? table(
          ["Receb.", "NF", "Fornecedor", "Conteúdo", "Valor", "Parcelas", "Vencimento", "Prazo", "Categoria", "Correção", "Status", "OC"],
          invoices.map((item) => {
            const due = invoiceDueState(item);
            return `<tr class="${item.id === selected.id ? "selected" : ""}" data-row-type="notas" data-row-id="${escapeHtml(item.id)}">
              <td>${escapeHtml(item.recebimento)}</td><td><strong>${escapeHtml(item.numero)}</strong></td><td>${escapeHtml(item.fornecedor)}</td><td>${escapeHtml(item.resumo)}</td><td>${escapeHtml(item.valor)}</td><td>${escapeHtml(item.parcelas || "1x")}</td><td>${escapeHtml(item.vencimento)}</td><td>${chip(due.label)}</td><td>${chip(item.categoria)}</td><td>${chip(item.correcao || "Pendente")}</td><td>${chip(item.status || "Pendente OC")}</td><td>${escapeHtml(item.oc || "Criar")}</td>
            </tr>`;
          })
        ) : '<div class="operational-empty"><strong>Nenhuma nota encontrada</strong><span>Ajuste os filtros ou cadastre uma nova nota fiscal.</span><button class="primary-button" type="button" data-action="nova-nota">Cadastrar nota</button></div>')}
      </div>
      ${detailPanel("Nota selecionada", selected.fornecedor || "Sem nota", selected.numero ? `NF ${selected.numero}` : "", [
        ["Conteúdo", selected.resumo || "Não informado"],
        ["CNPJ", selected.cnpj || "Não informado"],
        ["Valor", selected.valor || "R$ 0,00"],
        ["Vencimento", `${selected.vencimento || "Não informado"} · ${selectedDue.label}`],
        ["Categoria", selected.categoria || "Não informada"],
        ["Parcelas", selected.parcelas || "1x"],
        ["Correção OC", selected.correcao || "Pendente"],
        ["Número da OC", selected.oc || "Não vinculada"],
        ["Status", selected.status || "Pendente OC"],
        ["Chave de acesso", selected.chave || "Não informada"]
      ], ["Editar", "Criar OC", "Marcar lançada", "Exportar"])}
    </section>`;
}

function productionPlanDateIso(plan) {
  if (plan?.dataIso) return String(plan.dataIso).slice(0, 10);
  const match = String(plan?.data || "").match(/^(\d{2})\/(\d{2})\/(\d{4})$/);
  return match ? `${match[3]}-${match[2]}-${match[1]}` : "";
}

function demandSourceWarnings(date) {
  if (isDemoMode() || !OperationalPlanning.validDate(date)) return [];
  const sources = currentData.demandSources;
  const missing = [];
  if (!sources?.dates?.includes(date)) missing.push("censo da data");
  if (!sources?.extras) missing.push("refeições extras");
  if (!sources?.map) missing.push("mapa de produção");
  return missing.length ? [`Demanda parcial. Dados indisponíveis: ${missing.join(", ")}.`] : [];
}

function demandStatus(date) {
  const warning = demandSourceWarnings(date)[0];
  return warning ? `<p class="muted" role="status">${escapeHtml(warning)}</p>` : "";
}

function productionDemandPlans(date) {
  if (!OperationalPlanning.validDate(date)) return [];
  const destinations = new Map((currentData.destinations || []).map((item) => [item.id, item]));
  const plans = currentData.productionPlans
    .filter((plan) => productionPlanDateIso(plan) === date)
    .map((plan) => ({
      ...plan,
      dataIso: productionPlanDateIso(plan),
      unidadeId: plan.unidadeId || destinations.get(plan.destinoId)?.unidadeId,
      destino: plan.destino || destinations.get(plan.destinoId)?.nome
    }));
  return OperationalPlanning.consolidatedMeals({
    plans,
    census: (currentData.censusRecords || []).filter((record) => record.data === date).map(censusPilotRecord),
    extras: (currentData.mealRequests || []).filter((request) => request.dataServico === date),
    units: currentData.units || []
  });
}

function destinationPlansForSelection() {
  const { data, refeicao } = dashboardFilters.destinos;
  return productionDemandPlans(data)
    .filter((plan) => OperationalPlanning.mealKey(plan.refeicao) === OperationalPlanning.mealKey(refeicao));
}

function destinationAudienceSummary(plans) {
  const summary = {
    colaboradoresLocal: 0,
    colaboradoresExternos: 0,
    pacientesLocal: 0,
    pacientesExternos: 0,
    acompanhantes: 0,
    extras: 0,
    outros: 0,
    marmitas: 0,
    granel: 0,
    dietas: Object.create(null)
  };
  plans.forEach((plan) => {
    const quantity = Number(plan.quantidade) || 0;
    const audience = OperationalPlanning.mealAudience(plan.publico);
    const external = String(plan.publico || "").toLowerCase().includes("extern");
    if (audience === "colaborador") summary[external ? "colaboradoresExternos" : "colaboradoresLocal"] += quantity;
    if (audience === "paciente") summary[external ? "pacientesExternos" : "pacientesLocal"] += quantity;
    if (audience === "acompanhante") summary.acompanhantes += quantity;
    if (audience === "extra" || audience === "outro") summary.extras += quantity;
    if (audience === "outro") summary.outros += quantity;
    summary.marmitas += Number(plan.marmitas) || 0;
    summary.granel += Number(plan.granel) || 0;
    const diet = plan.dieta || "Geral";
    summary.dietas[diet] = (summary.dietas[diet] || 0) + quantity;
  });
  summary.colaboradores = summary.colaboradoresLocal + summary.colaboradoresExternos;
  summary.pacientes = summary.pacientesLocal + summary.pacientesExternos;
  summary.total = summary.colaboradores + summary.pacientes + summary.acompanhantes + summary.extras;
  return summary;
}

function destinationPerCapitaProjection(plans) {
  const units = new Map(plans.filter(plan => plan.unidadeId).map(plan => [plan.unidadeId, plan]));
  return [...units.values()].flatMap(plan => {
    const menu = menuForProduction(plan);
    if (!menu) return [];
    const estimate = estimateProduction(menu, plans);
    const unit = menu.unidadeNome || menu.unidadeId;
    return [
      ["Proteína dos colaboradores", menu.prato, estimate.colaboradores, estimate.proteinaColaborador],
      ["Proteína dos pacientes e extras", menu.proteinaPaciente, estimate.pacientes, estimate.proteinaPaciente],
      ["Guarnição dos colaboradores", menu.guarnicao, estimate.colaboradores, estimate.guarnicaoColaborador],
      ["Guarnição dos pacientes e extras", menu.guarnicaoPaciente, estimate.pacientes, estimate.guarnicaoPaciente],
      ["Salada", menu.salada, estimate.total, estimate.salada]
    ].filter(([, recipe, people]) => recipe && people > 0).map(([label, recipe, people, quantity]) => ({
      label: `${label} · ${recipe} · ${unit}`, people, quantity, factor: quantity / people,
      source: quantity > 0 ? "Per capita do cardápio" : "Revisar per capita"
    }));
  });
}

const mealRequestStatuses = {
  PENDENTE_APROVACAO: { label: "Aguardando aprovação", tone: "warning" },
  APROVADA: { label: "Aprovada", tone: "ok" },
  RECUSADA: { label: "Recusada", tone: "danger" },
  EM_PREPARO: { label: "Em preparo", tone: "warning" },
  SERVIDA: { label: "Servida", tone: "ok" },
  CANCELADA: { label: "Cancelada", tone: "danger" }
};

function mealRequestStatusMeta(status) {
  return mealRequestStatuses[status] || { label: status || "Sem status", tone: "neutral" };
}

function mealRequestStatusChip(status) {
  const meta = mealRequestStatusMeta(status);
  return `<span class="meal-request-status ${meta.tone}">${escapeHtml(meta.label)}</span>`;
}

function mealRequestTimestamp(value) {
  const timestamp = Number(value || 0);
  if (!timestamp) return "Não registrado";
  return new Date(timestamp).toLocaleString("pt-BR", { dateStyle: "short", timeStyle: "short" });
}

function mealRequestFilteredRecords() {
  const filters = dashboardFilters.solicitacoes;
  const search = String(filters.busca || "").trim().toLowerCase();
  return (currentData.mealRequests || []).filter((item) => {
    if (filters.unidade !== "todas" && item.unidadeId !== filters.unidade && item.unidadeNome !== filters.unidade) return false;
    if (filters.status !== "todos" && item.status !== filters.status) return false;
    if (filters.refeicao !== "todas" && normalizeTurno(item.refeicao) !== normalizeTurno(filters.refeicao)) return false;
    if (search && ![item.protocolo, item.beneficiarioNome, item.local, item.setorNome, item.dieta, item.criadoPorNome].join(" ").toLowerCase().includes(search)) return false;
    return true;
  }).sort((a, b) => Number(b.criadoEm || 0) - Number(a.criadoEm || 0));
}

function mealRequestActionButtons(item) {
  if (!item) return "";
  if (item.status === "PENDENTE_APROVACAO") {
    return `<button class="primary-button" type="button" data-meal-request-status="APROVADA">Aprovar</button><button class="secondary-button danger" type="button" data-meal-request-status="RECUSADA">Recusar</button>`;
  }
  if (item.status === "APROVADA") {
    return `<button class="primary-button" type="button" data-meal-request-status="EM_PREPARO">Iniciar preparo</button><button class="secondary-button danger" type="button" data-meal-request-status="CANCELADA">Cancelar</button>`;
  }
  if (item.status === "EM_PREPARO") {
    return `<button class="primary-button" type="button" data-meal-request-status="SERVIDA">Registrar como servida</button><button class="secondary-button danger" type="button" data-meal-request-status="CANCELADA">Cancelar</button>`;
  }
  return "";
}

function mealRequestDetail(item) {
  if (!item) return '<aside class="meal-request-detail panel"><div class="operational-empty"><strong>Selecione uma solicitação</strong><span>Os dados pessoais ficam visíveis somente para usuários autorizados.</span></div></aside>';
  return `
    <aside class="meal-request-detail panel">
      <div class="meal-request-detail-head"><div><span>${escapeHtml(item.protocolo || item.id)}</span><h2>${escapeHtml(item.beneficiarioNome || "Beneficiário")}</h2><p>${escapeHtml(item.setorNome || "Setor não informado")} · ${escapeHtml(item.unidadeNome || "Unidade")}</p></div>${mealRequestStatusChip(item.status)}</div>
      <dl class="meal-request-data">
        <div><dt>Idade</dt><dd>${escapeHtml(item.beneficiarioIdade || "Não informada")}</dd></div>
        <div><dt>Local</dt><dd>${escapeHtml([item.localTipo, item.local].filter(Boolean).join(" · ") || "Não informado")}</dd></div>
        <div><dt>Refeição</dt><dd>${escapeHtml(item.refeicao || "Não informada")} · ${escapeHtml(formatDatePt(item.dataServico || dateIsoFromToday(0)))}</dd></div>
        <div><dt>Dieta</dt><dd>${escapeHtml(item.dieta || "Geral")}</dd></div>
        <div><dt>Plantão</dt><dd>${escapeHtml(item.plantao || "Não informado")}</dd></div>
        <div><dt>Refeições</dt><dd>${Number(item.quantidadeRefeicoes || (item.acompanhante ? 2 : 1))}</dd></div>
      </dl>
      ${item.acompanhante ? `<section class="meal-request-companion"><strong>Acompanhante</strong><p>${escapeHtml(item.acompanhanteNome || "Nome não informado")} · ${escapeHtml(item.acompanhanteIdade || "idade não informada")}</p></section>` : ""}
      ${item.observacao ? `<section class="meal-request-note"><strong>Observação alimentar</strong><p>${escapeHtml(item.observacao)}</p></section>` : ""}
      <section class="meal-request-audit">
        <div><i data-lucide="file-plus-2"></i><span><strong>Criada por ${escapeHtml(item.criadoPorNome || "Usuário")}</strong><small>${escapeHtml(mealRequestTimestamp(item.criadoEm))}</small></span></div>
        ${item.aprovadoPorNome ? `<div><i data-lucide="badge-check"></i><span><strong>Aprovada por ${escapeHtml(item.aprovadoPorNome)}</strong><small>${escapeHtml(mealRequestTimestamp(item.aprovadoEm))}</small></span></div>` : ""}
        ${item.servidoPorNome ? `<div><i data-lucide="circle-check-big"></i><span><strong>Servida por ${escapeHtml(item.servidoPorNome)}</strong><small>${escapeHtml(mealRequestTimestamp(item.servidoEm))}</small></span></div>` : ""}
      </section>
      <div class="meal-request-actions">${mealRequestActionButtons(item)}</div>
    </aside>`;
}

function renderMealRequests() {
  const records = mealRequestFilteredRecords();
  const all = currentData.mealRequests || [];
  let selected = all.find((item) => item.id === selectedRows.solicitacoes) || records[0] || all[0];
  if (selected) selectedRows.solicitacoes = selected.id;
  const config = currentData.mealRequestConfig || defaultMealRequestConfig();
  const approvedDemand = all.filter((item) => ["APROVADA", "EM_PREPARO", "SERVIDA"].includes(item.status)).reduce((sum, item) => sum + Number(item.quantidadeRefeicoes || 1), 0);
  const enabledSectors = Object.entries(config.setores || {}).filter(([, value]) => value.ativo !== false);
  return `
    ${pageHead("solicitacoes", '<button class="secondary-button" type="button" data-action="configurar-solicitacoes">Configurar setores</button><button class="primary-button" type="button" data-action="nova-solicitacao-refeicao"><i data-lucide="plus"></i>Nova solicitação</button>')}
    ${kpiGrid([
      ["!", all.filter((item) => item.status === "PENDENTE_APROVACAO").length, "aguardando aprovação", "validação clínica pendente"],
      ["▤", all.filter((item) => item.status === "APROVADA").length, "aguardando preparo", "fila liberada para copeiragem"],
      ["✓", all.filter((item) => item.status === "SERVIDA").length, "servidas", "atendimentos concluídos"],
      ["+", approvedDemand, "refeições na demanda", "beneficiários e acompanhantes"]
    ])}
    <section class="meal-request-sector-strip">
      <div><strong>Setores habilitados para solicitar</strong><span>O acesso pode ser ajustado também individualmente no cadastro do usuário.</span></div>
      <div>${enabledSectors.map(([id, sector]) => `<span class="sector-access-chip ${sector.criar ? "enabled" : "disabled"}">${escapeHtml(sector.nome)} · ${sector.criar ? "liberado" : "bloqueado"}</span>`).join("")}</div>
    </section>
    <section class="filter-panel meal-request-filters">
      <label>Unidade<select data-filter-page="solicitacoes" data-filter-key="unidade"><option value="todas">Todas</option>${currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${dashboardFilters.solicitacoes.unidade === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`).join("")}</select></label>
      <label>Status<select data-filter-page="solicitacoes" data-filter-key="status"><option value="todos">Todos</option>${Object.entries(mealRequestStatuses).map(([value, meta]) => `<option value="${value}" ${dashboardFilters.solicitacoes.status === value ? "selected" : ""}>${escapeHtml(meta.label)}</option>`).join("")}</select></label>
      <label>Refeição<select data-filter-page="solicitacoes" data-filter-key="refeicao"><option value="todas">Todas</option><option value="Almoço" ${dashboardFilters.solicitacoes.refeicao === "Almoço" ? "selected" : ""}>Almoço</option><option value="Jantar" ${dashboardFilters.solicitacoes.refeicao === "Jantar" ? "selected" : ""}>Jantar</option></select></label>
      <label class="filter-search">Buscar<input type="search" value="${escapeHtml(dashboardFilters.solicitacoes.busca)}" placeholder="Protocolo, setor, local ou dieta" data-filter-page="solicitacoes" data-filter-key="busca"></label>
    </section>
    <section class="meal-request-workspace">
      <div class="meal-request-list panel">
        <div class="panel-head"><div><h2>Fila operacional</h2><span>${records.length} solicitação(ões) conforme os filtros</span></div></div>
        ${records.length ? `<div class="meal-request-table-wrap"><table><thead><tr><th>Protocolo</th><th>Beneficiário</th><th>Setor / local</th><th>Refeição</th><th>Dieta</th><th>Qtd.</th><th>Status</th></tr></thead><tbody>${records.map((item) => `<tr class="${item.id === selected?.id ? "selected" : ""}" data-row-type="solicitacoes" data-row-id="${escapeHtml(item.id)}"><td><strong>${escapeHtml(item.protocolo || item.id)}</strong><small>${escapeHtml(mealRequestTimestamp(item.criadoEm))}</small></td><td>${escapeHtml(item.beneficiarioNome || "Não informado")}</td><td>${escapeHtml(item.setorNome || "-")}<small>${escapeHtml(item.local || "Sem local")}</small></td><td>${escapeHtml(item.refeicao || "-")}<small>${escapeHtml(item.plantao || "-")}</small></td><td>${escapeHtml(item.dieta || "Geral")}</td><td><strong>${Number(item.quantidadeRefeicoes || 1)}</strong></td><td>${mealRequestStatusChip(item.status)}</td></tr>`).join("")}</tbody></table></div>` : '<div class="operational-empty"><strong>Nenhuma solicitação encontrada</strong><span>Ajuste os filtros ou abra uma nova solicitação.</span></div>'}
      </div>
      ${mealRequestDetail(selected)}
    </section>`;
}

const censusStatuses = {
  PENDENTE: "Pendente",
  DADOS_PENDENTES: "Dados pendentes",
  SERVIDO: "Servido",
  NAO_SERVIDO: "Não servido",
  SUSPENSO: "Suspenso",
  CANCELADO: "Cancelado",
  ALTA: "Alta",
  SAIU_CENSO: "Saiu do censo",
  TRANSFERIDO: "Transferido"
};

function normalizeCensusRecord(item = {}) {
  return {
    ...item,
    id: item.id || item.key || "",
    unidadeId: item.unidadeId || "",
    unidadeNome: item.unidadeNome || "Unidade",
    setorId: item.setorId || "sem_setor",
    setorNome: item.setorNome || "Setor não informado",
    pessoaTipo: String(item.pessoaTipo || "PACIENTE").toUpperCase(),
    nomeExibicao: item.nomeExibicao || "Identificação não informada",
    refeicao: item.refeicao || "Refeição",
    dieta: item.dieta || "Dieta pendente",
    status: String(item.status || "PENDENTE").toUpperCase()
  };
}

function censusStatusChip(status) {
  return chip(censusStatuses[status] || status || "Pendente");
}

function filteredCensusRecords() {
  const filters = dashboardFilters.censo;
  return (currentData.censusRecords || []).map(censusPilotRecord).filter((item) => {
    if (filters.data && item.data !== filters.data) return false;
    if (filters.unidade !== "todas" && item.unidadeId !== filters.unidade) return false;
    if (filters.setor !== "todos" && item.setorId !== filters.setor) return false;
    if (filters.refeicao !== "todas" && item.refeicao !== filters.refeicao) return false;
    if (filters.status !== "todos" && item.status !== filters.status) return false;
    return true;
  });
}

const censusPilotStorageKey = "menugestor.censo-piloto.v1";

function censusPilotEvents(id) {
  try {
    return JSON.parse(localStorage.getItem(censusPilotStorageKey) || "{}")[id] || [];
  } catch (error) {
    return [];
  }
}

function censusPilotRecord(item) {
  if (!isDemoMode() || !item.pilotoEntregas) return item;
  const events = censusPilotEvents(item.id);
  const latestDiet = events.findLast((event) => event.tipo === "DIETA");
  const latestService = events.findLast((event) => event.tipo === "ENTREGA" || event.tipo === "NAO_ENTREGUE");
  return {
    ...item,
    dieta: latestDiet?.dieta || item.dieta,
    status: latestService ? (latestService.tipo === "ENTREGA" ? "SERVIDO" : "NAO_SERVIDO") : item.status,
    eventosPiloto: events
  };
}

function censusPilotHistory(item) {
  const count = item.eventosPiloto.filter((event) => event.tipo === "ENTREGA").length;
  const history = [...item.eventosPiloto].reverse().map((event) => {
    const label = { ENTREGA: "Entrega registrada", DIETA: "Dieta alterada", NAO_ENTREGUE: "Não entregue" }[event.tipo];
    return `<li><strong>${label}</strong> · ${escapeHtml(event.dieta)}
      <br><small>${escapeHtml(mealRequestTimestamp(event.em))} · ${escapeHtml(event.por)}</small>
      ${event.motivo ? `<br><span>${escapeHtml(event.motivo)}</span>` : ""}</li>`;
  }).join("");
  const actions = [
    ["ENTREGA", "Registrar entrega", "primary-button"],
    ["DIETA", "Trocar dieta", "secondary-button"],
    ["NAO_ENTREGUE", "Registrar não entregue", "secondary-button"]
  ];
  return `<section aria-label="Histórico do piloto">
    <p class="census-note">Piloto com dados fictícios · ${count} ${count === 1 ? "entrega" : "entregas"}</p>
    ${history ? `<ol>${history}</ol>` : '<p class="muted">Nenhum registro neste histórico.</p>'}
    <div class="census-detail-actions">
      ${actions.map(([type, label, style]) => `<button class="${style}" type="button" data-census-pilot="${type}" data-census-id="${escapeHtml(item.id)}">${label}</button>`).join("")}
    </div>
  </section>`;
}

async function updateCensusPilot(id, type) {
  if (!isDemoMode()) return;
  const original = currentData.censusRecords.find((item) => item.id === id && item.pilotoEntregas);
  if (!original || !["ENTREGA", "DIETA", "NAO_ENTREGUE"].includes(type)) return;
  try {
    const item = censusPilotRecord(original);
    let diet = item.dieta;
    let reason = "";
    if (type === "DIETA") {
      const answer = window.prompt("Nova dieta", diet);
      if (answer === null) return;
      diet = answer.trim();
      if (!diet || diet.length > 80) return showToast("Informe uma dieta de até 80 caracteres.");
      if (diet === item.dieta) return;
    } else if (type === "NAO_ENTREGUE") {
      const answer = window.prompt("Motivo de não entregar a refeição");
      if (answer === null) return;
      reason = answer.trim();
      if (!reason || reason.length > 160) return showToast("Informe um motivo de até 160 caracteres.");
    } else if (!window.confirm(`Registrar entrega para ${item.nomeExibicao} · leito ${item.leito} · ${item.refeicao} · dieta ${diet}?`)) {
      return;
    }

    const save = () => {
      if (censusPilotRecord(original).dieta !== item.dieta) {
        showToast("A dieta mudou. Revise a dieta atual e confirme novamente.");
        return;
      }
      const stored = JSON.parse(localStorage.getItem(censusPilotStorageKey) || "{}");
      stored[id] = [...(stored[id] || []), {
        tipo: type, dieta: diet, motivo: reason, em: Date.now(), por: "Equipe do piloto"
      }];
      localStorage.setItem(censusPilotStorageKey, JSON.stringify(stored));
      showToast(type === "DIETA" ? "Dieta alterada no piloto." : "Atendimento registrado no piloto.");
    };
    if (navigator.locks) await navigator.locks.request(censusPilotStorageKey, save);
    else save();
    render();
  } catch (error) {
    showToast("Não foi possível guardar o histórico do piloto neste navegador.");
  }
}

function censusDetail(item) {
  if (!item) return `<aside class="detail-panel census-detail"><div class="operational-empty"><strong>Nenhum registro selecionado</strong><span>Selecione uma pessoa na fila do censo.</span></div></aside>`;
  const canServe = item.status === "PENDENTE";
  return `<aside class="detail-panel census-detail">
    <div class="census-detail-head"><span>${escapeHtml(item.pessoaTipo === "ACOMPANHANTE" ? "Acompanhante" : "Paciente")}</span><h2>${escapeHtml(item.nomeExibicao)}</h2><p>${escapeHtml(item.setorNome)} · ${escapeHtml(item.leito || "Sem leito")}</p></div>
    <dl class="detail-list">
      <div><dt>Unidade</dt><dd>${escapeHtml(item.unidadeNome)}</dd></div>
      <div><dt>Refeição</dt><dd>${escapeHtml(item.refeicao)} · ${escapeHtml(item.horarioPrevisto || "Sem horário")}</dd></div>
      <div><dt>Dieta</dt><dd>${escapeHtml(item.dieta)}</dd></div>
      <div><dt>Plantão</dt><dd>${escapeHtml(item.plantao || "Não informado")}</dd></div>
      <div><dt>Origem</dt><dd>${escapeHtml(({ GOOGLE_SHEETS: "Google Sheets", EXCEL_URL: "Excel por link", EXCEL_MICROSOFT365: "Microsoft 365", EXCEL_ARQUIVO: "Excel", CSV_ARQUIVO: "CSV" })[item.origem] || item.origem || "Manual")}</dd></div>
      <div><dt>Sincronizado</dt><dd>${escapeHtml(mealRequestTimestamp(item.sincronizadoEm))}</dd></div>
      <div><dt>Status</dt><dd>${censusStatusChip(item.status)}</dd></div>
    </dl>
    ${item.observacaoOperacional ? `<p class="census-note">${escapeHtml(item.observacaoOperacional)}</p>` : ""}
    ${item.motivoNaoServido || item.motivo ? `<p class="census-note"><strong>Motivo:</strong> ${escapeHtml(item.motivoNaoServido || item.motivo)}</p>` : ""}
    ${item.eventosPiloto ? censusPilotHistory(item) : `<div class="census-detail-actions">
      ${canServe ? `<button class="primary-button" type="button" data-census-status="SERVIDO" data-census-id="${escapeHtml(item.id)}"><i data-lucide="circle-check"></i>Registrar servido</button><button class="secondary-button" type="button" data-census-status="NAO_SERVIDO" data-census-id="${escapeHtml(item.id)}">Não servido</button>` : ""}
    </div>`}
  </aside>`;
}

const censusExtraStatuses = {
  PENDENTE_APROVACAO: "Extra aguardando aprovação",
  APROVADA: "Extra aprovada",
  EM_PREPARO: "Extra em preparo",
  SERVIDA: "Extra servida"
};

function censusMealExtras() {
  const permissions = MenuGestorAccess;
  const manage = isDemoMode() || ["solicitacoesRefeicaoGerenciar", "solicitacoesRefeicaoAprovar"].some((key) => permissions.allowed(currentAccessProfile, key));
  const attend = permissions.allowed(currentAccessProfile, "solicitacoesRefeicaoAtender");
  if (!manage && !attend) return [];
  const plantao = currentAccessProfile?.plantao || currentAccessProfile?.horario || "Não informado";
  return (currentData.mealRequests || []).filter((item) =>
    Object.hasOwn(censusExtraStatuses, item.status) &&
    (manage || (item.status !== "PENDENTE_APROVACAO" &&
      (slugify(item.plantao) === slugify(plantao) || item.plantao === "Não informado"))) &&
    item.dataServico === dashboardFilters.censo.data
  );
}

function filteredCensusExtras(records) {
  const filters = dashboardFilters.censo;
  return records.filter((item) =>
    (filters.unidade === "todas" || filters.unidade === item.unidadeId) &&
    (filters.setor === "todos" || filters.setor === item.setorId) &&
    (filters.refeicao === "todas" || filters.refeicao === item.refeicao) &&
    (filters.status === "todos" || filters.status === item.status)
  );
}

function renderCensusExtras(records) {
  if (!records.length) return "";
  const rows = records.map((item) => `<tr>
    <td><strong>${escapeHtml(item.beneficiarioNome)}</strong>
      ${item.acompanhante ? `<small>${escapeHtml(item.acompanhanteNome || "Acompanhante")}</small>` : ""}</td>
    <td>${escapeHtml(item.unidadeNome || "Unidade")}<small>${escapeHtml([item.setorNome, item.local].filter(Boolean).join(" · "))}</small></td>
    <td>${escapeHtml(item.refeicao)}</td><td>${escapeHtml(item.dieta)}</td>
    <td>${escapeHtml(Number(item.quantidadeRefeicoes) || 1)}</td><td>${mealRequestStatusChip(item.status)}</td>
    <td><button class="secondary-button" type="button" data-action="abrir-extra-censo" data-id="${escapeHtml(item.id)}" aria-label="Abrir solicitação ${escapeHtml(item.protocolo || item.id)}">Abrir pedido</button></td>
  </tr>`);
  return `<section class="panel census-list-panel">
    <div class="panel-head"><div><h2>Pedidos de refeição extra</h2><span>Acompanhe a aprovação e o atendimento de cada pedido.</span></div></div>
    ${table(["Pessoa", "Destino", "Refeição", "Dieta", "Qtd.", "Status", "Pedido"], rows)}
  </section>`;
}

function renderCensus() {
  const records = filteredCensusRecords();
  const allForDate = (currentData.censusRecords || []).filter((item) => item.data === dashboardFilters.censo.data);
  const selected = records.find((item) => item.id === selectedRows.censo) || records[0];
  if (selected) selectedRows.censo = selected.id;
  const extrasForDate = censusMealExtras();
  const extras = filteredCensusExtras(extrasForDate);
  const sectors = [...new Map([...allForDate, ...extrasForDate].filter((item) => item.setorId).map((item) => [item.setorId, item.setorNome || "Setor"])).entries()];
  const pending = records.filter((item) => item.status === "PENDENTE").length;
  const served = records.filter((item) => item.status === "SERVIDO").length;
  const patients = records.filter((item) => item.pessoaTipo !== "ACOMPANHANTE").length;
  const companions = records.filter((item) => item.pessoaTipo === "ACOMPANHANTE").length;
  const activeExtras = extras.filter((item) => ["APROVADA", "EM_PREPARO"].includes(item.status))
    .reduce((total, item) => total + (Number(item.quantidadeRefeicoes) || 1), 0);
  const lastSync = Math.max(0, ...allForDate.map((item) => Number(item.sincronizadoEm || 0)));
  return `
    ${pageHead("censo", (canConfigureCensus() ? '<button class="primary-button" type="button" data-action="mapear-censo">Mapear planilha</button>' : "") + '<button class="secondary-button" type="button" data-action="configurar-censo"><i data-lucide="settings"></i>Integração</button><button class="primary-button" type="button" data-action="atualizar-censo"><i data-lucide="refresh-cw"></i>Atualizar dados</button>' + (pageAllowed("destinos") ? '<button class="secondary-button" type="button" data-action="ver-demanda-censo">Ver demanda em Destinos</button>' : ""))}
    <section class="census-sync-bar"><div><i data-lucide="sheet"></i><span><strong>Censo publicado</strong><small>${lastSync ? `Última leitura ${escapeHtml(mealRequestTimestamp(lastSync))}` : "Aguardando a primeira sincronização"}</small></span></div><span>${allForDate.length} registros no dia</span></section>
    <section class="filter-panel census-filter-panel">
      <label>Data<input type="date" value="${escapeHtml(dashboardFilters.censo.data)}" data-filter-page="censo" data-filter-key="data"></label>
      <label>Unidade<select data-filter-page="censo" data-filter-key="unidade"><option value="todas">Todas</option>${currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${dashboardFilters.censo.unidade === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`).join("")}</select></label>
      <label>Setor<select data-filter-page="censo" data-filter-key="setor"><option value="todos">Todos</option>${sectors.map(([id, name]) => `<option value="${escapeHtml(id)}" ${dashboardFilters.censo.setor === id ? "selected" : ""}>${escapeHtml(name)}</option>`).join("")}</select></label>
      <label>Refeição<select data-filter-page="censo" data-filter-key="refeicao"><option value="todas">Todas</option>${["Café da manhã", "Almoço", "Lanche", "Jantar", "Ceia"].map((meal) => `<option value="${meal}" ${dashboardFilters.censo.refeicao === meal ? "selected" : ""}>${meal}</option>`).join("")}</select></label>
      <label>Status<select data-filter-page="censo" data-filter-key="status"><option value="todos">Todos</option>${Object.entries({ ...censusStatuses, ...censusExtraStatuses }).map(([id, label]) => `<option value="${id}" ${dashboardFilters.censo.status === id ? "selected" : ""}>${label}</option>`).join("")}</select></label>
    </section>
    ${kpiGrid([
      ["◌", patients, "pacientes", `${companions} acompanhante(s)`],
      ["◷", pending, "aguardando serviço", `${records.length} refeições filtradas`],
      ["✓", served, "servidas", records.length ? `${Math.round(served / records.length * 100)}% da fila` : "sem registros"],
      ["+", activeExtras, "extras liberadas", "aprovadas ou em preparo"]
    ])}
    <section class="dashboard-grid census-workspace">
      <div class="panel census-list-panel">
        <div class="panel-head"><div><h2>Fila operacional</h2><span>Dados mínimos necessários para distribuição</span></div></div>
        ${records.length ? table(["Pessoa", "Leito", "Setor", "Refeição", "Dieta", "Plantão", "Status"], records.map((item) => `<tr class="${selected?.id === item.id ? "selected" : ""}" data-row-type="censo" data-row-id="${escapeHtml(item.id)}"><td><strong>${escapeHtml(item.nomeExibicao)}</strong><small>${item.pessoaTipo === "ACOMPANHANTE" ? "Acompanhante" : "Paciente"}</small></td><td>${escapeHtml(item.leito || "-")}</td><td>${escapeHtml(item.setorNome)}</td><td>${escapeHtml(item.refeicao)}<small>${escapeHtml(item.horarioPrevisto || "")}</small></td><td>${escapeHtml(item.dieta)}</td><td>${escapeHtml(item.plantao || "-")}</td><td>${censusStatusChip(item.status)}</td></tr>`)) : '<div class="operational-empty"><strong>Nenhum registro neste filtro</strong><span>Confira a data ou execute a sincronização das planilhas.</span></div>'}
      </div>
      ${censusDetail(selected)}
    </section>
    ${renderCensusExtras(extras)}`;
}

function censusDemandByDestination(records, { data, refeicao }) {
  const counts = new Map();
  const columns = { PENDENTE: "pendentes", DADOS_PENDENTES: "dadosPendentes", SERVIDO: "servidas" };
  for (const item of records) {
    if (item.data !== data || normalizeTurno(item.refeicao) !== normalizeTurno(refeicao)
        || !Object.hasOwn(columns, item.status)) continue;
    const dieta = item.status === "DADOS_PENDENTES" && (!item.dieta || item.dieta === "Dieta pendente" || (Array.isArray(item.dadosFaltantes) && item.dadosFaltantes.includes("dieta")))
      ? "Dieta a confirmar" : item.dieta || "Dieta a confirmar";
    const key = JSON.stringify([item.unidadeId || item.unidadeNome, item.setorId || item.setorNome, dieta]);
    if (!counts.has(key)) {
      counts.set(key, {
        unidade: item.unidadeNome || "Unidade",
        setor: item.setorNome || "Setor não informado",
        dieta,
        pendentes: 0,
        dadosPendentes: 0,
        servidas: 0
      });
    }
    counts.get(key)[columns[item.status]]++;
  }
  return [...counts.values()].sort((a, b) => a.unidade.localeCompare(b.unidade, "pt-BR")
    || a.setor.localeCompare(b.setor, "pt-BR") || a.dieta.localeCompare(b.dieta, "pt-BR"));
}

function renderDestinationCensusDemand(filters) {
  if (!pageAllowed("censo")) return "";
  const demand = censusDemandByDestination(currentData.censusRecords || [], filters);
  return `<section class="panel destination-service-panel" aria-label="Demanda do censo">
    <div class="panel-head"><div><h2>Demanda do censo</h2><span>Pacientes e acompanhantes por unidade, setor e dieta</span></div></div>
    ${demand.length ? table(["Unidade", "Setor", "Dieta", "A servir", "Dados pendentes", "Servidas"],
      demand.map((item) => `<tr><td>${escapeHtml(item.unidade)}</td><td>${escapeHtml(item.setor)}</td>
        <td>${escapeHtml(item.dieta)}</td><td><strong>${item.pendentes}</strong></td>
        <td>${item.dadosPendentes}</td><td>${item.servidas}</td></tr>`))
      : '<div class="operational-empty"><strong>Nenhuma demanda do censo para esta data e refeição.</strong></div>'}
  </section>`;
}

function renderDestinos() {
  const selected = currentData.destinations.find((item, index) => isSelected("destinos", item.id, index)) || currentData.destinations[0];
  const filters = dashboardFilters.destinos;
  const mainMeal = ["Almoço", "Jantar"].includes(filters.refeicao);
  const plans = destinationPlansForSelection();
  const summary = destinationAudienceSummary(plans);
  const projection = mainMeal ? destinationPerCapitaProjection(plans) : [];
  const projectedKg = projection.reduce((total, item) => total + item.quantity, 0);
  const dietRows = Object.keys(summary.dietas).sort((a, b) => a.localeCompare(b, "pt-BR"))
    .map((diet) => `<div><span>${escapeHtml(diet)}</span><strong>${summary.dietas[diet]}</strong></div>`).join("");
  const dateLabel = filters.data ? formatDatePt(filters.data) : "Todas as datas";
  return `
    ${pageHead("destinos", '<button class="secondary-button" type="button" data-action="novo-destino">Novo destino</button>' + '<button class="primary-button" type="button" data-action="novo-atendimento">Novo atendimento</button>')}
    <section class="filter-panel destination-filter-panel">
      <label>Data<input type="date" value="${escapeHtml(filters.data)}" data-filter-page="destinos" data-filter-key="data"></label>
      <label>Refeição<select data-filter-page="destinos" data-filter-key="refeicao">${OperationalPlanning.mealNames.map((meal) => `<option value="${meal}" ${filters.refeicao === meal ? "selected" : ""}>${meal}</option>`).join("")}</select></label>
      <div class="destination-filter-summary"><span>Mapa selecionado</span><strong>${escapeHtml(dateLabel)} · ${escapeHtml(filters.refeicao)}</strong></div>
    </section>
    ${demandStatus(filters.data)}
    ${renderDestinationCensusDemand(filters)}
    ${kpiGrid([
      ["◌", summary.total, "refeições no mapa", `${summary.colaboradores} colaboradores · ${summary.pacientes} pacientes`],
      ["▣", summary.marmitas, "marmitas a montar", "distribuição individual"],
      ["▤", summary.granel, "refeições em granel", "cubas para os destinos"],
      ...(mainMeal ? [["◫", `${projectedKg.toLocaleString("pt-BR", { maximumFractionDigits: 1 })} kg`, "insumos previstos", "cálculo por per capita"]] : [])
    ])}
    <section class="destination-planning-grid">
      ${panel("Público por refeição", "Quantidades locais e transportadas do mapa diário", `
        <div class="audience-summary-grid">
          <article><span>Colaboradores locais</span><strong>${summary.colaboradoresLocal}</strong></article>
          <article><span>Colaboradores externos</span><strong>${summary.colaboradoresExternos}</strong></article>
          <article><span>Pacientes locais</span><strong>${summary.pacientesLocal}</strong></article>
          <article><span>Pacientes externos</span><strong>${summary.pacientesExternos}</strong></article>
          <article><span>Acompanhantes</span><strong>${summary.acompanhantes}</strong></article>
          <article><span>Extras</span><strong>${summary.extras}</strong></article>
        </div>
        <div class="diet-summary"><h3>Dietas planejadas</h3>${dietRows}</div>
      `)}
      ${mainMeal ? panel("Previsão por per capita", "Usa os mesmos cardápios e regras de per capita de Produção", projection.length ? table(
        ["Componente", "Pessoas", "Per capita", "Previsão", "Origem"],
        projection.map((item) => `<tr><td>${escapeHtml(item.label)}</td><td>${item.people}</td><td>${item.factor.toLocaleString("pt-BR", { minimumFractionDigits: 3 })} kg</td><td><strong>${item.quantity.toLocaleString("pt-BR", { minimumFractionDigits: 2, maximumFractionDigits: 2 })} kg</strong></td><td>${chip(item.source)}</td></tr>`)
      ) : emptyState("Previsão indisponível", "Vincule o cardápio da unidade para calcular os insumos.")) : ""}
    </section>
    <section class="destination-service-panel panel">
      <div class="panel-head"><div><h2>Atendimento por destino</h2><span>Uma linha para cada público, dieta e forma de distribuição</span></div></div>
      ${plans.length ? table(
        ["Destino", "Público", "Dieta", "Modalidade", "Pessoas", "Marmitas", "Granel", "Status", ""],
        plans.map((item) => `<tr data-row-type="producao" data-row-id="${escapeHtml(item.id)}"><td>${escapeHtml(item.destino)}</td><td>${escapeHtml(item.publico)}</td><td>${escapeHtml(item.dieta || "Geral")}</td><td>${escapeHtml(item.modalidade)}</td><td><strong>${Number(item.quantidade) || 0}</strong></td><td>${Number(item.marmitas) || 0}</td><td>${Number(item.granel) || 0}</td><td>${chip(item.status || "Planejado")}</td><td>${item.origemDemanda ? escapeHtml(item.origemDemanda) : `<button class="icon-menu" type="button" data-edit-production-plan="${escapeHtml(item.id)}" aria-label="Editar atendimento">⋮</button>`}</td></tr>`)
      ) : '<div class="operational-empty"><strong>Nenhum atendimento neste mapa</strong><span>Adicione os públicos e destinos para calcular pessoas, marmitas, granel e insumos.</span><button class="primary-button" type="button" data-action="novo-atendimento">Adicionar atendimento</button></div>'}
    </section>
    <section class="dashboard-grid destination-registry-grid">
      <div class="stack">
        ${panel("Cadastro de destinos", "Ative, desative e ajuste destinos sem depender de uma lista fixa", table(
          ["Destino", "Tipo", "Distribuição", "Responsável", "Status", "Observação"],
          currentData.destinations.map((item, index) => `
            <tr class="${isSelected("destinos", item.id, index) ? "selected" : ""}" data-row-type="destinos" data-row-id="${escapeHtml(item.id)}">
              <td>${escapeHtml(item.nome)}</td>
              <td>${escapeHtml(item.tipo)}</td>
              <td>${escapeHtml(item.distribuicao || "Misto")}</td>
              <td>${escapeHtml(item.responsavel)}</td>
              <td>${chip(item.ativo ? "Ativo" : "Inativo")}</td>
              <td>${escapeHtml(item.observacao)}</td>
            </tr>`)
        ))}
      </div>
      ${detailPanel("Destino selecionado", selected?.nome || "Sem destino", selected?.tipo || "flexível", [
        ["Responsável", selected?.responsavel || "A definir"],
        ["Distribuição padrão", selected?.distribuicao || "Misto"],
        ["Status", selected?.ativo ? "Ativo" : "Inativo"],
        ["Observação", selected?.observacao || "Sem observação"],
        ["Atendimentos no período", plans.filter((plan) => plan.destinoId === selected?.id || plan.destino === selected?.nome).reduce((sum, plan) => sum + (Number(plan.quantidade) || 0), 0)],
        ["Histórico", selected?.ativo ? "Em uso na operação" : "Mantido para retomada futura"]
      ], [selected?.ativo ? "Desativar" : "Ativar", "Editar"])}
    </section>`;
}

function renderPerCapita() {
  const selected = currentData.perCapitas.find((item, index) => isSelected("percapita", item.id, index)) || currentData.perCapitas[0] || null;
  const previewMenu = currentData.menus[0];
  const productionEstimate = previewMenu ? estimateProduction(previewMenu) : null;
  return `
    ${pageHead("percapita", '<button class="secondary-button" type="button" data-action="importar-percapita">Importar tabela</button><button class="primary-button" type="button" data-action="novo-percapita">Novo per capita</button>')}
    ${kpiGrid([
      ["◫", currentData.perCapitas.length, "regras de cálculo", "ativas"],
      ["▤", currentData.rotatingMenus.length, "dias no rotativo", "base importada"],
      ["⇄", currentData.destinations.filter((item) => item.ativo).length, "destinos ativos", "flexíveis"],
      ["□", new Set(currentData.perCapitas.map((item) => item.grupo).filter(Boolean)).size, "grupos de per capita", "categorias cadastradas"]
    ])}
    <section class="dashboard-grid">
      <div class="stack">
        ${panel("Tabela de per capita", "Por grupo, item, preparo e público", table(
          ["Grupo", "Item", "Preparo", "Valor", "Público", "Status"],
          currentData.perCapitas.map((item, index) => `
            <tr class="${isSelected("percapita", item.id, index) ? "selected" : ""}" data-row-type="percapita" data-row-id="${escapeHtml(item.id)}">
              <td>${escapeHtml(item.grupo)}</td>
              <td>${escapeHtml(item.item)}</td>
              <td>${escapeHtml(item.preparo)}</td>
              <td>${escapeHtml(item.valor)}</td>
              <td>${escapeHtml(item.publico)}</td>
              <td>${chip(item.ativo ? "Ativo" : "Inativo")}</td>
            </tr>
          `)
        ))}
        ${panel("Cardápio rotativo", "Proteína, guarnição, salada e sobremesas", table(
          ["Data", "Próxima", "Proteína", "Proteína paciente", "Guarnição", "Salada", "Sobremesa"],
          currentData.rotatingMenus.map((item) => `
            <tr>
              <td>${escapeHtml(item.data)}</td>
              <td>${escapeHtml(item.proxima)}</td>
              <td>${escapeHtml(item.proteina)}</td>
              <td>${escapeHtml(item.proteinaPaciente)}</td>
              <td>${escapeHtml(item.guarnicao)}</td>
              <td>${escapeHtml(item.salada)}</td>
              <td>${escapeHtml(item.sobremesaLocal)}</td>
            </tr>
          `)
        ))}
        ${panel("Destinos de produção", "Locais, transportes e destinos futuros sem campo fixo", table(
          ["Destino", "Tipo", "Responsável", "Status", "Observação"],
          currentData.destinations.map((item) => `
            <tr>
              <td>${escapeHtml(item.nome)}</td>
              <td>${escapeHtml(item.tipo)}</td>
              <td>${escapeHtml(item.responsavel)}</td>
              <td>${chip(item.ativo ? "Ativo" : "Inativo")}</td>
              <td>${escapeHtml(item.observacao)}</td>
            </tr>
          `)
        ))}
        ${panel("Previsão de produção", productionEstimate ? "Baseada no cardápio atual e nas regras de per capita" : "Sem dados suficientes", `
          <div class="production-estimate">
            <div class="estimate-summary">
              <span>Resumo do cálculo</span>
              <strong>${escapeHtml(productionEstimate?.resumo || "Sem previsão")}</strong>
            </div>
            <div class="estimate-grid">
              <div class="estimate-card"><span>Proteína</span><strong>${escapeHtml(formatEstimate(productionEstimate?.proteina))}</strong></div>
              <div class="estimate-card"><span>Arroz</span><strong>${escapeHtml(formatEstimate(productionEstimate?.arroz))}</strong></div>
              <div class="estimate-card"><span>Feijão</span><strong>${escapeHtml(formatEstimate(productionEstimate?.feijao))}</strong></div>
              <div class="estimate-card"><span>Guarnição</span><strong>${escapeHtml(formatEstimate(productionEstimate?.guarnicao))}</strong></div>
              <div class="estimate-card"><span>Salada</span><strong>${escapeHtml(formatEstimate(productionEstimate?.salada))}</strong></div>
              <div class="estimate-card"><span>Sobremesa</span><strong>${escapeHtml(formatEstimate(productionEstimate?.sobremesa))}</strong></div>
            </div>
          </div>
        `)}
      </div>
      ${detailPanel("Regra selecionada", selected?.item || "Nenhuma regra", selected?.grupo || "Cadastre o primeiro per capita", [
        ["Preparo", selected?.preparo || "Não informado"],
        ["Per capita", selected?.valor || "Não informado"],
        ["Público", selected?.publico || "Não informado"],
        ["Status", selected ? (selected.ativo ? "Ativo" : "Inativo") : "Sem registro"],
        ["Uso", "Previsão automática de produção"],
        ["Integração", "Cardápio + estoque + compras"]
      ], selected ? ["Editar", "Duplicar", "Desativar"] : [])}
    </section>
  `;
}

function qualityScope(records, periodic = true) {
  const filters = dashboardFilters.qualidade;
  return records.filter((item) => reportMatchesUnit(item, filters.unidade))
    .filter((item) => !periodic || filters.periodo === "todos" || analyticsInPeriod(item, filters.periodo));
}

function renderQuality() {
  const filters = dashboardFilters.qualidade;
  const sheets = qualityScope(currentData.technicalSheets, false);
  const waste = qualityScope(currentData.wasteRecords);
  const costs = qualityScope(currentData.costRecords, false);
  const audits = qualityScope(currentData.qualityAudits);
  const totalProduction = waste.reduce((sum, item) => sum + parseNumber(item.producaoKg), 0);
  const totalWaste = waste.reduce((sum, item) => sum + wasteIndicators(item).total, 0);
  const wasteRate = totalProduction > 0 ? totalWaste / totalProduction * 100 : 0;
  const wasteImpact = waste.reduce((sum, item) => sum + wasteIndicators(item).impact, 0);
  const totalCost = costs.reduce((sum, item) => sum + costIndicators(item).total, 0);
  const totalMeals = costs.reduce((sum, item) => sum + costIndicators(item).meals, 0);
  const costPerMeal = totalMeals > 0 ? totalCost / totalMeals : 0;
  const auditAverage = audits.length ? audits.reduce((sum, item) => sum + auditScore(item), 0) / audits.length : 0;
  const openActions = audits.filter((item) => item.status !== "Concluída").reduce((sum, item) => sum + parseNumber(item.naoConformidades), 0);
  const allergenSheets = sheets.filter((item) => Array.isArray(item.alergenicos) ? item.alergenicos.length : String(item.alergenicos || "").trim()).length;
  const unitOptions = ['<option value="todas">Todas as unidades</option>', ...currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${filters.unidade === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`)].join("");
  const tabs = [
    ["visao-geral", "layout-dashboard", "Visão geral"],
    ["fichas", "notebook-tabs", "Fichas técnicas"],
    ["desperdicio", "recycle", "Desperdício"],
    ["custos", "calculator", "Custo por refeição"],
    ["auditorias", "shield-check", "Auditorias"]
  ];
  const selectedSheet = currentData.technicalSheets.find((item) => item.id === selectedRows.fichasTecnicas) || sheets[0] || {};
  const selectedWaste = currentData.wasteRecords.find((item) => item.id === selectedRows.desperdicios) || waste[0] || {};
  const selectedCost = currentData.costRecords.find((item) => item.id === selectedRows.apuracoesCusto) || costs[0] || {};
  const selectedAudit = currentData.qualityAudits.find((item) => item.id === selectedRows.auditoriasQualidade) || audits[0] || {};
  const selectedWasteMetrics = wasteIndicators(selectedWaste);
  const selectedCostMetrics = costIndicators(selectedCost);
  const wasteTrend = [...waste].sort((a, b) => analyticsDate(a) - analyticsDate(b)).slice(-8);
  const auditAlerts = audits.filter((item) => item.status !== "Concluída" || parseNumber(item.criticas) > 0);
  let content = "";

  if (filters.aba === "fichas") {
    content = `<section class="dashboard-grid quality-detail-grid"><div class="stack">${panel("Fichas técnicas nutricionais", "Rendimento, composição, custo e alergênicos por preparação", sheets.length ? table(
      ["Preparação", "Unidade", "Rendimento", "Porção", "Kcal", "Custo/porção", "Alergênicos", "Status"],
      sheets.map((item) => `<tr class="${item.id === selectedSheet.id ? "selected" : ""}" data-row-type="fichasTecnicas" data-row-id="${escapeHtml(item.id)}"><td><strong>${escapeHtml(item.nome)}</strong><small>${escapeHtml(item.categoria || "Preparação")}</small></td><td>${escapeHtml(item.unidadeNome || "Não informada")}</td><td>${escapeHtml(item.rendimentoPorcoes)} porções</td><td>${escapeHtml(item.pesoPorcao)} g</td><td>${escapeHtml(item.calorias)} kcal</td><td>${currencyPt(item.custoPorcao || costIndicators(item).perMeal)}</td><td>${escapeHtml((item.alergenicos || []).join?.(", ") || item.alergenicos || "Nenhum declarado")}</td><td>${chip(item.status || "Em revisão")}</td></tr>`)
    ) : emptyState("Nenhuma ficha técnica", "Cadastre preparações para calcular custo por porção e informar alergênicos."), '<button class="primary-button" type="button" data-action="nova-ficha">Nova ficha</button>')}</div>${detailPanel("Ficha selecionada", selectedSheet.nome || "Nenhuma ficha", selectedSheet.categoria || "Preparação", [
      ["Rendimento", `${selectedSheet.rendimentoPorcoes || 0} porções`], ["Peso da porção", `${selectedSheet.pesoPorcao || 0} g`],
      ["Valor energético", `${selectedSheet.calorias || 0} kcal`], ["Proteínas", `${selectedSheet.proteinas || 0} g`],
      ["Carboidratos", `${selectedSheet.carboidratos || 0} g`], ["Gorduras", `${selectedSheet.gorduras || 0} g`],
      ["Fibras", `${selectedSheet.fibras || 0} g`], ["Sódio", `${selectedSheet.sodio || 0} mg`],
      ["Custo total", currencyPt(selectedSheet.custoTotal)], ["Custo por porção", currencyPt(selectedSheet.custoPorcao)],
      ["Alergênicos", (selectedSheet.alergenicos || []).join?.(", ") || selectedSheet.alergenicos || "Nenhum declarado"], ["Responsável", selectedSheet.responsavel || "Não informado"]
    ], ["Editar ficha", "Vincular ao cardápio"])}</section>`;
  } else if (filters.aba === "desperdicio") {
    content = `<section class="dashboard-grid quality-detail-grid"><div class="stack">${panel("Medições de desperdício", "Sobra limpa e resto-ingestão medidos por refeição", waste.length ? table(
      ["Data", "Unidade", "Refeição", "Produção", "Sobra limpa", "Resto", "Taxa", "g/pessoa", "Impacto"],
      waste.map((item) => { const metric = wasteIndicators(item); return `<tr class="${item.id === selectedWaste.id ? "selected" : ""}" data-row-type="desperdicios" data-row-id="${escapeHtml(item.id)}"><td>${escapeHtml(item.data)}</td><td>${escapeHtml(item.unidadeNome)}</td><td>${escapeHtml(item.refeicao)}</td><td>${escapeHtml(`${item.producaoKg} kg`)}</td><td>${escapeHtml(`${item.sobraLimpaKg} kg`)}</td><td>${escapeHtml(`${item.restoKg} kg`)}</td><td>${chip(`${metric.rate.toFixed(1).replace(".", ",")}%`)}</td><td>${metric.platePerPerson.toFixed(1).replace(".", ",")} g</td><td>${currencyPt(metric.impact)}</td></tr>`; })
    ) : emptyState("Sem medições", "Registre produção, sobras e restos para acompanhar perdas."), '<button class="primary-button" type="button" data-action="registrar-desperdicio">Registrar medição</button>')}</div>${detailPanel("Medição selecionada", selectedWaste.unidadeNome || "Sem medição", `${selectedWaste.data || "-"} · ${selectedWaste.refeicao || "-"}`, [
      ["Produção", `${selectedWaste.producaoKg || 0} kg`], ["Sobra limpa", `${selectedWaste.sobraLimpaKg || 0} kg (${selectedWasteMetrics.cleanRate.toFixed(1).replace(".", ",")}%)`],
      ["Resto-ingestão", `${selectedWaste.restoKg || 0} kg (${selectedWasteMetrics.plateRate.toFixed(1).replace(".", ",")}%)`], ["Resto por pessoa", `${selectedWasteMetrics.platePerPerson.toFixed(1).replace(".", ",")} g`],
      ["Desperdício total", `${selectedWasteMetrics.total.toFixed(2).replace(".", ",")} kg`], ["Impacto estimado", currencyPt(selectedWasteMetrics.impact)],
      ["Motivo", selectedWaste.motivo || "Não informado"], ["Responsável", selectedWaste.responsavel || "Não informado"]
    ], ["Editar medição"])}</section>`;
  } else if (filters.aba === "custos") {
    content = `<section class="dashboard-grid quality-detail-grid"><div class="stack">${panel("Apurações por competência", "Custo completo dividido pelas refeições efetivamente servidas", costs.length ? table(
      ["Competência", "Unidade", "Ingredientes", "Mão de obra", "Utilidades", "Outros", "Total", "Refeições", "Custo/refeição", "Status"],
      costs.map((item) => { const metric = costIndicators(item); return `<tr class="${item.id === selectedCost.id ? "selected" : ""}" data-row-type="apuracoesCusto" data-row-id="${escapeHtml(item.id)}"><td>${escapeHtml(item.competencia)}</td><td>${escapeHtml(item.unidadeNome)}</td><td>${currencyPt(metric.ingredients)}</td><td>${currencyPt(metric.labor)}</td><td>${currencyPt(metric.utilities)}</td><td>${currencyPt(metric.others)}</td><td><strong>${currencyPt(metric.total)}</strong></td><td>${analyticsNumber(metric.meals)}</td><td><strong>${currencyPt(metric.perMeal)}</strong></td><td>${chip(item.status)}</td></tr>`; })
    ) : emptyState("Sem apurações", "Cadastre os custos e as refeições servidas de cada competência."), '<button class="primary-button" type="button" data-action="nova-apuracao">Nova apuração</button>')}</div>${detailPanel("Apuração selecionada", selectedCost.unidadeNome || "Sem apuração", selectedCost.competencia || "Sem competência", [
      ["Ingredientes", currencyPt(selectedCostMetrics.ingredients)], ["Mão de obra", currencyPt(selectedCostMetrics.labor)], ["Água, energia e gás", currencyPt(selectedCostMetrics.utilities)],
      ["Outros custos", currencyPt(selectedCostMetrics.others)], ["Custo total", currencyPt(selectedCostMetrics.total)], ["Refeições servidas", analyticsNumber(selectedCostMetrics.meals)],
      ["Custo real/refeição", currencyPt(selectedCostMetrics.perMeal)], ["Status", selectedCost.status || "Em apuração"], ["Responsável", selectedCost.responsavel || "Não informado"]
    ], ["Editar apuração"])}</section>`;
  } else if (filters.aba === "auditorias") {
    content = `<section class="dashboard-grid quality-detail-grid"><div class="stack">${panel("Auditorias e planos de ação", "Checklists de boas práticas, APPCC e controles operacionais", audits.length ? table(
      ["Data", "Unidade", "Modelo", "Auditor", "Conformidade", "Não conformidades", "Críticas", "Prazo", "Status"],
      audits.map((item) => `<tr class="${item.id === selectedAudit.id ? "selected" : ""}" data-row-type="auditoriasQualidade" data-row-id="${escapeHtml(item.id)}"><td>${escapeHtml(item.data)}</td><td>${escapeHtml(item.unidadeNome)}</td><td>${escapeHtml(item.modelo)}</td><td>${escapeHtml(item.auditor)}</td><td><strong>${auditScore(item)}%</strong></td><td>${escapeHtml(item.naoConformidades)}</td><td>${chip(item.criticas ? `${item.criticas} crítica(s)` : "Nenhuma")}</td><td>${escapeHtml(item.prazo)}</td><td>${chip(item.status)}</td></tr>`)
    ) : emptyState("Sem auditorias", "Crie o primeiro checklist e acompanhe o plano de ação."), '<button class="primary-button" type="button" data-action="nova-auditoria">Nova auditoria</button>')}</div>${detailPanel("Auditoria selecionada", selectedAudit.unidadeNome || "Sem auditoria", selectedAudit.modelo || "Checklist", [
      ["Conformidade", `${auditScore(selectedAudit)}%`], ["Itens avaliados", selectedAudit.itensAvaliados || 0], ["Itens conformes", selectedAudit.itensConformes || 0],
      ["Não conformidades", selectedAudit.naoConformidades || 0], ["Ocorrências críticas", selectedAudit.criticas || 0], ["Plano de ação", selectedAudit.planoAcao || "Não informado"],
      ["Prazo", selectedAudit.prazo || "Não informado"], ["Auditor", selectedAudit.auditor || "Não informado"], ["Status", selectedAudit.status || "Não informado"]
    ], ["Editar auditoria", "Concluir plano"])}</section>`;
  } else {
    content = `<section class="quality-overview-grid">
      ${panel("Evolução do desperdício", "Percentual da produção perdida por medição", wasteTrend.length ? barChart(wasteTrend.map((item) => item.data.slice(0, 5)), wasteTrend.map((item) => Number(wasteIndicators(item).rate.toFixed(2)))) : emptyState("Sem medições", "Registre o desperdício para formar a série histórica."), '<button class="secondary-button" type="button" data-action="registrar-desperdicio">Registrar</button>')}
      ${panel("Custo real por unidade", "Todos os componentes da competência", costs.length ? `<div class="quality-cost-list">${costs.map((item) => { const metric = costIndicators(item); return `<button type="button" data-quality-open="custos" data-record-id="${escapeHtml(item.id)}"><span><strong>${escapeHtml(item.unidadeNome)}</strong><small>${escapeHtml(item.competencia)} · ${analyticsNumber(metric.meals)} refeições</small></span><b>${currencyPt(metric.perMeal)}</b></button>`; }).join("")}</div>` : emptyState("Sem apurações", "Cadastre os custos mensais por unidade."), '<button class="secondary-button" type="button" data-action="nova-apuracao">Nova apuração</button>')}
      ${panel("Alergênicos declarados", "Preparações que exigem comunicação e controle", sheets.length ? `<div class="quality-allergen-list">${sheets.slice(0, 6).map((item) => `<button type="button" data-quality-open="fichas" data-record-id="${escapeHtml(item.id)}"><span><strong>${escapeHtml(item.nome)}</strong><small>${escapeHtml(item.unidadeNome || "Sem unidade")}</small></span><b>${escapeHtml((item.alergenicos || []).join?.(", ") || item.alergenicos || "Nenhum")}</b></button>`).join("")}</div>` : emptyState("Sem fichas técnicas", "Cadastre uma ficha para identificar alergênicos."))}
      ${panel("Planos de ação", "Auditorias com pendências abertas", auditAlerts.length ? `<div class="quality-action-list">${auditAlerts.map((item) => `<button type="button" data-quality-open="auditorias" data-record-id="${escapeHtml(item.id)}"><span class="${item.criticas ? "risk" : "watch"}">${item.criticas ? "!" : "◷"}</span><div><strong>${escapeHtml(item.unidadeNome)}</strong><small>${escapeHtml(item.planoAcao || item.modelo)}</small></div><b>${escapeHtml(item.prazo || "Sem prazo")}</b></button>`).join("")}</div>` : emptyState("Sem ações pendentes", "Todas as auditorias do período estão concluídas."), '<button class="secondary-button" type="button" data-action="nova-auditoria">Auditar</button>')}
    </section>`;
  }

  return `
    ${pageHead("qualidade", '<button class="secondary-button" type="button" data-action="nova-ficha"><i data-lucide="notebook-tabs"></i> Nova ficha</button><button class="primary-button" type="button" data-action="nova-auditoria"><i data-lucide="clipboard-check"></i> Nova auditoria</button>')}
    <section class="quality-controlbar"><label><span>Unidade</span><select data-filter-page="qualidade" data-filter-key="unidade">${unitOptions}</select></label><label><span>Período</span><select data-filter-page="qualidade" data-filter-key="periodo"><option value="7" ${filters.periodo === "7" ? "selected" : ""}>7 dias</option><option value="30" ${filters.periodo === "30" ? "selected" : ""}>30 dias</option><option value="90" ${filters.periodo === "90" ? "selected" : ""}>90 dias</option><option value="365" ${filters.periodo === "365" ? "selected" : ""}>12 meses</option><option value="todos" ${filters.periodo === "todos" ? "selected" : ""}>Todo histórico</option></select></label><div><strong>Critério atual</strong><span>Indicadores calculados somente com os registros do filtro</span></div></section>
    ${kpiGrid([
      ["✓", auditAverage ? `${auditAverage.toFixed(0)}%` : "--", "conformidade média", `${openActions} não conformidade(s) aberta(s)`],
      ["↘", `${wasteRate.toFixed(1).replace(".", ",")}%`, "desperdício total", `${currencyPt(wasteImpact)} de impacto estimado`],
      ["$", costPerMeal ? currencyPt(costPerMeal) : "--", "custo real/refeição", `${analyticsNumber(totalMeals)} refeições apuradas`],
      ["!", allergenSheets, "fichas com alergênicos", `${sheets.length} ficha(s) no recorte`]
    ])}
    <div class="tabs quality-tabs">${tabs.map(([id, icon, label]) => `<button class="${filters.aba === id ? "active" : ""}" type="button" data-filter-page="qualidade" data-filter-key="aba" data-filter-value="${id}"><i data-lucide="${icon}"></i>${label}</button>`).join("")}</div>
    ${content}
  `;
}

function renderPedidos() {
  const filters = dashboardFilters.pedidos;
  const filteredOrders = currentData.orders.filter((item) => {
    const status = String(recordStatus(item, "")).toLowerCase();
    if (filters.status !== "todos" && slugify(status) !== filters.status) return false;
    const linkedItem = currentData.deliveries.find((delivery) => delivery.pedido === (item.pedido || item.numero));
    const category = purchaseCategory(item.categoria || linkedItem?.categoria, linkedItem?.item);
    if (filters.categoria !== "todas" && category !== filters.categoria) return false;
    const search = String(filters.busca || "").trim().toLowerCase();
    if (search && ![item.pedido, item.fornecedor, item.unidade, item.solicitante, item.observacao].join(" ").toLowerCase().includes(search)) return false;
    return true;
  });
  const selected = filteredOrders.find((item, index) => isSelected("pedidos", item.pedido || item.id, index)) || filteredOrders[0] || currentData.orders[0] || {};
  const selectedItems = currentData.deliveries.filter((item) => item.pedido === (selected.pedido || selected.numero));
  const pending = currentData.orders.filter((item) => String(recordStatus(item, "")).toLowerCase().includes("pend")).length;
  const delayed = currentData.orders.filter((item) => String(recordStatus(item, "")).toLowerCase().includes("atras")).length;
  const forecast = currentData.orders.reduce((sum, item) => sum + parseNumber(item.valor || item.valorTotal || item.total), 0);
  const statuses = Array.from(new Set(currentData.orders.map((item) => recordStatus(item, "")).filter(Boolean)));
  return `
    ${pageHead("pedidos", '<button class="primary-button" type="button" data-action="novo-pedido">Novo pedido</button>')}
    ${renderPurchaseCategoryTabs("pedidos", filters.categoria)}
    ${kpiGrid([
      ["▣", filteredOrders.length, "pedidos exibidos", `${currentData.orders.length} registrados`],
      ["◷", pending, "pendentes", "aguardando andamento"],
      ["$", currencyPt(forecast, 0), "previsto", "soma dos pedidos"],
      ["!", delayed, "atrasados", "fora do prazo"]
    ])}
    <section class="dashboard-grid purchase-dashboard-grid">
      <div class="stack">
        ${panel("Pedidos de compra", "Acompanhamento por fornecedor, unidade e grupo da planilha", `
          <div class="toolbar purchase-toolbar"><input type="search" value="${escapeHtml(filters.busca)}" placeholder="Buscar pedido, fornecedor ou unidade" data-purchase-search="pedidos"><select data-filter-page="pedidos" data-filter-key="status"><option value="todos">Status: todos</option>${statuses.map((status) => `<option value="${slugify(status)}" ${filters.status === slugify(status) ? "selected" : ""}>${escapeHtml(status)}</option>`).join("")}</select></div>
          ${table(["Pedido", "Categoria", "Fornecedor", "Unidade", "Itens", "Valor", "Entrega", "Status", ""], filteredOrders.map((item, index) => {
            const linkedItem = currentData.deliveries.find((delivery) => delivery.pedido === (item.pedido || item.numero));
            return `<tr class="${isSelected("pedidos", item.pedido || item.id, index) ? "selected" : ""}" data-row-type="pedidos" data-row-id="${escapeHtml(item.pedido || item.id)}"><td><strong>${escapeHtml(item.pedido || item.numero || item.id)}</strong></td><td>${chip(purchaseCategory(item.categoria || linkedItem?.categoria, linkedItem?.item))}</td><td>${escapeHtml(item.fornecedor || "Não informado")}</td><td>${escapeHtml(item.unidade || item.unidadeNome || "Não informada")}</td><td>${escapeHtml(item.itens ?? item.quantidadeItens ?? 0)}</td><td>${escapeHtml(typeof item.valor === "number" ? currencyPt(item.valor) : item.valor || currencyPt(item.valorTotal || item.total))}</td><td>${escapeHtml(item.entrega || item.dataEntrega || "A definir")}</td><td>${chip(recordStatus(item))}</td><td><button class="icon-menu" type="button" data-edit-order="${escapeHtml(item.pedido || item.id)}" aria-label="Editar pedido">⋮</button></td></tr>`;
          }))}
        `)}
        ${panel("Itens do pedido selecionado", selected.pedido || "Selecione um pedido", selectedItems.length ? table(["Categoria", "Item", "Quantidade", "UN", "Entregue", "Faltante", "Status", "Observação"], selectedItems.map((item) => `<tr><td>${chip(purchaseCategory(item.categoria, item.item))}</td><td><strong>${escapeHtml(item.item)}</strong></td><td>${escapeHtml(item.qtdPedida)}</td><td>${escapeHtml(item.unidade)}</td><td>${escapeHtml(item.qtdEntregue || 0)}</td><td>${Math.max((Number(item.qtdPedida) || 0) - (Number(item.qtdEntregue) || 0), 0).toLocaleString("pt-BR")}</td><td>${chip(item.status)}</td><td>${escapeHtml(item.obs || "-")}</td></tr>`)) : '<div class="operational-empty"><strong>Pedido sem itens detalhados</strong><span>Pedidos antigos podem ter apenas o resumo. Use “Adicionar item” para iniciar a conferência individual.</span></div>')}
      </div>
      ${detailPanel(selected.pedido || selected.numero || "Nenhum pedido", selected.fornecedor || "Sem fornecedor", recordStatus(selected), [
        ["Categoria", purchaseCategory(selected.categoria || selectedItems[0]?.categoria, selectedItems[0]?.item)],
        ["Itens do pedido", `${selected.itens ?? selected.quantidadeItens ?? selectedItems.length ?? 0} itens`],
        ["Total", typeof selected.valor === "number" ? currencyPt(selected.valor) : selected.valor || currencyPt(selected.valorTotal || selected.total)],
        ["Solicitante", selected.solicitante || selected.responsavel || "Não informado"],
        ["Entrega prevista", selected.entrega || selected.dataEntrega || "A definir"],
        ["Observações", selected.observacao || selected.obs || "Sem observações"],
        ["Conferências vinculadas", selectedItems.length]
      ], ["Aprovar", "Reprovar", "Adicionar item", "Editar pedido"])}
    </section>`;
}

function renderFinanceiro() {
  const purchasesTotal = currentData.orders.reduce((sum, item) => sum + parseNumber(item.valor || item.valorTotal || item.total), 0);
  const openBilling = currentData.billing.filter((item) => !String(recordStatus(item, "")).toLowerCase().includes("pag"));
  const openValue = openBilling.reduce((sum, item) => sum + parseNumber(item.valor || item.total), 0);
  const nextInvoice = [...openBilling].sort((a, b) => parsePtDate(a.vencimento) - parsePtDate(b.vencimento))[0];
  const nextDue = nextInvoice?.vencimento || "Não informado";
  const billingRows = currentData.billing.map((item, index) => {
    const value = typeof item.valor === "number" ? currencyPt(item.valor) : item.valor || currencyPt(item.total);
    return `
      <tr>
        <td>#${escapeHtml(item.numero || item.id || `FAT-${index + 1}`)}</td>
        <td>${escapeHtml(item.plano || currentData.plan)}</td>
        <td>${escapeHtml(item.vencimento || "Não informado")}</td>
        <td>${escapeHtml(value)}</td>
        <td>${chip(recordStatus(item))}</td>
        <td><button class="small-action" type="button" data-action="ver-fatura">Visualizar</button></td>
      </tr>
    `;
  });
  const categoryTotals = new Map();
  currentData.invoices.forEach((item) => categoryTotals.set(item.categoria || "Outros", (categoryTotals.get(item.categoria || "Outros") || 0) + parseNumber(item.valor)));
  if (!categoryTotals.size) currentData.orders.forEach((item) => categoryTotals.set(item.fornecedor || "Compras", (categoryTotals.get(item.fornecedor || "Compras") || 0) + parseNumber(item.valor || item.total)));
  const expenseTotal = Array.from(categoryTotals.values()).reduce((sum, value) => sum + value, 0);
  return `
    ${pageHead("financeiro", '<button class="primary-button" type="button" data-action="ver-fatura">Ver fatura</button>')}
    ${kpiGrid([
      ["$", currencyPt(parseNumber(currentData.planValue)), "mensalidade", currentData.plan],
      ["▣", nextDue, "próximo vencimento", nextInvoice ? recordStatus(nextInvoice) : "sem fatura aberta"],
      ["▤", currencyPt(purchasesTotal, 0), "compras", "total registrado"],
      ["!", openBilling.length, "faturas abertas", `${currencyPt(openValue)} em aberto`]
    ])}
    <section class="dashboard-grid">
      <div class="stack">
        ${panel("Linha do tempo de faturamento", "", currentData.billing.length ? timeline(currentData.billing.map((item) => [item.vencimento || "Sem data", recordStatus(item), typeof item.valor === "number" ? currencyPt(item.valor) : item.valor || currencyPt(item.total)])) : emptyState("Sem faturas", "As cobranças aparecerão aqui quando a integração de pagamento criar os registros."))}
        <section class="chart-grid">
          ${panel("Faturas", "", currentData.billing.length ? table(["Fatura", "Plano", "Vencimento", "Valor", "Status", "Ações"], billingRows) : emptyState("Nenhuma fatura cadastrada", "O painel não inventará cobranças enquanto o Stripe não estiver conectado."))}
          ${panel("Despesas por categoria", "Dados das notas e compras", categoryTotals.size ? donut(currencyPt(expenseTotal, 0), Array.from(categoryTotals.entries()).slice(0, 5).map(([label, value]) => `${label} ${currencyPt(value, 0)}`)) : emptyState("Sem despesas", "Cadastre notas fiscais ou pedidos com valor para montar este gráfico."))}
        </section>
      </div>
      ${detailPanel("Plano atual", currentData.plan, "Conta ativa", [
        ["Valor mensal", currencyPt(parseNumber(currentData.planValue))],
        ["Pagamento", currentData.paymentMethod || "Não configurado"],
        ["Próximo vencimento", nextDue],
        ["Faturas abertas", openBilling.length],
        ["Código da empresa", currentData.activationCode]
      ], ["Ver fatura", "Alterar plano", "Atualizar pagamento"])}
    </section>
  `;
}

function renderClientes() {
  const filters = dashboardFilters.clientes;
  const clientBase = currentData.clients.length ? currentData.clients : currentData.users.filter((item) => item.role === "Usuário comum").map((item) => ({
    id: item.id,
    nome: item.name,
    email: item.email,
    contato: item.telefone || "Não informado",
    unidade: item.unit,
    reservas: currentData.reservations.filter((reservation) => reservation.uid === item.id || reservation.usuarioId === item.id).length,
    preferencia: item.preferencia || "Não informada",
    status: item.active ? "Ativo" : "Inativo"
  }));
  const filteredClients = clientBase.filter((item) => (filters.unidade === "todas" || item.unidade === filters.unidade || item.unidadeId === filters.unidade)
    && (filters.status === "todos" || slugify(recordStatus(item, "Ativo")) === filters.status));
  const selected = filteredClients.find((item, index) => isSelected("clientes", item.id || `cliente_${index}`, index)) || filteredClients[0] || clientBase[0] || {};
  const ratings = currentData.evaluations.map((item) => analyticsRatingValue(item.nivel || item.rating || item.avaliacao)).filter(Boolean);
  const averageRating = ratings.length ? ratings.reduce((sum, value) => sum + value, 0) / ratings.length : 0;
  const reservationTotal = currentData.reservations.filter((item) => String(item.statusReserva || item.status || "ATIVA").toUpperCase() !== "CANCELADA").length;
  const unitOptions = Array.from(new Set(clientBase.map((item) => item.unidade).filter(Boolean)));
  return `
    ${pageHead("clientes", '<button class="primary-button" type="button" data-action="novo-cliente">Novo cliente</button>')}
    ${kpiGrid([
      ["◎", clientBase.length, "clientes", "total identificado"],
      ["▣", reservationTotal, "reservas", "ativas no período carregado"],
      ["★", averageRating ? averageRating.toFixed(1).replace(".", ",") : "--", "avaliação média", `${ratings.length} avaliações`],
      ["◌", currentData.suggestions.length, "sugestões", "registradas"]
    ])}
    <section class="dashboard-grid">
      <div class="stack">
        ${panel("Base de clientes", "", `
          <div class="toolbar">
            <input type="search" placeholder="Buscar cliente por nome, e-mail ou telefone">
            <select data-filter-page="clientes" data-filter-key="unidade"><option value="todas">Todas as unidades</option>${unitOptions.map((unit) => `<option value="${escapeHtml(unit)}" ${filters.unidade === unit ? "selected" : ""}>${escapeHtml(unit)}</option>`).join("")}</select>
            <select data-filter-page="clientes" data-filter-key="status"><option value="todos">Todos os status</option><option value="ativo" ${filters.status === "ativo" ? "selected" : ""}>Ativos</option><option value="inativo" ${filters.status === "inativo" ? "selected" : ""}>Inativos</option></select>
          </div>
          ${table(["Cliente", "Contato", "Unidade", "Reservas", "Preferência", "Status", "Ações"],
            filteredClients.map((item, index) => `
              <tr class="${isSelected("clientes", item.id || `cliente_${index}`, index) ? "selected" : ""}" data-row-type="clientes" data-row-id="${escapeHtml(item.id || `cliente_${index}`)}">
                <td>${entity(item.nome || item.name, item.email || "E-mail não informado")}</td>
                <td>${escapeHtml(item.contato)}</td>
                <td>${escapeHtml(item.unidade)}</td>
                <td>${escapeHtml(item.reservas)}</td>
                <td>${chip(item.preferencia)}</td>
                <td>${chip(item.status)}</td>
                <td><button class="icon-menu" type="button">⋮</button></td>
              </tr>
            `)
          )}
        `)}
      </div>
      ${detailPanel("Cliente selecionado", selected.nome || selected.name || "Nenhum cliente", selected.contato || selected.email || "Sem contato", [
        ["Avaliação média", averageRating ? `${averageRating.toFixed(1).replace(".", ",")} estrelas` : "Sem avaliação"],
        ["Reservas", selected.reservas || 0],
        ["Preferência", selected.preferencia || "Não informada"],
        ["Restrição", selected.restricao || selected.restricoes || "Não informada"],
        ["Último feedback", selected.ultimoFeedback || "Sem feedback registrado"]
      ], ["Ver histórico", "Enviar mensagem", "Bloquear acesso"])}
    </section>
  `;
}

function reportUnitCandidates(record) {
  const known = new Set(currentData.units.flatMap((unit) => [slugify(unit.id), slugify(unit.nome)]));
  const explicit = [record?.unidadeId, record?.unitId, record?.filialId, record?.unidadeNome, record?.setor, record?.filial].filter(Boolean);
  const ambiguous = [record?.unidade, record?.unit].filter((value) => value && known.has(slugify(value)));
  return [...explicit, ...ambiguous];
}

function reportUnitLabel(record) {
  const candidates = reportUnitCandidates(record);
  const matched = currentData.units.find((unit) => candidates.some((candidate) => [slugify(unit.id), slugify(unit.nome)].includes(slugify(candidate))));
  return matched?.nome || candidates.find((candidate) => !currentData.units.some((unit) => unit.id === candidate)) || "Não informada";
}

function reportHasExplicitUnit(record) {
  return reportUnitCandidates(record).length > 0;
}

function reportMatchesUnit(record, unitFilter) {
  if (unitFilter === "todas") return true;
  if (unitFilter === "sem_unidade") return !reportHasExplicitUnit(record);
  const unit = currentData.units.find((item) => item.id === unitFilter);
  if (!unit || !reportHasExplicitUnit(record)) return false;
  const expected = new Set([slugify(unit.id), slugify(unit.nome)].filter(Boolean));
  const candidates = reportUnitCandidates(record).map(slugify);
  return candidates.some((candidate) => expected.has(candidate));
}

function reportUserName(record) {
  const userData = currentData.users.find((item) => item.id === record?.uid || item.email === record?.email);
  return userData?.name || record?.nome || record?.usuario || record?.email || "Não identificado";
}

function reportDefinitions() {
  return {
    estoque: {
      label: "Estoque e produtos",
      description: "Saldos, mínimos, validade e fornecedores",
      icon: "package-search",
      periodic: false,
      source: currentData.products,
      status: (item) => productStatusLabel(productStatus(item)),
      columns: [
        ["produto", "Produto", (item) => item.nome || item.item || "Sem nome"],
        ["categoria", "Categoria", (item) => item.categoria || "Não informada"],
        ["unidade", "Unidade", reportUnitLabel],
        ["saldo", "Saldo atual", (item) => `${item.estoqueNumero ?? parseNumber(item.estoque)} ${item.unidade || ""}`.trim()],
        ["minimo", "Estoque mínimo", (item) => `${item.minimoNumero ?? parseNumber(item.minimo)} ${item.unidade || ""}`.trim()],
        ["status", "Status", (item) => productStatusLabel(productStatus(item))],
        ["validade", "Validade", (item) => item.validade || "Não informada"],
        ["fornecedor", "Fornecedor", (item) => item.fornecedor || "Não informado"],
        ["responsavel", "Responsável", (item) => item.responsavel || "Não informado"]
      ]
    },
    avaliacoes: {
      label: "Avaliações e comentários",
      description: "Satisfação e comentários enviados pelos usuários",
      icon: "messages-square",
      periodic: true,
      source: currentData.evaluations,
      status: (item) => item.nivel || item.rating || item.avaliacao || "Sem avaliação",
      columns: [
        ["data", "Data", (item) => formatDatePt(item.data || item.dataIso || item.timestamp)],
        ["unidade", "Unidade", reportUnitLabel],
        ["usuario", "Usuário", reportUserName],
        ["avaliacao", "Avaliação", (item) => item.nivel || item.rating || item.avaliacao || "Não informada"],
        ["turno", "Turno/horário", (item) => item.horario || item.turno || "Não informado"],
        ["comentario", "Comentário", (item) => item.comentario || item.observacao || item.sugestao || "Sem comentário"]
      ]
    },
    solicitacoes: {
      label: "Solicitações de refeições",
      description: "Demanda extra por unidade, setor, dieta, aprovação e atendimento",
      icon: "clipboard-plus",
      periodic: true,
      source: currentData.mealRequests || [],
      status: (item) => mealRequestStatusMeta(item.status).label,
      columns: [
        ["protocolo", "Protocolo", (item) => item.protocolo || item.id || "Sem protocolo"],
        ["data", "Data do serviço", (item) => formatDatePt(item.dataServico || item.criadoEm)],
        ["unidade", "Unidade", reportUnitLabel],
        ["setor", "Setor solicitante", (item) => item.setorNome || item.setorId || "Não informado"],
        ["refeicao", "Refeição", (item) => item.refeicao || "Não informada"],
        ["plantao", "Plantão", (item) => item.plantao || "Não informado"],
        ["beneficiario", "Beneficiário", (item) => item.beneficiarioNome || "Não informado"],
        ["idade", "Idade", (item) => item.beneficiarioIdade ?? "Não informada"],
        ["local", "Sala/leito", (item) => item.local || "Não informado"],
        ["dieta", "Dieta", (item) => item.dieta || "Geral"],
        ["quantidade", "Refeições", (item) => Number(item.quantidadeRefeicoes || 1)],
        ["aprovacao", "Aprovação", (item) => item.aprovadoPorNome || (item.status === "PENDENTE_APROVACAO" ? "Pendente" : "Não registrada")],
        ["atendimento", "Atendimento", (item) => item.servidoPorNome || item.atendidoPorNome || "Não iniciado"],
        ["status", "Status", (item) => mealRequestStatusMeta(item.status).label]
      ]
    },
    cardapios: {
      label: "Cardápios",
      description: "Planejamento por data, turno e unidade",
      icon: "notebook-tabs",
      periodic: true,
      source: currentData.menus,
      status: (item) => recordStatus(item),
      columns: [
        ["data", "Data", (item) => item.data || formatDatePt(item.dataIso)],
        ["unidade", "Unidade", reportUnitLabel],
        ["turno", "Refeição", (item) => item.turno || "Não informada"],
        ["proteina", "Proteína", (item) => item.prato || item.pratoPrincipal || "Não informada"],
        ["proteinaPaciente", "Proteína paciente", (item) => item.proteinaPaciente || "Não informada"],
        ["guarnicao", "Guarnição", (item) => item.guarnicao || "Não informada"],
        ["salada", "Salada", (item) => item.salada || "Não informada"],
        ["sobremesa", "Sobremesa", (item) => item.sobremesaLocal || item.sobremesa || "Não informada"],
        ["alergenicos", "Alergênicos", (item) => Array.isArray(item.alergenicos) ? item.alergenicos.join(", ") : item.alergenicos || "Nenhum declarado"],
        ["status", "Status", (item) => recordStatus(item)]
      ]
    },
    producao: {
      label: "Produção",
      description: "Refeições, públicos, destinos e separação",
      icon: "cooking-pot",
      periodic: true,
      source: currentData.productionPlans,
      status: (item) => recordStatus(item),
      columns: [
        ["data", "Data", (item) => item.data || formatDatePt(item.dataIso)],
        ["unidade", "Unidade", reportUnitLabel],
        ["destino", "Destino", (item) => item.destino || "Não informado"],
        ["refeicao", "Refeição", (item) => item.refeicao || item.turno || "Não informada"],
        ["publico", "Público", (item) => item.publico || "Não informado"],
        ["dieta", "Dieta", (item) => item.dieta || "Geral"],
        ["quantidade", "Quantidade", (item) => item.quantidade || 0],
        ["marmitas", "Marmitas", (item) => item.marmitas || 0],
        ["granel", "Granel", (item) => item.granel || 0],
        ["status", "Status", (item) => recordStatus(item)]
      ]
    },
    pedidos: {
      label: "Pedidos",
      description: "Compras por fornecedor, unidade e situação",
      icon: "shopping-cart",
      periodic: true,
      source: currentData.orders,
      status: (item) => recordStatus(item),
      columns: [
        ["pedido", "Pedido", (item) => item.pedido || item.numero || item.id || "Sem número"],
        ["entrega", "Entrega prevista", (item) => item.entrega || item.dataEntrega || "Não informada"],
        ["unidade", "Unidade", reportUnitLabel],
        ["categoria", "Categoria", (item) => item.categoria || "Não informada"],
        ["fornecedor", "Fornecedor", (item) => item.fornecedor || "Não informado"],
        ["itens", "Itens", (item) => item.itens ?? item.quantidadeItens ?? 0],
        ["valor", "Valor", (item) => typeof item.valor === "number" ? currencyPt(item.valor) : item.valor || currencyPt(item.valorTotal || item.total)],
        ["status", "Status", (item) => recordStatus(item)]
      ]
    },
    entregas: {
      label: "Entregas",
      description: "Conferências, atrasos e divergências de quantidade",
      icon: "package-check",
      periodic: true,
      source: currentData.deliveries,
      status: (item) => recordStatus(item),
      columns: [
        ["data", "Data", (item) => item.data || item.dataEntrega || "Não informada"],
        ["unidadeDestino", "Unidade", reportUnitLabel],
        ["pedido", "Pedido", (item) => item.pedido || item.numeroPedido || "Não informado"],
        ["item", "Item", (item) => item.item || item.produto || "Não informado"],
        ["categoria", "Categoria", (item) => item.categoria || "Não informada"],
        ["pedida", "Qtd. pedida", (item) => `${item.qtdPedida ?? item.quantidade ?? 0} ${item.unidade || ""}`.trim()],
        ["entregue", "Qtd. entregue", (item) => `${item.qtdEntregue ?? 0} ${item.unidade || ""}`.trim()],
        ["fornecedor", "Fornecedor", (item) => item.fornecedor || "Não informado"],
        ["status", "Status", (item) => recordStatus(item)],
        ["observacao", "Observação", (item) => item.obs || item.observacao || "Sem observação"]
      ]
    },
    notas: {
      label: "Notas fiscais",
      description: "Documentos, valores, OCs e vencimentos",
      icon: "receipt-text",
      periodic: true,
      source: currentData.invoices,
      status: (item) => recordStatus(item),
      columns: [
        ["recebimento", "Recebimento", (item) => item.recebimento || item.data || "Não informado"],
        ["unidade", "Unidade", reportUnitLabel],
        ["numero", "Número da NF", (item) => item.numero || item.nota || "Não informado"],
        ["fornecedor", "Fornecedor", (item) => item.fornecedor || "Não informado"],
        ["resumo", "Conteúdo", (item) => item.resumo || item.conteudo || "Não informado"],
        ["categoria", "Categoria", (item) => item.categoria || "Não informada"],
        ["valor", "Valor", (item) => typeof item.valor === "number" ? currencyPt(item.valor) : item.valor || "Não informado"],
        ["vencimento", "Vencimento", (item) => item.vencimento || "Não informado"],
        ["oc", "OC", (item) => item.oc || item.ordemCompra || "Não informada"],
        ["status", "Status", (item) => recordStatus(item)]
      ]
    },
    fichas: {
      label: "Fichas técnicas",
      description: "Rendimento, composição nutricional, custo e alergênicos",
      icon: "notebook-tabs",
      periodic: false,
      source: currentData.technicalSheets,
      status: (item) => item.status || "Em revisão",
      columns: [
        ["preparacao", "Preparação", (item) => item.nome || "Sem nome"],
        ["unidade", "Unidade", reportUnitLabel],
        ["categoria", "Categoria", (item) => item.categoria || "Não informada"],
        ["rendimento", "Rendimento", (item) => `${item.rendimentoPorcoes || 0} porções`],
        ["porcao", "Peso da porção", (item) => `${item.pesoPorcao || 0} g`],
        ["calorias", "Calorias", (item) => `${item.calorias || 0} kcal`],
        ["proteinas", "Proteínas", (item) => `${item.proteinas || 0} g`],
        ["sodio", "Sódio", (item) => `${item.sodio || 0} mg`],
        ["custo", "Custo por porção", (item) => currencyPt(item.custoPorcao)],
        ["alergenicos", "Alergênicos", (item) => (item.alergenicos || []).join?.(", ") || item.alergenicos || "Nenhum declarado"],
        ["status", "Status", (item) => item.status || "Em revisão"]
      ]
    },
    desperdicio: {
      label: "Desperdício e resto-ingestão",
      description: "Sobras, restos, taxa, custo e motivo por refeição",
      icon: "recycle",
      periodic: true,
      source: currentData.wasteRecords,
      status: (item) => wasteIndicators(item).rate > 7 ? "Crítico" : wasteIndicators(item).rate > 4 ? "Atenção" : "Dentro da meta",
      columns: [
        ["data", "Data", (item) => item.data || formatDatePt(item.dataIso)],
        ["unidade", "Unidade", reportUnitLabel],
        ["refeicao", "Refeição", (item) => item.refeicao || "Não informada"],
        ["producao", "Produção", (item) => `${item.producaoKg || 0} kg`],
        ["sobra", "Sobra limpa", (item) => `${item.sobraLimpaKg || 0} kg`],
        ["resto", "Resto-ingestão", (item) => `${item.restoKg || 0} kg`],
        ["taxa", "Taxa total", (item) => `${wasteIndicators(item).rate.toFixed(2).replace(".", ",")}%`],
        ["porPessoa", "Resto por pessoa", (item) => `${wasteIndicators(item).platePerPerson.toFixed(1).replace(".", ",")} g`],
        ["impacto", "Impacto estimado", (item) => currencyPt(wasteIndicators(item).impact)],
        ["motivo", "Motivo", (item) => item.motivo || "Não informado"]
      ]
    },
    custos: {
      label: "Custo real por refeição",
      description: "Apuração completa por competência e unidade",
      icon: "calculator",
      periodic: false,
      source: currentData.costRecords,
      status: (item) => item.status || "Em apuração",
      columns: [
        ["competencia", "Competência", (item) => item.competencia || "Não informada"],
        ["unidade", "Unidade", reportUnitLabel],
        ["ingredientes", "Ingredientes", (item) => currencyPt(costIndicators(item).ingredients)],
        ["maoObra", "Mão de obra", (item) => currencyPt(costIndicators(item).labor)],
        ["utilidades", "Utilidades", (item) => currencyPt(costIndicators(item).utilities)],
        ["outros", "Outros", (item) => currencyPt(costIndicators(item).others)],
        ["total", "Custo total", (item) => currencyPt(costIndicators(item).total)],
        ["refeicoes", "Refeições", (item) => analyticsNumber(costIndicators(item).meals)],
        ["custoRefeicao", "Custo por refeição", (item) => currencyPt(costIndicators(item).perMeal)],
        ["status", "Status", (item) => item.status || "Em apuração"]
      ]
    },
    auditorias: {
      label: "Auditorias de qualidade",
      description: "Conformidade, ocorrências críticas e planos de ação",
      icon: "shield-check",
      periodic: true,
      source: currentData.qualityAudits,
      status: (item) => item.status || "Plano em andamento",
      columns: [
        ["data", "Data", (item) => item.data || formatDatePt(item.dataIso)],
        ["unidade", "Unidade", reportUnitLabel],
        ["modelo", "Modelo", (item) => item.modelo || "Checklist"],
        ["auditor", "Auditor", (item) => item.auditor || "Não informado"],
        ["conformidade", "Conformidade", (item) => `${auditScore(item)}%`],
        ["naoConformidades", "Não conformidades", (item) => item.naoConformidades || 0],
        ["criticas", "Críticas", (item) => item.criticas || 0],
        ["plano", "Plano de ação", (item) => item.planoAcao || "Não informado"],
        ["prazo", "Prazo", (item) => item.prazo || "Não informado"],
        ["status", "Status", (item) => item.status || "Plano em andamento"]
      ]
    },
    usuarios: {
      label: "Usuários e equipe",
      description: "Acessos, cargos, unidades e situação das contas",
      icon: "users-round",
      periodic: false,
      source: currentData.users,
      status: (item) => item.active === false ? "Bloqueado" : "Ativo",
      columns: [
        ["nome", "Nome", (item) => item.name || item.nome || "Sem nome"],
        ["email", "E-mail", (item) => item.email || "Não informado"],
        ["cargo", "Cargo", (item) => item.role || item.cargo || "Não informado"],
        ["unidade", "Unidade", reportUnitLabel],
        ["ultimoAcesso", "Último acesso", (item) => item.lastAccess || item.ultimoAcesso || "Não informado"],
        ["status", "Status", (item) => item.active === false ? "Bloqueado" : "Ativo"]
      ]
    },
    reservas: {
      label: "Reservas e escolhas",
      description: "Demanda confirmada por unidade, turno e prato",
      icon: "calendar-check-2",
      periodic: true,
      source: currentData.reservations,
      status: (item) => item.statusReserva || recordStatus(item, "Ativa"),
      columns: [
        ["data", "Data", (item) => formatDatePt(item.data || item.dataIso || item.timestampReserva)],
        ["unidade", "Unidade", reportUnitLabel],
        ["turno", "Turno", (item) => item.turno || item.horario || "Não informado"],
        ["escolha", "Escolha", (item) => item.escolhaPrato || item.escolha || "Não informada"],
        ["status", "Status", (item) => item.statusReserva || recordStatus(item, "Ativa")]
      ]
    }
  };
}

function reportSelectedColumns(definition) {
  const configured = dashboardFilters.relatorios.campos?.[dashboardFilters.relatorios.tipo];
  const validIds = new Set(definition.columns.map(([id]) => id));
  const selected = Array.isArray(configured) ? configured.filter((id) => validIds.has(id)) : [];
  return selected.length ? definition.columns.filter(([id]) => selected.includes(id)) : definition.columns;
}

function reportPeriodLabel(definition, value) {
  if (!definition.periodic) return "Estado atual";
  if (value === "todos") return "Todo o histórico";
  return `Últimos ${value} dias`;
}

function buildCustomReport() {
  const filters = dashboardFilters.relatorios;
  const definitions = reportDefinitions();
  const definition = definitions[filters.tipo] || definitions.estoque;
  const selectedUnit = filters.unidade || "todas";
  const period = definition.periodic ? filters.periodo : "todos";
  const scoped = definition.source.filter((item) => reportMatchesUnit(item, selectedUnit))
    .filter((item) => period === "todos" || analyticsInPeriod(item, period));
  const statuses = Array.from(new Set(scoped.map((item) => definition.status(item)).filter(Boolean))).sort((a, b) => a.localeCompare(b, "pt-BR"));
  const searchText = String(filters.busca || "").trim();
  const search = searchText ? slugify(searchText) : "";
  const records = scoped.filter((item) => {
    const status = definition.status(item);
    if (filters.status === "alertas" && filters.tipo === "estoque" && !productNeedsPurchase(item)) return false;
    if (!["todos", "alertas"].includes(filters.status) && slugify(status) !== filters.status) return false;
    if (!search) return true;
    return definition.columns.some(([, , value]) => slugify(value(item)).includes(search));
  });
  const columns = reportSelectedColumns(definition);
  const rows = records.map((item) => Object.fromEntries(columns.map(([id, label, value]) => [id, { label, value: String(value(item) ?? "") }])));
  return { definition, definitions, columns, rows, records, statuses, period };
}

function reportSpecificKpi(report) {
  const type = dashboardFilters.relatorios.tipo;
  if (type === "estoque") {
    const alerts = report.records.filter(productNeedsPurchase).length;
    return ["!", alerts, "itens em atenção", "abaixo do mínimo, faltando ou vencendo"];
  }
  if (type === "avaliacoes") {
    const values = report.records.map((item) => analyticsRatingValue(item.nivel || item.rating || item.avaliacao)).filter(Boolean);
    const average = values.length ? (values.reduce((sum, value) => sum + value, 0) / values.length).toFixed(1).replace(".", ",") : "--";
    return ["★", average, "satisfação média", `${values.length} avaliação(ões) com nota`];
  }
  if (type === "pedidos" || type === "notas") {
    const total = report.records.reduce((sum, item) => sum + parseNumber(item.valor || item.valorTotal || item.total), 0);
    return ["$", currencyPt(total), "valor consolidado", `somado em ${report.records.length} registro(s)`];
  }
  if (type === "entregas") {
    const pending = report.records.reduce((sum, item) => sum + Math.max(parseNumber(item.qtdPedida) - parseNumber(item.qtdEntregue), 0), 0);
    return ["⇄", analyticsNumber(pending), "quantidade pendente", "diferença entre pedido e entregue"];
  }
  if (type === "producao") {
    const total = report.records.reduce((sum, item) => sum + parseNumber(item.quantidade), 0);
    return ["▣", analyticsNumber(total), "refeições planejadas", "total no recorte selecionado"];
  }
  if (type === "solicitacoes") {
    const meals = report.records.reduce((sum, item) => sum + Number(item.quantidadeRefeicoes || 1), 0);
    const pending = report.records.filter((item) => ["PENDENTE_APROVACAO", "APROVADA", "EM_PREPARO"].includes(item.status)).length;
    return ["+", analyticsNumber(meals), "refeições extras", `${pending} solicitação(ões) ainda abertas`];
  }
  if (type === "fichas") {
    const average = report.records.length ? report.records.reduce((sum, item) => sum + parseNumber(item.custoPorcao), 0) / report.records.length : 0;
    return ["$", average ? currencyPt(average) : "--", "custo médio por porção", "calculado pelas fichas selecionadas"];
  }
  if (type === "desperdicio") {
    const production = report.records.reduce((sum, item) => sum + parseNumber(item.producaoKg), 0);
    const total = report.records.reduce((sum, item) => sum + wasteIndicators(item).total, 0);
    return ["↘", production ? `${(total / production * 100).toFixed(1).replace(".", ",")}%` : "--", "desperdício consolidado", `${currencyPt(report.records.reduce((sum, item) => sum + wasteIndicators(item).impact, 0))} de impacto`];
  }
  if (type === "custos") {
    const total = report.records.reduce((sum, item) => sum + costIndicators(item).total, 0);
    const meals = report.records.reduce((sum, item) => sum + costIndicators(item).meals, 0);
    return ["$", meals ? currencyPt(total / meals) : "--", "custo real/refeição", `${analyticsNumber(meals)} refeições apuradas`];
  }
  if (type === "auditorias") {
    const average = report.records.length ? report.records.reduce((sum, item) => sum + auditScore(item), 0) / report.records.length : 0;
    return ["✓", average ? `${average.toFixed(0)}%` : "--", "conformidade média", `${report.records.reduce((sum, item) => sum + parseNumber(item.naoConformidades), 0)} ocorrência(s)`];
  }
  if (type === "cardapios") return ["▤", report.records.filter((item) => slugify(recordStatus(item)).includes("aprov")).length, "cardápios aprovados", "prontos para produção"];
  if (type === "usuarios") return ["◎", report.records.filter((item) => item.active !== false).length, "contas ativas", "usuários com acesso liberado"];
  return ["◷", report.records.filter((item) => !slugify(item.statusReserva || item.status).includes("cancel")).length, "reservas ativas", "demanda confirmada"];
}

function renderRelatorios() {
  const filters = dashboardFilters.relatorios;
  const report = buildCustomReport();
  const unitNames = new Set(report.records.map(reportUnitLabel).filter((name) => name !== "Não informada"));
  const specificKpi = reportSpecificKpi(report);
  const selectedUnitName = filters.unidade === "todas" ? "Todas as unidades" : filters.unidade === "sem_unidade" ? "Sem unidade vinculada" : currentData.units.find((unit) => unit.id === filters.unidade)?.nome || "Unidade selecionada";
  const unitOptions = ['<option value="todas">Todas as unidades</option>', ...currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${filters.unidade === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`), `<option value="sem_unidade" ${filters.unidade === "sem_unidade" ? "selected" : ""}>Sem unidade vinculada</option>`].join("");
  const typeOptions = Object.entries(report.definitions).map(([id, definition]) => `<option value="${id}" ${filters.tipo === id ? "selected" : ""}>${escapeHtml(definition.label)}</option>`).join("");
  const statusOptions = [
    '<option value="todos">Todos os status</option>',
    filters.tipo === "estoque" ? `<option value="alertas" ${filters.status === "alertas" ? "selected" : ""}>Somente alertas</option>` : "",
    ...report.statuses.map((status) => `<option value="${slugify(status)}" ${filters.status === slugify(status) ? "selected" : ""}>${escapeHtml(status)}</option>`)
  ].join("");
  const previewRows = report.rows.slice(0, 50).map((row) => `<tr>${report.columns.map(([id]) => `<td>${escapeHtml(row[id]?.value || "")}</td>`).join("")}</tr>`).join("");
  const fieldChecks = report.definition.columns.map(([id, label]) => {
    const checked = report.columns.some(([selectedId]) => selectedId === id);
    return `<label class="report-field-option"><input type="checkbox" data-report-field="${id}" ${checked ? "checked" : ""}><span>${escapeHtml(label)}</span></label>`;
  }).join("");
  const generatedAt = new Date().toLocaleString("pt-BR", { dateStyle: "short", timeStyle: "short" });
  return `
    ${pageHead("relatorios", '<button class="secondary-button" type="button" data-action="imprimir-relatorio"><i data-lucide="file-down"></i> PDF / Imprimir</button><button class="primary-button" type="button" data-action="exportar-relatorio"><i data-lucide="download"></i> Exportar CSV</button>')}
    <section class="report-builder" aria-label="Construtor de relatório">
      <div class="report-builder-head">
        <div><span>Construtor de relatório</span><h2>Escolha exatamente o que deseja analisar</h2><p>Combine tipo de informação, unidade, período, status e campos antes de exportar.</p></div>
        <i data-lucide="sliders-horizontal"></i>
      </div>
      <div class="report-templates" aria-label="Modelos rápidos">
        <span>Modelos rápidos</span>
        <button type="button" data-report-template="estoque-critico"><i data-lucide="package-search"></i> Estoque crítico</button>
        <button type="button" data-report-template="comentarios"><i data-lucide="messages-square"></i> Comentários</button>
        <button type="button" data-report-template="entregas-atrasadas"><i data-lucide="truck"></i> Entregas atrasadas</button>
        <button type="button" data-report-template="notas-pendentes"><i data-lucide="receipt-text"></i> Notas pendentes</button>
      </div>
      <div class="report-filter-grid">
        <label><span>Informação</span><select data-filter-page="relatorios" data-filter-key="tipo">${typeOptions}</select></label>
        <label><span>Unidade</span><select data-filter-page="relatorios" data-filter-key="unidade">${unitOptions}</select></label>
        <label><span>Período</span><select data-filter-page="relatorios" data-filter-key="periodo" ${report.definition.periodic ? "" : "disabled"}><option value="todos" ${report.period === "todos" ? "selected" : ""}>${report.definition.periodic ? "Todo o histórico" : "Estado atual"}</option><option value="7" ${report.period === "7" ? "selected" : ""}>Últimos 7 dias</option><option value="30" ${report.period === "30" ? "selected" : ""}>Últimos 30 dias</option><option value="90" ${report.period === "90" ? "selected" : ""}>Últimos 90 dias</option><option value="365" ${report.period === "365" ? "selected" : ""}>Últimos 12 meses</option></select></label>
        <label><span>Status / avaliação</span><select data-filter-page="relatorios" data-filter-key="status">${statusOptions}</select></label>
        <label class="report-search"><span>Busca livre</span><div><i data-lucide="search"></i><input type="search" value="${escapeHtml(filters.busca || "")}" placeholder="Produto, comentário, fornecedor..." data-report-search></div></label>
      </div>
      <div class="report-fields">
        <div><strong>Campos incluídos</strong><span>${report.columns.length} de ${report.definition.columns.length} selecionados</span></div>
        <div class="report-field-grid">${fieldChecks}</div>
      </div>
      <div class="report-builder-actions">
        <button class="ghost-button" type="button" data-action="limpar-filtros"><i data-lucide="rotate-ccw"></i> Limpar</button>
        <button class="primary-button" type="button" data-action="gerar-relatorio"><i data-lucide="scan-search"></i> Atualizar prévia</button>
      </div>
    </section>
    ${kpiGrid([
      ["▤", report.records.length, "registros encontrados", report.definition.label],
      ["⌂", unitNames.size, "unidades com dados", selectedUnitName],
      ["◷", reportPeriodLabel(report.definition, report.period), "período analisado", filters.busca ? `busca: ${filters.busca}` : "sem busca adicional"],
      specificKpi
    ])}
    <section class="report-preview-panel">
      <header>
        <div><span class="report-preview-icon"><i data-lucide="${report.definition.icon}"></i></span><div><h2>${escapeHtml(report.definition.label)}</h2><p>${escapeHtml(report.definition.description)} · ${escapeHtml(selectedUnitName)}</p></div></div>
        <div class="report-preview-meta"><strong>${report.records.length} registro(s)</strong><span>Gerado em ${escapeHtml(generatedAt)}</span></div>
      </header>
      <div class="report-print-meta"><strong>${escapeHtml(currentData.company)}</strong><span>${escapeHtml(reportPeriodLabel(report.definition, report.period))} · ${escapeHtml(selectedUnitName)}</span></div>
      ${report.records.length ? `<div class="table-wrap report-table-wrap"><table><thead><tr>${report.columns.map(([, label]) => `<th>${escapeHtml(label)}</th>`).join("")}</tr></thead><tbody>${previewRows}</tbody></table></div>${report.records.length > 50 ? `<p class="report-limit-note">A prévia mostra 50 de ${report.records.length} registros. O CSV inclui todos.</p>` : ""}` : emptyState("Nenhum registro encontrado", "Altere os filtros ou escolha “Sem unidade vinculada” para localizar registros antigos ainda sem filial definida.")}
      <footer><span>Os dados exportados respeitam todos os filtros e campos selecionados acima.</span><div><button class="secondary-button" type="button" data-action="imprimir-relatorio"><i data-lucide="printer"></i> Imprimir</button><button class="primary-button" type="button" data-action="exportar-relatorio"><i data-lucide="file-spreadsheet"></i> Baixar CSV</button></div></footer>
    </section>
  `;
}

function renderUsuarios() {
  const filters = dashboardFilters.usuarios;
  const workspaceHead = `
    <header class="users-reference-head">
      <div><h1>Usuários e funcionários</h1><p>Gerencie equipe, atribuições individuais e regras específicas de cada unidade.</p></div>
      <div class="users-head-actions">
        <button class="users-text-action" type="button" data-action="exportar-usuarios"><i data-lucide="download"></i><span>Exportar</span></button>
        <button class="users-new-button" type="button" data-action="novo-funcionario"><i data-lucide="plus"></i><span>Novo usuário</span></button>
      </div>
    </header>
    <nav class="users-workspace-tabs" aria-label="Áreas de usuários">
      <button class="${filters.aba !== "regras-unidade" ? "active" : ""}" type="button" data-users-view="equipe"><i data-lucide="users-round"></i>Equipe e acessos</button>
      <button class="${filters.aba === "regras-unidade" ? "active" : ""}" type="button" data-users-view="regras-unidade"><i data-lucide="clock-3"></i>Regras por unidade</button>
    </nav>`;
  if (filters.aba === "regras-unidade") {
    userDetailsOpen = false;
    return `<section class="users-reference-page">${workspaceHead}${renderUnitRulesWorkspace()}</section>`;
  }
  const searchValue = String(filters.busca || "").trim();
  const search = searchValue ? slugify(searchValue) : "";
  const employees = currentData.users.filter((item) => item.funcionario !== false && !["Usuário comum", "Usuário"].includes(item.role));
  const commonUsers = currentData.users.filter((item) => item.funcionario === false || ["Usuário comum", "Usuário"].includes(item.role));
  const blocked = currentData.users.filter((item) => !item.active).length;
  const roles = Array.from(new Set(currentData.users.map((item) => item.role).filter(Boolean)));
  const filteredUsers = currentData.users.filter((item) => {
    if (filters.unidade !== "todas" && item.unitId !== filters.unidade && item.unit !== filters.unidade) return false;
    if (filters.cargo !== "todos" && item.role !== filters.cargo) return false;
    if (filters.status === "ativos" && !item.active) return false;
    if (filters.status === "bloqueados" && item.active) return false;
    if (search && !slugify(`${item.name} ${item.email} ${item.role} ${item.unit}`).includes(search)) return false;
    return true;
  });
  const pageSize = Math.max(5, Number(filters.porPagina || 10));
  const pageCount = Math.max(1, Math.ceil(filteredUsers.length / pageSize));
  filters.pagina = Math.min(Math.max(1, Number(filters.pagina || 1)), pageCount);
  const start = (filters.pagina - 1) * pageSize;
  const pageUsers = filteredUsers.slice(start, start + pageSize);
  const selected = currentData.users.find((item) => item.id === selectedRows.usuarios) || pageUsers[0] || currentData.users[0] || { permissions: {} };
  const unitOptions = ['<option value="todas">Todas</option>', ...currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${filters.unidade === unit.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`)].join("");
  const pageButtons = Array.from({ length: Math.min(pageCount, 4) }, (_, index) => index + 1);

  return `
    <section class="users-reference-page">
      ${workspaceHead}

      <section class="users-summary-grid">
        ${userSummaryCard("user-round", currentData.users.length, "usuários", "Total de usuários cadastrados")}
        ${userSummaryCard("users-round", employees.length, "funcionários", "Com acesso operacional")}
        ${userSummaryCard("user", commonUsers.length, "comuns", "Acesso limitado")}
        ${userSummaryCard("lock-keyhole", blocked, "bloqueados", "Contas inativas")}
      </section>

      <section class="users-filter-card">
        <label class="users-search"><i data-lucide="search"></i><input type="search" value="${escapeHtml(filters.busca || "")}" placeholder="Buscar por nome ou e-mail..." data-user-search></label>
        <label><span>Unidade</span><select data-filter-page="usuarios" data-filter-key="unidade">${unitOptions}</select></label>
        <label><span>Cargo</span><select data-filter-page="usuarios" data-filter-key="cargo"><option value="todos">Todos</option>${roles.map((role) => `<option value="${escapeHtml(role)}" ${filters.cargo === role ? "selected" : ""}>${escapeHtml(role)}</option>`).join("")}</select></label>
        <label><span>Status</span><select data-filter-page="usuarios" data-filter-key="status"><option value="todos">Todos</option><option value="ativos" ${filters.status === "ativos" ? "selected" : ""}>Ativos</option><option value="bloqueados" ${filters.status === "bloqueados" ? "selected" : ""}>Bloqueados</option></select></label>
        <button class="users-clear-filter" type="button" data-action="limpar-filtros-usuarios"><i data-lucide="list-filter"></i><span>Limpar filtros</span></button>
      </section>

      <section class="users-table-card">
        <div class="users-table-scroll">
          <table class="users-reference-table">
            <thead><tr><th>Usuário</th><th>E-mail</th><th>Cargo</th><th>Unidade</th><th>Último acesso</th><th>Status</th><th>Ações</th></tr></thead>
            <tbody>${pageUsers.length ? pageUsers.map((item) => userReferenceRow(item, selected.id === item.id)).join("") : '<tr><td colspan="7" class="users-empty-row">Nenhum usuário encontrado.</td></tr>'}</tbody>
          </table>
        </div>
        <footer class="users-table-footer">
          <span>Mostrando ${filteredUsers.length ? start + 1 : 0} a ${Math.min(start + pageSize, filteredUsers.length)} de ${filteredUsers.length} usuários</span>
          <div class="users-pagination">
            <button type="button" data-user-page="${filters.pagina - 1}" ${filters.pagina <= 1 ? "disabled" : ""} aria-label="Página anterior"><i data-lucide="chevron-left"></i></button>
            ${pageButtons.map((page) => `<button class="${page === filters.pagina ? "active" : ""}" type="button" data-user-page="${page}">${page}</button>`).join("")}
            ${pageCount > 4 ? '<span>...</span>' : ""}
            <button type="button" data-user-page="${filters.pagina + 1}" ${filters.pagina >= pageCount ? "disabled" : ""} aria-label="Próxima página"><i data-lucide="chevron-right"></i></button>
          </div>
          <select data-filter-page="usuarios" data-filter-key="porPagina"><option value="10" ${pageSize === 10 ? "selected" : ""}>10 por página</option><option value="20" ${pageSize === 20 ? "selected" : ""}>20 por página</option><option value="50" ${pageSize === 50 ? "selected" : ""}>50 por página</option></select>
        </footer>
      </section>

      <div class="user-drawer-backdrop" data-close-user-details></div>
      ${userManagementPanel(selected, getUserActivity(selected).slice(0, 5))}
    </section>
  `;
}

function unitRuleInput(path, label, value) {
  return `<label><span>${escapeHtml(label)}</span><input type="time" value="${escapeHtml(value)}" data-unit-rule="${escapeHtml(path)}"></label>`;
}

function renderUnitRulesWorkspace() {
  const selected = currentData.units.find((item) => item.id === selectedRows.unidades) || currentData.units[0];
  if (!selected) return emptyState("Nenhuma unidade cadastrada", "Cadastre uma unidade antes de definir os horários operacionais.");
  const rules = normalizeUnitOperationalRules(selected.operationalRules || {});
  const lunch = rules.refeicoes.almoco;
  const dinner = rules.refeicoes.jantar;
  const unitOptions = currentData.units.map((unit) => `<option value="${escapeHtml(unit.id)}" ${unit.id === selected.id ? "selected" : ""}>${escapeHtml(unit.nome)}</option>`).join("");
  return `
    <section class="unit-rules-intro">
      <span><i data-lucide="git-branch"></i></span>
      <div><strong>Regras isoladas por unidade</strong><p>Uma alteração aqui vale somente para a unidade selecionada. Contas antigas continuam usando os horários padrão até que a unidade seja personalizada.</p></div>
    </section>
    <section class="unit-rules-layout">
      <aside class="unit-rules-list" aria-label="Unidades cadastradas">
        <label><span>Unidade em edição</span><select data-unit-rules-select>${unitOptions}</select></label>
        ${currentData.units.map((unit) => {
          const unitRules = normalizeUnitOperationalRules(unit.operationalRules || {});
          return `<button class="${unit.id === selected.id ? "active" : ""}" type="button" data-unit-rules-id="${escapeHtml(unit.id)}"><span><strong>${escapeHtml(unit.nome)}</strong><small>${escapeHtml(unit.status)} · ${escapeHtml(unit.tipo)}</small></span><em>${escapeHtml(unitRules.refeicoes.almoco.servicoInicio)}</em></button>`;
        }).join("")}
      </aside>
      <div class="unit-rules-editor">
        <header><div><span>Horários efetivos</span><h2>${escapeHtml(selected.nome)}</h2><p>Configure serviço, reservas, avaliações e limite de retirada.</p></div><button class="primary-button" type="button" data-action="salvar-regras-unidade"><i data-lucide="save"></i>Salvar regras</button></header>
        <section class="meal-rule-section">
          <div class="meal-rule-title"><span><i data-lucide="sun"></i></span><div><h3>Almoço</h3><p>Janela utilizada pelos usuários vinculados a esta unidade.</p></div></div>
          <div class="meal-rule-grid">
            ${unitRuleInput("refeicoes.almoco.servicoInicio", "Início do serviço", lunch.servicoInicio)}
            ${unitRuleInput("refeicoes.almoco.servicoFim", "Fim do serviço", lunch.servicoFim)}
            ${unitRuleInput("refeicoes.almoco.reservaInicio", "Reservas a partir de", lunch.reservaInicio)}
            ${unitRuleInput("refeicoes.almoco.reservaFim", "Reservas até", lunch.reservaFim)}
            ${unitRuleInput("refeicoes.almoco.avaliacaoInicio", "Avaliação a partir de", lunch.avaliacaoInicio)}
            ${unitRuleInput("refeicoes.almoco.avaliacaoFim", "Avaliação até", lunch.avaliacaoFim)}
            ${unitRuleInput("refeicoes.almoco.retiradaLimite", "Limite de retirada", lunch.retiradaLimite)}
          </div>
        </section>
        <section class="meal-rule-section">
          <div class="meal-rule-title dinner"><span><i data-lucide="moon-star"></i></span><div><h3>Jantar</h3><p>Horários noturnos podem atravessar a meia-noite.</p></div></div>
          <div class="meal-rule-grid">
            ${unitRuleInput("refeicoes.jantar.servicoInicio", "Início do serviço", dinner.servicoInicio)}
            ${unitRuleInput("refeicoes.jantar.servicoFim", "Fim do serviço", dinner.servicoFim)}
            ${unitRuleInput("refeicoes.jantar.reservaInicio", "Reservas a partir de", dinner.reservaInicio)}
            ${unitRuleInput("refeicoes.jantar.reservaFim", "Reservas até", dinner.reservaFim)}
            ${unitRuleInput("refeicoes.jantar.avaliacaoInicio", "Avaliação a partir de", dinner.avaliacaoInicio)}
            ${unitRuleInput("refeicoes.jantar.avaliacaoFim", "Avaliação até", dinner.avaliacaoFim)}
            ${unitRuleInput("refeicoes.jantar.retiradaLimite", "Limite de retirada", dinner.retiradaLimite)}
          </div>
        </section>
        <footer class="unit-rules-effective"><i data-lucide="info"></i><span>O aplicativo carrega estas regras no login. Funcionários de outras unidades não recebem esta configuração.</span></footer>
      </div>
    </section>`;
}

function userSummaryCard(icon, value, label, hint) {
  return `<article class="users-summary-card"><span><i data-lucide="${icon}"></i></span><div><strong>${escapeHtml(value)}</strong><p>${escapeHtml(label)}</p><small>${escapeHtml(hint)}</small></div></article>`;
}

function userReferenceRow(item, selected) {
  const common = item.funcionario === false || ["Usuário comum", "Usuário"].includes(item.role);
  return `
    <tr class="${selected ? "selected" : ""}" data-user-row="${escapeHtml(item.id)}">
      <td data-label="Usuário"><div class="users-person"><span class="avatar">${escapeHtml(initials(item.name))}</span><div><strong>${escapeHtml(item.name)}</strong>${item.role?.toLowerCase().includes("admin") || item.role?.toLowerCase().includes("gerente") ? "<small>Admin</small>" : ""}</div></div></td>
      <td data-label="E-mail">${escapeHtml(item.email || "Sem e-mail")}</td>
      <td data-label="Cargo">${escapeHtml(item.role || "Não informado")}</td>
      <td data-label="Unidade">${escapeHtml(item.unit || "Não definida")}</td>
      <td data-label="Último acesso">${escapeHtml(item.lastAccess || "Nunca acessou")}</td>
      <td data-label="Status"><span class="users-status ${item.active ? "active" : "blocked"}">${item.deleted ? "Exclusão pendente" : item.active ? "Ativo" : "Bloqueado"}</span></td>
      <td data-label="Ações"><button class="users-row-menu" type="button" data-select-user="${escapeHtml(item.id)}" aria-label="Gerenciar ${escapeHtml(item.name)}"><i data-lucide="ellipsis-vertical"></i></button></td>
    </tr>
  `;
}

function userWorkSchedule(userData) {
  return [userData.shift, userData.horario, userData.plantao].filter((value) => value && value !== "Não informado").join(" · ") || "Não informado";
}

function userActivityLabel(action) {
  const labels = {
    LOGIN_APP: "Acesso ao aplicativo",
    USUARIO_CRIADO: "Conta criada",
    USUARIO_EDITADO: "Dados atualizados",
    USUARIO_BLOQUEADO: "Acesso bloqueado",
    USUARIO_REATIVADO: "Acesso reativado",
    SENHA_REDEFINIDA: "Redefinição de senha enviada",
    EXCLUSAO_SOLICITADA: "Exclusão de conta solicitada",
    EXCLUSAO_CANCELADA: "Exclusão cancelada",
    ESTOQUE_ATUALIZADO: "Movimentação de estoque",
    CARDAPIO_EDITADO: "Cardápio atualizado",
    REGRAS_UNIDADE_EDITADAS: "Horários da unidade atualizados",
    SOLICITACAO_REFEICAO_CRIADA: "Solicitação de refeição criada",
    SOLICITACAO_REFEICAO_STATUS: "Atendimento de refeição atualizado",
    SOLICITACOES_REFEICAO_CONFIGURADAS: "Setores solicitantes configurados",
    PASSAGEM_TURNO: "Passagem de turno",
    TAREFA_PREPARO: "Tarefa de preparo"
  };
  return labels[action] || String(action || "Atividade").replaceAll("_", " ");
}

function formatActivityDate(value) {
  const timestamp = Number(value || 0);
  if (!timestamp) return "Sem horário";
  return new Date(timestamp).toLocaleString("pt-BR", { dateStyle: "short", timeStyle: "short" });
}

function getUserActivity(userData = null) {
  const audit = (currentData.userAudit || []).filter((item) => {
    if (!userData) return true;
    const names = [item.targetName, item.actorName, item.responsavel, item.nomeUsuario].filter(Boolean).map(slugify);
    return item.targetUid === userData.id || item.uid === userData.id || item.usuarioId === userData.id || names.includes(slugify(userData.name));
  });
  if (userData?.lastAccessAt) {
    audit.push({ id: `login_${userData.id}`, targetUid: userData.id, targetName: userData.name, actorName: userData.name, action: "LOGIN_APP", detail: "Último acesso registrado pelo aplicativo", createdAt: userData.lastAccessAt });
  }
  return audit.sort((a, b) => Number(b.createdAt || b.timestamp || 0) - Number(a.createdAt || a.timestamp || 0));
}

function userActivityItem(item) {
  return `
    <article class="user-activity-item">
      <span class="activity-mark">${escapeHtml(initials(item.actorName || item.targetName || "A"))}</span>
      <div><strong>${escapeHtml(userActivityLabel(item.action))}</strong><p>${escapeHtml(item.detail || "Atividade registrada")}</p><small>${escapeHtml(item.actorName || item.targetName || "Sistema")} · ${escapeHtml(formatActivityDate(item.createdAt || item.timestamp))}</small></div>
    </article>
  `;
}

function userManagementPanel(selected, activities) {
  const currentUid = currentAuthUser()?.uid || "";
  const isSelf = selected.id && selected.id === currentUid;
  const permissions = selected.permissions || {};
  const manager = String(selected.role || "").toLowerCase().includes("admin") || String(selected.role || "").toLowerCase().includes("gerente");
  const unitAccess = selected.unitAccess || (selected.unitId ? { [selected.unitId]: true } : {});
  const units = manager ? currentData.units : currentData.units.filter((unit) => unitAccess[unit.id] || unit.id === selected.unitId || unit.nome === selected.unit);
  return `
    <aside class="user-reference-drawer" aria-label="Detalhes do usuário">
      <header><strong>Detalhes do usuário</strong><button type="button" data-close-user-details aria-label="Fechar detalhes"><i data-lucide="x"></i></button></header>
      <section class="user-drawer-profile">
        <span class="avatar">${escapeHtml(initials(selected.name))}</span>
        <div><h2>${escapeHtml(selected.name || "Nenhum usuário")}</h2><p>${escapeHtml(selected.role || "Não informado")}</p><small><i data-lucide="mail"></i>${escapeHtml(selected.email || "Sem e-mail")}</small><small><i data-lucide="phone"></i>${escapeHtml(selected.phone || "Não informado")}</small></div>
      </section>

      <button class="user-drawer-info" type="button" data-action="editar-funcionario">
        <span><i data-lucide="shield-check"></i></span><div><strong>Grupo de permissões</strong><p>${escapeHtml(selected.role || "Usuário")}</p><small>${manager ? "Acesso total ao sistema e configurações." : "Acesso definido pelas atribuições do cargo."}</small></div><i data-lucide="chevron-right"></i>
      </button>
      <section class="user-drawer-info static">
        <span><i data-lucide="building-2"></i></span><div><strong>Acesso às unidades</strong><p>${units.length ? units.map((unit) => `• ${escapeHtml(unit.nome)}${unit.id === selected.unitId || unit.nome === selected.unit ? " (Padrão)" : ""}`).join("<br>") : "Nenhuma unidade definida"}</p></div>
      </section>
      <section class="user-drawer-info static">
        <span><i data-lucide="clock-3"></i></span><div><strong>Informações de acesso</strong><small>Último acesso</small><p>${escapeHtml(selected.lastAccess || "Nunca acessou")}</p><small>Escala</small><p>${escapeHtml(userWorkSchedule(selected))}</p></div>
      </section>

      <section class="user-drawer-permissions">
        <div class="user-permissions-heading"><div><h3>Permissões e configurações</h3><p>O cargo sugere um padrão, mas cada atribuição pode ser personalizada.</p></div><button type="button" data-action="restaurar-permissoes-cargo">Usar padrão do cargo</button></div>
        ${userPermissionToggle("active", "Usuário ativo", "Permite que o usuário acesse o sistema.", selected.active)}
        <details class="user-permission-groups" open>
          <summary>Atribuições funcionais <span>${Object.values(permissions).filter(Boolean).length}</span></summary>
          <label class="user-permission-toggle user-permission-choice"><span><strong>Criar refeição extra</strong><small>A configuração do setor vale para quem usa a opção automática.</small></span>
            <select data-meal-request-create-mode>
              <option value="setor">Seguir setor</option>
              <option value="permitir" ${permissions.solicitacoesRefeicaoCriar === true ? "selected" : ""}>Permitir</option>
              <option value="bloquear" ${permissions.solicitacoesRefeicaoCriar === false ? "selected" : ""}>Bloquear</option>
            </select>
          </label>
          ${userPermissionCatalog.filter(([key]) => key !== "solicitacoesRefeicaoCriar").map(([key, title, description]) => userPermissionToggle(key, title, description, permissions[key] === true)).join("")}
        </details>
        <details class="user-unit-access">
          <summary>Unidades permitidas <span>${units.length}</span></summary>
          <div>${currentData.units.map((unit) => `<label><input type="checkbox" data-user-unit-access="${escapeHtml(unit.id)}" ${manager || unitAccess[unit.id] || unit.id === selected.unitId ? "checked" : ""} ${unit.id === selected.unitId ? "disabled" : ""}><span><strong>${escapeHtml(unit.nome)}</strong><small>${unit.id === selected.unitId ? "Unidade principal" : unit.tipo}</small></span></label>`).join("")}</div>
        </details>
      </section>

      <div class="user-drawer-actions">
        <button class="users-save-permissions" type="button" data-action="salvar-permissoes-drawer">Salvar permissões</button>
        <div>
          <button class="users-block-button" type="button" data-action="${selected.deleted ? "cancelar-exclusao" : selected.active ? "bloquear-usuario" : "reativar-usuario"}" ${isSelf ? "disabled" : ""}><i data-lucide="${selected.active ? "lock-keyhole" : "lock-keyhole-open"}"></i>${selected.deleted ? "Cancelar exclusão" : selected.active ? "Bloquear usuário" : "Reativar usuário"}</button>
          <button class="users-reset-button" type="button" data-action="redefinir-senha"><i data-lucide="key-round"></i>Redefinir senha</button>
        </div>
        <button class="users-delete-link" type="button" data-action="excluir-usuario" ${isSelf ? "disabled" : ""}>Excluir conta e acesso</button>
      </div>

      <details class="user-drawer-activity"><summary>Atividade recente <span>${activities.length}</span></summary>${activities.length ? activities.map(userActivityItem).join("") : '<p class="muted">Nenhuma atividade registrada.</p>'}</details>
    </aside>
  `;
}

function userPermissionToggle(key, title, description, checked) {
  return `<label class="user-permission-toggle"><span><strong>${title}</strong><small>${description}</small></span><input type="checkbox" data-user-permission="${key}" ${checked ? "checked" : ""}><i></i></label>`;
}

function renderRolePermissions() {
  return panel("Cargos e acessos", "Resumo das áreas liberadas automaticamente para cada perfil", `
    <div class="role-permissions-grid">
      ${employeeRoles.map((role) => {
        const permissions = buildUserPermissions(role);
        return `<article><span class="avatar">${escapeHtml(initials(role))}</span><div><strong>${escapeHtml(role)}</strong><p>${Object.entries(permissions).filter(([, allowed]) => allowed).map(([name]) => name).join(" · ") || "Acesso básico ao cardápio"}</p></div></article>`;
      }).join("")}
    </div>
  `);
}

function renderUnidades() {
  const selected = currentData.units.find((item, index) => isSelected("unidades", item.id, index)) || currentData.units[0] || {};
  return `
    ${pageHead("unidades", '<button class="primary-button" type="button" data-action="nova-unidade">Nova unidade</button>')}
    ${kpiGrid([
      ["▦", currentData.units.length, "unidades", ""],
      ["◎", currentData.units.filter((item) => item.status !== "Bloqueada").length, "ativas", ""],
      ["▣", currentData.units.filter((item) => item.status === "Bloqueada").length, "bloqueada", ""],
      ["◌", currentData.users.length, "usuários", ""]
    ])}
    <section class="dashboard-grid">
      <div class="stack">
        ${panel("Unidades cadastradas", "", `
          <div class="toolbar">
            <input type="search" placeholder="Buscar unidades">
            <button class="secondary-button" type="button">Filtros</button>
          </div>
          ${table(["Unidade", "Código", "Responsável", "Usuários", "Status", "Ações"],
            currentData.units.map((item, index) => `
              <tr class="${isSelected("unidades", item.id, index) ? "selected" : ""}" data-row-type="unidades" data-row-id="${escapeHtml(item.id)}">
                <td>${entity(item.nome, item.cidade, "▦")}</td>
                <td>${escapeHtml(item.codigo)}</td>
                <td>${escapeHtml(item.responsavel)}</td>
                <td>${escapeHtml(item.usuarios)}</td>
                <td>${chip(item.status)}</td>
                <td><button class="icon-menu" type="button">⋮</button></td>
              </tr>
            `)
          )}
        `)}
      </div>
      ${detailPanel("Unidade selecionada", selected.nome, selected.tipo, [
        ["Código", selected.codigo],
        ["Empresa", currentData.company],
        ["Usuários ativos", `${selected.usuarios} usuários`],
        ["Última sincronização", selected.atualizado],
        ["Status", selected.status]
      ], ["Copiar código", "Bloquear unidade", "Ver usuários"])}
    </section>
  `;
}

function renderConfiguracoes() {
  const profile = currentData.companyProfile || defaultCompanyProfile({ nome: currentData.company });
  const settings = mergeCompanySettings(currentData.settings || {});
  currentData.companyProfile = profile;
  currentData.settings = settings;
  const backupDate = settings.backup.ultimoBackupEm
    ? formatActivityDate(settings.backup.ultimoBackupEm)
    : "Ainda não realizado";
  const tabs = [
    ["empresa", "building-2", "Empresa"],
    ["operacao", "sliders-horizontal", "Operação"],
    ["seguranca", "shield-check", "Segurança"],
    ["notificacoes", "bell", "Notificações"],
    ["plano", "credit-card", "Plano e backup"]
  ];
  return `
    ${pageHead("configuracoes", '<button class="primary-button" type="button" data-action="salvar-alteracoes"><i data-lucide="save"></i>Salvar alterações</button>')}
    <div class="tabs settings-tabs" role="tablist" aria-label="Áreas de configuração">
      ${tabs.map(([id, icon, label]) => `<button class="${settingsTab === id ? "active" : ""}" type="button" role="tab" aria-selected="${settingsTab === id}" data-settings-tab="${id}"><i data-lucide="${icon}"></i>${label}</button>`).join("")}
    </div>
    <section class="dashboard-grid settings-dashboard">
      <div class="stack settings-content">
        ${renderSettingsTab(profile, settings, backupDate)}
      </div>
      ${detailPanel("Resumo da conta", currentData.plan, "Configuração central", [
        ["Código da empresa", currentData.activationCode || "Não informado"],
        ["Unidades", `${currentData.units.length} cadastrada(s)`],
        ["Usuários", `${currentData.users.length} cadastrado(s)`],
        ["Último backup", backupDate],
        ["Plano atual", currentData.plan],
        ["Status", "Ativa"]
      ], ["Salvar alterações", "Gerar backup", "Copiar código"])}
    </section>
  `;
}

function renderSettingsTab(profile, settings, backupDate) {
  if (settingsTab === "operacao") {
    return `
      ${panel("Padrões da operação", "Valores usados nos alertas e novos registros da empresa", `
        <div class="settings-form-grid">
          ${settingsSelect("operacao.fusoHorario", "Fuso horário", settings.operacao.fusoHorario, [["America/Sao_Paulo", "Brasília (UTC-3)"], ["America/Manaus", "Manaus (UTC-4)"], ["America/Rio_Branco", "Rio Branco (UTC-5)"]])}
          ${settingsSelect("operacao.inicioSemana", "Início da semana", settings.operacao.inicioSemana, [["segunda", "Segunda-feira"], ["domingo", "Domingo"]])}
          ${settingsSelect("operacao.refeicaoPadrao", "Refeição inicial", settings.operacao.refeicaoPadrao, [["Almoço", "Almoço"], ["Jantar", "Jantar"], ["Café da manhã", "Café da manhã"]])}
          ${settingsNumber("operacao.percentualEstoqueCritico", "Alerta de estoque (%)", settings.operacao.percentualEstoqueCritico, 1, 100)}
          ${settingsNumber("operacao.percentualAlertaDesperdicio", "Alerta de desperdício (%)", settings.operacao.percentualAlertaDesperdicio, 1, 100)}
        </div>
        <div class="settings-toggle-list">
          ${settingsToggle("operacao.exigirUnidadeNosRegistros", "Exigir unidade nos registros", "Impede que novos dados operacionais sejam salvos sem identificação da unidade.", settings.operacao.exigirUnidadeNosRegistros)}
        </div>
      `)}
      ${panel("Unidades da empresa", "A estrutura completa é administrada na tela de Unidades", `
        <div class="settings-unit-summary">
          <span><b>${currentData.units.length}</b> unidades cadastradas</span>
          <span><b>${currentData.units.filter((unit) => unit.status === "Ativa").length}</b> unidades ativas</span>
          <button class="secondary-button" type="button" data-page-link="unidades"><i data-lucide="building-2"></i>Gerenciar unidades</button>
        </div>
      `)}
    `;
  }

  if (settingsTab === "seguranca") {
    return `
      ${panel("Sessão e ações administrativas", "Preferências de proteção aplicadas ao painel web", `
        <div class="settings-form-grid one-column">
          ${settingsSelect("seguranca.tempoSessaoMinutos", "Encerrar sessão por inatividade", String(settings.seguranca.tempoSessaoMinutos), [["15", "15 minutos"], ["30", "30 minutos"], ["60", "1 hora"], ["120", "2 horas"], ["480", "8 horas"]], "number")}
        </div>
        <div class="settings-toggle-list">
          ${settingsToggle("seguranca.confirmarAcoesCriticas", "Confirmar ações críticas", "Solicita confirmação antes de exclusões, bloqueios e alterações irreversíveis.", settings.seguranca.confirmarAcoesCriticas)}
          ${settingsToggle("seguranca.registrarAtividades", "Registrar atividades administrativas", "Mantém o histórico de acessos e alterações importantes.", settings.seguranca.registrarAtividades)}
        </div>
      `)}
      ${panel("Acesso do administrador", "A redefinição é enviada para o e-mail autenticado no Firebase", `
        <div class="settings-security-action">
          <div class="settings-icon"><i data-lucide="key-round"></i></div>
          <div><strong>Redefinir minha senha</strong><span>${escapeHtml(firebase.auth?.().currentUser?.email || "Entre com sua conta para usar esta ação")}</span></div>
          <button class="secondary-button" type="button" data-action="config-redefinir-senha">Enviar e-mail</button>
        </div>
        <div class="settings-info"><i data-lucide="shield-check"></i><span>A autenticação em dois fatores deve ser ativada no provedor de identidade ou no backend. Nenhum segredo é armazenado nesta página.</span></div>
      `)}
    `;
  }

  if (settingsTab === "notificacoes") {
    return `
      ${panel("Eventos operacionais", "Escolha quais situações geram avisos para a equipe administrativa", `
        <div class="settings-toggle-list">
          ${settingsToggle("notificacoes.cardapioPublicado", "Cardápio publicado", "Avisa os funcionários alcançados pela unidade, turno e cargo.", settings.notificacoes.cardapioPublicado)}
          ${settingsToggle("notificacoes.estoqueCritico", "Estoque crítico", "Alerta quando um produto atinge o limite configurado.", settings.notificacoes.estoqueCritico)}
          ${settingsToggle("notificacoes.entregaAtrasada", "Entregas atrasadas", "Destaca pedidos vencidos e entregas parciais.", settings.notificacoes.entregaAtrasada)}
          ${settingsToggle("notificacoes.avaliacaoRecebida", "Avaliações e sugestões", "Informa novas manifestações dos usuários.", settings.notificacoes.avaliacaoRecebida)}
          ${settingsToggle("notificacoes.auditoriaPendente", "Auditorias de qualidade", "Avisa planos de ação próximos do prazo.", settings.notificacoes.auditoriaPendente)}
          ${settingsToggle("notificacoes.faturaVencendo", "Faturas e vencimentos", "Exibe lembretes financeiros no painel.", settings.notificacoes.faturaVencendo)}
        </div>
      `)}
      ${panel("Resumo administrativo", "Preferência preparada para o serviço de e-mail", `
        <div class="settings-toggle-list">
          ${settingsToggle("notificacoes.resumoDiarioEmail", "Resumo diário por e-mail", "Envia um consolidado quando a integração de e-mail estiver conectada.", settings.notificacoes.resumoDiarioEmail)}
        </div>
        <div class="settings-info"><i data-lucide="info"></i><span>Os eventos ficam registrados no Firebase. O envio em segundo plano por push, e-mail ou WhatsApp depende do serviço no servidor.</span></div>
      `)}
    `;
  }

  if (settingsTab === "plano") {
    return `
      <div class="settings-plan-grid">
        <article><span>Plano atual</span><strong>${escapeHtml(currentData.plan)}</strong><small>${currencyPt(Number(currentData.planValue) || 0)} por mês</small></article>
        <article><span>Unidades</span><strong>${currentData.units.length}</strong><small>cadastradas na empresa</small></article>
        <article><span>Usuários</span><strong>${currentData.users.length}</strong><small>contas vinculadas</small></article>
      </div>
      ${panel("Assinatura", "Cobranças e alterações de plano ficam centralizadas no Financeiro", `
        <div class="settings-action-row">
          <div><strong>Gerenciar assinatura</strong><span>Consulte faturas, vencimento e forma de pagamento.</span></div>
          <button class="primary-button" type="button" data-page-link="financeiro">Abrir Financeiro</button>
        </div>
      `)}
      ${panel("Backup da empresa", "Baixe uma cópia dos dados aos quais sua conta possui acesso", `
        <div class="settings-action-row">
          <div><strong>Último backup</strong><span>${escapeHtml(backupDate)}</span></div>
          <button class="secondary-button" type="button" data-action="gerar-backup"><i data-lucide="download"></i>Gerar backup</button>
        </div>
      `)}
    `;
  }

  return `
    ${panel("Identificação da empresa", "Informações usadas no painel, relatórios e documentos", `
      <div class="settings-form-grid">
        ${companyInput("nome", "Nome da empresa", profile.nome || currentData.company, true)}
        ${companyInput("razaoSocial", "Razão social", profile.razaoSocial)}
        ${companyInput("documento", "CNPJ ou documento", profile.documento)}
        ${companyInput("inscricaoEstadual", "Inscrição estadual", profile.inscricaoEstadual)}
        ${companyInput("responsavel", "Responsável administrativo", profile.responsavel)}
        ${companyInput("email", "E-mail da empresa", profile.email, false, "email")}
        ${companyInput("telefone", "Telefone", profile.telefone, false, "tel")}
        ${companyInput("cidade", "Cidade", profile.cidade)}
        ${companySelect("estado", "Estado", profile.estado || "SP")}
      </div>
    `)}
    ${panel("Código de ativação", "Utilizado para vincular novos administradores e unidades", `
      <div class="settings-code-row"><code>${escapeHtml(currentData.activationCode || "Não gerado")}</code><button class="secondary-button" type="button" data-action="copiar-codigo"><i data-lucide="copy"></i>Copiar</button></div>
    `)}
  `;
}

function companyInput(field, label, value = "", required = false, type = "text") {
  return `<label>${escapeHtml(label)}${required ? " *" : ""}<input type="${type}" data-company-field="${field}" value="${escapeHtml(value)}" ${required ? "required" : ""}></label>`;
}

function companySelect(field, label, selected) {
  const states = ["AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA", "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO"];
  return `<label>${escapeHtml(label)}<select data-company-field="${field}">${states.map((state) => `<option value="${state}" ${state === selected ? "selected" : ""}>${state}</option>`).join("")}</select></label>`;
}

function settingsSelect(path, label, selected, options, valueType = "string") {
  return `<label>${escapeHtml(label)}<select data-setting-field="${path}" data-value-type="${valueType}">${options.map(([value, text]) => `<option value="${escapeHtml(value)}" ${String(value) === String(selected) ? "selected" : ""}>${escapeHtml(text)}</option>`).join("")}</select></label>`;
}

function settingsNumber(path, label, value, min, max) {
  return `<label>${escapeHtml(label)}<input type="number" min="${min}" max="${max}" data-setting-field="${path}" data-value-type="number" value="${escapeHtml(value)}"></label>`;
}

function settingsToggle(path, title, subtitle, checked) {
  return `<label class="settings-toggle"><span><strong>${escapeHtml(title)}</strong><small>${escapeHtml(subtitle)}</small></span><input type="checkbox" data-setting-field="${path}" ${checked ? "checked" : ""}><i aria-hidden="true"></i></label>`;
}

function renderIntegracoes() {
  const censusAvailable = isDemoMode() || MenuGestorAccess.planAllows(
    currentAccessProfile?.packageId, currentAccessProfile?.companyPackage, "censoAlimentar"
  );
  const integrations = currentData.integrations.filter(item => censusAvailable || item.nome !== "Censo alimentar");
  const selection = selectedIntegration();
  const selected = integrations.includes(selection) ? selection : integrations[0] || {};
  const connected = integrations.filter((item) => String(item.status || "").toLowerCase().includes("conect")).length;
  const pending = integrations.filter((item) => !String(item.status || "").toLowerCase().includes("conect")).length;
  const errors = currentData.integrationLogs.filter((item) => String(item.status || "").toLowerCase().includes("erro")).length;
  return `
    ${pageHead("integracoes")}
    ${kpiGrid([
      ["↔", connected, "conectadas", "serviços ativos"],
      ["◷", pending, "pendentes", "aguardando configuração"],
      ["◌", currentData.integrationLogs[0]?.data || "Sem registro", "última sincronização", "logs do Firebase"],
      ["!", errors, "erros críticos", errors ? "requer atenção" : "nenhum erro registrado"]
    ])}
    <section class="dashboard-grid">
      <div class="stack">
        ${panel("Integrações", "", `
          <div class="integration-grid">
            ${integrations.map(item => `
              <article class="integration-card ${item.nome === (selectedRows.integracoes || "Stripe") ? "selected" : ""}" data-row-type="integracoes" data-row-id="${escapeHtml(item.nome)}">
                <header>
                  <strong>${escapeHtml(item.nome)}</strong>
                  ${chip(item.status)}
                </header>
                <p class="muted">${escapeHtml(item.desc)}</p>
                <span class="muted">Última sincronização: ${escapeHtml(item.sync)}</span>
                <div class="button-row">
                  ${item.nome === "Censo alimentar"
                    ? (canConfigureCensus() ? '<button class="primary-button" type="button" data-action="fonte-censo">Cadastrar e testar fonte</button>' : '')
                    : '<button class="secondary-button" type="button" data-action="configurar">Configurar</button><button class="secondary-button" type="button" data-action="testar-conexao">Testar</button>'}
                  <button class="secondary-button" type="button" data-action="ver-historico">Ver logs</button>
                </div>
              </article>
            `).join("")}
          </div>
        `)}
        ${panel("Logs recentes", "", table(["Data", "Integração", "Evento", "Status"],
          currentData.integrationLogs.map((item) => `
            <tr>
              <td>${escapeHtml(item.data || (item.criadoEm ? new Date(item.criadoEm).toLocaleString("pt-BR") : "Sem data"))}</td>
              <td>${escapeHtml(item.integracao || item.nome || "Integração")}</td>
              <td>${escapeHtml(item.evento || item.mensagem || "Sem descrição")}</td>
              <td>${chip(recordStatus(item))}</td>
            </tr>
          `)
        ))}
      </div>
      ${detailPanel("Detalhes da integração", selected.nome || "Nenhuma integração", selected.desc || selected.status || "Sem configuração", [
        ["Status", selected.status || "Não configurada"],
        ["Ambiente", selected.ambiente || "Não informado"],
        ["Última sincronização", selected.sync || "Sem registro"],
        ["Configuração", selected.configurada ? "Configurada" : "Pendente"]
      ], selected.nome === "Censo alimentar" ? [] : ["Testar conexão", "Salvar"])}
    </section>
  `;
}

function detailPanel(title, main, subtitle, items, actions) {
  return `
    <aside class="detail-panel">
      <div class="detail-title">
        <span class="avatar">${escapeHtml(initials(main))}</span>
        <div>
          <h2>${escapeHtml(title)}</h2>
          <strong>${escapeHtml(main)}</strong>
          <p class="muted">${escapeHtml(subtitle)}</p>
        </div>
      </div>
      <div class="detail-list">
        ${items.map(([label, value]) => `
          <div class="detail-item">
            <span>${escapeHtml(label)}</span>
            <strong>${escapeHtml(value)}</strong>
          </div>
        `).join("")}
      </div>
      <div class="button-row">
        ${(actions || []).map((action, index) => {
          const cls = index === 0 ? "primary-button" : action.toLowerCase().includes("bloquear") || action.toLowerCase().includes("reprovar") ? "danger-button" : "secondary-button";
          return `<button class="${cls}" type="button" data-action="${actionName(action)}">${escapeHtml(action)}</button>`;
        }).join("")}
      </div>
    </aside>
  `;
}

function lineChart() {
  return `
    <svg class="line-chart" viewBox="0 0 720 260" role="img" aria-label="Reservas da semana">
      <path class="grid-line" d="M40 40H690 M40 90H690 M40 140H690 M40 190H690"></path>
      <polyline class="trend-line" points="60,142 160,126 260,82 360,130 460,104 560,150 660,92"></polyline>
      <g class="chart-points">
        <circle cx="60" cy="142" r="6"></circle><circle cx="160" cy="126" r="6"></circle><circle cx="260" cy="82" r="6"></circle>
        <circle cx="360" cy="130" r="6"></circle><circle cx="460" cy="104" r="6"></circle><circle cx="560" cy="150" r="6"></circle><circle cx="660" cy="92" r="6"></circle>
      </g>
      <g class="chart-labels">
        <text x="48" y="230">Seg</text><text x="148" y="230">Ter</text><text x="248" y="230">Qua</text>
        <text x="348" y="230">Qui</text><text x="448" y="230">Sex</text><text x="548" y="230">Sáb</text><text x="648" y="230">Dom</text>
      </g>
    </svg>
  `;
}

function barChart(labels, values) {
  const max = Math.max(...values, 1);
  return `
    <div class="bar-chart">
      ${values.map((value, index) => `<span style="--h:${Math.max(12, (value / max) * 100)}%" data-label="${escapeHtml(labels[index])}"></span>`).join("")}
    </div>
  `;
}

function donut(total, legends) {
  return `
    <div class="donut-wrap">
      <div class="donut" data-total="${escapeHtml(total)}"></div>
      <div class="legend">
        ${legends.map((item) => `<span><b></b>${escapeHtml(item)}</span>`).join("")}
      </div>
    </div>
  `;
}

function taskList(items) {
  return `
    <div class="timeline">
      ${items.map(([title, subtitle, meta]) => `
        <div class="timeline-item">
          <strong>${escapeHtml(meta)}</strong>
          <div>
            <strong>${escapeHtml(title)}</strong>
            <p class="muted">${escapeHtml(subtitle)}</p>
          </div>
          <button class="icon-menu" type="button">›</button>
        </div>
      `).join("")}
    </div>
  `;
}

function timeline(items) {
  return `
    <div class="timeline">
      ${items.map(([date, status, value]) => `
        <div class="timeline-item">
          <strong>${escapeHtml(date)}</strong>
          <div>${chip(status)}</div>
          <strong>${escapeHtml(value)}</strong>
        </div>
      `).join("")}
    </div>
  `;
}

function quickActions(actions) {
  return panel("Ações rápidas", "", `
    <div class="timeline">
      ${actions.map((action) => `
        <button class="secondary-button" type="button">${escapeHtml(action)} +</button>
      `).join("")}
    </div>
  `);
}

function toggle(title, subtitle, on) {
  return `
    <div class="toggle-row">
      <div>
        <strong>${escapeHtml(title)}</strong>
        <p class="muted">${escapeHtml(subtitle)}</p>
      </div>
      <button class="switch ${on ? "on" : ""}" type="button" aria-label="${escapeHtml(title)}"></button>
    </div>
  `;
}

function normalizeRole(userData) {
  const label = slugify(userData.cargo || userData.role || userData.tipo || userData.papel);
  const aliases = {
    admin: "Gerente", administrador: "Gerente", tecnica: "Técnica em Nutrição",
    lider_cozinha: "Líder de Cozinha", auxiliar: "Auxiliar de Cozinha",
    usuario_comum: "Usuário"
  };
  return employeeRoles.find((role) => slugify(role) === label) || (Object.hasOwn(aliases, label) ? aliases[label] : "Usuário");
}

function formatLastAccess(userData) {
  const value = userData.ultimoAcesso || userData.ultimaAtualizacao || userData.dataRegistro;
  if (!value) return "Sem registro";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  if (date.toDateString() === new Date().toDateString()) {
    return `Hoje, ${date.toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" })}`;
  }
  return date.toLocaleDateString("pt-BR");
}

function parseCollection(snapshot) {
  if (!snapshot || !snapshot.exists()) return [];
  const items = [];
  snapshot.forEach((child) => {
    const value = child.val();
    if (value && typeof value === "object") items.push({ key: child.key, id: child.key, ...value });
  });
  return items;
}

function normalizeMealRequest(item) {
  const beneficiary = item.beneficiario || {};
  const companion = item.acompanhanteDados || (typeof item.acompanhante === "object" ? item.acompanhante : {});
  const approval = item.aprovacao || {};
  const service = item.atendimento || {};
  return {
    ...item,
    id: item.id || item.key,
    beneficiarioNome: item.beneficiarioNome || beneficiary.nome || "Beneficiário",
    beneficiarioIdade: item.beneficiarioIdade ?? beneficiary.idade ?? "",
    localTipo: item.localTipo || beneficiary.localTipo || "Local",
    local: item.local || beneficiary.local || "",
    dieta: item.dieta || beneficiary.dieta || "Geral",
    acompanhante: item.acompanhante === true || companion.presente === true,
    acompanhanteNome: item.acompanhanteNome || companion.nome || "",
    acompanhanteIdade: item.acompanhanteIdade ?? companion.idade ?? "",
    aprovadoPorNome: item.aprovadoPorNome || approval.responsavelNome || "",
    aprovadoEm: item.aprovadoEm || approval.criadoEm || 0,
    atendidoPorNome: item.atendidoPorNome || service.responsavelNome || "",
    atendimentoEm: item.atendimentoEm || service.iniciadoEm || 0,
    servidoPorNome: item.servidoPorNome || service.servidoPorNome || "",
    servidoEm: item.servidoEm || service.servidoEm || 0,
    quantidadeRefeicoes: Number(item.quantidadeRefeicoes || (item.acompanhante === true || companion.presente === true ? 2 : 1))
  };
}

function parseNestedFirebaseRecords(snapshot, dateField = "data") {
  if (!snapshot || !snapshot.exists()) return [];
  const records = [];
  snapshot.forEach((group) => {
    const groupValue = group.val();
    const groupKey = group.key;
    const looksLikeRecord = groupValue && typeof groupValue === "object" && !Array.isArray(groupValue)
      && ["nivel", "statusReserva", "escolhaPrato", "comentario", "setor"].some((key) => Object.prototype.hasOwnProperty.call(groupValue, key));
    if (looksLikeRecord) {
      records.push({ id: groupKey, [dateField]: groupValue[dateField] || groupKey, ...groupValue });
      return;
    }
    group.forEach((child) => {
      const value = child.val();
      if (value && typeof value === "object") {
        records.push({ id: child.key, [dateField]: value[dateField] || groupKey, ...value });
      }
    });
  });
  return records;
}

function normalizeMenuText(value) {
  if (!value) return { prato: "Cardápio não informado", guarnicao: "-", salada: "-" };
  if (typeof value === "string") {
    const parts = value.split(/\n|;/).map((part) => part.trim()).filter(Boolean);
    return {
      prato: parts[0] || value,
      guarnicao: parts[1] || "-",
      salada: parts[2] || "-"
    };
  }
  return {
    prato: value.prato || value.pratoPrincipal || value.principal || value.nome || value.descricao || "Cardápio não informado",
    proteinaPaciente: value.proteinaPaciente || value.pratoPaciente || value.proteina_paciente || "",
    guarnicao: value.guarnicao || value.acompanhamento || "-",
    guarnicaoPaciente: value.guarnicaoPaciente || value.guarnicao_paciente || "",
    salada: value.salada || value.verdura || "-",
    sobremesaLocal: value.sobremesaLocal || value.sobremesa || "",
    sobremesaJacira: value.sobremesaJacira || value.sobremesaTransporte || "",
    observacao: value.observacao || value.obs || "",
    unidadeId: value.unidadeId || value.idUnidade || value.unidade_id || "",
    unidadeNome: value.unidadeNome || value.nomeUnidade || value.unidade || "",
    alergenicos: value.alergenicos || value.alergênicos || value.restricoes || "Não informado",
    rotativoId: value.rotativoId || value.cardapioRotativoId || "",
    rotacaoBase: value.rotacaoBase || value.dataBaseRotacao || "",
    proximaRotacao: value.proximaRotacao || value.proxima_rotacao || "",
    status: value.status
  };
}

function parseFirebaseMenus(cardapiosSnap, cardapiosTurnoSnap, units, publishedSnap, draftsSnap) {
  const menus = [];
  const unitById = new Map(units.map((unit) => [unit.id, unit]));

  if (cardapiosSnap?.exists()) {
    cardapiosSnap.forEach((dateSnap) => {
      const dateKey = dateSnap.key;
      const value = dateSnap.val() || {};
      ["tarde", "noite", "almoco", "janta", "jantar"].forEach((turnoKey) => {
        if (!value[turnoKey]) return;
        const normalized = normalizeMenuText(value[turnoKey]);
        const turno = normalizeTurno(turnoKey) === "NOITE" ? "Jantar" : "Almoço";
        menus.push({
          id: `${dateKey}_${turnoKey}`,
          data: formatDatePt(dateKey),
          dataIso: dateKey,
          turno,
          unidadeId: normalized.unidadeId || value[turnoKey].unidadeId || value.unidadeId || "",
          unidadeNome: normalized.unidadeNome || value[turnoKey].unidadeNome || value.unidadeNome || "Todas",
          prato: normalized.prato,
          proteinaPaciente: normalized.proteinaPaciente,
          guarnicao: normalized.guarnicao,
          guarnicaoPaciente: normalized.guarnicaoPaciente,
          salada: normalized.salada,
          sobremesaLocal: normalized.sobremesaLocal,
          sobremesaJacira: normalized.sobremesaJacira,
          observacao: normalized.observacao,
          alergenicos: normalized.alergenicos,
          rotativoId: normalized.rotativoId,
          rotacaoBase: normalized.rotacaoBase,
          proximaRotacao: normalized.proximaRotacao,
          status: normalized.status || "Aprovado"
        });
      });
    });
  }

  if (cardapiosTurnoSnap?.exists()) {
    parseCollection(cardapiosTurnoSnap).forEach((item, index) => {
      const normalized = normalizeMenuText(item);
      const unit = unitById.get(item.unidadeId);
      menus.push({
        id: item.id || `turno_${index}`,
        data: formatDatePt(item.data),
        dataIso: item.data || item.dataIso,
        turno: item.turno || item.periodo || "Almoço",
        unidadeId: item.unidadeId || "",
        unidadeNome: item.unidadeNome || unit?.nome || "Todas",
        prato: normalized.prato,
        proteinaPaciente: normalized.proteinaPaciente,
        guarnicao: normalized.guarnicao,
        guarnicaoPaciente: normalized.guarnicaoPaciente,
        salada: normalized.salada,
        sobremesaLocal: normalized.sobremesaLocal,
        sobremesaJacira: normalized.sobremesaJacira,
        observacao: normalized.observacao,
        alergenicos: normalized.alergenicos,
        rotativoId: normalized.rotativoId,
        rotacaoBase: normalized.rotacaoBase,
        proximaRotacao: normalized.proximaRotacao,
        status: item.status || "Aprovado"
      });
    });
  }

  const bySlot = new Map();
  // Daily records take precedence over the older list of shift menus.
  for (const menu of menus) {
    const unit = units.find(item => item.id === menu.unidadeId || item.codigo === menu.unidadeId
      || (!menu.unidadeId && menu.unidadeNome !== "Todas" && item.nome === menu.unidadeNome));
    if (unit) Object.assign(menu, { unidadeId: unit.id, unidadeNome: unit.nome });
    const slot = menuSlot(menu).path;
    if (!bySlot.has(slot)) bySlot.set(slot, menu);
  }
  for (const collection of [publishedSnap, draftsSnap]) {
    collection?.forEach(unitSnap => {
      const unidadeId = unitSnap.key === "_todas" ? "" : unitSnap.key;
      unitSnap.forEach(dateSnap => {
        dateSnap.forEach(mealSnap => {
          if (!["tarde", "noite"].includes(mealSnap.key)) return;
          const record = mealSnap.val();
          const normalized = normalizeMenuText(record);
          const menu = {
            ...normalized, dataIso: dateSnap.key, data: formatDatePt(dateSnap.key),
            turno: mealSnap.key === "noite" ? "Jantar" : "Almoço", unidadeId,
            unidadeNome: unitById.get(unidadeId)?.nome || record.unidadeNome || "Todas",
            fichaTecnicaId: record.fichaTecnicaId || "", status: record.status,
            publicadoEm: record.publicadoEm
          };
          const { path, id } = menuSlot(menu);
          bySlot.set(path, { ...menu, id });
        });
      });
    });
  }
  return [...bySlot.values()];
}

function parseFirebaseProducts(ingredientesSnap, units) {
  const unitFallback = units[0] || {};
  return parseCollection(ingredientesSnap).map((item, index) => {
    const balance = stockBalance(item);
    const estoqueNumero = Number.isFinite(balance) ? balance : 0;
    const minimoNumero = item.quantidadeMinima ?? parseNumber(item.minimo);
    const unidadeId = item.unidadeId || unitFallback.id || "";
    const unidade = units.find((unitItem) => unitItem.id === unidadeId || unitItem.nome === item.unidadeNome);
    const product = {
      id: item.key || item.id || `ingrediente_${index}`,
      firebaseKey: item.key || item.id,
      nome: item.nomeIngrediente || item.nome || item.produto || `Ingrediente ${index + 1}`,
      categoria: item.categoria || "Geral",
      unidade: item.unidade || "un",
      medidaRegistrada: item.unidade || "",
      movimentos: item.movimentos || {},
      unidadeId,
      unidadeNome: item.unidadeNome || unidade?.nome || unitFallback.nome || "Todas",
      estoque: item.quantidade || `${estoqueNumero.toLocaleString("pt-BR")} ${item.unidade || ""}`.trim(),
      estoqueNumero,
      minimo: minimoNumero ? `${minimoNumero.toLocaleString("pt-BR")} ${item.unidade || ""}`.trim() : "0",
      minimoNumero,
      custo: item.custo || item.custoUnitario || "R$ 0,00",
      validade: item.dataValidade || "",
      fornecedor: item.fornecedor || "",
      observacao: item.observacao || "",
      responsavel: item.responsavelVerificacao || "",
      atualizado: formatLastAccess({ ultimoAcesso: item.timestampVerificacao }),
      status: item.status || "DISPONIVEL",
      dataCardapio: item.dataCardapio || dateIsoFromToday(0)
    };
    product.statusCalculado = productStatus(product);
    return product;
  });
}

function getQueryParam(name) {
  return new URLSearchParams(window.location.search).get(name);
}

function initFirebase() {
  if (!firebaseReady) {
    firebaseReady = Promise.resolve().then(() => {
      if (!window.firebase) throw new Error("Firebase SDK não carregado");
      if (!firebase.apps.length) firebase.initializeApp(firebaseConfig);
      return firebase;
    });
  }
  return firebaseReady;
}

async function resolveEmpresaId(user) {
  const empresaIdParam = getQueryParam("empresaId");
  if (empresaIdParam) return empresaIdParam;

  const userSnap = await firebase.database().ref(`usuarios/${user.uid}`).get();
  const userData = userSnap.val() || {};
  if (userData.empresaId) return userData.empresaId;

  const contractsSnap = await firebase.database().ref(`clientes/${user.uid}/contratacoes`).limitToLast(1).get();
  let empresaId = null;
  contractsSnap.forEach((child) => {
    const value = child.val() || {};
    empresaId = value.empresaId || empresaId;
  });
  return empresaId;
}

async function optionalFirebaseSnapshot(ref, label, warnings = null) {
  try {
    return await ref.get();
  } catch (error) {
    warnings?.push(label);
    console.warn(`[MenuGestor] ${label} indisponível durante a migração:`, error?.code || error?.message || error);
    return null;
  }
}

function activeMenuDemandDate() {
  if (!["cardapios", "percapita", "produtos"].includes(currentPage) || isDemoMode() || !pageAllowed("cardapios")) return "";
  const menu = currentPage === "cardapios" ? selectedMenu() : currentData.menus[0];
  return dateIso(menu?.dataIso || menu?.data);
}

function stopRealtimeData() {
  realtimeGeneration++;
  stopRealtimeSubscription?.();
  stopRealtimeSubscription = null;
  watchedMenuDemandDate = "";
  settleRealtimeLoad?.();
  settleRealtimeLoad = null;
  pendingRealtimeUpdate = null;
  realtimeEditorDirty = false;
  realtimeConnected = null;
}

function realtimeEditing() {
  return realtimeEditorDirty
    || Boolean(document.querySelector("[data-operational-modal], [data-employee-modal]"))
    || Boolean(document.activeElement?.matches("input, textarea, select, [contenteditable='true']"));
}

function updateRealtimeHeader() {
  if (!headerSource || isDemoMode() || currentData.connectionError) return;
  headerSource.textContent = realtimeConnected === false ? "Sem conexão · aguardando reconectar"
    : pendingRealtimeUpdate ? "Novos dados recebidos · conclua a edição"
    : currentData.sourceLabel;
}

function flushRealtimeUpdate() {
  if (!pendingRealtimeUpdate || realtimeEditing()) return;
  const apply = pendingRealtimeUpdate;
  pendingRealtimeUpdate = null;
  apply();
  render({automatic: true});
}

async function loadFirebaseData(userAuth) {
  stopRealtimeData();
  if (!userAuth?.emailVerified) return;
  const generation = realtimeGeneration;
  const isCurrent = () => generation === realtimeGeneration && firebase.auth().currentUser?.uid === userAuth.uid;
  let empresaId;
  try { empresaId = await resolveEmpresaId(userAuth); }
  catch (error) { if (isCurrent()) throw error; return; }
  if (!isCurrent()) return;
  if (!empresaId) {
    currentEmpresaId = "empresa_nao_vinculada";
    currentData = buildEmptyCompanyData({sourceLabel: "Sem empresa vinculada", connectionError: "Este login não possui uma empresa associada."});
    render();
    return;
  }
  const db = firebase.database();
  const profileRef = db.ref(`usuarios/${userAuth.uid}`);
  const profile = (await profileRef.get()).val();
  if (!isCurrent()) return;
  if (!MenuGestorAccess.active(profile) || profile.empresaId !== empresaId) {
    currentEmpresaId = empresaId;
    currentData = buildEmptyCompanyData({sourceLabel: "Acesso bloqueado", connectionError: "Seu perfil está inativo ou não pertence a esta empresa."});
    closeEmployeeModal(); closeOperationalModal(); render(); return;
  }
  const [plan, token] = await Promise.all([
    MenuGestorAccess.readPlan(db, empresaId),
    typeof userAuth.getIdTokenResult === "function" ? userAuth.getIdTokenResult() : null
  ]);
  if (!isCurrent()) return;
  currentAccessProfile = { ...profile, packageId: plan.id, companyPackage: plan.pack };
  const packagesLink = document.querySelector("#managePackages");
  if (packagesLink) {
    packagesLink.hidden = token?.claims?.platformAdmin !== true;
    packagesLink.href = `./gerenciar-pacotes.html?empresaId=${encodeURIComponent(empresaId)}`;
  }
  const censusDate = dashboardFilters.censo.data || dateIsoFromToday(0);
  const destinationDate = dashboardFilters.destinos?.data || censusDate;
  const menuDate = activeMenuDemandDate();
  watchedMenuDemandDate = menuDate;
  const accessSources = MenuGestorAccess.sources(db, empresaId, currentAccessProfile, censusDate, destinationDate, menuDate);
  let initial = true;
  const loaded = new Promise(resolve => { settleRealtimeLoad = resolve; });
  const finish = () => { settleRealtimeLoad?.(); settleRealtimeLoad = null; };
  const stopData = MenuGestorRealtime.subscribe({
    sources: [...accessSources, {key: "accessProfile", ref: profileRef, required: true},
      {key: "accessPackageId", ref: db.ref(`assinaturasMenuGestor/${empresaId}`), required: true},
      ...(plan.id ? [{key: "accessPackage", ref: db.ref(`pacotesMenuGestor/${plan.id}`), required: true}] : [])],
    onData: (snapshots, warnings) => {
      if (!isCurrent()) return;
      if (JSON.stringify(snapshots.accessProfile?.val()) !== JSON.stringify(profile)
          || (snapshots.accessPackageId?.val() ?? null) !== plan.id
          || (plan.id && JSON.stringify(snapshots.accessPackage?.val()) !== JSON.stringify(plan.pack))) {
        // Revocation must clear stale records even while a form is open.
        stopRealtimeData(); currentAccessProfile = null;
        currentData = buildEmptyCompanyData({sourceLabel: "Atualizando permissões"});
        closeEmployeeModal(); closeOperationalModal(); render();
        loadFirebaseData(userAuth).catch(error => showToast(error.message));
        return;
      }
      const loaded = target => {
        const refs = accessSources.filter(source => source.target === target);
        return refs.length > 0 && refs.every(source => snapshots[source.key] != null);
      };
      const dates = [[censusDate, "censusSnap"], [destinationDate, "destinationCensusSnap"], [menuDate, "menuCensusSnap"]]
        .filter(([date, target]) => date && loaded(target)).map(([date]) => date);
      const demandSources = {
        dates, extras: loaded("mealRequestsSnap"), map: loaded("empresa/producaoMapas")
      };
      const apply = () => applyRealtimeSnapshots(empresaId,
        MenuGestorAccess.assemble(accessSources, snapshots), warnings, demandSources);
      // Keep both the form and its in-memory draft until the user saves or navigates.
      if (!initial && realtimeEditing()) { pendingRealtimeUpdate = apply; updateRealtimeHeader(); return; }
      pendingRealtimeUpdate = null;
      apply();
      render({automatic: !initial});
      if (initial) { initial = false; scheduleSessionTimeout(); finish(); }
    },
    onError: error => {
      if (!isCurrent()) return;
      stopRealtimeData();
      currentAccessProfile = null;
      currentEmpresaId = empresaId;
      currentData = buildEmptyCompanyData({sourceLabel: "Sincronização interrompida", connectionError: error?.message || "Não foi possível acompanhar os dados desta empresa."});
      closeEmployeeModal();
      closeOperationalModal();
      render();
    }
  });
  if (!isCurrent()) { stopData(); return loaded; }
  const connectionRef = db.ref(".info/connected");
  const connectionChanged = snapshot => {
    if (!isCurrent()) return;
    realtimeConnected = snapshot.val() === true;
    updateRealtimeHeader();
  };
  connectionRef.on("value", connectionChanged);
  stopRealtimeSubscription = () => { stopData(); connectionRef.off("value", connectionChanged); };
  return loaded;
}

function applyRealtimeSnapshots(empresaId, snapshots, accessWarnings, demandSources) {
  const {empresaSnap, costRecordsSnap, qualityAuditsSnap, mealRequestsSnap, censusSnap, destinationCensusSnap, menuCensusSnap} = snapshots;
  const usersSnap = empresaSnap.child("usuarios");
  const unitsSnap = empresaSnap.child("unidades");
  const cardapiosSnap = empresaSnap.child("cardapios");
  const cardapiosTurnoSnap = empresaSnap.child("cardapios_turno");
  const ingredientesSnap = empresaSnap.child("ingredientes");
  const productionSnap = empresaSnap.child("producaoMapas");
  const deliveriesSnap = empresaSnap.child("entregas");
  const invoicesSnap = empresaSnap.child("notasFiscais");
  const technicalSheetsSnap = empresaSnap.child("fichasTecnicas");
  const wasteRecordsSnap = empresaSnap.child("desperdicios");
  const perCapitasSnap = empresaSnap.child("perCapitas");
  const destinationsSnap = empresaSnap.child("destinosProducao");
  const rotatingMenusSnap = empresaSnap.child("cardapioRotativo");
  const evaluationsSnap = empresaSnap.child("avaliacoes");
  const reservationsSnap = empresaSnap.child("reservas");
  const choicesSnap = empresaSnap.child("escolhas");
  const analyticsHistorySnap = empresaSnap.child("historicoIndicadores");
  const ordersSnap = empresaSnap.child("pedidos");
  const clientsSnap = empresaSnap.child("clientes");
  const suggestionsSnap = empresaSnap.child("sugestoes");
  const billingSnap = empresaSnap.child("faturas");
  const integrationsSnap = empresaSnap.child("integracoes");
  const integrationLogsSnap = empresaSnap.child("logsIntegracoes");
  const userAuditSnap = empresaSnap.child("auditoriaUsuarios");
  const deletionRequestsSnap = empresaSnap.child("solicitacoesExclusao");
  const stockActivitySnap = empresaSnap.child("movimentacoesEstoque");
  const menuChangesSnap = empresaSnap.child("mudancas_cardapio");
  const shiftActivitySnap = empresaSnap.child("passagemTurno");
  const prepActivitySnap = empresaSnap.child("tarefasPreparo");
  if (!empresaSnap.exists()) {
    currentEmpresaId = empresaId;
    currentData = buildEmptyCompanyData({
      sourceLabel: "Empresa não encontrada",
      connectionError: `O cadastro empresas/${empresaId} não existe ou não está acessível para este usuário.`
    });
    return;
  }

  const empresa = empresaSnap.val() || {};
  const baseUsers = parseCollection(usersSnap);
  const units = parseCollection(unitsSnap).map((item, index) => ({
    id: item.id || item.unidadeId || `unidade_${index + 1}`,
    nome: item.nome || item.unidadeNome || `Unidade ${index + 1}`,
    codigo: item.unidadeCodigo || item.codigo || "sem código",
    responsavel: item.responsavel || baseUsers[index]?.nome || "Sem responsável",
    usuarios: baseUsers.filter((user) => {
      const unitName = user.unidadeNome || user.unidade || "";
      return unitName === (item.nome || item.unidadeNome) || user.unidadeId === (item.id || item.unidadeId);
    }).length,
    status: item.ativo === false ? "Bloqueada" : "Ativa",
    cidade: item.cidade || item.endereco || item.tipo || "Endereço não informado",
    tipo: index === 0 ? "Principal" : item.tipo || "Filial",
    atualizado: formatLastAccess(item),
    operationalRules: normalizeUnitOperationalRules(item.regrasOperacionais || item.regras || {})
  })).filter(unit => !currentAccessProfile || MenuGestorAccess.unitAllowed(currentAccessProfile, unit.id)
    || MenuGestorAccess.unitAllowed(currentAccessProfile, unit.codigo));
  const users = baseUsers.map((item) => normalizeUserRecord(item, units.find((unitItem) => unitItem.id === (item.unidadeId || "") || unitItem.nome === (item.unidadeNome || item.unidade))));
  const menus = parseFirebaseMenus(cardapiosSnap, cardapiosTurnoSnap, units,
    empresaSnap.child("cardapiosPublicados"), empresaSnap.child("cardapiosRascunhos"));
  const products = parseFirebaseProducts(ingredientesSnap, units);
  const productionPlans = parseCollection(productionSnap);
  const deliveries = parseCollection(deliveriesSnap);
  const invoices = parseCollection(invoicesSnap);
  const technicalSheets = parseCollection(technicalSheetsSnap).map((item) => ({ ...item, alergenicos: Array.isArray(item.alergenicos) ? item.alergenicos : Object.values(item.alergenicos || {}).filter(Boolean) }));
  const wasteRecords = parseCollection(wasteRecordsSnap);
  const costRecords = parseCollection(costRecordsSnap);
  const qualityAudits = parseCollection(qualityAuditsSnap);
  const perCapitas = parseCollection(perCapitasSnap);
  const destinations = parseCollection(destinationsSnap);
  const rotatingMenus = parseCollection(rotatingMenusSnap);
  const evaluations = parseNestedFirebaseRecords(evaluationsSnap, "data");
  const reservations = parseNestedFirebaseRecords(reservationsSnap, "data");
  const choices = parseNestedFirebaseRecords(choicesSnap, "data");
  const analyticsHistory = parseCollection(analyticsHistorySnap);
  const orders = parseCollection(ordersSnap);
  const clients = parseCollection(clientsSnap);
  const suggestions = parseNestedFirebaseRecords(suggestionsSnap, "data");
  const billing = parseCollection(billingSnap);
  const integrationLogs = parseCollection(integrationLogsSnap).sort((a, b) => Number(b.criadoEm || 0) - Number(a.criadoEm || 0));
  const integrations = parseCollection(integrationsSnap).filter((item) => !["Google Sheets - Censo", "Censo alimentar"].includes(item.nome));
  const censusLogs = integrationLogs.filter((item) => ["Google Sheets - Censo", "Censo alimentar"].includes(item.integracao));
  const latestCensusLog = censusLogs[0];
  const lastCensusSync = censusLogs.find((item) => item.status === "Sucesso");
  integrations.push({
    nome: "Censo alimentar",
    desc: "Google Sheets por link ou arquivo CSV ou Excel",
    status: latestCensusLog?.status === "Sucesso" ? "Conectada" : latestCensusLog?.status || "Aguardando configuração",
    sync: lastCensusSync?.criadoEm ? new Date(lastCensusSync.criadoEm).toLocaleString("pt-BR") : "Sem registro",
    configurada: Boolean(lastCensusSync)
  });
  const userAudit = parseCollection(userAuditSnap);
  const deletionRequests = parseCollection(deletionRequestsSnap);
  const mealRequests = parseCollection(mealRequestsSnap).map(normalizeMealRequest);
  const censusRecords = [censusSnap, destinationCensusSnap, menuCensusSnap].flatMap(parseCollection).map(normalizeCensusRecord);
  const operationalActivity = [
    ...[...parseNestedFirebaseRecords(stockActivitySnap, "data"), ...products.flatMap((item) => Object.values(item.movimentos))]
      .map((item) => ({ ...item, action: item.tipo || "ESTOQUE_ATUALIZADO", detail: item.motivo || `Movimentou ${item.ingredienteNome || "um item"}`, targetUid: item.uid || item.usuarioId || "", actorName: item.responsavel || "Funcionário", createdAt: item.timestamp || item.atualizadoEm || 0 })),
    ...parseNestedFirebaseRecords(menuChangesSnap, "data").map((item) => ({ ...item, action: "CARDAPIO_EDITADO", detail: item.descricao || item.motivo || "Alterou um cardápio", targetUid: item.uid || item.usuarioId || "", actorName: item.responsavel || item.nomeUsuario || "Funcionário", createdAt: item.timestamp || item.atualizadoEm || 0 })),
    ...parseNestedFirebaseRecords(shiftActivitySnap, "data").map((item) => ({ ...item, action: "PASSAGEM_TURNO", detail: item.observacao || item.descricao || "Registrou uma passagem de turno", targetUid: item.uid || item.usuarioId || "", actorName: item.responsavel || item.nome || "Funcionário", createdAt: item.timestamp || item.criadoEm || 0 })),
    ...parseNestedFirebaseRecords(prepActivitySnap, "data").map((item) => ({ ...item, action: "TAREFA_PREPARO", detail: item.descricao || item.tarefa || "Atualizou uma tarefa de preparo", targetUid: item.uid || item.usuarioId || "", actorName: item.responsavel || item.nomeUsuario || "Funcionário", createdAt: item.timestamp || item.atualizadoEm || 0 }))
  ];

  currentEmpresaId = empresaId;
  currentData = buildEmptyCompanyData({
    company: empresa.nome || empresa.empresaNome || "Empresa",
    sourceLabel: "Dados reais · atualização automática",
    accessWarnings,
    demandSources,
    activationCode: empresa.codigoCadastro || empresa.codigoAtivacao || "",
    plan: currentAccessProfile?.companyPackage?.nome || empresa.plano || "Não informado",
    planValue: empresa.valorPlano || "0",
    companyProfile: defaultCompanyProfile({
      nome: empresa.nome || empresa.empresaNome || "Empresa",
      razaoSocial: empresa.razaoSocial || "",
      documento: empresa.documento || empresa.cnpj || "",
      inscricaoEstadual: empresa.inscricaoEstadual || "",
      responsavel: empresa.responsavel || "",
      email: empresa.email || "",
      telefone: empresa.telefone || "",
      cidade: empresa.cidade || "",
      estado: empresa.estado || "SP"
    }),
    settings: mergeCompanySettings(empresa.configuracoes || {}),
    mealRequestConfig: defaultMealRequestConfig(empresa.configuracoes?.solicitacoesRefeicao || {}),
    users,
    units,
    mealRequests,
    censusRecords,
    menus,
    products,
    productionPlans,
    deliveries,
    invoices,
    technicalSheets,
    wasteRecords,
    costRecords,
    qualityAudits,
    perCapitas,
    destinations,
    rotatingMenus,
    evaluations,
    reservations,
    choices,
    clients,
    suggestions,
    billing,
    integrations,
    integrationLogs,
    userAudit: [...userAudit, ...operationalActivity].sort((a, b) => Number(b.createdAt || b.timestamp || 0) - Number(a.createdAt || a.timestamp || 0)),
    deletionRequests,
    analyticsHistory,
    orders
  });
}

async function loadDemoCensusDate(target, page) {
  try {
    const result = await censusPanelRequest(`demo-published?data=${encodeURIComponent(target)}`);
    if (!isDemoMode() || dashboardFilters[page].data !== target) return;
    currentData.censusRecords = [
      ...currentData.censusRecords.filter((record) => !record.publicadoNoPiloto || record.data !== target),
      ...result.records.map((record) => normalizeCensusRecord({ ...record, publicadoNoPiloto: true }))
    ];
  } catch {
    // O painel de demonstração também pode ser usado sem o servidor do censo.
  }
  render();
}

async function loadCensusDate(date, page = "censo") {
  const target = date || dateIsoFromToday(0);
  dashboardFilters[page].data = target;
  if (isDemoMode()) return loadDemoCensusDate(target, page);
  // Rebind the date-scoped subscriptions; old callbacks cannot replace either date.
  await loadFirebaseData(firebase.auth().currentUser);
}

async function refreshCensusDate(date) {
  const targetDate = date || dateIsoFromToday(0);

  await loadCensusDate(targetDate);
  showToast(isDemoMode()
    ? "Dados de demonstração recalculados."
    : "Censo publicado recarregado do Firebase.");
}

async function updateCensusStatus(recordId, nextStatus) {
  const record = (currentData.censusRecords || []).find((item) => item.id === recordId);
  if (!record || !["SERVIDO", "NAO_SERVIDO"].includes(nextStatus)) return;
  const now = Date.now();
  const uid = currentAuthUser()?.uid || "demo_admin";
  const updates = { status: nextStatus, atualizadoPor: uid, atualizadoEm: now };
  if (nextStatus === "SERVIDO") {
    Object.assign(updates, { servidoPor: uid, servidoPorNome: currentAdminLabel(), servidoEm: now });
  } else {
    const reason = window.prompt("Motivo de não servir", "Paciente ausente ou refeição recusada");
    if (reason === null) return;
    updates.motivoNaoServido = reason.trim();
    updates.naoServidoPorNome = currentAdminLabel();
  }
  if (!isDemoMode()) {
    const ref = firebase.database().ref(`censosAlimentaresEmpresas/${currentEmpresaId}/${record.data}/${record.id}`);
    const result = await ref.transaction((current) => {
      if (current == null) return null;
      if (current.status !== "PENDENTE" || (current.dieta || "Dieta pendente") !== record.dieta) return;
      return { ...current, ...updates };
    }, undefined, false);
    if (!result.committed || !result.snapshot.exists()) {
      throw new Error("A refeição mudou no censo. Confira a dieta e tente novamente.");
    }
  }
  Object.assign(record, updates);
  render();
  showToast(nextStatus === "SERVIDO" ? "Refeição registrada como servida." : "Ocorrência registrada no censo.");
}

async function updateUserStatus(uid, active) {
  if (!uid) return;
  const target = currentData.users.find((item) => item.id === uid);
  const next = !active;
  const currentUid = currentAuthUser()?.uid || "";
  if (uid === currentUid && !next) {
    showToast("Você não pode bloquear sua própria conta.");
    return;
  }
  if (!target) return;
  if (!window.confirm(`${next ? "Reativar" : "Bloquear"} o acesso de ${target.name}?`)) return;

  const previousActive = target.active;
  const previousAccess = target.lastAccess;
  target.active = next;
  target.lastAccess = next ? "Reativado agora" : "Bloqueado agora";
  target.ativo = next;

  if (currentEmpresaId === "demo_empresa") {
    await logUserAudit(next ? "USUARIO_REATIVADO" : "USUARIO_BLOQUEADO", target, next ? "Acesso reativado pelo administrador" : "Acesso bloqueado pelo administrador");
    render();
    showToast(target?.active ? "Usuário reativado no modo demo." : "Usuário bloqueado no modo demo.");
    return;
  }

  try {
    if (target) {
      await saveUserToFirebase(target);
    } else {
    const updates = {};
    updates[`usuarios/${uid}/ativo`] = next;
    updates[`usuarios/${uid}/ultimaAtualizacao`] = Date.now();
    updates[`funcionarios/${uid}/ativo`] = next;
    updates[`funcionarios/${uid}/ultimaAtualizacao`] = Date.now();
    updates[`empresas/${currentEmpresaId}/usuarios/${uid}/ativo`] = next;
    updates[`empresas/${currentEmpresaId}/usuarios/${uid}/ultimaAtualizacao`] = Date.now();
    updates[`empresas/${currentEmpresaId}/funcionarios/${uid}/ativo`] = next;
    updates[`empresas/${currentEmpresaId}/funcionarios/${uid}/ultimaAtualizacao`] = Date.now();
      await firebase.database().ref().update(updates);
    }
  } catch (error) {
    target.active = previousActive;
    target.ativo = previousActive;
    target.lastAccess = previousAccess;
    throw error;
  }

  await logUserAudit(next ? "USUARIO_REATIVADO" : "USUARIO_BLOQUEADO", target, next ? "Acesso reativado pelo administrador" : "Acesso bloqueado pelo administrador");
  await loadFirebaseData(firebase.auth().currentUser);
  showToast(next ? "Usuário reativado." : "Usuário bloqueado.");
}

async function updateUnitStatus(unitId) {
  const unit = currentData.units.find((item) => item.id === unitId) || currentData.units[0];
  if (!unit) return;
  const nextActive = unit.status === "Bloqueada";
  if (currentData.settings?.seguranca?.confirmarAcoesCriticas !== false
      && !window.confirm(`${nextActive ? "Reativar" : "Bloquear"} a unidade ${unit.nome}?`)) return;

  if (currentEmpresaId === "demo_empresa") {
    unit.status = nextActive ? "Ativa" : "Bloqueada";
    unit.atualizado = "Agora";
    render();
    showToast(nextActive ? "Unidade reativada no modo demo." : "Unidade bloqueada no modo demo.");
    return;
  }

  await firebase.database()
    .ref(`empresas/${currentEmpresaId}/unidades/${unit.id}`)
    .update({ ativo: nextActive, ultimaAtualizacao: Date.now() });
  await loadFirebaseData(firebase.auth().currentUser);
  showToast(nextActive ? "Unidade reativada." : "Unidade bloqueada.");
}

async function saveCompanySettings() {
  const profile = { ...(currentData.companyProfile || defaultCompanyProfile({ nome: currentData.company })) };
  const settings = mergeCompanySettings(currentData.settings || {});

  root.querySelectorAll("[data-company-field]").forEach((field) => {
    profile[field.dataset.companyField] = field.value.trim();
  });
  root.querySelectorAll("[data-setting-field]").forEach((field) => {
    let value = field.type === "checkbox" ? field.checked : field.value;
    if (field.dataset.valueType === "number") value = Number(value);
    setNestedValue(settings, field.dataset.settingField, value);
  });

  if (!String(profile.nome || "").trim()) throw new Error("Informe o nome da empresa.");
  if (profile.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(profile.email)) throw new Error("Informe um e-mail válido para a empresa.");
  const wasteLimit = Number(settings.operacao.percentualAlertaDesperdicio);
  const stockLimit = Number(settings.operacao.percentualEstoqueCritico);
  if (wasteLimit < 1 || wasteLimit > 100 || stockLimit < 1 || stockLimit > 100) {
    throw new Error("Os percentuais operacionais devem ficar entre 1 e 100.");
  }

  currentData.companyProfile = profile;
  currentData.settings = settings;
  currentData.company = profile.nome;
  if (!isDemoMode()) {
    await firebase.database().ref(`empresas/${currentEmpresaId}`).update({
      nome: profile.nome,
      empresaNome: profile.nome,
      razaoSocial: profile.razaoSocial || "",
      documento: profile.documento || "",
      inscricaoEstadual: profile.inscricaoEstadual || "",
      cidade: profile.cidade || "",
      estado: profile.estado || "",
      responsavel: profile.responsavel || "",
      telefone: profile.telefone || "",
      email: profile.email || "",
      configuracoes: settings,
      ultimaAtualizacao: Date.now()
    });
  }
  scheduleSessionTimeout();
  render();
  showToast(isDemoMode() ? "Configurações atualizadas no modo demonstração." : "Configurações salvas no Firebase.");
}

function setNestedValue(target, path, value) {
  const parts = String(path || "").split(".").filter(Boolean);
  let cursor = target;
  parts.forEach((part, index) => {
    if (index === parts.length - 1) cursor[part] = value;
    else cursor = cursor[part] = cursor[part] && typeof cursor[part] === "object" ? cursor[part] : {};
  });
}

async function resetCurrentAdminPassword() {
  const user = firebase.auth?.().currentUser;
  if (!user?.email) {
    showToast("Entre com sua conta para redefinir a senha.");
    return;
  }
  if (isDemoMode()) {
    showToast("No modo demonstração nenhum e-mail é enviado.");
    return;
  }
  await firebase.auth().sendPasswordResetEmail(user.email);
  showToast(`E-mail de redefinição enviado para ${user.email}.`);
}

async function safeBackupValue(reference, label) {
  try {
    const snapshot = await reference.get();
    return snapshot.val() || {};
  } catch (error) {
    return { indisponivel: true, motivo: `Sem acesso a ${label}` };
  }
}

async function generateCompanyBackup() {
  if (isDemoMode()) {
    exportCurrentPage("json");
    return;
  }
  const generatedAt = Date.now();
  const backupSources = MenuGestorAccess.sources(firebase.database(), currentEmpresaId, currentAccessProfile, dateIsoFromToday(0))
    .filter(source => source.target.startsWith("empresa/"));
  const backupSnapshots = {}, unavailable = [];
  await Promise.all(backupSources.map(async source => {
    try { backupSnapshots[source.key] = await source.ref.get(); }
    catch (error) { unavailable.push(source.target); }
  }));
  const [company, financial, quality] = await Promise.all([
    Promise.resolve(MenuGestorAccess.assemble(backupSources, backupSnapshots).empresaSnap.val() || {}),
    safeBackupValue(firebase.database().ref(`dadosFinanceirosEmpresas/${currentEmpresaId}`), "dados financeiros"),
    safeBackupValue(firebase.database().ref(`dadosQualidadeEmpresas/${currentEmpresaId}`), "auditorias de qualidade")
  ]);
  const payload = {
    formato: "MenuGestor backup",
    versao: 2,
    escopo: "Exportação dos módulos autorizados carregados pelo painel; não é uma cópia integral do banco.",
    modulosIncluidos: [...new Set(backupSources.map(source => source.target))],
    modulosIndisponiveis: unavailable,
    empresaId: currentEmpresaId,
    geradoEm: new Date(generatedAt).toISOString(),
    empresa: company,
    financeiro: financial,
    qualidade: quality
  };
  downloadFile(`menugestor-backup-${slugify(currentData.company)}-${dateIsoFromToday(0)}.json`, JSON.stringify(payload, null, 2));
  currentData.settings = mergeCompanySettings(currentData.settings || {});
  currentData.settings.backup = {
    ultimoBackupEm: generatedAt,
    ultimoBackupPor: firebase.auth().currentUser?.email || "Administrador"
  };
  await firebase.database().ref(`empresas/${currentEmpresaId}/configuracoes/backup`).set(currentData.settings.backup);
  render();
  showToast(unavailable.length ? "Exportação parcial gerada; confira os módulos indisponíveis no arquivo." : "Exportação dos módulos autorizados gerada.");
}

function scheduleSessionTimeout() {
  window.clearTimeout(sessionTimeoutHandle);
  if (isDemoMode() || !firebase.auth?.().currentUser) return;
  const minutes = Math.max(15, Number(currentData.settings?.seguranca?.tempoSessaoMinutos) || 60);
  sessionTimeoutHandle = window.setTimeout(async () => {
    await firebase.auth().signOut();
    showToast("Sessão encerrada por inatividade.");
  }, minutes * 60 * 1000);
}

function selectedUnit() {
  return currentData.units.find((item, index) => isSelected("unidades", item.id, index)) || currentData.units[0];
}

function selectedOrder() {
  return currentData.orders.find((item, index) => isSelected("pedidos", item.pedido, index)) || currentData.orders[0];
}

function selectedMenu(menus = getFilteredMenus()) {
  return menus.find((item, index) => isSelected("cardapios", menuId(item, index), index))
    || menus[0] || currentData.menus[0];
}

function selectedRotation() {
  return currentData.rotatingMenus.find((item, index) => isSelected("cardapioRotativo", item.id || `rotativo_${index}`, index)) || currentData.rotatingMenus[0];
}

function selectedProduct() {
  return currentData.products.find((item, index) => isSelected("produtos", productId(item, index), index)) || currentData.products[0];
}

function selectedDelivery() {
  return currentData.deliveries.find((item, index) => isSelected("entregas", item.id, index)) || currentData.deliveries[0];
}

function selectedInvoice() {
  return currentData.invoices.find((item, index) => isSelected("notas", item.id, index)) || currentData.invoices[0];
}

function selectedPerCapita() {
  return currentData.perCapitas.find((item, index) => isSelected("percapita", item.id, index)) || currentData.perCapitas[0];
}

function selectedProductionPlan() {
  const plans = productionDemandPlans(dashboardFilters.destinos.data);
  return plans.find((item, index) => isSelected("producao", item.id, index)) || plans[0];
}

function selectedIntegration() {
  return currentData.integrations.find((item) => item.nome === selectedRows.integracoes) || currentData.integrations[1] || currentData.integrations[0];
}

async function copyText(text, label = "Texto") {
  try {
    await navigator.clipboard.writeText(text);
    showToast(`${label} copiado.`);
  } catch (error) {
    showToast("Não foi possível copiar automaticamente. Selecione o texto na tela.");
  }
}

function downloadFile(filename, content, type = "application/json") {
  const blob = new Blob([content], { type });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

function exportRowsAsCsv(filename, sourceRows) {
  const rows = (sourceRows || []).map((row) => Object.fromEntries(Object.entries(row).filter(([, value]) => typeof value !== "object").map(([key, value]) => [key, String(value ?? "")])));
  const headers = Array.from(new Set(rows.flatMap((row) => Object.keys(row))));
  const csv = [
    headers.join(";"),
    ...rows.map((row) => headers.map((header) => `"${String(row[header] || "").replaceAll('"', '""')}"`).join(";"))
  ].join("\n");
  downloadFile(`menugestor-${filename}.csv`, `\ufeff${csv}`, "text/csv;charset=utf-8");
  showToast("Arquivo CSV exportado.");
}

function exportCurrentPage(format = "json") {
  const payload = {
    page: currentPage,
    company: currentData.company,
    generatedAt: new Date().toISOString(),
    data: currentData
  };
  if (format === "csv") {
    const rows = getPageRows().map((row) => Object.fromEntries(Object.entries(row).map(([key, value]) => [key, String(value ?? "")])));
    const headers = Object.keys(rows[0] || { mensagem: "sem dados" });
    const csv = [
      headers.join(";"),
      ...rows.map((row) => headers.map((header) => `"${String(row[header] || "").replaceAll('"', '""')}"`).join(";"))
    ].join("\n");
    downloadFile(`menugestor-${currentPage}.csv`, csv, "text/csv;charset=utf-8");
    showToast("CSV exportado.");
    return;
  }
  downloadFile(`menugestor-${currentPage}.json`, JSON.stringify(payload, null, 2));
  showToast("Dados exportados.");
}

function printCurrentPage() {
  window.print();
  showToast("A visualização de impressão foi aberta. Escolha Salvar como PDF para gerar o arquivo.");
}

function exportCustomReport() {
  const report = buildCustomReport();
  if (!report.records.length) {
    showToast("Não há registros no recorte selecionado para exportar.");
    return;
  }
  const rows = report.rows.map((row) => Object.fromEntries(report.columns.map(([id]) => [row[id].label, row[id].value])));
  const unitLabel = dashboardFilters.relatorios.unidade === "todas" ? "todas-unidades" : dashboardFilters.relatorios.unidade;
  exportRowsAsCsv(`relatorio-${dashboardFilters.relatorios.tipo}-${unitLabel}`, rows);
}

function printCustomReport() {
  if (!buildCustomReport().records.length) {
    showToast("Não há registros no recorte selecionado para imprimir.");
    return;
  }
  document.body.classList.add("report-print-mode");
  window.print();
  window.setTimeout(() => document.body.classList.remove("report-print-mode"), 500);
  showToast("A prévia de impressão foi aberta. Escolha Salvar como PDF para gerar o arquivo.");
}

async function testSelectedConnection() {
  const integration = selectedIntegration();
  if (!integration) {
    showToast("Selecione uma integração cadastrada.");
    return;
  }
  if (String(integration.nome || "").toLowerCase().includes("firebase")) {
    try {
      await initFirebase();
      const connected = await firebase.database().ref(".info/connected").get();
      showToast(connected.val() === true ? "Firebase conectado." : "Firebase acessível, mas sem conexão ativa.");
    } catch (error) {
      showToast(`Falha no Firebase: ${error.message || "erro desconhecido"}`);
    }
    return;
  }
  showToast(`${integration.nome}: teste disponível quando as credenciais reais forem configuradas.`);
}

async function sendPasswordReset() {
  const selected = currentData.users.find((item) => item.id === selectedRows.usuarios) || currentData.users[0];
  if (!selected?.email) {
    showToast("O usuário selecionado não possui e-mail.");
    return;
  }
  if (isDemoMode()) {
    showToast("No modo demonstração nenhum e-mail é enviado.");
    return;
  }
  await initFirebase();
  await firebase.auth().sendPasswordResetEmail(selected.email);
  await logUserAudit("SENHA_REDEFINIDA", selected, `E-mail de redefinição enviado para ${selected.email}`);
  showToast(`Redefinição enviada para ${selected.email}.`);
}

async function deleteSelectedUser() {
  const selected = currentData.users.find((item) => item.id === selectedRows.usuarios) || currentData.users[0];
  if (!selected) return;
  const currentUid = currentAuthUser()?.uid || "";
  if (selected.id === currentUid) {
    showToast("Você não pode excluir sua própria conta.");
    return;
  }
  const confirmation = window.prompt(`Para excluir o acesso de ${selected.name}, digite EXCLUIR`, "");
  if (confirmation !== "EXCLUIR") {
    showToast("Exclusão cancelada.");
    return;
  }

  if (!isDemoMode()) {
    await callFirebaseFunction("deleteManagedAccount", { uid: selected.id, empresaId: currentEmpresaId });
    currentData.users = currentData.users.filter(item => item.id !== selected.id);
    selectedRows.usuarios = null;
  } else {
    selected.active = false;
    selected.deleted = true;
    selected.deletionRequestedAt = Date.now();
  }
  render();
  showToast(isDemoMode() ? "Conta removida no modo demonstração." : "Conta excluída do Firebase.");

}

async function cancelSelectedUserDeletion() {
  const selected = currentData.users.find((item) => item.id === selectedRows.usuarios) || currentData.users[0];
  if (!selected?.deleted) return;
  if (!window.confirm(`Cancelar a exclusão de ${selected.name} e reativar o acesso?`)) return;

  const previousRequestAt = selected.deletionRequestedAt;
  selected.active = true;
  selected.ativo = true;
  selected.deleted = false;
  selected.deletionRequestedAt = 0;
  try {
    if (!isDemoMode()) {
      await saveUserToFirebase(selected);
      await firebase.database().ref(`empresas/${currentEmpresaId}/solicitacoesExclusao/${selected.id}`).remove();
    }
  } catch (error) {
    selected.active = false;
    selected.ativo = false;
    selected.deleted = true;
    selected.deletionRequestedAt = previousRequestAt;
    throw error;
  }
  currentData.deletionRequests = (currentData.deletionRequests || []).filter((item) => item.uid !== selected.id);
  await logUserAudit("EXCLUSAO_CANCELADA", selected, "Exclusão cancelada e acesso reativado pelo administrador");
  render();
  showToast("Exclusão cancelada e acesso reativado.");
}

function clearCurrentFilters() {
  if (currentPage === "relatorios") dashboardFilters.relatorios = { periodo: "30", unidade: "todas", tipo: "estoque", status: "todos", busca: "", campos: {} };
  if (currentPage === "pedidos") dashboardFilters.pedidos = { status: "todos", categoria: "todas", busca: "" };
  if (currentPage === "entregas") dashboardFilters.entregas = { status: "todos", categoria: "todas", busca: "" };
  if (currentPage === "notas") dashboardFilters.notas = { mes: "todos", categoria: "todas", status: "todos", busca: "" };
  if (currentPage === "clientes") dashboardFilters.clientes = { unidade: "todas", status: "todos" };
  if (currentPage === "usuarios") dashboardFilters.usuarios = { unidade: "todas", cargo: "todos", status: "todos", aba: "equipe", busca: "", pagina: 1, porPagina: 10 };
  if (currentPage === "qualidade") dashboardFilters.qualidade = { aba: "visao-geral", unidade: "todas", periodo: "30" };
  if (currentPage === "solicitacoes") dashboardFilters.solicitacoes = { unidade: "todas", status: "todos", refeicao: "todas", busca: "" };
  render();
}

function getPageRows() {
  const map = {
    analises: analyticsUnitRows(dashboardFilters.analises.periodo).map((row) => ({
      unidade: row.unit.nome,
      indiceOperacional: row.score,
      satisfacao: row.satisfaction ? `${row.satisfaction.toFixed(1)}/4` : "sem avaliações",
      participacao: `${row.metrics.participationRate}%`,
      respondentes: row.metrics.respondentCount,
      totalAvaliacoes: row.metrics.evaluations.length,
      escolhasPratoPrincipal: row.metrics.choiceSummary.main,
      escolhasOvo: row.metrics.choiceSummary.egg,
      semanaAtual: row.metrics.currentWeekSatisfaction ? `${row.metrics.currentWeekSatisfaction.toFixed(1)}/4` : "sem dados",
      semanaAnterior: row.metrics.previousWeekSatisfaction ? `${row.metrics.previousWeekSatisfaction.toFixed(1)}/4` : "sem dados",
      producaoPlanejada: row.metrics.productionTotal,
      reservas: row.metrics.reservationTotal,
      custo: row.metrics.costTotal,
      estoqueCritico: row.metrics.criticalProducts.length,
      entregasAtrasadas: row.metrics.delayedDeliveries,
      principalAlerta: row.issue
    })),
    cardapios: currentData.menus,
    producao: productionDemandPlans(dashboardFilters.destinos.data),
    produtos: currentData.products,
    pedidos: currentData.orders,
    entregas: currentData.deliveries,
    notas: currentData.invoices,
    percapita: currentData.perCapitas,
    solicitacoes: currentData.mealRequests,
    clientes: currentData.clients,
    relatorios: buildCustomReport().rows.map((row) => Object.fromEntries(Object.values(row).map((cell) => [cell.label, cell.value]))),
    usuarios: currentData.users,
    unidades: currentData.units,
    qualidade: [
      ...currentData.technicalSheets.map((item) => ({ tipo: "Ficha técnica", ...item, alergenicos: (item.alergenicos || []).join?.(", ") || item.alergenicos || "" })),
      ...currentData.wasteRecords.map((item) => ({ tipo: "Desperdício", ...item, taxaDesperdicio: `${wasteIndicators(item).rate.toFixed(2)}%`, impactoEstimado: wasteIndicators(item).impact })),
      ...currentData.costRecords.map((item) => ({ tipo: "Custo por refeição", ...item, custoTotal: costIndicators(item).total, custoPorRefeicao: costIndicators(item).perMeal })),
      ...currentData.qualityAudits.map((item) => ({ tipo: "Auditoria", ...item, conformidade: `${auditScore(item)}%` }))
    ],
    integracoes: currentData.integrations
  };
  return map[currentPage] || [{
    empresa: currentData.company,
    usuarios: currentData.users.length,
    unidades: currentData.units.length,
    plano: currentData.plan
  }];
}

function approveOrder(status) {
  const order = selectedOrder();
  if (!order) return;
  order.status = status;
  order.atualizadoEm = Date.now();
  if (currentEmpresaId !== "demo_empresa") {
    const key = slugify(order.id || order.pedido || `pedido_${Date.now()}`);
    firebase.database().ref(`empresas/${currentEmpresaId}/pedidos/${key}`).update(order);
  }
  render();
  showToast(`Pedido ${status.toLowerCase()}.`);
}

function menuFirebasePayload(menu, extra = {}) {
  const prato = menu.prato || menu.pratoPrincipal || "";
  const guarnicao = menu.guarnicao || "";
  const sobremesa = menu.sobremesaLocal || menu.sobremesaJacira || menu.sobremesa || "";
  return {
    prato,
    pratoPrincipal: prato,
    proteinaPaciente: menu.proteinaPaciente || "",
    guarnicao,
    guarnicaoPaciente: menu.guarnicaoPaciente || "",
    acompanhamento: menu.guarnicaoPaciente || guarnicao,
    salada: menu.salada || "",
    sobremesa,
    sobremesaLocal: menu.sobremesaLocal || sobremesa,
    sobremesaJacira: menu.sobremesaJacira || "",
    observacao: menu.observacao || "",
    fichaTecnicaId: menu.fichaTecnicaId || "",
    alergenicos: Array.isArray(menu.alergenicos) ? menu.alergenicos : String(menu.alergenicos || "").split(",").map((item) => item.trim()).filter(Boolean),
    status: menu.status || "Rascunho",
    unidadeId: menu.unidadeId || "",
    unidadeNome: menu.unidadeNome || "Todas",
    rotativoId: menu.rotativoId || "",
    rotacaoBase: menu.rotacaoBase || "",
    proximaRotacao: menu.proximaRotacao || "",
    ...extra
  };
}

function menuSlot(menu) {
  const turno = normalizeTurno(menu.turno) === "NOITE" ? "noite" : "tarde";
  const unit = !menu.unidadeId || menu.unidadeId === "todas" ? "_todas" : menu.unidadeId;
  return { path: `${unit}/${menu.dataIso}/${turno}`, id: `cardapio:${unit}:${menu.dataIso}:${turno}` };
}

async function writeMenuPlan(menu, payload, publish = false) {
  const { path } = menuSlot(menu);
  const base = `empresas/${currentEmpresaId}`;
  const draft = `${base}/cardapiosRascunhos/${path}`;
  const db = firebase.database();
  if (publish) {
    await db.ref().update({
      [`${base}/cardapiosPublicados/${path}`]: payload,
      [draft]: null
    });
  } else {
    await db.ref(draft).set(payload);
  }
}

async function publishMenu() {
  await saveMenuPlan(true);
}

async function saveMenuPlan(publish = false) {
  const form = root.querySelector("[data-menu-form]");
  const menu = selectedMenu();
  if (!form || !menu) return;
  const formData = new FormData(form);
  const unitId = formData.get("unidadeId") || "";
  const unit = currentData.units.find((item) => item.id === unitId);
  if (unitId && !unit) throw new Error("Selecione uma unidade cadastrada.");
  if (!String(formData.get("prato") || "").trim() || !String(formData.get("guarnicao") || "").trim()) {
    throw new Error("Informe ao menos a proteína do colaborador e a guarnição.");
  }
  const draft = {
    ...menu,
    dataIso: formData.get("dataIso") || menu.dataIso || dateIsoFromToday(0),
    data: formatDatePt(formData.get("dataIso") || menu.dataIso || dateIsoFromToday(0)),
    unidadeId: unit?.id || "",
    unidadeNome: unit?.nome || "Todas",
    turno: formData.get("turno") || "Almoço",
    status: publish ? "Aprovado" : ["A vencer", "Alteração"].includes(formData.get("status"))
      ? formData.get("status") : "Rascunho",
    prato: formData.get("prato") || "",
    proteinaPaciente: formData.get("proteinaPaciente") || "",
    guarnicao: formData.get("guarnicao") || "",
    guarnicaoPaciente: formData.get("guarnicaoPaciente") || "",
    salada: formData.get("salada") || "",
    sobremesaLocal: formData.get("sobremesaLocal") || "",
    sobremesaJacira: formData.get("sobremesaJacira") || "",
    observacao: formData.get("observacao") || "",
    fichaTecnicaId: formData.get("fichaTecnicaId") || "",
    alergenicos: String(formData.get("alergenicos") || "").split(",").map((item) => item.trim()).filter(Boolean),
    atualizadoEm: Date.now()
  };

  const target = menuSlot(draft);
  if (!isDemoMode()) {
    if (publish) draft.publicadoEm = firebase.database.ServerValue.TIMESTAMP;
    else delete draft.publicadoEm;
    await writeMenuPlan(draft, menuFirebasePayload(draft, {
      atualizadoEm: draft.atualizadoEm, ...(publish ? { publicadoEm: draft.publicadoEm } : {})
    }), publish);
  }
  const sameSlot = menuSlot(menu).path === target.path;
  currentData.menus = currentData.menus.filter(item => menuSlot(item).path !== target.path
    && (item !== menu || (!sameSlot && !menu.rascunhoLocal)));
  currentData.menus.unshift({ ...draft, id: target.id, rascunhoLocal: false });
  selectedRows.cardapios = target.id;
  render();
  showToast(publish ? "Cardápio publicado." : "Planejamento salvo como rascunho.");
}

function createMenuDraft() {
  const unit = currentData.units.find(item => isDemoMode() || MenuGestorAccess.unitAllowed(currentAccessProfile, item.id)) || {};
  const menu = {
    id: `cardapio_${Date.now()}`,
    rascunhoLocal: true,
    dataIso: dateIsoFromToday(0),
    data: formatDatePt(dateIsoFromToday(0)),
    turno: "Almoço",
    unidadeId: unit.id || "",
    unidadeNome: unit.nome || "Todas",
    prato: "",
    proteinaPaciente: "",
    guarnicao: "",
    guarnicaoPaciente: "",
    salada: "",
    sobremesaLocal: "",
    sobremesaJacira: "",
    observacao: "",
    fichaTecnicaId: "",
    alergenicos: [],
    status: "Rascunho"
  };
  currentData.menus.unshift(menu);
  selectedRows.cardapios = menu.id;
  dashboardFilters.cardapios.status = "todos";
  dashboardFilters.cardapios.busca = "";
  render();
  root.querySelector("[data-menu-form] input[name='prato']")?.focus();
  root.querySelector("[data-menu-form]")?.scrollIntoView({ behavior: "smooth", block: "center" });
  showToast("Novo cardápio aberto como rascunho.");
}

async function saveRotationForm(form) {
  const data = new FormData(form);
  const existing = currentData.rotatingMenus.find((item) => item.id === form.dataset.rotationId);
  const rotation = {
    ...(existing || {}),
    id: existing?.id || `rotativo_${Date.now()}`,
    proxima: formatDatePt(String(data.get("dataBase") || "")),
    data: formatDatePt(String(data.get("proximaRotacao") || "")),
    dataBaseIso: String(data.get("dataBase") || ""),
    proximaRotacaoIso: String(data.get("proximaRotacao") || ""),
    proteina: String(data.get("proteina") || "").trim(),
    proteinaPaciente: String(data.get("proteinaPaciente") || "").trim(),
    guarnicao: String(data.get("guarnicao") || "").trim(),
    guarnicaoPaciente: String(data.get("guarnicaoPaciente") || "").trim(),
    salada: String(data.get("salada") || "").trim(),
    sobremesaLocal: String(data.get("sobremesaLocal") || "").trim(),
    sobremesaJacira: String(data.get("sobremesaJacira") || "").trim(),
    atualizadoEm: Date.now()
  };
  if (!rotation.proteina || !rotation.proteinaPaciente || !rotation.guarnicao || !rotation.salada) throw new Error("Preencha proteínas, guarnição e salada.");
  if (existing) Object.assign(existing, rotation);
  else currentData.rotatingMenus.unshift(rotation);
  selectedRows.cardapioRotativo = rotation.id;
  if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/cardapioRotativo/${rotation.id}`).set(rotation);
  closeOperationalModal();
  render();
  showToast(existing ? "Linha rotativa atualizada." : "Linha adicionada ao cardápio rotativo.");
}

function applyRotatingMenu(rotation = selectedRotation()) {
  const menu = selectedMenu();
  if (!menu || !rotation) return;
  Object.assign(menu, {
    prato: rotation.proteina,
    proteinaPaciente: rotation.proteinaPaciente,
    guarnicao: rotation.guarnicao,
    guarnicaoPaciente: rotation.guarnicaoPaciente || rotation.guarnicao,
    salada: rotation.salada,
    sobremesaLocal: rotation.sobremesaLocal,
    sobremesaJacira: rotation.sobremesaJacira,
    rotativoId: rotation.id || "",
    rotacaoBase: rotation.proxima || "",
    proximaRotacao: rotation.data || "",
    status: "Rascunho"
  });
  render();
  showToast("Cardápio rotativo aplicado ao planejamento.");
}

function menuForProduction(plan) {
  if (!plan) return null;
  const unitId = plan.unidadeId || currentData.destinations.find(item => item.id === plan.destinoId)?.unidadeId;
  if (!unitId) return null;
  const candidates = (currentData.menus || []).filter(menu =>
    dateIso(menu.dataIso || menu.data) === dateIso(plan.dataIso || plan.data)
    && OperationalPlanning.mealKey(menu.turno) === OperationalPlanning.mealKey(plan.refeicao)
    && !["cancelado", "cancelada"].includes(OperationalPlanning.normalize(menu.status)));
  const specific = candidates.find(menu => menu.unidadeId === unitId);
  const shared = candidates.find(menu => !menu.unidadeId || menu.unidadeId === "todas");
  return specific || (shared ? { ...shared, unidadeId: unitId,
    unidadeNome: plan.unidadeNome || currentData.units?.find(unit => unit.id === unitId)?.nome || unitId } : null);
}

function estimateProduction(menu, sourcePlans) {
  const normalizedDate = dateIso(menu?.dataIso || menu?.data);
  const warnings = demandSourceWarnings(normalizedDate);
  const plans = (sourcePlans ?? productionDemandPlans(normalizedDate)).filter((plan) => {
    const sameDate = Boolean(normalizedDate) && dateIso(plan.dataIso || plan.data) === normalizedDate;
    const sameMeal = !menu?.turno || OperationalPlanning.mealKey(plan.refeicao) === OperationalPlanning.mealKey(menu.turno);
    const destination = currentData.destinations.find(item => item.id === plan.destinoId);
    const sameUnit = menu?.unidadeId && (plan.unidadeId || destination?.unidadeId) === menu.unidadeId;
    return sameDate && sameMeal && sameUnit && !["cancelado", "cancelada"].includes(String(plan.status || "").toLowerCase());
  });
  const planTotal = plans.reduce((sum, plan) => sum + (Number(plan.quantidade) || 0), 0);
  const demoFallback = isDemoMode() ? 120 : 0;
  const fallbackTotal = planTotal || demoFallback;
  const totals = destinationAudienceSummary(plans);
  const collaborators = plans.length ? totals.colaboradores + totals.outros : demoFallback;
  const patients = totals.pacientes + totals.acompanhantes + totals.extras - totals.outros;
  const activeRules = currentData.perCapitas.filter((item) => item.ativo !== false && (!item.unidadeId || item.unidadeId === menu?.unidadeId));
  const ruleValue = (component, kind, audience, fallback) => {
    if (!component) return 0;
    const componentSlug = slugify(component || "");
    const exact = activeRules.find((rule) => {
      const itemSlug = slugify(rule.item || "");
      const publicName = String(rule.publico || "Todos").toLowerCase();
      const audienceOk = publicName === "todos" || publicName.includes(audience.toLowerCase());
      return audienceOk && itemSlug.length > 3 && (componentSlug.includes(itemSlug) || itemSlug.includes(componentSlug));
    });
    const generic = activeRules.find((rule) => slugify(rule.item || "") === slugify(kind)
      && ["todos", audience.toLowerCase()].includes(String(rule.publico || "Todos").toLowerCase()));
    const configured = parseNumber(exact?.valor || generic?.valor);
    if (!(configured > 0) && !isDemoMode()) warnings.push(`Sem per capita para ${component} / ${audience}`);
    return configured > 0 ? configured : (isDemoMode() ? fallback : 0);
  };
  const proteinCollaborator = collaborators ? collaborators * ruleValue(menu?.prato, "proteina", "colaborador", 0.15) : 0;
  const proteinPatient = patients ? patients * ruleValue(menu?.proteinaPaciente, "proteina", "paciente", 0.15) : 0;
  const sideCollaborator = collaborators ? collaborators * ruleValue(menu?.guarnicao, "guarnicao", "colaborador", 0.10) : 0;
  const sidePatient = patients ? patients * ruleValue(menu?.guarnicaoPaciente, "guarnicao", "paciente", 0.10) : 0;
  const salad = fallbackTotal ? fallbackTotal * ruleValue(menu?.salada, "salada", "todos", 0.08) : 0;
  return {
    total: fallbackTotal,
    colaboradores: collaborators,
    pacientes: patients,
    proteinaColaborador: proteinCollaborator,
    proteinaPaciente: proteinPatient,
    proteina: proteinCollaborator + proteinPatient,
    guarnicaoColaborador: sideCollaborator,
    guarnicaoPaciente: sidePatient,
    guarnicao: sideCollaborator + sidePatient,
    salada: salad,
    sobremesa: fallbackTotal,
    arroz: String(menu?.guarnicao || "").toLowerCase().includes("arroz") ? sideCollaborator + sidePatient : 0,
    feijao: String(menu?.guarnicao || "").toLowerCase().includes("feij") ? sideCollaborator + sidePatient : 0,
    origem: plans.length ? `${plans.length} atendimento(s) da demanda consolidada` : (isDemoMode() ? "base demonstrativa de 120 refeições" : "nenhum mapa de produção cadastrado"),
    warnings,
    resumo: (fallbackTotal > 0 ? `Previsão de ${fallbackTotal} refeições para ${menu?.unidadeNome || "a unidade"}` : "Cadastre público, data, refeição e unidade no mapa de produção") + (warnings.length ? ` • Cálculo incompleto: ${warnings.join("; ")}` : "")
  };
}

function menuMatchWords(value) {
  const ignored = new Set(["salada", "molho", "com", "sem", "de", "da", "do", "ao", "a", "e", "simples", "sabor", "sabores"]);
  return slugify(value || "").split("_").filter((word) => word.length > 2 && !ignored.has(word));
}

function menuItemMatches(component, itemName) {
  const componentWords = menuMatchWords(component);
  const itemWords = new Set(menuMatchWords(itemName));
  return componentWords.some((word) => itemWords.has(word));
}

function menuUnitsCompatible(expected, actual) {
  const normalized = String(actual || "").toLowerCase();
  if (expected === "kg") return normalized === "kg" || normalized === "quilo" || normalized === "quilos";
  return ["un", "und", "unidade", "unidades", "porcao", "porcoes"].includes(slugify(normalized));
}

function menuDemandComponents(menu, estimate = estimateProduction(menu)) {
  const components = [
    { label: "Proteína colaborador", name: menu?.prato, portions: estimate.colaboradores, sheetId: menu?.fichaTecnicaId, needed: estimate.proteinaColaborador, unit: "kg" },
    { label: "Proteína paciente", name: menu?.proteinaPaciente, portions: estimate.pacientes, needed: estimate.proteinaPaciente, unit: "kg" },
    { label: "Guarnição colaborador", name: menu?.guarnicao, portions: estimate.colaboradores, needed: estimate.guarnicaoColaborador, unit: "kg" },
    { label: "Guarnição paciente", name: menu?.guarnicaoPaciente, portions: estimate.pacientes, needed: estimate.guarnicaoPaciente, unit: "kg" },
    { label: "Salada", name: menu?.salada, portions: estimate.total, needed: estimate.salada, unit: "kg" },
    { label: "Sobremesa local", name: menu?.sobremesaLocal, portions: estimate.colaboradores, needed: estimate.colaboradores, unit: "porções" },
    { label: "Sobremesa transporte", name: menu?.sobremesaJacira, portions: estimate.pacientes, needed: estimate.pacientes, unit: "porções" }
  ].filter((component) => component.name && component.needed > 0);
  return OperationalPlanning.recipeDemands(components, currentData.technicalSheets, menu?.unidadeId);
}

function menuSupplyAnalysis(menu) {
  if (!menu) return [];
  const date = dateIso(menu.dataIso || menu.data);
  const sourcePlans = productionDemandPlans(date);
  const dayMenus = [menu, ...currentData.menus.filter(other => other.id !== menu.id && other.unidadeId === menu.unidadeId
    && dateIso(other.dataIso || other.data) === date && !["cancelado", "cancelada"].includes(String(other.status || "").toLowerCase()))];
  const absent = new Map(sourcePlans.filter(plan => plan.unidadeId === menu.unidadeId && Number(plan.quantidade) > 0)
    .map(plan => [OperationalPlanning.mealKey(plan.refeicao), plan]));
  for (const dayMenu of dayMenus) absent.delete(OperationalPlanning.mealKey(dayMenu.turno));
  for (const [meal, plan] of absent) {
    const extraMenu = menuForProduction(plan);
    if (extraMenu) {
      dayMenus.push(extraMenu);
      absent.delete(meal);
    }
  }
  const meals = new Set();
  const components = [];
  let incomplete = false;
  for (const dayMenu of dayMenus) {
    const meal = OperationalPlanning.mealKey(dayMenu.turno);
    if (meals.has(meal)) { incomplete = true; continue; }
    meals.add(meal);
    const forecast = estimateProduction(dayMenu, sourcePlans);
    if (forecast.warnings?.length || (forecast.pacientes > 0 && !dayMenu.proteinaPaciente)
        || (forecast.colaboradores > 0 && !dayMenu.prato)) incomplete = true;
    components.push(...menuDemandComponents(dayMenu, forecast));
  }
  if (absent.has("almoco") || absent.has("jantar")) incomplete = true;
  const result = OperationalPlanning.supply(components, currentData.products, currentData.deliveries,
    menu.unidadeId, date, dateIsoFromToday(0));
  if (incomplete) result.push({label: "Revisão do dia", name: "Planejamento incompleto", needed: 0, unit: "", stock: 0,
    incoming: 0, buy: null, status: "Revisar dados", confidence: "Baixa",
    explanation: "Confira as fontes da demanda, os cardápios do almoço e jantar e as regras de per capita antes de gerar compra."});
  return result;
}

function duplicateMenu() {
  const menu = selectedMenu();
  if (!menu) return;
  const copy = { ...menu, id: `demo_${Date.now()}`, data: "Próxima semana", dataIso: "", status: "Rascunho" };
  currentData.menus.unshift(copy);
  selectedRows.cardapios = copy.id;
  render();
  showToast("Cardápio duplicado como rascunho.");
}

function openStockMovement(type) {
  const product = selectedProduct();
  if (!product) return;
  closeOperationalModal();
  const label = type === "entrada" ? "Entrada" : "Saída";
  const measure = product.unidade || "";
  document.body.insertAdjacentHTML("beforeend", `
    <div class="employee-modal-backdrop" data-operational-modal>
      <section class="employee-modal operational-modal" role="dialog" aria-modal="true" aria-labelledby="stockMovementTitle">
        <header>
          <div><h2 id="stockMovementTitle">${label} de estoque</h2>
            <p>${escapeHtml(product.nome)} · ${escapeHtml(product.unidadeNome)}</p></div>
          <button class="icon-button" type="button" data-close-operational aria-label="Fechar">×</button>
        </header>
        <form data-stock-movement-form data-item="${escapeHtml(product.firebaseKey || product.id)}"
              data-company="${escapeHtml(currentEmpresaId)}" data-type="${type}">
          <p>Saldo atual: ${escapeHtml(product.estoque)}</p>
          <div class="employee-form-grid">
            <label>Quantidade ${measure ? `(${escapeHtml(measure)})` : ""}
              <input name="quantidade" type="text" inputmode="decimal" autocomplete="off" required>
            </label>
            <label>Motivo ${type === "entrada" ? "(opcional)" : ""}
              <input name="motivo" maxlength="300" ${type === "saida" ? "required" : ""}>
            </label>
          </div>
          <p data-stock-feedback role="status" aria-live="polite"></p>
          <footer><button class="secondary-button" type="button" data-close-operational>Cancelar</button>
            <button class="primary-button" type="submit">Registrar ${label.toLowerCase()}</button></footer>
        </form>
      </section>
    </div>`);
  document.querySelector("[data-stock-movement-form] input")?.focus();
}

function stockBalance(item) {
  if (typeof item.quantidadeNumero === "number") return item.quantidadeNumero;
  const text = String(item.quantidade ?? "").trim().split(/\s+/, 1)[0];
  return text ? Number(text.includes(",") ? text.replaceAll(".", "").replace(",", ".") : text) : NaN;
}

function applyStockMovement(item, operationId, context) {
  if (item == null) return null;
  if (item.movimentos?.[operationId]) return item;
  const { type, amount, unit, measure, company, key, uid, responsible, reason, timestamp } = context;
  if (!unit || item.unidadeId !== unit || (item.unidade || "") !== measure) return;
  if (!["entrada", "saida"].includes(type) || !Number.isFinite(amount) || amount <= 0) return;
  const previous = stockBalance(item);
  const next = Number((previous + (type === "entrada" ? amount : -amount)).toFixed(6));
  if (!Number.isFinite(previous) || !Number.isFinite(next) || previous < 0 || next < 0) return;

  return {
    ...item,
    quantidadeNumero: next,
    quantidade: `${String(next).replace(".", ",")} ${measure}`.trim(),
    status: next === 0 ? "FALTANDO" : next < Number(item.quantidadeMinima) ? "BAIXO" : "DISPONIVEL",
    responsavelVerificacao: responsible,
    timestampVerificacao: timestamp,
    movimentos: {
      ...item.movimentos,
      [operationId]: {
        empresaId: company, unidadeId: item.unidadeId, ingredienteId: key,
        ingredienteNome: item.nomeIngrediente || item.nome || "",
        tipo: type === "entrada" ? "ENTRADA" : "SAIDA",
        quantidadeInformada: amount, quantidadeAnterior: previous, quantidadeAtual: next,
        unidade: measure, motivo: reason, uid, responsavel: responsible, timestamp
      }
    }
  };
}

async function saveStockMovement(form) {
  if (!pageAllowed("produtos") || currentEmpresaId !== form.dataset.company) throw new Error("O acesso ao estoque foi alterado.");
  const product = currentData.products.find((item) => (item.firebaseKey || item.id) === form.dataset.item);
  if (!product) throw new Error("Item indisponível.");
  const data = new FormData(form);
  const quantity = String(data.get("quantidade") || "").trim().replace(",", ".");
  const amount = Number(quantity);
  const reason = String(data.get("motivo") || "").trim();
  const type = form.dataset.type;
  if (!/^[0-9]{1,12}(\.[0-9]{1,6})?$/.test(quantity) || amount <= 0) {
    throw new Error("Informe uma quantidade maior que zero com até seis casas decimais.");
  }
  if (type === "saida" && !reason) throw new Error("Informe o motivo da saída.");

  const demo = isDemoMode();
  const uid = currentAuthUser()?.uid;
  if (!demo && !uid) throw new Error("Entre novamente para registrar a movimentação.");
  const context = { type, amount, reason, uid: uid || "demo", unit: product.unidadeId,
    measure: product.medidaRegistrada ?? product.unidade ?? "", company: currentEmpresaId, key: form.dataset.item,
    responsible: currentAdminLabel(), timestamp: demo ? Date.now() : firebase.database.ServerValue.TIMESTAMP };
  let saved;
  if (demo) {
    saved = applyStockMovement({
      ...product, quantidadeNumero: product.estoqueNumero ?? parseNumber(product.estoque),
      quantidadeMinima: product.minimoNumero ?? parseNumber(product.minimo)
    }, String(Date.now()), context);
  } else {
    const itemRef = firebase.database().ref(`empresas/${context.company}/ingredientes/${context.key}`);
    const operationId = itemRef.child("movimentos").push().key;
    const result = await itemRef.transaction(
      (item) => applyStockMovement(item, operationId, context), undefined, false);
    if (result.committed && result.snapshot.child("movimentos").hasChild(operationId)) saved = result.snapshot.val();
    if (currentEmpresaId !== context.company || currentAuthUser()?.uid !== uid) return;
  }
  if (!saved) throw new Error("Movimentação não aplicada. Confira o saldo, a unidade e a medida atuais do item.");
  Object.assign(product, { estoque: saved.quantidade, estoqueNumero: saved.quantidadeNumero, status: saved.status,
    atualizado: "Agora", responsavel: context.responsible, movimentos: saved.movimentos });
  closeOperationalModal();
  render();
  showToast(demo ? "Movimentação registrada na demonstração." : "Saldo e histórico salvos no Firebase.");
}

async function saveDelivery(delivery, create = false) {
  if (!delivery) return;
  delivery.atualizadoEm = Date.now();
  if (currentEmpresaId !== "demo_empresa") {
    const key = delivery.id || slugify(`${delivery.pedido}_${delivery.item}`);
    const ref = firebase.database().ref(`empresas/${currentEmpresaId}/entregas/${key}`);
    if (create) {
      await ref.set(delivery);
      return;
    }
    const result = await ref.transaction((current) => {
      if (current == null) return null;
      const stored = Number(current?.qtdEnviadaEstoque ?? (current?.enviadoAoEstoque ? current.qtdEntregue : 0)) || 0;
      if (!stored) return delivery;
      const sent = Math.max(stored, Number(delivery.qtdEnviadaEstoque) || 0);
      return { ...delivery, enviadoAoEstoque: true, qtdEnviadaEstoque: sent };
    }, undefined, false);
    if (!result.committed || !result.snapshot.exists()) throw new Error("A conferência da entrega não foi salva.");
    Object.assign(delivery, result.snapshot.val());
  }
}

async function saveOrderForm(form) {
  const data = new FormData(form);
  const formId = form.dataset.orderId;
  const existing = currentData.orders.find((item) => item.id === formId || item.pedido === formId);
  const orderNumber = String(data.get("pedido") || "").trim();
  const supplier = String(data.get("fornecedor") || "").trim();
  const unit = currentData.units.find((item) => item.id === data.get("unidadeId"));
  if (!orderNumber || !supplier || !unit) throw new Error("Informe pedido, fornecedor e unidade.");
  const itemName = String(data.get("item") || "").trim();
  const quantity = Math.max(0, Number(data.get("quantidade")) || 0);
  const unitPrice = Math.max(0, Number(data.get("valorUnitario")) || 0);
  if (!existing && (!itemName || !quantity)) throw new Error("Informe o primeiro item e sua quantidade.");
  if (itemName && !quantity) throw new Error("Informe uma quantidade maior que zero para o item.");
  if (itemName && currentData.deliveries.some((item) => item.pedido === orderNumber && slugify(item.item) === slugify(itemName))) throw new Error("Este item já está cadastrado neste pedido.");
  const itemTotal = quantity * unitPrice;
  const previousTotal = existing ? parseNumber(existing.valor || existing.valorTotal || existing.total) : 0;
  const order = {
    ...(existing || {}),
    id: existing?.id || `pedido_${Date.now()}`,
    pedido: orderNumber,
    categoria: String(data.get("categoria") || "Estocáveis"),
    fornecedor: supplier,
    unidadeId: unit.id,
    unidade: unit.nome,
    itens: (Number(existing?.itens) || 0) + (itemName ? 1 : 0),
    valor: currencyPt(previousTotal + itemTotal),
    valorNumero: previousTotal + itemTotal,
    entrega: formatDatePt(String(data.get("entrega") || "")),
    entregaIso: String(data.get("entrega") || ""),
    status: String(data.get("status") || "Pendente"),
    solicitante: String(data.get("solicitante") || "").trim() || currentAdminLabel(),
    observacao: String(data.get("observacao") || "").trim(),
    itensXml: Array.isArray(form._importedItems) ? form._importedItems : existing?.itensXml || [],
    atualizadoEm: Date.now()
  };
  if (existing) Object.assign(existing, order);
  else currentData.orders.unshift(order);
  if (itemName) {
    const delivery = {
      id: `entrega_${Date.now()}`,
      data: order.entrega,
      dataIso: order.entregaIso,
      pedido: order.pedido,
      pedidoId: order.id,
      categoria: order.categoria,
      item: itemName,
      qtdPedida: quantity,
      qtdEntregue: 0,
      qtdEnviadaEstoque: 0,
      unidade: String(data.get("unidade") || "un"),
      valorUnitario: unitPrice,
      valorTotal: itemTotal,
      fornecedor: order.fornecedor,
      unidadeId: order.unidadeId,
      unidadeNome: order.unidadeNome,
      status: order.status === "Atrasado" ? "Atrasado" : "Aguardando",
      obs: "Aguardando conferência"
    };
    currentData.deliveries.unshift(delivery);
    await saveDelivery(delivery, true);
  }
  if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/pedidos/${order.id}`).set(order);
  selectedRows.pedidos = order.pedido;
  closeOperationalModal();
  render();
  showToast(existing ? (itemName ? "Item adicionado e pedido atualizado." : "Pedido atualizado.") : "Pedido criado e enviado para Entregas.");
}

async function saveDeliveryForm(form) {
  const data = new FormData(form);
  const unit = currentData.units.find(item => item.id === data.get("unidadeId"));
  if (!unit) throw new Error("Selecione a unidade da entrega.");
  const existing = currentData.deliveries.find((item) => item.id === form.dataset.deliveryId);
  const previousDelivered = Number(existing?.qtdEntregue) || 0;
  const stockedQuantity = existing?.qtdEnviadaEstoque != null
    ? Number(existing.qtdEnviadaEstoque) || 0
    : (existing?.enviadoAoEstoque ? previousDelivered : 0);
  const ordered = Math.max(0, Number(data.get("qtdPedida")) || 0);
  const delivered = Math.max(0, Number(data.get("qtdEntregue")) || 0);
  if (delivered > ordered) throw new Error("A quantidade entregue não pode superar a quantidade pedida.");
  let status = String(data.get("status") || "Aguardando");
  if (ordered > 0 && delivered >= ordered) status = "Entregue";
  else if (delivered > 0) status = "Entregue parcial";
  const delivery = {
    ...(existing || {}),
    id: existing?.id || `entrega_${Date.now()}`,
    unidadeId: unit.id,
    unidadeNome: unit.nome,
    data: formatDatePt(String(data.get("data") || "")),
    dataIso: String(data.get("data") || ""),
    confirmada: data.has("confirmada") || status === "Confirmada" || status === "Em transporte",
    dataValidade: String(data.get("dataValidade") || ""),
    pedido: String(data.get("pedido") || "").trim(),
    categoria: String(data.get("categoria") || "Estocáveis"),
    item: String(data.get("item") || "").trim(),
    qtdPedida: ordered,
    qtdEntregue: delivered,
    qtdEnviadaEstoque: stockedQuantity,
    unidade: String(data.get("unidade") || "un"),
    fornecedor: String(data.get("fornecedor") || "").trim(),
    status,
    obs: String(data.get("obs") || "").trim() || (status === "Entregue parcial" ? `Faltou ${(ordered - delivered).toLocaleString("pt-BR")} ${data.get("unidade") || ""}` : "Conferido no painel web"),
    atualizadoEm: Date.now()
  };
  if (!delivery.pedido || !delivery.item) throw new Error("Informe o pedido e o item.");
  if (existing) Object.assign(existing, delivery);
  else currentData.deliveries.unshift(delivery);
  let order = currentData.orders.find((item) => item.pedido === delivery.pedido || item.id === delivery.pedidoId);
  if (!order) {
    order = {
      id: `pedido_${Date.now()}`,
      pedido: delivery.pedido,
      categoria: delivery.categoria,
      fornecedor: delivery.fornecedor || "A definir",
      unidadeId: unit.id,
      unidade: currentData.units[0]?.nome || "Matriz",
      itens: 1,
      valor: currencyPt(0),
      valorNumero: 0,
      entrega: delivery.data,
      entregaIso: delivery.dataIso,
      status: delivery.status,
      solicitante: currentAdminLabel(),
      observacao: "Pedido criado a partir da conferência de entrega.",
      atualizadoEm: Date.now()
    };
    delivery.pedidoId = order.id;
    currentData.orders.unshift(order);
    if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/pedidos/${order.id}`).set(order);
  }
  if (order) {
    const linked = currentData.deliveries.filter((item) => item.pedido === order.pedido);
    if (linked.length && linked.every((item) => item.status === "Entregue")) order.status = "Entregue";
    else if (linked.some((item) => item.status === "Atrasado")) order.status = "Atrasado";
    else if (linked.some((item) => item.status === "Entregue parcial")) order.status = "Entrega parcial";
    if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/pedidos/${order.id || slugify(order.pedido)}`).update({ status: order.status, atualizadoEm: Date.now() });
  }
  await saveDelivery(delivery, !existing);
  selectedRows.entregas = delivery.id;
  closeOperationalModal();
  render();
  showToast(existing ? "Conferência atualizada." : "Item adicionado à conferência.");
}

async function markDeliveryDelivered() {
  const delivery = selectedDelivery();
  if (!delivery) return;
  delivery.qtdEntregue = Number(delivery.qtdPedida) || delivery.qtdEntregue || 0;
  delivery.status = "Entregue";
  delivery.obs = "Conferido no painel web";
  await saveDelivery(delivery);
  const order = currentData.orders.find((item) => item.pedido === delivery.pedido || item.id === delivery.pedidoId);
  if (order) {
    const linked = currentData.deliveries.filter((item) => item.pedido === order.pedido);
    order.status = linked.length && linked.every((item) => item.status === "Entregue") ? "Entregue" : "Entrega parcial";
    if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/pedidos/${order.id || slugify(order.pedido)}`).update({ status: order.status, atualizadoEm: Date.now() });
  }
  render();
  showToast("Entrega marcada como completa.");
}

async function registerPartialDelivery() {
  const delivery = selectedDelivery();
  if (!delivery) return;
  openDeliveryModal(delivery);
}

async function sendDeliveryToStock() {
  const delivery = selectedDelivery();
  if (!delivery) return;
  const unit = currentData.units.find(item => item.id === delivery.unidadeId);
  if (!unit) throw new Error("Edite a entrega e informe sua unidade antes de enviar ao estoque.");
  const amount = Number(delivery.qtdEntregue) || 0;
  if (!amount) throw new Error("Informe uma quantidade entregue antes de enviar ao estoque.");

  if (!isDemoMode()) {
    const company = currentEmpresaId;
    const uid = currentAuthUser()?.uid;
    const result = await callFirebaseFunction("sendDeliveryToStock", {
      empresaId: company, entregaId: delivery.id || slugify(`${delivery.pedido}_${delivery.item}`), unidadeId: unit.id
    });
    if (currentEmpresaId !== company || currentAuthUser()?.uid !== uid) return;
    // The live Firebase subscription supplies the committed product and delivery.
    showToast(result.jaEnviada ? "Esta quantidade já foi enviada ao estoque." : "Saldo e histórico salvos no Firebase.");
    return;
  }

  const stocked = Number(delivery.qtdEnviadaEstoque ?? (delivery.enviadoAoEstoque ? amount : 0)) || 0;
  if (amount <= stocked) {
    showToast("Esta quantidade já foi enviada ao estoque.");
    return;
  }
  const existing = currentData.products.find((item) => slugify(item.nome) === slugify(delivery.item) && item.unidadeId === unit.id
    && OperationalPlanning.measure(item.unidade) === OperationalPlanning.measure(delivery.unidade)
    && (item.dataValidade || item.validade || "") === (delivery.dataValidade || ""));
  const product = existing || {
    id: `estoque_${unit.id}_${slugify(delivery.item)}_${Date.now()}`, nome: delivery.item,
    categoria: delivery.categoria || "Geral", unidade: delivery.unidade || "un", unidadeId: unit.id,
    unidadeNome: unit.nome, estoqueNumero: 0, minimoNumero: 0, dataValidade: delivery.dataValidade || "",
    fornecedor: delivery.fornecedor || ""
  };
  const responsible = currentAdminLabel();
  const saved = applyStockMovement({
    ...product, quantidadeNumero: product.estoqueNumero ?? parseNumber(product.estoque),
    quantidadeMinima: product.minimoNumero ?? parseNumber(product.minimo)
  }, String(Date.now()), {
    type: "entrada", amount: amount - stocked, unit: unit.id, measure: product.unidade, company: currentEmpresaId,
    key: product.id, uid: "demo", responsible, reason: "Entrada por conferência de entrega", timestamp: Date.now()
  });
  if (!saved) throw new Error("Confira o saldo, a unidade e a medida do item.");
  Object.assign(product, { estoque: saved.quantidade, estoqueNumero: saved.quantidadeNumero, status: saved.status,
    atualizado: "Agora", responsavel: responsible, movimentos: saved.movimentos });
  if (!existing) currentData.products.unshift(product);
  Object.assign(delivery, { enviadoAoEstoque: true, qtdEnviadaEstoque: amount,
    status: delivery.status === "Atrasado" ? "Entregue parcial" : delivery.status });
  render();
  showToast("Quantidade recebida enviada ao estoque na demonstração.");
}

async function saveInvoice(invoice) {
  if (!invoice) return;
  invoice.atualizadoEm = Date.now();
  if (currentEmpresaId !== "demo_empresa") {
    const key = invoice.id || slugify(`${invoice.numero}_${invoice.fornecedor}`);
    await firebase.database().ref(`empresas/${currentEmpresaId}/notasFiscais/${key}`).set(invoice);
  }
}

async function saveInvoiceForm(form) {
  const data = new FormData(form);
  const existing = currentData.invoices.find((item) => item.id === form.dataset.invoiceId);
  const key = String(data.get("chave") || "").replace(/\D/g, "");
  const cnpj = String(data.get("cnpj") || "").replace(/\D/g, "");
  const number = String(data.get("numero") || "").trim();
  const supplier = String(data.get("fornecedor") || "").trim();
  if (!number || !supplier) throw new Error("Informe o número da nota e o fornecedor.");
  if (key && key.length !== 44) throw new Error("A chave de acesso deve possuir exatamente 44 dígitos.");
  if (cnpj && cnpj.length !== 14) throw new Error("O CNPJ deve possuir 14 dígitos.");
  const duplicate = currentData.invoices.find((item) => item.id !== existing?.id && ((key && String(item.chave || "").replace(/\D/g, "") === key) || (item.numero === number && item.fornecedor === supplier)));
  if (duplicate) throw new Error("Esta nota fiscal já está cadastrada.");
  const received = String(data.get("recebimento") || dateIsoFromToday(0));
  const receivedDate = parsePtDate(received);
  const month = receivedDate.toLocaleDateString("pt-BR", { month: "long", year: "numeric" });
  const oc = String(data.get("oc") || "").trim();
  const correction = String(data.get("correcao") || "Pendente");
  const status = String(data.get("status") || "Pendente OC");
  const invoice = {
    ...(existing || {}),
    id: existing?.id || `nota_${Date.now()}`,
    recebimento: formatDatePt(received),
    recebimentoIso: received,
    mes: month.charAt(0).toUpperCase() + month.slice(1),
    numero: number,
    fornecedor: supplier,
    cnpj,
    resumo: String(data.get("resumo") || "").trim(),
    valor: currencyPt(Number(data.get("valor")) || 0),
    valorNumero: Number(data.get("valor")) || 0,
    parcelas: `${Math.max(1, Number(data.get("parcelas")) || 1)}x`,
    vencimento: formatDatePt(String(data.get("vencimento") || "")),
    vencimentoIso: String(data.get("vencimento") || ""),
    categoria: String(data.get("categoria") || "Outros"),
    chave: key,
    correcao: correction,
    status,
    oc,
    observacao: String(data.get("observacao") || "").trim(),
    atualizadoEm: Date.now()
  };
  if (status === "Lançada" && !invoice.lancadaEm) invoice.lancadaEm = Date.now();
  if (existing) Object.assign(existing, invoice);
  else currentData.invoices.unshift(invoice);
  selectedRows.notas = invoice.id;
  await saveInvoice(invoice);
  closeOperationalModal();
  render();
  showToast(existing ? "Nota fiscal atualizada." : "Nota fiscal cadastrada para conferência.");
}

function wasteIndicators(record) {
  const production = Math.max(parseNumber(record?.producaoKg), 0);
  const clean = Math.max(parseNumber(record?.sobraLimpaKg), 0);
  const plate = Math.max(parseNumber(record?.restoKg), 0);
  const served = Math.max(parseNumber(record?.refeicoesServidas), 0);
  const total = clean + plate;
  return {
    total,
    rate: production > 0 ? total / production * 100 : 0,
    cleanRate: production > 0 ? clean / production * 100 : 0,
    plateRate: production > 0 ? plate / production * 100 : 0,
    platePerPerson: served > 0 ? plate * 1000 / served : 0,
    impact: total * Math.max(parseNumber(record?.custoKg), 0)
  };
}

function costIndicators(record) {
  const ingredients = Math.max(parseNumber(record?.ingredientes), 0);
  const labor = Math.max(parseNumber(record?.maoObra), 0);
  const utilities = Math.max(parseNumber(record?.utilidades), 0);
  const others = Math.max(parseNumber(record?.outros), 0);
  const meals = Math.max(parseNumber(record?.refeicoesServidas), 0);
  const total = ingredients + labor + utilities + others;
  return { ingredients, labor, utilities, others, meals, total, perMeal: meals > 0 ? total / meals : 0 };
}

function auditScore(record) {
  const evaluated = Math.max(parseNumber(record?.itensAvaliados), 0);
  const compliant = Math.min(Math.max(parseNumber(record?.itensConformes), 0), evaluated);
  return evaluated > 0 ? Math.round(compliant / evaluated * 100) : 0;
}

async function saveTechnicalSheetForm(form) {
  const data = new FormData(form);
  const existing = currentData.technicalSheets.find((item) => item.id === form.dataset.recordId);
  const unit = currentData.units.find((item) => item.id === data.get("unidadeId"));
  const portions = Math.max(1, Number(data.get("rendimentoPorcoes")) || 1);
  const totalCost = Math.max(0, Number(data.get("custoTotal")) || 0);
  if (!unit) throw new Error("Selecione a unidade responsável pela ficha.");
  const sheet = {
    ...(existing || {}),
    id: existing?.id || `ficha_${Date.now()}`,
    nome: String(data.get("nome") || "").trim(),
    categoria: String(data.get("categoria") || "Preparação").trim(),
    unidadeId: unit.id,
    unidadeNome: unit.nome,
    rendimentoPorcoes: portions,
    pesoPorcao: Math.max(0, Number(data.get("pesoPorcao")) || 0),
    calorias: Math.max(0, Number(data.get("calorias")) || 0),
    proteinas: Math.max(0, Number(data.get("proteinas")) || 0),
    carboidratos: Math.max(0, Number(data.get("carboidratos")) || 0),
    gorduras: Math.max(0, Number(data.get("gorduras")) || 0),
    fibras: Math.max(0, Number(data.get("fibras")) || 0),
    sodio: Math.max(0, Number(data.get("sodio")) || 0),
    custoTotal: totalCost,
    custoPorcao: totalCost / portions,
    alergenicos: data.getAll("alergenicos").map(String),
    ingredientes: String(data.get("ingredientes") || "").trim(),
    modoPreparo: String(data.get("modoPreparo") || "").trim(),
    status: String(data.get("status") || "Em revisão"),
    responsavel: currentAdminLabel(),
    atualizadoEm: Date.now()
  };
  if (!sheet.nome || !sheet.ingredientes || !sheet.modoPreparo) throw new Error("Informe preparação, ingredientes e modo de preparo.");
  if (existing) Object.assign(existing, sheet); else currentData.technicalSheets.unshift(sheet);
  if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/fichasTecnicas/${sheet.id}`).set(sheet);
  selectedRows.fichasTecnicas = sheet.id;
  dashboardFilters.qualidade.aba = "fichas";
  closeOperationalModal();
  render();
  showToast(existing ? "Ficha técnica atualizada." : "Ficha técnica criada.");
}

async function saveWasteForm(form) {
  const data = new FormData(form);
  const existing = currentData.wasteRecords.find((item) => item.id === form.dataset.recordId);
  const unit = currentData.units.find((item) => item.id === data.get("unidadeId"));
  const production = Math.max(0, Number(data.get("producaoKg")) || 0);
  const clean = Math.max(0, Number(data.get("sobraLimpaKg")) || 0);
  const plate = Math.max(0, Number(data.get("restoKg")) || 0);
  if (!unit) throw new Error("Selecione uma unidade.");
  if (!production || clean + plate > production) throw new Error("O desperdício não pode superar a produção total.");
  const date = String(data.get("data") || dateIsoFromToday(0));
  const record = {
    ...(existing || {}), id: existing?.id || `desperdicio_${Date.now()}`,
    data: formatDatePt(date), dataIso: date, unidadeId: unit.id, unidadeNome: unit.nome,
    refeicao: String(data.get("refeicao") || "Almoço"), producaoKg: production,
    sobraLimpaKg: clean, restoKg: plate,
    refeicoesServidas: Math.max(1, Number(data.get("refeicoesServidas")) || 1),
    custoKg: Math.max(0, Number(data.get("custoKg")) || 0),
    motivo: String(data.get("motivo") || "").trim(), responsavel: currentAdminLabel(), atualizadoEm: Date.now()
  };
  Object.assign(record, wasteIndicators(record));
  if (existing) Object.assign(existing, record); else currentData.wasteRecords.unshift(record);
  if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/desperdicios/${record.id}`).set(record);
  selectedRows.desperdicios = record.id;
  dashboardFilters.qualidade.aba = "desperdicio";
  closeOperationalModal(); render(); showToast("Medição de desperdício salva.");
}

async function saveCostForm(form) {
  const data = new FormData(form);
  const existing = currentData.costRecords.find((item) => item.id === form.dataset.recordId);
  const unit = currentData.units.find((item) => item.id === data.get("unidadeId"));
  if (!unit) throw new Error("Selecione uma unidade.");
  const record = {
    ...(existing || {}), id: existing?.id || `custo_${Date.now()}`,
    competencia: String(data.get("competencia") || new Date().toISOString().slice(0, 7)),
    unidadeId: unit.id, unidadeNome: unit.nome,
    ingredientes: Math.max(0, Number(data.get("ingredientes")) || 0),
    maoObra: Math.max(0, Number(data.get("maoObra")) || 0),
    utilidades: Math.max(0, Number(data.get("utilidades")) || 0),
    outros: Math.max(0, Number(data.get("outros")) || 0),
    refeicoesServidas: Math.max(1, Number(data.get("refeicoesServidas")) || 1),
    status: String(data.get("status") || "Em apuração"), responsavel: currentAdminLabel(), atualizadoEm: Date.now()
  };
  Object.assign(record, costIndicators(record));
  if (existing) Object.assign(existing, record); else currentData.costRecords.unshift(record);
  if (!isDemoMode()) await firebase.database().ref(`dadosFinanceirosEmpresas/${currentEmpresaId}/apuracoesCusto/${record.id}`).set(record);
  selectedRows.apuracoesCusto = record.id;
  dashboardFilters.qualidade.aba = "custos";
  closeOperationalModal(); render(); showToast("Apuração de custo salva.");
}

async function saveAuditForm(form) {
  const data = new FormData(form);
  const existing = currentData.qualityAudits.find((item) => item.id === form.dataset.recordId);
  const unit = currentData.units.find((item) => item.id === data.get("unidadeId"));
  const evaluated = Math.max(1, Number(data.get("itensAvaliados")) || 1);
  const compliant = Math.max(0, Number(data.get("itensConformes")) || 0);
  const nonConformities = Math.max(0, Number(data.get("naoConformidades")) || 0);
  const critical = Math.max(0, Number(data.get("criticas")) || 0);
  if (!unit) throw new Error("Selecione uma unidade.");
  if (compliant > evaluated) throw new Error("Itens conformes não podem superar os avaliados.");
  if (critical > nonConformities) throw new Error("Ocorrências críticas não podem superar as não conformidades.");
  const date = String(data.get("data") || dateIsoFromToday(0));
  const record = {
    ...(existing || {}), id: existing?.id || `auditoria_${Date.now()}`,
    data: formatDatePt(date), dataIso: date, unidadeId: unit.id, unidadeNome: unit.nome,
    modelo: String(data.get("modelo") || "RDC 216 - Boas práticas"), auditor: String(data.get("auditor") || currentAdminLabel()).trim(),
    itensAvaliados: evaluated, itensConformes: compliant, naoConformidades: nonConformities, criticas: critical,
    planoAcao: String(data.get("planoAcao") || "").trim(), prazo: formatDatePt(String(data.get("prazo") || dateIsoFromToday(7))),
    prazoIso: String(data.get("prazo") || dateIsoFromToday(7)), status: String(data.get("status") || "Plano em andamento"), atualizadoEm: Date.now()
  };
  record.score = auditScore(record);
  if (existing) Object.assign(existing, record); else currentData.qualityAudits.unshift(record);
  if (!isDemoMode()) await firebase.database().ref(`dadosQualidadeEmpresas/${currentEmpresaId}/auditorias/${record.id}`).set(record);
  selectedRows.auditoriasQualidade = record.id;
  dashboardFilters.qualidade.aba = "auditorias";
  closeOperationalModal(); render(); showToast("Auditoria e plano de ação salvos.");
}

function editQualityRecord(type) {
  if (type === "ficha") return openQualityModal("ficha", currentData.technicalSheets.find((item) => item.id === selectedRows.fichasTecnicas) || currentData.technicalSheets[0]);
  if (type === "desperdicio") return openQualityModal("desperdicio", currentData.wasteRecords.find((item) => item.id === selectedRows.desperdicios) || currentData.wasteRecords[0]);
  if (type === "custo") return openQualityModal("custo", currentData.costRecords.find((item) => item.id === selectedRows.apuracoesCusto) || currentData.costRecords[0]);
  return openQualityModal("auditoria", currentData.qualityAudits.find((item) => item.id === selectedRows.auditoriasQualidade) || currentData.qualityAudits[0]);
}

async function concludeQualityPlan() {
  const audit = currentData.qualityAudits.find((item) => item.id === selectedRows.auditoriasQualidade) || currentData.qualityAudits[0];
  if (!audit) return;
  audit.status = "Concluída";
  audit.concluidaEm = Date.now();
  if (!isDemoMode()) await firebase.database().ref(`dadosQualidadeEmpresas/${currentEmpresaId}/auditorias/${audit.id}`).update({ status: audit.status, concluidaEm: audit.concluidaEm });
  render();
  showToast("Plano de ação concluído.");
}

function linkSelectedSheetToMenu() {
  const sheet = currentData.technicalSheets.find((item) => item.id === selectedRows.fichasTecnicas) || currentData.technicalSheets[0];
  const menu = selectedMenu() || currentData.menus[0];
  if (!sheet || !menu) return showToast("Cadastre uma ficha e um cardápio antes de criar o vínculo.");
  menu.fichaTecnicaId = sheet.id;
  menu.alergenicos = [...(sheet.alergenicos || [])];
  currentPage = "cardapios";
  window.location.hash = currentPage;
  render();
  root.querySelector("[data-menu-form]")?.scrollIntoView({ behavior: "smooth", block: "center" });
  showToast("Ficha vinculada. Salve o planejamento para sincronizar com o Firebase.");
}

async function createOCForInvoice() {
  const invoice = selectedInvoice();
  if (!invoice) return;
  openInvoiceModal(invoice);
  const ocInput = document.querySelector("[data-invoice-form] input[name='oc']");
  ocInput?.focus();
  ocInput?.scrollIntoView({ block: "center" });
  showToast("Informe a OC e confirme se a correção está OK.");
}

async function markInvoiceLaunched() {
  const invoice = selectedInvoice();
  if (!invoice) return;
  invoice.status = "Lançada";
  invoice.lancadaEm = Date.now();
  await saveInvoice(invoice);
  render();
  const ocPending = !invoice.oc || String(invoice.oc).toLowerCase() === "criar";
  showToast(ocPending ? "Nota lançada. A OC continua pendente." : "Nota marcada como lançada.");
}

async function generatePurchaseOrder() {
  const menu = currentPage === "producao" ? menuForProduction(selectedProductionPlan()) : selectedMenu();
  if (!menu?.unidadeId) { showToast("Selecione um cardápio com data e unidade para calcular compras."); return; }
  const date = dateIso(menu.dataIso || menu.data);
  const sourceWarning = demandSourceWarnings(date)[0];
  if (sourceWarning) { showToast(sourceWarning); return; }
  const supply = menuSupplyAnalysis(menu);
  if (!supply.length || supply.some(item => item.buy == null || !item.product || item.confidence === "Baixa")) {
    currentPage = "cardapios"; selectedRows.cardapios = menu.id; window.location.hash = currentPage; render();
    showToast("Revise os vínculos, per capita, saldos e validades em Necessidade e abastecimento antes de gerar compra."); return;
  }
  const needed = supply.filter(item => item.buy > 0);
  if (!needed.length) { showToast("A demanda está coberta pelo estoque utilizável e pelas entregas confirmadas."); return; }
  const id = `sugestao_${dateIso(menu.dataIso || menu.data)}_${menu.unidadeId}`;
  const existing = currentData.orders.find(item => item.id === id);
  if (existing) {
    currentPage = "pedidos"; selectedRows.pedidos = existing.pedido; window.location.hash = currentPage; render();
    showToast("A sugestão desta unidade e data já foi gerada. Revise o pedido existente para evitar duplicação."); return;
  }
  const order = {
    id, pedido: `SUG-${String(Date.now()).slice(-8)}`, unidadeId: menu.unidadeId,
    unidade: menu.unidadeNome || menu.unidadeId, unidadeNome: menu.unidadeNome || menu.unidadeId,
    fornecedor: "Revisar fornecedores", itens: needed.length, valor: "R$ 0,00",
    entrega: formatDatePt(dateIso(menu.dataIso || menu.data)), status: "Pendente",
    origem: "Demanda consolidada dos cardápios do dia menos estoque utilizável e entregas confirmadas. Requer revisão.",
    produtos: needed.map(item => ({ id: item.product.id, nome: item.name, quantidade: item.buy,
      unidade: item.unit, sugestao: item.explanation, confianca: item.confidence })),
    atualizadoEm: Date.now()
  };
  if (!isDemoMode()) await firebase.database().ref(`empresas/${currentEmpresaId}/pedidos/${id}`).set(order);
  currentData.orders.unshift(order); selectedRows.pedidos = order.pedido;
  currentPage = "pedidos"; window.location.hash = currentPage; render();
  showToast("Sugestão de compra salva para revisão, com as quantidades líquidas necessárias.");
}

async function togglePerCapitaStatus() {
  const rule = selectedPerCapita();
  if (!rule) return;
  rule.ativo = rule.ativo === false;
  rule.atualizadoEm = Date.now();
  if (currentEmpresaId !== "demo_empresa") {
    const key = rule.id || slugify(`${rule.grupo}_${rule.item}_${rule.preparo}`);
    await firebase.database().ref(`empresas/${currentEmpresaId}/perCapitas/${key}`).set(rule);
  }
  render();
  showToast(rule.ativo ? "Regra de per capita ativada." : "Regra de per capita desativada.");
}

async function editCurrentRecord() {
  if (currentPage === "cardapios") {
    root.querySelector("[data-menu-form]")?.scrollIntoView({ behavior: "smooth", block: "center" });
    root.querySelector("[data-menu-form] input[name='prato']")?.focus();
    showToast("Edite os campos do planejamento e salve as alterações.");
    return;
  }

  if (currentPage === "percapita") {
    const rule = selectedPerCapita();
    if (!rule) return;
    const value = window.prompt("Valor per capita", rule.valor || "0,150");
    if (value === null) return;
    rule.valor = value.trim() || rule.valor;
    rule.atualizadoEm = Date.now();
    if (currentEmpresaId !== "demo_empresa") {
      await firebase.database().ref(`empresas/${currentEmpresaId}/perCapitas/${rule.id || slugify(rule.item)}`).set(rule);
    }
    render();
    showToast("Per capita atualizado.");
    return;
  }

  if (currentPage === "producao") {
    const plan = selectedProductionPlan();
    if (plan && !plan.origemDemanda) openProductionPlanModal(plan);
    return;
  }

  if (currentPage === "pedidos") {
    const order = selectedOrder();
    if (order) openOrderModal(order);
    return;
  }

  if (currentPage === "entregas") {
    const delivery = selectedDelivery();
    if (delivery) openDeliveryModal(delivery);
    return;
  }

  if (currentPage === "notas") {
    const invoice = selectedInvoice();
    if (invoice) openInvoiceModal(invoice);
    return;
  }

  if (currentPage === "destinos") return editDestination();

  showToast("Edição rápida disponível para este painel.");
}

function createDemoItem(kind) {
  const stamp = String(Date.now()).slice(-4);
  if (kind === "usuario") {
    currentData.users.unshift(user(`Novo Usuário ${stamp}`, `novo${stamp}@empresa.com.br`, "Usuário comum", "Matriz", true, "Agora"));
    currentPage = "usuarios";
  } else if (kind === "unidade") {
    currentData.units.unshift({ id: `unidade_${stamp}`, nome: `Nova Unidade ${stamp}`, codigo: `UNIDADE${stamp}`, responsavel: "Sem responsável", usuarios: 0, status: "Ativa", cidade: "Cidade não informada", tipo: "Filial", atualizado: "Agora" });
    currentPage = "unidades";
  } else if (kind === "produto") {
    currentData.products.unshift({
      id: `produto_${stamp}`,
      nome: `Produto ${stamp}`,
      categoria: "Geral",
      unidade: "un",
      unidadeId: currentData.units[0]?.id || "matriz",
      unidadeNome: currentData.units[0]?.nome || "Matriz",
      estoque: "0 un",
      estoqueNumero: 0,
      minimo: "0",
      minimoNumero: 0,
      custo: "R$ 0,00",
      validade: "",
      fornecedor: "Não informado",
      responsavel: "Admin",
      atualizado: "Agora",
      status: "FALTANDO"
    });
    currentPage = "produtos";
  } else if (kind === "pedido") {
    currentData.orders.unshift({ pedido: `PED-2026-${stamp}`, fornecedor: "Fornecedor novo", unidade: "Matriz", itens: 1, valor: "R$ 0,00", entrega: "A definir", status: "Pendente" });
    currentPage = "pedidos";
  } else if (kind === "cardapio") {
    currentData.menus.unshift({ data: "A definir", turno: "Almoço", prato: "Novo prato", guarnicao: "-", salada: "-", status: "Rascunho" });
    currentPage = "cardapios";
  }
  window.location.hash = currentPage;
  render();
  showToast("Item criado no modo demo.");
}

function parseDelimitedRows(text) {
  const lines = String(text || "").replace(/^\uFEFF/, "").split(/\r?\n/).filter((line) => line.trim());
  if (lines.length < 2) throw new Error("O arquivo precisa ter cabeçalho e pelo menos uma linha de dados.");
  const delimiter = (lines[0].match(/;/g) || []).length >= (lines[0].match(/,/g) || []).length ? ";" : ",";
  const split = (line) => {
    const values = [];
    let value = "";
    let quoted = false;
    for (let index = 0; index < line.length; index += 1) {
      const char = line[index];
      if (char === '"' && line[index + 1] === '"') { value += '"'; index += 1; }
      else if (char === '"') quoted = !quoted;
      else if (char === delimiter && !quoted) { values.push(value.trim()); value = ""; }
      else value += char;
    }
    values.push(value.trim());
    return values;
  };
  const headers = split(lines.shift()).map((header) => slugify(header));
  return lines.map((line) => Object.fromEntries(headers.map((header, index) => [header, split(line)[index] || ""])));
}

function chooseCsvFile() {
  return new Promise((resolve, reject) => {
    const input = document.createElement("input");
    input.type = "file";
    input.accept = ".csv,text/csv,text/plain";
    input.addEventListener("change", async () => {
      try {
        const file = input.files?.[0];
        if (!file) return resolve(null);
        resolve(parseDelimitedRows(await file.text()));
      } catch (error) {
        reject(error);
      }
    }, { once: true });
    input.click();
  });
}

async function importOperationalCsv(kind) {
  const rows = await chooseCsvFile();
  if (!rows) return;
  const stamp = Date.now();
  const updates = {};
  if (kind === "produtos") {
    rows.forEach((row, index) => {
      if (!row.nome && !row.item) return;
      const id = `produto_${stamp}_${index}`;
      const unit = currentData.units.find((item) => item.id === row.unidadeid || slugify(item.nome) === slugify(row.unidade_nome));
      const measure = row.unidade_medida || row.un || row.medida || "un";
      const nome = row.nome || row.item;
      const quantidadeNumero = parseNumber(row.estoque || row.quantidade);
      const quantidadeMinima = parseNumber(row.minimo);
      const item = { id, nome, nomeIngrediente: nome, categoria: row.categoria || "Geral", unidade: measure, unidadeId: unit?.id || "", unidadeNome: unit?.nome || "Todas", estoqueNumero: quantidadeNumero, quantidadeNumero, minimoNumero: quantidadeMinima, quantidadeMinima, estoque: `${quantidadeNumero} ${measure}`, quantidade: `${quantidadeNumero} ${measure}`, minimo: String(quantidadeMinima), validade: row.validade || "", dataValidade: row.validade || "", fornecedor: row.fornecedor || "Não informado", atualizadoEm: stamp, timestampVerificacao: stamp, status: row.status || "DISPONIVEL" };
      currentData.products.unshift(item);
      updates[`empresas/${currentEmpresaId}/ingredientes/${id}`] = productFirebasePayload(item);
    });
  } else if (kind === "percapita") {
    rows.forEach((row, index) => {
      if (!row.item) return;
      const id = `percapita_${stamp}_${index}`;
      const item = { id, grupo: row.grupo || row.categoria || "Geral", item: row.item, preparo: row.preparo || "Integral", valor: row.valor || row.per_capita || row.percapita || "0,000", publico: row.publico || "Todos", ativo: !["false", "nao", "não", "inativo", "0"].includes(String(row.ativo).toLowerCase()), atualizadoEm: stamp };
      currentData.perCapitas.unshift(item);
      updates[`empresas/${currentEmpresaId}/perCapitas/${id}`] = item;
    });
  } else {
    rows.forEach((row, index) => {
      if (!row.data && !row.data_iso) return;
      const id = `producao_${stamp}_${index}`;
      const item = { id, data: row.data || formatDatePt(row.data_iso), dataIso: row.data_iso || row.data, tipoDia: row.tipo_dia || row.tipodia || "Dia útil", refeicao: row.refeicao || "Almoço", destino: row.destino || "A definir", publico: row.publico || "Colaborador local", modalidade: row.modalidade || "Local", quantidade: parseNumber(row.quantidade || row.qtd), marmitas: parseNumber(row.marmitas), granel: parseNumber(row.granel), responsavel: row.responsavel || "A definir", status: row.status || "Planejado", atualizadoEm: stamp };
      currentData.productionPlans.unshift(item);
      updates[`empresas/${currentEmpresaId}/producaoMapas/${id}`] = item;
    });
  }
  const count = Object.keys(updates).length;
  if (!count) throw new Error("Nenhuma linha válida foi encontrada. Confira os cabeçalhos do CSV.");
  if (!isDemoMode()) await firebase.database().ref().update(updates);
  render();
  showToast(`${count} registro(s) importado(s) com sucesso.`);
}

function filterPanel(input) {
  const panelElement = input.closest(".panel") || root;
  const term = input.value.trim().toLowerCase();
  panelElement.querySelectorAll("tbody tr").forEach((row) => {
    row.hidden = term && !row.textContent.toLowerCase().includes(term);
  });
}

function showToast(message) {
  let toast = document.querySelector(".dashboard-toast");
  if (!toast) {
    toast = document.createElement("div");
    toast.className = "dashboard-toast";
    document.body.appendChild(toast);
  }
  toast.textContent = message;
  toast.classList.add("visible");
  clearTimeout(showToast.timer);
  showToast.timer = setTimeout(() => toast.classList.remove("visible"), 2600);
}

function normalizeDestination(destination) {
  const normalized = {
    ...destination,
    id: destination.id || `destino_${String(Date.now()).slice(-4)}`,
    nome: destination.nome || "Destino",
    tipo: destination.tipo || "Transporte",
    responsavel: destination.responsavel || "A definir",
    distribuicao: destination.distribuicao || "Misto",
    ativo: destination.ativo !== false,
    observacao: destination.observacao || ""
  };
  return normalized;
}

async function saveDestination(destination) {
  const normalized = normalizeDestination(destination);
  const existingIndex = currentData.destinations.findIndex((item) => item.id === normalized.id);
  if (existingIndex >= 0) {
    currentData.destinations[existingIndex] = { ...currentData.destinations[existingIndex], ...normalized };
  } else {
    currentData.destinations.unshift(normalized);
  }

  if (currentEmpresaId !== "demo_empresa") {
    await firebase.database().ref(`empresas/${currentEmpresaId}/destinosProducao/${normalized.id}`).set({
      id: normalized.id,
      nome: normalized.nome,
      tipo: normalized.tipo,
      responsavel: normalized.responsavel,
      distribuicao: normalized.distribuicao,
      ativo: normalized.ativo,
      observacao: normalized.observacao,
      atualizadoEm: Date.now()
    });
  }

  selectedRows.destinos = normalized.id;
  return normalized;
}

async function toggleDestinationStatus() {
  const destination = currentData.destinations.find((item) => item.id === selectedRows.destinos) || currentData.destinations[0];
  if (!destination) return;
  destination.ativo = !destination.ativo;
  destination.responsavel = destination.responsavel || "A definir";
  await saveDestination(destination);
  render();
  showToast(destination.ativo ? "Destino ativado." : "Destino desativado.");
}

async function createDestination() {
  openDestinationModal();
}

async function editDestination() {
  const destination = currentData.destinations.find((item) => item.id === selectedRows.destinos) || currentData.destinations[0];
  if (!destination) return;
  openDestinationModal(destination);
}

async function saveDestinationForm(form) {
  const data = new FormData(form);
  const existing = currentData.destinations.find((item) => item.id === form.dataset.destinationId);
  const name = String(data.get("nome") || "").trim();
  if (!name) throw new Error("Informe o nome do destino.");
  const destination = normalizeDestination({
    ...(existing || {}),
    id: existing?.id || `destino_${Date.now()}`,
    nome: name,
    tipo: String(data.get("tipo") || "Transporte"),
    responsavel: String(data.get("responsavel") || "").trim() || "A definir",
    distribuicao: String(data.get("distribuicao") || "Misto"),
    ativo: data.get("ativo") === "on",
    observacao: String(data.get("observacao") || "").trim()
  });
  await saveDestination(destination);
  closeOperationalModal();
  render();
  showToast(existing ? "Destino atualizado." : "Destino criado e disponível no mapa.");
}

async function saveProductionPlanForm(form) {
  const data = new FormData(form);
  const existing = currentData.productionPlans.find((item) => item.id === form.dataset.planId);
  const destination = currentData.destinations.find((item) => item.id === data.get("destinoId"));
  if (!destination) throw new Error("Selecione um destino ativo.");
  const dataIso = String(data.get("dataIso") || "");
  const quantity = Number(data.get("quantidade"));
  const unit = currentData.units.find(item => item.id === data.get("unidadeId"));
  if (!unit || !OperationalPlanning.validDate(dataIso) || !Number.isSafeInteger(quantity) || quantity <= 0) throw new Error("Informe unidade, data e quantidade inteira positiva.");
  const plan = {
    ...(existing || {}),
    id: existing?.id || `producao_${Date.now()}`,
    unidadeId: unit.id,
    unidadeNome: unit.nome,
    data: formatDatePt(dataIso),
    dataIso,
    tipoDia: String(data.get("tipoDia") || "Dia útil"),
    refeicao: String(data.get("refeicao") || "Almoço"),
    destinoId: destination.id,
    destino: destination.nome,
    setorDemanda: String(data.get("setorDemanda") || "").trim(),
    adicionalAoCenso: data.get("adicionalAoCenso") === "on",
    publico: String(data.get("publico") || "Colaborador local"),
    modalidade: String(data.get("modalidade") || destination.tipo || "Transporte"),
    dieta: String(data.get("dieta") || "Geral"),
    quantidade: quantity,
    marmitas: Math.max(0, Number(data.get("marmitas")) || 0),
    granel: Math.max(0, Number(data.get("granel")) || 0),
    responsavel: String(data.get("responsavel") || "").trim() || destination.responsavel || "A definir",
    status: String(data.get("status") || "Planejado"),
    atualizadoEm: Date.now()
  };
  if (!isDemoMode()) {
    await firebase.database().ref(`empresas/${currentEmpresaId}/producaoMapas/${plan.id}`).set(plan);
  }
  const saved = currentData.productionPlans.find((item) => item.id === plan.id);
  if (saved) Object.assign(saved, plan);
  else currentData.productionPlans.unshift(plan);
  selectedRows.producao = plan.id;
  const dateChanged = dashboardFilters.destinos.data !== dataIso;
  dashboardFilters.destinos.refeicao = plan.refeicao;
  closeOperationalModal();
  if (dateChanged) await loadCensusDate(dataIso, "destinos");
  else render();
  showToast(existing ? "Atendimento atualizado e per capita recalculado." : "Atendimento adicionado ao mapa diário.");
}

async function saveSelectedUnitRules() {
  const unit = currentData.units.find((item) => item.id === selectedRows.unidades) || currentData.units[0];
  if (!unit) throw new Error("Selecione uma unidade.");
  const rules = normalizeUnitOperationalRules(unit.operationalRules || {});
  const fields = Array.from(document.querySelectorAll("[data-unit-rule]"));
  if (!fields.length) throw new Error("Abra a área Regras por unidade para editar os horários.");
  fields.forEach((field) => {
    if (!/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(field.value)) throw new Error(`Informe um horário válido em ${field.closest("label")?.innerText || "todos os campos"}.`);
    setNestedValue(rules, field.dataset.unitRule, field.value);
  });
  if (!isDemoMode()) {
    await firebase.database().ref(`empresas/${currentEmpresaId}/unidades/${unit.id}/regrasOperacionais`).set({
      ...rules,
      atualizadoEm: Date.now(),
      atualizadoPor: currentAuthUser()?.uid || "admin_web"
    });
  }
  unit.operationalRules = rules;
  await logUserAudit("REGRAS_UNIDADE_EDITADAS", { id: unit.id, name: unit.nome }, `Horários operacionais atualizados para ${unit.nome}`);
  render();
  showToast(`Regras de ${unit.nome} salvas.`);
}

function mealRequestProtocol() {
  const date = new Date();
  const stamp = `${String(date.getDate()).padStart(2, "0")}${String(date.getMonth() + 1).padStart(2, "0")}`;
  const sequence = String((currentData.mealRequests || []).length + 1).padStart(3, "0");
  return `SR-${stamp}-${sequence}`;
}

async function saveMealRequestForm(form) {
  const data = new FormData(form);
  const unit = currentData.units.find((item) => item.id === data.get("unidadeId"));
  const config = currentData.mealRequestConfig || defaultMealRequestConfig();
  const sectorId = String(data.get("setorId") || "");
  const sector = config.setores?.[sectorId] || { nome: sectorId.replaceAll("_", " ") };
  const hasCompanion = data.get("acompanhante") === "on";
  const companionName = String(data.get("acompanhanteNome") || "").trim();
  if (hasCompanion && !companionName) throw new Error("Informe o nome completo do acompanhante.");
  const now = Date.now();
  const initialStatus = config.exigirAprovacaoClinica ? "PENDENTE_APROVACAO" : "APROVADA";
  const ref = isDemoMode() ? null : firebase.database().ref(`solicitacoesRefeicaoEmpresas/${currentEmpresaId}`).push();
  const id = ref?.key || `solicitacao_${now}`;
  const request = {
    id,
    protocolo: mealRequestProtocol(),
    empresaId: currentEmpresaId,
    unidadeId: unit?.id || String(data.get("unidadeId") || ""),
    unidadeNome: unit?.nome || "Unidade",
    setorId: sectorId,
    setorNome: sector.nome || sectorId,
    plantao: String(data.get("plantao") || "Não informado"),
    refeicao: String(data.get("refeicao") || "Almoço"),
    dataServico: String(data.get("dataServico") || dateIsoFromToday(0)),
    beneficiarioNome: String(data.get("beneficiarioNome") || "").trim(),
    beneficiarioIdade: Number(data.get("beneficiarioIdade") || 0),
    localTipo: String(data.get("localTipo") || "Local"),
    local: String(data.get("local") || "").trim(),
    dieta: String(data.get("dieta") || "Geral"),
    observacao: String(data.get("observacao") || "").trim(),
    acompanhante: hasCompanion,
    acompanhanteNome: hasCompanion ? companionName : "",
    acompanhanteIdade: hasCompanion ? Number(data.get("acompanhanteIdade") || 0) : 0,
    quantidadeRefeicoes: hasCompanion ? 2 : 1,
    aprovacaoObrigatoria: config.exigirAprovacaoClinica,
    status: initialStatus,
    criadoPor: currentAuthUser()?.uid || "demo_admin",
    criadoPorNome: currentAdminLabel(),
    criadoEm: now,
    atualizadoEm: now
  };
  if (!config.exigirAprovacaoClinica) {
    request.aprovadoPor = currentAuthUser()?.uid || "sistema";
    request.aprovadoPorNome = "Liberação automática";
    request.aprovadoEm = now;
  }
  if (ref) {
    await ref.set(request);
  }
  currentData.mealRequests = [request, ...(currentData.mealRequests || [])];
  selectedRows.solicitacoes = id;
  closeOperationalModal();
  await logUserAudit("SOLICITACAO_REFEICAO_CRIADA", { id, name: request.protocolo }, `Solicitação criada para ${request.setorNome}, sem expor dados clínicos no histórico geral`);
  render();
  showToast(config.exigirAprovacaoClinica ? "Solicitação enviada para aprovação clínica." : "Solicitação aprovada e adicionada à demanda.");
}

async function saveMealRequestConfig(form) {
  const data = new FormData(form);
  const sectors = Object.fromEntries([...form.querySelectorAll("[data-meal-sector-id]")].map((field) => [
    field.dataset.mealSectorId,
    { nome: field.dataset.mealSectorName, criar: field.checked,
      ativo: field.checked || field.dataset.mealSectorActive !== "false" }
  ]));
  const newName = String(data.get("novoSetor") || "").trim();
  if (newName) {
    const id = normalizedSlug(newName);
    if (!id || newName.length > 80) throw new Error("Informe um nome válido para o setor.");
    if (Object.hasOwn(sectors, id)) throw new Error("Esse setor já está na lista. Marque a opção para habilitá-lo.");
    sectors[id] = { nome: newName, criar: true, ativo: true };
  }
  const config = defaultMealRequestConfig({
    ativo: data.get("ativo") === "on",
    exigirAprovacaoClinica: data.get("exigirAprovacaoClinica") === "on",
    dietas: currentData.mealRequestConfig?.dietas,
    setores: sectors
  });
  if (!isDemoMode()) {
    await firebase.database().ref(`empresas/${currentEmpresaId}/configuracoes/solicitacoesRefeicao`).set({
      ...config,
      atualizadoEm: Date.now(),
      atualizadoPor: currentAuthUser()?.uid || "admin_web"
    });
  }
  currentData.mealRequestConfig = config;
  closeOperationalModal();
  await logUserAudit("SOLICITACOES_REFEICAO_CONFIGURADAS", { id: currentEmpresaId, name: currentData.company }, "Setores habilitados para abrir solicitações foram atualizados");
  render();
  showToast("Configuração de solicitações salva.");
}

async function updateMealRequestStatus(nextStatus) {
  const request = (currentData.mealRequests || []).find((item) => item.id === selectedRows.solicitacoes);
  if (!request || !mealRequestStatuses[nextStatus]) return;
  const meta = mealRequestStatusMeta(nextStatus);
  if (!window.confirm(`${meta.label}: ${request.protocolo || request.id}?`)) return;
  const now = Date.now();
  const updates = { status: nextStatus, atualizadoEm: now, atualizadoPor: currentAuthUser()?.uid || "demo_admin" };
  if (nextStatus === "APROVADA") Object.assign(updates, { aprovadoPor: currentAuthUser()?.uid || "demo_admin", aprovadoPorNome: currentAdminLabel(), aprovadoEm: now });
  if (nextStatus === "RECUSADA" || nextStatus === "CANCELADA") {
    const reason = window.prompt("Motivo", nextStatus === "RECUSADA" ? "Solicitação clínica não autorizada" : "Atendimento cancelado");
    if (reason === null) return;
    Object.assign(updates, { canceladoPor: currentAuthUser()?.uid || "demo_admin", canceladoPorNome: currentAdminLabel(), canceladoEm: now, motivoCancelamento: reason.trim() });
  }
  if (nextStatus === "EM_PREPARO") Object.assign(updates, { atendidoPor: currentAuthUser()?.uid || "demo_admin", atendidoPorNome: currentAdminLabel(), atendimentoEm: now });
  if (nextStatus === "SERVIDA") Object.assign(updates, { servidoPor: currentAuthUser()?.uid || "demo_admin", servidoPorNome: currentAdminLabel(), servidoEm: now });
  if (!isDemoMode()) {
    const base = firebase.database().ref(`solicitacoesRefeicaoEmpresas/${currentEmpresaId}/${request.id}`);
    const history = base.child("historico").push();
    await base.update({
      ...updates,
      [`historico/${history.key}`]: {
        status: nextStatus, responsavelUid: updates.atualizadoPor, responsavelNome: currentAdminLabel(), criadoEm: now
      }
    });
  }
  Object.assign(request, updates);
  await logUserAudit("SOLICITACAO_REFEICAO_STATUS", { id: request.id, name: request.protocolo }, `Status operacional alterado para ${meta.label}`);
  render();
  showToast(`Solicitação marcada como ${meta.label.toLowerCase()}.`);
}

async function handleAction(action, actionButton) {
  if (!action) return;
  if (!pageAllowed(currentPage) && !['dashboard-refresh','recarregar-dados'].includes(action)) {
    return showToast("Seu perfil não tem permissão para esta ação.");
  }
  if (action === "dashboard-refresh") {
    const userAuth = typeof firebase !== "undefined" ? firebase.auth?.().currentUser : null;
    if (userAuth) return loadFirebaseData(userAuth);
    render();
    return showToast("Indicadores recalculados com os dados de demonstração.");
  }
  if (action === "dashboard-novo-cardapio") {
    currentPage = "cardapios";
    window.location.hash = currentPage;
    render();
    return createMenuDraft();
  }
  if (action === "dashboard-nova-producao") {
    currentPage = "producao";
    window.location.hash = currentPage;
    render();
    return openProductionPlanModal();
  }
  if (action === "dashboard-nova-entrega") {
    currentPage = "entregas";
    window.location.hash = currentPage;
    render();
    return openDeliveryModal();
  }
  if (action === "dashboard-nova-nota") {
    currentPage = "notas";
    window.location.hash = currentPage;
    render();
    return openInvoiceModal();
  }
  if (action === "recarregar-dados") {
    const userAuth = firebase.auth().currentUser;
    return userAuth ? loadFirebaseData(userAuth) : showToast("Faça login novamente para carregar os dados.");
  }
  if (action === "atualizar-censo") return refreshCensusDate(dashboardFilters.censo.data);
  if (action === "ver-demanda-censo" && pageAllowed("censo") && pageAllowed("destinos")) {
    const { data, refeicao } = dashboardFilters.censo;
    const needsReload = dashboardFilters.destinos.data !== data;
    dashboardFilters.destinos.data = data;
    if (refeicao !== "todas") dashboardFilters.destinos.refeicao = refeicao;
    currentPage = "destinos";
    window.location.hash = currentPage;
    render();
    if (needsReload && !isDemoMode()) await loadCensusDate(data, "destinos");
    return;
  }
  if (action === "abrir-extra-censo") {
    const item = censusMealExtras().find((record) => record.id === actionButton?.dataset.id);
    if (!item) return;
    selectedRows.solicitacoes = item.id;
    dashboardFilters.solicitacoes = { unidade: "todas", status: "todos", refeicao: "todas", busca: "" };
    currentPage = "solicitacoes";
    window.location.hash = currentPage;
    render();
    return;
  }
  if (action === "fonte-censo") return openCensusIntegration();
  if (action === "mapear-censo") return openCensusMapping();
  if (action === "configurar-censo") {
    closeOperationalModal();
    selectedRows.integracoes = "Censo alimentar";
    currentPage = "integracoes";
    window.location.hash = currentPage;
    render();
    return;
  }
  if (action === "copiar-codigo") return copyText(selectedUnit()?.codigo || currentData.activationCode, "Código");
  if (action === "copiar-webhook") return copyText("https://api.menugestor.com.br/integracoes/stripe/webhook", "Webhook");
  if (action === "baixar-pdf" || action === "ver-fatura") return printCurrentPage();
  if (action === "exportar") return exportCurrentPage("csv");
  if (action === "exportar-relatorio") return exportCustomReport();
  if (action === "imprimir-relatorio") return printCustomReport();
  if (action === "limpar-filtros") return clearCurrentFilters();
  if (action === "limpar-filtros-usuarios") return clearCurrentFilters();
  if (action === "salvar-alteracoes") return saveCompanySettings();
  if (action === "salvar") return currentPage === "configuracoes" ? saveCompanySettings() : showToast("Configuração salva no modo demo.");
  if (action === "gerar-backup") return generateCompanyBackup();
  if (action === "config-redefinir-senha") return resetCurrentAdminPassword();
  if (action === "bloquear-unidade") return updateUnitStatus(selectedUnit()?.id);
  if (action === "ver-usuarios") {
    currentPage = "usuarios";
    window.location.hash = currentPage;
    render();
    return;
  }
  if (action === "aprovar") return approveOrder("Aprovado");
  if (action === "reprovar") return approveOrder("Reprovado");
  if (action === "exportar-analise") return exportCurrentPage("csv");
  if (action === "gerar-relatorio" && currentPage === "relatorios") {
    render();
    return showToast(`Prévia atualizada com ${buildCustomReport().records.length} registro(s).`);
  }
  if (action === "publicar") return publishMenu();
  if (action === "salvar-cardapio") return saveMenuPlan();
  if (action === "aplicar-rotativo") return applyRotatingMenu();
  if (action === "novo-cardapio") return createMenuDraft();
  if (action === "nova-rotacao") return openRotationModal();
  if (action === "duplicar") return duplicateMenu();
  if (action === "entrada") return openStockMovement("entrada");
  if (action === "saida") return openStockMovement("saida");
  if (action === "testar-conexao") return testSelectedConnection();
  if (action === "atualizar-pagamento" || action === "alterar-plano") return showToast("Pagamento indisponível até a configuração final do Stripe.");
  if (action === "redefinir-senha") return sendPasswordReset();
  if (action === "bloquear-usuario") return updateUserStatus(selectedRows.usuarios, true);
  if (action === "reativar-usuario") return updateUserStatus(selectedRows.usuarios, false);
  if (action === "cancelar-exclusao") return cancelSelectedUserDeletion();
  if (action === "excluir-usuario") return deleteSelectedUser();
  if (action === "novo-funcionario") return openEmployeeModal();
  if (action === "editar-funcionario") return openEmployeeModal(currentData.users.find((item) => item.id === selectedRows.usuarios) || currentData.users[0]);
  if (action === "exportar-usuarios") return exportRowsAsCsv("equipe", currentData.users);
  if (action === "exportar-atividades") return exportRowsAsCsv("atividades-usuarios", getUserActivity());
  if (action === "enviar-mensagem") return showToast("Mensagem preparada para integração WhatsApp/e-mail.");
  if (action === "ver-historico") return exportCurrentPage("json");
  if (action === "gerar-compra") return generatePurchaseOrder();
  if (action === "marcar-entregue") return markDeliveryDelivered();
  if (action === "registrar-parcial") return registerPartialDelivery();
  if (action === "enviar-ao-estoque") return sendDeliveryToStock();
  if (action === "novo-pedido") return openOrderModal();
  if (action === "nova-conferencia") return openDeliveryModal();
  if (action === "adicionar-item") return openOrderModal(selectedOrder());
  if (action === "criar-oc") return createOCForInvoice();
  if (action === "marcar-lancada") return markInvoiceLaunched();
  if (action === "nova-nota") return openInvoiceModal();
  if (action === "importar-xml") return importInvoiceXml();
  if (action === "nova-ficha") return openQualityModal("ficha");
  if (action === "registrar-desperdicio") return openQualityModal("desperdicio");
  if (action === "nova-apuracao") return openQualityModal("custo");
  if (action === "nova-auditoria") return openQualityModal("auditoria");
  if (action === "editar-ficha") return editQualityRecord("ficha");
  if (action === "editar-medicao") return editQualityRecord("desperdicio");
  if (action === "editar-apuracao") return editQualityRecord("custo");
  if (action === "editar-auditoria") return editQualityRecord("auditoria");
  if (action === "vincular-ao-cardapio") return linkSelectedSheetToMenu();
  if (action === "concluir-plano") return concludeQualityPlan();
  if (action === "desativar") return currentPage === "percapita" ? togglePerCapitaStatus() : toggleDestinationStatus();
  if (action === "ativar") return currentPage === "percapita" ? togglePerCapitaStatus() : toggleDestinationStatus();
  if (action === "novo-destino") return createDestination();
  if (action === "novo-atendimento") return openProductionPlanModal();
  if (action === "novo-mapa") return openProductionPlanModal();
  if (action === "novo-produto") return openCatalogModal("produto");
  if (action === "novo-percapita") return openCatalogModal("percapita");
  if (action === "nova-unidade") return openCatalogModal("unidade");
  if (action === "importar-produtos") return importOperationalCsv("produtos");
  if (action === "importar-producao") return importOperationalCsv("producao");
  if (action === "importar-percapita") return importOperationalCsv("percapita");
  if (action === "editar") return editCurrentRecord();
  if (action === "novo-usuario") return createUserFromPrompt();
  if (action === "salvar-permissoes") return saveUserPermissions();
  if (action === "salvar-permissoes-drawer") return saveUserDrawerPermissions();
  if (action === "restaurar-permissoes-cargo") return restoreRolePermissions();
  if (action === "salvar-regras-unidade") return saveSelectedUnitRules();
  if (action === "nova-solicitacao-refeicao") return openMealRequestModal();
  if (action === "configurar-solicitacoes") return openMealRequestConfigModal();
  if (action === "editar-pedido") return editCurrentRecord();
  if (action === "configurar") return showToast("Abra as credenciais da integração no servidor; elas não devem ser digitadas no navegador.");
  if (action === "agendar-envio") return showToast("Agendamento exige um serviço de e-mail no servidor e ainda está indisponível.");
  showToast("Esta ação ainda não está disponível.");
}

function setAuthUi(userAuth) {
  loginForm?.classList.toggle("hidden", Boolean(userAuth));
  logoutButton?.classList.toggle("hidden", !userAuth);
  const label = userAuth?.email ? userAuth.email.split("@")[0] : "Administrador";
  adminName.textContent = label;
  adminAvatar.textContent = initials(label);
}

sideNav.addEventListener("click", (event) => {
  const link = event.target.closest("a[data-page]");
  if (!link) return;
  currentPage = link.dataset.page;
  window.location.hash = currentPage;
  render();
  window.scrollTo({ top: 0, behavior: "auto" });
});

document.addEventListener("click", async (event) => {
  const verificationButton = event.target.closest("[data-email-verification]");
  if (verificationButton) {
    const user = currentAuthUser();
    if (!user) return;
    const feedback = root.querySelector("[data-email-verification-message]");
    verificationButton.disabled = true;
    try {
      if (verificationButton.dataset.emailVerification === "send") {
        await user.sendEmailVerification();
        feedback.textContent = "Link enviado. Confira sua caixa de entrada e o spam.";
      } else {
        await user.reload();
        if (currentAuthUser()?.uid !== user.uid) return;
        if (!currentAuthUser().emailVerified) {
          feedback.textContent = "O e-mail ainda consta como pendente. Abra o link e tente novamente.";
          return;
        }
        await currentAuthUser().getIdToken(true);
        window.location.reload();
      }
    } catch {
      feedback.textContent = "Não foi possível concluir agora. Aguarde um instante e tente novamente.";
    } finally {
      verificationButton.disabled = false;
    }
    return;
  }
  const settingsTabButton = event.target.closest("[data-settings-tab]");
  if (settingsTabButton) {
    settingsTab = settingsTabButton.dataset.settingsTab || "empresa";
    render();
    return;
  }

  const usersViewButton = event.target.closest("[data-users-view]");
  if (usersViewButton) {
    dashboardFilters.usuarios.aba = usersViewButton.dataset.usersView || "equipe";
    userDetailsOpen = false;
    userDetailsClosed = false;
    render();
    return;
  }

  const unitRulesButton = event.target.closest("[data-unit-rules-id]");
  if (unitRulesButton) {
    selectedRows.unidades = unitRulesButton.dataset.unitRulesId;
    render();
    return;
  }

  if (event.target.closest("[data-close-user-details]")) {
    userDetailsOpen = false;
    userDetailsClosed = true;
    document.body.classList.remove("user-details-open");
    document.body.classList.add("user-details-closed");
    return;
  }

  if (event.target.closest("[data-close-employee]")) {
    closeEmployeeModal();
    return;
  }

  if (event.target.matches("[data-employee-modal]")) {
    closeEmployeeModal();
    return;
  }

  if (event.target.closest("[data-close-operational]") || event.target.matches("[data-operational-modal]")) {
    if (!document.querySelector("[data-stock-movement-form][data-pending]")) closeOperationalModal();
    return;
  }

  const stockDrawer = event.target.closest("[data-stock-drawer]");
  if (stockDrawer) {
    openStockDrawer(stockDrawer.dataset.stockDrawer, stockDrawer);
    return;
  }

  const editProductionPlan = event.target.closest("[data-edit-production-plan]");
  if (editProductionPlan) {
    const plan = currentData.productionPlans.find((item) => item.id === editProductionPlan.dataset.editProductionPlan);
    if (plan) {
      selectedRows.producao = plan.id;
      openProductionPlanModal(plan);
    }
    return;
  }

  const editOrderButton = event.target.closest("[data-edit-order]");
  if (editOrderButton) {
    const order = currentData.orders.find((item) => item.pedido === editOrderButton.dataset.editOrder || item.id === editOrderButton.dataset.editOrder);
    if (order) {
      selectedRows.pedidos = order.pedido || order.id;
      openOrderModal(order);
    }
    return;
  }

  const applyRotationButton = event.target.closest("[data-apply-rotation]");
  if (applyRotationButton) {
    const rotation = currentData.rotatingMenus.find((item, index) => (item.id || `rotativo_${index}`) === applyRotationButton.dataset.applyRotation);
    if (rotation) {
      selectedRows.cardapioRotativo = rotation.id || applyRotationButton.dataset.applyRotation;
      applyRotatingMenu(rotation);
    }
    return;
  }

  const editRotationButton = event.target.closest("[data-edit-rotation]");
  if (editRotationButton) {
    const rotation = currentData.rotatingMenus.find((item, index) => (item.id || `rotativo_${index}`) === editRotationButton.dataset.editRotation);
    if (rotation) {
      selectedRows.cardapioRotativo = rotation.id || editRotationButton.dataset.editRotation;
      openRotationModal(rotation);
    }
    return;
  }

  const selectUserButton = event.target.closest("[data-select-user]");
  if (selectUserButton) {
    selectedRows.usuarios = selectUserButton.dataset.selectUser;
    userDetailsOpen = true;
    userDetailsClosed = false;
    render();
    return;
  }
  const userRow = event.target.closest("[data-user-row]");
  if (userRow && !event.target.closest("button, a, input, select")) {
    selectedRows.usuarios = userRow.dataset.userRow;
    userDetailsOpen = true;
    userDetailsClosed = false;
    render();
    return;
  }
  const userPageButton = event.target.closest("[data-user-page]");
  if (userPageButton && !userPageButton.disabled) {
    dashboardFilters.usuarios.pagina = Number(userPageButton.dataset.userPage || 1);
    render();
    return;
  }
  const row = event.target.closest("[data-row-type][data-row-id]");
  if (row?.dataset.rowType === "produtos") {
    openStockDrawer("item", row.querySelector("[data-stock-drawer]"));
    return;
  }
  if (row && !event.target.closest("button, a, input, select")) {
    selectedRows[row.dataset.rowType] = row.dataset.rowId;
    render();
    return;
  }

  const dashboardUnitButton = event.target.closest("[data-open-unit]");
  if (dashboardUnitButton) {
    selectedRows.unidades = dashboardUnitButton.dataset.openUnit;
    currentPage = "unidades";
    window.location.hash = currentPage;
    render();
    window.scrollTo({ top: 0, behavior: "auto" });
    return;
  }

  const pageButton = event.target.closest("[data-page-link]");
  if (pageButton) {
    currentPage = pageButton.dataset.pageLink;
    window.location.hash = currentPage;
    render();
    window.scrollTo({ top: 0, behavior: "auto" });
    return;
  }

  const analyticsUnit = event.target.closest("[data-analytics-unit]");
  if (analyticsUnit) {
    dashboardFilters.analises.unidade = analyticsUnit.dataset.analyticsUnit;
    render();
    showToast("Análises filtradas pela unidade selecionada.");
    return;
  }

  const qualityOpen = event.target.closest("[data-quality-open]");
  if (qualityOpen) {
    const targetTab = qualityOpen.dataset.qualityOpen;
    const selectionMap = { fichas: "fichasTecnicas", desperdicio: "desperdicios", custos: "apuracoesCusto", auditorias: "auditoriasQualidade" };
    dashboardFilters.qualidade.aba = targetTab;
    if (selectionMap[targetTab] && qualityOpen.dataset.recordId) selectedRows[selectionMap[targetTab]] = qualityOpen.dataset.recordId;
    render();
    return;
  }

  const reportTemplate = event.target.closest("[data-report-template]");
  if (reportTemplate) {
    const template = reportTemplate.dataset.reportTemplate;
    const next = { ...dashboardFilters.relatorios, busca: "", unidade: "todas" };
    if (template === "estoque-critico") Object.assign(next, { tipo: "estoque", periodo: "todos", status: "alertas" });
    if (template === "comentarios") Object.assign(next, { tipo: "avaliacoes", periodo: "30", status: "todos" });
    if (template === "entregas-atrasadas") Object.assign(next, { tipo: "entregas", periodo: "90", status: slugify("Atrasado") });
    if (template === "notas-pendentes") Object.assign(next, { tipo: "notas", periodo: "90", status: slugify("Pendente OC") });
    dashboardFilters.relatorios = next;
    render();
    showToast("Modelo aplicado à prévia.");
    return;
  }

  const tabFilter = event.target.closest("button[data-filter-page][data-filter-key][data-filter-value]");
  if (tabFilter) {
    const page = tabFilter.dataset.filterPage;
    dashboardFilters[page] = dashboardFilters[page] || {};
    dashboardFilters[page][tabFilter.dataset.filterKey] = tabFilter.dataset.filterValue;
    render();
    return;
  }

  const statusButton = event.target.closest(".user-status");
  if (statusButton) {
    statusButton.disabled = true;
    try {
      await updateUserStatus(statusButton.dataset.uid, statusButton.dataset.active === "true");
    } finally {
      statusButton.disabled = false;
    }
    return;
  }

  const mealRequestStatusButton = event.target.closest("[data-meal-request-status]");
  if (mealRequestStatusButton) {
    mealRequestStatusButton.disabled = true;
    try {
      await updateMealRequestStatus(mealRequestStatusButton.dataset.mealRequestStatus);
    } catch (error) {
      showToast(error?.message || "Não foi possível confirmar o status do pedido.");
    } finally {
      mealRequestStatusButton.disabled = false;
    }
    return;
  }

  const censusPilotButton = event.target.closest("[data-census-pilot][data-census-id]");
  if (censusPilotButton) {
    censusPilotButton.disabled = true;
    try {
      await updateCensusPilot(censusPilotButton.dataset.censusId, censusPilotButton.dataset.censusPilot);
    } finally {
      censusPilotButton.disabled = false;
    }
    return;
  }

  const censusStatusButton = event.target.closest("[data-census-status][data-census-id]");
  if (censusStatusButton) {
    censusStatusButton.disabled = true;
    try {
      await updateCensusStatus(censusStatusButton.dataset.censusId, censusStatusButton.dataset.censusStatus);
    } catch (error) {
      showToast(error.message || "Não foi possível registrar o atendimento.");
    } finally {
      censusStatusButton.disabled = false;
    }
    return;
  }

  const switchButton = event.target.closest(".switch");
  if (switchButton) {
    switchButton.classList.toggle("on");
    showToast("Preferência atualizada.");
    return;
  }

  const actionButton = event.target.closest("button");
  if (actionButton && !actionButton.closest("#dashboardLogin, [data-stock-filter-form], [data-stock-movement-form], [data-employee-form], [data-destination-form], [data-production-plan-form], [data-catalog-form], [data-invoice-form], [data-order-form], [data-delivery-form], [data-rotation-form], [data-technical-sheet-form], [data-waste-form], [data-cost-form], [data-audit-form], [data-meal-request-form], [data-meal-request-config-form]") && actionButton.id !== "mobileMenu") {
    const rawAction = actionButton.dataset.action || actionName(actionButton.textContent.replace("+", "").trim());
    actionButton.disabled = true;
    try {
      if ([
        "novo-funcionario",
        "editar-funcionario",
        "excluir-usuario",
        "cancelar-exclusao",
        "bloquear-usuario",
        "reativar-usuario",
        "redefinir-senha",
        "salvar-permissoes",
        "salvar-permissoes-drawer",
        "exportar-usuarios",
        "exportar-atividades",
        "limpar-filtros-usuarios",
        "novo-destino",
        "novo-atendimento",
        "novo-mapa",
        "novo-produto",
        "novo-percapita",
        "nova-unidade",
        "importar-produtos",
        "importar-producao",
        "importar-percapita",
        "nova-nota",
        "importar-xml",
        "novo-pedido",
        "nova-conferencia",
        "adicionar-item",
        "novo-cardapio",
        "nova-rotacao",
        "nova-ficha",
        "registrar-desperdicio",
        "nova-apuracao",
        "nova-auditoria",
        "editar-ficha",
        "editar-medicao",
        "editar-apuracao",
        "editar-auditoria",
        "vincular-ao-cardapio",
        "concluir-plano",
        "nova-solicitacao-refeicao",
        "configurar-solicitacoes",
      ].includes(rawAction)) {
        await handleAction(rawAction, actionButton);
      } else if (rawAction === "novo-usuario") {
        await createUserFromPrompt();
      } else if (rawAction.startsWith("novo-") && isDemoMode()) {
        const kind = rawAction.replace("novo-", "").replace("cardapio", "cardapio");
        createDemoItem(kind);
      } else if (rawAction.startsWith("novo-")) {
        showToast("Use o formulário específico desta tela para criar um registro real.");
      } else if (rawAction.startsWith("nova-")) {
        showToast("Ação criada no modo demo.");
      } else if (rawAction === "gerar-relatorio" && currentPage !== "relatorios") {
        currentPage = "relatorios";
        window.location.hash = currentPage;
        render();
      } else {
        await handleAction(rawAction, actionButton);
      }
    } catch (error) {
      showToast(error?.message || "Não foi possível concluir esta ação.");
    } finally {
      actionButton.disabled = false;
    }
    return;
  }

  if (event.target.closest("#mobileMenu")) {
    document.body.classList.toggle("menu-open");
  }
});

document.addEventListener("submit", async (event) => {
  const stockFilters = event.target.closest("[data-stock-filter-form]");
  if (stockFilters) {
    event.preventDefault();
    if (currentPage !== "produtos" || !pageAllowed("produtos")) return closeOperationalModal();
    const fields = new FormData(stockFilters);
    for (const name of ["unidade", "categoria", "status"]) {
      dashboardFilters.produtos[name] = fields.get(name);
    }
    closeOperationalModal();
    render();
    root.querySelector('[data-stock-drawer="filters"]')?.focus();
    return;
  }

  const stockForm = event.target.closest("[data-stock-movement-form]");
  if (stockForm) {
    event.preventDefault();
    if (stockForm.dataset.pending) return;
    stockForm.dataset.pending = "true";
    const feedback = stockForm.querySelector("[data-stock-feedback]");
    const controls = stockForm.closest("[data-operational-modal]").querySelectorAll("button");
    controls.forEach((button) => { button.disabled = true; });
    feedback.textContent = "Aguardando confirmação do Firebase…";
    try {
      await saveStockMovement(stockForm);
    } catch (error) {
      feedback.textContent = error?.message || "O Firebase não confirmou a movimentação.";
    } finally {
      controls.forEach((button) => { button.disabled = false; });
      delete stockForm.dataset.pending;
    }
    return;
  }
  const employeeForm = event.target.closest("[data-employee-form]");
  const destinationForm = event.target.closest("[data-destination-form]");
  const productionPlanForm = event.target.closest("[data-production-plan-form]");
  const catalogForm = event.target.closest("[data-catalog-form]");
  const invoiceForm = event.target.closest("[data-invoice-form]");
  const orderForm = event.target.closest("[data-order-form]");
  const deliveryForm = event.target.closest("[data-delivery-form]");
  const rotationForm = event.target.closest("[data-rotation-form]");
  const technicalSheetForm = event.target.closest("[data-technical-sheet-form]");
  const wasteForm = event.target.closest("[data-waste-form]");
  const costForm = event.target.closest("[data-cost-form]");
  const auditForm = event.target.closest("[data-audit-form]");
  const mealRequestForm = event.target.closest("[data-meal-request-form]");
  const mealRequestConfigForm = event.target.closest("[data-meal-request-config-form]");
  const form = employeeForm || destinationForm || productionPlanForm || catalogForm || invoiceForm || orderForm || deliveryForm || rotationForm || technicalSheetForm || wasteForm || costForm || auditForm || mealRequestForm || mealRequestConfigForm;
  if (!form) return;
  event.preventDefault();
  const submit = form.querySelector("button[type='submit']");
  submit.disabled = true;
  try {
    if (employeeForm) await saveEmployeeForm(employeeForm);
    else if (destinationForm) await saveDestinationForm(destinationForm);
    else if (productionPlanForm) await saveProductionPlanForm(productionPlanForm);
    else if (catalogForm) await saveCatalogForm(catalogForm);
    else if (invoiceForm) await saveInvoiceForm(invoiceForm);
    else if (orderForm) await saveOrderForm(orderForm);
    else if (deliveryForm) await saveDeliveryForm(deliveryForm);
    else if (rotationForm) await saveRotationForm(rotationForm);
    else if (technicalSheetForm) await saveTechnicalSheetForm(technicalSheetForm);
    else if (wasteForm) await saveWasteForm(wasteForm);
    else if (costForm) await saveCostForm(costForm);
    else if (auditForm) await saveAuditForm(auditForm);
    else if (mealRequestForm) await saveMealRequestForm(mealRequestForm);
    else await saveMealRequestConfig(mealRequestConfigForm);
  } catch (error) {
    showToast(error?.message || "Não foi possível salvar o registro.");
  } finally {
    submit.disabled = false;
  }
});

["input", "change"].forEach(type => document.addEventListener(type, event => {
  if (root.contains(event.target) && event.target.matches("input, textarea, select, [contenteditable='true']")) realtimeEditorDirty = true;
}, true));
document.addEventListener("focusout", () => window.setTimeout(flushRealtimeUpdate, 0));
window.addEventListener("pagehide", stopRealtimeData);
window.addEventListener("pageshow", event => {
  if (event.persisted && currentAuthUser() && getQueryParam("demo") !== "1") loadFirebaseData(currentAuthUser()).catch(error => showToast(error.message));
});

document.addEventListener("input", (event) => {
  const companyField = event.target.closest("[data-company-field]");
  if (companyField) {
    currentData.companyProfile = currentData.companyProfile || defaultCompanyProfile({ nome: currentData.company });
    currentData.companyProfile[companyField.dataset.companyField] = companyField.value;
    return;
  }
  const settingInput = event.target.closest("[data-setting-field]");
  if (settingInput && settingInput.type !== "checkbox") {
    currentData.settings = mergeCompanySettings(currentData.settings || {});
    const value = settingInput.dataset.valueType === "number" ? Number(settingInput.value) : settingInput.value;
    setNestedValue(currentData.settings, settingInput.dataset.settingField, value);
    return;
  }
  const menuSearch = event.target.closest("[data-menu-search]");
  if (menuSearch) {
    dashboardFilters.cardapios.busca = menuSearch.value;
    render();
    document.querySelector("[data-menu-search]")?.focus();
    return;
  }
  const purchaseSearch = event.target.closest("[data-purchase-search]");
  if (purchaseSearch) {
    const page = purchaseSearch.dataset.purchaseSearch;
    dashboardFilters[page].busca = purchaseSearch.value;
    render();
    document.querySelector(`[data-purchase-search="${page}"]`)?.focus();
    return;
  }
  const invoiceSearch = event.target.closest("[data-invoice-search]");
  if (invoiceSearch) {
    dashboardFilters.notas.busca = invoiceSearch.value;
    render();
    document.querySelector("[data-invoice-search]")?.focus();
    return;
  }
  const userSearch = event.target.closest("[data-user-search]");
  if (userSearch) {
    dashboardFilters.usuarios.busca = userSearch.value;
    dashboardFilters.usuarios.pagina = 1;
    render();
    document.querySelector("[data-user-search]")?.focus();
    return;
  }
  const stockSearch = event.target.closest("[data-stock-search]");
  if (stockSearch) {
    const position = stockSearch.selectionStart;
    dashboardFilters.produtos.busca = stockSearch.value;
    render();
    const next = root.querySelector("[data-stock-search]");
    next?.focus({ preventScroll: true });
    // Campos search suportam seleção, mas algumas plataformas a retornam nula.
    if (position != null) next?.setSelectionRange(position, position);
    return;
  }

  const reportSearch = event.target.closest("[data-report-search]");
  if (reportSearch) {
    dashboardFilters.relatorios.busca = reportSearch.value;
    render();
    const nextSearch = document.querySelector("[data-report-search]");
    nextSearch?.focus();
    nextSearch?.setSelectionRange(reportSearch.value.length, reportSearch.value.length);
    return;
  }
  const mealRequestSearch = event.target.closest('[data-filter-page="solicitacoes"][data-filter-key="busca"]');
  if (mealRequestSearch) {
    dashboardFilters.solicitacoes.busca = mealRequestSearch.value;
    render();
    const nextSearch = document.querySelector('[data-filter-page="solicitacoes"][data-filter-key="busca"]');
    nextSearch?.focus();
    nextSearch?.setSelectionRange(mealRequestSearch.value.length, mealRequestSearch.value.length);
    return;
  }
  const input = event.target.closest(".toolbar input[type='search'], [data-local-filter]");
  if (input) filterPanel(input);
});

document.addEventListener("change", (event) => {
  const unitRulesSelect = event.target.closest("[data-unit-rules-select]");
  if (unitRulesSelect) {
    selectedRows.unidades = unitRulesSelect.value;
    render();
    return;
  }
  const companyField = event.target.closest("[data-company-field]");
  if (companyField) {
    currentData.companyProfile = currentData.companyProfile || defaultCompanyProfile({ nome: currentData.company });
    currentData.companyProfile[companyField.dataset.companyField] = companyField.value;
    return;
  }
  const settingInput = event.target.closest("[data-setting-field]");
  if (settingInput) {
    currentData.settings = mergeCompanySettings(currentData.settings || {});
    let value = settingInput.type === "checkbox" ? settingInput.checked : settingInput.value;
    if (settingInput.dataset.valueType === "number") value = Number(value);
    setNestedValue(currentData.settings, settingInput.dataset.settingField, value);
    return;
  }
  const reportField = event.target.closest("[data-report-field]");
  if (reportField) {
    const filters = dashboardFilters.relatorios;
    const definition = reportDefinitions()[filters.tipo];
    const current = reportSelectedColumns(definition).map(([id]) => id);
    const next = reportField.checked ? Array.from(new Set([...current, reportField.dataset.reportField])) : current.filter((id) => id !== reportField.dataset.reportField);
    if (!next.length) {
      reportField.checked = true;
      showToast("Mantenha pelo menos um campo no relatório.");
      return;
    }
    filters.campos = filters.campos || {};
    filters.campos[filters.tipo] = next;
    render();
    return;
  }
  const field = event.target.closest("[data-filter-page][data-filter-key]");
  if (!field) return;
  const page = field.dataset.filterPage;
  const key = field.dataset.filterKey;
  dashboardFilters[page] = dashboardFilters[page] || {};
  dashboardFilters[page][key] = field.value;
  if (["censo", "destinos"].includes(page) && key === "data") {
    loadCensusDate(field.value, page).catch((error) => showToast(error?.message || "Não foi possível carregar o censo."));
    return;
  }
  if (page === "relatorios" && key === "tipo") dashboardFilters.relatorios.status = "todos";
  if (page === "usuarios" && key !== "porPagina") dashboardFilters.usuarios.pagina = 1;
  render();
});

window.addEventListener("hashchange", () => {
  if (document.querySelector("[data-stock-drawer-panel]")) closeOperationalModal();
  currentPage = window.location.hash.replace("#", "") || "dashboard";
  render();
  if (isDemoMode() && ["censo", "destinos", "producao"].includes(currentPage)) {
    const page = currentPage === "censo" ? "censo" : "destinos";
    void loadCensusDate(dashboardFilters[page].data, page);
  }
  window.scrollTo({ top: 0, behavior: "auto" });
});

loginForm?.addEventListener("submit", async (event) => {
  event.preventDefault();
  const email = document.querySelector("#dashboardEmail").value.trim();
  const password = document.querySelector("#dashboardPassword").value.trim();
  if (!email || !password) return;

  try {
    await initFirebase();
    await firebase.auth().signInWithEmailAndPassword(email, password);
  } catch (error) {
    currentData = { ...buildDemoData(), sourceLabel: "Login não autorizado" };
    showToast("Não foi possível entrar. Confira e-mail e senha.");
    render();
  }
});

logoutButton?.addEventListener("click", async () => {
  await initFirebase();
  await firebase.auth().signOut();
});

["pointerdown", "keydown", "touchstart"].forEach((eventName) => {
  window.addEventListener(eventName, scheduleSessionTimeout, { passive: true });
});

currentPage = window.location.hash.replace("#", "") || "dashboard";
render();

initFirebase()
  .then(() => {
    firebase.auth().onAuthStateChanged((userAuth) => {
      censusFileDraft = null;
      const packagesLink = document.querySelector("#managePackages");
      if (packagesLink) packagesLink.hidden = true;
      stopRealtimeData();
      closeEmployeeModal();
      closeOperationalModal();
      setAuthUi(userAuth);
      if (getQueryParam("demo") === "1") {
        currentData = { ...buildDemoData(), sourceLabel: "Demonstração solicitada" };
        currentEmpresaId = "demo_empresa";
        render();
        if (["censo", "destinos", "producao"].includes(currentPage)) {
          const page = currentPage === "censo" ? "censo" : "destinos";
          void loadCensusDate(dashboardFilters[page].data, page);
        }
        return;
      }
      if (!userAuth) {
        window.clearTimeout(sessionTimeoutHandle);
        currentData = { ...buildDemoData(), sourceLabel: "Demo sem login" };
        currentEmpresaId = "demo_empresa";
        render();
        return;
      }
      if (!userAuth.emailVerified) {
        currentEmpresaId = "";
        currentData = buildEmptyCompanyData({ sourceLabel: "Confirmação de e-mail pendente" });
        render();
        return;
      }
      loadFirebaseData(userAuth).catch((error) => {
        if (firebase.auth().currentUser?.uid !== userAuth.uid) return;
        currentEmpresaId = "empresa_com_erro";
        currentData = buildEmptyCompanyData({
          sourceLabel: "Falha ao carregar Firebase",
          connectionError: error?.message || "O Firebase recusou ou não concluiu a leitura dos dados."
        });
        render();
      });
    });
  })
  .catch(() => {
    currentData = { ...buildDemoData(), sourceLabel: "Demo offline" };
    render();
  });
