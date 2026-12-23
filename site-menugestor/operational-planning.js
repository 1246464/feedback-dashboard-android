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
  const api = { normalize, measure, validDate, purchase, supply, recipeDemands };
  if (typeof module !== "undefined" && module.exports) module.exports = api;
  else root.OperationalPlanning = api;
})(typeof globalThis !== "undefined" ? globalThis : this);
