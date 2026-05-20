package com.example.visualizadorapp.viewmodel;

import android.app.Application;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.visualizadorapp.model.Cardapio;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import java.util.HashMap;
import java.util.Map;

/**
 * ViewModel para AdminActivity.
 *
 * Responsabilidades:
 * - Ouvir o cardápio do dia em tempo real (nova estrutura /tarde com fallback plano)
 * - Ouvir as escolhas (votos) do dia e calcular contadores
 * - Expõe tudo via LiveData — a Activity apenas observa e atualiza as Views
 *
 * Os listeners Firebase ficam vivos durante toda a sessão admin
 * (não é destruído em rotações). onCleared() os remove.
 */
public class AdminViewModel extends AndroidViewModel {

    /** Dados do cardápio atualmente cadastrado para hoje. */
    private final MutableLiveData<Cardapio> cardapio          = new MutableLiveData<>();

    /** Contagem de votos para "Ovo". */
    private final MutableLiveData<Integer> contadorOvos       = new MutableLiveData<>(0);

    /** Contagem de votos para "Prato principal". */
    private final MutableLiveData<Integer> contadorPrato      = new MutableLiveData<>(0);

    /** Total de pedidos (ovos + prato principal). */
    private final MutableLiveData<Integer> totalPedidos       = new MutableLiveData<>(0);

    /** Sinalizador de progresso ao salvar cardápio. */
    private final MutableLiveData<Boolean> salvando           = new MutableLiveData<>(false);

    /** Erros de operação (exibir via Toast/Snackbar). */
    private final MutableLiveData<String> erro                = new MutableLiveData<>();

    /** Confirmação de sucesso ao salvar. */
    private final MutableLiveData<String> sucesso             = new MutableLiveData<>();

    // Listeners Firebase (removidos em onCleared)
    private DatabaseReference cardapioRef;
    private ValueEventListener cardapioListener;

    private DatabaseReference escolhasRef;
    private ValueEventListener escolhasListener;

    private final FirebaseDatabase db;
    private String dataHoje;

    public AdminViewModel(@NonNull Application application) {
        super(application);
        db = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/");
    }

    // -----------------------------------------------------------------------
    // Inicialização (deve ser chamada uma vez em onCreate)
    // -----------------------------------------------------------------------

    /**
     * Inicia os listeners para o dia informado.
     * Seguro chamar múltiplas vezes — cancela listeners anteriores.
     */
    public void iniciarListeners(String data) {
        this.dataHoje = data;
        ouvirCardapio(data);
        ouvirEscolhas(data);
    }

    // -----------------------------------------------------------------------
    // Cardápio
    // -----------------------------------------------------------------------

    private void ouvirCardapio(String data) {
        if (cardapioRef != null && cardapioListener != null) {
            cardapioRef.removeEventListener(cardapioListener);
        }
        cardapioRef = db.getReference("cardapios").child(data);
        cardapioListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    cardapio.setValue(null);
                    return;
                }
                // Nova estrutura: /cardapios/{data}/tarde
                DataSnapshot fonte = snapshot.child("tarde").exists()
                        ? snapshot.child("tarde") : snapshot;

                Cardapio c = new Cardapio();
                c.setData(data);
                c.setPratoPrincipal(fonte.child("pratoPrincipal").getValue(String.class));
                c.setGuarnicao(fonte.child("guarnicao").getValue(String.class));
                c.setAcompanhamento(fonte.child("acompanhamento").getValue(String.class));
                c.setSalada(fonte.child("salada").getValue(String.class));
                c.setSobremesa(fonte.child("sobremesa").getValue(String.class));
                cardapio.setValue(c);
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e("AdminViewModel", "Erro ao ler cardápio: " + error.getMessage());
            }
        };
        cardapioRef.addValueEventListener(cardapioListener);
    }

    // -----------------------------------------------------------------------
    // Escolhas (votos)
    // -----------------------------------------------------------------------

    private void ouvirEscolhas(String data) {
        if (escolhasRef != null && escolhasListener != null) {
            escolhasRef.removeEventListener(escolhasListener);
        }
        escolhasRef = db.getReference("escolhas").child(data);
        escolhasListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int ovos = 0;
                int prato = 0;
                for (DataSnapshot userSnapshot : snapshot.getChildren()) {
                    String escolha = userSnapshot.child("escolha").getValue(String.class);
                    if ("Ovo".equals(escolha)) {
                        ovos++;
                    } else if ("Prato principal".equals(escolha)) {
                        prato++;
                    }
                }
                contadorOvos.setValue(ovos);
                contadorPrato.setValue(prato);
                totalPedidos.setValue(ovos + prato);
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e("AdminViewModel", "Erro ao ler escolhas: " + error.getMessage());
            }
        };
        escolhasRef.addValueEventListener(escolhasListener);
    }

    // -----------------------------------------------------------------------
    // Salvar cardápio
    // -----------------------------------------------------------------------

    /**
     * Salva o cardápio no Firebase no nó /cardapios/{data}/tarde/.
     * Emite sucesso ou erro via LiveData.
     */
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

        db.getReference("cardapios").child(data).child("tarde")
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

    /**
     * Remove as escolhas (pedidos) do dia informado.
     */
    public void limparEscolhas(String data) {
        db.getReference("escolhas").child(data).removeValue()
          .addOnSuccessListener(aVoid -> sucesso.setValue("Pedidos de hoje zerados!"))
          .addOnFailureListener(e -> erro.setValue("Erro ao limpar pedidos: " + e.getMessage()));
    }

    // -----------------------------------------------------------------------
    // Getters
    // -----------------------------------------------------------------------

    public LiveData<Cardapio> getCardapio()         { return cardapio; }
    public LiveData<Integer> getContadorOvos()      { return contadorOvos; }
    public LiveData<Integer> getContadorPrato()     { return contadorPrato; }
    public LiveData<Integer> getTotalPedidos()      { return totalPedidos; }
    public LiveData<Boolean> getSalvando()          { return salvando; }
    public LiveData<String> getErro()               { return erro; }
    public LiveData<String> getSucesso()            { return sucesso; }

    // -----------------------------------------------------------------------
    // Cleanup
    // -----------------------------------------------------------------------

    @Override
    protected void onCleared() {
        super.onCleared();
        if (cardapioRef != null && cardapioListener != null) {
            cardapioRef.removeEventListener(cardapioListener);
        }
        if (escolhasRef != null && escolhasListener != null) {
            escolhasRef.removeEventListener(escolhasListener);
        }
    }
}
