package com.example.visualizadorapp.utils;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Testes unitários para AutoTaskGenerator — geração de tarefas de preparo.
 */
public class AutoTaskGeneratorTest {

    private static final String DATA = "2024-06-15";

    // ===== gerarTarefasDoCardapio =====

    @Test
    public void testGerar_ComTodosOsCampos_RetornaSeisOuMaisTarefas() {
        var tarefas = AutoTaskGenerator.gerarTarefasDoCardapio(
            DATA, "Frango Grelhado", "Arroz Branco", "Feijão", "Salada Verde", "Pudim");
        // 5 campos + 1 tarefa de verificação geral
        assertEquals(6, tarefas.size());
    }

    @Test
    public void testGerar_SemPratoPrincipal_NaoGeraTaskPrato() {
        var tarefas = AutoTaskGenerator.gerarTarefasDoCardapio(
            DATA, null, "Arroz", "Feijão", "Salada", "Sobremesa");
        // 4 campos + verificação geral = 5
        assertEquals(5, tarefas.size());
    }

    @Test
    public void testGerar_SemNenhumIngrediente_GeraApenasVerificacao() {
        var tarefas = AutoTaskGenerator.gerarTarefasDoCardapio(
            DATA, null, null, null, null, null);
        // Apenas tarefa de verificação geral
        assertEquals(1, tarefas.size());
        assertTrue(tarefas.get(0).getDescricaoTarefa().contains("ingredientes"));
    }

    @Test
    public void testGerar_PratoPrincipalVazio_NaoGeraTaskPrato() {
        var tarefas = AutoTaskGenerator.gerarTarefasDoCardapio(
            DATA, "", "Arroz", null, null, null);
        // 1 campo (guarnicao) + verificação = 2
        assertEquals(2, tarefas.size());
    }

    @Test
    public void testGerar_DataCorretaEmTodasAsTarefas() {
        var tarefas = AutoTaskGenerator.gerarTarefasDoCardapio(
            DATA, "Carne", null, null, null, null);
        for (var t : tarefas) {
            assertEquals("Data deve ser atribuída a todas as tarefas", DATA, t.getDataCardapio());
        }
    }

    @Test
    public void testGerar_PrioridadePratoPrincipal_EhAlta() {
        var tarefas = AutoTaskGenerator.gerarTarefasDoCardapio(
            DATA, "Carne", null, null, null, null);
        var taskPrato = tarefas.stream()
            .filter(t -> t.getDescricaoTarefa().contains("Carne"))
            .findFirst();
        assertTrue(taskPrato.isPresent());
        assertEquals("Prato principal deve ter prioridade 5", 5, taskPrato.get().getPrioridade());
    }

    @Test
    public void testGerar_VerificacaoGeral_SemprePresente() {
        var tarefas = AutoTaskGenerator.gerarTarefasDoCardapio(
            DATA, "Frango", "Arroz", "Feijão", "Alface", "Mousse");
        boolean temVerificacao = tarefas.stream()
            .anyMatch(t -> t.getTurnoResponsavel().equals("Todos os Plantões"));
        assertTrue("Deve sempre ter tarefa de verificação para todos os plantões", temVerificacao);
    }

    // ===== houveMudanca =====

    @Test
    public void testHouveMudanca_ValoresIguais_Falso() {
        assertFalse(AutoTaskGenerator.houveMudanca("Frango", "frango")); // case-insensitive
    }

    @Test
    public void testHouveMudanca_ValoresDiferentes_Verdadeiro() {
        assertTrue(AutoTaskGenerator.houveMudanca("Frango", "Carne"));
    }

    @Test
    public void testHouveMudanca_AntigoNulo_NovoPreenchido_Verdadeiro() {
        assertTrue(AutoTaskGenerator.houveMudanca(null, "Carne"));
    }

    @Test
    public void testHouveMudanca_AntigoPreenchido_NovoNulo_Verdadeiro() {
        assertTrue(AutoTaskGenerator.houveMudanca("Frango", null));
    }

    @Test
    public void testHouveMudanca_AmbosNulos_Falso() {
        assertFalse(AutoTaskGenerator.houveMudanca(null, null));
    }

    @Test
    public void testHouveMudanca_ComEspacos_Ignora() {
        // Trim deve ser aplicado
        assertFalse(AutoTaskGenerator.houveMudanca("  Frango  ", "frango"));
    }

    // ===== gerarMensagemMudanca =====

    @Test
    public void testGerarMensagem_ContemItemAlterado() {
        String msg = AutoTaskGenerator.gerarMensagemMudanca("Prato Principal", "Frango", "Carne");
        assertTrue(msg.contains("Prato Principal"));
    }

    @Test
    public void testGerarMensagem_ContemValorAnterior() {
        String msg = AutoTaskGenerator.gerarMensagemMudanca("Prato Principal", "Frango", "Carne");
        assertTrue(msg.contains("Frango"));
    }

    @Test
    public void testGerarMensagem_ContemValorNovo() {
        String msg = AutoTaskGenerator.gerarMensagemMudanca("Prato Principal", "Frango", "Carne");
        assertTrue(msg.contains("Carne"));
    }

    @Test
    public void testGerarMensagem_SemValorAnterior_NaoMostraAnterior() {
        String msg = AutoTaskGenerator.gerarMensagemMudanca("Prato Principal", null, "Carne");
        assertFalse("Não deve incluir linha 'Anterior' quando não há valor", msg.contains("Anterior:"));
    }

    @Test
    public void testGerarMensagem_NaoNula() {
        String msg = AutoTaskGenerator.gerarMensagemMudanca("Prato", "", "Carne");
        assertNotNull(msg);
        assertFalse(msg.isEmpty());
    }
}
