package com.example.visualizadorapp.repository;

import android.app.Application;
import android.util.Log;
import androidx.lifecycle.LiveData;

import com.example.visualizadorapp.database.AppDatabase;
import com.example.visualizadorapp.database.TarefaPreparoDao;
import com.example.visualizadorapp.model.TarefaPreparo;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.List;

public class TarefaPreparoRepository {
    private TarefaPreparoDao tarefaDao;
    private DatabaseReference firebaseRef;
    private ChildEventListener firebaseListener;
    
    public TarefaPreparoRepository(Application application) {
        AppDatabase db = AppDatabase.getDatabase(application);
        tarefaDao = db.tarefaPreparoDao();
        firebaseRef = null;
        EmpresaContext.carregarEmpresaIdUsuarioAtualEstrito(this::configurarEmpresa);
    }

    public void configurarEmpresa(String empresaId) {
        if (firebaseRef != null && firebaseListener != null) {
            firebaseRef.removeEventListener(firebaseListener);
        }
        firebaseListener = null;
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
                .child(FirebaseConstants.NODE_TAREFAS);
    }
    
    private void syncFromFirebase() {
        if (firebaseRef == null || firebaseListener != null) return;
        firebaseListener = new ChildEventListener() {
            @Override
            public void onChildAdded(DataSnapshot snapshot, String previousChildName) {
                salvarLocal(snapshot);
            }

            @Override
            public void onChildChanged(DataSnapshot snapshot, String previousChildName) {
                salvarLocal(snapshot);
            }

            @Override
            public void onChildRemoved(DataSnapshot snapshot) {
                try {
                    TarefaPreparo tarefa = snapshot.getValue(TarefaPreparo.class);
                    if (tarefa != null) {
                        tarefa.setId(snapshot.getKey());
                        AppDatabase.databaseWriteExecutor.execute(() -> tarefaDao.delete(tarefa));
                    }
                } catch (Exception e) {
                    Log.e("Repository", "Erro ao remover: " + e.getMessage());
                }
            }

            @Override public void onChildMoved(DataSnapshot snapshot, String previousChildName) {}
            @Override public void onCancelled(DatabaseError error) {}
        };
        firebaseRef.addChildEventListener(firebaseListener);
    }

    private void salvarLocal(DataSnapshot snapshot) {
        try {
            // Se o getValue falhar por causa de tipos antigos, o try/catch impede o crash
            TarefaPreparo tarefa = snapshot.getValue(TarefaPreparo.class);
            if (tarefa != null) {
                // Forçamos o ID a ser a chave do Firebase (sempre String)
                tarefa.setId(snapshot.getKey()); 
                AppDatabase.databaseWriteExecutor.execute(() -> tarefaDao.insert(tarefa));
            }
        } catch (Exception e) {
            Log.e("Repository", "Ignorando tarefa antiga incompatível: " + snapshot.getKey());
            // Opcional: Deletar a tarefa antiga do Firebase para limpar o banco
            // snapshot.getRef().removeValue();
        }
    }
    
    public LiveData<List<TarefaPreparo>> getTarefasPorData(String data) {
        return tarefaDao.getTarefasPorData(data);
    }
    
    public LiveData<List<TarefaPreparo>> getTarefasPorDataEStatus(String data, String status) {
        return tarefaDao.getTarefasPorDataEStatus(data, status);
    }
    
    public LiveData<List<TarefaPreparo>> getTarefasPorDataETurno(String data, String turno) {
        return tarefaDao.getTarefasPorDataETurno(data, turno);
    }
    
    public LiveData<List<TarefaPreparo>> getTarefasPendentes() {
        return tarefaDao.getTarefasPendentes();
    }
    
    public LiveData<Integer> getCountTarefasPendentes(String data) {
        return tarefaDao.getCountTarefasPendentes(data);
    }
    
    public LiveData<Integer> getCountTarefasConcluidas(String data) {
        return tarefaDao.getCountTarefasConcluidas(data);
    }

    public LiveData<List<TarefaPreparo>> getTarefasPorResponsavel(String nomeResponsavel) {
        return tarefaDao.getTarefasPorResponsavel(nomeResponsavel);
    }
    
    public void insert(TarefaPreparo tarefa) {
        if (tarefa.getId() == null || tarefa.getId().isEmpty()) {
            tarefa.setId(java.util.UUID.randomUUID().toString());
        }
        AppDatabase.databaseWriteExecutor.execute(() -> {
            tarefaDao.insert(tarefa);
            executarComFirebase(ref -> ref.child(tarefa.getId()).setValue(tarefa));
        });
    }
    
    public void update(TarefaPreparo tarefa) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            tarefaDao.update(tarefa);
            executarComFirebase(ref -> ref.child(tarefa.getId()).setValue(tarefa));
        });
    }
    
    public void delete(TarefaPreparo tarefa) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            tarefaDao.delete(tarefa);
            executarComFirebase(ref -> ref.child(tarefa.getId()).removeValue());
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
