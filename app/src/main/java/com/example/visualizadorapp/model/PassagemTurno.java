package com.example.visualizadorapp.model;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;
import androidx.room.ColumnInfo;
import androidx.annotation.NonNull;
import com.google.firebase.database.Exclude;
import com.google.firebase.database.IgnoreExtraProperties;
import com.google.firebase.database.PropertyName;
import java.util.UUID;

@Entity(tableName = "passagem_turno")
@IgnoreExtraProperties
public class PassagemTurno {
    private String unidadeId;
    public String getUnidadeId() { return unidadeId; }
    public void setUnidadeId(String unidadeId) { this.unidadeId = unidadeId; }
    
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    @Exclude
    private String localUuid;
    
    @NonNull
    private String data;
    private String turnoOrigem;
    private String turnoDestino;
    private String usuarioOrigem;
    private String mensagem;
    private String tipoMensagem;
    private long timestamp;
    private boolean lida;
    private String tipoAtribuicao;
    private String cargoDestinatario;
    private String funcionarioDestinatario;
    @Ignore
    private String funcionarioDestinatarioUid;
    private String tarefasConcluidas;
    private String tarefasPendentes;
    private String problemas;
    private String mudancas;
    
    public PassagemTurno() {
        this.localUuid = UUID.randomUUID().toString();
        this.timestamp = System.currentTimeMillis();
        this.lida = false;
        this.tipoMensagem = "INFORMACAO";
        this.tipoAtribuicao = "PLANTAO";
        this.data = "";
    }

    // --- MÉTODOS PARA O APP USAR ---
    @NonNull
    @Exclude
    public String getId() { return localUuid; }

    @Exclude
    public void setId(@NonNull String id) { this.localUuid = id; }

    // --- GETTERS E SETTERS PARA O ROOM ---
    @NonNull
    public String getLocalUuid() { return localUuid; }
    public void setLocalUuid(@NonNull String localUuid) { this.localUuid = localUuid; }

    // --- BLINDAGEM PARA O FIREBASE ---
    @PropertyName("id")
    public void setFirebaseId(Object value) {
        if (value != null) {
            this.localUuid = String.valueOf(value);
        }
    }

    @PropertyName("id")
    public String getFirebaseId() {
        return localUuid;
    }

    // --- GETTERS E SETTERS NORMAIS ---
    @NonNull
    public String getData() { return data; }
    public void setData(@NonNull String data) { this.data = data; }
    public String getTurnoOrigem() { return turnoOrigem; }
    public void setTurnoOrigem(String turnoOrigem) { this.turnoOrigem = turnoOrigem; }
    public String getTurnoDestino() { return turnoDestino; }
    public void setTurnoDestino(String turnoDestino) { this.turnoDestino = turnoDestino; }
    public String getUsuarioOrigem() { return usuarioOrigem; }
    public void setUsuarioOrigem(String usuarioOrigem) { this.usuarioOrigem = usuarioOrigem; }
    public String getMensagem() { return mensagem; }
    public void setMensagem(String mensagem) { this.mensagem = mensagem; }
    public String getTipoMensagem() { return tipoMensagem; }
    public void setTipoMensagem(String tipoMensagem) { this.tipoMensagem = tipoMensagem; }
    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
    public boolean isLida() { return lida; }
    public void setLida(boolean lida) { this.lida = lida; }
    public String getTipoAtribuicao() { return tipoAtribuicao; }
    public void setTipoAtribuicao(String tipoAtribuicao) { this.tipoAtribuicao = tipoAtribuicao; }
    public String getCargoDestinatario() { return cargoDestinatario; }
    public void setCargoDestinatario(String cargoDestinatario) { this.cargoDestinatario = cargoDestinatario; }
    public String getFuncionarioDestinatarioUid() { return funcionarioDestinatarioUid; }
    public void setFuncionarioDestinatarioUid(String uid) { this.funcionarioDestinatarioUid = uid; }

    public String getFuncionarioDestinatario() { return funcionarioDestinatario; }
    public void setFuncionarioDestinatario(String funcionarioDestinatario) { this.funcionarioDestinatario = funcionarioDestinatario; }
    public String getTarefasConcluidas() { return tarefasConcluidas; }
    public void setTarefasConcluidas(String tarefasConcluidas) { this.tarefasConcluidas = tarefasConcluidas; }
    public String getTarefasPendentes() { return tarefasPendentes; }
    public void setTarefasPendentes(String tarefasPendentes) { this.tarefasPendentes = tarefasPendentes; }
    public String getProblemas() { return problemas; }
    public void setProblemas(String problemas) { this.problemas = problemas; }
    public String getMudancas() { return mudancas; }
    public void setMudancas(String mudancas) { this.mudancas = mudancas; }
}
