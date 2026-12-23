package com.example.visualizadorapp.utils;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Reads only authorized units and clears cached rows when the profile is revoked. */
public final class ScopedCompanyCollection implements AutoCloseable {
    private final DatabaseReference base;
    private final String company, permission, uid;
    private final Consumer<List<DataSnapshot>> consumer;
    private final Map<Query, ValueEventListener> listeners = new LinkedHashMap<>();
    private final Map<String, DataSnapshot> values = new LinkedHashMap<>();
    private final ExecutorService serial = Executors.newSingleThreadExecutor();
    private final DatabaseReference profileRef;
    private final ValueEventListener profileListener;
    private final FirebaseAuth.AuthStateListener authListener;
    private volatile int revision;
    private volatile boolean closed;
    private volatile String primaryUnit;
    private String profileSignature;

    public ScopedCompanyCollection(DatabaseReference base, String company, String permission,
                                   Consumer<List<DataSnapshot>> consumer) {
        this.base = base; this.company = company; this.permission = permission; this.consumer = consumer;
        uid = FirebaseAuth.getInstance().getCurrentUser() == null ? null : FirebaseAuth.getInstance().getCurrentUser().getUid();
        profileRef = uid == null ? null : FirebaseConstants.usuariosRef().child(uid);
        profileListener = new ValueEventListener() {
            @Override public void onDataChange(DataSnapshot profile) { bind(profile); }
            @Override public void onCancelled(DatabaseError error) { reset(); }
        };
        authListener = auth -> {
            if (auth.getCurrentUser() == null || !auth.getCurrentUser().getUid().equals(uid)) close();
        };
        emit();
        if (profileRef != null) profileRef.addValueEventListener(profileListener);
        FirebaseAuth.getInstance().addAuthStateListener(authListener);
    }

    public String primaryUnit() { return primaryUnit; }

    public static com.google.android.gms.tasks.Task<String> requirePrimaryUnit(String permission) {
        com.google.firebase.auth.FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return com.google.android.gms.tasks.Tasks.forException(new SecurityException("Faça login novamente"));
        return FirebaseConstants.usuariosRef().child(user.getUid()).get().continueWith(task -> {
            if (!task.isSuccessful()) throw task.getException();
            DataSnapshot profile = task.getResult();
            String unit = profile.child("unidadeId").getValue(String.class);
            if (!PermissaoAcesso.permitido(profile, permission, profile.child("cargo").getValue(String.class))
                    || unit == null || unit.isEmpty()) throw new SecurityException("Sem permissão ou unidade vinculada");
            if (FirebaseAuth.getInstance().getCurrentUser() == null
                    || !user.getUid().equals(FirebaseAuth.getInstance().getCurrentUser().getUid()))
                throw new SecurityException("A sessão foi alterada");
            return unit;
        });
    }

    private void reset() {
        revision++;
        listeners.forEach(Query::removeEventListener);
        listeners.clear(); values.clear(); primaryUnit = null;
        emit();
    }

    private void bind(DataSnapshot profile) {
        if (closed) return;
        String signature = String.valueOf(profile.getValue());
        if (signature.equals(profileSignature)) return;
        profileSignature = signature;
        reset();
        if (!Boolean.TRUE.equals(profile.child("ativo").getValue())
                || Boolean.TRUE.equals(profile.child("excluido").getValue())
                || !company.equals(profile.child("empresaId").getValue(String.class))) return;
        String cargo = profile.child("cargo").getValue(String.class);
        if (!PermissaoAcesso.permitido(profile, permission, cargo)) return;
        primaryUnit = profile.child("unidadeId").getValue(String.class);
        boolean manager = "admin".equals(profile.child("tipo").getValue(String.class))
                || com.example.visualizadorapp.model.Cargo.fromString(cargo).isAdmin();
        Set<String> units = new LinkedHashSet<>();
        if (manager) units.add("*");
        else {
            units.add(primaryUnit);
            units.add(profile.child("unidadeCodigo").getValue(String.class));
            for (DataSnapshot grant : profile.child("unidadesAcesso").getChildren())
                if (Boolean.TRUE.equals(grant.getValue())) units.add(grant.getKey());
            units.remove(null); units.remove("");
        }
        final int binding = revision;
        for (String unit : units) {
            Query query = manager ? base : base.orderByChild("unidadeId").equalTo(unit);
            ValueEventListener listener = new ValueEventListener() {
                @Override public void onDataChange(DataSnapshot snapshot) {
                    if (closed || binding != revision) return;
                    values.put(unit, snapshot); emit();
                }
                @Override public void onCancelled(DatabaseError error) {
                    if (closed || binding != revision) return;
                    values.remove(unit); emit();
                }
            };
            listeners.put(query, listener); query.addValueEventListener(listener);
        }
    }

    private void emit() {
        Map<String, DataSnapshot> rows = new LinkedHashMap<>();
        for (DataSnapshot snapshot : values.values())
            for (DataSnapshot child : snapshot.getChildren()) rows.put(child.getKey(), child);
        List<DataSnapshot> copy = new ArrayList<>(rows.values());
        final int expected = revision;
        if (!serial.isShutdown()) serial.execute(() -> { if (revision == expected) consumer.accept(copy); });
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        if (profileRef != null) profileRef.removeEventListener(profileListener);
        FirebaseAuth.getInstance().removeAuthStateListener(authListener);
        reset(); serial.shutdown();
    }
}
