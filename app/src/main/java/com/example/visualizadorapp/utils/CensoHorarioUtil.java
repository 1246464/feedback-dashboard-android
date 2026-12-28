package com.example.visualizadorapp.utils;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.text.Normalizer;
import java.util.regex.Pattern;

/** Regras simples de exibição do censo durante o dia. */
public final class CensoHorarioUtil {

    private CensoHorarioUtil() {}

    private static final List<String> REFEICOES = Arrays.asList(
            "Café da manhã", "Almoço", "Lanche", "Jantar", "Ceia");
    private static final List<String> HORARIOS = Arrays.asList("09:00", "12:00", "15:00", "19:00", "21:00");
    private static final int[] INICIO_FILA = {360, 660, 900, 1080, 1260};
    private static final Pattern DIGITOS = Pattern.compile("[0-9]+|[^0-9]+");

    public static String refeicaoNoMinuto(int minuto) {
        for (int index = INICIO_FILA.length - 1; index >= 0; index--) {
            if (minuto >= INICIO_FILA[index]) return REFEICOES.get(index);
        }
        return "";
    }

    public static String horarioPrevisto(String refeicao) {
        int index = REFEICOES.indexOf(refeicao);
        return index >= 0 ? HORARIOS.get(index) : "";
    }

    public static boolean refeicaoAnterior(String refeicao, String atual) {
        int index = REFEICOES.indexOf(refeicao);
        return index >= 0 && index < REFEICOES.indexOf(atual);
    }

    public static String quartoDoLeito(String leito) {
        String value = leito == null ? "" : leito.trim();
        return value.replaceFirst("^([0-9]+)\\s*[-/]\\s*[0-9]+$", "$1");
    }

    public static int compararSetores(String left, String right) {
        int rank = Integer.compare(prioridadeSetor(left), prioridadeSetor(right));
        return rank == 0 ? normalizar(left).compareTo(normalizar(right)) : rank;
    }

    private static int prioridadeSetor(String label) {
        String value = normalizar(label);
        if (value.contains("emergencia")) return 0;
        if (value.contains("internacao")) return 1;
        if (value.contains("maternidade")) return 2;
        return 3;
    }

    public static int compararLeitos(String first, String second) {
        String a = normalizar(first);
        String b = normalizar(second);
        java.util.regex.Matcher left = DIGITOS.matcher(a);
        java.util.regex.Matcher right = DIGITOS.matcher(b);
        while (left.find() && right.find()) {
            String x = left.group();
            String y = right.group();
            int result;
            if (Character.isDigit(x.charAt(0)) && Character.isDigit(y.charAt(0))) {
                String numberX = x.replaceFirst("^0+(?!$)", "");
                String numberY = y.replaceFirst("^0+(?!$)", "");
                result = Integer.compare(numberX.length(), numberY.length());
                if (result == 0) result = numberX.compareTo(numberY);
            } else {
                result = x.compareTo(y);
            }
            if (result != 0) return result;
        }
        return Integer.compare(a.length(), b.length());
    }

    private static String normalizar(String value) {
        return Normalizer.normalize(value == null ? "" : value.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    public static int ordemRefeicao(String refeicao) {
        String label = normalizar(refeicao);
        for (int i = 0; i < REFEICOES.size(); i++) {
            if (normalizar(REFEICOES.get(i)).equals(label)) return i;
        }
        return REFEICOES.size();
    }

    public static String chavePessoaNoHistorico(String tipo, String nome, String leito, String fonte,
                                               String identificador, String origem, String refeicao, String id) {
        String person = normalizar(nome);
        String place = normalizar(leito);
        String key;
        if (!fonte.isEmpty() && !identificador.isEmpty()) {
            key = "fonte|" + fonte + "|" + identificador + "|" + person;
        } else if (!person.isEmpty() && !place.isEmpty()) {
            key = "leito|" + place + "|" + person;
        } else if (!refeicao.isEmpty() && origem.contains(":pessoa:") && origem.endsWith(":" + refeicao)) {
            key = "origem|" + origem.substring(0, origem.length() - refeicao.length() - 1);
        } else {
            key = "registro|" + id;
        }
        return tipo + "|" + key;
    }

    public static List<String> opcoesRefeicao() {
        return Arrays.asList("Todas", "Café da manhã", "Almoço", "Lanche", "Jantar", "Ceia");
    }

    public static boolean extraDisponivel(String dia, String dataServico, String status,
                                          String plantao, String plantaoPedido, boolean todosPlantoes) {
        boolean liberada = "APROVADA".equals(status) || "EM_PREPARO".equals(status);
        return dia.equals(dataServico) && liberada &&
                (todosPlantoes || plantao.equalsIgnoreCase(plantaoPedido)
                        || "Não informado".equalsIgnoreCase(plantaoPedido));
    }

}
