package com.example.visualizadorapp;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.utils.FiltroVisibilidadeCardapio;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.example.visualizadorapp.model.Cargo;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class VisaoSemanalActivity extends AppCompatActivity {
    
    private DatabaseReference database;
    
    private LinearLayout containerDiasSemana;
    private TextView txtResumoTarefas, txtResumoIngredientes, txtResumoStatus;
    private Button btnVoltar;
    
    private String[] datasProximos7Dias = new String[7];
    private Map<String, Integer> contagemIngredientes = new HashMap<>();
    private int totalCardapios = 0;

    private String horarioUsuario, plantaoUsuario, dataRef, plantaoRef;
    private boolean gestor, usuarioComum;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_visao_semanal);
        
        database = FirebaseDatabase.getInstance().getReference();
        
        inicializarComponentes();
        calcularDatasProximos7Dias();
        EmpresaContext.carregarEmpresaIdUsuarioAtual(empresaId -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            carregarPerfilEConfiguracoes();
        });
    }
    
    private void inicializarComponentes() {
        containerDiasSemana = findViewById(R.id.containerDiasSemana);
        txtResumoTarefas = findViewById(R.id.txtResumoTarefas);
        txtResumoIngredientes = findViewById(R.id.txtResumoIngredientes);
        txtResumoStatus = findViewById(R.id.txtResumoStatus);
        btnVoltar = findViewById(R.id.btnVoltarVisaoSemanal);
        
        btnVoltar.setOnClickListener(v -> finish());
    }
    
    private void calcularDatasProximos7Dias() {
        Calendar calendar = Calendar.getInstance();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        
        for (int i = 0; i < 7; i++) {
            datasProximos7Dias[i] = sdf.format(calendar.getTime());
            calendar.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    private void carregarPerfilEConfiguracoes() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return;

        database.child("usuarios").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot userSnap) {
                String cargo = userSnap.child("cargo").getValue(String.class);
                if (!PermissaoAcesso.permitido(userSnap, PermissaoAcesso.CARDAPIOS, cargo)) return;
                gestor = "admin".equalsIgnoreCase(userSnap.child("tipo").getValue(String.class))
                        || Cargo.fromString(cargo).isAdmin();
                usuarioComum = !gestor && Boolean.FALSE.equals(userSnap.child("funcionario").getValue(Boolean.class));
                horarioUsuario = userSnap.child("horario").getValue(String.class);
                plantaoUsuario = userSnap.child("plantao").getValue(String.class);

                // PADRÃO: plantaoReferencia (sem underline)
                empresaNode(FirebaseConstants.NODE_CONFIGURACOES).child("plantaoReferencia").addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot configSnap) {
                        dataRef = configSnap.child("data").getValue(String.class);
                        plantaoRef = configSnap.child("plantao").getValue(String.class);
                        carregarDadosDaSemana();
                    }
                    @Override public void onCancelled(@NonNull DatabaseError e) { carregarDadosDaSemana(); }
                });
            }
            @Override public void onCancelled(@NonNull DatabaseError e) {}
        });
    }
    
    private void carregarDadosDaSemana() {
        final int[] diasCarregados = {0};
        containerDiasSemana.removeAllViews();
        totalCardapios = 0;
        contagemIngredientes.clear();
        
        for (int i = 0; i < 7; i++) {
            final int diaIndex = i;
            empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(datasProximos7Dias[i])
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            boolean tarde = snapshot.hasChild("tarde") && (gestor || usuarioComum
                                    || FiltroVisibilidadeCardapio.podeVerCardapio(horarioUsuario, "TARDE",
                                    datasProximos7Dias[diaIndex], plantaoUsuario, dataRef, plantaoRef));
                            boolean noite = snapshot.hasChild("noite") && (gestor || (!usuarioComum
                                    && FiltroVisibilidadeCardapio.podeVerCardapio(horarioUsuario, "NOITE",
                                    datasProximos7Dias[diaIndex], plantaoUsuario, dataRef, plantaoRef)));
                            if (tarde || noite) {
                                totalCardapios++;
                                if (tarde) exibirCardapio(diaIndex, "Almoço", snapshot.child("tarde"));
                                if (noite) exibirCardapio(diaIndex, "Jantar", snapshot.child("noite"));
                            } else {
                                exibirDiaVazio(diaIndex, "Folga / Turno Diferente");
                            }
                        } else {
                            exibirDiaVazio(diaIndex, "Não cadastrado");
                        }
                        diasCarregados[0]++;
                        if (diasCarregados[0] == 7) atualizarResumos();
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        diasCarregados[0]++;
                        if (diasCarregados[0] == 7) atualizarResumos();
                    }
                });
        }
    }
    
    private void exibirCardapio(int diaIndex, String refeicao, DataSnapshot snapshot) {
        View diaView = getLayoutInflater().inflate(R.layout.item_dia_semana, containerDiasSemana, false);
        ((TextView) diaView.findViewById(R.id.txtDiaSemana)).setText(getNomeDiaCompleto(diaIndex) + " • " + refeicao);
        
        String prato = snapshot.child("pratoPrincipal").getValue(String.class);
        String guarnicao = snapshot.child("guarnicao").getValue(String.class);
        
        ((TextView) diaView.findViewById(R.id.txtCardapioDia)).setText("🍽️ " + (prato != null ? prato : "-") + "\n🥘 " + (guarnicao != null ? guarnicao : "-"));
        containerDiasSemana.addView(diaView);
        contabilizarIngredientes(snapshot);
    }
    
    private void exibirDiaVazio(int diaIndex, String motivo) {
        View diaView = getLayoutInflater().inflate(R.layout.item_dia_semana, containerDiasSemana, false);
        ((TextView) diaView.findViewById(R.id.txtDiaSemana)).setText(getNomeDiaCompleto(diaIndex));
        TextView txt = diaView.findViewById(R.id.txtCardapioDia);
        txt.setText("🚫 " + motivo);
        txt.setTextColor(getResources().getColor(android.R.color.darker_gray));
        diaView.setAlpha(0.6f);
        containerDiasSemana.addView(diaView);
    }
    
    private void contabilizarIngredientes(DataSnapshot snapshot) {
        String p = snapshot.child("pratoPrincipal").getValue(String.class);
        if (p != null && !p.isEmpty()) contagemIngredientes.put(p, 1);
    }
    
    private void atualizarResumos() {
        txtResumoStatus.setText(totalCardapios + " dias visíveis");
        txtResumoIngredientes.setText(contagemIngredientes.size() + " itens principais");
    }
    
    private String getNomeDiaCompleto(int index) {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, index);
        SimpleDateFormat sdf = new SimpleDateFormat("EEEE", new Locale("pt", "BR"));
        String dia = sdf.format(calendar.getTime());
        return dia.substring(0, 1).toUpperCase() + dia.substring(1);
    }

    private DatabaseReference empresaNode(String node) {
        return database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual))
                .child(node);
    }
}
