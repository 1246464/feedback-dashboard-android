package com.example.visualizadorapp;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.model.Cargo;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.SessionManager;
import com.example.visualizadorapp.utils.PacoteEmpresa;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

/** Keeps an open dashboard aligned with the account's current profile. */
abstract class ProfileDashboardActivity extends AppCompatActivity {

    private static final String EXTRA_DASHBOARD = "menugestor.home_dashboard";
    private DatabaseReference profileRef;
    private PacoteEmpresa packageAccess;
    private ValueEventListener profileListener;

    static Intent dashboardIntent(Context context, Class<? extends Activity> destination) {
        return new Intent(context, destination).putExtra(EXTRA_DASHBOARD, true);
    }

    static Class<? extends Activity> dashboardFor(DataSnapshot profile) {
        return dashboardFor(profile.child("cargo").getValue(String.class),
                profile.child("tipo").getValue(String.class), profile.child("perfil").getValue(String.class),
                profile.child("papel").getValue(String.class), profile.child("funcionario").getValue(Boolean.class));
    }

    static Class<? extends Activity> dashboardFor(String role, String type, String profile,
                                                   String job, Boolean employee) {
        if ("admin".equalsIgnoreCase(type)) return AdminActivity.class;
        if ("COMUM".equalsIgnoreCase(profile) || "COMUM".equalsIgnoreCase(job)
                || Boolean.FALSE.equals(employee)) return MainActivity.class;
        Cargo cargo = Cargo.fromString(role);
        if (cargo.isAdmin()) return AdminActivity.class;
        if (cargo == Cargo.TECNICA) return DashboardTecnicaActivity.class;
        if (cargo.isLider()) return DashboardLiderActivity.class;
        if (cargo == Cargo.ESTOQUISTA) return DashboardEstoqueActivity.class;
        if ("SERVICO".equals(cargo.getCategoria())) return DashboardCopeiraActivity.class;
        if (cargo.isCozinha()) return DashboardCozinhaActivity.class;
        return MainActivity.class;
    }

    @Override protected void onStart() {
        super.onStart();
        // MainActivity also serves the menu opened from another dashboard.
        if (this instanceof MainActivity && !getIntent().getBooleanExtra(EXTRA_DASHBOARD, false)) return;
        if (isFinishing()) return;
        View content = findViewById(android.R.id.content);
        content.setVisibility(View.INVISIBLE);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            SessionManager.signOutAndOpenLogin(this);
            return;
        }
        String uid = user.getUid();
        profileRef = FirebaseConstants.getDatabase().getReference()
                .child(FirebaseConstants.NODE_USUARIOS).child(uid);
        profileListener = new ValueEventListener() {
            private boolean currentSession() {
                FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
                return profileListener == this && !isFinishing() && !isDestroyed()
                        && current != null && uid.equals(current.getUid());
            }

            @Override public void onDataChange(@NonNull DataSnapshot profile) {
                if (!currentSession()) return;
                if (!profile.exists() || Boolean.FALSE.equals(profile.child("ativo").getValue())
                        || Boolean.TRUE.equals(profile.child("excluido").getValue())) {
                    endAccess("Conta sem acesso ao sistema.");
                    return;
                }
                Class<? extends Activity> dashboard = dashboardFor(profile);
                if (!dashboard.equals(ProfileDashboardActivity.this.getClass())) {
                    content.setVisibility(View.INVISIBLE);
                    stopProfileUpdates();
                    startActivity(dashboardIntent(ProfileDashboardActivity.this, dashboard)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    return;
                }
                if (packageAccess == null) packageAccess = new PacoteEmpresa();
                packageAccess.observe(profile, () -> {
                    if (!currentSession()) return;
                    onDashboardProfile(profile);
                    content.setVisibility(View.VISIBLE);
                });
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (currentSession()) endAccess("Não foi possível validar o perfil.");
            }
        };
        profileRef.addValueEventListener(profileListener);
    }

    protected void onDashboardProfile(DataSnapshot profile) {}

    private void endAccess(String message) {
        stopProfileUpdates();
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        SessionManager.signOutAndOpenLogin(this);
    }

    private void stopProfileUpdates() {
        if (profileListener != null) profileRef.removeEventListener(profileListener);
        profileListener = null;
        if (packageAccess != null) packageAccess.close();
    }

    @Override protected void onStop() {
        stopProfileUpdates();
        super.onStop();
    }
}
