package com.example.visualizadorapp;

import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.visualizadorapp.model.Cargo;
import com.example.visualizadorapp.utils.PermissaoAcesso;
import com.example.visualizadorapp.utils.SessionManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;

public class PerfilActivity extends PainelContaActivity {
    @Override protected int titleResource() {
        return R.string.conta_perfil;
    }

    @Override protected void onProfile(String uid, DataSnapshot profile) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || !sameAccount(uid)) return;
        content.removeAllViews();
        status.setVisibility(View.GONE);
        String role = texto(profile, "cargo");
        boolean admin = ProfileDashboardActivity.dashboardFor(profile) == AdminActivity.class;
        LinearLayout identity = newSection();
        TextView name = label(texto(profile, "nome").isEmpty() ? getString(R.string.conta_perfil) : texto(profile, "nome"), 20);
        name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        name.setPadding(dp(14), dp(14), dp(14), dp(5));
        identity.addView(name);
        addIdentity(identity, user.getEmail());
        addIdentity(identity, admin && role.isEmpty() ? "Administrador" : Cargo.fromString(role).getNome());
        addIdentity(identity, texto(profile, "empresaNome"));
        addIdentity(identity, texto(profile, "unidadeNome"));
        addIdentity(identity, texto(profile, "setor"));
        addIdentity(identity, texto(profile, "plantao"));
        identity.setPadding(0, 0, 0, dp(11));
        attachSection(identity);

        LinearLayout account = newSection();
        action(account, getString(R.string.conta_configuracoes), () -> open(ConfiguracoesActivity.class));
        available(account, profile, role, PermissaoAcesso.NOTIFICACOES, getString(R.string.notificacoes_titulo),
                () -> open(NotificacoesActivity.class));
        section("Minha conta", account);

        String companyId = texto(profile, "empresaId");
        if (admin && !companyId.isEmpty()) addAdminSections(profile, role, companyId);

        LinearLayout session = newSection();
        action(session, getString(R.string.conta_sair), () -> SessionManager.signOutAndOpenLogin(this));
        attachSection(session);
    }

    private void addAdminSections(DataSnapshot profile, String role, String company) {
        String name = texto(profile, "empresaNome");
        AjustesAdministrativos settings = new AjustesAdministrativos(this, company, name.isEmpty() ? company : name);
        LinearLayout admin = newSection();
        available(admin, profile, role, PermissaoAcesso.USUARIOS, "Gerenciar usuários", () -> open(GerenciarUsuariosActivity.class));
        available(admin, profile, role, PermissaoAcesso.CONFIGURACOES, "Gerenciar unidades", settings::mostrarDialogGerenciarUnidades);
        available(admin, profile, role, PermissaoAcesso.CONFIGURACOES, "Referência de plantão", settings::abrirDialogConfigurarPlantao);
        available(admin, profile, role, PermissaoAcesso.CONFIGURACOES, "Código da empresa", settings::abrirDialogCodigoEmpresa);
        available(admin, profile, role, PermissaoAcesso.CONFIGURACOES, "Publicar atualização", settings::abrirDialogPublicarAtualizacao);
        available(admin, profile, role, PermissaoAcesso.RELATORIOS, "Relatórios", () -> open(EstatisticasActivity.class));
        section("Administração", admin);

        LinearLayout operation = newSection();
        available(operation, profile, role, PermissaoAcesso.PLANEJAMENTO_SEMANAL, "Planejamento semanal", () -> open(CardapioSemanalActivity.class));
        available(operation, profile, role, PermissaoAcesso.PRODUCAO, "Gestão de pré-preparo", () -> open(GestaoPreparoActivity.class));
        available(operation, profile, role, PermissaoAcesso.PRODUCAO, "Dashboard de pré-preparo", () -> open(DashboardPreparoActivity.class));
        available(operation, profile, role, PermissaoAcesso.PASSAGEM_TURNO, "Passagem de turno", () -> open(PassagemTurnoActivity.class));
        available(operation, profile, role, PermissaoAcesso.SOLICITACOES_REFEICAO, "Solicitações de refeições", () -> open(SolicitacoesRefeicaoActivity.class));
        available(operation, profile, role, PermissaoAcesso.QUALIDADE, "Comentários dos funcionários", () -> open(ComentariosActivity.class));
        available(operation, profile, role, PermissaoAcesso.CARDAPIOS, "Sugestões de cardápio", () -> open(SugestoesActivity.class));
        section("Funções operacionais", operation);
    }

    private void available(LinearLayout group, DataSnapshot profile, String role, String permission, String title, Runnable run) {
        if (PermissaoAcesso.permitido(profile, permission, role)) action(group, title, run);
    }

    private LinearLayout newSection() {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackgroundResource(R.drawable.manager_card_background);
        return group;
    }

    private void section(String title, LinearLayout group) {
        if (group.getChildCount() == 0) return;
        TextView heading = label(title, 15);
        heading.setTextColor(Color.WHITE);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setAccessibilityHeading(true);
        heading.setPadding(0, dp(8), 0, 0);
        content.addView(heading);
        attachSection(group);
    }

    private void attachSection(LinearLayout group) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(8), 0, dp(9));
        content.addView(group, params);
    }

    private void addIdentity(LinearLayout target, String value) {
        if (value == null || value.isEmpty()) return;
        TextView field = label(value, 14);
        field.setPadding(dp(14), 0, dp(14), dp(4));
        target.addView(field);
    }

    private void action(LinearLayout group, String title, Runnable run) {
        TextView row = label(title, 15);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(48));
        row.setPadding(dp(14), dp(8), dp(14), dp(8));
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        if (ripple.resourceId != 0) row.setBackgroundResource(ripple.resourceId);
        row.setFocusable(true);
        row.setOnClickListener(view -> run.run());
        group.addView(row);
    }

    private TextView label(String text, int size) {
        TextView field = new TextView(this);
        field.setText(text);
        field.setTextSize(size);
        field.setTextColor(Color.rgb(25, 43, 64));
        return field;
    }

    private static String texto(DataSnapshot profile, String key) {
        String value = profile.child(key).getValue(String.class);
        return value == null ? "" : value.trim();
    }
}
