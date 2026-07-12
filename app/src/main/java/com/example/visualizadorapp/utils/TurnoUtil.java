package com.example.visualizadorapp.utils;

import java.util.Calendar;

/**
 * Utilitário para detectar e validar horários de turnos de refeição e reserva.
 */
public class TurnoUtil {

    public static final String TURNO_ALMOCO = "ALMOÇO";
    public static final String TURNO_JANTA = "JANTA";

    // Horários de SERVIÇO (Quando se come)
    private static final int ALMOCO_INICIO = 11;
    private static final int ALMOCO_FIM = 14;
    private static final int JANTA_INICIO = 18;
    private static final int JANTA_FIM = 22;

    // Horários de RESERVA (Quando se pode reservar)
    private static final int RESERVA_ALMOCO_START = 6;
    private static final int RESERVA_ALMOCO_END = 14;
    private static final int RESERVA_JANTA_START = 19;
    private static final int RESERVA_JANTA_END = 22;

    /** Verifica se pode fazer reserva no turno especificado com base na hora atual. */
    public static boolean podeReservar(String turno) {
        int horaAtual = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        
        if (TURNO_ALMOCO.equals(turno)) {
            return horaAtual >= RESERVA_ALMOCO_START && horaAtual < RESERVA_ALMOCO_END;
        }
        if (TURNO_JANTA.equals(turno)) {
            return horaAtual >= RESERVA_JANTA_START && horaAtual < RESERVA_JANTA_END;
        }
        return false;
    }

    /** 
     * Verifica se o horário de avaliação está liberado.
     * Só permite avaliar após o início do serviço (ex: 30 min após o início)
     */
    public static boolean podeAvaliar() {
        Calendar cal = Calendar.getInstance();
        int hora = cal.get(Calendar.HOUR_OF_DAY);
        int minuto = cal.get(Calendar.MINUTE);
        int tempoTotalMinutos = (hora * 60) + minuto;

        // Almoço: libera a partir das 11:30
        boolean almocoLiberado = tempoTotalMinutos >= (11 * 60 + 30) && tempoTotalMinutos < (15 * 60);
        // Janta: libera a partir das 18:30
        boolean jantaLiberada = tempoTotalMinutos >= (18 * 60 + 30) && tempoTotalMinutos < (23 * 60);

        return almocoLiberado || jantaLiberada;
    }

    public static String getHorarioFuncionamento(String turno) {
        if (TURNO_ALMOCO.equals(turno)) return "Almoço: 11:00 às 14:00 (Reserve das 06:00 às 14:00)";
        if (TURNO_JANTA.equals(turno)) return "Janta: 18:00 às 22:00 (Reserve das 19:00 às 22:00)";
        return "Desconhecido";
    }

    public static String getHoraLimiteRetirada(String turno) {
        if (TURNO_ALMOCO.equals(turno)) return "18:00";
        if (TURNO_JANTA.equals(turno)) return "00:00";
        return "Desconhecido";
    }

    /** Retorna o turno de refeição para uma hora cheia do dia. */
    public static String getTurnoForHora(int hora) {
        if (hora >= ALMOCO_INICIO && hora < ALMOCO_FIM) return TURNO_ALMOCO;
        if (hora >= JANTA_INICIO && hora < JANTA_FIM) return TURNO_JANTA;
        return null;
    }

    /** Mantém o nome antigo usado em testes e pontos legados do app. */
    public static boolean horaPertencentTurno(int hora, String turno) {
        String turnoDaHora = getTurnoForHora(hora);
        return turnoDaHora != null && turnoDaHora.equals(turno);
    }

    public static String getMensagemHorario(String turno) {
        if (TURNO_ALMOCO.equals(turno)) {
            return "O almoço funciona das 11:00 às 14:00. Reservas disponíveis das 06:00 às 14:00.";
        }
        if (TURNO_JANTA.equals(turno)) {
            return "A janta funciona das 18:00 às 22:00. Reservas disponíveis das 19:00 às 22:00.";
        }
        return "Turno desconhecido. Verifique o horário selecionado.";
    }

    /** Retorna o turno correspondente ao horário do usuário. */
    public static String getTurnoDoUsuario(String horarioUsuario) {
        if (horarioUsuario == null) return "";
        if (horarioUsuario.contains("18:00-06:00")) return TURNO_JANTA;
        return TURNO_ALMOCO; // 07:00-17:00 e 06:00-18:00 comem no almoço
    }

    /** Verifica se o horário atual está dentro da janela de serviço (hora de comer). */
    public static boolean estaNoHorarioServico(String horarioUsuario) {
        int hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String turno = getTurnoDoUsuario(horarioUsuario);
        if (TURNO_ALMOCO.equals(turno)) return hora >= ALMOCO_INICIO && hora < ALMOCO_FIM;
        if (TURNO_JANTA.equals(turno)) return hora >= JANTA_INICIO && hora < JANTA_FIM;
        return false;
    }

    /** 
     * Verifica se o horário atual está dentro da janela de escolha (voto).
     * Liberado 2 horas antes do início do serviço para evitar escolhas de última hora.
     */
    public static boolean estaNoHorarioEscolha(String horarioUsuario) {
        int hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String turno = getTurnoDoUsuario(horarioUsuario);
        // Almoço inicia 11h -> Liberado a partir das 09h
        if (TURNO_ALMOCO.equals(turno)) return hora >= (ALMOCO_INICIO - 2) && hora < ALMOCO_FIM;
        // Janta inicia 20h -> Liberado a partir das 18h
        if (TURNO_JANTA.equals(turno)) return hora >= (JANTA_INICIO - 2) && hora < JANTA_FIM;
        return false;
    }

    /** Verifica se o horário atual está dentro da janela de reserva. */
    public static boolean estaNoHorarioReserva(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        return podeReservar(turno);
    }

    /** Retorna texto descritivo da janela de reserva para o horário do usuário. */
    public static String getJanelaReserva(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        if (TURNO_ALMOCO.equals(turno)) return "06:00–14:00";
        if (TURNO_JANTA.equals(turno)) return "19:00–22:00";
        return "";
    }

    /** Retorna texto descritivo da janela de serviço para o horário do usuário. */
    public static String getJanelaServico(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        if (TURNO_ALMOCO.equals(turno)) return "11:00–14:00";
        if (TURNO_JANTA.equals(turno)) return "18:00–22:00";
        return "";
    }

    /** Retorna texto descritivo da janela de escolha para o horário do usuário. */
    public static String getJanelaEscolha(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        if (TURNO_ALMOCO.equals(turno)) return "09:00–14:00";
        if (TURNO_JANTA.equals(turno)) return "18:00–22:00";
        return "";
    }
}
