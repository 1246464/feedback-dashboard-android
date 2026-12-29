package com.example.visualizadorapp;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.PacoteEmpresa;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

abstract class PainelContaActivity extends AppCompatActivity {
    private PacoteEmpresa packageAccess;
    private DatabaseReference profileRef;
    private ValueEventListener profileListener;
    protected LinearLayout content;
    protected TextView status;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_painel_conta);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(false);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightNavigationBars(false);
        View shell = findViewById(R.id.accountShell);
        ViewCompat.setOnApplyWindowInsetsListener(shell, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left + dp(16), bars.top + dp(12), bars.right + dp(16), bars.bottom);
            return windowInsets;
        });
        content = findViewById(R.id.accountContent);
        status = findViewById(R.id.accountStatus);
        ((TextView) findViewById(R.id.accountTitle)).setText(titleResource());
        findViewById(R.id.accountBack).setOnClickListener(view -> finish());
    }

    protected abstract int titleResource();
    protected abstract void onProfile(String uid, DataSnapshot profile);

    @Override protected void onStart() {
        super.onStart();
        showStatus(R.string.conta_carregando);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || !user.isEmailVerified()) {
            showStatus(R.string.conta_sem_acesso);
            return;
        }
        String uid = user.getUid();
        profileRef = FirebaseConstants.getDatabase().getReference("usuarios").child(uid);
        profileListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot profile) {
                if (profileListener != this || !sameAccount(uid)) return;
                if (!Boolean.TRUE.equals(profile.child("ativo").getValue())
                        || Boolean.TRUE.equals(profile.child("excluido").getValue())) {
                    if (packageAccess != null) packageAccess.close();
                    onProfileUnavailable();
                    return;
                }
                if (!(PainelContaActivity.this instanceof PerfilActivity)) {
                    onProfile(uid, profile);
                    return;
                }
                if (packageAccess == null) packageAccess = new PacoteEmpresa();
                packageAccess.observe(profile, () -> {
                    if (profileListener == this && sameAccount(uid)) onProfile(uid, profile);
                });
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (profileListener != this) return;
                if (packageAccess != null) packageAccess.close();
                onProfileUnavailable();
            }
        };
        profileRef.addValueEventListener(profileListener);
    }

    protected void onProfileUnavailable() {
        showStatus(R.string.conta_sem_acesso);
    }

    protected static boolean sameAccount(String uid) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && uid.equals(user.getUid()) && user.isEmailVerified();
    }

    protected void showStatus(int message) {
        content.removeAllViews();
        status.setText(message);
        status.setVisibility(View.VISIBLE);
    }

    protected int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    protected void open(Class<?> destination) {
        startActivity(new Intent(this, destination));
    }

    @Override protected void onStop() {
        if (profileListener != null) profileRef.removeEventListener(profileListener);
        profileListener = null;
        profileRef = null;
        if (packageAccess != null) packageAccess.close();
        content.removeAllViews();
        super.onStop();
    }
}
