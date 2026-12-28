package com.example.visualizadorapp;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.utils.CardapioPublicado;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class CardapioDiaActivity extends AppCompatActivity {
    private static final Locale PT_BR = new Locale("pt", "BR");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", PT_BR);

    private TextView context;
    private TextView message;
    private LinearLayout menuContainer;
    private DatabaseReference profileRef;
    private ValueEventListener profileListener;
    private Runnable stopWatching;
    private List<String> scope = Collections.emptyList();
    private String observedDate;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cardapio_dia);
        context = findViewById(R.id.dailyMenuContext);
        message = findViewById(R.id.dailyMenuStatus);
        menuContainer = findViewById(R.id.dailyMenuList);
        findViewById(R.id.dailyMenuBack).setOnClickListener(view -> finish());
    }

    @Override protected void onStart() {
        super.onStart();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            showMessage(R.string.cardapio_dia_sem_sessao);
            return;
        }
        showMessage(R.string.cardapio_dia_carregando);
        DatabaseReference root = FirebaseConstants.getDatabase().getReference();
        profileRef = root.child(FirebaseConstants.NODE_USUARIOS).child(user.getUid());
        profileListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot profile) {
                if (profileListener != this) return;
                String company = value(profile, "empresaId");
                if (company.isEmpty() || !PermissaoAcesso.permitido(profile, PermissaoAcesso.CARDAPIOS,
                        value(profile, "cargo"))) {
                    stopMenu();
                    context.setText("");
                    showMessage(R.string.cardapio_dia_sem_acesso);
                    return;
                }

                LocalDate today = LocalDate.now();
                String unitName = value(profile, "unidadeNome");
                context.setText(unitName.isEmpty() ? today.format(DATA)
                        : getString(R.string.cardapio_dia_contexto, unitName, today.format(DATA)));
                List<String> nextScope = CardapioPublicado.escopo(profile);
                String date = today.toString();
                if (nextScope.equals(scope) && date.equals(observedDate)) return;
                stopMenu();
                scope = nextScope;
                observedDate = date;
                showMessage(R.string.cardapio_dia_carregando);
                stopWatching = CardapioPublicado.observar(root.child(FirebaseConstants.NODE_EMPRESAS).child(company),
                        date, profile, CardapioDiaActivity.this::render);
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (profileListener != this) return;
                stopMenu();
                context.setText("");
                showMessage(R.string.cardapio_dia_indisponivel);
            }
        };
        profileRef.addValueEventListener(profileListener);
    }

    @Override protected void onStop() {
        if (profileListener != null) profileRef.removeEventListener(profileListener);
        profileListener = null;
        stopMenu();
        menuContainer.removeAllViews();
        super.onStop();
    }

    private void stopMenu() {
        if (stopWatching != null) stopWatching.run();
        stopWatching = null;
        scope = Collections.emptyList();
        observedDate = null;
    }

    private void showMessage(int resource) {
        menuContainer.removeAllViews();
        message.setText(resource);
        message.setVisibility(View.VISIBLE);
    }

    private void render(CardapioPublicado.Dia day) {
        menuContainer.removeAllViews();
        message.setVisibility(View.GONE);
        addMeal(R.string.cardapio_dia_almoco, day.refeicao(true));
        addMeal(R.string.cardapio_dia_jantar, day.refeicao(false));
    }

    private void addMeal(int title, DataSnapshot meal) {
        View card = getLayoutInflater().inflate(R.layout.item_cardapio_dia_consulta, menuContainer, false);
        ((TextView) card.findViewById(R.id.dailyMealTitle)).setText(title);
        LinearLayout details = card.findViewById(R.id.dailyMealDetails);
        if (meal == null) {
            TextView empty = card.findViewById(R.id.dailyMealEmpty);
            empty.setVisibility(View.VISIBLE);
        } else {
            mealFields(meal).forEach((label, content) -> {
                View row = getLayoutInflater().inflate(R.layout.item_cardapio_dia_campo, details, false);
                ((TextView) row.findViewById(R.id.dailyMenuFieldName)).setText(label);
                ((TextView) row.findViewById(R.id.dailyMenuFieldValue)).setText(content);
                details.addView(row);
            });
        }
        menuContainer.addView(card);
    }

    private static Map<Integer, String> mealFields(DataSnapshot meal) {
        Map<Integer, String> fields = new LinkedHashMap<>();
        Object raw = meal.getValue();
        if (raw instanceof String) {
            addField(fields, R.string.cardapio_dia_prato, ((String) raw).trim());
            return fields;
        }

        addField(fields, R.string.cardapio_dia_prato, value(meal, "pratoPrincipal", "prato", "proteina", "principal"));
        String guarnicao = value(meal, "guarnicao");
        String acompanhamento = value(meal, "acompanhamento");
        String guarnicaoPaciente = value(meal, "guarnicaoPaciente", "guarnicao_paciente");
        addField(fields, R.string.cardapio_dia_guarnicao, guarnicao);
        if (!acompanhamento.equalsIgnoreCase(guarnicao) && !acompanhamento.equalsIgnoreCase(guarnicaoPaciente)) {
            addField(fields, R.string.cardapio_dia_acompanhamento, acompanhamento);
        }
        addField(fields, R.string.cardapio_dia_salada, value(meal, "salada"));
        addField(fields, R.string.cardapio_dia_sobremesa, value(meal, "sobremesaLocal", "sobremesa"));
        addField(fields, R.string.cardapio_dia_sobremesa_transporte, value(meal, "sobremesaJacira", "sobremesaTransporte"));
        addField(fields, R.string.cardapio_dia_prato_paciente, value(meal, "proteinaPaciente", "pratoPaciente", "proteina_paciente"));
        addField(fields, R.string.cardapio_dia_guarnicao_paciente, guarnicaoPaciente);
        addField(fields, R.string.cardapio_dia_alergenicos, value(meal, "alergenicos", "alergênicos", "restricoes"));
        addField(fields, R.string.cardapio_dia_observacao, value(meal, "observacao", "obs"));
        return fields;
    }

    private static void addField(Map<Integer, String> fields, int label, String content) {
        if (!content.isEmpty()) fields.put(label, content);
    }

    private static String value(DataSnapshot node, String... keys) {
        for (String key : keys) {
            DataSnapshot field = node.child(key);
            Object value = field.getValue();
            if (value instanceof String) {
                String text = ((String) value).trim();
                if (!text.isEmpty() && !"-".equals(text)) return text;
            } else if (field.hasChildren()) {
                StringBuilder list = new StringBuilder();
                for (DataSnapshot child : field.getChildren()) {
                    if (child.getValue() instanceof String && !child.getValue().toString().trim().isEmpty()) {
                        if (list.length() > 0) list.append(", ");
                        list.append(child.getValue().toString().trim());
                    }
                }
                if (list.length() > 0) return list.toString();
            }
        }
        return "";
    }
}
