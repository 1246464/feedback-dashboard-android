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
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.messaging.FirebaseMessaging;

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
                Boolean ativo = snapshot.child("ativo").getValue(Boolean.class);
                Boolean funcionario = snapshot.child("funcionario").getValue(Boolean.class);

                if (Boolean.FALSE.equals(ativo)) {
                    Toast.makeText(RedirecionadorActivity.this, "Acesso desativado. Procure o administrador.", Toast.LENGTH_LONG).show();
                    mAuth.signOut();
                    startActivity(new Intent(RedirecionadorActivity.this, LoginActivity.class));
                    finish();
                    return;
                }

                atualizarTokenETopicos(uid, cargoStr, tipo, horario, plantao, empresaId);

                if (isUsuarioComum(tipo, perfil, papel, funcionario)) {
                    startActivity(new Intent(RedirecionadorActivity.this, MainActivity.class));
                    finish();
                    return;
                }

                Cargo cargo = Cargo.fromString(cargoStr);
                
                // Verificação dupla de Admin: pelo Cargo ou pelo campo Tipo
                boolean isAdmin = cargo.isAdmin() || "admin".equalsIgnoreCase(tipo);
                
                if (isAdmin) {
                    startActivity(new Intent(RedirecionadorActivity.this, AdminActivity.class));
                } else if (cargo == Cargo.TECNICA) {
                    startActivity(new Intent(RedirecionadorActivity.this, DashboardTecnicaActivity.class));
                } else if (cargo.isLider()) {
                    startActivity(new Intent(RedirecionadorActivity.this, DashboardLiderActivity.class));
                } else if (cargo == Cargo.ESTOQUISTA) {
                    startActivity(new Intent(RedirecionadorActivity.this, DashboardEstoqueActivity.class));
                } else if (cargo == Cargo.COPEIRA || cargo == Cargo.COPEIRA_5X2 || cargo == Cargo.COPEIRO_NOTURNO) {
                    startActivity(new Intent(RedirecionadorActivity.this, DashboardCopeiraActivity.class));
                } else if (cargo.isCozinha()) {
                    startActivity(new Intent(RedirecionadorActivity.this, DashboardCozinhaActivity.class));
                } else {
                    startActivity(new Intent(RedirecionadorActivity.this, MainActivity.class));
                }
                finish();
            }
            
            @Override 
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(RedirecionadorActivity.this, "Erro de conexão.", Toast.LENGTH_SHORT).show();
                finish(); 
            }
        });
    }

    private boolean isUsuarioComum(String tipo, String perfil, String papel, Boolean funcionario) {
        boolean admin = "admin".equalsIgnoreCase(tipo);
        boolean comum = "COMUM".equalsIgnoreCase(perfil)
                || "COMUM".equalsIgnoreCase(papel)
                || Boolean.FALSE.equals(funcionario);
        return comum && !admin;
    }

    private void atualizarTokenETopicos(String uid, String cargo, String tipo, String horario, String plantao, String empresaId) {
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> {
            database.child("usuarios").child(uid).child("fcmToken").setValue(token);
            database.child(FirebaseConstants.NODE_EMPRESAS)
                    .child(EmpresaContext.normalizarEmpresaId(empresaId))
                    .child(FirebaseConstants.NODE_USUARIOS)
                    .child(uid)
                    .child(FirebaseConstants.FIELD_FCM_TOKEN)
                    .setValue(token);

            String prefixoEmpresa = "empresa_" + FiltroVisibilidadeCardapio.normalizarTopico(empresaId);
            subscribeToTopic(prefixoEmpresa + "_todos");
            if (cargo != null) subscribeToTopic(prefixoEmpresa + "_cargo_" + FiltroVisibilidadeCardapio.normalizarTopico(cargo));
            if ("admin".equals(tipo)) subscribeToTopic(prefixoEmpresa + "_admin");
        });
    }

    private void subscribeToTopic(String topic) {
        FirebaseMessaging.getInstance().subscribeToTopic(topic);
    }
}
