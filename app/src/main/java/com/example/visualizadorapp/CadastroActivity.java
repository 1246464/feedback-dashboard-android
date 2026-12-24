package com.example.visualizadorapp;

import android.os.Bundle;
import android.util.Patterns;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.EmailVerification;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CadastroActivity extends AppCompatActivity {

    private EditText edtCodigoEmpresa, edtNome, edtEmail, edtSenha;
    private Spinner spinnerSetores, spinnerPlantao, spinnerPreferencia;
    private Button btnFinalizar;

    private DatabaseReference database;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Corrigido para utilizar o layout que existe no projeto
        setContentView(R.layout.activity_cadastro_melhorado);

        // Inicializar Firebase
        database = FirebaseDatabase.getInstance().getReference();

        // Ligar componentes com os IDs corretos de activity_cadastro_melhorado.xml
        edtCodigoEmpresa = findViewById(R.id.edtCodigoEmpresaCadastro);
        edtNome = findViewById(R.id.edtNome);
        edtEmail = findViewById(R.id.edtEmail);
        edtSenha = findViewById(R.id.edtSenha);
        spinnerSetores = findViewById(R.id.spinnerSetor);
        spinnerPlantao = findViewById(R.id.spinnerPlantao);
        spinnerPreferencia = findViewById(R.id.spinnerPreferencia);
        btnFinalizar = findViewById(R.id.btnFinalizarCadastro);

        configurarSpinners();

        btnFinalizar.setOnClickListener(v -> realizarCadastro());
    }

    private void configurarSpinners() {
        List<String> setores = Arrays.asList(
                "Selecione o Setor",
                "Hemade", "GCM", "Zoonoses", "Autarquia", "Maternidade", "SAMU", "PS Central"
        );
        List<String> plantoes = Arrays.asList("Plantão A", "Plantão B");
        List<String> preferencias = Arrays.asList(
                "Nenhuma restrição", "Vegetariano", "Vegano", "Diabético",
                "Intolerante à lactose", "Alérgico a glúten", "Hipertenso (pouco sal)"
        );

        ArrayAdapter<String> adapterSetor = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, setores);
        adapterSetor.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerSetores.setAdapter(adapterSetor);

        ArrayAdapter<String> adapterPlantao = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, plantoes);
        adapterPlantao.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPlantao.setAdapter(adapterPlantao);

        ArrayAdapter<String> adapterPreferencia = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, preferencias);
        adapterPreferencia.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPreferencia.setAdapter(adapterPreferencia);
    }

    private void realizarCadastro() {
        String nome = edtNome.getText().toString().trim();
        String codigoEmpresa = normalizarCodigoEmpresa(edtCodigoEmpresa.getText().toString());
        String email = edtEmail.getText().toString().trim();
        String senha = edtSenha.getText().toString().trim();
        String setor = spinnerSetores.getSelectedItem().toString();
        String plantao = spinnerPlantao.getSelectedItem().toString();
        String preferencia = spinnerPreferencia.getSelectedItem().toString();

        if (codigoEmpresa.isEmpty() || nome.isEmpty() || email.isEmpty() || senha.isEmpty() || setor.equals("Selecione o Setor")) {
            Toast.makeText(this, "Preencha todos os campos corretamente", Toast.LENGTH_SHORT).show();
            return;
        }

        if (senha.length() < 6) {
            Toast.makeText(this, "A senha deve ter no mínimo 6 caracteres", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            Toast.makeText(this, "Email inválido", Toast.LENGTH_SHORT).show();
            return;
        }

        btnFinalizar.setEnabled(false);
        btnFinalizar.setText("Validando acesso...");

        database.child(FirebaseConstants.NODE_CODIGOS_UNIDADES)
                .child(codigoEmpresa)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Boolean ativo = snapshot.child("ativo").getValue(Boolean.class);
                    String empresaId = snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class);
                    String empresaNome = snapshot.child(FirebaseConstants.FIELD_EMPRESA_NOME).getValue(String.class);
                    String unidadeId = snapshot.child(FirebaseConstants.FIELD_UNIDADE_ID).getValue(String.class);
                    String unidadeCodigo = snapshot.child(FirebaseConstants.FIELD_UNIDADE_CODIGO).getValue(String.class);
                    String unidadeNome = snapshot.child(FirebaseConstants.FIELD_UNIDADE_NOME).getValue(String.class);
                    if (!snapshot.exists() || !Boolean.TRUE.equals(ativo)
                            || empresaId == null || empresaId.trim().isEmpty()) {
                        validarCodigoEmpresaLegacy(nome, codigoEmpresa, email, senha, setor, plantao, preferencia);
                        return;
                    }
                    criarUsuario(nome, codigoEmpresa, empresaId, empresaNome, unidadeId, unidadeCodigo, unidadeNome,
                            email, senha, setor, plantao, preferencia);
                })
                .addOnFailureListener(e -> {
                    restaurarBotao();
                    Toast.makeText(this, "Erro ao validar acesso: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void validarCodigoEmpresaLegacy(String nome, String codigoEmpresa, String email, String senha,
                                             String setor, String plantao, String preferencia) {
        database.child(FirebaseConstants.NODE_CODIGOS_EMPRESA)
                .child(codigoEmpresa)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Boolean ativo = snapshot.child("ativo").getValue(Boolean.class);
                    String empresaId = snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class);
                    String empresaNome = snapshot.child(FirebaseConstants.FIELD_EMPRESA_NOME).getValue(String.class);
                    if (!snapshot.exists() || !Boolean.TRUE.equals(ativo)
                            || empresaId == null || empresaId.trim().isEmpty()) {
                        restaurarBotao();
                        Toast.makeText(this, "Código inválido ou inativo", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    criarUsuario(nome, codigoEmpresa, empresaId, empresaNome, null, null, null,
                            email, senha, setor, plantao, preferencia);
                })
                .addOnFailureListener(e -> {
                    restaurarBotao();
                    Toast.makeText(this, "Erro ao validar empresa: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void criarUsuario(String nome, String codigoEmpresa, String empresaId, String empresaNome,
                              String unidadeId, String unidadeCodigo, String unidadeNome,
                              String email, String senha, String setor, String plantao, String preferencia) {
        btnFinalizar.setText("Cadastrando...");
        EmailVerification.register(this, email, senha, user -> {
            String uid = user.getUid();
            database.child(FirebaseConstants.NODE_USUARIOS).child(uid).get().addOnSuccessListener(profile -> {
                if (profile.exists()) {
                    Toast.makeText(this, "Esta conta já está cadastrada. Entre com seu e-mail.", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
                Map<String, Object> userMap = new HashMap<>();
                userMap.put("nome", nome);
                userMap.put("email", user.getEmail());
                userMap.put("setor", setor);
                userMap.put("plantao", plantao);
                userMap.put("preferencia", preferencia);
                userMap.put("escala", "12x36");
                userMap.put("tipo", "comum");
                userMap.put("papel", "COMUM");
                userMap.put("perfil", "COMUM");
                userMap.put("cargo", "USUARIO_COMUM");
                userMap.put("funcionario", false);
                userMap.put("ativo", true);
                userMap.put("empresaId", EmpresaContext.normalizarEmpresaId(empresaId));
                userMap.put("empresaNome", empresaNome != null && !empresaNome.trim().isEmpty()
                        ? empresaNome.trim() : EmpresaContext.EMPRESA_PADRAO_NOME);
                if (unidadeId != null && !unidadeId.trim().isEmpty()) {
                    userMap.put(FirebaseConstants.FIELD_UNIDADE_ID, unidadeId);
                }
                if (unidadeCodigo != null && !unidadeCodigo.trim().isEmpty()) {
                    userMap.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, unidadeCodigo);
                }
                if (unidadeNome != null && !unidadeNome.trim().isEmpty()) {
                    userMap.put(FirebaseConstants.FIELD_UNIDADE_NOME, unidadeNome);
                }
                userMap.put(FirebaseConstants.FIELD_CODIGO_CADASTRO, codigoEmpresa);

                Map<String, Object> updates = new HashMap<>();
                updates.put("/" + FirebaseConstants.NODE_USUARIOS + "/" + uid, userMap);
                updates.put("/" + FirebaseConstants.NODE_EMPRESAS + "/" + EmpresaContext.normalizarEmpresaId(empresaId)
                        + "/" + FirebaseConstants.NODE_USUARIOS + "/" + uid, userMap);

                database.updateChildren(updates).addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Cadastro realizado com sucesso!", Toast.LENGTH_SHORT).show();
                    finish();
                }).addOnFailureListener(e -> {
                    Toast.makeText(this, "Erro ao salvar dados: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    restaurarBotao();
                });
            }).addOnFailureListener(error -> {
                Toast.makeText(this, "Não foi possível verificar o cadastro. Tente novamente.", Toast.LENGTH_LONG).show();
                restaurarBotao();
            });
        }, this::restaurarBotao);
    }

    private String normalizarCodigoEmpresa(String codigo) {
        if (codigo == null) return "";
        return codigo.trim().toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private void restaurarBotao() {
        btnFinalizar.setEnabled(true);
        btnFinalizar.setText("Finalizar Cadastro");
    }
}
