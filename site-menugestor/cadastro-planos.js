const cadastroPlanos = Object.freeze({
  inicial: { nome: "Inicial", descricao: "Para organizar a rotina da cozinha.", itens: ["Cardápio do dia", "Equipe", "Reservas e sugestões"] },
  profissional: { nome: "Profissional", descricao: "Para acompanhar estoque e compras.", itens: ["Estoque e compras", "Painéis por cargo", "Gestão de unidades"] },
  operacao: { nome: "Operação", descricao: "Para operações que precisam de suporte próximo.", itens: ["Treinamento da equipe", "Acompanhamento mensal", "Prioridade no suporte"] }
});

const comparison = document.getElementById("planosPublicos");
if (comparison) {
  for (const [id, plan] of Object.entries(cadastroPlanos)) {
    const card = document.createElement("article");
    card.className = "price-card";
    const title = document.createElement("h2");
    title.textContent = plan.nome;
    const description = document.createElement("p");
    description.textContent = plan.descricao;
    const list = document.createElement("ul");
    for (const item of plan.itens) {
      const li = document.createElement("li");
      li.textContent = item;
      list.append(li);
    }
    const link = document.createElement("a");
    link.className = "button secondary";
    link.href = `./cadastro.html?pacote=${id}`;
    link.textContent = `Escolher ${plan.nome}`;
    card.append(title, description, list, link);
    comparison.append(card);
  }
}
