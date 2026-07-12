package com.example.visualizadorapp;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class CadastroEmpresaActivity extends AppCompatActivity {

    private EditText edtNomeEmpresa, edtCnpjEmpresa, edtTelefoneEmpresa;
    private EditText edtNomeGestor, edtEmailGestor, edtSenhaGestor, edtConfirmaSenhaGestor;
    private TextView txtCodigoEmpresa;
    private Button btnCriarEmpresa;

    private FirebaseAuth auth;
    private DatabaseReference database;
    private String codigoAtivacao;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cadastro_empresa);

        auth = FirebaseAuth.getInstance();
        database = FirebaseDatabase.getInstance().getReference();
        codigoAtivacao = getIntent().getStringExtra("codigoAtivacao");

        bindViews();
        txtCodigoEmpresa.setText("Código validado: " + codigoAtivacao);
        btnCriarEmpresa.setOnClickListener(v -> validarECriarEmpresa());
    }

    private void bindViews() {
        edtNomeEmpresa = findViewById(R.id.edtNomeEmpresa);
        edtCnpjEmpresa = findViewById(R.id.edtCnpjEmpresa);
        edtTelefoneEmpresa = findViewById(R.id.edtTelefoneEmpresa);
        edtNomeGestor = findViewById(R.id.edtNomeGestor);
        edtEmailGestor = findViewById(R.id.edtEmailGestor);
        edtSenhaGestor = findViewById(R.id.edtSenhaGestor);
        edtConfirmaSenhaGestor = findViewById(R.id.edtConfirmaSenhaGestor);
        txtCodigoEmpresa = findViewById(R.id.txtCodigoEmpresa);
        btnCriarEmpresa = findViewById(R.id.btnCriarEmpresa);
    }

    private void validarECriarEmpresa() {
        String nomeEmpresa = edtNomeEmpresa.getText().toString().trim();
        String cnpj = edtCnpjEmpresa.getText().toString().replaceAll("\\D", "");
        String telefoneEmpresa = edtTelefoneEmpresa.getText().toString().replaceAll("\\D", "");
        String nomeGestor = edtNomeGestor.getText().toString().trim();
        String emailGestor = edtEmailGestor.getText().toString().trim();
        String senha = edtSenhaGestor.getText().toString().trim();
        String confirmaSenha = edtConfirmaSenhaGestor.getText().toString().trim();

        if (codigoAtivacao == null || codigoAtivacao.trim().isEmpty()) {
            Toast.makeText(this, "Código de ativação não encontrado", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        if (nomeEmpresa.length() < 3) {
            Toast.makeText(this, "Digite o nome da empresa", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!cnpj.isEmpty() && cnpj.length() != 14) {
            Toast.makeText(this, "CNPJ deve ter 14 dígitos", Toast.LENGTH_SHORT).show();
            return;
        }

        if (nomeGestor.length() < 3) {
            Toast.makeText(this, "Digite o nome do gestor", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailGestor).matches()) {
            Toast.makeText(this, "Email do gestor inválido", Toast.LENGTH_SHORT).show();
            return;
        }

        if (senha.length() < 6 || !senha.equals(confirmaSenha)) {
            Toast.makeText(this, "Verifique as senhas (mínimo 6 caracteres)", Toast.LENGTH_SHORT).show();
            return;
        }

        confirmarCodigoAntesDeCriar(nomeEmpresa, cnpj, telefoneEmpresa, nomeGestor, emailGestor, senha);
    }

    private void confirmarCodigoAntesDeCriar(String nomeEmpresa, String cnpj, String telefoneEmpresa,
                                             String nomeGestor, String emailGestor, String senha) {
        btnCriarEmpresa.setEnabled(false);
        btnCriarEmpresa.setText("Validando...");

        database.child("codigosAtivacao").child(codigoAtivacao).get()
                .addOnSuccessListener(snapshot -> {
                    Boolean ativo = snapshot.child("ativo").getValue(Boolean.class);
                    Boolean usado = snapshot.child("usado").getValue(Boolean.class);
                    if (!snapshot.exists() || !Boolean.TRUE.equals(ativo) || Boolean.TRUE.equals(usado)) {
                        restaurarBotao();
                        Toast.makeText(this, "Código inválido ou já utilizado", Toast.LENGTH_SHORT).show();
                        finish();
                        return;
                    }
                    criarUsuarioGestor(nomeEmpresa, cnpj, telefoneEmpresa, nomeGestor, emailGestor, senha);
                })
                .addOnFailureListener(e -> {
                    restaurarBotao();
                    Toast.makeText(this, "Erro ao validar código: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void criarUsuarioGestor(String nomeEmpresa, String cnpj, String telefoneEmpresa,
                                    String nomeGestor, String emailGestor, String senha) {
        btnCriarEmpresa.setText("Criando conta...");

        auth.createUserWithEmailAndPassword(emailGestor, senha).addOnCompleteListener(task -> {
            if (!task.isSuccessful() || auth.getCurrentUser() == null) {
                restaurarBotao();
                String erro = task.getException() != null ? task.getException().getMessage() : "Não foi possível criar a conta";
                Toast.makeText(this, "Erro: " + erro, Toast.LENGTH_LONG).show();
                return;
            }

            String uid = auth.getCurrentUser().getUid();
            String empresaId = database.child("empresas").push().getKey();
            if (empresaId == null) {
                restaurarBotao();
                Toast.makeText(this, "Erro ao gerar empresa", Toast.LENGTH_SHORT).show();
                return;
            }

            salvarEmpresaEGestor(empresaId, uid, nomeEmpresa, cnpj, telefoneEmpresa, nomeGestor, emailGestor);
        });
    }

    private void salvarEmpresaEGestor(String empresaId, String uid, String nomeEmpresa, String cnpj,
                                      String telefoneEmpresa, String nomeGestor, String emailGestor) {
        btnCriarEmpresa.setText("Salvando empresa...");
        long agora = System.currentTimeMillis();

        Map<String, Object> empresa = new HashMap<>();
        empresa.put("id", empresaId);
        empresa.put("nome", nomeEmpresa);
        empresa.put("cnpj", cnpj);
        empresa.put("telefone", telefoneEmpresa);
        empresa.put("ativo", true);
        empresa.put("codigoAtivacao", codigoAtivacao);
        String codigoCadastro = gerarCodigoCadastroEmpresa(nomeEmpresa);
        empresa.put(FirebaseConstants.FIELD_CODIGO_CADASTRO, codigoCadastro);
        empresa.put("criadoPor", uid);
        empresa.put("criadoEm", agora);

        Map<String, Object> gestor = new HashMap<>();
        gestor.put("uid", uid);
        gestor.put("nome", nomeGestor);
        gestor.put("email", emailGestor);
        gestor.put("empresaId", empresaId);
        gestor.put("empresaNome", nomeEmpresa);
        gestor.put("papel", "GESTOR");
        gestor.put("perfil", "FUNCIONARIO");
        gestor.put("cargo", "GERENTE");
        gestor.put("tipo", "admin");
        gestor.put("funcionario", true);
        gestor.put("ativo", true);
        gestor.put("validado", true);
        gestor.put("dataRegistro", agora);

        Map<String, Object> usuariosEmpresa = new HashMap<>();
        usuariosEmpresa.put(uid, gestor);
        empresa.put("usuarios", usuariosEmpresa);

        Map<String, Object> codigoUsado = new HashMap<>();
        codigoUsado.put("ativo", false);
        codigoUsado.put("usado", true);
        codigoUsado.put("usadoPor", uid);
        codigoUsado.put("empresaId", empresaId);
        codigoUsado.put("usadoEm", agora);

        Map<String, Object> codigoEmpresa = new HashMap<>();
        codigoEmpresa.put("empresaId", empresaId);
        codigoEmpresa.put("empresaNome", nomeEmpresa);
        codigoEmpresa.put("ativo", true);
        codigoEmpresa.put("criadoEm", agora);
        codigoEmpresa.put("criadoPor", uid);

        Map<String, Object> updates = new HashMap<>();
        updates.put("/empresas/" + empresaId, empresa);
        updates.put("/usuarios/" + uid, gestor);
        updates.put("/funcionarios/" + uid, gestor);
        updates.put("/empresas/" + empresaId + "/funcionarios/" + uid, gestor);
        updates.put("/" + FirebaseConstants.NODE_CODIGOS_EMPRESA + "/" + codigoCadastro, codigoEmpresa);
        updates.put("/codigosAtivacao/" + codigoAtivacao, codigoUsado);

        database.updateChildren(updates)
                .addOnSuccessListener(aVoid -> {
                    mostrarCodigoCadastro(codigoCadastro);
                })
                .addOnFailureListener(e -> {
                    restaurarBotao();
                    Toast.makeText(this, "Erro ao salvar empresa: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void restaurarBotao() {
        btnCriarEmpresa.setEnabled(true);
        btnCriarEmpresa.setText("Criar empresa");
    }

    private void mostrarCodigoCadastro(String codigoCadastro) {
        new AlertDialog.Builder(this)
                .setTitle("Empresa criada")
                .setMessage("Use este código no cadastro dos usuários:\n\n" + codigoCadastro)
                .setCancelable(false)
                .setPositiveButton("Entrar no app", (dialog, which) -> {
                    Intent intent = new Intent(this, RedirecionadorActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .show();
    }

    private String gerarCodigoCadastroEmpresa(String nomeEmpresa) {
        String base = nomeEmpresa == null ? "EMP" : nomeEmpresa
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]", "");
        if (base.length() > 4) {
            base = base.substring(0, 4);
        }
        if (base.length() < 3) {
            base = "EMP";
        }
        String sufixo = UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 6)
                .toUpperCase(Locale.ROOT);
        return base + sufixo;
    }
}
