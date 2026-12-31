package com.example.visualizadorapp.database;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import androidx.room.Transaction;

import com.example.visualizadorapp.model.Ingrediente;

import java.util.List;

@Dao
public interface IngredienteDao {
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(Ingrediente ingrediente);
    
    @Update
    void update(Ingrediente ingrediente);
    
    @Delete
    void delete(Ingrediente ingrediente);
    
    @Query("SELECT * FROM ingredientes WHERE dataCardapio = :data ORDER BY nomeIngrediente ASC")
    LiveData<List<Ingrediente>> getIngredientesPorData(String data);

    @Query("SELECT * FROM ingredientes ORDER BY nomeIngrediente ASC")
    LiveData<List<Ingrediente>> getTodosIngredientes();
    
    @Query("SELECT * FROM ingredientes WHERE dataCardapio = :data AND status = :status")
    LiveData<List<Ingrediente>> getIngredientesPorDataEStatus(String data, String status);

    @Query("SELECT * FROM ingredientes WHERE status = :status ORDER BY nomeIngrediente ASC")
    LiveData<List<Ingrediente>> getTodosIngredientesPorStatus(String status);
    
    @Query("SELECT * FROM ingredientes WHERE dataCardapio = :data AND (status = 'FALTANDO' OR status = 'PARCIAL')")
    LiveData<List<Ingrediente>> getIngredientesPendentes(String data);

    @Query("SELECT * FROM ingredientes WHERE status = 'FALTANDO' OR status = 'PARCIAL'")
    LiveData<List<Ingrediente>> getTodosIngredientesPendentes();

    /** Retorna ingredientes cujo estoque está abaixo do mínimo configurado */
    @Query("SELECT * FROM ingredientes WHERE dataCardapio = :data AND quantidadeMinima > 0 AND quantidadeNumero < quantidadeMinima")
    LiveData<List<Ingrediente>> getIngredientesBaixoEstoque(String data);

    @Query("SELECT * FROM ingredientes WHERE quantidadeMinima > 0 AND quantidadeNumero < quantidadeMinima ORDER BY nomeIngrediente ASC")
    LiveData<List<Ingrediente>> getTodosIngredientesBaixoEstoque();

    @Query("SELECT * FROM ingredientes WHERE dataCardapio = :data AND dataValidade IS NOT NULL AND dataValidade != '' AND dataValidade < :hoje ORDER BY dataValidade ASC")
    LiveData<List<Ingrediente>> getIngredientesVencidos(String data, String hoje);

    @Query("SELECT * FROM ingredientes WHERE dataValidade IS NOT NULL AND dataValidade != '' AND dataValidade < :hoje ORDER BY dataValidade ASC")
    LiveData<List<Ingrediente>> getTodosIngredientesVencidos(String hoje);

    @Query("SELECT * FROM ingredientes WHERE dataCardapio = :data AND dataValidade IS NOT NULL AND dataValidade != '' AND dataValidade BETWEEN :hoje AND :limite ORDER BY dataValidade ASC")
    LiveData<List<Ingrediente>> getIngredientesVencendo(String data, String hoje, String limite);

    @Query("SELECT * FROM ingredientes WHERE dataValidade IS NOT NULL AND dataValidade != '' AND dataValidade BETWEEN :hoje AND :limite ORDER BY dataValidade ASC")
    LiveData<List<Ingrediente>> getTodosIngredientesVencendo(String hoje, String limite);
    
    @Query("DELETE FROM ingredientes WHERE dataCardapio = :data")
    void deleteIngredientesPorData(String data);

    @Query("DELETE FROM ingredientes")
    void deleteAll();

    @Query("SELECT id FROM ingredientes WHERE firebaseKey = :firebaseKey LIMIT 1")
    Integer getLocalId(String firebaseKey);

    @Transaction
    default void replaceSnapshot(List<Ingrediente> items) {
        for (Ingrediente item : items) {
            Integer localId = getLocalId(item.getFirebaseKey());
            item.setId(localId == null ? 0 : localId);
        }
        deleteAll();
        for (Ingrediente item : items) insert(item);
    }
    
    @Query("SELECT COUNT(*) FROM ingredientes WHERE dataCardapio = :data AND status = 'FALTANDO'")
    LiveData<Integer> getCountIngredientesFaltando(String data);
    
    @Query("SELECT * FROM ingredientes WHERE dataCardapio BETWEEN :dataInicio AND :dataFim")
    LiveData<List<Ingrediente>> getIngredientesPorPeriodo(String dataInicio, String dataFim);
}
