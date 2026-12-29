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
import com.example.visualizadorapp.utils.TurnoUtil;
import com.example.visualizadorapp.utils.RegrasHorarioUnidade;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.example.visualizadorapp.utils.PacoteEmpresa;
import com.example.visualizadorapp.viewmodel.MainActivityViewModel;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends ProfileDashboardActivity {

    private DatabaseReference database;
    private MainActivityViewModel viewModel;
    private ProgressBar progressBar;
    private ScrollView contentScrollView;
    private TextView txtMensagemVoto;
    private Button btnConfirmarEscolha, btnEnviarAvaliacao, btnSugestoes, btnReservarPrato, btnSolicitarRefeicaoExtra;
    private RadioGroup radioGrupoEscolha, radioGrupoAvaliacao;
    private EditText edtComentario;
    private LinearLayout cardapioContainer;
    private boolean podeVerCardapio = true;
    private boolean podeAvaliarRefeicao = true;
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
    private boolean trabalhaHoje = true;
    private DatabaseReference requestUserRef, requestConfigRef;
    private ValueEventListener requestUserListener, requestConfigListener;
    private DataSnapshot requestUser, requestConfig;
    private final RegrasHorarioUnidade regrasHorario = new RegrasHorarioUnidade();
    private boolean enviandoEscolha;
    private boolean enviandoAvaliacao;
    private final Handler horarioHandler = new Handler(Looper.getMainLooper());
    private final Runnable relogioHorario = new Runnable() {
        @Override public void run() {
            atualizarControlesDeHorario();
            horarioHandler.postDelayed(this, 60000L - System.currentTimeMillis() % 60000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        AtalhosDashboard.conectar(this);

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

        // Iniciar carregamento
        viewModel.carregarDadosUsuario(uid);
        EmpresaContext.carregarEmpresaIdUsuarioAtual(empresaId -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            empresaCarregada = true;
            viewModel.configurarEmpresa(empresaIdAtual);
            viewModel.carregarPlantaoReferencia();
            viewModel.carregarMensagemDoDia();
            viewModel.verificarVotoHoje(uid, hoje, empresaIdAtual);
            viewModel.verificarAvaliacaoHoje(uid, hoje, empresaIdAtual);
            iniciarCardapioSeCompleto(uid);
        });

        // --- Observadores ---
        viewModel.getSetor().observe(this, s -> setorUsuario = s);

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

        viewModel.getCardapio().observe(this, cardapioData -> {
            mostrarCarregamento(false);
            if (cardapioData != null) {
                ((TextView) findViewById(R.id.txtPrincipal)).setText(getString(R.string.prato_principal, cardapioData.getPratoPrincipal()));
                ((TextView) findViewById(R.id.txtGuarnicao)).setText(getString(R.string.guarnicao, cardapioData.getGuarnicao()));
                ((TextView) findViewById(R.id.txtAcompanhamento)).setText(getString(R.string.acompanhamento, cardapioData.getAcompanhamento()));
                ((TextView) findViewById(R.id.txtSalada)).setText(getString(R.string.salada, cardapioData.getSalada()));
                ((TextView) findViewById(R.id.txtSobremesa)).setText(getString(R.string.sobremesa, cardapioData.getSobremesa()));
                cardapioContainer.setVisibility(podeVerCardapio ? View.VISIBLE : View.GONE);
                cardapioCarregado = true;

                atualizarBotoesHorario();
                atualizarMensagemInformativa();
            } else {
                cardapioContainer.setVisibility(View.GONE);
                cardapioCarregado = false;
                CharSequence rotulo = btnConfirmarEscolha.getText();
                btnConfirmarEscolha.setText("Enviando…");
                btnConfirmarEscolha.setEnabled(false);
                if (podeVerCardapio && cardapioListenerIniciado) {
                    Snackbar.make(contentScrollView, "⏳ Cardápio não publicado para seu turno hoje.", Snackbar.LENGTH_INDEFINITE).show();
                }
            }
        });

        viewModel.getMensagemDoDia().observe(this, msg -> atualizarMensagemInformativa());

        viewModel.getJaVotou().observe(this, votou -> {
            if (!podeVerCardapio || !trabalhaHoje) {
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
        verificarAtualizacao();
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
        if (horarioUsuario == null) return;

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

        String turno = TurnoUtil.getTurnoDoUsuario(horarioUsuario);
        boolean pronta = regrasHorario.pronta();
        boolean podeEscolher = pronta && regrasHorario.podeEscolher(turno);
        boolean podeReservar = pronta && regrasHorario.podeReservar(turno);
        String janelaEscolha = regrasHorario.janelaEscolha(turno);
        String janelaReserva = regrasHorario.janelaReserva(turno);

        btnConfirmarEscolha.setEnabled(podeEscolher && cardapioCarregado && !enviandoEscolha);
        btnReservarPrato.setEnabled(podeReservar && cardapioCarregado);
        btnSugestoes.setEnabled(true);
        if (!pronta) {
            if (!enviandoEscolha) btnConfirmarEscolha.setText("Horário de escolha indisponível");
            btnReservarPrato.setText("Horário de reserva indisponível");
            return;
        }
        if (enviandoEscolha) {
            btnConfirmarEscolha.setText("Enviando…");
        } else if (!podeEscolher) {
            btnConfirmarEscolha.setText("🕐 Escolha disponível das " + janelaEscolha);
        } else {
            btnConfirmarEscolha.setText("Confirmar Escolha");
        }

        if (!podeReservar) {
            btnReservarPrato.setText("🕐 Reservar (disponível " + janelaReserva + ")");
        } else {
            btnReservarPrato.setText("🍽️ Reservar Prato");
        }

    }

    private void iniciarCardapioSeCompleto(String uid) {
        if (cardapioListenerIniciado) return;
        if (!empresaCarregada) return;
        if (horarioUsuario == null) return;

        boolean is5x2 = horarioUsuario.contains("07:00-17:00") || horarioUsuario.equalsIgnoreCase("5x2");
        if (!is5x2 && (plantaoUsuario == null || dataPlantaoRef == null || plantaoRef == null)) {
            return;
        }

        cardapioListenerIniciado = true;

        String subnode = (horarioUsuario.contains("18:00-06:00")) ? "noite" : "tarde";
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

        viewModel.ouvirCardapio(hoje, subnode);
    }

    private void iniciarViews() {
        progressBar = findViewById(R.id.progressBar);
        contentScrollView = findViewById(R.id.contentScrollView);
        txtMensagemVoto = findViewById(R.id.txtMensagemVoto);
        btnConfirmarEscolha = findViewById(R.id.btnConfirmarEscolha);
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
        if (label == null || !podeVerCardapio) return;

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

    private void atualizarControlesDeHorario() {
        atualizarBotoesHorario();
        atualizarVisibilidadeAvaliacao(Boolean.TRUE.equals(viewModel.getJaAvaliou().getValue()));
    }

    private void atualizarVisibilidadeAvaliacao(boolean jaAvaliou) {
        boolean podeAvaliar = podeAvaliarRefeicao && regrasHorario.pronta() && regrasHorario.podeAvaliar() && trabalhaHoje && !jaAvaliou;
        findViewById(R.id.cardAvaliacao).setVisibility(podeAvaliar ? View.VISIBLE : View.GONE);
        btnEnviarAvaliacao.setEnabled(podeAvaliar && !enviandoAvaliacao);
    }

    private void configurarListeners(String uid, String hoje) {
        btnConfirmarEscolha.setOnClickListener(v -> {
            if (!trabalhaHoje || enviandoEscolha || !regrasHorario.pronta()
                    || !regrasHorario.podeEscolher(TurnoUtil.getTurnoDoUsuario(horarioUsuario))) return;
            int id = radioGrupoEscolha.getCheckedRadioButtonId();
            if (id != -1) {
                String escolha = ((RadioButton) findViewById(id)).getText().toString();
                enviandoEscolha = true;
                btnConfirmarEscolha.setText("Enviando…");
                btnConfirmarEscolha.setEnabled(false);
                Map<String, Object> dados = new HashMap<>();
                dados.put("escolha", escolha);
                dados.put("setor", setorUsuario != null ? setorUsuario : "Geral");
                dados.put("empresaId", empresaIdAtual);
                dados.put("timestamp", System.currentTimeMillis());
                empresaNode(FirebaseConstants.NODE_ESCOLHAS).child(hoje).child(uid).setValue(dados).addOnSuccessListener(aVoid -> {
                    enviandoEscolha = false;
                    atualizarBotoesHorario();
                    Snackbar.make(v, "Escolha registrada!", Snackbar.LENGTH_SHORT).show();
                    viewModel.verificarVotoHoje(uid, hoje, empresaIdAtual);
                }).addOnFailureListener(error -> {
                    enviandoEscolha = false;
                    atualizarBotoesHorario();
                    Snackbar.make(v, "Não foi possível registrar a escolha. Tente novamente.", Snackbar.LENGTH_LONG).show();
                });
            }
        });

        btnEnviarAvaliacao.setOnClickListener(v -> {
            if (!trabalhaHoje || enviandoAvaliacao || !regrasHorario.pronta() || !regrasHorario.podeAvaliar()) return;
            int id = radioGrupoAvaliacao.getCheckedRadioButtonId();
            if (id != -1) {
                CharSequence rotulo = btnEnviarAvaliacao.getText();
                enviandoAvaliacao = true;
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
                    enviandoAvaliacao = false;
                    btnEnviarAvaliacao.setText(rotulo);
                    atualizarVisibilidadeAvaliacao(Boolean.TRUE.equals(viewModel.getJaAvaliou().getValue()));
                    Snackbar.make(v, "Feedback enviado!", Snackbar.LENGTH_SHORT).show();
                    viewModel.verificarAvaliacaoHoje(uid, hoje, empresaIdAtual);
                }).addOnFailureListener(error -> {
                    enviandoAvaliacao = false;
                    btnEnviarAvaliacao.setText(rotulo);
                    atualizarVisibilidadeAvaliacao(Boolean.TRUE.equals(viewModel.getJaAvaliou().getValue()));
                    Snackbar.make(v, "Não foi possível enviar o feedback. Tente novamente.", Snackbar.LENGTH_LONG).show();
                });
            }
        });

        btnSugestoes.setOnClickListener(v -> {
            if (!trabalhaHoje) return;
            startActivity(new Intent(this, SugestoesActivity.class));
        });
        btnReservarPrato.setOnClickListener(v -> {
            if (!trabalhaHoje || !regrasHorario.pronta()
                    || !regrasHorario.podeReservar(TurnoUtil.getTurnoDoUsuario(horarioUsuario))) return;
            startActivity(new Intent(this, ReservaActivity.class));
        });
        btnSolicitarRefeicaoExtra.setOnClickListener(v ->
                startActivity(new Intent(this, SolicitacoesRefeicaoActivity.class)));
    }

    private DatabaseReference empresaNode(String node) {
        return database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual))
                .child(node);
    }

    @Override protected void onDashboardProfile(DataSnapshot profile) {
        String role = profile.child(FirebaseConstants.FIELD_CARGO).getValue(String.class);
        podeVerCardapio = PermissaoAcesso.permitido(profile, PermissaoAcesso.CARDAPIOS, role);
        podeAvaliarRefeicao = PacoteEmpresa.permite(profile, PermissaoAcesso.QUALIDADE);
        int menuVisibility = podeVerCardapio ? View.VISIBLE : View.GONE;
        findViewById(R.id.txtTitulo).setVisibility(menuVisibility);
        findViewById(R.id.txtDataCardapio).setVisibility(menuVisibility);
        cardapioContainer.setVisibility(podeVerCardapio && cardapioCarregado ? View.VISIBLE : View.GONE);
        btnSugestoes.setVisibility(menuVisibility);
        btnReservarPrato.setVisibility(PermissaoAcesso.permitido(profile, PermissaoAcesso.RESERVAS, role)
                ? View.VISIBLE : View.GONE);
        if (podeVerCardapio && trabalhaHoje && !Boolean.TRUE.equals(viewModel.getJaVotou().getValue())) {
            radioGrupoEscolha.setVisibility(View.VISIBLE);
            btnConfirmarEscolha.setVisibility(View.VISIBLE);
            atualizarMensagemInformativa();
        } else if (!podeVerCardapio) {
            ocultarSecaoEscolha();
        }
        atualizarControlesDeHorario();
        showRequestAccess();
    }

    @Override protected void onStart() {
        super.onStart();
        FirebaseUser authUser = FirebaseAuth.getInstance().getCurrentUser();
        if (authUser == null || database == null) return;
        showRequestAccess();
        relogioHorario.run();
        requestUserRef = database.child(FirebaseConstants.NODE_USUARIOS).child(authUser.getUid());
        requestUserListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot user) {
                if (requestUserListener != this) return;
                requestUser = user;
                regrasHorario.observar(database, user, MainActivity.this::atualizarControlesDeHorario);
                String company = user.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class);
                DatabaseReference configRef = company == null || company.trim().isEmpty() ? null
                        : database.child(FirebaseConstants.NODE_EMPRESAS)
                        .child(EmpresaContext.normalizarEmpresaId(company))
                        .child(FirebaseConstants.NODE_CONFIGURACOES).child("solicitacoesRefeicao");
                if (configRef == null || !configRef.equals(requestConfigRef)) {
                    stopRequestConfig();
                    if (configRef != null) watchRequestConfig(configRef);
                }
                showRequestAccess();
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (requestUserListener != this) return;
                requestUser = null;
                regrasHorario.parar();
                atualizarControlesDeHorario();
                stopRequestConfig();
                showRequestAccess();
            }
        };
        requestUserRef.addValueEventListener(requestUserListener);
    }

    private void watchRequestConfig(DatabaseReference configRef) {
        requestConfigRef = configRef;
        requestConfigListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot config) {
                if (requestConfigListener != this) return;
                requestConfig = config;
                showRequestAccess();
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (requestConfigListener != this) return;
                requestConfig = null;
                showRequestAccess();
            }
        };
        configRef.addValueEventListener(requestConfigListener);
    }

    private void showRequestAccess() {
        boolean allowed = requestUser != null && requestConfig != null
                && PermissaoAcesso.podeSolicitarRefeicao(requestUser, requestConfig);
        btnSolicitarRefeicaoExtra.setVisibility(allowed ? View.VISIBLE : View.GONE);
    }

    private void stopRequestConfig() {
        if (requestConfigListener != null) requestConfigRef.removeEventListener(requestConfigListener);
        requestConfigRef = null;
        requestConfigListener = null;
        requestConfig = null;
    }

    @Override protected void onStop() {
        if (requestUserListener != null) requestUserRef.removeEventListener(requestUserListener);
        requestUserListener = null;
        requestUser = null;
        stopRequestConfig();
        horarioHandler.removeCallbacks(relogioHorario);
        regrasHorario.parar();
        super.onStop();
    }
}
