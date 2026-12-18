package com.example.visualizadorapp.repository;

import android.app.Application;
import androidx.lifecycle.LiveData;

import com.example.visualizadorapp.database.AppDatabase;
import com.example.visualizadorapp.database.IngredienteDao;
import com.example.visualizadorapp.model.Ingrediente;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.ScopedCompanyCollection;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.Transaction;

import androidx.annotation.NonNull;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import java.util.List;

public class IngredienteRepository {
    private final IngredienteDao ingredienteDao;
    private DatabaseReference firebaseRef;
    private ScopedCompanyCollection scopedCollection;
    
    public IngredienteRepository(Application application) {
        AppDatabase db = AppDatabase.getDatabase(application);
        ingredienteDao = db.ingredienteDao();
        firebaseRef = null;
        EmpresaContext.carregarEmpresaIdUsuarioAtualEstrito(this::configurarEmpresa);
    }

    public void configurarEmpresa(String empresaId) {
        if (scopedCollection != null) scopedCollection.close();
        scopedCollection = null;
        if (empresaId == null || empresaId.trim().isEmpty()) {
            firebaseRef = null;
            return;
        }
        firebaseRef = criarRefEmpresa(empresaId);
        syncFromFirebase();
    }

    private DatabaseReference criarRefEmpresa(String empresaId) {
        return FirebaseDatabase.getInstance()
                .getReference(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaId))
                .child(FirebaseConstants.NODE_INGREDIENTES);
    }
    
    // Sincronizar do Firebase para Room
    private void syncFromFirebase() {
        if (firebaseRef == null || scopedCollection != null) return;
        String company = firebaseRef.getParent().getKey();
        scopedCollection = new ScopedCompanyCollection(firebaseRef, company, "estoque", rows -> {
            List<Ingrediente> items = new ArrayList<>();
            for (DataSnapshot snapshot : rows) {
                try {
                    Ingrediente item = snapshot.getValue(Ingrediente.class);
                    if (item == null) continue;
                    item.setFirebaseKey(snapshot.getKey());
                    if (!snapshot.hasChild("quantidadeNumero")) {
                        BigDecimal legacyBalance = stockQuantity(null, snapshot.child("quantidade").getValue());
                        if (legacyBalance != null) item.setQuantidadeNumero(legacyBalance.floatValue());
                    }
                    items.add(item);
                } catch (RuntimeException error) {
                    android.util.Log.e("IngredienteRepository", "Registro de estoque inválido.", error);
                }
            }
            ingredienteDao.replaceSnapshot(items);
        });
    }

    // Operações locais
    public LiveData<List<Ingrediente>> getIngredientesPorData(String data) {
        return ingredienteDao.getIngredientesPorData(data);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientes() {
        return ingredienteDao.getTodosIngredientes();
    }
    
    public LiveData<List<Ingrediente>> getIngredientesPorDataEStatus(String data, String status) {
        return ingredienteDao.getIngredientesPorDataEStatus(data, status);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesPorStatus(String status) {
        return ingredienteDao.getTodosIngredientesPorStatus(status);
    }
    
    public LiveData<List<Ingrediente>> getIngredientesPendentes(String data) {
        return ingredienteDao.getIngredientesPendentes(data);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesPendentes() {
        return ingredienteDao.getTodosIngredientesPendentes();
    }

    public LiveData<List<Ingrediente>> getIngredientesBaixoEstoque(String data) {
        return ingredienteDao.getIngredientesBaixoEstoque(data);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesBaixoEstoque() {
        return ingredienteDao.getTodosIngredientesBaixoEstoque();
    }

    public LiveData<List<Ingrediente>> getIngredientesVencidos(String data, String hoje) {
        return ingredienteDao.getIngredientesVencidos(data, hoje);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesVencidos(String hoje) {
        return ingredienteDao.getTodosIngredientesVencidos(hoje);
    }

    public LiveData<List<Ingrediente>> getIngredientesVencendo(String data, String hoje, String limite) {
        return ingredienteDao.getIngredientesVencendo(data, hoje, limite);
    }

    public LiveData<List<Ingrediente>> getTodosIngredientesVencendo(String hoje, String limite) {
        return ingredienteDao.getTodosIngredientesVencendo(hoje, limite);
    }
    
    public LiveData<Integer> getCountIngredientesFaltando(String data) {
        return ingredienteDao.getCountIngredientesFaltando(data);
    }
    
    public LiveData<List<Ingrediente>> getIngredientesPorPeriodo(String dataInicio, String dataFim) {
        return ingredienteDao.getIngredientesPorPeriodo(dataInicio, dataFim);
    }
    
    public Task<Void> insert(Ingrediente ingrediente) {
        DatabaseReference collection = firebaseRef;
        if (collection == null) return unavailable();
        return ScopedCompanyCollection.requirePrimaryUnit("estoque").onSuccessTask(unit -> {
            if (collection != firebaseRef) throw new IllegalStateException("A empresa foi alterada.");
            if (ingrediente.getUnidadeId() == null || ingrediente.getUnidadeId().isEmpty()) {
                ingrediente.setUnidadeId(unit);
            }
            return collection.push().setValue(ingrediente);
        });
    }

    public Task<Void> update(Ingrediente item) {
        DatabaseReference ref = itemRef(item);
        if (ref == null) return unavailable();
        Map<String, Object> fields = new HashMap<>();
        fields.put("nomeIngrediente", item.getNomeIngrediente());
        fields.put("unidadeId", item.getUnidadeId());
        fields.put("categoria", item.getCategoria());
        fields.put("quantidadeMinima", item.getQuantidadeMinima());
        fields.put("dataValidade", item.getDataValidade());
        fields.put("fornecedor", item.getFornecedor());
        fields.put("observacao", item.getObservacao());
        return updateExisting(ref, fields);
    }

    public Task<Void> updateStatus(Ingrediente item, String status, String responsible) {
        DatabaseReference ref = itemRef(item);
        if (ref == null) return unavailable();
        Map<String, Object> fields = new HashMap<>();
        fields.put("status", status);
        fields.put("timestampVerificacao", ServerValue.TIMESTAMP);
        fields.put("responsavelVerificacao", responsible);
        return updateExisting(ref, fields);
    }

    private Task<Void> updateExisting(DatabaseReference ref, Map<String, Object> fields) {
        return transact(ref, data -> {
            if (data.getValue() == null) return Transaction.success(data);
            fields.forEach((key, value) -> data.child(key).setValue(value));
            return Transaction.success(data);
        }).onSuccessTask(snapshot -> snapshot.exists()
                ? Tasks.forResult(null) : Tasks.forException(new IllegalStateException("Item indisponível.")));
    }

    public Task<Void> delete(Ingrediente ingrediente) {
        DatabaseReference ref = itemRef(ingrediente);
        return ref == null ? unavailable() : ref.removeValue();
    }

    public void deleteIngredientesPorData(String data) {
        AppDatabase.databaseWriteExecutor.execute(() -> ingredienteDao.deleteIngredientesPorData(data));
    }

    public Task<Void> move(Ingrediente item, String type, BigDecimal quantity, String reason, String responsible) {
        DatabaseReference ref = itemRef(item);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (ref == null || user == null) return unavailable();
        boolean adjustment = "AJUSTE".equals(type);
        if (quantity.signum() < 0 || (!adjustment && quantity.signum() == 0)
                || !Double.isFinite(quantity.doubleValue()) || (("SAIDA".equals(type) || adjustment) && reason.isEmpty())) {
            return Tasks.forException(new IllegalStateException("Confira a quantidade e o motivo da movimentação."));
        }
        String movementId = ref.child("movimentos").push().getKey();
        String unit = item.getUnidadeId();
        String measure = item.getUnidade();
        String company = ref.getParent().getParent().getKey();
        return transact(ref, data -> {
            if (data.getValue() == null || data.child("movimentos").child(movementId).getValue() != null) {
                return Transaction.success(data);
            }
            String currentUnit = data.child("unidadeId").getValue(String.class);
            String currentMeasure = data.child("unidade").getValue(String.class);
            if (unit == null || unit.isEmpty() || !unit.equals(currentUnit)
                    || !java.util.Objects.equals(measure, currentMeasure)) return Transaction.abort();

            BigDecimal previous = stockQuantity(data.child("quantidadeNumero").getValue(), data.child("quantidade").getValue());
            if (previous == null || previous.signum() < 0) return Transaction.abort();
            BigDecimal next;
            switch (type) {
                case "ENTRADA": next = previous.add(quantity); break;
                case "SAIDA": next = previous.subtract(quantity); break;
                case "AJUSTE": next = quantity; break;
                default: return Transaction.abort();
            }
            if (next.signum() < 0 || !Double.isFinite(next.doubleValue())) return Transaction.abort();
            if (adjustment && Float.compare(previous.floatValue(), item.getQuantidadeNumero()) != 0) {
                return Transaction.abort();
            }

            Map<String, Object> entry = new HashMap<>();
            entry.put("empresaId", company);
            entry.put("unidadeId", currentUnit);
            entry.put("ingredienteId", ref.getKey());
            Object name = data.child("nomeIngrediente").getValue();
            if (!(name instanceof String)) name = data.child("nome").getValue();
            entry.put("ingredienteNome", name instanceof String ? name : "");
            entry.put("tipo", type);
            entry.put("quantidadeInformada", quantity.doubleValue());
            entry.put("quantidadeAnterior", previous.doubleValue());
            entry.put("quantidadeAtual", next.doubleValue());
            entry.put("unidade", currentMeasure == null ? "" : currentMeasure);
            entry.put("motivo", reason);
            entry.put("uid", user.getUid());
            entry.put("responsavel", responsible);
            entry.put("timestamp", ServerValue.TIMESTAMP);
            data.child("movimentos").child(movementId).setValue(entry);
            data.child("quantidadeNumero").setValue(next.doubleValue());
            String number = next.stripTrailingZeros().toPlainString().replace('.', ',');
            data.child("quantidade").setValue((number + " " + (currentMeasure == null ? "" : currentMeasure)).trim());
            Object minimum = data.child("quantidadeMinima").getValue();
            String status = next.signum() == 0 ? "FALTANDO"
                    : minimum instanceof Number && next.doubleValue() < ((Number) minimum).doubleValue() ? "BAIXO" : "DISPONIVEL";
            data.child("status").setValue(status);
            data.child("responsavelVerificacao").setValue(responsible);
            data.child("timestampVerificacao").setValue(ServerValue.TIMESTAMP);
            return Transaction.success(data);
        }).onSuccessTask(snapshot -> snapshot.child("movimentos").hasChild(movementId)
                ? Tasks.forResult(null) : Tasks.forException(new IllegalStateException("Item indisponível.")));
    }

    private BigDecimal stockQuantity(Object numeric, Object legacy) {
        if (numeric instanceof Number) {
            return Double.isFinite(((Number) numeric).doubleValue()) ? new BigDecimal(numeric.toString()) : null;
        }
        if (legacy == null) return null;
        String text = legacy.toString().trim().split("\\s+", 2)[0];
        if (text.contains(",")) text = text.replace(".", "").replace(',', '.');
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private Task<DataSnapshot> transact(DatabaseReference ref, java.util.function.Function<MutableData, Transaction.Result> change) {
        TaskCompletionSource<DataSnapshot> result = new TaskCompletionSource<>();
        ref.runTransaction(new Transaction.Handler() {
            @NonNull
            @Override public Transaction.Result doTransaction(@NonNull MutableData data) {
                return change.apply(data);
            }

            @Override public void onComplete(DatabaseError error, boolean committed, DataSnapshot snapshot) {
                if (error != null) result.setException(error.toException());
                else if (!committed || snapshot == null) {
                    result.setException(new IllegalStateException("Confira o saldo e a unidade atual do item antes de tentar novamente."));
                } else result.setResult(snapshot);
            }
        }, false);
        return result.getTask();
    }

    private DatabaseReference itemRef(Ingrediente item) {
        DatabaseReference collection = firebaseRef;
        return collection == null || item.getFirebaseKey() == null ? null : collection.child(item.getFirebaseKey());
    }

    private Task<Void> unavailable() {
        return Tasks.forException(new IllegalStateException("Aguarde a sincronização do estoque."));
    }
}
