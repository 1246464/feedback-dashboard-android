package com.example.visualizadorapp.viewmodel;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.visualizadorapp.model.Cardapio;
import com.example.visualizadorapp.utils.CardapioPublicado;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.Collections;
import java.util.List;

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

    private DatabaseReference perfilRef;
    private ValueEventListener perfilListener;
    private DataSnapshot perfil;
    private List<String> escopoCardapio = Collections.emptyList();
    private Runnable fecharCardapio;
    private String dataCardapio;
    private String turnoCardapio;
    private final FirebaseDatabase db;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    public MainActivityViewModel(@NonNull Application application) {
        super(application);
        db = FirebaseDatabase.getInstance();
    }

    public void carregarDadosUsuario(String uid) {
        if (perfilRef != null) perfilRef.removeEventListener(perfilListener);
        perfilRef = db.getReference("usuarios").child(uid);
        perfilListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (perfilListener != this) return;
                perfil = snapshot;
                setor.setValue(getStringOuPadrao(snapshot, "setor", "Geral"));
                horario.setValue(getStringOuPadrao(snapshot, "horario", "07:00-17:00"));
                plantao.setValue(getStringOuPadrao(snapshot, "plantao", "N/A"));
                atualizarFonteCardapio();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (perfilListener != this) return;
                perfil = null;
                atualizarFonteCardapio();
            }
        };
        perfilRef.addValueEventListener(perfilListener);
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
        atualizarFonteCardapio();
    }

    public void ouvirCardapio(String data, String subnode) {
        if ((!data.equals(dataCardapio) || !subnode.equals(turnoCardapio)) && fecharCardapio != null) {
            fecharCardapio.run();
            fecharCardapio = null;
        }
        dataCardapio = data;
        turnoCardapio = subnode;
        atualizarFonteCardapio();
    }

    private void atualizarFonteCardapio() {
        if (dataCardapio == null) return;
        boolean permitido = perfil != null
                && empresaIdAtual.equals(CardapioPublicado.texto(perfil, "empresaId"))
                && PermissaoAcesso.permitido(perfil, PermissaoAcesso.CARDAPIOS, CardapioPublicado.texto(perfil, "cargo"));
        List<String> escopo = permitido ? CardapioPublicado.escopo(perfil) : Collections.emptyList();
        if (escopoCardapio.equals(escopo) && fecharCardapio != null) return;
        if (fecharCardapio != null) fecharCardapio.run();
        fecharCardapio = null;
        escopoCardapio = escopo;
        if (cardapio.getValue() != null || !permitido) cardapio.setValue(null);
        if (permitido) {
            DatabaseReference empresa = db.getReference(FirebaseConstants.NODE_EMPRESAS).child(empresaIdAtual);
            fecharCardapio = CardapioPublicado.observar(empresa, dataCardapio, perfil, dia ->
                    cardapio.setValue(CardapioPublicado.modelo(dataCardapio, dia.refeicao("tarde".equals(turnoCardapio)))));
        }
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
        if (perfilRef != null) perfilRef.removeEventListener(perfilListener);
        perfilListener = null;
        if (fecharCardapio != null) fecharCardapio.run();
    }
}
