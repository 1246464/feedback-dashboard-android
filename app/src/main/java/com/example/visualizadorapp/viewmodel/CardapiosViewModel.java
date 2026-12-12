package com.example.visualizadorapp.viewmodel;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.visualizadorapp.model.CardapioTurno;
import com.example.visualizadorapp.model.Funcionario;
import com.example.visualizadorapp.repository.CardapioTurnoRepository;
import com.example.visualizadorapp.repository.FuncionarioRepository;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FiltroVisibilidadeCardapio;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.List;

public class CardapiosViewModel extends ViewModel {
    
    private FuncionarioRepository funcionarioRepository;
    private CardapioTurnoRepository cardapioRepository;
    private FirebaseAuth mAuth;
    private FirebaseDatabase db;
    
    private final MutableLiveData<List<CardapioTurno>> cardapiosVisiveis = new MutableLiveData<>();
    private final MutableLiveData<String> descricaoRegras = new MutableLiveData<>();
    private final MutableLiveData<Boolean> carregando = new MutableLiveData<>(false);
    private final MutableLiveData<String> erro = new MutableLiveData<>();
    
    public CardapiosViewModel(FuncionarioRepository funcionarioRepository,
                            CardapioTurnoRepository cardapioRepository) {
        this.funcionarioRepository = funcionarioRepository;
        this.cardapioRepository = cardapioRepository;
        this.mAuth = FirebaseAuth.getInstance();
        this.db = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/");
    }
    
    public void carregarCardapiosParaUsuario() {
        carregando.setValue(true);
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) {
            erro.setValue("Usuário não autenticado");
            carregando.setValue(false);
            return;
        }
        
        funcionarioRepository.buscarPorEmailAsync(user.getEmail()).observeForever(funcionario -> {
            if (funcionario == null) {
                erro.setValue("Perfil não encontrado");
                carregando.setValue(false);
                return;
            }
            
            String horario = funcionario.getHorario();
            String plantaoUser = funcionario.getPlantao();
            descricaoRegras.setValue(FiltroVisibilidadeCardapio.getDescricaoRegras(horario));
            
            // Buscar Referência de Plantão da empresa para filtro 12x36
            EmpresaContext.carregarEmpresaIdUsuarioAtual(empresaId -> {
                String empresaNormalizada = EmpresaContext.normalizarEmpresaId(empresaId);
                db.getReference(FirebaseConstants.NODE_EMPRESAS)
                    .child(empresaNormalizada)
                    .child(FirebaseConstants.NODE_CONFIGURACOES)
                    .child("plantaoReferencia")
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snap) {
                            String dataRef = snap.child("data").getValue(String.class);
                            String plantaoRef = snap.child("plantao").getValue(String.class);

                            buscarEFiltrar(horario, plantaoUser, dataRef, plantaoRef);
                        }
                        @Override public void onCancelled(@NonNull DatabaseError e) { carregando.setValue(false); }
                    });
            });
        });
    }

    private void buscarEFiltrar(String horario, String pUser, String dRef, String pRef) {
        String inicio = FiltroVisibilidadeCardapio.getDataHoje();
        String fim = FiltroVisibilidadeCardapio.getDataFutura(7);
        
        cardapioRepository.buscarPorPeriodoAsync(inicio, fim).observeForever(todos -> {
            List<CardapioTurno> filtrados = new ArrayList<>();
            if (todos != null) {
                for (CardapioTurno c : todos) {
                    if (FiltroVisibilidadeCardapio.podeVerCardapio(horario, c.getTurno(), c.getData(), pUser, dRef, pRef)) {
                        filtrados.add(c);
                    }
                }
            }
            cardapiosVisiveis.setValue(filtrados);
            carregando.setValue(false);
        });
    }

    public LiveData<List<CardapioTurno>> getCardapiosVisiveis() { return cardapiosVisiveis; }
    public LiveData<String> getDescricaoRegras() { return descricaoRegras; }
    public LiveData<Boolean> isCarregando() { return carregando; }
    public LiveData<String> getErro() { return erro; }
}
