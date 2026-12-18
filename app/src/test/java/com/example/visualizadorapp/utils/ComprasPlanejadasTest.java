package com.example.visualizadorapp.utils;

import com.google.firebase.database.DataSnapshot;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

public class ComprasPlanejadasTest {
    private Map<String, Object> map(Object... pairs) {
        Map<String, Object> r = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) r.put((String) pairs[i], pairs[i+1]);
        return r;
    }
    private DataSnapshot snap(String key, Object value) {
        DataSnapshot s = mock(DataSnapshot.class);
        when(s.getKey()).thenReturn(key); when(s.exists()).thenReturn(value != null);
        when(s.getValue()).thenReturn(value);
        when(s.getValue(String.class)).thenReturn(value instanceof String ? (String) value : null);
        when(s.getValue(Boolean.class)).thenReturn(value instanceof Boolean ? (Boolean) value : null);
        Map<?, ?> fields = value instanceof Map ? (Map<?, ?>) value : Collections.emptyMap();
        when(s.child(anyString())).thenAnswer(inv -> snap(inv.getArgument(0), fields.get(inv.getArgument(0))));
        when(s.hasChild(anyString())).thenAnswer(inv -> fields.containsKey(inv.getArgument(0)));
        List<DataSnapshot> children = new ArrayList<>();
        fields.forEach((k, v) -> children.add(snap(String.valueOf(k), v)));
        when(s.getChildren()).thenReturn(children);
        return s;
    }
    private Map<String, Object> plan(String unit, double amount) {
        return map("unidadeId", unit, "fechado", false, "itens", map("arroz", map("nome", "Arroz", "unidade", "kg", "quantidadeSeparar", amount)));
    }
    private Map<String, Object> stock(String unit, double amount) {
        return map("unidadeId", unit, "nomeIngrediente", "Arroz", "unidade", "kg", "quantidadeNumero", amount, "dataValidade", "2026-10-01");
    }
    @Test public void agregaTurnosDaMesmaUnidadeESubtraiSaldoUmaVez() {
        DataSnapshot planos = snap("planos", map("2026-09-23", map("TARDE", map("unidades", map("a", plan("a", 8))), "NOITE", map("unidades", map("a", plan("a", 8))))));
        Map<String, ComprasPlanejadas.Item> r = ComprasPlanejadas.calcular(planos,
                snap("estoque", map("1", stock("a", 10), "2", stock("b", 100))), null, "a", "2026-09-23", "2026-09-29");
        ComprasPlanejadas.Item i = r.values().iterator().next();
        assertEquals(6, PlanejamentoInteligente.compra(i.demandas, i.lotes).comprar, .0001);
    }
    @Test public void planosLegadosSemUnidadeNaoSaoAtribuidos() {
        Map<String, Object> legacy = plan("", 100);
        Map<String, ComprasPlanejadas.Item> r = ComprasPlanejadas.calcular(snap("planos", map("2026-09-23", map("TARDE", legacy))),
                snap("estoque", Collections.emptyMap()), null, "a", "2026-09-23", "2026-09-29");
        assertTrue(r.isEmpty());
    }
    @Test public void entregaConfirmadaParcialSoContaRestoEUnidadeCorreta() {
        Map<String, Object> delivery = map("unidadeId", "a", "item", "Arroz", "unidade", "kg", "qtdPedida", 10,
                "qtdEntregue", 7, "status", "Confirmada", "dataIso", "2026-09-23", "dataValidade", "2026-10-01");
        Map<String, ComprasPlanejadas.Item> r = ComprasPlanejadas.calcular(snap("planos", map("2026-09-23", map("TARDE", plan("a", 8)))),
                snap("estoque", map("1", stock("a", 1))), snap("entregas", map("1", delivery)), "a", "2026-09-23", "2026-09-29");
        ComprasPlanejadas.Item i = r.values().iterator().next();
        assertEquals(4, PlanejamentoInteligente.compra(i.demandas, i.lotes).comprar, .0001);
        assertTrue(i.descricao(false).contains("indisponíveis"));
    }
    @Test public void planosFechadosNaoGeramNovaCompra() {
        Map<String, Object> closed = plan("a", 100); closed.put("fechado", true);
        assertTrue(ComprasPlanejadas.calcular(snap("planos", map("2026-09-23", map("TARDE", closed))),
                snap("estoque", Collections.emptyMap()), null, "a", "2026-09-23", "2026-09-29").isEmpty());
    }
}
