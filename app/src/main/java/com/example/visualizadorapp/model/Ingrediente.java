package com.example.visualizadorapp.model;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.annotation.NonNull;

@Entity(tableName = "ingredientes")
public class Ingrediente {
    @PrimaryKey(autoGenerate = true)
    private int id;
    
    @NonNull
    private String dataCardapio; // yyyy-MM-dd
    
    private String nomeIngrediente;

    /** Texto livre para exibição, ex: "2.5 kg" — mantido por compatibilidade */
    private String quantidade;

    /** Valor numérico separado da unidade para comparações e alertas */
    private float quantidadeNumero;

    /** Unidade de medida, ex: "kg", "g", "un", "caixa" */
    private String unidade;

    /** Quantidade mínima em estoque (mesma unidade que {@link #unidade}).
     *  Quando {@link #quantidadeNumero} < quantidadeMinima e quantidadeMinima > 0,
     *  o adapter exibe um alerta visual. */
    private float quantidadeMinima;

    private String status; // "DISPONIVEL", "FALTANDO", "PARCIAL"
    private String observacao;
    private String responsavelVerificacao;
    private long timestampVerificacao;
    
    public Ingrediente() {
        this.status = "DISPONIVEL";
        this.quantidadeNumero = 0f;
        this.quantidadeMinima = 0f;
    }

    // Getters e Setters
    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    @NonNull
    public String getDataCardapio() {
        return dataCardapio;
    }

    public void setDataCardapio(@NonNull String dataCardapio) {
        this.dataCardapio = dataCardapio;
    }

    public String getNomeIngrediente() {
        return nomeIngrediente;
    }

    public void setNomeIngrediente(String nomeIngrediente) {
        this.nomeIngrediente = nomeIngrediente;
    }

    public String getQuantidade() {
        return quantidade;
    }

    public void setQuantidade(String quantidade) {
        this.quantidade = quantidade;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public float getQuantidadeNumero() {
        return quantidadeNumero;
    }

    public void setQuantidadeNumero(float quantidadeNumero) {
        this.quantidadeNumero = quantidadeNumero;
    }

    public String getUnidade() {
        return unidade;
    }

    public void setUnidade(String unidade) {
        this.unidade = unidade;
    }

    public float getQuantidadeMinima() {
        return quantidadeMinima;
    }

    public void setQuantidadeMinima(float quantidadeMinima) {
        this.quantidadeMinima = quantidadeMinima;
    }

    /** Retorna true se o estoque está abaixo do mínimo configurado. */
    public boolean estocAbaixoDoMinimo() {
        return quantidadeMinima > 0 && quantidadeNumero < quantidadeMinima;
    }

    public String getObservacao() {
        return observacao;
    }

    public void setObservacao(String observacao) {
        this.observacao = observacao;
    }

    public String getResponsavelVerificacao() {
        return responsavelVerificacao;
    }

    public void setResponsavelVerificacao(String responsavelVerificacao) {
        this.responsavelVerificacao = responsavelVerificacao;
    }

    public long getTimestampVerificacao() {
        return timestampVerificacao;
    }

    public void setTimestampVerificacao(long timestampVerificacao) {
        this.timestampVerificacao = timestampVerificacao;
    }
}
