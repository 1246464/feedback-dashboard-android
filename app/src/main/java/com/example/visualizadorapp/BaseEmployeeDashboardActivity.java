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
import com.example.visualizadorapp.utils.CardapioPainel;
import com.example.visualizadorapp.utils.FiltroVisibilidadeCardapio;
import com.example.visualizadorapp.utils.PerfilPainel;
import com.example.visualizadorapp.utils.SessionManager;
import com.example.visualizadorapp.utils.PermissaoAcesso;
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
    private DatabaseReference menuRef;
    private ValueEventListener menuListener;
    private long profileRevision;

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
        limparPerfil();
        configureClicks();
        PerfilPainel.observar(this, this::aplicarPerfil, this::limparPerfil);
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
        findViewById(R.id.cardEmployeeTasks).setOnClickListener(v -> openScreen(GestaoPreparoActivity.class));
        findViewById(R.id.cardEmployeeStock).setOnClickListener(v -> openScreen(GestaoIngredientesActivity.class));
        findViewById(R.id.cardEmployeeQuality).setOnClickListener(v -> openScreen(QualidadeOperacionalActivity.class));
        findViewById(R.id.btnEmployeeLogout).setOnClickListener(v -> logout());
    }

    private void renderActions() {
        actionsContainer.removeAllViews();
        if (currentUserSnapshot == null) return;
        for (DashboardAction action : actions) {
            if (!permitido(action.permissionKey)) continue;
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

    private void aplicarPerfil(DataSnapshot snapshot) {
        if (PerfilPainel.tela(snapshot) != getClass()) {
            limparPerfil();
            PerfilPainel.redirecionar(this);
            return;
        }
        limparPerfil();
        empresaId = stringValue(snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID));
        unidadeId = firstNonEmpty(stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_ID)),
                stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_CODIGO)));
        unidadeNome = stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_NOME));
        if (empresaId.isEmpty() || unidadeId.isEmpty()) {
            showContextError("Sua conta precisa estar vinculada a uma empresa e unidade.");
            return;
        }

        currentUserSnapshot = snapshot;
        currentCargoRaw = stringValue(snapshot.child(FirebaseConstants.FIELD_CARGO));
        Cargo cargo = Cargo.fromString(currentCargoRaw);
        String tituloCargo = cargo == Cargo.USUARIO_COMUM
                ? firstNonEmpty(currentCargoRaw, getFallbackRoleName()) : cargo.getNome();
        String nome = stringValue(snapshot.child(FirebaseConstants.FIELD_NOME));
        String jornada = firstNonEmpty(stringValue(snapshot.child(FirebaseConstants.FIELD_TURNO)),
                stringValue(snapshot.child(FirebaseConstants.FIELD_HORARIO)),
                stringValue(snapshot.child(FirebaseConstants.FIELD_PLANTAO)));
        txtGreeting.setText("Olá, " + firstNonEmpty(firstName(nome), getFallbackRoleName()));
        txtProfile.setText(tituloCargo + " · " + firstNonEmpty(unidadeNome, unidadeId) + (jornada.isEmpty() ? "" : " · " + jornada));
        txtSyncStatus.setText("Dados da unidade sincronizados");
        addGrantedSupplementalActions(snapshot, currentCargoRaw);
        renderActions();
        applySummaryPermissions(snapshot, currentCargoRaw);
        loadOperationalSummary();
    }

    private void limparPerfil() {
        profileRevision++;
        removerMenuListener();
        currentUserSnapshot = null;
        currentCargoRaw = null;
        renderActions();
        setPermissionVisibility(R.id.cardEmployeeMenu, false);
        setPermissionVisibility(R.id.cardEmployeeTasks, false);
        setPermissionVisibility(R.id.cardEmployeeStock, false);
        setPermissionVisibility(R.id.cardEmployeeQuality, false);
        txtMenuMeal.setText("Consultando cardápio…");
        txtMenuSide.setText("");
        txtMenuAllergens.setVisibility(View.GONE);
        txtTasks.setText("-");
        txtLowStock.setText("-");
        txtWasteRate.setText("-");
        txtQualityStatus.setText("Consultando última aferição");
        txtSyncStatus.setText("Verificando acesso à unidade…");
    }

    private boolean permitido(String key) {
        return currentUserSnapshot != null && PermissaoAcesso.permitido(currentUserSnapshot, key, currentCargoRaw);
    }

    @Override protected void onStop() {
        limparPerfil();
        super.onStop();
    }

    private void removerMenuListener() {
        if (menuRef != null && menuListener != null) menuRef.removeEventListener(menuListener);
        menuRef = null;
        menuListener = null;
    }

    private void addGrantedSupplementalActions(DataSnapshot user, String cargoRaw) {
        addIfGranted(user, cargoRaw, PermissaoAcesso.PRODUCAO,
                "Pré-preparo", "Tarefas e andamento da produção", GestaoPreparoActivity.class);
        addIfGranted(user, cargoRaw, PermissaoAcesso.PASSAGEM_TURNO,
                "Passagem de turno", "Registros e pendências da equipe", PassagemTurnoActivity.class);
        addIfGranted(user, cargoRaw, PermissaoAcesso.ESTOQUE,
                "Estoque", "Saldos, validade e movimentações", GestaoIngredientesActivity.class);
        addIfGranted(user, cargoRaw, PermissaoAcesso.QUALIDADE,
                "Qualidade operacional", "Fichas técnicas e aferições", QualidadeOperacionalActivity.class);
        addIfGranted(user, cargoRaw, PermissaoAcesso.RELATORIOS,
                "Relatórios", "Indicadores e avaliações", EstatisticasActivity.class);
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
        if (destination == HistoricoMudancasActivity.class) {
            return PermissaoAcesso.CARDAPIOS;
        }
        if (destination == VisaoSemanalActivity.class || destination == PlanejamentoDesperdicioActivity.class) {
            return PermissaoAcesso.PLANEJAMENTO_SEMANAL;
        }
        if (destination == GestaoPreparoActivity.class || destination == DashboardPreparoActivity.class) {
            return PermissaoAcesso.PRODUCAO;
        }
        if (destination == EstatisticasActivity.class) return PermissaoAcesso.RELATORIOS;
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
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().getTime());
        DatabaseReference company = root.child(FirebaseConstants.NODE_EMPRESAS).child(empresaId);
        long revision = profileRevision;
        if (permitido(PermissaoAcesso.CARDAPIOS)) loadTodayMenu(company, today, revision);
        if (permitido(PermissaoAcesso.PRODUCAO)) loadTaskCount(company, today, revision);
        if (permitido(PermissaoAcesso.ESTOQUE)) loadStockCount(company, revision);
        if (permitido(PermissaoAcesso.QUALIDADE)) loadLatestWaste(company, revision);
    }

    private void loadTodayMenu(DatabaseReference company, String today, long revision) {
        String horario = stringValue(currentUserSnapshot.child(FirebaseConstants.FIELD_HORARIO));
        String plantao = stringValue(currentUserSnapshot.child(FirebaseConstants.FIELD_PLANTAO));
        String turnoPerfil = normalize(stringValue(currentUserSnapshot.child(FirebaseConstants.FIELD_TURNO)));
        String turnoHorario = FiltroVisibilidadeCardapio.turnoDoHorario(horario);
        company.child(FirebaseConstants.NODE_CONFIGURACOES).child("plantaoReferencia").get().addOnCompleteListener(task -> {
            if (revision != profileRevision) return;
            DataSnapshot ref = task.isSuccessful() ? task.getResult() : null;
            String dataRef = ref == null ? "" : stringValue(ref.child("data"));
            String plantaoRef = ref == null ? "" : stringValue(ref.child("plantao"));
            String turno = turnoHorario;
            if (turno == null) {
                if ("noite".equals(turnoPerfil) || "janta".equals(turnoPerfil) || "jantar".equals(turnoPerfil)) turno = "noite";
                else if ("manha".equals(turnoPerfil) || "tarde".equals(turnoPerfil) || "almoco".equals(turnoPerfil)) turno = "tarde";
                else turno = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) >= 16 ? "noite" : "tarde";
            } else if (!FiltroVisibilidadeCardapio.podeVerCardapio(horario, turno, today, plantao, dataRef, plantaoRef)) {
                txtMenuMeal.setText("Sem cardápio para seu plantão hoje");
                return;
            }
            final String turnoSelecionado = turno;
            menuRef = company.child(FirebaseConstants.NODE_CARDAPIOS).child(today);
            menuListener = new ValueEventListener() {
                @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (revision != profileRevision) return;
                    DataSnapshot source = CardapioPainel.refeicao(snapshot, turnoSelecionado, unidadeId,
                            stringValue(currentUserSnapshot.child(FirebaseConstants.FIELD_UNIDADE_CODIGO)));
                    pratoAtual = source == null ? "" : CardapioPainel.prato(source);
                    txtMenuAllergens.setVisibility(View.GONE);
                    if (pratoAtual.isEmpty()) {
                        txtMenuMeal.setText("Nenhum cardápio publicado para sua unidade e turno");
                        txtMenuSide.setText("");
                        return;
                    }
                    txtMenuMeal.setText(("noite".equals(turnoSelecionado) ? "Jantar" : "Almoço") + " · " + pratoAtual);
                    txtMenuSide.setText(CardapioPainel.complementos(source));
                    loadTechnicalSheet(company, revision);
                }

                @Override public void onCancelled(@NonNull DatabaseError error) {
                    if (revision != profileRevision) return;
                    txtMenuMeal.setText("Cardápio indisponível");
                    txtMenuSide.setText("");
                    txtMenuAllergens.setVisibility(View.GONE);
                }
            };
            menuRef.addValueEventListener(menuListener);
        });
    }

    private void loadTechnicalSheet(DatabaseReference company, long revision) {
        String refeicao = pratoAtual;
        company.child(FirebaseConstants.NODE_FICHAS_TECNICAS).orderByChild("unidadeId").equalTo(unidadeId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (revision != profileRevision || !refeicao.equals(pratoAtual)) return;
                        DataSnapshot selected = null;
                        String normalizedMeal = normalize(pratoAtual);
                        for (DataSnapshot child : snapshot.getChildren()) {
                            if (!belongsToUnit(child)) continue;
                            String name = stringValue(child.child("nome"));
                            String normalizedName = normalize(name);
                            if (!normalizedMeal.isEmpty() && normalizedName.equals(normalizedMeal)) {
                                selected = child;
                                break;
                            }
                        }
                        txtMenuAllergens.setVisibility(View.VISIBLE);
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
                        if (revision == profileRevision && refeicao.equals(pratoAtual)) {
                            txtMenuAllergens.setVisibility(View.VISIBLE);
                            txtMenuAllergens.setText("Alergênicos indisponíveis");
                        }
                    }
                });
    }

    private void loadTaskCount(DatabaseReference company, String today, long revision) {
        company.child(FirebaseConstants.NODE_TAREFAS).orderByChild("unidadeId").equalTo(unidadeId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (revision != profileRevision) return;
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
                        if (revision != profileRevision) return;
                        txtTasks.setText("-");
                    }
                });
    }

    private void loadStockCount(DatabaseReference company, long revision) {
        company.child(FirebaseConstants.NODE_INGREDIENTES).orderByChild("unidadeId").equalTo(unidadeId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (revision != profileRevision) return;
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
                        if (revision != profileRevision) return;
                        txtLowStock.setText("-");
                    }
                });
    }

    private void loadLatestWaste(DatabaseReference company, long revision) {
        company.child(FirebaseConstants.NODE_DESPERDICIOS).orderByChild("unidadeId").equalTo(unidadeId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (revision != profileRevision) return;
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
                        if (revision != profileRevision) return;
                        txtWasteRate.setText("Indisponível");
                        txtQualityStatus.setText("Não foi possível consultar qualidade");
                    }
                });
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
        if (!permitido(permissionForDestination(destination))) return;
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
