const { censusHeaders, DEFAULT_ALIASES, MEALS, normalize } = require("./censo-planilha");

const fields = {
  nome: "Nome da pessoa",
  leito: "Leito ou sala",
  identificador: "Identificador na origem",
  dieta: "Dieta",
  plantao: "Plantão",
  ...Object.fromEntries(MEALS.map(([label, key]) => [key, label]))
};

async function mapCensusColumns(values, source, ask, print) {
  const headers = censusHeaders(values, source);
  const choices = headers.flatMap((header, index) => normalize(header) ? [{
    number: index + 1, label: String(header).trim()
  }] : []);

  print("Colunas encontradas no cabeçalho");
  for (const { number, label } of choices) {
    print(`  ${number}. ${label.replace(/[\u0000-\u001f\u007f-\u009f]/g, " ")}`);
  }

  const columns = {};
  const used = new Set();
  for (const [key, label] of Object.entries(fields)) {
    const aliases = source.columns?.[key] ?? DEFAULT_ALIASES[key];
    const preferred = choices.find((choice) => [aliases].flat().some((alias) => normalize(alias) === normalize(choice.label)));
    const suggested = used.has(preferred?.number) ? undefined : preferred?.number;
    const fallback = suggested ?? (key === "nome" ? undefined : 0);
    for (;;) {
      const answer = (await ask(`${label} (número${key === "nome" ? "" : ", 0 para ignorar"}${fallback == null ? "" : `, Enter para ${fallback}`}): `)).trim();
      const number = answer ? Number(answer) : fallback;
      if (number === 0 && key !== "nome") {
        columns[key] = [];
        break;
      }
      const selected = choices.find((choice) => choice.number === number);
      if (selected && !used.has(number) && choices.filter((choice) => normalize(choice.label) === normalize(selected.label)).length === 1) {
        columns[key] = [selected.label];
        used.add(number);
        break;
      }
      print("Escolha uma coluna existente, com nome único e ainda não utilizada.");
    }
  }

  let defaultMeals = [];
  if (!MEALS.some(([, key]) => columns[key].length)) {
    const preferred = MEALS.flatMap(([label], index) => source.defaultMeals?.some((meal) => normalize(meal) === normalize(label)) ? [index + 1] : []);
    print("Refeições padrão para todas as linhas com nome");
    MEALS.forEach(([label], index) => print(`  ${index + 1}. ${label}`));
    for (;;) {
      const answer = (await ask(`Números separados por vírgula${preferred.length ? `, Enter para ${preferred.join(",")}` : ""}: `)).trim();
      const numbers = answer ? answer.split(",").map(Number) : preferred;
      if (numbers.length && numbers.every((number) => Number.isInteger(number) && number >= 1 && number <= MEALS.length)) {
        defaultMeals = [...new Set(numbers)].map((number) => MEALS[number - 1][0]);
        break;
      }
      print("Selecione pelo menos uma refeição.");
    }
  }
  return { ...source, columns, defaultMeals };
}

module.exports = { mapCensusColumns };
