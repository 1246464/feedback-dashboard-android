package com.example.visualizadorapp.repository;

import android.app.Application;
import androidx.lifecycle.LiveData;
import com.example.visualizadorapp.database.AppDatabase;
import com.example.visualizadorapp.database.ReservaDao;
import com.example.visualizadorapp.model.Reserva;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.*;
import java.util.List;

public class ReservaRepository {
    private ReservaDao reservaDao;
    private DatabaseReference firebaseRef;
    private ValueEventListener firebaseListener;
    
    public ReservaRepository(Application application) {
        AppDatabase database = AppDatabase.getDatabase(application);
        reservaDao = database.reservaDao();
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
                .child(FirebaseConstants.NODE_RESERVAS);
    }
    
    // LiveData operations
    public LiveData<List<Reserva>> getAllReservas() {
        return reservaDao.getAllReservas();
    }
    
    public LiveData<List<Reserva>> getReservasByUser(String userId) {
        return reservaDao.getReservasByUser(userId);
    }
    
    public LiveData<List<Reserva>> getReservasByData(String data) {
        return reservaDao.getReservasByData(data);
    }
    
    public LiveData<Reserva> getReservaAtiva(String data, String userId) {
        return reservaDao.getReservaAtiva(data, userId);
    }
    
    public LiveData<List<Reserva>> getReservasByStatus(String status) {
        return reservaDao.getReservasByStatus(status);
    }
    
    public LiveData<Integer> getCountReservasAtivasByData(String data) {
        return reservaDao.getCountReservasAtivasByData(data);
    }
    
    // Insert/Update/Delete operations
    public void insert(Reserva reserva, OnSuccessListener listener) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            try {
                // 1. Salva no banco local (Room) primeiro
                long id = reservaDao.insert(reserva);
                reserva.setId((int) id);

                // 2. Salva no Firebase usando o caminho correto: reservas/DATA/ID
                // O "reserva.getData()" deve retornar algo como "2026-05-08"
                if (reserva.getData() != null) {
                    executarComFirebase(ref -> ref.child(reserva.getData())
                            .child(String.valueOf(id))
                            .setValue(reserva)
                            .addOnSuccessListener(aVoid -> {
                                if (listener != null) listener.onSuccess();
                            })
                            .addOnFailureListener(e -> {
                                android.util.Log.e("FirebaseError", "Erro ao sincronizar reserva: " + e.getMessage());
                            }));
                } else {
                    android.util.Log.e("ReservaRepository", "Data da reserva é nula");
                    if (listener != null) listener.onSuccess();
                }
            } catch (Exception e) {
                android.util.Log.e("ReservaRepository", "Erro ao inserir reserva: " + e.getMessage(), e);
            }
        });
    }
    
    public void update(Reserva reserva) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            try {
                reservaDao.update(reserva);
                // Sync to Firebase com caminho correto
                if (reserva.getData() != null) {
                    executarComFirebase(ref -> ref.child(reserva.getData())
                            .child(String.valueOf(reserva.getId()))
                            .setValue(reserva)
                            .addOnFailureListener(e -> {
                                android.util.Log.e("FirebaseError", "Erro ao atualizar reserva: " + e.getMessage());
                            }));
                }
            } catch (Exception e) {
                android.util.Log.e("ReservaRepository", "Erro ao atualizar reserva: " + e.getMessage(), e);
            }
        });
    }
    
    public void delete(Reserva reserva) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            try {
                reservaDao.delete(reserva);
                // Delete from Firebase com caminho correto
                if (reserva.getData() != null) {
                    executarComFirebase(ref -> ref.child(reserva.getData())
                            .child(String.valueOf(reserva.getId()))
                            .removeValue()
                            .addOnFailureListener(e -> {
                                android.util.Log.e("FirebaseError", "Erro ao deletar reserva: " + e.getMessage());
                            }));
                }
            } catch (Exception e) {
                android.util.Log.e("ReservaRepository", "Erro ao deletar reserva: " + e.getMessage(), e);
            }
        });
    }
    
    public void updateStatus(int id, String status) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            try {
                Reserva reserva = reservaDao.getReservaByIdSync(id);
                reservaDao.updateStatus(id, status);
                if (reserva != null && reserva.getData() != null) {
                    executarComFirebase(ref -> ref.child(reserva.getData())
                            .child(String.valueOf(id))
                            .child("statusReserva")
                            .setValue(status)
                            .addOnFailureListener(e -> android.util.Log.e(
                                    "FirebaseError",
                                    "Erro ao atualizar status da reserva: " + e.getMessage())));
                }
            } catch (Exception e) {
                android.util.Log.e("ReservaRepository", "Erro ao atualizar status: " + e.getMessage(), e);
            }
        });
    }
    
    // Sync operations
    private void syncFromFirebase() {
        if (firebaseRef == null || firebaseListener != null) return;
        firebaseListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                AppDatabase.databaseWriteExecutor.execute(() -> {
                    try {
                        reservaDao.deleteAll();
                        // Firebase structure: reservas/{data}/{id}/{fields}
                        for (DataSnapshot dateSnap : snapshot.getChildren()) {
                            for (DataSnapshot reservaSnap : dateSnap.getChildren()) {
                                try {
                                    if (reservaSnap.getValue() instanceof java.util.List) {
                                        android.util.Log.w("ReservaRepository",
                                            "Ignorando reserva com formato incorreto: " + reservaSnap.getKey());
                                        continue;
                                    }
                                    Reserva reserva = reservaSnap.getValue(Reserva.class);
                                    if (reserva != null && reserva.getUserId() != null &&
                                        reserva.getData() != null) {
                                        reservaDao.insert(reserva);
                                    } else {
                                        android.util.Log.w("ReservaRepository",
                                            "Ignorando reserva inválida do Firebase: " + reservaSnap.getKey());
                                    }
                                } catch (Exception e) {
                                    android.util.Log.e("ReservaRepository",
                                        "Erro ao processar reserva do Firebase: " + e.getMessage(), e);
                                }
                            }
                        }
                    } catch (Exception e) {
                        android.util.Log.e("ReservaRepository", 
                            "Erro geral ao sincronizar do Firebase: " + e.getMessage(), e);
                    }
                });
            }
            
            @Override
            public void onCancelled(DatabaseError error) {
                android.util.Log.e("ReservaRepository", 
                    "Erro ao sincronizar Firebase: " + error.getMessage());
            }
        };
        firebaseRef.addValueEventListener(firebaseListener);
    }
    
    public void deleteOlderThan(String data) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            reservaDao.deleteOlderThan(data);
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
    
    public interface OnSuccessListener {
        void onSuccess();
    }
}
