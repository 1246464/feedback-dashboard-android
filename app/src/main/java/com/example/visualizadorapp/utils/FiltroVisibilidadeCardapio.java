package com.example.visualizadorapp.utils;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Filtro de Visibilidade de Cardápios por Turno e Escala
 */
public class FiltroVisibilidadeCardapio {
    
    // Constantes de horários válidos
    private static final String HORARIO_5X2 = "07:00-17:00";
    private static final String HORARIO_MANHA = "06:00-18:00";
    private static final String HORARIO_NOITE = "18:00-06:00";
    
    /**
     * Versão principal para escalas dinâmicas (12x36).
     */
    public static boolean podeVerCardapio(String horarioUsuario, 
                                           String turnoCardapio,
                                           String dataCardapio,
                                           String plantaoUsuario,
                                           String dataRef,
                                           String plantaoRef) {
        
        if (horarioUsuario == null || turnoCardapio == null || dataCardapio == null) return false;
        
        String horarioNormalizado = normalizarHorario(horarioUsuario);
        if (horarioNormalizado == null) return false;
        
        String cardapioNormalizado = turnoCardapio.trim().toUpperCase();

        if (cardapioNormalizado.equals("ALMOÇO")) cardapioNormalizado = "TARDE";
        if (cardapioNormalizado.equals("JANTA")) cardapioNormalizado = "NOITE";

        if (isDataNoPassado(dataCardapio) || isDataMuitoLonge(dataCardapio, 7)) return false;

        boolean turnoOK = false;
        if (horarioNormalizado.equals(HORARIO_MANHA) || horarioNormalizado.equals(HORARIO_5X2)) {
            turnoOK = cardapioNormalizado.equals("TARDE");
        } else if (horarioNormalizado.equals(HORARIO_NOITE)) {
            turnoOK = cardapioNormalizado.equals("NOITE");
        }
        if (!turnoOK) return false;

        if (horarioNormalizado.equals(HORARIO_5X2)) {
            int diaSemana = getDiaSemana(dataCardapio);
            return diaSemana >= 1 && diaSemana <= 5;
        } else {
            if (plantaoUsuario != null && dataRef != null && plantaoRef != null) {
                String plantaoNoDia = calcularPlantaoNaData(dataRef, plantaoRef, dataCardapio);
                String plantaoNormalizado = normalizarPlantao(plantaoUsuario);
                return eDiaDoPlantao(plantaoNormalizado, plantaoNoDia);
            }
        }
        return false;
    }

    /**
     * Versão para escalas baseadas em dias fixos (Usada pela ReservaActivity).
     */
    public static boolean podeVerCardapio(String horarioUsuario, 
                                           String turnoCardapio,
                                           String dataCardapio,
                                           int[] diasTrabalho) {
        if (horarioUsuario == null || turnoCardapio == null || dataCardapio == null) return false;
        
        String horarioNormalizado = normalizarHorario(horarioUsuario);
        if (horarioNormalizado == null) return false;
        
        String cardapioNormalizado = turnoCardapio.trim().toUpperCase();
        if (cardapioNormalizado.equals("ALMOÇO")) cardapioNormalizado = "TARDE";
        if (cardapioNormalizado.equals("JANTA")) cardapioNormalizado = "NOITE";
        
        boolean turnoOK = false;
        if (horarioNormalizado.equals(HORARIO_MANHA) || horarioNormalizado.equals(HORARIO_5X2)) {
            turnoOK = cardapioNormalizado.equals("TARDE");
        } else if (horarioNormalizado.equals(HORARIO_NOITE)) {
            turnoOK = cardapioNormalizado.equals("NOITE");
        }
        if (!turnoOK) return false;

        if (isDataNoPassado(dataCardapio) || isDataMuitoLonge(dataCardapio, 7)) return false;

        if (diasTrabalho != null && diasTrabalho.length > 0) {
            int diaSemana = getDiaSemana(dataCardapio);
            for (int dia : diasTrabalho) {
                if (dia == diaSemana) return true;
            }
            return false;
        }

        return !horarioNormalizado.equals(HORARIO_5X2);
    }

    /**
     * Helper para obter dias de trabalho baseado no horário e plantão (Fixos).
     */
    public static int[] obterDiasTrabalho(String horario, String plantao) {
        if (horario == null) return null;
        
        String horarioNormalizado = normalizarHorario(horario);
        if (horarioNormalizado == null) return null;
        
        if (horarioNormalizado.equals(HORARIO_5X2)) return getDias5X2Padrao();
        
        if (plantao != null) {
            String plantaoNormalizado = normalizarPlantao(plantao);
            if ("A".equals(plantaoNormalizado)) return getDiasPlantaoA();
            if ("B".equals(plantaoNormalizado)) return getDiasPlantaoB();
        }
        return null;
    }

    public static String normalizarTopico(String input) {
        if (input == null) return "geral";
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase()
                .replace(" ", "_")
                .replaceAll("[^a-z0-9_-]", "");
    }

    public static String calcularPlantaoNaData(String dataRef, String plantaoRef, String dataAlvo) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date dRef = sdf.parse(dataRef);
            Date dAlvo = sdf.parse(dataAlvo);
            long diff = (dAlvo.getTime() - dRef.getTime()) / (1000L * 60 * 60 * 24);
            boolean mesmo = (Math.abs(diff) % 2 == 0);
            if (mesmo) return plantaoRef.toUpperCase();
            return plantaoRef.toUpperCase().contains("A") ? "B" : "A";
        } catch (Exception e) { return null; }
    }

    public static boolean eDiaDoPlantao(String pUser, String pHoje) {
        if (pUser == null || pHoje == null) return false;
        String u = normalizarPlantao(pUser);
        String h = normalizarPlantao(pHoje);
        return u != null && u.equals(h);
    }
    
    /**
     * Normaliza horário para um dos 3 formatos padrão
     * Aceita formatos antigos e converte para o novo padrão
     * 
     * @param horario Horário em qualquer formato
     * @return Horário normalizado ou null se inválido
     */
    private static String normalizarHorario(String horario) {
        if (horario == null || horario.trim().isEmpty()) return null;
        
        String h = horario.trim();
        
        // Formato já correto
        if (h.equals(HORARIO_5X2) || h.equals(HORARIO_MANHA) || h.equals(HORARIO_NOITE)) {
            return h;
        }
        
        // Nomes de turno
        if (h.equalsIgnoreCase("5X2") || h.equalsIgnoreCase("5x2")) return HORARIO_5X2;
        if (h.equalsIgnoreCase("MANHA") || h.equalsIgnoreCase("MANHÃ")) return HORARIO_MANHA;
        if (h.equalsIgnoreCase("NOITE")) return HORARIO_NOITE;
        
        // Formatos antigos ou variações
        if (h.equals("07-17") || h.equals("7-17")) {
            return HORARIO_5X2;
        }
        if (h.equals("06-18") || h.equals("6-18") || h.contains("Manhã")) {
            return HORARIO_MANHA;
        }
        if (h.equals("18-06") || h.equals("18-6") || h.contains("Noite")) {
            return HORARIO_NOITE;
        }
        
        // Formatos parciais
        if (h.matches("0?6:?00?-1?8:?00?")) return HORARIO_MANHA;
        if (h.matches("0?7:?00?-1?7:?00?")) return HORARIO_5X2;
        if (h.matches("1?8:?00?-0?6:?00?")) return HORARIO_NOITE;
        
        // Horário não reconhecido
        return null;
    }
    
    /**
     * Normaliza plantão para apenas "A" ou "B"
     * 
     * @param plantao Plantão em qualquer formato
     * @return "A", "B" ou null se inválido
     */
    private static String normalizarPlantao(String plantao) {
        if (plantao == null || plantao.trim().isEmpty()) return null;
        
        String p = plantao.trim().toUpperCase();
        
        // Remove prefixos comuns
        p = p.replace("PLANTÃO", "").replace("PLANTAO", "").trim();
        
        if (p.equals("A") || p.contains("A")) return "A";
        if (p.equals("B") || p.contains("B")) return "B";
        
        return null;
    }

    public static boolean isDataNoPassado(String data) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date d = sdf.parse(data);
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
            return d.before(c.getTime());
        } catch (Exception e) { return false; }
    }

    public static boolean isDataMuitoLonge(String data, int dias) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date d = sdf.parse(data);
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
            c.add(Calendar.DAY_OF_MONTH, dias);
            return d.after(c.getTime());
        } catch (Exception e) { return false; }
    }

    private static int getDiaSemana(String data) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            Date d = sdf.parse(data);
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            return c.get(Calendar.DAY_OF_WEEK) - 1;
        } catch (Exception e) { return -1; }
    }

    public static int[] getDias5X2Padrao() { return new int[]{1, 2, 3, 4, 5}; }
    public static int[] getDiasPlantaoA() { return new int[]{1, 3, 5}; }
    public static int[] getDiasPlantaoB() { return new int[]{2, 4, 6}; }

    public static String getDataHoje() { return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date()); }
    public static String getDataFutura(int d) {
        Calendar c = Calendar.getInstance(); c.add(Calendar.DAY_OF_MONTH, d);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(c.getTime());
    }
    public static String getDescricaoRegras(String h) {
        if (h == null) return "";
        
        String horarioNormalizado = normalizarHorario(h);
        if (horarioNormalizado == null) return "Horário não reconhecido.";
        
        if (horarioNormalizado.equals(HORARIO_MANHA))
            return "Você vê cardápio TARDE (Almoço) nos dias de plantão. Cardápio NOITE não disponível para este turno.";
        if (horarioNormalizado.equals(HORARIO_NOITE))
            return "Você vê cardápio NOITE (Jantar) nos dias de plantão. Cardápio TARDE não disponível para este turno.";
        if (horarioNormalizado.equals(HORARIO_5X2))
            return "Você vê cardápio TARDE (Almoço) nos dias que trabalha (Segunda a Sexta, até 7 dias de antecedência).";
        
        return "";
    }
    
    /**
     * Gera um array de 1 (trabalha) e 0 (folga) para os próximos {@code dias} dias
     * em escala 12x36 (sim-dia-não), assumindo que o dia de início é dia de trabalho.
     *
     * @param dataInicio Data inicial no formato "yyyy-MM-dd"
     * @param dias       Quantidade de dias a gerar
     * @return Array de tamanho {@code dias} com 1 = trabalha, 0 = folga
     */
    public static int[] getDiasSimDiaNao(String dataInicio, int dias) {
        int[] resultado = new int[dias];
        for (int i = 0; i < dias; i++) {
            resultado[i] = (i % 2 == 0) ? 1 : 0;
        }
        return resultado;
    }
}
