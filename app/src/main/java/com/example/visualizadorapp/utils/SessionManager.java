package com.example.visualizadorapp.utils;

import android.content.Context;

import com.example.visualizadorapp.database.AppDatabase;
import com.google.firebase.auth.FirebaseAuth;

public final class SessionManager {
    private SessionManager() {}

    public static void signOut(Context context) {
        PushDeviceRegistration.unregister(context);
        FcmSubscriptionManager.clear(context);
        AppDatabase.closeCurrent();
        FirebaseAuth.getInstance().signOut();
        NotificationHelper.limparTodasNotificacoes(context);
    }
}
