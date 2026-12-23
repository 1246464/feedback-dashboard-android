const fs = require("fs");
const path = require("path");

const rulesPath = path.resolve(__dirname, "..", "database.rules.json");
const document = JSON.parse(fs.readFileSync(rulesPath, "utf8"));
const rules = document.rules;

const profile = "root.child('usuarios').child(auth.uid)";
const sameCompany = `${profile}.child('empresaId').val() === $empresaId`;
const activeMember = `auth != null && ${sameCompany} && ${profile}.child('ativo').val() === true && ${profile}.child('excluido').val() !== true`;
const activeAdmin = `${activeMember} && (${profile}.child('tipo').val() === 'admin' || ${profile}.child('cargo').val() === 'Gerente' || ${profile}.child('cargo').val() === 'GERENTE')`;
const platformAdmin = "auth != null && auth.token.platformAdmin === true";

function walk(value, visitor) {
  if (typeof value === "string") return visitor(value);
  if (!value || typeof value !== "object") return value;
  for (const key of Object.keys(value)) value[key] = walk(value[key], visitor);
  return value;
}

// Todas as regras de empresa passam a exigir conta ativa e não excluída.
if (!JSON.stringify(document).includes("child('excluido').val() !== true")) {
  walk(rules, (expression) => expression.replaceAll(sameCompany,
    `(${sameCompany} && ${profile}.child('ativo').val() === true && ${profile}.child('excluido').val() !== true)`));
}

const activation = rules.codigosAtivacao.$codigo;
activation[".read"] = true;
activation[".write"] = `${platformAdmin} || (auth != null && data.exists() && data.child('ativo').val() === true && data.child('usado').val() !== true && newData.exists() && newData.child('ativo').val() === false && newData.child('usado').val() === true && newData.child('usadoPor').val() === auth.uid && (!data.child('emailResponsavel').exists() || data.child('emailResponsavel').val() === auth.token.email) && (!data.child('empresaId').exists() || newData.child('empresaId').val() === data.child('empresaId').val()) && newData.child('plano').val() === data.child('plano').val() && newData.child('valorPlano').val() === data.child('valorPlano').val() && newData.child('emailResponsavel').val() === data.child('emailResponsavel').val() && newData.child('clienteId').val() === data.child('clienteId').val() && newData.child('criadoPor').val() === data.child('criadoPor').val())`;
activation[".validate"] = "newData.hasChildren(['ativo', 'usado', 'plano', 'valorPlano', 'emailResponsavel', 'criadoPor'])";

const companyCode = rules.codigosEmpresa.$codigo;
const activationOwnerForProvisioning = "newData.child('codigoAtivacao').exists() && root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('ativo').val() === true && root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('usado').val() !== true && (!root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('emailResponsavel').exists() || root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('emailResponsavel').val() === auth.token.email)";
companyCode[".read"] = true;
companyCode[".write"] = `${platformAdmin} || (auth != null && ((!data.exists() && newData.child('criadoPor').val() === auth.uid && ((${profile}.child('tipo').val() === 'admin' && ${profile}.child('ativo').val() === true && ${profile}.child('empresaId').val() === newData.child('empresaId').val()) || (${activationOwnerForProvisioning}))) || (data.exists() && newData.exists() && ${profile}.child('tipo').val() === 'admin' && ${profile}.child('ativo').val() === true && ${profile}.child('empresaId').val() === data.child('empresaId').val() && newData.child('empresaId').val() === data.child('empresaId').val())))`;
companyCode[".validate"] = "newData.hasChildren(['empresaId', 'empresaNome', 'ativo', 'criadoPor'])";
companyCode.empresaId = { ".validate": "!data.exists() || newData.val() === data.val()" };
companyCode.criadoPor = { ".validate": "!data.exists() || newData.val() === data.val()" };

const unitCode = rules.codigosUnidades.$codigo;
unitCode[".read"] = true;
unitCode[".write"] = `${platformAdmin} || (auth != null && ((!data.exists() && newData.child('criadoPor').val() === auth.uid && ((${profile}.child('tipo').val() === 'admin' && ${profile}.child('ativo').val() === true && ${profile}.child('empresaId').val() === newData.child('empresaId').val()) || (${activationOwnerForProvisioning}))) || (data.exists() && newData.exists() && ${profile}.child('tipo').val() === 'admin' && ${profile}.child('ativo').val() === true && ${profile}.child('empresaId').val() === data.child('empresaId').val() && newData.child('empresaId').val() === data.child('empresaId').val())))`;
unitCode[".validate"] = "newData.hasChildren(['empresaId', 'unidadeId', 'unidadeCodigo', 'unidadeNome', 'ativo', 'criadoPor'])";
unitCode.empresaId = { ".validate": "!data.exists() || newData.val() === data.val()" };
unitCode.unidadeId = { ".validate": "!data.exists() || newData.val() === data.val()" };
unitCode.criadoPor = { ".validate": "!data.exists() || newData.val() === data.val()" };

const immutableSelfFields = [
  "empresaId", "email", "tipo", "cargo", "setor", "setorId", "ativo", "funcionario",
  "permissoes", "unidadeId", "unidadeCodigo", "unidadeNome", "unidadesAcesso", "excluido",
  "papel", "perfil", "validado", "codigoCadastro", "codigoAtivacao"
];
const unchangedSelf = immutableSelfFields
  .map((field) => `newData.child('${field}').val() === data.child('${field}').val()`)
  .join(" && ");
const validCompanyCode = "root.child('codigosEmpresa').child(newData.child('codigoCadastro').val()).child('ativo').val() === true && root.child('codigosEmpresa').child(newData.child('codigoCadastro').val()).child('empresaId').val() === newData.child('empresaId').val()";
const validActivation = "root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('ativo').val() === true && root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('usado').val() !== true && (!root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('empresaId').exists() || root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('empresaId').val() === newData.child('empresaId').val()) && (!root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('emailResponsavel').exists() || root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('emailResponsavel').val() === auth.token.email)";
const selfCreate = `auth.uid === $uid && !data.exists() && newData.child('email').val() === auth.token.email && newData.child('ativo').val() === true && (((${validCompanyCode}) && newData.child('tipo').val() !== 'admin' && newData.child('cargo').val() !== 'GERENTE' && newData.child('funcionario').val() === false) || ((${validActivation}) && newData.child('tipo').val() === 'admin' && (newData.child('cargo').val() === 'GERENTE' || newData.child('cargo').val() === 'Gerente') && newData.child('funcionario').val() === true))`;
const selfUpdate = `auth.uid === $uid && data.exists() && newData.exists() && ${unchangedSelf}`;
const companyAdminTarget = `${profile}.child('tipo').val() === 'admin' && ${profile}.child('ativo').val() === true && ${profile}.child('excluido').val() !== true && newData.exists() && newData.child('empresaId').val() === ${profile}.child('empresaId').val() && (!data.exists() || data.child('empresaId').val() === ${profile}.child('empresaId').val())`;

const rootUser = rules.usuarios.$uid;
rootUser.email = { ".validate": "data.parent().child('exclusaoDefinitiva').val() !== true" };
rootUser[".read"] = `auth != null && (auth.uid === $uid || (${profile}.child('tipo').val() === 'admin' && ${profile}.child('ativo').val() === true && ${profile}.child('excluido').val() !== true && ${profile}.child('empresaId').val() === data.child('empresaId').val()))`;
rootUser[".write"] = `auth != null && ((${selfCreate}) || (${selfUpdate}) || (${companyAdminTarget}) || (${platformAdmin}))`;
rootUser[".validate"] = "newData.hasChildren(['empresaId', 'email', 'ativo', 'tipo', 'cargo', 'funcionario']) && newData.child('empresaId').isString() && newData.child('email').isString() && newData.child('ativo').isBoolean()";

const rootEmployee = rules.funcionarios.$uid;
rootEmployee[".read"] = `auth != null && (${platformAdmin} || (${profile}.child('tipo').val() === 'admin' && ${profile}.child('ativo').val() === true && ${profile}.child('excluido').val() !== true && ${profile}.child('empresaId').val() === data.child('empresaId').val()))`;
rootEmployee[".write"] = `auth != null && ((${selfCreate} && newData.child('funcionario').val() === true) || (${companyAdminTarget}) || (${platformAdmin}))`;
rootEmployee[".validate"] = "newData.hasChildren(['empresaId', 'email', 'ativo', 'tipo', 'cargo', 'funcionario']) && newData.child('funcionario').val() === true";

const company = rules.empresas.$empresaId;
company[".read"] = activeAdmin;
company[".write"] = `${platformAdmin} || (auth != null && !data.exists() && newData.exists() && newData.child('criadoPor').val() === auth.uid && newData.child('codigoAtivacao').exists() && root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('ativo').val() === true && root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('usado').val() !== true && (!root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('empresaId').exists() || root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('empresaId').val() === $empresaId) && (!root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('emailResponsavel').exists() || root.child('codigosAtivacao').child(newData.child('codigoAtivacao').val()).child('emailResponsavel').val() === auth.token.email) && newData.child('usuarios').child(auth.uid).child('tipo').val() === 'admin' && newData.child('usuarios').child(auth.uid).child('empresaId').val() === $empresaId)`;

const memberRead = activeMember;
const adminWrite = activeAdmin;
for (const field of ["id", "nome", "empresaNome", "ativo", "codigoCadastro", "codigoAtivacao", "plano", "valorPlano", "status", "statusEmpresa", "criadoPor", "criadoEm", "ultimaAtualizacao", "atualizadoEm", "cidade", "documento", "cnpj", "telefone"]) {
  company[field] = company[field] || {};
  company[field][".read"] = memberRead;
  company[field][".write"] = adminWrite;
}

for (const node of ["unidades", "setores"]) {
  company[node] = company[node] || {};
  company[node][".read"] = memberRead;
  company[node][".write"] = adminWrite;
}

const operationalNodes = {
  cardapioRotativo: ["cardapios"],
  pedidos: ["compras"],
  entregas: ["entregas", "compras"],
  notasFiscais: ["financeiro", "compras"],
  perCapitas: ["cardapios", "qualidade"],
  producaoMapas: ["producao"],
  destinosProducao: ["producao"],
  producao: ["producao"]
};
for (const [node, permissions] of Object.entries(operationalNodes)) {
  const allowed = permissions.map((permission) => `${profile}.child('permissoes').child('${permission}').val() === true`).join(" || ");
  company[node] = company[node] || {};
  company[node][".read"] = memberRead;
  company[node][".write"] = `${activeMember} && (${profile}.child('tipo').val() === 'admin' || ${profile}.child('cargo').val() === 'Gerente' || ${profile}.child('cargo').val() === 'GERENTE' || ${allowed})`;
}

const mirrorUser = company.usuarios.$uid;
mirrorUser[".read"] = `auth != null && (auth.uid === $uid || (${activeAdmin}))`;
mirrorUser[".write"] = `auth != null && ((${selfCreate.replaceAll("data.", "data.")}) || (${selfUpdate}) || (${activeAdmin} && newData.exists() && newData.child('empresaId').val() === $empresaId && (!data.exists() || data.child('empresaId').val() === $empresaId)) || (${platformAdmin}))`;
mirrorUser[".validate"] = "newData.hasChildren(['empresaId', 'email', 'ativo', 'tipo', 'cargo', 'funcionario']) && newData.child('empresaId').val() === $empresaId";

const mirrorEmployee = company.funcionarios.$uid;
mirrorEmployee[".read"] = activeAdmin;
mirrorEmployee[".write"] = `${platformAdmin} || (${activeAdmin} && newData.exists() && newData.child('empresaId').val() === $empresaId && (!data.exists() || data.child('empresaId').val() === $empresaId)) || (auth != null && ${selfCreate} && newData.child('funcionario').val() === true && newData.child('empresaId').val() === $empresaId)`;
mirrorEmployee[".validate"] = "newData.hasChildren(['empresaId', 'email', 'ativo', 'tipo', 'cargo', 'funcionario']) && newData.child('empresaId').val() === $empresaId && newData.child('funcionario').val() === true";

company.comentarios[".read"] = `${activeMember} && (${profile}.child('tipo').val() === 'admin' || ${profile}.child('permissoes').child('qualidade').val() === true || ${profile}.child('permissoes').child('relatorios').val() === true || ${profile}.child('cargo').val() === 'Técnica' || ${profile}.child('cargo').val() === 'Tecnica' || ${profile}.child('cargo').val() === 'TECNICA')`;

const audit = company.auditoriaUsuarios.$registroId;
audit[".write"] = `${activeMember} && !data.exists() && newData.exists() && (${profile}.child('tipo').val() === 'admin' || (newData.child('actorUid').val() === auth.uid && newData.child('targetUid').val() === auth.uid && newData.child('action').val() === 'LOGIN_APP'))`;
audit[".validate"] = "newData.hasChildren(['action', 'targetUid', 'actorUid', 'createdAt', 'empresaId']) && newData.child('empresaId').val() === $empresaId && newData.child('actorUid').val() === auth.uid";

const mealRequest = rules.solicitacoesRefeicaoEmpresas.$empresaId.$solicitacaoId;
const statusActorValidation = "(!data.exists() ? (newData.child('status').val() !== 'APROVADA' || newData.child('aprovadoPor').val() === auth.uid || (newData.child('aprovadoPor').val() === 'sistema' && newData.child('aprovacaoObrigatoria').val() === false)) : (newData.child('atualizadoPor').val() === auth.uid && newData.child('atualizadoEm').isNumber() && (newData.child('status').val() === data.child('status').val() || (newData.child('status').val() === 'APROVADA' && newData.child('aprovadoPor').val() === auth.uid) || ((newData.child('status').val() === 'RECUSADA' || newData.child('status').val() === 'CANCELADA') && newData.child('canceladoPor').val() === auth.uid) || (newData.child('status').val() === 'EM_PREPARO' && newData.child('atendidoPor').val() === auth.uid) || (newData.child('status').val() === 'SERVIDA' && newData.child('servidoPor').val() === auth.uid))))";
if (!mealRequest[".validate"].includes("newData.child('atualizadoPor').val() === auth.uid")) {
  mealRequest[".validate"] = `(${mealRequest[".validate"]}) && ${statusActorValidation}`;
}
for (const field of [
  "unidadeNome", "plantao", "criadoPorNome",
  "aprovadoPor", "aprovadoPorNome", "aprovadoPorCargo", "aprovadoEm",
  "atendidoPor", "atendidoPorNome", "atendimentoEm",
  "servidoPor", "servidoPorNome", "servidoEm",
  "canceladoPor", "canceladoPorNome", "canceladoEm"
]) {
  mealRequest[field] = { ".validate": "!data.exists() || newData.val() === data.val()" };
}
mealRequest.atualizadoPor = { ".validate": "!newData.exists() || newData.val() === auth.uid" };
mealRequest.atualizadoEm = { ".validate": "!newData.exists() || newData.isNumber()" };

const mealEvents = rules.notificacoesSolicitacoesRefeicao.$empresaId.$eventoId;
mealEvents[".write"] = `${activeMember} && !data.exists() && newData.exists() && newData.child('criadoPor').val() === auth.uid && root.child('solicitacoesRefeicaoEmpresas').child($empresaId).child(newData.child('solicitacaoId').val()).exists() && (root.child('solicitacoesRefeicaoEmpresas').child($empresaId).child(newData.child('solicitacaoId').val()).child('criadoPor').val() === auth.uid || root.child('solicitacoesRefeicaoEmpresas').child($empresaId).child(newData.child('solicitacaoId').val()).child('atualizadoPor').val() === auth.uid)`;
for (const field of ["id", "solicitacaoId", "empresaId", "unidadeId", "setorId", "plantao", "refeicao", "status", "criadoPor", "criadoEm", "processada"]) {
  mealEvents[field] = mealEvents[field] || { ".validate": "newData.exists()" };
}
mealEvents.$other = { ".validate": false };

const censusRoot = rules.censosAlimentaresEmpresas = rules.censosAlimentaresEmpresas || {};
const censusCompany = censusRoot.$empresaId = censusRoot.$empresaId || {};
const censusDate = censusCompany.$data = censusCompany.$data || {};
const censusRecord = censusDate.$registroId = censusDate.$registroId || {};
const censusManager = `${activeMember} && (${profile}.child('tipo').val() === 'admin' || ${profile}.child('cargo').val() === 'Gerente' || ${profile}.child('cargo').val() === 'GERENTE' || ${profile}.child('cargo').val() === 'Técnica em Nutrição' || ${profile}.child('cargo').val() === 'Técnica' || ${profile}.child('cargo').val() === 'TECNICA' || ${profile}.child('permissoes').child('censoAlimentarGerenciar').val() === true)`;
const censusAttendant = `${activeMember} && (data.child('unidadeId').val() === ${profile}.child('unidadeId').val() || data.child('unidadeId').val() === ${profile}.child('unidadeCodigo').val()) && (${profile}.child('cargo').val() === 'Copeira' || ${profile}.child('cargo').val() === 'Copeira (5x2)' || ${profile}.child('cargo').val() === 'Copeiro Noturno' || ${profile}.child('permissoes').child('censoAlimentarAtender').val() === true)`;
censusDate[".indexOn"] = ["unidadeId", "status", "refeicao", "plantao"];
censusDate[".read"] = `${censusManager} || (${activeMember} && (${profile}.child('cargo').val() === 'Copeira' || ${profile}.child('cargo').val() === 'Copeira (5x2)' || ${profile}.child('cargo').val() === 'Copeiro Noturno' || ${profile}.child('permissoes').child('censoAlimentarAtender').val() === true) && query.orderByChild === 'unidadeId' && (query.equalTo === ${profile}.child('unidadeId').val() || query.equalTo === ${profile}.child('unidadeCodigo').val()))`;
censusRecord[".read"] = `${censusManager} || ${censusAttendant}`;
censusRecord[".write"] = `${platformAdmin} || (${censusManager} && newData.exists() && newData.child('empresaId').val() === $empresaId) || (data.exists() && newData.exists() && ${censusAttendant})`;
censusRecord[".validate"] = "newData.hasChildren(['id', 'empresaId', 'unidadeId', 'data', 'setorId', 'pessoaTipo', 'nomeExibicao', 'refeicao', 'dieta', 'status', 'origem', 'sincronizadoEm']) && newData.child('id').val() === $registroId && newData.child('empresaId').val() === $empresaId && newData.child('data').val() === $data && newData.child('nomeExibicao').isString() && newData.child('nomeExibicao').val().length >= 1 && newData.child('nomeExibicao').val().length <= 80 && (!data.exists() || (newData.child('atualizadoPor').val() === auth.uid && newData.child('atualizadoEm').isNumber()))";
for (const field of ["id", "empresaId", "unidadeId", "unidadeNome", "data", "setorId", "setorNome", "leito", "pessoaTipo", "nomeExibicao", "identificadorOrigem", "refeicao", "horarioPrevisto", "plantao", "dieta", "observacaoOperacional", "origem", "chaveOrigem", "sincronizadoEm"]) {
  censusRecord[field] = { ".validate": "!data.exists() || newData.val() === data.val()" };
}
censusRecord.status = { ".validate": "(newData.val() === 'PENDENTE' || newData.val() === 'SERVIDO' || newData.val() === 'NAO_SERVIDO' || newData.val() === 'SUSPENSO' || newData.val() === 'CANCELADO' || newData.val() === 'ALTA' || newData.val() === 'TRANSFERIDO') && (!data.exists() ? newData.val() === 'PENDENTE' : (newData.val() === data.val() || (data.val() === 'PENDENTE' && (newData.val() === 'SERVIDO' || newData.val() === 'NAO_SERVIDO' || newData.val() === 'SUSPENSO' || newData.val() === 'CANCELADO' || newData.val() === 'ALTA' || newData.val() === 'TRANSFERIDO'))))" };
censusRecord.atualizadoPor = { ".validate": "!newData.exists() || newData.val() === auth.uid" };
censusRecord.atualizadoEm = { ".validate": "!newData.exists() || newData.isNumber()" };
censusRecord.servidoPor = { ".validate": "!newData.exists() || ((!data.exists() || newData.val() === data.val()) && newData.val() === auth.uid)" };
censusRecord.servidoEm = { ".validate": "!newData.exists() || (!data.exists() && newData.isNumber()) || newData.val() === data.val()" };

const version = rules.configuracoes.versao;
version[".write"] = platformAdmin;

fs.writeFileSync(rulesPath, `${JSON.stringify(document, null, 2)}\n`, "utf8");
console.log("Regras Firebase endurecidas.");
