package com.example.visualizadorapp.viewmodel;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.visualizadorapp.model.EstatisticasDados;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ViewModel para EstatisticasActivity.
 * Centraliza todas as consultas Firebase e expõe resultados via LiveData.
 * A Activity não precisa conhecer o Firebase — apenas observa os dados.
 */
public class EstatisticasViewModel extends ViewModel {

    private static final Map<String, Integer> RATING_MAP = new HashMap<String, Integer>() {{
        put("Ruim", 1);
        put("Regular", 2);
        put("Bom", 3);
        put("Ótimo", 4);
    }};

    private final DatabaseReference db;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    private final MutableLiveData<List<String>> datasDisponiveis = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Boolean> carregando = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> semDados = new MutableLiveData<>(false);
    private final MutableLiveData<String> erro = new MutableLiveData<>();
    private final MutableLiveData<EstatisticasDados> estatisticas = new MutableLiveData<>();

    /** Total de funcionários cadastrados — usado para calcular taxa de participação. */
    private int totalFuncionarios = 0;
    private long requisicaoEstatisticas;

    public EstatisticasViewModel() {
        db = FirebaseDatabase.getInstance(FirebaseConstants.DATABASE_URL).getReference();
    }

    public void configurarEmpresa(String empresaId) {
        String empresaNormalizada = EmpresaContext.normalizarEmpresaId(empresaId);
        if (!empresaNormalizada.equals(empresaIdAtual)) {
            empresaIdAtual = empresaNormalizada;
            requisicaoEstatisticas++;
            estatisticas.setValue(null);
        }
        carregarTotalFuncionarios();
        buscarDatasDisponiveis();
    }

    // -----------------------------------------------------------------------
    // Getters (LiveData)
    // -----------------------------------------------------------------------

    /** Lista de datas com avaliações disponíveis, em ordem decrescente. */
    public LiveData<List<String>> getDatasDisponiveis() { return datasDisponiveis; }

    /** true enquanto os dados estão sendo carregados do Firebase. */
    public LiveData<Boolean> getCarregando() { return carregando; }

    /** true se não há dados para a data selecionada. */
    public LiveData<Boolean> getSemDados() { return semDados; }

    /** Mensagem de erro, emitida em caso de falha no Firebase. */
    public LiveData<String> getErro() { return erro; }

    /** Dados completos de estatísticas prontos para renderização. */
    public LiveData<EstatisticasDados> getEstatisticas() { return estatisticas; }

    // -----------------------------------------------------------------------
    // Consultas Firebase
    // -----------------------------------------------------------------------

    private void carregarTotalFuncionarios() {
        empresaNode(FirebaseConstants.NODE_USUARIOS)
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot snapshot) {
                  totalFuncionarios = (int) snapshot.getChildrenCount();
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) { /* silencioso */ }
          });
    }

    /**
     * Busca as datas com avaliações disponíveis (últimas 30) e atualiza o LiveData.
     */
    public void buscarDatasDisponiveis() {
        empresaNode(FirebaseConstants.NODE_AVALIACOES)
          .limitToLast(30)
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot snapshot) {
                  List<String> datas = new ArrayList<>();
                  for (DataSnapshot child : snapshot.getChildren()) {
                      datas.add(child.getKey());
                  }
                  Collections.sort(datas, Collections.reverseOrder());
                  datasDisponiveis.setValue(datas);
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) {
                  erro.setValue("Erro ao buscar datas: " + error.getMessage());
              }
          });
    }

    /**
     * Carrega e processa todas as estatísticas para a data informada.
     * Resultado disponível via {@link #getEstatisticas()}.
     */
    public void carregarEstatisticas(String data) {
        long requisicao = ++requisicaoEstatisticas;
        final LocalDate inicioSemana;
        try {
            inicioSemana = LocalDate.parse(data).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        } catch (DateTimeParseException e) {
            carregando.setValue(false);
            erro.setValue("Data de referência inválida.");
            return;
        }

        carregando.setValue(true);
        erro.setValue(null);
        semDados.setValue(false);

        empresaNode(FirebaseConstants.NODE_AVALIACOES).child(data)
          .addListenerForSingleValueEvent(new ValueEventListener() {
              @Override
              public void onDataChange(@NonNull DataSnapshot avaliacoesSnap) {
                  if (requisicao != requisicaoEstatisticas) return;
                  empresaNode(FirebaseConstants.NODE_ESCOLHAS).child(data)
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot escolhasSnap) {
                            if (requisicao != requisicaoEstatisticas) return;
                            carregarDadosHistoricos(avaliacoesSnap, escolhasSnap, data, inicioSemana, requisicao);
                        }
                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            if (requisicao != requisicaoEstatisticas) return;
                            carregando.setValue(false);
                            erro.setValue("Erro ao carregar escolhas: " + error.getMessage());
                        }
                    });
              }
              @Override
              public void onCancelled(@NonNull DatabaseError error) {
                  if (requisicao != requisicaoEstatisticas) return;
                  carregando.setValue(false);
                  erro.setValue("Erro ao carregar avaliações: " + error.getMessage());
              }
          });
    }

    private void carregarDadosHistoricos(DataSnapshot avaliacoesSnap, DataSnapshot escolhasSnap,
                                          String data, LocalDate inicioSemana, long requisicao) {
        Query[] consultas = {
                empresaNode(FirebaseConstants.NODE_AVALIACOES).limitToLast(30),
                empresaNode(FirebaseConstants.NODE_ESCOLHAS).limitToLast(30),
                empresaNode(FirebaseConstants.NODE_CARDAPIOS).limitToLast(30),
                empresaNode(FirebaseConstants.NODE_AVALIACOES).orderByKey()
                        .startAt(inicioSemana.minusWeeks(1).toString())
                        .endAt(inicioSemana.plusDays(6).toString())
        };
        DataSnapshot[] historico = new DataSnapshot[consultas.length];
        int[] pendentes = {consultas.length};
        Runnable concluir = () -> {
            if (--pendentes[0] == 0 && requisicao == requisicaoEstatisticas) {
                construirEEmitirDados(avaliacoesSnap, escolhasSnap, data, inicioSemana,
                        historico[0], historico[1], historico[2], historico[3]);
            }
        };

        for (int i = 0; i < consultas.length; i++) {
            final int indice = i;
            consultas[i].addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    historico[indice] = snapshot;
                    concluir.run();
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    concluir.run();
                }
            });
        }
    }

    // -----------------------------------------------------------------------
    // Processamento de dados (puro Java, sem UI)
    // -----------------------------------------------------------------------

    private void construirEEmitirDados(DataSnapshot avaliacoesSnap,
                                        DataSnapshot escolhasSnap,
                                        String data,
                                        LocalDate inicioSemana,
                                        DataSnapshot historicoAvaliacoes,
                                        DataSnapshot historicoEscolhas,
                                        DataSnapshot historicoCardapios,
                                        DataSnapshot avaliacoesSemanais) {

        // --- KPIs ---
        int totalAvaliacoes = (int) avaliacoesSnap.getChildrenCount();
        Float mediaSatisfacao = calcularMediaValida(avaliacoesSnap);
        int taxaParticipacao = totalFuncionarios > 0
                ? (totalAvaliacoes * 100) / totalFuncionarios : 0;

        // Cardápio destaque
        Map<String, Integer> votosEscolha = contarEscolhas(escolhasSnap);
        String pratoPrincipal = "Nenhuma";
        int maxVotos = 0;
        for (Map.Entry<String, Integer> entry : votosEscolha.entrySet()) {
            if (entry.getValue() > maxVotos) {
                maxVotos = entry.getValue();
                pratoPrincipal = entry.getKey();
            }
        }
        // Busca nome do prato no cardápio
        String nomePrato = resolverPratoPrincipal(historicoCardapios, data);
        if (nomePrato != null) pratoPrincipal = nomePrato;

        // --- Gráficos ---
        Map<String, Integer> satisfacaoPorNivel = new HashMap<>();
        for (DataSnapshot u : avaliacoesSnap.getChildren()) {
            String nivel = normalizar(u.child("nivel").getValue(String.class));
            if (nivel != null) satisfacaoPorNivel.merge(nivel, 1, Integer::sum);
        }

        Map<String, Integer> votosPorSetor = new HashMap<>();
        for (DataSnapshot u : escolhasSnap.getChildren()) {
            String setor = u.child("setor").getValue(String.class);
            if (setor != null) votosPorSetor.merge(setor, 1, Integer::sum);
        }

        Map<String, float[]> escolhaPorSetor = new HashMap<>();
        for (DataSnapshot u : escolhasSnap.getChildren()) {
            String setor = u.child("setor").getValue(String.class);
            String escolha = u.child("escolha").getValue(String.class);
            if (setor != null && escolha != null) {
                float[] v = escolhaPorSetor.computeIfAbsent(setor, k -> new float[2]);
                if ("Prato principal".equals(escolha)) v[0]++;
                else v[1]++;
            }
        }

        Map<String, Float> satisfacaoPorSetorMedia = new HashMap<>();
        Map<String, float[]> somaSetor = new HashMap<>();
        for (DataSnapshot u : avaliacoesSnap.getChildren()) {
            String setor = u.child("setor").getValue(String.class);
            String nivel = normalizar(u.child("nivel").getValue(String.class));
            if (setor != null && nivel != null && RATING_MAP.containsKey(nivel)) {
                float[] arr = somaSetor.computeIfAbsent(setor, k -> new float[2]);
                arr[0] += RATING_MAP.get(nivel);
                arr[1]++;
            }
        }
        for (Map.Entry<String, float[]> e : somaSetor.entrySet()) {
            satisfacaoPorSetorMedia.put(e.getKey(), e.getValue()[0] / e.getValue()[1]);
        }

        Map<String, Float> satisfacaoPorHorario = calcularSatisfacaoPorHorario(avaliacoesSnap);

        // Ranking
        List<Map.Entry<String, Integer>> rankingCardapios = calcularRanking(
                historicoEscolhas, historicoCardapios);

        // Evolução
        Map<String, Float> evolucaoPorData = calcularEvolucao(historicoAvaliacoes);

        Float mediaSemanaAnterior = calcularMediaSemana(avaliacoesSemanais, inicioSemana.minusWeeks(1));
        Float mediaSemanaReferencia = calcularMediaSemana(avaliacoesSemanais, inicioSemana);

        EstatisticasDados dados = new EstatisticasDados(
                totalAvaliacoes, mediaSatisfacao == null ? 0f : mediaSatisfacao, taxaParticipacao,
                pratoPrincipal, maxVotos,
                satisfacaoPorNivel, votosPorSetor, escolhaPorSetor,
                satisfacaoPorSetorMedia, satisfacaoPorHorario,
                rankingCardapios, evolucaoPorData,
                mediaSemanaAnterior, mediaSemanaReferencia, avaliacoesSemanais != null);

        semDados.setValue(!avaliacoesSnap.exists() && !escolhasSnap.exists()
                && mediaSemanaAnterior == null && mediaSemanaReferencia == null);
        carregando.setValue(false);
        estatisticas.setValue(dados);
    }

    // -----------------------------------------------------------------------
    // Helpers de processamento
    // -----------------------------------------------------------------------

    private Float calcularMediaValida(DataSnapshot avaliacoesSnap) {
        float soma = 0;
        int count = 0;
        for (DataSnapshot u : avaliacoesSnap.getChildren()) {
            String nivel = normalizar(u.child("nivel").getValue(String.class));
            if (nivel != null && RATING_MAP.containsKey(nivel)) {
                soma += RATING_MAP.get(nivel);
                count++;
            }
        }
        return count > 0 ? soma / count : null;
    }

    private Map<String, Integer> contarEscolhas(DataSnapshot escolhasSnap) {
        Map<String, Integer> map = new HashMap<>();
        for (DataSnapshot u : escolhasSnap.getChildren()) {
            String escolha = u.child("escolha").getValue(String.class);
            if (escolha != null) map.merge(escolha, 1, Integer::sum);
        }
        return map;
    }

    private String resolverPratoPrincipal(DataSnapshot cardapiosSnap, String data) {
        if (cardapiosSnap == null) return null;
        DataSnapshot cardapioData = cardapiosSnap.child(data);
        if (!cardapioData.exists()) return null;
        DataSnapshot fonte = cardapioData.child("tarde").exists()
                ? cardapioData.child("tarde") : cardapioData;
        return fonte.child("pratoPrincipal").getValue(String.class);
    }

    private Map<String, Float> calcularSatisfacaoPorHorario(DataSnapshot avaliacoesSnap) {
        Map<String, float[]> soma = new HashMap<>();
        soma.put("MANHÃ", new float[2]);
        soma.put("NOITE", new float[2]);
        soma.put("5X2", new float[2]);

        for (DataSnapshot u : avaliacoesSnap.getChildren()) {
            String horario = u.child("horario").getValue(String.class);
            String nivel = normalizar(u.child("nivel").getValue(String.class));
            if (horario != null && nivel != null && RATING_MAP.containsKey(nivel)) {
                String chave = horario.contains("06:00") ? "MANHÃ"
                        : horario.contains("18:00") ? "NOITE" : "5X2";
                float[] arr = soma.get(chave);
                arr[0] += RATING_MAP.get(nivel);
                arr[1]++;
            }
        }

        Map<String, Float> result = new LinkedHashMap<>();
        for (Map.Entry<String, float[]> e : soma.entrySet()) {
            result.put(e.getKey(), e.getValue()[1] > 0 ? e.getValue()[0] / e.getValue()[1] : 0f);
        }
        return result;
    }

    private List<Map.Entry<String, Integer>> calcularRanking(DataSnapshot escolhasSnap,
                                                               DataSnapshot cardapiosSnap) {
        if (escolhasSnap == null || cardapiosSnap == null) return Collections.emptyList();

        Map<String, Integer> votos = new HashMap<>();
        for (DataSnapshot dataSnap : escolhasSnap.getChildren()) {
            String dataKey = dataSnap.getKey();
            DataSnapshot cardapioData = cardapiosSnap.child(dataKey);
            if (!cardapioData.exists()) continue;
            DataSnapshot fonte = cardapioData.child("tarde").exists()
                    ? cardapioData.child("tarde") : cardapioData;
            String prato = fonte.child("pratoPrincipal").getValue(String.class);
            if (prato != null && !prato.isEmpty()) {
                String chave = prato + " (" + dataKey.substring(5) + ")";
                votos.merge(chave, (int) dataSnap.getChildrenCount(), Integer::sum);
            }
        }

        List<Map.Entry<String, Integer>> lista = new ArrayList<>(votos.entrySet());
        lista.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        return lista.subList(0, Math.min(10, lista.size()));
    }

    private Map<String, Float> calcularEvolucao(DataSnapshot historicoAvaliacoes) {
        if (historicoAvaliacoes == null) return Collections.emptyMap();

        Map<String, Float> medias = new LinkedHashMap<>();
        List<String> datas = new ArrayList<>();

        for (DataSnapshot dataSnap : historicoAvaliacoes.getChildren()) {
            datas.add(dataSnap.getKey());
        }
        Collections.sort(datas);

        // Pegar últimas 10 datas
        int start = Math.max(0, datas.size() - 10);
        for (int i = start; i < datas.size(); i++) {
            String data = datas.get(i);
            Float media = calcularMediaValida(historicoAvaliacoes.child(data));
            if (media != null) medias.put(data, media);
        }
        return medias;
    }

    private Float calcularMediaSemana(DataSnapshot avaliacoes, LocalDate inicio) {
        if (avaliacoes == null) return null;

        float soma = 0;
        int diasAvaliados = 0;
        for (int dia = 0; dia < 7; dia++) {
            Float mediaDiaria = calcularMediaValida(avaliacoes.child(inicio.plusDays(dia).toString()));
            if (mediaDiaria != null) {
                soma += mediaDiaria;
                diasAvaliados++;
            }
        }
        return diasAvaliados > 0 ? soma / diasAvaliados : null;
    }

    /** Remove emojis e espaços extras do nível de satisfação. */
    private String normalizar(String nivel) {
        if (nivel == null) return null;
        return nivel.replaceAll("[^a-zA-Z\u00c0-\u00ff\\s]", "").trim();
    }

    private DatabaseReference empresaNode(String node) {
        return db.child(FirebaseConstants.NODE_EMPRESAS)
                .child(empresaIdAtual)
                .child(node);
    }
}
