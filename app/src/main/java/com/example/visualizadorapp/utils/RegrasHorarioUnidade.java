package com.example.visualizadorapp.utils;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.util.Calendar;
import java.util.Locale;

/** Cache das janelas de refeição da unidade ativa, com padrões retrocompatíveis. */
public final class RegrasHorarioUnidade {

    private static final Janela ALMOCO_PADRAO =
            new Janela("11:00", "14:00", "06:00", "14:00", "11:30", "15:00", "18:00");
    private static final Janela JANTAR_PADRAO =
            new Janela("18:00", "22:00", "19:00", "22:00", "18:30", "23:00", "00:00");

    private Janela almoco = ALMOCO_PADRAO;
    private Janela jantar = JANTAR_PADRAO;
    private DatabaseReference reference;
    private ValueEventListener listener;
    private String codigoAtual = "";
    private boolean pronta;

    public void observar(DatabaseReference root, DataSnapshot perfil, Runnable mudou) {
        String empresa = valor(perfil.child(FirebaseConstants.FIELD_EMPRESA_ID));
        String unidade = valor(perfil.child(FirebaseConstants.FIELD_UNIDADE_ID));
        String codigo = valor(perfil.child(FirebaseConstants.FIELD_UNIDADE_CODIGO));
        if (empresa.isEmpty() || (unidade.isEmpty() && codigo.isEmpty())) {
            parar();
            // Perfis antigos vinculados apenas à empresa usam os horários padrão.
            pronta = !empresa.isEmpty();
            mudou.run();
            return;
        }
        DatabaseReference unidades = root.child(FirebaseConstants.NODE_EMPRESAS).child(empresa).child("unidades");
        boolean procurarCodigo = unidade.isEmpty();
        DatabaseReference next = procurarCodigo ? unidades
                : unidades.child(unidade).child("regrasOperacionais").child("refeicoes");
        if (next.equals(reference) && codigo.equals(codigoAtual)) return;
        parar();
        reference = next;
        codigoAtual = codigo;
        listener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (listener != this) return;
                DataSnapshot origem = procurarCodigo ? regrasPeloCodigo(snapshot, codigo) : snapshot;
                if (origem != null) aplicar(origem);
                pronta = origem != null;
                mudou.run();
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (listener != this) return;
                parar();
                mudou.run();
            }
        };
        mudou.run();
        next.addValueEventListener(listener);
    }

    public void parar() {
        if (listener != null) reference.removeEventListener(listener);
        reference = null;
        listener = null;
        codigoAtual = "";
        pronta = false;
        almoco = ALMOCO_PADRAO;
        jantar = JANTAR_PADRAO;
    }

    private static DataSnapshot regrasPeloCodigo(DataSnapshot unidades, String codigo) {
        for (DataSnapshot unidade : unidades.getChildren()) {
            if (codigo.equals(unidade.getKey()) || codigo.equals(valor(unidade.child("codigo")))
                    || codigo.equals(valor(unidade.child(FirebaseConstants.FIELD_UNIDADE_CODIGO)))) {
                return unidade.child("regrasOperacionais").child("refeicoes");
            }
        }
        return null;
    }

    public boolean pronta() {
        return pronta;
    }

    void aplicar(DataSnapshot snapshot) {
        almoco = lerJanela(snapshot.child("almoco"), ALMOCO_PADRAO);
        DataSnapshot noite = snapshot.hasChild("jantar") ? snapshot.child("jantar") : snapshot.child("janta");
        jantar = lerJanela(noite, JANTAR_PADRAO);
    }

    public boolean dentroDoServico(String turno) {
        Janela janela = janela(turno);
        return dentro(agora(), janela.servicoInicio, janela.servicoFim);
    }

    public boolean podeReservar(String turno) {
        return podeReservarNoMinuto(turno, agora());
    }

    boolean podeReservarNoMinuto(String turno, int minuto) {
        Janela janela = janela(turno);
        return dentro(minuto, janela.reservaInicio, janela.reservaFim);
    }

    public boolean podeAvaliar() {
        int atual = agora();
        return podeAvaliarNoMinuto(atual);
    }

    boolean podeAvaliarNoMinuto(int atual) {
        return dentro(atual, almoco.avaliacaoInicio, almoco.avaliacaoFim)
                || dentro(atual, jantar.avaliacaoInicio, jantar.avaliacaoFim);
    }

    public boolean podeEscolher(String turno) {
        Janela janela = janela(turno);
        int inicio = normalizarMinutos(janela.servicoInicio) - 120;
        if (inicio < 0) inicio += 24 * 60;
        return dentro(agora(), minutosParaTexto(inicio), janela.servicoFim);
    }

    public String janelaServico(String turno) {
        Janela janela = janela(turno);
        return janela.servicoInicio + "–" + janela.servicoFim;
    }

    public String janelaReserva(String turno) {
        Janela janela = janela(turno);
        return janela.reservaInicio + "–" + janela.reservaFim;
    }

    public String janelaEscolha(String turno) {
        Janela janela = janela(turno);
        int inicio = normalizarMinutos(janela.servicoInicio) - 120;
        if (inicio < 0) inicio += 24 * 60;
        return minutosParaTexto(inicio) + "–" + janela.servicoFim;
    }

    public String limiteRetirada(String turno) {
        return janela(turno).retiradaLimite;
    }

    public String turnoParaMinuto(int minuto) {
        if (dentro(minuto, janela("ALMOÇO").servicoInicio, janela("ALMOÇO").servicoFim)) return "ALMOÇO";
        if (dentro(minuto, janela("JANTA").servicoInicio, janela("JANTA").servicoFim)) return "JANTA";
        return null;
    }

    private static Janela lerJanela(DataSnapshot snapshot, Janela padrao) {
        return new Janela(
                texto(snapshot, "servicoInicio", padrao.servicoInicio),
                texto(snapshot, "servicoFim", padrao.servicoFim),
                texto(snapshot, "reservaInicio", padrao.reservaInicio),
                texto(snapshot, "reservaFim", padrao.reservaFim),
                texto(snapshot, "avaliacaoInicio", padrao.avaliacaoInicio),
                texto(snapshot, "avaliacaoFim", padrao.avaliacaoFim),
                texto(snapshot, "retiradaLimite", padrao.retiradaLimite)
        );
    }

    private static String texto(DataSnapshot snapshot, String campo, String padrao) {
        String text = valor(snapshot.child(campo));
        return text.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]") ? text : padrao;
    }

    private static String valor(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        return value instanceof String ? ((String) value).trim() : "";
    }

    private Janela janela(String turno) {
        String normalizado = turno == null ? "" : turno.trim().toUpperCase(Locale.ROOT);
        return "JANTA".equals(normalizado) || "JANTAR".equals(normalizado) || "NOITE".equals(normalizado)
                ? jantar : almoco;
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
