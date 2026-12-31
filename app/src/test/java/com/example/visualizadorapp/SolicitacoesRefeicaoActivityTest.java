package com.example.visualizadorapp;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SolicitacoesRefeicaoActivityTest {
    @Test public void validaIdadeAntesDaGravacaoDaSolicitacao() {
        assertEquals(0, SolicitacoesRefeicaoActivity.idadeInformada(" 0 "));
        assertEquals(130, SolicitacoesRefeicaoActivity.idadeInformada("130"));
        assertEquals(-1, SolicitacoesRefeicaoActivity.idadeInformada("131"));
        assertEquals(-1, SolicitacoesRefeicaoActivity.idadeInformada("99999999999"));
        assertEquals(-1, SolicitacoesRefeicaoActivity.idadeInformada(""));
    }
}
