package com.example.visualizadorapp.utils;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Utilitário thread-safe para formatação de datas.
 *
 * SimpleDateFormat NÃO é thread-safe, mas instanciar um novo objeto por chamada
 * desperdiça memória e gera GC pressure. Aqui usamos ThreadLocal para garantir
 * uma instância por thread sem sincronização.
 *
 * Uso:
 *   String hoje = DateFormatter.toFirebaseDate(new Date());
 *   String exibir = DateFormatter.toDisplayDate(new Date());
 *   Date date = DateFormatter.parseFirebase("2025-01-15");
 */
public final class DateFormatter {

    // Formato usado como chave no Firebase: "yyyy-MM-dd"
    private static final ThreadLocal<SimpleDateFormat> FMT_FIREBASE =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()));

    // Formato de exibição ao usuário: "dd/MM/yyyy"
    private static final ThreadLocal<SimpleDateFormat> FMT_DISPLAY =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()));

    // Formato de exibição com hora: "dd/MM/yyyy HH:mm"
    private static final ThreadLocal<SimpleDateFormat> FMT_DISPLAY_TIME =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()));

    // Formato de hora: "HH:mm"
    private static final ThreadLocal<SimpleDateFormat> FMT_TIME =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("HH:mm", Locale.getDefault()));

    // Formato de nome do dia em português: "EEEE"
    private static final ThreadLocal<SimpleDateFormat> FMT_DAY_NAME =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("EEEE", new Locale("pt", "BR")));

    // Formato de dia e mês para listas: "dd/MM"
    private static final ThreadLocal<SimpleDateFormat> FMT_DAY_MONTH =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("dd/MM", Locale.getDefault()));

    // Formato de dia abreviado: "EEE"
    private static final ThreadLocal<SimpleDateFormat> FMT_DAY_ABBR =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("EEE", new Locale("pt", "BR")));

    // Formato completo para cabeçalho: "EEEE, dd 'de' MMMM"
    private static final ThreadLocal<SimpleDateFormat> FMT_FULL_HEADER =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("EEEE, dd 'de' MMMM", new Locale("pt", "BR")));

    // Formato de timestamp para nomes de arquivo: "yyyyMMdd_HHmmss"
    private static final ThreadLocal<SimpleDateFormat> FMT_TIMESTAMP =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()));

    private DateFormatter() {}

    /** Formata uma Date para chave Firebase (yyyy-MM-dd). */
    public static String toFirebaseDate(Date date) {
        if (date == null) return null;
        return FMT_FIREBASE.get().format(date);
    }

    /** Formata uma Date para exibição ao usuário (dd/MM/yyyy). */
    public static String toDisplayDate(Date date) {
        if (date == null) return null;
        return FMT_DISPLAY.get().format(date);
    }

    /** Formata uma Date para exibição com hora (dd/MM/yyyy HH:mm). */
    public static String toDisplayDateTime(Date date) {
        if (date == null) return null;
        return FMT_DISPLAY_TIME.get().format(date);
    }

    /** Formata uma Date para exibir apenas a hora (HH:mm). */
    public static String toTime(Date date) {
        if (date == null) return null;
        return FMT_TIME.get().format(date);
    }

    /** Formata uma Date para o nome do dia em português (EEEE). */
    public static String toDayName(Date date) {
        if (date == null) return null;
        return FMT_DAY_NAME.get().format(date);
    }

    /** Formata uma Date para dia e mês (dd/MM). */
    public static String toDayMonth(Date date) {
        if (date == null) return null;
        return FMT_DAY_MONTH.get().format(date);
    }

    /** Formata uma Date para dia abreviado em português (EEE). */
    public static String toDayAbbr(Date date) {
        if (date == null) return null;
        return FMT_DAY_ABBR.get().format(date);
    }

    /** Formata uma Date para cabeçalho completo em português (EEEE, dd 'de' MMMM). */
    public static String toFullHeader(Date date) {
        if (date == null) return null;
        return FMT_FULL_HEADER.get().format(date);
    }

    /** Formata uma Date para timestamp de arquivo (yyyyMMdd_HHmmss). */
    public static String toTimestamp(Date date) {
        if (date == null) return null;
        return FMT_TIMESTAMP.get().format(date);
    }

    /**
     * Converte uma string Firebase (yyyy-MM-dd) para Date.
     * Retorna null em caso de erro de parsing.
     */
    public static Date parseFirebase(String dateString) {
        if (dateString == null || dateString.isEmpty()) return null;
        try {
            return FMT_FIREBASE.get().parse(dateString);
        } catch (ParseException e) {
            return null;
        }
    }

    /**
     * Converte uma string de exibição (dd/MM/yyyy) para Date.
     * Retorna null em caso de erro de parsing.
     */
    public static Date parseDisplay(String dateString) {
        if (dateString == null || dateString.isEmpty()) return null;
        try {
            return FMT_DISPLAY.get().parse(dateString);
        } catch (ParseException e) {
            return null;
        }
    }

    /**
     * Converte uma chave Firebase (yyyy-MM-dd) para formato de exibição (dd/MM/yyyy).
     * Retorna o original em caso de erro.
     */
    public static String firebaseToDisplay(String firebaseDate) {
        Date date = parseFirebase(firebaseDate);
        return date != null ? toDisplayDate(date) : firebaseDate;
    }

    /**
     * Converte um timestamp em milissegundos para hora de exibição (HH:mm).
     */
    public static String timestampToTime(long timestampMs) {
        return toTime(new Date(timestampMs));
    }

    /**
     * Converte um timestamp em milissegundos para data e hora de exibição (dd/MM/yyyy HH:mm).
     */
    public static String timestampToDisplayDateTime(long timestampMs) {
        return toDisplayDateTime(new Date(timestampMs));
    }
}
