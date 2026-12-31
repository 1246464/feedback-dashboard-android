package com.example.visualizadorapp.viewmodel;

import android.app.Application;
import com.google.android.gms.tasks.Task;
import java.math.BigDecimal;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.example.visualizadorapp.model.Ingrediente;
import com.example.visualizadorapp.repository.IngredienteRepository;

import java.util.List;

public class IngredienteViewModel extends AndroidViewModel {
    private IngredienteRepository repository;
    
    public IngredienteViewModel(@NonNull Application application) {
        super(application);
        repository = new IngredienteRepository(application);
    }

    public void configurarEmpresa(String empresaId) {
        repository.configurarEmpresa(empresaId);
    }
    
    // Observar ingredientes
    public LiveData<List<Ingrediente>> getIngredientesPorData(String data) {
        return repository.getIngredientesPorData(data);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientes() {
        return repository.getTodosIngredientes();
    }
    
    public LiveData<List<Ingrediente>> getIngredientesPorDataEStatus(String data, String status) {
        return repository.getIngredientesPorDataEStatus(data, status);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesPorStatus(String status) {
        return repository.getTodosIngredientesPorStatus(status);
    }
    
    public LiveData<List<Ingrediente>> getIngredientesPendentes(String data) {
        return repository.getIngredientesPendentes(data);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesPendentes() {
        return repository.getTodosIngredientesPendentes();
    }

    public LiveData<List<Ingrediente>> getIngredientesBaixoEstoque(String data) {
        return repository.getIngredientesBaixoEstoque(data);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesBaixoEstoque() {
        return repository.getTodosIngredientesBaixoEstoque();
    }

    public LiveData<List<Ingrediente>> getIngredientesVencidos(String data, String hoje) {
        return repository.getIngredientesVencidos(data, hoje);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesVencidos(String hoje) {
        return repository.getTodosIngredientesVencidos(hoje);
    }

    public LiveData<List<Ingrediente>> getIngredientesVencendo(String data, String hoje, String limite) {
        return repository.getIngredientesVencendo(data, hoje, limite);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesVencendo(String hoje, String limite) {
        return repository.getTodosIngredientesVencendo(hoje, limite);
    }
    
    public LiveData<Integer> getCountIngredientesFaltando(String data) {
        return repository.getCountIngredientesFaltando(data);
    }
    
    public LiveData<List<Ingrediente>> getIngredientesPorPeriodo(String dataInicio, String dataFim) {
        return repository.getIngredientesPorPeriodo(dataInicio, dataFim);
    }
    
    // Operações
    public Task<Void> inserirIngrediente(Ingrediente ingrediente) {
        return repository.insert(ingrediente);
    }
    
    public Task<Void> atualizarIngrediente(Ingrediente ingrediente) {
        return repository.update(ingrediente);
    }
    
    public Task<Void> deletarIngrediente(Ingrediente ingrediente) {
        return repository.delete(ingrediente);
    }
    
    public Task<Void> marcarStatus(Ingrediente ingrediente, String status, String responsavel) {
        return repository.updateStatus(ingrediente, status, responsavel);
    }

    public Task<Void> movimentar(Ingrediente item, String tipo, BigDecimal quantidade, String motivo, String responsavel) {
        return repository.move(item, tipo, quantidade, motivo, responsavel);
    }

    public void deleteIngredientesPorData(String data) {
        repository.deleteIngredientesPorData(data);
    }
}
