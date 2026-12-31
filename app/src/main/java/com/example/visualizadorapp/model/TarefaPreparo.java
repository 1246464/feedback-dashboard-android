package com.example.visualizadorapp.model;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.room.ColumnInfo;
import androidx.annotation.NonNull;
import com.google.firebase.database.Exclude;
import com.google.firebase.database.IgnoreExtraProperties;
import com.google.firebase.database.PropertyName;
import java.util.UUID;

/**
 * Modelo para Tarefas de Preparo.
 * Blindado contra crashes de conversão de tipos do Firebase (Long para String).
 */
@Entity(tableName = "tarefas_preparo")
@IgnoreExtraProperties
public class TarefaPreparo {
    private String unidadeId;
    public String getUnidadeId() { return unidadeId; }
    public void setUnidadeId(String unidadeId) { this.unidadeId = unidadeId; }
    
    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "id")
    @Exclude
    private String localId;

    @NonNull
    private String dataCardapio;
    private String descricaoTarefa;
    private String turnoResponsavel;
    private String tipoAtribuicao;
    private String cargoResponsavel;
    private String status;
    private String responsavel;
    private long timestampInicio;
    private long timestampConclusao;
    private String observacao;
    private int prioridade;

    public TarefaPreparo() {
        this.localId = UUID.randomUUID().toString();
        this.status = "PENDENTE";
        this.prioridade = 3;
        this.tipoAtribuicao = "TURNO_TODO";
        this.dataCardapio = "";
    }

    // --- MÉTODOS PARA O APP E ROOM USAR ---
    @NonNull
    @Exclude
    public String getLocalId() { return localId; }

    @Exclude
    public void setLocalId(@NonNull String localId) { this.localId = localId; }

    // Compatibilidade com código legado que chama .getId() ou .setId()
    @NonNull
    @Exclude
    public String getId() { return localId; }

    @Exclude
    public void setId(@NonNull String id) { this.localId = id; }

    // --- BLINDAGEM PARA O FIREBASE ---
    // Aceita qualquer tipo (Long ou String) do Firebase para o campo "id"
    @PropertyName("id")
    public void setFirebaseId(Object value) {
        if (value != null) {
            this.localId = String.valueOf(value);
        }
    }

    @PropertyName("id")
    public String getFirebaseId() {
        return localId;
    }

    // --- GETTERS E SETTERS NORMAIS (Mapeados pelo Firebase) ---
    @NonNull
    public String getDataCardapio() { return dataCardapio; }
    public void setDataCardapio(@NonNull String dataCardapio) { this.dataCardapio = dataCardapio; }

    public String getDescricaoTarefa() { return descricaoTarefa; }
    public void setDescricaoTarefa(String descricaoTarefa) { this.descricaoTarefa = descricaoTarefa; }

    public String getTurnoResponsavel() { return turnoResponsavel; }
    public void setTurnoResponsavel(String turnoResponsavel) { this.turnoResponsavel = turnoResponsavel; }

    public String getTipoAtribuicao() { return tipoAtribuicao; }
    public void setTipoAtribuicao(String tipoAtribuicao) { this.tipoAtribuicao = tipoAtribuicao; }

    public String getCargoResponsavel() { return cargoResponsavel; }
    public void setCargoResponsavel(String cargoResponsavel) { this.cargoResponsavel = cargoResponsavel; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getResponsavel() { return responsavel; }
    public void setResponsavel(String responsavel) { this.responsavel = responsavel; }

    public long getTimestampInicio() { return timestampInicio; }
    public void setTimestampInicio(long timestampInicio) { this.timestampInicio = timestampInicio; }

    public long getTimestampConclusao() { return timestampConclusao; }
    public void setTimestampConclusao(long timestampConclusao) { this.timestampConclusao = timestampConclusao; }

    public String getObservacao() { return observacao; }
    public void setObservacao(String observacao) { this.observacao = observacao; }

    public int getPrioridade() { return prioridade; }
    public void setPrioridade(int prioridade) { this.prioridade = prioridade; }
}
