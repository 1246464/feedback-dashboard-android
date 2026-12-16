package com.example.visualizadorapp.utils;

import android.app.Activity;
import android.content.Intent;
import android.util.Log;

import com.example.visualizadorapp.LoginActivity;
import com.google.firebase.auth.FirebaseAuth;

public final class SessionManager {
    private SessionManager() {}

    public static void signOutAndOpenLogin(Activity activity) {
        // O pedido de desvinculação ainda usa a conta autenticada.
        try {
            PushDeviceRegistration.unregister(activity);
        } catch (RuntimeException error) {
            Log.w("SessionManager", "Falha ao desvincular o aparelho.", error);
        }

        FirebaseAuth.getInstance().signOut();
        try {
            NotificationHelper.limparTodasNotificacoes(activity);
            FcmSubscriptionManager.clear(activity);
        } catch (RuntimeException error) {
            Log.w("SessionManager", "Falha ao limpar os avisos da sessão.", error);
        }

        Intent login = new Intent(activity, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(login);
    }
}
