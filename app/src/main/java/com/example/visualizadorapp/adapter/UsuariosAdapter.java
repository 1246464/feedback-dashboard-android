package com.example.visualizadorapp.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.visualizadorapp.R;
import com.example.visualizadorapp.model.Usuario;

import java.util.ArrayList;
import java.util.List;

public class UsuariosAdapter extends RecyclerView.Adapter<UsuariosAdapter.UsuarioViewHolder> {

    private List<Usuario> usuarios;
    private OnUsuarioActionListener listener;

    public interface OnUsuarioActionListener {
        void onEditarCargo(Usuario usuario);
        void onDeletarUsuario(Usuario usuario);
    }

    public UsuariosAdapter(List<Usuario> usuarios, OnUsuarioActionListener listener) {
        this.usuarios = new ArrayList<>(usuarios);
        this.listener = listener;
    }

    public void setUsuarios(List<Usuario> novaLista) {
        final List<Usuario> antiga = this.usuarios;
        DiffUtil.DiffResult result = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return antiga.size(); }
            @Override public int getNewListSize() { return novaLista.size(); }
            @Override public boolean areItemsTheSame(int o, int n) {
                String uidA = antiga.get(o).getUid();
                String uidB = novaLista.get(n).getUid();
                return uidA != null && uidA.equals(uidB);
            }
            @Override public boolean areContentsTheSame(int o, int n) {
                Usuario a = antiga.get(o);
                Usuario b = novaLista.get(n);
                return equal(a.getNome(),  b.getNome())
                    && equal(a.getEmail(), b.getEmail())
                    && equal(a.getDescricaoCompleta(), b.getDescricaoCompleta());
            }
            private boolean equal(String x, String y) {
                return x == null ? y == null : x.equals(y);
            }
        });
        this.usuarios = new ArrayList<>(novaLista);
        result.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public UsuarioViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
            .inflate(R.layout.item_usuario, parent, false);
        return new UsuarioViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull UsuarioViewHolder holder, int position) {
        Usuario usuario = usuarios.get(position);
        
        holder.txtNome.setText(usuario.getNome());
        holder.txtEmail.setText(usuario.getEmail());
        holder.txtCargo.setText(usuario.getDescricaoCompleta());
        holder.btnDeletar.setText(usuario.isAtivo() ? "Desativar" : "Reativar");

        holder.btnEditar.setOnClickListener(v -> {
            if (listener != null) {
                listener.onEditarCargo(usuario);
            }
        });

        holder.btnDeletar.setOnClickListener(v -> {
            if (listener != null) {
                listener.onDeletarUsuario(usuario);
            }
        });
    }

    @Override
    public int getItemCount() {
        return usuarios.size();
    }

    static class UsuarioViewHolder extends RecyclerView.ViewHolder {
        TextView txtNome, txtEmail, txtCargo;
        Button btnEditar, btnDeletar;

        public UsuarioViewHolder(@NonNull View itemView) {
            super(itemView);
            txtNome = itemView.findViewById(R.id.txtNomeUsuario);
            txtEmail = itemView.findViewById(R.id.txtEmailUsuario);
            txtCargo = itemView.findViewById(R.id.txtCargoUsuario);
            btnEditar = itemView.findViewById(R.id.btnEditarUsuario);
            btnDeletar = itemView.findViewById(R.id.btnDeletarUsuario);
        }
    }
}
