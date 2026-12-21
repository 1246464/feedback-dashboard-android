# Censo alimentar integrado

## Objetivo

Centralizar o censo diário de pacientes e acompanhantes do PS Central, internação,
maternidade e outros setores. A planilha continua como fonte inicial, enquanto o
MenuGestor entrega a lista correta para a unidade e permite que a copeiragem registre
o atendimento de cada refeição.

## O que foi implementado

- Importação somente leitura de Excel por link HTTPS, Excel privado do Microsoft 365, arquivos Excel ou CSV e Google Sheets.
- Assistente que lê o cabeçalho e salva o mapeamento escolhido por fonte.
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

## Configuração das fontes

Use Node.js 22 ou superior e rode `npm ci` na pasta do projeto. Copie
`config/censo-fontes.example.json` para `config/censo-fontes.json`. No arquivo local,
preencha o ID da empresa, a URL do Realtime Database e mantenha somente as fontes que
serão usadas. Cada fonte tem seu próprio ID, unidade, setor, tipo de pessoa e
mapeamento. O campo `timeZone` define o dia escolhido para publicação. O exemplo
usa `America/Sao_Paulo`.

| Campo `tipo` | Configuração da fonte |
| --- | --- |
| `excel_url` | `urlEnv` é o nome da variável local que contém o link HTTPS que baixa o .xlsx. `aba` é o nome da aba ou o número dela a partir de 1. |
| `excel_microsoft365` | `tenantId`, `clientId`, `clientSecretEnv`, `driveId`, `itemId` e `aba`. A TI autoriza o acesso no Microsoft 365. |
| `excel_arquivo` | `arquivo` é o caminho local do .xlsx, absoluto ou relativo ao arquivo de configuração. Aceita `aba`. |
| `csv_arquivo` | `arquivo` é o caminho do CSV em UTF-8. A vírgula é o delimitador padrão. Use `"delimitador": ";"` se necessário. |
| `google_sheets` | Use `spreadsheetId` e `range`, por exemplo `Censo!A:Z`. Fontes anteriores sem `tipo` continuam usando Google Sheets. |

O download aceita links que entregam um .xlsx diretamente, inclusive com
redirecionamento HTTPS. Execute somente configurações e links aprovados pela empresa.
Excel e CSV aceitam arquivos de até 10 MB. Prefira formatar identificadores como texto
na origem para preservar zeros à esquerda.

### Excel privado no Microsoft 365

O responsável pelo Microsoft 365 registra um aplicativo no Microsoft Entra ID e
autoriza a leitura pelo Microsoft Graph. Para um arquivo corporativo em SharePoint,
a TI pode usar a permissão de aplicativo `Sites.Selected` com consentimento do
administrador e conceder acesso de leitura especificamente ao site autorizado.
A TI identifica o arquivo pelo `driveId` e `itemId` no Microsoft Graph e entrega os
IDs para a configuração local. `clientSecretEnv` indica o nome de uma variável local
que recebe o segredo, como `CENSO_MICROSOFT_CLIENT_SECRET`.

O convite de uma pessoa dá acesso à sessão dessa pessoa. A leitura agendada usa a
autorização do aplicativo, concedida pela TI. Enquanto faltarem credenciais ou
permissões, a execução retorna **Aguardando autorização** e o censo publicado é
preservado. Quando a tarefa tem acesso ao Firebase, o painel exibe esse estado em
Integrações. A próxima execução pode ler o arquivo assim que a TI liberar o acesso.
Portais que usam outro provedor precisam de um conector para a API desse provedor.

### Google Sheets

Habilite a Google Sheets API no projeto Google Cloud da conta de serviço. Compartilhe
cada planilha com o e-mail dessa conta apenas como leitora. Guarde o JSON da conta
de serviço fora do repositório e informe seu caminho em
`GOOGLE_APPLICATION_CREDENTIALS`. A publicação de qualquer fonte no Firebase
também usa uma conta de serviço com acesso de escrita ao Realtime Database do projeto.

## Escolha das colunas e conferência

Defina `headerRow` com o número da linha do cabeçalho, começando em 1. No PowerShell:

```powershell
$env:CENSO_CONFIG_PATH = "config/censo-fontes.json"
npm.cmd run sync:censo -- --mapear ps_central_pacientes
npm.cmd run sync:censo -- --dry-run
```

Defina também a variável do link ou do segredo, se for exigida pela fonte, usando
a configuração local aprovada pela empresa. Troque `ps_central_pacientes` pelo
ID da fonte desejada. O assistente mostra os cabeçalhos, permite escolher cada coluna
pelo número ou ignorar campos opcionais e pede confirmação antes de gravar a
configuração. Quando a origem não tem colunas de refeição, escolha quais refeições
padrão valem para as linhas com nome. Se possível, mapeie um ID único por pessoa.
Uma chave repetida, um cabeçalho mapeado que sumiu ou uma fonte ilegível interrompe
a publicação. Uma aba com cabeçalho válido e sem registros pode indicar um
censo vazio e marcar como alta as pendências daquela fonte.

O modo `--dry-run` exibe as quantidades por fonte sem gravar no Firebase.
Depois da conferência:

```powershell
$env:GOOGLE_APPLICATION_CREDENTIALS = "C:\caminho-seguro\service-account.json"
npm.cmd run sync:censo
```

A sincronização pode ser executada no Agendador de Tarefas do Windows ou em um
servidor da empresa usando o mesmo comando, o diretório do projeto e a configuração
da conta que executa a tarefa. Ela funciona sem Cloud Functions. Use `CENSO_DATA`
no formato `yyyy-MM-dd` apenas para uma execução dirigida a outra data. As fontes
devem conter o censo da data selecionada.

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

## Configurar pelo painel

O PR que implementa o assistente web usa Google Sheets para fontes reais. As opções de
Excel, CSV e Microsoft 365 continuam disponíveis no importador pelo terminal.

1. Em **Integrações → Censo alimentar**, abra **Cadastrar e testar fonte**.
   Informe o link do Google Sheets e o intervalo de uma aba, por exemplo
   `'PS CENTRAL'!A2:L14`. Use uma fonte por tabela, inclusive quando pacientes e
   acompanhantes estiverem em blocos separados da mesma aba. A linha do cabeçalho é
   contada a partir do início do intervalo.
2. Em **Censo alimentar → Mapear planilha**, selecione a fonte, unidade, setor, tipo
   de pessoa e data. Indique pelo menos nome, leito e dieta. Um ID estável é
   recomendado para conciliar novas importações. Escolha colunas de marcação das
   refeições ou refeições fixas. As marcações determinam a inclusão da refeição
   e a dieta exibida vem da coluna de dieta base.
3. Confira todos os registros da prévia e confirme a publicação. O painel grava no
   mesmo caminho do Realtime Database consultado pelo aplicativo. Se voltar ao
   mapeamento, alterar a fonte ou deixar a prévia expirar, gere outra antes de publicar.
   A prévia vale por dez minutos e o último mapeamento publicado é reaproveitado.

### Teste sem Firebase

Execute `npm ci` e `node site-menugestor/dev-server.js`, sem definir
`CENSO_DATABASE_URL`. No mesmo computador, abra
`http://localhost:5500/dashboard.html?demo=1#integracoes`. Cadastre a fonte fictícia,
selecione Maternidade ou outro setor e mapeie **Pessoa**, **Leito**, **Dieta**, **ID** e
**Almoço**. O exemplo gera três registros no almoço, incluindo um suspenso por jejum.
Os cadastros fictícios ficam na memória do servidor e são reiniciados ao fechá-lo.
Nenhum dado é publicado no Firebase nesse modo.

### Ativação com Google Sheets privado

Rode o servidor Node da empresa com as seguintes variáveis:

- `GOOGLE_APPLICATION_CREDENTIALS` aponta para a credencial do serviço com acesso
  ao Firebase Auth e Realtime Database.
- `CENSO_DATABASE_URL` contém a URL do Realtime Database do projeto.
- `CENSO_CONTAS_PLANILHAS` associa cada empresa a uma credencial de leitura
  dedicada, por exemplo `{"empresa-piloto":"C:/segredos/censo-empresa-piloto.json"}`.
  Habilite a API do Google Sheets no projeto dessa conta. Use uma identidade
  diferente por empresa e guarde as chaves no servidor.

Essa configuração é feita uma vez por empresa. O gestor vê o endereço da conta
em **Integrações → Censo alimentar**. A empresa pode dar acesso de **Leitor** à
pasta de planilhas, se a política do Google Workspace permitir. A partir daí, o
gestor cadastra e testa novos links pelo painel. A conta só lê o que o Google
autorizar. Instalações que ainda usam `CENSO_PLANILHAS_AUTORIZADAS` continuam
operando com a lista antiga até receberem uma conta dedicada.

Use um único processo Node para a interface de publicação, pois as prévias temporárias
ficam na memória. O terminal e as rotinas agendadas anteriores continuam configurados
separadamente. Para acessar o serviço de produção a partir do Firebase Hosting,
publique o servidor Node atrás de HTTPS, informe a URL do serviço em `backendUrl`
no `site-menugestor/config.js` e configure `CENSO_PAINEL_ORIGIN` com a origem HTTPS
exata do painel. O serviço escuta em `127.0.0.1:5500` por padrão e aceita
`CENSO_PAINEL_HOST` e `PORT` para o ambiente de hospedagem. Essa implantação
usa o Firebase para autenticação e banco, sem Cloud Functions. O Firebase Hosting
por si só serve os arquivos do painel e precisa do endereço do serviço Node.

Somente gestores ativos com permissão de gerenciar o censo podem publicar por esse
fluxo. Se faltar acesso à planilha, a fonte fica **Aguardando autorização**. Após a
liberação, use **Testar novamente**. Para mudar o destino de uma fonte já publicada,
cadastre outra fonte com o intervalo adequado.

## Pedidos de refeição extra no censo

Em **Usuários**, conceda **Criar refeição extra** ao perfil que deve solicitar.
O pedido aparece em **Censo alimentar → Pedidos de refeição extra** no painel,
com a unidade, o destino, a refeição, a quantidade e o status. Gestores e perfis
de aprovação acompanham pendências. Ao aprovar, o mesmo pedido entra na fila
da copeira, de acordo com a unidade, o dia e o plantão. Ações de preparo e
atendimento usam o pedido original no módulo **Solicitações**. Isso mantém um
único histórico e evita que a importação de planilhas duplique pedidos.
Quando a empresa dispensa aprovação na configuração de Solicitações, a regra de
liberação direta existente continua valendo.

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
