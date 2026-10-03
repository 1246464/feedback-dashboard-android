# Plano - Solicitações de refeições extras

## Objetivo

Substituir a ficha em papel usada por recepção, maternidade e outros setores por um fluxo rastreável de solicitação, aprovação clínica, preparo e serviço. A função deve ser habilitada por empresa, unidade, setor, cargo e usuário.

## Fluxo funcional

1. Um usuário de setor autorizado informa beneficiário, idade, sala/leito, refeição, dieta, acompanhante e observação.
2. Quando a empresa exige aprovação clínica, a solicitação entra como `PENDENTE_APROVACAO`.
3. Médico ou usuário com permissão clínica aprova ou recusa.
4. Copeira do plantão recebe a demanda aprovada, inicia o preparo e registra como servida ou cancelada.
5. A quantidade aprovada entra na previsão de produção e nos cálculos por destino/per capita.
6. Gestores acompanham histórico, indicadores, auditoria e relatórios por unidade.

## Status

- `PENDENTE_APROVACAO`: aguardando validação clínica.
- `APROVADA`: liberada e somada à demanda de produção.
- `RECUSADA`: não autorizada clinicamente.
- `EM_PREPARO`: assumida pela equipe operacional.
- `SERVIDA`: entrega concluída.
- `CANCELADA`: atendimento interrompido com rastreabilidade.

## Permissões

- `solicitacoesRefeicaoCriar`: abre solicitações.
- `solicitacoesRefeicaoAprovar`: aprova ou recusa dietas.
- `solicitacoesRefeicaoAtender`: inicia preparo, serve ou cancela.
- `solicitacoesRefeicaoGerenciar`: acompanha a operação e configura setores.

Uma permissão individual explícita prevalece sobre o padrão do cargo. A habilitação do setor permite criação somente para usuários vinculados àquele setor.

## Estrutura Firebase

- `empresas/{empresaId}/configuracoes/solicitacoesRefeicao`: ativação, aprovação clínica, dietas e setores autorizados.
- `solicitacoesRefeicaoEmpresas/{empresaId}/{solicitacaoId}`: dados restritos da solicitação e histórico.
- `notificacoesSolicitacoesRefeicao/{empresaId}/{eventoId}`: fila genérica para notificações, sem nome, idade, dieta, leito ou observação.

As solicitações ficam fora do nó geral da empresa para não herdarem leituras amplas. Alterações no setor do próprio usuário são bloqueadas pelas regras.

## Etapas

- [x] Modelo, status, permissões e configuração por setor.
- [x] Dashboard web com fila, filtros, detalhes, criação e configuração.
- [x] App com abertura, aprovação e atendimento por plantão.
- [x] Integração da demanda aprovada com destinos e per capita.
- [x] Relatório específico por unidade e status.
- [x] Fila de eventos genéricos preparada para processamento por backend/FCM.
- [ ] Publicar as novas regras no Firebase do ambiente de produção.
- [ ] Implantar função backend que consome a fila e envia push em segundo plano.
- [ ] Executar piloto em uma unidade com maternidade, médico e copeira reais.

## Critérios do piloto

- Usuário de setor não autorizado não vê nem cria a solicitação.
- Gestor sem permissão de aprovação ou atendimento não altera essas etapas.
- Solicitante não consegue trocar o próprio setor para obter acesso.
- Copeira vê somente a unidade e o plantão aplicáveis.
- Nenhuma notificação expõe dado pessoal ou clínico.
- Solicitação aprovada aumenta a previsão; recusada ou cancelada não aumenta.
- Toda mudança de status registra responsável e horário.
- Relatório filtra por unidade, período, status e campos escolhidos.
