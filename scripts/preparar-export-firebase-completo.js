const fs = require("fs");
const path = require("path");

const root = path.resolve(__dirname, "..");
const input = process.argv[2]
  ? path.resolve(process.argv[2])
  : path.join(root, "insights-cardapio-default-rtdb-export-site-dashboard-ready.backup.json");
const output = process.argv[3]
  ? path.resolve(process.argv[3])
  : path.join(root, "insights-cardapio-default-rtdb-export-site-dashboard-ready.json");

const data = JSON.parse(fs.readFileSync(input, "utf8"));
const uid = "4YeAYCbChHRcj8CTfy2u1MESqag2";
const now = 1787443200000;

const permissions = {
  cardapios: true,
  estoque: true,
  producao: true,
  usuarios: true,
  relatorios: true,
  financeiro: true
};

const admin = {
  uid,
  nome: "Maicon Guibson",
  email: "maiconghibison123@gmail.com",
  empresaId: "principal",
  empresaNome: "Empresa Principal",
  unidadeId: "matriz",
  unidadeNome: "Matriz",
  unidadeCodigo: "EMPRESAPRINCIPALMATRIZ",
  tipo: "admin",
  cargo: "Administrador",
  papel: "ADMIN",
  perfil: "ADMIN",
  funcionario: true,
  ativo: true,
  validado: true,
  permissoes: permissions,
  permissions,
  criadoEm: now,
  dataRegistro: now,
  ultimaAtualizacao: now
};

data.usuarios = data.usuarios || {};
data.funcionarios = data.funcionarios || {};
data.clientes = data.clientes || {};
data.empresas = data.empresas || {};
data.empresas.principal = data.empresas.principal || {};
data.empresas.principal.usuarios = data.empresas.principal.usuarios || {};
data.empresas.principal.funcionarios = data.empresas.principal.funcionarios || {};

data.usuarios[uid] = { ...(data.usuarios[uid] || {}), ...admin };
data.funcionarios[uid] = { ...(data.funcionarios[uid] || {}), ...admin };
data.empresas.principal.usuarios[uid] = { ...(data.empresas.principal.usuarios[uid] || {}), ...admin };
data.empresas.principal.funcionarios[uid] = { ...(data.empresas.principal.funcionarios[uid] || {}), ...admin };

data.clientes[uid] = {
  ...(data.clientes[uid] || {}),
  uid,
  nome: admin.nome,
  email: admin.email,
  empresaId: "principal",
  empresaNome: "Empresa Principal",
  plano: "Profissional",
  status: "ativo",
  criadoEm: data.clientes[uid]?.criadoEm || now,
  contratacoes: {
    ...(data.clientes[uid]?.contratacoes || {}),
    "IMPORT-PRINCIPAL": {
      codigo: "IMPORT-PRINCIPAL",
      empresaId: "principal",
      empresaNome: "Empresa Principal",
      plano: "Profissional",
      valorPlano: "297",
      emailResponsavel: admin.email,
      nomeResponsavel: admin.nome,
      pagamento: "Importação de teste",
      status: "ativo",
      statusEmpresa: "empresa_criada",
      criadoEm: now,
      atualizadoEm: now
    }
  }
};

data.empresas.principal.fichasTecnicas = {
  ...(data.empresas.principal.fichasTecnicas || {}),
  ficha_frango_mostarda: {
    id: "ficha_frango_mostarda",
    nome: "Frango grelhado ao molho mostarda",
    categoria: "Proteína",
    unidadeId: "matriz",
    unidadeNome: "Matriz",
    rendimentoPorcoes: 120,
    pesoPorcao: 150,
    custoTotal: 583.2,
    custoPorcao: 4.86,
    calorias: 286,
    proteinas: 31,
    carboidratos: 8,
    gorduras: 12,
    fibras: 1.2,
    sodio: 410,
    alergenicos: ["Mostarda", "Leite"],
    ingredientes: "Peito de frango 18 kg; mostarda 1,2 kg; creme de leite 3 kg; temperos",
    modoPreparo: "Grelhar o frango, finalizar o molho e manter acima de 60 C até a distribuição.",
    status: "Aprovada",
    responsavel: admin.nome,
    atualizadoEm: now
  },
  ficha_carne_moida: {
    id: "ficha_carne_moida",
    nome: "Carne moída refogada",
    categoria: "Proteína",
    unidadeId: "matriz",
    unidadeNome: "Matriz",
    rendimentoPorcoes: 100,
    pesoPorcao: 140,
    custoTotal: 612,
    custoPorcao: 6.12,
    calorias: 315,
    proteinas: 27,
    carboidratos: 6,
    gorduras: 19,
    fibras: 1.5,
    sodio: 360,
    alergenicos: [],
    ingredientes: "Carne bovina moída 14 kg; cebola 2 kg; tomate 3 kg; temperos",
    modoPreparo: "Refogar completamente e validar temperatura interna antes da distribuição.",
    status: "Aprovada",
    responsavel: admin.nome,
    atualizadoEm: now
  },
  ficha_lasanha_bolonhesa: {
    id: "ficha_lasanha_bolonhesa",
    nome: "Lasanha à bolonhesa",
    categoria: "Prato principal",
    unidadeId: "matriz",
    unidadeNome: "Matriz",
    rendimentoPorcoes: 80,
    pesoPorcao: 220,
    custoTotal: 704,
    custoPorcao: 8.8,
    calorias: 428,
    proteinas: 23,
    carboidratos: 39,
    gorduras: 20,
    fibras: 3.1,
    sodio: 620,
    alergenicos: ["Glúten", "Leite", "Ovos"],
    ingredientes: "Massa para lasanha; carne moída; molho de tomate; queijo; leite",
    modoPreparo: "Montar em cubas, assar até cocção completa e manter acima de 60 C.",
    status: "Em revisão",
    responsavel: admin.nome,
    atualizadoEm: now
  }
};

data.empresas.principal.desperdicios = {
  ...(data.empresas.principal.desperdicios || {}),
  desperdicio_2026_08_20_almoco: {
    id: "desperdicio_2026_08_20_almoco",
    data: "20/08/2026",
    dataIso: "2026-08-20",
    unidadeId: "matriz",
    unidadeNome: "Matriz",
    refeicao: "Almoço",
    refeicoesServidas: 420,
    producaoKg: 198,
    sobraLimpaKg: 6.2,
    restoKg: 4.8,
    custoKg: 15.4,
    motivo: "Aceitação abaixo do esperado para a guarnição",
    responsavel: admin.nome,
    criadoEm: now
  },
  desperdicio_2026_08_21_jantar: {
    id: "desperdicio_2026_08_21_jantar",
    data: "21/08/2026",
    dataIso: "2026-08-21",
    unidadeId: "matriz",
    unidadeNome: "Matriz",
    refeicao: "Jantar",
    refeicoesServidas: 180,
    producaoKg: 84,
    sobraLimpaKg: 2.1,
    restoKg: 2.4,
    custoKg: 14.8,
    motivo: "Oscilação no número de refeições transportadas",
    responsavel: admin.nome,
    criadoEm: now
  }
};

data.dadosFinanceirosEmpresas = data.dadosFinanceirosEmpresas || {};
data.dadosFinanceirosEmpresas.principal = data.dadosFinanceirosEmpresas.principal || {};
data.dadosFinanceirosEmpresas.principal.apuracoesCusto = {
  ...(data.dadosFinanceirosEmpresas.principal.apuracoesCusto || {}),
  custo_principal_2026_08: {
    id: "custo_principal_2026_08",
    competencia: "2026-08",
    unidadeId: "matriz",
    unidadeNome: "Matriz",
    ingredientes: 48700,
    maoObra: 31800,
    utilidades: 9600,
    outros: 6800,
    refeicoesServidas: 13160,
    status: "Em apuração",
    responsavel: admin.nome,
    atualizadoEm: now
  }
};

data.dadosQualidadeEmpresas = data.dadosQualidadeEmpresas || {};
data.dadosQualidadeEmpresas.principal = data.dadosQualidadeEmpresas.principal || {};
data.dadosQualidadeEmpresas.principal.auditorias = {
  ...(data.dadosQualidadeEmpresas.principal.auditorias || {}),
  auditoria_principal_2026_08_18: {
    id: "auditoria_principal_2026_08_18",
    data: "18/08/2026",
    dataIso: "2026-08-18",
    unidadeId: "matriz",
    unidadeNome: "Matriz",
    modelo: "RDC 216 - Boas práticas",
    auditor: admin.nome,
    itensAvaliados: 80,
    itensConformes: 74,
    naoConformidades: 6,
    criticas: 1,
    planoAcao: "Reorganizar o armazenamento, revisar identificação e anexar evidências.",
    prazo: "2026-08-30",
    status: "Plano em andamento",
    criadoEm: now
  }
};

fs.writeFileSync(output, `${JSON.stringify(data, null, 2)}\n`, "utf8");
console.log(`Export preparado: ${output}`);
console.log(`Conta vinculada: ${admin.email} -> ${uid} -> empresa principal`);

