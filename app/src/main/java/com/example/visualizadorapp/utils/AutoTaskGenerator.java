package com.example.visualizadorapp.utils;

import com.example.visualizadorapp.model.TarefaPreparo;
import java.util.ArrayList;
import java.util.List;

/**
 * Utilitário para geração automática de tarefas de preparo baseadas no cardápio do dia.
 */
public class AutoTaskGenerator {

    /**
     * Versão de 6 argumentos para compatibilidade.
     */
    public static List<TarefaPreparo> gerarTarefasDoCardapio(String data, String pratoPrincipal,
            String guarnicao, String acompanhamento, String salada, String sobremesa) {
        return gerarTarefasDoCardapio(data, "tarde", pratoPrincipal, guarnicao, acompanhamento, salada, sobremesa);
    }

    /**
     * Gera tarefas de preparo baseadas no cardápio e no turno.
     * Usa IDs determinísticos para evitar duplicidade.
     */
    public static List<TarefaPreparo> gerarTarefasDoCardapio(String data, String turno, String pratoPrincipal,
            String guarnicao, String acompanhamento, String salada, String sobremesa) {
        List<TarefaPreparo> tarefas = new ArrayList<>();
        
        String turnoNormalizado = (turno != null) ? turno.toLowerCase() : "tarde";
        String prefixo = turnoNormalizado.equals("noite") ? "[JANTA] " : "[ALMOÇO] ";
        String plantaoResponsavel = turnoNormalizado.equals("noite") ? "Plantão B" : "Plantão A";

        if (pratoPrincipal != null && !pratoPrincipal.isEmpty()) {
            TarefaPreparo t = criarTarefa(data, turnoNormalizado, "principal", prefixo + "Pré-preparar: " + pratoPrincipal, plantaoResponsavel, 5);
            t.setObservacao("Verificar temperos e tempo de cocção");
            tarefas.add(t);
        }

        if (guarnicao != null && !guarnicao.isEmpty()) {
            tarefas.add(criarTarefa(data, turnoNormalizado, "guarnicao", prefixo + "Preparar guarnição: " + guarnicao, plantaoResponsavel, 4));
        }

        if (acompanhamento != null && !acompanhamento.isEmpty()) {
            tarefas.add(criarTarefa(data, turnoNormalizado, "acompanhamento", prefixo + "Preparar acompanhamento: " + acompanhamento, plantaoResponsavel, 3));
        }

        if (salada != null && !salada.isEmpty()) {
            TarefaPreparo t = criarTarefa(data, turnoNormalizado, "salada", prefixo + "Higienizar e preparar salada: " + salada, plantaoResponsavel, 4);
            t.setObservacao("Lavar bem, sanitizar e cortar");
            tarefas.add(t);
        }

        if (sobremesa != null && !sobremesa.isEmpty()) {
            tarefas.add(criarTarefa(data, turnoNormalizado, "sobremesa", prefixo + "Preparar sobremesa: " + sobremesa, plantaoResponsavel, 2));
        }

        TarefaPreparo verificacao = criarTarefa(data, turnoNormalizado, "verificacao",
                prefixo + "Verificar disponibilidade de ingredientes e utensílios", "Todos os Plantões", 1);
        verificacao.setObservacao("Conferir estoque antes do início do preparo");
        tarefas.add(verificacao);

        return tarefas;
    }

    private static TarefaPreparo criarTarefa(String data, String turno, String tipo, String desc, String plantao, int prioridade) {
        TarefaPreparo t = new TarefaPreparo();
        // ID Determinístico: task_2024-05-20_tarde_principal
        t.setId("task_" + data + "_" + turno + "_" + tipo); 
        t.setDataCardapio(data);
        t.setDescricaoTarefa(desc);
        t.setTurnoResponsavel(plantao);
        t.setPrioridade(prioridade);
        return t;
    }

    public static boolean houveMudanca(String valorAntigo, String valorNovo) {
        if (valorAntigo == null && valorNovo == null) return false;
        if (valorAntigo == null || valorNovo == null) return true;
        return !valorAntigo.trim().equalsIgnoreCase(valorNovo.trim());
    }

    public static String gerarMensagemMudanca(String campo, String valorAntigo, String valorNovo) {
        StringBuilder mensagem = new StringBuilder();
        mensagem.append("Mudança no cardápio: ").append(campo == null ? "item" : campo);

        if (valorAntigo != null && !valorAntigo.trim().isEmpty()) {
            mensagem.append("\nAnterior: ").append(valorAntigo.trim());
        }

        mensagem.append("\nNovo: ");
        if (valorNovo != null && !valorNovo.trim().isEmpty()) {
            mensagem.append(valorNovo.trim());
        } else {
            mensagem.append("não informado");
        }

        return mensagem.toString();
    }
}
