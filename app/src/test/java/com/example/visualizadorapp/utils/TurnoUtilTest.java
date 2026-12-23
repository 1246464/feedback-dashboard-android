package com.example.visualizadorapp.utils;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * Testes unitários para TurnoUtil — detecção de turno e horários de refeição.
 */
public class TurnoUtilTest {

    // ===== getTurnoForHora =====

    @Test
    public void testGetTurnoForHora_HoraAlmoco_11h() {
        assertEquals(TurnoUtil.TURNO_ALMOCO, TurnoUtil.getTurnoForHora(11));
    }

    @Test
    public void testGetTurnoForHora_HoraAlmoco_13h() {
        assertEquals(TurnoUtil.TURNO_ALMOCO, TurnoUtil.getTurnoForHora(13));
    }

    @Test
    public void testGetTurnoForHora_HoraJanta_19h() {
        assertEquals(TurnoUtil.TURNO_JANTA, TurnoUtil.getTurnoForHora(19));
    }

    @Test
    public void testGetTurnoForHora_HoraJanta_21h() {
        assertEquals(TurnoUtil.TURNO_JANTA, TurnoUtil.getTurnoForHora(21));
    }

    @Test
    public void testGetTurnoForHora_ForaDoHorario_0h() {
        assertNull("0h é fora do horário de funcionamento",
            TurnoUtil.getTurnoForHora(0));
    }

    @Test
    public void testGetTurnoForHora_ForaDoHorario_8h() {
        assertNull("8h é fora do horário de funcionamento",
            TurnoUtil.getTurnoForHora(8));
    }

    @Test
    public void testGetTurnoForHora_LimiteAlmoco_14h() {
        // 14h está fora do funcionamento (11–14)
        assertNull("14h está fora do almoço (que vai até 13:59)",
            TurnoUtil.getTurnoForHora(14));
    }

    @Test
    public void testGetTurnoForHora_InicioJanta_18h() {
        assertEquals(TurnoUtil.TURNO_JANTA, TurnoUtil.getTurnoForHora(18));
    }

    // ===== horaPertencentTurno =====

    @Test
    public void testHoraPertenceTurno_Almoco_12h() {
        assertTrue(TurnoUtil.horaPertencentTurno(12, TurnoUtil.TURNO_ALMOCO));
    }

    @Test
    public void testHoraPertenceTurno_Almoco_ForaDoHorario() {
        assertFalse(TurnoUtil.horaPertencentTurno(15, TurnoUtil.TURNO_ALMOCO));
    }

    @Test
    public void testHoraPertenceTurno_Janta_20h() {
        assertTrue(TurnoUtil.horaPertencentTurno(20, TurnoUtil.TURNO_JANTA));
    }

    @Test
    public void testHoraPertenceTurno_Janta_ForaDoHorario() {
        assertFalse(TurnoUtil.horaPertencentTurno(10, TurnoUtil.TURNO_JANTA));
    }

    @Test
    public void testHoraPertenceTurno_TurnoInvalido() {
        assertFalse(TurnoUtil.horaPertencentTurno(12, "INVALIDO"));
    }

    // ===== getHoraLimiteRetirada =====

    @Test
    public void testGetHoraLimiteRetirada_Almoco() {
        assertEquals("18:00", TurnoUtil.getHoraLimiteRetirada(TurnoUtil.TURNO_ALMOCO));
    }

    @Test
    public void testGetHoraLimiteRetirada_Janta() {
        String limite = TurnoUtil.getHoraLimiteRetirada(TurnoUtil.TURNO_JANTA);
        assertNotNull(limite);
        assertTrue("Deve conter informação de meia-noite", limite.contains("00:00"));
    }

    @Test
    public void testGetHoraLimiteRetirada_TurnoInvalido() {
        assertEquals("Desconhecido", TurnoUtil.getHoraLimiteRetirada("INVALIDO"));
    }

    // ===== getHorarioFuncionamento =====

    @Test
    public void testGetHorarioFuncionamento_Almoco() {
        String horario = TurnoUtil.getHorarioFuncionamento(TurnoUtil.TURNO_ALMOCO);
        assertNotNull(horario);
        assertTrue("Deve conter 11:00", horario.contains("11:00"));
    }

    @Test
    public void testGetHorarioFuncionamento_Janta() {
        String horario = TurnoUtil.getHorarioFuncionamento(TurnoUtil.TURNO_JANTA);
        assertNotNull(horario);
        assertTrue("Deve conter 18:00", horario.contains("18:00"));
    }

    @Test
    public void testGetHorarioFuncionamento_TurnoInvalido() {
        assertEquals("Desconhecido", TurnoUtil.getHorarioFuncionamento("INVALIDO"));
    }

    // ===== getMensagemHorario =====

    @Test
    public void testGetMensagemHorario_Almoco_ContemInfo() {
        String msg = TurnoUtil.getMensagemHorario(TurnoUtil.TURNO_ALMOCO);
        assertNotNull(msg);
        assertFalse(msg.isEmpty());
        assertTrue("Mensagem deve conter horário do almoço", msg.contains("11:00"));
    }

    @Test
    public void testGetMensagemHorario_Janta_ContemInfo() {
        String msg = TurnoUtil.getMensagemHorario(TurnoUtil.TURNO_JANTA);
        assertNotNull(msg);
        assertTrue("Mensagem deve conter horário da janta", msg.contains("18:00"));
    }

    @Test
    public void testGetMensagemHorario_TurnoInvalido() {
        String msg = TurnoUtil.getMensagemHorario("INVALIDO");
        assertNotNull(msg);
        assertFalse("Mensagem de turno inválido não deve estar vazia", msg.isEmpty());
    }

    // ===== constantes =====

    @Test
    public void testConstantes_TurnoAlmoco() {
        assertEquals("ALMOÇO", TurnoUtil.TURNO_ALMOCO);
    }

    @Test
    public void testConstantes_TurnoJanta() {
        assertEquals("JANTA", TurnoUtil.TURNO_JANTA);
    }
}
