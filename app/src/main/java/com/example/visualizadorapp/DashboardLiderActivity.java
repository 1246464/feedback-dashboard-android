package com.example.visualizadorapp;

public class DashboardLiderActivity extends BaseEmployeeDashboardActivity {
    @Override protected String getFallbackRoleName() { return "Líder de Cozinha"; }

    @Override
    protected void configureDashboardActions() {
        addAction("Cardápio do dia", "Produção planejada e alertas da unidade", MainActivity.class);
        addAction("Gestão de pré-preparo", "Distribua e acompanhe tarefas", GestaoPreparoActivity.class);
        addAction("Passagem de turno", "Registre pendências e ocorrências", PassagemTurnoActivity.class);
        addAction("Ingredientes e estoque", "Disponibilidade, validade e separação", GestaoIngredientesActivity.class);
        addAction("Planejamento e desperdício", "Ajuste a produção pelo histórico", PlanejamentoDesperdicioActivity.class);
        addAction("Qualidade operacional", "Fichas técnicas e aferições", QualidadeOperacionalActivity.class);
        addAction("Indicadores de preparo", "Situação geral da produção", DashboardPreparoActivity.class);
        addAction("Reservas do dia", "Demanda confirmada por refeição", ListaReservasActivity.class);
        addAction("Histórico de mudanças", "Rastreabilidade do cardápio", HistoricoMudancasActivity.class);
    }
}
