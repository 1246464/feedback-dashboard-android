package com.example.visualizadorapp.utils;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Observes the package applied to a company and shares the result with profile permission checks. */
public final class PacoteEmpresa implements AutoCloseable {
    private static final Set<String> MODULES = new HashSet<>(Arrays.asList(
            "cardapios", "reservas", "planejamentoSemanal", "producao", "estoque",
            "compras", "entregas", "qualidade", "financeiro", "relatorios",
            "passagemTurno", "solicitacoesRefeicao", "censoAlimentar"));
    private static final Map<String, Set<String>> RESTRICTIONS = new HashMap<>();

    private final DatabaseReference root = FirebaseConstants.getDatabase().getReference();
    private DatabaseReference assignmentRef;
    private ValueEventListener assignmentListener;
    private DatabaseReference packageRef;
    private ValueEventListener packageListener;
    private String company;
    private Runnable onChange;
    private boolean loaded;

    public static boolean permite(DataSnapshot profile, String permission) {
        String company = profile.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class);
        String module = permission.startsWith("solicitacoesRefeicao") ? "solicitacoesRefeicao"
                : permission.startsWith("censoAlimentar") ? "censoAlimentar" : permission;
        Set<String> allowed = RESTRICTIONS.get(company);
        return !MODULES.contains(module) || allowed == null || allowed.contains(module);
    }

    public void observe(DataSnapshot profile, Runnable callback) {
        String id = profile.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class);
        onChange = callback;
        if (id != null && id.equals(company)) {
            if (loaded) callback.run();
            return;
        }
        close();
        onChange = callback;
        if (id == null || id.trim().isEmpty()) {
            callback.run();
            return;
        }

        company = id;
        assignmentRef = root.child("assinaturasMenuGestor").child(id);
        assignmentListener = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot assignment) {
                if (assignmentListener != this) return;
                String packageId = assignment.getValue(String.class);
                stopPackage();
                if (packageId == null) {
                    update(null);
                    return;
                }
                packageRef = root.child("pacotesMenuGestor").child(packageId);
                packageListener = new ValueEventListener() {
                    @Override public void onDataChange(@NonNull DataSnapshot pack) {
                        if (packageListener != this) return;
                        Set<String> allowed = new HashSet<>();
                        for (DataSnapshot field : pack.child("modulos").getChildren()) {
                            if (Boolean.TRUE.equals(field.getValue(Boolean.class))) allowed.add(field.getKey());
                        }
                        update(allowed);
                    }

                    @Override public void onCancelled(@NonNull DatabaseError error) {
                        if (packageListener == this) update(new HashSet<>());
                    }
                };
                packageRef.addValueEventListener(packageListener);
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {
                if (assignmentListener != this) return;
                stopPackage();
                update(new HashSet<>());
            }
        };
        assignmentRef.addValueEventListener(assignmentListener);
    }

    private void update(Set<String> allowed) {
        if (allowed == null) RESTRICTIONS.remove(company);
        else RESTRICTIONS.put(company, allowed);
        loaded = true;
        onChange.run();
    }

    private void stopPackage() {
        if (packageListener != null) packageRef.removeEventListener(packageListener);
        packageListener = null;
    }

    @Override public void close() {
        stopPackage();
        if (assignmentListener != null) assignmentRef.removeEventListener(assignmentListener);
        assignmentListener = null;
        company = null;
        loaded = false;
        onChange = null;
    }
}
