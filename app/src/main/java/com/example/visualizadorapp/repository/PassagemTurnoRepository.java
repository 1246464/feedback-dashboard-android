package com.example.visualizadorapp.repository;

import android.app.Application;
import android.util.Log;
import androidx.lifecycle.LiveData;

import com.example.visualizadorapp.database.AppDatabase;
import com.example.visualizadorapp.database.PassagemTurnoDao;
import com.example.visualizadorapp.model.PassagemTurno;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.List;

public class PassagemTurnoRepository {
    private PassagemTurnoDao passagemDao;
    private DatabaseReference firebaseRef;
    private ChildEventListener firebaseListener;
    
    public PassagemTurnoRepository(Application application) {
        AppDatabase db = AppDatabase.getDatabase(application);
        passagemDao = db.passagemTurnoDao();
        firebaseRef = criarRefEmpresa(EmpresaContext.EMPRESA_PADRAO_ID);
        EmpresaContext.carregarEmpresaIdUsuarioAtual(this::configurarEmpresa);
    }

    public void configurarEmpresa(String empresaId) {
        if (firebaseRef != null && firebaseListener != null) {
            firebaseRef.removeEventListener(firebaseListener);
        }
        firebaseRef = criarRefEmpresa(empresaId);
        syncFromFirebase();
    }

    private DatabaseReference criarRefEmpresa(String empresaId) {
        return FirebaseDatabase.getInstance(FirebaseConstants.DATABASE_URL)
                .getReference(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaId))
                .child(FirebaseConstants.NODE_PASSAGEM_TURNO);
    }
    
    private void syncFromFirebase() {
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
                    PassagemTurno p = snapshot.getValue(PassagemTurno.class);
                    if (p != null) {
                        p.setId(snapshot.getKey());
                        AppDatabase.databaseWriteExecutor.execute(() -> passagemDao.delete(p));
                    }
                } catch (Exception e) {
                    Log.e("PassagemRepo", "Erro ao remover: " + e.getMessage());
                }
            }

            @Override public void onChildMoved(DataSnapshot snapshot, String previousChildName) {}
            @Override public void onCancelled(DatabaseError error) {}
        };
        firebaseRef.addChildEventListener(firebaseListener);
    }

    private void salvarLocal(DataSnapshot snapshot) {
        try {
            // getValue() pode crashar se os tipos no JSON não baterem com a classe Java (ex: Long vs String)
            PassagemTurno p = snapshot.getValue(PassagemTurno.class);
            if (p != null) {
                p.setId(snapshot.getKey());
                AppDatabase.databaseWriteExecutor.execute(() -> passagemDao.insert(p));
            }
        } catch (Exception e) {
            Log.e("PassagemRepo", "Ignorando registro antigo/incompatível: " + snapshot.getKey());
        }
    }
    
    public LiveData<List<PassagemTurno>> getPassagensPorData(String data) {
        return passagemDao.getPassagensPorData(data);
    }
    
    public LiveData<List<PassagemTurno>> getPassagensPorDataETurno(String data, String turno) {
        return passagemDao.getPassagensPorDataETurno(data, turno);
    }
    
    public LiveData<List<PassagemTurno>> getPassagensNaoLidasPorTurno(String turno) {
        return passagemDao.getPassagensNaoLidasPorTurno(turno);
    }
    
    public LiveData<Integer> getCountPassagensNaoLidas(String turno) {
        return passagemDao.getCountPassagensNaoLidas(turno);
    }
    
    public LiveData<List<PassagemTurno>> getPassagensUrgentes() {
        return passagemDao.getPassagensUrgentes();
    }
    
    public LiveData<List<PassagemTurno>> getPassagensPorPeriodo(String dataInicio, String dataFim) {
        return passagemDao.getPassagensPorPeriodo(dataInicio, dataFim);
    }
    
    public void marcarComoLida(String id) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            passagemDao.marcarComoLida(id);
            firebaseRef.child(id).child("lida").setValue(true);
        });
    }
    
    public void marcarTodasComoLidas(String turno) {
        AppDatabase.databaseWriteExecutor.execute(() -> passagemDao.marcarTodasComoLidas(turno));
    }
    
    public void insert(PassagemTurno p) {
        if (p.getId() == null || p.getId().isEmpty()) {
            p.setId(java.util.UUID.randomUUID().toString());
        }
        AppDatabase.databaseWriteExecutor.execute(() -> {
            passagemDao.insert(p);
            firebaseRef.child(p.getId()).setValue(p);
        });
    }
    
    public void update(PassagemTurno p) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            passagemDao.update(p);
            firebaseRef.child(p.getId()).setValue(p);
        });
    }
    
    public void delete(PassagemTurno p) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            passagemDao.delete(p);
            firebaseRef.child(p.getId()).removeValue();
        });
    }
}
