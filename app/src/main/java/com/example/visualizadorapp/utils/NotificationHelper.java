package com.example.visualizadorapp.utils;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.example.visualizadorapp.DashboardPreparoActivity;
import com.example.visualizadorapp.GestaoIngredientesActivity;
import com.example.visualizadorapp.MainActivity;
import com.example.visualizadorapp.CardapioDiaActivity;
import com.example.visualizadorapp.PassagemTurnoActivity;
import com.example.visualizadorapp.R;
import com.example.visualizadorapp.SolicitacoesRefeicaoActivity;
import com.google.firebase.auth.FirebaseAuth;

/**
 * Gerencia avisos locais no aparelho atual. Notificações para outros aparelhos
 * dependem do serviço de envio FCM executado no servidor.
 */
public class NotificationHelper {

    public static final String CHANNEL_ID_DEFAULT  = "cardapio_notifications";
    public static final String CHANNEL_ID_PREPARO  = "preparo_notifications";
    public static final String CHANNEL_ID_URGENTE  = "urgente_notifications";

    private static final String CHANNEL_NAME_DEFAULT = "Notificações de Cardápio";
    private static final String CHANNEL_NAME_PREPARO = "Notificações de Pré-Preparo";
    private static final String CHANNEL_NAME_URGENTE = "Notificações Urgentes";

    /** Cria os canais de notificação necessários (deve ser chamado na inicialização do app). */
    public static void createNotificationChannels(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            NotificationChannel def = new NotificationChannel(
                CHANNEL_ID_DEFAULT, CHANNEL_NAME_DEFAULT, NotificationManager.IMPORTANCE_DEFAULT);
            def.setDescription("Notificações sobre cardápios e reservas");
            def.enableVibration(true);
            nm.createNotificationChannel(def);

            NotificationChannel preparo = new NotificationChannel(
                CHANNEL_ID_PREPARO, CHANNEL_NAME_PREPARO, NotificationManager.IMPORTANCE_HIGH);
            preparo.setDescription("Notificações sobre tarefas e ingredientes");
            preparo.enableVibration(true);
            nm.createNotificationChannel(preparo);

            NotificationChannel urgente = new NotificationChannel(
                CHANNEL_ID_URGENTE, CHANNEL_NAME_URGENTE, NotificationManager.IMPORTANCE_HIGH);
            urgente.setDescription("Notificações urgentes que requerem atenção imediata");
            urgente.enableVibration(true);
            nm.createNotificationChannel(urgente);
        }
    }

    /** Notifica mudança no cardápio. */
    public static void notificarMudancaCardapio(Context context, String mensagem) {
        enviarNotificacao(context, "⚠️ Mudança no Cardápio", mensagem,
            new Intent(context, DashboardPreparoActivity.class),
            CHANNEL_ID_URGENTE, NotificationCompat.PRIORITY_HIGH);
    }

    /** Notifica tarefa pendente. */
    public static void notificarTarefaPendente(Context context, String descricaoTarefa) {
        enviarNotificacao(context, "✅ Tarefa Pendente", descricaoTarefa,
            new Intent(context, DashboardPreparoActivity.class),
            CHANNEL_ID_PREPARO, NotificationCompat.PRIORITY_DEFAULT);
    }

    /** Notifica ingrediente faltando. */
    public static void notificarIngredienteFaltando(Context context, String nomeIngrediente) {
        enviarNotificacao(context, "📦 Ingrediente Faltando",
            "Atenção: " + nomeIngrediente + " está faltando!",
            new Intent(context, GestaoIngredientesActivity.class),
            CHANNEL_ID_URGENTE, NotificationCompat.PRIORITY_HIGH);
    }

    /** Notifica nova passagem de turno. */
    public static void notificarPassagemTurno(Context context, String turno, String mensagem) {
        Intent intent = new Intent(context, PassagemTurnoActivity.class);
        intent.putExtra("from_notification", true);
        enviarNotificacao(context, "💬 Passagem de Turno - " + turno, mensagem,
            intent, CHANNEL_ID_PREPARO, NotificationCompat.PRIORITY_HIGH);
    }

    /** Notifica tarefas urgentes. */
    public static void notificarTarefasUrgentes(Context context, int numTarefas) {
        enviarNotificacao(context, "🚨 Tarefas Urgentes",
            "Você tem " + numTarefas + " tarefa(s) urgente(s) pendente(s)!",
            new Intent(context, DashboardPreparoActivity.class),
            CHANNEL_ID_URGENTE, NotificationCompat.PRIORITY_MAX);
    }

    /** Notifica tarefas geradas automaticamente. */
    public static void notificarTarefasGeradas(Context context, String titulo, String mensagem) {
        enviarNotificacao(context, titulo, mensagem,
            new Intent(context, DashboardPreparoActivity.class),
            CHANNEL_ID_PREPARO, NotificationCompat.PRIORITY_DEFAULT);
    }

    /** Notifica nova reserva (para cozinheiro/copeiro). */
    public static void notificarNovaReserva(Context context, String nomeUsuario, String turno, String prato) {
        if (!context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                .getBoolean("notificacoes_reservas", true)) return;
        enviarNotificacao(context, "🍽️ Nova Reserva - " + turno,
            nomeUsuario + " reservou: " + prato,
            new Intent(context, MainActivity.class),
            CHANNEL_ID_PREPARO, NotificationCompat.PRIORITY_HIGH);
    }

    /** Notifica novo cardápio publicado (para todos os funcionários). */
    public static void notificarNovoCardapio(Context context, String mensagem) {
        Intent intent = new Intent(context, CardapioDiaActivity.class);
        enviarNotificacao(context, "📋 Novo Cardápio Disponível", mensagem,
            intent, CHANNEL_ID_DEFAULT, NotificationCompat.PRIORITY_DEFAULT);
    }

    /** Alerta a equipe do plantão sem incluir nome, leito ou dieta na notificação. */
    public static void notificarSolicitacaoRefeicao(Context context, String titulo, String mensagem) {
        enviarNotificacao(context, titulo, mensagem,
                new Intent(context, SolicitacoesRefeicaoActivity.class),
                CHANNEL_ID_URGENTE, NotificationCompat.PRIORITY_HIGH);
    }

    /** Envia notificação genérica com PendingIntent para a Activity alvo. */
    public static void enviarNotificacao(Context context, String titulo, String mensagem,
                                          Intent intent, String channelId, int prioridade) {
        if (context == null || FirebaseAuth.getInstance().getCurrentUser() == null) return;
        if (intent == null) intent = new Intent(context, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);

        PendingIntent pendingIntent = PendingIntent.getActivity(context,
            (int) System.currentTimeMillis(), intent,
            PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(titulo)
            .setContentText(mensagem)
            .setAutoCancel(true)
            .setPriority(prioridade)
            .setContentIntent(pendingIntent)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(mensagem));

        NotificationManager nm = (NotificationManager)
            context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify((int) System.currentTimeMillis(), builder.build());
    }

    /** Limpa todas as notificações ativas. */
    public static void limparTodasNotificacoes(Context context) {
        NotificationManager nm = (NotificationManager)
            context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancelAll();
    }
}
