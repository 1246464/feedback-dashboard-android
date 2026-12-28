package com.example.visualizadorapp;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.NotificationHelper;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Fluxo protegido de solicitação, aprovação e atendimento de refeições extras. */
public class SolicitacoesRefeicaoActivity extends AppCompatActivity {
    public static final String EXTRA_PEDIDO = "pedido_refeicao";

    private final List<DataSnapshot> visibleRequests = new ArrayList<>();
    private final Set<String> knownRequestIds = new HashSet<>();
    private DatabaseReference root;
    private DatabaseReference requestsRef;
    private DataSnapshot userSnapshot;
    private String uid;
    private String userName;
    private String cargo;
    private String empresaId;
    private String unidadeId;
    private String unidadeNome;
    private String setorId;
    private String setorNome;
    private String plantao;
    private boolean approvalRequired = true;
    private boolean canCreate;
    private boolean canApprove;
    private boolean canAttend;
    private boolean canManage;
    private boolean firstQueueLoad = true;

    private DatabaseReference configRef;
    private ValueEventListener configListener;
    private Query queueQuery;
    private ValueEventListener queueListener;

    private Button btnNew;
    private ProgressBar progress;
    private LinearLayout list;
    private TextView context;
    private TextView empty;
    private TextView pending;
    private TextView ready;
    private TextView served;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_solicitacoes_refeicao);
        FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
        if (current == null) {
            finish();
            return;
        }
        uid = current.getUid();
        root = FirebaseConstants.getDatabase().getReference();
        bindViews();
        findViewById(R.id.btnMealRequestBack).setOnClickListener(v -> finish());
        btnNew.setOnClickListener(v -> showCreateDialog());
        loadUserAndConfiguration();
    }

    private void bindViews() {
        btnNew = findViewById(R.id.btnNewMealRequest);
        progress = findViewById(R.id.progressMealRequests);
        list = findViewById(R.id.mealRequestList);
        context = findViewById(R.id.txtMealRequestContext);
        empty = findViewById(R.id.txtMealRequestEmpty);
        pending = findViewById(R.id.txtMealRequestPending);
        ready = findViewById(R.id.txtMealRequestReady);
        served = findViewById(R.id.txtMealRequestServed);
    }

    private void loadUserAndConfiguration() {
        root.child(FirebaseConstants.NODE_USUARIOS).child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (isFinishing() || isDestroyed()) return;
                        if (!snapshot.exists()) {
                            showFatal("Perfil de usuário não encontrado.");
                            return;
                        }
                        userSnapshot = snapshot;
                        empresaId = EmpresaContext.normalizarEmpresaId(text(snapshot, FirebaseConstants.FIELD_EMPRESA_ID));
                        unidadeId = first(text(snapshot, FirebaseConstants.FIELD_UNIDADE_ID), text(snapshot, FirebaseConstants.FIELD_UNIDADE_CODIGO));
                        unidadeNome = first(text(snapshot, FirebaseConstants.FIELD_UNIDADE_NOME), "Unidade");
                        setorNome = first(text(snapshot, FirebaseConstants.FIELD_SETOR), "Não informado");
                        plantao = first(text(snapshot, FirebaseConstants.FIELD_PLANTAO), text(snapshot, FirebaseConstants.FIELD_HORARIO), "Não informado");
                        cargo = text(snapshot, FirebaseConstants.FIELD_CARGO);
                        userName = first(text(snapshot, FirebaseConstants.FIELD_NOME), "Usuário");
                        canApprove = PermissaoAcesso.permitido(snapshot, PermissaoAcesso.SOLICITACOES_REFEICAO_APROVAR, cargo);
                        canAttend = PermissaoAcesso.permitido(snapshot, PermissaoAcesso.SOLICITACOES_REFEICAO_ATENDER, cargo);
                        canManage = PermissaoAcesso.permitido(snapshot, PermissaoAcesso.SOLICITACOES_REFEICAO_GERENCIAR, cargo);
                        loadConfiguration();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        showFatal("Não foi possível validar seu acesso.");
                    }
                });
    }

    private void loadConfiguration() {
        configRef = root.child(FirebaseConstants.NODE_EMPRESAS).child(empresaId)
                .child(FirebaseConstants.NODE_CONFIGURACOES).child("solicitacoesRefeicao");
        configListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot config) {
                if (isFinishing() || isDestroyed()) return;
                approvalRequired = !Boolean.FALSE.equals(config.child("exigirAprovacaoClinica").getValue());
                setorId = PermissaoAcesso.setorSolicitante(userSnapshot, config);
                canCreate = PermissaoAcesso.podeSolicitarRefeicao(userSnapshot, config);
                btnNew.setVisibility(canCreate ? View.VISIBLE : View.GONE);
                context.setText(unidadeNome + " · " + setorNome + " · " + plantao);
                requestsRef = root.child(FirebaseConstants.NODE_SOLICITACOES_REFEICAO_EMPRESAS).child(empresaId);
                if (canApprove || canAttend || canManage) {
                    if (queueListener == null) listenQueue();
                } else showRequesterMode();
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                canCreate = false;
                showFatal("Não foi possível carregar a configuração do setor.");
            }
        };
        configRef.addValueEventListener(configListener);
    }

    @Override protected void onDestroy() {
        if (configListener != null) configRef.removeEventListener(configListener);
        if (queueListener != null) queueQuery.removeEventListener(queueListener);
        super.onDestroy();
    }

    private void showRequesterMode() {
        progress.setVisibility(View.GONE);
        empty.setVisibility(View.VISIBLE);
        if (canCreate) {
            empty.setText("Você pode abrir solicitações para " + setorNome
                    + ". O acompanhamento completo fica com a equipe autorizada.");
        } else {
            empty.setText("Este setor não está habilitado para abrir solicitações.");
        }
    }

    private void listenQueue() {
        queueQuery = requestsRef.orderByChild("unidadeId").equalTo(unidadeId);
        queueListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                visibleRequests.clear();
                int countPending = 0;
                int countReady = 0;
                int countServed = 0;
                Set<String> nextKnown = new HashSet<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    if (!requestVisible(child)) continue;
                    visibleRequests.add(child);
                    String id = child.getKey();
                    String status = text(child, "status");
                    if (id != null) {
                        nextKnown.add(id);
                        if (!firstQueueLoad && !knownRequestIds.contains(id)
                                && ("APROVADA".equals(status) || "EM_PREPARO".equals(status))) {
                            NotificationHelper.notificarSolicitacaoRefeicao(
                                    SolicitacoesRefeicaoActivity.this,
                                    "Nova refeição para atender",
                                    "Há uma solicitação para " + text(child, "refeicao") + " no seu plantão.");
                        }
                    }
                    if ("PENDENTE_APROVACAO".equals(status)) countPending++;
                    if ("APROVADA".equals(status) || "EM_PREPARO".equals(status)) countReady++;
                    if ("SERVIDA".equals(status)) countServed++;
                }
                knownRequestIds.clear();
                knownRequestIds.addAll(nextKnown);
                firstQueueLoad = false;
                renderQueue(countPending, countReady, countServed);
                String pedido = getIntent().getStringExtra(EXTRA_PEDIDO);
                if (pedido != null) {
                    getIntent().removeExtra(EXTRA_PEDIDO);
                    for (DataSnapshot request : visibleRequests) {
                        if (pedido.equals(request.getKey())) {
                            showRequestActions(request);
                            break;
                        }
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                progress.setVisibility(View.GONE);
                empty.setVisibility(View.VISIBLE);
                empty.setText("A fila está indisponível para este perfil.");
            }
        };
        queueQuery.addValueEventListener(queueListener);
    }

    private boolean requestVisible(DataSnapshot request) {
        if (canManage) return true;
        if (!unidadeId.isEmpty() && !unidadeId.equals(text(request, "unidadeId"))) return false;
        if (canAttend && !canApprove) {
            String requestShift = text(request, "plantao");
            return plantao.equalsIgnoreCase(requestShift) || "Não informado".equals(requestShift);
        }
        return true;
    }

    private void renderQueue(int countPending, int countReady, int countServed) {
        progress.setVisibility(View.GONE);
        pending.setText(countPending + "\npendentes");
        ready.setText(countReady + "\npara atender");
        served.setText(countServed + "\nservidas");
        list.removeAllViews();
        empty.setVisibility(visibleRequests.isEmpty() ? View.VISIBLE : View.GONE);
        for (DataSnapshot request : visibleRequests) list.addView(buildRequestRow(request));
    }

    private View buildRequestRow(DataSnapshot request) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));
        row.setBackgroundResource(R.drawable.manager_card_pressed);
        row.setElevation(dp(2));
        row.setClickable(true);
        row.setFocusable(true);

        TextView title = new TextView(this);
        title.setText(first(text(request, "protocolo"), request.getKey()) + " · " + statusLabel(text(request, "status")));
        title.setTextColor(0xFF15202B);
        title.setTextSize(15);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);

        TextView detail = new TextView(this);
        detail.setText(text(request, "beneficiarioNome") + " · " + text(request, "dieta")
                + "\n" + text(request, "setorNome") + " · " + text(request, "local")
                + " · " + text(request, "refeicao"));
        detail.setTextColor(0xFF667382);
        detail.setTextSize(12);
        detail.setPadding(0, dp(5), 0, 0);
        row.addView(title);
        row.addView(detail);
        row.setOnClickListener(v -> showRequestActions(request));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(9));
        row.setLayoutParams(params);
        return row;
    }

    private void showRequestActions(DataSnapshot request) {
        String status = text(request, "status");
        List<String> actions = new ArrayList<>();
        List<String> statuses = new ArrayList<>();
        if ("PENDENTE_APROVACAO".equals(status) && canApprove) {
            actions.add("Aprovar clinicamente"); statuses.add("APROVADA");
            actions.add("Recusar"); statuses.add("RECUSADA");
        }
        if ("APROVADA".equals(status) && canAttend) {
            actions.add("Iniciar preparo"); statuses.add("EM_PREPARO");
            actions.add("Cancelar atendimento"); statuses.add("CANCELADA");
        }
        if ("EM_PREPARO".equals(status) && canAttend) {
            actions.add("Registrar como servida"); statuses.add("SERVIDA");
            actions.add("Cancelar atendimento"); statuses.add("CANCELADA");
        }
        String message = text(request, "beneficiarioNome") + ", " + text(request, "beneficiarioIdade") + " anos\n"
                + text(request, "local") + " · " + text(request, "dieta") + "\n"
                + "Quantidade: " + number(request.child("quantidadeRefeicoes"), 1);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(first(text(request, "protocolo"), "Solicitação"))
                .setMessage(message)
                .setNegativeButton("Fechar", null);
        if (!actions.isEmpty()) {
            builder.setItems(actions.toArray(new String[0]), (dialog, which) ->
                    updateStatus(request, statuses.get(which)));
        }
        builder.show();
    }

    private void updateStatus(DataSnapshot request, String nextStatus) {
        String id = request.getKey();
        if (id == null) return;
        long now = System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", nextStatus);
        updates.put("atualizadoEm", now);
        updates.put("atualizadoPor", uid);
        if ("APROVADA".equals(nextStatus)) {
            updates.put("aprovadoPor", uid);
            updates.put("aprovadoPorNome", userName);
            updates.put("aprovadoPorCargo", cargo);
            updates.put("aprovadoEm", now);
        }
        if ("EM_PREPARO".equals(nextStatus)) {
            updates.put("atendidoPor", uid);
            updates.put("atendidoPorNome", userName);
            updates.put("atendimentoEm", now);
        }
        if ("SERVIDA".equals(nextStatus)) {
            updates.put("servidoPor", uid);
            updates.put("servidoPorNome", userName);
            updates.put("servidoEm", now);
        }
        if ("RECUSADA".equals(nextStatus) || "CANCELADA".equals(nextStatus)) {
            updates.put("canceladoPor", uid);
            updates.put("canceladoPorNome", userName);
            updates.put("canceladoEm", now);
        }
        DatabaseReference requestRef = requestsRef.child(id);
        requestRef.updateChildren(updates).addOnSuccessListener(unused -> {
            publishGenericEvent(id, nextStatus, text(request, "refeicao"), now);
            Map<String, Object> history = new HashMap<>();
            history.put("status", nextStatus);
            history.put("responsavelUid", uid);
            history.put("responsavelNome", userName);
            history.put("criadoEm", now);
            requestRef.child("historico").push().setValue(history);
            Toast.makeText(this, "Solicitação atualizada.", Toast.LENGTH_SHORT).show();
        }).addOnFailureListener(error -> Toast.makeText(this,
                "Sem permissão para atualizar esta solicitação.", Toast.LENGTH_LONG).show());
    }

    private void showCreateDialog() {
        if (!canCreate) return;
        if (unidadeId.isEmpty()) {
            Toast.makeText(this, "Peça ao gestor para vincular sua conta a uma unidade antes de solicitar.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        EditText name = field("Nome completo", InputType.TYPE_CLASS_TEXT);
        EditText age = field("Idade", InputType.TYPE_CLASS_NUMBER);
        Spinner localType = spinner(new String[]{"Sala", "Leito", "Recepção", "Outro"});
        EditText local = field("Sala ou leito", InputType.TYPE_CLASS_TEXT);
        Spinner meal = spinner(new String[]{"Almoço", "Jantar"});
        Spinner diet = spinner(new String[]{"Geral", "HAS", "DM", "HAS/DM", "Branda", "Pastosa", "Líquida"});
        CheckBox companion = new CheckBox(this);
        companion.setText("Também solicitar para acompanhante");
        EditText companionName = field("Nome completo do acompanhante", InputType.TYPE_CLASS_TEXT);
        EditText companionAge = field("Idade do acompanhante", InputType.TYPE_CLASS_NUMBER);
        EditText note = field("Observação alimentar", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        form.addView(label("Tipo do local")); form.addView(localType);
        form.addView(name); form.addView(age); form.addView(local);
        form.addView(label("Refeição")); form.addView(meal);
        form.addView(label("Dieta")); form.addView(diet);
        form.addView(companion); form.addView(companionName); form.addView(companionAge); form.addView(note);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Nova solicitação")
                .setMessage(setorNome + " · " + unidadeNome)
                .setView(scroll)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Enviar", null)
                .create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (name.getText().toString().trim().length() < 3) {
                name.setError("Informe um nome com pelo menos 3 caracteres.");
                return;
            }
            int idade = idadeInformada(age.getText().toString());
            if (idade < 0) {
                age.setError("Informe uma idade entre 0 e 130 anos.");
                return;
            }
            if (local.getText().toString().trim().isEmpty()) {
                local.setError("Informe a sala ou o leito.");
                return;
            }
            String idadeAcompanhante = companionAge.getText().toString().trim();
            int anosAcompanhante = 0;
            if (companion.isChecked()) {
                if (companionName.getText().toString().trim().isEmpty()) {
                    companionName.setError("Informe o nome do acompanhante.");
                    return;
                }
                if (!idadeAcompanhante.isEmpty()) {
                    anosAcompanhante = idadeInformada(idadeAcompanhante);
                    if (anosAcompanhante < 0) {
                        companionAge.setError("Informe uma idade entre 0 e 130 anos.");
                        return;
                    }
                }
            }
            createRequest(name, idade, localType, local, meal, diet, companion,
                    companionName, anosAcompanhante, note, dialog);
        }));
        dialog.show();
    }

    private void createRequest(EditText name, int age, Spinner localType, EditText local,
                               Spinner meal, Spinner diet, CheckBox companion, EditText companionName,
                               int companionAge, EditText note, AlertDialog dialog) {
        if (!canCreate) {
            Toast.makeText(this, "O acesso a novas solicitações foi desativado.", Toast.LENGTH_SHORT).show();
            return;
        }
        DatabaseReference ref = requestsRef.push();
        String id = ref.getKey();
        if (id == null) return;
        boolean needsApproval = approvalRequired;
        Button send = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        send.setEnabled(false);
        send.setText("Enviando…");
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
        dialog.setCancelable(false);
        long now = System.currentTimeMillis();
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        Map<String, Object> request = new HashMap<>();
        request.put("id", id);
        request.put("protocolo", "SR-" + new SimpleDateFormat("ddMM", Locale.US).format(new Date())
                + "-" + String.valueOf(now).substring(String.valueOf(now).length() - 4));
        request.put("empresaId", empresaId);
        request.put("unidadeId", unidadeId);
        request.put("unidadeNome", unidadeNome);
        request.put("setorId", setorId);
        request.put("setorNome", setorNome);
        request.put("plantao", plantao);
        request.put("refeicao", meal.getSelectedItem().toString());
        request.put("dataServico", date);
        request.put("beneficiarioNome", name.getText().toString().trim());
        request.put("beneficiarioIdade", age);
        request.put("localTipo", localType.getSelectedItem().toString());
        request.put("local", local.getText().toString().trim());
        request.put("dieta", diet.getSelectedItem().toString());
        request.put("observacao", note.getText().toString().trim());
        request.put("acompanhante", companion.isChecked());
        request.put("acompanhanteNome", companion.isChecked() ? companionName.getText().toString().trim() : "");
        request.put("acompanhanteIdade", companionAge);
        request.put("quantidadeRefeicoes", companion.isChecked() ? 2 : 1);
        request.put("aprovacaoObrigatoria", needsApproval);
        request.put("status", needsApproval ? "PENDENTE_APROVACAO" : "APROVADA");
        request.put("criadoPor", uid);
        request.put("criadoPorNome", userName);
        request.put("criadoEm", now);
        request.put("atualizadoEm", now);
        if (!needsApproval) {
            request.put("aprovadoPor", "sistema");
            request.put("aprovadoPorNome", "Liberação automática");
            request.put("aprovadoEm", now);
        }
        ref.setValue(request).addOnSuccessListener(unused -> {
            publishGenericEvent(id, request.get("status"), request.get("refeicao"), now);
            dialog.dismiss();
            Toast.makeText(this, needsApproval
                    ? "Solicitação enviada para aprovação." : "Solicitação adicionada à demanda.",
                    Toast.LENGTH_LONG).show();
        }).addOnFailureListener(error -> {
            send.setText("Enviar");
            send.setEnabled(true);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
            dialog.setCancelable(true);
            String message = error.getMessage();
            boolean refused = message != null && message.toLowerCase(Locale.ROOT).contains("permission denied");
            Toast.makeText(this, refused
                    ? "O Firebase recusou o pedido. Confirme o e-mail e peça ao gestor para revisar unidade, setor e acesso."
                    : "Não foi possível enviar o pedido. Confira a conexão e tente novamente.", Toast.LENGTH_LONG).show();
        });
    }

    private void publishGenericEvent(String requestId, Object status, Object meal, long timestamp) {
        DatabaseReference eventRef = root.child(FirebaseConstants.NODE_NOTIFICACOES_SOLICITACOES_REFEICAO)
                .child(empresaId).push();
        Map<String, Object> event = new HashMap<>();
        event.put("id", eventRef.getKey());
        event.put("solicitacaoId", requestId);
        event.put("empresaId", empresaId);
        event.put("unidadeId", unidadeId);
        event.put("setorId", setorId);
        event.put("plantao", plantao);
        event.put("refeicao", String.valueOf(meal));
        event.put("status", String.valueOf(status));
        event.put("criadoPor", uid);
        event.put("criadoEm", timestamp);
        event.put("processada", false);
        eventRef.setValue(event);
    }

    private EditText field(String hint, int inputType) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setInputType(inputType);
        input.setSingleLine((inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0);
        input.setPadding(dp(10), dp(10), dp(10), dp(10));
        return input;
    }

    private TextView label(String value) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextColor(0xFF526170);
        label.setTextSize(12);
        label.setPadding(0, dp(10), 0, dp(3));
        return label;
    }

    private Spinner spinner(String[] values) {
        Spinner spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, values));
        spinner.setMinimumHeight(dp(46));
        return spinner;
    }

    private void showFatal(String message) {
        progress.setVisibility(View.GONE);
        empty.setVisibility(View.VISIBLE);
        empty.setText(message);
        btnNew.setVisibility(View.GONE);
    }

    private static String text(DataSnapshot snapshot, String field) {
        Object value = snapshot.child(field).getValue();
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static int number(DataSnapshot snapshot, int fallback) {
        Object value = snapshot.getValue();
        if (value instanceof Number) return ((Number) value).intValue();
        try { return Integer.parseInt(String.valueOf(value)); } catch (Exception ignored) { return fallback; }
    }

    static int idadeInformada(String value) {
        try {
            int idade = Integer.parseInt(value.trim());
            return idade >= 0 && idade <= 130 ? idade : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static String first(String... values) {
        for (String value : values) if (value != null && !value.trim().isEmpty()) return value.trim();
        return "";
    }

    private static String statusLabel(String status) {
        if ("PENDENTE_APROVACAO".equals(status)) return "Aguardando aprovação";
        if ("APROVADA".equals(status)) return "Aprovada";
        if ("EM_PREPARO".equals(status)) return "Em preparo";
        if ("SERVIDA".equals(status)) return "Servida";
        if ("RECUSADA".equals(status)) return "Recusada";
        if ("CANCELADA".equals(status)) return "Cancelada";
        return status;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
