package com.example.visualizadorapp.repository;

import android.app.Application;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.example.visualizadorapp.database.AppDatabase;
import com.example.visualizadorapp.database.ReservaDao;
import com.example.visualizadorapp.model.Reserva;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ReservaRepository {
    private static final String TAG = "ReservaRepository";
    private final AppDatabase database;
    private final ReservaDao reservaDao;
    private final String uid;
    private final MutableLiveData<String> empresa = new MutableLiveData<>();
    private volatile DatabaseReference reservasRef;
    private ValueEventListener listener;
    private boolean closed;

    public ReservaRepository(Application application) {
        database = AppDatabase.getDatabase(application);
        reservaDao = database.reservaDao();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        uid = user == null ? null : user.getUid();
        EmpresaContext.carregarEmpresaIdUsuarioAtualEstrito(this::configurarEmpresa);
    }

    private boolean usuarioAtual() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null && user.getUid().equals(uid);
    }

    private void configurarEmpresa(String empresaId) {
        if (closed || empresaId == null || !usuarioAtual()) return;

        DatabaseReference ref = FirebaseConstants.empresasRef()
                .child(empresaId).child(FirebaseConstants.NODE_RESERVAS);
        reservasRef = ref;
        empresa.setValue(empresaId);

        listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (reservasRef != ref || !usuarioAtual()) return;
                List<Reserva> reservas = lerReservas(empresaId, snapshot);
                database.getTransactionExecutor().execute(() -> {
                    if (reservasRef != ref || !usuarioAtual()) return;
                    try {
                        reservaDao.applySnapshot(empresaId, reservas);
                    } catch (RuntimeException e) {
                        Log.e(TAG, "Erro ao atualizar o cache de reservas", e);
                    }
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (reservasRef != ref) return;
                reservasRef = null;
                empresa.setValue(null);
                Log.w(TAG, "Sincronização de reservas interrompida", error.toException());
            }
        };
        ref.addValueEventListener(listener);
    }

    private static List<Reserva> lerReservas(String empresaId, DataSnapshot snapshot) {
        List<Reserva> reservas = new ArrayList<>();
        for (DataSnapshot dia : snapshot.getChildren()) {
            for (DataSnapshot registro : dia.getChildren()) {
                try {
                    Reserva reserva = registro.getValue(Reserva.class);
                    if (reserva != null && reserva.getUserId() != null) {
                        // A chave e a data do caminho são a identidade, inclusive para registros antigos.
                        reserva.setId(0);
                        reserva.setData(dia.getKey());
                        reserva.setEmpresaId(empresaId);
                        reserva.setFirebaseKey(registro.getKey());
                        reservas.add(reserva);
                    }
                } catch (RuntimeException e) {
                    Log.w(TAG, "Reserva ignorada por formato inválido", e);
                }
            }
        }
        return reservas;
    }

    public LiveData<List<Reserva>> getAllReservas() {
        return Transformations.switchMap(empresa, id -> id == null
                ? new MutableLiveData<>(Collections.emptyList()) : reservaDao.getAllReservas(id));
    }

    public LiveData<List<Reserva>> getReservasByUser(String userId) {
        return Transformations.switchMap(empresa, id -> id == null
                ? new MutableLiveData<>(Collections.emptyList()) : reservaDao.getReservasByUser(id, userId));
    }

    public LiveData<List<Reserva>> getReservasByData(String data) {
        return Transformations.switchMap(empresa, id -> id == null
                ? new MutableLiveData<>(Collections.emptyList()) : reservaDao.getReservasByData(id, data));
    }

    public LiveData<Reserva> getReservaAtiva(String data, String userId) {
        return Transformations.switchMap(empresa, id -> id == null
                ? new MutableLiveData<>((Reserva) null) : reservaDao.getReservaAtiva(id, data, userId));
    }

    public LiveData<List<Reserva>> getReservasByStatus(String status) {
        return Transformations.switchMap(empresa, id -> id == null
                ? new MutableLiveData<>(Collections.emptyList()) : reservaDao.getReservasByStatus(id, status));
    }

    public LiveData<Integer> getCountReservasAtivasByData(String data) {
        return Transformations.switchMap(empresa, id -> id == null
                ? new MutableLiveData<>(0) : reservaDao.getCountReservasAtivasByData(id, data));
    }

    public void insert(Reserva reserva, Resultado callback) {
        DatabaseReference ref = reservasRef;
        if (ref == null || !usuarioAtual() || !uid.equals(reserva.getUserId()) || reserva.getData() == null) {
            callback.onComplete("Não foi possível enviar a reserva. Verifique sua sessão e tente novamente.");
            return;
        }
        DatabaseReference dia = ref.child(reserva.getData());
        DatabaseReference registro = reserva.getFirebaseKey() == null
                ? dia.push() : dia.child(reserva.getFirebaseKey());
        reserva.setFirebaseKey(registro.getKey());
        registro.setValue(reserva).addOnCompleteListener(task -> {
            if (!task.isSuccessful()) Log.w(TAG, "Erro ao salvar reserva", task.getException());
            callback.onComplete(task.isSuccessful() ? null : "Não foi possível salvar a reserva.");
        });
    }

    public void updateStatus(Reserva reserva, String status, Resultado callback) {
        DatabaseReference ref = reservasRef;
        if (ref == null || !usuarioAtual() || reserva == null || reserva.getFirebaseKey() == null
                || !ref.getParent().getKey().equals(reserva.getEmpresaId())) {
            callback.onComplete("Reserva indisponível. Atualize a lista e tente novamente.");
            return;
        }
        ref.child(reserva.getData()).child(reserva.getFirebaseKey()).child("statusReserva")
                .runTransaction(new Transaction.Handler() {
                    @NonNull
                    @Override
                    public Transaction.Result doTransaction(@NonNull MutableData current) {
                        Object atual = current.getValue();
                        if ("ATIVA".equals(atual)) {
                            current.setValue(status);
                        } else if (atual != null && !status.equals(atual)) {
                            return Transaction.abort();
                        }
                        // Um valor ainda não carregado é comparado com a versão do servidor.
                        return Transaction.success(current);
                    }

                    @Override
                    public void onComplete(DatabaseError error, boolean committed, DataSnapshot snapshot) {
                        if (error != null) Log.w(TAG, "Erro ao mudar status da reserva", error.toException());
                        boolean confirmado = error == null && committed && snapshot != null
                                && status.equals(snapshot.getValue());
                        callback.onComplete(confirmado ? null : "Não foi possível alterar a reserva. Atualize a lista.");
                    }
                }, false);
    }

    public void close() {
        closed = true;
        DatabaseReference ref = reservasRef;
        reservasRef = null;
        if (ref != null && listener != null) {
            ref.removeEventListener(listener);
        }
    }

    public interface Resultado {
        void onComplete(String erro);
    }
}
