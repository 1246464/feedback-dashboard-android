package com.example.visualizadorapp.service;

import android.Manifest;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.example.visualizadorapp.RedirecionadorActivity;
import com.example.visualizadorapp.R;
import com.example.visualizadorapp.utils.NotificationHelper;
import com.example.visualizadorapp.utils.DestinoNotificacao;
import com.example.visualizadorapp.utils.PushDeviceRegistration;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Map;

public class MyFirebaseMessagingService extends FirebaseMessagingService {
    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        Map<String, String> data = remoteMessage.getData();
        if (!PushDeviceRegistration.matches(this, data.get("targetUid"), data.get("empresaId"))) return;

        String eventId = data.get("eventId");
        String type = data.get("tipo");
        String title = data.get("titulo");
        String body = data.get("mensagem");
        if (eventId == null || !eventId.matches("[a-f0-9]{64}") || type == null || title == null || body == null) return;
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;

        SharedPreferences prefs = getSharedPreferences("app_prefs", MODE_PRIVATE);
        if (("cardapio".equals(type) && !prefs.getBoolean("notificacoes_cardapio", true))
                || ("reserva".equals(type) && !prefs.getBoolean("notificacoes_reservas", true))) return;
        if (alreadyDelivered(eventId)) return;

        String channel = "cardapio".equals(type) ? NotificationHelper.CHANNEL_ID_DEFAULT
                : NotificationHelper.CHANNEL_ID_PREPARO;
        Intent intent = new Intent(this, RedirecionadorActivity.class)
                .setData(Uri.parse("menugestor://notificacao/" + eventId))
                .putExtra(DestinoNotificacao.EXTRA_TIPO, type)
                .putExtra(DestinoNotificacao.EXTRA_EVENTO, eventId)
                .putExtra(DestinoNotificacao.EXTRA_UID, data.get("targetUid"))
                .putExtra(DestinoNotificacao.EXTRA_EMPRESA, data.get("empresaId"));
        PendingIntent openApp = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE);
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify("menugestor-" + eventId, 0, new NotificationCompat.Builder(this, channel)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .setContentIntent(openApp)
                    .build());
        }
    }

    private boolean alreadyDelivered(String id) {
        SharedPreferences prefs = getSharedPreferences("push_device", MODE_PRIVATE);
        ArrayDeque<String> recent = new ArrayDeque<>(Arrays.asList(prefs.getString("recent", "").split(",")));
        if (recent.contains(id)) return true;
        recent.addLast(id);
        if (recent.size() > 128) recent.removeFirst();
        prefs.edit().putString("recent", String.join(",", recent)).apply();
        return false;
    }

    @Override
    public void onNewToken(@NonNull String token) {
        PushDeviceRegistration.register(this);
    }
}
