package com.example.visualizadorapp;

import android.app.Activity;

import com.example.visualizadorapp.utils.DestinoNotificacao;
import com.example.visualizadorapp.utils.PlantaoUtil;
import com.google.firebase.database.DataSnapshot;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class DestinoNotificacaoTest {
    private final DataSnapshot perfil = mock(DataSnapshot.class, RETURNS_DEEP_STUBS);

    @Test
    public void abreModuloDoAvisoParaPerfilAutorizado() {
        when(perfil.child("empresaId").getValue(String.class)).thenReturn("empresa");
        when(perfil.child("cargo").getValue(String.class)).thenReturn("GERENTE");
        when(perfil.child("ativo").getValue()).thenReturn(true);

        assertEquals(VisaoSemanalActivity.class, destino("cardapio"));
        assertEquals(ListaReservasActivity.class, destino("reserva"));
        assertEquals(PassagemTurnoActivity.class, destino("passagem"));
        assertEquals(GestaoIngredientesActivity.class, destino("estoque"));
        assertEquals(SolicitacoesRefeicaoActivity.class, destino("refeicao"));
        assertNull(destino("desconhecido"));
        when(perfil.child("permissoes").child("estoque").exists()).thenReturn(true);
        when(perfil.child("permissoes").child("estoque").getValue()).thenReturn(false);
        assertNull(destino("estoque"));
    }

    @Test
    public void avisoAntigoNaoLevaOutraContaOuEmpresaAoModulo() {
        when(perfil.child("empresaId").getValue(String.class)).thenReturn("empresa");
        when(perfil.child("ativo").getValue()).thenReturn(true);

        assertNull(DestinoNotificacao.resolver("cardapio", "outra-conta", "empresa", "conta", perfil));
        assertNull(DestinoNotificacao.resolver("cardapio", "conta", "outra-empresa", "conta", perfil));
        when(perfil.child("ativo").getValue()).thenReturn(false);
        assertNull(destino("cardapio"));
    }

    @Test
    public void plantaoAlternaPorDiaDoCalendarioInclusiveNaTrocaDeMes() {
        assertEquals("B", PlantaoUtil.calcularPlantaoNaData("2026-10-31", "Plantão B", "2026-10-31"));
        assertEquals("A", PlantaoUtil.calcularPlantaoNaData("2026-10-31", "Plantão B", "2026-11-01"));
        assertEquals("A", PlantaoUtil.calcularPlantaoNaData("2026-10-31", "Plantão B", "2026-10-30"));
        assertNull(PlantaoUtil.calcularPlantaoNaData("2026-02-30", "B", "2026-03-01"));
    }

    private Class<? extends Activity> destino(String tipo) {
        return DestinoNotificacao.resolver(tipo, "conta", "empresa", "conta", perfil);
    }
}
