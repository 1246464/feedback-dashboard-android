package com.example.visualizadorapp;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.visualizadorapp.model.Ingrediente;
import com.example.visualizadorapp.utils.EmpresaContext;
import com.example.visualizadorapp.utils.FirebaseConstants;
import com.example.visualizadorapp.utils.ComprasPlanejadas;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ListaComprasActivity extends AppCompatActivity {
    
    private DatabaseReference database;
    private DatabaseReference listaComprasRef;
    private LinearLayout containerLista;
    private TextView txtTotalItens, txtItensComprados, txtPeriodo, txtResumoCompras;
    private Button btnVoltar, btnLimparTudo, btnMarcarTudo;
    
    private String[] datasProximos7Dias = new String[7];
    private Map<String, Integer> contagemIngredientes = new HashMap<>();
    private Map<String, List<String>> detalhamentoDias = new HashMap<>();
    private Map<String, String> quantidadeSugerida = new HashMap<>();
    private Map<String, String> statusItens = new HashMap<>();
    private Map<String, Boolean> itemGeradoPorEstoque = new HashMap<>();
    private Map<String, Boolean> itemGeradoPorReceita = new HashMap<>();
    private String periodoKey;
    private String unidadeIdAtual;
    private String empresaIdAtual = EmpresaContext.EMPRESA_PADRAO_ID;
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lista_compras);
        
        database = FirebaseDatabase.getInstance("https://insights-cardapio-default-rtdb.firebaseio.com/").getReference();
        
        inicializarComponentes();
        calcularDatasProximos7Dias();
        periodoKey = datasProximos7Dias[0] + "_" + datasProximos7Dias[6];
        EmpresaContext.carregarEmpresaIdUsuarioAtual(empresaId -> {
            empresaIdAtual = EmpresaContext.normalizarEmpresaId(empresaId);
            if (FirebaseAuth.getInstance().getCurrentUser() == null) { finish(); return; }
            database.child("usuarios").child(FirebaseAuth.getInstance().getCurrentUser().getUid()).child("unidadeId").get()
                    .addOnSuccessListener(snapshot -> {
                        unidadeIdAtual = snapshot.getValue(String.class);
                        if (unidadeIdAtual == null || unidadeIdAtual.trim().isEmpty()) {
                            txtResumoCompras.setText("Vincule sua conta a uma unidade para calcular compras."); return;
                        }
                        periodoKey += "_unidade_" + unidadeIdAtual;
                        listaComprasRef = empresaNode(FirebaseConstants.NODE_LISTA_COMPRAS).child(periodoKey);
                        limparDadosCalculados();
                        carregarStatusDaLista();
                    }).addOnFailureListener(e -> txtResumoCompras.setText("Não foi possível validar a unidade. Reabra a tela."));
        });
    }
    
    private void inicializarComponentes() {
        containerLista = findViewById(R.id.containerListaCompras);
        txtTotalItens = findViewById(R.id.txtTotalItens);
        txtItensComprados = findViewById(R.id.txtItensComprados);
        txtPeriodo = findViewById(R.id.txtPeriodoCompras);
        txtResumoCompras = findViewById(R.id.txtResumoCompras);
        btnVoltar = findViewById(R.id.btnVoltarCompras);
        btnLimparTudo = findViewById(R.id.btnLimparTudo);
        btnMarcarTudo = findViewById(R.id.btnMarcarTudo);
        
        // Exibir período
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM", Locale.getDefault());
        Calendar inicio = Calendar.getInstance();
        Calendar fim = Calendar.getInstance();
        fim.add(Calendar.DAY_OF_YEAR, 6);
        txtPeriodo.setText("Período: " + sdf.format(inicio.getTime()) + " a " + sdf.format(fim.getTime()));
        
        btnVoltar.setOnClickListener(v -> finish());
        btnLimparTudo.setOnClickListener(v -> desmarcarTodos());
        btnMarcarTudo.setOnClickListener(v -> marcarTodos());
    }
    
    private void calcularDatasProximos7Dias() {
        Calendar calendar = Calendar.getInstance();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        
        for (int i = 0; i < 7; i++) {
            datasProximos7Dias[i] = sdf.format(calendar.getTime());
            calendar.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    private void carregarStatusDaLista() {
        listaComprasRef.orderByChild("unidadeId").equalTo(unidadeIdAtual).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                statusItens.clear();
                for (DataSnapshot itemSnap : snapshot.getChildren()) {
                    String status = itemSnap.child("status").getValue(String.class);
                    statusItens.put(itemSnap.getKey(), status != null ? status : "PENDENTE");
                }
                carregarIngredientesDoEstoque();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                carregarIngredientesDoEstoque();
            }
        });
    }

    private void limparDadosCalculados() {
        contagemIngredientes.clear();
        detalhamentoDias.clear();
        quantidadeSugerida.clear();
        statusItens.clear();
        itemGeradoPorEstoque.clear();
        itemGeradoPorReceita.clear();
    }

    private DatabaseReference empresaNode(String node) {
        return database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual)).child(node);
    }

    private void carregarIngredientesDoEstoque() {
        empresaNode(FirebaseConstants.NODE_INGREDIENTES).orderByChild("unidadeId").equalTo(unidadeIdAtual).get().addOnSuccessListener(estoque -> {
            com.example.visualizadorapp.utils.UnitPlanningReader.load(empresaNode(FirebaseConstants.NODE_PLANEJAMENTO_DESPERDICIO), unidadeIdAtual, datasProximos7Dias[0], datasProximos7Dias[6]).addOnSuccessListener(planos -> {
                empresaNode("entregas").orderByChild("unidadeId").equalTo(unidadeIdAtual).get().addOnCompleteListener(task -> {
                    Map<String, ComprasPlanejadas.Item> calculados = ComprasPlanejadas.calcular(planos, estoque,
                            task.isSuccessful() ? task.getResult() : null, unidadeIdAtual,
                            datasProximos7Dias[0], datasProximos7Dias[6]);
                    for (ComprasPlanejadas.Item item : calculados.values()) {
                        String nome = item.nome + " [" + item.medida + "]";
                        contagemIngredientes.put(nome, item.demandas.size());
                        quantidadeSugerida.put(nome, item.descricao(task.isSuccessful()));
                        if (!item.demandas.isEmpty()) itemGeradoPorReceita.put(nome, true);
                        if (!item.lotes.isEmpty()) itemGeradoPorEstoque.put(nome, true);
                    }
                    montarListaDeCompras();
                    txtResumoCompras.setText("Unidade: " + unidadeIdAtual
                            + " • Demanda dos planos de turno ainda não fechados. Registros sem unidade não entram no cálculo."
                            + (!task.isSuccessful() ? " Entregas não puderam ser consultadas." : ""));
                });
            }).addOnFailureListener(e -> txtResumoCompras.setText("Planejamentos indisponíveis; não é possível calcular compras."));
        }).addOnFailureListener(e -> txtResumoCompras.setText("Estoque indisponível; não é possível calcular compras."));
    }

    private void montarListaDeCompras() {
        containerLista.removeAllViews();
        
        if (contagemIngredientes.isEmpty()) {
            TextView txtVazio = new TextView(this);
            txtVazio.setText("Nenhum item sugerido para compras nesta semana");
            txtVazio.setTextSize(16);
            txtVazio.setTextColor(android.graphics.Color.parseColor("#E2EAF2"));
            txtVazio.setPadding(20, 40, 20, 20);
            containerLista.addView(txtVazio);
            txtTotalItens.setText("0 itens");
            txtItensComprados.setText("0 marcados");
            atualizarResumoOrigem();
            return;
        }
        
        List<String> ingredientesOrdenados = new ArrayList<>(contagemIngredientes.keySet());
        ingredientesOrdenados.sort((a, b) -> {
            int prioridadeA = getPrioridadeCompra(a);
            int prioridadeB = getPrioridadeCompra(b);
            if (prioridadeA != prioridadeB) return prioridadeA - prioridadeB;
            return a.compareToIgnoreCase(b);
        });
        
        for (String ingrediente : ingredientesOrdenados) {
            adicionarItemNaLista(ingrediente, contagemIngredientes.get(ingrediente));
        }
        
        txtTotalItens.setText(contagemIngredientes.size() + " itens");
        atualizarResumoOrigem();
        atualizarContador();
    }
    
    private void adicionarItemNaLista(String ingrediente, int diasUsado) {
        LinearLayout itemView = (LinearLayout) getLayoutInflater()
            .inflate(R.layout.item_lista_compras, containerLista, false);
        
        CheckBox checkBox = itemView.findViewById(R.id.checkItemCompra);
        TextView txtNome = itemView.findViewById(R.id.txtNomeItemCompra);
        TextView txtOrigem = itemView.findViewById(R.id.txtOrigemItemCompra);
        TextView txtDetalhes = itemView.findViewById(R.id.txtDetalhesItemCompra);
        TextView txtStatus = itemView.findViewById(R.id.txtStatusItemCompra);
        Button btnRecebido = itemView.findViewById(R.id.btnReceberItemCompra);
        
        checkBox.setText(ingrediente);
        txtNome.setText(ingrediente);
        aplicarOrigemVisual(ingrediente, txtOrigem);
        
        String detalhe = itemGeradoPorEstoque.containsKey(ingrediente)
                ? "Cálculo de abastecimento"
                : itemGeradoPorReceita.containsKey(ingrediente)
                ? "Demanda planejada"
                : "Usado em " + diasUsado + (diasUsado == 1 ? " dia" : " dias");
        if (detalhamentoDias.containsKey(ingrediente)) {
            List<String> dias = detalhamentoDias.get(ingrediente);
            detalhe += " (" + String.join(", ", dias) + ")";
        }
        String sugestao = getQuantidadeSugeridaParaItem(ingrediente);
        if (sugestao != null && !sugestao.trim().isEmpty()) {
            detalhe += "\nSugestão: " + sugestao;
        }
        txtDetalhes.setText(detalhe);

        String itemKey = getItemKey(ingrediente);
        String statusAtual = statusItens.getOrDefault(itemKey, "PENDENTE");
        aplicarStatusVisual(statusAtual, checkBox, txtNome, txtDetalhes, txtStatus, btnRecebido);
        
        checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                salvarStatusItem(ingrediente, "COMPRADO");
                aplicarStatusVisual("COMPRADO", checkBox, txtNome, txtDetalhes, txtStatus, btnRecebido);
            } else {
                salvarStatusItem(ingrediente, "PENDENTE");
                aplicarStatusVisual("PENDENTE", checkBox, txtNome, txtDetalhes, txtStatus, btnRecebido);
            }
            atualizarContador();
        });

        btnRecebido.setOnClickListener(v -> {
            salvarStatusItem(ingrediente, "RECEBIDO");
            registrarRecebimentoNoHistorico(ingrediente);
            aplicarStatusVisual("RECEBIDO", checkBox, txtNome, txtDetalhes, txtStatus, btnRecebido);
            atualizarContador();
        });
        
        containerLista.addView(itemView);
    }
    
    private void atualizarContador() {
        int total = containerLista.getChildCount();
        int comprados = 0;
        int recebidos = 0;
        int pendentes = 0;
        
        for (int i = 0; i < total; i++) {
            android.view.View item = containerLista.getChildAt(i);
            CheckBox checkBox = item.findViewById(R.id.checkItemCompra);
            TextView txtStatus = item.findViewById(R.id.txtStatusItemCompra);
            if (checkBox != null && checkBox.isChecked()) {
                comprados++;
            }
            if (txtStatus != null && "Recebido".contentEquals(txtStatus.getText())) {
                recebidos++;
            } else if (txtStatus != null && "Pendente".contentEquals(txtStatus.getText())) {
                pendentes++;
            }
        }
        
        txtItensComprados.setText(comprados + " marcados");
        if (txtResumoCompras != null) {
            txtResumoCompras.setText(getResumoOrigemTexto()
                    + " | Pendentes: " + pendentes
                    + " | Recebidos: " + recebidos);
        }
        
        if (comprados == total && total > 0) {
            Toast.makeText(this, "🎉 Lista completa!", Toast.LENGTH_SHORT).show();
        }
    }
    
    private void marcarTodos() {
        for (int i = 0; i < containerLista.getChildCount(); i++) {
            android.view.View item = containerLista.getChildAt(i);
            CheckBox checkBox = item.findViewById(R.id.checkItemCompra);
            if (checkBox != null) {
                checkBox.setChecked(true);
            }
        }
    }
    
    private void desmarcarTodos() {
        for (int i = 0; i < containerLista.getChildCount(); i++) {
            android.view.View item = containerLista.getChildAt(i);
            CheckBox checkBox = item.findViewById(R.id.checkItemCompra);
            if (checkBox != null) {
                checkBox.setChecked(false);
            }
        }
    }

    private void salvarStatusItem(String ingrediente, String status) {
        String key = getItemKey(ingrediente);
        statusItens.put(key, status);

        Map<String, Object> dados = new HashMap<>();
        dados.put("nome", ingrediente);
        dados.put("status", status);
        dados.put("periodo", periodoKey);
        dados.put("quantidadeSugerida", getQuantidadeSugeridaParaItem(ingrediente));
        dados.put("origemEstoque", itemGeradoPorEstoque.containsKey(ingrediente));
        dados.put("origemReceita", itemGeradoPorReceita.containsKey(ingrediente));
        dados.put("empresaId", empresaIdAtual);
        dados.put("unidadeId", unidadeIdAtual);
        dados.put("atualizadoEm", System.currentTimeMillis());

        listaComprasRef.child(key).updateChildren(dados);
    }

    private void registrarRecebimentoNoHistorico(String ingrediente) {
        Map<String, Object> dados = new HashMap<>();
        dados.put("ingredienteNome", ingrediente);
        dados.put("tipo", "ENTRADA_LISTA_COMPRAS");
        dados.put("quantidadeSugerida", getQuantidadeSugeridaParaItem(ingrediente));
        dados.put("periodo", periodoKey);
        dados.put("origemEstoque", itemGeradoPorEstoque.containsKey(ingrediente));
        dados.put("origemReceita", itemGeradoPorReceita.containsKey(ingrediente));
        dados.put("responsavel", "lista_compras");
        dados.put("empresaId", empresaIdAtual);
        dados.put("unidadeId", unidadeIdAtual);
        dados.put("timestamp", System.currentTimeMillis());

        empresaNode(FirebaseConstants.NODE_MOVIMENTACOES_ESTOQUE)
                .child(getHoje())
                .push()
                .setValue(dados);
    }

    private int getPrioridadeCompra(String ingrediente) {
        if (itemGeradoPorEstoque.containsKey(ingrediente)) return 0;
        if (itemGeradoPorReceita.containsKey(ingrediente)) return 1;
        return 2;
    }

    private void aplicarOrigemVisual(String ingrediente, TextView txtOrigem) {
        if (txtOrigem == null) return;
        boolean estoque = itemGeradoPorEstoque.containsKey(ingrediente);
        boolean receita = itemGeradoPorReceita.containsKey(ingrediente);

        if (estoque && receita) {
            txtOrigem.setText("Estoque + Cardápio");
            txtOrigem.setBackgroundColor(Color.parseColor("#5D4037"));
        } else if (estoque) {
            txtOrigem.setText("Estoque");
            txtOrigem.setBackgroundColor(Color.parseColor("#C62828"));
        } else if (receita) {
            txtOrigem.setText("Cardápio");
            txtOrigem.setBackgroundColor(Color.parseColor("#1976D2"));
        } else {
            txtOrigem.setText("Manual");
            txtOrigem.setBackgroundColor(Color.parseColor("#607D8B"));
        }
    }

    private void atualizarResumoOrigem() {
        if (txtResumoCompras != null) {
            txtResumoCompras.setText(getResumoOrigemTexto());
        }
    }

    private String getResumoOrigemTexto() {
        int estoque = 0;
        int cardapio = 0;
        int ambos = 0;
        for (String item : contagemIngredientes.keySet()) {
            boolean origemEstoque = itemGeradoPorEstoque.containsKey(item);
            boolean origemReceita = itemGeradoPorReceita.containsKey(item);
            if (origemEstoque) estoque++;
            if (origemReceita) cardapio++;
            if (origemEstoque && origemReceita) ambos++;
        }
        String resumo = "Estoque: " + estoque + " | Cardápio: " + cardapio;
        if (ambos > 0) resumo += " | Em ambos: " + ambos;
        return resumo;
    }

    private void aplicarStatusVisual(String status, CheckBox checkBox, TextView txtNome,
                                     TextView txtDetalhes, TextView txtStatus, Button btnRecebido) {
        checkBox.setOnCheckedChangeListener(null);
        boolean compradoOuRecebido = "COMPRADO".equals(status) || "RECEBIDO".equals(status);
        checkBox.setChecked(compradoOuRecebido);

        if ("RECEBIDO".equals(status)) {
            txtStatus.setText("Recebido");
            txtStatus.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            btnRecebido.setEnabled(false);
            txtNome.setPaintFlags(txtNome.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            txtDetalhes.setTextColor(getResources().getColor(android.R.color.darker_gray));
        } else if ("COMPRADO".equals(status)) {
            txtStatus.setText("Comprado, aguardando recebimento");
            txtStatus.setTextColor(getResources().getColor(android.R.color.holo_blue_dark));
            btnRecebido.setEnabled(true);
            txtNome.setPaintFlags(txtNome.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            txtDetalhes.setTextColor(getResources().getColor(android.R.color.darker_gray));
        } else {
            txtStatus.setText("Pendente");
            txtStatus.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
            btnRecebido.setEnabled(false);
            txtNome.setPaintFlags(txtNome.getPaintFlags() & ~android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
            txtDetalhes.setTextColor(getResources().getColor(android.R.color.black));
        }

        checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                salvarStatusItem(String.valueOf(checkBox.getText()), "COMPRADO");
                aplicarStatusVisual("COMPRADO", checkBox, txtNome, txtDetalhes, txtStatus, btnRecebido);
            } else {
                salvarStatusItem(String.valueOf(checkBox.getText()), "PENDENTE");
                aplicarStatusVisual("PENDENTE", checkBox, txtNome, txtDetalhes, txtStatus, btnRecebido);
            }
            atualizarContador();
        });
    }

    private String getItemKey(String ingrediente) {
        String key = ingrediente == null ? "" : com.example.visualizadorapp.utils.PlanejamentoInteligente.normalizar(ingrediente)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return key.isEmpty() ? "item" : key;
    }

    private String getMotivoEstoque(Ingrediente ingrediente, String status) {
        if (Ingrediente.STATUS_FALTANDO.equals(status)) return "faltando";
        if (Ingrediente.STATUS_PARCIAL.equals(status)) return "parcial";
        if (Ingrediente.STATUS_BAIXO.equals(status)) return "baixo estoque";
        if (Ingrediente.STATUS_VENCENDO.equals(status)) return "vencendo";
        if (Ingrediente.STATUS_VENCIDO.equals(status)) return "vencido";
        return "estoque";
    }

    private String getQuantidadeSugeridaParaItem(String ingrediente) {
        return quantidadeSugerida.get(ingrediente);
    }

    private String formatarNumero(float valor) {
        if (valor == (long) valor) return String.valueOf((long) valor);
        return String.format(Locale.getDefault(), "%.2f", valor);
    }

    private String getHoje() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                .format(Calendar.getInstance().getTime());
    }
    
    /** Retorna a abreviação real do dia da semana para o offset 'index' a partir de hoje. */
    private String getNomeDia(int index) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, index);
        SimpleDateFormat sdf = new SimpleDateFormat("EEE", new Locale("pt", "BR"));
        return sdf.format(cal.getTime());
    }
}
