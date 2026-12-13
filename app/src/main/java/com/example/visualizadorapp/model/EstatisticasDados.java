package com.example.visualizadorapp.model;

import java.util.List;
import java.util.Map;

/**
 * Modelo de dados que carrega todos os resultados processados das estatísticas.
 * Os dados são obtidos pelo EstatisticasViewModel e renderizados pela Activity
 * sem que a Activity precise conhecer o Firebase.
 */
public class EstatisticasDados {

    // -----------------------------------------------------------------------
    // KPIs
    // -----------------------------------------------------------------------

    /** Total de avaliações no dia selecionado. */
    public final int totalAvaliacoes;

    /** Média de satisfação (escala 1–4: Ruim=1, Regular=2, Bom=3, Ótimo=4). */
    public final float mediaSatisfacao;

    /** Taxa de participação em percentual (avaliações / totalFuncionarios × 100). */
    public final int taxaParticipacao;

    /** Prato principal com mais votos no dia. */
    public final String pratoPrincipalDestaque;

    /** Quantidade de votos do prato destaque. */
    public final int votosDestaque;

    // -----------------------------------------------------------------------
    // Dados para gráficos (estruturas puras, sem objetos de UI)
    // -----------------------------------------------------------------------

    /** Satisfação geral: nivel (ex. "Bom") → contagem. */
    public final Map<String, Integer> satisfacaoPorNivel;

    /** Setores ativos: setor → total de votos. */
    public final Map<String, Integer> votosPorSetor;

    /**
     * Escolha por setor: setor → [0]=votos prato principal, [1]=votos ovo.
     */
    public final Map<String, float[]> escolhaPorSetor;

    /** Satisfação por setor: setor → média (1–4). */
    public final Map<String, Float> satisfacaoPorSetorMedia;

    /** Satisfação por horário: chave ("MANHÃ" | "NOITE" | "5X2") → média. */
    public final Map<String, Float> satisfacaoPorHorario;

    /** Ranking de cardápios (top 10): prato+data → votos, ordenado desc. */
    public final List<Map.Entry<String, Integer>> rankingCardapios;

    /** Evolução de satisfação por data (últimos 10 dias), ordenada asc. */
    public final Map<String, Float> evolucaoPorData;

    /** Médias semanais. Um valor nulo indica ausência de avaliações válidas. */
    public final Float mediaSemanaAnterior;
    public final Float mediaSemanaReferencia;
    public final boolean comparacaoSemanalDisponivel;

    public EstatisticasDados(
            int totalAvaliacoes,
            float mediaSatisfacao,
            int taxaParticipacao,
            String pratoPrincipalDestaque,
            int votosDestaque,
            Map<String, Integer> satisfacaoPorNivel,
            Map<String, Integer> votosPorSetor,
            Map<String, float[]> escolhaPorSetor,
            Map<String, Float> satisfacaoPorSetorMedia,
            Map<String, Float> satisfacaoPorHorario,
            List<Map.Entry<String, Integer>> rankingCardapios,
            Map<String, Float> evolucaoPorData,
            Float mediaSemanaAnterior,
            Float mediaSemanaReferencia,
            boolean comparacaoSemanalDisponivel) {
        this.totalAvaliacoes = totalAvaliacoes;
        this.mediaSatisfacao = mediaSatisfacao;
        this.taxaParticipacao = taxaParticipacao;
        this.pratoPrincipalDestaque = pratoPrincipalDestaque;
        this.votosDestaque = votosDestaque;
        this.satisfacaoPorNivel = satisfacaoPorNivel;
        this.votosPorSetor = votosPorSetor;
        this.escolhaPorSetor = escolhaPorSetor;
        this.satisfacaoPorSetorMedia = satisfacaoPorSetorMedia;
        this.satisfacaoPorHorario = satisfacaoPorHorario;
        this.rankingCardapios = rankingCardapios;
        this.evolucaoPorData = evolucaoPorData;
        this.mediaSemanaAnterior = mediaSemanaAnterior;
        this.mediaSemanaReferencia = mediaSemanaReferencia;
        this.comparacaoSemanalDisponivel = comparacaoSemanalDisponivel;
    }
}
