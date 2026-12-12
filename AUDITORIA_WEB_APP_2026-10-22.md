# Auditoria MenuGestor — painel web, Android, permissões e notificações

Concluída em 22/10/2026. Código e testes examinados em 21–22/10/2026.

Atualização de 22/10/2026: a primeira etapa de correções foi implementada e testada localmente; veja [Etapa 1 — segurança](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/ETAPA_1_SEGURANCA.md). Ela restringe privilégios no cadastro e no perfil próprio, protege o proprietário das reservas e aplica a negação explícita às gravações de ingredientes/movimentações. Ainda não foi publicada. O texto abaixo registra os resultados anteriores às correções; quatro reproduções de regras foram convertidas em regressões que exigem o comportamento seguro, e três continuam demonstrando problemas pendentes.

## Conclusão

Há falhas confirmadas de autorização, compatibilidade entre app e painel e seleção de destinatários. O sistema possui automações úteis, mas ainda não oferece uma cadeia confiável e uniforme de “alteração → destinatário autorizado → entrega → confirmação”.

A prioridade é corrigir permissões e integridade dos dados antes de ampliar o envio de notificações. Um motor de avisos mais eficiente amplificaria os erros atuais de público e de escopo.

## Escopo e limites

A análise cobriu o código do painel publicado a partir de site-menugestor, as regras locais do Realtime Database, os fluxos Android de usuários, cardápios, estoque, refeições extras, censo e notificações, os repositórios relevantes de sincronização e as suítes automatizadas disponíveis.

Foram usados apenas dados fictícios no emulador para reproduzir os problemas de segurança. Nenhuma regra ou correção foi publicada nesta auditoria. Não foi verificado se as regras atualmente implantadas em produção são idênticas ao arquivo local. Não houve teste de entrega FCM entre aparelhos físicos, nem inspeção de um eventual serviço externo fora deste repositório. As falhas de regras descritas abaixo foram confirmadas no arquivo local, não demonstradas contra usuários reais.

## Validação executada

| Verificação | Resultado |
|---|---|
| Testes existentes do painel, sincronização, planejamento e censo | 32 passaram |
| Testes existentes de regras no emulador | 24 passaram |
| Testes unitários Android, reexecutados com recompilação | 226 passaram; BUILD SUCCESSFUL |
| Novas reproduções de permissões no emulador | 7 casos confirmados |
| Novas reproduções das funções reais do painel | 4 casos confirmados |

Os 11 testes de auditoria afirmam o comportamento defeituoso atual para documentar sua reprodução. “Passaram” significa que o problema foi reproduzido; não significa que a segurança passou nesses casos. Após as correções, essas reproduções deverão ser substituídas por testes que exijam o comportamento seguro.

As primeiras tentativas de Gradle tiveram problemas de acesso ao SDK e de geração do relatório local. A execução final, com acesso ao SDK e recompilação, concluiu sem falhas nos testes.

Arquivos de reprodução:
- [Regras e permissões — sete casos](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/tests/audit-permissions-20261021.test.mjs)
- [Painel e integração — quatro casos](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/tests/audit-web-app-20261021.test.cjs)

## Falhas por prioridade

### 1. Crítica: cadastro comum pode atribuir privilégios indevidos — reproduzida

A regra de cadastro verifica que cargo não seja GERENTE, mas aceita Gerente. Outras regras tratam Gerente como gestor. Com um código de cadastro de empresa válido, um perfil novo com esse cargo e funcionario=false conseguiu ler a empresa inteira no emulador.

O mesmo cadastro aceita permissoes.estoque=true sem uma lista restrita de permissões iniciais; esse perfil conseguiu gravar estoque. Não é necessário que a tela normal ofereça essas opções: a regra precisa rejeitar a gravação de um cliente modificado.

Correção: definir no servidor/regras um conjunto exato de campos e valores permitidos para o cadastro comum. Cargo, privilégios, empresa e unidade devem vir de convite validado ou administrador autorizado. Normalizar a identidade do cargo em um único enum.

Evidência: [Cadastro e autorização](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/database.rules.json:47). Reproduções 1 e 2 de regras.

### 2. Alta: uma reserva pode ser sobrescrita por outro usuário — reproduzida

A regra verifica o userId do novo conteúdo, sem exigir que o dono anterior também seja o usuário autenticado. Um usuário comum conseguiu substituir a reserva de outro da mesma empresa colocando seu próprio UID.

Correção: separar criação de alteração, tornar o proprietário imutável e permitir alterações somente ao proprietário anterior ou à equipe explicitamente autorizada.

Evidência: [Regras de reservas](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/database.rules.json:118). Reprodução 6 de regras.

### 3. Alta: permissão desmarcada não é revogação consistente — reproduzida

Um Estoquista com estoque=false continuou conseguindo alterar estoque pelo cargo. No Android, PermissaoAcesso retorna a permissão explícita antes do padrão do cargo; as regras usam cargo OU permissão. A interface pode esconder a ação, mas o banco ainda permite executá-la.

Correção: distinguir ausência de permissão de proibição explícita e aplicar a mesma precedência no app, no painel e nas regras. Separar leitura, edição, aprovação e recebimento de avisos.

Evidência: [Regra de estoque](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/database.rules.json:127) e [Resolução no Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/utils/PermissaoAcesso.java:34). Reprodução 3 de regras.

### 4. Alta: isolamento por unidade incompleto em módulos operacionais — reproduzida

Um usuário comum leu estoque da unidade u2, estando vinculado à u1. O estoquista também alterou dados de u2. As regras desses nós verificam a empresa, mas não o escopo de unidade do registro. O teste de acesso a outra empresa permaneceu bloqueado.

Correção: definir quais dados são compartilhados na empresa e quais pertencem a unidades; aplicar o escopo no banco e nas consultas. Um filtro visual não substitui autorização. Solicitações e censo já possuem verificações de unidade em partes relevantes; o restante precisa seguir um contrato uniforme.

Evidência: [Regras operacionais](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/database.rules.json:127). Reproduções 3 e 5 de regras.

### 5. Alta: cargos mudam ao carregar e salvar pelo painel — reproduzida

normalizeRole transforma Copeira e Médico em Usuário comum e Líder de Cozinha em Cozinheiro. normalizeUserRecord usa esse resultado sempre que ele é uma string não vazia. Copeiras e médicos passam a funcionario=false no objeto do painel; saveUserToFirebase pode persistir essa reclassificação quando o gestor salva o registro.

Correção: preservar o cargo canônico, mapear todos os valores do enum Android e os perfis médicos e separar rótulo de apresentação de identificação de autorização. Não inferir privilégios por trechos de texto.

Evidência: [Normalização](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:5064), [Carga e gravação do perfil](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:653). Reprodução 1 do painel.

### 6. Alta: turno e plantão produzem destinatários incorretos — reproduzida

normalizeHorario interpreta 06:00-18:00 como noturno por procurar “18” antes de reconhecer o formato diurno. normalizePlantao interpreta Plantão B como A porque encontra a letra A na palavra PLANTÃO.

Há ainda divergência de escala: o painel usa a paridade do dia da semana; o cálculo dinâmico do app usa data e plantão de referência. A regra semanal do painel não representa uma alternância contínua de 12x36.

Correção: comparar formatos completos, normalizar somente o identificador do plantão e compartilhar a escala de referência. Incluir virada de semana, mês e jornada noturna nos testes.

Evidência: [Turno, plantão e alcance](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:1792) e [Escala Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/utils/FiltroVisibilidadeCardapio.java:24). Reprodução 2 do painel confirma os dois erros de normalização.

### 7. Alta: cardápios de unidades diferentes se sobrescrevem — reproduzida

saveMenuPlan e publishMenu gravam por empresa/data/turno. A unidade existe como campo no conteúdo, mas não na chave. Dois cardápios de unidades diferentes, na mesma data e turno, atingem o mesmo endereço; o segundo substitui o primeiro.

Correção: migrar a chave para incluir unidade e adaptar os leitores Android e web juntos. Preservar compatibilidade durante a migração.

Evidência: [Salvar cardápio](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:6159) e [Leitor Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/viewmodel/MainActivityViewModel.java:99). Reprodução 4 do painel executa a função real e confirma a colisão.

### 8. Alta: edição Android substitui metadados do cardápio web — inspeção do código

O painel grava unidade, status, ficha técnica, alergênicos e campos de pacientes. O editor semanal Android usa setValue com apenas cinco campos alimentares, substituindo o nó completo. Uma edição nesse fluxo remove os outros campos existentes.

Além disso, a tela principal Android lê o cardápio do dia sem verificar o status Rascunho/Aprovado. Salvar um rascunho web no nó compartilhado não garante que ele fique oculto do app.

Correção: contrato único de cardápio, atualização parcial controlada e separação entre rascunho e versão publicada. Aplicar a regra de publicação também na leitura autorizada.

Evidência: [Editor semanal Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/CardapioSemanalActivity.java:228), [Payload web](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:6085) e [Leitura Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/viewmodel/MainActivityViewModel.java:99).

### 9. Alta: ingrediente criado na web pode ser duplicado ao editar no app — inspeção do código

A web cria chaves como produto_<timestamp>. O Android converte chaves não numéricas em um hash inteiro para o ID local, mas a atualização usa esse número como nova chave Firebase. A chave original não é preservada. A edição pode criar outro registro; a exclusão pode atingir somente a chave numérica.

Correção: guardar firebaseKey separadamente do ID Room e usá-la em atualização/exclusão. Revisar duplicados antes de qualquer limpeza.

Evidência: [Criação web](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:916), [Conversão do ID Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/repository/IngredienteRepository.java:80) e [Gravação pelo ID local](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/repository/IngredienteRepository.java:159).

### 10. Alta: fila de avisos de cardápio aceita conteúdo arbitrário e exclusão — reproduzida

A permissão cardapios, descrita na interface como consulta, concede escrita em todo o nó notifications. Um perfil com essa permissão criou evento com ator e tópico de outra empresa e apagou um evento anterior no emulador. Não foi enviado push: o teste demonstra a aceitação da fila.

Correção: o cliente não deve decidir destinatários privilegiados. O servidor deve derivá-los do evento validado, verificar ator e empresa, gerar eventos imutáveis e usar idempotência. A fila de refeições extras possui restrições mais fortes, inclusive exclusão de dados pessoais do payload.

Evidência: [Fila de notificações](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/database.rules.json:186). Reprodução 7 de regras.

### 11. Alta: aviso enfileirado não comprova envio para outros aparelhos — lacuna de implementação

O painel cria notifications/cardapioWeb com status pendente_envio. O app cria notifications/mudancas sem o mesmo status ou contrato. Refeições extras usam outra raiz e processada=false. Não foi encontrado processador FCM nesse repositório; config.js mantém backendUrl vazio e CONTRATO_BACKEND descreve o processador como necessário. Isso não exclui a existência de infraestrutura externa não examinada.

NotificationHelper cria avisos no aparelho que executa o código. Por exemplo, a passagem de turno mostra notificação local ao remetente; isso não comprova recebimento pelo destinatário. Também não foi encontrado receptor web FCM/service worker no site analisado.

Correção: unificar eventos e implementar ou verificar o processador confiável. Exibir estados distintos: salvo, aguardando envio, enviado ao provedor, recebido/aberto quando houver confirmação e falhou. Não declarar entrega apenas porque o banco aceitou o evento.

Evidência: [Publicação web](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:6113), [Evento Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/AdminActivity.java:675), [Aviso local](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/PassagemTurnoActivity.java:378) e [Contrato do backend](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/CONTRATO_BACKEND.md).

### 12. Alta: receber notificações não é condicionado à autorização completa — parte reproduzida

O alcance web não verifica permissions.notificacoes: um funcionário com essa opção false permaneceu na lista de destinatários no teste. Os filtros de navegação por cargo/unidade também alteram a lista calculada, misturando consulta da tela com decisão de envio.

No Android, as inscrições são configuradas no redirecionamento de login, sem consultar a preferência de notificações. O receptor lê targetTurno e targetCargo, mas não os aplica; verifica apenas a existência de usuário autenticado. Não revalida empresa, unidade, conta ativa ou permissão antes de exibir o conteúdo recebido.

Correção: resolver o público no servidor por interseção de critérios e revalidar autorização atual; o app deve conferir o contexto antes de mostrar/abrir detalhes. Tópicos amplos não devem funcionar como autorização para conteúdo interno. A documentação recomenda tópicos para informações públicas e tokens para públicos menores e mais controlados: [FCM — tópicos](https://firebase.google.com/docs/cloud-messaging/topic-messaging).

Evidência: [Alcance web](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:1842), [Inscrições Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/RedirecionadorActivity.java:184) e [Receptor Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/service/MyFirebaseMessagingService.java:29). Reprodução 3 do painel.

### 13. Média: inscrições e tokens não acompanham bem mudanças de acesso — inspeção

FcmSubscriptionManager salva a lista desejada antes de confirmar subscribe/unsubscribe; uma falha pode deixar o cache local dizendo que a operação terminou e impedir uma tentativa posterior. SessionManager limpa tópicos e encerra a sessão, mas não remove o token do perfil anterior nem limpa explicitamente as notificações exibidas. Um token único por usuário também não representa bem múltiplos aparelhos.

Correção: associar tokens a instalações e sessões, confirmar alterações de inscrição antes de persistir sucesso, remover associações no logout e revalidar permissões no envio. Tratar retries e tokens inválidos.

Evidência: [Gerenciamento de tópicos](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/utils/FcmSubscriptionManager.java:19) e [Logout](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/utils/SessionManager.java:11). Mensagens FCM com notification podem ser exibidas pelo sistema em segundo plano sem passar pelo mesmo fluxo de onMessageReceived: [comportamento oficial no Android](https://firebase.google.com/docs/cloud-messaging/android/receive-messages).

### 14. Média: aprovação de refeição pode não gerar o aviso local esperado — inspeção

A tela de solicitações alerta quando surge um ID ainda não conhecido com status APROVADA/EM_PREPARO. Se a solicitação já estava na lista como PENDENTE_APROVACAO, a aprovação muda o status do mesmo ID e não atende essa condição.

publishGenericEvent usa unidade, setor e plantão do operador logado; um gestor que atua sobre outra unidade pode produzir um evento com o escopo do operador, e não da solicitação. A implementação web usa os campos da solicitação nessa etapa.

Correção: detectar transições por ID e versão; gerar o evento a partir do registro salvo. Encaminhar aprovação à equipe da unidade e jornada do atendimento, não à do aprovador.

Evidência: [Detecção da mudança](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/SolicitacoesRefeicaoActivity.java:183) e [Escopo do evento Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/SolicitacoesRefeicaoActivity.java:446).

### 15. Média: persistência e avisos podem divergir — inspeção

publishMenu enfileira o aviso antes de gravar o cardápio; uma falha posterior pode deixar aviso sem publicação concluída. Solicitações gravam estado, histórico e evento em operações separadas. approveOrder mostra sucesso sem aguardar o resultado da escrita. O editor semanal Android mostra “dias processados” após um temporizador, sem confirmar cada gravação.

O ajuste de estoque lê o saldo local e grava um valor absoluto: operações simultâneas de dois dispositivos podem perder uma movimentação.

Correção: operações atômicas para estado e evento, transação para saldo, erros visíveis e idempotência. A confirmação deve refletir o resultado persistido.

Evidência: [Publicação](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:6113), [Aprovação de pedido](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:6072), [Movimento de estoque](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:6412) e [Confirmação semanal Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/CardapioSemanalActivity.java:234).

### 16. Média: preferências e automações não têm paridade entre plataformas — inspeção

No painel, estoqueCritico, entregaAtrasada, avaliacaoRecebida, auditoriaPendente, faturaVencendo e resumoDiarioEmail aparecem na configuração, mas não foi localizado consumidor dessas opções que faça o envio. Indicadores visuais existentes não equivalem a notificações entregues.

O fluxo Admin Android gera tarefas e passagem de turno após mudanças de cardápio; a publicação web não executa a mesma automação. Há ainda repositórios com cancelamento silencioso; CardapioRepository insere dados recebidos, mas não remove do cache os registros ausentes no snapshot.

Correção: centralizar as consequências de uma alteração no backend, independentemente de sua origem. Definir tratamento explícito de exclusão, perda de acesso e erro de sincronização.

Evidência: [Preferências](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/site-menugestor/dashboard.js:4806), [Automação Android](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/AdminActivity.java:620) e [Sincronização do cache](C:/Users/Maicon/AndroidStudioProjects/VisualizadorApp.worktrees/agents-firebase-dashboard-analysis-fix/app/src/main/java/com/example/visualizadorapp/repository/CardapioRepository.java:143).

## O que já funciona e merece ser preservado

- O painel acompanha alterações Firebase sem recarregar a página e preserva formulários em edição nos casos testados.
- As regras testadas bloqueiam acesso operacional de contas inativas e acesso entre empresas nos cenários convencionais.
- Solicitações de refeições possuem controle de várias transições, identificação do ator e testes contra aprovação por outra unidade.
- O censo tem testes de escopo por unidade e proteção de campos do paciente para a copeira.
- A fila específica de refeições rejeita campos pessoais adicionais e alteração posterior nos casos cobertos.
- Planejamento e compras consideram unidades, validade, entregas e dados ausentes nos testes existentes.

O painel web atual exige leitura da raiz da empresa, liberada para administrador/gerente. Uma técnica com permissões operacionais não consegue carregar essa raiz. Isso confirma que o painel atual é administrativo; se a intenção for permitir uso web por funcionários, serão necessárias consultas e telas por perfil, sem ampliar a leitura da raiz para todos.

## Matriz recomendada: quem pode agir e quem recebe

Esta é uma proposta de regra de negócio para implementação; não descreve uma garantia do código atual. Autorizações explícitas, empresa, unidade e conta ativa devem ser verificadas em todas as linhas.

| Evento | Quem pode realizar a ação | Quem deve receber | Contexto necessário |
|---|---|---|---|
| Alterar/publicar cardápio | Gerente ou responsável designado com permissão específica de edição/publicação | Equipe afetada; comensais elegíveis quando a versão publicada mudar | Unidade, refeição, data e escala; rascunho não gera aviso geral |
| Estoque baixo/faltante/vencido | Estoque autorizado registra; sistema calcula o alerta | Estoquista e responsável da cozinha; gerente se houver impacto ou ausência de resposta | Unidade e produto; agrupar alertas repetidos |
| Compra criada/aprovada | Solicitante autorizado cria; aprovador autorizado decide | Solicitante, compras e estoque afetado | Alçada de aprovação e unidade |
| Entrega atrasada/parcial | Recebimento autorizado registra; sistema detecta prazo | Compras/estoque; produção quando afetar a refeição | Pedido, unidade, prazo e demanda |
| Passagem de turno | Equipe autorizada registra pendência | Responsável ou equipe do próximo turno | Unidade, escala real, tarefa e prazo |
| Refeição extra pendente | Setor habilitado cria | Profissional autorizado a aprovar | Mesma unidade; aviso genérico sem dados clínicos |
| Refeição extra aprovada | Aprovador autorizado decide | Copeiragem/produção responsáveis e solicitante | Unidade e plantão da solicitação |
| Refeição servida/cancelada/recusada | Equipe autorizada em cada transição | Solicitante e responsáveis afetados | Sem aviso geral para toda a empresa |
| Censo alterado | Integração autenticada ou gestor autorizado | Copeiragem/produção afetadas | Somente mudanças relevantes da unidade/refeição |
| Serviço de censo registrado | Equipe autorizada da unidade/jornada | Painel responsável; consolidado quando suficiente | Preservar identificação de quem registrou |
| Cargo, unidade ou acesso alterado | Administrador autorizado | Usuário afetado e responsável administrativo | Recalcular permissões, revogar acessos e inscrições antigas |
| Financeiro/qualidade | Perfil explicitamente autorizado | Responsável daquele módulo | Evitar exposição para equipes sem acesso |

Gerente não deve receber automaticamente toda notificação individual. Deve receber exceções relevantes, consolidados e escalonamentos. Permissão para consultar também não deve conceder edição, aprovação ou disparo de avisos.

## Como tornar as notificações inteligentes e verificáveis

1. Registrar um evento somente após a alteração efetiva ser persistida, com ID, versão, empresa, unidade, ator e referência do registro.
2. Comparar o antes e o depois: uma mudança só de formatação não deve gerar o mesmo alerta de troca de prato, cancelamento ou perda de acesso.
3. Resolver destinatários no servidor: conta ativa, mesma empresa, unidade autorizada, ação/módulo permitido, escala e preferência. Aplicar interseção; não somar separadamente públicos de unidade e turno.
4. Definir prioridade por impacto e proximidade do atendimento. Exemplos: mudança futura vai para resumo; falta que impede a refeição atual requer aviso imediato.
5. Deduplicar por evento/versão/destinatário e agrupar alterações sucessivas. Não duplicar se o mesmo usuário pertence a vários grupos.
6. Manter central de avisos por usuário, com não lidos e referência ao registro. Push deve ser um canal complementar; leitura da notificação revalida acesso.
7. Separar enviado ao FCM de entregue/aberto/ação concluída. Guardar falhas, tentativas e motivo da seleção do destinatário.
8. Escalonar pendências relevantes após prazo configurado, apenas para responsáveis autorizados. Contar prazo no contexto da operação.
9. Remover dados pessoais do texto de push e buscar detalhes no app autenticado.
10. Usar o mesmo fluxo para alterações originadas no painel, Android e integrações.

Essas decisões podem ser feitas com regras determinísticas. Não é necessário introduzir IA generativa para resolver autorização, escala, duplicidade ou prioridade operacional.

## Ordem sugerida de correção

1. Cadastro e privilégios, propriedade das reservas, precedência de proibições e escopo por unidade.
2. Contrato comum de cargo, turno, plantão, IDs de estoque e cardápios por unidade.
3. Publicação/rascunho, gravações atômicas, concorrência de estoque e confirmação de sucesso.
4. Processador de eventos, tokens por instalação, destinatários calculados no servidor e central de avisos.
5. Deduplicação, prioridade, consolidados, escalonamento e métricas.
6. Teste integrado com dois usuários e dois aparelhos, app aberto/fechado, troca de unidade, bloqueio, offline e reconexão.

Critério de conclusão: cada cenário deve provar quem conseguiu agir, quais dados foram persistidos, quem recebeu, quem não recebeu e como o sistema se recuperou de uma falha.

Referência técnica para interpretação das regras: permissões de leitura/escrita concedidas em nós pais se propagam aos descendentes; restrições em filhos não retiram esse acesso. [Firebase — regras do Realtime Database](https://firebase.google.com/docs/database/security).

