const fs = require("fs");
const path = require("path");

const input = process.argv[2] || "insights-cardapio-default-rtdb-export.json";
const output = process.argv[3] || "insights-cardapio-default-rtdb-export-site-dashboard-ready.json";
const now = Date.now();

function isObject(value) {
  return value && typeof value === "object" && !Array.isArray(value);
}

function ensureObject(parent, key) {
  if (!isObject(parent[key])) parent[key] = {};
  return parent[key];
}

function firstKey(object) {
  return isObject(object) ? Object.keys(object)[0] : undefined;
}

function normalizeId(value, fallback) {
  const text = String(value || "").trim();
  return text || fallback;
}

function normalizeCode(value, fallback) {
  const text = String(value || fallback || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, "");
  return text || fallback;
}

function companyNameFrom(data) {
  const empresaId = firstKey(data.empresas) || "principal";
  const empresa = data.empresas && data.empresas[empresaId];
  if (empresa && empresa.nome) return empresa.nome;
  const code = firstKey(data.codigosEmpresa);
  if (code && data.codigosEmpresa[code].empresaNome) return data.codigosEmpresa[code].empresaNome;
  const user = data.usuarios && data.usuarios[firstKey(data.usuarios)];
  return (user && user.empresaNome) || "Empresa Principal";
}

function findAdminUid(users) {
  const entries = Object.entries(users || {});
  const admin = entries.find(([, user]) => String(user.tipo || "").toLowerCase() === "admin");
  if (admin) return admin[0];
  const manager = entries.find(([, user]) => /admin|gerente|gestor/i.test(String(user.cargo || "")));
  if (manager) return manager[0];
  return entries[0] ? entries[0][0] : "cliente-demo";
}

function looksLikeEmployee(user, forceEmployee) {
  if (forceEmployee) return true;
  if (user.funcionario === true) return true;
  if (user.funcionario === false) return false;
  if (String(user.tipo || "").toLowerCase() === "admin") return true;
  return false;
}

function normalizeUser(uid, user, defaults, forceEmployee = false) {
  const isAdmin = String(user.tipo || "").toLowerCase() === "admin";
  const employee = looksLikeEmployee(user, forceEmployee);
  const normalized = { ...user };
  normalized.uid = uid;
  normalized.nome = normalized.nome || normalized.name || "Usuario sem nome";
  normalized.email = normalized.email || "";
  normalized.empresaId = normalizeId(normalized.empresaId, defaults.empresaId);
  normalized.empresaNome = normalizeId(normalized.empresaNome, defaults.empresaNome);
  normalized.unidadeId = normalizeId(normalized.unidadeId, defaults.unidadeId);
  normalized.unidadeCodigo = normalizeId(normalized.unidadeCodigo, defaults.unidadeCodigo);
  normalized.unidadeNome = normalizeId(normalized.unidadeNome, defaults.unidadeNome);
  normalized.codigoCadastro = normalizeCode(normalized.codigoCadastro, defaults.codigoCadastro);
  normalized.tipo = normalized.tipo || (isAdmin ? "admin" : "usuario");
  normalized.cargo = normalized.cargo || (isAdmin ? "ADMIN" : "USUARIO_COMUM");
  normalized.funcionario = employee;
  normalized.papel = normalized.papel || (employee ? "FUNCIONARIO" : "COMUM");
  normalized.perfil = normalized.perfil || (employee ? "FUNCIONARIO" : "COMUM");
  normalized.ativo = normalized.ativo !== false;
  normalized.validado = normalized.validado !== false;
  normalized.dataRegistro = normalized.dataRegistro || now;
  normalized.ultimaAtualizacao = normalized.ultimaAtualizacao || now;
  normalized.ultimoAcesso = normalized.ultimoAcesso || now;
  return normalized;
}

function copyOperationalNodes(data, empresa) {
  [
    "avaliacoes",
    "cardapios",
    "configuracoes",
    "escolhas",
    "ingredientes",
    "listaCompras",
    "movimentacoesEstoque",
    "passagemTurno",
    "reservas",
    "setores",
    "sugestoes",
    "tarefasPreparo",
  ].forEach((node) => {
    if (isObject(data[node]) && !isObject(empresa[node])) {
      empresa[node] = data[node];
    }
  });
}

function buildContract(data, adminUid, defaults) {
  const activationCode = firstKey(data.codigosAtivacao) || "MG-DEMO-PRINCIPAL";
  const activation = data.codigosAtivacao[activationCode] || {};
  const clienteId = activation.clienteId || adminUid;
  const contractCode = activation.code || activationCode;
  const contract = {
    codigo: contractCode,
    code: contractCode,
    empresaId: defaults.empresaId,
    empresaNome: activation.empresaNome || defaults.empresaNome,
    documento: activation.documento || "00000000000000",
    cidade: activation.cidade || "Cidade de teste",
    plano: activation.plano || "Profissional",
    valorPlano: activation.valorPlano || "297",
    emailResponsavel: activation.emailResponsavel || defaults.emailResponsavel,
    telefoneResponsavel: activation.telefoneResponsavel || "",
    nomeResponsavel: activation.nomeResponsavel || defaults.nomeResponsavel,
    pagamento: activation.pagamento || "Pix",
    status: activation.status || "pagamento_simulado_aprovado",
    statusEmpresa: "empresa_criada_no_app",
    criadoEm: activation.criadoEm || activation.createdAt || now,
    atualizadoEm: now,
  };

  const cliente = ensureObject(data.clientes, clienteId);
  cliente.uid = clienteId;
  cliente.nome = cliente.nome || contract.nomeResponsavel;
  cliente.email = cliente.email || contract.emailResponsavel;
  cliente.empresaId = defaults.empresaId;
  cliente.empresaNome = defaults.empresaNome;
  cliente.plano = contract.plano;
  cliente.status = "ativo";
  cliente.criadoEm = cliente.criadoEm || now;
  ensureObject(cliente, "contratacoes")[contractCode] = contract;

  data.codigosAtivacao[contractCode] = {
    ...activation,
    ...contract,
    ativo: activation.ativo !== false,
    usado: true,
    usadoPor: adminUid,
    clienteId,
    usadoEm: activation.usadoEm || now,
  };
}

const inputPath = path.resolve(input);
const outputPath = path.resolve(output);
const data = JSON.parse(fs.readFileSync(inputPath, "utf8"));

data.empresas = ensureObject(data, "empresas");
data.usuarios = ensureObject(data, "usuarios");
data.funcionarios = ensureObject(data, "funcionarios");
data.codigosEmpresa = ensureObject(data, "codigosEmpresa");
data.codigosUnidades = ensureObject(data, "codigosUnidades");
data.codigosAtivacao = ensureObject(data, "codigosAtivacao");
data.clientes = ensureObject(data, "clientes");

const empresaId = firstKey(data.empresas) || "principal";
const empresa = ensureObject(data.empresas, empresaId);
const empresaNome = companyNameFrom(data);
const codigoCadastro = normalizeCode(empresa.codigoCadastro || firstKey(data.codigosEmpresa), "EMPPRINCIPAL");
const unidadeId = firstKey(empresa.unidades) || "matriz";
const unidadeCodigo = normalizeCode(firstKey(data.codigosUnidades) || `${empresaNome}MATRIZ`, "EMPPRINCIPALMATRIZ");
const unidadeNome = "Matriz";
const adminUid = findAdminUid(data.usuarios);
const adminUser = data.usuarios[adminUid] || {};

const defaults = {
  empresaId,
  empresaNome,
  codigoCadastro,
  unidadeId,
  unidadeCodigo,
  unidadeNome,
  emailResponsavel: adminUser.email || "",
  nomeResponsavel: adminUser.nome || "Responsavel",
};

empresa.id = empresa.id || empresaId;
empresa.nome = empresa.nome || empresaNome;
empresa.ativo = empresa.ativo !== false;
empresa.codigoCadastro = codigoCadastro;
empresa.plano = empresa.plano || "Profissional";
empresa.valorPlano = empresa.valorPlano || "297";
empresa.statusEmpresa = empresa.statusEmpresa || "ativa";
empresa.criadoEm = empresa.criadoEm || now;
empresa.ultimaAtualizacao = empresa.ultimaAtualizacao || now;
empresa.unidades = ensureObject(empresa, "unidades");
empresa.unidades[unidadeId] = {
  ...(empresa.unidades[unidadeId] || {}),
  id: unidadeId,
  nome: unidadeNome,
  empresaId,
  empresaNome,
  unidadeCodigo,
  ativo: true,
  tipo: "matriz",
  criadoEm: (empresa.unidades[unidadeId] || {}).criadoEm || now,
};

data.codigosEmpresa[codigoCadastro] = {
  ...(data.codigosEmpresa[codigoCadastro] || {}),
  ativo: true,
  empresaId,
  empresaNome,
};

data.codigosUnidades[unidadeCodigo] = {
  ...(data.codigosUnidades[unidadeCodigo] || {}),
  ativo: true,
  empresaId,
  empresaNome,
  unidadeId,
  unidadeCodigo,
  unidadeNome,
  codigoCadastro,
  criadoEm: (data.codigosUnidades[unidadeCodigo] || {}).criadoEm || now,
  criadoPor: adminUid,
};

copyOperationalNodes(data, empresa);

const companyUsers = ensureObject(empresa, "usuarios");
const companyEmployees = ensureObject(empresa, "funcionarios");
const knownEmployeeUids = new Set([
  ...Object.keys(data.funcionarios || {}),
  ...Object.keys(companyEmployees || {}),
]);
const mergedUsers = { ...companyUsers, ...data.usuarios };

Object.entries(mergedUsers).forEach(([uid, rawUser]) => {
  const normalized = normalizeUser(uid, rawUser || {}, defaults, knownEmployeeUids.has(uid));
  data.usuarios[uid] = normalized;
  companyUsers[uid] = normalized;
  if (normalized.funcionario || String(normalized.tipo || "").toLowerCase() === "admin") {
    data.funcionarios[uid] = { ...(data.funcionarios[uid] || {}), ...normalized };
    companyEmployees[uid] = { ...(companyEmployees[uid] || {}), ...normalized };
  }
});

Object.entries(data.funcionarios).forEach(([uid, rawUser]) => {
  const normalized = normalizeUser(uid, rawUser || {}, defaults, true);
  normalized.funcionario = true;
  normalized.papel = normalized.papel === "COMUM" ? "FUNCIONARIO" : normalized.papel;
  normalized.perfil = normalized.perfil === "COMUM" ? "FUNCIONARIO" : normalized.perfil;
  data.funcionarios[uid] = normalized;
  companyEmployees[uid] = normalized;
  data.usuarios[uid] = { ...(data.usuarios[uid] || {}), ...normalized };
  companyUsers[uid] = { ...(companyUsers[uid] || {}), ...normalized };
});

buildContract(data, adminUid, defaults);

fs.writeFileSync(outputPath, `${JSON.stringify(data, null, 2)}\n`);

console.log(`Arquivo enriquecido criado: ${output}`);
console.log(`Empresa: ${empresaNome} (${empresaId})`);
console.log(`Codigo da empresa: ${codigoCadastro}`);
console.log(`Codigo da unidade: ${unidadeCodigo}`);
console.log(`Usuarios no painel: ${Object.keys(companyUsers).length}`);
console.log(`Funcionarios no painel: ${Object.keys(companyEmployees).length}`);
