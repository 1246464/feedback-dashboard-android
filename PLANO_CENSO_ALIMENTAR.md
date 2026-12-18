# Censo alimentar integrado

## Objetivo

Centralizar o censo diário de pacientes e acompanhantes do PS Central, internação,
maternidade e outros setores. A planilha continua como fonte inicial, enquanto o
MenuGestor entrega a lista correta para a unidade e permite que a copeiragem registre
o atendimento de cada refeição.

## O que foi implementado

- Importação somente leitura de planilhas do Google Sheets.
- Uma fonte configurável por setor, unidade, tipo de pessoa e intervalo da planilha.
- Normalização dos campos leito, nome, dieta, refeição, horário e plantão.
- Identificador estável para não duplicar pessoas a cada sincronização.
- Preservação dos registros `SERVIDO` e `NAO_SERVIDO` após nova leitura da planilha.
- Marcação como `ALTA` quando uma linha sincronizada deixa de existir na origem.
- Painel web geral com filtros por data, unidade, setor, refeição e status.
- Tela Android por unidade, aberta automaticamente na refeição compatível com o horário.
- Registro de `SERVIDO` e `NAO_SERVIDO`, com usuário, horário e motivo operacional.
- Permissões separadas: `censoAlimentarAtender` e `censoAlimentarGerenciar`.

## Dados aceitos

O importador usa apenas os campos necessários para a distribuição:

- leito ou sala;
- nome de exibição;
- identificador da origem, quando existir;
- dieta;
- plantão;
- marcações de café da manhã, almoço, lanche, jantar e ceia.

Assinaturas, diagnósticos, telefone, documentos e colunas não configuradas não são
copiados para o Firebase. A planilha e o banco devem usar dados fictícios nos ambientes
de demonstração e teste.

## Configuração do Google Sheets

1. Crie uma conta de serviço em um projeto Google Cloud controlado pela empresa.
2. Habilite a Google Sheets API para esse projeto.
3. Compartilhe cada planilha apenas como leitora com o e-mail da conta de serviço.
4. Guarde o JSON da conta de serviço fora do repositório.
5. Copie `config/censo-fontes.example.json` para `config/censo-fontes.json`.
6. Preencha `spreadsheetId`, `range`, empresa, unidade, setor e tipo de pessoa de cada fonte.

O campo `timeZone` define o dia operacional usado pela sincronização. O exemplo já usa
`America/Sao_Paulo`, evitando que uma execução noturna grave o censo no dia seguinte.

Cabeçalhos reconhecidos incluem variações de `Leito`, `Nome`, `Dieta`, `ID`, `Plantão`,
`Café da manhã`, `Almoço`, `Lanche`, `Jantar` e `Ceia`.

## Execução segura

No PowerShell:

```powershell
$env:CENSO_CONFIG_PATH = "config/censo-fontes.json"
$env:GOOGLE_APPLICATION_CREDENTIALS = "C:\caminho-seguro\service-account.json"
npm.cmd run sync:censo -- --dry-run
```

O modo `--dry-run` valida fontes e quantidades sem gravar dados e sem imprimir nomes.
Depois da conferência:

```powershell
npm.cmd run sync:censo
```

É possível sincronizar outra data informando `CENSO_DATA` no formato `yyyy-MM-dd`.

## Caminho no Firebase

```text
censosAlimentaresEmpresas/{empresaId}/{yyyy-MM-dd}/{registroId}
```

Copeiros consultam somente registros da própria unidade usando a consulta por
`unidadeId`. Gerentes e técnicas autorizadas podem acompanhar o consolidado. Campos
vindos da planilha são imutáveis no app; a equipe altera apenas o estado operacional.

## Operação recomendada

- Sincronizar automaticamente a cada 5 ou 10 minutos durante os horários de refeição.
- Fazer primeiro um piloto com uma unidade e um setor.
- Conferir por alguns dias a lista digital com a rotina atual antes de retirar o papel.
- Definir responsável pelo acesso às planilhas e pela revogação da conta de serviço.
- Manter auditoria e retenção mínima compatíveis com a política de privacidade da instituição.

## Próxima evolução

Após o piloto, a integração pode alimentar automaticamente a previsão de produção e os
cálculos de per capita. Essa soma deve considerar apenas registros elegíveis e pendentes
ou servidos, mantendo refeições extras como uma origem separada para evitar contagem em
dobro.

## Piloto de distribuição com dados fictícios

- **Painel web:** execute `node site-menugestor/dev-server.js` e abra
  `http://localhost:5500/dashboard.html?demo=1#censo`. Selecione **Paciente
  fictício** ou **Acompanhante fictício**, ambos no leito 201-1 da Maternidade.
- **Android:** com o Android SDK configurado, use `gradlew.bat :app:assembleDebug`
  no Windows ou `./gradlew :app:assembleDebug` no Linux. Se não houver um
  `app/google-services.json` local, copie `app/google-services.json.example`
  para esse nome para compilar o piloto offline. Instale
  `app/build/outputs/apk/debug/app-debug.apk` e abra **Censo alimentar (piloto)**
  na lista de aplicativos. O piloto usa o almoço e fica disponível sem login.

Em cada ambiente:

1. Confirme uma entrega com a dieta Geral para o paciente.
2. Troque a dieta dele para Pastosa e confirme uma segunda entrega.
3. Registre uma ocorrência de não entrega, com o motivo. O contador permanece em 2.
4. Confirme uma entrega para o acompanhante. O contador dele fica em 1.
5. Feche e reabra a tela. Confira as duas entregas do paciente com dietas diferentes,
   a ocorrência com o motivo e a entrega separada do acompanhante.

O navegador e o celular guardam históricos locais independentes. Os comandos do
piloto usam dados fictícios e não leem ou escrevem no Firebase. A tela de piloto
do Android está disponível somente no APK de debug.
