package com.example.visualizadorapp;

import android.app.DatePickerDialog;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.PadroesOperacionais;
import com.example.visualizadorapp.utils.UnidadeCodeHelper;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

final class AjustesAdministrativos {
    private final AppCompatActivity activity;
    private final DatabaseReference database = FirebaseConstants.getDatabase().getReference();
    private final String empresaIdAtual;
    private final String empresaNomeAtual;
    private final String dataHoje = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());

    AjustesAdministrativos(AppCompatActivity activity, String empresa, String nome) {
        this.activity = activity;
        empresaIdAtual = empresa;
        empresaNomeAtual = nome;
    }

    private DatabaseReference empresaNode(String node) {
        return EmpresaContext.empresaNodeRef(empresaIdAtual, node);
    }

    void mostrarDialogGerenciarUnidades() {
        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_gerenciar_unidades, null);
        TextView txtUnidades = view.findViewById(R.id.txtUnidadesCadastradas);
        EditText edtNomeUnidade = view.findViewById(R.id.edtNomeUnidade);
        Spinner spinnerTipoUnidade = view.findViewById(R.id.spinnerTipoUnidade);
        ArrayAdapter<String> tiposAdapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, PadroesOperacionais.TIPOS_UNIDADE);
        tiposAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTipoUnidade.setAdapter(tiposAdapter);
        Button btnAdicionarUnidade = view.findViewById(R.id.btnAdicionarUnidade);
        ProgressBar progressBarUnidades = view.findViewById(R.id.progressBarUnidades);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Gerenciar unidades")
                .setView(view)
                .setNegativeButton("Fechar", null)
                .create();
        dialog.show();

        carregarUnidadesParaDialogo(txtUnidades, progressBarUnidades);

        btnAdicionarUnidade.setOnClickListener(v -> {
            String nomeUnidade = edtNomeUnidade.getText().toString().trim();
            String tipoUnidade = String.valueOf(spinnerTipoUnidade.getSelectedItem());
            if (nomeUnidade.isEmpty()) {
                Toast.makeText(activity, "Informe o nome da unidade", Toast.LENGTH_SHORT).show();
                return;
            }

            btnAdicionarUnidade.setEnabled(false);
            btnAdicionarUnidade.setText("Salvando...");

            String unidadeId = database.child(FirebaseConstants.NODE_EMPRESAS)
                    .child(empresaIdAtual)
                    .child("unidades")
                    .push()
                    .getKey();
            if (unidadeId == null) {
                btnAdicionarUnidade.setEnabled(true);
                btnAdicionarUnidade.setText("Adicionar unidade");
                Toast.makeText(activity, "Erro ao gerar unidade", Toast.LENGTH_SHORT).show();
                return;
            }

            String codigoUnidade = UnidadeCodeHelper.gerarCodigoUnidade(empresaNomeAtual, nomeUnidade);
            long agora = System.currentTimeMillis();
            Map<String, Object> unidade = new HashMap<>();
            unidade.put("id", unidadeId);
            unidade.put("nome", nomeUnidade);
            unidade.put("empresaId", empresaIdAtual);
            unidade.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, codigoUnidade);
            unidade.put("tipo", tipoUnidade);
            unidade.put("ativo", true);
            unidade.put("criadoEm", agora);

            Map<String, Object> codigoUnidadePayload = new HashMap<>();
            codigoUnidadePayload.put(FirebaseConstants.FIELD_EMPRESA_ID, empresaIdAtual);
            codigoUnidadePayload.put(FirebaseConstants.FIELD_UNIDADE_ID, unidadeId);
            codigoUnidadePayload.put(FirebaseConstants.FIELD_UNIDADE_CODIGO, codigoUnidade);
            codigoUnidadePayload.put(FirebaseConstants.FIELD_UNIDADE_NOME, nomeUnidade);
            codigoUnidadePayload.put("ativo", true);
            codigoUnidadePayload.put("criadoEm", agora);

            Map<String, Object> updates = new HashMap<>();
            updates.put("/" + FirebaseConstants.NODE_EMPRESAS + "/" + empresaIdAtual + "/unidades/" + unidadeId, unidade);
            updates.put("/" + FirebaseConstants.NODE_CODIGOS_UNIDADES + "/" + codigoUnidade, codigoUnidadePayload);

            database.updateChildren(updates).addOnSuccessListener(aVoid -> {
                edtNomeUnidade.setText("");
                spinnerTipoUnidade.setSelection(0);
                carregarUnidadesParaDialogo(txtUnidades, progressBarUnidades);
                Toast.makeText(activity, "Unidade criada com sucesso", Toast.LENGTH_SHORT).show();
                btnAdicionarUnidade.setEnabled(true);
                btnAdicionarUnidade.setText("Adicionar unidade");
            }).addOnFailureListener(e -> {
                btnAdicionarUnidade.setEnabled(true);
                btnAdicionarUnidade.setText("Adicionar unidade");
                Toast.makeText(activity, "Erro ao salvar unidade: " + e.getMessage(), Toast.LENGTH_LONG).show();
            });
        });
    }

    private void carregarUnidadesParaDialogo(TextView txtUnidades, ProgressBar progressBarUnidades) {
        if (progressBarUnidades != null) progressBarUnidades.setVisibility(View.VISIBLE);
        EmpresaContext.empresaNodeRef(empresaIdAtual, "unidades")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(DataSnapshot snapshot) {
                        StringBuilder builder = new StringBuilder();
                        if (snapshot.exists() && snapshot.getChildrenCount() > 0) {
                            for (DataSnapshot unidadeSnap : snapshot.getChildren()) {
                                String nome = unidadeSnap.child("nome").getValue(String.class);
                                String codigo = unidadeSnap.child(FirebaseConstants.FIELD_UNIDADE_CODIGO).getValue(String.class);
                                String tipo = unidadeSnap.child("tipo").getValue(String.class);
                                builder.append("• ")
                                        .append(nome != null ? nome : "Unidade")
                                        .append(" - ")
                                        .append(codigo != null ? codigo : "sem código");
                                if (tipo != null && !tipo.trim().isEmpty()) {
                                    builder.append(" (" + tipo + ")");
                                }
                                builder.append("\n");
                            }
                        } else {
                            builder.append("Nenhuma unidade cadastrada ainda.");
                        }
                        if (txtUnidades != null) {
                            txtUnidades.setText(builder.toString());
                        }
                        if (progressBarUnidades != null) progressBarUnidades.setVisibility(View.GONE);
                    }

                    @Override
                    public void onCancelled(DatabaseError error) {
                        if (txtUnidades != null) {
                            txtUnidades.setText("Não foi possível carregar as unidades.");
                        }
                        if (progressBarUnidades != null) progressBarUnidades.setVisibility(View.GONE);
                    }
                });
    }

    void abrirDialogCodigoEmpresa() {
        DatabaseReference empresaRef = database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual));

        empresaRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(DataSnapshot snapshot) {
                String codigoAtual = snapshot.child(FirebaseConstants.FIELD_CODIGO_CADASTRO).getValue(String.class);
                String nomeEmpresa = snapshot.child(FirebaseConstants.FIELD_EMPRESA_NOME).getValue(String.class);
                if (nomeEmpresa == null || nomeEmpresa.trim().isEmpty()) {
                    nomeEmpresa = snapshot.child("nome").getValue(String.class);
                }
                if (codigoAtual != null && !codigoAtual.trim().isEmpty()) {
                    mostrarDialogCodigoExistente(codigoAtual.trim());
                } else {
                    gerarCodigoEmpresaAntiga(nomeEmpresa);
                }
            }

            @Override
            public void onCancelled(DatabaseError error) {
                Toast.makeText(activity, "Não foi possível carregar a empresa.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void mostrarDialogCodigoExistente(String codigo) {
        new AlertDialog.Builder(activity)
                .setTitle("Código da empresa")
                .setMessage("Use este código no cadastro dos usuários:\n\n" + codigo)
                .setPositiveButton("OK", null)
                .show();
    }

    private void gerarCodigoEmpresaAntiga(String nomeEmpresa) {
        String codigo = gerarCodigoCadastroEmpresa(nomeEmpresa);
        long agora = System.currentTimeMillis();

        Map<String, Object> codigoEmpresa = new HashMap<>();
        codigoEmpresa.put(FirebaseConstants.FIELD_EMPRESA_ID, empresaIdAtual);
        codigoEmpresa.put(FirebaseConstants.FIELD_EMPRESA_NOME,
                nomeEmpresa != null && !nomeEmpresa.trim().isEmpty()
                        ? nomeEmpresa.trim() : EmpresaContext.EMPRESA_PADRAO_NOME);
        codigoEmpresa.put("ativo", true);
        codigoEmpresa.put("criadoEm", agora);
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            codigoEmpresa.put("criadoPor", FirebaseAuth.getInstance().getCurrentUser().getUid());
        }

        Map<String, Object> updates = new HashMap<>();
        updates.put("/" + FirebaseConstants.NODE_EMPRESAS + "/" + empresaIdAtual
                + "/" + FirebaseConstants.FIELD_CODIGO_CADASTRO, codigo);
        updates.put("/" + FirebaseConstants.NODE_CODIGOS_EMPRESA + "/" + codigo, codigoEmpresa);

        database.updateChildren(updates)
                .addOnSuccessListener(v -> mostrarDialogCodigoExistente(codigo))
                .addOnFailureListener(e -> Toast.makeText(activity,
                        "Erro ao gerar código: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private String gerarCodigoCadastroEmpresa(String nomeEmpresa) {
        String base = nomeEmpresa == null ? "EMP" : nomeEmpresa
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]", "");
        if (base.length() > 4) base = base.substring(0, 4);
        if (base.length() < 3) base = "EMP";
        String sufixo = UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 6)
                .toUpperCase(Locale.ROOT);
        return base + sufixo;
    }

    void abrirDialogConfigurarPlantao() {
        android.widget.LinearLayout layout = new android.widget.LinearLayout(activity);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(48, 32, 48, 16);

        android.widget.TextView lblInfo = new android.widget.TextView(activity);
        lblInfo.setText("Informe uma data de referência e qual plantão (A ou B) estava em serviço nesse dia.\n\nO sistema alternará automaticamente: A, B, A, B…");
        lblInfo.setTextSize(13);
        lblInfo.setPadding(0, 0, 0, 16);
        layout.addView(lblInfo);

        android.widget.EditText edtData = new android.widget.EditText(activity);
        edtData.setHint("Data (yyyy-MM-dd), ex: " + dataHoje);
        edtData.setText(dataHoje);
        edtData.setFocusable(false);
        edtData.setClickable(true);
        edtData.setOnClickListener(v -> abrirCalendarioPlantao(edtData));
        layout.addView(edtData);

        android.widget.RadioGroup rgPlantao = new android.widget.RadioGroup(activity);
        rgPlantao.setOrientation(android.widget.RadioGroup.HORIZONTAL);
        android.widget.RadioButton rbA = new android.widget.RadioButton(activity);
        rbA.setText("Plantão A");
        rbA.setId(android.view.View.generateViewId());
        android.widget.RadioButton rbB = new android.widget.RadioButton(activity);
        rbB.setText("Plantão B");
        rbB.setId(android.view.View.generateViewId());
        rgPlantao.addView(rbA);
        rgPlantao.addView(rbB);
        rbA.setChecked(true);
        rgPlantao.setPadding(0, 12, 0, 0);
        layout.addView(rgPlantao);

        empresaNode(FirebaseConstants.NODE_CONFIGURACOES).child("plantaoReferencia")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(DataSnapshot snap) {
                    if (snap.exists()) {
                        String dataAtual = snap.child("data").getValue(String.class);
                        String plantaoAtual = snap.child("plantao").getValue(String.class);
                        if (dataAtual != null) edtData.setText(dataAtual);
                        if ("B".equalsIgnoreCase(plantaoAtual)) rbB.setChecked(true);
                        else rbA.setChecked(true);
                    }
                }
                @Override public void onCancelled(DatabaseError e) {}
            });

        new AlertDialog.Builder(activity)
            .setTitle("⚙️ Referência de Plantão")
            .setView(layout)
            .setPositiveButton("Salvar", (dialog, which) -> {
                String data = edtData.getText().toString().trim();
                String plantao = rbB.isChecked() ? "B" : "A";
                if (!isDataIsoValida(data)) {
                    Toast.makeText(activity, "Selecione uma data de referência válida", Toast.LENGTH_SHORT).show();
                    return;
                }
                Map<String, Object> ref = new HashMap<>();
                ref.put("data", data);
                ref.put("plantao", plantao);
                empresaNode(FirebaseConstants.NODE_CONFIGURACOES).child("plantaoReferencia").setValue(ref)
                    .addOnSuccessListener(v2 -> Toast.makeText(activity,
                        "✓ Referência salva: " + data + " = Plantão " + plantao, Toast.LENGTH_SHORT).show())
                    .addOnFailureListener(e -> Toast.makeText(activity,
                        "Erro ao salvar: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    private void abrirCalendarioPlantao(EditText campo) {
        Calendar calendar = Calendar.getInstance();
        try {
            SimpleDateFormat formato = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
            formato.setLenient(false);
            Date atual = formato.parse(campo.getText().toString());
            if (atual != null) calendar.setTime(atual);
        } catch (Exception ignored) {
        }
        new DatePickerDialog(activity, (view, year, month, day) -> {
            Calendar escolhida = Calendar.getInstance();
            escolhida.set(year, month, day);
            campo.setText(new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                    .format(escolhida.getTime()));
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private boolean isDataIsoValida(String data) {
        if (data == null || !data.matches("\\d{4}-\\d{2}-\\d{2}")) return false;
        try {
            SimpleDateFormat formato = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
            formato.setLenient(false);
            return formato.parse(data) != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    void abrirDialogPublicarAtualizacao() {
        android.widget.LinearLayout layout = new android.widget.LinearLayout(activity);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(48, 32, 48, 16);

        final EditText edtVersionCode = new EditText(activity);
        edtVersionCode.setHint("versionCode (ex: 2)");
        edtVersionCode.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        layout.addView(edtVersionCode);

        final EditText edtVersionName = new EditText(activity);
        edtVersionName.setHint("versionName (ex: 1.1)");
        layout.addView(edtVersionName);

        final EditText edtDownloadUrl = new EditText(activity);
        edtDownloadUrl.setHint("URL de download do APK");
        layout.addView(edtDownloadUrl);

        final android.widget.CheckBox chkObrigatorio = new android.widget.CheckBox(activity);
        chkObrigatorio.setText("Atualização obrigatória");
        layout.addView(chkObrigatorio);

        // Carregar valores atuais
        database.child("configuracoes").child("versao")
            .addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@androidx.annotation.NonNull DataSnapshot snapshot) {
                    if (snapshot.child("versionCode").getValue(Long.class) != null)
                        edtVersionCode.setText(String.valueOf(snapshot.child("versionCode").getValue(Long.class)));
                    if (snapshot.child("versionName").getValue(String.class) != null)
                        edtVersionName.setText(snapshot.child("versionName").getValue(String.class));
                    if (snapshot.child("downloadUrl").getValue(String.class) != null)
                        edtDownloadUrl.setText(snapshot.child("downloadUrl").getValue(String.class));
                    if (Boolean.TRUE.equals(snapshot.child("obrigatorio").getValue(Boolean.class)))
                        chkObrigatorio.setChecked(true);
                }
                @Override
                public void onCancelled(@androidx.annotation.NonNull DatabaseError error) {}
            });

        new AlertDialog.Builder(activity)
            .setTitle("📦 Publicar nova versão")
            .setView(layout)
            .setPositiveButton("Salvar", (d, w) -> {
                String codeStr = edtVersionCode.getText().toString().trim();
                String name = edtVersionName.getText().toString().trim();
                String url = edtDownloadUrl.getText().toString().trim();
                if (codeStr.isEmpty() || url.isEmpty()) {
                    Toast.makeText(activity, "Preencha o versionCode e a URL.", Toast.LENGTH_SHORT).show();
                    return;
                }
                Map<String, Object> versao = new HashMap<>();
                versao.put("versionCode", Long.parseLong(codeStr));
                versao.put("versionName", name);
                versao.put("downloadUrl", url);
                versao.put("obrigatorio", chkObrigatorio.isChecked());
                database.child("configuracoes").child("versao").setValue(versao)
                    .addOnSuccessListener(v -> Toast.makeText(activity,
                        "✅ Versão publicada! Usuários serão notificados ao abrir o app.", Toast.LENGTH_LONG).show())
                    .addOnFailureListener(e -> Toast.makeText(activity,
                        "Erro: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }
}
