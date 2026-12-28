package com.example.visualizadorapp.utils;

/**
 * Utilitário para detectar e validar horários de turnos de refeição e reserva.
 */
public class TurnoUtil {

    public static final String TURNO_ALMOCO = "ALMOÇO";
    public static final String TURNO_JANTA = "JANTA";

    private static final RegrasHorarioUnidade PADRAO = new RegrasHorarioUnidade();

    /** Verifica se pode fazer reserva no turno especificado com base na hora atual. */
    public static boolean podeReservar(String turno) {
        return PADRAO.podeReservar(turno);
    }

    /**
     * Verifica se o horário de avaliação está liberado.
     * Só permite avaliar após o início do serviço (ex: 30 min após o início)
     */
    public static boolean podeAvaliar() {
        return PADRAO.podeAvaliar();
    }

    public static String getHorarioFuncionamento(String turno) {
        if (TURNO_ALMOCO.equals(turno)) return "Almoço: " + PADRAO.janelaServico(turno)
                + " (Reserve em " + PADRAO.janelaReserva(turno) + ")";
        if (TURNO_JANTA.equals(turno)) return "Janta: " + PADRAO.janelaServico(turno)
                + " (Reserve em " + PADRAO.janelaReserva(turno) + ")";
        return "Desconhecido";
    }

    public static String getHoraLimiteRetirada(String turno) {
        if (!TURNO_ALMOCO.equals(turno) && !TURNO_JANTA.equals(turno)) return "Desconhecido";
        return PADRAO.limiteRetirada(turno);
    }

    /** Retorna o turno de refeição para uma hora cheia do dia. */
    public static String getTurnoForHora(int hora) {
        return PADRAO.turnoParaMinuto(hora * 60);
    }

    /** Mantém o nome antigo usado em testes e pontos legados do app. */
    public static boolean horaPertencentTurno(int hora, String turno) {
        String turnoDaHora = getTurnoForHora(hora);
        return turnoDaHora != null && turnoDaHora.equals(turno);
    }

    public static String getMensagemHorario(String turno) {
        if (TURNO_ALMOCO.equals(turno)) {
            return "O almoço funciona em " + PADRAO.janelaServico(turno)
                    + ". Reservas disponíveis em " + PADRAO.janelaReserva(turno) + ".";
        }
        if (TURNO_JANTA.equals(turno)) {
            return "A janta funciona em " + PADRAO.janelaServico(turno)
                    + ". Reservas disponíveis em " + PADRAO.janelaReserva(turno) + ".";
        }
        return "Turno desconhecido. Verifique o horário selecionado.";
    }

    /** Retorna o turno correspondente ao horário do usuário. */
    public static String getTurnoDoUsuario(String horarioUsuario) {
        if (horarioUsuario == null) return "";
        if (horarioUsuario.contains("18:00-06:00") || "NOITE".equalsIgnoreCase(horarioUsuario.trim())) return TURNO_JANTA;
        return TURNO_ALMOCO; // 07:00-17:00 e 06:00-18:00 comem no almoço
    }

    /** Verifica se o horário atual está dentro da janela de serviço (hora de comer). */
    public static boolean estaNoHorarioServico(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        return PADRAO.dentroDoServico(turno);
    }

    /**
     * Verifica se o horário atual está dentro da janela de escolha (voto).
     * Liberado 2 horas antes do início do serviço para evitar escolhas de última hora.
     */
    public static boolean estaNoHorarioEscolha(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        return PADRAO.podeEscolher(turno);
    }

    /** Verifica se o horário atual está dentro da janela de reserva. */
    public static boolean estaNoHorarioReserva(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        return podeReservar(turno);
    }

    /** Retorna texto descritivo da janela de reserva para o horário do usuário. */
    public static String getJanelaReserva(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        return PADRAO.janelaReserva(turno);
    }

    /** Retorna texto descritivo da janela de serviço para o horário do usuário. */
    public static String getJanelaServico(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        return PADRAO.janelaServico(turno);
    }

    /** Retorna texto descritivo da janela de escolha para o horário do usuário. */
    public static String getJanelaEscolha(String horarioUsuario) {
        String turno = getTurnoDoUsuario(horarioUsuario);
        return PADRAO.janelaEscolha(turno);
    }
}
