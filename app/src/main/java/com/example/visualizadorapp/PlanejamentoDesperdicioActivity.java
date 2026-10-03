package com.example.visualizadorapp;

import android.graphics.Color;
import android.app.DatePickerDialog;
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
import com.example.visualizadorapp.utils.PlanejamentoInteligente;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.PadroesOperacionais;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class PlanejamentoDesperdicioActivity extends AppCompatActivity {

    private DatabaseReference database;
    private EditText edtData, edtPessoas;
    private Spinner spinnerTurno;
    private LinearLayout containerItens;
    private TextView txtResultado;
    private final List<ItemViewHolder> itens = new ArrayList<>();
    private final List<String> catalogoIngredientes = new ArrayList<>(PadroesOperacionais.INGREDIENTES_BASE);
    private final List<PlanejamentoInteligente.Observacao> historico = new ArrayList<>();
    private String unidadeIdAtual;
    private boolean historicoCarregado;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_planejamento_desperdicio);

        database = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/").getReference();
        inicializarComponentes();
        EmpresaContext.carregarEmpresaIdUsuarioAtual(empresaId -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
            if (user == null) { finish(); return; }
            database.child("usuarios").child(user.getUid()).child("unidadeId").get()
                    .addOnSuccessListener(snapshot -> {
                        unidadeIdAtual = snapshot.getValue(String.class);
                        if (unidadeIdAtual == null || unidadeIdAtual.trim().isEmpty()) {
                            txtResultado.setText("Vincule sua conta a uma unidade operacional para planejar.");
                            return;
                        }
                        carregarHistorico();
                        carregarCatalogoIngredientes();
                    }).addOnFailureListener(e -> txtResultado.setText("Não foi possível validar sua unidade. Reabra a tela para tentar novamente."));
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
                PadroesOperacionais.TURNOS_PLANEJAMENTO
        );
        spinnerTurno.setAdapter(adapter);

        edtData.setFocusable(false);
        edtData.setClickable(true);
        edtData.setOnClickListener(v -> mostrarCalendario());

        btnVoltar.setOnClickListener(v -> finish());
        btnCarregar.setOnClickListener(v -> carregarItensDoCardapio());
        btnAdicionar.setOnClickListener(v -> adicionarItem("", 0f, "kg", 0f));
        btnSalvar.setOnClickListener(v -> salvarPlanejamento());
        findViewById(R.id.btnFecharPlanejamento).setOnClickListener(v -> fecharTurno());
        btnPlanoSemanal.setOnClickListener(v -> carregarPlanoSemanal());
    }

    private void adicionarItem(String nome, float qtdPorPessoa, String unidade, float desperdicio) {
        LinearLayout card = new LinearLayout(containerItens.getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.manager_card_background);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.setMargins(0, dp(10), 0, 0);
        card.setLayoutParams(cardParams);

        Spinner spinnerNome = criarSpinnerItem(nome);
        EditText edtQtdPessoa = criarCampo("Quantidade por pessoa", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Spinner spinnerUnidade = criarSpinnerUnidade(unidade);
        EditText edtDesperdicio = criarCampo("Desperdicio no turno", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Button btnRemover = new Button(containerItens.getContext());

        if (qtdPorPessoa > 0) edtQtdPessoa.setText(formatarNumero(qtdPorPessoa));
        if (desperdicio > 0) edtDesperdicio.setText(formatarNumero(desperdicio));

        btnRemover.setText("Remover item");
        btnRemover.setAllCaps(false);
        btnRemover.setBackgroundColor(Color.parseColor("#B71C1C"));
        btnRemover.setTextColor(Color.WHITE);

        card.addView(criarRotulo("Item ou ingrediente"));
        card.addView(spinnerNome);
        card.addView(edtQtdPessoa);
        card.addView(criarRotulo("Unidade de medida"));
        card.addView(spinnerUnidade);
        // As sobras reais são informadas somente no fechamento do turno.
        card.addView(btnRemover);
        containerItens.addView(card);

        ItemViewHolder holder = new ItemViewHolder(card, spinnerNome, edtQtdPessoa, spinnerUnidade, edtDesperdicio);
        itens.add(holder);
        btnRemover.setOnClickListener(v -> {
            containerItens.removeView(card);
            itens.remove(holder);
        });
    }

    private EditText criarCampo(String hint, int inputType) {
        EditText editText = new EditText(containerItens.getContext());
        editText.setHint(hint);
        editText.setInputType(inputType);
        editText.setTextSize(15);
        editText.setSingleLine(true);
        return editText;
    }

    private TextView criarRotulo(String texto) {
        TextView label = new TextView(containerItens.getContext());
        label.setText(texto);
        label.setTextSize(13);
        label.setTextColor(Color.parseColor("#374151"));
        label.setPadding(0, dp(8), 0, dp(3));
        return label;
    }

    private Spinner criarSpinnerItem(String valorAtual) {
        String atual = PadroesOperacionais.normalizarNomeLivre(valorAtual);
        List<String> opcoes = criarOpcoesItem(atual);
        Spinner spinner = criarSpinner(opcoes);
        selecionarSpinner(spinner, atual, 0);
        return spinner;
    }

    private List<String> criarOpcoesItem(String valorAtual) {
        List<String> opcoes = new ArrayList<>();
        opcoes.add("Selecione o item");
        opcoes.addAll(catalogoIngredientes);
        if (!valorAtual.isEmpty() && PadroesOperacionais.opcaoCanonica(valorAtual, opcoes) == null) {
            opcoes.add(valorAtual);
        }
        return opcoes;
    }

    private void carregarCatalogoIngredientes() {
        empresaNode(FirebaseConstants.NODE_INGREDIENTES)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        catalogoIngredientes.clear();
                        catalogoIngredientes.addAll(PadroesOperacionais.INGREDIENTES_BASE);
                        for (DataSnapshot item : snapshot.getChildren()) {
                            adicionarAoCatalogo(item.child("nomeIngrediente").getValue(String.class));
                        }
                        atualizarSeletoresDeItem();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        // A lista-base continua disponível quando o catálogo remoto falha.
                    }
                });
    }

    private void adicionarAoCatalogo(String nome) {
        String normalizado = PadroesOperacionais.normalizarNomeLivre(nome);
        if (normalizado.isEmpty()) return;
        for (String existente : catalogoIngredientes) {
            if (ReceitaIngredientesSugeridos.normalizar(existente)
                    .equals(ReceitaIngredientesSugeridos.normalizar(normalizado))) return;
        }
        catalogoIngredientes.add(normalizado);
    }

    private void atualizarSeletoresDeItem() {
        for (ItemViewHolder item : itens) {
            String atual = item.spinnerNome.getSelectedItem() == null ? ""
                    : String.valueOf(item.spinnerNome.getSelectedItem());
            ArrayAdapter<String> adapter = new ArrayAdapter<>(containerItens.getContext(),
                    android.R.layout.simple_spinner_item, criarOpcoesItem(atual));
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            item.spinnerNome.setAdapter(adapter);
            selecionarSpinner(item.spinnerNome, atual, 0);
        }
    }

    private Spinner criarSpinnerUnidade(String valorAtual) {
        List<String> opcoes = new ArrayList<>(PadroesOperacionais.UNIDADES_MEDIDA.subList(
                1, PadroesOperacionais.UNIDADES_MEDIDA.size()));
        String canonica = PadroesOperacionais.normalizarUnidadeMedida(valorAtual);
        Spinner spinner = criarSpinner(opcoes);
        selecionarSpinner(spinner, canonica != null && !canonica.isEmpty() ? canonica : "kg", 0);
        return spinner;
    }

    private Spinner criarSpinner(List<String> opcoes) {
        Spinner spinner = new Spinner(containerItens.getContext());
        ArrayAdapter<String> adapter = new ArrayAdapter<>(containerItens.getContext(),
                android.R.layout.simple_spinner_item, opcoes);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setMinimumHeight(dp(48));
        return spinner;
    }

    private void selecionarSpinner(Spinner spinner, String valor, int fallback) {
        if (valor != null) {
            for (int i = 0; i < spinner.getCount(); i++) {
                if (valor.equalsIgnoreCase(String.valueOf(spinner.getItemAtPosition(i)))) {
                    spinner.setSelection(i);
                    return;
                }
            }
        }
        spinner.setSelection(fallback);
    }

    private void mostrarCalendario() {
        Calendar calendar = Calendar.getInstance();
        try {
            java.util.Date atual = formatoData().parse(edtData.getText().toString());
            if (atual != null) calendar.setTime(atual);
        } catch (Exception ignored) {
        }
        new DatePickerDialog(this, (view, year, month, day) -> {
            Calendar escolhida = Calendar.getInstance();
            escolhida.set(year, month, day);
            edtData.setText(formatoData().format(escolhida.getTime()));
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private SimpleDateFormat formatoData() {
        SimpleDateFormat formato = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        formato.setLenient(false);
        return formato;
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
        if (!historicoCarregado || unidadeIdAtual == null) {
            txtResultado.setText("Aguarde a validação da unidade e do histórico. Se falhar, reabra a tela.");
            return;
        }
        Integer pessoasInformadas = PadroesOperacionais.numeroInteiroPositivo(
                edtPessoas.getText().toString());
        if (pessoasInformadas == null) {
            Toast.makeText(this, "Informe uma quantidade inteira e maior que zero.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (itens.isEmpty()) { txtResultado.setText("Adicione pelo menos um ingrediente ao plano."); return; }
        int pessoas = pessoasInformadas;

        String data = getDataInformada();
        String turno = getTurnoInformado();
        String responsavel = getResponsavel();
        DatabaseReference ref = referenciaPlano(data, turno);

        Map<String, Object> dadosTurno = new HashMap<>();
        dadosTurno.put("data", data);
        dadosTurno.put("turno", turno);
        dadosTurno.put("pessoas", pessoas);
        dadosTurno.put("responsavel", responsavel);
        dadosTurno.put("unidadeId", unidadeIdAtual);
        dadosTurno.put("versaoCalculo", 2);
        dadosTurno.put("fechado", false);
        dadosTurno.put("atualizadoEm", System.currentTimeMillis());

        Map<String, Object> itensMap = new HashMap<>();
        Set<String> chavesUsadas = new HashSet<>();
        StringBuilder resumo = new StringBuilder();
        resumo.append("Plano do turno ").append(turno).append(" em ").append(data).append("\n");
        resumo.append("Pessoas previstas: ").append(pessoas).append("\n\n");

        for (ItemViewHolder item : itens) {
            String nome = String.valueOf(item.spinnerNome.getSelectedItem());
            if ("Selecione o item".equals(nome)) {
                Toast.makeText(this, "Selecione ou remova todos os itens vazios", Toast.LENGTH_LONG).show();
                return;
            }
            String chaveItem = getItemKey(nome);
            if (!chavesUsadas.add(chaveItem)) {
                Toast.makeText(this, "O item " + nome + " foi adicionado mais de uma vez", Toast.LENGTH_LONG).show();
                return;
            }
            Float qtdPessoaValor = PadroesOperacionais.numeroDecimalValido(item.edtQtdPessoa.getText().toString());
            if (qtdPessoaValor == null || qtdPessoaValor <= 0f) {
                Toast.makeText(this, "Informe a quantidade por pessoa de " + nome, Toast.LENGTH_LONG).show();
                return;
            }
            String desperdicioTexto = item.edtDesperdicio.getText().toString().trim();
            Float desperdicioValor = desperdicioTexto.isEmpty() ? 0f
                    : PadroesOperacionais.numeroDecimalValido(desperdicioTexto);
            if (desperdicioValor == null) {
                Toast.makeText(this, "Informe um desperdício válido para " + nome, Toast.LENGTH_LONG).show();
                return;
            }
            float qtdPessoa = qtdPessoaValor;
            float desperdicio = desperdicioValor;
            String unidade = String.valueOf(item.spinnerUnidade.getSelectedItem());
            float quantidadeBase = qtdPessoa * pessoas;
            if (!Float.isFinite(quantidadeBase)) {
                Toast.makeText(this, "Quantidade muito grande; revise os valores informados", Toast.LENGTH_LONG).show(); return;
            }
            if (desperdicio > quantidadeBase) {
                Toast.makeText(this, "O desperdício de " + nome + " não pode superar a produção", Toast.LENGTH_LONG).show();
                return;
            }
            PlanejamentoInteligente.Previsao previsao = PlanejamentoInteligente.prever(
                    quantidadeBase, data, unidadeIdAtual, turno, nome, unidade, historico);
            double quantidadeSeparar = previsao.quantidade;
            String sugestao = previsao.justificativa + " Confiança: " + previsao.confianca
                    + " (" + previsao.amostras + " fechamentos comparáveis em até 90 dias)."
                    + (previsao.amostras > 0 ? " Erro médio: " + formatarNumero((float) previsao.erroMedioPercentual) + "% da previsão." : "");

            Map<String, Object> dadosItem = new HashMap<>();
            dadosItem.put("nome", nome);
            dadosItem.put("quantidadePorPessoa", qtdPessoa);
            dadosItem.put("unidade", unidade);
            dadosItem.put("confianca", previsao.confianca);
            dadosItem.put("amostras", previsao.amostras);
            dadosItem.put("erroMedioPercentual", previsao.erroMedioPercentual);
            dadosItem.put("reducao", previsao.reducao);
            dadosItem.put("quantidadeBase", quantidadeBase);
            dadosItem.put("quantidadeSeparar", quantidadeSeparar);
            dadosItem.put("previsaoInicial", quantidadeSeparar);
            dadosItem.put("sugestao", sugestao);
            itensMap.put(chaveItem, dadosItem);

            resumo.append(nome).append(": separar ")
                    .append(formatarNumero((float) quantidadeSeparar)).append(" ").append(unidade)
                    .append(" | por pessoa: ").append(formatarNumero(qtdPessoa)).append(" ").append(unidade)
                    .append("\n").append(sugestao).append("\n\n");
        }

        dadosTurno.put("itens", itensMap);
        ref.runTransaction(new Transaction.Handler() {
            @NonNull public Transaction.Result doTransaction(@NonNull MutableData current) {
                if (Boolean.TRUE.equals(current.child("fechado").getValue(Boolean.class))) return Transaction.abort();
                // Permite revisar o plano aberto, preservando a primeira previsão de cada item.
                for (Map.Entry<String, Object> entry : itensMap.entrySet()) {
                    MutableData anterior = current.child("itens").child(entry.getKey());
                    if (anterior.getValue() != null && PlanejamentoInteligente.medida(String.valueOf(anterior.child("unidade").getValue()))
                            .equals(PlanejamentoInteligente.medida(String.valueOf(((Map<?, ?>) entry.getValue()).get("unidade"))))) {
                        Object inicial = anterior.child("previsaoInicial").getValue();
                        if (inicial == null) inicial = anterior.child("quantidadeSeparar").getValue();
                        @SuppressWarnings("unchecked") Map<String, Object> novo = (Map<String, Object>) entry.getValue();
                        if (inicial != null) novo.put("previsaoInicial", inicial);
                    }
                }
                current.setValue(dadosTurno);
                return Transaction.success(current);
            }
            public void onComplete(DatabaseError error, boolean committed, DataSnapshot snapshot) {
                if (error != null) txtResultado.setText("Não foi possível salvar o planejamento.");
                else if (!committed) txtResultado.setText("Este turno já foi fechado. O planejamento e o resultado foram preservados.");
                else { txtResultado.setText(resumo.toString()); carregarHistorico(); }
            }
        });
    }

    private DatabaseReference referenciaPlano(String data, String turno) {
        return empresaNode(FirebaseConstants.NODE_PLANEJAMENTO_DESPERDICIO)
                .child(data).child(turno).child("unidades").child(unidadeIdAtual);
    }

    private DataSnapshot planoDaUnidade(DataSnapshot turno) {
        DataSnapshot scoped = turno.child("unidades").child(unidadeIdAtual);
        if (scoped.exists()) return scoped;
        // Registros antigos sem unidade não são atribuídos automaticamente a uma unidade.
        return unidadeIdAtual.equals(turno.child("unidadeId").getValue(String.class)) ? turno : scoped;
    }

    private void carregarHistorico() {
        empresaNode(FirebaseConstants.NODE_PLANEJAMENTO_DESPERDICIO).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                historico.clear();
                for (DataSnapshot dia : snapshot.getChildren()) {
                    for (DataSnapshot turno : dia.getChildren()) {
                        DataSnapshot plano = planoDaUnidade(turno);
                        if (!Boolean.TRUE.equals(plano.child("fechado").getValue(Boolean.class))) continue;
                        for (DataSnapshot item : plano.child("itens").getChildren()) {
                            if (!item.hasChild("produzidoReal") || !item.hasChild("sobraReal")) continue;
                            PlanejamentoInteligente.Observacao o = new PlanejamentoInteligente.Observacao();
                            o.data = dia.getKey(); o.turno = turno.getKey(); o.unidadeId = unidadeIdAtual;
                            o.ingrediente = item.child("nome").getValue(String.class);
                            o.medida = item.child("unidade").getValue(String.class);
                            o.previsto = previsaoOriginal(item);
                            o.produzido = getFloat(item.child("produzidoReal"));
                            o.sobra = getFloat(item.child("sobraReal"));
                            o.pessoas = getInt(plano.child("pessoasReais")); o.fechado = true;
                            historico.add(o);
                        }
                    }
                }
                historicoCarregado = true;
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                historicoCarregado = false;
                txtResultado.setText("Histórico indisponível. Reabra a tela para tentar novamente.");
            }
        });
    }

    private void carregarPlanoSemanal() {
        if (unidadeIdAtual == null) return;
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
                    adicionarTurnoAoPlano(plano, planoDaUnidade(snapshot.child(data).child("TARDE")), "TARDE");
                    adicionarTurnoAoPlano(plano, planoDaUnidade(snapshot.child(data).child("NOITE")), "NOITE");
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

    private float previsaoOriginal(DataSnapshot item) {
        return getFloat(item.child(item.hasChild("previsaoInicial") ? "previsaoInicial" : "quantidadeSeparar"));
    }

    private void fecharTurno() {
        if (unidadeIdAtual == null) return;
        String data = getDataInformada();
        if (data.compareTo(getHoje()) > 0) {
            txtResultado.setText("Um turno futuro não pode ser fechado.");
            return;
        }
        DatabaseReference ref = referenciaPlano(data, getTurnoInformado());
        ref.get().addOnSuccessListener(plano -> {
            if (!plano.exists()) { txtResultado.setText("Salve primeiro o planejamento deste turno."); return; }
            if (Boolean.TRUE.equals(plano.child("fechado").getValue(Boolean.class))) {
                txtResultado.setText(plano.child("resumoFechamento").getValue(String.class)); return;
            }
            LinearLayout campos = new LinearLayout(containerItens.getContext());
            campos.setOrientation(LinearLayout.VERTICAL);
            campos.setPadding(dp(20), dp(12), dp(20), dp(12));
            EditText pessoasReais = criarCampo("Pessoas realmente atendidas", InputType.TYPE_CLASS_NUMBER);
            campos.addView(pessoasReais);
            Map<String, EditText[]> entradas = new HashMap<>();
            for (DataSnapshot item : plano.child("itens").getChildren()) {
                String nome = item.child("nome").getValue(String.class);
                String medida = item.child("unidade").getValue(String.class);
                campos.addView(criarRotulo(nome + " (" + medida + ") — previsto: "
                        + formatarNumero(previsaoOriginal(item))));
                EditText produzido = criarCampo("Quantidade realmente produzida", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                EditText sobra = criarCampo("Sobra real (informe 0 se não houve)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                campos.addView(produzido); campos.addView(sobra);
                entradas.put(item.getKey(), new EditText[]{produzido, sobra});
            }
            android.widget.ScrollView scroll = new android.widget.ScrollView(containerItens.getContext());
            scroll.addView(campos);
            android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                    .setTitle("Resultado real do turno")
                    .setView(scroll).setNegativeButton("Cancelar", null)
                    .setPositiveButton("Salvar fechamento", null).create();
            dialog.setOnShowListener(v -> dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
                Integer pessoas = PadroesOperacionais.numeroInteiroPositivo(pessoasReais.getText().toString());
                if (pessoas == null) { pessoasReais.setError("Informe um inteiro positivo"); return; }
                Map<String, Object> resultados = new HashMap<>();
                StringBuilder resumo = new StringBuilder("Resultado do turno (comparado à primeira previsão) — " + data + "\nPessoas atendidas: " + pessoas + "\n\n");
                for (DataSnapshot item : plano.child("itens").getChildren()) {
                    EditText[] camposItem = entradas.get(item.getKey());
                    Float produzido = PadroesOperacionais.numeroDecimalValido(camposItem[0].getText().toString());
                    Float sobra = PadroesOperacionais.numeroDecimalValido(camposItem[1].getText().toString());
                    if (produzido == null || sobra == null || sobra > produzido) {
                        camposItem[1].setError("Informe produção e sobra válidas; sobra não pode superar a produção"); return;
                    }
                    double previsto = previsaoOriginal(item);
                    double consumo = produzido - sobra;
                    Map<String, Object> r = new HashMap<>();
                    r.put("produzidoReal", produzido); r.put("sobraReal", sobra); r.put("consumoReal", consumo);
                    r.put("erroAbsoluto", Math.abs(previsto - consumo));
                    r.put("erroPercentual", previsto > 0 ? Math.abs(previsto - consumo) / previsto * 100 : null);
                    resultados.put(item.getKey(), r);
                    resumo.append(item.child("nome").getValue(String.class)).append(": previsto ")
                            .append(formatarNumero((float) previsto)).append("; consumido ").append(formatarNumero((float) consumo))
                            .append("; sobra ").append(formatarNumero(sobra)).append(" ").append(item.child("unidade").getValue(String.class))
                            .append(". Desvio: ").append(previsto > 0 ? formatarNumero((float) (Math.abs(previsto - consumo) / previsto * 100)) + "%" : "não calculável")
                            .append("\n\n");
                }
                dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                ref.runTransaction(new Transaction.Handler() {
                    @NonNull public Transaction.Result doTransaction(@NonNull MutableData current) {
                        if (current.getValue() == null || Boolean.TRUE.equals(current.child("fechado").getValue(Boolean.class))) return Transaction.abort();
                        if (!java.util.Objects.equals(current.child("atualizadoEm").getValue(), plano.child("atualizadoEm").getValue())) return Transaction.abort();
                        for (Map.Entry<String, Object> e : resultados.entrySet()) {
                            @SuppressWarnings("unchecked") Map<String, Object> r = (Map<String, Object>) e.getValue();
                            for (Map.Entry<String, Object> field : r.entrySet()) current.child("itens").child(e.getKey()).child(field.getKey()).setValue(field.getValue());
                        }
                        current.child("pessoasReais").setValue(pessoas);
                        current.child("fechado").setValue(true);
                        current.child("fechadoEm").setValue(com.google.firebase.database.ServerValue.TIMESTAMP);
                        current.child("fechadoPor").setValue(getResponsavel());
                        current.child("resumoFechamento").setValue(resumo.toString());
                        return Transaction.success(current);
                    }
                    public void onComplete(DatabaseError error, boolean committed, DataSnapshot result) {
                        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        if (error != null || !committed) {
                            Toast.makeText(PlanejamentoDesperdicioActivity.this, "Fechamento não salvo. Verifique a conexão ou se outro usuário já fechou o turno.", Toast.LENGTH_LONG).show(); return;
                        }
                        dialog.dismiss(); txtResultado.setText(resumo.toString()); carregarHistorico();
                    }
                });
            }));
            dialog.show();
        }).addOnFailureListener(e -> txtResultado.setText("Não foi possível carregar o planejamento para fechamento."));
    }

    private String getDataInformada() {
        String data = edtData.getText().toString().trim();
        if (data.isEmpty()) return getHoje();
        try {
            formatoData().parse(data);
            return data;
        } catch (Exception ignored) {
            return getHoje();
        }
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
        final Spinner spinnerNome;
        final EditText edtQtdPessoa;
        final Spinner spinnerUnidade;
        final EditText edtDesperdicio;

        ItemViewHolder(View root, Spinner spinnerNome, EditText edtQtdPessoa,
                       Spinner spinnerUnidade, EditText edtDesperdicio) {
            this.root = root;
            this.spinnerNome = spinnerNome;
            this.edtQtdPessoa = edtQtdPessoa;
            this.spinnerUnidade = spinnerUnidade;
            this.edtDesperdicio = edtDesperdicio;
        }
    }

}
