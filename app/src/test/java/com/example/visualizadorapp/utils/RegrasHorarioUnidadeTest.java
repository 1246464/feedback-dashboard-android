package com.example.visualizadorapp.utils;

import com.google.firebase.database.DataSnapshot;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class RegrasHorarioUnidadeTest {
    @Test public void atualizaJanelaDaUnidadeSemLevarCamposDeUmaConfiguracaoParaOutra() {
        RegrasHorarioUnidade regras = new RegrasHorarioUnidade();
        DataSnapshot refeicoes = mock(DataSnapshot.class);
        DataSnapshot almoco = mock(DataSnapshot.class);
        DataSnapshot vazio = mock(DataSnapshot.class);
        when(refeicoes.child("almoco")).thenReturn(almoco);
        when(refeicoes.child("janta")).thenReturn(almoco);
        when(almoco.child(anyString())).thenReturn(vazio);
        doReturn(horario("12:30")).when(almoco).child("servicoInicio");
        doReturn(horario("13:30")).when(almoco).child("reservaFim");
        doReturn(horario("13:00")).when(almoco).child("avaliacaoInicio");
        doReturn(horario("17:15")).when(almoco).child("retiradaLimite");
        regras.aplicar(refeicoes);

        assertEquals("10:30–14:00", regras.janelaEscolha("ALMOÇO"));
        assertEquals("12:30–14:00", regras.janelaServico("ALMOÇO"));
        assertEquals("17:15", regras.limiteRetirada("ALMOÇO"));
        assertTrue(regras.podeReservarNoMinuto("ALMOÇO", 13 * 60 + 29));
        assertFalse(regras.podeReservarNoMinuto("ALMOÇO", 13 * 60 + 30));
        assertTrue(regras.podeAvaliarNoMinuto(13 * 60));
        assertFalse(regras.podeAvaliarNoMinuto(12 * 60 + 59));

        doReturn(horario("99:00")).when(almoco).child("reservaFim");
        when(almoco.child("retiradaLimite")).thenReturn(vazio);
        regras.aplicar(refeicoes);
        assertEquals("06:00–14:00", regras.janelaReserva("ALMOÇO"));
        assertEquals("18:00", regras.limiteRetirada("ALMOÇO"));
    }

    private static DataSnapshot horario(String valor) {
        DataSnapshot snapshot = mock(DataSnapshot.class);
        when(snapshot.getValue()).thenReturn(valor);
        return snapshot;
    }
}
