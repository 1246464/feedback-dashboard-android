package com.example.visualizadorapp.utils;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class PlanejamentoInteligenteTest {
    private PlanejamentoInteligente.Observacao observacao(String data) {
        PlanejamentoInteligente.Observacao o = new PlanejamentoInteligente.Observacao();
        o.data = data; o.unidadeId = "cozinha_a"; o.turno = "TARDE";
        o.ingrediente = "Feijão"; o.medida = "kg"; o.previsto = 100;
        o.produzido = 100; o.sobra = 20; o.pessoas = 500; o.fechado = true;
        return o;
    }
    private PlanejamentoInteligente.Previsao prever(List<PlanejamentoInteligente.Observacao> h) {
        return PlanejamentoInteligente.prever(3, "2026-09-23", "cozinha_a", "TARDE", "Feijão", "kg", h);
    }
    @Test public void saldoNaoPodeSerContadoDuasVezes() {
        PlanejamentoInteligente.Compra r = PlanejamentoInteligente.compra(Arrays.asList(
                new PlanejamentoInteligente.Demanda("2026-09-23", 8), new PlanejamentoInteligente.Demanda("2026-09-23", 8)),
                Collections.singletonList(new PlanejamentoInteligente.Lote("2026-09-23", "2026-10-01", 10, false)));
        assertEquals(6, r.comprar, .0001); assertEquals(10, r.estoqueUtilizado, .0001);
    }
    @Test public void entregaFuturaNaoCobreNecessidadeAnterior() {
        PlanejamentoInteligente.Compra r = PlanejamentoInteligente.compra(Arrays.asList(
                new PlanejamentoInteligente.Demanda("2026-09-23", 8), new PlanejamentoInteligente.Demanda("2026-09-24", 8)),
                Collections.singletonList(new PlanejamentoInteligente.Lote("2026-09-24", "", 10, true)));
        assertEquals(8, r.comprar, .0001); assertEquals(8, r.entregasUtilizadas, .0001);
    }
    @Test public void loteQueVenceAntesDoConsumoNaoConta() {
        PlanejamentoInteligente.Compra r = PlanejamentoInteligente.compra(Collections.singletonList(new PlanejamentoInteligente.Demanda("2026-09-24", 8)),
                Collections.singletonList(new PlanejamentoInteligente.Lote("2026-09-23", "2026-09-23", 10, false)));
        assertEquals(8, r.comprar, .0001);
    }
    @Test public void consumirPrimeiroOQueVenceAntes() {
        PlanejamentoInteligente.Compra r = PlanejamentoInteligente.compra(Arrays.asList(
                new PlanejamentoInteligente.Demanda("2026-09-23", 5), new PlanejamentoInteligente.Demanda("2026-09-25", 5)),
                Arrays.asList(new PlanejamentoInteligente.Lote("2026-09-23", "2026-10-01", 5, false),
                        new PlanejamentoInteligente.Lote("2026-09-23", "2026-09-23", 5, false)));
        assertEquals(0, r.comprar, .0001);
    }
    @Test public void estoqueSuficienteNaoGeraCompraNegativa() {
        assertEquals(0, PlanejamentoInteligente.compra(Collections.singletonList(new PlanejamentoInteligente.Demanda("2026-09-23", 3)),
                Collections.singletonList(new PlanejamentoInteligente.Lote("2026-09-23", "", 20, false))).comprar, .0001);
    }
    @Test public void reducaoProporcionalNuncaZeraUmaProducaoMenor() {
        PlanejamentoInteligente.Previsao p = prever(Arrays.asList(observacao("2026-09-20"), observacao("2026-09-21"), observacao("2026-09-22")));
        assertEquals(2.7, p.quantidade, .0001); assertEquals(20, p.erroMedioPercentual, .0001);
    }
    @Test public void naoMisturaUnidadeTurnoMedidaFuturoOuLegado() {
        List<PlanejamentoInteligente.Observacao> h = new ArrayList<>();
        for (int i = 0; i < 7; i++) h.add(observacao("2026-09-20"));
        h.get(0).unidadeId = "cozinha_b"; h.get(1).turno = "NOITE"; h.get(2).medida = "g";
        h.get(3).data = "2026-09-23"; h.get(4).data = "2026-09-24";
        h.get(5).data = "2026-01-01"; h.get(6).fechado = false;
        PlanejamentoInteligente.Previsao p = prever(h);
        assertEquals(0, p.amostras); assertEquals(3, p.quantidade, 0); assertEquals("Baixa", p.confianca);
    }
    @Test public void poucasAmostrasPreservamBase() {
        assertEquals(3, prever(Arrays.asList(observacao("2026-09-20"), observacao("2026-09-21"))).quantidade, 0);
    }
    @Test public void possibilidadeDeFaltaSuspendeReducao() {
        List<PlanejamentoInteligente.Observacao> h = Arrays.asList(observacao("2026-09-20"), observacao("2026-09-21"), observacao("2026-09-22"));
        h.get(0).sobra = 0;
        assertEquals(3, prever(h).quantidade, 0);
    }
    @Test public void erroAltoSuspendeReducao() {
        List<PlanejamentoInteligente.Observacao> h = Arrays.asList(observacao("2026-09-20"), observacao("2026-09-21"), observacao("2026-09-22"));
        for (PlanejamentoInteligente.Observacao o : h) o.sobra = 80;
        assertEquals(3, prever(h).quantidade, 0);
    }
    @Test(expected = IllegalArgumentException.class) public void rejeitaNaN() {
        PlanejamentoInteligente.prever(Double.NaN, "2026-09-23", "a", "TARDE", "Arroz", "kg", Collections.emptyList());
    }
}
