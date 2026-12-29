package com.example.visualizadorapp.utils;

import com.example.visualizadorapp.model.Cargo;
import com.google.firebase.database.DataSnapshot;

import java.text.Normalizer;
import java.util.Locale;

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
        if (!PacoteEmpresa.permite(usuario, chave)
                || !Boolean.TRUE.equals(usuario.child("ativo").getValue())
                || Boolean.TRUE.equals(usuario.child("excluido").getValue())) return false;
        String grupo = chave.startsWith(SOLICITACOES_REFEICAO) ? SOLICITACOES_REFEICAO
                : chave.startsWith(CENSO_ALIMENTAR) ? CENSO_ALIMENTAR : null;
        if (grupo != null && !grupo.equals(chave)) {
            DataSnapshot parent = individual(usuario, grupo);
            if (parent.exists() && !booleanValue(parent)) return false;
        }
        DataSnapshot valor = individual(usuario, chave);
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

    public static String setorSolicitante(DataSnapshot usuario, DataSnapshot config) {
        String id = stringValue(usuario.child(FirebaseConstants.FIELD_SETOR_ID));
        String nome = stringValue(usuario.child(FirebaseConstants.FIELD_SETOR));
        DataSnapshot setores = config.child("setores");
        String slug = Normalizer.normalize(nome, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (!nome.isEmpty()) {
            for (DataSnapshot setor : setores.getChildren()) {
                if (nome.equals(stringValue(setor.child("nome")))) return setor.getKey();
            }
        }
        if (!id.isEmpty()) return id;
        return slug.isEmpty() ? "nao_informado" : slug;
    }

    public static boolean podeSolicitarRefeicao(DataSnapshot usuario, DataSnapshot config) {
        if (!PacoteEmpresa.permite(usuario, SOLICITACOES_REFEICAO)
                || !booleanValue(usuario.child("ativo")) || booleanValue(usuario.child("excluido"))
                || Boolean.FALSE.equals(config.child("ativo").getValue())) return false;
        DataSnapshot module = individual(usuario, SOLICITACOES_REFEICAO);
        if (module.exists() && !booleanValue(module)) return false;
        DataSnapshot explicit = individual(usuario, SOLICITACOES_REFEICAO_CRIAR);
        if (explicit.exists()) return booleanValue(explicit);
        if (permitido(usuario, SOLICITACOES_REFEICAO_CRIAR,
                stringValue(usuario.child(FirebaseConstants.FIELD_CARGO)))) return true;
        String setorId = setorSolicitante(usuario, config);
        DataSnapshot setor = config.child("setores").child(setorId);
        String setorNome = stringValue(usuario.child(FirebaseConstants.FIELD_SETOR));
        boolean vinculado = setorId.equals(stringValue(usuario.child(FirebaseConstants.FIELD_SETOR_ID)))
                || (!setorNome.isEmpty() && setorNome.equals(stringValue(setor.child("nome"))));
        return vinculado && !Boolean.FALSE.equals(setor.child("ativo").getValue())
                && booleanValue(setor.child("criar"));
    }

    private static DataSnapshot individual(DataSnapshot usuario, String chave) {
        DataSnapshot valor = usuario.child("permissoes").child(chave);
        return valor.exists() ? valor : usuario.child("permissions").child(chave);
    }

    private static String stringValue(DataSnapshot snapshot) {
        Object value = snapshot.getValue();
        return value instanceof String ? ((String) value).trim() : "";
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
