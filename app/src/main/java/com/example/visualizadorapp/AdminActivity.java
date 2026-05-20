package com.example.visualizadorapp;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.example.visualizadorapp.model.MudancaCardapio;
import com.example.visualizadorapp.model.PassagemTurno;
import com.example.visualizadorapp.model.TarefaPreparo;
import com.example.visualizadorapp.utils.AutoTaskGenerator;
import com.example.visualizadorapp.utils.NotificationHelper;
import com.example.visualizadorapp.viewmodel.AdminViewModel;
import com.example.visualizadorapp.viewmodel.GestaoPreparoViewModel;
import com.example.visualizadorapp.viewmodel.MudancaCardapioViewModel;
import com.example.visualizadorapp.viewmodel.PassagemTurnoViewModel;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class AdminActivity extends AppCompatActivity {
    private EditText edtPrincipal, edtAcompanhamento, edtSalada, edtSobremesa, edtGuarnicao;
    private TextView txtContagemOvos, txtContagemPrato, txtTotalPedidos, txtP_View, txtG_View, txtA_View, txtS_View, txtSob_View;
    private Button btnSalvar, btnSair, btnLimpar, btnVoltar;
    private DatabaseReference database;
    private String dataHoje;

    // ViewModels
    private AdminViewModel adminViewModel;
    private GestaoPreparoViewModel gestaoPreparoViewModel;
    private MudancaCardapioViewModel mudancaCardapioViewModel;
    private PassagemTurnoViewModel passagemTurnoViewModel;
    
    // Cache do cardápio atual (para detectar mudanças)
    private String cardapioAnteriorPrato;
    private String cardapioAnteriorGuarnicao;
    private String cardapioAnteriorAcompanhamento;
    private String cardapioAnteriorSalada;
    private String cardapioAnteriorSobremesa;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin);

        database = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/").getReference();
        dataHoje = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        // Inicializar componentes
        edtPrincipal = findViewById(R.id.edtPrincipal);
        edtAcompanhamento = findViewById(R.id.edtAcompanhamento);
        edtSalada = findViewById(R.id.edtSalada);
        edtSobremesa = findViewById(R.id.edtSobremesa);
        edtGuarnicao = findViewById(R.id.edtGuarnicao);
        txtP_View = findViewById(R.id.txtPrincipalView);
        txtG_View = findViewById(R.id.txtGuarnicaoView);
        txtA_View = findViewById(R.id.txtAcompanhamentoView);
        txtS_View = findViewById(R.id.txtSaladaView);
        txtSob_View = findViewById(R.id.txtSobremesaView);
        txtContagemOvos = findViewById(R.id.txtContagemOvo);
        txtContagemPrato = findViewById(R.id.txtContagemPrato);
        txtTotalPedidos = findViewById(R.id.txtTotalPedidos);
        btnSalvar = findViewById(R.id.btnSalvar);
        btnSair = findViewById(R.id.btnSair);
        btnLimpar = findViewById(R.id.btnLimpar);
        btnVoltar = findViewById(R.id.btnVoltar);
        Button btnEstatisticas = findViewById(R.id.btnIrParaEstatisticas);
        Button btnComentarios = findViewById(R.id.btnVerComentarios);
        Button btnCardapioSemanal = findViewById(R.id.btnCardapioSemanal);
        Button btnGestaoPreparo = findViewById(R.id.btnGestaoPreparo);
        Button btnPassagemTurno = findViewById(R.id.btnPassagemTurno);
        Button btnGestaoIngredientes = findViewById(R.id.btnGestaoIngredientes);
        Button btnDashboardPreparo = findViewById(R.id.btnDashboardPreparo);
        Button btnListaReservas = findViewById(R.id.btnListaReservas);
        Button btnGerenciarUsuarios = findViewById(R.id.btnGerenciarUsuarios);
        
        // Inicializar ViewModels
        adminViewModel = new ViewModelProvider(this).get(AdminViewModel.class);
        gestaoPreparoViewModel = new ViewModelProvider(this).get(GestaoPreparoViewModel.class);
        mudancaCardapioViewModel = new ViewModelProvider(this).get(MudancaCardapioViewModel.class);
        passagemTurnoViewModel = new ViewModelProvider(this).get(PassagemTurnoViewModel.class);

        // Iniciar listeners do AdminViewModel
        adminViewModel.iniciarListeners(dataHoje);

        // Observar cardápio via ViewModel
        adminViewModel.getCardapio().observe(this, c -> {
            if (c != null) {
                String prato       = c.getPratoPrincipal();
                String guarnicao   = c.getGuarnicao();
                String acomp       = c.getAcompanhamento();
                String salada      = c.getSalada();
                String sobremesa   = c.getSobremesa();

                txtP_View.setText("🍗 Prato: "      + (prato     != null ? prato     : "---"));
                txtG_View.setText("🍖 Guarnição: "  + (guarnicao != null ? guarnicao : "---"));
                txtA_View.setText("🍚 Acomp: "      + (acomp     != null ? acomp     : "---"));
                txtS_View.setText("🥗 Salada: "     + (salada    != null ? salada    : "---"));
                txtSob_View.setText("🍮 Sobremesa: "+ (sobremesa != null ? sobremesa : "---"));

                edtPrincipal.setText(prato);
                edtGuarnicao.setText(guarnicao);
                edtAcompanhamento.setText(acomp);
                edtSalada.setText(salada);
                edtSobremesa.setText(sobremesa);

                cardapioAnteriorPrato         = prato;
                cardapioAnteriorGuarnicao     = guarnicao;
                cardapioAnteriorAcompanhamento = acomp;
                cardapioAnteriorSalada        = salada;
                cardapioAnteriorSobremesa     = sobremesa;
            }
        });

        // Observar contadores de escolha via ViewModel
        adminViewModel.getContadorOvos().observe(this, v ->
                txtContagemOvos.setText(String.valueOf(v)));
        adminViewModel.getContadorPrato().observe(this, v ->
                txtContagemPrato.setText(String.valueOf(v)));
        adminViewModel.getTotalPedidos().observe(this, v ->
                txtTotalPedidos.setText(v + " pedidos"));

        // Observar feedback de salvamento
        adminViewModel.getSucesso().observe(this, msg -> {
            if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        });
        adminViewModel.getErro().observe(this, msg -> {
            if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        });
        adminViewModel.getSalvando().observe(this, salvando ->
                btnSalvar.setEnabled(!salvando));

        btnEstatisticas.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, EstatisticasActivity.class));
        });

        btnComentarios.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, ComentariosActivity.class));
        });

        btnCardapioSemanal.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, CardapioSemanalActivity.class));
        });

        btnGestaoPreparo.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, GestaoPreparoActivity.class));
        });

        btnPassagemTurno.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, PassagemTurnoActivity.class));
        });
        
        btnGestaoIngredientes.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, GestaoIngredientesActivity.class));
        });
        
        btnDashboardPreparo.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, DashboardPreparoActivity.class));
        });

        btnListaReservas.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, ListaReservasActivity.class));
        });

        btnGerenciarUsuarios.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, GerenciarUsuariosActivity.class));
        });

        Button btnConfigurarPlantao = findViewById(R.id.btnConfigurarPlantao);
        btnConfigurarPlantao.setOnClickListener(v -> abrirDialogConfigurarPlantao());

        btnSalvar.setOnClickListener(v -> salvarCardapio());

        btnVoltar.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, MainActivity.class));
            finish();
        });

        btnLimpar.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Confirmar exclusão")
            .setMessage("Deseja realmente apagar todos os pedidos de hoje? Esta ação não pode ser desfeita.")
            .setPositiveButton("Sim, apagar", (dialog, which) -> adminViewModel.limparEscolhas(dataHoje))
            .setNegativeButton("Cancelar", null)
            .setIcon(android.R.drawable.ic_dialog_alert)
            .show());

        btnSair.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(AdminActivity.this, LoginActivity.class));
            finish();
        });
    }

    private void salvarCardapio() {
        String pratoPrincipal = edtPrincipal.getText().toString().trim();
        String acompanhamento = edtAcompanhamento.getText().toString().trim();
        String salada = edtSalada.getText().toString().trim();
        String sobremesa = edtSobremesa.getText().toString().trim();
        String guarnicao = edtGuarnicao.getText().toString().trim();

        if (pratoPrincipal.isEmpty() || acompanhamento.isEmpty() || salada.isEmpty() || 
            sobremesa.isEmpty() || guarnicao.isEmpty()) {
            Toast.makeText(this, "Por favor, preencha todos os campos do cardápio", Toast.LENGTH_SHORT).show();
            return;
        }

        final String anteriorPrato = cardapioAnteriorPrato;
        final String anteriorGuarnicao = cardapioAnteriorGuarnicao;
        final String anteriorAcompanhamento = cardapioAnteriorAcompanhamento;
        final String anteriorSalada = cardapioAnteriorSalada;
        final String anteriorSobremesa = cardapioAnteriorSobremesa;

        Map<String, Object> cardapio = new HashMap<>();
        cardapio.put("pratoPrincipal", pratoPrincipal);
        cardapio.put("acompanhamento", acompanhamento);
        cardapio.put("salada", salada);
        cardapio.put("sobremesa", sobremesa);
        cardapio.put("guarnicao", guarnicao);

        // Salva em /tarde (nova estrutura) — compatível com filtros de plantão
        database.child("cardapios").child(dataHoje).child("tarde").setValue(cardapio).addOnSuccessListener(aVoid -> {
                // ========== INTEGRAÇÃO AUTOMÁTICA ==========
                processarIntegracaoAutomatica(
                    pratoPrincipal, guarnicao, acompanhamento, salada, sobremesa,
                    anteriorPrato, anteriorGuarnicao, anteriorAcompanhamento,
                    anteriorSalada, anteriorSobremesa
                );
            })
            .addOnFailureListener(e ->
                Toast.makeText(this, "Erro ao salvar: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }
    
    /**
     * Processa toda a lógica de integração automática:
     * 1. Detecta mudanças no cardápio
     * 2. Registra histórico de mudanças
     * 3. Gera tarefas de preparo automaticamente
     * 4. Cria passagem de turno
     * 5. Envia notificações
     *
     * Os valores "anterior*" devem ser capturados ANTES do setValue para garantir
     * que a comparação seja feita contra o estado real pré-edição.
     */
    private void processarIntegracaoAutomatica(
            String pratoPrincipal,
            String guarnicao,
            String acompanhamento,
            String salada,
            String sobremesa,
            String anteriorPrato,
            String anteriorGuarnicao,
            String anteriorAcompanhamento,
            String anteriorSalada,
            String anteriorSobremesa) {

        boolean houveMudanca = false;
        StringBuilder mensagemMudancas = new StringBuilder();
        mensagemMudancas.append("MUDANÇAS NO CARDÁPIO DE HOJE:\n\n");
        
        String usuarioLogado = FirebaseAuth.getInstance().getCurrentUser() != null ?
                FirebaseAuth.getInstance().getCurrentUser().getEmail() : "Admin";
        
        // 1. DETECTAR E REGISTRAR MUDANÇAS
        if (AutoTaskGenerator.houveMudanca(anteriorPrato, pratoPrincipal)) {
            registrarMudanca("PRATO_PRINCIPAL", anteriorPrato, pratoPrincipal, usuarioLogado);
            mensagemMudancas.append("🍗 Prato Principal: ").append(pratoPrincipal).append("\n");
            houveMudanca = true;
        }
        
        if (AutoTaskGenerator.houveMudanca(anteriorGuarnicao, guarnicao)) {
            registrarMudanca("GUARNICAO", anteriorGuarnicao, guarnicao, usuarioLogado);
            mensagemMudancas.append("🍖 Guarnição: ").append(guarnicao).append("\n");
            houveMudanca = true;
        }
        
        if (AutoTaskGenerator.houveMudanca(anteriorAcompanhamento, acompanhamento)) {
            registrarMudanca("ACOMPANHAMENTO", anteriorAcompanhamento, acompanhamento, usuarioLogado);
            mensagemMudancas.append("🍚 Acompanhamento: ").append(acompanhamento).append("\n");
            houveMudanca = true;
        }
        
        if (AutoTaskGenerator.houveMudanca(anteriorSalada, salada)) {
            registrarMudanca("SALADA", anteriorSalada, salada, usuarioLogado);
            mensagemMudancas.append("🥗 Salada: ").append(salada).append("\n");
            houveMudanca = true;
        }
        
        if (AutoTaskGenerator.houveMudanca(anteriorSobremesa, sobremesa)) {
            registrarMudanca("SOBREMESA", anteriorSobremesa, sobremesa, usuarioLogado);
            mensagemMudancas.append("🍮 Sobremesa: ").append(sobremesa).append("\n");
            houveMudanca = true;
        }
        
        // 2. GERAR TAREFAS AUTOMATICAMENTE
        List<TarefaPreparo> tarefasGeradas = AutoTaskGenerator.gerarTarefasDoCardapio(
            dataHoje, pratoPrincipal, guarnicao, acompanhamento, salada, sobremesa
        );
        
        for (TarefaPreparo tarefa : tarefasGeradas) {
            gestaoPreparoViewModel.inserirTarefa(tarefa);
        }
        
        Log.d("AdminActivity", "Geradas " + tarefasGeradas.size() + " tarefas automaticamente");
        
        // 3. CRIAR PASSAGEM DE TURNO AUTOMÁTICA
        if (houveMudanca) {
            mensagemMudancas.append("\n⚡ Tarefas de preparo atualizadas!");
            criarPassagemTurnoAutomatica(mensagemMudancas.toString());
        }
        
        // 4. ENVIAR NOTIFICAÇÃO PUSH
        if (houveMudanca) {
            enviarNotificacaoMudanca("Cardápio Alterado", 
                "O cardápio de hoje foi modificado. Verifique as novas tarefas.");
        }
        
        Toast.makeText(this, 
            "✓ " + tarefasGeradas.size() + " tarefas criadas automaticamente!", 
            Toast.LENGTH_LONG).show();
    }
    
    /**
     * Registra mudança no histórico
     */
    private void registrarMudanca(String itemAlterado, String valorAnterior, 
                                  String valorNovo, String usuario) {
        MudancaCardapio mudanca = new MudancaCardapio();
        mudanca.setData(dataHoje);
        mudanca.setItemAlterado(itemAlterado);
        mudanca.setValorAnterior(valorAnterior != null ? valorAnterior : "(vazio)");
        mudanca.setValorNovo(valorNovo);
        mudanca.setUsuarioResponsavel(usuario);
        mudanca.setMotivoMudanca("Atualização via painel Admin");
        mudanca.setNotificadoTurnos(false);
        
        mudancaCardapioViewModel.inserirMudanca(mudanca);
    }
    
    /**
     * Cria passagem de turno alertando sobre mudanças
     */
    private void criarPassagemTurnoAutomatica(String mensagem) {
        PassagemTurno passagem = new PassagemTurno();
        passagem.setData(dataHoje);
        passagem.setTurnoOrigem("ADMIN");
        passagem.setTurnoDestino("TODOS");
        passagem.setUsuarioOrigem("Sistema Automático");
        passagem.setMensagem(mensagem);
        passagem.setTipoMensagem("ALERTA");
        passagem.setMudancas(mensagem);
        passagem.setLida(false);
        
        passagemTurnoViewModel.inserirPassagem(passagem);
    }
    
    /**
     * Envia notificação push via Firebase Cloud Messaging
     */
    private void enviarNotificacaoMudanca(String titulo, String corpo) {
        // Enviar para tópico "kitchen_staff"
        try {
            Map<String, String> data = new HashMap<>();
            data.put("tipo", "mudanca_cardapio");
            data.put("data", dataHoje);
            data.put("titulo", titulo);
            data.put("mensagem", corpo);
            
            // Publicar no tópico
            database.child("notifications").child("mudancas").push().setValue(data);
            
            // Enviar notificação local também
            NotificationHelper.notificarMudancaCardapio(this, corpo);
            
            Log.d("AdminActivity", "Notificação enviada: " + titulo);
        } catch (Exception e) {
            Log.e("AdminActivity", "Erro ao enviar notificação: " + e.getMessage());
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Firebase listeners are managed by AdminViewModel — no manual cleanup needed here
    }

    /**
     * Abre diálogo para configurar a referência de plantão no Firebase.
     * O admin informa uma data e qual plantão (A ou B) estava em serviço nessa data.
     * O sistema usa essa referência para calcular automaticamente qual plantão trabalha em cada dia.
     */
    private void abrirDialogConfigurarPlantao() {
        // Usar um LinearLayout dinâmico para o dialog
        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(48, 32, 48, 16);

        android.widget.TextView lblInfo = new android.widget.TextView(this);
        lblInfo.setText("Informe uma data de referência e qual plantão (A ou B) estava em serviço nesse dia.\n\nO sistema alternará automaticamente: A, B, A, B…");
        lblInfo.setTextSize(13);
        lblInfo.setPadding(0, 0, 0, 16);
        layout.addView(lblInfo);

        android.widget.EditText edtData = new android.widget.EditText(this);
        edtData.setHint("Data (yyyy-MM-dd), ex: " + dataHoje);
        edtData.setText(dataHoje);
        edtData.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        layout.addView(edtData);

        android.widget.RadioGroup rgPlantao = new android.widget.RadioGroup(this);
        rgPlantao.setOrientation(android.widget.RadioGroup.HORIZONTAL);
        android.widget.RadioButton rbA = new android.widget.RadioButton(this);
        rbA.setText("Plantão A");
        rbA.setId(android.view.View.generateViewId());
        android.widget.RadioButton rbB = new android.widget.RadioButton(this);
        rbB.setText("Plantão B");
        rbB.setId(android.view.View.generateViewId());
        rgPlantao.addView(rbA);
        rgPlantao.addView(rbB);
        rbA.setChecked(true);
        rgPlantao.setPadding(0, 12, 0, 0);
        layout.addView(rgPlantao);

        // Carregar valor atual do Firebase
        database.child("configuracoes").child("plantaoReferencia")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(DataSnapshot snap) {
                    if (snap.exists()) {
                        String dataAtual = snap.child("data").getValue(String.class);
                        String plantaoAtual = snap.child("plantao").getValue(String.class);
                        if (dataAtual != null) edtData.setText(dataAtual);
                        if ("B".equalsIgnoreCase(plantaoAtual)) rbB.setChecked(true);
                        else rbA.setChecked(true);
                    }
                }
                @Override public void onCancelled(DatabaseError e) {}
            });

        new AlertDialog.Builder(this)
            .setTitle("⚙️ Referência de Plantão")
            .setView(layout)
            .setPositiveButton("Salvar", (dialog, which) -> {
                String data = edtData.getText().toString().trim();
                String plantao = rbB.isChecked() ? "B" : "A";
                if (data.isEmpty()) {
                    Toast.makeText(this, "Informe a data de referência", Toast.LENGTH_SHORT).show();
                    return;
                }
                Map<String, Object> ref = new HashMap<>();
                ref.put("data", data);
                ref.put("plantao", plantao);
                database.child("configuracoes").child("plantaoReferencia").setValue(ref)
                    .addOnSuccessListener(v2 -> Toast.makeText(this,
                        "✓ Referência salva: " + data + " = Plantão " + plantao, Toast.LENGTH_SHORT).show())
                    .addOnFailureListener(e -> Toast.makeText(this,
                        "Erro ao salvar: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }
}