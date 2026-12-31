package com.example.visualizadorapp.utils;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Locale;

/**
 * Utilitário para cálculos relacionados ao sistema de plantão 12x36.
 *
 * No sistema 12x36 os times A e B se alternam diariamente:
 *   - Dia de referência: Plantão X trabalha
 *   - Dia seguinte: Plantão Y trabalha
 *   - Dia +2: Plantão X trabalha novamente
 */
public final class PlantaoUtil {

    private PlantaoUtil() {}

    /**
     * Calcula qual plantão (A ou B) está de serviço na {@code dataAlvo},
     * dado que na {@code dataReferencia} o {@code plantaoReferencia} estava trabalhando.
     *
     * @param dataReferencia    Data de referência no formato yyyy-MM-dd
     * @param plantaoReferencia "A" ou "B"
     * @param dataAlvo          Data a verificar no formato yyyy-MM-dd
     * @return "A", "B" ou null se os parâmetros forem inválidos
     */
    public static String calcularPlantaoNaData(String dataReferencia,
                                               String plantaoReferencia,
                                               String dataAlvo) {
        if (dataReferencia == null || plantaoReferencia == null || dataAlvo == null) return null;
        String plantao = plantaoReferencia.trim().toUpperCase(Locale.ROOT)
                .replaceFirst("^PLANT[ÃA]O\\s+", "");
        if (!"A".equals(plantao) && !"B".equals(plantao)) return null;
        try {
            long dias = ChronoUnit.DAYS.between(LocalDate.parse(dataReferencia), LocalDate.parse(dataAlvo));
            return dias % 2 == 0 ? plantao : ("A".equals(plantao) ? "B" : "A");
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Verifica se o usuário com o {@code plantaoUsuario} trabalha no {@code plantaoHoje}.
     *
     * @param plantaoUsuario "A" ou "B"
     * @param plantaoHoje    "A" ou "B" — calculado via {@link #calcularPlantaoNaData}
     * @return true se o usuário trabalha hoje
     */
    public static boolean eDiaDoPlantao(String plantaoUsuario, String plantaoHoje) {
        if (plantaoUsuario == null || plantaoHoje == null) return false;
        return plantaoUsuario.equalsIgnoreCase(plantaoHoje);
    }

    /** Retorna a data de hoje no formato Firebase (yyyy-MM-dd). */
    public static String getDataHoje() {
        return DateFormatter.toFirebaseDate(new Date());
    }
}
