# Plano completo do sistema web MenuGestor

Este documento consolida a análise do sistema web atual, das informações enviadas por fotos das planilhas operacionais e do funcionamento já existente no app Android. A ideia é transformar o MenuGestor em um serviço completo para empresas de alimentação, com site comercial, contratação, painel administrativo web, integração com Firebase e sincronização com o app.

## 1. Objetivo do produto

O MenuGestor deve funcionar como uma central de gestão para empresas que trabalham com cardápios, produção de refeições, estoque, compras, entregas, notas fiscais, unidades e usuários.

O fluxo comercial desejado é:

1. Cliente acessa o site.
2. Conhece o produto na tela inicial.
3. Cria uma conta ou faz login.
4. Escolhe um pacote.
5. Realiza o pagamento.
6. Recebe um código de ativação.
7. Usa esse código no app para criar a empresa.
8. A empresa, unidades e usuários ficam sincronizados entre app e painel web.
9. O cliente administra tudo pelo painel web.

## 2. Estado atual do sistema web

### 2.1 Site público

Já existe uma base em `site-menugestor` com:

- página inicial de apresentação;
- tela de acesso/cadastro;
- tela de pacotes;
- simulação de pagamento;
- geração de código de ativação;
- portal do cliente com dados de exemplo;
- conexão inicial com Firebase.

### 2.2 Painel administrativo web

O painel atual em `site-menugestor/dashboard.html`, `dashboard.js` e `dashboard.css` já possui visual e estrutura para:

- Dashboard geral;
- Cardápios;
- Produção;
- Produtos;
- Pedidos;
- Entregas;
- Notas fiscais;
- Per capita;
- Financeiro;
- Clientes;
- Relatórios;
- Usuários;
- Unidades;
- Configurações;
- Integrações.

### 2.3 Firebase

O projeto já usa:

- Firebase Authentication;
- Firebase Realtime Database;
- regras de segurança em `database.rules.json`;
- estrutura multiempresa;
- unidades por empresa;
- usuários vinculados à empresa;
- código de ativação;
- dados operacionais em `empresas/{empresaId}`.

### 2.4 App Android

O app já trabalha com:

- login;
- empresas;
- unidades;
- usuários e funcionários;
- cardápios;
- reservas;
- avaliações;
- comentários;
- estoque/lista de compras;
- tarefas de preparo;
- passagem de turno;
- notificações;
- Firebase em tempo real.

## 3. Informações extraídas das fotos das planilhas

As fotos mostram que o sistema precisa reproduzir e melhorar processos que hoje estão em planilhas.

### 3.1 Notas fiscais

A planilha de NFs possui os campos:

- data de recebimento;
- mês/ano;
- número da nota;
- fornecedor;
- conteúdo/resumo;
- valor da NF;
- número de parcelas;
- vencimento da NF;
- categoria;
- chave de acesso;
- correção de OC;
- status de lançamento;
- número de OC;
- data/observação de entrada.

Categorias observadas:

- Hortifruti;
- Perecíveis;
- Água;
- Estocáveis;
- Panificação;
- Outros.

Status observados:

- Lançada;
- Pendente;
- Pendente OC;
- Corrigir;
- Criar OC.

### 3.2 Entregas e pedidos por item

As planilhas de entrega mostram controle item a item, com:

- data de entrega;
- categoria;
- item;
- quantidade pedida;
- unidade de medida;
- justificativa/pedido de origem;
- status;
- fornecedor;
- observações.

Status observados:

- Atrasado;
- Entregue;
- Entregue parcial;
- Aguardando;
- Faltou;
- Conferido.

Categorias observadas:

- Estocáveis;
- Descartáveis e limpeza;
- Hortifruti;
- Arroz, feijão e alho;
- Perecíveis.

Necessidades importantes:

- controlar entrega parcial por quantidade;
- registrar o que faltou;
- associar pedido/justificativa;
- alimentar estoque após conferência;
- gerar alerta de atraso;
- permitir filtro por categoria, fornecedor, status e unidade.

### 3.3 Cardápio rotativo

As fotos mostram uma base de cardápio rotativo com:

- próxima rotatividade;
- data de referência;
- proteína do colaborador;
- proteína do paciente;
- guarnição;
- guarnição do paciente;
- salada;
- sobremesa local;
- sobremesa de transporte/Jacira.

Isso indica que o cardápio não é apenas um prato simples. Ele precisa separar públicos e destinos.

Campos necessários:

- data;
- dia da semana;
- unidade;
- refeição: almoço ou jantar;
- proteína colaborador;
- proteína paciente;
- guarnição colaborador;
- guarnição paciente;
- salada;
- sobremesa local;
- sobremesa transporte;
- observações;
- status;
- responsável;
- histórico de alterações.

### 3.4 Per capita

As fotos mostram tabelas de per capita por tipo de preparo e proteína.

Grupos observados:

- Bovinos;
- Aves;
- Peixes;
- Suínos;
- Frios;
- Produção base.

Preparos observados:

- cubos integral;
- iscas integral;
- desfiadas integral;
- bife/filé integral;
- assado integral;
- granel/cuba;
- arroz;
- feijão;
- guarnição;
- prato principal.

O sistema precisa usar esses valores para calcular automaticamente a quantidade a produzir.

### 3.5 Produção diária

As fotos mostram mapas de produção separados por:

- dia útil sem transporte;
- sábado/feriado;
- domingo;
- refeições transportadas;
- almoço;
- jantar.

Públicos observados:

- pacientes central;
- colaboradores central;
- pacientes Jacira;
- colaboradores Jacira;
- colaborador local;
- colaborador externo;
- paciente local;
- paciente externo.

Dietas observadas:

- geral;
- HAS;
- HAS/DM;
- leve;
- branda;
- pastosa;
- líquida.

Saídas de produção:

- total de refeições do dia;
- marmitas a montar;
- granel na cuba;
- total local;
- total externo;
- total por refeição;
- total por dieta;
- previsão de proteínas;
- previsão de arroz, feijão, guarnição, salada e sobremesa.

### 3.6 Destinos de transporte

O usuário informou que antes existiam destinos como:

- GCM;
- SAMU;
- Autarquia;
- UBS;
- outros destinos eventuais.

Isso deve ser modelado como destino flexível, não fixo. O sistema precisa permitir ativar, desativar e criar destinos conforme contrato ou rotina.

## 4. Modelo operacional ideal

O sistema deve seguir este fluxo:

1. Cadastro da empresa e unidades.
2. Cadastro de usuários, cargos e permissões.
3. Cadastro de destinos de produção/transporte.
4. Cadastro de clientes/públicos ou grupos de consumo.
5. Cadastro de per capita.
6. Planejamento de cardápio rotativo.
7. Geração do cardápio diário/semanal por unidade e refeição.
8. Cálculo automático da produção.
9. Geração de necessidade de compra/estoque.
10. Criação ou acompanhamento de pedidos.
11. Conferência de entregas.
12. Entrada no estoque.
13. Lançamento e controle de notas fiscais.
14. Relatórios operacionais e financeiros.

## 5. Estrutura de dados recomendada no Firebase

### 5.1 Empresa

`empresas/{empresaId}`

Campos:

- nome;
- documento;
- plano;
- status;
- criadoPor;
- criadoEm;
- atualizadoEm;

### 5.2 Unidades

`empresas/{empresaId}/unidades/{unidadeId}`

Campos:

- nome;
- codigo;
- tipo;
- cidade;
- responsavel;
- ativo;
- criadoEm;
- atualizadoEm;

### 5.3 Usuários e permissões

`empresas/{empresaId}/usuarios/{uid}`

Campos:

- nome;
- email;
- cargo;
- tipo;
- unidadeId;
- unidadeNome;
- ativo;
- permissoes;
- ultimoAcesso;

Permissões necessárias:

- ver dashboard;
- editar cardápios;
- publicar cardápios;
- ver produção;
- editar produção;
- ver estoque;
- movimentar estoque;
- aprovar pedidos;
- conferir entregas;
- lançar notas;
- gerenciar usuários;
- gerenciar unidades;
- ver financeiro;

### 5.4 Cardápios

`empresas/{empresaId}/cardapios/{data}/{turno}`

Campos:

- data;
- turno;
- unidadeId;
- unidadeNome;
- proteinaColaborador;
- proteinaPaciente;
- guarnicaoColaborador;
- guarnicaoPaciente;
- salada;
- sobremesaLocal;
- sobremesaTransporte;
- observacao;
- status;
- responsavelId;
- responsavelNome;
- publicadoEm;
- atualizadoEm;

### 5.5 Cardápio rotativo

`empresas/{empresaId}/cardapioRotativo/{itemId}`

Campos:

- ordem;
- dataReferencia;
- proximaRotatividade;
- proteinaColaborador;
- proteinaPaciente;
- guarnicaoColaborador;
- guarnicaoPaciente;
- salada;
- sobremesaLocal;
- sobremesaTransporte;
- ativo;

### 5.6 Per capita

`empresas/{empresaId}/perCapitas/{perCapitaId}`

Campos:

- grupo;
- item;
- preparo;
- publico;
- valor;
- unidadeMedida;
- ativo;

### 5.7 Produção

`empresas/{empresaId}/producaoMapas/{data}/{refeicao}`

Campos:

- data;
- tipoDia;
- refeicao;
- unidadeId;
- status;
- totais;
- destinos;
- dietas;
- marmitas;
- granel;
- itensCalculados;
- responsavel;
- atualizadoEm;

### 5.8 Destinos

`empresas/{empresaId}/destinosProducao/{destinoId}`

Campos:

- nome;
- tipo;
- responsavel;
- ativo;
- observacao;
- rota;
- unidadeOrigemId;

### 5.9 Estoque e produtos

`empresas/{empresaId}/produtos/{produtoId}`

Campos:

- nome;
- categoria;
- unidadeMedida;
- unidadeId;
- estoqueAtual;
- estoqueMinimo;
- custoMedio;
- validade;
- fornecedorPadrao;
- status;
- atualizadoEm;

`empresas/{empresaId}/movimentacoesEstoque/{data}/{movimentoId}`

Campos:

- produtoId;
- tipo;
- quantidade;
- origem;
- pedidoId;
- entregaId;
- notaId;
- usuarioId;
- timestamp;

### 5.10 Pedidos e entregas

`empresas/{empresaId}/pedidos/{pedidoId}`

Campos:

- fornecedor;
- unidadeId;
- categoria;
- status;
- valorPrevisto;
- dataPedido;
- dataEntregaPrevista;
- itens;

`empresas/{empresaId}/entregas/{entregaId}`

Campos:

- pedidoId;
- dataEntrega;
- categoria;
- item;
- quantidadePedida;
- quantidadeEntregue;
- unidadeMedida;
- fornecedor;
- status;
- observacao;
- conferidoPor;
- conferidoEm;

### 5.11 Notas fiscais

`empresas/{empresaId}/notasFiscais/{notaId}`

Campos:

- dataRecebimento;
- mesAno;
- numeroNota;
- fornecedor;
- resumo;
- valor;
- parcelas;
- vencimento;
- categoria;
- chaveAcesso;
- correcaoOC;
- statusLancamento;
- numeroOC;
- pedidoId;
- criadoEm;
- atualizadoEm;

### 5.12 Financeiro e assinaturas

`clientes/{uid}/contratacoes/{codigo}`

Campos:

- codigo;
- empresaId;
- empresaNome;
- plano;
- valorPlano;
- status;
- statusEmpresa;
- stripeCustomerId;
- stripeSubscriptionId;
- criadoEm;

## 6. Etapas de desenvolvimento

## Etapa 1 - Organizar base web e fluxo comercial

Objetivo: deixar o site pronto para vender o serviço.

Tarefas:

- separar claramente página inicial, login/cadastro, pacotes e painel;
- criar estado real de usuário logado no site;
- conectar cadastro do cliente ao Firebase Authentication;
- salvar contratação em `clientes/{uid}/contratacoes`;
- gerar código de ativação único;
- exibir código após pagamento simulado;
- criar tela de portal do cliente;
- exibir empresa, unidades, usuários e status da assinatura;
- permitir baixar dados da empresa.

Status atual: parcialmente criado, precisa acabamento e conexão completa.

## Etapa 2 - Multiempresa e unidades sem mistura de dados

Objetivo: garantir que cada empresa veja somente seus dados.

Tarefas:

- revisar todas as consultas do painel web para usarem `currentEmpresaId`;
- impedir fallback indevido para dados demo quando usuário estiver logado;
- padronizar `empresaId`, `unidadeId` e `unidadeNome` em todos os módulos;
- criar seletor global de unidade;
- permitir visão "todas as unidades" somente para administrador;
- validar regras Firebase por cargo e empresa;
- criar testes com duas empresas diferentes.

Status atual: base existe, mas precisa auditoria completa.

## Etapa 3 - Cardápios planejáveis e editáveis

Objetivo: substituir a planilha de cardápio por uma tela web completa.

Tarefas:

- manter tela de planejamento por data, unidade e refeição;
- permitir edição de proteína colaborador;
- permitir edição de proteína paciente;
- permitir edição de guarnição colaborador;
- permitir edição de guarnição paciente;
- permitir edição de salada;
- permitir edição de sobremesa local;
- permitir edição de sobremesa transporte;
- adicionar observações;
- adicionar status: rascunho, alteração, aprovado, publicado;
- criar histórico de alterações;
- criar duplicação por semana;
- aplicar cardápio rotativo;
- filtrar por unidade, cargo, público e turno;
- notificar funcionários quando houver alteração relevante;
- sincronizar com o app Android.

Status atual: primeira versão do planejador já foi iniciada no dashboard.

## Etapa 4 - Cardápio rotativo

Objetivo: criar uma base mensal/rotativa para acelerar o planejamento.

Tarefas:

- criar cadastro de cardápio rotativo;
- definir ordem de rotação;
- calcular próxima data automaticamente;
- permitir aplicar item rotativo em um dia;
- permitir ajustar exceções por unidade;
- manter histórico de quando foi usado;
- diferenciar cardápio de colaborador e paciente;
- diferenciar sobremesa local e transporte.

Status atual: existe visual e dados de exemplo, falta CRUD completo.

## Etapa 5 - Per capita

Objetivo: transformar as tabelas de per capita em cadastro editável.

Tarefas:

- cadastrar grupos: bovinos, aves, peixes, suínos, frios e produção;
- cadastrar preparo por item;
- cadastrar valor per capita;
- indicar público: colaborador, paciente ou todos;
- indicar unidade de medida;
- ativar/desativar regra;
- usar per capita no cálculo de produção;
- permitir importação inicial dos dados da planilha;
- criar validações para evitar valores duplicados.

Status atual: tela existe com dados de exemplo, falta CRUD e cálculo real.

## Etapa 6 - Produção diária

Objetivo: substituir os mapas de produção das planilhas.

Tarefas:

- criar tela de mapa diário;
- separar dia útil, sábado/feriado e domingo;
- separar almoço e jantar;
- registrar pacientes central;
- registrar colaboradores central;
- registrar pacientes externos;
- registrar colaboradores externos;
- registrar pacientes Jacira;
- registrar colaboradores Jacira;
- permitir dietas: geral, HAS, HAS/DM, leve, branda, pastosa e líquida;
- calcular total por refeição;
- calcular total do dia;
- calcular marmitas a montar;
- calcular granel em cuba;
- calcular itens por per capita;
- gerar lista de produção para cozinha;
- permitir impressão/exportação;
- travar edição após fechamento, com permissão para reabrir.

Status atual: tela visual existe, falta cálculo e edição completa.

## Etapa 7 - Destinos flexíveis de transporte

Objetivo: permitir destinos variáveis como GCM, SAMU, UBS, Autarquia e outros.

Tarefas:

- criar cadastro de destinos;
- permitir ativar/desativar destino;
- definir tipo: local, transporte, unidade, contrato temporário;
- associar responsável e rota;
- permitir destino aparecer ou sumir no mapa de produção;
- manter histórico mesmo quando destino for desativado;
- permitir quantidades por destino.

Status atual: existe exemplo, falta gestão completa.

## Etapa 8 - Estoque e produtos

Objetivo: conectar produção, compras, entregas e estoque.

Tarefas:

- revisar cadastro de produtos;
- padronizar categoria e unidade de medida;
- vincular produto à unidade;
- controlar estoque mínimo;
- controlar validade;
- controlar fornecedor padrão;
- criar entrada por entrega conferida;
- criar saída por produção;
- registrar ajuste manual com motivo;
- gerar alerta de falta;
- gerar alerta de validade próxima;
- gerar sugestão de compra com base na produção planejada;
- sincronizar com o app Android.

Status atual: tela web existe, mas precisa integração operacional completa.

## Etapa 9 - Pedidos e entregas

Objetivo: substituir a conferência por planilhas.

Tarefas:

- criar pedido com itens;
- vincular pedido a fornecedor e unidade;
- acompanhar data de entrega;
- registrar entrega item a item;
- permitir entrega parcial;
- registrar quantidade faltante;
- registrar observação;
- marcar atrasado automaticamente;
- enviar item entregue para estoque;
- relacionar pedido com OC e nota fiscal;
- criar alertas para pendências.

Status atual: telas existem com dados de exemplo, falta CRUD real.

## Etapa 10 - Notas fiscais e OC

Objetivo: controlar lançamento financeiro e fiscal das compras.

Tarefas:

- cadastrar NF manualmente;
- importar chave de acesso;
- associar fornecedor;
- associar pedido;
- associar OC;
- indicar categoria;
- indicar vencimento;
- indicar parcelas;
- marcar correção de OC;
- marcar status de lançamento;
- gerar pendência quando OC precisar ser criada;
- gerar alerta de vencimento;
- enviar totais para financeiro;
- permitir exportação mensal.

Status atual: tela visual existe, falta integração real.

## Etapa 11 - Dashboard geral

Objetivo: mostrar uma visão de operação para administrador.

Tarefas:

- status das unidades no topo;
- gráfico de status por unidade;
- gráfico de satisfação por unidade;
- cards de resumo por módulo;
- alertas de cardápio;
- alertas de produção;
- alertas de estoque;
- entregas atrasadas;
- NFs vencendo;
- usuários bloqueados;
- indicadores por período.

Status atual: visual já foi iniciado, falta alimentar tudo com dados reais.

## Etapa 12 - Relatórios

Objetivo: permitir gestão e prestação de contas.

Relatórios necessários:

- cardápios publicados;
- alterações de cardápio;
- produção diária;
- produção por destino;
- consumo por unidade;
- consumo por público;
- estoque atual;
- movimentações de estoque;
- compras por fornecedor;
- entregas atrasadas;
- entregas parciais;
- notas fiscais por mês;
- custos por categoria;
- avaliações e satisfação;
- usuários ativos/inativos.

Formatos:

- PDF;
- Excel;
- CSV;
- impressão.

Status atual: tela existe, falta geração real.

## Etapa 13 - Usuários, cargos e permissões

Objetivo: controlar acesso com segurança.

Tarefas:

- criar cargos padrão;
- criar permissões por módulo;
- bloquear/desbloquear usuário;
- associar usuário a unidade;
- permitir usuário comum ver apenas o que precisa;
- permitir funcionário receber notificação por unidade e função;
- registrar logs de ações importantes;
- sincronizar com app Android.

Status atual: app já tem base, web precisa completar ações reais.

## Etapa 14 - Financeiro, planos e Stripe

Objetivo: transformar pagamento simulado em assinatura real.

Tarefas:

- configurar produtos e preços no Stripe;
- criar checkout real;
- salvar `stripeCustomerId`;
- salvar `stripeSubscriptionId`;
- receber webhook de pagamento;
- liberar código somente após pagamento confirmado;
- bloquear empresa se assinatura estiver inadimplente;
- mostrar faturas no painel;
- permitir alteração de plano;
- permitir cancelamento;
- manter modo teste até validação final.

Status atual: integração está prevista, mas pagamento real deve ficar por último.

## Etapa 15 - Segurança Firebase

Objetivo: impedir vazamento ou alteração indevida de dados.

Tarefas:

- revisar regras de leitura por empresa;
- revisar regras de escrita por cargo;
- limitar escrita de usuários comuns;
- criar validações mínimas por módulo;
- bloquear acesso cruzado entre empresas;
- proteger códigos de ativação;
- proteger dados financeiros;
- criar ambiente de teste;
- testar com admin, funcionário e usuário comum.

Status atual: regras existem, mas precisam ser endurecidas conforme novos módulos.

## Etapa 16 - Sincronização com app Android

Objetivo: garantir que o app e web usem os mesmos dados.

Tarefas:

- alinhar nomes de campos entre web e app;
- adaptar app para novo formato de cardápio completo;
- adaptar app para unidade em estoque, lista de compras e cardápios;
- adaptar app para ler notificações de alteração de cardápio;
- adaptar app para refletir bloqueio de usuário;
- testar criação de empresa por código;
- testar login do admin criado pelo site;
- testar usuário comum em unidade específica.

Status atual: multiunidade existe no app, mas telas operacionais ainda precisam revisão.

## Etapa 17 - Publicação e operação

Objetivo: deixar pronto para vender.

Tarefas:

- definir domínio;
- hospedar site;
- configurar HTTPS;
- configurar ambiente de produção Firebase;
- configurar backups;
- configurar monitoramento de erros;
- preparar política de privacidade;
- preparar termos de uso;
- preparar página de suporte;
- preparar versão release Android;
- gerar changelog;
- testar em aparelho real;
- preparar publicação na Play Store;
- avaliar versão iOS futura.

## 7. Prioridade recomendada

### Prioridade 1 - Base para vender

1. Multiempresa sem mistura de dados.
2. Login real do site.
3. Portal do cliente.
4. Código de ativação funcionando do site para o app.
5. Segurança Firebase básica.

### Prioridade 2 - Operação principal

1. Cardápios completos.
2. Cardápio rotativo.
3. Per capita.
4. Produção diária.
5. Destinos flexíveis.

### Prioridade 3 - Compras e estoque

1. Produtos e estoque real.
2. Pedidos.
3. Entregas.
4. Notas fiscais.
5. Relatórios de compras.

### Prioridade 4 - Comercial e assinatura

1. Stripe real.
2. Faturas.
3. Bloqueio por inadimplência.
4. Alteração de plano.

### Prioridade 5 - Acabamento para lançamento

1. Design final.
2. Responsividade.
3. Testes em aparelho.
4. Changelog.
5. Play Store.

## 8. Pontos de atenção

- O painel web ainda tem muitos dados de demonstração.
- Algumas telas já existem visualmente, mas precisam salvar e editar dados reais.
- O app e o site precisam usar exatamente a mesma estrutura no Firebase.
- Cardápio, produção, estoque e compras não podem ser tratados como módulos separados demais, porque um alimenta o outro.
- Destinos como GCM, SAMU, Autarquia e UBS devem ser flexíveis, pois podem mudar com o tempo.
- A assinatura Stripe deve entrar depois que o fluxo operacional e de ativação estiver estável.
- Antes de vender, é essencial testar duas empresas diferentes para garantir isolamento total.

## 9. Próximo passo recomendado

O próximo desenvolvimento mais importante é fechar o módulo de Cardápios + Cardápio Rotativo + Per capita, porque ele será a origem da produção, da previsão de compra e de várias notificações do app.

Depois disso, o caminho natural é:

1. Produção diária calculada.
2. Estoque conectado à produção.
3. Pedidos e entregas.
4. Notas fiscais.
5. Relatórios.
6. Pagamento real com Stripe.
