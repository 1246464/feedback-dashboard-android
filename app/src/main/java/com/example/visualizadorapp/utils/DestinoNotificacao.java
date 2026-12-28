package com.example.visualizadorapp.utils;

import static com.example.visualizadorapp.utils.PermissaoAcesso.permitido;

import android.app.Activity;

import com.example.visualizadorapp.CensoAlimentarActivity;
import com.example.visualizadorapp.GestaoIngredientesActivity;
import com.example.visualizadorapp.ListaReservasActivity;
import com.example.visualizadorapp.PassagemTurnoActivity;
import com.example.visualizadorapp.SolicitacoesRefeicaoActivity;
import com.example.visualizadorapp.CardapioDiaActivity;
import com.example.visualizadorapp.model.Cargo;
import com.google.firebase.database.DataSnapshot;

public final class DestinoNotificacao {
    public static final String EXTRA_TIPO = "menugestor.notificacao.tipo";
    public static final String EXTRA_EVENTO = "menugestor.notificacao.evento";
    public static final String EXTRA_UID = "menugestor.notificacao.uid";
    public static final String EXTRA_EMPRESA = "menugestor.notificacao.empresa";

    private DestinoNotificacao() {}

    public static Class<? extends Activity> resolver(String tipo, String destinatario,
            String empresa, String uidAtual, DataSnapshot perfil) {
        if (tipo == null || uidAtual == null || !uidAtual.equals(destinatario)
                || empresa == null || !empresa.equals(perfil.child("empresaId").getValue(String.class))) {
            return null;
        }
        String cargo = perfil.child("cargo").getValue(String.class);
        if (!permitido(perfil, PermissaoAcesso.NOTIFICACOES, cargo)) return null;

        switch (tipo) {
            case "cardapio":
                return permitido(perfil, PermissaoAcesso.CARDAPIOS, cargo) ? CardapioDiaActivity.class : null;
            case "reserva":
                Cargo cargoReserva = Cargo.fromString(cargo);
                boolean equipe = cargoReserva.isAdmin() || cargoReserva.isCozinha()
                        || "SERVICO".equals(cargoReserva.getCategoria())
                        || "admin".equals(perfil.child("tipo").getValue(String.class));
                boolean permissaoExplicita = perfil.child("permissoes").child(PermissaoAcesso.RESERVAS).exists()
                        || perfil.child("permissions").child(PermissaoAcesso.RESERVAS).exists();
                return equipe && (!permissaoExplicita || permitido(perfil, PermissaoAcesso.RESERVAS, cargo))
                        ? ListaReservasActivity.class : null;
            case "passagem":
                return permitido(perfil, PermissaoAcesso.PASSAGEM_TURNO, cargo) ? PassagemTurnoActivity.class : null;
            case "estoque":
                return permitido(perfil, PermissaoAcesso.ESTOQUE, cargo) ? GestaoIngredientesActivity.class : null;
            case "censo":
                return permitido(perfil, PermissaoAcesso.CENSO_ALIMENTAR_ATENDER, cargo) ? CensoAlimentarActivity.class : null;
            case "refeicao":
                return permitido(perfil, PermissaoAcesso.SOLICITACOES_REFEICAO_APROVAR, cargo)
                        || permitido(perfil, PermissaoAcesso.SOLICITACOES_REFEICAO_ATENDER, cargo)
                        || permitido(perfil, PermissaoAcesso.SOLICITACOES_REFEICAO_GERENCIAR, cargo)
                        ? SolicitacoesRefeicaoActivity.class : null;
            default:
                return null;
        }
    }

}
