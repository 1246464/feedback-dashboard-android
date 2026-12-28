package com.example.visualizadorapp;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.InputFilter;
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
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.Set;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Censo diário de pacientes e acompanhantes visível por unidade. */
public class CensoAlimentarActivity extends AppCompatActivity {

    private final List<DataSnapshot> records = new ArrayList<>();
    private final List<DataSnapshot> extras = new ArrayList<>();
    private final Set<String> censusUnits = new LinkedHashSet<>();
    private final Map<Query, ValueEventListener> censusListeners = new LinkedHashMap<>();
    private Query extrasQuery;
    private ValueEventListener extrasListener;
    private DatabaseReference root;
    private DatabaseReference dateRef;
    private String uid;
    private String userName;
    private String empresaId;
    private String unidadeId;
    private String unidadeCodigo;
    private String unidadeNome;
    private String plantao;
    private String currentMeal = "";
    private String historyMeal = "Todas";
    private LocalDate historyDate;
    private ZoneId timeZone = ZoneId.of("America/Sao_Paulo");
    private boolean clockReady;
    private boolean history;
    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private final Set<String> expandedSectors = new HashSet<>();
    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            refreshClock();
            clockHandler.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000);
        }
    };
    private boolean canAttend;
    private boolean canSeeExtras;
    private boolean allExtraShifts;
    private String censusDate;
    private int loadGeneration;
    private String censusLoadError;

    private TextView context;
    private TextView total;
    private TextView pending;
    private TextView served;
    private TextView empty;
    private ProgressBar progress;
    private Spinner mealSpinner;
    private Button historyButton;
    private Button historyDateButton;
    private TextView mealTitle;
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
        historyButton.setOnClickListener(v -> {
            if (!clockReady) return;
            history = !history;
            if (historyDate == null) historyDate = LocalDate.now(timeZone);
            openDate(history ? historyDate : LocalDate.now(timeZone));
        });
        historyDateButton.setOnClickListener(v -> chooseHistoryDate());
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
        historyButton = findViewById(R.id.btnCensusHistory);
        historyDateButton = findViewById(R.id.btnCensusHistoryDate);
        mealTitle = findViewById(R.id.txtCensusMeal);
        list = findViewById(R.id.censusList);
        extrasList = findViewById(R.id.censusExtrasList);
    }

    private void configureMealFilter() {
        List<String> options = CensoHorarioUtil.opcoesRefeicao();
        mealSpinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, options));
        mealSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                historyMeal = String.valueOf(parent.getItemAtPosition(position));
                render();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    @Override protected void onStart() {
        super.onStart();
        clockTick.run();
    }

    @Override protected void onStop() {
        clockHandler.removeCallbacks(clockTick);
        super.onStop();
    }

    private void refreshClock() {
        if (!clockReady) return;
        ZonedDateTime now = ZonedDateTime.now(timeZone);
        String meal = CensoHorarioUtil.refeicaoNoMinuto(now.getHour() * 60 + now.getMinute());
        boolean changed = !meal.equals(currentMeal);
        currentMeal = meal;
        if (!history && !now.toLocalDate().toString().equals(censusDate)) openDate(now.toLocalDate());
        else if (changed) render();
    }

    private void chooseHistoryDate() {
        if (!history || historyDate == null) return;
        LocalDate today = LocalDate.now(timeZone);
        DatePickerDialog picker = new DatePickerDialog(this, (view, year, month, day) -> {
            LocalDate date = LocalDate.of(year, month + 1, day);
            if (!date.isAfter(today)) {
                historyDate = date;
                openDate(date);
            }
        }, historyDate.getYear(), historyDate.getMonthValue() - 1, historyDate.getDayOfMonth());
        picker.getDatePicker().setMaxDate(today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        picker.show();
    }

    private void openDate(LocalDate date) {
        stopListening();
        records.clear();
        extras.clear();
        expandedSectors.clear();
        censusLoadError = null;
        censusDate = date.toString();
        String scope = censusUnits.stream()
                .anyMatch(unit -> !unit.equals(unidadeId) && !unit.equals(unidadeCodigo))
                ? "Unidades autorizadas" : unidadeNome;
        context.setText(scope + " · " + plantao + " · " + formatDate(censusDate));
        dateRef = root.child(FirebaseConstants.NODE_CENSOS_ALIMENTARES_EMPRESAS)
                .child(empresaId).child(censusDate);
        progress.setVisibility(View.VISIBLE);
        render();
        listenCensus();
        if (!history && canSeeExtras) listenExtras();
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
                        String primaryUnit = text(snapshot, FirebaseConstants.FIELD_UNIDADE_ID);
                        unidadeCodigo = text(snapshot, FirebaseConstants.FIELD_UNIDADE_CODIGO);
                        unidadeId = first(primaryUnit, unidadeCodigo);
                        censusUnits.add(unidadeId);
                        if (!unidadeCodigo.isEmpty()) censusUnits.add(unidadeCodigo);
                        for (DataSnapshot unit : snapshot.child("unidadesAcesso").getChildren()) {
                            if (unit.getKey() != null && Boolean.TRUE.equals(unit.getValue())) {
                                censusUnits.add(unit.getKey());
                            }
                        }
                        unidadeNome = first(text(snapshot, FirebaseConstants.FIELD_UNIDADE_NOME), "Unidade");
                        plantao = first(text(snapshot, FirebaseConstants.FIELD_PLANTAO),
                                text(snapshot, FirebaseConstants.FIELD_HORARIO),
                                text(snapshot, FirebaseConstants.FIELD_TURNO), "Plantão não informado");
                        userName = first(text(snapshot, FirebaseConstants.FIELD_NOME), "Funcionário");
                        if (empresaId.isEmpty() || unidadeId.isEmpty()) {
                            showFatal("Vincule a conta a uma empresa e unidade para abrir o censo.");
                            return;
                        }
                        root.child("empresas").child(empresaId).child("configuracoes/operacao/fusoHorario")
                                .get().addOnCompleteListener(CensoAlimentarActivity.this, task -> {
                                    if (isFinishing() || isDestroyed()) return;
                                    if (task.isSuccessful()) {
                                        String zone = task.getResult().getValue(String.class);
                                        if (zone != null) {
                                            try { timeZone = ZoneId.of(zone); }
                                            catch (java.time.DateTimeException ignored) { /* Keep the operational default. */ }
                                        }
                                    }
                                    clockReady = true;
                                    refreshClock();
                                });
                    }

                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        showFatal("Não foi possível validar seu acesso.");
                    }
                });
    }

    private void listenCensus() {
        int generation = loadGeneration;
        Map<String, List<DataSnapshot>> byUnit = new LinkedHashMap<>();
        Set<String> pendingUnits = new HashSet<>(censusUnits);
        Set<String> errors = new HashSet<>();
        for (String unit : censusUnits) {
            Query query = dateRef.orderByChild("unidadeId").equalTo(unit);
            ValueEventListener listener = new ValueEventListener() {
                @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (generation != loadGeneration) return;
                    List<DataSnapshot> unitRecords = new ArrayList<>();
                    for (DataSnapshot child : snapshot.getChildren()) unitRecords.add(child);
                    byUnit.put(unit, unitRecords);
                    errors.remove(unit);
                    update();
                }

                @Override public void onCancelled(@NonNull DatabaseError error) {
                    if (generation != loadGeneration) return;
                    byUnit.remove(unit);
                    errors.add(unit);
                    update();
                }

                private void update() {
                    pendingUnits.remove(unit);
                    records.clear();
                    for (List<DataSnapshot> unitRecords : byUnit.values()) records.addAll(unitRecords);
                    censusLoadError = errors.isEmpty() ? null : "Parte do censo está indisponível ou sem permissão.";
                    progress.setVisibility(pendingUnits.isEmpty() ? View.GONE : View.VISIBLE);
                    render();
                }
            };
            censusListeners.put(query, listener);
            query.addValueEventListener(listener);
        }
    }

    private void listenExtras() {
        int generation = loadGeneration;
        extrasQuery = root.child(FirebaseConstants.NODE_SOLICITACOES_REFEICAO_EMPRESAS)
                .child(empresaId).orderByChild("unidadeId").equalTo(unidadeId);
        extrasListener = extrasQuery.addValueEventListener(new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (generation != loadGeneration) return;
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
                if (generation != loadGeneration) return;
                extras.clear();
                render();
            }
        });
    }

    private void stopListening() {
        loadGeneration++;
        censusListeners.forEach(Query::removeEventListener);
        censusListeners.clear();
        if (extrasListener != null) extrasQuery.removeEventListener(extrasListener);
        extrasListener = null;
    }

    @Override protected void onDestroy() {
        stopListening();
        super.onDestroy();
    }

    private int renderExtras() {
        extrasList.removeAllViews();
        int count = 0;
        if (history || currentMeal.isEmpty()) return count;
        for (DataSnapshot request : extras) {
            if (!mealMatches(request)) continue;
            if (count++ == 0) {
                TextView title = textView(getString(R.string.censo_extras_titulo), 15, Color.rgb(21, 32, 43), true);
                title.setPadding(0, 0, 0, dp(8));
                extrasList.addView(title);
            }
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(16), dp(16), dp(16));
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
        if (list == null || !clockReady) return;
        list.removeAllViews();
        historyButton.setText(history ? "Voltar à fila" : "Histórico");
        historyDateButton.setVisibility(history ? View.VISIBLE : View.GONE);
        mealSpinner.setVisibility(history ? View.VISIBLE : View.GONE);
        historyDateButton.setText("Data: " + formatDate(censusDate));
        mealTitle.setText(history ? "Histórico de refeições" : currentMeal.isEmpty()
                ? "Próxima refeição: Café da manhã · 09:00"
                : currentMeal + " · " + CensoHorarioUtil.horarioPrevisto(currentMeal));

        Map<String, DataSnapshot> sectorInfo = new LinkedHashMap<>();
        Map<String, List<DataSnapshot>> sectors = new LinkedHashMap<>();
        List<DataSnapshot> ordered = new ArrayList<>(records);
        ordered.sort((left, right) -> {
            int sector = CensoHorarioUtil.compararSetores(sectorName(left), sectorName(right));
            if (sector != 0) return sector;
            int bed = CensoHorarioUtil.compararLeitos(text(left, "leito"), text(right, "leito"));
            return bed == 0 ? text(left, "nomeExibicao").compareToIgnoreCase(text(right, "nomeExibicao")) : bed;
        });
        Set<String> queued = new HashSet<>();
        Set<String> peopleInHistory = new HashSet<>();
        int visible = 0;
        int pendingCount = 0;
        int servedCount = 0;
        for (DataSnapshot record : ordered) {
            String sectorKey = text(record, "unidadeId") + "|" +
                    first(text(record, "setorId"), normalize(sectorName(record)));
            if (!history) sectorInfo.putIfAbsent(sectorKey, record);
            if (!mealMatches(record)) continue;
            String status = text(record, "status");
            boolean waiting = "PENDENTE".equals(status) || "DADOS_PENDENTES".equals(status);
            if ("SERVIDO".equals(status)) servedCount++;
            if (history) {
                peopleInHistory.add(sectorKey + "|" + historyPersonKey(record));
            } else {
                if (!waiting) continue;
                String key = sectorKey + "|" + normalize(text(record, "leito")) + "|"
                        + normalize(text(record, "nomeExibicao")) + "|" + text(record, "pessoaTipo");
                if (!queued.add(key)) continue;
            }
            if (waiting) pendingCount++;
            visible++;
            sectorInfo.putIfAbsent(sectorKey, record);
            sectors.computeIfAbsent(sectorKey, ignored -> new ArrayList<>()).add(record);
        }
        for (Map.Entry<String, DataSnapshot> sector : sectorInfo.entrySet()) {
            DataSnapshot record = sector.getValue();
            String sectorUnit = first(text(record, "unidadeNome"), text(record, "unidadeId"));
            list.addView(buildSector(sector.getKey(), sectorName(record), sectorUnit,
                    sectors.getOrDefault(sector.getKey(), java.util.Collections.emptyList())));
        }
        total.setText(history ? peopleInHistory.size() + "\npessoas" : visible + "\nna fila");
        pending.setText(pendingCount + "\npendentes");
        served.setText(servedCount + "\nservidos");
        int extrasVisible = renderExtras();
        empty.setVisibility(progress.getVisibility() != View.VISIBLE &&
                (censusLoadError != null || (sectorInfo.isEmpty() && extrasVisible == 0))
                ? View.VISIBLE : View.GONE);
        empty.setText(censusLoadError != null ? censusLoadError : history
                ? "Nenhum atendimento encontrado para esta data e refeição."
                : "Nenhum atendimento pendente na refeição em andamento.");
    }

    private boolean mealMatches(DataSnapshot record) {
        String selected = history ? historyMeal : currentMeal;
        return !selected.isEmpty() && ("Todas".equals(selected)
                || normalize(selected).equals(normalize(text(record, "refeicao"))));
    }

    private String sectorName(DataSnapshot record) {
        return first(text(record, "setorNome"), "Setor não informado");
    }

    private View buildSector(String sectorKey, String sector, String unit, List<DataSnapshot> entries) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setBackgroundResource(R.drawable.manager_card_background);
        block.setElevation(dp(2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(14);
        block.setLayoutParams(params);

        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setMinimumHeight(dp(80));
        heading.setPadding(dp(18), dp(12), dp(18), dp(12));
        android.util.TypedValue selectable = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selectable, true);
        heading.setBackgroundResource(selectable.resourceId);
        heading.setFocusable(true);

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(textView(sector, 18, Color.rgb(21, 40, 57), true));
        Map<String, List<DataSnapshot>> people = new LinkedHashMap<>();
        if (history) {
            for (DataSnapshot entry : entries) {
                people.computeIfAbsent(historyPersonKey(entry), ignored -> new ArrayList<>()).add(entry);
            }
        }
        int count = history ? people.size() : entries.size();
        String summary = history ? count + (count == 1 ? " pessoa" : " pessoas")
                : count == 0 ? "Sem pendências nesta refeição"
                : count + (count == 1 ? " atendimento na fila" : " atendimentos na fila");
        TextView subtitle = textView(unit.isEmpty() ? summary : unit + " · " + summary,
                14, Color.rgb(69, 89, 107), false);
        subtitle.setPadding(0, dp(4), dp(8), 0);
        labels.addView(subtitle);
        heading.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView arrow = textView("", 20, Color.rgb(36, 67, 88), true);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        heading.addView(arrow);

        LinearLayout content = new LinearLayout(this);
        content.setPadding(dp(14), 0, dp(14), dp(5));
        content.setOrientation(LinearLayout.VERTICAL);
        String key = (history ? "hist:" : "fila:") + sectorKey;
        Runnable update = () -> {
            boolean open = expandedSectors.contains(key);
            content.setVisibility(open ? View.VISIBLE : View.GONE);
            heading.setContentDescription(sector + ". " + subtitle.getText() +
                    (open ? ". Recolher setor" : ". Expandir setor"));
            arrow.setText(open ? "▾" : "▸");
            if (open && content.getChildCount() == 0) {
                if (entries.isEmpty()) {
                    TextView message = textView("Os atendimentos aparecem aqui no horário da refeição.",
                            14, Color.rgb(69, 89, 107), false);
                    message.setPadding(dp(4), dp(8), dp(4), dp(13));
                    content.addView(message);
                } else if (history) {
                    String room = null;
                    for (List<DataSnapshot> meals : people.values()) {
                        String nextRoom = CensoHorarioUtil.quartoDoLeito(text(meals.get(0), "leito"));
                        if (!nextRoom.equals(room)) {
                            room = nextRoom;
                            addRoomTitle(content, room);
                        }
                        content.addView(buildHistoryCard(meals));
                    }
                } else fillSector(content, entries);
            }
        };
        heading.setOnClickListener(view -> {
            if (!expandedSectors.add(key)) expandedSectors.remove(key);
            update.run();
        });
        block.addView(heading);
        block.addView(content);
        update.run();
        return block;
    }

    private static String historyPersonKey(DataSnapshot record) {
        return CensoHorarioUtil.chavePessoaNoHistorico(text(record, "pessoaTipo"),
                text(record, "nomeExibicao"), text(record, "leito"), text(record, "fonteId"),
                text(record, "identificadorOrigem"), text(record, "chaveOrigem"),
                text(record, "refeicao"), record.getKey());
    }

    private View buildHistoryCard(List<DataSnapshot> records) {
        records.sort((a, b) -> Integer.compare(CensoHorarioUtil.ordemRefeicao(text(a, "refeicao")),
                CensoHorarioUtil.ordemRefeicao(text(b, "refeicao"))));
        DataSnapshot firstRecord = records.get(0);
        LinearLayout card = newCensusCard();
        card.addView(textView(first(text(firstRecord, "nomeExibicao"), "Pessoa sem nome"),
                17, Color.rgb(21, 32, 43), true));
        String type = "ACOMPANHANTE".equals(text(firstRecord, "pessoaTipo")) ? "Acompanhante" : "Paciente";
        TextView location = textView(type + " · " + first(text(firstRecord, "leito"), "Local não informado"),
                14, Color.rgb(82, 97, 112), false);
        location.setPadding(0, dp(4), 0, dp(5));
        card.addView(location);
        String lastMeal = null;
        for (DataSnapshot record : records) {
            String meal = first(text(record, "refeicao"), "Refeição");
            String status = text(record, "status");
            boolean served = "SERVIDO".equals(status);
            if (!meal.equals(lastMeal)) {
                TextView label = textView(meal, 15, Color.rgb(36, 67, 88), true);
                label.setPadding(0, dp(10), 0, 0);
                card.addView(label);
                lastMeal = meal;
            }
            String statusText = (served ? "✓ " : "") + statusLabel(status);
            card.addView(textView(statusText, 13, statusColor(status), true));
            String diet = first(text(record, "dieta"), "Dieta não informada");
            String planned = text(record, "horarioPrevisto");
            String detail = planned.isEmpty() ? diet : diet + " · Previsto às " + planned;
            if (served) detail += " · " + first(text(record, "servidoPorNome"), "Equipe autorizada");
            card.addView(textView(detail, 13, Color.rgb(82, 97, 112), false));
            String note = first(text(record, "motivoNaoServido"), text(record, "observacaoOperacional"));
            if (!note.isEmpty()) card.addView(textView(note, 13, Color.rgb(142, 59, 34), false));
        }
        return card;
    }

    private LinearLayout newCensusCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackgroundResource(R.drawable.manager_card_background);
        card.setElevation(dp(2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(10);
        card.setLayoutParams(params);
        return card;
    }

    private void fillSector(LinearLayout content, List<DataSnapshot> entries) {
        String room = null;
        for (DataSnapshot record : entries) {
            String nextRoom = CensoHorarioUtil.quartoDoLeito(text(record, "leito"));
            if (!nextRoom.equals(room)) {
                room = nextRoom;
                addRoomTitle(content, room);
            }
            content.addView(buildCard(record));
        }
    }

    private void addRoomTitle(LinearLayout content, String room) {
        String label = room.matches("[0-9]+") ? "Quarto " + room : first(room, "Local não informado");
        TextView roomTitle = textView(label, 13, Color.rgb(36, 67, 88), true);
        roomTitle.setPadding(0, dp(5), 0, dp(6));
        content.addView(roomTitle);
    }

    private View buildCard(DataSnapshot record) {
        LinearLayout card = newCensusCard();

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = textView(first(text(record, "nomeExibicao"), "Pessoa sem nome"), 17,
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
                + first(text(record, "dieta"), "Dieta não informada");
        TextView detail = textView(detailText, 14, Color.rgb(82, 97, 112), false);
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
        } else if ("DADOS_PENDENTES".equals(text(record, "status"))) {
            List<String> missing = new ArrayList<>();
            for (Map.Entry<String, String> field : completionLabels().entrySet()) {
                if (missingField(record, field.getKey())) missing.add(field.getValue());
            }
            card.addView(textView("Falta confirmar: " + String.join(", ", missing), 13, Color.rgb(183, 76, 38), true));
            if (canAttend) {
                Button complete = actionButton("Completar dados", true);
                complete.setOnClickListener(view -> askMissingData(record));
                card.addView(complete);
            }
        }
        return card;
    }

    private static Map<String, String> completionLabels() {
        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("nomeExibicao", "Nome");
        labels.put("leito", "Leito ou sala");
        labels.put("dieta", "Dieta confirmada");
        return labels;
    }

    private static boolean missingField(DataSnapshot record, String key) {
        String value = normalize(text(record, key));
        return value.isEmpty() || "-".equals(value) || "—".equals(value) || "n/a".equals(value)
                || "nao informado".equals(value) || "a confirmar".equals(value);
    }

    private void askMissingData(DataSnapshot record) {
        Map<String, EditText> fields = new LinkedHashMap<>();
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(8));
        for (Map.Entry<String, String> field : completionLabels().entrySet()) {
            if (!missingField(record, field.getKey())) continue;
            EditText input = new EditText(this);
            input.setHint(field.getValue());
            input.setFilters(new InputFilter[]{ new InputFilter.LengthFilter(80) });
            input.setSingleLine();
            fields.put(field.getKey(), input);
            content.addView(input);
        }
        if (fields.isEmpty()) return;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Completar dados do atendimento")
                .setMessage("Preencha só os dados que você confirmou.")
                .setView(content)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            save.setOnClickListener(view -> {
                Map<String, String> values = new HashMap<>();
                fields.forEach((key, input) -> {
                    String value = input.getText().toString().trim();
                    if (!value.isEmpty()) values.put(key, value);
                });
                if (values.isEmpty()) {
                    Toast.makeText(this, "Preencha pelo menos um dos campos.", Toast.LENGTH_SHORT).show();
                    return;
                }
                Map<String, Object> request = new HashMap<>();
                request.put("id", record.getKey());
                request.put("data", text(record, "data"));
                request.put("campos", values);
                save.setEnabled(false);
                FirebaseFunctions.getInstance().getHttpsCallable("completeCensusData").call(request)
                        .addOnCompleteListener(this, task -> {
                            if (!dialog.isShowing()) return;
                            save.setEnabled(true);
                            if (task.isSuccessful()) {
                                dialog.dismiss();
                                Toast.makeText(this, "Dados salvos no censo.", Toast.LENGTH_SHORT).show();
                            } else {
                                Exception error = task.getException();
                                String message = error instanceof FirebaseFunctionsException
                                        ? error.getMessage() : "Não foi possível salvar. Tente novamente.";
                                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                            }
                        });
            });
        });
        dialog.show();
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
        if (id == null || dateRef == null || history) return;
        ZonedDateTime clock = ZonedDateTime.now(timeZone);
        String meal = CensoHorarioUtil.refeicaoNoMinuto(clock.getHour() * 60 + clock.getMinute());
        if (!clock.toLocalDate().toString().equals(text(record, "data")) || !meal.equals(text(record, "refeicao"))) {
            Toast.makeText(this, "A fila mudou. Confira a refeição em atendimento.", Toast.LENGTH_LONG).show();
            return;
        }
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
        record.getRef().updateChildren(updates)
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
        if ("DADOS_PENDENTES".equals(status)) return "Dados pendentes";
        if ("SERVIDO".equals(status)) return "Servido";
        if ("NAO_SERVIDO".equals(status)) return "Não servido";
        if ("SUSPENSO".equals(status)) return "Suspenso";
        if ("ALTA".equals(status)) return "Alta";
        if ("SAIU_CENSO".equals(status)) return "Saiu do censo";
        if ("TRANSFERIDO".equals(status)) return "Transferido";
        if ("CANCELADO".equals(status)) return "Cancelado";
        return status;
    }

    private static int statusColor(String status) {
        if ("SERVIDO".equals(status)) return Color.rgb(36, 122, 88);
        if ("PENDENTE".equals(status) || "DADOS_PENDENTES".equals(status)) return Color.rgb(216, 90, 42);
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
