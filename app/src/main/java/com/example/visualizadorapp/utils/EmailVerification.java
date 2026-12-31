package com.example.visualizadorapp.utils;

import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import java.util.function.Consumer;

public final class EmailVerification {
    private EmailVerification() {}

    public static void register(AppCompatActivity activity, String email, String password,
                                Consumer<FirebaseUser> onVerified, Runnable resetForm) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        auth.createUserWithEmailAndPassword(email, password).addOnCompleteListener(activity, task -> {
            if (task.isSuccessful() && task.getResult().getUser() != null) {
                require(activity, task.getResult().getUser(), true, onVerified, resetForm);
            } else if (task.getException() instanceof FirebaseAuthUserCollisionException) {
                auth.signInWithEmailAndPassword(email, password).addOnCompleteListener(activity, login -> {
                    if (login.isSuccessful() && login.getResult().getUser() != null) {
                        require(activity, login.getResult().getUser(), false, onVerified, resetForm);
                    } else {
                        message(activity, "Este e-mail já existe. Confira a senha ou recupere seu acesso.");
                        resetForm.run();
                    }
                });
            } else {
                message(activity, "Não foi possível criar a conta. Confira os dados e tente novamente.");
                resetForm.run();
            }
        });
    }

    public static void require(AppCompatActivity activity, FirebaseUser user, boolean sendNow,
                               Consumer<FirebaseUser> onVerified, Runnable onCancel) {
        if (user.isEmailVerified()) {
            onVerified.accept(user);
            return;
        }

        String instruction = "Abra o link enviado para " + user.getEmail()
                + ". Depois, toque em Já confirmei.";
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Confirme seu e-mail")
                .setMessage(instruction)
                .setPositiveButton("Já confirmei", null)
                .setNeutralButton("Enviar link", null)
                .setNegativeButton("Voltar", (ignored, button) -> onCancel.run())
                .setOnCancelListener(ignored -> onCancel.run())
                .create();
        dialog.setOnShowListener(ignored -> {
            Runnable send = () -> {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
                user.sendEmailVerification().addOnCompleteListener(activity, task -> {
                    if (!dialog.isShowing()) return;
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);
                    dialog.setMessage(task.isSuccessful() ? instruction
                            : "Não foi possível enviar o link agora. Aguarde e tente novamente.");
                });
            };
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> send.run());
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                view.setEnabled(false);
                user.reload().continueWithTask(task -> {
                    FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
                    if (!task.isSuccessful() || current == null || !current.getUid().equals(user.getUid())
                            || !current.isEmailVerified()) return com.google.android.gms.tasks.Tasks.forResult(false);
                    return current.getIdToken(true).continueWith(refresh -> refresh.isSuccessful());
                }).addOnCompleteListener(activity, check -> {
                    if (!dialog.isShowing()) return;
                    view.setEnabled(true);
                    FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
                    if (check.isSuccessful() && Boolean.TRUE.equals(check.getResult())
                            && current != null && current.getUid().equals(user.getUid())) {
                        dialog.dismiss();
                        onVerified.accept(current);
                    } else {
                        dialog.setMessage("A confirmação ainda não está disponível. Abra o link e tente novamente.");
                    }
                });
            });
            if (sendNow) send.run();
        });
        dialog.show();
    }

    private static void message(AppCompatActivity activity, String text) {
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show();
    }
}
