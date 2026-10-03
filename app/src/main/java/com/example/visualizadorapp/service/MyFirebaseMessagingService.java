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
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class MyFirebaseMessagingService extends FirebaseMessagingService {
    private static final String CHANNEL_ID_ALERTA = "alerta_geral";
    private static final String CHANNEL_ID_COZINHA = "cozinha_operacional";

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        Map<String, String> data = remoteMessage.getData();
        if (data.isEmpty()) return;

        String targetTurno = data.get("targetTurno"); // Opcional: MANHA, NOITE, 5X2
        String targetCargo = data.get("targetCargo"); // Opcional: COZINHA, ADMIN
        String urgencia = data.get("urgencia"); // ALTA, NORMAL

        // BUSCA DADOS LOCAIS DO USUÁRIO PARA FILTRAR
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null) return;

        // SE NÃO FOR URGENTE, SÓ EXIBE SE O CONTEXTO BATER
        if (!"ALTA".equals(urgencia)) {
            // Aqui poderíamos checar SharedPreferences se o usuário quer ser incomodado fora do turno
            // Por enquanto, vamos focar no direcionamento por tipo
        }

        processarNotificacao(data);
    }

    private void processarNotificacao(Map<String, String> data) {
        String tipo = data.get("tipo");
        String titulo = data.get("titulo");
        String mensagem = data.get("mensagem");

        if (tipo == null) return;

        switch (tipo) {
            case "reserva":
                sendNotification("🍽️ Nova Reserva", mensagem, "cozinha");
                break;
            case "mudanca_cardapio":
                sendNotification("⚠️ Mudança Urgente", mensagem, "alerta");
                break;
            case "ingrediente_faltando":
                sendNotification("📦 Estoque Baixo", mensagem, "cozinha");
                break;
            default:
                sendNotification(titulo != null ? titulo : "Notificação", mensagem, "alerta");
                break;
        }
    }

    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        String uid = user.getUid();
        DatabaseReference root = FirebaseDatabase.getInstance(FirebaseConstants.DATABASE_URL).getReference();
        root.child(FirebaseConstants.NODE_USUARIOS)
                .child(uid)
                .child(FirebaseConstants.FIELD_FCM_TOKEN)
                .setValue(token);
        root.child(FirebaseConstants.NODE_USUARIOS)
                .child(uid)
                .child(FirebaseConstants.FIELD_EMPRESA_ID)
                .get()
                .addOnSuccessListener(snapshot -> {
                    String empresaId = snapshot.getValue(String.class);
                    if (empresaId == null || empresaId.trim().isEmpty()) return;
                    root.child(FirebaseConstants.NODE_EMPRESAS)
                            .child(empresaId.trim())
                            .child(FirebaseConstants.NODE_USUARIOS)
                            .child(uid)
                            .child(FirebaseConstants.FIELD_FCM_TOKEN)
                            .setValue(token);
                });
    }

    private void sendNotification(String title, String message, String channelType) {
        String channelId = "cozinha".equals(channelType) ? CHANNEL_ID_COZINHA : CHANNEL_ID_ALERTA;
        
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        
        PendingIntent pendingIntent = PendingIntent.getActivity(this, (int)System.currentTimeMillis(), 
                intent, PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent);

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(channelId, 
                        channelId.equals(CHANNEL_ID_COZINHA) ? "Cozinha" : "Alertas", 
                        NotificationManager.IMPORTANCE_HIGH);
                nm.createNotificationChannel(channel);
            }
            nm.notify((int) System.currentTimeMillis(), builder.build());
        }
    }
}
