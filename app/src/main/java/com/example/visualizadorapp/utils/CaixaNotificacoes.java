package com.example.visualizadorapp.utils;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CaixaNotificacoes {
    private CaixaNotificacoes() {}

    public static final class Aviso {
        public final String id, tipo, titulo, mensagem;
        public final long criadaEm;
        public final boolean lida;

        private Aviso(DataSnapshot item) {
            id = item.getKey();
            tipo = item.child("tipo").getValue(String.class);
            titulo = item.child("titulo").getValue(String.class);
            mensagem = item.child("mensagem").getValue(String.class);
            Long data = item.child("criadaEm").getValue(Long.class);
            criadaEm = data == null ? 0L : data;
            lida = Boolean.TRUE.equals(item.child("lida").getValue());
        }
    }

    public static DatabaseReference referencia(String uid, String empresa) {
        return FirebaseConstants.getDatabase().getReference("notificationInbox").child(uid).child(empresa);
    }

    public static Query recentes(DatabaseReference ref) {
        return ref.orderByChild("criadaEm").limitToLast(50);
    }

    public static List<Aviso> ler(DataSnapshot dados) {
        List<Aviso> avisos = new ArrayList<>();
        for (DataSnapshot item : dados.getChildren()) {
            Aviso aviso = new Aviso(item);
            if (aviso.id != null && aviso.tipo != null && aviso.titulo != null && aviso.mensagem != null) avisos.add(aviso);
        }
        Collections.reverse(avisos);
        return avisos;
    }
}
