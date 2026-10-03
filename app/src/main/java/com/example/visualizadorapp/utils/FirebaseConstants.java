package com.example.visualizadorapp.utils;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

/**
 * Centraliza todos os caminhos e referências do Firebase Realtime Database.
 * Use este arquivo ao invés de espalhar strings de caminho pelo código.
 */
public final class FirebaseConstants {

    public static final String DATABASE_URL =
            "https://insights-cardapio-default-rtdb.firebaseio.com/";

    // Nós raiz
    public static final String NODE_USUARIOS        = "usuarios";
    public static final String NODE_FUNCIONARIOS    = "funcionarios";
    public static final String NODE_EMPRESAS        = "empresas";
    public static final String NODE_CODIGOS_EMPRESA = "codigosEmpresa";
    public static final String NODE_CODIGOS_UNIDADES = "codigosUnidades";
    public static final String NODE_CODIGOS_ATIVACAO = "codigosAtivacao";
    public static final String NODE_CARDAPIOS       = "cardapios";
    public static final String NODE_CARDAPIOS_TURNO = "cardapios_turno";
    public static final String NODE_AVALIACOES      = "avaliacoes";
    public static final String NODE_ESCOLHAS        = "escolhas";
    public static final String NODE_RESERVAS        = "reservas";
    public static final String NODE_INGREDIENTES    = "ingredientes";
    public static final String NODE_TAREFAS         = "tarefasPreparo";
    public static final String NODE_PASSAGEM_TURNO  = "passagemTurno";
    public static final String NODE_MUDANCAS        = "mudancas_cardapio";
    public static final String NODE_SUGESTOES       = "sugestoes";
    public static final String NODE_COMENTARIOS     = "comentarios";
    public static final String NODE_CONFIGURACOES   = "configuracoes";
    public static final String NODE_LISTA_COMPRAS   = "listaCompras";
    public static final String NODE_MOVIMENTACOES_ESTOQUE = "movimentacoesEstoque";
    public static final String NODE_PLANEJAMENTO_DESPERDICIO = "planejamentoDesperdicio";
    public static final String NODE_AUDITORIA_USUARIOS = "auditoriaUsuarios";
    public static final String NODE_SOLICITACOES_EXCLUSAO = "solicitacoesExclusao";
    public static final String NODE_SOLICITACOES_REFEICAO_EMPRESAS = "solicitacoesRefeicaoEmpresas";
    public static final String NODE_NOTIFICACOES_SOLICITACOES_REFEICAO = "notificacoesSolicitacoesRefeicao";
    public static final String NODE_CENSOS_ALIMENTARES_EMPRESAS = "censosAlimentaresEmpresas";
    public static final String NODE_FICHAS_TECNICAS = "fichasTecnicas";
    public static final String NODE_DESPERDICIOS = "desperdicios";
    public static final String NODE_DADOS_QUALIDADE_EMPRESAS = "dadosQualidadeEmpresas";
    public static final String NODE_AUDITORIAS_QUALIDADE = "auditorias";

    // Campos comuns de usuário
    public static final String FIELD_NOME      = "nome";
    public static final String FIELD_EMAIL     = "email";
    public static final String FIELD_CARGO     = "cargo";
    public static final String FIELD_TURNO     = "turno";
    public static final String FIELD_HORARIO   = "horario";
    public static final String FIELD_PLANTAO   = "plantao";
    public static final String FIELD_SETOR     = "setor";
    public static final String FIELD_SETOR_ID  = "setorId";
    public static final String FIELD_EMPRESA_ID = "empresaId";
    public static final String FIELD_EMPRESA_NOME = "empresaNome";
    public static final String FIELD_CODIGO_CADASTRO = "codigoCadastro";
    public static final String FIELD_UNIDADE_ID = "unidadeId";
    public static final String FIELD_UNIDADE_CODIGO = "unidadeCodigo";
    public static final String FIELD_UNIDADE_NOME = "unidadeNome";
    public static final String FIELD_PLANO = "plano";
    public static final String FIELD_VALOR_PLANO = "valorPlano";
    public static final String FIELD_TIPO      = "tipo";
    public static final String FIELD_FCM_TOKEN = "fcmToken";
    public static final String FIELD_ATIVO     = "ativo";

    // Campos comuns de cardápio
    public static final String FIELD_PRATO_PRINCIPAL = "pratoPrincipal";
    public static final String FIELD_GUARNICAO       = "guarnicao";
    public static final String FIELD_SOBREMESA       = "sobremesa";
    public static final String FIELD_SALADA          = "salada";
    public static final String FIELD_SUCO            = "suco";

    // Subturnos do cardápio
    public static final String TURNO_TARDE  = "tarde";
    public static final String TURNO_NOITE  = "noite";
    public static final String TURNO_MANHA  = "manha";

    private FirebaseConstants() {}

    /** Retorna a instância do FirebaseDatabase usando a URL canônica do projeto. */
    public static FirebaseDatabase getDatabase() {
        return FirebaseDatabase.getInstance(DATABASE_URL);
    }

    /** Atalho para obter uma referência a um nó raiz. */
    public static DatabaseReference getRef(String node) {
        return getDatabase().getReference(node);
    }

    /** Referência ao nó /usuarios */
    public static DatabaseReference usuariosRef() {
        return getRef(NODE_USUARIOS);
    }

    /** Referência ao nó /empresas */
    public static DatabaseReference empresasRef() {
        return getRef(NODE_EMPRESAS);
    }

    /** Referência ao nó /cardapios */
    public static DatabaseReference cardapiosRef() {
        return getRef(NODE_CARDAPIOS);
    }

    /** Referência ao nó /avaliacoes */
    public static DatabaseReference avaliacoesRef() {
        return getRef(NODE_AVALIACOES);
    }

    /** Referência ao nó /escolhas */
    public static DatabaseReference escolhasRef() {
        return getRef(NODE_ESCOLHAS);
    }

    /** Referência ao nó /ingredientes */
    public static DatabaseReference ingredientesRef() {
        return getRef(NODE_INGREDIENTES);
    }

    /** Referência ao nó /sugestoes */
    public static DatabaseReference sugestoesRef() {
        return getRef(NODE_SUGESTOES);
    }
}
