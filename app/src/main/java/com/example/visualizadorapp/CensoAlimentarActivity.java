package com.example.visualizadorapp;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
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

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.utils.CensoHorarioUtil;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Censo diário de pacientes e acompanhantes visível por unidade. */
public class CensoAlimentarActivity extends AppCompatActivity {

    private final List<DataSnapshot> records = new ArrayList<>();
    private final List<DataSnapshot> extras = new ArrayList<>();
    private Query censusQuery;
    private Query extrasQuery;
    private ValueEventListener censusListener;
    private ValueEventListener extrasListener;
    private DatabaseReference root;
    private DatabaseReference dateRef;
    private String uid;
    private String userName;
    private String empresaId;
    private String unidadeId;
    private String unidadeNome;
    private String plantao;
    private String selectedMeal = "Todas";
    private boolean canAttend;
    private boolean canSeeExtras;
    private boolean allExtraShifts;
    private String censusDate;
    private String censusLoadError;

    private TextView context;
    private TextView total;
    private TextView pending;
    private TextView served;
    private TextView empty;
    private ProgressBar progress;
    private Spinner mealSpinner;
    private LinearLayout list;
    private LinearLayout extrasList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_censo_alimentar);
        FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
        if (current == null) {
            finish();
            return;
        }
        uid = current.getUid();
        root = FirebaseConstants.getDatabase().getReference();
        bindViews();
        configureMealFilter();
        findViewById(R.id.btnCensusBack).setOnClickListener(v -> finish());
        loadUser();
    }

    private void bindViews() {
        context = findViewById(R.id.txtCensusContext);
        total = findViewById(R.id.txtCensusTotal);
        pending = findViewById(R.id.txtCensusPending);
        served = findViewById(R.id.txtCensusServed);
        empty = findViewById(R.id.txtCensusEmpty);
        progress = findViewById(R.id.progressCensus);
        mealSpinner = findViewById(R.id.spinnerCensusMeal);
        list = findViewById(R.id.censusList);
        extrasList = findViewById(R.id.censusExtrasList);
    }

    private void configureMealFilter() {
        List<String> options = CensoHorarioUtil.opcoesRefeicao();
        mealSpinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, options));
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        mealSpinner.setSelection(CensoHorarioUtil.indiceRefeicaoAtual(hour));
        selectedMeal = CensoHorarioUtil.refeicaoAtual(hour);
        mealSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedMeal = String.valueOf(parent.getItemAtPosition(position));
                render();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void loadUser() {
        root.child(FirebaseConstants.NODE_USUARIOS).child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (isFinishing() || isDestroyed()) return;
                        if (!snapshot.exists() || !active(snapshot)) {
                            showFatal("Sua conta não está ativa para consultar o censo.");
                            return;
                        }
                        String cargo = text(snapshot, FirebaseConstants.FIELD_CARGO);
                        if (!PermissaoAcesso.permitido(snapshot, PermissaoAcesso.CENSO_ALIMENTAR, cargo)) {
                            showFatal("Seu perfil não possui acesso ao censo alimentar.");
                            return;
                        }
                        canAttend = PermissaoAcesso.permitido(snapshot,
                                PermissaoAcesso.CENSO_ALIMENTAR_ATENDER, cargo)
                                || PermissaoAcesso.permitido(snapshot,
                                PermissaoAcesso.CENSO_ALIMENTAR_GERENCIAR, cargo);
                        boolean canManageExtras = PermissaoAcesso.permitido(snapshot,
                                PermissaoAcesso.SOLICITACOES_REFEICAO_GERENCIAR, cargo);
                        canSeeExtras = canManageExtras || PermissaoAcesso.permitido(snapshot,
                                PermissaoAcesso.SOLICITACOES_REFEICAO_ATENDER, cargo);
                        allExtraShifts = canManageExtras || PermissaoAcesso.permitido(snapshot,
                                PermissaoAcesso.SOLICITACOES_REFEICAO_APROVAR, cargo);
                        empresaId = EmpresaContext.normalizarEmpresaId(
                                text(snapshot, FirebaseConstants.FIELD_EMPRESA_ID));
                        unidadeId = first(text(snapshot, FirebaseConstants.FIELD_UNIDADE_ID),
                                text(snapshot, FirebaseConstants.FIELD_UNIDADE_CODIGO));
                        unidadeNome = first(text(snapshot, FirebaseConstants.FIELD_UNIDADE_NOME), "Unidade");
                        plantao = first(text(snapshot, FirebaseConstants.FIELD_PLANTAO),
                                text(snapshot, FirebaseConstants.FIELD_HORARIO),
                                text(snapshot, FirebaseConstants.FIELD_TURNO), "Plantão não informado");
                        userName = first(text(snapshot, FirebaseConstants.FIELD_NOME), "Funcionário");
                        if (empresaId.isEmpty() || unidadeId.isEmpty()) {
                            showFatal("Vincule a conta a uma empresa e unidade para abrir o censo.");
                            return;
                        }
                        censusDate = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
                        context.setText(unidadeNome + " · " + plantao + " · " + formatDate(censusDate));
                        dateRef = root.child(FirebaseConstants.NODE_CENSOS_ALIMENTARES_EMPRESAS)
                                .child(empresaId).child(censusDate);
                        listenCensus();
                        if (canSeeExtras) listenExtras();
                    }

                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        showFatal("Não foi possível validar seu acesso.");
                    }
                });
    }

    private void listenCensus() {
        censusQuery = dateRef.orderByChild("unidadeId").equalTo(unidadeId);
        censusListener = censusQuery.addValueEventListener(new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                records.clear();
                censusLoadError = null;
                for (DataSnapshot child : snapshot.getChildren()) records.add(child);
                progress.setVisibility(View.GONE);
                render();
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                records.clear();
                censusLoadError = "O censo desta unidade está indisponível ou sem permissão.";
                progress.setVisibility(View.GONE);
                render();
            }
        });
    }

    private void listenExtras() {
        extrasQuery = root.child(FirebaseConstants.NODE_SOLICITACOES_REFEICAO_EMPRESAS)
                .child(empresaId).orderByChild("unidadeId").equalTo(unidadeId);
        extrasListener = extrasQuery.addValueEventListener(new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                extras.clear();
                for (DataSnapshot request : snapshot.getChildren()) {
                    if (CensoHorarioUtil.extraDisponivel(censusDate, text(request, "dataServico"),
                            text(request, "status"), plantao, text(request, "plantao"), allExtraShifts)) {
                        extras.add(request);
                    }
                }
                render();
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                extras.clear();
                render();
            }
        });
    }

    @Override protected void onDestroy() {
        if (censusListener != null) censusQuery.removeEventListener(censusListener);
        if (extrasListener != null) extrasQuery.removeEventListener(extrasListener);
        super.onDestroy();
    }

    private int renderExtras() {
        extrasList.removeAllViews();
        int count = 0;
        for (DataSnapshot request : extras) {
            if (!mealMatches(request)) continue;
            if (count++ == 0) {
                TextView title = textView(getString(R.string.censo_extras_titulo), 15, Color.rgb(21, 32, 43), true);
                title.setPadding(0, 0, 0, dp(8));
                extrasList.addView(title);
            }
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackgroundResource(R.drawable.manager_card_background);
            String status = "APROVADA".equals(text(request, "status"))
                    ? getString(R.string.censo_extra_aprovada) : getString(R.string.censo_extra_em_preparo);
            String nome = first(text(request, "beneficiarioNome"), getString(R.string.censo_extra_beneficiario));
            String details = getString(R.string.censo_extra_detalhe,
                    text(request, "refeicao"), text(request, "dieta"), text(request, "local"), status);
            card.addView(textView(nome, 15, Color.rgb(21, 32, 43), true));
            card.addView(textView(details, 13, Color.rgb(82, 97, 112), false));
            Object quantidade = request.child("quantidadeRefeicoes").getValue();
            if (quantidade instanceof Number) {
                int meals = ((Number) quantidade).intValue();
                card.addView(textView(getResources().getQuantityString(R.plurals.censo_extra_quantidade, meals, meals),
                        13, Color.rgb(82, 97, 112), false));
            }
            Button open = actionButton(getString(R.string.censo_extra_abrir), false);
            open.setOnClickListener(view -> startActivity(new Intent(this, SolicitacoesRefeicaoActivity.class)
                    .putExtra(SolicitacoesRefeicaoActivity.EXTRA_PEDIDO, request.getKey())));
            card.addView(open);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, 0, 0, dp(10));
            extrasList.addView(card, params);
        }
        return count;
    }

    private void render() {
        if (list == null) return;
        list.removeAllViews();
        int visible = 0;
        int pendingCount = 0;
        int servedCount = 0;
        for (DataSnapshot record : records) {
            if (!mealMatches(record)) continue;
            visible++;
            String status = text(record, "status");
            if ("PENDENTE".equals(status)) pendingCount++;
            if ("SERVIDO".equals(status)) servedCount++;
            list.addView(buildCard(record));
        }
        total.setText(visible + "\nno censo");
        pending.setText(pendingCount + "\npendentes");
        served.setText(servedCount + "\nservidos");
        int extrasVisible = renderExtras();
        empty.setVisibility(visible == 0 && extrasVisible == 0 && progress.getVisibility() != View.VISIBLE
                ? View.VISIBLE : View.GONE);
        empty.setText(censusLoadError != null ? censusLoadError : records.isEmpty()
                ? "O censo de hoje ainda não foi sincronizado para esta unidade."
                : "Nenhuma pessoa encontrada em " + selectedMeal.toLowerCase(Locale.ROOT) + ".");
    }

    private boolean mealMatches(DataSnapshot record) {
        return "Todas".equals(selectedMeal)
                || normalize(selectedMeal).equals(normalize(text(record, "refeicao")));
    }

    private View buildCard(DataSnapshot record) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackgroundResource(R.drawable.manager_card_background);
        card.setElevation(dp(2));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = textView(first(text(record, "nomeExibicao"), "Pessoa sem nome"), 15,
                Color.rgb(21, 32, 43), true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView status = textView(statusLabel(text(record, "status")), 11,
                statusColor(text(record, "status")), true);
        status.setGravity(Gravity.END);
        header.addView(title);
        header.addView(status);

        String type = "ACOMPANHANTE".equals(text(record, "pessoaTipo")) ? "Acompanhante" : "Paciente";
        String location = first(text(record, "leito"), "Local não informado");
        String detailText = type + " · Leito/Sala " + location + "\n"
                + first(text(record, "setorNome"), "Setor não informado") + " · "
                + first(text(record, "dieta"), "Dieta não informada") + "\n"
                + first(text(record, "refeicao"), "Refeição") + " · "
                + first(text(record, "horarioPrevisto"), "Horário não informado");
        TextView detail = textView(detailText, 12, Color.rgb(82, 97, 112), false);
        detail.setPadding(0, dp(7), 0, 0);
        card.addView(header);
        card.addView(detail);

        String noteValue = text(record, "observacaoOperacional");
        if (!noteValue.isEmpty()) {
            TextView note = textView(noteValue, 12, Color.rgb(183, 76, 38), true);
            note.setPadding(0, dp(6), 0, 0);
            card.addView(note);
        }

        if ("PENDENTE".equals(text(record, "status")) && canAttend) {
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, dp(10), 0, 0);
            Button notServed = actionButton("Não servido", false);
            Button servedButton = actionButton("Servido", true);
            notServed.setOnClickListener(v -> askNotServedReason(record));
            servedButton.setOnClickListener(v -> updateStatus(record, "SERVIDO", ""));
            actions.addView(notServed, weightedButtonParams(0));
            actions.addView(servedButton, weightedButtonParams(dp(8)));
            card.addView(actions);
        } else if ("SERVIDO".equals(text(record, "status"))) {
            String by = first(text(record, "servidoPorNome"), "Equipe autorizada");
            TextView audit = textView("Registrado por " + by, 11, Color.rgb(88, 117, 103), false);
            audit.setPadding(0, dp(7), 0, 0);
            card.addView(audit);
        }

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(cardParams);
        return card;
    }

    private Button actionButton(String value, boolean primary) {
        Button button = new Button(this);
        button.setText(value);
        button.setTransformationMethod(null);
        button.setTextSize(13);
        button.setTextColor(primary ? Color.WHITE : Color.rgb(36, 67, 88));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                primary ? Color.rgb(240, 90, 42) : Color.rgb(235, 240, 244)));
        button.setMinHeight(0);
        button.setMinimumHeight(dp(42));
        return button;
    }

    private LinearLayout.LayoutParams weightedButtonParams(int leftMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(44), 1f);
        params.setMargins(leftMargin, 0, 0, 0);
        return params;
    }

    private void askNotServedReason(DataSnapshot record) {
        EditText reason = new EditText(this);
        reason.setHint("Motivo (alta, recusou, exame, ausência...)");
        reason.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        reason.setPadding(dp(12), dp(10), dp(12), dp(10));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Registrar como não servido")
                .setMessage(first(text(record, "nomeExibicao"), "Pessoa") + " · "
                        + first(text(record, "leito"), "local não informado"))
                .setView(reason)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Confirmar", null)
                .create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String value = reason.getText().toString().trim();
                    if (value.length() < 3) {
                        reason.setError("Informe um motivo curto.");
                        return;
                    }
                    dialog.dismiss();
                    updateStatus(record, "NAO_SERVIDO", value);
                }));
        dialog.show();
    }

    private void updateStatus(DataSnapshot record, String nextStatus, String reason) {
        String id = record.getKey();
        if (id == null || dateRef == null) return;
        long now = System.currentTimeMillis();
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", nextStatus);
        updates.put("atualizadoPor", uid);
        updates.put("atualizadoEm", now);
        if ("SERVIDO".equals(nextStatus)) {
            updates.put("servidoPor", uid);
            updates.put("servidoPorNome", userName);
            updates.put("servidoEm", now);
        } else {
            updates.put("motivoNaoServido", reason);
            updates.put("naoServidoPorNome", userName);
        }
        dateRef.child(id).updateChildren(updates)
                .addOnSuccessListener(unused -> Toast.makeText(this,
                        "Atendimento registrado.", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(error -> Toast.makeText(this,
                        "Não foi possível registrar. Verifique sua permissão.", Toast.LENGTH_LONG).show());
    }

    private void showFatal(String message) {
        progress.setVisibility(View.GONE);
        list.removeAllViews();
        extrasList.removeAllViews();
        empty.setText(message);
        empty.setVisibility(View.VISIBLE);
    }

    private static boolean active(DataSnapshot snapshot) {
        Object active = snapshot.child(FirebaseConstants.FIELD_ATIVO).getValue();
        Object deleted = snapshot.child("excluido").getValue();
        return !Boolean.FALSE.equals(active) && !Boolean.TRUE.equals(deleted);
    }

    private static String text(DataSnapshot snapshot, String field) {
        Object value = snapshot.child(field).getValue();
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String first(String... values) {
        for (String value : values) if (value != null && !value.trim().isEmpty()) return value.trim();
        return "";
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    private static String formatDate(String iso) {
        try {
            Date parsed = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso);
            return new SimpleDateFormat("dd/MM/yyyy", new Locale("pt", "BR")).format(parsed);
        } catch (Exception ignored) {
            return iso;
        }
    }

    private static String statusLabel(String status) {
        if ("PENDENTE".equals(status)) return "Pendente";
        if ("SERVIDO".equals(status)) return "Servido";
        if ("NAO_SERVIDO".equals(status)) return "Não servido";
        if ("SUSPENSO".equals(status)) return "Suspenso";
        if ("ALTA".equals(status)) return "Alta";
        if ("TRANSFERIDO".equals(status)) return "Transferido";
        if ("CANCELADO".equals(status)) return "Cancelado";
        return status;
    }

    private static int statusColor(String status) {
        if ("SERVIDO".equals(status)) return Color.rgb(36, 122, 88);
        if ("PENDENTE".equals(status)) return Color.rgb(216, 90, 42);
        return Color.rgb(105, 113, 123);
    }

    private TextView textView(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
