// Rebuild only the stage-2 access nodes, preserving unrelated validation rules.
const fs = require('node:fs');
const {roles, defaults, collections} = require('../site-menugestor/access-policy.js');
const file = require('node:path').join(__dirname, '../database.rules.json');
const document = JSON.parse(fs.readFileSync(file, 'utf8'));
const r = document.rules, company = r.empresas.$empresaId;
const u = "root.child('usuarios').child(auth.uid)";
const field = key => `${u}.child('${key}')`;
const role = group => '(' + roles[group].map(v => `${field('cargo')}.val() === '${v}'`).join(' || ') + ')';
const manager = `(${field('tipo')}.val() === 'admin' || ${role('manager')})`;
const active = `auth != null && ${field('empresaId')}.val() === $empresaId && ${field('ativo')}.val() === true && ${field('excluido')}.val() !== true`;
function permission(key) {
  const p = `${field('permissoes')}.child('${key}')`, legacy = `${field('permissions')}.child('${key}')`;
  const fallback = (defaults[key] || []).includes('all') ? 'true' : `(${manager}${(defaults[key] || []).map(g => ' || '+role(g)).join('')})`;
  const group = key.startsWith('solicitacoesRefeicao') ? 'solicitacoesRefeicao' : key.startsWith('censoAlimentar') ? 'censoAlimentar' : null;
  const parent = group ? `${field('permissoes')}.child('${group}')` : null;
  const oldParent = group ? `${field('permissions')}.child('${group}')` : null;
  const guard = group ? `(${parent}.exists() ? ${parent}.val() === true : (!${oldParent}.exists() || ${oldParent}.val() === true)) && ` : '';
  return `(${guard}(${p}.exists() ? ${p}.val() === true : (${legacy}.exists() ? ${legacy}.val() === true : ${fallback})))`;
}
function unit(value) {
  return `(${manager} || (${value} != null && ${value} !== '' && (${value} === ${field('unidadeId')}.val() || ${value} === ${field('unidadeCodigo')}.val() || ${field('unidadesAcesso')}.child(${value}).val() === true)))`;
}
function scoped(node, key, child = '$id') {
  const access = `(${active}) && ${permission(key)}`;
  node['.read'] = `${access} && (${manager} || (query.orderByChild === 'unidadeId' && ${unit('query.equalTo')}))`;
  delete node['.write'];
  node['.indexOn'] = [...new Set([...(Array.isArray(node['.indexOn']) ? node['.indexOn'] : []), 'unidadeId'])];
  node[child] ||= {};
  node[child]['.read'] = `${access} && ${unit("data.child('unidadeId').val()")}`;
  // Check both versions: changing unitId must never launder a foreign record.
  node[child]['.write'] = `${access} && (!data.exists() || ${unit("data.child('unidadeId').val()")}) && (!newData.exists() || ${unit("newData.child('unidadeId').val()")}) && (${manager} || (!newData.exists() || (newData.child('unidadeId').isString() && newData.child('unidadeId').val() !== '')))`;
}
// A parent read would bypass every module permission and unit restriction below it.
company['.read'] = false;
for (const [node, key] of Object.entries(collections)) scoped(company[node], key);
const planning = company.planejamentoDesperdicio;
planning['.read'] = `(${active}) && ${permission('planejamentoSemanal')} && ${manager}`;
planning['.write'] = `(${active}) && ${permission('planejamentoSemanal')} && ${manager}`;
planning.$data = {$turno: {unidades: {$unidadeId: {
  '.read': `(${active}) && ${permission('planejamentoSemanal')} && ${unit('$unidadeId')}`,
  '.write': `(${active}) && ${permission('planejamentoSemanal')} && ${unit('$unidadeId')} && (!newData.exists() || newData.child('unidadeId').val() === $unidadeId)`
}}}};
for (const [node, date, item, key] of [
  ['listaCompras', '$periodo', '$item', 'compras'],
  ['movimentacoesEstoque', '$data', '$movimento', 'estoque']
]) {
  company[node]['.read'] = `(${active}) && ${manager} && ${permission(key)}`;
  scoped(company[node][date], key, item);
}
// Directory metadata is shared inside a company; personal profiles require user management.
for (const node of ['usuarios', 'funcionarios']) company[node]['.read'] = `(${active}) && ${permission('usuarios')} && ${manager}`;
for (const node of ['configuracoes']) {
  // Operational configuration is read by the Android app; editing remains restricted.
  company[node]['.write'] = `(${active}) && ${permission('configuracoes')} && ${manager}`;
}
for (const node of ['unidades', 'setores']) company[node]['.write'] = `(${active}) && ${manager} && ${permission('configuracoes')}`;
for (const node of ['cardapios', 'cardapios_turno', 'mudancas_cardapio']) {
  company[node]['.read'] = `(${active}) && ${permission('cardapios')}`;
  company[node]['.write'] = `(${active}) && ${permission('cardapios')} && (${manager} || ${field('funcionario')}.val() === true)`;
}
for (const key of ['nome','empresaNome','id','ativo','cidade','documento','cnpj','telefone','plano','valorPlano','codigoCadastro','status','statusEmpresa','criadoEm','ultimaAtualizacao','atualizadoEm','razaoSocial','inscricaoEstadual','responsavel','email','estado','criadoPor']) {
  company[key] ||= {};
  company[key]['.read'] = active;
  company[key]['.write'] = `(${active}) && ${manager} && ${permission('configuracoes')}`;
}
for (const [node, key] of Object.entries({historicoIndicadores:'relatorios',clientes:'usuarios',faturas:'financeiro',integracoes:'configuracoes',logsIntegracoes:'configuracoes'})) {
  company[node] ||= {};
  company[node]['.read'] = `(${active}) && ${manager} && ${permission(key)}`;
}
// A denied flag also applies to the existing business workflows. Keep transition validators.
for (const [node, key] of [['dadosFinanceirosEmpresas','financeiro'],['dadosQualidadeEmpresas','qualidade']]) {
  r[node].$empresaId['.read'] = `(${active}) && ${permission(key)} && ${manager}`;
  r[node].$empresaId['.write'] = `(${active}) && ${permission(key)} && ${manager}`;
}
// Profile managers may edit grants; a user cannot grant access by changing aliases.
for (const node of [r.usuarios.$uid, r.funcionarios.$uid, company.usuarios.$uid, company.funcionarios.$uid]) {
  const selfFields = ['empresaId','tipo','cargo','funcionario','permissoes','permissions','unidadesAcesso','unidadeId','unidadeCodigo','role','unitId','unitAccess','ativo','active','excluido','deleted','perfil','papel'];
  const suffix = ` && (auth.token.platformAdmin === true || ${permission('usuarios')} || (auth.uid === $uid && (!data.exists() || (${selfFields.map(k=>`newData.child('${k}').val() === data.child('${k}').val()`).join(' && ')}))))`;
  if (!node['.write'].endsWith(suffix)) node['.write'] = `(${node['.write']})` + suffix;
}
for (const node of [r.usuarios.$uid, r.funcionarios.$uid]) {
  const suffix = ` && (auth.uid === $uid || auth.token.platformAdmin === true || ${permission('usuarios')})`;
  if (!node['.read'].endsWith(suffix)) node['.read'] = `(${node['.read']})` + suffix;
}
for (const node of [company.usuarios.$uid, company.funcionarios.$uid]) {
  node['.read'] = `auth != null && (auth.uid === $uid || ((${active}) && ${manager} && ${permission('usuarios')}))`;
}
// Leaf writes preserve the permission maps during a personal profile edit.
const ownProfile = "auth != null && auth.uid === $uid && data.parent().exists() && root.child('usuarios').child($uid).child('ativo').val() === true && root.child('usuarios').child($uid).child('excluido').val() !== true";
const ownCompanyProfile = ownProfile + " && root.child('usuarios').child($uid).child('empresaId').val() === $empresaId && data.parent().child('empresaId').val() === $empresaId";
for (const [node, owner] of [[r.usuarios.$uid, ownProfile], [company.usuarios.$uid, ownCompanyProfile]]) {
  node.nome = {'.write': owner + ' && newData.isString()'};
  node.fcmToken = {'.write': owner + ' && (!newData.exists() || newData.isString())'};
}
function gate(node, expression) {
  const suffix = ` && (${expression})`;
  if (!node['.write'].endsWith(suffix)) node['.write'] = `(${node['.write']})` + suffix;
}
const meal = r.solicitacoesRefeicaoEmpresas.$empresaId;
const mealPermission = ['solicitacoesRefeicaoAprovar','solicitacoesRefeicaoAtender','solicitacoesRefeicaoGerenciar'].map(permission).join(' || ');
meal['.read'] = `(${active}) && (${mealPermission}) && (${manager} || (query.orderByChild === 'unidadeId' && ${unit('query.equalTo')}))`;
const request = meal.$solicitacaoId;
request['.read'] = `(${active}) && ${unit("data.child('unidadeId').val()")} && (data.child('criadoPor').val() === auth.uid || ${mealPermission})`;
const createDeny = `${field('permissoes')}.child('solicitacoesRefeicaoCriar').val() !== false && (${field('permissoes')}.child('solicitacoesRefeicaoCriar').exists() || ${field('permissions')}.child('solicitacoesRefeicaoCriar').val() !== false)`;
gate(request, `${unit("newData.child('unidadeId').val()")} && (!data.exists() || ${unit("data.child('unidadeId').val()")}) && (!data.exists() ? (${createDeny}) : (${permission('solicitacoesRefeicaoGerenciar')} || ((newData.child('status').val() === 'APROVADA' || newData.child('status').val() === 'RECUSADA') ? ${permission('solicitacoesRefeicaoAprovar')} : ${permission('solicitacoesRefeicaoAtender')})))`);
request.status['.validate'] = `(newData.val() === 'PENDENTE_APROVACAO' || newData.val() === 'APROVADA' || newData.val() === 'RECUSADA' || newData.val() === 'EM_PREPARO' || newData.val() === 'SERVIDA' || newData.val() === 'CANCELADA') && (!data.exists() ? (newData.val() === 'PENDENTE_APROVACAO' || (newData.val() === 'APROVADA' && root.child('empresas').child($empresaId).child('configuracoes').child('solicitacoesRefeicao').child('exigirAprovacaoClinica').val() !== true)) : (newData.val() === data.val() || (${unit("data.parent().child('unidadeId').val()")} && (${permission('solicitacoesRefeicaoGerenciar')} || (data.val() === 'PENDENTE_APROVACAO' && (newData.val() === 'APROVADA' || newData.val() === 'RECUSADA') && ${permission('solicitacoesRefeicaoAprovar')}) || (((data.val() === 'APROVADA' && (newData.val() === 'EM_PREPARO' || newData.val() === 'CANCELADA')) || (data.val() === 'EM_PREPARO' && (newData.val() === 'SERVIDA' || newData.val() === 'CANCELADA'))) && ${permission('solicitacoesRefeicaoAtender')})))))`;
const census = r.censosAlimentaresEmpresas.$empresaId.$data;
const censusPermission = `(${permission('censoAlimentarAtender')} || ${permission('censoAlimentarGerenciar')})`;
census['.read'] = `(${active}) && ${censusPermission} && (${manager} || (query.orderByChild === 'unidadeId' && ${unit('query.equalTo')}))`;
census.$registroId['.read'] = `(${active}) && ${censusPermission} && ${unit("data.child('unidadeId').val()")}`;
gate(census.$registroId, `auth.token.platformAdmin === true || (${censusPermission} && ${unit("newData.child('unidadeId').val()")} && (!data.exists() || ${unit("data.child('unidadeId').val()")}))`);
const oldCensusUnit = `(data.child('unidadeId').val() === ${field('unidadeId')}.val() || data.child('unidadeId').val() === ${field('unidadeCodigo')}.val())`;
census.$registroId['.write'] = census.$registroId['.write'].split(oldCensusUnit).join(unit("data.child('unidadeId').val()"));
for (const node of ['reservas','escolhas','avaliacoes']) {
  const key = node === 'avaliacoes' ? 'qualidade' : 'reservas';
  // These legacy date-indexed nodes retain their shape until the data-contract stage.
  company[node]['.read'] = `(${active}) && ${permission(key)}`;
  for (const item of Object.values(company[node].$data)) if (item && typeof item === 'object' && item['.write']) gate(item, `(${active}) && ${permission(node === 'avaliacoes' ? 'cardapios' : key)}`);
}
fs.writeFileSync(file, JSON.stringify(document, null, 2)+'\n');
