package com.example.visualizadorapp;

import com.example.visualizadorapp.utils.PlantaoSolicitacao;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlantaoSolicitacaoTest {
    @Test public void reconhecePlantaoAEBComGrafiasDiferentes() {
        assertTrue(PlantaoSolicitacao.apareceNaFila("Plantão A", "A", "06:00-18:00", "12x36", "Copeira"));
        assertFalse(PlantaoSolicitacao.apareceNaFila("Plantão A", "Plantão B", "06:00-18:00", "12x36", "Copeira"));
    }

    @Test public void reconheceEscalaCincoPorDoisEIntervaloSalvoNoPedido() {
        assertTrue(PlantaoSolicitacao.apareceNaFila("5x2", "Não informado", "07:00-17:00", "", "Copeira"));
        assertTrue(PlantaoSolicitacao.apareceNaFila("6-18", "B", "06:00–18:00", "", "Copeira"));
        assertFalse(PlantaoSolicitacao.apareceNaFila("5x2", "B", "06:00-18:00", "", "Copeira"));
    }

    @Test public void pedidoSemPlantaoPodeSerConsultadoNaFila() {
        assertTrue(PlantaoSolicitacao.apareceNaFila("Não informado", "B", "06:00-18:00", "12x36", "Copeira"));
    }
}
