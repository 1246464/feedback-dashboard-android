package com.example.visualizadorapp;

import android.content.Intent;
import android.os.Bundle;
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
import com.example.visualizadorapp.viewmodel.MainActivityViewModel;
import java.text.SimpleDateFormat;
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
    private Button btnConfirmarEscolha, btnVerEstatisticas, btnEnviarAvaliacao, btnSugestoes, btnReservarPrato;
    private RadioGroup radioGrupoEscolha, radioGrupoAvaliacao;
    private EditText edtComentario;
    private LinearLayout cardapioContainer;
    private String hoje;
    private String setorUsuario;
    private String horarioUsuario;
    private String plantaoUsuario;
    private String dataPlantaoRef;
    private String plantaoRef;
    private ValueEventListener cardapioListener;
    private boolean cardapioCarregado = false;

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

        database = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/").getReference();
        String uid = currentUser.getUid();
        hoje = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

        // Inicializar ViewModel
        viewModel = new ViewModelProvider(this).get(MainActivityViewModel.class);

        // --- Inicialização dos Views ---
        iniciarViews();

        // --- Iniciar carregamento via ViewModel ---
        mostrarCarregamento(true);
        viewModel.carregarDadosUsuario(uid);
        viewModel.carregarTipoUsuario(uid);
        viewModel.carregarPlantaoReferencia();
        viewModel.verificarVotoHoje(uid, hoje);
        viewModel.verificarAvaliacaoHoje(uid, hoje);

        // --- Observar dados do usuário ---
        viewModel.getSetor().observe(this, s -> setorUsuario = s);
        viewModel.getHorario().observe(this, h -> {
            horarioUsuario = h;
            // Quando horário e plantaoRef estiverem disponíveis, inicia o cardápio
            iniciarCardapioSeCompleto(uid);
        });
        viewModel.getPlantao().observe(this, p -> plantaoUsuario = p);
        viewModel.getTipoUsuario().observe(this, tipo -> {
            if ("admin".equals(tipo)) btnVerEstatisticas.setVisibility(View.VISIBLE);
        });
        viewModel.getDataPlantaoRef().observe(this, d -> {
            dataPlantaoRef = d;
            iniciarCardapioSeCompleto(uid);
        });
        viewModel.getPlantaoRef().observe(this, p -> {
            plantaoRef = p;
            iniciarCardapioSeCompleto(uid);
        });

        // --- Observar cardápio ---
        viewModel.getCardapio().observe(this, cardapioData -> {
            if (cardapioData != null) {
                ((TextView) findViewById(R.id.txtPrincipal)).setText(getString(R.string.prato_principal, cardapioData.getPratoPrincipal()));
                ((TextView) findViewById(R.id.txtGuarnicao)).setText(getString(R.string.guarnicao, cardapioData.getGuarnicao()));
                ((TextView) findViewById(R.id.txtAcompanhamento)).setText(getString(R.string.acompanhamento, cardapioData.getAcompanhamento()));
                ((TextView) findViewById(R.id.txtSalada)).setText(getString(R.string.salada, cardapioData.getSalada()));
                ((TextView) findViewById(R.id.txtSobremesa)).setText(getString(R.string.sobremesa, cardapioData.getSobremesa()));
                cardapioContainer.setVisibility(View.VISIBLE);
                cardapioCarregado = true;
                btnConfirmarEscolha.setEnabled(true);
                aplicarFiltroVisibilidade();
            } else {
                cardapioContainer.setVisibility(View.GONE);
                cardapioCarregado = false;
                btnConfirmarEscolha.setEnabled(false);
                Snackbar.make(contentScrollView,
                    "⏳ Cardápio ainda não publicado hoje. Aguarde o administrador cadastrar o menu.",
                    Snackbar.LENGTH_INDEFINITE).setAction("OK", v -> {}).show();
            }
            mostrarCarregamento(false);
        });

        // --- Observar voto/avaliação ---
        viewModel.getJaVotou().observe(this, votou -> {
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
            }
        });
        viewModel.getJaAvaliou().observe(this, avaliou -> {
            int vis = avaliou ? View.GONE : View.VISIBLE;
            findViewById(R.id.labelAvaliacao).setVisibility(vis);
            radioGrupoAvaliacao.setVisibility(vis);
            edtComentario.setVisibility(vis);
            btnEnviarAvaliacao.setVisibility(vis);
        });

        // --- Observar erros ---
        viewModel.getErro().observe(this, msg -> {
            if (msg != null) Snackbar.make(contentScrollView, msg, Snackbar.LENGTH_LONG).show();
        });

        // --- Listeners de Clique ---
        configurarListeners(uid, hoje);
    }

    /** Flag para evitar iniciar o listener do cardápio mais de uma vez. */
    private boolean cardapioListenerIniciado = false;

    /**
     * Inicia o listener do cardápio via ViewModel assim que os dados necessários
     * (horário e referência de plantão) estiverem disponíveis.
     * Garante execução única e valida bloqueio por plantão antes de iniciar.
     */
    private void iniciarCardapioSeCompleto(String uid) {
        if (cardapioListenerIniciado) return;
        // Aguarda horário estar carregado (plantaoRef pode ser null se o admin não configurou)
        if (horarioUsuario == null) return;

        cardapioListenerIniciado = true;

        // Bloqueio 12x36: verifica se hoje é dia de folga antes de mostrar o cardápio
        if (plantaoUsuario != null && dataPlantaoRef != null && plantaoRef != null) {
            String plantaoHoje = FiltroVisibilidadeCardapio.calcularPlantaoNaData(
                    dataPlantaoRef, plantaoRef, hoje);
            if (plantaoHoje != null && !FiltroVisibilidadeCardapio.eDiaDoPlantao(plantaoUsuario, plantaoHoje)) {
                mostrarCarregamento(false);
                cardapioContainer.setVisibility(View.GONE);
                btnConfirmarEscolha.setEnabled(false);
                btnReservarPrato.setEnabled(false);
                Snackbar.make(contentScrollView,
                    "🏠 Você está de folga hoje. Seu plantão é amanhã!",
                    Snackbar.LENGTH_INDEFINITE)
                    .setAction("OK", v -> {}).show();
                return;
            }
        }

        String subnode = (horarioUsuario.contains("18:00-06:00")) ? "noite" : "tarde";
        viewModel.ouvirCardapio(hoje, subnode);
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
        radioGrupoEscolha = findViewById(R.id.radioGrupoEscolha);
        radioGrupoAvaliacao = findViewById(R.id.radioGrupoAvaliacao);
        edtComentario = findViewById(R.id.edtComentario);
        cardapioContainer = findViewById(R.id.cardapioContainer);

        // Mostrar data formatada
        TextView txtDataCardapio = findViewById(R.id.txtDataCardapio);
        String dataFormatada = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(new Date());
        txtDataCardapio.setText("Data: " + dataFormatada);

        // Inicia com os campos de voto desabilitados
        findViewById(R.id.labelFacaSuaEscolha).setVisibility(View.GONE);
        radioGrupoEscolha.setVisibility(View.GONE);
        btnConfirmarEscolha.setVisibility(View.GONE);
        btnConfirmarEscolha.setEnabled(false); // Desabilita até cardápio carregar
    }

    private void mostrarCarregamento(boolean mostrar) {
        progressBar.setVisibility(mostrar ? View.VISIBLE : View.GONE);
        contentScrollView.setVisibility(mostrar ? View.GONE : View.VISIBLE);
    }

    private void aplicarFiltroVisibilidade() {
        if (horarioUsuario == null || !horarioUsuario.contains("07:00-17:00")) {
            // MANHA, NOITE ou sem horário: sempre mostra o cardápio
            return;
        }

        // 5x2: bloqueia fins de semana
        Calendar cal = Calendar.getInstance();
        int diaSemana = cal.get(Calendar.DAY_OF_WEEK);
        boolean ehFimDeSemana = (diaSemana == Calendar.SATURDAY || diaSemana == Calendar.SUNDAY);
        if (ehFimDeSemana) {
            cardapioContainer.setVisibility(View.GONE);
            cardapioCarregado = false;
            btnConfirmarEscolha.setEnabled(false);
            btnReservarPrato.setEnabled(false);
            Snackbar.make(contentScrollView,
                "📅 Você não trabalha hoje (regime 5x2). Cardápio disponível de segunda a sexta.",
                Snackbar.LENGTH_INDEFINITE)
                .setAction("OK", v -> {})
                .show();
        }
    }

    private void configurarListeners(String uid, String hoje) {
        btnConfirmarEscolha.setOnClickListener(v -> {
            if (!cardapioCarregado) {
                Snackbar.make(v, "Aguarde o cardápio ser carregado para votar.", Snackbar.LENGTH_SHORT).show();
                return;
            }

            int idSelecionado = radioGrupoEscolha.getCheckedRadioButtonId();
            if (idSelecionado != -1) {
                RadioButton rb = findViewById(idSelecionado);
                String escolha = rb.getText().toString();

                if (setorUsuario == null || setorUsuario.isEmpty()) {
                    Snackbar.make(v, "Erro: Setor não encontrado. Tente novamente.", Snackbar.LENGTH_LONG).show();
                    return;
                }

                btnConfirmarEscolha.setEnabled(false);
                btnConfirmarEscolha.setText("Enviando...");

                Map<String, Object> dadosEscolha = new HashMap<>();
                dadosEscolha.put("escolha", escolha);
                dadosEscolha.put("setor", setorUsuario);
                dadosEscolha.put("timestamp", System.currentTimeMillis());

                Log.d("MainActivity", "Salvando escolha: " + escolha + " | Setor: " + setorUsuario + " | Data: " + hoje);

                database.child("escolhas").child(hoje).child(uid).setValue(dadosEscolha)
                    .addOnSuccessListener(aVoid -> {
                        Snackbar.make(v, getString(R.string.escolha_registrada), Snackbar.LENGTH_SHORT).show();
                        viewModel.verificarVotoHoje(uid, hoje);
                        btnConfirmarEscolha.setEnabled(true);
                        btnConfirmarEscolha.setText("Confirmar Escolha");
                    })
                    .addOnFailureListener(e -> {
                        Snackbar.make(v, "Erro ao registrar escolha: " + e.getMessage(), Snackbar.LENGTH_LONG).show();
                        btnConfirmarEscolha.setEnabled(true);
                        btnConfirmarEscolha.setText("Confirmar Escolha");
                    });
            } else {
                Snackbar.make(v, getString(R.string.selecione_uma_opcao), Snackbar.LENGTH_SHORT).show();
            }
        });

        btnEnviarAvaliacao.setOnClickListener(v -> {
            int idSelecionado = radioGrupoAvaliacao.getCheckedRadioButtonId();
            if (idSelecionado == -1) {
                Snackbar.make(v, getString(R.string.selecione_uma_opcao), Snackbar.LENGTH_SHORT).show();
                return;
            }
            RadioButton rb = findViewById(idSelecionado);
            String nivelCompleto = rb.getText().toString();
            String nivel = nivelCompleto.replaceAll("[^a-zA-ZÀ-ÿ\\s]", "").trim();
            String comentario = edtComentario.getText().toString().trim();

            if (setorUsuario == null || setorUsuario.isEmpty()) {
                Snackbar.make(v, "Erro: Setor não encontrado. Tente novamente.", Snackbar.LENGTH_LONG).show();
                return;
            }

            btnEnviarAvaliacao.setEnabled(false);
            btnEnviarAvaliacao.setText("Enviando...");

            Map<String, Object> avaliacao = new HashMap<>();
            avaliacao.put("nivel", nivel);
            avaliacao.put("comentario", comentario);
            avaliacao.put("data", System.currentTimeMillis());
            avaliacao.put("setor", setorUsuario);

            Log.d("MainActivity", "Salvando avaliação: " + nivel + " | Setor: " + setorUsuario);

            database.child("avaliacoes").child(hoje).child(uid).setValue(avaliacao)
                .addOnSuccessListener(aVoid -> {
                    Snackbar.make(v, getString(R.string.obrigado_pelo_feedback), Snackbar.LENGTH_SHORT).show();
                    edtComentario.setText("");
                    radioGrupoAvaliacao.clearCheck();
                    viewModel.verificarAvaliacaoHoje(uid, hoje);
                    btnEnviarAvaliacao.setEnabled(true);
                    btnEnviarAvaliacao.setText("Enviar Avaliação");
                })
                .addOnFailureListener(e -> {
                    Snackbar.make(v, "Erro ao enviar avaliação: " + e.getMessage(), Snackbar.LENGTH_LONG).show();
                    btnEnviarAvaliacao.setEnabled(true);
                    btnEnviarAvaliacao.setText("Enviar Avaliação");
                });
        });

        btnVerEstatisticas.setOnClickListener(v -> startActivity(new Intent(this, EstatisticasActivity.class)));
        btnSugestoes.setOnClickListener(v -> startActivity(new Intent(this, SugestoesActivity.class)));
        btnReservarPrato.setOnClickListener(v -> startActivity(new Intent(this, ReservaActivity.class)));

        findViewById(R.id.btnSair).setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Listener do cardápio é gerenciado pelo ViewModel — sem necessidade de remoção manual aqui
    }
}