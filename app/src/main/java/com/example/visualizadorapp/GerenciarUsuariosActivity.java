package com.example.visualizadorapp;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.visualizadorapp.adapter.UsuariosAdapter;
import com.example.visualizadorapp.model.Cargo;
import com.example.visualizadorapp.model.Usuario;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.ValidadorCPF;
import com.example.visualizadorapp.utils.ValidadorTelefone;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GerenciarUsuariosActivity extends AppCompatActivity implements UsuariosAdapter.OnUsuarioActionListener {

    private static final String PERFIL_FUNCIONARIO = "FUNCIONARIO";
    private static final String[] CARGOS_FUNCIONARIOS = {
            "GERENTE", "TECNICA", "LIDER_COZINHA", "COZINHEIRO", "AUXILIAR",
            "MEIO_OFICIAL_PLANTAO", "MEIO_OFICIAL_5X2", "ESTOQUISTA",
            "COPEIRA", "COPEIRA_5X2", "COPEIRO_NOTURNO"
    };
    private static final String[] SETORES_PADRAO = {
            "Cozinha", "Copa", "Estoque", "MATERNIDADE", "SAMU",
            "Zoonoses", "Hemade", "GCM", "Autarquia", "PS Central"
    };
    private static final String[] TURNOS_PADRAO = {"MANHA", "NOITE", "5X2"};
    private static final String[] PLANTOES_PADRAO = {"Nenhum", "Plantão A", "Plantão B"};
    private static final String[] HORARIOS_PADRAO = {
            "06:00-18:00 (Manhã)", "18:00-06:00 (Noite)", "07:00-17:00 (5x2)"
    };

    private RecyclerView recyclerUsuarios;
    private ProgressBar progressBar;
    private TextView txtSemUsuarios, txtEmpresaFuncionarios;
    private Button btnAdicionarUsuario, btnVoltar;

    private UsuariosAdapter adapter;
    private List<Usuario> listaUsuarios;
    private DatabaseReference usuariosRef;
    private DatabaseReference funcionariosRef;
    private DatabaseReference funcionariosEmpresaRef;
    private final Map<String, String> unidadeIdPorOpcao = new HashMap<>();
    private final Map<String, String> unidadeCodigoPorOpcao = new HashMap<>();
    private final Map<String, String> unidadeNomePorOpcao = new HashMap<>();
    private String primeiraUnidadeOpcao;
    private ValueEventListener usuariosListener;
    private boolean usandoFallbackFuncionariosGlobal = false;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;
    private String empresaNomeAtual = EmpresaContext.EMPRESA_PADRAO_NOME;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gerenciar_usuarios);

        // Aponta para o nó específico para evitar erro de permissão na raiz
        usuariosRef = FirebaseDatabase.getInstance().getReference("usuarios");
        funcionariosRef = FirebaseDatabase.getInstance().getReference("funcionarios");

        recyclerUsuarios = findViewById(R.id.recyclerUsuarios);
        progressBar = findViewById(R.id.progressBarUsuarios);
        txtSemUsuarios = findViewById(R.id.txtSemUsuarios);
        txtEmpresaFuncionarios = findViewById(R.id.txtEmpresaFuncionarios);
        btnAdicionarUsuario = findViewById(R.id.btnAdicionarUsuario);
        btnVoltar = findViewById(R.id.btnVoltarGerenciar);

        listaUsuarios = new ArrayList<>();
        adapter = new UsuariosAdapter(listaUsuarios, this);
        recyclerUsuarios.setLayoutManager(new LinearLayoutManager(this));
        recyclerUsuarios.setAdapter(adapter);

        btnAdicionarUsuario.setOnClickListener(v -> mostrarDialogCriarUsuario());
        btnVoltar.setOnClickListener(v -> finish());

        carregarEmpresaAtual();
    }

    private void carregarEmpresaAtual() {
        EmpresaContext.carregarEmpresaUsuarioAtual((empresaId, empresaNome) -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            empresaNomeAtual = empresaNome != null && !empresaNome.trim().isEmpty()
                    ? empresaNome.trim()
                    : EmpresaContext.EMPRESA_PADRAO_NOME;
            if (txtEmpresaFuncionarios != null) {
                txtEmpresaFuncionarios.setText("Empresa: " + empresaNomeAtual);
            }
            funcionariosEmpresaRef = EmpresaContext.empresaNodeRef(empresaIdAtual, "usuarios");
            carregarUsuarios();
        });
    }

    private void carregarUsuarios() {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
        
        usuariosListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                listaUsuarios.clear();
                for (DataSnapshot userSnap : snapshot.getChildren()) {
                    try {
                        Usuario usuario = userSnap.getValue(Usuario.class);
                        if (usuario != null) {
                            usuario.setUid(userSnap.getKey());
                            String empresaFuncionario = EmpresaContext.normalizarEmpresaId(usuario.getEmpresaId());
                            if (empresaIdAtual.equals(empresaFuncionario)) {
                                listaUsuarios.add(usuario);
                            }
                        }
                    } catch (Exception e) { Log.e("Gerenciar", "Erro parse: " + e.getMessage()); }
                }
                if (progressBar != null) progressBar.setVisibility(View.GONE);

                if (listaUsuarios.isEmpty()
                        && funcionariosEmpresaRef != null
                        && !usandoFallbackFuncionariosGlobal) {
                    usandoFallbackFuncionariosGlobal = true;
                    funcionariosEmpresaRef.removeEventListener(this);
                    funcionariosRef.addValueEventListener(this);
                    return;
                }
                
                if (listaUsuarios.isEmpty()) {
                    txtSemUsuarios.setVisibility(View.VISIBLE);
                    recyclerUsuarios.setVisibility(View.GONE);
                } else {
                    txtSemUsuarios.setVisibility(View.GONE);
                    recyclerUsuarios.setVisibility(View.VISIBLE);
                    adapter.setUsuarios(listaUsuarios);
                }
            }
            @Override public void onCancelled(DatabaseError error) { 
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                Log.e("Gerenciar", "Erro Firebase: " + error.getMessage());
            }
        };
        usandoFallbackFuncionariosGlobal = false;
        DatabaseReference refLeitura = funcionariosEmpresaRef != null ? funcionariosEmpresaRef : funcionariosRef;
        refLeitura.addValueEventListener(usuariosListener);
    }

    private void mostrarDialogCriarUsuario() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_criar_usuario, null);

        EditText edtNome = view.findViewById(R.id.edtNomeNovoUsuario);
        EditText edtEmail = view.findViewById(R.id.edtEmailNovoUsuario);
        EditText edtSenha = view.findViewById(R.id.edtSenhaNovoUsuario);
        EditText edtConfirmaSenha = view.findViewById(R.id.edtConfirmaSenhaNovoUsuario);
        EditText edtCpf = view.findViewById(R.id.edtCpfNovoUsuario);
        EditText edtTelefone = view.findViewById(R.id.edtTelefoneNovoUsuario);
        Spinner spCargo = view.findViewById(R.id.spinnerCargoNovoUsuario);
        Spinner spPlantao = view.findViewById(R.id.spinnerPlantaoNovoUsuario);
        Spinner spTurno = view.findViewById(R.id.spinnerTurnoNovoUsuario);
        Spinner spHorario = view.findViewById(R.id.spinnerHorarioNovoUsuario);
        Spinner spSetor = view.findViewById(R.id.spinnerSetorNovoUsuario);
        Spinner spUnidade = view.findViewById(R.id.spinnerUnidadeNovoUsuario);
        LinearLayout layoutPlantao = view.findViewById(R.id.layoutPlantaoNovoUsuario);
        TextView txtResumoAcesso = view.findViewById(R.id.txtResumoAcessoFuncionario);

        setupMascaras(edtCpf, edtTelefone);
        
        configurarSpinnersFuncionario(spCargo, spSetor, spTurno, spPlantao, spHorario);
        configurarSpinnerUnidades(spUnidade, null);

        AdapterView.OnItemSelectedListener listenerControle = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (spTurno == null || spCargo == null || spHorario == null || spPlantao == null) return;

                Object selectedTurno = spTurno.getSelectedItem();
                Object selectedCargo = spCargo.getSelectedItem();
                
                if (selectedTurno == null || selectedCargo == null) return;

                String turnoSel = selectedTurno.toString();
                String cargoSel = selectedCargo.toString();
                Cargo cargo = Cargo.fromString(cargoSel);
                atualizarResumoAcesso(txtResumoAcesso, cargo);

                if (turnoSel.equals("5X2") || (cargo != null && cargo.is5x2())) {
                    if (layoutPlantao != null) layoutPlantao.setVisibility(View.GONE);
                    spPlantao.setSelection(0);
                } else {
                    if (layoutPlantao != null) layoutPlantao.setVisibility(View.VISIBLE);
                }
                
                if (turnoSel.equals("MANHA")) spHorario.setSelection(0);
                else if (turnoSel.equals("NOITE")) spHorario.setSelection(1);
                else if (turnoSel.equals("5X2")) spHorario.setSelection(2);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };

        spTurno.setOnItemSelectedListener(listenerControle);
        spCargo.setOnItemSelectedListener(listenerControle);

        builder.setView(view).setTitle("Novo Funcionário").setPositiveButton("Criar", null).setNegativeButton("Sair", (d, w) -> d.dismiss());
        AlertDialog dialog = builder.create();
        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (spCargo.getSelectedItem() == null || spTurno.getSelectedItem() == null) {
                Toast.makeText(this, "Aguarde o carregamento das opções", Toast.LENGTH_SHORT).show();
                return;
            }

            String email = edtEmail.getText().toString().trim().toLowerCase();
            String senha = edtSenha.getText().toString().trim();
            String confirmaSenha = edtConfirmaSenha.getText().toString().trim();
            String cpf = ValidadorCPF.removerFormatacao(edtCpf.getText().toString());
            
            String nome = edtNome.getText().toString().trim();
            String telefone = ValidadorTelefone.removerFormatacao(edtTelefone.getText().toString());

            String erroValidacao = validarCadastroFuncionario(nome, email, senha, confirmaSenha, cpf, telefone);
            if (erroValidacao != null) {
                Toast.makeText(this, erroValidacao, Toast.LENGTH_SHORT).show();
                return;
            }

            if (existeFuncionarioComEmail(email, null)) {
                Toast.makeText(this, "Já existe funcionário com esse email", Toast.LENGTH_SHORT).show();
                return;
            }

            if (existeFuncionarioComCpf(cpf, null)) {
                Toast.makeText(this, "Já existe funcionário com esse CPF", Toast.LENGTH_SHORT).show();
                return;
            }

            Map<String, Object> data = new HashMap<>();
            data.put("nome", nome);
            data.put("email", email);
            data.put("cargo", spCargo.getSelectedItem().toString());
            data.put("turno", spTurno.getSelectedItem().toString());
            data.put("setor", spSetor.getSelectedItem().toString());
            data.put("cpf", cpf);
            data.put("telefone", telefone);
            data.put("empresaId", empresaIdAtual);
            data.put("empresaNome", empresaNomeAtual);
            data.put(FirebaseConstants.FIELD_UNIDADE_ID, obterUnidadeSelecionada(spUnidade, true));
            data.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, obterUnidadeCodigoSelecionada(spUnidade));
            data.put(FirebaseConstants.FIELD_UNIDADE_NOME, obterUnidadeNomeSelecionada(spUnidade));
            
            Object selectedHorario = spHorario.getSelectedItem();
            if (selectedHorario != null) {
                data.put("horario", normalizarHorario(selectedHorario));
            }
            
            if (layoutPlantao != null && layoutPlantao.getVisibility() == View.VISIBLE && spPlantao.getSelectedItemPosition() > 0) {
                data.put("plantao", spPlantao.getSelectedItem().toString());
            }

            executarCriacaoSegura(email, senha, data, dialog);
        });
    }

    private void executarCriacaoSegura(String email, String senha, Map<String, Object> dados, AlertDialog dialog) {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
        FirebaseOptions options = FirebaseApp.getInstance().getOptions();
        String tempAppName = "TempUserCreator_" + System.currentTimeMillis();
        FirebaseApp tempApp = FirebaseApp.initializeApp(this, options, tempAppName);
        FirebaseAuth tempAuth = FirebaseAuth.getInstance(tempApp);

        tempAuth.createUserWithEmailAndPassword(email, senha)
            .addOnCompleteListener(task -> {
                if (task.isSuccessful()) {
                    FirebaseUser createdUser = task.getResult().getUser();
                    if (createdUser == null) {
                        if (progressBar != null) progressBar.setVisibility(View.GONE);
                        tempApp.delete();
                        Toast.makeText(this, "O Firebase não retornou a conta criada.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    salvarDadosAtomicos(createdUser, dados, dialog, tempAuth, tempApp);
                } else {
                    if (progressBar != null) progressBar.setVisibility(View.GONE);
                    Toast.makeText(this, "Erro Auth: " + task.getException().getMessage(), Toast.LENGTH_LONG).show();
                    tempApp.delete();
                }
            });
    }

    private void salvarDadosAtomicos(FirebaseUser createdUser, Map<String, Object> d, AlertDialog dialog,
                                     FirebaseAuth tempAuth, FirebaseApp tempApp) {
        String uid = createdUser.getUid();
        Map<String, Object> updates = new HashMap<>();
        Map<String, Object> userNode = new HashMap<>();
        userNode.put("nome", d.get("nome"));
        userNode.put("email", d.get("email"));
        userNode.put("cargo", d.get("cargo"));
        userNode.put("turno", d.get("turno"));
        userNode.put("horario", d.get("horario"));
        userNode.put("setor", d.get("setor"));
        userNode.put("empresaId", d.containsKey("empresaId") ? d.get("empresaId") : empresaIdAtual);
        userNode.put("empresaNome", d.containsKey("empresaNome") ? d.get("empresaNome") : empresaNomeAtual);
        if (d.containsKey("plantao")) userNode.put("plantao", d.get("plantao"));
        if (d.containsKey(FirebaseConstants.FIELD_UNIDADE_ID)) userNode.put(FirebaseConstants.FIELD_UNIDADE_ID, d.get(FirebaseConstants.FIELD_UNIDADE_ID));
        if (d.containsKey(FirebaseConstants.FIELD_UNIDADE_CODIGO)) userNode.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, d.get(FirebaseConstants.FIELD_UNIDADE_CODIGO));
        if (d.containsKey(FirebaseConstants.FIELD_UNIDADE_NOME)) userNode.put(FirebaseConstants.FIELD_UNIDADE_NOME, d.get(FirebaseConstants.FIELD_UNIDADE_NOME));
        
        Cargo c = Cargo.fromString((String) d.get("cargo"));
        boolean gestor = c != null && c.isAdmin();
        userNode.put("tipo", gestor ? "admin" : "usuario");
        userNode.put("papel", gestor ? "GESTOR" : "FUNCIONARIO");
        userNode.put("perfil", PERFIL_FUNCIONARIO);
        userNode.put("funcionario", true);
        userNode.put("ativo", true);
        userNode.put("dataRegistro", System.currentTimeMillis());
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() != null) {
            userNode.put("criadoPor", auth.getCurrentUser().getUid());
        }

        Map<String, Object> funcNode = new HashMap<>(userNode);
        funcNode.put("cpf", d.get("cpf"));
        funcNode.put("telefone", d.get("telefone"));
        if (d.containsKey(FirebaseConstants.FIELD_UNIDADE_ID)) funcNode.put(FirebaseConstants.FIELD_UNIDADE_ID, d.get(FirebaseConstants.FIELD_UNIDADE_ID));
        if (d.containsKey(FirebaseConstants.FIELD_UNIDADE_CODIGO)) funcNode.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, d.get(FirebaseConstants.FIELD_UNIDADE_CODIGO));
        if (d.containsKey(FirebaseConstants.FIELD_UNIDADE_NOME)) funcNode.put(FirebaseConstants.FIELD_UNIDADE_NOME, d.get(FirebaseConstants.FIELD_UNIDADE_NOME));
        funcNode.put("ativo", true);
        funcNode.put("dataAdmissao", System.currentTimeMillis());
        funcNode.put("ultimaAtualizacao", System.currentTimeMillis());

        updates.put("/usuarios/" + uid, userNode);
        updates.put("/funcionarios/" + uid, funcNode);
        updates.put("/empresas/" + empresaIdAtual + "/usuarios/" + uid, funcNode);
        updates.put("/empresas/" + empresaIdAtual + "/funcionarios/" + uid, funcNode);

        FirebaseDatabase.getInstance().getReference().updateChildren(updates).addOnCompleteListener(task -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            if (task.isSuccessful()) {
                Toast.makeText(this, "Funcionário criado com sucesso!", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                tempAuth.signOut();
                tempApp.delete();
            } else {
                createdUser.delete().addOnCompleteListener(rollbackTask -> {
                    tempAuth.signOut();
                    tempApp.delete();
                    String detalhe = rollbackTask.isSuccessful()
                            ? "A conta incompleta foi removida automaticamente."
                            : "A conta incompleta precisa ser removida pelo servidor administrativo.";
                    Toast.makeText(this, "Erro ao salvar funcionário. " + detalhe, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void configurarSpinnersFuncionario(Spinner spCargo, Spinner spSetor, Spinner spTurno,
                                               Spinner spPlantao, Spinner spHorario) {
        spCargo.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, CARGOS_FUNCIONARIOS));
        spSetor.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, SETORES_PADRAO));
        spTurno.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, TURNOS_PADRAO));
        spPlantao.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, PLANTOES_PADRAO));
        spHorario.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, HORARIOS_PADRAO));
    }

    private void configurarSpinnerUnidades(Spinner spinner, String unidadeIdSelecionadaAtual) {
        List<String> opcoes = new ArrayList<>();
        opcoes.add("Selecione a unidade");
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, opcoes));

        if (empresaIdAtual == null || empresaIdAtual.trim().isEmpty()) return;

        EmpresaContext.empresaNodeRef(empresaIdAtual, "unidades")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(DataSnapshot snapshot) {
                        unidadeIdPorOpcao.clear();
                        unidadeCodigoPorOpcao.clear();
                        unidadeNomePorOpcao.clear();
                        primeiraUnidadeOpcao = null;
                        opcoes.clear();
                        opcoes.add("Selecione a unidade");

                        for (DataSnapshot unidadeSnap : snapshot.getChildren()) {
                            String nome = unidadeSnap.child("nome").getValue(String.class);
                            String unidadeId = unidadeSnap.child("id").getValue(String.class);
                            String codigo = unidadeSnap.child(FirebaseConstants.FIELD_UNIDADE_CODIGO).getValue(String.class);
                            if (nome == null || nome.trim().isEmpty()) {
                                nome = "Unidade";
                            }
                            if (unidadeId == null || unidadeId.trim().isEmpty()) {
                                unidadeId = unidadeSnap.getKey();
                            }
                            String codigoSeguro = codigo != null ? codigo : "";
                            String opcao = codigoSeguro.isEmpty() ? nome : nome + " - " + codigoSeguro;
                            opcoes.add(opcao);
                            unidadeIdPorOpcao.put(opcao, unidadeId);
                            unidadeCodigoPorOpcao.put(opcao, codigoSeguro);
                            unidadeNomePorOpcao.put(opcao, nome);
                            if (primeiraUnidadeOpcao == null) {
                                primeiraUnidadeOpcao = opcao;
                            }
                        }

                        ArrayAdapter<String> adapter = new ArrayAdapter<>(GerenciarUsuariosActivity.this,
                                android.R.layout.simple_spinner_dropdown_item, opcoes);
                        spinner.setAdapter(adapter);

                        if (unidadeIdSelecionadaAtual != null && !unidadeIdSelecionadaAtual.trim().isEmpty()) {
                            for (int i = 0; i < opcoes.size(); i++) {
                                String opcao = opcoes.get(i);
                                String unidadeId = unidadeIdPorOpcao.get(opcao);
                                if (unidadeIdSelecionadaAtual.equals(unidadeId)) {
                                    spinner.setSelection(i);
                                    break;
                                }
                            }
                        } else if (opcoes.size() > 1) {
                            spinner.setSelection(1);
                        }
                    }

                    @Override
                    public void onCancelled(DatabaseError error) {
                        Toast.makeText(GerenciarUsuariosActivity.this, "Não foi possível carregar as unidades", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private String obterUnidadeSelecionada(Spinner spinner, boolean usarPrimeiraSeVazia) {
        if (spinner == null || spinner.getSelectedItem() == null) {
            return null;
        }
        String nomeSelecionado = spinner.getSelectedItem().toString();
        if ("Selecione a unidade".equals(nomeSelecionado)) {
            if (usarPrimeiraSeVazia && primeiraUnidadeOpcao != null) {
                return unidadeIdPorOpcao.get(primeiraUnidadeOpcao);
            }
            return null;
        }
        return unidadeIdPorOpcao.get(nomeSelecionado);
    }

    private String obterUnidadeCodigoSelecionada(Spinner spinner) {
        if (spinner == null || spinner.getSelectedItem() == null) {
            return null;
        }
        String nomeSelecionado = spinner.getSelectedItem().toString();
        if ("Selecione a unidade".equals(nomeSelecionado)) {
            return null;
        }
        return unidadeCodigoPorOpcao.get(nomeSelecionado);
    }

    private String obterUnidadeNomeSelecionada(Spinner spinner) {
        if (spinner == null || spinner.getSelectedItem() == null) {
            return null;
        }
        String nomeSelecionado = spinner.getSelectedItem().toString();
        if ("Selecione a unidade".equals(nomeSelecionado)) {
            return null;
        }
        return unidadeNomePorOpcao.get(nomeSelecionado);
    }

    private String validarCadastroFuncionario(String nome, String email, String senha,
                                              String confirmaSenha, String cpf, String telefone) {
        if (!nomeValido(nome)) return "Informe nome e sobrenome";
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) return "Email inválido";
        if (senha.length() < 6) return "Senha precisa ter no mínimo 6 caracteres";
        if (!senha.equals(confirmaSenha)) return "As senhas não conferem";
        if (!ValidadorCPF.isValido(cpf)) return "CPF inválido";
        if (!ValidadorTelefone.isValido(telefone)) return "Telefone inválido";
        return null;
    }

    private String validarEdicaoFuncionario(String nome, String cpf, String telefone) {
        if (!nomeValido(nome)) return "Informe nome e sobrenome";
        if (!ValidadorCPF.isValido(cpf)) return "CPF inválido";
        if (!ValidadorTelefone.isValido(telefone)) return "Telefone inválido";
        return null;
    }

    private boolean nomeValido(String nome) {
        if (nome == null) return false;
        String[] partes = nome.trim().split("\\s+");
        return partes.length >= 2 && partes[0].length() >= 2 && partes[1].length() >= 2;
    }

    private boolean existeFuncionarioComEmail(String email, String uidIgnorado) {
        if (email == null) return false;
        for (Usuario usuario : listaUsuarios) {
            if (usuario == null || usuario.getEmail() == null) continue;
            if (uidIgnorado != null && uidIgnorado.equals(usuario.getUid())) continue;
            if (email.equalsIgnoreCase(usuario.getEmail())) return true;
        }
        return false;
    }

    private boolean existeFuncionarioComCpf(String cpf, String uidIgnorado) {
        if (cpf == null || cpf.isEmpty()) return false;
        for (Usuario usuario : listaUsuarios) {
            if (usuario == null || usuario.getCpf() == null) continue;
            if (uidIgnorado != null && uidIgnorado.equals(usuario.getUid())) continue;
            if (cpf.equals(ValidadorCPF.removerFormatacao(usuario.getCpf()))) return true;
        }
        return false;
    }

    private String getEmpresaIdParaUsuario(Usuario usuario) {
        if (usuario != null && usuario.getEmpresaId() != null && !usuario.getEmpresaId().trim().isEmpty()) {
            return EmpresaContext.normalizarEmpresaId(usuario.getEmpresaId());
        }
        return EmpresaContext.normalizarEmpresaId(empresaIdAtual);
    }

    private void setupMascaras(EditText cpf, EditText tel) {
        if (cpf == null || tel == null) return;
        cpf.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String d = s.toString().replaceAll("\\D", "");
                if (d.length() <= 11) {
                    cpf.removeTextChangedListener(this);
                    cpf.setText(ValidadorCPF.formatar(d));
                    cpf.setSelection(cpf.getText().length());
                    cpf.addTextChangedListener(this);
                }
            }
        });
        tel.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String d = s.toString().replaceAll("\\D", "");
                if (d.length() <= 11) {
                    tel.removeTextChangedListener(this);
                    tel.setText(ValidadorTelefone.formatar(d));
                    tel.setSelection(tel.getText().length());
                    tel.addTextChangedListener(this);
                }
            }
        });
    }

    @Override public void onEditarCargo(Usuario u) {
        if (u == null || u.getUid() == null) {
            Toast.makeText(this, "Funcionário inválido", Toast.LENGTH_SHORT).show();
            return;
        }
        mostrarDialogEditarFuncionario(u);
    }
    
    @Override public void onDeletarUsuario(Usuario u) {
        if (u == null || u.getUid() == null) {
            Toast.makeText(this, "Funcionário inválido", Toast.LENGTH_SHORT).show();
            return;
        }
        String acao = u.isAtivo() ? "desativar" : "reativar";
        new AlertDialog.Builder(this)
                .setTitle(u.isAtivo() ? "Desativar funcionário" : "Reativar funcionário")
                .setMessage("Confirmar " + acao + " " + u.getNome() + "?")
                .setPositiveButton("Sim", (d, w) -> atualizarStatusFuncionario(u, !u.isAtivo()))
                .setNegativeButton("Não", null)
                .show();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (usuariosListener != null) {
            if (funcionariosEmpresaRef != null) funcionariosEmpresaRef.removeEventListener(usuariosListener);
            funcionariosRef.removeEventListener(usuariosListener);
        }
    }

    private void mostrarDialogEditarFuncionario(Usuario usuario) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_criar_usuario, null);

        EditText edtNome = view.findViewById(R.id.edtNomeNovoUsuario);
        EditText edtEmail = view.findViewById(R.id.edtEmailNovoUsuario);
        LinearLayout layoutSenha = view.findViewById(R.id.layoutSenhaNovoUsuario);
        EditText edtCpf = view.findViewById(R.id.edtCpfNovoUsuario);
        EditText edtTelefone = view.findViewById(R.id.edtTelefoneNovoUsuario);
        Spinner spCargo = view.findViewById(R.id.spinnerCargoNovoUsuario);
        Spinner spPlantao = view.findViewById(R.id.spinnerPlantaoNovoUsuario);
        Spinner spTurno = view.findViewById(R.id.spinnerTurnoNovoUsuario);
        Spinner spHorario = view.findViewById(R.id.spinnerHorarioNovoUsuario);
        Spinner spSetor = view.findViewById(R.id.spinnerSetorNovoUsuario);
        Spinner spUnidade = view.findViewById(R.id.spinnerUnidadeNovoUsuario);
        LinearLayout layoutPlantao = view.findViewById(R.id.layoutPlantaoNovoUsuario);
        TextView txtResumoAcesso = view.findViewById(R.id.txtResumoAcessoFuncionario);

        setupMascaras(edtCpf, edtTelefone);

        configurarSpinnersFuncionario(spCargo, spSetor, spTurno, spPlantao, spHorario);
        configurarSpinnerUnidades(spUnidade, usuario.getUnidadeId());

        edtNome.setText(usuario.getNome());
        edtEmail.setText(usuario.getEmail());
        edtEmail.setEnabled(false);
        if (layoutSenha != null) layoutSenha.setVisibility(View.GONE);
        edtCpf.setText(ValidadorCPF.formatar(usuario.getCpf() != null ? usuario.getCpf() : ""));
        edtTelefone.setText(ValidadorTelefone.formatar(usuario.getTelefone() != null ? usuario.getTelefone() : ""));

        selecionarValor(spCargo, CARGOS_FUNCIONARIOS, usuario.getCargo());
        atualizarResumoAcesso(txtResumoAcesso, Cargo.fromString(usuario.getCargo()));
        selecionarValor(spSetor, SETORES_PADRAO, usuario.getSetor());
        selecionarValor(spTurno, TURNOS_PADRAO, usuario.getTurno());
        selecionarPlantao(spPlantao, usuario.getPlantao());
        selecionarHorario(spHorario, usuario.getHorario());

        AdapterView.OnItemSelectedListener listenerControle = criarListenerTurnoCargo(spTurno, spCargo, spHorario, spPlantao, layoutPlantao, txtResumoAcesso);
        spTurno.setOnItemSelectedListener(listenerControle);
        spCargo.setOnItemSelectedListener(listenerControle);

        builder.setView(view)
                .setTitle("Editar Funcionário")
                .setPositiveButton("Salvar", null)
                .setNegativeButton("Cancelar", (d, w) -> d.dismiss());
        AlertDialog dialog = builder.create();
        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String nome = edtNome.getText().toString().trim();
            String cpf = ValidadorCPF.removerFormatacao(edtCpf.getText().toString());
            String telefone = ValidadorTelefone.removerFormatacao(edtTelefone.getText().toString());

            String erroValidacao = validarEdicaoFuncionario(nome, cpf, telefone);
            if (erroValidacao != null) {
                Toast.makeText(this, erroValidacao, Toast.LENGTH_SHORT).show();
                return;
            }

            if (existeFuncionarioComCpf(cpf, usuario.getUid())) {
                Toast.makeText(this, "Já existe outro funcionário com esse CPF", Toast.LENGTH_SHORT).show();
                return;
            }

            Map<String, Object> dados = new HashMap<>();
            dados.put("nome", nome);
            dados.put("cargo", spCargo.getSelectedItem().toString());
            dados.put("turno", spTurno.getSelectedItem().toString());
            dados.put("setor", spSetor.getSelectedItem().toString());
            dados.put("cpf", cpf);
            dados.put("telefone", telefone);
            dados.put("empresaId", getEmpresaIdParaUsuario(usuario));
            dados.put("empresaNome", empresaNomeAtual);
            dados.put(FirebaseConstants.FIELD_UNIDADE_ID, obterUnidadeSelecionada(spUnidade, false));
            dados.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, obterUnidadeCodigoSelecionada(spUnidade));
            dados.put(FirebaseConstants.FIELD_UNIDADE_NOME, obterUnidadeNomeSelecionada(spUnidade));
            dados.put("horario", normalizarHorario(spHorario.getSelectedItem()));
            if (layoutPlantao != null && layoutPlantao.getVisibility() == View.VISIBLE && spPlantao.getSelectedItemPosition() > 0) {
                dados.put("plantao", spPlantao.getSelectedItem().toString());
            } else {
                dados.put("plantao", null);
            }

            salvarEdicaoFuncionario(usuario.getUid(), dados, dialog);
        });
    }

    private AdapterView.OnItemSelectedListener criarListenerTurnoCargo(Spinner spTurno, Spinner spCargo, Spinner spHorario,
                                                                       Spinner spPlantao, LinearLayout layoutPlantao,
                                                                       TextView txtResumoAcesso) {
        return new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (spTurno == null || spCargo == null || spHorario == null || spPlantao == null) return;
                Object selectedTurno = spTurno.getSelectedItem();
                Object selectedCargo = spCargo.getSelectedItem();
                if (selectedTurno == null || selectedCargo == null) return;

                String turnoSel = selectedTurno.toString();
                Cargo cargo = Cargo.fromString(selectedCargo.toString());
                atualizarResumoAcesso(txtResumoAcesso, cargo);
                if (turnoSel.equals("5X2") || (cargo != null && cargo.is5x2())) {
                    if (layoutPlantao != null) layoutPlantao.setVisibility(View.GONE);
                    spPlantao.setSelection(0);
                } else if (layoutPlantao != null) {
                    layoutPlantao.setVisibility(View.VISIBLE);
                }

                if (turnoSel.equals("MANHA")) spHorario.setSelection(0);
                else if (turnoSel.equals("NOITE")) spHorario.setSelection(1);
                else if (turnoSel.equals("5X2")) spHorario.setSelection(2);
            }

            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };
    }

    private void atualizarResumoAcesso(TextView txtResumoAcesso, Cargo cargo) {
        if (txtResumoAcesso == null) return;
        if (cargo != null && cargo.isAdmin()) {
            txtResumoAcesso.setText("Gerente: acesso de gestor para administrar funcionários, cardápio, estoque e compras.");
        } else if (cargo == Cargo.ESTOQUISTA) {
            txtResumoAcesso.setText("Estoquista: acesso ao dashboard de estoque, ingredientes e lista de compras.");
        } else if (cargo == Cargo.TECNICA) {
            txtResumoAcesso.setText("Técnica: acesso ao dashboard técnico, cardápio e rotinas da cozinha.");
        } else if (cargo != null && cargo.isLider()) {
            txtResumoAcesso.setText("Líder: acesso ao dashboard de liderança e acompanhamento da cozinha.");
        } else if (cargo != null && cargo.isCozinha()) {
            txtResumoAcesso.setText("Cozinha: acesso ao dashboard operacional da cozinha.");
        } else if (cargo == Cargo.COPEIRA || cargo == Cargo.COPEIRA_5X2 || cargo == Cargo.COPEIRO_NOTURNO) {
            txtResumoAcesso.setText("Copeiragem: acesso ao dashboard de copeira.");
        } else {
            txtResumoAcesso.setText("Acesso conforme o cargo selecionado.");
        }
    }

    private void salvarEdicaoFuncionario(String uid, Map<String, Object> dados, AlertDialog dialog) {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);

        Cargo c = Cargo.fromString((String) dados.get("cargo"));
        boolean gestor = c != null && c.isAdmin();
        dados.put("tipo", gestor ? "admin" : "usuario");
        dados.put("papel", gestor ? "GESTOR" : "FUNCIONARIO");
        dados.put("perfil", PERFIL_FUNCIONARIO);
        dados.put("funcionario", true);
        dados.put("ultimaAtualizacao", System.currentTimeMillis());

        Map<String, Object> usuarioUpdates = new HashMap<>(dados);
        usuarioUpdates.remove("cpf");
        usuarioUpdates.remove("telefone");
        usuarioUpdates.remove("ultimaAtualizacao");

        Map<String, Object> updates = new HashMap<>();
        for (Map.Entry<String, Object> entry : usuarioUpdates.entrySet()) {
            updates.put("/usuarios/" + uid + "/" + entry.getKey(), entry.getValue());
        }
        String empresaIdDestino = EmpresaContext.normalizarEmpresaId((String) dados.get("empresaId"));
        for (Map.Entry<String, Object> entry : dados.entrySet()) {
            updates.put("/funcionarios/" + uid + "/" + entry.getKey(), entry.getValue());
            updates.put("/empresas/" + empresaIdDestino + "/usuarios/" + uid + "/" + entry.getKey(), entry.getValue());
            updates.put("/empresas/" + empresaIdDestino + "/funcionarios/" + uid + "/" + entry.getKey(), entry.getValue());
        }

        FirebaseDatabase.getInstance().getReference().updateChildren(updates).addOnCompleteListener(task -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            if (task.isSuccessful()) {
                Toast.makeText(this, "Funcionário atualizado", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
            } else {
                Toast.makeText(this, "Erro ao atualizar: " + task.getException().getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void atualizarStatusFuncionario(Usuario usuario, boolean ativo) {
        String empresaIdDestino = getEmpresaIdParaUsuario(usuario);
        Map<String, Object> updates = new HashMap<>();
        updates.put("/usuarios/" + usuario.getUid() + "/ativo", ativo);
        updates.put("/funcionarios/" + usuario.getUid() + "/ativo", ativo);
        updates.put("/funcionarios/" + usuario.getUid() + "/ultimaAtualizacao", System.currentTimeMillis());
        updates.put("/empresas/" + empresaIdDestino + "/usuarios/" + usuario.getUid() + "/ativo", ativo);
        updates.put("/empresas/" + empresaIdDestino + "/usuarios/" + usuario.getUid() + "/ultimaAtualizacao", System.currentTimeMillis());
        updates.put("/empresas/" + empresaIdDestino + "/funcionarios/" + usuario.getUid() + "/ativo", ativo);
        updates.put("/empresas/" + empresaIdDestino + "/funcionarios/" + usuario.getUid() + "/ultimaAtualizacao", System.currentTimeMillis());

        FirebaseDatabase.getInstance().getReference().updateChildren(updates).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                Toast.makeText(this, ativo ? "Funcionário reativado" : "Funcionário desativado", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Erro ao alterar status", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void selecionarValor(Spinner spinner, String[] valores, String valorAtual) {
        if (valorAtual == null) return;
        for (int i = 0; i < valores.length; i++) {
            if (valorAtual.equalsIgnoreCase(valores[i])) {
                spinner.setSelection(i);
                return;
            }
        }
    }

    private void selecionarPlantao(Spinner spinner, String plantao) {
        if (plantao == null || plantao.trim().isEmpty()) {
            spinner.setSelection(0);
            return;
        }
        String[] valores = {"Nenhum", "Plantão A", "Plantão B"};
        selecionarValor(spinner, valores, plantao);
    }

    private void selecionarHorario(Spinner spinner, String horario) {
        if (horario == null) return;
        if (horario.startsWith("06:00-18:00")) spinner.setSelection(0);
        else if (horario.startsWith("18:00-06:00")) spinner.setSelection(1);
        else if (horario.startsWith("07:00-17:00")) spinner.setSelection(2);
    }

    private String normalizarHorario(Object selectedHorario) {
        if (selectedHorario == null) return null;
        String hRaw = selectedHorario.toString();
        return hRaw.substring(0, Math.min(hRaw.length(), 11));
    }
}
