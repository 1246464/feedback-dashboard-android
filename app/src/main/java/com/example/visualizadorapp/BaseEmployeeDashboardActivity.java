package com.example.visualizadorapp;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.model.Cargo;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.SessionManager;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Base visual e de dados dos painéis operacionais. */
public abstract class BaseEmployeeDashboardActivity extends AppCompatActivity {

    protected static class DashboardAction {
        final String title;
        final String subtitle;
        final Class<?> destination;
        final String permissionKey;

        DashboardAction(String title, String subtitle, Class<?> destination, String permissionKey) {
            this.title = title;
            this.subtitle = subtitle;
            this.destination = destination;
            this.permissionKey = permissionKey;
        }
    }

    private final java.util.List<DashboardAction> actions = new java.util.ArrayList<>();
    private DatabaseReference root;
    private String empresaId;
    private String unidadeId;
    private String unidadeNome;
    private String pratoAtual;
    private DataSnapshot currentUserSnapshot;
    private String currentCargoRaw;

    private TextView txtGreeting;
    private TextView txtProfile;
    private TextView txtDate;
    private TextView txtMenuMeal;
    private TextView txtMenuSide;
    private TextView txtMenuAllergens;
    private TextView txtTasks;
    private TextView txtLowStock;
    private TextView txtWasteRate;
    private TextView txtQualityStatus;
    private TextView txtSyncStatus;
    private LinearLayout actionsContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_employee_dashboard);
        root = FirebaseConstants.getDatabase().getReference();
        bindViews();
        configureDashboardActions();
        renderActions();
        configureClicks();
        loadCurrentUserContext();
    }

    protected abstract String getFallbackRoleName();

    protected abstract void configureDashboardActions();

    protected final void addAction(String title, String subtitle, Class<?> destination) {
        addAction(title, subtitle, destination, permissionForDestination(destination));
    }

    protected final void addAction(String title, String subtitle, Class<?> destination, String permissionKey) {
        actions.add(new DashboardAction(title, subtitle, destination, permissionKey));
    }

    private void bindViews() {
        txtGreeting = findViewById(R.id.txtEmployeeGreeting);
        txtProfile = findViewById(R.id.txtEmployeeProfile);
        txtDate = findViewById(R.id.txtEmployeeDate);
        txtMenuMeal = findViewById(R.id.txtEmployeeMenuMeal);
        txtMenuSide = findViewById(R.id.txtEmployeeMenuSide);
        txtMenuAllergens = findViewById(R.id.txtEmployeeMenuAllergens);
        txtTasks = findViewById(R.id.txtEmployeeTasks);
        txtLowStock = findViewById(R.id.txtEmployeeLowStock);
        txtWasteRate = findViewById(R.id.txtEmployeeWasteRate);
        txtQualityStatus = findViewById(R.id.txtEmployeeQualityStatus);
        txtSyncStatus = findViewById(R.id.txtEmployeeSyncStatus);
        actionsContainer = findViewById(R.id.employeeActionsContainer);

        Locale locale = new Locale("pt", "BR");
        txtDate.setText(new SimpleDateFormat("EEEE, dd 'de' MMMM", locale)
                .format(Calendar.getInstance().getTime()));
    }

    private void configureClicks() {
        findViewById(R.id.cardEmployeeMenu).setOnClickListener(v -> openScreen(CardapioDiaActivity.class));
        findViewById(R.id.cardEmployeeTasks).setOnClickListener(v -> openScreen(GestaoPreparoActivity.class));
        findViewById(R.id.cardEmployeeStock).setOnClickListener(v -> openScreen(GestaoIngredientesActivity.class));
        findViewById(R.id.cardEmployeeQuality).setOnClickListener(v -> openScreen(QualidadeOperacionalActivity.class));
        findViewById(R.id.btnEmployeeLogout).setOnClickListener(v -> logout());
    }

    private void renderActions() {
        actionsContainer.removeAllViews();
        for (DashboardAction action : actions) {
            if (currentUserSnapshot != null && !PermissaoAcesso.permitido(
                    currentUserSnapshot, action.permissionKey, currentCargoRaw)) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(10), dp(12), dp(10));
            row.setMinimumHeight(dp(70));
            row.setBackgroundResource(R.drawable.manager_card_pressed);
            row.setElevation(dp(2));
            row.setClickable(true);
            row.setFocusable(true);

            LinearLayout copy = new LinearLayout(this);
            copy.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            copy.setLayoutParams(copyParams);

            TextView title = new TextView(this);
            title.setText(action.title);
            title.setTextColor(Color.rgb(21, 32, 43));
            title.setTextSize(15);
            title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);

            TextView subtitle = new TextView(this);
            subtitle.setText(action.subtitle);
            subtitle.setTextColor(Color.rgb(103, 113, 125));
            subtitle.setTextSize(12);
            subtitle.setMaxLines(2);
            subtitle.setPadding(0, dp(3), 0, 0);

            TextView arrow = new TextView(this);
            arrow.setText("›");
            arrow.setTextColor(Color.rgb(216, 137, 19));
            arrow.setTextSize(27);
            arrow.setGravity(Gravity.CENTER);
            arrow.setContentDescription("Abrir " + action.title);
            arrow.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(48)));

            copy.addView(title);
            copy.addView(subtitle);
            row.addView(copy);
            row.addView(arrow);
            row.setOnClickListener(v -> openScreen(action.destination));

            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.setMargins(0, 0, 0, dp(9));
            actionsContainer.addView(row, rowParams);
        }
    }

    private void loadCurrentUserContext() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            logout();
            return;
        }

        root.child(FirebaseConstants.NODE_USUARIOS).child(user.getUid())
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
                        if (isFinishing() || isDestroyed() || current == null
                                || !user.getUid().equals(current.getUid())) return;
                        if (!snapshot.exists() || Boolean.FALSE.equals(snapshot.child("ativo").getValue(Boolean.class))) {
                            Toast.makeText(BaseEmployeeDashboardActivity.this,
                                    "Conta sem acesso ao sistema.", Toast.LENGTH_LONG).show();
                            logout();
                            return;
                        }

                        empresaId = stringValue(snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID));
                        if (empresaId.isEmpty()) {
                            showContextError("Sua conta não está vinculada a uma empresa.");
                            return;
                        }

                        unidadeId = firstNonEmpty(
                                stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_ID)),
                                stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_CODIGO)));
                        unidadeNome = stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_NOME));
                        if (unidadeId.isEmpty()) {
                            showContextError("Sua conta não está vinculada a uma unidade.");
                            return;
                        }
                        String nome = stringValue(snapshot.child(FirebaseConstants.FIELD_NOME));
                        String cargoRaw = stringValue(snapshot.child(FirebaseConstants.FIELD_CARGO));
                        String cargo = cargoRaw.isEmpty() ? getFallbackRoleName() : Cargo.fromString(cargoRaw).getNome();
                        String jornada = firstNonEmpty(
                                stringValue(snapshot.child(FirebaseConstants.FIELD_TURNO)),
                                stringValue(snapshot.child(FirebaseConstants.FIELD_HORARIO)),
                                stringValue(snapshot.child(FirebaseConstants.FIELD_PLANTAO)));

                        txtGreeting.setText("Olá, " + firstNonEmpty(firstName(nome), getFallbackRoleName()));
                        String local = unidadeNome.isEmpty() ? "Unidade não informada" : unidadeNome;
                        txtProfile.setText(cargo + " · " + local + (jornada.isEmpty() ? "" : " · " + jornada));
                        txtSyncStatus.setText("Dados da unidade sincronizados");
                        currentUserSnapshot = snapshot;
                        currentCargoRaw = cargoRaw;
                        addGrantedSupplementalActions(snapshot, cargoRaw);
                        renderActions();
                        applySummaryPermissions(snapshot, cargoRaw);
                        loadOperationalSummary();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        showContextError("Não foi possível validar sua empresa.");
                    }
                });
    }

    private void addGrantedSupplementalActions(DataSnapshot user, String cargoRaw) {
        addIfGranted(user, cargoRaw, PermissaoAcesso.PLANEJAMENTO_SEMANAL,
                "Planejamento semanal", "Cardápios e demanda prevista da unidade", VisaoSemanalActivity.class);
        addIfGranted(user, cargoRaw, PermissaoAcesso.COMPRAS,
                "Lista de compras", "Necessidades consolidadas e solicitações", ListaComprasActivity.class);
        addIfGranted(user, cargoRaw, PermissaoAcesso.RESERVAS,
                "Reservas do dia", "Demanda confirmada por refeição", ListaReservasActivity.class);
        addIfGranted(user, cargoRaw, PermissaoAcesso.SOLICITACOES_REFEICAO,
                "Refeições extras", "Aprovação e atendimento por setor e plantão", SolicitacoesRefeicaoActivity.class);
        addIfGranted(user, cargoRaw, PermissaoAcesso.CENSO_ALIMENTAR,
                "Censo alimentar", "Pacientes e acompanhantes da refeição atual", CensoAlimentarActivity.class);
    }

    private void addIfGranted(DataSnapshot user, String cargoRaw, String permissionKey,
                              String title, String subtitle, Class<?> destination) {
        if (!PermissaoAcesso.permitido(user, permissionKey, cargoRaw) || containsDestination(destination)) return;
        addAction(title, subtitle, destination, permissionKey);
    }

    private boolean containsDestination(Class<?> destination) {
        for (DashboardAction action : actions) {
            if (action.destination == destination) return true;
        }
        return false;
    }

    private void applySummaryPermissions(DataSnapshot user, String cargoRaw) {
        setPermissionVisibility(R.id.cardEmployeeMenu,
                PermissaoAcesso.permitido(user, PermissaoAcesso.CARDAPIOS, cargoRaw));
        setPermissionVisibility(R.id.cardEmployeeTasks,
                PermissaoAcesso.permitido(user, PermissaoAcesso.PRODUCAO, cargoRaw));
        setPermissionVisibility(R.id.cardEmployeeStock,
                PermissaoAcesso.permitido(user, PermissaoAcesso.ESTOQUE, cargoRaw));
        setPermissionVisibility(R.id.cardEmployeeQuality,
                PermissaoAcesso.permitido(user, PermissaoAcesso.QUALIDADE, cargoRaw));
    }

    private void setPermissionVisibility(int viewId, boolean visible) {
        View view = findViewById(viewId);
        if (view != null) view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private String permissionForDestination(Class<?> destination) {
        if (destination == CardapioDiaActivity.class || destination == HistoricoMudancasActivity.class) {
            return PermissaoAcesso.CARDAPIOS;
        }
        if (destination == VisaoSemanalActivity.class || destination == PlanejamentoDesperdicioActivity.class) {
            return PermissaoAcesso.PLANEJAMENTO_SEMANAL;
        }
        if (destination == GestaoPreparoActivity.class || destination == DashboardPreparoActivity.class) {
            return PermissaoAcesso.PRODUCAO;
        }
        if (destination == GestaoIngredientesActivity.class) return PermissaoAcesso.ESTOQUE;
        if (destination == ListaComprasActivity.class) return PermissaoAcesso.COMPRAS;
        if (destination == ListaReservasActivity.class) return PermissaoAcesso.RESERVAS;
        if (destination == QualidadeOperacionalActivity.class) return PermissaoAcesso.QUALIDADE;
        if (destination == PassagemTurnoActivity.class) return PermissaoAcesso.PASSAGEM_TURNO;
        if (destination == SolicitacoesRefeicaoActivity.class) return PermissaoAcesso.SOLICITACOES_REFEICAO;
        if (destination == CensoAlimentarActivity.class) return PermissaoAcesso.CENSO_ALIMENTAR;
        return PermissaoAcesso.CARDAPIOS;
    }

    private void loadOperationalSummary() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(Calendar.getInstance().getTime());
        DatabaseReference company = root.child(FirebaseConstants.NODE_EMPRESAS).child(empresaId);
        loadTodayMenu(company, today);
        loadTaskCount(company, today);
        loadStockCount(company);
        loadLatestWaste(company);
    }

    private void loadTodayMenu(DatabaseReference company, String today) {
        company.child(FirebaseConstants.NODE_CARDAPIOS).child(today)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        DataSnapshot source = menuSource(snapshot);
                        pratoAtual = firstNonEmpty(stringValue(source.child("pratoPrincipal")),
                                stringValue(source.child("proteina")), stringValue(source.child("prato")));
                        String side = firstNonEmpty(stringValue(source.child("guarnicao")),
                                stringValue(source.child("acompanhamento")), stringValue(source.child("salada")));
                        txtMenuMeal.setText(pratoAtual.isEmpty() ? "Nenhum cardápio publicado hoje" : pratoAtual);
                        txtMenuSide.setText(side.isEmpty() ? "Consulte o planejamento da unidade" : side);
                        loadTechnicalSheet(company);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        txtMenuMeal.setText("Cardápio indisponível");
                        txtMenuSide.setText(error.getMessage());
                    }
                });
    }

    private void loadTechnicalSheet(DatabaseReference company) {
        company.child(FirebaseConstants.NODE_FICHAS_TECNICAS).orderByChild("unidadeId").equalTo(unidadeId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        DataSnapshot selected = null;
                        String normalizedMeal = normalize(pratoAtual);
                        for (DataSnapshot child : snapshot.getChildren()) {
                            if (!belongsToUnit(child)) continue;
                            String name = stringValue(child.child("nome"));
                            String normalizedName = normalize(name);
                            if (!normalizedMeal.isEmpty() && (normalizedName.contains(normalizedMeal)
                                    || normalizedMeal.contains(normalizedName))) {
                                selected = child;
                                break;
                            }
                            if (selected == null) selected = child;
                        }
                        if (selected == null) {
                            txtMenuAllergens.setText("Alergênicos: ficha técnica não vinculada");
                            return;
                        }
                        String allergens = joinChildren(selected.child("alergenicos"));
                        txtMenuAllergens.setText(allergens.isEmpty()
                                ? "Alergênicos: nenhum declarado"
                                : "Alergênicos: " + allergens);
                    }

                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        txtMenuAllergens.setText("Alergênicos indisponíveis");
                    }
                });
    }

    private void loadTaskCount(DatabaseReference company, String today) {
        company.child(FirebaseConstants.NODE_TAREFAS).orderByChild("unidadeId").equalTo(unidadeId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        int pending = 0;
                        for (DataSnapshot child : snapshot.getChildren()) {
                            if (!belongsToUnit(child)) continue;
                            String date = firstNonEmpty(stringValue(child.child("dataCardapio")),
                                    stringValue(child.child("data")));
                            String status = normalize(stringValue(child.child("status")));
                            if ((date.isEmpty() || today.equals(date)) && !status.contains("conclu")) pending++;
                        }
                        txtTasks.setText(String.valueOf(pending));
                    }

                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        txtTasks.setText("-");
                    }
                });
    }

    private void loadStockCount(DatabaseReference company) {
        company.child(FirebaseConstants.NODE_INGREDIENTES).orderByChild("unidadeId").equalTo(unidadeId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        int low = 0;
                        for (DataSnapshot child : snapshot.getChildren()) {
                            if (!belongsToUnit(child)) continue;
                            String status = normalize(stringValue(child.child("status")));
                            double quantity = numberValue(child.child("quantidadeNumero"));
                            double minimum = numberValue(child.child("quantidadeMinima"));
                            if (status.contains("falt") || status.contains("parcial") || status.contains("baixo")
                                    || status.contains("vencid") || minimum > 0 && quantity < minimum) low++;
                        }
                        txtLowStock.setText(String.valueOf(low));
                    }

                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        txtLowStock.setText("-");
                    }
                });
    }

    private void loadLatestWaste(DatabaseReference company) {
        company.child(FirebaseConstants.NODE_DESPERDICIOS).orderByChild("unidadeId").equalTo(unidadeId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        DataSnapshot latest = null;
                        long latestTimestamp = Long.MIN_VALUE;
                        for (DataSnapshot child : snapshot.getChildren()) {
                            if (!belongsToUnit(child)) continue;
                            long timestamp = (long) numberValue(child.child("criadoEm"));
                            if (latest == null || timestamp >= latestTimestamp) {
                                latest = child;
                                latestTimestamp = timestamp;
                            }
                        }
                        if (latest == null) {
                            txtWasteRate.setText("Sem medição");
                            txtQualityStatus.setText("Registre a primeira aferição da unidade");
                            return;
                        }
                        double production = numberValue(latest.child("producaoKg"));
                        double loss = numberValue(latest.child("sobraLimpaKg"))
                                + numberValue(latest.child("restoKg"));
                        double rate = production <= 0 ? 0 : loss * 100d / production;
                        txtWasteRate.setText(String.format(new Locale("pt", "BR"), "%.1f%%", rate));
                        txtQualityStatus.setText(rate > 10 ? "Atenção: desperdício acima de 10%" : "Desperdício sob controle");
                    }

                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        txtWasteRate.setText("Indisponível");
                        txtQualityStatus.setText("Não foi possível consultar qualidade");
                    }
                });
    }

    private DataSnapshot menuSource(DataSnapshot snapshot) {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String preferred = hour >= 16 ? FirebaseConstants.TURNO_NOITE : FirebaseConstants.TURNO_TARDE;
        if (snapshot.hasChild(preferred)) return snapshot.child(preferred);
        if (snapshot.hasChild(FirebaseConstants.TURNO_TARDE)) return snapshot.child(FirebaseConstants.TURNO_TARDE);
        if (snapshot.hasChild(FirebaseConstants.TURNO_NOITE)) return snapshot.child(FirebaseConstants.TURNO_NOITE);
        return snapshot;
    }

    private boolean belongsToUnit(DataSnapshot snapshot) {
        String recordUnit = stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_ID));
        if (!recordUnit.isEmpty()) return recordUnit.equals(unidadeId);
        String normalizedUnit = normalize(unidadeId + " " + unidadeNome);
        return normalizedUnit.contains("matriz") || normalizedUnit.contains("principal");
    }

    private void showContextError(String message) {
        txtSyncStatus.setText(message);
        txtSyncStatus.setTextColor(Color.rgb(255, 192, 120));
        txtMenuMeal.setText("Acesso não configurado");
        txtMenuSide.setText("Peça ao administrador para revisar empresa e unidade.");
    }

    protected final void openScreen(Class<?> destination) {
        try {
            startActivity(new Intent(this, destination));
        } catch (Exception error) {
            Toast.makeText(this, "Não foi possível abrir esta tela agora.", Toast.LENGTH_SHORT).show();
        }
    }

    private void logout() {
        SessionManager.signOutAndOpenLogin(this);
    }

    private static String firstName(String name) {
        String clean = name == null ? "" : name.trim();
        int separator = clean.indexOf(' ');
        return separator > 0 ? clean.substring(0, separator) : clean;
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) if (value != null && !value.trim().isEmpty()) return value.trim();
        return "";
    }

    private static String stringValue(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static double numberValue(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        if (value instanceof Number) return ((Number) value).doubleValue();
        if (value instanceof String) {
            try { return Double.parseDouble(((String) value).replace(',', '.').trim()); }
            catch (NumberFormatException ignored) { return 0; }
        }
        return 0;
    }

    private static String joinChildren(DataSnapshot snapshot) {
        StringBuilder value = new StringBuilder();
        if (snapshot.hasChildren()) {
            for (DataSnapshot child : snapshot.getChildren()) {
                String part = stringValue(child);
                if (!part.isEmpty()) {
                    if (value.length() > 0) value.append(", ");
                    value.append(part);
                }
            }
        } else {
            value.append(stringValue(snapshot));
        }
        return value.toString();
    }

    private static String normalize(String value) {
        String clean = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return clean.toLowerCase(Locale.ROOT).trim();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
