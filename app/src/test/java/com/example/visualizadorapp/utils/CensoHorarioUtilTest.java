package com.example.visualizadorapp.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class CensoHorarioUtilTest {

    @Test
    public void selecionaRefeicaoConformeHorario() {
        assertEquals("Café da manhã", CensoHorarioUtil.refeicaoAtual(7));
        assertEquals("Almoço", CensoHorarioUtil.refeicaoAtual(11));
        assertEquals("Lanche", CensoHorarioUtil.refeicaoAtual(15));
        assertEquals("Jantar", CensoHorarioUtil.refeicaoAtual(18));
        assertEquals("Ceia", CensoHorarioUtil.refeicaoAtual(22));
    }

    @Test
    public void indiceNuncaApontaParaTodasDuranteSelecaoAutomatica() {
        assertEquals(1, CensoHorarioUtil.indiceRefeicaoAtual(6));
        assertEquals(2, CensoHorarioUtil.indiceRefeicaoAtual(12));
        assertEquals(5, CensoHorarioUtil.indiceRefeicaoAtual(23));
    }
}
