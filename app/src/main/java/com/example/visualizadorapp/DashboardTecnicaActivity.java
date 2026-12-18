package com.example.visualizadorapp;

public class DashboardTecnicaActivity extends BaseEmployeeDashboardActivity {
    @Override protected String getFallbackRoleName() { return "Técnica em Nutrição"; }

    @Override
    protected void configureDashboardActions() {
        addAction("Cardápio do dia", "Preparações, público e alergênicos", MainActivity.class);
        addAction("Gestão de pré-preparo", "Tarefas, responsáveis e prioridades", GestaoPreparoActivity.class);
        addAction("Passagem de turno", "Pendências e ocorrências operacionais", PassagemTurnoActivity.class);
        addAction("Ingredientes e estoque", "Disponibilidade, validade e separação", GestaoIngredientesActivity.class);
        addAction("Planejamento e desperdício", "Produção prevista e ajuste por histórico", PlanejamentoDesperdicioActivity.class);
        addAction("Qualidade operacional", "Fichas, alergênicos e aferições reais", QualidadeOperacionalActivity.class);
        addAction("Indicadores de preparo", "Resumo do andamento da unidade", DashboardPreparoActivity.class);
        addAction("Histórico de mudanças", "Alterações publicadas no cardápio", HistoricoMudancasActivity.class);
    }
}
