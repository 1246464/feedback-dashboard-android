package com.example.visualizadorapp;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.ValidadorCPF;
import com.example.visualizadorapp.utils.ValidadorTelefone;
import com.example.visualizadorapp.utils.ValidadorHorario;
import com.example.visualizadorapp.utils.EmailVerification;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Atividade de Cadastro - Novo Usuário com Validação de Formato
 */
public class CadastroMelhoradoActivity extends AppCompatActivity {

    // Componentes da interface
    private EditText edtCodigoEmpresa, edtNome, edtEmail, edtCPF, edtTelefone, edtSenha, edtConfirmaSenha, edtCargo;
    private Spinner spinnerSetor, spinnerPlantao, spinnerHorario, spinnerPreferencia;
    private Button btnFinalizarCadastro;

    // Firebase
    private DatabaseReference database;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cadastro_melhorado);

        // Inicializar Firebase
        database = FirebaseDatabase.getInstance().getReference();

        // Ligar componentes
        bindViews();

        // Configurar listeners
        setupListeners();

        // Configurar spinners
        setupSpinners();
    }

    private void bindViews() {
        edtCodigoEmpresa = findViewById(R.id.edtCodigoEmpresaCadastro);
        edtNome = findViewById(R.id.edtNome);
        edtEmail = findViewById(R.id.edtEmail);
        edtCPF = findViewById(R.id.edtCPF);
        edtTelefone = findViewById(R.id.edtTelefone);
        edtSenha = findViewById(R.id.edtSenha);
        edtConfirmaSenha = findViewById(R.id.edtConfirmaSenha);
        edtCargo = findViewById(R.id.edtCargo);
        
        spinnerSetor = findViewById(R.id.spinnerSetor);
        spinnerPlantao = findViewById(R.id.spinnerPlantao);
        spinnerHorario = findViewById(R.id.spinnerHorario);
        spinnerPreferencia = findViewById(R.id.spinnerPreferencia);
        
        btnFinalizarCadastro = findViewById(R.id.btnFinalizarCadastro);
    }

    private void setupListeners() {
        // Desabilitar plantão automaticamente quando horário 5x2 for selecionado
        spinnerHorario.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View view,
                                       int position, long id) {
                String selecionado = parent.getItemAtPosition(position).toString();
                boolean is5x2 = selecionado.contains("5x2");
                spinnerPlantao.setEnabled(!is5x2);
                spinnerPlantao.setAlpha(is5x2 ? 0.4f : 1.0f);
                if (is5x2) {
                    spinnerPlantao.setSelection(0);
                }
            }
            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        // Formatar CPF automaticamente
        edtCPF.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String texto = s.toString().replaceAll("\\D", "");
                if (texto.length() <= 11) {
                    edtCPF.removeTextChangedListener(this);
                    edtCPF.setText(ValidadorCPF.formatar(texto));
                    edtCPF.setSelection(edtCPF.getText().length());
                    edtCPF.addTextChangedListener(this);
                }
            }
        });

        // Formatar Telefone automaticamente
        edtTelefone.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String texto = s.toString().replaceAll("\\D", "");
                if (texto.length() <= 11) {
                    edtTelefone.removeTextChangedListener(this);
                    edtTelefone.setText(ValidadorTelefone.formatar(texto));
                    edtTelefone.setSelection(edtTelefone.getText().length());
                    edtTelefone.addTextChangedListener(this);
                }
            }
        });

        // Botão Finalizar Cadastro
        btnFinalizarCadastro.setOnClickListener(v -> finalizarCadastro());
    }

    private void setupSpinners() {
        // Setores (apenas setores hospitalares públicos - Cozinha/Copa/Estoque são criados pelo admin)
        List<String> setores = Arrays.asList(
                "Selecionar Setor",
                "MATERNIDADE", "SAMU", "Zoonoses",
                "Hemade", "GCM", "Autarquia", "PS Central"
        );
        setupSpinner(spinnerSetor, setores);

        // Plantões (exceto para 5x2, que são fixos segunda-sexta)
        List<String> plantoes = Arrays.asList(
                "Selecionar Plantão",
                "Plantão A",
                "Plantão B"
        );
        setupSpinner(spinnerPlantao, plantoes);

        // Horários (OCULTANDO NÚMEROS DE HORÁRIOS)
        List<String> horarios = Arrays.asList(
                "Selecionar Turno",
                "Escala 5x2",
                "Turno Manhã",
                "Turno Noite"
        );
        setupSpinner(spinnerHorario, horarios);

        // Preferências Alimentares
        List<String> preferencias = Arrays.asList(
                "Nenhuma restrição",
                "Vegetariano", "Vegano", "Diabético",
                "Intolerante à lactose", "Alérgico a glúten", "Hipertenso"
        );
        setupSpinner(spinnerPreferencia, preferencias);
    }

    private void setupSpinner(Spinner spinner, List<String> items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    private void finalizarCadastro() {
        String codigoEmpresa = normalizarCodigoEmpresa(edtCodigoEmpresa.getText().toString());
        String nome = edtNome.getText().toString().trim();
        String email = edtEmail.getText().toString().trim();
        String cpf = ValidadorCPF.removerFormatacao(edtCPF.getText().toString().trim());
        String telefone = ValidadorTelefone.removerFormatacao(edtTelefone.getText().toString().trim());
        String cargo = "USUARIO_COMUM";
        String senha = edtSenha.getText().toString().trim();
        String confirmaSenha = edtConfirmaSenha.getText().toString().trim();
        
        String setor = spinnerSetor.getSelectedItem().toString();
        String plantao = spinnerPlantao.getSelectedItem().toString();
        String horario = spinnerHorario.getSelectedItem().toString();
        String preferencia = spinnerPreferencia.getSelectedItem().toString();

        // Validações
        if (codigoEmpresa.isEmpty()) {
            Toast.makeText(this, "Informe o código da empresa", Toast.LENGTH_SHORT).show();
            return;
        }

        if (nome.length() < 3) {
            Toast.makeText(this, "Informe seu nome completo", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            Toast.makeText(this, "Email inválido", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!ValidadorCPF.isValido(cpf)) {
            Toast.makeText(this, "CPF inválido", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!ValidadorTelefone.isValido(telefone)) {
            Toast.makeText(this, "Telefone inválido (11 dígitos)", Toast.LENGTH_SHORT).show();
            return;
        }

        if (setor.equals("Selecionar Setor")) {
            Toast.makeText(this, "Selecione um setor", Toast.LENGTH_SHORT).show();
            return;
        }

        if (horario.equals("Selecionar Turno")) {
            Toast.makeText(this, "Selecione um turno", Toast.LENGTH_SHORT).show();
            return;
        }

        if (senha.length() < 6 || !senha.equals(confirmaSenha)) {
            Toast.makeText(this, "Verifique as senhas (mínimo 6 caracteres)", Toast.LENGTH_SHORT).show();
            return;
        }

        // Extrair horário em formato HH:MM-HH:MM (Mantém a lógica interna)
        String horarioFormatado = extrairHorario(horario);

        // Validar horário extraído
        if (!ValidadorHorario.isValido(horarioFormatado)) {
            Toast.makeText(this, "Horário inválido. Selecione uma opção válida.", Toast.LENGTH_SHORT).show();
            return;
        }

        // Para plantão: obrigatório apenas para turnos 12h (Manhã/Noite); N/A para 5x2
        boolean is5x2 = horarioFormatado.equals("07:00-17:00");
        if (is5x2) {
            plantao = "N/A";
        } else if (plantao.equals("Selecionar Plantão")) {
            Toast.makeText(this, "Selecione o Plantão A ou B para este turno", Toast.LENGTH_SHORT).show();
            return;
        }

        validarCodigoEmpresaECriarConta(codigoEmpresa, nome, email, senha, cpf, telefone, cargo, setor, plantao, horarioFormatado, preferencia);
    }

    private String extrairHorario(String horarioSelecionado) {
        if (horarioSelecionado.contains("5x2")) return "07:00-17:00";
        if (horarioSelecionado.contains("Manhã")) return "06:00-18:00";
        if (horarioSelecionado.contains("Noite")) return "18:00-06:00";
        return "07:00-17:00";
    }

    private void validarCodigoEmpresaECriarConta(String codigoEmpresa, String nome, String email, String senha,
                                                 String cpf, String telefone, String cargo, String setor,
                                                 String plantao, String horario, String preferencia) {
        btnFinalizarCadastro.setEnabled(false);
        btnFinalizarCadastro.setText("Validando empresa...");

        database.child(FirebaseConstants.NODE_CODIGOS_EMPRESA)
                .child(codigoEmpresa)
                .get()
                .addOnSuccessListener(snapshot -> {
                    Boolean ativo = snapshot.child("ativo").getValue(Boolean.class);
                    String empresaId = snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class);
                    String empresaNome = snapshot.child(FirebaseConstants.FIELD_EMPRESA_NOME).getValue(String.class);
                    if (!snapshot.exists() || !Boolean.TRUE.equals(ativo)
                            || empresaId == null || empresaId.trim().isEmpty()) {
                        restaurarBotaoCadastro();
                        Toast.makeText(this, "Código da empresa inválido ou inativo", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    criarConta(empresaId, empresaNome, codigoEmpresa, nome, email, senha, cpf, telefone,
                            cargo, setor, plantao, horario, preferencia);
                })
                .addOnFailureListener(e -> {
                    restaurarBotaoCadastro();
                    Toast.makeText(this, "Erro ao validar empresa: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void criarConta(String empresaId, String empresaNome, String codigoEmpresa, String nome,
                            String email, String senha, String cpf, String telefone,
                            String cargo, String setor, String plantao, String horario, String preferencia) {
        btnFinalizarCadastro.setText("Cadastrando...");

        EmailVerification.register(this, email, senha, user -> {
            String uid = user.getUid();
            database.child(FirebaseConstants.NODE_USUARIOS).child(uid).get().addOnSuccessListener(profile -> {
                if (profile.exists()) {
                    Toast.makeText(this, "Esta conta já está cadastrada. Entre com seu e-mail.", Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
                Map<String, Object> dados = new HashMap<>();
                dados.put("uid", uid);
                dados.put("nome", nome);
                dados.put("email", user.getEmail());
                dados.put("cpf", cpf);
                dados.put("telefone", telefone);
                dados.put("cargo", "USUARIO_COMUM");
                dados.put("setor", setor);
                dados.put("plantao", plantao);
                dados.put("horario", horario);
                dados.put("preferencia", preferencia);
                dados.put("dataRegistro", System.currentTimeMillis());
                dados.put("tipo", "usuario");
                dados.put("papel", "COMUM");
                dados.put("perfil", "COMUM");
                dados.put("funcionario", false);
                dados.put("ativo", true);
                dados.put("empresaId", EmpresaContext.normalizarEmpresaId(empresaId));
                dados.put("empresaNome", empresaNome != null && !empresaNome.trim().isEmpty()
                        ? empresaNome.trim() : EmpresaContext.EMPRESA_PADRAO_NOME);
                dados.put(FirebaseConstants.FIELD_CODIGO_CADASTRO, codigoEmpresa);
                dados.put("validado", true);

                Map<String, Object> updates = new HashMap<>();
                updates.put("/" + FirebaseConstants.NODE_USUARIOS + "/" + uid, dados);
                updates.put("/" + FirebaseConstants.NODE_EMPRESAS + "/" + EmpresaContext.normalizarEmpresaId(empresaId)
                        + "/" + FirebaseConstants.NODE_USUARIOS + "/" + uid, dados);

                database.updateChildren(updates)
                        .addOnSuccessListener(aVoid -> {
                            Toast.makeText(this, "Conta criada com sucesso!", Toast.LENGTH_SHORT).show();
                            finish();
                        })
                        .addOnFailureListener(e -> {
                            restaurarBotaoCadastro();
                            Toast.makeText(this, "Erro ao salvar: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
            }).addOnFailureListener(error -> {
                Toast.makeText(this, "Não foi possível verificar o cadastro. Tente novamente.", Toast.LENGTH_LONG).show();
                restaurarBotaoCadastro();
            });
        }, this::restaurarBotaoCadastro);
    }

    private String normalizarCodigoEmpresa(String codigo) {
        if (codigo == null) return "";
        return codigo.trim().toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private void restaurarBotaoCadastro() {
        btnFinalizarCadastro.setEnabled(true);
        btnFinalizarCadastro.setText("Finalizar Cadastro");
    }
}
