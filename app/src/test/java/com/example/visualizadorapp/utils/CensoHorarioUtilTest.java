package com.example.visualizadorapp.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import static org.junit.Assert.assertNotEquals;

public class CensoHorarioUtilTest {
    @Test
    public void agrupaRefeicoesSemConfundirPacienteEAcompanhante() {
        String almoco = CensoHorarioUtil.chavePessoaNoHistorico(
                "PACIENTE", "Pessoa Teste", "201-1", "", "", "", "Almoço", "um");
        String jantar = CensoHorarioUtil.chavePessoaNoHistorico(
                "PACIENTE", "Pessoa Teste", "201-1", "", "", "", "Jantar", "dois");
        String acompanhante = CensoHorarioUtil.chavePessoaNoHistorico(
                "ACOMPANHANTE", "Pessoa Teste", "201-1", "", "", "", "Almoço", "três");
        assertEquals(almoco, jantar);
        assertNotEquals(almoco, acompanhante);
        assertNotEquals(
                CensoHorarioUtil.chavePessoaNoHistorico("PACIENTE", "", "", "", "", "", "Almoço", "a"),
                CensoHorarioUtil.chavePessoaNoHistorico("PACIENTE", "", "", "", "", "", "Jantar", "b"));
    }


    @Test
    public void mudaFilaSemAlterarHorarioPrevisto() {
        assertEquals("Café da manhã", CensoHorarioUtil.refeicaoNoMinuto(10 * 60 + 59));
        assertEquals("Almoço", CensoHorarioUtil.refeicaoNoMinuto(11 * 60));
        assertEquals("Almoço", CensoHorarioUtil.refeicaoNoMinuto(14 * 60 + 59));
        assertEquals("Lanche", CensoHorarioUtil.refeicaoNoMinuto(15 * 60));
        assertEquals("Jantar", CensoHorarioUtil.refeicaoNoMinuto(20 * 60 + 59));
        assertEquals("Ceia", CensoHorarioUtil.refeicaoNoMinuto(21 * 60));
        assertEquals("12:00", CensoHorarioUtil.horarioPrevisto("Almoço"));
        assertEquals("19:00", CensoHorarioUtil.horarioPrevisto("Jantar"));
        assertTrue(CensoHorarioUtil.refeicaoAnterior("Almoço", "Lanche"));
        assertFalse(CensoHorarioUtil.refeicaoAnterior("Jantar", "Lanche"));
    }

    @Test
    public void ordenaSetoresELeitosEmOrdemCrescente() {
        assertTrue(CensoHorarioUtil.compararSetores("Emergência", "Internação") < 0);
        assertTrue(CensoHorarioUtil.compararSetores("Internação", "Maternidade") < 0);
        assertTrue(CensoHorarioUtil.compararLeitos("99-2", "101-1") < 0);
        assertTrue(CensoHorarioUtil.compararLeitos("101-2", "101-10") < 0);
        assertTrue(CensoHorarioUtil.compararLeitos("BOX 2", "BOX 10") < 0);
        assertEquals("101", CensoHorarioUtil.quartoDoLeito("101-2"));
        assertEquals("BOX 2", CensoHorarioUtil.quartoDoLeito("BOX 2"));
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
