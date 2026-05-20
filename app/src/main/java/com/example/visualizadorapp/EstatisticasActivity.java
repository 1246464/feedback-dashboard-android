package com.example.visualizadorapp;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.visualizadorapp.model.EstatisticasDados;
import com.example.visualizadorapp.viewmodel.EstatisticasViewModel;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.HorizontalBarChart;
import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.formatter.PercentFormatter;
import com.github.mikephil.charting.utils.ColorTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class EstatisticasActivity extends AppCompatActivity {

    private EstatisticasViewModel viewModel;

    private Spinner spinnerPeriodo;
    private TextView txtNenhumaEstatistica;
    private ProgressBar progressBar;

    // KPIs
    private TextView kpiTotalAvaliacoes;
    private TextView kpiMediaSatisfacao;
    private TextView kpiTaxaParticipacao;
    private TextView kpiCardapioDestaque;
    private TextView kpiVotosCardapio;

    private PieChart chartSatisfacaoGeral;
    private BarChart chartSetoresAtivos;
    private HorizontalBarChart chartEscolhaSetor;
    private HorizontalBarChart chartSatisfacaoSetor;
    private HorizontalBarChart chartRankingCardapios;
    private LineChart chartEvolucao;
    private BarChart chartSatisfacaoHorario;
    private BarChart chartComparacaoSemanal;

    private ArrayAdapter<String> spinnerAdapter;
    private List<String> datasDisponiveis = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_estatisticas);

        viewModel = new ViewModelProvider(this).get(EstatisticasViewModel.class);

        spinnerPeriodo = findViewById(R.id.spinnerPeriodo);
        txtNenhumaEstatistica = findViewById(R.id.txtNenhumaEstatistica);
        progressBar = findViewById(R.id.progressBar);

        kpiTotalAvaliacoes = findViewById(R.id.kpiTotalAvaliacoes);
        kpiMediaSatisfacao = findViewById(R.id.kpiMediaSatisfacao);
        kpiTaxaParticipacao = findViewById(R.id.kpiTaxaParticipacao);
        kpiCardapioDestaque = findViewById(R.id.kpiCardapioDestaque);
        kpiVotosCardapio = findViewById(R.id.kpiVotosCardapio);

        chartSatisfacaoGeral = findViewById(R.id.chartSatisfacaoGeral);
        chartSetoresAtivos = findViewById(R.id.chartSetoresAtivos);
        chartEscolhaSetor = findViewById(R.id.chartEscolhaSetor);
        chartSatisfacaoSetor = findViewById(R.id.chartSatisfacaoSetor);
        chartRankingCardapios = findViewById(R.id.chartRankingCardapios);
        chartEvolucao = findViewById(R.id.chartEvolucao);
        chartSatisfacaoHorario = findViewById(R.id.chartSatisfacaoHorario);
        chartComparacaoSemanal = findViewById(R.id.chartComparacaoSemanal);

        configurarFiltro();
        observarViewModel();
    }

    // -----------------------------------------------------------------------
    // ViewModel observation
    // -----------------------------------------------------------------------

    private void observarViewModel() {
        viewModel.getDatasDisponiveis().observe(this, datas -> {
            datasDisponiveis.clear();
            datasDisponiveis.addAll(datas);
            if (datas.isEmpty()) {
                txtNenhumaEstatistica.setVisibility(View.VISIBLE);
            } else {
                txtNenhumaEstatistica.setVisibility(View.GONE);
            }
            spinnerAdapter.notifyDataSetChanged();
        });

        viewModel.getCarregando().observe(this, carregando ->
                progressBar.setVisibility(Boolean.TRUE.equals(carregando) ? View.VISIBLE : View.GONE));

        viewModel.getSemDados().observe(this, semDados ->
                txtNenhumaEstatistica.setVisibility(Boolean.TRUE.equals(semDados) ? View.VISIBLE : View.GONE));

        viewModel.getErro().observe(this, erro -> {
            if (erro != null && !erro.isEmpty()) {
                Toast.makeText(this, erro, Toast.LENGTH_SHORT).show();
            }
        });

        viewModel.getEstatisticas().observe(this, dados -> {
            if (dados == null) return;
            renderizarKPIs(dados);
            processarSatisfacaoGeral(dados.satisfacaoPorNivel);
            processarSetoresAtivos(dados.votosPorSetor);
            processarEscolhaPorSetor(dados.escolhaPorSetor);
            processarSatisfacaoPorSetor(dados.satisfacaoPorSetorMedia);
            processarSatisfacaoHorario(dados.satisfacaoPorHorario);
            processarRankingCardapios(dados.rankingCardapios);
            processarEvolucaoSatisfacao(dados.evolucaoPorData);
            processarComparacaoSemanal(dados.mediaSemanaPrior, dados.mediaSemanaPosterior);
        });
    }

    // -----------------------------------------------------------------------
    // Spinner
    // -----------------------------------------------------------------------

    private void configurarFiltro() {
        spinnerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, datasDisponiveis);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPeriodo.setAdapter(spinnerAdapter);

        spinnerPeriodo.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                viewModel.carregarEstatisticas(datasDisponiveis.get(position));
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    // -----------------------------------------------------------------------
    // KPIs
    // -----------------------------------------------------------------------

    private void renderizarKPIs(EstatisticasDados dados) {
        kpiTotalAvaliacoes.setText(String.valueOf(dados.totalAvaliacoes));
        kpiMediaSatisfacao.setText(String.format("%.1f/4", dados.mediaSatisfacao));
        kpiTaxaParticipacao.setText(dados.taxaParticipacao + "%");
        kpiCardapioDestaque.setText(dados.pratoPrincipalDestaque);
        kpiVotosCardapio.setText(String.valueOf(dados.votosDestaque));
    }

    // -----------------------------------------------------------------------
    // Gráficos — recebem dados puros do EstatisticasDados
    // -----------------------------------------------------------------------

    private void processarSatisfacaoGeral(Map<String, Integer> satisfacaoPorNivel) {
        List<PieEntry> entries = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : satisfacaoPorNivel.entrySet()) {
            entries.add(new PieEntry(entry.getValue(), entry.getKey()));
        }

        if (entries.isEmpty()) {
            chartSatisfacaoGeral.setVisibility(View.GONE);
            return;
        }

        chartSatisfacaoGeral.setVisibility(View.VISIBLE);
        PieDataSet dataSet = new PieDataSet(entries, "");
        dataSet.setColors(ColorTemplate.MATERIAL_COLORS);
        dataSet.setValueTextColor(Color.BLACK);
        dataSet.setValueTextSize(14f);
        dataSet.setValueFormatter(new PercentFormatter(chartSatisfacaoGeral));

        PieData pieData = new PieData(dataSet);
        chartSatisfacaoGeral.setData(pieData);
        chartSatisfacaoGeral.setUsePercentValues(true);
        chartSatisfacaoGeral.getDescription().setEnabled(false);
        chartSatisfacaoGeral.setEntryLabelTextSize(14f);
        chartSatisfacaoGeral.setDrawEntryLabels(true);
        chartSatisfacaoGeral.setExtraOffsets(10, 10, 10, 10);
        chartSatisfacaoGeral.invalidate();
    }

    private void processarSetoresAtivos(Map<String, Integer> votosPorSetor) {
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        int index = 0;
        for (Map.Entry<String, Integer> entry : votosPorSetor.entrySet()) {
            entries.add(new BarEntry(index, entry.getValue()));
            labels.add(entry.getKey());
            index++;
        }

        if (entries.isEmpty()) {
            chartSetoresAtivos.setVisibility(View.GONE);
            return;
        }

        chartSetoresAtivos.setVisibility(View.VISIBLE);
        BarDataSet dataSet = new BarDataSet(entries, "Nº de Votos");
        dataSet.setColors(ColorTemplate.JOYFUL_COLORS);
        dataSet.setValueTextSize(12f);

        BarData barData = new BarData(dataSet);
        barData.setBarWidth(0.8f);
        chartSetoresAtivos.setData(barData);
        chartSetoresAtivos.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chartSetoresAtivos.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        chartSetoresAtivos.getXAxis().setGranularity(1f);
        chartSetoresAtivos.getXAxis().setTextSize(12f);
        chartSetoresAtivos.getAxisLeft().setTextSize(12f);
        chartSetoresAtivos.getLegend().setTextSize(12f);
        chartSetoresAtivos.getDescription().setEnabled(false);
        chartSetoresAtivos.setFitBars(true);
        chartSetoresAtivos.invalidate();
    }

    private void processarEscolhaPorSetor(Map<String, float[]> escolhaPorSetor) {
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        int index = 0;
        for (Map.Entry<String, float[]> entry : escolhaPorSetor.entrySet()) {
            entries.add(new BarEntry(index, entry.getValue()));
            labels.add(entry.getKey());
            index++;
        }

        BarDataSet dataSet = new BarDataSet(entries, "");
        dataSet.setStackLabels(new String[]{"Prato principal", "Ovo"});
        dataSet.setColors(new int[]{Color.rgb(60, 179, 113), Color.rgb(255, 215, 0)});
        dataSet.setValueTextSize(12f);

        BarData barData = new BarData(dataSet);
        chartEscolhaSetor.setData(barData);
        chartEscolhaSetor.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chartEscolhaSetor.getXAxis().setTextSize(12f);
        chartEscolhaSetor.getAxisLeft().setTextSize(12f);
        chartEscolhaSetor.getLegend().setTextSize(12f);
        chartEscolhaSetor.getDescription().setEnabled(false);
        chartEscolhaSetor.setFitBars(true);
        chartEscolhaSetor.invalidate();
    }

    private void processarSatisfacaoPorSetor(Map<String, Float> satisfacaoPorSetorMedia) {
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        int index = 0;
        for (Map.Entry<String, Float> entry : satisfacaoPorSetorMedia.entrySet()) {
            entries.add(new BarEntry(index, entry.getValue()));
            labels.add(entry.getKey());
            index++;
        }

        BarDataSet dataSet = new BarDataSet(entries, "Média de Satisfação (1 a 4)");
        dataSet.setColors(ColorTemplate.PASTEL_COLORS);
        dataSet.setValueTextSize(12f);

        BarData barData = new BarData(dataSet);
        chartSatisfacaoSetor.setData(barData);
        chartSatisfacaoSetor.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chartSatisfacaoSetor.getXAxis().setTextSize(12f);
        chartSatisfacaoSetor.getAxisLeft().setAxisMinimum(0f);
        chartSatisfacaoSetor.getAxisLeft().setAxisMaximum(4f);
        chartSatisfacaoSetor.getAxisLeft().setTextSize(12f);
        chartSatisfacaoSetor.getLegend().setTextSize(12f);
        chartSatisfacaoSetor.getDescription().setEnabled(false);
        chartSatisfacaoSetor.setFitBars(true);
        chartSatisfacaoSetor.invalidate();
    }

    private void processarRankingCardapios(List<Map.Entry<String, Integer>> ranking) {
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (int i = 0; i < ranking.size(); i++) {
            Map.Entry<String, Integer> entry = ranking.get(i);
            entries.add(new BarEntry(i, entry.getValue()));
            labels.add(entry.getKey());
        }

        if (entries.isEmpty()) {
            chartRankingCardapios.setVisibility(View.GONE);
            return;
        }

        chartRankingCardapios.setVisibility(View.VISIBLE);
        BarDataSet dataSet = new BarDataSet(entries, "Número de Votos");
        dataSet.setColors(ColorTemplate.COLORFUL_COLORS);
        dataSet.setValueTextSize(12f);

        BarData barData = new BarData(dataSet);
        chartRankingCardapios.setData(barData);
        chartRankingCardapios.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chartRankingCardapios.getXAxis().setTextSize(11f);
        chartRankingCardapios.getAxisLeft().setTextSize(12f);
        chartRankingCardapios.getLegend().setTextSize(12f);
        chartRankingCardapios.getDescription().setEnabled(false);
        chartRankingCardapios.setFitBars(true);
        chartRankingCardapios.invalidate();
    }

    private void processarEvolucaoSatisfacao(Map<String, Float> evolucaoPorData) {
        List<String> datas = new ArrayList<>(evolucaoPorData.keySet());
        List<Entry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (int i = 0; i < datas.size(); i++) {
            String data = datas.get(i);
            entries.add(new Entry(i, evolucaoPorData.get(data)));
            labels.add(data.substring(5)); // Exibe apenas MM-DD
        }

        if (entries.isEmpty()) {
            chartEvolucao.setVisibility(View.GONE);
            return;
        }

        chartEvolucao.setVisibility(View.VISIBLE);
        LineDataSet dataSet = new LineDataSet(entries, "Média de Satisfação");
        dataSet.setColor(Color.rgb(33, 150, 243));
        dataSet.setValueTextColor(Color.BLACK);
        dataSet.setValueTextSize(12f);
        dataSet.setLineWidth(3f);
        dataSet.setCircleRadius(5f);
        dataSet.setCircleColor(Color.rgb(33, 150, 243));
        dataSet.setDrawValues(true);

        LineData lineData = new LineData(dataSet);
        chartEvolucao.setData(lineData);
        chartEvolucao.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chartEvolucao.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        chartEvolucao.getXAxis().setTextSize(12f);
        chartEvolucao.getAxisLeft().setAxisMinimum(0f);
        chartEvolucao.getAxisLeft().setAxisMaximum(4f);
        chartEvolucao.getAxisLeft().setTextSize(12f);
        chartEvolucao.getLegend().setTextSize(12f);
        chartEvolucao.getDescription().setEnabled(false);
        chartEvolucao.invalidate();
    }

    private void processarSatisfacaoHorario(Map<String, Float> satisfacaoPorHorario) {
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        int index = 0;

        for (Map.Entry<String, Float> entry : satisfacaoPorHorario.entrySet()) {
            entries.add(new BarEntry(index, entry.getValue()));
            labels.add(entry.getKey());
            index++;
        }

        if (entries.isEmpty()) {
            chartSatisfacaoHorario.setVisibility(View.GONE);
            return;
        }

        chartSatisfacaoHorario.setVisibility(View.VISIBLE);
        BarDataSet dataSet = new BarDataSet(entries, "Média de Satisfação");
        dataSet.setColors(new int[]{Color.rgb(76, 175, 80), Color.rgb(244, 67, 54), Color.rgb(255, 193, 7)});
        dataSet.setValueTextSize(12f);

        BarData barData = new BarData(dataSet);
        chartSatisfacaoHorario.setData(barData);
        chartSatisfacaoHorario.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chartSatisfacaoHorario.getXAxis().setTextSize(12f);
        chartSatisfacaoHorario.getAxisLeft().setAxisMinimum(0f);
        chartSatisfacaoHorario.getAxisLeft().setAxisMaximum(4f);
        chartSatisfacaoHorario.getAxisLeft().setTextSize(12f);
        chartSatisfacaoHorario.getLegend().setTextSize(12f);
        chartSatisfacaoHorario.getDescription().setEnabled(false);
        chartSatisfacaoHorario.setFitBars(true);
        chartSatisfacaoHorario.invalidate();
    }

    private void processarComparacaoSemanal(float mediaSemanaPrior, float mediaSemanaPosterior) {
        List<BarEntry> entries = new ArrayList<>();
        entries.add(new BarEntry(0, mediaSemanaPrior));
        entries.add(new BarEntry(1, mediaSemanaPosterior));

        List<String> labels = new ArrayList<>();
        labels.add("Semana Anterior");
        labels.add("Semana Atual");

        BarDataSet dataSet = new BarDataSet(entries, "Média de Satisfação");
        dataSet.setColors(new int[]{Color.rgb(158, 158, 158), Color.rgb(33, 150, 243)});
        dataSet.setValueTextSize(12f);

        BarData barData = new BarData(dataSet);
        chartComparacaoSemanal.setData(barData);
        chartComparacaoSemanal.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        chartComparacaoSemanal.getXAxis().setTextSize(12f);
        chartComparacaoSemanal.getAxisLeft().setAxisMinimum(0f);
        chartComparacaoSemanal.getAxisLeft().setAxisMaximum(4f);
        chartComparacaoSemanal.getAxisLeft().setTextSize(12f);
        chartComparacaoSemanal.getLegend().setTextSize(12f);
        chartComparacaoSemanal.getDescription().setEnabled(false);
        chartComparacaoSemanal.setFitBars(true);
        chartComparacaoSemanal.invalidate();
    }
}
