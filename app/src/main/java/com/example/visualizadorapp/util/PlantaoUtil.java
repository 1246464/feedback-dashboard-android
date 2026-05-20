package com.example.visualizadorapp.util;

import com.example.visualizadorapp.utils.DateFormatter;

import java.util.Date;

/**
 * Utilitário para cálculos relacionados ao sistema de plantão 12x36.
 *
 * No sistema 12x36 os times A e B se alternam diariamente:
 *   - Dia de referência: Plantão X trabalha
 *   - Dia seguinte: Plantão Y trabalha (o outro)
 *   - Dia +2: Plantão X trabalha novamente
 *
 * Centraliza a lógica que estava espalhada em múltiplos arquivos.
 */
public final class PlantaoUtil {

    private PlantaoUtil() {}

    /**
     * Calcula qual plantão (A ou B) está de serviço na {@code dataAlvo},
     * dado que na {@code dataReferencia} o {@code plantaoReferencia} estava trabalhando.
     *
     * @param dataReferencia   Data de referência no formato yyyy-MM-dd
     * @param plantaoReferencia "A" ou "B" — plantão que trabalhava na data de referência
     * @param dataAlvo         Data a verificar no formato yyyy-MM-dd
     * @return "A", "B" ou null se os parâmetros forem inválidos
     */
    public static String calcularPlantaoNaData(String dataReferencia,
                                               String plantaoReferencia,
                                               String dataAlvo) {
        if (dataReferencia == null || plantaoReferencia == null || dataAlvo == null) return null;
        try {
            Date ref  = DateFormatter.parseFirebase(dataReferencia);
            Date alvo = DateFormatter.parseFirebase(dataAlvo);
            if (ref == null || alvo == null) return null;
            long diffDias = (alvo.getTime() - ref.getTime()) / (1000L * 60 * 60 * 24);
            boolean mesmoPlantao = (Math.abs(diffDias) % 2 == 0);
            if (mesmoPlantao) return plantaoReferencia.toUpperCase();
            return "A".equalsIgnoreCase(plantaoReferencia) ? "B" : "A";
        } catch (Exception e) {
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

    /**
     * Retorna a data de hoje no formato Firebase (yyyy-MM-dd).
     */
    public static String getDataHoje() {
        return DateFormatter.toFirebaseDate(new Date());
    }
}
