package com.example.visualizadorapp.repository;

import android.app.Application;
import android.util.Log;
import androidx.lifecycle.LiveData;

import com.example.visualizadorapp.database.AppDatabase;
import com.example.visualizadorapp.database.PassagemTurnoDao;
import com.example.visualizadorapp.model.PassagemTurno;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.ScopedCompanyCollection;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PassagemTurnoRepository {
    private PassagemTurnoDao passagemDao;
    private DatabaseReference firebaseRef;
    private ScopedCompanyCollection scopedCollection;
    
    public PassagemTurnoRepository(Application application) {
        AppDatabase db = AppDatabase.getDatabase(application);
        passagemDao = db.passagemTurnoDao();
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
        return FirebaseDatabase.getInstance()
                .getReference(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaId))
                .child(FirebaseConstants.NODE_PASSAGEM_TURNO);
    }
    
    private void syncFromFirebase() {
        if (firebaseRef == null || scopedCollection != null) return;
        String company = firebaseRef.getParent().getKey();
        scopedCollection = new ScopedCompanyCollection(firebaseRef, company, "passagemTurno", rows -> {
            passagemDao.deleteAll();
            for (DataSnapshot snapshot : rows) {
                try {
                    PassagemTurno item = snapshot.getValue(PassagemTurno.class);
                    if (item == null) continue;
                    item.setId(snapshot.getKey());
                    passagemDao.insert(item);
                } catch (RuntimeException error) {
                    android.util.Log.e("ScopedRepository", "Registro inválido: " + snapshot.getKey(), error);
                }
            }
        });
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
            executarComFirebase(ref -> ref.child(id).child("lida").setValue(true));
        });
    }
    
    public void marcarTodasComoLidas(String turno) {
        AppDatabase.databaseWriteExecutor.execute(() -> passagemDao.marcarTodasComoLidas(turno));
        executarComFirebase(ref -> ref.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                Map<String, Object> updates = new HashMap<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    String turnoRegistro = child.child("turnoDestino").getValue(String.class);
                    if (turnoRegistro == null) {
                        turnoRegistro = child.child("turno").getValue(String.class);
                    }
                    Boolean lida = child.child("lida").getValue(Boolean.class);
                    if (turno.equalsIgnoreCase(turnoRegistro == null ? "" : turnoRegistro)
                            && !Boolean.TRUE.equals(lida)) {
                        updates.put(child.getKey() + "/lida", true);
                    }
                }
                if (!updates.isEmpty()) ref.updateChildren(updates);
            }

            @Override
            public void onCancelled(DatabaseError error) {
                Log.e("PassagemRepo", "Erro ao marcar mensagens: " + error.getMessage());
            }
        }));
    }
    
    public Task<Void> insert(PassagemTurno passagem) {
        DatabaseReference destino = firebaseRef;
        if (destino == null) {
            return Tasks.forException(new IllegalStateException("Aguarde o carregamento da empresa."));
        }
        if (passagem.getId() == null || passagem.getId().isEmpty()) {
            passagem.setId(java.util.UUID.randomUUID().toString());
        }
        return ScopedCompanyCollection.requirePrimaryUnit("passagemTurno")
                .onSuccessTask(unit -> {
                    if (firebaseRef != destino) {
                        throw new SecurityException("A empresa foi alterada.");
                    }
                    if (passagem.getUnidadeId() == null || passagem.getUnidadeId().isEmpty()) {
                        passagem.setUnidadeId(unit);
                    }
                    return destino.child(passagem.getId()).setValue(passagem);
                });
    }

    public void update(PassagemTurno p) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            passagemDao.update(p);
            executarComFirebase(ref -> ref.child(p.getId()).setValue(p));
        });
    }
    
    public void delete(PassagemTurno p) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            passagemDao.delete(p);
            executarComFirebase(ref -> ref.child(p.getId()).removeValue());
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
