# Planejamento, compras e conferência de resultados

## O que mudou

1. **Compra líquida:** demanda planejada menos estoque utilizável e entregas confirmadas disponíveis até o uso. O saldo é consumido uma única vez; unidades operacionais e medidas diferentes não são misturadas.
2. **Ajuste por histórico no Android:** usa somente turnos fechados da mesma unidade, turno, ingrediente e medida, anteriores à previsão e nos últimos 90 dias. A redução é proporcional à quantidade atual, limitada a 10%.
3. **Previsão versus resultado:** o fechamento registra público atendido, produção real, sobra e consumo. A primeira previsão fica preservada para comparação. Cada sugestão informa justificativa, quantidade de observações e confiança.

São regras verificáveis com histórico operacional. A confiança expressa evidência/completude dos dados; não é uma probabilidade calibrada de acerto.

## Como usar no Android

- Vincule o usuário e cada ingrediente à unidade operacional correta. O formulário de ingredientes permite selecionar a unidade.
- Em Planejamento de desperdício, escolha data e turno, informe público e quantidade por pessoa e salve.
- A Lista de compras calcula os planos abertos do período de sete dias, considerando validade e data de chegada de cada lote.
- Depois do serviço, use **Fechar turno e comparar resultado**. Informe pessoas atendidas, quantidade produzida e sobra de cada ingrediente. Consumo = produção menos sobra.
- Um plano fechado não pode ser sobrescrito. Se outra pessoa alterar o plano durante o fechamento, recarregue antes de tentar novamente.

Não há redução com menos de três observações comparáveis, erro médio acima de 30%, qualquer observação sem sobra ou consumo superior à previsão. Para reduzir, a taxa agregada de sobras deve ser de pelo menos 8%; aplica-se metade dessa taxa, limitada a 10% da base atual. O erro percentual usa a previsão original como denominador. Confiança alta exige pelo menos dez observações e erro médio de até 10%; média exige cinco e até 20%.

## Como usar no painel web

- Cadastre a unidade nos mapas de produção, cardápios, produtos e entregas. Edite mapas antigos para atribuir a unidade.
- Cadastre per capita e fichas aprovadas com rendimento em porções. Nas fichas, use ingredientes separados por ponto e vírgula ou quebra de linha, com nome, quantidade e medida: `Frango 10 kg; Óleo 1 L`.
- O abastecimento consolida os cardápios da mesma unidade e data, somando ingredientes repetidos antes de descontar o saldo.
- Uma ficha incompleta, um vínculo de estoque ausente ou dados insuficientes impedem gerar automaticamente a sugestão de compra. A tela informa o motivo.
- Entregas parciais só descontam a parcela pendente com confirmação do fornecedor. Entregas canceladas, não confirmadas, atrasadas ou posteriores à demanda não cobrem a necessidade.
- A sugestão é criada como pedido pendente para revisão; não envia uma compra ao fornecedor.

Não há conversão automática entre gramas e quilos ou entre medidas incompatíveis. Nomes e medidas devem corresponder aos ingredientes cadastrados. Sugestões de datas diferentes não constituem reservas de estoque: revise-as em conjunto antes de confirmar compras.

## Dados existentes e validação

A migração local Android 10 → 11 acrescenta `unidadeId` sem apagar ingredientes. Registros antigos sem unidade continuam preservados, mas precisam de classificação explícita para participar do cálculo. Históricos sem fechamento e contexto completos não orientam reduções.

Validação: testes unitários Android, testes do motor e integração web (`npm run test:planning`), compilação do APK e Android Lint. A interface web foi conferida localmente em modo de demonstração. A migração foi conferida com SQLite; instalação e fechamento com Firebase em aparelho real ainda precisam de validação operacional.

O fechamento e ajuste por histórico ficam no aplicativo Android. O painel web usa demanda, estoque, entregas e justificativas de abastecimento; não aplica automaticamente esse histórico de desperdício.
