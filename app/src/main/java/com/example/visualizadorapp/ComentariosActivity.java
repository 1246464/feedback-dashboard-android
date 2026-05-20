package com.example.visualizadorapp;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.visualizadorapp.viewmodel.ComentariosViewModel;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ComentariosActivity extends AppCompatActivity {

    private ComentariosViewModel viewModel;

    private Spinner spinnerData;
    private ListView listViewComentarios;
    private TextView txtSemComentarios;
    private ArrayAdapter<String> spinnerAdapter;
    private ArrayAdapter<String> comentariosAdapter;
    private List<String> datasDisponiveis = new ArrayList<>();
    private List<String> comentariosFormatados = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_comentarios);

        viewModel = new ViewModelProvider(this).get(ComentariosViewModel.class);

        spinnerData = findViewById(R.id.spinnerDataComentarios);
        listViewComentarios = findViewById(R.id.listViewComentarios);
        txtSemComentarios = findViewById(R.id.txtSemComentarios);

        configurarSpinner();
        configurarListView();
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
                    viewModel.carregarComentarios(datasDisponiveis.get(position));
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
