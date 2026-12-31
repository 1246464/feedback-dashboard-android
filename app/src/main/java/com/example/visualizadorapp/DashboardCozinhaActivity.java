package com.example.visualizadorapp;

public class DashboardCozinhaActivity extends BaseEmployeeDashboardActivity {
    @Override protected String getFallbackRoleName() { return "Cozinha"; }

    @Override
    protected void configureDashboardActions() {
        addAction("Cardápio do dia", "Almoço e jantar publicados", CardapioDiaActivity.class);
        addAction("Pré-preparo", "Tarefas do turno e andamento da produção", GestaoPreparoActivity.class);
        addAction("Passagem de turno", "Pendências e ocorrências da equipe", PassagemTurnoActivity.class);
        addAction("Ingredientes", "Disponibilidade, validade e separação", GestaoIngredientesActivity.class);
        addAction("Qualidade operacional", "Fichas técnicas e desperdício da unidade", QualidadeOperacionalActivity.class);
    }
}
