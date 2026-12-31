package com.example.visualizadorapp.database;

import com.example.visualizadorapp.model.Reserva;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class ReservaDaoTest {
    @Test
    public void snapshotMantemIdentidadeLocalPorDataEChaveRemota() {
        ReservaDao dao = mock(ReservaDao.class, CALLS_REAL_METHODS);
        when(dao.getSnapshot("empresa")).thenReturn(Arrays.asList(
                reserva(12, "2026-12-11", "1"),
                reserva(23, "2026-12-12", "1"),
                reserva(34, "2026-12-12", "removida")
        ));

        Reserva outroDia = reserva(0, "2026-12-11", "1");
        Reserva atualizada = reserva(0, "2026-12-12", "1");
        atualizada.setStatusReserva("UTILIZADA");
        Reserva nova = reserva(0, "2026-12-12", "chave-gerada-no-firebase");
        List<Reserva> snapshot = Arrays.asList(outroDia, atualizada, nova);

        dao.applySnapshot("empresa", snapshot);

        assertEquals(12, outroDia.getId());
        assertEquals(23, atualizada.getId());
        assertEquals(0, nova.getId());
        verify(dao).deleteLocal(34);
        verify(dao).insertAll(snapshot);
    }

    private Reserva reserva(int id, String data, String chave) {
        Reserva reserva = new Reserva();
        reserva.setId(id);
        reserva.setData(data);
        reserva.setEmpresaId("empresa");
        reserva.setFirebaseKey(chave);
        return reserva;
    }
}
