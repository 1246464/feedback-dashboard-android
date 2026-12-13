package com.example.visualizadorapp;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.visualizadorapp.model.TarefaPreparo;
import com.example.visualizadorapp.utils.AutoTaskGenerator;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.NotificationHelper;
import com.example.visualizadorapp.utils.PadroesOperacionais;
import com.example.visualizadorapp.utils.SeletorPadronizado;
import com.example.visualizadorapp.viewmodel.GestaoPreparoViewModel;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CardapioSemanalActivity extends AppCompatActivity {

    private DatabaseReference database;
    private GestaoPreparoViewModel tarefaViewModel;
    private LinearLayout containerSemanal;
    private Button btnSalvarSemana, btnVoltarAdmin, btnListaCompras, 
                   btnVisaoConsolidada, btnGerarTarefasProximos3Dias;
    
    private final AutoCompleteTextView[] edtPrincipal = new AutoCompleteTextView[7];
    private final AutoCompleteTextView[] edtGuarnicao = new AutoCompleteTextView[7];
    private final AutoCompleteTextView[] edtAcompanhamento = new AutoCompleteTextView[7];
    private final AutoCompleteTextView[] edtSalada = new AutoCompleteTextView[7];
    private final AutoCompleteTextView[] edtSobremesa = new AutoCompleteTextView[7];

    // Arrays para armazenar os EditTexts de cada dia — NOITE (jantar)
    private final AutoCompleteTextView[] edtPrincipalNoite = new AutoCompleteTextView[7];
    private final AutoCompleteTextView[] edtGuarnicaoNoite = new AutoCompleteTextView[7];
    private final AutoCompleteTextView[] edtAcompanhamentoNoite = new AutoCompleteTextView[7];
    private final AutoCompleteTextView[] edtSaladaNoite = new AutoCompleteTextView[7];
    private final AutoCompleteTextView[] edtSobremesaNoite = new AutoCompleteTextView[7];
    
    private final String[] datasProximos7Dias = new String[7];
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cardapio_semanal);

        database = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/").getReference();
        tarefaViewModel = new ViewModelProvider(this).get(GestaoPreparoViewModel.class);
        EmpresaContext.carregarEmpresaIdUsuarioAtual(empresaId -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            tarefaViewModel.configurarEmpresa(empresaIdAtual);
            carregarCardapiosSemana();
        });
        
        containerSemanal = findViewById(R.id.containerCardapioSemanal);
        btnSalvarSemana = findViewById(R.id.btnSalvarSemana);
        btnVoltarAdmin = findViewById(R.id.btnVoltarAdmin);
        btnListaCompras = findViewById(R.id.btnListaCompras);
        btnVisaoConsolidada = findViewById(R.id.btnVisaoConsolidada);
        btnGerarTarefasProximos3Dias = findViewById(R.id.btnGerarTarefasProximos3Dias);

        calcularDatasProximos7Dias();
        criarFormulariosSemana();

        btnSalvarSemana.setOnClickListener(v -> salvarCardapiosSemana());
        btnListaCompras.setOnClickListener(v -> abrirListaCompras());
        btnVisaoConsolidada.setOnClickListener(v -> abrirVisaoConsolidada());
        btnGerarTarefasProximos3Dias.setOnClickListener(v -> gerarTarefasProximos3Dias());
        
        btnVoltarAdmin.setOnClickListener(v -> {
            finish();
        });
    }

    private void calcularDatasProximos7Dias() {
        Calendar calendar = Calendar.getInstance();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        
        for (int i = 0; i < 7; i++) {
            datasProximos7Dias[i] = sdf.format(calendar.getTime());
            calendar.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    private void criarFormulariosSemana() {
        SimpleDateFormat sdfParse  = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        SimpleDateFormat sdfDia    = new SimpleDateFormat("EEEE", new Locale("pt", "BR"));
        SimpleDateFormat sdfExibir = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault());

        for (int i = 0; i < 7; i++) {
            View diaView = getLayoutInflater().inflate(R.layout.item_cardapio_dia, containerSemanal, false);
            
            TextView txtDia  = diaView.findViewById(R.id.txtDiaSemana);
            TextView txtData = diaView.findViewById(R.id.txtDataCardapio);
            
            try {
                java.util.Date date = sdfParse.parse(datasProximos7Dias[i]);
                if (date != null) {
                    String nomeDia = sdfDia.format(date);
                    txtDia.setText(nomeDia.substring(0, 1).toUpperCase(Locale.getDefault())
                            + nomeDia.substring(1));
                    txtData.setText(sdfExibir.format(date));
                }
            } catch (Exception e) {
                txtDia.setText(datasProximos7Dias[i]);
                txtData.setText(datasProximos7Dias[i]);
            }
            
            edtPrincipal[i]      = diaView.findViewById(R.id.edtPrincipal);
            edtGuarnicao[i]      = diaView.findViewById(R.id.edtGuarnicao);
            edtAcompanhamento[i] = diaView.findViewById(R.id.edtAcompanhamento);
            edtSalada[i]         = diaView.findViewById(R.id.edtSalada);
            edtSobremesa[i]      = diaView.findViewById(R.id.edtSobremesa);

            edtPrincipalNoite[i]      = diaView.findViewById(R.id.edtPrincipalNoite);
            edtGuarnicaoNoite[i]      = diaView.findViewById(R.id.edtGuarnicaoNoite);
            edtAcompanhamentoNoite[i] = diaView.findViewById(R.id.edtAcompanhamentoNoite);
            edtSaladaNoite[i]         = diaView.findViewById(R.id.edtSaladaNoite);
            edtSobremesaNoite[i]      = diaView.findViewById(R.id.edtSobremesaNoite);
            configurarSeletoresDoDia(i);
            
            containerSemanal.addView(diaView);
        }
    }

    private void configurarSeletoresDoDia(int index) {
        SeletorPadronizado.configurar(this, edtPrincipal[index], PadroesOperacionais.PRATOS_PRINCIPAIS);
        SeletorPadronizado.configurar(this, edtGuarnicao[index], PadroesOperacionais.GUARNICOES);
        SeletorPadronizado.configurar(this, edtAcompanhamento[index], PadroesOperacionais.ACOMPANHAMENTOS);
        SeletorPadronizado.configurar(this, edtSalada[index], PadroesOperacionais.SALADAS);
        SeletorPadronizado.configurar(this, edtSobremesa[index], PadroesOperacionais.SOBREMESAS);
        SeletorPadronizado.configurar(this, edtPrincipalNoite[index], PadroesOperacionais.PRATOS_PRINCIPAIS);
        SeletorPadronizado.configurar(this, edtGuarnicaoNoite[index], PadroesOperacionais.GUARNICOES);
        SeletorPadronizado.configurar(this, edtAcompanhamentoNoite[index], PadroesOperacionais.ACOMPANHAMENTOS);
        SeletorPadronizado.configurar(this, edtSaladaNoite[index], PadroesOperacionais.SALADAS);
        SeletorPadronizado.configurar(this, edtSobremesaNoite[index], PadroesOperacionais.SOBREMESAS);
    }

    private void preencherTurno(int index, boolean noite, DataSnapshot snapshot) {
        AutoCompleteTextView principal = noite ? edtPrincipalNoite[index] : edtPrincipal[index];
        AutoCompleteTextView guarnicao = noite ? edtGuarnicaoNoite[index] : edtGuarnicao[index];
        AutoCompleteTextView acompanhamento = noite ? edtAcompanhamentoNoite[index] : edtAcompanhamento[index];
        AutoCompleteTextView salada = noite ? edtSaladaNoite[index] : edtSalada[index];
        AutoCompleteTextView sobremesa = noite ? edtSobremesaNoite[index] : edtSobremesa[index];
        SeletorPadronizado.configurar(this, principal, PadroesOperacionais.PRATOS_PRINCIPAIS,
                snapshot.child("pratoPrincipal").getValue(String.class));
        SeletorPadronizado.configurar(this, guarnicao, PadroesOperacionais.GUARNICOES,
                snapshot.child("guarnicao").getValue(String.class));
        SeletorPadronizado.configurar(this, acompanhamento, PadroesOperacionais.ACOMPANHAMENTOS,
                snapshot.child("acompanhamento").getValue(String.class));
        SeletorPadronizado.configurar(this, salada, PadroesOperacionais.SALADAS,
                snapshot.child("salada").getValue(String.class));
        SeletorPadronizado.configurar(this, sobremesa, PadroesOperacionais.SOBREMESAS,
                snapshot.child("sobremesa").getValue(String.class));
    }

    private String valorOuVazio(AutoCompleteTextView campo, List<String> opcoes) {
        if (campo.getText().toString().trim().isEmpty()) return "";
        String valor = SeletorPadronizado.valorCanonico(campo, opcoes);
        return valor != null ? valor : "";
    }

    private void carregarCardapiosSemana() {
        for (int i = 0; i < 7; i++) {
            final int index = i;
            empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(datasProximos7Dias[i])
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) return;

                        DataSnapshot tarde = snapshot.child("tarde");
                        DataSnapshot noite = snapshot.child("noite");

                        if (tarde.exists()) {
                            preencherTurno(index, false, tarde);
                        }

                        if (noite.exists()) {
                            preencherTurno(index, true, noite);
                        }
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
        }
    }

    private void salvarCardapiosSemana() {
        btnSalvarSemana.setEnabled(false);
        btnSalvarSemana.setText("Salvando...");
        
        int diasSalvos = 0;
        
        for (int i = 0; i < 7; i++) {
            String principal = valorOuVazio(edtPrincipal[i], PadroesOperacionais.PRATOS_PRINCIPAIS);
            String guarnicao = valorOuVazio(edtGuarnicao[i], PadroesOperacionais.GUARNICOES);
            String acompanhamento = valorOuVazio(edtAcompanhamento[i], PadroesOperacionais.ACOMPANHAMENTOS);
            String salada = valorOuVazio(edtSalada[i], PadroesOperacionais.SALADAS);
            String sobremesa = valorOuVazio(edtSobremesa[i], PadroesOperacionais.SOBREMESAS);

            String principalN = valorOuVazio(edtPrincipalNoite[i], PadroesOperacionais.PRATOS_PRINCIPAIS);
            String guarnicaoN = valorOuVazio(edtGuarnicaoNoite[i], PadroesOperacionais.GUARNICOES);
            String acompanhamentoN = valorOuVazio(edtAcompanhamentoNoite[i], PadroesOperacionais.ACOMPANHAMENTOS);
            String saladaN = valorOuVazio(edtSaladaNoite[i], PadroesOperacionais.SALADAS);
            String sobremesaN = valorOuVazio(edtSobremesaNoite[i], PadroesOperacionais.SOBREMESAS);

            if (!principal.isEmpty() || !guarnicao.isEmpty() || !acompanhamento.isEmpty() || !salada.isEmpty() || !sobremesa.isEmpty()) {
                Map<String, Object> tarde = new HashMap<>();
                tarde.put("pratoPrincipal", principal);
                tarde.put("guarnicao", guarnicao);
                tarde.put("acompanhamento", acompanhamento);
                tarde.put("salada", salada);
                tarde.put("sobremesa", sobremesa);
                tarde.put("publicadoEm", com.google.firebase.database.ServerValue.TIMESTAMP);
                empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(datasProximos7Dias[i]).child("tarde").setValue(tarde);
            }

            if (!principalN.isEmpty() || !guarnicaoN.isEmpty() || !acompanhamentoN.isEmpty() || !saladaN.isEmpty() || !sobremesaN.isEmpty()) {
                Map<String, Object> noite = new HashMap<>();
                noite.put("pratoPrincipal", principalN);
                noite.put("guarnicao", guarnicaoN);
                noite.put("acompanhamento", acompanhamentoN);
                noite.put("salada", saladaN);
                noite.put("sobremesa", sobremesaN);
                noite.put("publicadoEm", com.google.firebase.database.ServerValue.TIMESTAMP);
                empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(datasProximos7Dias[i]).child("noite").setValue(noite);
            }
            diasSalvos++;
        }
        
        final int totalSalvos = diasSalvos;
        btnSalvarSemana.postDelayed(() -> {
            btnSalvarSemana.setEnabled(true);
            btnSalvarSemana.setText("💾 Salvar Cardápios da Semana");
            Toast.makeText(this, "✓ " + totalSalvos + " dias processados!", Toast.LENGTH_SHORT).show();
        }, 1000);
    }
    
    private void abrirListaCompras() {
        startActivity(new Intent(this, ListaComprasActivity.class));
    }
    
    private void abrirVisaoConsolidada() {
        startActivity(new Intent(this, VisaoSemanalActivity.class));
    }
    
    private void gerarTarefasProximos3Dias() {
        btnGerarTarefasProximos3Dias.setEnabled(false);
        btnGerarTarefasProximos3Dias.setText("Gerando...");
        
        final int[] tarefasGeradas = {0};
        final int[] diasProcessados = {0};

        for (int i = 0; i < 3; i++) {
            final String data = datasProximos7Dias[i];
            
            // Primeiro verifica se já existem tarefas para esta data para evitar duplicidade
            empresaNode(FirebaseConstants.NODE_TAREFAS).orderByChild("dataCardapio").equalTo(data)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot tasksSnapshot) {
                        if (tasksSnapshot.exists()) {
                            // Se já existem tarefas, pula a geração para este dia
                            finalizarProcessamento(diasProcessados, tarefasGeradas);
                            return;
                        }

                        // Se não existem, busca o cardápio para gerar
                        empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(data).addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot snapshot) {
                                if (snapshot.exists()) {
                                    // Processar Almoço (Tarde)
                                    DataSnapshot tarde = snapshot.child("tarde");
                                    if (tarde.exists()) {
                                        tarefasGeradas[0] += gerarEInserir(data, "tarde", tarde);
                                    }

                                    // Processar Jantar (Noite)
                                    DataSnapshot noite = snapshot.child("noite");
                                    if (noite.exists()) {
                                        tarefasGeradas[0] += gerarEInserir(data, "noite", noite);
                                    }
                                }
                                finalizarProcessamento(diasProcessados, tarefasGeradas);
                            }
                            @Override public void onCancelled(@NonNull DatabaseError error) { finalizarProcessamento(diasProcessados, tarefasGeradas); }
                        });
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) { finalizarProcessamento(diasProcessados, tarefasGeradas); }
                });
        }
    }

    private DatabaseReference empresaNode(String node) {
        return database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual))
                .child(node);
    }

    private int gerarEInserir(String data, String turno, DataSnapshot dataSnap) {
        String p = dataSnap.child("pratoPrincipal").getValue(String.class);
        String g = dataSnap.child("guarnicao").getValue(String.class);
        String a = dataSnap.child("acompanhamento").getValue(String.class);
        String s = dataSnap.child("salada").getValue(String.class);
        String so = dataSnap.child("sobremesa").getValue(String.class);

        List<TarefaPreparo> tarefas = AutoTaskGenerator.gerarTarefasDoCardapio(data, turno, p, g, a, s, so);
        for (TarefaPreparo t : tarefas) {
            tarefaViewModel.inserirTarefa(t);
        }
        return tarefas.size();
    }

    private void finalizarProcessamento(int[] diasProcessados, int[] tarefasGeradas) {
        diasProcessados[0]++;
        if (diasProcessados[0] == 3) {
            btnGerarTarefasProximos3Dias.setEnabled(true);
            btnGerarTarefasProximos3Dias.setText("⚡ Gerar Tarefas (3 dias)");
            if (tarefasGeradas[0] > 0) {
                Toast.makeText(this, "✓ " + tarefasGeradas[0] + " novas tarefas geradas!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Nenhuma tarefa nova necessária.", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
