package com.example.visualizadorapp;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.visualizadorapp.adapter.TarefaPreparoAdapter;
import com.example.visualizadorapp.model.TarefaPreparo;
import com.example.visualizadorapp.viewmodel.GestaoPreparoViewModel;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class GestaoPreparoActivity extends AppCompatActivity {
    
    private GestaoPreparoViewModel viewModel;
    private RecyclerView recyclerViewTarefas;
    private android.view.View layoutEmptyState;
    private TarefaPreparoAdapter adapter;
    private TextView textDataSelecionada, textStatusGeral;
    private ChipGroup chipGroupFiltros;
    private FloatingActionButton fabNovaTarefa;
    private Button btnAnterior, btnProximo;
    
    private Calendar calendarioAtual;
    private String filtroAtual = "TODAS";
    private String turnoAtual = "MANHA"; // valor default
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gestao_preparo);
        findViewById(R.id.btnToolBack).setOnClickListener(v -> finish());
        
        // Receber turno do Intent se disponível
        turnoAtual = getIntent().getStringExtra("turno");
        if (turnoAtual == null || turnoAtual.isEmpty()) {
            turnoAtual = detectarTurnoAtual();
        }
        
        inicializarComponentes();
        configurarViewModel();
        configurarRecyclerView();
        configurarListeners();
        
        calendarioAtual = Calendar.getInstance();
        atualizarData();
    }
    
    private void inicializarComponentes() {
        recyclerViewTarefas = findViewById(R.id.recyclerViewTarefas);
        layoutEmptyState = findViewById(R.id.layoutEmptyState);
        textDataSelecionada = findViewById(R.id.textDataSelecionada);
        textStatusGeral = findViewById(R.id.textStatusGeral);
        chipGroupFiltros = findViewById(R.id.chipGroupFiltros);
        fabNovaTarefa = findViewById(R.id.fabNovaTarefa);
        btnAnterior = findViewById(R.id.btnDiaAnterior);
        btnProximo = findViewById(R.id.btnProximoDia);
        
        // Configurar filtros
        configurarFiltros();
    }
    
    private void configurarFiltros() {
        chipGroupFiltros.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.chipTodas) {
                filtroAtual = "TODAS";
            } else if (checkedId == R.id.chipPendentes) {
                filtroAtual = "PENDENTE";
            } else if (checkedId == R.id.chipEmAndamento) {
                filtroAtual = "EM_ANDAMENTO";
            } else if (checkedId == R.id.chipConcluidas) {
                filtroAtual = "CONCLUIDA";
            } else if (checkedId == R.id.chipMeuTurno) {
                filtroAtual = "MEU_TURNO";
            }
            carregarTarefas();
        });
    }
    
    private void configurarViewModel() {
        viewModel = new ViewModelProvider(this).get(GestaoPreparoViewModel.class);
    }
    
    private void configurarRecyclerView() {
        adapter = new TarefaPreparoAdapter(
            tarefa -> abrirDetalhesTarefa(tarefa),
            tarefa -> marcarComoEmAndamento(tarefa),
            tarefa -> marcarComoConcluida(tarefa)
        );
        
        recyclerViewTarefas.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewTarefas.setAdapter(adapter);
    }
    
    private void configurarListeners() {
        btnAnterior.setOnClickListener(v -> {
            calendarioAtual.add(Calendar.DAY_OF_MONTH, -1);
            atualizarData();
        });
        
        btnProximo.setOnClickListener(v -> {
            calendarioAtual.add(Calendar.DAY_OF_MONTH, 1);
            atualizarData();
        });
        
        fabNovaTarefa.setOnClickListener(v -> abrirDialogNovaTarefa());
    }
    
    private void atualizarData() {
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());
        textDataSelecionada.setText(sdf.format(calendarioAtual.getTime()));
        carregarTarefas();
    }
    
    private void carregarTarefas() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        String dataAtual = sdf.format(calendarioAtual.getTime());
        
        if (filtroAtual.equals("TODAS")) {
            viewModel.getTarefasPorData(dataAtual).observe(this, tarefas -> {
                adapter.setTarefas(tarefas);
                atualizarStatusGeral(tarefas.size());
                mostrarEmptyState(tarefas.isEmpty());
            });
        } else if (filtroAtual.equals("MEU_TURNO")) {
            viewModel.getTarefasPorDataETurno(dataAtual, turnoAtual).observe(this, tarefas -> {
                adapter.setTarefas(tarefas);
                atualizarStatusGeral(tarefas.size());
                mostrarEmptyState(tarefas.isEmpty());
            });
        } else {
            viewModel.getTarefasPorDataEStatus(dataAtual, filtroAtual).observe(this, tarefas -> {
                adapter.setTarefas(tarefas);
                atualizarStatusGeral(tarefas.size());
                mostrarEmptyState(tarefas.isEmpty());
            });
        }
        
        // Atualizar contadores
        viewModel.getCountTarefasPendentes(dataAtual).observe(this, count -> {
            Chip chipPendentes = findViewById(R.id.chipPendentes);
            if (chipPendentes != null && count != null) {
                chipPendentes.setText("Pendentes (" + count + ")");
            }
        });
        
        viewModel.getCountTarefasConcluidas(dataAtual).observe(this, count -> {
            Chip chipConcluidas = findViewById(R.id.chipConcluidas);
            if (chipConcluidas != null && count != null) {
                chipConcluidas.setText("Concluídas (" + count + ")");
            }
        });
    }
    
    private void atualizarStatusGeral(int totalTarefas) {
        textStatusGeral.setText("Total de tarefas: " + totalTarefas);
    }
    
    private void mostrarEmptyState(boolean mostrar) {
        if (layoutEmptyState != null) {
            layoutEmptyState.setVisibility(mostrar ? android.view.View.VISIBLE : android.view.View.GONE);
            recyclerViewTarefas.setVisibility(mostrar ? android.view.View.GONE : android.view.View.VISIBLE);
        }
    }

    private boolean contemCaracteresPerigosos(String text) {
        return text.matches(".*[<>{}\\[\\];].*");
    }

    private void abrirDialogNovaTarefa() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_nova_tarefa, null);

        EditText editDescricao          = dialogView.findViewById(R.id.editDescricaoTarefa);
        Spinner spinnerTipo             = dialogView.findViewById(R.id.spinnerTipoAtribuicao);
        Spinner spinnerTurno            = dialogView.findViewById(R.id.spinnerTurno);
        Spinner spinnerCargo            = dialogView.findViewById(R.id.spinnerCargo);
        Spinner spinnerPlantaoCargo     = dialogView.findViewById(R.id.spinnerPlantaoCargo);
        Spinner spinnerFuncionario      = dialogView.findViewById(R.id.spinnerFuncionario);
        Spinner spinnerPrioridade       = dialogView.findViewById(R.id.spinnerPrioridade);
        EditText editObservacao         = dialogView.findViewById(R.id.editObservacao);
        TextView textFuncionarioHint    = dialogView.findViewById(R.id.textFuncionarioHint);
        LinearLayout layoutTurno        = dialogView.findViewById(R.id.layoutTurno);
        LinearLayout layoutCargo        = dialogView.findViewById(R.id.layoutCargo);
        LinearLayout layoutFuncionario  = dialogView.findViewById(R.id.layoutFuncionario);

        // Lista mutável de nomes para o spinner de funcionários
        List<String> nomesFuncionarios = new ArrayList<>();
        nomesFuncionarios.add("Carregando...");
        ArrayAdapter<String> funcionarioAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, nomesFuncionarios);
        funcionarioAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerFuncionario.setAdapter(funcionarioAdapter);

        // Spinner: tipo de atribuição
        String[] tipos = {"Plantão inteiro", "Cargo específico", "Funcionário específico"};
        ArrayAdapter<String> tipoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, tipos);
        tipoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTipo.setAdapter(tipoAdapter);

        // Spinner: plantões (quando "Plantão inteiro")
        String[] plantoes = {"Plantão A", "Plantão B", "Todos os Plantões"};
        ArrayAdapter<String> turnoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, plantoes);
        turnoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTurno.setAdapter(turnoAdapter);

        // Spinner: plantões para cargo/funcionário
        String[] plantoesCargo = {"Todos os Plantões", "Plantão A", "Plantão B"};
        ArrayAdapter<String> plantaoCargoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, plantoesCargo);
        plantaoCargoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPlantaoCargo.setAdapter(plantaoCargoAdapter);

        // Spinner: cargos da cozinha (usando nomes exatos do enum Cargo para comparação correta)
        String[] cargos = {
            "Cozinheiro", "Auxiliar de Cozinha", "Copeira", "Copeiro Noturno",
            "Meio Oficial (Plantão)", "Estoquista", "Técnica em Nutrição", "Líder de Cozinha"
        };
        ArrayAdapter<String> cargoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, cargos);
        cargoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCargo.setAdapter(cargoAdapter);

        // Spinner: prioridade
        String[] prioridades = {"1 - Baixa", "2 - Normal", "3 - Média", "4 - Alta", "5 - Urgente"};
        ArrayAdapter<String> prioridadeAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, prioridades);
        prioridadeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPrioridade.setAdapter(prioridadeAdapter);
        spinnerPrioridade.setSelection(2); // Média por padrão

        // Helper: recarrega lista de funcionários filtrada por cargo + plantão
        Runnable atualizarFuncionarios = () -> {
            if (spinnerTipo.getSelectedItemPosition() != 2) return;
            String cargoSel = (String) spinnerCargo.getSelectedItem();
            String plantaoSel = (String) spinnerPlantaoCargo.getSelectedItem();
            // Sempre manter ao menos 1 item para evitar IndexOutOfBoundsException no Spinner
            nomesFuncionarios.clear();
            nomesFuncionarios.add("Carregando...");
            funcionarioAdapter.notifyDataSetChanged();
            textFuncionarioHint.setVisibility(View.VISIBLE);
            textFuncionarioHint.setText("Buscando funcionários...");
            FirebaseDatabase.getInstance().getReference("usuarios")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(DataSnapshot snapshot) {
                        List<String> encontrados = new ArrayList<>();
                        // Resolver cargo selecionado para o enum para comparação robusta
                        com.example.visualizadorapp.model.Cargo cargoEnum =
                            com.example.visualizadorapp.model.Cargo.fromString(cargoSel);
                        for (DataSnapshot snap : snapshot.getChildren()) {
                            String cargo = snap.child("cargo").getValue(String.class);
                            String plantao = snap.child("plantao").getValue(String.class);
                            String nome = snap.child("nome").getValue(String.class);
                            if (nome == null || cargo == null) continue;
                            // Comparar via enum (suporta "COZINHEIRO", "Cozinheiro", etc.)
                            com.example.visualizadorapp.model.Cargo cargoFirebase =
                                com.example.visualizadorapp.model.Cargo.fromString(cargo);
                            String plantaoNorm = plantao != null
                                ? (plantao.equalsIgnoreCase("A") ? "Plantão A"
                                : plantao.equalsIgnoreCase("B") ? "Plantão B" : plantao)
                                : "";
                            boolean cargoOk = cargoFirebase == cargoEnum
                                && cargoEnum != com.example.visualizadorapp.model.Cargo.USUARIO_COMUM;
                            boolean plantaoOk = "Todos os Plantões".equals(plantaoSel)
                                || plantaoNorm.equalsIgnoreCase(plantaoSel);
                            if (cargoOk && plantaoOk) encontrados.add(nome);
                        }
                        nomesFuncionarios.clear();
                        if (encontrados.isEmpty()) {
                            nomesFuncionarios.add("Nenhum funcionário encontrado");
                            textFuncionarioHint.setText("Nenhum funcionário neste cargo/plantão");
                        } else {
                            nomesFuncionarios.addAll(encontrados);
                            textFuncionarioHint.setVisibility(View.GONE);
                        }
                        funcionarioAdapter.notifyDataSetChanged();
                    }
                    @Override
                    public void onCancelled(DatabaseError error) {
                        nomesFuncionarios.clear();
                        nomesFuncionarios.add("Erro ao carregar");
                        funcionarioAdapter.notifyDataSetChanged();
                        textFuncionarioHint.setText("Erro ao carregar funcionários");
                    }
                });
        };

        // Mostrar/ocultar seções conforme tipo
        spinnerTipo.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                switch (pos) {
                    case 0: // Plantão inteiro
                        layoutTurno.setVisibility(View.VISIBLE);
                        layoutCargo.setVisibility(View.GONE);
                        layoutFuncionario.setVisibility(View.GONE);
                        break;
                    case 1: // Cargo específico
                        layoutTurno.setVisibility(View.GONE);
                        layoutCargo.setVisibility(View.VISIBLE);
                        layoutFuncionario.setVisibility(View.GONE);
                        break;
                    case 2: // Funcionário específico
                        layoutTurno.setVisibility(View.GONE);
                        layoutCargo.setVisibility(View.VISIBLE);
                        layoutFuncionario.setVisibility(View.VISIBLE);
                        atualizarFuncionarios.run();
                        break;
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Recarregar funcionários ao mudar cargo ou plantão (só se estiver em "Funcionário específico")
        AdapterView.OnItemSelectedListener recarregarListener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (spinnerTipo.getSelectedItemPosition() == 2) atualizarFuncionarios.run();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };
        spinnerCargo.setOnItemSelectedListener(recarregarListener);
        spinnerPlantaoCargo.setOnItemSelectedListener(recarregarListener);

        AlertDialog dialog = builder.setView(dialogView)
            .setTitle("Nova Tarefa de Pré-Preparo")
            .setPositiveButton("Criar", null) // null para controlar manualmente (evitar dismiss automático)
            .setNegativeButton("Cancelar", null)
            .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String descricao = editDescricao.getText().toString().trim();
            if (descricao.isEmpty()) {
                Toast.makeText(this, "Descrição é obrigatória", Toast.LENGTH_SHORT).show();
                return;
            }
            if (descricao.length() > 500) {
                Toast.makeText(this, "Descrição muito longa (máx. 500 caracteres)", Toast.LENGTH_SHORT).show();
                return;
            }
            if (contemCaracteresPerigosos(descricao)) {
                Toast.makeText(this, "Descrição contém caracteres inválidos", Toast.LENGTH_SHORT).show();
                return;
            }

            String observacao = editObservacao.getText().toString().trim();
            if (observacao.length() > 500) {
                Toast.makeText(this, "Observação muito longa (máx. 500 caracteres)", Toast.LENGTH_SHORT).show();
                return;
            }

            int tipoPos = spinnerTipo.getSelectedItemPosition();
            if (tipoPos == 2) {
                String funcSel = nomesFuncionarios.isEmpty() ? "" : nomesFuncionarios.get(spinnerFuncionario.getSelectedItemPosition());
                if (funcSel.isEmpty() || funcSel.startsWith("Nenhum") || funcSel.startsWith("Erro")) {
                    Toast.makeText(this, "Selecione um funcionário válido", Toast.LENGTH_SHORT).show();
                    return;
                }
            }

            TarefaPreparo novaTarefa = new TarefaPreparo();
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            novaTarefa.setDataCardapio(sdf.format(calendarioAtual.getTime()));
            novaTarefa.setDescricaoTarefa(descricao);
            novaTarefa.setPrioridade(spinnerPrioridade.getSelectedItemPosition() + 1);
            novaTarefa.setObservacao(editObservacao.getText().toString().trim());
            novaTarefa.setStatus("PENDENTE");

            switch (tipoPos) {
                case 0: // Plantão inteiro
                    novaTarefa.setTipoAtribuicao("TURNO_TODO");
                    novaTarefa.setTurnoResponsavel((String) spinnerTurno.getSelectedItem());
                    break;
                case 1: // Cargo específico
                    novaTarefa.setTipoAtribuicao("CARGO_ESPECIFICO");
                    novaTarefa.setCargoResponsavel((String) spinnerCargo.getSelectedItem());
                    novaTarefa.setTurnoResponsavel((String) spinnerPlantaoCargo.getSelectedItem());
                    break;
                case 2: // Funcionário específico
                    novaTarefa.setTipoAtribuicao("FUNCIONARIO_ESPECIFICO");
                    novaTarefa.setCargoResponsavel((String) spinnerCargo.getSelectedItem());
                    novaTarefa.setTurnoResponsavel((String) spinnerPlantaoCargo.getSelectedItem());
                    novaTarefa.setResponsavel(nomesFuncionarios.get(spinnerFuncionario.getSelectedItemPosition()));
                    break;
            }

            viewModel.inserirTarefa(novaTarefa);
            Toast.makeText(this, "Tarefa criada com sucesso!", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        }));

        dialog.show();
    }
    
    private void abrirDetalhesTarefa(TarefaPreparo tarefa) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_detalhes_tarefa, null);
        
        TextView textDescricao = dialogView.findViewById(R.id.textDetalhesDescricao);
        TextView textTurno = dialogView.findViewById(R.id.textDetalhesTurno);
        TextView textStatus = dialogView.findViewById(R.id.textDetalhesStatus);
        TextView textPrioridade = dialogView.findViewById(R.id.textDetalhesPrioridade);
        TextView textResponsavel = dialogView.findViewById(R.id.textDetalhesResponsavel);
        TextView textObservacao = dialogView.findViewById(R.id.textDetalhesObservacao);
        
        textDescricao.setText(tarefa.getDescricaoTarefa());
        textStatus.setText("Status: " + tarefa.getStatus());
        textPrioridade.setText("Prioridade: " + tarefa.getPrioridade());
        textObservacao.setText(tarefa.getObservacao() != null ? tarefa.getObservacao() : "Sem observações");

        // Montar texto de atribuição baseado no tipo
        String tipo = tarefa.getTipoAtribuicao();
        String atribuicaoTexto;
        if ("TURNO_TODO".equals(tipo)) {
            atribuicaoTexto = "Plantão: " + (tarefa.getTurnoResponsavel() != null ? tarefa.getTurnoResponsavel() : "—");
        } else if ("CARGO_ESPECIFICO".equals(tipo)) {
            String plantao = tarefa.getTurnoResponsavel() != null ? tarefa.getTurnoResponsavel() : "Todos os Plantões";
            atribuicaoTexto = "Cargo: " + (tarefa.getCargoResponsavel() != null ? tarefa.getCargoResponsavel() : "—")
                + " | " + plantao;
        } else if ("FUNCIONARIO_ESPECIFICO".equals(tipo)) {
            String plantao = tarefa.getTurnoResponsavel() != null ? tarefa.getTurnoResponsavel() : "Todos os Plantões";
            atribuicaoTexto = "Cargo: " + (tarefa.getCargoResponsavel() != null ? tarefa.getCargoResponsavel() : "—")
                + " | " + plantao
                + " | Funcionário: " + (tarefa.getResponsavel() != null ? tarefa.getResponsavel() : "—");
        } else {
            atribuicaoTexto = tarefa.getTurnoResponsavel() != null ? tarefa.getTurnoResponsavel() : "—";
        }
        textTurno.setText(atribuicaoTexto);
        textResponsavel.setText("Responsável: " +
            (tarefa.getResponsavel() != null ? tarefa.getResponsavel() : "Não atribuído"));
        
        builder.setView(dialogView)
            .setTitle("Detalhes da Tarefa")
            .setPositiveButton("OK", null)
            .create()
            .show();
    }
    
    private void marcarComoEmAndamento(TarefaPreparo tarefa) {
        String nomeUsuario = FirebaseAuth.getInstance().getCurrentUser() != null ?
            FirebaseAuth.getInstance().getCurrentUser().getDisplayName() : "Usuário";
        
        viewModel.iniciarTarefa(tarefa, nomeUsuario);
        Toast.makeText(this, "Tarefa iniciada!", Toast.LENGTH_SHORT).show();
    }
    
    private void marcarComoConcluida(TarefaPreparo tarefa) {
        viewModel.marcarTarefaComoConcluida(tarefa);
        Toast.makeText(this, "Tarefa concluída! ✅", Toast.LENGTH_SHORT).show();
    }
    
    private String detectarTurnoAtual() {
        int hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        // Plantão A: 06:00–18:00, Plantão B: 18:00–06:00
        return (hora >= 6 && hora < 18) ? "Plantão A" : "Plantão B";
    }
}
