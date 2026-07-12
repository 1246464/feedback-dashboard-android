package com.example.visualizadorapp.adapter;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.visualizadorapp.R;
import com.example.visualizadorapp.model.Ingrediente;

import java.text.SimpleDateFormat;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class IngredienteAdapter extends RecyclerView.Adapter<IngredienteAdapter.IngredienteViewHolder> {
    
    private List<Ingrediente> ingredientes = new ArrayList<>();
    private OnIngredienteClickListener onIngredienteClickListener;
    private OnStatusChangeListener onStatusChangeListener;
    private OnMovimentacaoEstoqueListener onMovimentacaoEstoqueListener;
    
    public interface OnIngredienteClickListener {
        void onIngredienteClick(Ingrediente ingrediente);
    }
    
    public interface OnStatusChangeListener {
        void onMarcarDisponivel(Ingrediente ingrediente);
        void onMarcarFaltando(Ingrediente ingrediente);
        void onMarcarParcial(Ingrediente ingrediente);
    }

    public interface OnMovimentacaoEstoqueListener {
        void onEntrada(Ingrediente ingrediente);
        void onSaida(Ingrediente ingrediente);
        void onAjuste(Ingrediente ingrediente);
    }
    
    public IngredienteAdapter(OnIngredienteClickListener clickListener, 
                              OnStatusChangeListener statusListener) {
        this.onIngredienteClickListener = clickListener;
        this.onStatusChangeListener = statusListener;
    }

    public void setOnMovimentacaoEstoqueListener(OnMovimentacaoEstoqueListener listener) {
        this.onMovimentacaoEstoqueListener = listener;
    }
    
    @NonNull
    @Override
    public IngredienteViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
            .inflate(R.layout.item_ingrediente, parent, false);
        return new IngredienteViewHolder(view);
    }
    
    @Override
    public void onBindViewHolder(@NonNull IngredienteViewHolder holder, int position) {
        Ingrediente ingrediente = ingredientes.get(position);
        
        holder.textNome.setText(ingrediente.getNomeIngrediente() != null
                ? ingrediente.getNomeIngrediente()
                : "Ingrediente sem nome");

        // Exibe quantidade com alerta se abaixo do mínimo
        String qtdTexto = ingrediente.getQuantidade() != null ? ingrediente.getQuantidade() : "N/A";
        if (ingrediente.estocAbaixoDoMinimo()) {
            holder.textQuantidade.setText("⚠ Qtd: " + qtdTexto
                    + " (mín: " + ingrediente.getQuantidadeMinima()
                    + (ingrediente.getUnidade() != null ? " " + ingrediente.getUnidade() : "") + ")");
            holder.textQuantidade.setTextColor(Color.parseColor("#E65100")); // laranja escuro
        } else {
            holder.textQuantidade.setText("Qtd: " + qtdTexto);
            holder.textQuantidade.setTextColor(Color.DKGRAY);
        }
        String statusVisual = ingrediente.getStatusCalculado();
        holder.textStatus.setText(getStatusTexto(statusVisual));
        
        // Cor do status
        int corIndicador = getCorIndicador(statusVisual);
        holder.cardIngrediente.setCardBackgroundColor(Color.WHITE);
        holder.viewIndicador.setBackgroundColor(corIndicador);
        holder.textStatus.setTextColor(corIndicador);
        
        // Responsável e timestamp
        if (ingrediente.getResponsavelVerificacao() != null && !ingrediente.getResponsavelVerificacao().isEmpty()) {
            holder.textResponsavel.setText("Verificado por: " + ingrediente.getResponsavelVerificacao());
            holder.textResponsavel.setVisibility(View.VISIBLE);
        } else {
            holder.textResponsavel.setVisibility(View.GONE);
        }
        
        if (ingrediente.getTimestampVerificacao() > 0) {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault());
            holder.textDataVerificacao.setText(sdf.format(new Date(ingrediente.getTimestampVerificacao())));
            holder.textDataVerificacao.setVisibility(View.VISIBLE);
        } else {
            holder.textDataVerificacao.setVisibility(View.GONE);
        }
        
        // Observação
        String detalhes = getDetalhesIngrediente(ingrediente);
        if (!detalhes.isEmpty()) {
            holder.textObservacao.setText(detalhes);
            holder.textObservacao.setVisibility(View.VISIBLE);
        } else {
            holder.textObservacao.setVisibility(View.GONE);
        }
        
        // Botões de ação
        holder.btnDisponivel.setOnClickListener(v -> {
            if (onStatusChangeListener != null) {
                onStatusChangeListener.onMarcarDisponivel(ingrediente);
            }
        });
        
        holder.btnFaltando.setOnClickListener(v -> {
            if (onStatusChangeListener != null) {
                onStatusChangeListener.onMarcarFaltando(ingrediente);
            }
        });
        
        holder.btnParcial.setOnClickListener(v -> {
            if (onStatusChangeListener != null) {
                onStatusChangeListener.onMarcarParcial(ingrediente);
            }
        });

        holder.btnEntrada.setOnClickListener(v -> {
            if (onMovimentacaoEstoqueListener != null) {
                onMovimentacaoEstoqueListener.onEntrada(ingrediente);
            }
        });

        holder.btnSaida.setOnClickListener(v -> {
            if (onMovimentacaoEstoqueListener != null) {
                onMovimentacaoEstoqueListener.onSaida(ingrediente);
            }
        });

        holder.btnAjuste.setOnClickListener(v -> {
            if (onMovimentacaoEstoqueListener != null) {
                onMovimentacaoEstoqueListener.onAjuste(ingrediente);
            }
        });
        
        // Click no card
        holder.cardIngrediente.setOnClickListener(v -> {
            if (onIngredienteClickListener != null) {
                onIngredienteClickListener.onIngredienteClick(ingrediente);
            }
        });
    }
    
    @Override
    public int getItemCount() {
        return ingredientes.size();
    }
    
    public void setIngredientes(List<Ingrediente> novaLista) {
        if (novaLista == null) novaLista = new ArrayList<>();
        final List<Ingrediente> listaFinal = removerDuplicadosVisuais(novaLista);
        final List<Ingrediente> antiga = this.ingredientes;
        DiffUtil.DiffResult result = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return antiga.size(); }
            @Override public int getNewListSize() { return listaFinal.size(); }
            @Override public boolean areItemsTheSame(int o, int n) {
                return antiga.get(o).getId() == listaFinal.get(n).getId();
            }
            @Override public boolean areContentsTheSame(int o, int n) {
                Ingrediente a = antiga.get(o);
                Ingrediente b = listaFinal.get(n);
                return equal(a.getStatus(),    b.getStatus())
                    && equal(a.getQuantidade(), b.getQuantidade())
                    && equal(a.getObservacao(), b.getObservacao())
                    && equal(a.getCategoria(), b.getCategoria())
                    && equal(a.getDataValidade(), b.getDataValidade())
                    && equal(a.getFornecedor(), b.getFornecedor())
                    && a.getQuantidadeMinima() == b.getQuantidadeMinima()
                    && a.getQuantidadeNumero() == b.getQuantidadeNumero();
            }
            private boolean equal(String x, String y) {
                return x == null ? y == null : x.equals(y);
            }
        });
        this.ingredientes = listaFinal;
        result.dispatchUpdatesTo(this);
    }

    private List<Ingrediente> removerDuplicadosVisuais(List<Ingrediente> origem) {
        Map<String, Ingrediente> mapa = new LinkedHashMap<>();
        for (Ingrediente ingrediente : origem) {
            if (ingrediente == null) continue;
            String chave = ingrediente.getId() > 0
                    ? "id:" + ingrediente.getId()
                    : "item:" + normalizar(ingrediente.getDataCardapio())
                    + ":" + normalizar(ingrediente.getNomeIngrediente())
                    + ":" + normalizar(ingrediente.getCategoria());
            mapa.put(chave, ingrediente);
        }
        return new ArrayList<>(mapa.values());
    }

    private String normalizar(String valor) {
        if (valor == null) return "";
        String semAcento = Normalizer.normalize(valor.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return semAcento.replaceAll("[^a-z0-9]+", "_");
    }
    
    private String getStatusTexto(String status) {
        switch (status) {
            case "DISPONIVEL":
                return "✓ Disponível";
            case "FALTANDO":
                return "✗ Faltando";
            case "PARCIAL":
                return "⚠ Parcial";
            case "BAIXO":
                return "Baixo";
            case "VENCENDO":
                return "Vencendo";
            case "VENCIDO":
                return "Vencido";
            default:
                return status;
        }
    }
    
    private int getCorIndicador(String status) {
        switch (status) {
            case "DISPONIVEL":
                return Color.parseColor("#4CAF50"); // Verde
            case "FALTANDO":
                return Color.parseColor("#F44336"); // Vermelho
            case "PARCIAL":
                return Color.parseColor("#FF9800"); // Laranja
            case "BAIXO":
                return Color.parseColor("#FBC02D"); // Amarelo
            case "VENCENDO":
                return Color.parseColor("#FF7043"); // Laranja avermelhado
            case "VENCIDO":
                return Color.parseColor("#B71C1C"); // Vermelho escuro
            default:
                return Color.GRAY;
        }
    }

    private String getDetalhesIngrediente(Ingrediente ingrediente) {
        StringBuilder detalhes = new StringBuilder();
        if (ingrediente.getCategoria() != null && !ingrediente.getCategoria().isEmpty()) {
            detalhes.append("Categoria: ").append(ingrediente.getCategoria());
        }
        if (ingrediente.getFornecedor() != null && !ingrediente.getFornecedor().isEmpty()) {
            appendSeparator(detalhes);
            detalhes.append("Fornecedor: ").append(ingrediente.getFornecedor());
        }
        if (ingrediente.getDataValidade() != null && !ingrediente.getDataValidade().isEmpty()) {
            appendSeparator(detalhes);
            detalhes.append("Validade: ").append(ingrediente.getDataValidade());
            long dias = ingrediente.diasAteValidade();
            if (dias == 0) detalhes.append(" (vence hoje)");
            else if (dias > 0 && dias <= 7) detalhes.append(" (").append(dias).append(" dia(s))");
            else if (dias < 0) detalhes.append(" (vencido)");
        }
        if (ingrediente.getObservacao() != null && !ingrediente.getObservacao().isEmpty()) {
            appendSeparator(detalhes);
            detalhes.append("Obs: ").append(ingrediente.getObservacao());
        }
        return detalhes.toString();
    }

    private void appendSeparator(StringBuilder builder) {
        if (builder.length() > 0) builder.append("\n");
    }
    
    static class IngredienteViewHolder extends RecyclerView.ViewHolder {
        CardView cardIngrediente;
        View viewIndicador;
        TextView textNome;
        TextView textQuantidade;
        TextView textStatus;
        TextView textResponsavel;
        TextView textDataVerificacao;
        TextView textObservacao;
        Button btnDisponivel;
        Button btnFaltando;
        Button btnParcial;
        Button btnEntrada;
        Button btnSaida;
        Button btnAjuste;
        
        IngredienteViewHolder(@NonNull View itemView) {
            super(itemView);
            cardIngrediente = itemView.findViewById(R.id.cardIngrediente);
            viewIndicador = itemView.findViewById(R.id.viewIndicadorIngrediente);
            textNome = itemView.findViewById(R.id.textNomeIngrediente);
            textQuantidade = itemView.findViewById(R.id.textQuantidadeIngrediente);
            textStatus = itemView.findViewById(R.id.textStatusIngrediente);
            textResponsavel = itemView.findViewById(R.id.textResponsavelIngrediente);
            textDataVerificacao = itemView.findViewById(R.id.textDataVerificacaoIngrediente);
            textObservacao = itemView.findViewById(R.id.textObservacaoIngrediente);
            btnDisponivel = itemView.findViewById(R.id.btnMarcarDisponivel);
            btnFaltando = itemView.findViewById(R.id.btnMarcarFaltando);
            btnParcial = itemView.findViewById(R.id.btnMarcarParcial);
            btnEntrada = itemView.findViewById(R.id.btnEntradaEstoque);
            btnSaida = itemView.findViewById(R.id.btnSaidaEstoque);
            btnAjuste = itemView.findViewById(R.id.btnAjusteEstoque);
        }
    }
}
