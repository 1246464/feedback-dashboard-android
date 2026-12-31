package com.example.visualizadorapp.utils;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Testes unitários para PlantaoUtil — lógica de alternância 12x36.
 */
public class PlantaoUtilTest {

    // ===== calcularPlantaoNaData =====

    @Test
    public void testCalcular_MesmoDia_RetornaMesmoPlantao() {
        // Referência: 2024-01-01 = Plantão A
        String resultado = PlantaoUtil.calcularPlantaoNaData("2024-01-01", "A", "2024-01-01");
        assertEquals("Mesmo dia deve retornar mesmo plantão", "A", resultado);
    }

    @Test
    public void testCalcular_DiaSeguinte_AlternaPlantao() {
        // Dia seguinte deve ser plantão B
        String resultado = PlantaoUtil.calcularPlantaoNaData("2024-01-01", "A", "2024-01-02");
        assertEquals("Dia seguinte deve ser plantão B", "B", resultado);
    }

    @Test
    public void testCalcular_Dois_Dias_RetornaMesmoPlantao() {
        // 2 dias depois volta ao plantão A (12x36 alterna a cada 12h)
        String resultado = PlantaoUtil.calcularPlantaoNaData("2024-01-01", "A", "2024-01-03");
        assertEquals("Dois dias depois deve retornar plantão A", "A", resultado);
    }

    @Test
    public void testCalcular_Tres_Dias_AlternaPlantao() {
        String resultado = PlantaoUtil.calcularPlantaoNaData("2024-01-01", "A", "2024-01-04");
        assertEquals("Três dias depois deve ser plantão B", "B", resultado);
    }

    @Test
    public void testCalcular_PlantaoB_Referencia() {
        // Com plantão B como referência, dia seguinte é A
        String resultado = PlantaoUtil.calcularPlantaoNaData("2024-01-01", "B", "2024-01-02");
        assertEquals("Com referência B, dia seguinte deve ser A", "A", resultado);
    }

    @Test
    public void testCalcular_DiasNegativo_AlternaCorretamente() {
        // Dia anterior à referência também alterna
        String resultado = PlantaoUtil.calcularPlantaoNaData("2024-01-02", "A", "2024-01-01");
        assertEquals("Dia anterior (diff = -1) deve ser plantão B", "B", resultado);
    }

    @Test
    public void testCalcular_ReferenciaNula_RetornaNull() {
        assertNull(PlantaoUtil.calcularPlantaoNaData(null, "A", "2024-01-02"));
    }

    @Test
    public void testCalcular_PlantaoNulo_RetornaNull() {
        assertNull(PlantaoUtil.calcularPlantaoNaData("2024-01-01", null, "2024-01-02"));
    }

    @Test
    public void testCalcular_DataAlvoNula_RetornaNull() {
        assertNull(PlantaoUtil.calcularPlantaoNaData("2024-01-01", "A", null));
    }

    @Test
    public void testCalcular_PlantaoMinusculo_TratadoCorretamente() {
        // Deve tratar "a" como "A"
        String resultado = PlantaoUtil.calcularPlantaoNaData("2024-01-01", "a", "2024-01-01");
        assertEquals("A", resultado);
    }

    // ===== eDiaDoPlantao =====

    @Test
    public void testEDiaDoPlantao_MesmoPlantao_Verdadeiro() {
        assertTrue(PlantaoUtil.eDiaDoPlantao("A", "A"));
    }

    @Test
    public void testEDiaDoPlantao_PlantaoDiferente_Falso() {
        assertFalse(PlantaoUtil.eDiaDoPlantao("A", "B"));
    }

    @Test
    public void testEDiaDoPlantao_CaseInsensitive() {
        assertTrue(PlantaoUtil.eDiaDoPlantao("a", "A"));
        assertTrue(PlantaoUtil.eDiaDoPlantao("B", "b"));
    }

    @Test
    public void testEDiaDoPlantao_NuloUsuario_Falso() {
        assertFalse(PlantaoUtil.eDiaDoPlantao(null, "A"));
    }

    @Test
    public void testEDiaDoPlantao_NuloHoje_Falso() {
        assertFalse(PlantaoUtil.eDiaDoPlantao("A", null));
    }

    // ===== getDataHoje =====

    @Test
    public void testGetDataHoje_FormatoCorreto() {
        String hoje = PlantaoUtil.getDataHoje();
        assertNotNull(hoje);
        // Deve corresponder ao formato yyyy-MM-dd
        assertTrue("Formato deve ser yyyy-MM-dd", hoje.matches("\\d{4}-\\d{2}-\\d{2}"));
    }
}
