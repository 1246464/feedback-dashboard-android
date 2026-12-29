(function (root) {
  'use strict';
  // Permission flags govern the module; unit grants only narrow the data scope.
  const planModules = Object.freeze({
    cardapios: "Cardápios", reservas: "Reservas", planejamentoSemanal: "Planejamento semanal",
    producao: "Produção e destinos", estoque: "Estoque", compras: "Compras", entregas: "Entregas",
    qualidade: "Qualidade e avaliações", financeiro: "Financeiro e notas fiscais",
    relatorios: "Relatórios e análises", passagemTurno: "Passagem de turno",
    solicitacoesRefeicao: "Refeições extras", censoAlimentar: "Censo alimentar"
  });
  const moduleKey = key => key.startsWith("solicitacoesRefeicao") ? "solicitacoesRefeicao"
    : key.startsWith("censoAlimentar") ? "censoAlimentar" : key;
  const planAllows = (packageId, pack, key) => !packageId || !Object.hasOwn(planModules, moduleKey(key))
    || pack?.modulos?.[moduleKey(key)] === true;
  async function readPlan(db, company) {
    const id = (await db.ref(`assinaturasMenuGestor/${company}`).get()).val();
    const pack = id ? (await db.ref(`pacotesMenuGestor/${id}`).get()).val() : null;
    return { id, pack };
  }

  const roles = {
    manager: ['GERENTE', 'Gerente', 'admin', 'Administrador', 'ADMINISTRADOR'],
    lead: ['TECNICA', 'Técnica', 'Tecnica', 'Técnica em Nutrição', 'LIDER_COZINHA', 'Líder de Cozinha'],
    stock: ['ESTOQUISTA', 'Estoquista'],
    kitchen: ['COZINHEIRO', 'Cozinheiro', 'AUXILIAR', 'Auxiliar de Cozinha', 'MEIO_OFICIAL_PLANTAO', 'Meio Oficial (Plantão)', 'MEIO_OFICIAL_5X2', 'Meio Oficial (5x2)'],
    service: ['COPEIRA', 'Copeira', 'COPEIRA_5X2', 'Copeira (5x2)', 'COPEIRO_NOTURNO', 'Copeiro Noturno'],
    doctor: ['Médico', 'Medico', 'MEDICO', 'Doutor']
  };
  const defaults = {
    cardapios: ['all'], notificacoes: ['all'], reservas: ['all'],
    planejamentoSemanal: ['lead', 'stock'], producao: ['lead', 'kitchen'],
    estoque: ['lead', 'stock', 'kitchen'], compras: ['lead', 'stock'], entregas: ['lead', 'stock'],
    qualidade: ['lead', 'stock', 'kitchen', 'service'], relatorios: ['lead', 'stock'],
    passagemTurno: ['lead', 'kitchen'], usuarios: [], financeiro: [], configuracoes: [],
    solicitacoesRefeicaoCriar: [], solicitacoesRefeicaoAprovar: ['doctor'],
    solicitacoesRefeicaoAtender: ['service'], solicitacoesRefeicaoGerenciar: ['lead'],
    censoAlimentarAtender: ['service'], censoAlimentarGerenciar: ['lead']
  };
  const collections = {
    ingredientes: 'estoque', tarefasPreparo: 'producao', passagemTurno: 'passagemTurno',
    fichasTecnicas: 'qualidade', desperdicios: 'qualidade', pedidos: 'compras',
    entregas: 'entregas', notasFiscais: 'financeiro', perCapitas: 'planejamentoSemanal',
    producaoMapas: 'producao', destinosProducao: 'producao', producao: 'producao',
    cardapioRotativo: 'planejamentoSemanal'
  };
  function active(p) { return p?.ativo === true && p.excluido !== true; }
  function manager(p) { return p?.tipo === 'admin' || roles.manager.includes(p?.cargo); }
  function allowed(p, key) {
    if (!active(p) || !planAllows(p.packageId, p.companyPackage, key)) return false;
    const group = key.startsWith('solicitacoesRefeicao') ? 'solicitacoesRefeicao' : key.startsWith('censoAlimentar') ? 'censoAlimentar' : null;
    if (group && group !== key) {
      const parent = p.permissoes?.[group] ?? p.permissions?.[group];
      if (parent !== undefined && parent !== null && parent !== true) return false;
    }
    const value = p.permissoes?.[key] ?? p.permissions?.[key];
    if (value !== undefined && value !== null) return value === true;
    return manager(p) || (defaults[key] || []).some(group => group === 'all' || roles[group].includes(p.cargo));
  }
  function units(p) {
    if (!active(p)) return [];
    const grants = p.unidadesAcesso || {};
    return [...new Set([p.unidadeId, p.unidadeCodigo, ...Object.keys(grants).filter(k => grants[k] === true)])]
      .filter(k => typeof k === 'string' && k.length > 0 && !/[.#$\[\]\/]/.test(k));
  }
  function unitAllowed(p, id) { return active(p) && (manager(p) || units(p).includes(id)); }
  function snapshot(value, key = '') {
    return {key, val: () => value ?? null, exists: () => value !== null && value !== undefined,
      child: path => snapshot(String(path).split('/').reduce((v, k) => v?.[k], value), String(path).split('/').pop()),
      forEach: fn => { for (const [k, v] of Object.entries(value || {})) if (fn(snapshot(v, k)) === true) return true; return false; }};
  }
  function sources(db, companyId, p, censusDate, destinationDate = censusDate, menuDate = "") {
    const result = [], base = `empresas/${companyId}`;
    const add = (path, target, scope = false) => {
      const ids = scope && !manager(p) ? units(p) : [null];
      ids.forEach(id => {
        let ref = db.ref(path);
        if (id !== null) ref = ref.orderByChild('unidadeId').equalTo(id);
        result.push({key: `${target}:${id ?? '*'}`, target, merge: scope, ref, label: target});
      });
    };
    for (const node of ['nome','empresaNome','ativo','cidade','documento','cnpj','telefone','plano','valorPlano','codigoCadastro','unidades','setores','configuracoes','razaoSocial','inscricaoEstadual','responsavel','email','estado','criadoPor','criadoEm','ultimaAtualizacao','atualizadoEm','status','statusEmpresa','id']) add(`${base}/${node}`, `empresa/${node}`);
    for (const [node,key] of Object.entries(collections)) if (allowed(p,key)) add(`${base}/${node}`, `empresa/${node}`, true);
    for (const [node,key] of Object.entries({cardapios:'cardapios',cardapios_turno:'cardapios',mudancas_cardapio:'cardapios',reservas:'reservas',escolhas:'reservas',avaliacoes:'qualidade',sugestoes:'qualidade'})) {
      if (allowed(p,key)) add(`${base}/${node}`, `empresa/${node}`);
    }
    if (allowed(p, 'cardapios')) {
      const staff = p.funcionario === true;
      for (const node of ['cardapiosPublicados', 'cardapiosRascunhos']) {
        const target = `empresa/${node}`;
        if (manager(p)) add(`${base}/${node}`, target);
        else if (node === 'cardapiosPublicados' || staff) {
          const ids = node === 'cardapiosPublicados' ? new Set(['_todas', ...units(p)]) : units(p).filter(id => id !== '_todas');
          for (const id of ids) result.push({key: `${target}:${id}`, target, scopeKey: id,
            merge: true, ref: db.ref(`${base}/${node}/${id}`), label: target});
        }
      }
    }
    if (manager(p)) for (const [node,key] of Object.entries({usuarios:'usuarios',funcionarios:'usuarios',auditoriaUsuarios:'usuarios',solicitacoesExclusao:'usuarios',historicoIndicadores:'relatorios',clientes:'usuarios',faturas:'financeiro',integracoes:'configuracoes',logsIntegracoes:'configuracoes',movimentacoesEstoque:'estoque'})) {
      if (allowed(p,key)) add(`${base}/${node}`, `empresa/${node}`);
    }
    if (manager(p) && allowed(p,'financeiro')) add(`dadosFinanceirosEmpresas/${companyId}/apuracoesCusto`, 'costRecordsSnap');
    if (manager(p) && allowed(p,'qualidade')) add(`dadosQualidadeEmpresas/${companyId}/auditorias`, 'qualityAuditsSnap');
    if (['solicitacoesRefeicaoCriar','solicitacoesRefeicaoAprovar','solicitacoesRefeicaoAtender','solicitacoesRefeicaoGerenciar'].some(k=>allowed(p,k))) add(`solicitacoesRefeicaoEmpresas/${companyId}`, 'mealRequestsSnap', true);
    if (allowed(p,'censoAlimentarGerenciar') || allowed(p,'censoAlimentarAtender')) {
      add(`censosAlimentaresEmpresas/${companyId}/${censusDate}`, 'censusSnap', true);
      if (destinationDate !== censusDate && (allowed(p,'producao') || (menuDate === destinationDate && allowed(p,'cardapios')))) {
        add(`censosAlimentaresEmpresas/${companyId}/${destinationDate}`, 'destinationCensusSnap', true);
      }
      if (menuDate && menuDate !== censusDate && menuDate !== destinationDate && allowed(p,'cardapios')) {
        add(`censosAlimentaresEmpresas/${companyId}/${menuDate}`, 'menuCensusSnap', true);
      }
    }
    return result;
  }
  function assemble(definitions, values) {
    const targets = {};
    for (const source of definitions) {
      const value = values[source.key]?.val();
      if (value == null) continue;
      targets[source.target] = source.merge
        ? {...targets[source.target], ...(source.scopeKey ? {[source.scopeKey]: value} : value)} : value;
    }
    const empresa = {}, result = {};
    for (const [target,value] of Object.entries(targets)) {
      if (target.startsWith('empresa/')) empresa[target.slice(8)] = value;
      else result[target] = snapshot(value);
    }
    result.empresaSnap = snapshot(Object.keys(empresa).length ? empresa : null);
    return result;
  }
  const api = {planModules, planAllows, readPlan, roles, defaults, collections, active, manager, allowed, units, unitAllowed, snapshot, sources, assemble};
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.MenuGestorAccess = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
