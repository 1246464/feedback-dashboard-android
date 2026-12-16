package com.example.visualizadorapp;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.example.visualizadorapp.model.MudancaCardapio;
import com.example.visualizadorapp.model.PassagemTurno;
import com.example.visualizadorapp.model.TarefaPreparo;
import com.example.visualizadorapp.utils.AutoTaskGenerator;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.PerfilPainel;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.SessionManager;
import com.example.visualizadorapp.utils.PadroesOperacionais;
import com.example.visualizadorapp.utils.SeletorPadronizado;
import com.example.visualizadorapp.utils.UnidadeCodeHelper;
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
import java.text.NumberFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

public class AdminActivity extends AppCompatActivity {
    private AutoCompleteTextView edtPrincipal, edtAcompanhamento, edtSalada, edtSobremesa, edtGuarnicao;
    private TextView txtContagemOvos, txtContagemPrato, txtTotalPedidos, txtP_View, txtG_View, txtA_View, txtS_View, txtSob_View;
    private Button btnSalvar, btnSair, btnLimpar, btnVoltar;
    private TextView txtPrincipalPortions, txtGuarnicaoPortions;
    private TextView txtManagerLowStock, txtManagerStockTotal, txtManagerPurchaseRequests, txtManagerPurchaseValue;
    private View managerEditorSection, managerMoreSection;
    private ScrollView managerScroll;
    private DatabaseReference database;
    private String dataHoje;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;
    private String empresaNomeAtual = EmpresaContext.EMPRESA_PADRAO_NOME;

    // ViewModels
    private AdminViewModel adminViewModel;
    private GestaoPreparoViewModel gestaoPreparoViewModel;
    private MudancaCardapioViewModel mudancaCardapioViewModel;
    private PassagemTurnoViewModel passagemTurnoViewModel;
    
    // Cache do cardápio atual (para detectar mudanças)
    private DataSnapshot perfilAtual;
    private String empresaDoPerfil;

    private String cardapioAnteriorPrato;
    private String cardapioAnteriorGuarnicao;
    private String cardapioAnteriorAcompanhamento;
    private String cardapioAnteriorSalada;
    private String cardapioAnteriorSobremesa;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin);

        database = FirebaseDatabase.getInstance().getReference();
        dataHoje = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        // Inicializar componentes
        edtPrincipal = findViewById(R.id.edtPrincipal);
        edtAcompanhamento = findViewById(R.id.edtAcompanhamento);
        edtSalada = findViewById(R.id.edtSalada);
        edtSobremesa = findViewById(R.id.edtSobremesa);
        edtGuarnicao = findViewById(R.id.edtGuarnicao);
        configurarSeletoresCardapio();
        txtP_View = findViewById(R.id.txtPrincipalView);
        txtG_View = findViewById(R.id.txtGuarnicaoView);
        txtA_View = findViewById(R.id.txtAcompanhamentoView);
        txtS_View = findViewById(R.id.txtSaladaView);
        txtSob_View = findViewById(R.id.txtSobremesaView);
        txtP_View.setText("Consultando cardápio…");
        txtG_View.setText("—");
        txtContagemOvos = findViewById(R.id.txtContagemOvo);
        txtContagemPrato = findViewById(R.id.txtContagemPrato);
        txtTotalPedidos = findViewById(R.id.txtTotalPedidos);
        txtPrincipalPortions = findViewById(R.id.txtPrincipalPortions);
        txtGuarnicaoPortions = findViewById(R.id.txtGuarnicaoPortions);
        txtManagerLowStock = findViewById(R.id.txtManagerLowStock);
        txtManagerStockTotal = findViewById(R.id.txtManagerStockTotal);
        txtManagerPurchaseRequests = findViewById(R.id.txtManagerPurchaseRequests);
        txtManagerPurchaseValue = findViewById(R.id.txtManagerPurchaseValue);
        managerEditorSection = findViewById(R.id.managerEditorSection);
        managerMoreSection = findViewById(R.id.managerMoreSection);
        managerScroll = findViewById(R.id.managerScroll);
        TextView txtManagerDate = findViewById(R.id.txtManagerDate);
        txtManagerDate.setText(new SimpleDateFormat("EEEE, d 'de' MMMM", new Locale("pt", "BR")).format(new Date()));
        btnSalvar = findViewById(R.id.btnSalvar);
        btnSair = findViewById(R.id.btnSair);
        btnLimpar = findViewById(R.id.btnLimpar);
        btnVoltar = findViewById(R.id.btnVoltar);
        View btnEstatisticas = findViewById(R.id.btnIrParaEstatisticas);
        Button btnComentarios = findViewById(R.id.btnVerComentarios);
        Button btnCardapioSemanal = findViewById(R.id.btnCardapioSemanal);
        Button btnGestaoPreparo = findViewById(R.id.btnGestaoPreparo);
        Button btnPassagemTurno = findViewById(R.id.btnPassagemTurno);
        Button btnGestaoIngredientes = findViewById(R.id.btnGestaoIngredientes);
        Button btnDashboardPreparo = findViewById(R.id.btnDashboardPreparo);
        Button btnListaReservas = findViewById(R.id.btnListaReservas);
        View btnGerenciarUsuarios = findViewById(R.id.btnGerenciarUsuarios);
        Button btnGerenciarSugestoes = findViewById(R.id.btnGerenciarSugestoes);
        View btnGerenciarUnidades = findViewById(R.id.btnGerenciarUnidades);
        Button btnCodigoEmpresa = findViewById(R.id.btnCodigoEmpresa);
        
        // Inicializar ViewModels
        adminViewModel = new ViewModelProvider(this).get(AdminViewModel.class);
        gestaoPreparoViewModel = new ViewModelProvider(this).get(GestaoPreparoViewModel.class);
        mudancaCardapioViewModel = new ViewModelProvider(this).get(MudancaCardapioViewModel.class);
        passagemTurnoViewModel = new ViewModelProvider(this).get(PassagemTurnoViewModel.class);

        EmpresaContext.carregarEmpresaUsuarioAtual((empresaId, empresaNome) -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            empresaNomeAtual = empresaNome != null && !empresaNome.trim().isEmpty()
                    ? empresaNome.trim()
                    : EmpresaContext.EMPRESA_PADRAO_NOME;
            adminViewModel.configurarEmpresa(empresaIdAtual);
            gestaoPreparoViewModel.configurarEmpresa(empresaIdAtual);
            mudancaCardapioViewModel.configurarEmpresa(empresaIdAtual);
            passagemTurnoViewModel.configurarEmpresa(empresaIdAtual);
            adminViewModel.iniciarListeners(dataHoje);
            carregarResumoEstoqueECompras();
        });

        // Observar cardápio via ViewModel
        adminViewModel.getCardapio().observe(this, c -> {
            if (c != null) {
                String prato       = c.getPratoPrincipal();
                String guarnicao   = c.getGuarnicao();
                String acomp       = c.getAcompanhamento();
                String salada      = c.getSalada();
                String sobremesa   = c.getSobremesa();

                txtP_View.setText(prato != null && !prato.trim().isEmpty() ? prato : "Prato não publicado");
                txtG_View.setText(guarnicao != null && !guarnicao.trim().isEmpty() ? guarnicao : "Guarnição não publicada");
                exibirComponente(txtA_View, "Acompanhamento", acomp);
                exibirComponente(txtS_View, "Salada", salada);
                exibirComponente(txtSob_View, "Sobremesa", sobremesa);

                SeletorPadronizado.configurar(this, edtPrincipal, PadroesOperacionais.PRATOS_PRINCIPAIS, prato);
                SeletorPadronizado.configurar(this, edtGuarnicao, PadroesOperacionais.GUARNICOES, guarnicao);
                SeletorPadronizado.configurar(this, edtAcompanhamento, PadroesOperacionais.ACOMPANHAMENTOS, acomp);
                SeletorPadronizado.configurar(this, edtSalada, PadroesOperacionais.SALADAS, salada);
                SeletorPadronizado.configurar(this, edtSobremesa, PadroesOperacionais.SOBREMESAS, sobremesa);

                cardapioAnteriorPrato         = prato;
                cardapioAnteriorGuarnicao     = guarnicao;
                cardapioAnteriorAcompanhamento = acomp;
                cardapioAnteriorSalada        = salada;
                cardapioAnteriorSobremesa     = sobremesa;
            } else {
                txtP_View.setText("Prato não publicado");
                txtG_View.setText("Guarnição não publicada");
                exibirComponente(txtA_View, "Acompanhamento", null);
                exibirComponente(txtS_View, "Salada", null);
                exibirComponente(txtSob_View, "Sobremesa", null);
            }
        });

        // Observar contadores de escolha via ViewModel
        adminViewModel.getContadorOvos().observe(this, v ->
                {
                    txtContagemOvos.setText(String.valueOf(v));
                    txtGuarnicaoPortions.setText(v + " porções alternativas");
                });
        adminViewModel.getContadorPrato().observe(this, v ->
                {
                    txtContagemPrato.setText(String.valueOf(v));
                    txtPrincipalPortions.setText(v + " porções");
                });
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

        btnGerenciarSugestoes.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, SugestoesActivity.class));
        });

        btnGerenciarUnidades.setOnClickListener(v -> mostrarDialogGerenciarUnidades());
        btnCodigoEmpresa.setOnClickListener(v -> abrirDialogCodigoEmpresa());

        Button btnPublicarAtualizacao = findViewById(R.id.btnPublicarAtualizacao);
        btnPublicarAtualizacao.setOnClickListener(v -> abrirDialogPublicarAtualizacao());

        View btnConfigurarPlantao = findViewById(R.id.btnConfigurarPlantao);
        btnConfigurarPlantao.setOnClickListener(v -> abrirDialogConfigurarPlantao());

        configurarNovoPainelGerente();

        btnSalvar.setOnClickListener(v -> salvarCardapio());

        btnVoltar.setOnClickListener(v -> {
            startActivity(new Intent(AdminActivity.this, MainActivity.class)
                    .putExtra(MainActivity.EXTRA_VISUALIZACAO_GESTOR, true));
            finish();
        });

        btnLimpar.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Confirmar exclusão")
            .setMessage("Deseja realmente apagar todos os pedidos de hoje? Esta ação não pode ser desfeita.")
            .setPositiveButton("Sim, apagar", (dialog, which) -> adminViewModel.limparEscolhas(dataHoje))
            .setNegativeButton("Cancelar", null)
            .setIcon(android.R.drawable.ic_dialog_alert)
            .show());

        btnSair.setOnClickListener(v -> SessionManager.signOutAndOpenLogin(this));
        limparPerfil();
        PerfilPainel.observar(this, this::aplicarPerfil, this::limparPerfil);
    }

    private void exibirComponente(TextView view, String titulo, String valor) {
        boolean presente = valor != null && !valor.trim().isEmpty();
        view.setText(presente ? titulo + ": " + valor : "");
        view.setVisibility(presente ? View.VISIBLE : View.GONE);
    }

    private void aplicarPerfil(DataSnapshot perfil) {
        String empresa = perfil.child("empresaId").getValue(String.class);
        if (PerfilPainel.tela(perfil) != AdminActivity.class
                || (empresaDoPerfil != null && !empresaDoPerfil.equals(empresa))) {
            PerfilPainel.redirecionar(this);
            return;
        }
        empresaDoPerfil = empresa;
        perfilAtual = perfil;
        apresentarPermissoes();
    }

    private void limparPerfil() {
        perfilAtual = null;
        apresentarPermissoes();
    }

    private boolean permitido(String key) {
        return perfilAtual != null && PermissaoAcesso.permitido(perfilAtual, key,
                perfilAtual.child("cargo").getValue(String.class));
    }

    private void apresentarPermissoes() {
        acesso(PermissaoAcesso.CARDAPIOS, R.id.cardManagerMenu, R.id.btnVerComentarios, R.id.btnGerenciarSugestoes, R.id.btnSalvar);
        acesso(PermissaoAcesso.RESERVAS, R.id.cardManagerOrders, R.id.navManagerOrders, R.id.btnListaReservas, R.id.btnLimpar);
        acesso(PermissaoAcesso.ESTOQUE, R.id.cardManagerStock, R.id.navManagerStock, R.id.btnGestaoIngredientes);
        acesso(PermissaoAcesso.COMPRAS, R.id.cardManagerPurchases, R.id.navManagerPurchases);
        acesso(PermissaoAcesso.USUARIOS, R.id.btnGerenciarUsuarios);
        acesso(PermissaoAcesso.CONFIGURACOES, R.id.btnConfigurarPlantao, R.id.btnGerenciarUnidades,
                R.id.btnCodigoEmpresa, R.id.btnPublicarAtualizacao);
        acesso(PermissaoAcesso.RELATORIOS, R.id.btnIrParaEstatisticas);
        acesso(PermissaoAcesso.PLANEJAMENTO_SEMANAL, R.id.btnCardapioSemanal);
        acesso(PermissaoAcesso.PRODUCAO, R.id.btnGestaoPreparo, R.id.btnDashboardPreparo);
        acesso(PermissaoAcesso.PASSAGEM_TURNO, R.id.btnPassagemTurno);
        findViewById(R.id.btnManagerNotifications).setVisibility(permitido(PermissaoAcesso.NOTIFICACOES)
                ? View.VISIBLE : View.GONE);
        if (!permitido(PermissaoAcesso.CARDAPIOS)) managerEditorSection.setVisibility(View.GONE);
    }

    private void acesso(String chave, int... ids) {
        int visibilidade = permitido(chave) ? View.VISIBLE : View.GONE;
        for (int id : ids) findViewById(id).setVisibility(visibilidade);
    }

    private void configurarSeletoresCardapio() {
        SeletorPadronizado.configurar(this, edtPrincipal, PadroesOperacionais.PRATOS_PRINCIPAIS);
        SeletorPadronizado.configurar(this, edtGuarnicao, PadroesOperacionais.GUARNICOES);
        SeletorPadronizado.configurar(this, edtAcompanhamento, PadroesOperacionais.ACOMPANHAMENTOS);
        SeletorPadronizado.configurar(this, edtSalada, PadroesOperacionais.SALADAS);
        SeletorPadronizado.configurar(this, edtSobremesa, PadroesOperacionais.SOBREMESAS);
    }

    private void configurarNovoPainelGerente() {
        View.OnClickListener abrirReservas = v -> startActivity(new Intent(this, ListaReservasActivity.class));
        View.OnClickListener abrirEstoque = v -> startActivity(new Intent(this, GestaoIngredientesActivity.class));
        View.OnClickListener abrirCompras = v -> startActivity(new Intent(this, ListaComprasActivity.class));

        findViewById(R.id.cardManagerOrders).setOnClickListener(abrirReservas);
        findViewById(R.id.navManagerOrders).setOnClickListener(abrirReservas);
        findViewById(R.id.cardManagerStock).setOnClickListener(abrirEstoque);
        findViewById(R.id.navManagerStock).setOnClickListener(abrirEstoque);
        findViewById(R.id.cardManagerPurchases).setOnClickListener(abrirCompras);
        findViewById(R.id.navManagerPurchases).setOnClickListener(abrirCompras);

        findViewById(R.id.btnEditarCardapioHoje).setOnClickListener(v -> {
            if (permitido(PermissaoAcesso.CARDAPIOS)) alternarSecao(managerEditorSection);
        });
        findViewById(R.id.navManagerHome).setOnClickListener(v -> managerScroll.smoothScrollTo(0, 0));
        findViewById(R.id.navManagerMore).setOnClickListener(v -> alternarSecao(managerMoreSection));
        findViewById(R.id.cardManagerAdmin).setOnClickListener(v -> alternarSecao(managerMoreSection));
        findViewById(R.id.btnManagerNotifications).setOnClickListener(v -> abrirCentralOperacional());

    }

    private void abrirCentralOperacional() {
        java.util.List<String> areas = new java.util.ArrayList<>();
        java.util.List<Class<?>> destinos = new java.util.ArrayList<>();
        if (permitido(PermissaoAcesso.SOLICITACOES_REFEICAO)) {
            areas.add("Solicitações de refeições");
            destinos.add(SolicitacoesRefeicaoActivity.class);
        }
        if (permitido(PermissaoAcesso.PASSAGEM_TURNO)) {
            areas.add("Passagens de turno");
            destinos.add(PassagemTurnoActivity.class);
        }
        if (permitido(PermissaoAcesso.PRODUCAO)) {
            areas.add("Pendências de preparo");
            destinos.add(DashboardPreparoActivity.class);
        }
        if (areas.isEmpty()) return;
        new AlertDialog.Builder(this)
                .setTitle("Central operacional")
                .setItems(areas.toArray(new String[0]), (dialog, index) -> {
                    Class<?> tela = destinos.get(index);
                    String permissao = tela == SolicitacoesRefeicaoActivity.class ? PermissaoAcesso.SOLICITACOES_REFEICAO
                            : tela == PassagemTurnoActivity.class ? PermissaoAcesso.PASSAGEM_TURNO : PermissaoAcesso.PRODUCAO;
                    if (permitido(permissao)) startActivity(new Intent(this, tela));
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void alternarSecao(View section) {
        boolean abrir = section.getVisibility() != View.VISIBLE;
        section.setVisibility(abrir ? View.VISIBLE : View.GONE);
        if (abrir) {
            section.post(() -> managerScroll.smoothScrollTo(0, section.getTop()));
        }
    }

    private void carregarResumoEstoqueECompras() {
        EmpresaContext.empresaNodeRef(empresaIdAtual, FirebaseConstants.NODE_INGREDIENTES)
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(DataSnapshot snapshot) {
                        int total = 0;
                        int baixo = 0;
                        for (DataSnapshot child : snapshot.getChildren()) {
                            total++;
                            double quantidade = valorNumerico(child.child("quantidadeEstoque"));
                            if (!child.child("quantidadeEstoque").exists()) {
                                quantidade = valorNumerico(child.child("estoqueAtual"));
                            }
                            double minimo = valorNumerico(child.child("quantidadeMinima"));
                            if (!child.child("quantidadeMinima").exists()) {
                                minimo = valorNumerico(child.child("estoqueMinimo"));
                            }
                            String status = child.child("status").getValue(String.class);
                            if ((minimo > 0 && quantidade < minimo)
                                    || "FALTANDO".equalsIgnoreCase(status)
                                    || "BAIXO".equalsIgnoreCase(status)) {
                                baixo++;
                            }
                        }
                        txtManagerStockTotal.setText(String.valueOf(total));
                        txtManagerLowStock.setText(String.valueOf(baixo));
                    }

                    @Override
                    public void onCancelled(DatabaseError error) {
                        Log.w("AdminActivity", "Não foi possível carregar resumo do estoque", error.toException());
                    }
                });

        EmpresaContext.empresaNodeRef(empresaIdAtual, FirebaseConstants.NODE_LISTA_COMPRAS)
                .limitToLast(1)
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(DataSnapshot snapshot) {
                        int solicitacoes = 0;
                        double valorTotal = 0;
                        for (DataSnapshot periodo : snapshot.getChildren()) {
                            for (DataSnapshot item : periodo.getChildren()) {
                                solicitacoes++;
                                double valor = valorNumerico(item.child("valorTotal"));
                                if (!item.child("valorTotal").exists()) {
                                    valor = valorNumerico(item.child("custoTotal"));
                                }
                                valorTotal += valor;
                            }
                        }
                        txtManagerPurchaseRequests.setText(String.valueOf(solicitacoes));
                        txtManagerPurchaseValue.setText(NumberFormat.getCurrencyInstance(new Locale("pt", "BR")).format(valorTotal));
                    }

                    @Override
                    public void onCancelled(DatabaseError error) {
                        Log.w("AdminActivity", "Não foi possível carregar resumo de compras", error.toException());
                    }
                });
    }

    private double valorNumerico(DataSnapshot snapshot) {
        Object valor = snapshot != null ? snapshot.getValue() : null;
        if (valor instanceof Number) {
            return ((Number) valor).doubleValue();
        }
        if (valor instanceof String) {
            String texto = ((String) valor).trim()
                    .replace("R$", "")
                    .replace(" ", "");
            if (texto.contains(",")) {
                texto = texto.replace(".", "").replace(",", ".");
            }
            try {
                return Double.parseDouble(texto);
            } catch (NumberFormatException ignored) {
                Log.w("AdminActivity", "Valor numérico inválido no Firebase: " + valor);
            }
        }
        return 0;
    }

    private void mostrarDialogGerenciarUnidades() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_gerenciar_unidades, null);
        TextView txtUnidades = view.findViewById(R.id.txtUnidadesCadastradas);
        EditText edtNomeUnidade = view.findViewById(R.id.edtNomeUnidade);
        Spinner spinnerTipoUnidade = view.findViewById(R.id.spinnerTipoUnidade);
        ArrayAdapter<String> tiposAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, PadroesOperacionais.TIPOS_UNIDADE);
        tiposAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTipoUnidade.setAdapter(tiposAdapter);
        Button btnAdicionarUnidade = view.findViewById(R.id.btnAdicionarUnidade);
        ProgressBar progressBarUnidades = view.findViewById(R.id.progressBarUnidades);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Gerenciar unidades")
                .setView(view)
                .setNegativeButton("Fechar", null)
                .create();
        dialog.show();

        carregarUnidadesParaDialogo(txtUnidades, progressBarUnidades);

        btnAdicionarUnidade.setOnClickListener(v -> {
            String nomeUnidade = edtNomeUnidade.getText().toString().trim();
            String tipoUnidade = String.valueOf(spinnerTipoUnidade.getSelectedItem());
            if (nomeUnidade.isEmpty()) {
                Toast.makeText(this, "Informe o nome da unidade", Toast.LENGTH_SHORT).show();
                return;
            }

            btnAdicionarUnidade.setEnabled(false);
            btnAdicionarUnidade.setText("Salvando...");

            String unidadeId = database.child(FirebaseConstants.NODE_EMPRESAS)
                    .child(empresaIdAtual)
                    .child("unidades")
                    .push()
                    .getKey();
            if (unidadeId == null) {
                btnAdicionarUnidade.setEnabled(true);
                btnAdicionarUnidade.setText("Adicionar unidade");
                Toast.makeText(this, "Erro ao gerar unidade", Toast.LENGTH_SHORT).show();
                return;
            }

            String codigoUnidade = UnidadeCodeHelper.gerarCodigoUnidade(empresaNomeAtual, nomeUnidade);
            long agora = System.currentTimeMillis();
            Map<String, Object> unidade = new HashMap<>();
            unidade.put("id", unidadeId);
            unidade.put("nome", nomeUnidade);
            unidade.put("empresaId", empresaIdAtual);
            unidade.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, codigoUnidade);
            unidade.put("tipo", tipoUnidade);
            unidade.put("ativo", true);
            unidade.put("criadoEm", agora);

            Map<String, Object> codigoUnidadePayload = new HashMap<>();
            codigoUnidadePayload.put(FirebaseConstants.FIELD_EMPRESA_ID, empresaIdAtual);
            codigoUnidadePayload.put(FirebaseConstants.FIELD_UNIDADE_ID, unidadeId);
            codigoUnidadePayload.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, codigoUnidade);
            codigoUnidadePayload.put(FirebaseConstants.FIELD_UNIDADE_NOME, nomeUnidade);
            codigoUnidadePayload.put("ativo", true);
            codigoUnidadePayload.put("criadoEm", agora);

            Map<String, Object> updates = new HashMap<>();
            updates.put("/" + FirebaseConstants.NODE_EMPRESAS + "/" + empresaIdAtual + "/unidades/" + unidadeId, unidade);
            updates.put("/" + FirebaseConstants.NODE_CODIGOS_UNIDADES + "/" + codigoUnidade, codigoUnidadePayload);

            database.updateChildren(updates).addOnSuccessListener(aVoid -> {
                edtNomeUnidade.setText("");
                spinnerTipoUnidade.setSelection(0);
                carregarUnidadesParaDialogo(txtUnidades, progressBarUnidades);
                Toast.makeText(this, "Unidade criada com sucesso", Toast.LENGTH_SHORT).show();
                btnAdicionarUnidade.setEnabled(true);
                btnAdicionarUnidade.setText("Adicionar unidade");
            }).addOnFailureListener(e -> {
                btnAdicionarUnidade.setEnabled(true);
                btnAdicionarUnidade.setText("Adicionar unidade");
                Toast.makeText(this, "Erro ao salvar unidade: " + e.getMessage(), Toast.LENGTH_LONG).show();
            });
        });
    }

    private void carregarUnidadesParaDialogo(TextView txtUnidades, ProgressBar progressBarUnidades) {
        if (progressBarUnidades != null) progressBarUnidades.setVisibility(View.VISIBLE);
        EmpresaContext.empresaNodeRef(empresaIdAtual, "unidades")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(DataSnapshot snapshot) {
                        StringBuilder builder = new StringBuilder();
                        if (snapshot.exists() && snapshot.getChildrenCount() > 0) {
                            for (DataSnapshot unidadeSnap : snapshot.getChildren()) {
                                String nome = unidadeSnap.child("nome").getValue(String.class);
                                String codigo = unidadeSnap.child(FirebaseConstants.FIELD_UNIDADE_CODIGO).getValue(String.class);
                                String tipo = unidadeSnap.child("tipo").getValue(String.class);
                                builder.append("• ")
                                        .append(nome != null ? nome : "Unidade")
                                        .append(" - ")
                                        .append(codigo != null ? codigo : "sem código");
                                if (tipo != null && !tipo.trim().isEmpty()) {
                                    builder.append(" (" + tipo + ")");
                                }
                                builder.append("\n");
                            }
                        } else {
                            builder.append("Nenhuma unidade cadastrada ainda.");
                        }
                        if (txtUnidades != null) {
                            txtUnidades.setText(builder.toString());
                        }
                        if (progressBarUnidades != null) progressBarUnidades.setVisibility(View.GONE);
                    }

                    @Override
                    public void onCancelled(DatabaseError error) {
                        if (txtUnidades != null) {
                            txtUnidades.setText("Não foi possível carregar as unidades.");
                        }
                        if (progressBarUnidades != null) progressBarUnidades.setVisibility(View.GONE);
                    }
                });
    }

    private void salvarCardapio() {
        String pratoPrincipal = SeletorPadronizado.valorCanonico(edtPrincipal, PadroesOperacionais.PRATOS_PRINCIPAIS);
        String acompanhamento = SeletorPadronizado.valorCanonico(edtAcompanhamento, PadroesOperacionais.ACOMPANHAMENTOS);
        String salada = SeletorPadronizado.valorCanonico(edtSalada, PadroesOperacionais.SALADAS);
        String sobremesa = SeletorPadronizado.valorCanonico(edtSobremesa, PadroesOperacionais.SOBREMESAS);
        String guarnicao = SeletorPadronizado.valorCanonico(edtGuarnicao, PadroesOperacionais.GUARNICOES);

        if (pratoPrincipal == null || acompanhamento == null || salada == null
                || sobremesa == null || guarnicao == null) {
            Toast.makeText(this, "Selecione todos os itens usando as opções padronizadas", Toast.LENGTH_SHORT).show();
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
        cardapio.put("publicadoEm", com.google.firebase.database.ServerValue.TIMESTAMP);

        // Salva em /tarde (nova estrutura) — compatível com filtros de plantão
        empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(dataHoje).child("tarde").setValue(cardapio).addOnSuccessListener(aVoid -> {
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
        
        // 2. GERAR TAREFAS AUTOMATICAMENTE (CORRIGIDO: 7 ARGUMENTOS)
        List<TarefaPreparo> tarefasGeradas = AutoTaskGenerator.gerarTarefasDoCardapio(
            dataHoje, "tarde", pratoPrincipal, guarnicao, acompanhamento, salada, sobremesa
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
        
        Toast.makeText(this, 
            "✓ " + tarefasGeradas.size() + " tarefas criadas automaticamente!", 
            Toast.LENGTH_LONG).show();
    }
    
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
        
        passagemTurnoViewModel.inserirPassagem(passagem).addOnFailureListener(this, error ->
                Toast.makeText(this, "O cardápio foi salvo, mas a passagem automática falhou.", Toast.LENGTH_LONG).show());
    }
    
    private DatabaseReference empresaNode(String node) {
        return database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual))
                .child(node);
    }

    private void abrirDialogCodigoEmpresa() {
        DatabaseReference empresaRef = database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual));

        empresaRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                String codigoAtual = snapshot.child(FirebaseConstants.FIELD_CODIGO_CADASTRO).getValue(String.class);
                String nomeEmpresa = snapshot.child(FirebaseConstants.FIELD_EMPRESA_NOME).getValue(String.class);
                if (nomeEmpresa == null || nomeEmpresa.trim().isEmpty()) {
                    nomeEmpresa = snapshot.child("nome").getValue(String.class);
                }
                if (codigoAtual != null && !codigoAtual.trim().isEmpty()) {
                    mostrarDialogCodigoExistente(codigoAtual.trim());
                } else {
                    gerarCodigoEmpresaAntiga(empresaRef, nomeEmpresa);
                }
            }

            @Override
            public void onCancelled(DatabaseError error) {
                Toast.makeText(AdminActivity.this, "Não foi possível carregar a empresa.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void mostrarDialogCodigoExistente(String codigo) {
        new AlertDialog.Builder(this)
                .setTitle("Código da empresa")
                .setMessage("Use este código no cadastro dos usuários:\n\n" + codigo)
                .setPositiveButton("OK", null)
                .show();
    }

    private void gerarCodigoEmpresaAntiga(DatabaseReference empresaRef, String nomeEmpresa) {
        String codigo = gerarCodigoCadastroEmpresa(nomeEmpresa);
        long agora = System.currentTimeMillis();

        Map<String, Object> codigoEmpresa = new HashMap<>();
        codigoEmpresa.put(FirebaseConstants.FIELD_EMPRESA_ID, empresaIdAtual);
        codigoEmpresa.put(FirebaseConstants.FIELD_EMPRESA_NOME,
                nomeEmpresa != null && !nomeEmpresa.trim().isEmpty()
                        ? nomeEmpresa.trim() : EmpresaContext.EMPRESA_PADRAO_NOME);
        codigoEmpresa.put("ativo", true);
        codigoEmpresa.put("criadoEm", agora);
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            codigoEmpresa.put("criadoPor", FirebaseAuth.getInstance().getCurrentUser().getUid());
        }

        Map<String, Object> updates = new HashMap<>();
        updates.put("/" + FirebaseConstants.NODE_EMPRESAS + "/" + empresaIdAtual
                + "/" + FirebaseConstants.FIELD_CODIGO_CADASTRO, codigo);
        updates.put("/" + FirebaseConstants.NODE_CODIGOS_EMPRESA + "/" + codigo, codigoEmpresa);

        database.updateChildren(updates)
                .addOnSuccessListener(v -> mostrarDialogCodigoExistente(codigo))
                .addOnFailureListener(e -> Toast.makeText(this,
                        "Erro ao gerar código: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private String gerarCodigoCadastroEmpresa(String nomeEmpresa) {
        String base = nomeEmpresa == null ? "EMP" : nomeEmpresa
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]", "");
        if (base.length() > 4) base = base.substring(0, 4);
        if (base.length() < 3) base = "EMP";
        String sufixo = UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 6)
                .toUpperCase(Locale.ROOT);
        return base + sufixo;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    private void abrirDialogConfigurarPlantao() {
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
        edtData.setFocusable(false);
        edtData.setClickable(true);
        edtData.setOnClickListener(v -> abrirCalendarioPlantao(edtData));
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

        empresaNode(FirebaseConstants.NODE_CONFIGURACOES).child("plantaoReferencia")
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
                if (!isDataIsoValida(data)) {
                    Toast.makeText(this, "Selecione uma data de referência válida", Toast.LENGTH_SHORT).show();
                    return;
                }
                Map<String, Object> ref = new HashMap<>();
                ref.put("data", data);
                ref.put("plantao", plantao);
                empresaNode(FirebaseConstants.NODE_CONFIGURACOES).child("plantaoReferencia").setValue(ref)
                    .addOnSuccessListener(v2 -> Toast.makeText(this,
                        "✓ Referência salva: " + data + " = Plantão " + plantao, Toast.LENGTH_SHORT).show())
                    .addOnFailureListener(e -> Toast.makeText(this,
                        "Erro ao salvar: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void abrirCalendarioPlantao(EditText campo) {
        Calendar calendar = Calendar.getInstance();
        try {
            SimpleDateFormat formato = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
            formato.setLenient(false);
            Date atual = formato.parse(campo.getText().toString());
            if (atual != null) calendar.setTime(atual);
        } catch (Exception ignored) {
        }
        new DatePickerDialog(this, (view, year, month, day) -> {
            Calendar escolhida = Calendar.getInstance();
            escolhida.set(year, month, day);
            campo.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                    .format(escolhida.getTime()));
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private boolean isDataIsoValida(String data) {
        if (data == null || !data.matches("\\d{4}-\\d{2}-\\d{2}")) return false;
        try {
            SimpleDateFormat formato = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
            formato.setLenient(false);
            return formato.parse(data) != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void abrirDialogPublicarAtualizacao() {
        android.view.LayoutInflater inflater = android.view.LayoutInflater.from(this);
        android.view.View view = inflater.inflate(android.R.layout.activity_list_item, null);

        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(48, 32, 48, 16);

        final EditText edtVersionCode = new EditText(this);
        edtVersionCode.setHint("versionCode (ex: 2)");
        edtVersionCode.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        layout.addView(edtVersionCode);

        final EditText edtVersionName = new EditText(this);
        edtVersionName.setHint("versionName (ex: 1.1)");
        layout.addView(edtVersionName);

        final EditText edtDownloadUrl = new EditText(this);
        edtDownloadUrl.setHint("URL de download do APK");
        layout.addView(edtDownloadUrl);

        final android.widget.CheckBox chkObrigatorio = new android.widget.CheckBox(this);
        chkObrigatorio.setText("Atualização obrigatória");
        layout.addView(chkObrigatorio);

        // Carregar valores atuais
        database.child("configuracoes").child("versao")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@androidx.annotation.NonNull DataSnapshot snapshot) {
                    if (snapshot.child("versionCode").getValue(Long.class) != null)
                        edtVersionCode.setText(String.valueOf(snapshot.child("versionCode").getValue(Long.class)));
                    if (snapshot.child("versionName").getValue(String.class) != null)
                        edtVersionName.setText(snapshot.child("versionName").getValue(String.class));
                    if (snapshot.child("downloadUrl").getValue(String.class) != null)
                        edtDownloadUrl.setText(snapshot.child("downloadUrl").getValue(String.class));
                    if (Boolean.TRUE.equals(snapshot.child("obrigatorio").getValue(Boolean.class)))
                        chkObrigatorio.setChecked(true);
                }
                @Override
                public void onCancelled(@androidx.annotation.NonNull DatabaseError error) {}
            });

        new AlertDialog.Builder(this)
            .setTitle("📦 Publicar nova versão")
            .setView(layout)
            .setPositiveButton("Salvar", (d, w) -> {
                String codeStr = edtVersionCode.getText().toString().trim();
                String name = edtVersionName.getText().toString().trim();
                String url = edtDownloadUrl.getText().toString().trim();
                if (codeStr.isEmpty() || url.isEmpty()) {
                    Toast.makeText(this, "Preencha o versionCode e a URL.", Toast.LENGTH_SHORT).show();
                    return;
                }
                Map<String, Object> versao = new HashMap<>();
                versao.put("versionCode", Long.parseLong(codeStr));
                versao.put("versionName", name);
                versao.put("downloadUrl", url);
                versao.put("obrigatorio", chkObrigatorio.isChecked());
                database.child("configuracoes").child("versao").setValue(versao)
                    .addOnSuccessListener(v -> Toast.makeText(this,
                        "✅ Versão publicada! Usuários serão notificados ao abrir o app.", Toast.LENGTH_LONG).show())
                    .addOnFailureListener(e -> Toast.makeText(this,
                        "Erro: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }
}
