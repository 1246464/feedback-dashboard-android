package com.example.visualizadorapp.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

    @Test
    public void filaExtraExigeAprovacaoDataEPlantao() {
        String hoje = "2026-12-18";
        assertTrue(CensoHorarioUtil.extraDisponivel(hoje, hoje, "APROVADA", "Plantão A", "Plantão A", false));
        assertTrue(CensoHorarioUtil.extraDisponivel(hoje, hoje, "EM_PREPARO", "Plantão A", "Não informado", false));
        assertTrue(CensoHorarioUtil.extraDisponivel(hoje, hoje, "EM_PREPARO", "Plantão A", "Plantão B", true));
        assertFalse(CensoHorarioUtil.extraDisponivel(hoje, hoje, "APROVADA", "Plantão A", "Plantão B", false));
        assertFalse(CensoHorarioUtil.extraDisponivel(hoje, "2026-12-19", "APROVADA", "Plantão A", "Plantão A", false));
        for (String status : new String[]{"PENDENTE_APROVACAO", "RECUSADA", "CANCELADA", "SERVIDA"}) {
            assertFalse(CensoHorarioUtil.extraDisponivel(hoje, hoje, status, "Plantão A", "Plantão A", true));
        }
    }
}
