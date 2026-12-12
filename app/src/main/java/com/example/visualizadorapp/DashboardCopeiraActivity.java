package com.example.visualizadorapp;

import com.example.visualizadorapp.utils.PermissaoAcesso;

public class DashboardCopeiraActivity extends BaseEmployeeDashboardActivity {
    @Override protected String getFallbackRoleName() { return "Copeiragem"; }

    @Override
    protected void configureDashboardActions() {
        addAction("Meu censo", "Pacientes e acompanhantes desta refeição",
                CensoAlimentarActivity.class, PermissaoAcesso.CENSO_ALIMENTAR);
        addAction("Cardápio do dia", "Preparações e alertas de alergênicos", MainActivity.class);
        addAction("Reservas do dia", "Quantidades previstas para distribuição", ListaReservasActivity.class);
        addAction("Visão semanal", "Planejamento dos próximos serviços", VisaoSemanalActivity.class);
        addAction("Qualidade operacional", "Fichas e últimas aferições da unidade", QualidadeOperacionalActivity.class);
    }
}
