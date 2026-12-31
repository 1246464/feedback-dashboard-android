package com.example.visualizadorapp;

import android.content.Intent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.example.visualizadorapp.utils.CaixaNotificacoes;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

final class AtalhosDashboard implements DefaultLifecycleObserver {
    private final AppCompatActivity activity;
    private final View bellContainer;
    private final ImageButton bell;
    private final TextView badge;
    private DatabaseReference profileRef;
    private ValueEventListener profileListener;
    private Query inboxQuery;
    private ValueEventListener inboxListener;
    private String company;

    static void conectar(AppCompatActivity activity) {
        activity.getLifecycle().addObserver(new AtalhosDashboard(activity));
    }

    private AtalhosDashboard(AppCompatActivity activity) {
        this.activity = activity;
        bellContainer = activity.findViewById(R.id.dashboardBellContainer);
        bell = activity.findViewById(R.id.dashboardBell);
        badge = activity.findViewById(R.id.dashboardBellBadge);
        bell.setOnClickListener(view -> activity.startActivity(new Intent(activity, NotificacoesActivity.class)));
        activity.findViewById(R.id.dashboardProfile).setOnClickListener(view -> abrirPerfil(activity));
    }

    static void abrirPerfil(AppCompatActivity activity) {
        activity.startActivity(new Intent(activity, PerfilActivity.class));
    }

    @Override public void onStart(@NonNull LifecycleOwner owner) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        bellContainer.setVisibility(View.GONE);
        if (user == null || !user.isEmailVerified()) return;
        String uid = user.getUid();
        profileRef = FirebaseConstants.getDatabase().getReference("usuarios").child(uid);
        profileListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot profile) {
                if (profileListener != this || !sameSession(uid)) return;
                String next = profile.child("empresaId").getValue(String.class);
                if (next == null || next.isEmpty() || !PermissaoAcesso.permitido(profile,
                        PermissaoAcesso.NOTIFICACOES, profile.child("cargo").getValue(String.class))) {
                    hideBell();
                    return;
                }
                bellContainer.setVisibility(View.VISIBLE);
                if (next.equals(company)) return;
                stopInbox();
                company = next;
                inboxQuery = CaixaNotificacoes.recentes(CaixaNotificacoes.referencia(uid, next));
                inboxListener = new ValueEventListener() {
                    @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (inboxListener != this || !sameSession(uid)) return;
                        int count = 0;
                        for (CaixaNotificacoes.Aviso notice : CaixaNotificacoes.ler(snapshot)) if (!notice.lida) count++;
                        showBadge(count);
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        if (inboxListener == this) showBadge(0);
                    }
                };
                inboxQuery.addValueEventListener(inboxListener);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (profileListener == this) hideBell();
            }
        };
        profileRef.addValueEventListener(profileListener);
    }

    private static boolean sameSession(String uid) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && uid.equals(user.getUid()) && user.isEmailVerified();
    }

    private void showBadge(int count) {
        badge.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        badge.setText(String.valueOf(count));
        bell.setContentDescription(count > 0 ? activity.getResources()
                .getQuantityString(R.plurals.notificacoes_nao_lidas, count, count) : activity.getString(R.string.notificacoes_titulo));
    }

    private void hideBell() {
        stopInbox();
        bellContainer.setVisibility(View.GONE);
    }

    private void stopInbox() {
        if (inboxListener != null) inboxQuery.removeEventListener(inboxListener);
        inboxListener = null;
        inboxQuery = null;
        company = null;
        showBadge(0);
    }

    @Override public void onStop(@NonNull LifecycleOwner owner) {
        if (profileListener != null) profileRef.removeEventListener(profileListener);
        profileListener = null;
        profileRef = null;
        hideBell();
    }
}
