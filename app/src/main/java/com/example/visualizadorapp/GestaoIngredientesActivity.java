package com.example.visualizadorapp;

import android.os.Bundle;
import android.app.DatePickerDialog;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.visualizadorapp.adapter.IngredienteAdapter;
import com.example.visualizadorapp.model.Ingrediente;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.ExcelExportHelper;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.PadroesOperacionais;
import com.example.visualizadorapp.viewmodel.IngredienteViewModel;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;

import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.text.SimpleDateFormat;
import java.math.BigDecimal;
import com.google.android.gms.tasks.Task;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class GestaoIngredientesActivity extends AppCompatActivity {
    
    private IngredienteViewModel viewModel;
    private RecyclerView recyclerViewIngredientes;
    private IngredienteAdapter adapter;
    private TextView textDataSelecionada, textStatusGeral;
    private int filtroSelecionado = R.id.chipTodosIng;
    private static final String ESTADO_DIA = "estoque.dia";
    private static final String ESTADO_FILTRO = "estoque.filtro";

    private Calendar calendarioAtual;
    private String filtroAtual = "TODOS";
    private boolean estoqueGeral = false;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    // Mantemos a referência do LiveData para remover o observer antes de reobservar,
    // evitando acúmulo de observers a cada troca de data/filtro.
    private LiveData<List<Ingrediente>> liveIngredientesAtual;
    private final List<Ingrediente> ingredientesAtuais = new ArrayList<>();
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gestao_ingredientes);
        
        calendarioAtual = Calendar.getInstance();
        if (savedInstanceState != null) {
            calendarioAtual.setTimeInMillis(savedInstanceState.getLong(ESTADO_DIA, calendarioAtual.getTimeInMillis()));
            selecionarFiltro(savedInstanceState.getInt(ESTADO_FILTRO, R.id.chipTodosIng));
        }
        recyclerViewIngredientes = findViewById(R.id.recyclerViewIngredientes);
        textDataSelecionada = findViewById(R.id.textDataSelecionadaIng);
        textStatusGeral = findViewById(R.id.textStatusGeralIng);
        configurarRecyclerView();
        findViewById(R.id.btnVoltarIng).setOnClickListener(v -> finish());
        findViewById(R.id.btnFiltrosEstoque).setOnClickListener(v -> mostrarFiltros());
        findViewById(R.id.btnAcoesEstoque).setOnClickListener(v -> mostrarAcoesEstoque());
        configurarViewModel();
        atualizarData();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putLong(ESTADO_DIA, calendarioAtual.getTimeInMillis());
        state.putInt(ESTADO_FILTRO, filtroSelecionado);
        super.onSaveInstanceState(state);
    }

    private void selecionarFiltro(int id) {
        filtroSelecionado = id;
        estoqueGeral = id == R.id.chipEstoqueGeralIng;
        if (id == R.id.chipDisponiveisIng) filtroAtual = "DISPONIVEL";
        else if (id == R.id.chipFaltandoIng) filtroAtual = "FALTANDO";
        else if (id == R.id.chipParciaisIng) filtroAtual = "PARCIAL";
        else if (id == R.id.chipBaixoIng) filtroAtual = "BAIXO";
        else if (id == R.id.chipVencendoIng) filtroAtual = "VENCENDO";
        else if (id == R.id.chipVencidosIng) filtroAtual = "VENCIDO";
        else filtroAtual = "TODOS";
    }

    private BottomSheetDialog criarGaveta(String titulo, View origem) {
        BottomSheetDialog gaveta = new BottomSheetDialog(this);
        View content = getLayoutInflater().inflate(R.layout.estoque_gaveta, null);
        ((TextView) content.findViewById(R.id.tituloGavetaEstoque)).setText(titulo);
        content.findViewById(R.id.fecharGavetaEstoque).setOnClickListener(v -> gaveta.dismiss());
        gaveta.setContentView(content);
        gaveta.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        if (origem != null) gaveta.setOnDismissListener(dialog -> origem.requestFocus());
        return gaveta;
    }

    private void mostrarFiltros() {
        BottomSheetDialog gaveta = criarGaveta("Filtros do estoque", findViewById(R.id.btnFiltrosEstoque));
        LinearLayout conteudo = gaveta.findViewById(R.id.conteudoGavetaEstoque);
        View filtros = getLayoutInflater().inflate(R.layout.estoque_gaveta_filtros, conteudo, false);
        conteudo.addView(filtros);

        Calendar data = (Calendar) calendarioAtual.clone();
        ChipGroup grupo = filtros.findViewById(R.id.chipGroupFiltrosIng);
        TextView rotulo = filtros.findViewById(R.id.textDataFiltroEstoque);
        Button anterior = filtros.findViewById(R.id.btnDiaAnteriorIng);
        Button proximo = filtros.findViewById(R.id.btnProximoDiaIng);
        Runnable atualizarDia = () -> {
            boolean geral = grupo.getCheckedChipId() == R.id.chipEstoqueGeralIng;
            rotulo.setText(geral ? "Todas as datas" : formatarDia(data));
            anterior.setEnabled(!geral);
            proximo.setEnabled(!geral);
        };
        grupo.check(filtroSelecionado);
        grupo.setOnCheckedStateChangeListener((group, ids) -> atualizarDia.run());
        anterior.setOnClickListener(v -> {
            data.add(Calendar.DAY_OF_MONTH, -1);
            atualizarDia.run();
        });
        proximo.setOnClickListener(v -> {
            data.add(Calendar.DAY_OF_MONTH, 1);
            atualizarDia.run();
        });
        filtros.findViewById(R.id.btnAplicarFiltrosEstoque).setOnClickListener(v -> {
            calendarioAtual = data;
            selecionarFiltro(grupo.getCheckedChipId());
            atualizarData();
            gaveta.dismiss();
        });
        atualizarDia.run();
        gaveta.show();
    }

    private void mostrarAcoesEstoque() {
        BottomSheetDialog gaveta = criarGaveta("Ações do estoque", findViewById(R.id.btnAcoesEstoque));
        adicionarAcao(gaveta, "Adicionar ingrediente", this::mostrarDialogNovoIngrediente);
        adicionarAcao(gaveta, "Exportar Excel", this::exportarEstoque);
        gaveta.show();
    }

    private void mostrarAcoesIngrediente(Ingrediente item) {
        BottomSheetDialog gaveta = criarGaveta(item.getNomeIngrediente(), null);
        LinearLayout conteudo = gaveta.findViewById(R.id.conteudoGavetaEstoque);
        TextView saldo = new TextView(conteudo.getContext());
        saldo.setText("Saldo: " + (item.getQuantidade() == null ? "Não informado" : item.getQuantidade()));
        saldo.setTextAppearance(android.R.style.TextAppearance_Material_Title);
        conteudo.addView(saldo);

        adicionarAcao(gaveta, "Entrada", () -> mostrarDialogMovimentacao(item, "ENTRADA"));
        adicionarAcao(gaveta, "Saída", () -> mostrarDialogMovimentacao(item, "SAIDA"));

        String detalhes = getDetalhesIngrediente(item);
        if (!detalhes.isEmpty()) {
            TextView info = new TextView(conteudo.getContext());
            info.setText(detalhes);
            conteudo.addView(info);
        }
        adicionarAcao(gaveta, "Ajustar saldo", () -> mostrarDialogMovimentacao(item, "AJUSTE"));
        adicionarAcao(gaveta, "Editar ingrediente", () -> mostrarDialogEditarIngrediente(item));
        adicionarAcao(gaveta, "Marcar como disponível", () -> marcarComoDisponivel(item));
        adicionarAcao(gaveta, "Marcar como parcial", () -> marcarComoParcial(item));
        adicionarAcao(gaveta, "Marcar como faltando", () -> marcarComoFaltando(item));
        gaveta.show();
    }

    private void adicionarAcao(BottomSheetDialog gaveta, String titulo, Runnable acao) {
        LinearLayout conteudo = gaveta.findViewById(R.id.conteudoGavetaEstoque);
        MaterialButton botao = new MaterialButton(conteudo.getContext(), null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        botao.setText(titulo);
        botao.setOnClickListener(v -> {
            gaveta.dismiss();
            acao.run();
        });
        conteudo.addView(botao, LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void configurarViewModel() {
        viewModel = new ViewModelProvider(this).get(IngredienteViewModel.class);
        EmpresaContext.carregarEmpresaIdUsuarioAtual(empresaId -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            viewModel.configurarEmpresa(empresaIdAtual);
            atualizarData();
        });
    }
    
    private void configurarRecyclerView() {
        adapter = new IngredienteAdapter(this::mostrarAcoesIngrediente);
        recyclerViewIngredientes.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewIngredientes.setAdapter(adapter);
    }

    private void carregarIngredientes() {
        String dataAtual = getDataAtual();
        if (liveIngredientesAtual != null) {
            liveIngredientesAtual.removeObservers(this);
        }
        
        if (estoqueGeral) {
            liveIngredientesAtual = viewModel.getTodosIngredientes();
        } else if (filtroAtual.equals("TODOS")) {
            liveIngredientesAtual = viewModel.getIngredientesPorData(dataAtual);
        } else if (filtroAtual.equals("BAIXO")) {
            liveIngredientesAtual = viewModel.getIngredientesBaixoEstoque(dataAtual);
        } else if (filtroAtual.equals("VENCENDO")) {
            liveIngredientesAtual = viewModel.getIngredientesVencendo(dataAtual, getHoje(), getDataFutura(7));
        } else if (filtroAtual.equals("VENCIDO")) {
            liveIngredientesAtual = viewModel.getIngredientesVencidos(dataAtual, getHoje());
        } else {
            liveIngredientesAtual = viewModel.getIngredientesPorDataEStatus(dataAtual, filtroAtual);
        }

        liveIngredientesAtual.observe(this, ingredientes -> {
            ingredientesAtuais.clear();
            if (ingredientes != null) {
                ingredientesAtuais.addAll(ingredientes);
            }
            adapter.setIngredientes(ingredientes);
            atualizarStatusGeral(ingredientes);
        });
    }
    
    private void atualizarData() {
        String escopo = estoqueGeral ? "Estoque geral" : formatarDia(calendarioAtual);
        if (!filtroAtual.equals("TODOS")) {
            escopo += " · " + rotuloFiltroAtual();
        }
        textDataSelecionada.setText(escopo);
        carregarIngredientes();
    }

    private String formatarDia(Calendar data) {
        return new SimpleDateFormat("EEEE, dd/MM/yyyy", new Locale("pt", "BR")).format(data.getTime());
    }

    private String rotuloFiltroAtual() {
        switch (filtroAtual) {
            case "DISPONIVEL": return "Disponíveis";
            case "FALTANDO": return "Faltando";
            case "PARCIAL": return "Parcial";
            case "BAIXO": return "Baixo";
            case "VENCENDO": return "Vencendo";
            case "VENCIDO": return "Vencidos";
            default: return "";
        }
    }

    private String getDataAtual() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        return sdf.format(calendarioAtual.getTime());
    }
    
    private void atualizarStatusGeral(List<Ingrediente> ingredientes) {
        int total = ingredientes == null ? 0 : ingredientes.size();
        if (total == 0) {
            textStatusGeral.setText("Nenhum ingrediente neste recorte");
            return;
        }
        int atencao = 0;
        for (Ingrediente item : ingredientes) {
            String status = item.getStatusCalculado();
            if (Ingrediente.STATUS_FALTANDO.equals(status) || Ingrediente.STATUS_BAIXO.equals(status)
                    || Ingrediente.STATUS_VENCENDO.equals(status) || Ingrediente.STATUS_VENCIDO.equals(status)) {
                atencao++;
            }
        }
        textStatusGeral.setText(total + (total == 1 ? " item" : " itens") + " · " + (total - atencao)
                + " OK · " + atencao + " em atenção");
    }

    private String getDetalhesIngrediente(Ingrediente ingrediente) {
        StringBuilder detalhes = new StringBuilder();
        if (ingrediente.getCategoria() != null && !ingrediente.getCategoria().isEmpty()) {
            detalhes.append("Categoria: ").append(ingrediente.getCategoria());
        }
        if (ingrediente.getFornecedor() != null && !ingrediente.getFornecedor().isEmpty()) {
            appendSeparator(detalhes);
            detalhes.append("Fornecedor: ").append(ingrediente.getFornecedor());
        }
        if (ingrediente.getDataValidade() != null && !ingrediente.getDataValidade().isEmpty()) {
            appendSeparator(detalhes);
            detalhes.append("Validade: ").append(ingrediente.getDataValidade());
            long dias = ingrediente.diasAteValidade();
            if (dias == 0) detalhes.append(" (vence hoje)");
            else if (dias > 0 && dias <= 7) detalhes.append(" (").append(dias).append(" dia(s))");
            else if (dias < 0) detalhes.append(" (vencido)");
        }
        if (ingrediente.getObservacao() != null && !ingrediente.getObservacao().isEmpty()) {
            appendSeparator(detalhes);
            detalhes.append("Obs: ").append(ingrediente.getObservacao());
        }
        if (ingrediente.getQuantidadeMinima() > 0) {
            appendSeparator(detalhes);
            detalhes.append("Estoque mínimo: ").append(formatarNumero(ingrediente.getQuantidadeMinima()))
                    .append(getSufixoUnidade(ingrediente));
        }
        if (ingrediente.getResponsavelVerificacao() != null && !ingrediente.getResponsavelVerificacao().isEmpty()) {
            appendSeparator(detalhes);
            detalhes.append("Verificado por: ").append(ingrediente.getResponsavelVerificacao());
        }
        if (ingrediente.getTimestampVerificacao() > 0) {
            appendSeparator(detalhes);
            detalhes.append(new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                    .format(new Date(ingrediente.getTimestampVerificacao())));
        }
        return detalhes.toString();
    }

    private void appendSeparator(StringBuilder builder) {
        if (builder.length() > 0) builder.append("\n");
    }

    private void exportarEstoque() {
        if (ingredientesAtuais.isEmpty()) {
            Toast.makeText(this, "Nenhum ingrediente carregado para exportar", Toast.LENGTH_SHORT).show();
            return;
        }

        try (Workbook workbook = new XSSFWorkbook()) {
            ExcelExportHelper.adicionarAba(workbook, "Estoque", montarLinhasEstoque());
            String destino = ExcelExportHelper.salvarEmDownloads(this, workbook,
                    "estoque_" + (estoqueGeral ? "geral" : getDataAtual()));
            Toast.makeText(this, "Excel salvo em " + destino, Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erro ao exportar: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private List<List<String>> montarLinhasEstoque() {
        List<List<String>> linhas = new ArrayList<>();
        linhas.add(Arrays.asList(
                "Data", "Ingrediente", "Categoria", "Quantidade", "Unidade",
                "Quantidade mínima", "Status", "Validade", "Fornecedor",
                "Responsável", "Última verificação", "Observação"
        ));

        SimpleDateFormat dataHora = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
        for (Ingrediente ingrediente : ingredientesAtuais) {
            linhas.add(Arrays.asList(
                    valor(ingrediente.getDataCardapio()),
                    valor(ingrediente.getNomeIngrediente()),
                    valor(ingrediente.getCategoria()),
                    formatarNumero(ingrediente.getQuantidadeNumero()),
                    valor(ingrediente.getUnidade()),
                    ingrediente.getQuantidadeMinima() > 0 ? formatarNumero(ingrediente.getQuantidadeMinima()) : "",
                    valor(ingrediente.getStatusCalculado()),
                    valor(ingrediente.getDataValidade()),
                    valor(ingrediente.getFornecedor()),
                    valor(ingrediente.getResponsavelVerificacao()),
                    ingrediente.getTimestampVerificacao() > 0
                            ? dataHora.format(new java.util.Date(ingrediente.getTimestampVerificacao()))
                            : "",
                    valor(ingrediente.getObservacao())
            ));
        }
        return linhas;
    }

    private String valor(String texto) {
        return texto != null ? texto : "";
    }
    
    private android.widget.Spinner configurarUnidadeOperacional(View dialogView, String atual) {
        android.widget.Spinner spinner = dialogView.findViewById(R.id.spinnerUnidadeOperacionalIngrediente);
        List<String> ids = new ArrayList<>(); ids.add("");
        List<String> nomes = new ArrayList<>(); nomes.add("Selecione a unidade");
        android.widget.ArrayAdapter<String> adapterUnidades = new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, nomes);
        spinner.setAdapter(adapterUnidades); spinner.setTag(ids);
        FirebaseConstants.getDatabase().getReference().child("empresas").child(empresaIdAtual).child("unidades").get()
                .addOnSuccessListener(snapshot -> {
                    for (com.google.firebase.database.DataSnapshot unidade : snapshot.getChildren()) {
                        ids.add(unidade.getKey());
                        String nome = unidade.child("nome").getValue(String.class);
                        nomes.add(nome != null ? nome : unidade.getKey());
                    }
                    adapterUnidades.notifyDataSetChanged();
                    if (atual != null && ids.contains(atual)) spinner.setSelection(ids.indexOf(atual));
                }).addOnFailureListener(e -> Toast.makeText(this, "Não foi possível consultar unidades", Toast.LENGTH_LONG).show());
        return spinner;
    }

    @SuppressWarnings("unchecked")
    private String unidadeSelecionada(android.widget.Spinner spinner) {
        List<String> ids = (List<String>) spinner.getTag();
        int index = spinner.getSelectedItemPosition();
        return index > 0 && index < ids.size() ? ids.get(index) : null;
    }

    private void mostrarDialogNovoIngrediente() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_ingrediente, null);
        android.widget.Spinner unidadeOperacional = configurarUnidadeOperacional(dialogView, null);
        
        EditText edtNome = dialogView.findViewById(R.id.edtNomeIngrediente);
        EditText edtQuantidade = dialogView.findViewById(R.id.edtQuantidadeIngrediente);
        EditText edtObservacao = dialogView.findViewById(R.id.edtObservacaoIngrediente);

        // Campos extras adicionados programaticamente
        android.widget.LinearLayout container = (android.widget.LinearLayout) dialogView;
        android.widget.Spinner spinnerCategoria = criarSpinnerExtra(container, "Categoria", getCategoriasEstoque());
        android.widget.Spinner spinnerUnidade = criarSpinnerExtra(container, "Unidade", getUnidadesEstoque());
        EditText edtQtdMinima = criarEditTextExtra(container, "Qtd mínima em estoque (ex: 1.5)");
        edtQtdMinima.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText edtValidade = criarEditTextExtra(container, "Validade (AAAA-MM-DD)");
        edtValidade.setInputType(android.text.InputType.TYPE_CLASS_DATETIME);
        configurarCampoValidade(edtValidade);
        EditText edtFornecedor = criarEditTextExtra(container, "Fornecedor (opcional)");
        
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Novo Ingrediente")
            .setView(dialogView)
            .setPositiveButton("Adicionar", null)
            .setNegativeButton("Cancelar", null)
            .create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String nome = PadroesOperacionais.normalizarNomeLivre(edtNome.getText().toString());
                String quantidade = edtQuantidade.getText().toString().trim();
                String observacao = edtObservacao.getText().toString().trim();
                String unidade = getUnidadeSelecionada(spinnerUnidade);
                String qtdMinimaStr = edtQtdMinima.getText().toString().trim();
                String validade = edtValidade.getText().toString().trim();
                String fornecedor = edtFornecedor.getText().toString().trim();
                
                if (nome.isEmpty()) {
                    Toast.makeText(this, "Digite o nome do ingrediente", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (existeIngredienteComMesmoNome(nome, null, unidadeSelecionada(unidadeOperacional))) {
                    Toast.makeText(this, "Esse ingrediente já está cadastrado", Toast.LENGTH_SHORT).show();
                    return;
                }

                Float qtdNum = PadroesOperacionais.numeroDecimalValido(quantidade);
                if (qtdNum == null) {
                    Toast.makeText(this, "Informe uma quantidade numérica válida", Toast.LENGTH_SHORT).show();
                    return;
                }
                Float qtdMin = qtdMinimaStr.isEmpty() ? 0f
                        : PadroesOperacionais.numeroDecimalValido(qtdMinimaStr);
                if (qtdMin == null) {
                    Toast.makeText(this, "Informe um estoque mínimo válido", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (!validade.isEmpty() && !isDataValidadeValida(validade)) {
                    Toast.makeText(this, "Use validade no formato AAAA-MM-DD", Toast.LENGTH_SHORT).show();
                    return;
                }
                
                String unidadeId = unidadeSelecionada(unidadeOperacional);
                if (unidadeId == null) { Toast.makeText(this, "Selecione a unidade operacional", Toast.LENGTH_LONG).show(); return; }
                Ingrediente ingrediente = new Ingrediente();
                ingrediente.setUnidadeId(unidadeId);
                ingrediente.setDataCardapio(getDataAtual());
                ingrediente.setNomeIngrediente(nome);
                ingrediente.setCategoria(spinnerCategoria.getSelectedItem().toString());
                ingrediente.setUnidade(unidade.isEmpty() ? null : unidade);

                ingrediente.setQuantidadeNumero(qtdNum);
                String qtdTexto = unidade.isEmpty() ? quantidade : quantidade + " " + unidade;
                ingrediente.setQuantidade(qtdTexto);

                ingrediente.setQuantidadeMinima(qtdMin);

                ingrediente.setObservacao(observacao);
                ingrediente.setDataValidade(validade.isEmpty() ? null : validade);
                ingrediente.setFornecedor(fornecedor.isEmpty() ? null : fornecedor);
                atualizarStatusAutomatico(ingrediente);
                ingrediente.setResponsavelVerificacao(getUsuarioAtual());
                ingrediente.setTimestampVerificacao(System.currentTimeMillis());
                
                confirmarGravacao(dialog, () -> viewModel.inserirIngrediente(ingrediente), "Ingrediente adicionado.");
            }));
        dialog.show();
    }
    
    private void mostrarDialogEditarIngrediente(Ingrediente ingrediente) {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_ingrediente, null);
        android.widget.Spinner unidadeOperacional = configurarUnidadeOperacional(dialogView, ingrediente.getUnidadeId());
        
        EditText edtNome = dialogView.findViewById(R.id.edtNomeIngrediente);
        EditText edtQuantidade = dialogView.findViewById(R.id.edtQuantidadeIngrediente);
        EditText edtObservacao = dialogView.findViewById(R.id.edtObservacaoIngrediente);

        // Campos extras adicionados programaticamente
        android.widget.LinearLayout container = (android.widget.LinearLayout) dialogView;
        android.widget.Spinner spinnerCategoria = criarSpinnerExtra(container, "Categoria", getCategoriasEstoque());
        android.widget.Spinner spinnerUnidade = criarSpinnerExtra(container, "Unidade", getUnidadesEstoque());
        EditText edtQtdMinima = criarEditTextExtra(container, "Qtd mínima em estoque (ex: 1.5)");
        edtQtdMinima.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText edtValidade = criarEditTextExtra(container, "Validade (AAAA-MM-DD)");
        edtValidade.setInputType(android.text.InputType.TYPE_CLASS_DATETIME);
        configurarCampoValidade(edtValidade);
        EditText edtFornecedor = criarEditTextExtra(container, "Fornecedor (opcional)");
        
        edtNome.setText(ingrediente.getNomeIngrediente());
        // Exibe apenas o número na quantidade para facilitar edição
        String qtdAtual = formatarNumero(ingrediente.getQuantidadeNumero());
        edtQuantidade.setText(qtdAtual);
        edtQuantidade.setEnabled(false);
        spinnerUnidade.setEnabled(false);
        edtObservacao.setText(ingrediente.getObservacao());
        selecionarCategoria(spinnerCategoria, ingrediente.getCategoria());
        selecionarUnidade(spinnerUnidade, ingrediente.getUnidade());
        edtQtdMinima.setText(ingrediente.getQuantidadeMinima() > 0
                ? String.valueOf(ingrediente.getQuantidadeMinima()) : "");
        edtValidade.setText(ingrediente.getDataValidade() != null ? ingrediente.getDataValidade() : "");
        edtFornecedor.setText(ingrediente.getFornecedor() != null ? ingrediente.getFornecedor() : "");
        
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Editar Ingrediente")
            .setView(dialogView)
            .setPositiveButton("Salvar", null)
            .setNeutralButton("Excluir", null)
            .setNegativeButton("Cancelar", null)
            .create();
        dialog.setOnShowListener(unused -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String qtdMinimaStr = edtQtdMinima.getText().toString().trim();
                String validade = edtValidade.getText().toString().trim();
                String nome = PadroesOperacionais.normalizarNomeLivre(edtNome.getText().toString());
                if (nome.isEmpty()) {
                    Toast.makeText(this, "Informe o nome do ingrediente", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (existeIngredienteComMesmoNome(nome, ingrediente.getId(), unidadeSelecionada(unidadeOperacional))) {
                    Toast.makeText(this, "Já existe outro ingrediente com esse nome", Toast.LENGTH_SHORT).show();
                    return;
                }
                Float qtdMinima = qtdMinimaStr.isEmpty() ? 0f
                        : PadroesOperacionais.numeroDecimalValido(qtdMinimaStr);
                if (qtdMinima == null) {
                    Toast.makeText(this, "Informe um estoque mínimo válido", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!validade.isEmpty() && !isDataValidadeValida(validade)) {
                    Toast.makeText(this, "Use validade no formato AAAA-MM-DD", Toast.LENGTH_SHORT).show();
                    return;
                }
                String unidadeId = unidadeSelecionada(unidadeOperacional);
                if (unidadeId == null) { Toast.makeText(this, "Selecione a unidade operacional", Toast.LENGTH_LONG).show(); return; }
                Ingrediente alterado = new Ingrediente();
                alterado.setFirebaseKey(ingrediente.getFirebaseKey());
                alterado.setUnidadeId(unidadeId);
                alterado.setNomeIngrediente(nome);
                alterado.setCategoria(spinnerCategoria.getSelectedItem().toString());
                alterado.setQuantidadeMinima(qtdMinima);
                alterado.setDataValidade(validade.isEmpty() ? null : validade);
                alterado.setFornecedor(edtFornecedor.getText().toString().trim().isEmpty()
                        ? null : edtFornecedor.getText().toString().trim());
                alterado.setObservacao(edtObservacao.getText().toString().trim());
                confirmarGravacao(dialog, () -> viewModel.atualizarIngrediente(alterado), "Ingrediente atualizado.");
            });
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                new AlertDialog.Builder(this)
                    .setTitle("Confirmar exclusão")
                    .setMessage("Deseja realmente excluir este ingrediente?")
                    .setPositiveButton("Sim", (d, w) -> {
                        confirmarGravacao(dialog, () -> viewModel.deletarIngrediente(ingrediente), "Ingrediente removido.");
                    })
                    .setNegativeButton("Não", null)
                    .show();
            });
        });
        dialog.show();
    }
    
    private void marcarComoDisponivel(Ingrediente ingrediente) {
        marcarStatus(ingrediente, Ingrediente.STATUS_DISPONIVEL);
    }

    private void marcarComoFaltando(Ingrediente ingrediente) {
        marcarStatus(ingrediente, Ingrediente.STATUS_FALTANDO);
    }

    private void marcarComoParcial(Ingrediente ingrediente) {
        marcarStatus(ingrediente, Ingrediente.STATUS_PARCIAL);
    }

    private void marcarStatus(Ingrediente ingrediente, String status) {
        viewModel.marcarStatus(ingrediente, status, getUsuarioAtual())
                .addOnSuccessListener(this, unused -> Toast.makeText(this, "Status atualizado.", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(this, error -> Toast.makeText(this, "Não foi possível atualizar o status.", Toast.LENGTH_LONG).show());
    }

    private void mostrarDialogMovimentacao(Ingrediente ingrediente, String tipo) {
        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(padding, padding, padding, 0);

        TextView txtAtual = new TextView(this);
        txtAtual.setText("Atual: " + formatarNumero(ingrediente.getQuantidadeNumero()) + getSufixoUnidade(ingrediente));
        txtAtual.setTextSize(14);
        container.addView(txtAtual);

        EditText edtQuantidade = criarEditTextExtra(container,
                "AJUSTE".equals(tipo) ? "Nova quantidade" : "Quantidade");
        edtQuantidade.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);

        EditText edtMotivo = criarEditTextExtra(container, getHintMotivoMovimentacao(tipo));

        String titulo = getTituloMovimentacao(tipo, ingrediente);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(titulo)
                .setView(container)
                .setPositiveButton("Salvar", null)
                .setNegativeButton("Cancelar", null)
                .create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                    String digitado = edtQuantidade.getText().toString().trim().replace(',', '.');
                    if (!digitado.matches("[0-9]{1,12}(\\.[0-9]{1,6})?")) {
                        edtQuantidade.setError("Informe uma quantidade válida com até seis casas decimais.");
                        return;
                    }
                    BigDecimal valor = new BigDecimal(digitado);
                    if (!"AJUSTE".equals(tipo) && valor.signum() == 0) {
                        edtQuantidade.setError("Informe uma quantidade maior que zero.");
                        return;
                    }
                    String motivo = edtMotivo.getText().toString().trim();
                    if (("SAIDA".equals(tipo) || "AJUSTE".equals(tipo)) && motivo.isEmpty()) {
                        Toast.makeText(this, "Informe o motivo para manter a auditoria do estoque", Toast.LENGTH_LONG).show();
                        return;
                    }
                    confirmarGravacao(dialog, () -> viewModel.movimentar(ingrediente, tipo, valor, motivo, getUsuarioAtual()),
                            "Saldo e histórico salvos.");
                }));
        dialog.show();
    }

    private void confirmarGravacao(AlertDialog dialog, java.util.function.Supplier<Task<Void>> save, String mensagem) {
        Button salvar = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Button excluir = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        CharSequence texto = salvar.getText();
        salvar.setEnabled(false);
        salvar.setText("Aguardando Firebase…");
        if (excluir != null) excluir.setEnabled(false);
        dialog.setCancelable(false);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
        save.get().addOnSuccessListener(unused -> {
            if (isFinishing() || isDestroyed()) return;
            dialog.dismiss();
            Toast.makeText(this, mensagem, Toast.LENGTH_SHORT).show();
        }).addOnFailureListener(error -> {
            if (isFinishing() || isDestroyed()) return;
            salvar.setText(texto);
            salvar.setEnabled(true);
            if (excluir != null) excluir.setEnabled(true);
            dialog.setCancelable(true);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
            String detail = error instanceof IllegalStateException ? error.getMessage()
                    : "Não foi possível salvar no Firebase. Verifique a conexão e as permissões.";
            Toast.makeText(this, detail, Toast.LENGTH_LONG).show();
        });
    }

    private String getTituloMovimentacao(String tipo, Ingrediente ingrediente) {
        String nome = ingrediente.getNomeIngrediente() != null ? ingrediente.getNomeIngrediente() : "ingrediente";
        if ("ENTRADA".equals(tipo)) return "Entrada de " + nome;
        if ("SAIDA".equals(tipo)) return "Saída de " + nome;
        return "Ajuste de " + nome;
    }

    private String getHintMotivoMovimentacao(String tipo) {
        if ("ENTRADA".equals(tipo)) return "Motivo/fornecedor (opcional)";
        if ("SAIDA".equals(tipo)) return "Motivo: uso, perda, vencido...";
        return "Motivo do ajuste";
    }

    private String getSufixoUnidade(Ingrediente ingrediente) {
        return ingrediente.getUnidade() != null && !ingrediente.getUnidade().trim().isEmpty()
                ? " " + ingrediente.getUnidade().trim()
                : "";
    }

    private String formatarNumero(float valor) {
        if (valor == (long) valor) return String.valueOf((long) valor);
        return String.format(Locale.getDefault(), "%.2f", valor);
    }
    
    private String getUsuarioAtual() {
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            String email = FirebaseAuth.getInstance().getCurrentUser().getEmail();
            return email != null ? email.split("@")[0] : "Admin";
        }
        return "Admin";
    }

    private boolean existeIngredienteComMesmoNome(String nome, Integer idIgnorado, String unidadeId) {
        String chave = com.example.visualizadorapp.utils.ReceitaIngredientesSugeridos.normalizar(nome);
        for (Ingrediente item : ingredientesAtuais) {
            if (idIgnorado != null && item.getId() == idIgnorado) continue;
            if (!java.util.Objects.equals(unidadeId, item.getUnidadeId())) continue;
            if (chave.equals(com.example.visualizadorapp.utils.ReceitaIngredientesSugeridos
                    .normalizar(item.getNomeIngrediente()))) return true;
        }
        return false;
    }

    private void atualizarStatusAutomatico(Ingrediente ingrediente) {
        if (ingrediente.getQuantidadeNumero() <= 0f) {
            ingrediente.setStatus(Ingrediente.STATUS_FALTANDO);
        } else if (ingrediente.getQuantidadeMinima() > 0
                && ingrediente.getQuantidadeNumero() < ingrediente.getQuantidadeMinima()) {
            ingrediente.setStatus(Ingrediente.STATUS_BAIXO);
        } else {
            ingrediente.setStatus(Ingrediente.STATUS_DISPONIVEL);
        }
    }

    /** Cria um EditText e o adiciona ao container do dialog (reutilizado nos dois dialogs). */
    private EditText criarEditTextExtra(android.widget.LinearLayout container, String hint) {
        EditText edt = new EditText(this);
        edt.setHint(hint);
        android.widget.LinearLayout.LayoutParams params =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 8, 0, 0);
        edt.setLayoutParams(params);
        container.addView(edt);
        return edt;
    }

    private android.widget.Spinner criarSpinnerExtra(android.widget.LinearLayout container, String label, List<String> opcoes) {
        TextView textLabel = new TextView(this);
        textLabel.setText(label);
        textLabel.setTextSize(14);
        textLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        android.widget.LinearLayout.LayoutParams labelParams =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.setMargins(0, 8, 0, 0);
        textLabel.setLayoutParams(labelParams);
        container.addView(textLabel);

        android.widget.Spinner spinner = new android.widget.Spinner(this);
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, opcoes);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        container.addView(spinner);
        return spinner;
    }

    private List<String> getCategoriasEstoque() {
        return PadroesOperacionais.CATEGORIAS_ESTOQUE;
    }

    private List<String> getUnidadesEstoque() {
        return PadroesOperacionais.UNIDADES_MEDIDA;
    }

    private String getUnidadeSelecionada(android.widget.Spinner spinner) {
        String unidade = String.valueOf(spinner.getSelectedItem()).trim();
        return "Sem unidade".equalsIgnoreCase(unidade) ? "" : unidade;
    }

    private void selecionarCategoria(android.widget.Spinner spinner, String categoria) {
        if (categoria == null || categoria.trim().isEmpty()) return;
        for (int i = 0; i < spinner.getCount(); i++) {
            if (categoria.equalsIgnoreCase(String.valueOf(spinner.getItemAtPosition(i)))) {
                spinner.setSelection(i);
                return;
            }
        }
    }

    private void selecionarUnidade(android.widget.Spinner spinner, String unidade) {
        if (unidade == null || unidade.trim().isEmpty()) {
            spinner.setSelection(0);
            return;
        }
        for (int i = 0; i < spinner.getCount(); i++) {
            if (unidade.equalsIgnoreCase(String.valueOf(spinner.getItemAtPosition(i)))) {
                spinner.setSelection(i);
                return;
            }
        }
        spinner.setSelection(0);
    }

    private void configurarCampoValidade(EditText edtValidade) {
        edtValidade.setFocusable(false);
        edtValidade.setClickable(true);
        edtValidade.setSingleLine(true);
        edtValidade.setOnClickListener(v -> mostrarCalendarioValidade(edtValidade));
        edtValidade.setOnLongClickListener(v -> {
            edtValidade.setText("");
            return true;
        });
    }

    private void mostrarCalendarioValidade(EditText edtValidade) {
        Calendar calendar = Calendar.getInstance();
        String atual = edtValidade.getText().toString().trim();
        if (isDataValidadeValida(atual)) {
            try {
                java.util.Date data = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(atual);
                if (data != null) calendar.setTime(data);
            } catch (Exception ignored) {
            }
        }

        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            Calendar escolhida = Calendar.getInstance();
            escolhida.set(year, month, dayOfMonth);
            edtValidade.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                    .format(escolhida.getTime()));
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private boolean isDataValidadeValida(String data) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            sdf.setLenient(false);
            sdf.parse(data);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String getHoje() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Calendar.getInstance().getTime());
    }

    private String getDataFutura(int dias) {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_MONTH, dias);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(calendar.getTime());
    }

    /** Parseia um float de forma segura; retorna 0 se inválido. */
    private float parseFloat(String value) {
        if (value == null || value.trim().isEmpty()) return 0f;
        try {
            return Float.parseFloat(value.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            return 0f;
        }
    }
}
