package com.example.visualizadorapp.utils;

import androidx.annotation.NonNull;

import com.example.visualizadorapp.model.Cardapio;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public final class CardapioPublicado {
    private static final String TODOS = "_todas";

    private CardapioPublicado() {}

    public static final class Dia {
        private final List<DataSnapshot> unidades;
        private final DataSnapshot geral;
        private final DataSnapshot legado;
        private final String unidadeId;
        private final String codigo;
        private final String nome;

        public Dia(List<DataSnapshot> unidades, DataSnapshot geral, DataSnapshot legado,
                   String unidadeId, String codigo, String nome) {
            this.unidades = unidades;
            this.geral = geral;
            this.legado = legado;
            this.unidadeId = unidadeId;
            this.codigo = codigo;
            this.nome = nome;
        }

        public DataSnapshot refeicao(boolean almoco) {
            String turno = almoco ? "tarde" : "noite";
            for (DataSnapshot unidade : unidades) {
                DataSnapshot refeicao = unidade.child(turno);
                if (publicado(refeicao, refeicao)) return refeicao;
            }
            DataSnapshot daUnidade = selecionarLegado(legado, unidadeId, codigo, nome, almoco, false);
            if (daUnidade != null) return daUnidade;
            DataSnapshot compartilhado = geral == null ? null : geral.child(turno);
            if (publicado(compartilhado, compartilhado)) return compartilhado;
            return selecionarLegado(legado, unidadeId, codigo, nome, almoco, true);
        }
    }

    public static List<String> escopo(DataSnapshot perfil) {
        return Arrays.asList(texto(perfil, "empresaId"), texto(perfil, "unidadeId"),
                texto(perfil, "unidadeCodigo"), texto(perfil, "unidadeNome"));
    }

    public static Runnable observar(DatabaseReference empresa, String data, DataSnapshot perfil, Consumer<Dia> render) {
        String unidadeId = texto(perfil, "unidadeId");
        String codigo = texto(perfil, "unidadeCodigo");
        String nome = texto(perfil, "unidadeNome");
        Set<String> unidades = new LinkedHashSet<>();
        for (String chave : new String[]{unidadeId, codigo}) {
            if (!chave.isEmpty() && !TODOS.equals(chave) && !chave.matches(".*[.#$\\[\\]/].*")) unidades.add(chave);
        }
        DatabaseReference publicados = empresa.child("cardapiosPublicados");
        List<DatabaseReference> refs = new ArrayList<>();
        for (String unidade : unidades) refs.add(publicados.child(unidade).child(data));
        refs.add(publicados.child(TODOS).child(data));
        refs.add(empresa.child(FirebaseConstants.NODE_CARDAPIOS).child(data));

        List<ValueEventListener> listeners = new ArrayList<>();
        DataSnapshot[] valores = new DataSnapshot[refs.size()];
        boolean[] carregados = new boolean[refs.size()];
        boolean[] fechado = {false};
        for (int i = 0; i < refs.size(); i++) {
            final int indice = i;
            ValueEventListener listener = new ValueEventListener() {
                @Override public void onDataChange(@NonNull DataSnapshot snapshot) { atualizar(snapshot); }
                @Override public void onCancelled(@NonNull DatabaseError error) { atualizar(null); }
                private void atualizar(DataSnapshot snapshot) {
                    if (fechado[0]) return;
                    valores[indice] = snapshot;
                    carregados[indice] = true;
                    for (boolean pronto : carregados) if (!pronto) return;
                    List<DataSnapshot> porUnidade = new ArrayList<>();
                    for (int j = 0; j < unidades.size(); j++) if (valores[j] != null) porUnidade.add(valores[j]);
                    render.accept(new Dia(porUnidade, valores[unidades.size()], valores[unidades.size() + 1],
                            unidadeId, codigo, nome));
                }
            };
            listeners.add(listener);
            refs.get(indice).addValueEventListener(listener);
        }
        return () -> {
            fechado[0] = true;
            for (int i = 0; i < refs.size(); i++) refs.get(i).removeEventListener(listeners.get(i));
        };
    }

    private static DataSnapshot selecionarLegado(DataSnapshot dia, String unidade, String codigo, String nome,
                                                 boolean almoco, boolean geral) {
        if (dia == null) return null;
        String[] chaves = almoco ? new String[]{"tarde", "almoco"} : new String[]{"noite", "janta", "jantar"};
        for (String chave : chaves) {
            DataSnapshot refeicao = dia.child(chave);
            if (publicado(dia, refeicao) && corresponde(dia, refeicao, unidade, codigo, nome, geral)) return refeicao;
        }
        return almoco && publicado(dia, dia) && corresponde(dia, dia, unidade, codigo, nome, geral) ? dia : null;
    }

    private static boolean publicado(DataSnapshot dia, DataSnapshot refeicao) {
        if (refeicao == null || principal(refeicao).isEmpty()) return false;
        String status = texto(refeicao, "status");
        if (status.isEmpty()) status = texto(dia, "status");
        if ("Publicado".equalsIgnoreCase(status)) return true;
        if (!status.isEmpty() && !"Aprovado".equalsIgnoreCase(status)) return false;
        return refeicao.child("publicadoEm").exists() || dia.child("publicadoEm").exists();
    }

    private static boolean corresponde(DataSnapshot dia, DataSnapshot refeicao, String unidade, String codigo,
                                       String nome, boolean geral) {
        boolean temEscopo = refeicao.hasChild("unidadeId") || refeicao.hasChild("idUnidade")
                || refeicao.hasChild("unidade_id") || refeicao.hasChild("unidadeNome") || refeicao.hasChild("nomeUnidade");
        DataSnapshot escopo = temEscopo ? refeicao : dia;
        String id = texto(escopo, "unidadeId", "idUnidade", "unidade_id");
        if (!id.isEmpty()) return geral ? "todas".equalsIgnoreCase(id) : id.equals(unidade) || id.equals(codigo);
        String rotulo = texto(escopo, "unidadeNome", "nomeUnidade");
        return geral ? rotulo.isEmpty() || "todas".equalsIgnoreCase(rotulo)
                : !rotulo.isEmpty() && rotulo.equalsIgnoreCase(nome);
    }

    public static Cardapio modelo(String data, DataSnapshot refeicao) {
        if (refeicao == null) return null;
        Cardapio cardapio = new Cardapio();
        cardapio.setData(data);
        cardapio.setPratoPrincipal(principal(refeicao));
        cardapio.setGuarnicao(texto(refeicao, "guarnicao"));
        cardapio.setAcompanhamento(texto(refeicao, "acompanhamento"));
        cardapio.setSalada(texto(refeicao, "salada", "verdura"));
        cardapio.setSobremesa(texto(refeicao, "sobremesaLocal", "sobremesa"));
        return cardapio;
    }

    private static String principal(DataSnapshot refeicao) {
        Object valor = refeicao.getValue();
        return valor instanceof String ? ((String) valor).trim()
                : texto(refeicao, "pratoPrincipal", "prato", "proteina", "principal");
    }

    public static String texto(DataSnapshot snapshot, String... chaves) {
        for (String chave : chaves) {
            Object valor = snapshot.child(chave).getValue();
            if (valor instanceof String) {
                String texto = ((String) valor).trim();
                if (!texto.isEmpty() && !"-".equals(texto)) return texto;
            }
        }
        return "";
    }
}
