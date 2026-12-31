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

import com.example.visualizadorapp.adapter.PassagemTurnoAdapter;
import com.example.visualizadorapp.model.Cargo;
import com.example.visualizadorapp.model.PassagemTurno;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.viewmodel.PassagemTurnoViewModel;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.tabs.TabLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class PassagemTurnoActivity extends AppCompatActivity {
    
    private PassagemTurnoViewModel viewModel;
    private RecyclerView recyclerViewPassagens;
    private android.view.View layoutEmptyState;
    private PassagemTurnoAdapter adapter;
    private TextView textTurnoAtual, textMensagensNaoLidas;
    private TabLayout tabLayoutFiltros;
    private FloatingActionButton fabNovaPassagem;
    
    private String turnoAtual;
    private String dataAtual;
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_passagem_turno);
        findViewById(R.id.btnToolBack).setOnClickListener(v -> finish());
        
        turnoAtual = detectarTurnoAtual();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        dataAtual = sdf.format(Calendar.getInstance().getTime());
        
        inicializarComponentes();
        configurarViewModel();
        configurarRecyclerView();
        configurarListeners();
        
        carregarPassagens();
    }
    
    private void inicializarComponentes() {
        recyclerViewPassagens = findViewById(R.id.recyclerViewPassagens);
        layoutEmptyState = findViewById(R.id.layoutEmptyState);
        textTurnoAtual = findViewById(R.id.textTurnoAtual);
        textMensagensNaoLidas = findViewById(R.id.textMensagensNaoLidas);
        tabLayoutFiltros = findViewById(R.id.tabLayoutFiltros);
        fabNovaPassagem = findViewById(R.id.fabNovaPassagem);
        
        textTurnoAtual.setText("Turno Atual: " + turnoAtual);
        
        // Configurar Tabs
        tabLayoutFiltros.addTab(tabLayoutFiltros.newTab().setText("Não Lidas"));
        tabLayoutFiltros.addTab(tabLayoutFiltros.newTab().setText("Todas"));
        tabLayoutFiltros.addTab(tabLayoutFiltros.newTab().setText("Urgentes"));
    }
    
    private void configurarViewModel() {
        viewModel = new ViewModelProvider(this).get(PassagemTurnoViewModel.class);
        
        // Observar contagem de não lidas
        viewModel.getCountPassagensNaoLidas(turnoAtual).observe(this, count -> {
            if (count != null && count > 0) {
                textMensagensNaoLidas.setText(count + " mensagens não lidas");
                textMensagensNaoLidas.setVisibility(View.VISIBLE);
            } else {
                textMensagensNaoLidas.setVisibility(View.GONE);
            }
        });
    }
    
    private void configurarRecyclerView() {
        adapter = new PassagemTurnoAdapter(
            passagem -> marcarComoLida(passagem),
            passagem -> abrirDetalhesPassagem(passagem)
        );
        
        recyclerViewPassagens.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewPassagens.setAdapter(adapter);
    }
    
    private void configurarListeners() {
        tabLayoutFiltros.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                carregarPassagens();
            }
            
            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}
            
            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
        
        fabNovaPassagem.setOnClickListener(v -> abrirDialogNovaPassagem());
    }
    
    private void carregarPassagens() {
        int posicaoTab = tabLayoutFiltros.getSelectedTabPosition();
        
        switch (posicaoTab) {
            case 0: // Não Lidas
                viewModel.getPassagensNaoLidasPorTurno(turnoAtual).observe(this, passagens -> {
                    adapter.setPassagens(passagens);
                    mostrarEmptyState(passagens.isEmpty());
                });
                break;
                
            case 1: // Todas
                viewModel.getPassagensPorData(dataAtual).observe(this, passagens -> {
                    adapter.setPassagens(passagens);
                    mostrarEmptyState(passagens.isEmpty());
                });
                break;
                
            case 2: // Urgentes
                viewModel.getPassagensUrgentes().observe(this, passagens -> {
                    adapter.setPassagens(passagens);
                    mostrarEmptyState(passagens.isEmpty());
                });
                break;
        }
    }
    
    private void mostrarEmptyState(boolean mostrar) {
        if (layoutEmptyState != null) {
            layoutEmptyState.setVisibility(mostrar ? android.view.View.VISIBLE : android.view.View.GONE);
            recyclerViewPassagens.setVisibility(mostrar ? android.view.View.GONE : android.view.View.VISIBLE);
        }
    }

    private void abrirDialogNovaPassagem() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_nova_passagem, null);

        EditText editMensagem           = dialogView.findViewById(R.id.editMensagemPassagem);
        EditText editTarefasConcluidas  = dialogView.findViewById(R.id.editTarefasConcluidas);
        EditText editTarefasPendentes   = dialogView.findViewById(R.id.editTarefasPendentes);
        EditText editProblemas          = dialogView.findViewById(R.id.editProblemas);
        EditText editMudancas           = dialogView.findViewById(R.id.editMudancas);
        Spinner spinnerTipoDestinatario = dialogView.findViewById(R.id.spinnerTipoDestinatario);
        Spinner spinnerTurnoDestino     = dialogView.findViewById(R.id.spinnerTurnoDestino);
        Spinner spinnerCargo            = dialogView.findViewById(R.id.spinnerCargo);
        Spinner spinnerPlantaoCargo     = dialogView.findViewById(R.id.spinnerPlantaoCargo);
        Spinner spinnerFuncionario      = dialogView.findViewById(R.id.spinnerFuncionario);
        Spinner spinnerTipoMensagem     = dialogView.findViewById(R.id.spinnerTipoMensagem);
        TextView textFuncionarioHint    = dialogView.findViewById(R.id.textFuncionarioHint);
        LinearLayout layoutPlantao      = dialogView.findViewById(R.id.layoutPlantao);
        LinearLayout layoutCargo        = dialogView.findViewById(R.id.layoutCargo);
        LinearLayout layoutFuncionario  = dialogView.findViewById(R.id.layoutFuncionario);

        // Lista dinamica de funcionarios
        List<String> nomesFuncionarios = new ArrayList<>();
        List<String> idsFuncionarios = new ArrayList<>();
        nomesFuncionarios.add("Carregando...");
        ArrayAdapter<String> funcionarioAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, nomesFuncionarios);
        funcionarioAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerFuncionario.setAdapter(funcionarioAdapter);

        // Spinner: tipo de destinatario
        String[] tiposDestinatario = {"Plantao inteiro", "Cargo especifico", "Funcionario especifico"};
        ArrayAdapter<String> tipoDestAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, tiposDestinatario);
        tipoDestAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTipoDestinatario.setAdapter(tipoDestAdapter);

        // Spinner: plantao de destino (quando "Plantao inteiro")
        String[] plantoes = {"Plantao A", "Plantao B", "Todos os Plantoes"};
        ArrayAdapter<String> plantaoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, plantoes);
        plantaoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTurnoDestino.setAdapter(plantaoAdapter);

        // Spinner: plantao para cargo/funcionario
        String[] plantoesCargo = {"Todos os Plantoes", "Plantao A", "Plantao B"};
        ArrayAdapter<String> plantaoCargoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, plantoesCargo);
        plantaoCargoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPlantaoCargo.setAdapter(plantaoCargoAdapter);

        // Spinner: cargos
        String[] cargos = {
            "Cozinheiro", "Auxiliar de Cozinha", "Copeira", "Copeiro Noturno",
            "Meio Oficial (Plantao)", "Estoquista", "Tecnica em Nutricao", "Lider de Cozinha"
        };
        ArrayAdapter<String> cargoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, cargos);
        cargoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCargo.setAdapter(cargoAdapter);

        // Spinner: tipo de mensagem
        String[] tipos = {"INFORMACAO", "ALERTA", "URGENTE"};
        ArrayAdapter<String> tipoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, tipos);
        tipoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTipoMensagem.setAdapter(tipoAdapter);

        // Helper: recarregar lista de funcionarios
        Runnable atualizarFuncionarios = () -> {
            if (spinnerTipoDestinatario.getSelectedItemPosition() != 2) return;
            String cargoSel = (String) spinnerCargo.getSelectedItem();
            String plantaoSel = (String) spinnerPlantaoCargo.getSelectedItem();
            nomesFuncionarios.clear();
            idsFuncionarios.clear();
            nomesFuncionarios.add("Carregando...");
            funcionarioAdapter.notifyDataSetChanged();
            textFuncionarioHint.setVisibility(View.VISIBLE);
            textFuncionarioHint.setText("Buscando funcionarios...");
            EmpresaContext.carregarEmpresaIdUsuarioAtualEstrito(empresaId -> {
                if (empresaId == null) {
                    textFuncionarioHint.setText("Empresa indisponível");
                    return;
                }
                EmpresaContext.empresaNodeRef(empresaId, "funcionarios")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(DataSnapshot snapshot) {
                        if (!cargoSel.equals(spinnerCargo.getSelectedItem())
                                || !plantaoSel.equals(spinnerPlantaoCargo.getSelectedItem())) return;
                        List<String> encontrados = new ArrayList<>();
                        idsFuncionarios.clear();
                        Cargo cargoEnum = Cargo.fromString(cargoSel);
                        for (DataSnapshot snap : snapshot.getChildren()) {
                            String cargo = snap.child("cargo").getValue(String.class);
                            String plantao = snap.child("plantao").getValue(String.class);
                            String nome = snap.child("nome").getValue(String.class);
                            if (nome == null || cargo == null) continue;
                            Cargo cargoFirebase = Cargo.fromString(cargo);
                            String plantaoNorm = plantao != null
                                ? (plantao.equalsIgnoreCase("A") ? "Plantao A"
                                : plantao.equalsIgnoreCase("B") ? "Plantao B" : plantao)
                                : "";
                            boolean cargoOk = cargoFirebase == cargoEnum
                                && cargoEnum != Cargo.USUARIO_COMUM;
                            boolean plantaoOk = "Todos os Plantoes".equals(plantaoSel)
                                || plantaoNorm.equalsIgnoreCase(plantaoSel);
                            if (cargoOk && plantaoOk && snap.getKey() != null
                                    && Boolean.TRUE.equals(snap.child("ativo").getValue(Boolean.class))) {
                                encontrados.add(nome);
                                idsFuncionarios.add(snap.getKey());
                            }
                        }
                        nomesFuncionarios.clear();
                        if (encontrados.isEmpty()) {
                            nomesFuncionarios.add("Nenhum funcionario encontrado");
                            textFuncionarioHint.setText("Nenhum funcionario neste cargo/plantao");
                        } else {
                            nomesFuncionarios.addAll(encontrados);
                            textFuncionarioHint.setVisibility(View.GONE);
                        }
                        funcionarioAdapter.notifyDataSetChanged();
                    }
                    @Override
                    public void onCancelled(DatabaseError error) {
                        nomesFuncionarios.clear();
                        idsFuncionarios.clear();
                        nomesFuncionarios.add("Erro ao carregar");
                        funcionarioAdapter.notifyDataSetChanged();
                        textFuncionarioHint.setText("Erro ao carregar funcionarios");
                    }
                });
            });
        };

        // Mostrar/ocultar secoes conforme tipo
        spinnerTipoDestinatario.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                switch (pos) {
                    case 0: // Plantao inteiro
                        layoutPlantao.setVisibility(View.VISIBLE);
                        layoutCargo.setVisibility(View.GONE);
                        layoutFuncionario.setVisibility(View.GONE);
                        break;
                    case 1: // Cargo especifico
                        layoutPlantao.setVisibility(View.GONE);
                        layoutCargo.setVisibility(View.VISIBLE);
                        layoutFuncionario.setVisibility(View.GONE);
                        break;
                    case 2: // Funcionario especifico
                        layoutPlantao.setVisibility(View.GONE);
                        layoutCargo.setVisibility(View.VISIBLE);
                        layoutFuncionario.setVisibility(View.VISIBLE);
                        atualizarFuncionarios.run();
                        break;
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        AdapterView.OnItemSelectedListener recarregarListener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (spinnerTipoDestinatario.getSelectedItemPosition() == 2) atualizarFuncionarios.run();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };
        spinnerCargo.setOnItemSelectedListener(recarregarListener);
        spinnerPlantaoCargo.setOnItemSelectedListener(recarregarListener);

        AlertDialog dialog = builder.setView(dialogView)
            .setTitle("Nova Passagem de Turno")
            .setPositiveButton("Enviar", null)
            .setNegativeButton("Cancelar", null)
            .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String mensagem = editMensagem.getText().toString().trim();
            if (mensagem.isEmpty()) {
                Toast.makeText(this, "Mensagem é obrigatória", Toast.LENGTH_SHORT).show();
                return;
            }
            if (mensagem.length() > 500) {
                Toast.makeText(this, "Mensagem muito longa (máx. 500 caracteres)", Toast.LENGTH_SHORT).show();
                return;
            }
            if (mensagem.matches(".*[<>{}\\[\\];].*")) {
                Toast.makeText(this, "Mensagem contém caracteres inválidos", Toast.LENGTH_SHORT).show();
                return;
            }
            int tipoPos = spinnerTipoDestinatario.getSelectedItemPosition();
            int funcionarioPos = spinnerFuncionario.getSelectedItemPosition();
            if (tipoPos == 2 && (funcionarioPos < 0 || funcionarioPos >= idsFuncionarios.size())) {
                Toast.makeText(this, "Selecione um funcionário válido", Toast.LENGTH_SHORT).show();
                return;
            }

            PassagemTurno novaPassagem = new PassagemTurno();
            novaPassagem.setData(dataAtual);
            novaPassagem.setTurnoOrigem(turnoAtual);
            novaPassagem.setMensagem(mensagem);
            novaPassagem.setTipoMensagem((String) spinnerTipoMensagem.getSelectedItem());
            novaPassagem.setTarefasConcluidas(editTarefasConcluidas.getText().toString().trim());
            novaPassagem.setTarefasPendentes(editTarefasPendentes.getText().toString().trim());
            novaPassagem.setProblemas(editProblemas.getText().toString().trim());
            novaPassagem.setMudancas(editMudancas.getText().toString().trim());

            if (FirebaseAuth.getInstance().getCurrentUser() != null) {
                novaPassagem.setUsuarioOrigem(FirebaseAuth.getInstance().getCurrentUser().getDisplayName());
            }

            switch (tipoPos) {
                case 0: // Plantao inteiro
                    novaPassagem.setTipoAtribuicao("PLANTAO");
                    novaPassagem.setTurnoDestino((String) spinnerTurnoDestino.getSelectedItem());
                    break;
                case 1: // Cargo especifico
                    novaPassagem.setTipoAtribuicao("CARGO_ESPECIFICO");
                    novaPassagem.setCargoDestinatario((String) spinnerCargo.getSelectedItem());
                    novaPassagem.setTurnoDestino((String) spinnerPlantaoCargo.getSelectedItem());
                    break;
                case 2: // Funcionario especifico
                    novaPassagem.setTipoAtribuicao("FUNCIONARIO_ESPECIFICO");
                    novaPassagem.setCargoDestinatario((String) spinnerCargo.getSelectedItem());
                    novaPassagem.setTurnoDestino((String) spinnerPlantaoCargo.getSelectedItem());
                    novaPassagem.setFuncionarioDestinatario(nomesFuncionarios.get(funcionarioPos));
                    novaPassagem.setFuncionarioDestinatarioUid(idsFuncionarios.get(funcionarioPos));
                    break;
            }

            Button enviar = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            CharSequence rotulo = enviar.getText();
            enviar.setText("Enviando…");
            enviar.setEnabled(false);
            viewModel.inserirPassagem(novaPassagem)
                    .addOnSuccessListener(unused -> {
                        if (!dialog.isShowing() || isFinishing() || isDestroyed()) return;
                        Toast.makeText(this, "Passagem enviada com sucesso!", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    })
                    .addOnFailureListener(error -> {
                        if (!dialog.isShowing() || isFinishing() || isDestroyed()) return;
                        enviar.setText(rotulo);
                        enviar.setEnabled(true);
                        Toast.makeText(this, "Não foi possível enviar a passagem. Tente novamente.", Toast.LENGTH_LONG).show();
                    });
        }));

        dialog.show();
    }
    
    private void abrirDetalhesPassagem(PassagemTurno passagem) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_detalhes_passagem, null);
        
        TextView textUsuario = dialogView.findViewById(R.id.textDetalhesUsuario);
        TextView textTurnos = dialogView.findViewById(R.id.textDetalhesTurnos);
        TextView textMensagem = dialogView.findViewById(R.id.textDetalhesMensagem);
        TextView textTarefasConcluidas = dialogView.findViewById(R.id.textDetalhesTarefasConcluidas);
        TextView textTarefasPendentes = dialogView.findViewById(R.id.textDetalhesTarefasPendentes);
        TextView textProblemas = dialogView.findViewById(R.id.textDetalhesProblemas);
        TextView textMudancas = dialogView.findViewById(R.id.textDetalhesMudancas);
        TextView textHora = dialogView.findViewById(R.id.textDetalhesHora);
        
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
        
        textUsuario.setText("De: " + (passagem.getUsuarioOrigem() != null ? passagem.getUsuarioOrigem() : "Sistema"));

        String destino;
        if ("FUNCIONARIO_ESPECIFICO".equals(passagem.getTipoAtribuicao()) && passagem.getFuncionarioDestinatario() != null) {
            destino = passagem.getFuncionarioDestinatario()
                + (passagem.getCargoDestinatario() != null ? " (" + passagem.getCargoDestinatario() + ")" : "");
        } else if ("CARGO_ESPECIFICO".equals(passagem.getTipoAtribuicao()) && passagem.getCargoDestinatario() != null) {
            destino = passagem.getCargoDestinatario()
                + (passagem.getTurnoDestino() != null ? " - " + passagem.getTurnoDestino() : "");
        } else {
            destino = passagem.getTurnoDestino() != null ? passagem.getTurnoDestino() : "-";
        }
        textTurnos.setText(passagem.getTurnoOrigem() + " → " + destino);
        textMensagem.setText(passagem.getMensagem());
        textHora.setText(sdf.format(passagem.getTimestamp()));
        
        // Campos opcionais
        configurarCampoOpcional(textTarefasConcluidas, passagem.getTarefasConcluidas(), "✅ Tarefas Concluídas:\n");
        configurarCampoOpcional(textTarefasPendentes, passagem.getTarefasPendentes(), "⏳ Tarefas Pendentes:\n");
        configurarCampoOpcional(textProblemas, passagem.getProblemas(), "⚠️ Problemas:\n");
        configurarCampoOpcional(textMudancas, passagem.getMudancas(), "🔄 Mudanças:\n");
        
        builder.setView(dialogView)
            .setTitle(getTipoEmoji(passagem.getTipoMensagem()) + " Passagem de Turno")
            .setPositiveButton("OK", null)
            .create()
            .show();
    }
    
    private void configurarCampoOpcional(TextView textView, String valor, String prefixo) {
        if (valor != null && !valor.trim().isEmpty()) {
            textView.setText(prefixo + valor);
            textView.setVisibility(View.VISIBLE);
        } else {
            textView.setVisibility(View.GONE);
        }
    }
    
    private void marcarComoLida(PassagemTurno passagem) {
        if (!passagem.isLida()) {
            viewModel.marcarComoLida(passagem.getId());
        }
    }
    
    private String[] getProximosTurnos() {
        // Retorna o outro plantao como primeiro item
        if ("Plantao A".equals(turnoAtual)) {
            return new String[]{"Plantao B", "Todos os Plantoes"};
        } else {
            return new String[]{"Plantao A", "Todos os Plantoes"};
        }
    }
    
    private String detectarTurnoAtual() {
        int hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        // Plantao A: 06:00-18:00, Plantao B: 18:00-06:00
        return (hora >= 6 && hora < 18) ? "Plantao A" : "Plantao B";
    }
    
    private String getTipoEmoji(String tipo) {
        if (tipo == null) return "";
        switch (tipo) {
            case "INFORMACAO": return "ℹ️";
            case "ALERTA": return "⚠️";
            case "URGENTE": return "🚨";
            default: return "";
        }
    }
}
