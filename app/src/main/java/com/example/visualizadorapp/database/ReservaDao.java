package com.example.visualizadorapp.database;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import com.example.visualizadorapp.model.Reserva;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Dao
public interface ReservaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<Reserva> reservas);

    @Query("SELECT * FROM reservas WHERE empresaId = :empresaId")
    List<Reserva> getSnapshot(String empresaId);

    @Query("DELETE FROM reservas WHERE id = :id")
    void deleteLocal(int id);

    @Transaction
    default void applySnapshot(String empresaId, List<Reserva> reservas) {
        Map<String, Integer> antigos = new HashMap<>();
        for (Reserva reserva : getSnapshot(empresaId)) {
            antigos.put(reserva.getData() + "/" + reserva.getFirebaseKey(), reserva.getId());
        }
        for (Reserva reserva : reservas) {
            Integer idLocal = antigos.remove(reserva.getData() + "/" + reserva.getFirebaseKey());
            if (idLocal != null) {
                reserva.setId(idLocal);
            }
        }
        for (Integer id : antigos.values()) {
            deleteLocal(id);
        }
        insertAll(reservas);
    }

    @Query("SELECT * FROM reservas WHERE empresaId = :empresaId ORDER BY timestampReserva DESC")
    LiveData<List<Reserva>> getAllReservas(String empresaId);

    @Query("SELECT * FROM reservas WHERE empresaId = :empresaId AND userId = :userId ORDER BY timestampReserva DESC")
    LiveData<List<Reserva>> getReservasByUser(String empresaId, String userId);

    @Query("SELECT * FROM reservas WHERE empresaId = :empresaId AND data = :data ORDER BY timestampReserva DESC")
    LiveData<List<Reserva>> getReservasByData(String empresaId, String data);

    @Query("SELECT * FROM reservas WHERE empresaId = :empresaId AND data = :data AND userId = :userId AND statusReserva = 'ATIVA' LIMIT 1")
    LiveData<Reserva> getReservaAtiva(String empresaId, String data, String userId);

    @Query("SELECT * FROM reservas WHERE empresaId = :empresaId AND statusReserva = :status ORDER BY timestampReserva DESC")
    LiveData<List<Reserva>> getReservasByStatus(String empresaId, String status);

    @Query("SELECT COUNT(*) FROM reservas WHERE empresaId = :empresaId AND data = :data AND statusReserva = 'ATIVA'")
    LiveData<Integer> getCountReservasAtivasByData(String empresaId, String data);

    @Query("DELETE FROM reservas WHERE data < :data")
    void deleteOlderThan(String data);
}
