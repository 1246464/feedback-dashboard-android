# Etapa 1 — autorização de cadastro, reservas e estoque

Implementada e validada localmente em 22/10/2026. As regras desta entrega ainda não foram publicadas no Firebase. Não houve alteração de dados reais.

## Alterações

- Cadastro comum só aceita `tipo` comum/usuario, cargo `USUARIO_COMUM` e `funcionario=false`. Não permite definir permissões próprias, cargos privilegiados ou campos alternativos de autorização. Mantém os formatos dos dois fluxos Android e o provisionamento de administrador por código de ativação.
- Atualização do próprio perfil mantém os campos alternativos de autorização (`permissions`, `role`, `unitId`, `unitAccess`, `active`, `deleted`) inalterados, além das proteções já existentes. Nome e token de notificação continuam editáveis.
- Reservas verificam o proprietário que já está salvo. Um usuário não pode capturar, cancelar ou excluir a reserva de outra pessoa. O administrador mantém as operações de gestão; a alteração direta do proprietário de uma reserva existente é rejeitada.
- Uma negação explícita de estoque bloqueia gravações de ingredientes e movimentações, mesmo quando o cargo normalmente permite essas ações. A chave `permissoes.estoque` tem precedência sobre a chave antiga `permissions.estoque`.

As mudanças abrangem as regras na raiz e nas cópias da empresa. Administradores da plataforma, identificados por custom claim confiável, mantêm os poderes das regras superiores existentes. Esta entrega não constitui isolamento completo por unidade.

## Validação

Os 12 testes novos foram executados antes da alteração: 7 falharam e 5 passaram, reproduzindo os problemas. Depois da correção:

| Grupo | Resultado |
|---|---|
| Regras existentes | 24 passaram |
| Regressões da etapa 1 | 12 passaram |
| Casos da auditoria | 7 passaram: 4 exigem a correção e 3 ainda reproduzem falhas pendentes |
| Total da execução | 43 passaram, nenhuma falha |

Os testes usam dados fictícios no emulador `127.0.0.1:9105`, projeto `demo-menugestor-rules`. Não foi necessário recompilar Android, pois esta etapa altera somente regras e testes. Não foram realizados testes em aparelhos reais nesta entrega.

O comando `npm run test:rules` passou a incluir as 12 regressões, além dos 24 testes existentes. Os arquivos são executados em sequência para evitar que a limpeza do banco de um arquivo interfira no outro.

Execução completa desta etapa:

```powershell
npx --yes firebase-tools@15.28.1 emulators:exec --only database --project demo-menugestor-rules "node --test --test-concurrency=1 tests/firebase-rules.test.mjs tests/security-stage1.test.mjs tests/audit-permissions-20261021.test.mjs"
```

## Limites e próximas entregas

- A publicação em produção está pendente; antes dela, comparar as regras em uso com o arquivo local para preservar eventuais mudanças externas.
- Perfis privilegiados já existentes não foram revisados nem tiveram privilégios removidos automaticamente.
- Permanecem pendentes: isolamento por unidade, consultas do painel para funcionários autorizados e validação de autoria/destinatários dos eventos de notificação.
- A precedência de negação nos demais módulos e na lista de compras precisa de revisão própria. Esta etapa protege especificamente ingredientes e movimentações de estoque.
- Códigos de cadastro por unidade, espelhamento de usuários/funcionários e demais incompatibilidades do app/painel seguem na auditoria original.

A etapa 2 não foi iniciada, respeitando a solicitação de uma entrega por vez.
