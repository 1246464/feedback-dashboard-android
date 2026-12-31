package com.example.visualizadorapp.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PushDeviceRegistration {
    private static final String PREFS = "push_device";
    private PushDeviceRegistration() {}

    public static void register(Context context) {
        Context app = context.getApplicationContext();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        String uid = user.getUid();
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> {
            if (isCurrentUser(uid)) send(app, uid, token);
        });
    }

    public static void unregister(Context context) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        SharedPreferences preferences = prefs(context);
        preferences.edit().remove("uid").remove("empresaId").apply();
        if (user != null) send(context.getApplicationContext(), user.getUid(), null);
    }

    public static boolean matches(Context context, String uid, String empresaId) {
        SharedPreferences preferences = prefs(context);
        return uid != null && empresaId != null && isCurrentUser(uid)
                && uid.equals(preferences.getString("uid", null))
                && empresaId.equals(preferences.getString("empresaId", null));
    }

    private static boolean isCurrentUser(String uid) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && uid.equals(user.getUid());
    }

    private static synchronized void send(Context context, String uid, String token) {
        if (!isCurrentUser(uid)) return;
        SharedPreferences preferences = prefs(context);
        String installation = preferences.getString("installation", null);
        if (installation == null) installation = UUID.randomUUID().toString();
        long sequence = preferences.getLong("sequence", 0) + 1;
        preferences.edit().putString("installation", installation).putLong("sequence", sequence).apply();

        Map<String, Object> input = new HashMap<>();
        input.put("installation", installation);
        input.put("sequence", sequence);
        input.put("token", token);
        FirebaseFunctions.getInstance().getHttpsCallable("registerPushDevice").call(input)
                .addOnSuccessListener(result -> {
                    if (token == null || !isCurrentUser(uid)
                            || sequence != preferences.getLong("sequence", 0)
                            || !(result.getData() instanceof Map)) return;
                    Object empresaId = ((Map<?, ?>) result.getData()).get("empresaId");
                    if (empresaId instanceof String) {
                        preferences.edit().putString("uid", uid).putString("empresaId", (String) empresaId).apply();
                    }
                })
                .addOnFailureListener(error -> Log.w("FCM", "Falha ao sincronizar registro do aparelho."));
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
