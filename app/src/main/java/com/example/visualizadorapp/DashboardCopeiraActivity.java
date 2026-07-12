package com.example.visualizadorapp;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.visualizadorapp.model.Cargo;
import com.example.visualizadorapp.model.CardapioTurno;
import com.example.visualizadorapp.repository.CardapioTurnoRepository;
import com.example.visualizadorapp.repository.FuncionarioRepository;
import com.example.visualizadorapp.utils.NotificationHelper;
import com.example.visualizadorapp.viewmodel.CardapiosViewModel;
import com.example.visualizadorapp.viewmodel.CardapiosViewModelFactory;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

/**
 * Dashboard para Copeiras e Copeiros
 * Foco em: Cardápio, reservas e distribuição
 */
public class DashboardCopeiraActivity extends AppCompatActivity {

    private DatabaseReference database;
    private FirebaseAuth mAuth;
    private TextView txtBoasVindas, txtCargo, txtHorario;
    private LinearLayout containerAcoes;
    private Button btnSair, btnVoltar;
    private CardapiosViewModel cardapiosViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard_copeira);

        mAuth = FirebaseAuth.getInstance();
        database = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/").getReference();

        inicializarComponentes();
        inicializarViewModel();
        carregarDadosUsuario();
    }

    private void inicializarComponentes() {
        txtBoasVindas = findViewById(R.id.txtBoasVindasCopeira);
        txtCargo = findViewById(R.id.txtCargoCopeira);
        txtHorario = findViewById(R.id.txtHorarioCopeira);
        containerAcoes = findViewById(R.id.containerAcoesCopeira);
        btnSair = findViewById(R.id.btnSairCopeira);
        btnVoltar = findViewById(R.id.btnVoltarCopeira);

        btnVoltar.setOnClickListener(v -> finish());
        btnSair.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });

        configurarBotoes();
    }

    private void inicializarViewModel() {
        FuncionarioRepository funcionarioRepository = new FuncionarioRepository(getApplication());
        CardapioTurnoRepository cardapioRepository = new CardapioTurnoRepository(getApplication());
        
        cardapiosViewModel = new ViewModelProvider(this, new CardapiosViewModelFactory(
                funcionarioRepository, cardapioRepository))
                .get(CardapiosViewModel.class);
    }

    private void configurarBotoes() {
        adicionarBotao("📋 Ver Cardápio do Dia", android.R.color.holo_blue_dark, () -> abrirCardapioDoDia());
        adicionarBotao("🍽️ Reservas do Dia", android.R.color.holo_green_dark, ListaReservasActivity.class);
        adicionarBotao("📊 Visão Semanal", android.R.color.holo_purple, VisaoSemanalActivity.class);
    }

    private void adicionarBotao(String texto, int cor, Class<?> activityClass) {
        Button btn = new Button(this);
        btn.setText(texto);
        estilizarBotaoAcao(btn, cor);
        btn.setOnClickListener(v -> abrirTela(activityClass));
        
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dpToPx(60)
        );
        params.setMargins(0, 0, 0, dpToPx(12));
        btn.setLayoutParams(params);
        btn.setTextSize(16);
        btn.setAllCaps(false);
        
        containerAcoes.addView(btn);
    }

    private void adicionarBotao(String texto, int cor, Runnable runnable) {
        Button btn = new Button(this);
        btn.setText(texto);
        estilizarBotaoAcao(btn, cor);
        btn.setOnClickListener(v -> runnable.run());
        
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dpToPx(60)
        );
        params.setMargins(0, 0, 0, dpToPx(12));
        btn.setLayoutParams(params);
        btn.setTextSize(16);
        btn.setAllCaps(false);
        
        containerAcoes.addView(btn);
    }

    private void carregarDadosUsuario() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        database.child("usuarios").child(user.getUid())
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (snapshot.exists()) {
                        String nome = snapshot.child("nome").getValue(String.class);
                        String cargo = snapshot.child("cargo").getValue(String.class);
                        String horario = snapshot.child("horario").getValue(String.class);

                        txtBoasVindas.setText("Bem-vindo(a), " + (nome != null ? nome : "Copeira") + "!");
                        
                        if (cargo != null) {
                            Cargo cargoEnum = Cargo.fromString(cargo);
                            txtCargo.setText("Cargo: " + cargoEnum.getNome());
                        }
                        
                        if (horario != null) {
                            txtHorario.setText("Horário: " + horario);
                        }
                    }
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                }
            });
    }

    private void exibirCardapioFiltrado() {
        Toast.makeText(this, "Carregando cardápios...", Toast.LENGTH_SHORT).show();
        
        cardapiosViewModel.getCardapiosVisiveis().removeObservers(this);
        cardapiosViewModel.getDescricaoRegras().removeObservers(this);
        cardapiosViewModel.getErro().removeObservers(this);
        
        cardapiosViewModel.carregarCardapiosParaUsuario();
        
        cardapiosViewModel.getCardapiosVisiveis().observe(this, cardapios -> {
            if (cardapios == null || cardapios.isEmpty()) {
                Toast.makeText(this, "Nenhum cardápio disponível para seu turno", Toast.LENGTH_SHORT).show();
                return;
            }
            
            NotificationHelper.notificarNovoCardapio(this, 
                "✅ Cardápio disponível para seu horário e plantão!");
            
            StringBuilder resumo = new StringBuilder();
            resumo.append("📋 CARDÁPIOS VISÍVEIS PARA SEU TURNO\n\n");
            
            for (CardapioTurno cardapio : cardapios) {
                resumo.append("📅 ").append(cardapio.getData()).append("\n");
                resumo.append("🍽️ Turno: ").append(cardapio.getTurno()).append("\n");
                resumo.append("🥘 Prato: ").append(cardapio.getPratoPrincipal()).append("\n");
                resumo.append("---\n");
            }
            
            Toast.makeText(this, resumo.toString(), Toast.LENGTH_LONG).show();
        });
        
        cardapiosViewModel.getDescricaoRegras().observe(this, descricao -> {
            if (descricao != null) {
                Toast.makeText(this, descricao, Toast.LENGTH_LONG).show();
            }
        });
        
        cardapiosViewModel.getErro().observe(this, erro -> {
            if (erro != null) {
                Toast.makeText(this, "Erro: " + erro, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void abrirCardapioDoDia() {
        abrirTela(MainActivity.class);
    }

    private void abrirTela(Class<?> activityClass) {
        try {
            startActivity(new Intent(this, activityClass));
        } catch (Exception e) {
            Toast.makeText(this, "Não foi possível abrir esta tela agora.", Toast.LENGTH_SHORT).show();
            android.util.Log.e("DashboardCopeira", "Erro ao abrir tela: " + activityClass.getSimpleName(), e);
        }
    }

    private void estilizarBotaoAcao(Button btn, int cor) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(getColor(cor));
        background.setCornerRadius(dpToPx(8));
        btn.setBackground(background);
        btn.setTextColor(getColor(android.R.color.white));
        btn.setGravity(Gravity.CENTER_VERTICAL);
        btn.setPadding(dpToPx(18), 0, dpToPx(14), 0);
        btn.setElevation(dpToPx(2));
    }

    private int dpToPx(int dp) {
        return (int) (dp * getResources().getDisplayMetrics().density);
    }
}
