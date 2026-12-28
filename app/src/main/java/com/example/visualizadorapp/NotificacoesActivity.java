package com.example.visualizadorapp;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.example.visualizadorapp.utils.CaixaNotificacoes;
import com.example.visualizadorapp.utils.DestinoNotificacao;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.text.DateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

public class NotificacoesActivity extends PainelContaActivity {
    private DatabaseReference inbox;
    private Query query;
    private ValueEventListener listener;
    private DataSnapshot currentProfile;
    private String accountId, company;
    private final DateFormat dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);

    @Override protected int titleResource() {
        return R.string.notificacoes_titulo;
    }

    @Override protected void onProfile(String uid, DataSnapshot profile) {
        String nextCompany = profile.child("empresaId").getValue(String.class);
        if (nextCompany == null || nextCompany.isEmpty() || !PermissaoAcesso.permitido(profile,
                PermissaoAcesso.NOTIFICACOES, profile.child("cargo").getValue(String.class))) {
            onProfileUnavailable();
            return;
        }
        if (uid.equals(accountId) && nextCompany.equals(company)) {
            currentProfile = profile;
            return;
        }
        stopInbox();
        currentProfile = profile;
        accountId = uid;
        company = nextCompany;
        showStatus(R.string.conta_carregando);
        inbox = CaixaNotificacoes.referencia(uid, company);
        query = CaixaNotificacoes.recentes(inbox);
        listener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (listener != this || !sameAccount(uid)) return;
                renderInbox(snapshot);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (listener == this) {
                    stopInbox();
                    showStatus(R.string.notificacoes_indisponivel);
                }
            }
        };
        query.addValueEventListener(listener);
    }

    @Override protected void onProfileUnavailable() {
        stopInbox();
        showStatus(R.string.notificacoes_sem_acesso);
    }

    private void renderInbox(DataSnapshot snapshot) {
        content.removeAllViews();
        status.setVisibility(View.GONE);
        Map<String, Object> unread = new LinkedHashMap<>();
        for (CaixaNotificacoes.Aviso aviso : CaixaNotificacoes.ler(snapshot)) {
            if (!aviso.lida) unread.put(aviso.id + "/lida", true);
            View row = addNotice(aviso);
            row.setOnClickListener(view -> openNotice(aviso));
        }

        if (content.getChildCount() == 0) {
            showStatus(R.string.notificacoes_vazio);
        } else if (!unread.isEmpty()) {
            Button markAll = new Button(this);
            markAll.setText(R.string.notificacoes_ler_todas);
            markAll.setAllCaps(false);
            markAll.setOnClickListener(view -> {
                if (inbox != null && sameAccount(accountId)) {
                    inbox.updateChildren(unread).addOnFailureListener(error -> reportReadFailure());
                }
            });
            content.addView(markAll, 0);
        }
    }

    private View addNotice(CaixaNotificacoes.Aviso aviso) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundResource(R.drawable.manager_card_pressed);
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        row.setFocusable(true);

        TextView title = new TextView(this);
        title.setText(aviso.titulo);
        title.setTextColor(Color.rgb(25, 43, 64));
        title.setTextSize(16);
        if (!aviso.lida) title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        row.addView(title);

        TextView message = new TextView(this);
        message.setText(aviso.mensagem);
        message.setTextColor(Color.rgb(44, 57, 71));
        message.setTextSize(14);
        row.addView(message);

        TextView details = new TextView(this);
        String date = dateFormat.format(new Date(aviso.criadaEm));
        details.setText(aviso.lida ? date : getString(R.string.notificacoes_nova) + " · " + date);
        details.setTextColor(Color.rgb(81, 96, 113));
        details.setTextSize(12);
        details.setPadding(0, dp(6), 0, 0);
        row.addView(details);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        content.addView(row, params);
        return row;
    }

    private void openNotice(CaixaNotificacoes.Aviso aviso) {
        if (inbox == null || !sameAccount(accountId)) return;
        Class<? extends Activity> destination = DestinoNotificacao.resolver(aviso.tipo, accountId, company, accountId, currentProfile);
        if (!aviso.lida) inbox.child(aviso.id).child("lida").setValue(true)
                .addOnFailureListener(error -> reportReadFailure());
        if (destination != null) open(destination);
    }

    private void reportReadFailure() {
        Toast.makeText(this, R.string.notificacoes_erro_leitura, Toast.LENGTH_SHORT).show();
    }

    private void stopInbox() {
        if (listener != null) query.removeEventListener(listener);
        listener = null;
        query = null;
        inbox = null;
        company = null;
        accountId = null;
        currentProfile = null;
    }

    @Override protected void onStop() {
        stopInbox();
        super.onStop();
    }
}
