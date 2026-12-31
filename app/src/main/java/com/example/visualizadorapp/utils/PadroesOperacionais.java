package com.example.visualizadorapp.utils;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Valores canônicos compartilhados pelos formulários que alimentam regras e cálculos. */
public final class PadroesOperacionais {

    public static final List<String> PRATOS_PRINCIPAIS = imutavel(
            "Picadinho de carne ao molho suculento", "Almôndegas ao molho",
            "Sobrecoxa assada", "Linguiça toscana acebolada",
            "Bisteca suína ao molho barbecue", "Filé de frango",
            "Filé de frango empanado", "Frango assado",
            "Frango grelhado ao molho mostarda", "Carne moída refogada",
            "Peixe no fubá", "Cação cozido", "Charuto de repolho",
            "Escondidinho de calabresa", "Copa ao molho escuro",
            "Coxão duro", "Ovo mexido", "Ovo cozido", "Não se aplica"
    );

    public static final List<String> GUARNICOES = imutavel(
            "Farofa simples", "Macarrão alho e óleo", "Polenta cremosa",
            "Virado de acelga", "Virado de couve", "Virado de cebola",
            "Creme de milho", "Pirão de peixe", "Purê de batata",
            "Cenoura sauté", "Batata palha", "Parafuso alho e óleo",
            "Não se aplica"
    );

    public static final List<String> ACOMPANHAMENTOS = imutavel(
            "Arroz branco", "Feijão carioca", "Arroz branco e feijão carioca",
            "Arroz integral", "Feijão preto", "Legumes salteados", "Não se aplica"
    );

    public static final List<String> SALADAS = imutavel(
            "Salada de acelga com cenoura", "Salada de repolho",
            "Salada de beterraba ralada", "Salada de pepino", "Salada de acelga",
            "Salada vinagrete de repolho", "Salada de cenoura ralada",
            "Salada de repolho bicolor", "Salada mix de folhas", "Não se aplica"
    );

    public static final List<String> SOBREMESAS = imutavel(
            "Gelatina", "Gelatina sabores", "Doce de bar", "Melancia", "Banana",
            "Laranja", "Maçã", "Pudim sabores", "Não se aplica"
    );

    public static final List<String> CATEGORIAS_ESTOQUE = imutavel(
            "Geral", "Carnes", "Hortifruti", "Secos", "Laticínios", "Bebidas",
            "Temperos", "Limpeza", "Descartáveis", "Perecíveis", "Estocáveis"
    );

    public static final List<String> UNIDADES_MEDIDA = imutavel(
            "Sem unidade", "kg", "g", "L", "ml", "un", "pct", "cx", "fardo",
            "saco", "lata", "garrafa", "bandeja"
    );

    public static final List<String> INGREDIENTES_BASE = imutavel(
            "Arroz", "Feijão", "Alho", "Óleo", "Sal", "Cebola", "Louro",
            "Frango", "Carne bovina", "Peixe", "Limão", "Tempero", "Ovos",
            "Macarrão", "Molho de tomate", "Alface", "Tomate", "Cenoura",
            "Batata", "Mandioca", "Farinha de mandioca", "Leite condensado",
            "Leite", "Açúcar", "Gelatina", "Fruta"
    );

    public static final List<String> TIPOS_UNIDADE = imutavel(
            "Matriz", "Filial", "Cozinha central", "Posto de atendimento"
    );

    public static final List<String> TURNOS_PLANEJAMENTO = imutavel("TARDE", "NOITE");

    public static final List<String> DIETAS = imutavel(
            "Geral", "HAS", "DM", "HAS/DM", "Leve", "Branda", "Pastosa", "Líquida"
    );

    private static final Map<String, String> ALIASES_UNIDADE;

    static {
        Map<String, String> aliases = new LinkedHashMap<>();
        alias(aliases, "kg", "kg", "quilo", "quilos", "quilograma", "quilogramas");
        alias(aliases, "g", "g", "grama", "gramas");
        alias(aliases, "L", "l", "lt", "litro", "litros");
        alias(aliases, "ml", "ml", "mililitro", "mililitros");
        alias(aliases, "un", "un", "und", "unidade", "unidades");
        alias(aliases, "pct", "pct", "pc", "pacote", "pacotes");
        alias(aliases, "cx", "cx", "caixa", "caixas");
        alias(aliases, "fardo", "fardo", "fardos");
        alias(aliases, "saco", "saco", "sacos");
        alias(aliases, "lata", "lata", "latas");
        alias(aliases, "garrafa", "garrafa", "garrafas");
        alias(aliases, "bandeja", "bandeja", "bandejas");
        alias(aliases, "", "", "sem unidade", "n/a", "na");
        ALIASES_UNIDADE = Collections.unmodifiableMap(aliases);
    }

    private PadroesOperacionais() {}

    public static String opcaoCanonica(String valor, List<String> opcoes) {
        String chave = chave(valor);
        if (chave.isEmpty()) return null;
        for (String opcao : opcoes) {
            if (chave(opcao).equals(chave)) return opcao;
        }
        return null;
    }

    public static boolean opcaoValidaOuVazia(String valor, List<String> opcoes) {
        return valor == null || valor.trim().isEmpty() || opcaoCanonica(valor, opcoes) != null;
    }

    public static String normalizarUnidadeMedida(String valor) {
        String unidade = ALIASES_UNIDADE.get(chave(valor));
        return unidade != null ? unidade : null;
    }

    public static String normalizarNomeLivre(String valor) {
        if (valor == null) return "";
        return valor.trim().replaceAll("\\s+", " ");
    }

    public static Float numeroDecimalValido(String valor) {
        if (valor == null || valor.trim().isEmpty()) return null;
        try {
            float numero = Float.parseFloat(valor.trim().replace(',', '.'));
            return Float.isFinite(numero) && numero >= 0 ? numero : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static Integer numeroInteiroPositivo(String valor) {
        if (valor == null) return null;
        String texto = valor.trim();
        if (!texto.matches("[0-9]+")) return null;
        try {
            long numero = Long.parseLong(texto);
            return numero > 0 && numero <= Integer.MAX_VALUE ? (int) numero : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static List<String> imutavel(String... valores) {
        return Collections.unmodifiableList(Arrays.asList(valores));
    }

    private static void alias(Map<String, String> destino, String canonico, String... aliases) {
        for (String item : aliases) destino.put(chave(item), canonico);
    }

    private static String chave(String valor) {
        if (valor == null) return "";
        return Normalizer.normalize(valor, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase(Locale.ROOT)
                .trim()
                .replaceAll("\\s+", " ");
    }
}
