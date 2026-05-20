package com.example.visualizadorapp.service;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import com.example.visualizadorapp.MainActivity;
import com.example.visualizadorapp.R;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

public class MyFirebaseMessagingService extends FirebaseMessagingService {
    private static final String CHANNEL_ID = "cardapio_notifications";
    private static final String CHANNEL_NAME = "Notificações de Cardápio";
    private static final String CHANNEL_TURNO_ID = "turno_notifications";
    private static final String CHANNEL_TURNO_NAME = "Passagens de Turno";
    private static final int NOTIFICATION_ID = 1;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        if (remoteMessage.getNotification() != null) {
            String title = remoteMessage.getNotification().getTitle();
            String body = remoteMessage.getNotification().getBody();
            sendNotification(title, body, "default", null);
        }

        if (remoteMessage.getData().size() > 0) {
            String tipo = remoteMessage.getData().get("tipo");
            String mensagem = remoteMessage.getData().get("mensagem");
            String titulo = remoteMessage.getData().get("titulo");
            String data = remoteMessage.getData().get("data");

            if (mensagem == null) mensagem = "";

            switch (tipo != null ? tipo : "") {
                case "novo_cardapio":
                    sendNotification("📋 Novo Cardápio Disponível", mensagem, "cardapio", data);
                    break;
                case "novo_cardapio_tarde":
                    sendNotification("📋 Cardápio da Tarde Disponível", mensagem, "cardapio", data);
                    break;
                case "novo_cardapio_noite":
                    sendNotification("🌙 Cardápio da Noite Disponível", mensagem, "cardapio", data);
                    break;
                case "reserva":
                    sendNotification("🍽️ Lembrete de Reserva", mensagem, "reserva", data);
                    break;
                case "mudanca_cardapio":
                    sendNotification("⚠️ " + (titulo != null ? titulo : "Mudança no Cardápio"), mensagem, "mudanca", data);
                    break;
                case "tarefa_pendente":
                    sendNotification("✅ Tarefa Pendente", mensagem, "tarefa", data);
                    break;
                case "ingrediente_faltando":
                    sendNotification("📦 Ingrediente Faltando", mensagem, "ingrediente", data);
                    break;
                case "passagem_turno":
                    sendNotification("💬 Nova Passagem de Turno", mensagem, "turno", data);
                    break;
                case "passagem_turno_tarde":
                    sendNotification("💬 Passagem — Turno Tarde", mensagem, "turno", data);
                    break;
                case "passagem_turno_noite":
                    sendNotification("💬 Passagem — Turno Noite", mensagem, "turno", data);
                    break;
                case "passagem_turno_plantao_A":
                    sendNotification("💬 Passagem — Plantão A", mensagem, "turno", data);
                    break;
                case "passagem_turno_plantao_B":
                    sendNotification("💬 Passagem — Plantão B", mensagem, "turno", data);
                    break;
                default:
                    sendNotification(titulo != null ? titulo : "Notificação", mensagem, "default", data);
                    break;
            }
        }
    }

    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        sendTokenToServer(token);
    }

    private void sendTokenToServer(String token) {
        try {
            FirebaseAuth auth = FirebaseAuth.getInstance();
            if (auth.getCurrentUser() != null) {
                String userId = auth.getCurrentUser().getUid();
                FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/")
                    .getReference()
                    .child("usuarios")
                    .child(userId)
                    .child("fcmToken")
                    .setValue(token)
                    .addOnSuccessListener(aVoid ->
                        Log.d("FCM", "✅ Token FCM atualizado para uid=" + userId))
                    .addOnFailureListener(e ->
                        Log.e("FCM", "❌ Erro ao salvar token: " + e.getMessage()));
            } else {
                Log.d("FCM", "Usuário não autenticado. Token será atualizado no próximo login.");
            }
        } catch (Exception e) {
            Log.e("FCM", "Erro ao enviar token: " + e.getMessage(), e);
        }
    }

    private void sendNotification(String title, String message, String tipo, String data) {
        Intent intent;
        String channelId = CHANNEL_ID;

        switch (tipo) {
            case "cardapio":
                intent = new Intent(this, MainActivity.class);
                intent.putExtra("from_notification", true);
                if (data != null) intent.putExtra("data_cardapio", data);
                break;
            case "mudanca":
            case "tarefa":
                intent = new Intent(this, com.example.visualizadorapp.DashboardPreparoActivity.class);
                if (data != null) intent.putExtra("data_cardapio", data);
                break;
            case "ingrediente":
                intent = new Intent(this, com.example.visualizadorapp.GestaoIngredientesActivity.class);
                break;
            case "turno":
                intent = new Intent(this, com.example.visualizadorapp.PassagemTurnoActivity.class);
                intent.putExtra("from_notification", true);
                if (data != null) intent.putExtra("data_passagem", data);
                channelId = CHANNEL_TURNO_ID;
                break;
            default:
                intent = new Intent(this, MainActivity.class);
                intent.putExtra("from_notification", true);
                break;
        }

        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent pendingIntent = PendingIntent.getActivity(
            this,
            (int) System.currentTimeMillis(),
            intent,
            PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(message));

        NotificationManager notificationManager =
            (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

        if (notificationManager != null) {
            notificationManager.notify((int) System.currentTimeMillis(), builder.build());
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) return;

            NotificationChannel cardapioChannel = new NotificationChannel(
                CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
            cardapioChannel.setDescription("Notificações sobre cardápios e reservas");
            cardapioChannel.enableVibration(true);
            nm.createNotificationChannel(cardapioChannel);

            NotificationChannel turnoChannel = new NotificationChannel(
                CHANNEL_TURNO_ID, CHANNEL_TURNO_NAME, NotificationManager.IMPORTANCE_HIGH);
            turnoChannel.setDescription("Passagens de turno e tarefas de cozinha");
            turnoChannel.enableVibration(true);
            nm.createNotificationChannel(turnoChannel);
        }
    }
}
