# Segurança do Firebase - MenuGestor

## Estado atual

As regras do Realtime Database agora aplicam isolamento por empresa, conta ativa e
permissões por módulo. A validação automatizada está em
`tests/firebase-rules.test.mjs` e deve ser executada antes de toda publicação.

Principais garantias:

- um usuário não lê nem altera dados de outra empresa;
- contas bloqueadas ou excluídas perdem acesso operacional;
- o próprio usuário não pode promover cargo, unidade ou permissões;
- somente administradores ativos gerenciam usuários da própria empresa;
- auditorias e eventos de notificação são somente acrescentáveis;
- notificações de refeições não aceitam nome, idade, dieta ou outros dados pessoais;
- médicos e copeiros atuam apenas na unidade autorizada e nas transições permitidas;
- aprovação, preparo, entrega e cancelamento registram o UID autenticado;
- códigos de ativação só podem ser criados pelo backend com a claim `platformAdmin`;
- códigos iniciais de empresa/unidade exigem o e-mail do responsável pela ativação.

## Validar localmente

Instale as dependências uma vez:

```powershell
npm.cmd install
```

Execute as regras no emulador isolado:

```powershell
npm.cmd run test:rules
```

Na primeira execução, o `npx` baixa a versão fixa do Firebase CLI usada pelo teste.
O projeto de teste usa o ID fictício `demo-menugestor-rules`; ele não acessa o banco
de produção.

Para confirmar o app Android:

```powershell
.\gradlew.bat --no-daemon :app:testDebugUnitTest
```

## Publicar

1. Faça backup do Realtime Database no console Firebase.
2. Confirme que todos os registros em `/usuarios` possuem `empresaId` e `ativo: true`.
3. Execute os testes do emulador.
4. Publique somente as regras:

```powershell
firebase deploy --only database --project insights-cardapio
```

5. Teste em homologação: login, bloqueio, troca de unidade, estoque, cardápio e o
   fluxo completo de solicitação de refeição.

## Backend obrigatório antes de cobrar clientes

O checkout atual do site é uma simulação. Em produção, o navegador não deve criar
códigos de ativação nem confirmar plano ou pagamento. Uma Cloud Function ou outro
backend confiável deve:

1. receber e validar o webhook assinado do Stripe;
2. criar a contratação e o código via Admin SDK;
3. opcionalmente usar uma conta de serviço ou token com a claim `platformAdmin`;
4. registrar o evento de pagamento de forma imutável e idempotente;
5. enviar ao comprador apenas o código necessário para ativar a empresa.

As novas regras já impedem que o checkout simulado conceda acesso real por conta
própria. Isso é intencional.

## Riscos residuais conhecidos

- A leitura de um código exato em `/codigosAtivacao/$codigo`,
  `/codigosEmpresa/$codigo` e `/codigosUnidades/$codigo` continua pública para manter
  compatibilidade com o cadastro anterior à autenticação. A raiz não pode ser listada,
  mas os códigos devem ser longos, aleatórios, expirar e ser usados uma única vez.
- `/clientes/$uid` ainda é uma área de cadastro do próprio cliente. Nenhum campo desse
  nó deve ser usado como prova de pagamento ou como fonte de autorização.
- A claim `platformAdmin` deve existir somente em identidades do backend. Nunca deve
  ser atribuída a contas usadas no app ou no painel web.

Próxima melhoria recomendada: mover a validação dos códigos para uma callable Cloud
Function e remover completamente a leitura pública desses três nós.
