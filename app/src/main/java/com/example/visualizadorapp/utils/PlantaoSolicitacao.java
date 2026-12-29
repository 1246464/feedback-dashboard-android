package com.example.visualizadorapp.utils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PlantaoSolicitacao {
    private static final Pattern INTERVALO = Pattern.compile("^(\\d{1,2})(?::(\\d{2}))?\\s*[-–]\\s*(\\d{1,2})(?::(\\d{2}))?$");

    private PlantaoSolicitacao() {}

    public static boolean apareceNaFila(String solicitado, String plantao, String horario, String escala, String cargo) {
        String requerido = normalizar(solicitado);
        if (requerido.isEmpty() || "nao_informado".equals(requerido) || "n_a".equals(requerido)) return true;
        String faixa = intervalo(horario);
        boolean cincoPorDois = "5x2".equals(normalizar(escala)) || "copeira_5x2".equals(normalizar(cargo))
                || "420-1020".equals(faixa);
        if ("5x2".equals(requerido)) return cincoPorDois;
        if (requerido.matches("(?:plantao_)?[ab]")) {
            return !cincoPorDois && requerido.replaceFirst("^plantao_", "")
                    .equals(normalizar(plantao).replaceFirst("^plantao_", ""));
        }
        String faixaSolicitada = intervalo(solicitado);
        return faixaSolicitada != null && faixaSolicitada.equals(faixa);
    }

    private static String normalizar(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim()
                .replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }

    private static String intervalo(String value) {
        Matcher match = INTERVALO.matcher(value == null ? "" : value.trim());
        if (!match.matches()) return null;
        return minuto(match.group(1), match.group(2)) + "-" + minuto(match.group(3), match.group(4));
    }

    private static int minuto(String hora, String min) {
        return Integer.parseInt(hora) * 60 + (min == null ? 0 : Integer.parseInt(min));
    }
}
