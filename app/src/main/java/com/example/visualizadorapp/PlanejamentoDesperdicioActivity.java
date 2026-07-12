package com.example.visualizadorapp;

import android.graphics.Color;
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

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.ReceitaIngredientesSugeridos;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PlanejamentoDesperdicioActivity extends AppCompatActivity {

    private DatabaseReference database;
    private EditText edtData, edtPessoas;
    private Spinner spinnerTurno;
    private LinearLayout containerItens;
    private TextView txtResultado;
    private final List<ItemViewHolder> itens = new ArrayList<>();
    private final Map<String, HistoricoItem> historicoPorItem = new HashMap<>();
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_planejamento_desperdicio);

        database = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/").getReference();
        inicializarComponentes();
        EmpresaContext.carregarEmpresaIdUsuarioAtual(empresaId -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            carregarHistorico();
        });
        adicionarItem("", 0f, "kg", 0f);
    }

    private void inicializarComponentes() {
        edtData = findViewById(R.id.edtDataPlanejamento);
        edtPessoas = findViewById(R.id.edtPessoasPlanejamento);
        spinnerTurno = findViewById(R.id.spinnerTurnoPlanejamento);
        containerItens = findViewById(R.id.containerItensPlanejamento);
        txtResultado = findViewById(R.id.txtResultadoPlanejamento);

        Button btnVoltar = findViewById(R.id.btnVoltarPlanejamento);
        Button btnCarregar = findViewById(R.id.btnCarregarCardapioPlanejamento);
        Button btnAdicionar = findViewById(R.id.btnAdicionarItemPlanejamento);
        Button btnSalvar = findViewById(R.id.btnSalvarPlanejamento);
        Button btnPlanoSemanal = findViewById(R.id.btnPlanoSemanalPlanejamento);

        edtData.setText(getHoje());
        edtPessoas.setText("0");

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"TARDE", "NOITE"}
        );
        spinnerTurno.setAdapter(adapter);

        btnVoltar.setOnClickListener(v -> finish());
        btnCarregar.setOnClickListener(v -> carregarItensDoCardapio());
        btnAdicionar.setOnClickListener(v -> adicionarItem("", 0f, "kg", 0f));
        btnSalvar.setOnClickListener(v -> salvarPlanejamento());
        btnPlanoSemanal.setOnClickListener(v -> carregarPlanoSemanal());
    }

    private void adicionarItem(String nome, float qtdPorPessoa, String unidade, float desperdicio) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(Color.WHITE);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.setMargins(0, dp(10), 0, 0);
        card.setLayoutParams(cardParams);

        EditText edtNome = criarCampo("Item ou ingrediente", InputType.TYPE_CLASS_TEXT);
        EditText edtQtdPessoa = criarCampo("Quantidade por pessoa", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText edtUnidade = criarCampo("Unidade: kg, g, L, un", InputType.TYPE_CLASS_TEXT);
        EditText edtDesperdicio = criarCampo("Desperdicio no turno", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Button btnRemover = new Button(this);

        edtNome.setText(nome);
        if (qtdPorPessoa > 0) edtQtdPessoa.setText(formatarNumero(qtdPorPessoa));
        edtUnidade.setText(unidade != null && !unidade.trim().isEmpty() ? unidade : "kg");
        if (desperdicio > 0) edtDesperdicio.setText(formatarNumero(desperdicio));

        btnRemover.setText("Remover item");
        btnRemover.setAllCaps(false);
        btnRemover.setBackgroundColor(Color.parseColor("#B71C1C"));
        btnRemover.setTextColor(Color.WHITE);

        card.addView(edtNome);
        card.addView(edtQtdPessoa);
        card.addView(edtUnidade);
        card.addView(edtDesperdicio);
        card.addView(btnRemover);
        containerItens.addView(card);

        ItemViewHolder holder = new ItemViewHolder(card, edtNome, edtQtdPessoa, edtUnidade, edtDesperdicio);
        itens.add(holder);
        btnRemover.setOnClickListener(v -> {
            containerItens.removeView(card);
            itens.remove(holder);
        });
    }

    private EditText criarCampo(String hint, int inputType) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setInputType(inputType);
        editText.setTextSize(15);
        editText.setSingleLine(true);
        return editText;
    }

    private void carregarItensDoCardapio() {
        String data = getDataInformada();
        String turno = getTurnoInformado();
        txtResultado.setText("Carregando cardapio...");

        empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(data).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                DataSnapshot fonte = snapshot.child(turno.toLowerCase(Locale.ROOT)).exists()
                        ? snapshot.child(turno.toLowerCase(Locale.ROOT))
                        : snapshot;

                containerItens.removeAllViews();
                itens.clear();
                adicionarItensCardapio(fonte.child("pratoPrincipal").getValue(String.class));
                adicionarItensCardapio(fonte.child("guarnicao").getValue(String.class));
                adicionarItensCardapio(fonte.child("acompanhamento").getValue(String.class));
                adicionarItensCardapio(fonte.child("salada").getValue(String.class));
                adicionarItensCardapio(fonte.child("sobremesa").getValue(String.class));

                if (itens.isEmpty()) {
                    adicionarItem("", 0f, "kg", 0f);
                    txtResultado.setText("Nao encontrei itens no cardapio desse turno. Voce pode preencher manualmente.");
                } else {
                    txtResultado.setText("Itens carregados. Ajuste quantidade por pessoa e desperdicio se precisar.");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                txtResultado.setText("Nao foi possivel carregar o cardapio agora.");
            }
        });
    }

    private void adicionarItensCardapio(String itemCardapio) {
        if (itemCardapio == null || itemCardapio.trim().isEmpty()) return;

        List<ReceitaIngredientesSugeridos.ItemReceita> receita =
                ReceitaIngredientesSugeridos.sugerirIngredientes(itemCardapio);
        if (receita.isEmpty()) {
            adicionarItem(itemCardapio.trim(), 0f, "un", 0f);
            return;
        }

        for (ReceitaIngredientesSugeridos.ItemReceita item : receita) {
            adicionarItem(item.nome, item.quantidadeBase / ReceitaIngredientesSugeridos.REFEICOES_BASE,
                    item.unidade, 0f);
        }
    }

    private void salvarPlanejamento() {
        int pessoas = getPessoas();
        if (pessoas <= 0) {
            Toast.makeText(this, "Informe a quantidade de pessoas.", Toast.LENGTH_SHORT).show();
            return;
        }

        String data = getDataInformada();
        String turno = getTurnoInformado();
        String responsavel = getResponsavel();
        DatabaseReference ref = empresaNode(FirebaseConstants.NODE_PLANEJAMENTO_DESPERDICIO).child(data).child(turno);

        Map<String, Object> dadosTurno = new HashMap<>();
        dadosTurno.put("data", data);
        dadosTurno.put("turno", turno);
        dadosTurno.put("pessoas", pessoas);
        dadosTurno.put("responsavel", responsavel);
        dadosTurno.put("atualizadoEm", System.currentTimeMillis());

        Map<String, Object> itensMap = new HashMap<>();
        StringBuilder resumo = new StringBuilder();
        resumo.append("Plano do turno ").append(turno).append(" em ").append(data).append("\n");
        resumo.append("Pessoas previstas: ").append(pessoas).append("\n\n");

        for (ItemViewHolder item : itens) {
            String nome = item.edtNome.getText().toString().trim();
            if (nome.isEmpty()) continue;

            float qtdPessoa = parseFloat(item.edtQtdPessoa.getText().toString());
            float desperdicio = parseFloat(item.edtDesperdicio.getText().toString());
            String unidade = item.edtUnidade.getText().toString().trim();
            float quantidadeBase = qtdPessoa * pessoas;
            HistoricoItem historico = historicoPorItem.get(getItemKey(nome));
            float ajuste = calcularAjusteHistorico(historico);
            float quantidadeSeparar = Math.max(quantidadeBase - ajuste, 0);
            String sugestao = montarSugestao(nome, desperdicio, quantidadeBase, ajuste, historico, unidade);

            Map<String, Object> dadosItem = new HashMap<>();
            dadosItem.put("nome", nome);
            dadosItem.put("quantidadePorPessoa", qtdPessoa);
            dadosItem.put("unidade", unidade);
            dadosItem.put("desperdicio", desperdicio);
            dadosItem.put("quantidadeBase", quantidadeBase);
            dadosItem.put("quantidadeSeparar", quantidadeSeparar);
            dadosItem.put("sugestao", sugestao);
            itensMap.put(getItemKey(nome), dadosItem);

            resumo.append(nome).append(": separar ")
                    .append(formatarNumero(quantidadeSeparar)).append(" ").append(unidade)
                    .append(" | por pessoa: ").append(formatarNumero(qtdPessoa)).append(" ").append(unidade)
                    .append("\n").append(sugestao).append("\n\n");
        }

        dadosTurno.put("itens", itensMap);
        ref.setValue(dadosTurno).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                txtResultado.setText(resumo.toString());
                Toast.makeText(this, "Planejamento salvo.", Toast.LENGTH_SHORT).show();
                carregarHistorico();
            } else {
                Toast.makeText(this, "Nao foi possivel salvar.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void carregarHistorico() {
        empresaNode(FirebaseConstants.NODE_PLANEJAMENTO_DESPERDICIO).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                historicoPorItem.clear();
                for (DataSnapshot diaSnap : snapshot.getChildren()) {
                    for (DataSnapshot turnoSnap : diaSnap.getChildren()) {
                        int pessoas = getInt(turnoSnap.child("pessoas"));
                        if (pessoas <= 0) continue;
                        for (DataSnapshot itemSnap : turnoSnap.child("itens").getChildren()) {
                            String nome = itemSnap.child("nome").getValue(String.class);
                            float desperdicio = getFloat(itemSnap.child("desperdicio"));
                            float qtdPessoa = getFloat(itemSnap.child("quantidadePorPessoa"));
                            if (nome == null || qtdPessoa <= 0) continue;
                            String key = getItemKey(nome);
                            HistoricoItem item = historicoPorItem.containsKey(key)
                                    ? historicoPorItem.get(key) : new HistoricoItem();
                            item.totalDesperdicio += desperdicio;
                            item.totalPlanejado += qtdPessoa * pessoas;
                            item.registros++;
                            historicoPorItem.put(key, item);
                        }
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }

    private void carregarPlanoSemanal() {
        txtResultado.setText("Carregando plano semanal...");
        empresaNode(FirebaseConstants.NODE_PLANEJAMENTO_DESPERDICIO).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                StringBuilder plano = new StringBuilder("Plano semanal para o estoque\n\n");
                Calendar calendar = Calendar.getInstance();
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

                for (int i = 0; i < 7; i++) {
                    String data = sdf.format(calendar.getTime());
                    plano.append(data).append("\n");
                    adicionarTurnoAoPlano(plano, snapshot.child(data).child("TARDE"), "TARDE");
                    adicionarTurnoAoPlano(plano, snapshot.child(data).child("NOITE"), "NOITE");
                    plano.append("\n");
                    calendar.add(Calendar.DAY_OF_MONTH, 1);
                }

                txtResultado.setText(plano.toString());
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                txtResultado.setText("Nao foi possivel carregar o plano semanal.");
            }
        });
    }

    private void adicionarTurnoAoPlano(StringBuilder plano, DataSnapshot turnoSnap, String turno) {
        if (!turnoSnap.exists()) {
            plano.append("  ").append(turno).append(": sem planejamento salvo\n");
            return;
        }

        int pessoas = getInt(turnoSnap.child("pessoas"));
        plano.append("  ").append(turno).append(" - ").append(pessoas).append(" pessoas\n");

        for (DataSnapshot itemSnap : turnoSnap.child("itens").getChildren()) {
            String nome = itemSnap.child("nome").getValue(String.class);
            String unidade = itemSnap.child("unidade").getValue(String.class);
            float qtd = getFloat(itemSnap.child("quantidadeSeparar"));
            if (nome != null) {
                plano.append("    - ").append(nome).append(": ")
                        .append(formatarNumero(qtd)).append(" ")
                        .append(unidade != null ? unidade : "").append("\n");
            }
        }
    }

    private String montarSugestao(String nome, float desperdicio, float base, float ajuste,
                                  HistoricoItem historico, String unidade) {
        if (base <= 0) return "Sugestao: informar quantidade por pessoa para calcular melhor.";
        float percentualAtual = desperdicio / base;
        if (percentualAtual >= 0.15f) {
            return "Sugestao: desperdicio alto hoje; revisar preparo de " + nome + " no proximo turno.";
        }
        if (historico != null && historico.getPercentualDesperdicio() >= 0.10f) {
            return "Sugestao: historico indica sobra. Reduzi " + formatarNumero(ajuste) + " " + unidade + " na separacao.";
        }
        return "Sugestao: manter padrao atual e acompanhar sobras.";
    }

    private float calcularAjusteHistorico(HistoricoItem historico) {
        if (historico == null || historico.registros < 2) return 0f;
        float percentual = historico.getPercentualDesperdicio();
        if (percentual < 0.08f) return 0f;
        return historico.getMediaDesperdicio() * 0.5f;
    }

    private int getPessoas() {
        return (int) parseFloat(edtPessoas.getText().toString());
    }

    private String getDataInformada() {
        String data = edtData.getText().toString().trim();
        return data.isEmpty() ? getHoje() : data;
    }

    private String getTurnoInformado() {
        return spinnerTurno.getSelectedItem().toString();
    }

    private String getResponsavel() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getUid() : "sem_usuario";
    }

    private String getHoje() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                .format(Calendar.getInstance().getTime());
    }

    private float parseFloat(String value) {
        if (value == null) return 0f;
        try {
            return Float.parseFloat(value.replace(",", ".").trim());
        } catch (Exception e) {
            return 0f;
        }
    }

    private static float getFloat(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        if (value instanceof Number) return ((Number) value).floatValue();
        if (value instanceof String) {
            try {
                return Float.parseFloat(((String) value).replace(",", ".").trim());
            } catch (Exception ignored) {
                return 0f;
            }
        }
        return 0f;
    }

    private static int getInt(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        if (value instanceof Number) return ((Number) value).intValue();
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (Exception ignored) {
                return 0;
            }
        }
        return 0;
    }

    private String formatarNumero(float valor) {
        if (valor == (long) valor) return String.valueOf((long) valor);
        return String.format(Locale.getDefault(), "%.2f", valor);
    }

    private String getItemKey(String nome) {
        String key = ReceitaIngredientesSugeridos.normalizar(nome)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return key.isEmpty() ? "item" : key;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private DatabaseReference empresaNode(String node) {
        return database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual))
                .child(node);
    }

    private static class ItemViewHolder {
        final View root;
        final EditText edtNome;
        final EditText edtQtdPessoa;
        final EditText edtUnidade;
        final EditText edtDesperdicio;

        ItemViewHolder(View root, EditText edtNome, EditText edtQtdPessoa,
                       EditText edtUnidade, EditText edtDesperdicio) {
            this.root = root;
            this.edtNome = edtNome;
            this.edtQtdPessoa = edtQtdPessoa;
            this.edtUnidade = edtUnidade;
            this.edtDesperdicio = edtDesperdicio;
        }
    }

    private static class HistoricoItem {
        float totalDesperdicio;
        float totalPlanejado;
        int registros;

        float getPercentualDesperdicio() {
            return totalPlanejado <= 0 ? 0f : totalDesperdicio / totalPlanejado;
        }

        float getMediaDesperdicio() {
            return registros <= 0 ? 0f : totalDesperdicio / registros;
        }
    }
}
