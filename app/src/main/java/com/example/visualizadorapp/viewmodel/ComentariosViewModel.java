package com.example.visualizadorapp.viewmodel;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ViewModel para ComentariosActivity.
 * Centraliza as consultas Firebase e expõe os dados via LiveData.
 */
public class ComentariosViewModel extends ViewModel {

    /** Dados brutos de um comentário/avaliação. */
    public static class ComentarioItem {
        public final String nivel;
        public final String setor;
        public final String comentario;
        public final Long timestamp;

        public ComentarioItem(String nivel, String setor, String comentario, Long timestamp) {
            this.nivel = nivel;
            this.setor = setor;
            this.comentario = comentario;
            this.timestamp = timestamp;
        }
    }

    private final DatabaseReference db;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    private final MutableLiveData<List<String>> datasDisponiveis = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<List<ComentarioItem>> comentarios = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> semDados = new MutableLiveData<>(false);
    private final MutableLiveData<String> erro = new MutableLiveData<>();

    public ComentariosViewModel() {
        db = FirebaseDatabase.getInstance(FirebaseConstants.DATABASE_URL).getReference();
    }

    public void configurarEmpresa(String empresaId) {
        String empresaNormalizada = EmpresaContext.normalizarEmpresaId(empresaId);
        if (!empresaNormalizada.equals(empresaIdAtual)) {
            empresaIdAtual = empresaNormalizada;
            comentarios.setValue(new ArrayList<>());
        }
        buscarDatasDisponiveis();
    }

    // -----------------------------------------------------------------------
    // Getters
    // -----------------------------------------------------------------------

    /** Lista de datas com avaliações disponíveis, em ordem decrescente. */
    public LiveData<List<String>> getDatasDisponiveis() { return datasDisponiveis; }

    /** Lista de comentários/avaliações para a data selecionada. */
    public LiveData<List<ComentarioItem>> getComentarios() { return comentarios; }

    /** true se não há dados para a data selecionada. */
    public LiveData<Boolean> getSemDados() { return semDados; }

    /** Mensagem de erro, emitida em caso de falha no Firebase. */
    public LiveData<String> getErro() { return erro; }

    // -----------------------------------------------------------------------
    // Firebase
    // -----------------------------------------------------------------------

    /**
     * Busca todas as datas com avaliações disponíveis.
     * Retorna em ordem decrescente (mais recentes primeiro).
     */
    public void buscarDatasDisponiveis() {
        empresaNode(FirebaseConstants.NODE_AVALIACOES)
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot snapshot) {
                  List<String> datas = new ArrayList<>();
                  for (DataSnapshot child : snapshot.getChildren()) {
                      datas.add(child.getKey());
                  }
                  Collections.sort(datas, Collections.reverseOrder());
                  datasDisponiveis.setValue(datas);
                  if (datas.isEmpty()) semDados.setValue(true);
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) {
                  erro.setValue("Erro ao buscar datas: " + error.getMessage());
              }
          });
    }

    /**
     * Carrega os comentários/avaliações da data informada.
     * Resultado disponível via {@link #getComentarios()}.
     */
    public void carregarComentarios(String data) {
        empresaNode(FirebaseConstants.NODE_AVALIACOES).child(data)
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot snapshot) {
                  List<ComentarioItem> items = new ArrayList<>();
                  for (DataSnapshot userSnap : snapshot.getChildren()) {
                      String nivel = userSnap.child("nivel").getValue(String.class);
                      String setor = userSnap.child("setor").getValue(String.class);
                      String comentario = userSnap.child("comentario").getValue(String.class);
                      Long timestamp = userSnap.child("data").getValue(Long.class);
                      items.add(new ComentarioItem(nivel, setor, comentario, timestamp));
                  }
                  comentarios.setValue(items);
                  semDados.setValue(items.isEmpty());
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) {
                  erro.setValue("Erro ao carregar comentários: " + error.getMessage());
              }
          });
    }

    private DatabaseReference empresaNode(String node) {
        return db.child(FirebaseConstants.NODE_EMPRESAS)
                .child(empresaIdAtual)
                .child(node);
    }
}
