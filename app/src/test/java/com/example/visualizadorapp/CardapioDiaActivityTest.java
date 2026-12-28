package com.example.visualizadorapp;

import com.google.firebase.database.DataSnapshot;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class CardapioDiaActivityTest {
    @Test public void selecionaCadaRefeicaoPublicadaDaUnidadeOuCompartilhada() {
        DataSnapshot day = snapshot(Map.of(
                "tarde", Map.of("pratoPrincipal", "Arroz de forno", "status", "Aprovado", "unidadeId", "matriz"),
                "noite", Map.of("prato", "Sopa de legumes", "unidadeNome", "Todas")));

        assertEquals("Arroz de forno", CardapioDiaActivity.selectMeal(day, "matriz", "MTZ", "Matriz", true)
                .child("pratoPrincipal").getValue());
        assertEquals("Sopa de legumes", CardapioDiaActivity.selectMeal(day, "filial", "FIL", "Filial", false)
                .child("prato").getValue());
        assertNull(CardapioDiaActivity.selectMeal(day, "filial", "FIL", "Filial", true));
    }

    @Test public void pulaRascunhoELeCardapiosAntigos() {
        DataSnapshot day = snapshot(Map.of(
                "tarde", Map.of("prato", "Rascunho de teste", "status", "Rascunho"),
                "almoco", Map.of("principal", "Legumes assados")));
        assertEquals("Legumes assados", CardapioDiaActivity.selectMeal(day, "matriz", "MTZ", "Matriz", true)
                .child("principal").getValue());

        DataSnapshot legacy = snapshot(Map.of("pratoPrincipal", "Sopa"));
        assertEquals(legacy, CardapioDiaActivity.selectMeal(legacy, "matriz", "MTZ", "Matriz", true));
        assertNull(CardapioDiaActivity.selectMeal(legacy, "matriz", "MTZ", "Matriz", false));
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
