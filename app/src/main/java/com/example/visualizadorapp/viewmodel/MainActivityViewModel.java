package com.example.visualizadorapp.viewmodel;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.visualizadorapp.model.Cardapio;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.CardapioPainel;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class MainActivityViewModel extends AndroidViewModel {

    private final MutableLiveData<String> setor = new MutableLiveData<>();
    private final MutableLiveData<String> horario = new MutableLiveData<>();
    private final MutableLiveData<String> plantao = new MutableLiveData<>();
    private final MutableLiveData<String> dataPlantaoRef = new MutableLiveData<>();
    private final MutableLiveData<String> plantaoRef = new MutableLiveData<>();
    private final MutableLiveData<Boolean> referenciaCarregada = new MutableLiveData<>(false);
    private final MutableLiveData<String> extrasCardapio = new MutableLiveData<>("");
    private final MutableLiveData<Cardapio> cardapio = new MutableLiveData<>();
    private final MutableLiveData<Boolean> jaVotou = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> jaAvaliou = new MutableLiveData<>(false);
    private final MutableLiveData<String> mensagemDoDia = new MutableLiveData<>();
    private final MutableLiveData<String> erro = new MutableLiveData<>();

    private DatabaseReference cardapioRef;
    private ValueEventListener cardapioListener;
    private final FirebaseDatabase db;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    public MainActivityViewModel(@NonNull Application application) {
        super(application);
        db = FirebaseDatabase.getInstance();
    }

    public void aplicarDadosUsuario(DataSnapshot perfil) {
        setor.setValue(getStringOuPadrao(perfil, "setor", "Geral"));
        horario.setValue(getStringOuPadrao(perfil, "horario", "07:00-17:00"));
        plantao.setValue(getStringOuPadrao(perfil, "plantao", "N/A"));
    }

    private String getStringOuPadrao(DataSnapshot snapshot, String campo, String padrao) {
        String valor = snapshot.child(campo).getValue(String.class);
        return valor != null && !valor.trim().isEmpty() ? valor : padrao;
    }

    public void carregarPlantaoReferencia() {
        empresaNode(empresaIdAtual, FirebaseConstants.NODE_CONFIGURACOES).child("plantaoReferencia").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snap) {
                dataPlantaoRef.setValue(snap.child("data").getValue(String.class));
                plantaoRef.setValue(snap.child("plantao").getValue(String.class));
                referenciaCarregada.setValue(true);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) { referenciaCarregada.setValue(true); }
        });
    }

    public void carregarMensagemDoDia() {
        empresaNode(empresaIdAtual, FirebaseConstants.NODE_CONFIGURACOES).child("mensagemDoDia").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                mensagemDoDia.setValue(snapshot.getValue(String.class));
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void configurarEmpresa(String empresaId) {
        empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
    }

    /**
     * Otimizado: Ouve apenas o subnó permitido para evitar erro de permissão (DatabaseError: Permission denied)
     */
    public void ouvirCardapio(String data, String subnode, String unidade, String codigoUnidade) {
        if (cardapioRef != null && cardapioListener != null) {
            cardapioRef.removeEventListener(cardapioListener);
        }

        cardapioRef = empresaNode(empresaIdAtual, FirebaseConstants.NODE_CARDAPIOS).child(data);
        cardapioListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (cardapioListener != this) return;
                DataSnapshot menu = CardapioPainel.refeicao(snapshot, subnode, unidade, codigoUnidade);
                if (menu == null || CardapioPainel.prato(menu).isEmpty()) {
                    extrasCardapio.setValue("");
                    cardapio.setValue(null);
                    return;
                }
                Cardapio c = new Cardapio();
                c.setData(data);
                c.setPratoPrincipal(CardapioPainel.prato(menu));
                c.setGuarnicao(menu.child("guarnicao").getValue(String.class));
                c.setAcompanhamento(menu.child("acompanhamento").getValue(String.class));
                c.setSalada(menu.child("salada").getValue(String.class));
                c.setSobremesa(menu.child("sobremesa").getValue(String.class));
                extrasCardapio.setValue(CardapioPainel.informacoesAdicionais(menu));
                cardapio.setValue(c);
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (cardapioListener != this) return;
                extrasCardapio.setValue("");
                cardapio.setValue(null);
                erro.setValue("Não foi possível consultar o cardápio.");
            }
        };
        cardapioRef.addValueEventListener(cardapioListener);
    }

    public void pararCardapio() {
        if (cardapioRef != null && cardapioListener != null) cardapioRef.removeEventListener(cardapioListener);
        cardapioRef = null;
        cardapioListener = null;
        extrasCardapio.setValue("");
        cardapio.setValue(null);
    }

    public void verificarVotoHoje(String uid, String data) {
        verificarVotoHoje(uid, data, EmpresaContext.EMPRESA_PADRAO_ID);
    }

    public void verificarVotoHoje(String uid, String data, String empresaId) {
        empresaNode(empresaId, FirebaseConstants.NODE_ESCOLHAS).child(data).child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot s) { jaVotou.setValue(s.exists()); }
            @Override public void onCancelled(@NonNull DatabaseError e) {}
        });
    }

    public void verificarAvaliacaoHoje(String uid, String data) {
        verificarAvaliacaoHoje(uid, data, EmpresaContext.EMPRESA_PADRAO_ID);
    }

    public void verificarAvaliacaoHoje(String uid, String data, String empresaId) {
        empresaNode(empresaId, FirebaseConstants.NODE_AVALIACOES).child(data).child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot s) { jaAvaliou.setValue(s.exists()); }
            @Override public void onCancelled(@NonNull DatabaseError e) {}
        });
    }

    private DatabaseReference empresaNode(String empresaId, String node) {
        return db.getReference(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaId))
                .child(node);
    }

    public LiveData<String> getSetor() { return setor; }
    public LiveData<String> getHorario() { return horario; }
    public LiveData<String> getPlantao() { return plantao; }
    public LiveData<String> getDataPlantaoRef() { return dataPlantaoRef; }
    public LiveData<String> getPlantaoRef() { return plantaoRef; }
    public LiveData<Boolean> getReferenciaCarregada() { return referenciaCarregada; }
    public LiveData<String> getExtrasCardapio() { return extrasCardapio; }
    public LiveData<Cardapio> getCardapio() { return cardapio; }
    public LiveData<Boolean> getJaVotou() { return jaVotou; }
    public LiveData<Boolean> getJaAvaliou() { return jaAvaliou; }
    public LiveData<String> getMensagemDoDia() { return mensagemDoDia; }
    public LiveData<String> getErro() { return erro; }

    @Override
    protected void onCleared() {
        super.onCleared();
        if (cardapioRef != null && cardapioListener != null) cardapioRef.removeEventListener(cardapioListener);
    }
}
