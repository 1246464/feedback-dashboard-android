package com.example.visualizadorapp.viewmodel;

import android.app.Application;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.visualizadorapp.model.Cardapio;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import java.util.HashMap;
import java.util.Map;

/**
 * ViewModel para AdminActivity.
 * Blindado contra erros de conversão de tipo do Firebase.
 */
public class AdminViewModel extends AndroidViewModel {

    private final MutableLiveData<Cardapio> cardapio          = new MutableLiveData<>();
    private final MutableLiveData<Integer> contadorOvos       = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> contadorPrato      = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> totalPedidos       = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> salvando           = new MutableLiveData<>(false);
    private final MutableLiveData<String> erro                = new MutableLiveData<>();
    private final MutableLiveData<String> sucesso             = new MutableLiveData<>();

    private DatabaseReference cardapioRef;
    private ValueEventListener cardapioListener;

    private DatabaseReference escolhasRef;
    private ValueEventListener escolhasListener;

    private final FirebaseDatabase db;
    private String dataHoje;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    public AdminViewModel(@NonNull Application application) {
        super(application);
        db = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/");
    }

    public void iniciarListeners(String data) {
        this.dataHoje = data;
        ouvirCardapio(data);
        ouvirEscolhas(data);
    }

    public void configurarEmpresa(String empresaId) {
        empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
        if (dataHoje != null) {
            iniciarListeners(dataHoje);
        }
    }

    private void ouvirCardapio(String data) {
        if (cardapioRef != null && cardapioListener != null) {
            cardapioRef.removeEventListener(cardapioListener);
        }
        cardapioRef = empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(data);
        cardapioListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    cardapio.setValue(null);
                    return;
                }
                
                DataSnapshot fonte = snapshot.child("tarde").exists() ? snapshot.child("tarde") : snapshot;

                Cardapio c = new Cardapio();
                c.setData(data);
                c.setPratoPrincipal(safeString(fonte.child("pratoPrincipal")));
                c.setGuarnicao(safeString(fonte.child("guarnicao")));
                c.setAcompanhamento(safeString(fonte.child("acompanhamento")));
                c.setSalada(safeString(fonte.child("salada")));
                c.setSobremesa(safeString(fonte.child("sobremesa")));
                cardapio.setValue(c);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) { Log.e("AdminViewModel", error.getMessage()); }
        };
        cardapioRef.addValueEventListener(cardapioListener);
    }

    private void ouvirEscolhas(String data) {
        if (escolhasRef != null && escolhasListener != null) {
            escolhasRef.removeEventListener(escolhasListener);
        }
        escolhasRef = empresaNode(FirebaseConstants.NODE_ESCOLHAS).child(data);
        escolhasListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int ovos = 0;
                int prato = 0;
                for (DataSnapshot userSnapshot : snapshot.getChildren()) {
                    String escolha = safeString(userSnapshot.child("escolha"));
                    if ("Ovo".equalsIgnoreCase(escolha)) {
                        ovos++;
                    } else if ("Prato principal".equalsIgnoreCase(escolha)) {
                        prato++;
                    }
                }
                contadorOvos.setValue(ovos);
                contadorPrato.setValue(prato);
                totalPedidos.setValue(ovos + prato);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) { Log.e("AdminViewModel", error.getMessage()); }
        };
        escolhasRef.addValueEventListener(escolhasListener);
    }

    /**
     * Helper para ler strings do Firebase com segurança, 
     * evitando crash de "Long to String".
     */
    private String safeString(DataSnapshot snap) {
        Object v = snap.getValue();
        return v == null ? "" : String.valueOf(v);
    }

    public void salvarCardapio(String data, String pratoPrincipal, String guarnicao,
                               String acompanhamento, String salada, String sobremesa) {
        salvando.setValue(true);
        Map<String, Object> cardapioData = new HashMap<>();
        cardapioData.put("pratoPrincipal", pratoPrincipal);
        cardapioData.put("guarnicao", guarnicao);
        cardapioData.put("acompanhamento", acompanhamento);
        cardapioData.put("salada", salada);
        cardapioData.put("sobremesa", sobremesa);
        cardapioData.put("timestamp", System.currentTimeMillis());

        empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(data).child("tarde")
          .setValue(cardapioData)
          .addOnSuccessListener(aVoid -> {
              salvando.setValue(false);
              sucesso.setValue("✅ Cardápio salvo com sucesso!");
          })
          .addOnFailureListener(e -> {
              salvando.setValue(false);
              erro.setValue("Erro ao salvar: " + e.getMessage());
          });
    }

    public void limparEscolhas(String data) {
        empresaNode(FirebaseConstants.NODE_ESCOLHAS).child(data).removeValue()
          .addOnSuccessListener(aVoid -> sucesso.setValue("Pedidos de hoje zerados!"))
          .addOnFailureListener(e -> erro.setValue("Erro ao limpar pedidos: " + e.getMessage()));
    }

    private DatabaseReference empresaNode(String node) {
        return db.getReference(FirebaseConstants.NODE_EMPRESAS)
                .child(empresaIdAtual)
                .child(node);
    }

    public LiveData<Cardapio> getCardapio()         { return cardapio; }
    public LiveData<Integer> getContadorOvos()      { return contadorOvos; }
    public LiveData<Integer> getContadorPrato()     { return contadorPrato; }
    public LiveData<Integer> getTotalPedidos()      { return totalPedidos; }
    public LiveData<Boolean> getSalvando()          { return salvando; }
    public LiveData<String> getErro()               { return erro; }
    public LiveData<String> getSucesso()            { return sucesso; }

    @Override
    protected void onCleared() {
        super.onCleared();
        if (cardapioRef != null && cardapioListener != null) cardapioRef.removeEventListener(cardapioListener);
        if (escolhasRef != null && escolhasListener != null) escolhasRef.removeEventListener(escolhasListener);
    }
}
