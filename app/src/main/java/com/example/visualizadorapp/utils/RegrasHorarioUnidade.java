package com.example.visualizadorapp.utils;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Cache das janelas de refeição da unidade ativa, com padrões retrocompatíveis. */
public final class RegrasHorarioUnidade {

    private static final Map<String, Janela> JANELAS = new HashMap<>();

    static {
        restaurarPadroes();
    }

    private RegrasHorarioUnidade() {}

    public static void carregar(DatabaseReference root, String empresaId, String unidadeId, Runnable concluido) {
        restaurarPadroes();
        if (empresaId == null || empresaId.trim().isEmpty() || unidadeId == null || unidadeId.trim().isEmpty()) {
            concluido.run();
            return;
        }
        root.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaId))
                .child("unidades")
                .child(unidadeId)
                .child("regrasOperacionais")
                .child("refeicoes")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        aplicar(snapshot.child("almoco"), "ALMOÇO");
                        DataSnapshot jantar = snapshot.child("jantar").exists()
                                ? snapshot.child("jantar") : snapshot.child("janta");
                        aplicar(jantar, "JANTA");
                        concluido.run();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        concluido.run();
                    }
                });
    }

    public static boolean dentroDoServico(String turno) {
        Janela janela = janela(turno);
        return dentro(agora(), janela.servicoInicio, janela.servicoFim);
    }

    public static boolean podeReservar(String turno) {
        Janela janela = janela(turno);
        return dentro(agora(), janela.reservaInicio, janela.reservaFim);
    }

    public static boolean podeAvaliar() {
        int atual = agora();
        for (Janela janela : JANELAS.values()) {
            if (dentro(atual, janela.avaliacaoInicio, janela.avaliacaoFim)) return true;
        }
        return false;
    }

    public static boolean podeEscolher(String turno) {
        Janela janela = janela(turno);
        int inicio = normalizarMinutos(janela.servicoInicio) - 120;
        if (inicio < 0) inicio += 24 * 60;
        return dentro(agora(), minutosParaTexto(inicio), janela.servicoFim);
    }

    public static String janelaServico(String turno) {
        Janela janela = janela(turno);
        return janela.servicoInicio + "–" + janela.servicoFim;
    }

    public static String janelaReserva(String turno) {
        Janela janela = janela(turno);
        return janela.reservaInicio + "–" + janela.reservaFim;
    }

    public static String janelaEscolha(String turno) {
        Janela janela = janela(turno);
        int inicio = normalizarMinutos(janela.servicoInicio) - 120;
        if (inicio < 0) inicio += 24 * 60;
        return minutosParaTexto(inicio) + "–" + janela.servicoFim;
    }

    public static String limiteRetirada(String turno) {
        return janela(turno).retiradaLimite;
    }

    public static String turnoParaMinuto(int minuto) {
        if (dentro(minuto, janela("ALMOÇO").servicoInicio, janela("ALMOÇO").servicoFim)) return "ALMOÇO";
        if (dentro(minuto, janela("JANTA").servicoInicio, janela("JANTA").servicoFim)) return "JANTA";
        return null;
    }

    private static synchronized void restaurarPadroes() {
        JANELAS.clear();
        JANELAS.put("ALMOÇO", new Janela("11:00", "14:00", "06:00", "14:00", "11:30", "15:00", "18:00"));
        JANELAS.put("JANTA", new Janela("18:00", "22:00", "19:00", "22:00", "18:30", "23:00", "00:00"));
    }

    private static synchronized void aplicar(DataSnapshot snapshot, String turno) {
        if (!snapshot.exists()) return;
        Janela atual = janela(turno);
        JANELAS.put(turno, new Janela(
                texto(snapshot, "servicoInicio", atual.servicoInicio),
                texto(snapshot, "servicoFim", atual.servicoFim),
                texto(snapshot, "reservaInicio", atual.reservaInicio),
                texto(snapshot, "reservaFim", atual.reservaFim),
                texto(snapshot, "avaliacaoInicio", atual.avaliacaoInicio),
                texto(snapshot, "avaliacaoFim", atual.avaliacaoFim),
                texto(snapshot, "retiradaLimite", atual.retiradaLimite)
        ));
    }

    private static String texto(DataSnapshot snapshot, String campo, String padrao) {
        Object value = snapshot.child(campo).getValue();
        String text = value == null ? "" : String.valueOf(value).trim();
        return text.matches("\\d{2}:\\d{2}") ? text : padrao;
    }

    private static Janela janela(String turno) {
        String normalizado = turno == null ? "" : turno.trim().toUpperCase(Locale.ROOT);
        if ("JANTAR".equals(normalizado) || "NOITE".equals(normalizado)) normalizado = "JANTA";
        if ("TARDE".equals(normalizado)) normalizado = "ALMOÇO";
        Janela result = JANELAS.get(normalizado);
        return result != null ? result : JANELAS.get("ALMOÇO");
    }

    private static int agora() {
        Calendar calendar = Calendar.getInstance();
        return calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE);
    }

    private static boolean dentro(int atual, String inicioTexto, String fimTexto) {
        int inicio = normalizarMinutos(inicioTexto);
        int fim = normalizarMinutos(fimTexto);
        if (inicio <= fim) return atual >= inicio && atual < fim;
        return atual >= inicio || atual < fim;
    }

    private static int normalizarMinutos(String horario) {
        try {
            String[] parts = horario.split(":");
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static String minutosParaTexto(int minutos) {
        int normalizado = ((minutos % (24 * 60)) + (24 * 60)) % (24 * 60);
        return String.format(Locale.ROOT, "%02d:%02d", normalizado / 60, normalizado % 60);
    }

    private static final class Janela {
        final String servicoInicio;
        final String servicoFim;
        final String reservaInicio;
        final String reservaFim;
        final String avaliacaoInicio;
        final String avaliacaoFim;
        final String retiradaLimite;

        Janela(String servicoInicio, String servicoFim, String reservaInicio, String reservaFim,
               String avaliacaoInicio, String avaliacaoFim, String retiradaLimite) {
            this.servicoInicio = servicoInicio;
            this.servicoFim = servicoFim;
            this.reservaInicio = reservaInicio;
            this.reservaFim = reservaFim;
            this.avaliacaoInicio = avaliacaoInicio;
            this.avaliacaoFim = avaliacaoFim;
            this.retiradaLimite = retiradaLimite;
        }
    }
}
