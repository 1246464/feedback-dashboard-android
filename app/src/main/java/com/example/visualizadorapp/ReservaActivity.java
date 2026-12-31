package com.example.visualizadorapp;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.visualizadorapp.model.Cardapio;
import com.example.visualizadorapp.model.Reserva;
import com.example.visualizadorapp.utils.CardapioPublicado;
import com.example.visualizadorapp.viewmodel.ReservaViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.example.visualizadorapp.utils.TurnoUtil;
import com.example.visualizadorapp.utils.RegrasHorarioUnidade;
import com.example.visualizadorapp.utils.FiltroVisibilidadeCardapio;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.NotificationHelper;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ReservaActivity extends AppCompatActivity {
    private TextView txtPratoPrincipal, txtGuarnicao, txtAcompanhamento;
    private TextView txtSalada, txtSobremesa, txtReservaAtiva;
    private TextInputEditText edtObservacao;
    private MaterialButton btnReservar, btnCancelarReserva, btnVoltar;
    private MaterialCardView cardMinhasReservas;
    
    private Runnable fecharCardapio;
    private ReservaViewModel reservaViewModel;
    private FirebaseAuth mAuth;
    private DatabaseReference database;
    private String dataHoje;

    // Dados do Usuário
    private String setorUsuario;
    private String horarioUsuario;
    private String plantaoUsuario;
    private String escolhaUsuario;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    // Controle de Reservas (Permite uma por turno)
    private Reserva reservaAlmoco;
    private Reserva reservaJanta;

    // Dados dinâmicos de plantão e estado de carregamento
    private TextView txtInfoReserva;
    private String dataRef;
    private String plantaoRef;
    private String turnoReservaEmEnvio;
    private boolean dadosCarregados = false;
    private final RegrasHorarioUnidade regrasHorario = new RegrasHorarioUnidade();
    private DatabaseReference perfilHorarioRef;
    private ValueEventListener perfilHorarioListener;

    @Override protected void onStart() {
        super.onStart();
        FirebaseUser user = mAuth == null ? null : mAuth.getCurrentUser();
        if (user == null) return;
        perfilHorarioRef = database.child(FirebaseConstants.NODE_USUARIOS).child(user.getUid());
        perfilHorarioListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot perfil) {
                if (perfilHorarioListener == this) regrasHorario.observar(database, perfil, ReservaActivity.this::atualizarHorario);
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (perfilHorarioListener != this) return;
                regrasHorario.parar();
                atualizarHorario();
            }
        };
        perfilHorarioRef.addValueEventListener(perfilHorarioListener);
    }

    @Override protected void onStop() {
        if (perfilHorarioListener != null) perfilHorarioRef.removeEventListener(perfilHorarioListener);
        perfilHorarioListener = null;
        regrasHorario.parar();
        atualizarHorario();
        super.onStop();
    }

    private void atualizarHorario() {
        if (dadosCarregados) atualizarInfoReserva();
        atualizarInterfaceReservas();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_reserva);

            mAuth = FirebaseAuth.getInstance();
            database = FirebaseDatabase.getInstance().getReference();
            dataHoje = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());

            reservaViewModel = new ViewModelProvider(this).get(ReservaViewModel.class);

            inicializarComponentes();
            carregarDadosUsuarioEReservas();

            btnReservar.setOnClickListener(v -> prepararReserva());
            btnCancelarReserva.setOnClickListener(v -> confirmarCancelamento());
            btnVoltar.setOnClickListener(v -> finish());

        } catch (Exception e) {
            android.util.Log.e("ReservaActivity", "❌ ERRO: " + e.getMessage());
            finish();
        }
    }

    private void inicializarComponentes() {
        txtPratoPrincipal = findViewById(R.id.txtPratoPrincipal);
        txtGuarnicao = findViewById(R.id.txtGuarnicao);
        txtAcompanhamento = findViewById(R.id.txtAcompanhamento);
        txtSalada = findViewById(R.id.txtSalada);
        txtSobremesa = findViewById(R.id.txtSobremesa);
        txtReservaAtiva = findViewById(R.id.txtReservaAtiva);
        txtInfoReserva = findViewById(R.id.txtInfoReserva);
        edtObservacao = findViewById(R.id.edtObservacao);
        btnReservar = findViewById(R.id.btnReservar);
        btnCancelarReserva = findViewById(R.id.btnCancelarReserva);
        btnVoltar = findViewById(R.id.btnVoltar);
        cardMinhasReservas = findViewById(R.id.cardMinhasReservas);
        // Desativa até que os dados do usuário sejam carregados
        btnReservar.setEnabled(false);
        txtInfoReserva.setText("⏳ Carregando informações do seu plantão...");
    }

    private void carregarDadosUsuarioEReservas() {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        // 1. Carregar perfil para validar escala/plantão
        database.child("usuarios").child(user.getUid()).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                setorUsuario = snapshot.child("setor").getValue(String.class);
                horarioUsuario = snapshot.child("horario").getValue(String.class);
                plantaoUsuario = snapshot.child("plantao").getValue(String.class);
                empresaIdAtual = EmpresaContext.normalizarEmpresaId(snapshot.child("empresaId").getValue(String.class));
                loadCardapio(snapshot);

                // 2. Após dados do usuário, carrega referência de plantão para cálculo 12x36
                carregarReferenciaPlantao(() -> {
                    dadosCarregados = true;
                    atualizarHorario();
                    observarReservas(user.getUid());
                });
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                dadosCarregados = true;
                atualizarHorario();
            }
        });

        // Carregar escolha (voto) do prato
        EmpresaContext.carregarEmpresaIdUsuarioAtual(empresaId -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            empresaNode(FirebaseConstants.NODE_ESCOLHAS).child(dataHoje).child(user.getUid()).child("escolha")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        escolhaUsuario = snapshot.getValue(String.class);
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });
        });
    }

    private void observarReservas(String uid) {
        reservaViewModel.getReservasByData(dataHoje).observe(this, reservas -> {
            reservaAlmoco = null;
            reservaJanta = null;

            if (reservas != null) {
                for (Reserva r : reservas) {
                    if (uid.equals(r.getUserId()) && "ATIVA".equals(r.getStatusReserva())) {
                        if (TurnoUtil.TURNO_ALMOCO.equals(r.getTurno())) reservaAlmoco = r;
                        if (TurnoUtil.TURNO_JANTA.equals(r.getTurno())) reservaJanta = r;
                    }
                }
            }
            atualizarInterfaceReservas();
        });
    }

    private void atualizarInterfaceReservas() {
        if (reservaAlmoco != null || reservaJanta != null) {
            cardMinhasReservas.setVisibility(View.VISIBLE);
            StringBuilder sb = new StringBuilder("Suas Reservas para hoje:\n");
            if (reservaAlmoco != null) {
                sb.append("• Almoço").append(statusExibido(TurnoUtil.TURNO_ALMOCO)).append("\n");
            }
            if (reservaJanta != null) {
                sb.append("• Jantar").append(statusExibido(TurnoUtil.TURNO_JANTA));
            }
            txtReservaAtiva.setText(sb.toString().trim());
        } else {
            cardMinhasReservas.setVisibility(View.GONE);
        }

        // Desativa botão se usuário já fez todas as reservas possíveis para seu turno
        boolean isNoite = TurnoUtil.TURNO_JANTA.equals(TurnoUtil.getTurnoDoUsuario(horarioUsuario));
        boolean podeAindaReservar = isNoite ? reservaJanta == null : reservaAlmoco == null;
        btnReservar.setEnabled(dadosCarregados && regrasHorario.pronta() && horarioUsuario != null
                && podeAindaReservar && turnoReservaEmEnvio == null);
    }

    private String statusExibido(String turno) {
        return turno.equals(turnoReservaEmEnvio) ? " (aguardando confirmação)" : " ✅ (Confirmado)";
    }

    @Override protected void onDestroy() {
        if (fecharCardapio != null) fecharCardapio.run();
        super.onDestroy();
    }

    private void loadCardapio(DataSnapshot perfil) {
        if (isDestroyed()) return;
        txtPratoPrincipal.setText("🍗 Prato: Carregando...");
        DatabaseReference empresa = database.child(FirebaseConstants.NODE_EMPRESAS).child(empresaIdAtual);
        boolean almoco = !TurnoUtil.TURNO_JANTA.equals(TurnoUtil.getTurnoDoUsuario(horarioUsuario));
        fecharCardapio = CardapioPublicado.observar(empresa, dataHoje, perfil, dia -> {
            Cardapio cardapio = CardapioPublicado.modelo(dataHoje, dia.refeicao(almoco));
            if (cardapio != null && cardapio.getPratoPrincipal() != null && !cardapio.getPratoPrincipal().isEmpty()) {
                txtPratoPrincipal.setText("🍗 Prato: " + cardapio.getPratoPrincipal());
                txtGuarnicao.setText("🍖 Guarnição: " + (cardapio.getGuarnicao() != null ? cardapio.getGuarnicao() : "---"));
                txtAcompanhamento.setText("🍚 Acompanhamento: " + (cardapio.getAcompanhamento() != null ? cardapio.getAcompanhamento() : "---"));
                txtSalada.setText("🥗 Salada: " + (cardapio.getSalada() != null ? cardapio.getSalada() : "---"));
                txtSobremesa.setText("🍮 Sobremesa: " + (cardapio.getSobremesa() != null ? cardapio.getSobremesa() : "---"));
            } else {
                txtPratoPrincipal.setText("🍗 Prato: ---");
                txtGuarnicao.setText("🍖 Guarnição: ---");
                txtAcompanhamento.setText("🍚 Acompanhamento: ---");
                txtSalada.setText("🥗 Salada: ---");
                txtSobremesa.setText("🍮 Sobremesa: ---");
            }
        });
    }

    private void prepararReserva() {
        if (!dadosCarregados || !regrasHorario.pronta()) {
            Toast.makeText(this, "⏳ Aguarde, carregando dados...", Toast.LENGTH_SHORT).show();
            return;
        }
        if (horarioUsuario == null) {
            Toast.makeText(this, "⚠️ Seu horário de trabalho não está configurado. Fale com o administrador.", Toast.LENGTH_LONG).show();
            return;
        }

        boolean podeAlmoco, podeJanta;
        if (dataRef != null && plantaoRef != null) {
            // Cálculo dinâmico: correto para escala 12x36 (MANHA e NOITE)
            podeAlmoco = regrasHorario.podeReservar(TurnoUtil.TURNO_ALMOCO) &&
                         FiltroVisibilidadeCardapio.podeVerCardapio(horarioUsuario, TurnoUtil.TURNO_ALMOCO, dataHoje, plantaoUsuario, dataRef, plantaoRef) &&
                         reservaAlmoco == null;
            podeJanta = regrasHorario.podeReservar(TurnoUtil.TURNO_JANTA) &&
                        FiltroVisibilidadeCardapio.podeVerCardapio(horarioUsuario, TurnoUtil.TURNO_JANTA, dataHoje, plantaoUsuario, dataRef, plantaoRef) &&
                        reservaJanta == null;
        } else {
            // Fallback: usa dias fixos de semana (5x2) ou plantão estático
            int[] diasTrabalho = FiltroVisibilidadeCardapio.obterDiasTrabalho(horarioUsuario, plantaoUsuario);
            podeAlmoco = regrasHorario.podeReservar(TurnoUtil.TURNO_ALMOCO) &&
                         FiltroVisibilidadeCardapio.podeVerCardapio(horarioUsuario, TurnoUtil.TURNO_ALMOCO, dataHoje, diasTrabalho) &&
                         reservaAlmoco == null;
            podeJanta = regrasHorario.podeReservar(TurnoUtil.TURNO_JANTA) &&
                        FiltroVisibilidadeCardapio.podeVerCardapio(horarioUsuario, TurnoUtil.TURNO_JANTA, dataHoje, diasTrabalho) &&
                        reservaJanta == null;
        }

        if (!podeAlmoco && !podeJanta) {
            String motivo;
            if (reservaAlmoco != null && reservaJanta != null) {
                motivo = "Você já reservou para todos os seus turnos de hoje. ✅";
            } else if (reservaAlmoco != null || reservaJanta != null) {
                motivo = "Você já fez sua reserva para hoje. ✅";
            } else {
                boolean foraHorario = !regrasHorario.podeReservar(TurnoUtil.TURNO_ALMOCO)
                        && !regrasHorario.podeReservar(TurnoUtil.TURNO_JANTA);
                if (foraHorario) {
                    boolean isNoite = horarioUsuario.contains("18:00-06:00")
                            || horarioUsuario.equalsIgnoreCase("NOITE");
                    String turno = isNoite ? TurnoUtil.TURNO_JANTA : TurnoUtil.TURNO_ALMOCO;
                    motivo = "Fora do horário de reserva.\nReservas disponíveis em " + regrasHorario.janelaReserva(turno);
                } else {
                    motivo = "Hoje é dia de folga para seu plantão.\n" + calcularSituacaoHoje();
                }
            }
            Toast.makeText(this, "🚫 " + motivo, Toast.LENGTH_LONG).show();
            return;
        }

        if (podeAlmoco && podeJanta) {
            String[] opcoes = {TurnoUtil.TURNO_ALMOCO, TurnoUtil.TURNO_JANTA};
            new AlertDialog.Builder(this)
                .setTitle("Para qual turno deseja reservar?")
                .setItems(opcoes, (d, which) -> efetivarReserva(opcoes[which]))
                .show();
        } else {
            efetivarReserva(podeAlmoco ? TurnoUtil.TURNO_ALMOCO : TurnoUtil.TURNO_JANTA);
        }
    }

    private void efetivarReserva(String turno) {
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        new AlertDialog.Builder(this)
            .setTitle("Confirmar Reserva")
            .setMessage("Deseja confirmar sua reserva para o " + turno + "?\n⏰ Válida até às " + regrasHorario.limiteRetirada(turno))
            .setPositiveButton("Sim, Reservar", (dialog, which) -> {
                if (turnoReservaEmEnvio != null) return;
                if (!regrasHorario.pronta() || !regrasHorario.podeReservar(turno)) {
                    Toast.makeText(this, "O horário de reserva mudou ou encerrou. Confira os horários da unidade.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                turnoReservaEmEnvio = turno;
                atualizarInterfaceReservas();

                Reserva r = new Reserva();
                r.setUserId(user.getUid());
                r.setData(dataHoje);
                r.setNomeUsuario(user.getDisplayName() != null ? user.getDisplayName() : "Usuário");
                r.setEmailUsuario(user.getEmail());
                r.setTurno(turno);
                r.setSetor(setorUsuario != null ? setorUsuario : "Não informado");
                r.setEscolhaPrato(escolhaUsuario != null ? escolhaUsuario : "Padrão");
                r.setObservacao(edtObservacao.getText().toString());
                
                reservaViewModel.insert(r, erro -> {
                    turnoReservaEmEnvio = null;
                    FirebaseUser usuarioAtual = mAuth.getCurrentUser();
                    if (isDestroyed() || isFinishing() || usuarioAtual == null
                            || !user.getUid().equals(usuarioAtual.getUid())) return;
                    atualizarInterfaceReservas();
                    if (erro != null) {
                        Toast.makeText(this, erro, Toast.LENGTH_LONG).show();
                        return;
                    }
                    Toast.makeText(this, "✅ Reserva concluída com sucesso!", Toast.LENGTH_SHORT).show();
                    edtObservacao.setText("");
                    NotificationHelper.notificarNovaReserva(this, "Confirmação", turno, "Sua reserva está garantida.");
                });
            })
            .setNegativeButton("Voltar", null)
            .show();
    }

    private void carregarReferenciaPlantao(Runnable onComplete) {
        empresaNode(FirebaseConstants.NODE_CONFIGURACOES).child("plantaoReferencia")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (snapshot.exists()) {
                        dataRef = snapshot.child("data").getValue(String.class);
                        plantaoRef = snapshot.child("plantao").getValue(String.class);
                    }
                    if (onComplete != null) onComplete.run();
                }
                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    android.util.Log.w("ReservaActivity", "Não foi possível carregar referência de plantão: " + error.getMessage());
                    if (onComplete != null) onComplete.run();
                }
            });
    }

    private void atualizarInfoReserva() {
        if (txtInfoReserva == null) return;
        if (!regrasHorario.pronta()) {
            txtInfoReserva.setText("Horários de reserva da unidade indisponíveis.");
            return;
        }
        if (horarioUsuario == null) {
            txtInfoReserva.setText("⚠️ Seu horário de trabalho não está configurado. Fale com o administrador.");
            return;
        }
        String h = horarioUsuario.trim();
        boolean isManha = h.equals("06:00-18:00") || h.equalsIgnoreCase("MANHA") || h.equalsIgnoreCase("MANHÃ");
        boolean isNoite = h.equals("18:00-06:00") || h.equalsIgnoreCase("NOITE");
        boolean is5x2   = h.equals("07:00-17:00") || h.equalsIgnoreCase("5X2") || h.equalsIgnoreCase("5x2");

        StringBuilder info = new StringBuilder();
        if (is5x2) {
            info.append("🕐 Turno: Segunda a Sexta (07:00–17:00)\n");
            info.append("🍽️ Refeição: Almoço\n");
            info.append("⏰ Reservas abertas: ").append(regrasHorario.janelaReserva(TurnoUtil.TURNO_ALMOCO));
        } else if (isManha) {
            info.append("🌅 Turno: Manhã (06:00–18:00)\n");
            if (plantaoUsuario != null)
                info.append("👥 Seu Plantão: ").append(plantaoUsuario.toUpperCase()).append("\n");
            info.append(calcularSituacaoHoje()).append("\n");
            info.append("🍽️ Refeição: Almoço | ⏰ Reserve: ").append(regrasHorario.janelaReserva(TurnoUtil.TURNO_ALMOCO));
        } else if (isNoite) {
            info.append("🌙 Turno: Noite (18:00–06:00)\n");
            if (plantaoUsuario != null)
                info.append("👥 Seu Plantão: ").append(plantaoUsuario.toUpperCase()).append("\n");
            info.append(calcularSituacaoHoje()).append("\n");
            info.append("🍽️ Refeição: Jantar | ⏰ Reserve: ").append(regrasHorario.janelaReserva(TurnoUtil.TURNO_JANTA));
        } else {
            info.append("ℹ️ ").append(FiltroVisibilidadeCardapio.getDescricaoRegras(horarioUsuario));
        }
        txtInfoReserva.setText(info.toString());
    }

    private String calcularSituacaoHoje() {
        if (plantaoUsuario == null) return "📅 Plantão não configurado";
        if (dataRef != null && plantaoRef != null) {
            String plantaoHoje = FiltroVisibilidadeCardapio.calcularPlantaoNaData(dataRef, plantaoRef, dataHoje);
            if (FiltroVisibilidadeCardapio.eDiaDoPlantao(plantaoUsuario, plantaoHoje)) {
                return "✅ Hoje: Seu dia de TRABALHO (Plantão " + plantaoHoje + ")";
            } else {
                return "🏠 Hoje: Dia de FOLGA (Trabalha: Plantão " + plantaoHoje + ")";
            }
        }
        return "📅 Referência de plantão não configurada pelo admin";
    }

    private DatabaseReference empresaNode(String node) {
        return database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual))
                .child(node);
    }

    private void confirmarCancelamento() {
        String[] opcoes;
        if (reservaAlmoco != null && reservaJanta != null) {
            opcoes = new String[]{"Cancelar Almoço", "Cancelar Jantar"};
        } else if (reservaAlmoco != null) {
            opcoes = new String[]{"Cancelar Almoço"};
        } else {
            opcoes = new String[]{"Cancelar Jantar"};
        }

        new AlertDialog.Builder(this)
            .setTitle("Qual reserva deseja cancelar?")
            .setItems(opcoes, (d, which) -> {
                Reserva paraCancelar = (opcoes[which].contains("Almoço")) ? reservaAlmoco : reservaJanta;
                btnCancelarReserva.setEnabled(false);
                reservaViewModel.updateStatus(paraCancelar, "CANCELADA", erro -> {
                    if (isDestroyed() || isFinishing()) return;
                    btnCancelarReserva.setEnabled(true);
                    Toast.makeText(this, erro == null ? "Reserva cancelada." : erro,
                            Toast.LENGTH_SHORT).show();
                });
            })
            .setNegativeButton("Voltar", null)
            .show();
    }
}
