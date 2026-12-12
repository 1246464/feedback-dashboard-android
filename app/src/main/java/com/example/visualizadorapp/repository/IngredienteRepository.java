package com.example.visualizadorapp.repository;

import android.app.Application;
import androidx.lifecycle.LiveData;

import com.example.visualizadorapp.database.AppDatabase;
import com.example.visualizadorapp.database.IngredienteDao;
import com.example.visualizadorapp.model.Ingrediente;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.List;

public class IngredienteRepository {
    private IngredienteDao ingredienteDao;
    private DatabaseReference firebaseRef;
    private com.example.visualizadorapp.utils.ScopedCompanyCollection scopedCollection;
    
    public IngredienteRepository(Application application) {
        AppDatabase db = AppDatabase.getDatabase(application);
        ingredienteDao = db.ingredienteDao();
        firebaseRef = null;
        EmpresaContext.carregarEmpresaIdUsuarioAtualEstrito(this::configurarEmpresa);
    }

    public void configurarEmpresa(String empresaId) {
        if (scopedCollection != null) scopedCollection.close();
        scopedCollection = null;
        if (empresaId == null || empresaId.trim().isEmpty()) {
            firebaseRef = null;
            return;
        }
        firebaseRef = criarRefEmpresa(empresaId);
        syncFromFirebase();
    }

    private DatabaseReference criarRefEmpresa(String empresaId) {
        return FirebaseDatabase.getInstance(FirebaseConstants.DATABASE_URL)
                .getReference(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaId))
                .child(FirebaseConstants.NODE_INGREDIENTES);
    }
    
    // Sincronizar do Firebase para Room
    private void syncFromFirebase() {
        if (firebaseRef == null || scopedCollection != null) return;
        String company = firebaseRef.getParent().getKey();
        scopedCollection = new com.example.visualizadorapp.utils.ScopedCompanyCollection(firebaseRef, company, "estoque", rows -> {
            ingredienteDao.deleteAll();
            for (DataSnapshot snapshot : rows) {
                try {
                    Ingrediente item = snapshot.getValue(Ingrediente.class);
                    if (item == null) continue;
                    int id = resolverIdIngrediente(snapshot, item);
                    if (id > 0) item.setId(id);
                    ingredienteDao.insert(item);
                } catch (RuntimeException error) {
                    android.util.Log.e("ScopedRepository", "Registro inválido: " + snapshot.getKey(), error);
                }
            }
        });
    }

    private int resolverIdIngrediente(DataSnapshot snapshot, Ingrediente ingrediente) {
        if (ingrediente.getId() > 0) return ingrediente.getId();
        try {
            return Integer.parseInt(snapshot.getKey());
        } catch (Exception ignored) {
            String chave = snapshot.getKey() != null ? snapshot.getKey() : ingrediente.getNomeIngrediente();
            return Math.abs(chave.hashCode());
        }
    }
    
    // Operações locais
    public LiveData<List<Ingrediente>> getIngredientesPorData(String data) {
        return ingredienteDao.getIngredientesPorData(data);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientes() {
        return ingredienteDao.getTodosIngredientes();
    }
    
    public LiveData<List<Ingrediente>> getIngredientesPorDataEStatus(String data, String status) {
        return ingredienteDao.getIngredientesPorDataEStatus(data, status);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesPorStatus(String status) {
        return ingredienteDao.getTodosIngredientesPorStatus(status);
    }
    
    public LiveData<List<Ingrediente>> getIngredientesPendentes(String data) {
        return ingredienteDao.getIngredientesPendentes(data);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesPendentes() {
        return ingredienteDao.getTodosIngredientesPendentes();
    }

    public LiveData<List<Ingrediente>> getIngredientesBaixoEstoque(String data) {
        return ingredienteDao.getIngredientesBaixoEstoque(data);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesBaixoEstoque() {
        return ingredienteDao.getTodosIngredientesBaixoEstoque();
    }

    public LiveData<List<Ingrediente>> getIngredientesVencidos(String data, String hoje) {
        return ingredienteDao.getIngredientesVencidos(data, hoje);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesVencidos(String hoje) {
        return ingredienteDao.getTodosIngredientesVencidos(hoje);
    }

    public LiveData<List<Ingrediente>> getIngredientesVencendo(String data, String hoje, String limite) {
        return ingredienteDao.getIngredientesVencendo(data, hoje, limite);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesVencendo(String hoje, String limite) {
        return ingredienteDao.getTodosIngredientesVencendo(hoje, limite);
    }
    
    public LiveData<Integer> getCountIngredientesFaltando(String data) {
        return ingredienteDao.getCountIngredientesFaltando(data);
    }
    
    public LiveData<List<Ingrediente>> getIngredientesPorPeriodo(String dataInicio, String dataFim) {
        return ingredienteDao.getIngredientesPorPeriodo(dataInicio, dataFim);
    }
    
    // Inserir com sincronia Firebase
    public void insert(Ingrediente ingrediente) {
        com.example.visualizadorapp.utils.ScopedCompanyCollection.requirePrimaryUnit("estoque")
                .addOnSuccessListener(unit -> AppDatabase.databaseWriteExecutor.execute(() -> {
            if (ingrediente.getUnidadeId() == null || ingrediente.getUnidadeId().isEmpty()) {
                ingrediente.setUnidadeId(unit);
            }
            long id = ingredienteDao.insert(ingrediente);
            if (ingrediente.getId() == 0 && id > 0) {
                ingrediente.setId((int) id);
                ingredienteDao.update(ingrediente);
            }
            executarComFirebase(ref -> ref.child(String.valueOf(ingrediente.getId())).setValue(ingrediente));
        })).addOnFailureListener(error -> android.util.Log.e("ScopedRepository", "Não foi possível validar o cadastro na unidade", error));
    }
    
    // Atualizar com sincronia Firebase
    public void update(Ingrediente ingrediente) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            ingredienteDao.update(ingrediente);
            executarComFirebase(ref -> ref.child(String.valueOf(ingrediente.getId())).setValue(ingrediente));
        });
    }
    
    // Deletar com sincronia Firebase
    public void delete(Ingrediente ingrediente) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            ingredienteDao.delete(ingrediente);
            executarComFirebase(ref -> ref.child(String.valueOf(ingrediente.getId())).removeValue());
        });
    }
    
    public void deleteIngredientesPorData(String data) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            ingredienteDao.deleteIngredientesPorData(data);
        });
    }

    private void executarComFirebase(RefAction action) {
        DatabaseReference refAtual = firebaseRef;
        if (refAtual != null) {
            action.execute(refAtual);
            return;
        }
        EmpresaContext.carregarEmpresaIdUsuarioAtualEstrito(empresaId -> {
            if (empresaId == null || empresaId.trim().isEmpty()) return;
            configurarEmpresa(empresaId);
            DatabaseReference refCarregada = firebaseRef;
            if (refCarregada != null) action.execute(refCarregada);
        });
    }

    private interface RefAction {
        void execute(DatabaseReference ref);
    }
}
