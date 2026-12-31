package com.example.visualizadorapp;

import com.example.visualizadorapp.utils.CardapioPublicado;
import com.google.firebase.database.DataSnapshot;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class CardapioDiaActivityTest {
    @Test public void duasUnidadesRecebemCardapiosDiferentesNoMesmoHorario() {
        DataSnapshot a = snapshot(Map.of("tarde", Map.of("pratoPrincipal", "Arroz", "status", "Aprovado", "publicadoEm", 1)));
        DataSnapshot b = snapshot(Map.of("tarde", Map.of("pratoPrincipal", "Peixe", "status", "Aprovado", "publicadoEm", 1)));
        DataSnapshot geral = snapshot(Map.of(
                "tarde", Map.of("pratoPrincipal", "Salada", "status", "Aprovado", "publicadoEm", 1),
                "noite", Map.of("pratoPrincipal", "Sopa", "status", "Aprovado", "publicadoEm", 1)));
        CardapioPublicado.Dia matriz = new CardapioPublicado.Dia(List.of(a), geral, null, "matriz", "MTZ", "Matriz");
        CardapioPublicado.Dia filial = new CardapioPublicado.Dia(List.of(b), geral, null, "filial", "FIL", "Filial");

        assertEquals("Arroz", CardapioPublicado.modelo("2026-10-21", matriz.refeicao(true)).getPratoPrincipal());
        assertEquals("Peixe", CardapioPublicado.modelo("2026-10-21", filial.refeicao(true)).getPratoPrincipal());
        assertEquals("Sopa", CardapioPublicado.modelo("2026-10-21", filial.refeicao(false)).getPratoPrincipal());
    }

    @Test public void descartaRascunhosERespeitaEscopoDosCardapiosLegados() {
        DataSnapshot day = snapshot(Map.of(
                "tarde", Map.of("prato", "Rascunho", "status", "Rascunho", "publicadoEm", 1),
                "almoco", Map.of("principal", "Legumes", "publicadoEm", 2, "unidadeId", "MTZ"),
                "noite", Map.of("pratoPrincipal", "Sem publicação", "status", "Aprovado")));
        CardapioPublicado.Dia matriz = new CardapioPublicado.Dia(List.of(), null, day, "matriz", "MTZ", "Matriz");
        CardapioPublicado.Dia filial = new CardapioPublicado.Dia(List.of(), null, day, "filial", "FIL", "Filial");

        assertEquals("Legumes", CardapioPublicado.modelo("2026-10-21", matriz.refeicao(true)).getPratoPrincipal());
        assertNull(filial.refeicao(true));
        assertNull(matriz.refeicao(false));
    }

    @Test public void aceitaCardapioLegadoPublicadoNoNoDaData() {
        DataSnapshot legacy = snapshot(Map.of("pratoPrincipal", "Sopa", "status", "Publicado"));
        CardapioPublicado.Dia day = new CardapioPublicado.Dia(List.of(), null, legacy, "matriz", "MTZ", "Matriz");
        assertEquals(legacy, day.refeicao(true));
        assertNull(day.refeicao(false));
    }

    private static DataSnapshot snapshot(Object value) {
        DataSnapshot node = mock(DataSnapshot.class);
        when(node.exists()).thenReturn(value != null);
        when(node.getValue()).thenReturn(value);
        Map<?, ?> fields = value instanceof Map ? (Map<?, ?>) value : Map.of();
        when(node.hasChild(anyString())).thenAnswer(call -> fields.containsKey(call.getArgument(0)));
        when(node.child(anyString())).thenAnswer(call -> snapshot(fields.get(call.getArgument(0))));
        return node;
    }
}
