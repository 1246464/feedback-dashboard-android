package com.example.visualizadorapp;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DataSnapshot;


public class LoginActivity extends AppCompatActivity {

    private EditText edtEmail, edtSenha;
    private Button btnLogin, btnCriarConta;
    private FirebaseAuth auth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        auth = FirebaseAuth.getInstance();

        // ✅ VERIFICAR SE JÁ ESTÁ LOGADO
        FirebaseUser usuarioAtual = auth.getCurrentUser();
        if (usuarioAtual != null) {
            // Usuário já logado, ir direto para RedirecionadorActivity
            startActivity(new Intent(this, RedirecionadorActivity.class));
            finish();
            return;
        }

        edtEmail = findViewById(R.id.edtEmail);
        edtSenha = findViewById(R.id.edtSenha);
        btnLogin = findViewById(R.id.btnLogin);
        btnCriarConta = findViewById(R.id.btnCriarConta);
        TextView txtEsqueciSenha = findViewById(R.id.txtEsqueciSenha);
        TextView txtAcessoEmpresa = findViewById(R.id.txtAcessoEmpresa);

        // BOTÃO LOGIN: Apenas entra no sistema
        btnLogin.setOnClickListener(v -> loginUsuario());

        // BOTÃO CRIAR CONTA: Abre a tela de cadastro que criamos
        btnCriarConta.setOnClickListener(v -> {
            Intent intent = new Intent(LoginActivity.this, CadastroMelhoradoActivity.class);
            startActivity(intent);
        });

        // LINK ESQUECI SENHA: Envia email de recuperação
        txtEsqueciSenha.setOnClickListener(v -> recuperarSenha());

        txtAcessoEmpresa.setOnClickListener(v -> solicitarCodigoEmpresa());
    }

    private void loginUsuario() {
        String email = edtEmail.getText().toString().trim();
        String senha = edtSenha.getText().toString().trim();

        if (email.isEmpty() || senha.isEmpty()) {
            Toast.makeText(this, "Preencha todos os campos", Toast.LENGTH_SHORT).show();
            return;
        }

        // Desabilitar botão durante login
        btnLogin.setEnabled(false);
        btnLogin.setText("Entrando...");

        auth.signInWithEmailAndPassword(email, senha).addOnCompleteListener(task -> {
            btnLogin.setEnabled(true);
            btnLogin.setText("Entrar");
            
            if (task.isSuccessful()) {
                String uid = auth.getCurrentUser().getUid();
                // Referência exata ao seu nó de usuários
                DatabaseReference userRef = FirebaseDatabase.getInstance().getReference("usuarios").child(uid);

                userRef.get().addOnSuccessListener(snapshot -> {
                    if (snapshot.exists()) {
                        // Agora usa RedirecionadorActivity para direcionar baseado no cargo
                        Intent intent = new Intent(this, RedirecionadorActivity.class);
                        startActivity(intent);
                        finish();
                    } else {
                        // SE CAIR AQUI: O login deu certo, mas o usuário não foi criado no Database
                        Toast.makeText(this, "Erro: Perfil não encontrado no banco de dados.", Toast.LENGTH_LONG).show();
                    }
                }).addOnFailureListener(e -> {
                    // SE CAIR AQUI: É problema de permissão (Regras) ou internet
                    Toast.makeText(this, "Erro no Banco: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });

            } else {
                Toast.makeText(this, "E-mail ou senha incorretos.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void recuperarSenha() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Recuperar Senha");
        builder.setMessage("Digite seu email para receber o link de recuperação:");

        final EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        input.setHint("Email");
        input.setText(edtEmail.getText().toString()); // Preenche com email já digitado
        builder.setView(input);

        builder.setPositiveButton("Enviar", (dialog, which) -> {
            String email = input.getText().toString().trim();
            if (email.isEmpty()) {
                Toast.makeText(this, "Digite um email válido", Toast.LENGTH_SHORT).show();
                return;
            }

            auth.sendPasswordResetEmail(email)
                .addOnSuccessListener(aVoid -> 
                    Toast.makeText(this, "Email de recuperação enviado! Verifique sua caixa de entrada.", Toast.LENGTH_LONG).show())
                .addOnFailureListener(e -> 
                    Toast.makeText(this, "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show());
        });

        builder.setNegativeButton("Cancelar", null);
        builder.show();
    }

    private void solicitarCodigoEmpresa() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Área da empresa");
        builder.setMessage("Digite o código de ativação para criar uma empresa.");

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        input.setHint("Código de ativação");
        input.setSingleLine(true);
        builder.setView(input);

        builder.setPositiveButton("Validar", null);
        builder.setNegativeButton("Cancelar", null);

        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String codigo = normalizarCodigoAtivacao(input.getText().toString());
            if (codigo.isEmpty()) {
                Toast.makeText(this, "Digite o código de ativação", Toast.LENGTH_SHORT).show();
                return;
            }
            validarCodigoEmpresa(codigo, dialog);
        }));
        dialog.show();
    }

    private void validarCodigoEmpresa(String codigo, AlertDialog dialog) {
        DatabaseReference codigoRef = FirebaseDatabase.getInstance()
                .getReference("codigosAtivacao")
                .child(codigo);

        codigoRef.get().addOnSuccessListener(snapshot -> {
            Boolean ativo = snapshot.child("ativo").getValue(Boolean.class);
            Boolean usado = snapshot.child("usado").getValue(Boolean.class);

            if (!snapshot.exists() || !Boolean.TRUE.equals(ativo) || Boolean.TRUE.equals(usado)) {
                Toast.makeText(this, "Código inválido ou já utilizado", Toast.LENGTH_SHORT).show();
                return;
            }

            dialog.dismiss();
            Intent intent = new Intent(LoginActivity.this, CadastroEmpresaActivity.class);
            intent.putExtra("codigoAtivacao", codigo);
            startActivity(intent);
        }).addOnFailureListener(e ->
                Toast.makeText(this, "Erro ao validar código: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private String normalizarCodigoAtivacao(String codigo) {
        if (codigo == null) return "";
        return codigo.trim().toUpperCase()
                .replaceAll("\\s+", "")
                .replaceAll("[.#$\\[\\]/]", "");
    }
}
