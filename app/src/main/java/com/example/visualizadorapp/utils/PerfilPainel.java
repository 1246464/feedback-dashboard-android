package com.example.visualizadorapp.utils;

import android.app.Activity;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.example.visualizadorapp.AdminActivity;
import com.example.visualizadorapp.DashboardClinicoActivity;
import com.example.visualizadorapp.DashboardCopeiraActivity;
import com.example.visualizadorapp.DashboardCozinhaActivity;
import com.example.visualizadorapp.DashboardEstoqueActivity;
import com.example.visualizadorapp.DashboardLiderActivity;
import com.example.visualizadorapp.DashboardTecnicaActivity;
import com.example.visualizadorapp.MainActivity;
import com.example.visualizadorapp.RedirecionadorActivity;
import com.example.visualizadorapp.model.Cargo;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.util.function.Consumer;

public final class PerfilPainel {
    private PerfilPainel() {}

    public static Class<? extends Activity> tela(DataSnapshot perfil) {
        String cargoRaw = perfil.child("cargo").getValue(String.class);
        String tipo = perfil.child("tipo").getValue(String.class);
        Cargo cargo = Cargo.fromString(cargoRaw);
        if ("admin".equalsIgnoreCase(tipo)) return AdminActivity.class;
        if (Boolean.FALSE.equals(perfil.child("funcionario").getValue(Boolean.class))
                || "COMUM".equalsIgnoreCase(perfil.child("perfil").getValue(String.class))
                || "COMUM".equalsIgnoreCase(perfil.child("papel").getValue(String.class))) return MainActivity.class;
        if (cargo.isAdmin()) return AdminActivity.class;
        if (cargo == Cargo.TECNICA) return DashboardTecnicaActivity.class;
        if (cargo.isLider()) return DashboardLiderActivity.class;
        if (cargo == Cargo.ESTOQUISTA) return DashboardEstoqueActivity.class;
        if ("SERVICO".equals(cargo.getCategoria())) return DashboardCopeiraActivity.class;
        if (cargo.isCozinha()) return DashboardCozinhaActivity.class;

        String cargoNormalizado = FiltroVisibilidadeCardapio.normalizarTopico(cargoRaw == null ? "" : cargoRaw.trim());
        if ("medico".equals(cargoNormalizado) || "doutor".equals(cargoNormalizado)) return DashboardClinicoActivity.class;
        return MainActivity.class;
    }

    public static boolean ativo(DataSnapshot perfil) {
        return Boolean.TRUE.equals(perfil.child("ativo").getValue())
                && !Boolean.TRUE.equals(perfil.child("excluido").getValue());
    }

    public static void redirecionar(AppCompatActivity activity) {
        activity.startActivity(new Intent(activity, RedirecionadorActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    public static void observar(AppCompatActivity activity, Consumer<DataSnapshot> aplicar, Runnable limpar) {
        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            private DatabaseReference referencia;
            private ValueEventListener listener;

            @Override public void onStart(@NonNull LifecycleOwner owner) {
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                if (user == null) {
                    SessionManager.signOutAndOpenLogin(activity);
                    return;
                }
                String uid = user.getUid();
                referencia = FirebaseConstants.usuariosRef().child(uid);
                listener = new ValueEventListener() {
                    @Override public void onDataChange(@NonNull DataSnapshot perfil) {
                        FirebaseUser atual = FirebaseAuth.getInstance().getCurrentUser();
                        if (listener != this || atual == null || !uid.equals(atual.getUid()) || activity.isFinishing()) return;
                        if (!ativo(perfil)) {
                            limpar.run();
                            android.widget.Toast.makeText(activity, "Conta sem acesso ao sistema.", android.widget.Toast.LENGTH_LONG).show();
                            SessionManager.signOutAndOpenLogin(activity);
                            return;
                        }
                        aplicar.accept(perfil);
                    }

                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        if (listener == this) limpar.run();
                    }
                };
                referencia.addValueEventListener(listener);
            }

            @Override public void onStop(@NonNull LifecycleOwner owner) {
                if (referencia != null && listener != null) referencia.removeEventListener(listener);
                listener = null;
                referencia = null;
            }
        });
    }
}
