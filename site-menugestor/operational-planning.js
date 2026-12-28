(function (root) {
  "use strict";
  const normalize = value => String(value ?? "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").trim().toLowerCase().replace(/\s+/g, " ");
  const measure = value => ({ quilo: "kg", quilos: "kg", litro: "l", litros: "l", lt: "l", und: "un", unidade: "un", unidades: "un" }[normalize(value)] || normalize(value));
  const validDate = value => /^\d{4}-\d{2}-\d{2}$/.test(value || "") && !Number.isNaN(Date.parse(value)) && new Date(value).toISOString().slice(0, 10) === value;
  const quantity = value => value !== null && value !== "" && value !== undefined && Number.isFinite(Number(value)) && Number(value) >= 0;
  function purchase(demands, lots) {
    const balance = lots.map(l => ({ ...l, remaining: Number(l.quantity), expires: l.expires || "9999-12-31" }))
      .sort((a, b) => a.expires.localeCompare(b.expires));
    const result = { demand: 0, stockUsed: 0, incomingUsed: 0, buy: 0 };
    for (const d of [...demands].sort((a, b) => a.date.localeCompare(b.date))) {
      if (!validDate(d.date) || !quantity(d.quantity)) throw new Error("Demanda inválida");
      let need = Number(d.quantity);
      result.demand += need;
      for (const l of balance) {
        if (!quantity(l.quantity) || !validDate(l.available) || !validDate(l.expires)) throw new Error("Lote inválido");
        if (l.available > d.date || l.expires < d.date) continue;
        const used = Math.min(need, l.remaining);
        l.remaining -= used; need -= used;
        result[l.incoming ? "incomingUsed" : "stockUsed"] += used;
      }
      result.buy += need;
    }
    return result;
  }
  function recipeDemands(components, sheets, unitId) {
    return components.flatMap(c => {
      const sheet = sheets.find(s => s.unidadeId === unitId && normalize(s.status) === "aprovada"
        && (c.sheetId ? s.id === c.sheetId : normalize(s.nome) === normalize(c.name)));
      if (!sheet) return [c];
      const yieldCount = Number(sheet.rendimentoPorcoes);
      const parts = String(sheet.ingredientes || "").split(/[;\n]+/).map(v => v.trim()).filter(Boolean);
      const parsed = parts.map(part => part.match(/^(.+?)\s+(\d+(?:[.,]\d+)?)\s+(kg|g|l|ml|lt|un|und|pct|caixa)$/i));
      if (!(yieldCount > 0) || !quantity(c.portions) || !parts.length || parsed.some(p => !p))
        return [{ ...c, incompleteRecipe: true }];
      return parsed.map(p => ({ name: p[1].trim(), unit: measure(p[3]),
        needed: Number(p[2].replace(",", ".")) * Number(c.portions) / yieldCount,
        label: `${c.label} · ficha ${sheet.nome}` }));
    });
  }
  function supply(components, products, deliveries, unitId, date, today) {
    // Nunca inferir a unidade pelo primeiro produto ou atribuir registros legados sem escopo.
    if (!unitId || !validDate(date) || !validDate(today)) return components.map(c => ({ ...c,
      stock: 0, incoming: 0, buy: null, status: "Revisar dados", confidence: "Baixa",
      explanation: "Informe unidade operacional e data válidas para calcular abastecimento." }));
    const groups = new Map();
    for (const c of components) {
      const key = normalize(c.name) + "|" + measure(c.unit);
      const g = groups.get(key) || { ...c, label: [], needed: 0 };
      g.label.push(c.label); g.needed += Number(c.needed) || 0;
      g.incompleteRecipe ||= Boolean(c.incompleteRecipe); groups.set(key, g);
    }
    return [...groups.values()].map(g => {
      const matches = products.filter(p => p.unidadeId === unitId && normalize(p.nomeIngrediente || p.nome) === normalize(g.name) && measure(p.unidade) === measure(g.unit));
      const pendingDeliveries = deliveries.filter(d => d.unidadeId === unitId && normalize(d.item) === normalize(g.name)
        && measure(d.unidade) === measure(g.unit) && (["confirmada", "em transporte"].includes(normalize(d.status)) || (normalize(d.status) === "entregue parcial" && d.confirmada === true))
        && validDate(d.dataIso) && d.dataIso >= today && d.dataIso <= date
        && quantity(d.qtdPedida) && quantity(d.qtdEntregue ?? 0) && Number(d.qtdPedida) >= Number(d.qtdEntregue || 0));
      const lots = [];
      let incomplete = false;
      for (const p of matches) {
        if (["vencido", "faltando", "bloqueado"].includes(normalize(p.status))) continue;
        const expires = p.dataValidade || p.validade || "";
        const q = p.estoqueNumero ?? p.quantidadeNumero;
        if (!quantity(q) || (expires && !validDate(expires))) { incomplete = true; continue; }
        if (!expires) incomplete = true;
        lots.push({ available: today, expires, quantity: q, incoming: false });
      }
      for (const d of pendingDeliveries) {
        if (d.dataValidade && !validDate(d.dataValidade)) { incomplete = true; continue; }
        if (!d.dataValidade) incomplete = true;
        lots.push({ available: d.dataIso, expires: d.dataValidade || "", quantity: Number(d.qtdPedida) - Number(d.qtdEntregue || 0), incoming: true });
      }
      const r = purchase([{ date, quantity: g.needed }], lots);
      const linked = matches.length > 0;
      return { ...g, label: g.label.join(" + "), product: matches[0], pendingDeliveries,
        stock: r.stockUsed, incoming: r.incomingUsed, buy: linked && !g.incompleteRecipe ? r.buy : null,
        status: !linked ? "Vincular ingrediente" : g.incompleteRecipe || incomplete ? "Revisar dados" : r.buy > 0 ? "Comprar" : r.incomingUsed > 0 ? "Em entrega" : "Em estoque",
        confidence: incomplete || !linked || g.incompleteRecipe ? "Baixa" : "Média",
        explanation: (!linked || g.incompleteRecipe ? "Compra não calculada: revise a ficha aprovada (ingrediente, quantidade, medida e rendimento) e o vínculo exato com o estoque. "
          : `${r.demand.toLocaleString("pt-BR")} necessários − ${r.stockUsed.toLocaleString("pt-BR")} de estoque utilizável − ${r.incomingUsed.toLocaleString("pt-BR")} de entregas confirmadas = ${r.buy.toLocaleString("pt-BR")} ${g.unit}. `)
          + (incomplete ? "Há dados de saldo ou validade incompletos. " : "")
          + "Itens repetidos somados; cada saldo é usado uma única vez. Confiança indica completude dos dados, não probabilidade de acerto."
      };
    });
  }
  const mealNames = ["Café da manhã", "Almoço", "Lanche", "Jantar", "Ceia"];

  function mealKey(value) {
    const label = normalize(value);
    if (["tarde", "almoco"].includes(label)) return "almoco";
    if (["noite", "janta", "jantar"].includes(label)) return "jantar";
    if (label === "cafe da tarde") return "lanche";
    return label;
  }

  function mealAudience(value) {
    const label = normalize(value);
    if (label.includes("extra")) return "extra";
    if (label.includes("acompanhante")) return "acompanhante";
    if (label.includes("paciente")) return "paciente";
    if (label.includes("colaborador")) return "colaborador";
    return "outro";
  }

  function consolidatedMeals({ plans, census, extras, units }) {
    const unitIds = new Map();
    for (const unit of units) {
      if (!unit.id) continue;
      unitIds.set(unit.id, unit.id);
      if (unit.codigo) unitIds.set(unit.codigo, unit.id);
    }
    const unitId = (value) => unitIds.get(value) || value;
    const sectorKey = (value) => normalize(String(value || "").replace(/_/g, " "));
    const groupKey = (item) => JSON.stringify([
      item.dataIso, item.unidadeId, mealKey(item.refeicao),
      sectorKey(item.setorDemanda || item.destino), normalize(item.dieta || "Geral"), mealAudience(item.publico)
    ]);
    const covered = new Map();
    const sourceGroups = new Map();
    const asQuantity = (value) => Number.isSafeInteger(Number(value)) && Number(value) > 0 ? Number(value) : 0;
    const manual = plans.filter((plan) => !["cancelado", "cancelada"].includes(normalize(plan.status)))
      .map((plan) => ({ ...plan, unidadeId: unitId(plan.unidadeId) }));
    for (const plan of manual) {
      if (!plan.unidadeId || !plan.dataIso || plan.adicionalAoCenso
          || normalize(plan.modalidade) === "transporte" || normalize(plan.publico).includes("extern")) continue;
      const key = groupKey(plan);
      covered.set(key, (covered.get(key) || 0) + asQuantity(plan.quantidade));
    }
    const register = (source, item) => {
      const amount = asQuantity(item.quantidade);
      if (!amount || !item.unidadeId || !validDate(item.dataIso) || !item.destino || !item.refeicao) return;
      const key = groupKey(item);
      const group = sourceGroups.get(key) || {
        ...item, id: source + ":" + key, origemDemanda: source, quantidade: 0
      };
      group.quantidade += amount;
      sourceGroups.set(key, group);
    };
    const seenCensus = new Set();
    for (const record of census) {
      if (!["PENDENTE", "SERVIDO"].includes(record.status) || !record.id || seenCensus.has(record.id)
          || !record.dieta || ["dieta pendente", "dieta a confirmar"].includes(normalize(record.dieta))) continue;
      seenCensus.add(record.id);
      register("Censo", {
        dataIso: record.data, unidadeId: unitId(record.unidadeId), unidadeNome: record.unidadeNome,
        refeicao: record.refeicao, destino: record.setorNome || record.setorId,
        publico: record.pessoaTipo === "ACOMPANHANTE" ? "Acompanhante local" : "Paciente local",
        dieta: record.dieta, quantidade: 1
      });
    }
    const seenExtras = new Set();
    for (const request of extras) {
      if (!["APROVADA", "EM_PREPARO", "SERVIDA"].includes(request.status)
          || !request.id || seenExtras.has(request.id)) continue;
      seenExtras.add(request.id);
      register("Extra aprovado", {
        dataIso: request.dataServico, unidadeId: unitId(request.unidadeId), unidadeNome: request.unidadeNome,
        refeicao: request.refeicao, destino: request.setorNome || request.setorId || request.local,
        publico: "Extra", dieta: request.dieta || "Geral", quantidade: request.quantidadeRefeicoes ?? 1
      });
    }
    const automatic = [];
    for (const [key, group] of sourceGroups) {
      const quantity = group.quantidade - (covered.get(key) || 0);
      if (quantity <= 0) continue;
      automatic.push({ ...group, quantidade: quantity, marmitas: quantity, granel: 0,
        modalidade: "Local", status: group.origemDemanda });
    }
    return [...manual, ...automatic];
  }

  const api = { normalize, measure, validDate, purchase, supply, recipeDemands, mealNames, mealKey, mealAudience, consolidatedMeals };
  if (typeof module !== "undefined" && module.exports) module.exports = api;
  else root.OperationalPlanning = api;
})(typeof globalThis !== "undefined" ? globalThis : this);
