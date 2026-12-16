package com.example.visualizadorapp;

import com.example.visualizadorapp.utils.CardapioPainel;
import com.example.visualizadorapp.utils.FiltroVisibilidadeCardapio;
import com.example.visualizadorapp.utils.PerfilPainel;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.google.firebase.database.DataSnapshot;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class PerfilCardapioTest {
    @Test public void reconheceCargosGravadosNoPainelECargosLegados() {
        DataSnapshot perfil = snapshot();
        when(perfil.child("cargo").getValue(String.class)).thenReturn("tecnica_em_nutricao");
        assertEquals(DashboardTecnicaActivity.class, PerfilPainel.tela(perfil));
        when(perfil.child("cargo").getValue(String.class)).thenReturn("líder_de_cozinha");
        assertEquals(DashboardLiderActivity.class, PerfilPainel.tela(perfil));

        when(perfil.child("cargo").getValue(String.class)).thenReturn("Médico");
        assertEquals(DashboardClinicoActivity.class, PerfilPainel.tela(perfil));
        when(perfil.child("ativo").getValue()).thenReturn(true);
        assertTrue(PermissaoAcesso.permitido(perfil, PermissaoAcesso.SOLICITACOES_REFEICAO_APROVAR, "Médico"));
        when(perfil.child("permissoes").child("solicitacoesRefeicaoAprovar").exists()).thenReturn(true);
        when(perfil.child("permissoes").child("solicitacoesRefeicaoAprovar").getValue()).thenReturn(false);
        assertFalse(PermissaoAcesso.permitido(perfil, PermissaoAcesso.SOLICITACOES_REFEICAO_APROVAR, "Médico"));

        when(perfil.child("funcionario").getValue(Boolean.class)).thenReturn(false);
        assertEquals(MainActivity.class, PerfilPainel.tela(perfil));
        when(perfil.child("tipo").getValue(String.class)).thenReturn("admin");
        assertEquals(AdminActivity.class, PerfilPainel.tela(perfil));
    }

    @Test public void cardapioExibeARefeicaoDoTurnoEDaUnidade() {
        DataSnapshot dia = snapshot();
        DataSnapshot tarde = dia.child("tarde");
        when(tarde.exists()).thenReturn(true);
        when(tarde.child("unidadeId").getValue()).thenReturn("matriz");
        when(tarde.child("proteina").getValue()).thenReturn("Frango");
        when(tarde.child("guarnicao").getValue()).thenReturn("Feijão");
        when(tarde.child("acompanhamento").getValue()).thenReturn("Arroz");
        when(tarde.child("salada").getValue()).thenReturn("Alface");
        when(tarde.child("sobremesa").getValue()).thenReturn("Maçã");
        when(tarde.child("suco").getValue()).thenReturn("Laranja");
        when(tarde.child("observacao").getValue()).thenReturn("Serviço até 14h");

        assertEquals("noite", FiltroVisibilidadeCardapio.turnoDoHorario("18:00-06:00"));
        assertEquals("tarde", FiltroVisibilidadeCardapio.turnoDoHorario("06:00-18:00"));
        assertNull(CardapioPainel.refeicao(dia, "noite", "matriz", ""));
        assertNull(CardapioPainel.refeicao(dia, "tarde", "filial", ""));
        assertSame(tarde, CardapioPainel.refeicao(dia, "tarde", "matriz", ""));
        assertEquals("Frango", CardapioPainel.prato(tarde));
        assertEquals("Guarnição: Feijão\nAcompanhamento: Arroz\nSalada: Alface\nSobremesa: Maçã\n"
                + "Suco: Laranja\nObservação: Serviço até 14h", CardapioPainel.complementos(tarde));

        when(tarde.child("status").getValue()).thenReturn("Rascunho");
        assertNull(CardapioPainel.refeicao(dia, "tarde", "matriz", ""));
    }

    private DataSnapshot snapshot() {
        return mock(DataSnapshot.class, RETURNS_DEEP_STUBS);
    }
}
