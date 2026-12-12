package com.example.visualizadorapp.utils;

import com.google.firebase.database.DataSnapshot;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Adaptador dos registros Firebase para o cálculo diário, sem receitas fixas de 100 pessoas. */
public final class ComprasPlanejadas {
    public static final class Item {
        public String nome, medida;
        public boolean revisar;
        private boolean saldoConhecido;
        public final List<PlanejamentoInteligente.Demanda> demandas = new ArrayList<>();
        public final List<PlanejamentoInteligente.Lote> lotes = new ArrayList<>();
        public String descricao(boolean entregasLidas) {
            if (demandas.isEmpty()) return "Sem demanda planejada nesta unidade e período. Cadastre a quantidade por pessoa e o público no planejamento; compra não calculada.";
            PlanejamentoInteligente.Compra c = PlanejamentoInteligente.compra(demandas, lotes);
            return String.format(Locale.forLanguageTag("pt-BR"),
                    "Demanda %.2f − estoque utilizável %.2f − entregas confirmadas utilizadas %.2f = comprar %.2f %s. Confiança dos dados: %s. %s",
                    c.demanda, c.estoqueUtilizado, c.entregasUtilizadas, c.comprar, medida,
                    revisar || !saldoConhecido || !entregasLidas ? "baixa" : "média",
                    !entregasLidas ? "Entregas indisponíveis; cálculo conservador sem descontá-las."
                            : revisar || !saldoConhecido ? "Há registros incompletos; confirme saldo, validade e medida antes de comprar."
                            : "Base: planos salvos; lotes consumidos uma vez e somente até sua validade. Não é uma previsão estatística.");
        }
    }
    private static String texto(DataSnapshot s, String campo) {
        Object v = s.child(campo).getValue(); return v == null ? "" : v.toString().trim();
    }
    private static double numero(DataSnapshot s, String campo) {
        Object v = s.child(campo).getValue();
        try { double n = Double.parseDouble(String.valueOf(v)); return PlanejamentoInteligente.valido(n) ? n : Double.NaN; }
        catch (Exception e) { return Double.NaN; }
    }
    private static boolean dataValida(String data) {
        try { LocalDate.parse(data); return true; } catch (Exception e) { return false; }
    }
    private static Item item(Map<String, Item> itens, String nome, String medida) {
        String m = PlanejamentoInteligente.medida(medida);
        String chave = PlanejamentoInteligente.normalizar(nome) + " [" + m + "]";
        Item i = itens.get(chave);
        if (i == null) { i = new Item(); i.nome = nome; i.medida = m; itens.put(chave, i); }
        return i;
    }
    public static Map<String, Item> calcular(DataSnapshot planos, DataSnapshot estoque, DataSnapshot entregas,
                                            String unidadeId, String inicio, String fim) {
        List<UnitPlanningReader.Plan> list = new ArrayList<>();
        for (DataSnapshot day : planos.getChildren()) for (DataSnapshot shift : day.getChildren()) {
            DataSnapshot plan = shift.child("unidades").child(unidadeId);
            if (!plan.exists() && unidadeId.equals(texto(shift, "unidadeId"))) plan = shift;
            list.add(new UnitPlanningReader.Plan(day.getKey(), shift.getKey(), plan));
        }
        return calcular(list, estoque, entregas, unidadeId, inicio, fim);
    }
    public static Map<String, Item> calcular(List<UnitPlanningReader.Plan> planos, DataSnapshot estoque, DataSnapshot entregas,
                                            String unidadeId, String inicio, String fim) {
        if (unidadeId == null || unidadeId.isEmpty()) throw new IllegalArgumentException("Unidade obrigatória");
        Map<String, Item> itens = new LinkedHashMap<>();
        for (UnitPlanningReader.Plan entry : planos) {
            if (!dataValida(entry.date) || entry.date.compareTo(inicio) < 0 || entry.date.compareTo(fim) > 0) continue;
            DataSnapshot plano = entry.snapshot;
                if (!plano.exists() || Boolean.TRUE.equals(plano.child("fechado").getValue(Boolean.class))) continue;
                for (DataSnapshot ingrediente : plano.child("itens").getChildren()) {
                    String nome = texto(ingrediente, "nome"), medida = texto(ingrediente, "unidade");
                    if (nome.isEmpty() || medida.isEmpty()) continue;
                    Item i = item(itens, nome, medida);
                    double qtd = numero(ingrediente, "quantidadeSeparar");
                    if (Double.isNaN(qtd)) { i.revisar = true; continue; }
                    i.demandas.add(new PlanejamentoInteligente.Demanda(entry.date, qtd));
                }
        }
        for (DataSnapshot saldo : estoque.getChildren()) {
            if (!unidadeId.equals(texto(saldo, "unidadeId"))) continue;
            String nome = texto(saldo, "nomeIngrediente"), medida = texto(saldo, "unidade");
            if (nome.isEmpty() || medida.isEmpty()) continue;
            Item i = item(itens, nome, medida);
            double qtd = numero(saldo, "quantidadeNumero");
            i.saldoConhecido = !Double.isNaN(qtd);
            String validade = texto(saldo, "dataValidade");
            String status = PlanejamentoInteligente.normalizar(texto(saldo, "status"));
            if (status.equals("vencido") || status.equals("faltando") || status.equals("bloqueado")) continue;
            if (Double.isNaN(qtd) || (!validade.isEmpty() && !dataValida(validade))) { i.revisar = true; continue; }
            if (validade.isEmpty()) i.revisar = true;
            i.lotes.add(new PlanejamentoInteligente.Lote(inicio, validade, qtd, false));
        }
        if (entregas != null) for (DataSnapshot entrega : entregas.getChildren()) {
            if (!unidadeId.equals(texto(entrega, "unidadeId"))) continue;
            String status = PlanejamentoInteligente.normalizar(texto(entrega, "status"));
            if (!(status.equals("confirmada") || status.equals("em transporte") || (status.equals("entregue parcial") && Boolean.TRUE.equals(entrega.child("confirmada").getValue(Boolean.class))))) continue;
            String data = texto(entrega, "dataIso");
            if (!dataValida(data) || data.compareTo(inicio) < 0 || data.compareTo(fim) > 0) continue;
            String nome = texto(entrega, "item"), medida = texto(entrega, "unidade");
            if (nome.isEmpty() || medida.isEmpty()) continue;
            double pedido = numero(entrega, "qtdPedida"), recebido = numero(entrega, "qtdEntregue");
            if (!entrega.hasChild("qtdEntregue")) recebido = 0;
            if (Double.isNaN(pedido) || Double.isNaN(recebido) || recebido > pedido) continue;
            String validade = texto(entrega, "dataValidade");
            if (!validade.isEmpty() && !dataValida(validade)) continue;
            Item i = item(itens, nome, medida);
            if (validade.isEmpty()) i.revisar = true;
            i.lotes.add(new PlanejamentoInteligente.Lote(data, validade, pedido - recebido, true));
        }
        return itens;
    }
}
