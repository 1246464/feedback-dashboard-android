package com.example.visualizadorapp.model;

import androidx.room.Entity;
import androidx.room.PrimaryKey;
import androidx.annotation.NonNull;

@Entity(tableName = "ingredientes")
@com.google.firebase.database.IgnoreExtraProperties
public class Ingrediente {
    public static final String STATUS_DISPONIVEL = "DISPONIVEL";
    public static final String STATUS_FALTANDO = "FALTANDO";
    public static final String STATUS_PARCIAL = "PARCIAL";
    public static final String STATUS_BAIXO = "BAIXO";
    public static final String STATUS_VENCENDO = "VENCENDO";
    public static final String STATUS_VENCIDO = "VENCIDO";

    @PrimaryKey(autoGenerate = true)
    private int id;
    
    @NonNull
    private String dataCardapio; // yyyy-MM-dd
    
    private String firebaseKey;

    @com.google.firebase.database.Exclude
    public String getFirebaseKey() { return firebaseKey; }
    public void setFirebaseKey(String firebaseKey) { this.firebaseKey = firebaseKey; }

    private String unidadeId;
    public String getUnidadeId() { return unidadeId; }
    public void setUnidadeId(String unidadeId) { this.unidadeId = unidadeId; }

    private String nomeIngrediente;
    private String categoria;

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
    private String dataValidade; // yyyy-MM-dd
    private String fornecedor;
    private String observacao;
    private String responsavelVerificacao;
    private long timestampVerificacao;
    
    public Ingrediente() {
        this.status = STATUS_DISPONIVEL;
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

    public String getCategoria() {
        return categoria;
    }

    public void setCategoria(String categoria) {
        this.categoria = categoria;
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

    public boolean estoqueAbaixoDoMinimo() {
        return estocAbaixoDoMinimo();
    }

    public String getDataValidade() {
        return dataValidade;
    }

    public void setDataValidade(String dataValidade) {
        this.dataValidade = dataValidade;
    }

    public String getFornecedor() {
        return fornecedor;
    }

    public void setFornecedor(String fornecedor) {
        this.fornecedor = fornecedor;
    }

    public boolean estaVencido() {
        long dias = diasAteValidade();
        return dias < 0;
    }

    public boolean venceEmAte(int diasLimite) {
        long dias = diasAteValidade();
        return dias >= 0 && dias <= diasLimite;
    }

    public long diasAteValidade() {
        if (dataValidade == null || dataValidade.trim().isEmpty()) return Long.MAX_VALUE;
        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault());
            sdf.setLenient(false);
            java.util.Date validade = sdf.parse(dataValidade.trim());
            java.util.Calendar hoje = java.util.Calendar.getInstance();
            hoje.set(java.util.Calendar.HOUR_OF_DAY, 0);
            hoje.set(java.util.Calendar.MINUTE, 0);
            hoje.set(java.util.Calendar.SECOND, 0);
            hoje.set(java.util.Calendar.MILLISECOND, 0);
            java.util.Calendar vencimento = java.util.Calendar.getInstance();
            vencimento.setTime(validade);
            vencimento.set(java.util.Calendar.HOUR_OF_DAY, 0);
            vencimento.set(java.util.Calendar.MINUTE, 0);
            vencimento.set(java.util.Calendar.SECOND, 0);
            vencimento.set(java.util.Calendar.MILLISECOND, 0);
            long diff = vencimento.getTimeInMillis() - hoje.getTimeInMillis();
            return diff / (24L * 60L * 60L * 1000L);
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }

    public String getStatusCalculado() {
        if (STATUS_FALTANDO.equals(status) || STATUS_PARCIAL.equals(status)) return status;
        if (estaVencido()) return STATUS_VENCIDO;
        if (venceEmAte(7)) return STATUS_VENCENDO;
        if (estoqueAbaixoDoMinimo()) return STATUS_BAIXO;
        return STATUS_DISPONIVEL;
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
