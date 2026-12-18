package com.example.visualizadorapp.utils;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Regras determinísticas: quantidades na mesma medida, datas ISO e escopo explícito. */
public final class PlanejamentoInteligente {
    private PlanejamentoInteligente() {}
    public static String normalizar(String valor) {
        return Normalizer.normalize(valor == null ? "" : valor, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }
    public static String medida(String valor) {
        String v = normalizar(valor);
        if (v.equals("quilo") || v.equals("quilos")) return "kg";
        if (v.equals("litro") || v.equals("litros") || v.equals("lt")) return "l";
        if (v.equals("und") || v.equals("unidade") || v.equals("unidades")) return "un";
        return v;
    }
    public static boolean valido(double v) { return Double.isFinite(v) && v >= 0; }

    public static final class Demanda {
        public final String data;
        public final double quantidade;
        public Demanda(String data, double quantidade) {
            LocalDate.parse(data);
            if (!valido(quantidade)) throw new IllegalArgumentException("Demanda inválida");
            this.data = data; this.quantidade = quantidade;
        }
    }
    public static final class Lote {
        public final String disponivelEm, validade;
        public final double quantidade;
        public final boolean entrega;
        public Lote(String disponivelEm, String validade, double quantidade, boolean entrega) {
            LocalDate.parse(disponivelEm);
            if (validade != null && !validade.isEmpty()) LocalDate.parse(validade);
            if (!valido(quantidade)) throw new IllegalArgumentException("Saldo inválido");
            this.disponivelEm = disponivelEm;
            this.validade = validade == null || validade.isEmpty() ? "9999-12-31" : validade;
            this.quantidade = quantidade; this.entrega = entrega;
        }
    }
    public static final class Compra {
        public double demanda, estoqueUtilizado, entregasUtilizadas, comprar;
    }
    /** Consome cada lote uma única vez, por validade, sem antecipar uma entrega. */
    public static Compra compra(List<Demanda> demandas, List<Lote> lotes) {
        List<Demanda> dias = new ArrayList<>(demandas);
        dias.sort(Comparator.comparing(d -> d.data));
        List<Lote> saldos = new ArrayList<>(lotes);
        saldos.sort(Comparator.comparing(l -> l.validade));
        double[] restantes = new double[saldos.size()];
        for (int i = 0; i < saldos.size(); i++) restantes[i] = saldos.get(i).quantidade;
        Compra r = new Compra();
        for (Demanda d : dias) {
            r.demanda += d.quantidade;
            double falta = d.quantidade;
            for (int i = 0; i < saldos.size() && falta > 0; i++) {
                Lote l = saldos.get(i);
                if (l.disponivelEm.compareTo(d.data) > 0 || l.validade.compareTo(d.data) < 0) continue;
                double usado = Math.min(falta, restantes[i]);
                restantes[i] -= usado; falta -= usado;
                if (l.entrega) r.entregasUtilizadas += usado; else r.estoqueUtilizado += usado;
            }
            r.comprar += falta;
        }
        return r;
    }
    public static final class Observacao {
        public String data, unidadeId, turno, ingrediente, medida;
        public double previsto, produzido, sobra;
        public int pessoas;
        public boolean fechado;
    }
    public static final class Previsao {
        public double base, quantidade, reducao, erroMedioPercentual;
        public int amostras;
        public String confianca, justificativa;
    }
    /** Apenas fechamentos anteriores, até 90 dias; redução proporcional limitada a 10%. */
    public static Previsao prever(double base, String data, String unidadeId, String turno,
                                  String ingrediente, String medida, List<Observacao> historico) {
        if (!valido(base) || base <= 0 || unidadeId == null || unidadeId.isEmpty())
            throw new IllegalArgumentException("Informe base e unidade operacional");
        LocalDate alvo = LocalDate.parse(data);
        Previsao p = new Previsao(); p.base = base; p.quantidade = base;
        double produzido = 0, sobras = 0, erros = 0;
        boolean houveFalta = false;
        for (Observacao o : historico) {
            if (!o.fechado || !unidadeId.equals(o.unidadeId) || !normalizar(turno).equals(normalizar(o.turno))
                    || !normalizar(ingrediente).equals(normalizar(o.ingrediente))
                    || !medida(medida).equals(medida(o.medida)) || o.pessoas <= 0
                    || !valido(o.produzido) || o.produzido <= 0 || !valido(o.sobra)
                    || o.sobra > o.produzido || !valido(o.previsto) || o.previsto <= 0) continue;
            LocalDate dia;
            try { dia = LocalDate.parse(o.data); } catch (Exception e) { continue; }
            if (!dia.isBefore(alvo) || dia.isBefore(alvo.minusDays(90))) continue;
            double consumo = o.produzido - o.sobra;
            // Erro relativo à previsão, definido inclusive quando consumo é zero.
            erros += Math.abs(o.previsto - consumo) / o.previsto * 100;
            houveFalta |= consumo > o.previsto || o.sobra == 0;
            produzido += o.produzido; sobras += o.sobra; p.amostras++;
        }
        p.erroMedioPercentual = p.amostras == 0 ? 0 : erros / p.amostras;
        double taxa = produzido > 0 ? sobras / produzido : 0;
        // Pouca evidência, erro elevado ou possível falta: preservar a quantidade-base.
        if (p.amostras >= 3 && !houveFalta && p.erroMedioPercentual <= 30 && taxa >= .08)
            p.reducao = base * Math.min(.10, taxa * .5);
        p.quantidade = base - p.reducao;
        p.confianca = p.amostras >= 10 && p.erroMedioPercentual <= 10 ? "Alta"
                : p.amostras >= 5 && p.erroMedioPercentual <= 20 ? "Média" : "Baixa";
        p.justificativa = p.amostras < 3 ? "Histórico insuficiente; quantidade-base preservada."
                : houveFalta ? "Há registro sem sobra ou consumo acima da previsão; redução suspensa."
                : p.erroMedioPercentual > 30 ? "Erro histórico elevado; redução suspensa."
                : p.reducao > 0 ? "Redução proporcional às sobras, limitada a 10% da base atual."
                : "Sobras abaixo do limite de ajuste; quantidade-base preservada.";
        return p;
    }
}
