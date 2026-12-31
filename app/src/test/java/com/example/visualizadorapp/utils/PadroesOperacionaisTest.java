package com.example.visualizadorapp.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PadroesOperacionaisTest {

    @Test
    public void normalizaAliasesDeUnidade() {
        assertEquals("kg", PadroesOperacionais.normalizarUnidadeMedida("Quilos"));
        assertEquals("L", PadroesOperacionais.normalizarUnidadeMedida("LT"));
        assertEquals("un", PadroesOperacionais.normalizarUnidadeMedida("unidades"));
        assertNull(PadroesOperacionais.normalizarUnidadeMedida("balde"));
    }

    @Test
    public void encontraOpcaoCanonicaSemDiferenciarAcentoOuCaixa() {
        assertEquals("Filé de frango", PadroesOperacionais.opcaoCanonica(
                "file de FRANGO", PadroesOperacionais.PRATOS_PRINCIPAIS));
        assertTrue(PadroesOperacionais.opcaoValidaOuVazia("", PadroesOperacionais.SALADAS));
    }

    @Test
    public void aceitaApenasNumerosNaoNegativos() {
        assertEquals(1.5f, PadroesOperacionais.numeroDecimalValido("1,5"), 0.001f);
        assertNull(PadroesOperacionais.numeroDecimalValido("1kg"));
        assertNull(PadroesOperacionais.numeroDecimalValido("-2"));
    }

    @Test
    public void contagemAceitaSomenteInteiroPositivo() {
        assertEquals(Integer.valueOf(120), PadroesOperacionais.numeroInteiroPositivo("120"));
        assertNull(PadroesOperacionais.numeroInteiroPositivo("12,5"));
        assertNull(PadroesOperacionais.numeroInteiroPositivo("0"));
        assertNull(PadroesOperacionais.numeroInteiroPositivo("-3"));
    }
}
