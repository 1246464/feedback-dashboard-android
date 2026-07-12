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
import com.example.visualizadorapp.utils.ReceitaIngredientesSugeridos;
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
    private Map<String, Float> quantidadeReceita = new HashMap<>();
    private Map<String, String> unidadeReceita = new HashMap<>();
    private Map<String, String> statusItens = new HashMap<>();
    private Map<String, Boolean> itemGeradoPorEstoque = new HashMap<>();
    private Map<String, Boolean> itemGeradoPorReceita = new HashMap<>();
    private String periodoKey;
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
            listaComprasRef = empresaNode(FirebaseConstants.NODE_LISTA_COMPRAS).child(periodoKey);
            limparDadosCalculados();
            carregarStatusDaLista();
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
        listaComprasRef.addListenerForSingleValueEvent(new ValueEventListener() {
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
        quantidadeReceita.clear();
        unidadeReceita.clear();
        statusItens.clear();
        itemGeradoPorEstoque.clear();
        itemGeradoPorReceita.clear();
    }

    private void carregarIngredientesDoEstoque() {
        empresaNode(FirebaseConstants.NODE_INGREDIENTES).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                for (DataSnapshot itemSnap : snapshot.getChildren()) {
                    Ingrediente ingrediente = itemSnap.getValue(Ingrediente.class);
                    if (ingrediente != null) {
                        processarIngredienteEstoque(ingrediente);
                    }
                }
                carregarCardapiosDaSemana();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                carregarCardapiosDaSemana();
            }
        });
    }

    private DatabaseReference empresaNode(String node) {
        return database.child(FirebaseConstants.NODE_EMPRESAS)
                .child(EmpresaContext.normalizarEmpresaId(empresaIdAtual))
                .child(node);
    }

    private void processarIngredienteEstoque(Ingrediente ingrediente) {
        String nome = ingrediente.getNomeIngrediente();
        if (nome == null || nome.trim().isEmpty()) return;

        String status = ingrediente.getStatusCalculado();
        boolean precisaComprar = Ingrediente.STATUS_FALTANDO.equals(status)
                || Ingrediente.STATUS_PARCIAL.equals(status)
                || Ingrediente.STATUS_BAIXO.equals(status)
                || Ingrediente.STATUS_VENCENDO.equals(status)
                || Ingrediente.STATUS_VENCIDO.equals(status);

        if (!precisaComprar) return;

        String nomeNormalizado = nome.trim();
        contagemIngredientes.put(nomeNormalizado, contagemIngredientes.getOrDefault(nomeNormalizado, 0) + 1);
        itemGeradoPorEstoque.put(nomeNormalizado, true);
        if (!detalhamentoDias.containsKey(nomeNormalizado)) {
            detalhamentoDias.put(nomeNormalizado, new ArrayList<>());
        }
        detalhamentoDias.get(nomeNormalizado).add(getMotivoEstoque(ingrediente, status));
        quantidadeSugerida.put(nomeNormalizado, calcularQuantidadeSugerida(ingrediente, status));
    }
    
    private void carregarCardapiosDaSemana() {
        final int[] diasCarregados = {0};
        
        for (int i = 0; i < 7; i++) {
            final int diaIndex = i;
            final String nomeDia = getNomeDia(i);
            
            empresaNode(FirebaseConstants.NODE_CARDAPIOS).child(datasProximos7Dias[i])
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            processarCardapioDoDia(snapshot, nomeDia);
                        }
                        
                        diasCarregados[0]++;
                        if (diasCarregados[0] == 7) {
                            // Todos os dias carregados, montar lista
                            montarListaDeCompras();
                        }
                    }
                    
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        diasCarregados[0]++;
                        if (diasCarregados[0] == 7) {
                            montarListaDeCompras();
                        }
                    }
                });
        }
    }
    
    private void processarCardapioDoDia(DataSnapshot snapshot, String nomeDia) {
        // Verifica a estrutura /tarde primeiro (nova), com fallback para estrutura plana antiga
        DataSnapshot fonte = snapshot.child("tarde").exists()
                ? snapshot.child("tarde") : snapshot;

        String[] itensCardapio = {
            fonte.child("pratoPrincipal").getValue(String.class),
            fonte.child("guarnicao").getValue(String.class),
            fonte.child("acompanhamento").getValue(String.class),
            fonte.child("salada").getValue(String.class),
            fonte.child("sobremesa").getValue(String.class)
        };
        
        for (String itemCardapio : itensCardapio) {
            adicionarItensDaFichaTecnica(itemCardapio, nomeDia);
        }
    }
    
    private void montarListaDeCompras() {
        containerLista.removeAllViews();
        
        if (contagemIngredientes.isEmpty()) {
            TextView txtVazio = new TextView(this);
            txtVazio.setText("Nenhum item sugerido para compras nesta semana");
            txtVazio.setTextSize(16);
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
                ? "Estoque: verificar compra"
                : itemGeradoPorReceita.containsKey(ingrediente)
                ? "Cardápio: ficha técnica"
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
            LinearLayout item = (LinearLayout) containerLista.getChildAt(i);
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
            LinearLayout item = (LinearLayout) containerLista.getChildAt(i);
            CheckBox checkBox = item.findViewById(R.id.checkItemCompra);
            if (checkBox != null) {
                checkBox.setChecked(true);
            }
        }
    }
    
    private void desmarcarTodos() {
        for (int i = 0; i < containerLista.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) containerLista.getChildAt(i);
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
        String key = ingrediente == null ? "" : ReceitaIngredientesSugeridos.normalizar(ingrediente)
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

    private void adicionarItensDaFichaTecnica(String itemCardapio, String nomeDia) {
        if (itemCardapio == null || itemCardapio.trim().isEmpty()) return;

        String itemLimpo = itemCardapio.trim();
        List<ReceitaIngredientesSugeridos.ItemReceita> itensReceita =
                ReceitaIngredientesSugeridos.sugerirIngredientes(itemLimpo);

        if (itensReceita.isEmpty()) {
            adicionarItemCardapioSemFicha(itemLimpo, nomeDia);
            return;
        }

        Map<String, Float> quantidadesDoItem = new HashMap<>();
        Map<String, String> unidadesDoItem = new HashMap<>();
        for (ReceitaIngredientesSugeridos.ItemReceita itemReceita : itensReceita) {
            String nomeIngrediente = itemReceita.nome;
            quantidadesDoItem.put(nomeIngrediente,
                    quantidadesDoItem.getOrDefault(nomeIngrediente, 0f) + itemReceita.quantidadeBase);
            unidadesDoItem.put(nomeIngrediente, itemReceita.unidade);
        }

        for (String nomeIngrediente : quantidadesDoItem.keySet()) {
            contagemIngredientes.put(nomeIngrediente,
                    contagemIngredientes.getOrDefault(nomeIngrediente, 0) + 1);
            itemGeradoPorReceita.put(nomeIngrediente, true);

            if (!detalhamentoDias.containsKey(nomeIngrediente)) {
                detalhamentoDias.put(nomeIngrediente, new ArrayList<>());
            }
            detalhamentoDias.get(nomeIngrediente).add(nomeDia + ": " + itemLimpo);
            acumularQuantidadeReceita(nomeIngrediente, quantidadesDoItem.get(nomeIngrediente),
                    unidadesDoItem.get(nomeIngrediente));
        }
    }

    private void adicionarItemCardapioSemFicha(String itemCardapio, String nomeDia) {
        contagemIngredientes.put(itemCardapio,
                contagemIngredientes.getOrDefault(itemCardapio, 0) + 1);

        if (!detalhamentoDias.containsKey(itemCardapio)) {
            detalhamentoDias.put(itemCardapio, new ArrayList<>());
        }
        detalhamentoDias.get(itemCardapio).add(nomeDia + ": sem ficha técnica");
    }

    private void acumularQuantidadeReceita(String nomeIngrediente, float quantidade, String unidade) {
        quantidadeReceita.put(nomeIngrediente,
                quantidadeReceita.getOrDefault(nomeIngrediente, 0f) + quantidade);
        unidadeReceita.put(nomeIngrediente, unidade != null ? unidade : "");
    }

    private String getQuantidadeSugeridaParaItem(String ingrediente) {
        if (quantidadeSugerida.containsKey(ingrediente)) {
            return quantidadeSugerida.get(ingrediente);
        }
        if (quantidadeReceita.containsKey(ingrediente)) {
            String unidade = unidadeReceita.get(ingrediente);
            return "comprar " + formatarNumero(quantidadeReceita.get(ingrediente)) + " "
                    + (unidade != null ? unidade : "")
                    + " (base " + ReceitaIngredientesSugeridos.REFEICOES_BASE + " refeições)";
        }
        return null;
    }

    private String calcularQuantidadeSugerida(Ingrediente ingrediente, String status) {
        String unidade = ingrediente.getUnidade() != null ? " " + ingrediente.getUnidade() : "";
        if (Ingrediente.STATUS_BAIXO.equals(status) && ingrediente.getQuantidadeMinima() > 0) {
            float falta = Math.max(ingrediente.getQuantidadeMinima() - ingrediente.getQuantidadeNumero(), 0);
            return "comprar ao menos " + formatarNumero(falta) + unidade;
        }
        if (Ingrediente.STATUS_FALTANDO.equals(status)) {
            return ingrediente.getQuantidadeMinima() > 0
                    ? "repor " + formatarNumero(ingrediente.getQuantidadeMinima()) + unidade
                    : "repor estoque";
        }
        if (Ingrediente.STATUS_PARCIAL.equals(status)) {
            return ingrediente.getQuantidadeMinima() > 0
                    ? "completar até " + formatarNumero(ingrediente.getQuantidadeMinima()) + unidade
                    : "avaliar reposição";
        }
        return "verificar reposição";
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
