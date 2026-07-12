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
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class MainActivityViewModel extends AndroidViewModel {

    private final MutableLiveData<String> setor = new MutableLiveData<>();
    private final MutableLiveData<String> horario = new MutableLiveData<>();
    private final MutableLiveData<String> plantao = new MutableLiveData<>();
    private final MutableLiveData<String> tipoUsuario = new MutableLiveData<>();
    private final MutableLiveData<String> dataPlantaoRef = new MutableLiveData<>();
    private final MutableLiveData<String> plantaoRef = new MutableLiveData<>();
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
        db = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/");
    }

    public void carregarDadosUsuario(String uid) {
        db.getReference("usuarios").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                setor.setValue(getStringOuPadrao(snapshot, "setor", "Geral"));
                horario.setValue(getStringOuPadrao(snapshot, "horario", "07:00-17:00"));
                plantao.setValue(getStringOuPadrao(snapshot, "plantao", "N/A"));
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    public void carregarTipoUsuario(String uid) {
        db.getReference("usuarios").child(uid).child("tipo").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                String tipo = snapshot.getValue(String.class);
                tipoUsuario.setValue(tipo != null && !tipo.trim().isEmpty() ? tipo : "usuario");
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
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
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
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
    public void ouvirCardapio(String data, String subnode) {
        if (cardapioRef != null && cardapioListener != null) {
            cardapioRef.removeEventListener(cardapioListener);
        }

        // Aponta diretamente para o turno (tarde/noite) para respeitar as regras de segurança do Firebase
        cardapioRef = empresaNode(empresaIdAtual, FirebaseConstants.NODE_CARDAPIOS).child(data).child(subnode);
        cardapioListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    cardapio.setValue(null);
                    return;
                }
                Cardapio c = new Cardapio();
                c.setData(data);
                c.setPratoPrincipal(snapshot.child("pratoPrincipal").getValue(String.class));
                c.setGuarnicao(snapshot.child("guarnicao").getValue(String.class));
                c.setAcompanhamento(snapshot.child("acompanhamento").getValue(String.class));
                c.setSalada(snapshot.child("salada").getValue(String.class));
                c.setSobremesa(snapshot.child("sobremesa").getValue(String.class));
                cardapio.setValue(c);
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                erro.setValue("Acesso negado ao cardápio: " + error.getMessage());
            }
        };
        cardapioRef.addValueEventListener(cardapioListener);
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
    public LiveData<String> getTipoUsuario() { return tipoUsuario; }
    public LiveData<String> getDataPlantaoRef() { return dataPlantaoRef; }
    public LiveData<String> getPlantaoRef() { return plantaoRef; }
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

