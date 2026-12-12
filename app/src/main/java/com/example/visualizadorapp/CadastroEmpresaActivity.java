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
import com.example.visualizadorapp.utils.UnidadeCodeHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.database.DataSnapshot;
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

        database.child(FirebaseConstants.NODE_CODIGOS_ATIVACAO).child(codigoAtivacao).get()
                .addOnSuccessListener(snapshot -> {
                    Boolean ativo = snapshot.child("ativo").getValue(Boolean.class);
                    Boolean usado = snapshot.child("usado").getValue(Boolean.class);
                    String plano = snapshot.child(FirebaseConstants.FIELD_PLANO).getValue(String.class);
                    String valorPlano = snapshot.child(FirebaseConstants.FIELD_VALOR_PLANO).getValue(String.class);
                    String cidade = snapshot.child("cidade").getValue(String.class);
                    String documento = snapshot.child("documento").getValue(String.class);
                    String empresaIdExistente = snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class);
                    String emailResponsavel = snapshot.child("emailResponsavel").getValue(String.class);
                    if (!snapshot.exists() || !Boolean.TRUE.equals(ativo)) {
                        restaurarBotao();
                        Toast.makeText(this, "Código inválido ou já utilizado", Toast.LENGTH_SHORT).show();
                        finish();
                        return;
                    }
                    if (empresaIdExistente != null && !empresaIdExistente.trim().isEmpty()) {
                        if (emailResponsavel != null
                                && !emailResponsavel.trim().isEmpty()
                                && !emailResponsavel.trim().equalsIgnoreCase(emailGestor)) {
                            restaurarBotao();
                            Toast.makeText(this, "Use o mesmo e-mail cadastrado no site para ativar a empresa.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        criarOuEntrarNaEmpresaExistente(empresaIdExistente.trim(), nomeEmpresa, cnpj, telefoneEmpresa,
                                nomeGestor, emailGestor, senha, plano, valorPlano, cidade, documento);
                        return;
                    }
                    if (Boolean.TRUE.equals(usado)) {
                        restaurarBotao();
                        Toast.makeText(this, "Código inválido ou já utilizado", Toast.LENGTH_SHORT).show();
                        finish();
                        return;
                    }
                    criarUsuarioGestor(nomeEmpresa, cnpj, telefoneEmpresa, nomeGestor, emailGestor, senha,
                            plano, valorPlano, cidade, documento);
                })
                .addOnFailureListener(e -> {
                    restaurarBotao();
                    Toast.makeText(this, "Erro ao validar código: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void criarOuEntrarNaEmpresaExistente(String empresaId, String nomeEmpresa, String cnpj,
                                                 String telefoneEmpresa, String nomeGestor, String emailGestor,
                                                 String senha, String plano, String valorPlano,
                                                 String cidade, String documento) {
        btnCriarEmpresa.setText("Entrando na empresa...");
        auth.createUserWithEmailAndPassword(emailGestor, senha).addOnCompleteListener(task -> {
            if (task.isSuccessful() && auth.getCurrentUser() != null) {
                vincularGestorAEmpresaExistente(empresaId, auth.getCurrentUser().getUid(), nomeEmpresa, cnpj,
                        telefoneEmpresa, nomeGestor, emailGestor, plano, valorPlano, cidade, documento);
                return;
            }
            if (task.getException() instanceof FirebaseAuthUserCollisionException) {
                auth.signInWithEmailAndPassword(emailGestor, senha).addOnCompleteListener(loginTask -> {
                    if (!loginTask.isSuccessful() || auth.getCurrentUser() == null) {
                        restaurarBotao();
                        Toast.makeText(this, "Este e-mail já existe. Use a mesma senha cadastrada no site.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    vincularGestorAEmpresaExistente(empresaId, auth.getCurrentUser().getUid(), nomeEmpresa, cnpj,
                            telefoneEmpresa, nomeGestor, emailGestor, plano, valorPlano, cidade, documento);
                });
                return;
            }
            restaurarBotao();
            String erro = task.getException() != null ? task.getException().getMessage() : "Não foi possível entrar";
            Toast.makeText(this, "Erro: " + erro, Toast.LENGTH_LONG).show();
        });
    }

    private void vincularGestorAEmpresaExistente(String empresaId, String uid, String nomeEmpresa, String cnpj,
                                                 String telefoneEmpresa, String nomeGestor, String emailGestor,
                                                 String plano, String valorPlano, String cidade, String documento) {
        btnCriarEmpresa.setText("Vinculando empresa...");
        DatabaseReference company = database.child(FirebaseConstants.NODE_EMPRESAS).child(empresaId);
        com.google.android.gms.tasks.Tasks.whenAllSuccess(company.child("nome").get(),
                company.child(FirebaseConstants.FIELD_CODIGO_CADASTRO).get(), company.child("unidades").get())
                .addOnSuccessListener(values -> {
                    DataSnapshot snapshot = (DataSnapshot) values.get(0);
                    if (!snapshot.exists()) {
                        restaurarBotao();
                        Toast.makeText(this, "Empresa do código não foi encontrada.", Toast.LENGTH_LONG).show();
                        return;
                    }

                    long agora = System.currentTimeMillis();
                    String empresaNome = texto(snapshot, nomeEmpresa);
                    String codigoCadastro = texto((DataSnapshot) values.get(1), gerarCodigoCadastroEmpresa(empresaNome));
                    DataSnapshot unidadeSnap = primeiroFilho((DataSnapshot) values.get(2));
                    String unidadeId = unidadeSnap != null ? unidadeSnap.getKey() : "matriz";
                    String unidadeNome = unidadeSnap != null ? texto(unidadeSnap.child("nome"), "Matriz") : "Matriz";
                    String unidadeCodigo = unidadeSnap != null
                            ? texto(unidadeSnap.child(FirebaseConstants.FIELD_UNIDADE_CODIGO), codigoCadastro)
                            : UnidadeCodeHelper.gerarCodigoUnidade(empresaNome, unidadeNome);

                    Map<String, Object> gestor = new HashMap<>();
                    gestor.put("uid", uid);
                    gestor.put("id", uid);
                    gestor.put("nome", nomeGestor);
                    gestor.put("email", emailGestor);
                    gestor.put("empresaId", empresaId);
                    gestor.put("empresaNome", empresaNome);
                    gestor.put(FirebaseConstants.FIELD_UNIDADE_ID, unidadeId);
                    gestor.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, unidadeCodigo);
                    gestor.put(FirebaseConstants.FIELD_UNIDADE_NOME, unidadeNome);
                    gestor.put("codigoAtivacao", codigoAtivacao);
                    gestor.put(FirebaseConstants.FIELD_CODIGO_CADASTRO, codigoCadastro);
                    gestor.put("papel", "GESTOR");
                    gestor.put("perfil", "FUNCIONARIO");
                    gestor.put("cargo", "GERENTE");
                    gestor.put("tipo", "admin");
                    gestor.put("funcionario", true);
                    gestor.put("ativo", true);
                    gestor.put("validado", true);
                    gestor.put("dataRegistro", agora);
                    gestor.put("ultimaAtualizacao", agora);

                    Map<String, Object> updates = new HashMap<>();
                    updates.put("/empresas/" + empresaId + "/nome", empresaNome);
                    updates.put("/empresas/" + empresaId + "/cnpj", cnpj);
                    updates.put("/empresas/" + empresaId + "/telefone", telefoneEmpresa);
                    updates.put("/empresas/" + empresaId + "/ativo", true);
                    updates.put("/empresas/" + empresaId + "/" + FirebaseConstants.FIELD_CODIGO_CADASTRO, codigoCadastro);
                    updates.put("/empresas/" + empresaId + "/" + FirebaseConstants.FIELD_PLANO, plano != null && !plano.trim().isEmpty() ? plano : "Profissional");
                    updates.put("/empresas/" + empresaId + "/" + FirebaseConstants.FIELD_VALOR_PLANO, valorPlano != null && !valorPlano.trim().isEmpty() ? valorPlano : "297");
                    updates.put("/empresas/" + empresaId + "/cidade", cidade != null ? cidade : "");
                    updates.put("/empresas/" + empresaId + "/documento", documento != null ? documento : "");
                    updates.put("/empresas/" + empresaId + "/atualizadoEm", agora);
                    updates.put("/usuarios/" + uid, gestor);
                    updates.put("/funcionarios/" + uid, gestor);
                    updates.put("/empresas/" + empresaId + "/usuarios/" + uid, gestor);
                    updates.put("/empresas/" + empresaId + "/funcionarios/" + uid, gestor);
                    updates.put("/" + FirebaseConstants.NODE_CODIGOS_ATIVACAO + "/" + codigoAtivacao + "/ativo", false);
                    updates.put("/" + FirebaseConstants.NODE_CODIGOS_ATIVACAO + "/" + codigoAtivacao + "/usado", true);
                    updates.put("/" + FirebaseConstants.NODE_CODIGOS_ATIVACAO + "/" + codigoAtivacao + "/usadoPor", uid);
                    updates.put("/" + FirebaseConstants.NODE_CODIGOS_ATIVACAO + "/" + codigoAtivacao + "/empresaId", empresaId);
                    updates.put("/" + FirebaseConstants.NODE_CODIGOS_ATIVACAO + "/" + codigoAtivacao + "/empresaNome", empresaNome);
                    updates.put("/" + FirebaseConstants.NODE_CODIGOS_ATIVACAO + "/" + codigoAtivacao + "/statusEmpresa", "empresa_criada_no_site_e_ativada_no_app");
                    updates.put("/" + FirebaseConstants.NODE_CODIGOS_ATIVACAO + "/" + codigoAtivacao + "/usadoEm", agora);

                    database.updateChildren(updates)
                            .addOnSuccessListener(aVoid -> mostrarCodigoCadastro(codigoCadastro))
                            .addOnFailureListener(e -> {
                                restaurarBotao();
                                Toast.makeText(this, "Erro ao vincular empresa: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                })
                .addOnFailureListener(e -> {
                    restaurarBotao();
                    Toast.makeText(this, "Erro ao carregar empresa: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void criarUsuarioGestor(String nomeEmpresa, String cnpj, String telefoneEmpresa,
                                    String nomeGestor, String emailGestor, String senha,
                                    String plano, String valorPlano, String cidade, String documento) {
        btnCriarEmpresa.setText("Criando conta...");

        auth.createUserWithEmailAndPassword(emailGestor, senha).addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                if (task.getException() instanceof FirebaseAuthUserCollisionException) {
                    entrarComContaExistente(nomeEmpresa, cnpj, telefoneEmpresa, nomeGestor, emailGestor, senha,
                            plano, valorPlano, cidade, documento);
                    return;
                }
                restaurarBotao();
                String erro = task.getException() != null ? task.getException().getMessage() : "Não foi possível criar a conta";
                Toast.makeText(this, "Erro: " + erro, Toast.LENGTH_LONG).show();
                return;
            }

            if (auth.getCurrentUser() == null) {
                restaurarBotao();
                Toast.makeText(this, "Conta criada, mas não foi possível identificar o usuário", Toast.LENGTH_LONG).show();
                return;
            }

            String uid = auth.getCurrentUser().getUid();
            String empresaId = database.child("empresas").push().getKey();
            if (empresaId == null) {
                restaurarBotao();
                Toast.makeText(this, "Erro ao gerar empresa", Toast.LENGTH_SHORT).show();
                return;
            }

            salvarEmpresaEGestor(empresaId, uid, nomeEmpresa, cnpj, telefoneEmpresa, nomeGestor, emailGestor,
                    plano, valorPlano, cidade, documento);
        });
    }

    private void entrarComContaExistente(String nomeEmpresa, String cnpj, String telefoneEmpresa,
                                         String nomeGestor, String emailGestor, String senha,
                                         String plano, String valorPlano, String cidade, String documento) {
        btnCriarEmpresa.setText("Entrando na conta...");
        auth.signInWithEmailAndPassword(emailGestor, senha).addOnCompleteListener(loginTask -> {
            if (!loginTask.isSuccessful() || auth.getCurrentUser() == null) {
                restaurarBotao();
                Toast.makeText(this, "Este e-mail já existe. Use a mesma senha cadastrada no site.", Toast.LENGTH_LONG).show();
                return;
            }

            String uid = auth.getCurrentUser().getUid();
            String empresaId = database.child("empresas").push().getKey();
            if (empresaId == null) {
                restaurarBotao();
                Toast.makeText(this, "Erro ao gerar empresa", Toast.LENGTH_SHORT).show();
                return;
            }

            salvarEmpresaEGestor(empresaId, uid, nomeEmpresa, cnpj, telefoneEmpresa, nomeGestor, emailGestor,
                    plano, valorPlano, cidade, documento);
        });
    }

    private void salvarEmpresaEGestor(String empresaId, String uid, String nomeEmpresa, String cnpj,
                                      String telefoneEmpresa, String nomeGestor, String emailGestor,
                                      String plano, String valorPlano, String cidade, String documento) {
        btnCriarEmpresa.setText("Salvando empresa...");
        long agora = System.currentTimeMillis();

        String codigoCadastro = gerarCodigoCadastroEmpresa(nomeEmpresa);
        String unidadeId = database.child("empresas").push().getKey();
        String unidadeCodigo = UnidadeCodeHelper.gerarCodigoUnidade(nomeEmpresa, "Matriz");

        Map<String, Object> empresa = new HashMap<>();
        empresa.put("id", empresaId);
        empresa.put("nome", nomeEmpresa);
        empresa.put("cnpj", cnpj);
        empresa.put("telefone", telefoneEmpresa);
        empresa.put("ativo", true);
        empresa.put("codigoAtivacao", codigoAtivacao);
        empresa.put(FirebaseConstants.FIELD_CODIGO_CADASTRO, codigoCadastro);
        empresa.put(FirebaseConstants.FIELD_PLANO, plano != null && !plano.trim().isEmpty() ? plano : "Profissional");
        empresa.put(FirebaseConstants.FIELD_VALOR_PLANO, valorPlano != null && !valorPlano.trim().isEmpty() ? valorPlano : "297");
        empresa.put("cidade", cidade != null ? cidade : "");
        empresa.put("documento", documento != null ? documento : "");
        empresa.put("criadoPor", uid);
        empresa.put("criadoEm", agora);

        Map<String, Object> unidade = new HashMap<>();
        unidade.put("id", unidadeId);
        unidade.put("nome", "Matriz");
        unidade.put("empresaId", empresaId);
        unidade.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, unidadeCodigo);
        unidade.put("ativo", true);
        unidade.put("criadoEm", agora);
        unidade.put("tipo", "principal");

        Map<String, Object> unidadesEmpresa = new HashMap<>();
        unidadesEmpresa.put(unidadeId, unidade);
        empresa.put("unidades", unidadesEmpresa);

        Map<String, Object> gestor = new HashMap<>();
        gestor.put("uid", uid);
        gestor.put("nome", nomeGestor);
        gestor.put("email", emailGestor);
        gestor.put("empresaId", empresaId);
        gestor.put("empresaNome", nomeEmpresa);
        gestor.put(FirebaseConstants.FIELD_UNIDADE_ID, unidadeId);
        gestor.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, unidadeCodigo);
        gestor.put(FirebaseConstants.FIELD_UNIDADE_NOME, "Matriz");
        gestor.put("codigoAtivacao", codigoAtivacao);
        gestor.put(FirebaseConstants.FIELD_CODIGO_CADASTRO, codigoCadastro);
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
        codigoUsado.put("empresaNome", nomeEmpresa);
        codigoUsado.put("statusEmpresa", "empresa_criada_no_app");
        codigoUsado.put("usadoEm", agora);
        codigoUsado.put(FirebaseConstants.FIELD_PLANO, plano != null && !plano.trim().isEmpty() ? plano : "Profissional");
        codigoUsado.put(FirebaseConstants.FIELD_VALOR_PLANO, valorPlano != null && !valorPlano.trim().isEmpty() ? valorPlano : "297");

        Map<String, Object> codigoEmpresa = new HashMap<>();
        codigoEmpresa.put("empresaId", empresaId);
        codigoEmpresa.put("empresaNome", nomeEmpresa);
        codigoEmpresa.put("codigoAtivacao", codigoAtivacao);
        codigoEmpresa.put("ativo", true);
        codigoEmpresa.put("criadoEm", agora);
        codigoEmpresa.put("criadoPor", uid);

        Map<String, Object> codigoUnidade = new HashMap<>();
        codigoUnidade.put(FirebaseConstants.FIELD_EMPRESA_ID, empresaId);
        codigoUnidade.put(FirebaseConstants.FIELD_UNIDADE_ID, unidadeId);
        codigoUnidade.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, unidadeCodigo);
        codigoUnidade.put(FirebaseConstants.FIELD_UNIDADE_NOME, "Matriz");
        codigoUnidade.put("ativo", true);
        codigoUnidade.put("criadoEm", agora);
        codigoUnidade.put("criadoPor", uid);
        codigoUnidade.put("codigoAtivacao", codigoAtivacao);

        Map<String, Object> updates = new HashMap<>();
        updates.put("/empresas/" + empresaId, empresa);
        updates.put("/empresas/" + empresaId + "/unidades/" + unidadeId, unidade);
        updates.put("/usuarios/" + uid, gestor);
        updates.put("/funcionarios/" + uid, gestor);
        updates.put("/empresas/" + empresaId + "/funcionarios/" + uid, gestor);
        updates.put("/" + FirebaseConstants.NODE_CODIGOS_EMPRESA + "/" + codigoCadastro, codigoEmpresa);
        updates.put("/" + FirebaseConstants.NODE_CODIGOS_UNIDADES + "/" + unidadeCodigo, codigoUnidade);
        for (Map.Entry<String, Object> entry : codigoUsado.entrySet()) {
            updates.put("/" + FirebaseConstants.NODE_CODIGOS_ATIVACAO + "/" + codigoAtivacao + "/" + entry.getKey(), entry.getValue());
        }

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

    private String texto(DataSnapshot snapshot, String fallback) {
        String value = snapshot.getValue(String.class);
        return value != null && !value.trim().isEmpty() ? value.trim() : fallback;
    }

    private DataSnapshot primeiroFilho(DataSnapshot snapshot) {
        for (DataSnapshot child : snapshot.getChildren()) {
            return child;
        }
        return null;
    }
}
