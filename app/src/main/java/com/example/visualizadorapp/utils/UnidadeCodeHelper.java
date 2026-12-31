package com.example.visualizadorapp.utils;

import java.util.Locale;
import java.util.UUID;

public final class UnidadeCodeHelper {

    private UnidadeCodeHelper() {
    }

    public static String normalizarCodigo(String codigo) {
        if (codigo == null) {
            return "";
        }
        return codigo.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    public static String gerarCodigoUnidade(String empresaNome, String unidadeNome) {
        String base = (empresaNome == null ? "" : empresaNome) + (unidadeNome == null ? "" : unidadeNome);
        String codigo = normalizarCodigo(base);
        if (codigo.length() < 4) {
            codigo = "EMPRESA";
        }
        if (codigo.length() > 14) {
            codigo = codigo.substring(0, 14);
        }
        String sufixo = UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 6)
                .toUpperCase(Locale.ROOT);
        return codigo + sufixo;
    }
}
