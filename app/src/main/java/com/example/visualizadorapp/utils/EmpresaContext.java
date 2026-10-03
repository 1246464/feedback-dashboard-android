package com.example.visualizadorapp.utils;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

public final class EmpresaContext {

    public static final String EMPRESA_PADRAO_ID = "principal";
    public static final String EMPRESA_PADRAO_NOME = "Empresa Principal";

    private EmpresaContext() {}

    public interface EmpresaCallback {
        void onEmpresaCarregada(String empresaId);
    }

    public interface EmpresaInfoCallback {
        void onEmpresaCarregada(String empresaId, String empresaNome);
    }

    public static String normalizarEmpresaId(String empresaId) {
        if (empresaId == null || empresaId.trim().isEmpty()) {
            return EMPRESA_PADRAO_ID;
        }
        return empresaId.trim();
    }

    public static void carregarEmpresaIdUsuarioAtual(EmpresaCallback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onEmpresaCarregada(EMPRESA_PADRAO_ID);
            return;
        }

        FirebaseConstants.usuariosRef()
                .child(user.getUid())
                .child(FirebaseConstants.FIELD_EMPRESA_ID)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        callback.onEmpresaCarregada(normalizarEmpresaId(snapshot.getValue(String.class)));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onEmpresaCarregada(EMPRESA_PADRAO_ID);
                    }
                });
    }

    public static void carregarEmpresaIdUsuarioAtualEstrito(EmpresaCallback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onEmpresaCarregada(null);
            return;
        }

        FirebaseConstants.usuariosRef()
                .child(user.getUid())
                .child(FirebaseConstants.FIELD_EMPRESA_ID)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String empresaId = snapshot.getValue(String.class);
                        callback.onEmpresaCarregada(empresaId == null || empresaId.trim().isEmpty()
                                ? null : empresaId.trim());
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onEmpresaCarregada(null);
                    }
                });
    }

    public static void carregarEmpresaUsuarioAtual(EmpresaInfoCallback callback) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            callback.onEmpresaCarregada(EMPRESA_PADRAO_ID, EMPRESA_PADRAO_NOME);
            return;
        }

        FirebaseConstants.usuariosRef()
                .child(user.getUid())
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String empresaId = normalizarEmpresaId(snapshot.child(FirebaseConstants.FIELD_EMPRESA_ID).getValue(String.class));
                        String empresaNome = snapshot.child(FirebaseConstants.FIELD_EMPRESA_NOME).getValue(String.class);
                        if (empresaNome == null || empresaNome.trim().isEmpty()) {
                            empresaNome = EMPRESA_PADRAO_NOME;
                        }
                        callback.onEmpresaCarregada(empresaId, empresaNome.trim());
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onEmpresaCarregada(EMPRESA_PADRAO_ID, EMPRESA_PADRAO_NOME);
                    }
                });
    }

    public static DatabaseReference empresaRef(String empresaId) {
        return FirebaseConstants.empresasRef().child(normalizarEmpresaId(empresaId));
    }

    public static DatabaseReference empresaNodeRef(String empresaId, String node) {
        return empresaRef(empresaId).child(node);
    }
}
