package com.example.visualizadorapp.utils;

import java.util.Arrays;
import java.util.List;

/** Regras simples de exibição do censo durante o dia. */
public final class CensoHorarioUtil {

    private CensoHorarioUtil() {}

    public static String refeicaoAtual(int hora) {
        if (hora < 9) return "Café da manhã";
        if (hora < 14) return "Almoço";
        if (hora < 17) return "Lanche";
        if (hora < 20) return "Jantar";
        return "Ceia";
    }

    public static List<String> opcoesRefeicao() {
        return Arrays.asList("Todas", "Café da manhã", "Almoço", "Lanche", "Jantar", "Ceia");
    }

    public static boolean extraDisponivel(String dia, String dataServico, String status,
                                          String plantao, String plantaoPedido, boolean todosPlantoes) {
        boolean liberada = "APROVADA".equals(status) || "EM_PREPARO".equals(status);
        return dia.equals(dataServico) && liberada &&
                (todosPlantoes || plantao.equalsIgnoreCase(plantaoPedido)
                        || "Não informado".equalsIgnoreCase(plantaoPedido));
    }

    public static int indiceRefeicaoAtual(int hora) {
        return opcoesRefeicao().indexOf(refeicaoAtual(hora));
    }
}
