package com.example.visualizadorapp.viewmodel;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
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

/**
 * ViewModel para MainActivity.
 *
 * Responsabilidades:
 * - Carregar e cachear dados do usuário logado (setor, horário, plantão)
 * - Ouvir o cardápio do dia em tempo real
 * - Carregar a configuração de referência de plantão
 * - Verificar se o usuário já votou e já avaliou hoje
 * - Expõe tudo via LiveData — a Activity apenas observa
 *
 * Os listeners Firebase ficam vivos enquanto o ViewModel estiver vivo
 * (não é destruído em rotações de tela). Em onCleared() eles são removidos.
 */
public class MainActivityViewModel extends AndroidViewModel {

    // --- Dados do usuário ---
    private final MutableLiveData<String> setor           = new MutableLiveData<>();
    private final MutableLiveData<String> horario         = new MutableLiveData<>();
    private final MutableLiveData<String> plantao         = new MutableLiveData<>();
    private final MutableLiveData<String> tipoUsuario     = new MutableLiveData<>();

    // --- Configuração de plantão ---
    private final MutableLiveData<String> dataPlantaoRef  = new MutableLiveData<>();
    private final MutableLiveData<String> plantaoRef      = new MutableLiveData<>();

    // --- Cardápio do dia ---
    private final MutableLiveData<Cardapio> cardapio      = new MutableLiveData<>();

    // --- Estado de voto/avaliação ---
    private final MutableLiveData<Boolean> jaVotou        = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> jaAvaliou      = new MutableLiveData<>(false);

    // --- Erros ---
    private final MutableLiveData<String> erro            = new MutableLiveData<>();

    // Listeners Firebase (para remoção em onCleared)
    private DatabaseReference cardapioRef;
    private ValueEventListener cardapioListener;

    private final Handler timeoutHandler = new Handler(Looper.getMainLooper());
    private static final long FIREBASE_TIMEOUT_MS = 10_000L;

    private final FirebaseDatabase db;

    public MainActivityViewModel(@NonNull Application application) {
        super(application);
        db = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/");
    }

    // -----------------------------------------------------------------------
    // Carregamento de dados
    // -----------------------------------------------------------------------

    /**
     * Carrega dados do usuário (setor, horário, plantão, tipo).
     * Deve ser chamado uma vez em onCreate com o uid do usuário logado.
     */
    public void carregarDadosUsuario(String uid) {
        db.getReference("usuarios").child(uid)
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot snapshot) {
                  setor.setValue(snapshot.child("setor").getValue(String.class));
                  horario.setValue(snapshot.child("horario").getValue(String.class));
                  plantao.setValue(snapshot.child("plantao").getValue(String.class));
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) {
                  erro.setValue("Erro ao carregar dados do usuário: " + error.getMessage());
              }
          });
    }

    /**
     * Carrega o tipo do usuário (admin ou funcionario).
     */
    public void carregarTipoUsuario(String uid) {
        db.getReference("usuarios").child(uid).child("tipo")
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot snapshot) {
                  tipoUsuario.setValue(snapshot.getValue(String.class));
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) { /* silencioso */ }
          });
    }

    /**
     * Carrega a configuração de referência de plantão do Firebase.
     * Resultado disponível via getDataPlantaoRef() e getPlantaoRef().
     */
    public void carregarPlantaoReferencia() {
        db.getReference("configuracoes").child("plantaoReferencia")
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot snap) {
                  dataPlantaoRef.setValue(snap.child("data").getValue(String.class));
                  plantaoRef.setValue(snap.child("plantao").getValue(String.class));
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) { /* silencioso */ }
          });
    }

    /**
     * Inicia o listener em tempo real do cardápio para a data informada.
     * Novo valor é emitido toda vez que o admin salva uma alteração.
     * Para o listener anterior (se existir) antes de criar um novo.
     */
    public void ouvirCardapio(String data, String subnode) {
        // Cancela listener anterior
        if (cardapioRef != null && cardapioListener != null) {
            cardapioRef.removeEventListener(cardapioListener);
        }
        timeoutHandler.removeCallbacksAndMessages(null);

        cardapioRef = db.getReference("cardapios").child(data);
        cardapioListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                timeoutHandler.removeCallbacksAndMessages(null);
                if (!snapshot.exists()) {
                    cardapio.setValue(null);
                    return;
                }
                DataSnapshot fonte = snapshot.child(subnode).exists()
                        ? snapshot.child(subnode)
                        : snapshot.child("pratoPrincipal").exists() ? snapshot : null;

                if (fonte != null) {
                    Cardapio c = new Cardapio();
                    c.setData(data);
                    c.setPratoPrincipal(fonte.child("pratoPrincipal").getValue(String.class));
                    c.setGuarnicao(fonte.child("guarnicao").getValue(String.class));
                    c.setAcompanhamento(fonte.child("acompanhamento").getValue(String.class));
                    c.setSalada(fonte.child("salada").getValue(String.class));
                    c.setSobremesa(fonte.child("sobremesa").getValue(String.class));
                    cardapio.setValue(c);
                } else {
                    cardapio.setValue(null);
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                timeoutHandler.removeCallbacksAndMessages(null);
                erro.setValue("Falha ao carregar o cardápio: " + error.getMessage());
            }
        };
        cardapioRef.addValueEventListener(cardapioListener);

        // Timeout: se o Firebase não responder em 10 segundos, emite erro
        timeoutHandler.postDelayed(() -> {
            if (cardapio.getValue() == null) {
                erro.setValue("Tempo limite excedido. Verifique sua conexão com a internet.");
            }
        }, FIREBASE_TIMEOUT_MS);
    }

    /**
     * Verifica se o usuário já votou hoje e atualiza o LiveData jaVotou.
     */
    public void verificarVotoHoje(String uid, String data) {
        db.getReference("escolhas").child(data).child(uid)
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot snapshot) {
                  jaVotou.setValue(snapshot.exists());
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) { /* silencioso */ }
          });
    }

    /**
     * Verifica se o usuário já avaliou hoje e atualiza o LiveData jaAvaliou.
     */
    public void verificarAvaliacaoHoje(String uid, String data) {
        db.getReference("avaliacoes").child(data).child(uid)
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot snapshot) {
                  jaAvaliou.setValue(snapshot.exists());
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) { /* silencioso */ }
          });
    }

    // -----------------------------------------------------------------------
    // Getters (LiveData — observáveis pela Activity)
    // -----------------------------------------------------------------------

    public LiveData<String> getSetor()          { return setor; }
    public LiveData<String> getHorario()        { return horario; }
    public LiveData<String> getPlantao()        { return plantao; }
    public LiveData<String> getTipoUsuario()    { return tipoUsuario; }
    public LiveData<String> getDataPlantaoRef() { return dataPlantaoRef; }
    public LiveData<String> getPlantaoRef()     { return plantaoRef; }
    public LiveData<Cardapio> getCardapio()     { return cardapio; }
    public LiveData<Boolean> getJaVotou()       { return jaVotou; }
    public LiveData<Boolean> getJaAvaliou()     { return jaAvaliou; }
    public LiveData<String> getErro()           { return erro; }

    // -----------------------------------------------------------------------
    // Cleanup
    // -----------------------------------------------------------------------

    @Override
    protected void onCleared() {
        super.onCleared();
        timeoutHandler.removeCallbacksAndMessages(null);
        if (cardapioRef != null && cardapioListener != null) {
            cardapioRef.removeEventListener(cardapioListener);
        }
    }
}
