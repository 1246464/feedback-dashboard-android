package com.example.visualizadorapp;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.DateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;

/** Exercita a distribuição offline com duas pessoas fictícias no mesmo leito. */
public class CensoPilotoActivity extends AppCompatActivity {
    private static final String ENTREGA = "ENTREGA";
    private static final String DIETA = "DIETA";
    private static final String NAO_ENTREGUE = "NAO_ENTREGUE";

    private final List<Pessoa> pessoas = Arrays.asList(
            new Pessoa("censo_demo_3", R.string.censo_piloto_paciente),
            new Pessoa("censo_demo_4", R.string.censo_piloto_acompanhante));
    private final DateFormat formatoData = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
    private SharedPreferences storage;
    private LinearLayout lista;

    private static class Pessoa {
        final String id;
        final int nome;

        Pessoa(String id, @StringRes int nome) {
            this.id = id;
            this.nome = nome;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_censo_alimentar);
        storage = getSharedPreferences("censo_piloto_v1", MODE_PRIVATE);
        lista = findViewById(R.id.censusList);
        findViewById(R.id.btnCensusBack).setOnClickListener(view -> finish());
        text(R.id.txtCensusContext).setText(R.string.censo_piloto_contexto);
        text(R.id.txtCensusNotice).setText(R.string.censo_piloto_aviso);
        text(R.id.txtCensusTotal).setText(R.string.censo_piloto_total);
        findViewById(R.id.progressCensus).setVisibility(View.GONE);
        findViewById(R.id.txtCensusEmpty).setVisibility(View.GONE);
        Spinner refeicao = findViewById(R.id.spinnerCensusMeal);
        refeicao.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                Collections.singletonList(getString(R.string.censo_piloto_almoco))));
        refeicao.setEnabled(false);
        render();
    }

    private void render() {
        lista.removeAllViews();
        try {
            int entregas = 0;
            int pendentes = 0;
            for (Pessoa pessoa : pessoas) {
                JSONArray eventos = eventos(pessoa);
                int entregasPessoa = 0;
                boolean atendimentoRegistrado = false;
                String dieta = getString(R.string.censo_piloto_geral);
                for (int index = 0; index < eventos.length(); index++) {
                    JSONObject evento = eventos.getJSONObject(index);
                    switch (evento.getString("tipo")) {
                        case DIETA:
                            dieta = evento.getString("dieta");
                            break;
                        case ENTREGA:
                            entregasPessoa++;
                            atendimentoRegistrado = true;
                            break;
                        case NAO_ENTREGUE:
                            atendimentoRegistrado = true;
                            break;
                    }
                }
                entregas += entregasPessoa;
                if (!atendimentoRegistrado) pendentes++;
                lista.addView(card(pessoa, eventos, dieta, entregasPessoa));
            }
            text(R.id.txtCensusPending).setText(getString(R.string.censo_piloto_pendentes, pendentes));
            text(R.id.txtCensusServed).setText(getString(R.string.censo_piloto_entregas, entregas));
        } catch (JSONException error) {
            lista.removeAllViews();
            text(R.id.txtCensusEmpty).setText(R.string.censo_piloto_erro);
            text(R.id.txtCensusEmpty).setVisibility(View.VISIBLE);
        }
    }

    private View card(Pessoa pessoa, JSONArray eventos, String dieta, int entregas) throws JSONException {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.manager_card_background);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(10), 0, 0);
        card.setLayoutParams(params);

        addText(card, getString(pessoa.nome), true);
        addText(card, getString(R.string.censo_piloto_leito), false);
        addText(card, getString(R.string.censo_piloto_agora, dieta), true);
        addText(card, getResources().getQuantityString(R.plurals.censo_piloto_contagem, entregas, entregas), true);
        if (eventos.length() == 0) addText(card, getString(R.string.censo_piloto_sem_historico), false);
        for (int index = eventos.length() - 1; index >= 0; index--) {
            JSONObject evento = eventos.getJSONObject(index);
            int label = R.string.censo_piloto_evento_nao_entregue;
            if (DIETA.equals(evento.getString("tipo"))) label = R.string.censo_piloto_evento_dieta;
            if (ENTREGA.equals(evento.getString("tipo"))) label = R.string.censo_piloto_evento_entrega;
            String description = getString(R.string.censo_piloto_evento, getString(label),
                    evento.getString("dieta"), formatoData.format(new Date(evento.getLong("em"))),
                    evento.getString("por"));
            String motivo = evento.optString("motivo");
            addText(card, motivo.isEmpty() ? description : description + "\n" + motivo, false);
        }

        addAction(card, R.string.censo_piloto_entregar, () -> new AlertDialog.Builder(this)
                .setTitle(R.string.censo_piloto_entregar)
                .setMessage(getString(R.string.censo_piloto_confirmar_entrega,
                        getString(pessoa.nome), getString(R.string.censo_piloto_leito), dieta))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.censo_piloto_confirmar, (dialog, which) -> save(pessoa, ENTREGA, dieta, ""))
                .show());
        addAction(card, R.string.censo_piloto_trocar, () ->
                ask(R.string.censo_piloto_nova_dieta, dieta, 80, value -> {
                    if (!value.equals(dieta)) save(pessoa, DIETA, value, "");
                }));
        addAction(card, R.string.censo_piloto_nao_entregar, () ->
                ask(R.string.censo_piloto_motivo, "", 160, value -> save(pessoa, NAO_ENTREGUE, dieta, value)));
        return card;
    }

    private JSONArray eventos(Pessoa pessoa) throws JSONException {
        return new JSONArray(storage.getString(pessoa.id, "[]"));
    }

    private void save(Pessoa pessoa, String tipo, String dieta, String motivo) {
        try {
            JSONArray history = eventos(pessoa);
            history.put(new JSONObject()
                    .put("tipo", tipo)
                    .put("dieta", dieta)
                    .put("motivo", motivo)
                    .put("em", System.currentTimeMillis())
                    .put("por", getString(R.string.censo_piloto_operador)));
            if (storage.edit().putString(pessoa.id, history.toString()).commit()) {
                render();
                Toast.makeText(this, R.string.censo_piloto_salvo, Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (JSONException error) {
            android.util.Log.w("CensoPiloto", "Erro ao salvar evento fictício", error);
        }
        Toast.makeText(this, R.string.censo_piloto_erro, Toast.LENGTH_LONG).show();
    }

    private void ask(@StringRes int title, String current, int maxLength, Consumer<String> confirm) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setText(current);
        input.setSelectAllOnFocus(true);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.censo_piloto_confirmar, null)
                .create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String value = input.getText().toString().trim();
                    if (value.isEmpty() || value.length() > maxLength) {
                        input.setError(getString(R.string.censo_piloto_validacao, maxLength));
                        return;
                    }
                    dialog.dismiss();
                    confirm.accept(value);
                }));
        dialog.show();
    }

    private TextView text(int id) {
        return findViewById(id);
    }

    private void addText(LinearLayout parent, String value, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(bold ? 16 : 14);
        text.setPadding(0, dp(6), 0, dp(2));
        if (bold) text.setTypeface(text.getTypeface(), android.graphics.Typeface.BOLD);
        parent.addView(text);
    }

    private void addAction(LinearLayout parent, @StringRes int label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(view -> action.run());
        parent.addView(button);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
