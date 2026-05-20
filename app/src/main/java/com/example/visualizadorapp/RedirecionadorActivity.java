package com.example.visualizadorapp;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.visualizadorapp.model.Cargo;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.messaging.FirebaseMessaging;

/**
 * Activity que redireciona o usuário para a tela correta baseado no seu cargo
 */
public class RedirecionadorActivity extends AppCompatActivity {

    private static final int REQUEST_NOTIFICATION_PERMISSION = 101;
    private DatabaseReference database;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mAuth = FirebaseAuth.getInstance();
        database = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/").getReference();

        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        // Solicitar permissão de notificação no Android 13+
        solicitarPermissaoNotificacao();

        carregarCargoERedirecionar(user.getUid());
    }

    /** Solicita POST_NOTIFICATIONS em tempo de execução (obrigatório Android 13+). */
    private void solicitarPermissaoNotificacao() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        REQUEST_NOTIFICATION_PERMISSION);
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATION_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d("FCM", "Permissão de notificação concedida");
            } else {
                Log.w("FCM", "Permissão de notificação negada — notificações não serão exibidas");
            }
        }
    }

    private void carregarCargoERedirecionar(String uid) {
        database.child("usuarios").child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    Toast.makeText(RedirecionadorActivity.this, "Usuário não encontrado", Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(RedirecionadorActivity.this, LoginActivity.class));
                    finish();
                    return;
                }

                String cargoStr = snapshot.child("cargo").getValue(String.class);
                String tipo = snapshot.child("tipo").getValue(String.class);
                String horario = snapshot.child("horario").getValue(String.class);
                String plantao = snapshot.child("plantao").getValue(String.class);

                // Salvar token FCM e inscrever nos tópicos corretos para este usuário
                atualizarTokenETopicos(uid, cargoStr, tipo, horario, plantao);

                // Tratamento de compatibilidade com sistema antigo
                if (cargoStr == null || cargoStr.isEmpty()) {
                    if ("admin".equalsIgnoreCase(tipo)) {
                        startActivity(new Intent(RedirecionadorActivity.this, AdminActivity.class));
                    } else {
                        startActivity(new Intent(RedirecionadorActivity.this, MainActivity.class));
                    }
                    finish();
                    return;
                }

                Cargo cargo = Cargo.fromString(cargoStr);
                redirecionarPorCargo(cargo);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(RedirecionadorActivity.this, "Erro ao carregar dados", Toast.LENGTH_SHORT).show();
                startActivity(new Intent(RedirecionadorActivity.this, LoginActivity.class));
                finish();
            }
        });
    }

    /**
     * Recupera o token FCM atual, salva no perfil do usuário e inscreve nos tópicos
     * relevantes para o cargo, turno e plantão dele.
     */
    private void atualizarTokenETopicos(String uid, String cargo, String tipo, String horario, String plantao) {
        FirebaseMessaging.getInstance().getToken()
            .addOnSuccessListener(token -> {
                // Salvar token no perfil do usuário para envio de notificações diretas
                database.child("usuarios").child(uid).child("fcmToken").setValue(token)
                    .addOnSuccessListener(aVoid -> Log.d("FCM", "Token salvo para uid=" + uid))
                    .addOnFailureListener(e -> Log.e("FCM", "Erro ao salvar token: " + e.getMessage()));

                // Inscrever em tópicos gerais
                subscribeToTopic("todos");
                subscribeToTopic("cardapio");

                // Tópico por cargo
                if (cargo != null && !cargo.isEmpty()) {
                    subscribeToTopic("cargo_" + cargo.toLowerCase());
                }

                // Tópico por tipo (admin, administrador)
                if ("admin".equalsIgnoreCase(tipo) || "administrador".equalsIgnoreCase(tipo)
                        || "GERENTE".equalsIgnoreCase(cargo)) {
                    subscribeToTopic("admin");
                }

                // Tópico por turno (tarde/noite) baseado no horário de trabalho
                String turnoTopico = resolverTurnoTopico(horario);
                subscribeToTopic("turno_" + turnoTopico);

                // Tópico por plantão (A ou B) para trabalhadores 12x36
                if (plantao != null && (plantao.equalsIgnoreCase("A") || plantao.equalsIgnoreCase("B"))) {
                    subscribeToTopic("plantao_" + plantao.toUpperCase());
                }

                // Tópico pessoal do usuário (para notificações exclusivas)
                subscribeToTopic("usuario_" + uid);
            })
            .addOnFailureListener(e -> Log.e("FCM", "Erro ao obter token: " + e.getMessage()));
    }

    /** Mapeia o campo horario do usuário para o tópico de turno correspondente. */
    private String resolverTurnoTopico(String horario) {
        if (horario == null) return "tarde";
        // Horários noturnos: 18:00-06:00 e similares
        if (horario.contains("18") || horario.contains("noite") || horario.contains("NOITE")) {
            return "noite";
        }
        return "tarde";
    }

    private void subscribeToTopic(String topic) {
        FirebaseMessaging.getInstance().subscribeToTopic(topic)
            .addOnSuccessListener(aVoid -> Log.d("FCM", "Inscrito em: " + topic))
            .addOnFailureListener(e -> Log.e("FCM", "Erro ao inscrever em " + topic + ": " + e.getMessage()));
    }

    private void redirecionarPorCargo(Cargo cargo) {
        Intent intent;

        switch (cargo) {
            case GERENTE:
                // Gerente vai para painel administrativo
                intent = new Intent(this, AdminActivity.class);
                break;

            case TECNICA:
                // Técnica tem dashboard específico
                intent = new Intent(this, DashboardTecnicaActivity.class);
                break;

            case LIDER_COZINHA:
                // Líder de cozinha tem dashboard específico
                intent = new Intent(this, DashboardLiderActivity.class);
                break;

            case COZINHEIRO:
            case AUXILIAR:
            case MEIO_OFICIAL_PLANTAO:
            case MEIO_OFICIAL_5X2:
                // Pessoal da cozinha vê tarefas de preparo
                intent = new Intent(this, DashboardCozinhaActivity.class);
                break;

            case ESTOQUISTA:
                // Estoquista tem dashboard de estoque
                intent = new Intent(this, DashboardEstoqueActivity.class);
                break;

            case COPEIRA:
            case COPEIRA_5X2:
            case COPEIRO_NOTURNO:
                // Copeiras/copeiros veem cardápio e reservas
                intent = new Intent(this, DashboardCopeiraActivity.class);
                break;

            case USUARIO_COMUM:
            default:
                // Usuário comum vê cardápio e pode votar/avaliar
                intent = new Intent(this, MainActivity.class);
                break;
        }

        startActivity(intent);
        finish();
    }
}
