package com.example.visualizadorapp.utils;

import com.example.visualizadorapp.model.Cargo;
import com.google.firebase.database.DataSnapshot;

/** Resolve permissões individuais com fallback para o padrão do cargo. */
public final class PermissaoAcesso {

    public static final String CARDAPIOS = "cardapios";
    public static final String PLANEJAMENTO_SEMANAL = "planejamentoSemanal";
    public static final String PRODUCAO = "producao";
    public static final String ESTOQUE = "estoque";
    public static final String COMPRAS = "compras";
    public static final String ENTREGAS = "entregas";
    public static final String RESERVAS = "reservas";
    public static final String QUALIDADE = "qualidade";
    public static final String RELATORIOS = "relatorios";
    public static final String USUARIOS = "usuarios";
    public static final String FINANCEIRO = "financeiro";
    public static final String CONFIGURACOES = "configuracoes";
    public static final String NOTIFICACOES = "notificacoes";
    public static final String PASSAGEM_TURNO = "passagemTurno";
    public static final String SOLICITACOES_REFEICAO = "solicitacoesRefeicao";
    public static final String SOLICITACOES_REFEICAO_CRIAR = "solicitacoesRefeicaoCriar";
    public static final String SOLICITACOES_REFEICAO_APROVAR = "solicitacoesRefeicaoAprovar";
    public static final String SOLICITACOES_REFEICAO_ATENDER = "solicitacoesRefeicaoAtender";
    public static final String SOLICITACOES_REFEICAO_GERENCIAR = "solicitacoesRefeicaoGerenciar";
    public static final String CENSO_ALIMENTAR = "censoAlimentar";
    public static final String CENSO_ALIMENTAR_ATENDER = "censoAlimentarAtender";
    public static final String CENSO_ALIMENTAR_GERENCIAR = "censoAlimentarGerenciar";

    private PermissaoAcesso() {}

    public static boolean permitido(DataSnapshot usuario, String chave, String cargoRaw) {
        if (!Boolean.TRUE.equals(usuario.child("ativo").getValue())
                || Boolean.TRUE.equals(usuario.child("excluido").getValue())) return false;
        String grupo = chave.startsWith(SOLICITACOES_REFEICAO) ? SOLICITACOES_REFEICAO
                : chave.startsWith(CENSO_ALIMENTAR) ? CENSO_ALIMENTAR : null;
        if (grupo != null && !grupo.equals(chave)) {
            DataSnapshot parent = usuario.child("permissoes").child(grupo);
            if (!parent.exists()) parent = usuario.child("permissions").child(grupo);
            if (parent.exists() && !booleanValue(parent)) return false;
        }
        DataSnapshot valor = usuario.child("permissoes").child(chave);
        if (!valor.exists()) valor = usuario.child("permissions").child(chave);
        if (valor.exists()) return booleanValue(valor);
        if (SOLICITACOES_REFEICAO.equals(chave)) {
            return permitido(usuario, SOLICITACOES_REFEICAO_CRIAR, cargoRaw)
                    || permitido(usuario, SOLICITACOES_REFEICAO_APROVAR, cargoRaw)
                    || permitido(usuario, SOLICITACOES_REFEICAO_ATENDER, cargoRaw)
                    || permitido(usuario, SOLICITACOES_REFEICAO_GERENCIAR, cargoRaw);
        }
        if (CENSO_ALIMENTAR.equals(chave)) {
            return permitido(usuario, CENSO_ALIMENTAR_ATENDER, cargoRaw)
                    || permitido(usuario, CENSO_ALIMENTAR_GERENCIAR, cargoRaw);
        }
        if ("admin".equals(usuario.child("tipo").getValue(String.class))) return true;
        String cargoNormalizado = cargoRaw == null ? "" : cargoRaw.trim().toUpperCase();
        if (SOLICITACOES_REFEICAO_APROVAR.equals(chave)
                && (cargoNormalizado.equals("MÉDICO") || cargoNormalizado.equals("MEDICO") || cargoNormalizado.equals("DOUTOR"))) {
            return true;
        }
        return padraoDoCargo(Cargo.fromString(cargoRaw), chave);
    }

    public static boolean padraoDoCargo(Cargo cargo, String chave) {
        if (cargo == null) cargo = Cargo.USUARIO_COMUM;
        if (cargo == Cargo.GERENTE) return true;
        if (CARDAPIOS.equals(chave) || NOTIFICACOES.equals(chave)) return true;

        switch (cargo) {
            case TECNICA:
            case LIDER_COZINHA:
                return PLANEJAMENTO_SEMANAL.equals(chave)
                        || PRODUCAO.equals(chave)
                        || ESTOQUE.equals(chave)
                        || COMPRAS.equals(chave)
                        || ENTREGAS.equals(chave)
                        || RESERVAS.equals(chave)
                        || QUALIDADE.equals(chave)
                        || RELATORIOS.equals(chave)
                        || PASSAGEM_TURNO.equals(chave)
                        || SOLICITACOES_REFEICAO_GERENCIAR.equals(chave)
                        || CENSO_ALIMENTAR_GERENCIAR.equals(chave);
            case ESTOQUISTA:
                return PLANEJAMENTO_SEMANAL.equals(chave)
                        || ESTOQUE.equals(chave)
                        || COMPRAS.equals(chave)
                        || ENTREGAS.equals(chave)
                        || QUALIDADE.equals(chave)
                        || RELATORIOS.equals(chave);
            case COZINHEIRO:
            case AUXILIAR:
            case MEIO_OFICIAL_PLANTAO:
            case MEIO_OFICIAL_5X2:
                return PRODUCAO.equals(chave)
                        || ESTOQUE.equals(chave)
                        || QUALIDADE.equals(chave)
                        || PASSAGEM_TURNO.equals(chave);
            case COPEIRA:
            case COPEIRA_5X2:
            case COPEIRO_NOTURNO:
                return RESERVAS.equals(chave) || QUALIDADE.equals(chave)
                        || SOLICITACOES_REFEICAO_ATENDER.equals(chave)
                        || CENSO_ALIMENTAR_ATENDER.equals(chave);
            case USUARIO_COMUM:
            default:
                return RESERVAS.equals(chave);
        }
    }

    private static boolean booleanValue(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        return Boolean.TRUE.equals(value);
    }
}
