package com.example.visualizadorapp;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ProfileDashboardActivityTest {
    @Test
    public void routesTheSameAccountToItsCurrentRole() {
        assertEquals(DashboardCopeiraActivity.class,
                ProfileDashboardActivity.dashboardFor("Copeira", "usuario", "FUNCIONARIO", "FUNCIONARIO", true));
        assertEquals(DashboardEstoqueActivity.class,
                ProfileDashboardActivity.dashboardFor("Estoquista", "usuario", "FUNCIONARIO", "FUNCIONARIO", true));
        assertEquals(AdminActivity.class,
                ProfileDashboardActivity.dashboardFor("Gerente", "admin", "FUNCIONARIO", "GESTOR", true));
        assertEquals(MainActivity.class,
                ProfileDashboardActivity.dashboardFor("Usuário", "usuario", "COMUM", "COMUM", false));
    }
}
