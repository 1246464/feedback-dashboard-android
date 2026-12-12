package com.example.visualizadorapp.utils;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Testes unitários para ValidadorCPF.
 */
public class ValidadorCPFTest {

    // ===== isValido =====

    @Test
    public void testIsValido_CPFValido_SemFormatacao() {
        // CPF real válido (Receita Federal)
        assertTrue(ValidadorCPF.isValido("52998224725"));
    }

    @Test
    public void testIsValido_CPFValido_ComFormatacao() {
        assertTrue(ValidadorCPF.isValido("529.982.247-25"));
    }

    @Test
    public void testIsValido_OutroCPFValido() {
        assertTrue(ValidadorCPF.isValido("111.444.777-35"));
    }

    @Test
    public void testIsValido_Null_Retorna_False() {
        assertFalse(ValidadorCPF.isValido(null));
    }

    @Test
    public void testIsValido_Vazio_Retorna_False() {
        assertFalse(ValidadorCPF.isValido(""));
    }

    @Test
    public void testIsValido_TodosDigitosIguais_000() {
        assertFalse("CPF com todos dígitos iguais deve ser inválido",
            ValidadorCPF.isValido("000.000.000-00"));
    }

    @Test
    public void testIsValido_TodosDigitosIguais_111() {
        assertFalse(ValidadorCPF.isValido("111.111.111-11"));
    }

    @Test
    public void testIsValido_TodosDigitosIguais_999() {
        assertFalse(ValidadorCPF.isValido("999.999.999-99"));
    }

    @Test
    public void testIsValido_DigitosVerificadoresErrados() {
        assertFalse("Dígitos verificadores incorretos devem invalidar o CPF",
            ValidadorCPF.isValido("529.982.247-99"));
    }

    @Test
    public void testIsValido_MenosDigitos() {
        assertFalse("CPF com menos de 11 dígitos deve ser inválido",
            ValidadorCPF.isValido("1234567890"));
    }

    @Test
    public void testIsValido_MaisDigitos() {
        assertFalse("CPF com mais de 11 dígitos deve ser inválido",
            ValidadorCPF.isValido("123456789012"));
    }

    @Test
    public void testIsValido_ComLetras() {
        assertFalse(ValidadorCPF.isValido("abc.def.ghi-jk"));
    }

    // ===== removerFormatacao =====

    @Test
    public void testRemoverFormatacao_ComPontosETraco() {
        assertEquals("52998224725", ValidadorCPF.removerFormatacao("529.982.247-25"));
    }

    @Test
    public void testRemoverFormatacao_JaSemFormatacao() {
        assertEquals("52998224725", ValidadorCPF.removerFormatacao("52998224725"));
    }

    @Test
    public void testRemoverFormatacao_Null_RetornaVazio() {
        assertEquals("", ValidadorCPF.removerFormatacao(null));
    }

    @Test
    public void testRemoverFormatacao_Vazio() {
        assertEquals("", ValidadorCPF.removerFormatacao(""));
    }

    // ===== formatar =====

    @Test
    public void testFormatar_SemFormatacao_AdicionaMascara() {
        assertEquals("529.982.247-25", ValidadorCPF.formatar("52998224725"));
    }

    @Test
    public void testFormatar_ComFormatacao_MantemCorreta() {
        assertEquals("529.982.247-25", ValidadorCPF.formatar("529.982.247-25"));
    }

    @Test
    public void testFormatar_TamanhoErrado_RetornaOriginal() {
        assertEquals("1234", ValidadorCPF.formatar("1234"));
    }

    @Test
    public void testFormatar_Null_RetornaVazio() {
        assertEquals("", ValidadorCPF.formatar(null));
    }

    // ===== integração =====

    @Test
    public void testIntegracao_RemoverEFormatar_Roundtrip() {
        String original = "529.982.247-25";
        String semFormato = ValidadorCPF.removerFormatacao(original);
        String reformatado = ValidadorCPF.formatar(semFormato);
        assertEquals("Roundtrip deve preservar CPF formatado", original, reformatado);
    }

    @Test
    public void testIntegracao_CPFValidoPassaValidacao() {
        String cpf = "111.444.777-35";
        assertTrue(ValidadorCPF.isValido(cpf));
        assertEquals("11144477735", ValidadorCPF.removerFormatacao(cpf));
        assertEquals(cpf, ValidadorCPF.formatar(ValidadorCPF.removerFormatacao(cpf)));
    }
}
