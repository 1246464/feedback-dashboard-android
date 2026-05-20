package com.example.visualizadorapp.utils;

import java.util.Calendar;

/**
 * Utilitário para detectar e validar horários de turnos de refeição.
 * Cada turno tem horário de funcionamento e horário limite de retirada da reserva.
 */
public class TurnoUtil {

    public static final String TURNO_ALMOCO = "ALMOÇO";
    public static final String TURNO_JANTA = "JANTA";

    private static final int ALMOCO_INICIO = 11;
    private static final int ALMOCO_FUNCIONAMENTO_FIM = 14;
    private static final int ALMOCO_RETIRADA_FIM = 18;

    private static final int JANTA_INICIO = 18;
    private static final int JANTA_FUNCIONAMENTO_FIM = 22;
    private static final int JANTA_RETIRADA_FIM = 0;

    /** Detecta o turno baseado na hora atual. @return "ALMOÇO", "JANTA" ou null */
    public static String detectarTurnoAtual() {
        int horaAtual = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (horaAtual >= ALMOCO_INICIO && horaAtual < ALMOCO_FUNCIONAMENTO_FIM) return TURNO_ALMOCO;
        if (horaAtual >= JANTA_INICIO && horaAtual < 24) return TURNO_JANTA;
        return null;
    }

    /** Verifica se pode fazer reserva no turno especificado. */
    public static boolean podeReservar(String turno) {
        int horaAtual = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (TURNO_ALMOCO.equals(turno)) return horaAtual >= ALMOCO_INICIO && horaAtual < ALMOCO_FUNCIONAMENTO_FIM;
        if (TURNO_JANTA.equals(turno)) return horaAtual >= JANTA_INICIO && horaAtual < JANTA_FUNCIONAMENTO_FIM;
        return false;
    }

    /** Retorna a hora limite de retirada para o turno. */
    public static String getHoraLimiteRetirada(String turno) {
        if (TURNO_ALMOCO.equals(turno)) return "18:00";
        if (TURNO_JANTA.equals(turno)) return "00:00 (meia-noite)";
        return "Desconhecido";
    }

    /** Retorna o horário de funcionamento do serviço. */
    public static String getHorarioFuncionamento(String turno) {
        if (TURNO_ALMOCO.equals(turno)) return "11:00 às 14:30";
        if (TURNO_JANTA.equals(turno)) return "18:00 às 22:00";
        return "Desconhecido";
    }

    /** Retorna mensagem formatada sobre o horário de reserva. */
    public static String getMensagemHorario(String turno) {
        if (TURNO_ALMOCO.equals(turno)) return "Almoço: 11:00 às 14:30 | Retirada até 18:00";
        if (TURNO_JANTA.equals(turno)) return "Janta: 18:00 às 22:00 | Retirada até 00:00 (meia-noite)";
        return "Fora do horário de funcionamento";
    }

    /** Obtém o turno para uma hora específica (0–23). */
    public static String getTurnoForHora(int hora) {
        if (hora >= ALMOCO_INICIO && hora < ALMOCO_FUNCIONAMENTO_FIM) return TURNO_ALMOCO;
        if (hora >= JANTA_INICIO && hora < 24) return TURNO_JANTA;
        return null;
    }

    /** Verifica se uma hora pertence ao período de funcionamento do turno. */
    public static boolean horaPertencentTurno(int hora, String turno) {
        if (TURNO_ALMOCO.equals(turno)) return hora >= ALMOCO_INICIO && hora < ALMOCO_FUNCIONAMENTO_FIM;
        if (TURNO_JANTA.equals(turno)) return hora >= JANTA_INICIO && hora < 24;
        return false;
    }
}
