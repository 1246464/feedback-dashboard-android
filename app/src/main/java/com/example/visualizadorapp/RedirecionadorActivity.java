package com.example.visualizadorapp;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.visualizadorapp.model.Cargo;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FiltroVisibilidadeCardapio;
import com.example.visualizadorapp.utils.FcmSubscriptionManager;
import com.example.visualizadorapp.utils.SessionManager;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.RegrasHorarioUnidade;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;

public class RedirecionadorActivity extends AppCompatActivity {

    private static final int REQUEST_NOTIFICATION_PERMISSION = 101;
    private DatabaseReference database;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Tela de carregamento simples para o redirecionador
        setContentView(R.layout.activity_redirecionador);

        mAuth = FirebaseAuth.getInstance();
        database = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/").getReference();

        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATION_PERMISSION);
            }
        }

        carregarCargoERedirecionar(user.getUid());
    }

    private void carregarCargoERedirecionar(String uid) {
        database.child("usuarios").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    Toast.makeText(RedirecionadorActivity.this, "Perfil não encontrado.", Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(RedirecionadorActivity.this, LoginActivity.class));
                    finish();
                    return;
                }

                String cargoStr = snapshot.child("cargo").getValue(String.class);
                String tipo = snapshot.child("tipo").getValue(String.class);
                String perfil = snapshot.child("perfil").getValue(String.class);
                String papel = snapshot.child("papel").getValue(String.class);
                String horario = snapshot.child("horario").getValue(String.class);
                String plantao = snapshot.child("plantao").getValue(String.class);
                String empresaId = EmpresaContext.normalizarEmpresaId(snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class));
                String unidadeId = snapshot.child(FirebaseConstants.FIELD_UNIDADE_ID).getValue(String.class);
                String unidadeCodigo = snapshot.child(FirebaseConstants.FIELD_UNIDADE_CODIGO).getValue(String.class);
                String nome = snapshot.child(FirebaseConstants.FIELD_NOME).getValue(String.class);
                Boolean ativo = snapshot.child("ativo").getValue(Boolean.class);
                Boolean funcionario = snapshot.child("funcionario").getValue(Boolean.class);

                if (Boolean.FALSE.equals(ativo)) {
                    Toast.makeText(RedirecionadorActivity.this, "Acesso desativado. Procure o administrador.", Toast.LENGTH_LONG).show();
                    SessionManager.signOut(RedirecionadorActivity.this);
                    startActivity(new Intent(RedirecionadorActivity.this, LoginActivity.class));
                    finish();
                    return;
                }

                atualizarUltimoAcesso(uid, empresaId, nome);
                atualizarTokenETopicos(uid, cargoStr, tipo, horario, plantao, empresaId, unidadeId, unidadeCodigo);
                String unidadeRegra = unidadeId != null && !unidadeId.trim().isEmpty() ? unidadeId : unidadeCodigo;
                RegrasHorarioUnidade.carregar(database, empresaId, unidadeRegra,
                        () -> redirecionarPorPerfil(cargoStr, tipo, perfil, papel, funcionario));
            }
            
            @Override 
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(RedirecionadorActivity.this, "Erro de conexão.", Toast.LENGTH_SHORT).show();
                finish(); 
            }
        });
    }

    private void redirecionarPorPerfil(String cargoStr, String tipo, String perfil,
                                       String papel, Boolean funcionario) {
        if (isFinishing() || isDestroyed()) return;
        if (isUsuarioComum(tipo, perfil, papel, funcionario)) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        Cargo cargo = Cargo.fromString(cargoStr);
        boolean isAdmin = cargo.isAdmin() || "admin".equalsIgnoreCase(tipo);
        if (isAdmin) {
            startActivity(new Intent(this, AdminActivity.class));
        } else if (cargo == Cargo.TECNICA) {
            startActivity(new Intent(this, DashboardTecnicaActivity.class));
        } else if (cargo.isLider()) {
            startActivity(new Intent(this, DashboardLiderActivity.class));
        } else if (cargo == Cargo.ESTOQUISTA) {
            startActivity(new Intent(this, DashboardEstoqueActivity.class));
        } else if (cargo == Cargo.COPEIRA || cargo == Cargo.COPEIRA_5X2 || cargo == Cargo.COPEIRO_NOTURNO) {
            startActivity(new Intent(this, DashboardCopeiraActivity.class));
        } else if (cargo.isCozinha()) {
            startActivity(new Intent(this, DashboardCozinhaActivity.class));
        } else {
            startActivity(new Intent(this, MainActivity.class));
        }
        finish();
    }

    private boolean isUsuarioComum(String tipo, String perfil, String papel, Boolean funcionario) {
        boolean admin = "admin".equalsIgnoreCase(tipo);
        boolean comum = "COMUM".equalsIgnoreCase(perfil)
                || "COMUM".equalsIgnoreCase(papel)
                || Boolean.FALSE.equals(funcionario);
        return comum && !admin;
    }

    private void atualizarUltimoAcesso(String uid, String empresaId, String nome) {
        String empresaNormalizada = EmpresaContext.normalizarEmpresaId(empresaId);
        long agora = System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("/" + FirebaseConstants.NODE_USUARIOS + "/" + uid + "/ultimoAcesso", agora);
        updates.put("/" + FirebaseConstants.NODE_USUARIOS + "/" + uid + "/ultimaAtualizacao", agora);
        updates.put("/" + FirebaseConstants.NODE_EMPRESAS + "/" + empresaNormalizada
                + "/" + FirebaseConstants.NODE_USUARIOS + "/" + uid + "/ultimoAcesso", agora);
        updates.put("/" + FirebaseConstants.NODE_EMPRESAS + "/" + empresaNormalizada
                + "/" + FirebaseConstants.NODE_USUARIOS + "/" + uid + "/ultimaAtualizacao", agora);
        String auditoriaId = database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(empresaNormalizada)
                .child(FirebaseConstants.NODE_AUDITORIA_USUARIOS)
                .push()
                .getKey();
        if (auditoriaId != null) {
            Map<String, Object> auditoria = new HashMap<>();
            auditoria.put("action", "LOGIN_APP");
            auditoria.put("detail", "Entrada registrada pelo aplicativo");
            auditoria.put("targetUid", uid);
            auditoria.put("targetName", nome != null && !nome.trim().isEmpty() ? nome : "Funcionário");
            auditoria.put("actorUid", uid);
            auditoria.put("actorName", nome != null && !nome.trim().isEmpty() ? nome : "Funcionário");
            auditoria.put("createdAt", agora);
            auditoria.put("empresaId", empresaNormalizada);
            updates.put("/" + FirebaseConstants.NODE_EMPRESAS + "/" + empresaNormalizada
                    + "/" + FirebaseConstants.NODE_AUDITORIA_USUARIOS + "/" + auditoriaId, auditoria);
        }
        database.updateChildren(updates).addOnFailureListener(error ->
                Log.w("Redirecionador", "Falha ao atualizar ultimo acesso", error));
    }

    private void atualizarTokenETopicos(String uid, String cargo, String tipo, String horario, String plantao, String empresaId,
                                        String unidadeId, String unidadeCodigo) {
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> {
            database.child("usuarios").child(uid).child("fcmToken").setValue(token);
            database.child(FirebaseConstants.NODE_EMPRESAS)
                    .child(EmpresaContext.normalizarEmpresaId(empresaId))
                    .child(FirebaseConstants.NODE_USUARIOS)
                    .child(uid)
                    .child(FirebaseConstants.FIELD_FCM_TOKEN)
                    .setValue(token);

            Set<String> topics = new HashSet<>();
            String prefixoEmpresa = "empresa_" + FiltroVisibilidadeCardapio.normalizarTopico(empresaId);
            topics.add(prefixoEmpresa + "_todos");
            if (cargo != null) topics.add(prefixoEmpresa + "_cargo_" + FiltroVisibilidadeCardapio.normalizarTopico(cargo));
            String turnoCardapio = topicoTurnoCardapio(horario);
            if (turnoCardapio != null) topics.add(prefixoEmpresa + "_turno_" + turnoCardapio);
            if (plantao != null) topics.add(prefixoEmpresa + "_plantao_" + FiltroVisibilidadeCardapio.normalizarTopico(plantao));
            String unidadeTopico = unidadeId != null && !unidadeId.trim().isEmpty() ? unidadeId : unidadeCodigo;
            if (unidadeTopico != null && !unidadeTopico.trim().isEmpty()) {
                String unidadeNormalizada = FiltroVisibilidadeCardapio.normalizarTopico(unidadeTopico);
                topics.add(prefixoEmpresa + "_unidade_" + unidadeNormalizada);
                if (cargo != null) {
                    topics.add(prefixoEmpresa + "_unidade_" + unidadeNormalizada
                            + "_cargo_" + FiltroVisibilidadeCardapio.normalizarTopico(cargo));
                }
            }
            if ("admin".equals(tipo)) topics.add(prefixoEmpresa + "_admin");
            FcmSubscriptionManager.replaceTopics(this, topics);
        });
    }

    private String topicoTurnoCardapio(String horario) {
        if (horario == null) return null;
        String h = horario.trim().toUpperCase();
        if (h.contains("18") || h.contains("NOITE")) return "noite";
        if (h.contains("06") || h.contains("07") || h.contains("MAN") || h.contains("5X2")) return "tarde";
        return FiltroVisibilidadeCardapio.normalizarTopico(horario);
    }

}
