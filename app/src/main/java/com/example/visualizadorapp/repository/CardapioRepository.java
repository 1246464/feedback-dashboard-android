package com.example.visualizadorapp.repository;

import android.app.Application;
import androidx.lifecycle.LiveData;
import com.example.visualizadorapp.database.AppDatabase;
import com.example.visualizadorapp.database.CardapioDao;
import com.example.visualizadorapp.model.Cardapio;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.*;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CardapioRepository {
    private CardapioDao cardapioDao;
    private DatabaseReference firebaseRef;
    private ValueEventListener firebaseListener;
    private ExecutorService executorService;
    
    public CardapioRepository(Application application) {
        AppDatabase database = AppDatabase.getDatabase(application);
        cardapioDao = database.cardapioDao();
        firebaseRef = criarRefEmpresa(EmpresaContext.EMPRESA_PADRAO_ID);
        executorService = Executors.newSingleThreadExecutor();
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
                .child(FirebaseConstants.NODE_CARDAPIOS);
    }
    
    // LiveData operations
    public LiveData<List<Cardapio>> getAllCardapios() {
        syncFromFirebase();
        return cardapioDao.getAllCardapios();
    }
    
    public LiveData<Cardapio> getCardapioByData(String data) {
        // Sincronizar do Firebase com timeout
        syncCardapioFromFirebaseWithTimeout(data, 3000); // 3 segundos de timeout
        return cardapioDao.getCardapioByData(data);
    }
    
    /**
     * Sincroniza um cardápio do Firebase com timeout.
     * Se não encontrar em 3s, continua mesmo assim (pode sincronizar depois).
     */
    private void syncCardapioFromFirebaseWithTimeout(String data, long timeoutMs) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            long startTime = System.currentTimeMillis();
            
            firebaseRef.child(data).addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(DataSnapshot snapshot) {
                    if (snapshot.exists()) {
                        try {
                            // Firebase structure: cardapios/{data}/tarde/{fields}
                            DataSnapshot fonte = snapshot.hasChild("tarde")
                                    ? snapshot.child("tarde") : snapshot;
                            Cardapio cardapio = new Cardapio();
                            cardapio.setData(data);
                            cardapio.setPratoPrincipal(safeString(fonte, "pratoPrincipal"));
                            cardapio.setGuarnicao(safeString(fonte, "guarnicao"));
                            cardapio.setAcompanhamento(safeString(fonte, "acompanhamento"));
                            cardapio.setSalada(safeString(fonte, "salada"));
                            cardapio.setSobremesa(safeString(fonte, "sobremesa"));
                            if (cardapio.getPratoPrincipal() != null && !cardapio.getPratoPrincipal().isEmpty()) {
                                cardapioDao.insert(cardapio);
                                android.util.Log.d("CardapioRepository",
                                    "Cardápio " + data + " sincronizado em " +
                                    (System.currentTimeMillis() - startTime) + "ms");
                            }
                        } catch (Exception e) {
                            android.util.Log.e("CardapioRepository", 
                                "Erro ao processar cardápio " + data + ": " + e.getMessage(), e);
                        }
                    } else {
                        android.util.Log.d("CardapioRepository", 
                            "Nenhum cardápio encontrado no Firebase para: " + data);
                    }
                }
                
                @Override
                public void onCancelled(DatabaseError error) {
                    android.util.Log.e("CardapioRepository", 
                        "Erro ao sincronizar cardápio " + data + ": " + error.getMessage());
                }
            });
        });
    }
    
    public LiveData<List<Cardapio>> getFavoritos() {
        return cardapioDao.getFavoritos();
    }
    
    public LiveData<List<Cardapio>> searchCardapios(String query) {
        return cardapioDao.searchCardapios(query);
    }
    
    public LiveData<List<Cardapio>> getCardapiosByPeriodo(String dataInicio, String dataFim) {
        return cardapioDao.getCardapiosByPeriodo(dataInicio, dataFim);
    }
    
    // Insert/Update/Delete operations
    public void insert(Cardapio cardapio) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            cardapioDao.insert(cardapio);
            // Sync to Firebase
            firebaseRef.child(cardapio.getData()).setValue(cardapio);
        });
    }
    
    public void update(Cardapio cardapio) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            cardapioDao.update(cardapio);
            // Sync to Firebase
            firebaseRef.child(cardapio.getData()).setValue(cardapio);
        });
    }
    
    public void delete(Cardapio cardapio) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            cardapioDao.delete(cardapio);
            // Delete from Firebase
            firebaseRef.child(cardapio.getData()).removeValue();
        });
    }
    
    public void updateFavorito(String data, boolean isFavorito) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            cardapioDao.updateFavorito(data, isFavorito);
        });
    }
    
    // Sync operations
    public void syncFromFirebase() {
        firebaseListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                AppDatabase.databaseWriteExecutor.execute(() -> {
                    for (DataSnapshot child : snapshot.getChildren()) {
                        // Firebase structure: cardapios/{data}/tarde/{fields}
                        DataSnapshot fonte = child.hasChild("tarde")
                                ? child.child("tarde") : child;
                        Cardapio cardapio = new Cardapio();
                        cardapio.setData(child.getKey());
                        cardapio.setPratoPrincipal(safeString(fonte, "pratoPrincipal"));
                        cardapio.setGuarnicao(safeString(fonte, "guarnicao"));
                        cardapio.setAcompanhamento(safeString(fonte, "acompanhamento"));
                        cardapio.setSalada(safeString(fonte, "salada"));
                        cardapio.setSobremesa(safeString(fonte, "sobremesa"));
                        if (cardapio.getPratoPrincipal() != null
                                && !cardapio.getPratoPrincipal().isEmpty()
                                && cardapio.getData() != null) {
                            cardapioDao.insert(cardapio);
                        }
                    }
                });
            }
            
            @Override
            public void onCancelled(DatabaseError error) {
                // Handle error
            }
        };
        firebaseRef.addValueEventListener(firebaseListener);
    }
    
    private void syncCardapioFromFirebase(String data) {
        firebaseRef.child(data).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    AppDatabase.databaseWriteExecutor.execute(() -> {
                        // Firebase structure: cardapios/{data}/tarde/{fields}
                        DataSnapshot fonte = snapshot.hasChild("tarde")
                                ? snapshot.child("tarde") : snapshot;
                        Cardapio cardapio = new Cardapio();
                        cardapio.setData(data);
                        cardapio.setPratoPrincipal(safeString(fonte, "pratoPrincipal"));
                        cardapio.setGuarnicao(safeString(fonte, "guarnicao"));
                        cardapio.setAcompanhamento(safeString(fonte, "acompanhamento"));
                        cardapio.setSalada(safeString(fonte, "salada"));
                        cardapio.setSobremesa(safeString(fonte, "sobremesa"));
                        if (cardapio.getPratoPrincipal() != null && !cardapio.getPratoPrincipal().isEmpty()) {
                            cardapioDao.insert(cardapio);
                        }
                    });
                }
            }
            
            @Override
            public void onCancelled(DatabaseError error) {
                // Handle error
            }
        });
    }
    
    public void deleteOlderThan(String data) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            cardapioDao.deleteOlderThan(data);
        });
    }

    private static String safeString(DataSnapshot parent, String key) {
        Object v = parent.child(key).getValue();
        return v == null ? null : String.valueOf(v);
    }
}
