package com.example.visualizadorapp;

import android.os.Bundle;
import android.app.DatePickerDialog;
import android.view.View;
import android.widget.Button;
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
import com.example.visualizadorapp.utils.NotificationHelper;
import com.example.visualizadorapp.utils.PadroesOperacionais;
import com.example.visualizadorapp.viewmodel.IngredienteViewModel;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
	
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class GestaoIngredientesActivity extends AppCompatActivity {
    
    private IngredienteViewModel viewModel;
    private RecyclerView recyclerViewIngredientes;
    private IngredienteAdapter adapter;
    private TextView textDataSelecionada, textStatusGeral;
    private TextView textTotalItens, textItensOk, textItensAtencao;
    private ChipGroup chipGroupFiltros;
    private FloatingActionButton fabNovoIngrediente;
    private Button btnAnterior, btnProximo, btnVoltar, btnExportar;
    
    private Calendar calendarioAtual;
    private String filtroAtual = "TODOS";
    private boolean estoqueGeral = false;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    // Mantemos a referência do LiveData para remover o observer antes de reobservar,
    // evitando acúmulo de observers a cada troca de data/filtro.
    private androidx.lifecycle.LiveData<Integer> liveCountFaltando;
    private LiveData<List<Ingrediente>> liveIngredientesAtual;
    private final List<Ingrediente> ingredientesAtuais = new ArrayList<>();
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gestao_ingredientes);
        
        inicializarComponentes();
        configurarViewModel();
        configurarRecyclerView();
        configurarListeners();
        
        calendarioAtual = Calendar.getInstance();
    }
    
    private void inicializarComponentes() {
        recyclerViewIngredientes = findViewById(R.id.recyclerViewIngredientes);
        textDataSelecionada = findViewById(R.id.textDataSelecionadaIng);
        textStatusGeral = findViewById(R.id.textStatusGeralIng);
        textTotalItens = findViewById(R.id.textTotalItensEstoque);
        textItensOk = findViewById(R.id.textItensOkEstoque);
        textItensAtencao = findViewById(R.id.textItensAtencaoEstoque);
        chipGroupFiltros = findViewById(R.id.chipGroupFiltrosIng);
        fabNovoIngrediente = findViewById(R.id.fabNovoIngrediente);
        btnAnterior = findViewById(R.id.btnDiaAnteriorIng);
        btnProximo = findViewById(R.id.btnProximoDiaIng);
        btnVoltar = findViewById(R.id.btnVoltarIng);
        btnExportar = findViewById(R.id.btnExportarEstoque);
        
        configurarFiltros();
    }
    
    private void configurarFiltros() {
        chipGroupFiltros.setOnCheckedChangeListener((group, checkedId) -> {
            estoqueGeral = checkedId == R.id.chipEstoqueGeralIng;
            if (checkedId == R.id.chipEstoqueGeralIng || checkedId == R.id.chipTodosIng) {
                filtroAtual = "TODOS";
            } else if (checkedId == R.id.chipDisponiveisIng) {
                filtroAtual = "DISPONIVEL";
            } else if (checkedId == R.id.chipFaltandoIng) {
                filtroAtual = "FALTANDO";
            } else if (checkedId == R.id.chipParciaisIng) {
                filtroAtual = "PARCIAL";
            } else if (checkedId == R.id.chipBaixoIng) {
                filtroAtual = "BAIXO";
            } else if (checkedId == R.id.chipVencendoIng) {
                filtroAtual = "VENCENDO";
            } else if (checkedId == R.id.chipVencidosIng) {
                filtroAtual = "VENCIDO";
            }
            atualizarCabecalhoEstoque();
            carregarIngredientes();
        });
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
        adapter = new IngredienteAdapter(
            this::mostrarDialogEditarIngrediente,
            new IngredienteAdapter.OnStatusChangeListener() {
                @Override
                public void onMarcarDisponivel(Ingrediente ingrediente) {
                    marcarComoDisponivel(ingrediente);
                }
                
                @Override
                public void onMarcarFaltando(Ingrediente ingrediente) {
                    marcarComoFaltando(ingrediente);
                }
                
                @Override
                public void onMarcarParcial(Ingrediente ingrediente) {
                    marcarComoParcial(ingrediente);
                }
            }
        );
        adapter.setOnMovimentacaoEstoqueListener(new IngredienteAdapter.OnMovimentacaoEstoqueListener() {
            @Override
            public void onEntrada(Ingrediente ingrediente) {
                mostrarDialogMovimentacao(ingrediente, "ENTRADA");
            }

            @Override
            public void onSaida(Ingrediente ingrediente) {
                mostrarDialogMovimentacao(ingrediente, "SAIDA");
            }

            @Override
            public void onAjuste(Ingrediente ingrediente) {
                mostrarDialogMovimentacao(ingrediente, "AJUSTE");
            }
        });
        
        recyclerViewIngredientes.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewIngredientes.setAdapter(adapter);
    }
    
    private void configurarListeners() {
        fabNovoIngrediente.setOnClickListener(v -> mostrarDialogNovoIngrediente());
        btnAnterior.setOnClickListener(v -> navegarDia(-1));
        btnProximo.setOnClickListener(v -> navegarDia(1));
        btnVoltar.setOnClickListener(v -> finish());
        btnExportar.setOnClickListener(v -> exportarEstoque());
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
        if (estoqueGeral) {
            atualizarCabecalhoEstoque();
            carregarIngredientes();
            return;
        }
        SimpleDateFormat sdf = new SimpleDateFormat("EEEE, dd/MM/yyyy", new Locale("pt", "BR"));
        textDataSelecionada.setText(sdf.format(calendarioAtual.getTime()));
        carregarIngredientes();
    }

    private void atualizarCabecalhoEstoque() {
        if (estoqueGeral) {
            textDataSelecionada.setText("Estoque geral - todos os ingredientes");
            btnAnterior.setEnabled(false);
            btnProximo.setEnabled(false);
            btnAnterior.setAlpha(0.45f);
            btnProximo.setAlpha(0.45f);
        } else {
            btnAnterior.setEnabled(true);
            btnProximo.setEnabled(true);
            btnAnterior.setAlpha(1f);
            btnProximo.setAlpha(1f);
            SimpleDateFormat sdf = new SimpleDateFormat("EEEE, dd/MM/yyyy", new Locale("pt", "BR"));
            textDataSelecionada.setText(sdf.format(calendarioAtual.getTime()));
        }
    }
    
    private void navegarDia(int dias) {
        calendarioAtual.add(Calendar.DAY_OF_MONTH, dias);
        atualizarData();
    }
    
    private String getDataAtual() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        return sdf.format(calendarioAtual.getTime());
    }
    
    private void atualizarStatusGeral(List<Ingrediente> ingredientes) {
        int total = ingredientes != null ? ingredientes.size() : 0;
        int faltando = 0;
        int baixo = 0;
        int vencendo = 0;
        int vencidos = 0;
        int ok = 0;

        if (ingredientes != null) {
            for (Ingrediente ingrediente : ingredientes) {
                String status = ingrediente.getStatusCalculado();
                if (Ingrediente.STATUS_FALTANDO.equals(status)) faltando++;
                else if (Ingrediente.STATUS_BAIXO.equals(status)) baixo++;
                else if (Ingrediente.STATUS_VENCENDO.equals(status)) vencendo++;
                else if (Ingrediente.STATUS_VENCIDO.equals(status)) vencidos++;
                else ok++;
            }
        }

        int atencao = faltando + baixo + vencendo + vencidos;
        textTotalItens.setText(String.valueOf(total));
        textItensOk.setText(String.valueOf(ok));
        textItensAtencao.setText(String.valueOf(atencao));

        if (total == 0) {
            textStatusGeral.setText("Nenhum ingrediente cadastrado");
            textStatusGeral.setTextColor(getResources().getColor(android.R.color.white));
        } else if (vencidos > 0 || faltando > 0) {
            textStatusGeral.setText("Atenção: " + faltando + " faltando, " + vencidos + " vencido(s)");
            textStatusGeral.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
        } else if (baixo > 0 || vencendo > 0) {
            textStatusGeral.setText("Verificar: " + baixo + " baixo(s), " + vencendo + " vencendo");
            textStatusGeral.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
        } else {
            textStatusGeral.setText("Tudo certo: " + total + " ingrediente(s) ok");
            textStatusGeral.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
        }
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
                
                viewModel.inserirIngrediente(ingrediente);
                Toast.makeText(this, "✓ Ingrediente adicionado", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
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
                String unidade = getUnidadeSelecionada(spinnerUnidade);
                String qtdStr = edtQuantidade.getText().toString().trim();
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
                Float qtdNum = PadroesOperacionais.numeroDecimalValido(qtdStr);
                if (qtdNum == null) {
                    Toast.makeText(this, "Informe uma quantidade numérica válida", Toast.LENGTH_SHORT).show();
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
                String qtdTexto = unidade.isEmpty() ? qtdStr : qtdStr + " " + unidade;

                String unidadeId = unidadeSelecionada(unidadeOperacional);
                if (unidadeId == null) { Toast.makeText(this, "Selecione a unidade operacional", Toast.LENGTH_LONG).show(); return; }
                ingrediente.setUnidadeId(unidadeId);
                ingrediente.setNomeIngrediente(nome);
                ingrediente.setCategoria(spinnerCategoria.getSelectedItem().toString());
                ingrediente.setQuantidade(qtdTexto);
                ingrediente.setQuantidadeNumero(qtdNum);
                ingrediente.setUnidade(unidade.isEmpty() ? null : unidade);
                ingrediente.setQuantidadeMinima(qtdMinima);
                ingrediente.setDataValidade(validade.isEmpty() ? null : validade);
                ingrediente.setFornecedor(edtFornecedor.getText().toString().trim().isEmpty()
                        ? null : edtFornecedor.getText().toString().trim());
                ingrediente.setObservacao(edtObservacao.getText().toString().trim());
                ingrediente.setResponsavelVerificacao(getUsuarioAtual());
                ingrediente.setTimestampVerificacao(System.currentTimeMillis());
                atualizarStatusAutomatico(ingrediente);
                
                viewModel.atualizarIngrediente(ingrediente);
                Toast.makeText(this, "✓ Ingrediente atualizado", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
            });
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                new AlertDialog.Builder(this)
                    .setTitle("Confirmar exclusão")
                    .setMessage("Deseja realmente excluir este ingrediente?")
                    .setPositiveButton("Sim", (d, w) -> {
                        viewModel.deletarIngrediente(ingrediente);
                        Toast.makeText(this, "✓ Ingrediente removido", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    })
                    .setNegativeButton("Não", null)
                    .show();
            });
        });
        dialog.show();
    }
    
    private void marcarComoDisponivel(Ingrediente ingrediente) {
        ingrediente.setResponsavelVerificacao(getUsuarioAtual());
        viewModel.marcarComoDisponivel(ingrediente);
        Toast.makeText(this, "✓ Marcado como disponível", Toast.LENGTH_SHORT).show();
    }
    
    private void marcarComoFaltando(Ingrediente ingrediente) {
        ingrediente.setResponsavelVerificacao(getUsuarioAtual());
        viewModel.marcarComoFaltando(ingrediente);
        Toast.makeText(this, "⚠ Marcado como faltando", Toast.LENGTH_SHORT).show();
        NotificationHelper.notificarIngredienteFaltando(this, ingrediente.getNomeIngrediente());
    }
    
    private void marcarComoParcial(Ingrediente ingrediente) {
        ingrediente.setResponsavelVerificacao(getUsuarioAtual());
        viewModel.marcarComoParcial(ingrediente);
        Toast.makeText(this, "⚠ Marcado como parcial", Toast.LENGTH_SHORT).show();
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
                    Float valor = PadroesOperacionais.numeroDecimalValido(edtQuantidade.getText().toString());
                    boolean ajusteValido = "AJUSTE".equals(tipo) && valor != null;
                    boolean movimentoValido = !"AJUSTE".equals(tipo) && valor != null && valor > 0;
                    if (!ajusteValido && !movimentoValido) {
                        Toast.makeText(this, "Informe uma quantidade válida", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if ("SAIDA".equals(tipo) && valor > ingrediente.getQuantidadeNumero()) {
                        Toast.makeText(this, "A saída não pode ser maior que o saldo atual", Toast.LENGTH_LONG).show();
                        return;
                    }
                    String motivo = edtMotivo.getText().toString().trim();
                    if (("SAIDA".equals(tipo) || "AJUSTE".equals(tipo)) && motivo.isEmpty()) {
                        Toast.makeText(this, "Informe o motivo para manter a auditoria do estoque", Toast.LENGTH_LONG).show();
                        return;
                    }
                    aplicarMovimentacaoEstoque(ingrediente, tipo, valor,
                            motivo);
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private void aplicarMovimentacaoEstoque(Ingrediente ingrediente, String tipo, float valor, String motivo) {
        float anterior = ingrediente.getQuantidadeNumero();
        float novoValor;

        if ("ENTRADA".equals(tipo)) {
            novoValor = anterior + valor;
        } else if ("SAIDA".equals(tipo)) {
            novoValor = Math.max(0f, anterior - valor);
        } else {
            novoValor = valor;
        }

        ingrediente.setQuantidadeNumero(novoValor);
        ingrediente.setQuantidade(formatarQuantidadeEstoque(novoValor, ingrediente.getUnidade()));
        ingrediente.setResponsavelVerificacao(getUsuarioAtual());
        ingrediente.setTimestampVerificacao(System.currentTimeMillis());
        atualizarStatusAutomatico(ingrediente);

        viewModel.atualizarIngrediente(ingrediente);
        registrarMovimentacaoEstoque(ingrediente, tipo, anterior, novoValor, valor, motivo);
        Toast.makeText(this, "Movimentação registrada", Toast.LENGTH_SHORT).show();
    }

    private void registrarMovimentacaoEstoque(Ingrediente ingrediente, String tipo, float anterior,
                                              float novoValor, float valor, String motivo) {
        Map<String, Object> dados = new HashMap<>();
        dados.put("ingredienteId", ingrediente.getId());
        dados.put("ingredienteNome", ingrediente.getNomeIngrediente());
        dados.put("tipo", tipo);
        dados.put("quantidadeInformada", valor);
        dados.put("quantidadeAnterior", anterior);
        dados.put("quantidadeAtual", novoValor);
        dados.put("unidade", ingrediente.getUnidade());
        dados.put("motivo", motivo);
        dados.put("dataCardapio", ingrediente.getDataCardapio());
        dados.put("responsavel", getUsuarioAtual());
        dados.put("timestamp", System.currentTimeMillis());

        empresaNode(FirebaseConstants.NODE_MOVIMENTACOES_ESTOQUE)
                .child(getDataAtual())
                .push()
                .setValue(dados);
    }

    private DatabaseReference empresaNode(String node) {
        return FirebaseDatabase.getInstance(FirebaseConstants.DATABASE_URL)
                .getReference(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual))
                .child(node);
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

    private String formatarQuantidadeEstoque(float quantidade, String unidade) {
        String sufixo = unidade != null && !unidade.trim().isEmpty() ? " " + unidade.trim() : "";
        return formatarNumero(quantidade) + sufixo;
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
