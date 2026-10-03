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

    public static synchronized void replaceTopics(Context context, Set<String> requestedTopics) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> previous = new HashSet<>(preferences.getStringSet(KEY_TOPICS, Collections.emptySet()));
        Set<String> next = new HashSet<>();
        for (String topic : requestedTopics == null ? Collections.<String>emptySet() : requestedTopics) {
            if (topic != null && !topic.trim().isEmpty()) next.add(topic.trim());
        }

        FirebaseMessaging messaging = FirebaseMessaging.getInstance();
        for (String topic : previous) {
            if (!next.contains(topic)) {
                messaging.unsubscribeFromTopic(topic)
                        .addOnFailureListener(error -> Log.w("FcmTopics", "Falha ao remover tópico " + topic, error));
            }
        }
        for (String topic : next) {
            if (!previous.contains(topic)) {
                messaging.subscribeToTopic(topic)
                        .addOnFailureListener(error -> Log.w("FcmTopics", "Falha ao adicionar tópico " + topic, error));
            }
        }
        preferences.edit().putStringSet(KEY_TOPICS, new HashSet<>(next)).apply();
    }

    public static void clear(Context context) {
        replaceTopics(context, Collections.emptySet());
    }
}
