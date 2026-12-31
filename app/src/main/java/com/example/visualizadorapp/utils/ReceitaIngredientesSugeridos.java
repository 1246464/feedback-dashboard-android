package com.example.visualizadorapp.utils;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ReceitaIngredientesSugeridos {

    public static final int REFEICOES_BASE = 100;

    private ReceitaIngredientesSugeridos() {}

    public static class ItemReceita {
        public final String nome;
        public final float quantidadeBase;
        public final String unidade;

        public ItemReceita(String nome, float quantidadeBase, String unidade) {
            this.nome = nome;
            this.quantidadeBase = quantidadeBase;
            this.unidade = unidade;
        }
    }

    public static List<ItemReceita> sugerirIngredientes(String itemCardapio) {
        String texto = normalizar(itemCardapio);
        List<ItemReceita> itens = new ArrayList<>();
        if (texto.isEmpty()) return itens;

        if (texto.contains("arroz")) {
            itens.add(new ItemReceita("Arroz", 8f, "kg"));
            itens.add(new ItemReceita("Alho", 0.4f, "kg"));
            itens.add(new ItemReceita("Óleo", 1f, "L"));
            itens.add(new ItemReceita("Sal", 0.3f, "kg"));
        }
        if (texto.contains("feijao")) {
            itens.add(new ItemReceita("Feijão", 7f, "kg"));
            itens.add(new ItemReceita("Alho", 0.4f, "kg"));
            itens.add(new ItemReceita("Cebola", 1.5f, "kg"));
            itens.add(new ItemReceita("Louro", 0.05f, "kg"));
        }
        if (texto.contains("frango")) {
            itens.add(new ItemReceita("Frango", 14f, "kg"));
            itens.add(new ItemReceita("Alho", 0.5f, "kg"));
            itens.add(new ItemReceita("Cebola", 2f, "kg"));
            itens.add(new ItemReceita("Tempero", 0.5f, "kg"));
        }
        if (texto.contains("carne") || texto.contains("bovina") || texto.contains("boi")) {
            itens.add(new ItemReceita("Carne bovina", 15f, "kg"));
            itens.add(new ItemReceita("Alho", 0.5f, "kg"));
            itens.add(new ItemReceita("Cebola", 2f, "kg"));
            itens.add(new ItemReceita("Tempero", 0.5f, "kg"));
        }
        if (texto.contains("peixe")) {
            itens.add(new ItemReceita("Peixe", 14f, "kg"));
            itens.add(new ItemReceita("Limão", 2f, "kg"));
            itens.add(new ItemReceita("Alho", 0.4f, "kg"));
            itens.add(new ItemReceita("Tempero", 0.4f, "kg"));
        }
        if (texto.contains("ovo") || texto.contains("omelete")) {
            itens.add(new ItemReceita("Ovos", 120f, "un"));
            itens.add(new ItemReceita("Óleo", 0.5f, "L"));
            itens.add(new ItemReceita("Sal", 0.1f, "kg"));
        }
        if (texto.contains("macarrao") || texto.contains("massa")) {
            itens.add(new ItemReceita("Macarrão", 9f, "kg"));
            itens.add(new ItemReceita("Molho de tomate", 6f, "kg"));
            itens.add(new ItemReceita("Cebola", 1.5f, "kg"));
        }
        if (texto.contains("salada") || texto.contains("alface")) {
            itens.add(new ItemReceita("Alface", 18f, "un"));
            itens.add(new ItemReceita("Tomate", 6f, "kg"));
            itens.add(new ItemReceita("Cenoura", 4f, "kg"));
        }
        if (texto.contains("tomate")) {
            itens.add(new ItemReceita("Tomate", 6f, "kg"));
        }
        if (texto.contains("batata")) {
            itens.add(new ItemReceita("Batata", 12f, "kg"));
        }
        if (texto.contains("mandioca") || texto.contains("aipim")) {
            itens.add(new ItemReceita("Mandioca", 12f, "kg"));
        }
        if (texto.contains("farofa")) {
            itens.add(new ItemReceita("Farinha de mandioca", 5f, "kg"));
            itens.add(new ItemReceita("Cebola", 1f, "kg"));
            itens.add(new ItemReceita("Óleo", 0.8f, "L"));
        }
        if (texto.contains("pudim")) {
            itens.add(new ItemReceita("Leite condensado", 12f, "un"));
            itens.add(new ItemReceita("Leite", 8f, "L"));
            itens.add(new ItemReceita("Ovos", 60f, "un"));
            itens.add(new ItemReceita("Açúcar", 4f, "kg"));
        }
        if (texto.contains("gelatina")) {
            itens.add(new ItemReceita("Gelatina", 12f, "pct"));
        }
        if (texto.contains("fruta") || texto.contains("banana") || texto.contains("maca") || texto.contains("maça")) {
            itens.add(new ItemReceita("Fruta", 100f, "un"));
        }

        return itens;
    }

    public static String normalizar(String value) {
        if (value == null) return "";
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return normalized.toLowerCase(Locale.ROOT).trim();
    }
}
