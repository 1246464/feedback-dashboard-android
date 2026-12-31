const fs = require("node:fs");

function normalize(value) {
  return String(value ?? "").normalize("NFD").replace(/\p{Diacritic}/gu, "")
    .trim().toLowerCase().replace(/\s+/g, " ");
}

function auditStock(records) {
  const groups = new Map();
  const incomplete = [];
  let itemCount = 0;
  for (const [key, item] of Object.entries(records)) {
    if (!item || typeof item !== "object") continue;
    itemCount++;
    const name = String(item.nomeIngrediente || item.nome || item.produto || "").trim();
    const unit = String(item.unidadeId || "").trim();
    const measure = normalize(item.unidade);
    const expiry = String(item.dataValidade || item.validade || "").trim();
    if (!name || !unit || !measure) {
      incomplete.push(key);
      continue;
    }
    const identity = JSON.stringify([normalize(name), unit, measure, expiry]);
    if (!groups.has(identity)) {
      groups.set(identity, { nome: name, unidadeId: unit, medida: measure, validade: expiry, registros: [] });
    }
    groups.get(identity).registros.push({ chave: key, saldo: item.quantidadeNumero ?? item.quantidade ?? null });
  }
  const candidates = Array.from(groups.values()).filter((group) => group.registros.length > 1);
  return { itens: itemCount, gruposSuspeitos: candidates.length, candidatos: candidates, cadastroIncompleto: incomplete };
}

if (require.main === module) {
  try {
    if (process.argv.length !== 3) throw new Error("Uso: node scripts/auditar-duplicatas-estoque.cjs arquivo-ingredientes.json");
    const records = JSON.parse(fs.readFileSync(process.argv[2], "utf8"));
    if (records != null && (typeof records !== "object" || records.empresas || records.ingredientes)) {
      throw new Error("Use uma exportação feita diretamente no nó ingredientes de uma empresa.");
    }
    console.log(JSON.stringify(auditStock(records || {}), null, 2));
  } catch (error) {
    console.error(error.message);
    process.exitCode = 1;
  }
}

module.exports = { auditStock };
