package com.example.visualizadorapp.repository;

import android.app.Application;
import android.util.Log;
import androidx.lifecycle.LiveData;

import com.example.visualizadorapp.database.AppDatabase;
import com.example.visualizadorapp.database.MudancaCardapioDao;
import com.example.visualizadorapp.model.MudancaCardapio;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.List;

public class MudancaCardapioRepository {
    private MudancaCardapioDao mudancaDao;
    private DatabaseReference firebaseRef;
    private ValueEventListener firebaseListener;
    
    public MudancaCardapioRepository(Application application) {
        AppDatabase db = AppDatabase.getDatabase(application);
        mudancaDao = db.mudancaCardapioDao();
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
                .child(FirebaseConstants.NODE_MUDANCAS);
    }
    
    private void syncFromFirebase() {
        if (firebaseRef == null || firebaseListener != null) return;
        firebaseListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot dataSnapshot) {
                for (DataSnapshot snapshot : dataSnapshot.getChildren()) {
                    try {
                        MudancaCardapio mudanca = snapshot.getValue(MudancaCardapio.class);
                        if (mudanca != null) {
                            try {
                                mudanca.setId(Integer.parseInt(snapshot.getKey()));
                            } catch (NumberFormatException ignored) {}
                            AppDatabase.databaseWriteExecutor.execute(() -> mudancaDao.insert(mudanca));
                        }
                    } catch (Exception e) {
                        Log.e("MudancaRepo", "Ignorando registro antigo: " + e.getMessage());
                    }
                }
            }
            @Override public void onCancelled(DatabaseError error) {}
        };
        firebaseRef.addValueEventListener(firebaseListener);
    }
    
    public LiveData<List<MudancaCardapio>> getMudancasPorData(String data) {
        return mudancaDao.getMudancasPorData(data);
    }
    
    public LiveData<List<MudancaCardapio>> getMudancasNaoNotificadas() {
        return mudancaDao.getMudancasNaoNotificadas();
    }
    
    public LiveData<List<MudancaCardapio>> getMudancasPorPeriodo(String dataInicio, String dataFim) {
        return mudancaDao.getMudancasPorPeriodo(dataInicio, dataFim);
    }
    
    public LiveData<Integer> getCountMudancasPorData(String data) {
        return mudancaDao.getCountMudancasPorData(data);
    }
    
    public LiveData<List<MudancaCardapio>> getUltimasMudancas() {
        return mudancaDao.getUltimasMudancas();
    }
    
    public void marcarComoNotificado(int id) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            mudancaDao.marcarComoNotificado(id);
            executarComFirebase(ref -> ref.child(String.valueOf(id)).child("notificadoTurnos").setValue(true));
        });
    }
    
    public void insert(MudancaCardapio mudanca) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            if (mudanca.getId() == 0) {
                long id = mudancaDao.insert(mudanca);
                mudanca.setId((int) id);
                mudancaDao.update(mudanca);
            } else {
                mudancaDao.insert(mudanca);
            }
            executarComFirebase(ref -> ref.child(String.valueOf(mudanca.getId())).setValue(mudanca));
        });
    }
    
    public void update(MudancaCardapio mudanca) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            mudancaDao.update(mudanca);
            executarComFirebase(ref -> ref.child(String.valueOf(mudanca.getId())).setValue(mudanca));
        });
    }
    
    public void delete(MudancaCardapio mudanca) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            mudancaDao.delete(mudanca);
            executarComFirebase(ref -> ref.child(String.valueOf(mudanca.getId())).removeValue());
        });
    }
    
    public void deleteMudancasAntigas(String dataLimite) {
        AppDatabase.databaseWriteExecutor.execute(() -> mudancaDao.deleteMudancasAntigas(dataLimite));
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
