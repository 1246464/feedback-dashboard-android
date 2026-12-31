package com.example.visualizadorapp.utils;

import org.junit.Test;
import java.util.Date;
import static org.junit.Assert.*;

/**
 * Testes unitários para DateFormatter — formatação e parsing de datas.
 */
public class DateFormatterTest {

    // ===== toFirebaseDate (yyyy-MM-dd) =====

    @Test
    public void testToFirebaseDate_RetornaFormatoCorreto() {
        String result = DateFormatter.toFirebaseDate(new Date());
        assertNotNull(result);
        assertTrue("Deve seguir padrão yyyy-MM-dd", result.matches("\\d{4}-\\d{2}-\\d{2}"));
    }

    @Test
    public void testToFirebaseDate_DataNula_RetornaNull() {
        assertNull(DateFormatter.toFirebaseDate(null));
    }

    // ===== parseFirebase =====

    @Test
    public void testParseFirebase_DataValida_RetornaDate() {
        Date result = DateFormatter.parseFirebase("2024-06-15");
        assertNotNull(result);
    }

    @Test
    public void testParseFirebase_DataNula_RetornaNull() {
        assertNull(DateFormatter.parseFirebase(null));
    }

    @Test
    public void testParseFirebase_DataInvalida_RetornaNull() {
        assertNull(DateFormatter.parseFirebase("não-é-data"));
    }

    @Test
    public void testParseFirebase_FormatoErrado_RetornaNull() {
        // dd/MM/yyyy não é o formato Firebase
        assertNull(DateFormatter.parseFirebase("15/06/2024"));
    }

    // ===== roundtrip: toFirebaseDate -> parseFirebase =====

    @Test
    public void testRoundtrip_FirebaseDate() {
        Date original = new Date();
        String formatted = DateFormatter.toFirebaseDate(original);
        Date parsed = DateFormatter.parseFirebase(formatted);

        assertNotNull(parsed);
        // Roundtrip preciso ao nível do dia (time-of-day zerado no parse)
        String formattedAgain = DateFormatter.toFirebaseDate(parsed);
        assertEquals("Roundtrip deve produzir a mesma string de data", formatted, formattedAgain);
    }

    // ===== toDisplayDate (dd/MM/yyyy) =====

    @Test
    public void testToDisplayDate_RetornaFormatoCorreto() {
        Date data = DateFormatter.parseFirebase("2024-06-15");
        assertNotNull(data);
        String display = DateFormatter.toDisplayDate(data);
        assertEquals("15/06/2024", display);
    }

    @Test
    public void testToDisplayDate_DataNula_RetornaNull() {
        assertNull(DateFormatter.toDisplayDate(null));
    }

    // ===== Consistência entre threads =====

    @Test
    public void testThreadSafety_PodeSerChamadoConcorrentemente() throws InterruptedException {
        final boolean[] errors = {false};
        final String targetDate = "2024-03-20";

        Thread[] threads = new Thread[10];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> {
                try {
                    for (int j = 0; j < 100; j++) {
                        Date parsed = DateFormatter.parseFirebase(targetDate);
                        if (parsed == null) {
                            errors[0] = true;
                            return;
                        }
                        String back = DateFormatter.toFirebaseDate(parsed);
                        if (!targetDate.equals(back)) {
                            errors[0] = true;
                            return;
                        }
                    }
                } catch (Exception e) {
                    errors[0] = true;
                }
            });
        }

        for (Thread t : threads) t.start();
        for (Thread t : threads) t.join();

        assertFalse("Não deve haver erros de concorrência", errors[0]);
    }
}
