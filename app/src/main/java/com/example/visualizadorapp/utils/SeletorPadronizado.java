package com.example.visualizadorapp.utils;

import android.content.Context;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;

import java.util.ArrayList;
import java.util.List;

/** Configura campos de seleção sem permitir texto fora do catálogo apresentado. */
public final class SeletorPadronizado {

    private SeletorPadronizado() {}

    public static void configurar(Context context, AutoCompleteTextView campo, List<String> opcoes) {
        configurar(context, campo, opcoes, null);
    }

    public static void configurar(Context context, AutoCompleteTextView campo, List<String> opcoes,
                                  String valorAtual) {
        List<String> itens = new ArrayList<>(opcoes);
        String atual = PadroesOperacionais.normalizarNomeLivre(valorAtual);
        if (!atual.isEmpty() && PadroesOperacionais.opcaoCanonica(atual, itens) == null) {
            itens.add(atual);
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                android.R.layout.simple_dropdown_item_1line, itens);
        campo.setAdapter(adapter);
        campo.setThreshold(0);
        campo.setInputType(InputType.TYPE_NULL);
        campo.setKeyListener(null);
        campo.setOnClickListener(v -> campo.showDropDown());
        campo.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) campo.showDropDown();
        });
        if (!atual.isEmpty()) campo.setText(atual, false);
    }

    public static String valorCanonico(AutoCompleteTextView campo, List<String> opcoes) {
        String atual = PadroesOperacionais.normalizarNomeLivre(campo.getText().toString());
        String canonico = PadroesOperacionais.opcaoCanonica(atual, opcoes);
        if (canonico != null) return canonico;
        if (campo.getAdapter() != null) {
            for (int i = 0; i < campo.getAdapter().getCount(); i++) {
                Object item = campo.getAdapter().getItem(i);
                if (item != null && item.toString().equalsIgnoreCase(atual)) return item.toString();
            }
        }
        return null;
    }
}
