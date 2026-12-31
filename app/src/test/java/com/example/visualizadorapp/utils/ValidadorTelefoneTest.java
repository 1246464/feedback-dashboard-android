package com.example.visualizadorapp.utils;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Testes unitários para ValidadorTelefone.
 */
public class ValidadorTelefoneTest {

    // ===== isValido =====

    @Test
    public void testIsValido_Celular_Valido() {
        assertTrue(ValidadorTelefone.isValido("(11) 98765-4321"));
    }

    @Test
    public void testIsValido_Celular_SemFormatacao() {
        assertTrue(ValidadorTelefone.isValido("11987654321"));
    }

    @Test
    public void testIsValido_Fixo_Valido() {
        assertTrue(ValidadorTelefone.isValido("(11) 3456-7890"));
    }

    @Test
    public void testIsValido_Fixo_SemFormatacao() {
        assertTrue(ValidadorTelefone.isValido("11345678901"));
    }

    @Test
    public void testIsValido_Null_RetornaFalse() {
        assertFalse(ValidadorTelefone.isValido(null));
    }

    @Test
    public void testIsValido_Vazio_RetornaFalse() {
        assertFalse(ValidadorTelefone.isValido(""));
    }

    @Test
    public void testIsValido_MenosDigitos_RetornaFalse() {
        assertFalse("Menos de 11 dígitos deve ser inválido",
            ValidadorTelefone.isValido("1198765432"));
    }

    @Test
    public void testIsValido_MaisDigitos_RetornaFalse() {
        assertFalse("Mais de 11 dígitos deve ser inválido",
            ValidadorTelefone.isValido("119876543210"));
    }

    @Test
    public void testIsValido_DDD_Invalido_Zero() {
        assertFalse("DDD começando com 0 deve ser inválido",
            ValidadorTelefone.isValido("01987654321"));
    }

    @Test
    public void testIsValido_PrimeiroDigito_Zero_RetornaFalse() {
        assertFalse("Número começando com 0 deve ser inválido",
            ValidadorTelefone.isValido("11087654321"));
    }

    @Test
    public void testIsValido_PrimeiroDigito_Um_RetornaFalse() {
        assertFalse("Número começando com 1 deve ser inválido",
            ValidadorTelefone.isValido("11187654321"));
    }

    @Test
    public void testIsValido_ComLetras_RetornaFalse() {
        assertFalse(ValidadorTelefone.isValido("(xx) 9xxxx-xxxx"));
    }

    // ===== removerFormatacao =====

    @Test
    public void testRemoverFormatacao_ComParentesesETraco() {
        assertEquals("11987654321", ValidadorTelefone.removerFormatacao("(11) 98765-4321"));
    }

    @Test
    public void testRemoverFormatacao_JaSemFormatacao() {
        assertEquals("11987654321", ValidadorTelefone.removerFormatacao("11987654321"));
    }

    @Test
    public void testRemoverFormatacao_Null_RetornaVazio() {
        assertEquals("", ValidadorTelefone.removerFormatacao(null));
    }

    // ===== formatar =====

    @Test
    public void testFormatar_Celular() {
        assertEquals("(11) 98765-4321", ValidadorTelefone.formatar("11987654321"));
    }

    @Test
    public void testFormatar_Fixo() {
        assertEquals("(11) 3456-7890", ValidadorTelefone.formatar("11345678901"));
    }

    @Test
    public void testFormatar_TamanhoErrado_RetornaOriginal() {
        assertEquals("1234", ValidadorTelefone.formatar("1234"));
    }

    // ===== extrairDDD =====

    @Test
    public void testExtrairDDD_Celular() {
        assertEquals("11", ValidadorTelefone.extrairDDD("11987654321"));
    }

    @Test
    public void testExtrairDDD_ComFormatacao() {
        assertEquals("21", ValidadorTelefone.extrairDDD("(21) 98765-4321"));
    }

    @Test
    public void testExtrairDDD_NumeroVazio_RetornaVazio() {
        assertEquals("", ValidadorTelefone.extrairDDD(""));
    }

    // ===== isCelular / isFixo =====

    @Test
    public void testIsCelular_NumeroComNove() {
        assertTrue(ValidadorTelefone.isCelular("11987654321"));
    }

    @Test
    public void testIsCelular_NumeroFixo_RetornaFalse() {
        assertFalse(ValidadorTelefone.isCelular("11345678901"));
    }

    @Test
    public void testIsFixo_NumeroFixo() {
        assertTrue(ValidadorTelefone.isFixo("11345678901"));
    }

    @Test
    public void testIsFixo_NumeroCelular_RetornaFalse() {
        assertFalse(ValidadorTelefone.isFixo("11987654321"));
    }

    // ===== integração =====

    @Test
    public void testIntegracao_Roundtrip_Celular() {
        String original = "(11) 98765-4321";
        String semFormato = ValidadorTelefone.removerFormatacao(original);
        String reformatado = ValidadorTelefone.formatar(semFormato);
        assertEquals("Roundtrip deve preservar celular formatado", original, reformatado);
    }
}
