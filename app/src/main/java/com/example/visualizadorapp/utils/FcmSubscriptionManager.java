package com.example.visualizadorapp.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.google.firebase.messaging.FirebaseMessaging;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class FcmSubscriptionManager {
    private static final String PREFS = "fcm_subscription_state";
    private static final String KEY_TOPICS = "topics";

    private FcmSubscriptionManager() {}

    public static void clear(Context context) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> previous = new HashSet<>(preferences.getStringSet(KEY_TOPICS, Collections.emptySet()));
        for (String topic : previous) {
            FirebaseMessaging.getInstance().unsubscribeFromTopic(topic)
                    .addOnSuccessListener(unused -> forgetTopic(preferences, topic))
                    .addOnFailureListener(error -> Log.w("FcmTopics", "Falha ao remover tópico antigo."));
        }
    }

    private static synchronized void forgetTopic(SharedPreferences preferences, String topic) {
        Set<String> remaining = new HashSet<>(preferences.getStringSet(KEY_TOPICS, Collections.emptySet()));
        remaining.remove(topic);
        preferences.edit().putStringSet(KEY_TOPICS, remaining).apply();
    }
}
