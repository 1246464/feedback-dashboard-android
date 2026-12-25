package com.example.visualizadorapp;

import android.Manifest;
import android.app.Activity;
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
import com.example.visualizadorapp.utils.EmailVerification;
import com.example.visualizadorapp.utils.DestinoNotificacao;
import com.example.visualizadorapp.utils.FcmSubscriptionManager;
import com.example.visualizadorapp.utils.PushDeviceRegistration;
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
        database = FirebaseDatabase.getInstance().getReference();

        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        EmailVerification.require(this, user, false, this::continuarAcesso,
                () -> SessionManager.signOutAndOpenLogin(this));
    }

    private void continuarAcesso(FirebaseUser user) {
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
                FirebaseUser current = mAuth.getCurrentUser();
                if (isFinishing() || isDestroyed() || current == null || !uid.equals(current.getUid())) {
                    finish();
                    return;
                }
                if (!snapshot.exists()) {
                    Toast.makeText(RedirecionadorActivity.this, "Perfil não encontrado.", Toast.LENGTH_SHORT).show();
                    SessionManager.signOutAndOpenLogin(RedirecionadorActivity.this);
                    return;
                }

                String cargoStr = snapshot.child("cargo").getValue(String.class);
                String tipo = snapshot.child("tipo").getValue(String.class);
                String perfil = snapshot.child("perfil").getValue(String.class);
                String papel = snapshot.child("papel").getValue(String.class);
                String empresaId = EmpresaContext.normalizarEmpresaId(snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class));
                String unidadeId = snapshot.child(FirebaseConstants.FIELD_UNIDADE_ID).getValue(String.class);
                String unidadeCodigo = snapshot.child(FirebaseConstants.FIELD_UNIDADE_CODIGO).getValue(String.class);
                String nome = snapshot.child(FirebaseConstants.FIELD_NOME).getValue(String.class);
                Boolean ativo = snapshot.child("ativo").getValue(Boolean.class);
                Boolean funcionario = snapshot.child("funcionario").getValue(Boolean.class);

                if (Boolean.FALSE.equals(ativo) || Boolean.TRUE.equals(snapshot.child("excluido").getValue(Boolean.class))) {
                    Toast.makeText(RedirecionadorActivity.this, "Acesso desativado. Procure o administrador.", Toast.LENGTH_LONG).show();
                    SessionManager.signOutAndOpenLogin(RedirecionadorActivity.this);
                    return;
                }

                atualizarUltimoAcesso(uid, empresaId, nome);
                FcmSubscriptionManager.clear(RedirecionadorActivity.this);
                PushDeviceRegistration.register(RedirecionadorActivity.this);
                String unidadeRegra = unidadeId != null && !unidadeId.trim().isEmpty() ? unidadeId : unidadeCodigo;
                RegrasHorarioUnidade.carregar(database, empresaId, unidadeRegra,
                        () -> redirecionarPorPerfil(uid, snapshot, cargoStr, tipo, perfil, papel, funcionario));
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                FirebaseUser current = mAuth.getCurrentUser();
                if (isFinishing() || isDestroyed() || current == null || !uid.equals(current.getUid())) return;
                Toast.makeText(RedirecionadorActivity.this, "Não foi possível verificar o perfil. Tente entrar novamente.", Toast.LENGTH_LONG).show();
                SessionManager.signOutAndOpenLogin(RedirecionadorActivity.this);
            }
        });
    }

    private void redirecionarPorPerfil(String uid, DataSnapshot snapshot, String cargoStr, String tipo,
                                      String perfil, String papel, Boolean funcionario) {
        FirebaseUser atual = mAuth.getCurrentUser();
        if (isFinishing() || isDestroyed() || atual == null || !uid.equals(atual.getUid())) return;

        Class<? extends Activity> inicio = telaInicial(cargoStr, tipo, perfil, papel, funcionario);
        Intent home = new Intent(this, inicio).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        Intent origem = getIntent();
        Class<? extends Activity> destino = DestinoNotificacao.resolver(
                origem.getStringExtra(DestinoNotificacao.EXTRA_TIPO),
                origem.getStringExtra(DestinoNotificacao.EXTRA_UID),
                origem.getStringExtra(DestinoNotificacao.EXTRA_EMPRESA), uid, snapshot);
        if (destino == null || destino == inicio) {
            startActivity(home);
        } else {
            startActivities(new Intent[]{home, new Intent(this, destino)});
        }
        finish();
    }

    private Class<? extends Activity> telaInicial(String cargoStr, String tipo, String perfil,
                                                   String papel, Boolean funcionario) {
        if (isUsuarioComum(tipo, perfil, papel, funcionario)) return MainActivity.class;
        Cargo cargo = Cargo.fromString(cargoStr);
        if (cargo.isAdmin() || "admin".equalsIgnoreCase(tipo)) return AdminActivity.class;
        if (cargo == Cargo.TECNICA) return DashboardTecnicaActivity.class;
        if (cargo.isLider()) return DashboardLiderActivity.class;
        if (cargo == Cargo.ESTOQUISTA) return DashboardEstoqueActivity.class;
        if ("SERVICO".equals(cargo.getCategoria())) return DashboardCopeiraActivity.class;
        if (cargo.isCozinha()) return DashboardCozinhaActivity.class;
        return MainActivity.class;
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

}
