package com.example.visualizadorapp;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.model.Cargo;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.PadroesOperacionais;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Consulta fichas técnicas e registra aferições sincronizadas com o painel web. */
public class QualidadeOperacionalActivity extends AppCompatActivity {

    private DatabaseReference root;
    private String empresaId;
    private String unidadeId;
    private String unidadeNome;
    private String responsavel;

    private TextView txtContext;
    private TextView txtWasteSummary;
    private TextView txtEmptySheets;
    private LinearLayout sheetsContainer;
    private LinearLayout wasteForm;
    private Spinner spinnerMeal;
    private EditText edtMeals;
    private EditText edtProduction;
    private EditText edtCleanLeftover;
    private EditText edtPlateWaste;
    private EditText edtReason;
    private Button btnSave;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_qualidade_operacional);
        root = FirebaseConstants.getDatabase().getReference();
        bindViews();
        findViewById(R.id.btnQualityBack).setOnClickListener(v -> finish());
        btnSave.setOnClickListener(v -> saveWasteMeasurement());
        loadUserContext();
    }

    private void bindViews() {
        txtContext = findViewById(R.id.txtQualityContext);
        txtWasteSummary = findViewById(R.id.txtQualityWasteSummary);
        txtEmptySheets = findViewById(R.id.txtQualityEmptySheets);
        sheetsContainer = findViewById(R.id.qualitySheetsContainer);
        wasteForm = findViewById(R.id.qualityWasteForm);
        spinnerMeal = findViewById(R.id.spinnerQualityMeal);
        edtMeals = findViewById(R.id.edtQualityMeals);
        edtProduction = findViewById(R.id.edtQualityProduction);
        edtCleanLeftover = findViewById(R.id.edtQualityCleanLeftover);
        edtPlateWaste = findViewById(R.id.edtQualityPlateWaste);
        edtReason = findViewById(R.id.edtQualityReason);
        btnSave = findViewById(R.id.btnQualitySave);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"Almoço", "Jantar", "Ceia", "Café da manhã"});
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerMeal.setAdapter(adapter);
    }

    private void loadUserContext() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        root.child(FirebaseConstants.NODE_USUARIOS).child(user.getUid())
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        empresaId = stringValue(snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID));
                        unidadeId = firstNonEmpty(
                                stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_ID)),
                                stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_CODIGO)));
                        unidadeNome = stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_NOME));
                        responsavel = stringValue(snapshot.child(FirebaseConstants.FIELD_NOME));
                        if (empresaId.isEmpty()) {
                            txtContext.setText("Conta sem empresa vinculada");
                            wasteForm.setVisibility(View.GONE);
                            return;
                        }
                        if (unidadeId.isEmpty()) {
                            txtContext.setText("Conta sem unidade vinculada");
                            wasteForm.setVisibility(View.GONE);
                            return;
                        }

                        String cargoRaw = stringValue(snapshot.child(FirebaseConstants.FIELD_CARGO));
                        String tipo = stringValue(snapshot.child(FirebaseConstants.FIELD_TIPO));
                        boolean productionPermission = Boolean.TRUE.equals(
                                snapshot.child("permissoes").child("producao").getValue(Boolean.class));
                        Cargo cargo = Cargo.fromString(cargoRaw);
                        boolean canWrite = com.example.visualizadorapp.utils.PermissaoAcesso.permitido(snapshot, "qualidade", cargoRaw);
                        wasteForm.setVisibility(canWrite ? View.VISIBLE : View.GONE);
                        txtContext.setText((unidadeNome.isEmpty() ? "Unidade não informada" : unidadeNome)
                                + " · Dados operacionais");
                        loadSheets();
                        loadLatestWaste();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        txtContext.setText("Não foi possível validar o acesso");
                        wasteForm.setVisibility(View.GONE);
                    }
                });
    }

    private void loadSheets() {
        companyNode(FirebaseConstants.NODE_FICHAS_TECNICAS).orderByChild("unidadeId").equalTo(unidadeId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        sheetsContainer.removeAllViews();
                        int count = 0;
                        for (DataSnapshot child : snapshot.getChildren()) {
                            if (!belongsToUnit(child)) continue;
                            addSheetCard(child);
                            count++;
                        }
                        txtEmptySheets.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        txtEmptySheets.setText("Não foi possível carregar as fichas técnicas.");
                        txtEmptySheets.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void addSheetCard(DataSnapshot snapshot) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(13), dp(12), dp(13), dp(12));
        card.setBackgroundResource(R.drawable.employee_outline_background);

        TextView title = new TextView(this);
        title.setText(firstNonEmpty(stringValue(snapshot.child("nome")), "Preparação sem nome"));
        title.setTextColor(getColor(android.R.color.black));
        title.setTextSize(15);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);

        String allergens = joinChildren(snapshot.child("alergenicos"));
        TextView warning = new TextView(this);
        warning.setText(allergens.isEmpty() ? "Alergênicos: nenhum declarado" : "Alergênicos: " + allergens);
        warning.setTextColor(allergens.isEmpty() ? 0xFF486455 : 0xFFA24F00);
        warning.setTextSize(12);
        warning.setPadding(0, dp(6), 0, 0);

        TextView nutrition = new TextView(this);
        String portions = stringValue(snapshot.child("rendimentoPorcoes"));
        String weight = stringValue(snapshot.child("pesoPorcao"));
        String calories = stringValue(snapshot.child("calorias"));
        nutrition.setText(firstNonEmpty(portions, "-") + " porções · "
                + firstNonEmpty(weight, "-") + " g · " + firstNonEmpty(calories, "-") + " kcal");
        nutrition.setTextColor(0xFF68727E);
        nutrition.setTextSize(12);
        nutrition.setPadding(0, dp(5), 0, 0);

        card.addView(title);
        card.addView(warning);
        card.addView(nutrition);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(8));
        sheetsContainer.addView(card, params);
    }

    private void loadLatestWaste() {
        companyNode(FirebaseConstants.NODE_DESPERDICIOS).orderByChild("unidadeId").equalTo(unidadeId)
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
                            txtWasteSummary.setText("Nenhuma aferição registrada nesta unidade.");
                            return;
                        }
                        double production = numberValue(latest.child("producaoKg"));
                        double clean = numberValue(latest.child("sobraLimpaKg"));
                        double plate = numberValue(latest.child("restoKg"));
                        double rate = production <= 0 ? 0 : (clean + plate) * 100d / production;
                        txtWasteSummary.setText(String.format(new Locale("pt", "BR"),
                                "%s · %s\nProduzido %.1f kg · sobra %.1f kg · resto %.1f kg · índice %.1f%%",
                                firstNonEmpty(stringValue(latest.child("data")), "Sem data"),
                                firstNonEmpty(stringValue(latest.child("refeicao")), "Refeição"),
                                production, clean, plate, rate));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        txtWasteSummary.setText("Não foi possível consultar as aferições.");
                    }
                });
    }

    private void saveWasteMeasurement() {
        Integer mealsValue = PadroesOperacionais.numeroInteiroPositivo(edtMeals.getText().toString());
        Float productionValue = PadroesOperacionais.numeroDecimalValido(edtProduction.getText().toString());
        Float cleanValue = PadroesOperacionais.numeroDecimalValido(edtCleanLeftover.getText().toString());
        Float plateValue = PadroesOperacionais.numeroDecimalValido(edtPlateWaste.getText().toString());
        if (mealsValue == null || productionValue == null || productionValue <= 0
                || cleanValue == null || plateValue == null
                || cleanValue + plateValue > productionValue) {
            Toast.makeText(this, "Revise refeições, produção e pesos informados.", Toast.LENGTH_LONG).show();
            return;
        }
        int meals = mealsValue;
        double production = productionValue;
        double clean = cleanValue;
        double plate = plateValue;

        btnSave.setEnabled(false);
        String id = companyNode(FirebaseConstants.NODE_DESPERDICIOS).push().getKey();
        if (id == null) {
            btnSave.setEnabled(true);
            return;
        }
        long now = System.currentTimeMillis();
        Calendar calendar = Calendar.getInstance();
        Map<String, Object> record = new HashMap<>();
        record.put("id", id);
        record.put("empresaId", empresaId);
        record.put("data", new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(calendar.getTime()));
        record.put("dataIso", new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.getTime()));
        record.put("unidadeId", unidadeId);
        record.put("unidadeNome", unidadeNome);
        record.put("refeicao", spinnerMeal.getSelectedItem().toString());
        record.put("refeicoesServidas", meals);
        record.put("producaoKg", production);
        record.put("sobraLimpaKg", clean);
        record.put("restoKg", plate);
        record.put("motivo", edtReason.getText().toString().trim());
        record.put("responsavel", firstNonEmpty(responsavel, "Equipe da unidade"));
        record.put("criadoEm", now);

        companyNode(FirebaseConstants.NODE_DESPERDICIOS).child(id).setValue(record)
                .addOnCompleteListener(task -> {
                    btnSave.setEnabled(true);
                    if (task.isSuccessful()) {
                        clearForm();
                        loadLatestWaste();
                        Toast.makeText(this, "Aferição sincronizada com o painel web.", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Não foi possível salvar. Verifique sua permissão.", Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void clearForm() {
        edtMeals.setText("");
        edtProduction.setText("");
        edtCleanLeftover.setText("");
        edtPlateWaste.setText("");
        edtReason.setText("");
    }

    private DatabaseReference companyNode(String node) {
        return root.child(FirebaseConstants.NODE_EMPRESAS).child(empresaId).child(node);
    }

    private boolean belongsToUnit(DataSnapshot snapshot) {
        String recordUnit = stringValue(snapshot.child(FirebaseConstants.FIELD_UNIDADE_ID));
        if (!recordUnit.isEmpty()) return recordUnit.equals(unidadeId);
        String local = (unidadeId + " " + unidadeNome).toLowerCase(Locale.ROOT);
        return local.contains("matriz") || local.contains("principal");
    }

    private static double numberValue(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        if (value instanceof Number) return ((Number) value).doubleValue();
        if (value instanceof String) {
            try { return Double.parseDouble(((String) value).replace(',', '.').trim()); }
            catch (Exception ignored) { return 0; }
        }
        return 0;
    }

    private static String stringValue(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        return value == null ? "" : String.valueOf(value).trim();
    }

    private static String joinChildren(DataSnapshot snapshot) {
        StringBuilder result = new StringBuilder();
        if (snapshot.hasChildren()) {
            for (DataSnapshot child : snapshot.getChildren()) {
                String value = stringValue(child);
                if (value.isEmpty()) continue;
                if (result.length() > 0) result.append(", ");
                result.append(value);
            }
        } else {
            result.append(stringValue(snapshot));
        }
        return result.toString();
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) if (value != null && !value.trim().isEmpty()) return value.trim();
        return "";
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
