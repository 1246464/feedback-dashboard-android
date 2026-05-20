package com.example.visualizadorapp.utils;

import com.example.visualizadorapp.model.TarefaPreparo;

import java.util.ArrayList;
import java.util.List;

/**
 * Utilitário para geração automática de tarefas de preparo baseadas no cardápio do dia.
 */
public class AutoTaskGenerator {

    /**
     * Gera tarefas de preparo baseadas no cardápio.
     *
     * @param data            Data do cardápio (yyyy-MM-dd)
     * @param pratoPrincipal  Nome do prato principal
     * @param guarnicao       Nome da guarnição
     * @param acompanhamento  Nome do acompanhamento
     * @param salada          Nome da salada
     * @param sobremesa       Nome da sobremesa
     * @return Lista de tarefas geradas automaticamente
     */
    public static List<TarefaPreparo> gerarTarefasDoCardapio(String data, String pratoPrincipal,
            String guarnicao, String acompanhamento, String salada, String sobremesa) {
        List<TarefaPreparo> tarefas = new ArrayList<>();

        if (pratoPrincipal != null && !pratoPrincipal.isEmpty()) {
            TarefaPreparo t = new TarefaPreparo();
            t.setDataCardapio(data);
            t.setDescricaoTarefa("Pré-preparar: " + pratoPrincipal);
            t.setTurnoResponsavel("Plantão A");
            t.setPrioridade(5);
            t.setObservacao("Verificar temperos e tempo de cocção");
            tarefas.add(t);
        }

        if (guarnicao != null && !guarnicao.isEmpty()) {
            TarefaPreparo t = new TarefaPreparo();
            t.setDataCardapio(data);
            t.setDescricaoTarefa("Preparar guarnição: " + guarnicao);
            t.setTurnoResponsavel("Plantão A");
            t.setPrioridade(4);
            tarefas.add(t);
        }

        if (acompanhamento != null && !acompanhamento.isEmpty()) {
            TarefaPreparo t = new TarefaPreparo();
            t.setDataCardapio(data);
            t.setDescricaoTarefa("Preparar acompanhamento: " + acompanhamento);
            t.setTurnoResponsavel("Plantão A");
            t.setPrioridade(3);
            tarefas.add(t);
        }

        if (salada != null && !salada.isEmpty()) {
            TarefaPreparo t = new TarefaPreparo();
            t.setDataCardapio(data);
            t.setDescricaoTarefa("Higienizar e preparar salada: " + salada);
            t.setTurnoResponsavel("Plantão A");
            t.setPrioridade(4);
            t.setObservacao("Lavar bem, sanitizar e cortar");
            tarefas.add(t);
        }

        if (sobremesa != null && !sobremesa.isEmpty()) {
            TarefaPreparo t = new TarefaPreparo();
            t.setDataCardapio(data);
            t.setDescricaoTarefa("Preparar sobremesa: " + sobremesa);
            t.setTurnoResponsavel("Plantão A");
            t.setPrioridade(2);
            tarefas.add(t);
        }

        TarefaPreparo verificacao = new TarefaPreparo();
        verificacao.setDataCardapio(data);
        verificacao.setDescricaoTarefa("Verificar todos os ingredientes antes do serviço");
        verificacao.setTurnoResponsavel("Todos os Plantões");
        verificacao.setPrioridade(5);
        verificacao.setObservacao("Conferir quantidades e qualidade");
        tarefas.add(verificacao);

        return tarefas;
    }

    /** Identifica mudanças entre dois valores de cardápio. */
    public static boolean houveMudanca(String valorAntigo, String valorNovo) {
        if (valorAntigo == null && valorNovo == null) return false;
        if (valorAntigo == null || valorNovo == null) return true;
        return !valorAntigo.trim().equalsIgnoreCase(valorNovo.trim());
    }

    /** Gera mensagem de mudança para passagem de turno. */
    public static String gerarMensagemMudanca(String itemAlterado,
                                               String valorAnterior, String valorNovo) {
        StringBuilder msg = new StringBuilder();
        msg.append("⚠️ MUDANÇA NO CARDÁPIO\n\n");
        msg.append("Item alterado: ").append(itemAlterado).append("\n");
        if (valorAnterior != null && !valorAnterior.isEmpty())
            msg.append("Anterior: ").append(valorAnterior).append("\n");
        msg.append("Novo: ").append(valorNovo).append("\n\n");
        msg.append("⚡ Tarefas de preparo foram atualizadas automaticamente!");
        return msg.toString();
    }
}
