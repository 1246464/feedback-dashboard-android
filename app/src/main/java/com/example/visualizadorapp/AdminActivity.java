package com.example.visualizadorapp;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.AutoCompleteTextView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import com.example.visualizadorapp.model.MudancaCardapio;
import com.example.visualizadorapp.model.PassagemTurno;
import com.example.visualizadorapp.model.TarefaPreparo;
import com.example.visualizadorapp.utils.AutoTaskGenerator;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.PadroesOperacionais;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.example.visualizadorapp.utils.SeletorPadronizado;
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
import java.util.Date;
import java.util.Locale;

public class AdminActivity extends ProfileDashboardActivity {
    private AutoCompleteTextView edtPrincipal, edtAcompanhamento, edtSalada, edtSobremesa, edtGuarnicao;
    private TextView txtContagemOvos, txtContagemPrato, txtTotalPedidos, txtP_View, txtG_View, txtA_View, txtS_View, txtSob_View;
    private Button btnSalvar, btnLimpar;
    private TextView txtPrincipalPortions, txtGuarnicaoPortions;
    private TextView txtManagerLowStock, txtManagerStockTotal, txtManagerPurchaseRequests, txtManagerPurchaseValue;
    private View managerEditorSection;
    private ScrollView managerScroll;
    private DatabaseReference database;
    private String dataHoje;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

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
        AtalhosDashboard.conectar(this);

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
        managerScroll = findViewById(R.id.managerScroll);
        TextView txtManagerDate = findViewById(R.id.txtManagerDate);
        txtManagerDate.setText(new SimpleDateFormat("EEEE, d 'de' MMMM", new Locale("pt", "BR")).format(new Date()));
        btnSalvar = findViewById(R.id.btnSalvar);
        btnLimpar = findViewById(R.id.btnLimpar);

        // Inicializar ViewModels
        adminViewModel = new ViewModelProvider(this).get(AdminViewModel.class);
        gestaoPreparoViewModel = new ViewModelProvider(this).get(GestaoPreparoViewModel.class);
        mudancaCardapioViewModel = new ViewModelProvider(this).get(MudancaCardapioViewModel.class);
        passagemTurnoViewModel = new ViewModelProvider(this).get(PassagemTurnoViewModel.class);

        EmpresaContext.carregarEmpresaUsuarioAtual((empresaId, empresaNome) -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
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
                txtA_View.setText(acomp != null ? acomp : "");
                txtS_View.setText(salada != null ? salada : "");
                txtSob_View.setText(sobremesa != null ? sobremesa : "");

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

        configurarNovoPainelGerente();

        btnSalvar.setOnClickListener(v -> salvarCardapio());

        btnLimpar.setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle("Confirmar exclusão")
            .setMessage("Deseja realmente apagar todos os pedidos de hoje? Esta ação não pode ser desfeita.")
            .setPositiveButton("Sim, apagar", (dialog, which) -> adminViewModel.limparEscolhas(dataHoje))
            .setNegativeButton("Cancelar", null)
            .setIcon(android.R.drawable.ic_dialog_alert)
            .show());

    }

    private void configurarSeletoresCardapio() {
        SeletorPadronizado.configurar(this, edtPrincipal, PadroesOperacionais.PRATOS_PRINCIPAIS);
        SeletorPadronizado.configurar(this, edtGuarnicao, PadroesOperacionais.GUARNICOES);
        SeletorPadronizado.configurar(this, edtAcompanhamento, PadroesOperacionais.ACOMPANHAMENTOS);
        SeletorPadronizado.configurar(this, edtSalada, PadroesOperacionais.SALADAS);
        SeletorPadronizado.configurar(this, edtSobremesa, PadroesOperacionais.SOBREMESAS);
    }

    @Override protected void onDashboardProfile(DataSnapshot profile) {
        if (!showActions(profile, PermissaoAcesso.CARDAPIOS,
                R.id.cardManagerMenu, R.id.btnViewFullMenu, R.id.btnEditDailyMenu)) {
            managerEditorSection.setVisibility(View.GONE);
        }
        showActions(profile, PermissaoAcesso.RESERVAS, R.id.cardManagerOrders, R.id.navManagerOrders);
        showActions(profile, PermissaoAcesso.ESTOQUE, R.id.cardManagerStock, R.id.navManagerStock);
        showActions(profile, PermissaoAcesso.COMPRAS, R.id.cardManagerPurchases, R.id.navManagerPurchases);
    }

    private boolean showActions(DataSnapshot profile, String permission, int... actions) {
        String role = profile.child(FirebaseConstants.FIELD_CARGO).getValue(String.class);
        boolean allowed = PermissaoAcesso.permitido(profile, permission, role);
        for (int action : actions) findViewById(action).setVisibility(allowed ? View.VISIBLE : View.GONE);
        return allowed;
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

        View.OnClickListener abrirCardapio = v -> startActivity(new Intent(this, CardapioDiaActivity.class));
        findViewById(R.id.cardManagerMenu).setOnClickListener(abrirCardapio);
        findViewById(R.id.btnViewFullMenu).setOnClickListener(abrirCardapio);
        findViewById(R.id.btnEditDailyMenu).setOnClickListener(v -> alternarSecao(managerEditorSection));
        findViewById(R.id.navManagerHome).setOnClickListener(v -> managerScroll.smoothScrollTo(0, 0));
        findViewById(R.id.navManagerProfile).setOnClickListener(v -> AtalhosDashboard.abrirPerfil(this));
        findViewById(R.id.cardManagerAdmin).setOnClickListener(v -> AtalhosDashboard.abrirPerfil(this));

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

}
