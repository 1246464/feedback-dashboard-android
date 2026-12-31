package com.example.visualizadorapp;

import android.app.Activity;
import android.content.Intent;
import android.util.Log;

import com.example.visualizadorapp.utils.FcmSubscriptionManager;
import com.example.visualizadorapp.utils.NotificationHelper;
import com.example.visualizadorapp.utils.PushDeviceRegistration;
import com.example.visualizadorapp.utils.SessionManager;
import com.google.firebase.auth.FirebaseAuth;

import org.junit.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class SessionManagerTest {
    private static final int LOGIN_FLAGS = Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK;

    @Test
    public void limpaSessaoETarefaAntesDeAbrirLogin() {
        verificarSaida(false);
    }

    @Test
    public void falhaAoDesvincularAparelhoAindaPermiteTrocarConta() {
        verificarSaida(true);
    }

    private void verificarSaida(boolean falhaPush) {
        Activity tela = mock(Activity.class);
        FirebaseAuth auth = mock(FirebaseAuth.class);

        try (MockedStatic<FirebaseAuth> firebase = mockStatic(FirebaseAuth.class);
             MockedStatic<PushDeviceRegistration> push = mockStatic(PushDeviceRegistration.class);
             MockedStatic<FcmSubscriptionManager> topicos = mockStatic(FcmSubscriptionManager.class);
             MockedStatic<NotificationHelper> avisos = mockStatic(NotificationHelper.class);
             MockedStatic<Log> logs = mockStatic(Log.class);
             MockedConstruction<Intent> intents = mockConstruction(Intent.class, (intent, contexto) -> {
                 assertEquals(List.of(tela, LoginActivity.class), contexto.arguments());
                 when(intent.addFlags(LOGIN_FLAGS)).thenReturn(intent);
             })) {
            firebase.when(FirebaseAuth::getInstance).thenReturn(auth);
            if (falhaPush) {
                push.when(() -> PushDeviceRegistration.unregister(tela))
                        .thenThrow(new IllegalStateException("Serviço indisponível"));
            }

            SessionManager.signOutAndOpenLogin(tela);

            push.verify(() -> PushDeviceRegistration.unregister(tela));
            topicos.verify(() -> FcmSubscriptionManager.clear(tela));
            avisos.verify(() -> NotificationHelper.limparTodasNotificacoes(tela));
            assertEquals(1, intents.constructed().size());
            Intent login = intents.constructed().get(0);
            verify(login).addFlags(LOGIN_FLAGS);
            var ordem = inOrder(auth, tela);
            ordem.verify(auth).signOut();
            ordem.verify(tela).startActivity(login);
        }
    }
}
