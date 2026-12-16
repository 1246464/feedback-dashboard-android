package com.example.visualizadorapp.adapter;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.visualizadorapp.R;
import com.example.visualizadorapp.model.Ingrediente;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class IngredienteAdapter extends RecyclerView.Adapter<IngredienteAdapter.IngredienteViewHolder> {
    
    private List<Ingrediente> ingredientes = new ArrayList<>();
    private final OnIngredienteClickListener onIngredienteClickListener;

    public interface OnIngredienteClickListener {
        void onIngredienteClick(Ingrediente ingrediente);
    }

    public IngredienteAdapter(OnIngredienteClickListener clickListener) {
        onIngredienteClickListener = clickListener;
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

        String qtdTexto = ingrediente.getQuantidade() != null ? ingrediente.getQuantidade() : "Não informado";
        holder.textQuantidade.setText("Saldo: " + qtdTexto);
        String statusVisual = ingrediente.getStatusCalculado();
        holder.textStatus.setText(getStatusTexto(statusVisual));
        
        // Cor do status
        int corIndicador = getCorIndicador(statusVisual);
        holder.cardIngrediente.setCardBackgroundColor(Color.WHITE);
        holder.viewIndicador.setBackgroundColor(corIndicador);
        holder.textStatus.setTextColor(corIndicador);
        
        holder.cardIngrediente.setOnClickListener(v -> {
            int index = holder.getAdapterPosition();
            if (index != RecyclerView.NO_POSITION) onIngredienteClickListener.onIngredienteClick(ingredientes.get(index));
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
                return equal(a.getStatusCalculado(), b.getStatusCalculado())
                    && equal(a.getNomeIngrediente(), b.getNomeIngrediente())
                    && equal(a.getQuantidade(), b.getQuantidade());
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
                return "Disponível";
            case "FALTANDO":
                return "Faltando";
            case "PARCIAL":
                return "Parcial";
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
                return Color.parseColor("#166534"); // Verde
            case "FALTANDO":
                return Color.parseColor("#B91C1C"); // Vermelho
            case "PARCIAL":
                return Color.parseColor("#9A3412"); // Laranja
            case "BAIXO":
                return Color.parseColor("#854D0E"); // Amarelo
            case "VENCENDO":
                return Color.parseColor("#9A3412"); // Laranja avermelhado
            case "VENCIDO":
                return Color.parseColor("#B71C1C"); // Vermelho escuro
            default:
                return Color.GRAY;
        }
    }

    static class IngredienteViewHolder extends RecyclerView.ViewHolder {
        CardView cardIngrediente;
        View viewIndicador;
        TextView textNome;
        TextView textQuantidade;
        TextView textStatus;

        IngredienteViewHolder(@NonNull View itemView) {
            super(itemView);
            cardIngrediente = itemView.findViewById(R.id.cardIngrediente);
            viewIndicador = itemView.findViewById(R.id.viewIndicadorIngrediente);
            textNome = itemView.findViewById(R.id.textNomeIngrediente);
            textQuantidade = itemView.findViewById(R.id.textQuantidadeIngrediente);
            textStatus = itemView.findViewById(R.id.textStatusIngrediente);

        }
    }
}
