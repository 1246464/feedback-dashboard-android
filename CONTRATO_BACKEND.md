# Contrato do backend do MenuGestor

O aplicativo e o painel podem operar com Firebase Realtime Database, mas as tarefas privilegiadas abaixo devem ser executadas em um servidor autenticado com Firebase Admin SDK. Elas não devem ser implementadas no navegador nem conter credenciais administrativas no APK.

## Configuracao do painel

Defina `backendUrl` em `site-menugestor/config.js` com HTTPS e sem barra no final.

```js
window.MENUGESTOR_CONFIG = Object.freeze({
  backendUrl: "https://api.seudominio.com.br"
});
```

## `POST /api/onboarding`

Cria a cobranca, a conta administrativa no Firebase Auth, a empresa, a unidade matriz e o codigo de ativacao em uma operacao compensavel. Se qualquer etapa falhar, deve cancelar a cobranca e remover a conta incompleta.

Entrada: plano, valorPlano, empresaNome, documento, cidade, nomeResponsavel, emailResponsavel, telefoneResponsavel, senhaResponsavel e pagamento.

Saida minima:

```json
{
  "empresaId": "empresa_123",
  "unidadeId": "matriz",
  "activationCode": "MG-EMPR-123456"
}
```

## `POST /api/integrations/census/sync`

Valida o token Firebase no cabecalho `Authorization: Bearer <token>`, confirma que o usuario administra a empresa informada, le as planilhas configuradas e reconcilia o censo da data sem apagar atendimentos ja registrados.

Entrada: `empresaId` e `data` no formato `AAAA-MM-DD`. Saida: `{ "registros": 42 }`.

## Processador de notificacoes

Um processo confiavel deve observar eventos com `status: "pendente_envio"`, enviar FCM para os topicos e destinatarios permitidos e gravar `status`, `processadoEm` e erro de ultima tentativa. O navegador apenas enfileira eventos; ele nao possui credencial para enviar FCM.

## Exclusao de contas

O servidor deve processar `empresas/{empresaId}/solicitacoesExclusao/{uid}`, validar a autorizacao do solicitante, excluir a conta pelo Firebase Admin Auth e finalizar ou anonimizar os dados conforme a politica de retencao. Ate isso ocorrer, o painel revoga o acesso e mostra a exclusao como pendente.

## Requisitos de seguranca

- Validar Firebase ID Token em toda rota administrativa.
- Obter `empresaId` e permissoes do perfil autenticado; nunca confiar apenas no corpo da requisicao.
- Usar idempotencia para cobranca, onboarding, notificacoes e exclusoes.
- Manter segredos em variaveis do servidor, nunca em JavaScript, APK ou Realtime Database.
- Registrar auditoria com ator, empresa, horario, resultado e identificador da requisicao.
