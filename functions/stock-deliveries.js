const { allowsPackage } = require("./package-access");
const { createHash } = require("node:crypto");
const { active, key, manager, normalize, permission } = require("./account-policy");

class DeliveryStockError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

const deliveryRoles = new Set(["tecnica", "tecnica_em_nutricao", "lider_cozinha", "lider_de_cozinha", "estoquista"]);
const stockRoles = new Set([...deliveryRoles, "cozinheiro", "auxiliar", "auxiliar_de_cozinha",
  "meio_oficial_plantao", "meio_oficial_5x2"]);
const measures = new Map([["quilo", "kg"], ["quilos", "kg"], ["litro", "l"], ["litros", "l"],
  ["lt", "l"], ["und", "un"], ["unidade", "un"], ["unidades", "un"]]);
const measure = value => measures.get(normalize(value)) || normalize(value);
const fingerprint = parts => createHash("sha256").update(JSON.stringify(parts)).digest("hex");
const round = value => Number(value.toFixed(6));
const own = (values, id) => values && Object.hasOwn(values, id) ? values[id] : undefined;

function canUseUnit(profile, id) {
  return key(id) && (manager(profile) || profile.unidadeId === id || profile.unidadeCodigo === id
    || own(profile.unidadesAcesso, id) === true);
}

function stockBalance(product) {
  if (typeof product.quantidadeNumero === "number") return product.quantidadeNumero;
  const amount = String(product.quantidade ?? "").trim().split(/\s+/, 1)[0];
  return amount ? Number(amount.includes(",") ? amount.replaceAll(".", "").replace(",", ".") : amount) : NaN;
}

function recordedQuantity(company, delivery, id) {
  const confirmed = Number(delivery.qtdEnviadaEstoque ?? (delivery.enviadoAoEstoque ? delivery.qtdEntregue : 0));
  const receipt = own(company.recebimentosEstoque, id);
  if (receipt) return Math.max(confirmed, receipt.quantidade);
  const legacyQuantity = Object.values(company.movimentacoesEstoque || {}).flatMap(day => Object.values(day || {}))
    .filter(move => move.tipo === "ENTRADA" && move.entregaId === id)
    .reduce((sum, move) => sum + (Number(move.quantidadeInformada) || 0), 0);
  if (round(legacyQuantity) > confirmed) {
    throw new DeliveryStockError("failed-precondition", "Esta entrega tem uma entrada anterior sem confirmação. Confira o saldo e o histórico antes de reenviar.");
  }
  return confirmed;
}

function receiveDelivery(company, { id, requestedUnit, profile, uid, now }) {
  const delivery = own(company.entregas, id);
  if (!delivery) throw new DeliveryStockError("not-found", "Entrega não encontrada.");
  const unitId = delivery.unidadeId;
  if (unitId !== requestedUnit || !canUseUnit(profile, unitId)) {
    throw new DeliveryStockError("permission-denied", "A entrega está fora da unidade selecionada.");
  }
  const unit = own(company.unidades, unitId);
  const name = normalize(delivery.item);
  const deliveryMeasure = measure(delivery.unidade);
  const expiration = delivery.dataValidade || "";
  const delivered = Number(delivery.qtdEntregue);
  if (!unit || !name || !deliveryMeasure || !Number.isFinite(delivered) || delivered <= 0 || round(delivered) !== delivered) {
    throw new DeliveryStockError("failed-precondition", "Confira a unidade, o item, a medida e a quantidade da entrega.");
  }

  const stocked = recordedQuantity(company, delivery, id);
  if (!Number.isFinite(stocked) || stocked < 0) {
    throw new DeliveryStockError("failed-precondition", "Confira a quantidade já enviada ao estoque.");
  }
  const amount = round(delivered - stocked);
  if (amount <= 0) return { sent: stocked, alreadySent: true };

  const matches = Object.entries(company.ingredientes || {}).filter(([, product]) => product.unidadeId === unitId
    && normalize(product.nomeIngrediente || product.nome) === name && measure(product.unidade) === deliveryMeasure
    && (product.dataValidade || product.validade || "") === expiration);
  if (matches.length > 1) {
    throw new DeliveryStockError("failed-precondition", "Há mais de um item correspondente no estoque. Confira o cadastro antes de enviar.");
  }
  const [productId, product] = matches[0] || [
    "estoque_" + fingerprint([unitId, name, deliveryMeasure, expiration]),
    { nomeIngrediente: delivery.item, unidadeId: unitId, unidadeNome: unit.nome || unitId,
      categoria: delivery.categoria || "Geral", unidade: delivery.unidade, quantidadeNumero: 0,
      quantidadeMinima: 0, dataValidade: expiration, fornecedor: delivery.fornecedor || "" }
  ];
  if (!matches.length && own(company.ingredientes, productId)) {
    throw new DeliveryStockError("failed-precondition", "O cadastro do item mudou. Atualize o painel antes de reenviar.");
  }
  const previous = stockBalance(product);
  const next = round(previous + amount);
  if (!Number.isFinite(next) || previous < 0) {
    throw new DeliveryStockError("failed-precondition", "Confira o saldo atual do item no estoque.");
  }
  const operation = "entrega_" + fingerprint([id, delivered]);
  const responsible = profile.nome || "Painel web";
  const movement = {
    empresaId: profile.empresaId, unidadeId: unitId, ingredienteId: productId,
    ingredienteNome: product.nomeIngrediente || product.nome, entregaId: id, pedidoId: delivery.pedido || "",
    tipo: "ENTRADA", quantidadeInformada: amount, quantidadeAnterior: previous, quantidadeAtual: next,
    unidade: product.unidade, motivo: "Entrada por conferência de entrega", uid, responsavel: responsible, timestamp: now
  };
  return {
    sent: delivered, alreadySent: false,
    company: {
      ...company,
      ingredientes: { ...company.ingredientes, [productId]: { ...product, quantidadeNumero: next,
        quantidade: `${String(next).replace(".", ",")} ${product.unidade}`,
        status: next < Number(product.quantidadeMinima) ? "BAIXO" : "DISPONIVEL",
        responsavelVerificacao: responsible, timestampVerificacao: now,
        movimentos: { ...product.movimentos, [operation]: movement } } },
      entregas: { ...company.entregas, [id]: { ...delivery, qtdEnviadaEstoque: delivered, enviadoAoEstoque: true,
        status: delivery.status === "Atrasado" ? "Entregue parcial" : delivery.status || "Entregue parcial",
        atualizadoEm: now } },
      recebimentosEstoque: { ...company.recebimentosEstoque, [id]: { quantidade: delivered } }
    }
  };
}

function createDeliveryStockService(db) {
  return async request => {
    const uid = request.auth?.uid;
    if (!key(uid)) throw new DeliveryStockError("unauthenticated", "Entre na sua conta.");
    if (request.auth.token?.email_verified !== true) {
      throw new DeliveryStockError("permission-denied", "Confirme o e-mail da sua conta.");
    }
    const { empresaId, entregaId, unidadeId } = request.data || {};
    if (![empresaId, entregaId, unidadeId].every(key)) {
      throw new DeliveryStockError("invalid-argument", "Selecione uma entrega e sua unidade.");
    }
    const profile = (await db.ref(`usuarios/${uid}`).get()).val();
    const role = normalize(profile?.cargo);
    const isManager = manager(profile);
    if (!active(profile) || profile.empresaId !== empresaId || !canUseUnit(profile, unidadeId)
        || !permission(profile, "entregas", isManager || deliveryRoles.has(role))
        || !permission(profile, "estoque", isManager || stockRoles.has(role))) {
      throw new DeliveryStockError("permission-denied", "Sua conta precisa ter acesso a entregas e estoque nesta unidade.");
    }

    const modules = await Promise.all(["estoque", "entregas"].map(module => allowsPackage(db, empresaId, module)));
    if (!modules.every(Boolean)) throw new DeliveryStockError("permission-denied", "Estoque e Entregas precisam estar no pacote da empresa.");

    const now = Date.now();
    let outcome;
    let rejection;
    // Both collections share this ancestor, so the confirmation and stock commit together.
    const result = await db.ref(`empresas/${empresaId}`).transaction(company => {
      outcome = undefined;
      rejection = undefined;
      if (company == null) return null; // RTDB pode chamar antes de carregar os dados.
      try {
        outcome = receiveDelivery(company, { id: entregaId, requestedUnit: unidadeId, profile, uid, now });
        return outcome.company ?? company;
      } catch (error) {
        rejection = error;
        return undefined;
      }
    }, undefined, false);
    if (rejection) throw rejection;
    if (!outcome || !result.committed) {
      throw new DeliveryStockError("aborted", "Envio não confirmado. Atualize o painel e tente novamente.");
    }
    return { quantidadeEnviada: outcome.sent, jaEnviada: outcome.alreadySent };
  };
}

module.exports = { createDeliveryStockService, DeliveryStockError };
