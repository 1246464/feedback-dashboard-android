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

## Contas gerenciadas

O Android e o painel usam as Cloud Functions autenticadas `createManagedAccount` e
`deleteManagedAccount` na região `us-central1`. As funções verificam o perfil
ativo e o acesso ao módulo de usuários no servidor.

- A criação recebe um identificador de operação, nome, e-mail, senha, cargo e
  unidade. A conta fica desativada enquanto os perfis são gravados. Em caso de
  falha transitória, repita o envio no mesmo formulário para usar o mesmo
  identificador de operação.
- A exclusão revoga o acesso, remove os perfis com dados pessoais, revoga as
  sessões e exclui a identidade do Firebase Auth. Se uma etapa falhar após o
  bloqueio, a fila privada mantém o trabalho para nova tentativa. O registro
  mínimo de exclusão e os históricos operacionais têm retenção independente.
- Pedidos antigos em `PENDENTE_ADMIN_SDK` podem ser revisados e confirmados de
  novo pelo gestor no painel. O processador automático consome somente trabalhos
  criados pelo novo serviço autorizado.

O onboarding comercial e a sincronização de planilhas continuam usando os
endpoints HTTP externos documentados acima.

## Notificações Android

As funções observam as gravações de reservas, cardápios publicados, passagens
de turno, estoque e solicitações de refeição no Realtime Database. O servidor
seleciona aparelhos pelas permissões, empresa, unidade e, quando aplicável,
pelo turno, plantão ou destinatário atual. Os avisos FCM usam mensagens de
dados, com texto genérico e sem dados pessoais da operação. O Android valida
a sessão e as preferências locais antes de exibir o aviso.

O registro de aparelhos e os comprovantes de entrega ficam em nós privados,
com acesso exclusivo do Admin SDK. Os registros existentes de tópicos devem
ser desativados no envio externo após a migração para o novo aplicativo. O
processador envia avisos de eventos novos, contados a partir da implantação.

## Homologação

Instale as dependências com `npm --prefix functions ci` e execute os testes com
`npm --prefix functions test`. Implante as regras e as Cloud Functions no projeto
de homologação antes de distribuir o Android e o painel atualizados. A
conta de serviço das funções precisa de acesso ao Authentication, ao Realtime
Database e ao Cloud Messaging do mesmo projeto. Valide o provisionamento e a
exclusão com contas de teste, e o push em dois aparelhos de unidades diferentes.

## Requisitos de seguranca

- Validar Firebase ID Token em toda rota administrativa.
- Obter `empresaId` e permissoes do perfil autenticado; nunca confiar apenas no corpo da requisicao.
- Usar idempotencia para cobranca, onboarding, notificacoes e exclusoes.
- Manter segredos em variaveis do servidor, nunca em JavaScript, APK ou Realtime Database.
- Registrar auditoria com ator, empresa, horario, resultado e identificador da requisicao.
