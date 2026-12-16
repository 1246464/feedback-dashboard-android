package com.example.visualizadorapp;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import com.example.visualizadorapp.utils.FiltroVisibilidadeCardapio;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.SessionManager;
import com.example.visualizadorapp.utils.TurnoUtil;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.example.visualizadorapp.utils.PerfilPainel;
import com.example.visualizadorapp.viewmodel.MainActivityViewModel;
import java.text.SimpleDateFormat;
import java.text.Normalizer;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private DatabaseReference database;
    private MainActivityViewModel viewModel;
    private ProgressBar progressBar;
    private ScrollView contentScrollView;
    private TextView txtMensagemVoto;
    private Button btnConfirmarEscolha, btnVerEstatisticas, btnEnviarAvaliacao, btnSugestoes, btnReservarPrato, btnSolicitarRefeicaoExtra;
    private RadioGroup radioGrupoEscolha, radioGrupoAvaliacao;
    private EditText edtComentario;
    private LinearLayout cardapioContainer;
    private String hoje;
    private String setorUsuario;
    private String horarioUsuario;
    private String plantaoUsuario;
    private String dataPlantaoRef;
    private String plantaoRef;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;
    private boolean cardapioCarregado = false;
    private boolean cardapioListenerIniciado = false;
    private boolean empresaCarregada = false;
    private DataSnapshot perfilAtual;
    private String contextoPerfil;
    private boolean cardapioPermitido;
    static final String EXTRA_VISUALIZACAO_GESTOR = "visualizacao_gestor";

    private boolean trabalhaHoje = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        database = FirebaseDatabase.getInstance().getReference();
        String uid = currentUser.getUid();
        hoje = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        viewModel = new ViewModelProvider(this).get(MainActivityViewModel.class);

        iniciarViews();
        mostrarCarregamento(true);

        // --- Timeout de Segurança (5 segundos) ---
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (progressBar.getVisibility() == View.VISIBLE && !cardapioListenerIniciado) {
                mostrarCarregamento(false);
                Snackbar.make(contentScrollView, "⏳ O carregamento está demorando. Verifique sua conexão.", Snackbar.LENGTH_LONG).show();
            }
        }, 5000);

        // --- Observadores ---
        viewModel.getSetor().observe(this, s -> {
            setorUsuario = s;
            if (empresaCarregada) configurarAcessoSolicitacoes();
        });

        viewModel.getHorario().observe(this, h -> {
            horarioUsuario = h;
            atualizarBotoesHorario();
            iniciarCardapioSeCompleto(uid);
        });

        viewModel.getPlantao().observe(this, p -> {
            plantaoUsuario = p;
            iniciarCardapioSeCompleto(uid);
        });

        viewModel.getDataPlantaoRef().observe(this, d -> {
            dataPlantaoRef = d;
            iniciarCardapioSeCompleto(uid);
        });

        viewModel.getPlantaoRef().observe(this, p -> {
            plantaoRef = p;
            iniciarCardapioSeCompleto(uid);
        });

        viewModel.getReferenciaCarregada().observe(this, pronto -> iniciarCardapioSeCompleto(uid));
        viewModel.getExtrasCardapio().observe(this, extras -> {
            TextView text = findViewById(R.id.txtExtrasCardapio);
            text.setText(extras);
            text.setVisibility(extras == null || extras.isEmpty() ? View.GONE : View.VISIBLE);
        });

        viewModel.getCardapio().observe(this, cardapioData -> {
            mostrarCarregamento(false);
            if (cardapioData != null && cardapioPermitido) {
                ((TextView) findViewById(R.id.txtPrincipal)).setText(getString(R.string.prato_principal, cardapioData.getPratoPrincipal()));
                exibirComponente(R.id.txtGuarnicao, R.string.guarnicao, cardapioData.getGuarnicao());
                exibirComponente(R.id.txtAcompanhamento, R.string.acompanhamento, cardapioData.getAcompanhamento());
                exibirComponente(R.id.txtSalada, R.string.salada, cardapioData.getSalada());
                exibirComponente(R.id.txtSobremesa, R.string.sobremesa, cardapioData.getSobremesa());
                cardapioContainer.setVisibility(View.VISIBLE);
                cardapioCarregado = true;

                atualizarBotoesHorario();
                atualizarMensagemInformativa();
            } else {
                cardapioContainer.setVisibility(View.GONE);
                cardapioCarregado = false;
                CharSequence rotulo = btnConfirmarEscolha.getText();
                btnConfirmarEscolha.setText("Enviando…");
                btnConfirmarEscolha.setEnabled(false);
                if (cardapioListenerIniciado) {
                    Snackbar.make(contentScrollView, "⏳ Cardápio não publicado para seu turno hoje.", Snackbar.LENGTH_INDEFINITE).show();
                }
            }
        });

        viewModel.getMensagemDoDia().observe(this, msg -> atualizarMensagemInformativa());

        viewModel.getJaVotou().observe(this, votou -> {
            if (!cardapioPermitido || !trabalhaHoje) {
                ocultarSecaoEscolha();
                return;
            }
            if (votou) {
                txtMensagemVoto.setVisibility(View.VISIBLE);
                findViewById(R.id.labelFacaSuaEscolha).setVisibility(View.GONE);
                radioGrupoEscolha.setVisibility(View.GONE);
                btnConfirmarEscolha.setVisibility(View.GONE);
            } else {
                txtMensagemVoto.setVisibility(View.GONE);
                findViewById(R.id.labelFacaSuaEscolha).setVisibility(View.VISIBLE);
                radioGrupoEscolha.setVisibility(View.VISIBLE);
                btnConfirmarEscolha.setVisibility(View.VISIBLE);
                atualizarMensagemInformativa();
            }
        });

        viewModel.getJaAvaliou().observe(this, avaliou -> atualizarVisibilidadeAvaliacao(avaliou));

        viewModel.getErro().observe(this, msg -> {
            if (msg != null) {
                mostrarCarregamento(false);
                Snackbar.make(contentScrollView, msg, Snackbar.LENGTH_LONG).show();
            }
        });

        configurarListeners(uid, hoje);
        ocultarAcessos();
        PerfilPainel.observar(this, this::aplicarPerfil, this::ocultarAcessos);
        verificarAtualizacao();
    }

    private void exibirComponente(int id, int label, String valor) {
        TextView view = findViewById(id);
        boolean presente = valor != null && !valor.trim().isEmpty();
        view.setText(presente ? getString(label, valor) : "");
        view.setVisibility(presente ? View.VISIBLE : View.GONE);
    }

    private void ocultarSecaoEscolha() {
        txtMensagemVoto.setVisibility(View.GONE);
        findViewById(R.id.labelFacaSuaEscolha).setVisibility(View.GONE);
        radioGrupoEscolha.setVisibility(View.GONE);
        btnConfirmarEscolha.setVisibility(View.GONE);
    }

    private void verificarAtualizacao() {
        database.child("configuracoes").child("versao")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (!snapshot.exists()) return;
                    Long versaoMinima = snapshot.child("versionCode").getValue(Long.class);
                    String nomeVersao = snapshot.child("versionName").getValue(String.class);
                    String downloadUrl = snapshot.child("downloadUrl").getValue(String.class);
                    Boolean obrigatorio = snapshot.child("obrigatorio").getValue(Boolean.class);

                    if (versaoMinima == null || downloadUrl == null) return;

                    int versaoAtual;
                    try {
                        versaoAtual = getPackageManager()
                                .getPackageInfo(getPackageName(), 0).versionCode;
                    } catch (Exception e) { return; }

                    if (versaoAtual < versaoMinima) {
                        boolean forcar = Boolean.TRUE.equals(obrigatorio);
                        String versaoLabel = nomeVersao != null ? " (v" + nomeVersao + ")" : "";
                        androidx.appcompat.app.AlertDialog.Builder builder =
                            new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                                .setTitle("🔄 Atualização disponível")
                                .setMessage("Uma nova versão" + versaoLabel + " do app está disponível.\n\n"
                                        + (forcar ? "⚠️ Esta atualização é obrigatória." : "Recomendamos atualizar para ter as últimas melhorias."))
                                .setPositiveButton("Baixar agora", (d, w) -> {
                                    android.net.Uri uri = android.net.Uri.parse(downloadUrl);
                                    startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, uri));
                                    if (forcar) finish();
                                });
                        if (!forcar) {
                            builder.setNegativeButton("Agora não", null);
                        }
                        builder.setCancelable(!forcar).show();
                    }
                }
                @Override
                public void onCancelled(@NonNull DatabaseError error) {}
            });
    }

    private void atualizarBotoesHorario() {
        if (horarioUsuario == null || !cardapioPermitido) return;

        if (!trabalhaHoje) {
            btnConfirmarEscolha.setEnabled(false);
            btnConfirmarEscolha.setText("🏠 Hoje é sua folga");
            btnConfirmarEscolha.setVisibility(View.GONE);

            btnReservarPrato.setEnabled(false);
            btnReservarPrato.setText("🏠 Hoje é sua folga");

            btnEnviarAvaliacao.setEnabled(false);
            btnSugestoes.setEnabled(false);
            ocultarSecaoEscolha();
            findViewById(R.id.cardAvaliacao).setVisibility(View.GONE);
            return;
        }

        boolean podeEscolher = TurnoUtil.estaNoHorarioEscolha(horarioUsuario);
        boolean podeReservar = permitido(PermissaoAcesso.RESERVAS) && TurnoUtil.estaNoHorarioReserva(horarioUsuario);
        String janelaEscolha = TurnoUtil.getJanelaEscolha(horarioUsuario);
        String janelaReserva = TurnoUtil.getJanelaReserva(horarioUsuario);

        btnConfirmarEscolha.setEnabled(podeEscolher && cardapioCarregado);
        if (!podeEscolher) {
            btnConfirmarEscolha.setText("🕐 Escolha disponível das " + janelaEscolha);
        } else {
            btnConfirmarEscolha.setText("Confirmar Escolha");
        }

        btnReservarPrato.setEnabled(podeReservar && cardapioCarregado);
        if (!podeReservar) {
            btnReservarPrato.setText("🕐 Reservar (disponível " + janelaReserva + ")");
        } else {
            btnReservarPrato.setText("🍽️ Reservar Prato");
        }

        btnSugestoes.setEnabled(true);
    }

    private void iniciarCardapioSeCompleto(String uid) {
        if (cardapioListenerIniciado) return;
        if (!empresaCarregada || !cardapioPermitido) return;
        if (horarioUsuario == null) return;

        boolean is5x2 = horarioUsuario.contains("07:00-17:00") || horarioUsuario.equalsIgnoreCase("5x2");
        if (!is5x2 && !Boolean.TRUE.equals(viewModel.getReferenciaCarregada().getValue())) {
            return;
        }

        cardapioListenerIniciado = true;

        String subnode = FiltroVisibilidadeCardapio.turnoDoHorario(horarioUsuario);
        if (subnode == null) subnode = "tarde";
        String turnoParaFiltro = subnode.toUpperCase();

        trabalhaHoje = FiltroVisibilidadeCardapio.podeVerCardapio(
                horarioUsuario, turnoParaFiltro, hoje, plantaoUsuario, dataPlantaoRef, plantaoRef
        );

        if (!trabalhaHoje) {
            mostrarCarregamento(false);
            cardapioContainer.setVisibility(View.GONE);

            atualizarBotoesHorario();

            String msg = "🏠 Você está de folga hoje.";
            if (is5x2) {
                int ds = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
                if (ds == Calendar.SATURDAY || ds == Calendar.SUNDAY) msg = "🏠 Aproveite seu final de semana!";
            }
            Snackbar.make(contentScrollView, msg, Snackbar.LENGTH_INDEFINITE).show();
            return;
        }

        viewModel.ouvirCardapio(hoje, subnode, value(perfilAtual.child("unidadeId")),
                value(perfilAtual.child("unidadeCodigo")));
    }

    private void iniciarViews() {
        progressBar = findViewById(R.id.progressBar);
        contentScrollView = findViewById(R.id.contentScrollView);
        txtMensagemVoto = findViewById(R.id.txtMensagemVoto);
        btnConfirmarEscolha = findViewById(R.id.btnConfirmarEscolha);
        btnVerEstatisticas = findViewById(R.id.btnVerEstatisticas);
        btnEnviarAvaliacao = findViewById(R.id.btnEnviarAvaliacao);
        btnSugestoes = findViewById(R.id.btnSugestoes);
        btnReservarPrato = findViewById(R.id.btnReservarPrato);
        btnSolicitarRefeicaoExtra = findViewById(R.id.btnSolicitarRefeicaoExtra);
        radioGrupoEscolha = findViewById(R.id.radioGrupoEscolha);
        radioGrupoAvaliacao = findViewById(R.id.radioGrupoAvaliacao);
        edtComentario = findViewById(R.id.edtComentario);
        cardapioContainer = findViewById(R.id.cardapioContainer);

        // Bloqueio inicial preventivo
        btnConfirmarEscolha.setEnabled(false);
        btnReservarPrato.setEnabled(false);
        btnEnviarAvaliacao.setEnabled(false);

        TextView txtDataCardapio = findViewById(R.id.txtDataCardapio);
        txtDataCardapio.setText("Data: " + new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(new Date()));
    }

    private void mostrarCarregamento(boolean mostrar) {
        progressBar.setVisibility(mostrar ? View.VISIBLE : View.GONE);
        contentScrollView.setVisibility(mostrar ? View.GONE : View.VISIBLE);
    }

    private void atualizarMensagemInformativa() {
        TextView label = findViewById(R.id.labelFacaSuaEscolha);
        if (label == null) return;

        String msgDoDia = viewModel.getMensagemDoDia().getValue();

        if (msgDoDia != null && !msgDoDia.trim().isEmpty()) {
            label.setText(msgDoDia);
            label.setTextColor(getResources().getColor(android.R.color.holo_blue_dark, getTheme()));
            label.setVisibility(View.VISIBLE);
        } else {
            label.setText("Faça sua escolha para hoje:");
            label.setTextColor(getResources().getColor(android.R.color.black, getTheme()));
            label.setVisibility(View.VISIBLE);
        }
    }

    private void atualizarVisibilidadeAvaliacao(boolean jaAvaliou) {
        boolean podeAvaliar = cardapioPermitido && TurnoUtil.podeAvaliar() && trabalhaHoje;
        int vis = (podeAvaliar && !jaAvaliou) ? View.VISIBLE : View.GONE;
        findViewById(R.id.cardAvaliacao).setVisibility(vis);
    }

    private void configurarListeners(String uid, String hoje) {
        btnConfirmarEscolha.setOnClickListener(v -> {
            if (!cardapioPermitido || !trabalhaHoje) return;
            int id = radioGrupoEscolha.getCheckedRadioButtonId();
            if (id != -1) {
                String escolha = ((RadioButton) findViewById(id)).getText().toString();
                CharSequence rotulo = btnConfirmarEscolha.getText();
                btnConfirmarEscolha.setText("Enviando…");
                btnConfirmarEscolha.setEnabled(false);
                Map<String, Object> dados = new HashMap<>();
                dados.put("escolha", escolha);
                dados.put("setor", setorUsuario != null ? setorUsuario : "Geral");
                dados.put("empresaId", empresaIdAtual);
                dados.put("timestamp", System.currentTimeMillis());
                empresaNode(FirebaseConstants.NODE_ESCOLHAS).child(hoje).child(uid).setValue(dados).addOnSuccessListener(aVoid -> {
                    btnConfirmarEscolha.setText(rotulo);
                    Snackbar.make(v, "Escolha registrada!", Snackbar.LENGTH_SHORT).show();
                    viewModel.verificarVotoHoje(uid, hoje, empresaIdAtual);
                }).addOnFailureListener(error -> {
                    btnConfirmarEscolha.setText(rotulo);
                    btnConfirmarEscolha.setEnabled(true);
                    Snackbar.make(v, "Não foi possível registrar a escolha. Tente novamente.", Snackbar.LENGTH_LONG).show();
                });
            }
        });

        btnEnviarAvaliacao.setOnClickListener(v -> {
            if (!cardapioPermitido || !trabalhaHoje) return;
            int id = radioGrupoAvaliacao.getCheckedRadioButtonId();
            if (id != -1) {
                CharSequence rotulo = btnEnviarAvaliacao.getText();
                btnEnviarAvaliacao.setText("Enviando…");
                btnEnviarAvaliacao.setEnabled(false);
                Map<String, Object> aval = new HashMap<>();
                aval.put("nivel", ((RadioButton) findViewById(id)).getText().toString());
                aval.put("comentario", edtComentario.getText().toString());
                aval.put("setor", setorUsuario != null ? setorUsuario : "Geral");
                aval.put("horario", horarioUsuario);
                aval.put("empresaId", empresaIdAtual);
                aval.put("data", System.currentTimeMillis());
                empresaNode(FirebaseConstants.NODE_AVALIACOES).child(hoje).child(uid).setValue(aval).addOnSuccessListener(aVoid -> {
                    btnEnviarAvaliacao.setText(rotulo);
                    Snackbar.make(v, "Feedback enviado!", Snackbar.LENGTH_SHORT).show();
                    viewModel.verificarAvaliacaoHoje(uid, hoje, empresaIdAtual);
                }).addOnFailureListener(error -> {
                    btnEnviarAvaliacao.setText(rotulo);
                    btnEnviarAvaliacao.setEnabled(true);
                    Snackbar.make(v, "Não foi possível enviar o feedback. Tente novamente.", Snackbar.LENGTH_LONG).show();
                });
            }
        });

        btnVerEstatisticas.setOnClickListener(v -> startActivity(new Intent(this, EstatisticasActivity.class)));
        btnSugestoes.setOnClickListener(v -> {
            if (!cardapioPermitido || !trabalhaHoje) return;
            startActivity(new Intent(this, SugestoesActivity.class));
        });
        btnReservarPrato.setOnClickListener(v -> {
            if (!cardapioPermitido || !trabalhaHoje || !permitido(PermissaoAcesso.RESERVAS)) return;
            startActivity(new Intent(this, ReservaActivity.class));
        });
        btnSolicitarRefeicaoExtra.setOnClickListener(v ->
                startActivity(new Intent(this, SolicitacoesRefeicaoActivity.class)));
        findViewById(R.id.btnSair).setOnClickListener(v -> SessionManager.signOutAndOpenLogin(this));
    }

    private DatabaseReference empresaNode(String node) {
        return database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual))
                .child(node);
    }

    private void aplicarPerfil(DataSnapshot perfil) {
        Class<?> destino = PerfilPainel.tela(perfil);
        boolean visualizacaoGestor = destino == AdminActivity.class && getIntent().getBooleanExtra(EXTRA_VISUALIZACAO_GESTOR, false);
        if (destino != MainActivity.class && !visualizacaoGestor) {
            PerfilPainel.redirecionar(this);
            return;
        }

        String contexto = value(perfil.child("empresaId")) + "|" + value(perfil.child("unidadeId"))
                + "|" + value(perfil.child("horario")) + "|" + value(perfil.child("plantao"));
        if (contextoPerfil != null && !contextoPerfil.equals(contexto)) {
            // O ViewModel de cardápio é vinculado à empresa original ao abrir a tela.
            PerfilPainel.redirecionar(this);
            return;
        }
        contextoPerfil = contexto;
        perfilAtual = perfil;
        cardapioPermitido = permitido(PermissaoAcesso.CARDAPIOS);
        if (!empresaCarregada) {
            String empresa = value(perfil.child("empresaId"));
            if (empresa.isEmpty()) {
                ocultarAcessos();
                return;
            }
            empresaIdAtual = empresa;
            viewModel.configurarEmpresa(empresa);
            viewModel.aplicarDadosUsuario(perfil);
            empresaCarregada = true;
            viewModel.carregarPlantaoReferencia();
            viewModel.carregarMensagemDoDia();
            viewModel.verificarVotoHoje(perfil.getKey(), hoje, empresa);
            viewModel.verificarAvaliacaoHoje(perfil.getKey(), hoje, empresa);
        }
        btnVerEstatisticas.setVisibility(permitido(PermissaoAcesso.RELATORIOS) ? View.VISIBLE : View.GONE);
        btnReservarPrato.setVisibility(cardapioPermitido && permitido(PermissaoAcesso.RESERVAS) ? View.VISIBLE : View.GONE);
        btnSugestoes.setVisibility(cardapioPermitido ? View.VISIBLE : View.GONE);
        findViewById(R.id.txtTitulo).setVisibility(cardapioPermitido ? View.VISIBLE : View.GONE);
        findViewById(R.id.txtDataCardapio).setVisibility(cardapioPermitido ? View.VISIBLE : View.GONE);
        if (!cardapioPermitido) limparCardapio();
        else {
            iniciarCardapioSeCompleto(perfil.getKey());
            atualizarBotoesHorario();
        }
        configurarAcessoSolicitacoes();
        apresentarFerramentasPermitidas();
    }

    private void ocultarAcessos() {
        perfilAtual = null;
        cardapioPermitido = false;
        btnVerEstatisticas.setVisibility(View.GONE);
        btnReservarPrato.setVisibility(View.GONE);
        btnSugestoes.setVisibility(View.GONE);
        btnSolicitarRefeicaoExtra.setVisibility(View.GONE);
        findViewById(R.id.txtTitulo).setVisibility(View.GONE);
        findViewById(R.id.txtDataCardapio).setVisibility(View.GONE);
        limparCardapio();
        apresentarFerramentasPermitidas();
    }

    private void limparCardapio() {
        cardapioListenerIniciado = false;
        cardapioCarregado = false;
        viewModel.pararCardapio();
        cardapioContainer.setVisibility(View.GONE);
        ocultarSecaoEscolha();
        findViewById(R.id.cardAvaliacao).setVisibility(View.GONE);
        mostrarCarregamento(false);
    }

    private boolean permitido(String key) {
        return perfilAtual != null && PermissaoAcesso.permitido(perfilAtual, key, value(perfilAtual.child("cargo")));
    }

    private void apresentarFerramentasPermitidas() {
        android.widget.LinearLayout ferramentas = findViewById(R.id.ferramentasConta);
        ferramentas.removeAllViews();
        adicionarFerramenta(ferramentas, PermissaoAcesso.ESTOQUE, "Estoque", GestaoIngredientesActivity.class);
        adicionarFerramenta(ferramentas, PermissaoAcesso.PRODUCAO, "Pré-preparo", GestaoPreparoActivity.class);
        adicionarFerramenta(ferramentas, PermissaoAcesso.PASSAGEM_TURNO, "Passagem de turno", PassagemTurnoActivity.class);
        adicionarFerramenta(ferramentas, PermissaoAcesso.COMPRAS, "Lista de compras", ListaComprasActivity.class);
        adicionarFerramenta(ferramentas, PermissaoAcesso.QUALIDADE, "Qualidade operacional", QualidadeOperacionalActivity.class);
        adicionarFerramenta(ferramentas, PermissaoAcesso.PLANEJAMENTO_SEMANAL, "Planejamento semanal", VisaoSemanalActivity.class);
        adicionarFerramenta(ferramentas, PermissaoAcesso.CENSO_ALIMENTAR, "Censo alimentar", CensoAlimentarActivity.class);
    }

    private void adicionarFerramenta(android.widget.LinearLayout ferramentas, String permissao, String titulo, Class<?> tela) {
        if (!permitido(permissao)) return;
        Button botao = new Button(this);
        botao.setText(titulo);
        botao.setOnClickListener(v -> {
            if (permitido(permissao)) startActivity(new Intent(this, tela));
        });
        ferramentas.addView(botao, android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void configurarAcessoSolicitacoes() {
        btnSolicitarRefeicaoExtra.setVisibility(View.GONE);
        DataSnapshot user = perfilAtual;
        if (user == null || !empresaCarregada || setorUsuario == null || setorUsuario.trim().isEmpty()) return;
        empresaNode(FirebaseConstants.NODE_CONFIGURACOES).child("solicitacoesRefeicao").get().addOnSuccessListener(config -> {
            if (perfilAtual != user || isFinishing()) return;
            boolean active = !config.child("ativo").exists() || boolValue(config.child("ativo"));
            String sectorId = value(user.child(FirebaseConstants.FIELD_SETOR_ID));
            if (sectorId.isEmpty()) sectorId = slugSetor(setorUsuario);
            boolean sectorAllowed = boolValue(config.child("setores").child(sectorId).child("criar"));
            DataSnapshot explicit = user.child("permissoes").child(PermissaoAcesso.SOLICITACOES_REFEICAO_CRIAR);
            if (!explicit.exists()) explicit = user.child("permissions").child(PermissaoAcesso.SOLICITACOES_REFEICAO_CRIAR);
            DataSnapshot group = user.child("permissoes").child(PermissaoAcesso.SOLICITACOES_REFEICAO);
            if (!group.exists()) group = user.child("permissions").child(PermissaoAcesso.SOLICITACOES_REFEICAO);
            boolean allowed = permitido(PermissaoAcesso.SOLICITACOES_REFEICAO_CRIAR)
                    || permitido(PermissaoAcesso.SOLICITACOES_REFEICAO_APROVAR)
                    || permitido(PermissaoAcesso.SOLICITACOES_REFEICAO_ATENDER)
                    || permitido(PermissaoAcesso.SOLICITACOES_REFEICAO_GERENCIAR)
                    || (!explicit.exists() && (!group.exists() || boolValue(group)) && sectorAllowed);
            btnSolicitarRefeicaoExtra.setVisibility(active && allowed ? View.VISIBLE : View.GONE);
        });
    }

    private static String value(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static boolean boolValue(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        return value instanceof Boolean ? (Boolean) value
                : value != null && Boolean.parseBoolean(String.valueOf(value));
    }

    private static String slugSetor(String value) {
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return normalized.isEmpty() ? "nao_informado" : normalized;
    }
}
