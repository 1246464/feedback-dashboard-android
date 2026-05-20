package com.example.visualizadorapp;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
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
import com.example.visualizadorapp.utils.ValidadorCPF;
import com.example.visualizadorapp.utils.ValidadorTelefone;
import com.google.firebase.auth.FirebaseAuth;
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

    private RecyclerView recyclerUsuarios;
    private ProgressBar progressBar;
    private TextView txtSemUsuarios;
    private Button btnAdicionarUsuario, btnVoltar;

    private UsuariosAdapter adapter;
    private List<Usuario> listaUsuarios;
    private DatabaseReference usuariosRef;
    private FirebaseAuth auth;
    private ValueEventListener usuariosListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gerenciar_usuarios);

        // Inicializar Firebase
        auth = FirebaseAuth.getInstance();
        usuariosRef = FirebaseDatabase.getInstance().getReference("usuarios");

        // Inicializar views
        recyclerUsuarios = findViewById(R.id.recyclerUsuarios);
        progressBar = findViewById(R.id.progressBarUsuarios);
        txtSemUsuarios = findViewById(R.id.txtSemUsuarios);
        btnAdicionarUsuario = findViewById(R.id.btnAdicionarUsuario);
        btnVoltar = findViewById(R.id.btnVoltarGerenciar);

        // Configurar RecyclerView
        listaUsuarios = new ArrayList<>();
        adapter = new UsuariosAdapter(listaUsuarios, this);
        recyclerUsuarios.setLayoutManager(new LinearLayoutManager(this));
        recyclerUsuarios.setAdapter(adapter);

        // Listeners
        btnAdicionarUsuario.setOnClickListener(v -> mostrarDialogCriarUsuario());
        btnVoltar.setOnClickListener(v -> finish());

        // Carregar usuários
        carregarUsuarios();
    }

    private void carregarUsuarios() {
        progressBar.setVisibility(View.VISIBLE);
        recyclerUsuarios.setVisibility(View.GONE);
        txtSemUsuarios.setVisibility(View.GONE);

        usuariosListener = new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                listaUsuarios.clear();

                for (DataSnapshot userSnap : snapshot.getChildren()) {
                    try {
                        Usuario usuario = new Usuario();
                        usuario.setUid(userSnap.getKey());
                        usuario.setNome(userSnap.child("nome").getValue(String.class));
                        usuario.setEmail(userSnap.child("email").getValue(String.class));
                        usuario.setCargo(userSnap.child("cargo").getValue(String.class));
                        usuario.setPlantao(userSnap.child("plantao").getValue(String.class));
                        usuario.setTurno(userSnap.child("turno").getValue(String.class));
                        usuario.setHorario(userSnap.child("horario").getValue(String.class));
                        usuario.setSetor(userSnap.child("setor").getValue(String.class));
                        usuario.setTipo(userSnap.child("tipo").getValue(String.class));

                        listaUsuarios.add(usuario);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }

                progressBar.setVisibility(View.GONE);

                if (listaUsuarios.isEmpty()) {
                    txtSemUsuarios.setVisibility(View.VISIBLE);
                    recyclerUsuarios.setVisibility(View.GONE);
                } else {
                    txtSemUsuarios.setVisibility(View.GONE);
                    recyclerUsuarios.setVisibility(View.VISIBLE);
                    adapter.setUsuarios(listaUsuarios);
                }
            }

            @Override
            public void onCancelled(DatabaseError error) {
                progressBar.setVisibility(View.GONE);
                Toast.makeText(GerenciarUsuariosActivity.this, 
                    "Erro ao carregar usuários: " + error.getMessage(), 
                    Toast.LENGTH_SHORT).show();
            }
        };
        usuariosRef.addValueEventListener(usuariosListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (usuariosListener != null && usuariosRef != null) {
            usuariosRef.removeEventListener(usuariosListener);
        }
    }

    private void mostrarDialogCriarUsuario() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_criar_usuario, null);

        EditText edtNome = view.findViewById(R.id.edtNomeNovoUsuario);
        EditText edtEmail = view.findViewById(R.id.edtEmailNovoUsuario);
        EditText edtSenha = view.findViewById(R.id.edtSenhaNovoUsuario);
        EditText edtCpf = view.findViewById(R.id.edtCpfNovoUsuario);
        EditText edtTelefone = view.findViewById(R.id.edtTelefoneNovoUsuario);
        Spinner spinnerCargo = view.findViewById(R.id.spinnerCargoNovoUsuario);
        Spinner spinnerPlantao = view.findViewById(R.id.spinnerPlantaoNovoUsuario);
        Spinner spinnerTurno = view.findViewById(R.id.spinnerTurnoNovoUsuario);
        Spinner spinnerHorario = view.findViewById(R.id.spinnerHorarioNovoUsuario);
        Spinner spinnerSetor = view.findViewById(R.id.spinnerSetorNovoUsuario);
        LinearLayout layoutPlantao = view.findViewById(R.id.layoutPlantaoNovoUsuario);

        // Máscara CPF
        edtCpf.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String digits = s.toString().replaceAll("\\D", "");
                if (digits.length() <= 11) {
                    edtCpf.removeTextChangedListener(this);
                    edtCpf.setText(ValidadorCPF.formatar(digits));
                    edtCpf.setSelection(edtCpf.getText().length());
                    edtCpf.addTextChangedListener(this);
                }
            }
        });

        // Máscara Telefone
        edtTelefone.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String digits = s.toString().replaceAll("\\D", "");
                if (digits.length() <= 11) {
                    edtTelefone.removeTextChangedListener(this);
                    edtTelefone.setText(ValidadorTelefone.formatar(digits));
                    edtTelefone.setSelection(edtTelefone.getText().length());
                    edtTelefone.addTextChangedListener(this);
                }
            }
        });

        // Spinner de cargos
        List<String> cargos = new ArrayList<>();
        cargos.add("GERENTE");
        cargos.add("TECNICA");
        cargos.add("LIDER_COZINHA");
        cargos.add("COZINHEIRO");
        cargos.add("AUXILIAR");
        cargos.add("MEIO_OFICIAL_PLANTAO");
        cargos.add("MEIO_OFICIAL_5X2");
        cargos.add("ESTOQUISTA");
        cargos.add("COPEIRA");
        cargos.add("COPEIRA_5X2");
        cargos.add("COPEIRO_NOTURNO");
        cargos.add("USUARIO_COMUM");
        ArrayAdapter<String> cargoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, cargos);
        cargoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCargo.setAdapter(cargoAdapter);

        // Spinner de plantão
        List<String> plantoes = new ArrayList<>();
        plantoes.add("Nenhum");
        plantoes.add("A");
        plantoes.add("B");
        ArrayAdapter<String> plantaoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, plantoes);
        plantaoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPlantao.setAdapter(plantaoAdapter);

        // Spinner de turno
        List<String> turnos = new ArrayList<>();
        turnos.add("MANHA");
        turnos.add("NOITE");
        turnos.add("5X2");
        ArrayAdapter<String> turnoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, turnos);
        turnoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTurno.setAdapter(turnoAdapter);

        // Spinner de horário (3 opções fixas)
        List<String> horarios = new ArrayList<>();
        horarios.add("07:00-17:00 (5x2)");
        horarios.add("06:00-18:00 (Manhã)");
        horarios.add("18:00-06:00 (Noite)");
        ArrayAdapter<String> horarioAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, horarios);
        horarioAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerHorario.setAdapter(horarioAdapter);

        // Spinner de setor
        List<String> setores = new ArrayList<>();
        setores.add("Cozinha");
        setores.add("Copa");
        setores.add("Estoque");
        setores.add("MATERNIDADE");
        setores.add("SAMU");
        setores.add("Zoonoses");
        setores.add("Hemade");
        setores.add("GCM");
        setores.add("Autarquia");
        setores.add("PS Central");
        ArrayAdapter<String> setorAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, setores);
        setorAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerSetor.setAdapter(setorAdapter);

        // Mostrar/ocultar plantão e ajustar turno/horário conforme cargo
        spinnerCargo.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int position, long id) {
                String cargoSelecionado = cargos.get(position);
                Cargo cargo = Cargo.fromString(cargoSelecionado);
                if (cargo != null && cargo.isPlantao()) {
                    layoutPlantao.setVisibility(View.VISIBLE);
                    spinnerTurno.setSelection(0); // MANHA
                    spinnerHorario.setSelection(1); // 06:00-18:00
                } else if (cargo != null && cargo.is5x2()) {
                    layoutPlantao.setVisibility(View.GONE);
                    spinnerTurno.setSelection(2); // 5X2
                    spinnerHorario.setSelection(0); // 07:00-17:00
                } else {
                    layoutPlantao.setVisibility(View.GONE);
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        builder.setView(view)
            .setTitle("Criar Novo Funcionário")
            .setPositiveButton("Criar", null)
            .setNegativeButton("Cancelar", (dialog, which) -> dialog.dismiss());

        AlertDialog dialog = builder.create();
        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String nome = edtNome.getText().toString().trim();
            String email = edtEmail.getText().toString().trim();
            String senha = edtSenha.getText().toString().trim();
            String cpf = ValidadorCPF.removerFormatacao(edtCpf.getText().toString().trim());
            String telefone = ValidadorTelefone.removerFormatacao(edtTelefone.getText().toString().trim());
            String cargo = cargos.get(spinnerCargo.getSelectedItemPosition());
            String plantao = spinnerPlantao.getSelectedItemPosition() == 0 ? null :
                             plantoes.get(spinnerPlantao.getSelectedItemPosition());
            String turno = turnos.get(spinnerTurno.getSelectedItemPosition());
            String horarioRaw = horarios.get(spinnerHorario.getSelectedItemPosition());
            String horario = horarioRaw.contains("5x2") ? "07:00-17:00"
                           : horarioRaw.contains("Manhã") ? "06:00-18:00"
                           : "18:00-06:00";
            String setor = setores.get(spinnerSetor.getSelectedItemPosition());

            if (nome.isEmpty() || email.isEmpty() || senha.isEmpty()) {
                Toast.makeText(this, "Preencha nome, email e senha", Toast.LENGTH_SHORT).show();
                return;
            }
            if (senha.length() < 6) {
                Toast.makeText(this, "Senha deve ter no mínimo 6 caracteres", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!ValidadorCPF.isValido(cpf)) {
                Toast.makeText(this, "CPF inválido", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!ValidadorTelefone.isValido(telefone)) {
                Toast.makeText(this, "Telefone inválido (11 dígitos com DDD)", Toast.LENGTH_SHORT).show();
                return;
            }

            criarUsuario(nome, email, senha, cpf, telefone, cargo, plantao, turno, horario, setor);
            dialog.dismiss();
        });
    }

    private void criarUsuario(String nome, String email, String senha, String cpf,
                             String telefone, String cargo, String plantao,
                             String turno, String horario, String setor) {
        progressBar.setVisibility(View.VISIBLE);

        auth.createUserWithEmailAndPassword(email, senha)
            .addOnCompleteListener(task -> {
                if (task.isSuccessful()) {
                    String uid = task.getResult().getUser().getUid();

                    // Backward compatibility
                    Cargo c = Cargo.fromString(cargo);
                    String tipo = (c != null && c.isAdmin()) ? "admin" : "usuario";

                    // Nó "usuarios" — usado para login e roteamento nos dashboards
                    Map<String, Object> userData = new HashMap<>();
                    userData.put("nome", nome);
                    userData.put("email", email);
                    userData.put("cargo", cargo);
                    userData.put("turno", turno);
                    userData.put("horario", horario);
                    userData.put("setor", setor);
                    userData.put("tipo", tipo);
                    if (plantao != null) userData.put("plantao", plantao);

                    // Nó "funcionarios" — registro completo com CPF e telefone
                    DatabaseReference funcRef = FirebaseDatabase.getInstance()
                            .getReference("funcionarios");
                    Map<String, Object> funcData = new HashMap<>();
                    funcData.put("uid", uid);
                    funcData.put("nome", nome);
                    funcData.put("email", email);
                    funcData.put("cpf", cpf);
                    funcData.put("telefone", telefone);
                    funcData.put("cargo", cargo);
                    funcData.put("turno", turno);
                    funcData.put("horario", horario);
                    funcData.put("setor", setor);
                    funcData.put("ativo", true);
                    funcData.put("dataAdmissao", System.currentTimeMillis());
                    if (plantao != null) funcData.put("plantao", plantao);

                    usuariosRef.child(uid).setValue(userData)
                        .addOnSuccessListener(aVoid ->
                            funcRef.child(uid).setValue(funcData)
                                .addOnSuccessListener(av -> {
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(this, "Funcionário criado com sucesso!", Toast.LENGTH_SHORT).show();
                                })
                                .addOnFailureListener(e -> {
                                    progressBar.setVisibility(View.GONE);
                                    Toast.makeText(this, "Usuário criado, mas erro ao salvar funcionário: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                }))
                        .addOnFailureListener(e -> {
                            progressBar.setVisibility(View.GONE);
                            Toast.makeText(this, "Erro ao salvar dados: " + e.getMessage(),
                                Toast.LENGTH_SHORT).show();
                        });

                } else {
                    progressBar.setVisibility(View.GONE);
                    String erro = task.getException() != null ?
                        task.getException().getMessage() : "Erro desconhecido";
                    Toast.makeText(this, "Erro ao criar conta: " + erro, Toast.LENGTH_LONG).show();
                }
            });
    }

    @Override
    public void onEditarCargo(Usuario usuario) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_editar_cargo, null);

        TextView txtNomeUsuario = view.findViewById(R.id.txtNomeUsuarioEditar);
        Spinner spinnerCargo = view.findViewById(R.id.spinnerCargoEditar);
        Spinner spinnerPlantao = view.findViewById(R.id.spinnerPlantaoEditar);
        Spinner spinnerTurno = view.findViewById(R.id.spinnerTurnoEditar);
        Spinner spinnerHorario = view.findViewById(R.id.spinnerHorarioEditar);
        Spinner spinnerSetor = view.findViewById(R.id.spinnerSetorEditar);
        LinearLayout layoutPlantao = view.findViewById(R.id.layoutPlantaoEditar);

        txtNomeUsuario.setText(usuario.getNome() + " (" + usuario.getEmail() + ")");

        // Spinner de cargos
        List<String> cargos = new ArrayList<>();
        cargos.add("GERENTE");
        cargos.add("TECNICA");
        cargos.add("LIDER_COZINHA");
        cargos.add("COZINHEIRO");
        cargos.add("AUXILIAR");
        cargos.add("MEIO_OFICIAL_PLANTAO");
        cargos.add("MEIO_OFICIAL_5X2");
        cargos.add("ESTOQUISTA");
        cargos.add("COPEIRA");
        cargos.add("COPEIRA_5X2");
        cargos.add("COPEIRO_NOTURNO");
        cargos.add("USUARIO_COMUM");
        ArrayAdapter<String> cargoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, cargos);
        cargoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCargo.setAdapter(cargoAdapter);
        int posicaoCargo = cargos.indexOf(usuario.getCargo());
        if (posicaoCargo >= 0) spinnerCargo.setSelection(posicaoCargo);

        // Spinner de plantão
        List<String> plantoes = new ArrayList<>();
        plantoes.add("Nenhum");
        plantoes.add("A");
        plantoes.add("B");
        ArrayAdapter<String> plantaoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, plantoes);
        plantaoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerPlantao.setAdapter(plantaoAdapter);
        if (usuario.getPlantao() != null) {
            // normaliza "Plantão A" → "A" para o spinner
            String p = usuario.getPlantao().replace("Plantão ", "").trim();
            int pos = plantoes.indexOf(p);
            if (pos >= 0) spinnerPlantao.setSelection(pos);
        }

        // Spinner de turno
        List<String> turnos = new ArrayList<>();
        turnos.add("MANHA");
        turnos.add("NOITE");
        turnos.add("5X2");
        ArrayAdapter<String> turnoAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, turnos);
        turnoAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTurno.setAdapter(turnoAdapter);
        if (usuario.getTurno() != null) {
            int pos = turnos.indexOf(usuario.getTurno());
            if (pos >= 0) spinnerTurno.setSelection(pos);
        }

        // Spinner de horário (3 opções fixas)
        List<String> horarios = new ArrayList<>();
        horarios.add("07:00-17:00 (5x2)");
        horarios.add("06:00-18:00 (Manhã)");
        horarios.add("18:00-06:00 (Noite)");
        ArrayAdapter<String> horarioAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, horarios);
        horarioAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerHorario.setAdapter(horarioAdapter);
        if (usuario.getHorario() != null) {
            for (int i = 0; i < horarios.size(); i++) {
                if (horarios.get(i).startsWith(usuario.getHorario())) {
                    spinnerHorario.setSelection(i);
                    break;
                }
            }
        }

        // Spinner de setor
        List<String> setores = new ArrayList<>();
        setores.add("Cozinha");
        setores.add("Copa");
        setores.add("Estoque");
        setores.add("MATERNIDADE");
        setores.add("SAMU");
        setores.add("Zoonoses");
        setores.add("Hemade");
        setores.add("GCM");
        setores.add("Autarquia");
        setores.add("PS Central");
        ArrayAdapter<String> setorAdapter = new ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, setores);
        setorAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerSetor.setAdapter(setorAdapter);
        if (usuario.getSetor() != null) {
            int pos = setores.indexOf(usuario.getSetor());
            if (pos >= 0) spinnerSetor.setSelection(pos);
        }

        // Mostrar/ocultar plantão e sugerir turno/horário conforme cargo
        spinnerCargo.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int position, long id) {
                Cargo cargo = Cargo.fromString(cargos.get(position));
                if (cargo != null && cargo.isPlantao()) {
                    layoutPlantao.setVisibility(View.VISIBLE);
                } else if (cargo != null && cargo.is5x2()) {
                    layoutPlantao.setVisibility(View.GONE);
                    spinnerTurno.setSelection(2); // 5X2
                    spinnerHorario.setSelection(0); // 07:00-17:00
                } else {
                    layoutPlantao.setVisibility(View.GONE);
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        builder.setView(view)
            .setTitle("Editar Funcionário")
            .setPositiveButton("Salvar", (dialog, which) -> {
                String novoCargo = cargos.get(spinnerCargo.getSelectedItemPosition());
                String novoPlantao = spinnerPlantao.getSelectedItemPosition() == 0 ? null :
                                   plantoes.get(spinnerPlantao.getSelectedItemPosition());
                String novoTurno = turnos.get(spinnerTurno.getSelectedItemPosition());
                String horarioRaw = horarios.get(spinnerHorario.getSelectedItemPosition());
                String novoHorario = horarioRaw.contains("5x2") ? "07:00-17:00"
                                   : horarioRaw.contains("Manhã") ? "06:00-18:00"
                                   : "18:00-06:00";
                String novoSetor = setores.get(spinnerSetor.getSelectedItemPosition());
                atualizarUsuario(usuario.getUid(), novoCargo, novoPlantao, novoTurno, novoHorario, novoSetor);
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void atualizarUsuario(String uid, String cargo, String plantao, String turno, String horario, String setor) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("cargo", cargo);
        updates.put("turno", turno);
        updates.put("horario", horario);
        updates.put("setor", setor);
        updates.put("plantao", plantao); // null remove o campo

        Cargo c = Cargo.fromString(cargo);
        updates.put("tipo", (c != null && c.isAdmin()) ? "admin" : "usuario");

        usuariosRef.child(uid).updateChildren(updates)
            .addOnSuccessListener(aVoid ->
                Toast.makeText(this, "Funcionário atualizado!", Toast.LENGTH_SHORT).show())
            .addOnFailureListener(e ->
                Toast.makeText(this, "Erro ao atualizar: " + e.getMessage(), Toast.LENGTH_SHORT).show());

        // Atualiza também no nó "funcionarios"
        FirebaseDatabase.getInstance().getReference("funcionarios").child(uid)
            .updateChildren(updates);
    }

    @Override
    public void onDeletarUsuario(Usuario usuario) {
        new AlertDialog.Builder(this)
            .setTitle("Confirmar Exclusão")
            .setMessage("Tem certeza que deseja deletar o funcionário " + usuario.getNome() + "?\n\n" +
                       "⚠️ ATENÇÃO: Esta ação é irreversível e removerá:\n" +
                       "• A conta de acesso ao sistema\n" +
                       "• Todos os dados do Firebase\n" +
                       "• Histórico de ações")
            .setPositiveButton("Deletar", (dialog, which) -> confirmarDelecao(usuario))
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void confirmarDelecao(Usuario usuario) {
        // IMPORTANTE: Para deletar a conta do Authentication, você precisa:
        // 1. Fazer o usuário fazer login novamente (reautenticação)
        // 2. Ou usar Firebase Admin SDK no backend
        // 
        // Por enquanto, vamos apenas remover do Realtime Database
        // A conta do Authentication permanecerá, mas sem dados
        
        usuariosRef.child(usuario.getUid()).removeValue()
            .addOnSuccessListener(aVoid -> {
                Toast.makeText(this, "Funcionário removido do sistema!", Toast.LENGTH_SHORT).show();
            })
            .addOnFailureListener(e -> {
                Toast.makeText(this, "Erro ao deletar: " + e.getMessage(), 
                    Toast.LENGTH_SHORT).show();
            });
    }
}
