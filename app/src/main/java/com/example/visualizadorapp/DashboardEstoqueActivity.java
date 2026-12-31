package com.example.visualizadorapp;

public class DashboardEstoqueActivity extends BaseEmployeeDashboardActivity {
    @Override protected String getFallbackRoleName() { return "Estoquista"; }

    @Override
    protected void configureDashboardActions() {
        addAction("Gestão de estoque", "Quantidades, mínimos, validade e fornecedores", GestaoIngredientesActivity.class);
        addAction("Lista de compras", "Necessidades consolidadas da semana", ListaComprasActivity.class);
        addAction("Separação por turno", "Planejamento conforme produção e per capita", PlanejamentoDesperdicioActivity.class);
        addAction("Visão semanal", "Cardápios e demanda prevista", VisaoSemanalActivity.class);
        addAction("Qualidade operacional", "Fichas técnicas e medições da unidade", QualidadeOperacionalActivity.class);
    }
}
