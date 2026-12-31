package com.example.visualizadorapp;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.ExcelExportHelper;
import com.example.visualizadorapp.viewmodel.ComentariosViewModel;

import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ComentariosActivity extends AppCompatActivity {

    private ComentariosViewModel viewModel;

    private Spinner spinnerData;
    private Button btnExportar;
    private ListView listViewComentarios;
    private TextView txtSemComentarios;
    private ArrayAdapter<String> spinnerAdapter;
    private ArrayAdapter<String> comentariosAdapter;
    private List<String> datasDisponiveis = new ArrayList<>();
    private List<String> comentariosFormatados = new ArrayList<>();
    private List<ComentariosViewModel.ComentarioItem> comentariosAtuais = new ArrayList<>();
    private String dataSelecionadaAtual;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_comentarios);

        viewModel = new ViewModelProvider(this).get(ComentariosViewModel.class);

        spinnerData = findViewById(R.id.spinnerDataComentarios);
        btnExportar = findViewById(R.id.btnExportarComentarios);
        listViewComentarios = findViewById(R.id.listViewComentarios);
        txtSemComentarios = findViewById(R.id.txtSemComentarios);

        configurarSpinner();
        configurarExportacao();
        configurarListView();
        observarViewModel();
        EmpresaContext.carregarEmpresaIdUsuarioAtual(viewModel::configurarEmpresa);
    }

    // -----------------------------------------------------------------------
    // ViewModel observation
    // -----------------------------------------------------------------------

    private void observarViewModel() {
        viewModel.getDatasDisponiveis().observe(this, datas -> {
            datasDisponiveis.clear();
            datasDisponiveis.addAll(datas);
            if (datas.isEmpty()) {
                txtSemComentarios.setVisibility(View.VISIBLE);
                txtSemComentarios.setText("Nenhuma avaliação encontrada");
            }
            spinnerAdapter.notifyDataSetChanged();
        });

        viewModel.getSemDados().observe(this, semDados -> {
            if (Boolean.TRUE.equals(semDados)) {
                txtSemComentarios.setVisibility(View.VISIBLE);
                listViewComentarios.setVisibility(View.GONE);
            }
        });

        viewModel.getErro().observe(this, erro -> {
            if (erro != null && !erro.isEmpty()) {
                Toast.makeText(this, erro, Toast.LENGTH_SHORT).show();
            }
        });

        viewModel.getComentarios().observe(this, items -> {
            comentariosFormatados.clear();
            comentariosAtuais.clear();
            if (items != null) {
                comentariosAtuais.addAll(items);
            }
            SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());

            for (ComentariosViewModel.ComentarioItem item : items) {
                String emoji = getEmojiPorNivel(item.nivel);
                StringBuilder sb = new StringBuilder();
                sb.append(emoji).append(" ").append(item.nivel != null ? item.nivel : "Sem avaliação");
                sb.append("\nSetor: ").append(item.setor != null ? item.setor : "Não informado");

                if (item.comentario != null && !item.comentario.trim().isEmpty()) {
                    sb.append("\n💬 ").append(item.comentario);
                }
                if (item.timestamp != null) {
                    sb.append("\n🕐 ").append(sdf.format(new Date(item.timestamp)));
                }
                comentariosFormatados.add(sb.toString());
            }

            if (comentariosFormatados.isEmpty()) {
                txtSemComentarios.setVisibility(View.VISIBLE);
                txtSemComentarios.setText("Nenhum comentário para esta data");
                listViewComentarios.setVisibility(View.GONE);
            } else {
                txtSemComentarios.setVisibility(View.GONE);
                listViewComentarios.setVisibility(View.VISIBLE);
            }
            comentariosAdapter.notifyDataSetChanged();
        });
    }

    // -----------------------------------------------------------------------
    // UI setup
    // -----------------------------------------------------------------------

    private void configurarSpinner() {
        spinnerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, datasDisponiveis);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerData.setAdapter(spinnerAdapter);

        spinnerData.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!datasDisponiveis.isEmpty()) {
                    dataSelecionadaAtual = datasDisponiveis.get(position);
                    viewModel.carregarComentarios(dataSelecionadaAtual);
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void configurarListView() {
        comentariosAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, comentariosFormatados);
        listViewComentarios.setAdapter(comentariosAdapter);
    }

    private void configurarExportacao() {
        btnExportar.setOnClickListener(v -> exportarComentarios());
    }

    private void exportarComentarios() {
        if (comentariosAtuais.isEmpty()) {
            Toast.makeText(this, "Nenhum comentário carregado para exportar", Toast.LENGTH_SHORT).show();
            return;
        }

        try (Workbook workbook = new XSSFWorkbook()) {
            ExcelExportHelper.adicionarAba(workbook, "Comentarios", montarLinhasComentarios());
            String destino = ExcelExportHelper.salvarEmDownloads(this, workbook,
                    "comentarios_" + (dataSelecionadaAtual != null ? dataSelecionadaAtual : "geral"));
            Toast.makeText(this, "Excel salvo em " + destino, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao exportar: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private List<List<String>> montarLinhasComentarios() {
        List<List<String>> linhas = new ArrayList<>();
        linhas.add(Arrays.asList("Data", "Horário", "Nível", "Setor", "Comentário"));
        SimpleDateFormat hora = new SimpleDateFormat("HH:mm", Locale.getDefault());
        for (ComentariosViewModel.ComentarioItem item : comentariosAtuais) {
            linhas.add(Arrays.asList(
                    dataSelecionadaAtual != null ? dataSelecionadaAtual : "",
                    item.timestamp != null ? hora.format(new Date(item.timestamp)) : "",
                    item.nivel != null ? item.nivel : "",
                    item.setor != null ? item.setor : "",
                    item.comentario != null ? item.comentario : ""
            ));
        }
        return linhas;
    }

    // -----------------------------------------------------------------------
    // Helpers de apresentação
    // -----------------------------------------------------------------------

    private String getEmojiPorNivel(String nivel) {
        if (nivel == null) return "❓";
        nivel = nivel.replaceAll("[^a-zA-ZÀ-ÿ\\s]", "").trim();
        switch (nivel) {
            case "Ruim":    return "😞";
            case "Regular": return "😐";
            case "Bom":     return "😊";
            case "Ótimo":   return "😍";
            default:        return "❓";
        }
    }
}
