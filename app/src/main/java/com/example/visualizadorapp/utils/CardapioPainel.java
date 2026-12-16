package com.example.visualizadorapp.utils;

import com.google.firebase.database.DataSnapshot;

public final class CardapioPainel {
    private CardapioPainel() {}

    public static DataSnapshot refeicao(DataSnapshot dia, String turno, String unidade, String codigoUnidade) {
        DataSnapshot menu = dia.child(turno);
        if (!menu.exists()) menu = dia.child("noite".equals(turno) ? "janta" : "almoco");
        if (!menu.exists() && "tarde".equals(turno)) menu = dia;
        if (!menu.exists() || "rascunho".equalsIgnoreCase(texto(menu.child("status")))) return null;

        String unidadeMenu = texto(menu.child("unidadeId"));
        if (unidadeMenu.isEmpty()) unidadeMenu = texto(dia.child("unidadeId"));
        return unidadeMenu.isEmpty() || "todas".equalsIgnoreCase(unidadeMenu)
                || unidadeMenu.equals(unidade) || unidadeMenu.equals(codigoUnidade) ? menu : null;
    }

    public static String prato(DataSnapshot menu) {
        for (String field : new String[]{"pratoPrincipal", "proteina", "prato"}) {
            String prato = texto(menu.child(field));
            if (!prato.isEmpty()) return prato;
        }
        return "";
    }

    public static String complementos(DataSnapshot menu) {
        StringBuilder texto = new StringBuilder();
        campo(texto, "Guarnição", menu.child("guarnicao"));
        campo(texto, "Acompanhamento", menu.child("acompanhamento"));
        campo(texto, "Salada", menu.child("salada"));
        campo(texto, "Sobremesa", menu.child("sobremesa"));
        campo(texto, "Suco", menu.child("suco"));
        campo(texto, "Observação", menu.child("observacao"));
        return texto.toString();
    }

    public static String informacoesAdicionais(DataSnapshot menu) {
        StringBuilder texto = new StringBuilder();
        campo(texto, "Suco", menu.child("suco"));
        campo(texto, "Observação", menu.child("observacao"));
        return texto.toString();
    }

    private static void campo(StringBuilder target, String label, DataSnapshot snapshot) {
        String value = texto(snapshot);
        if (value.isEmpty()) return;
        if (target.length() > 0) target.append('\n');
        target.append(label).append(": ").append(value);
    }

    private static String texto(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        return value instanceof String ? ((String) value).trim() : "";
    }
}
