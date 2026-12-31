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

O painel aceita Google Sheets por link, arquivos CSV e Excel (.xlsx).
Microsoft 365 privado e Excel por link de download continuam disponíveis no importador
pelo terminal.

1. Em **Integrações → Censo alimentar**, abra **Cadastrar e testar fonte**.
   Escolha Google Sheets por link, arquivo CSV ou arquivo Excel. Para o Google
   Sheets, cole o link da planilha, clique em **Listar abas** e marque as abas
   desejadas. Cada aba selecionada é cadastrada como uma fonte. As abas que já
   têm uma fonte registrada são sinalizadas na lista. Em **Opções avançadas**,
   **Somente a aba do link** cadastra uma única aba identificada pelo `gid`.
   A leitura procura nas primeiras 30 linhas pelo cabeçalho de nome e leito
   e aceita até 5.000 linhas e 80 colunas. Nas opções avançadas, indique um intervalo,
   como `'PS CENTRAL'!A2:L14`, ou informar a linha do cabeçalho contada a partir
   do início do intervalo. No Excel, informe o nome da aba ou deixe em branco para
   usar a primeira. No CSV, escolha o separador. Os arquivos aceitam até 2 MB,
   5.000 linhas e 80 colunas. Use uma fonte por tabela. Para blocos de uma mesma aba
   do Google Sheets, use intervalos próprios. Para blocos de CSV ou Excel, envie
   separadamente a tabela correspondente a cada fonte.
2. Em **Censo alimentar → Mapear planilha**, selecione a fonte, unidade, setor, tipo
   de pessoa e data. Indique pelo menos nome, leito e dieta. Um ID estável é
   recomendado para conciliar novas importações. Escolha colunas de marcação das
   refeições ou refeições fixas. As marcações determinam a inclusão da refeição
   e a dieta exibida vem da coluna de dieta base.
3. Confira todos os registros da prévia e confirme a publicação. O painel grava no
   mesmo caminho do Realtime Database consultado pelo aplicativo. Se voltar ao
   mapeamento, alterar a fonte ou deixar a prévia expirar, gere outra antes de publicar.
   A prévia vale por dez minutos e o último mapeamento publicado é reaproveitado.
   O arquivo selecionado fica disponível no navegador durante a sessão. O servidor
   lê o arquivo em memória e guarda somente a configuração da fonte e o censo confirmado.
   Ao abrir outra sessão, selecione o arquivo ao gerar a prévia. Se o cabeçalho mudar,
   use **Enviar arquivo novamente** em Integrações e confira o novo mapeamento.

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

### Firebase Hosting com Cloud Functions (Blaze)

O Hosting encaminha `/api/censo-painel/**` para `censoApi` no mesmo domínio.
Com esse caminho, deixe `backendUrl` vazio em `site-menugestor/config.js`.
A Function usa a identidade do próprio projeto para validar usuários e acessar
o Realtime Database. Ela não precisa de um arquivo de chave do Firebase Admin.
Se o projeto não informar o URL padrão da base, defina `CENSO_DATABASE_URL`
no arquivo `functions/.env.insights-cardapio` com o URL do Realtime Database.
A identidade de execução deve ter acesso de leitura ao Firebase Auth
e acesso de leitura e escrita no Realtime Database.

Crie o segredo do Google Sheets uma vez no projeto. Para testar somente CSV e
Excel, informe `{}` no prompt. Se a configuração do Google Sheets for inválida,
o painel continua aceitando arquivos e registra o problema da conta de leitura
no log da Function. Para habilitar fontes privadas, o valor é um
objeto JSON que associa cada ID de empresa à credencial da sua conta de leitura
do Google. Compartilhe a pasta ou a planilha como Leitor com essa conta. Guarde
o arquivo de credenciais fora do Git.

```cmd
firebase functions:secrets:set CENSO_CONTAS_PLANILHAS_JSON --project insights-cardapio
firebase deploy --only functions:censoApi,hosting:menugestor --project insights-cardapio
```

### Confirmação de e-mail e pedido de acesso

O Firebase Authentication envia o link de confirmação da conta. No painel e no
Android, o usuário abre o link e seleciona **Já confirmei**. As regras do
Realtime Database e as funções protegidas exigem o token atualizado, inclusive
para administradores. Distribua o Android atualizado e publique o painel antes de
aplicar as regras. Versões antigas do Android não oferecem a tela de confirmação.
Confira o modelo **Verificação de endereço de e-mail** no Firebase Authentication.

Para enviar pedidos de acesso a planilhas privadas, configure um domínio
remetente no Resend e acrescente a entrada reservada `"$email"` ao segredo
`CENSO_CONTAS_PLANILHAS_JSON`. Preserve as entradas das empresas já cadastradas.

```json
{
  "$email": {
    "from": "integracoes@seudominio.example",
    "apiKey": "<chave de envio do Resend>"
  }
}
```

No servidor Node independente, use `CENSO_EMAIL_REMETENTE` e
`CENSO_EMAIL_API_KEY` no ambiente. Em **Integrações**, teste a fonte privada.
Se ela aguardar autorização, acione **Pedir acesso por e-mail** e informe o
responsável. Ele deve compartilhar a planilha como **Leitor** com a conta
indicada no pedido. Depois, teste novamente para confirmar que o Google liberou
o acesso. Os links públicos e os arquivos enviados continuam disponíveis sem
configuração do Resend.

O pré-deploy copia o importador compartilhado para o pacote da Function. No
emulador, rode `node scripts/preparar-censo-functions.js` antes de iniciar
Functions e use um segredo fictício no arquivo `functions/.secret.local`.

A Function usa CPU fracionada, 256 MiB, zero instâncias mínimas e até uma
instância. Ela roda sob demanda, sem tarefa agendada para o censo. A prévia
guarda no Realtime Database apenas dados de configuração e uma impressão
digital dos registros. Na confirmação, o serviço relê a fonte e exige uma
nova prévia se o conteúdo mudar. O comando de deploy instala apenas a Function
do censo e atualiza o Hosting.

O Blaze é cobrado por consumo. A aplicação dos créditos depende do tipo,
prazo e serviços cobertos na conta de faturamento. Configure alertas de
orçamento no Console do Google Cloud. O alerta avisa sobre consumo e não
interrompe a cobrança. Builds e imagens da Function podem consumir cotas
do Cloud Build e do Artifact Registry.

### Conexão entre Node e Firebase Hosting

Use um único processo Node na publicação, pois as prévias temporárias ficam na
memória. A publicação de CSV e Excel usa a conta do Firebase para autenticação
e banco. A conta de leitura do Google só é necessária para fontes Google Sheets.

No CMD do computador que roda o Node, instale as dependências e configure o projeto:

```cmd
npm.cmd ci
set "GOOGLE_APPLICATION_CREDENTIALS=C:\segredos\firebase-admin.json"
set "CENSO_DATABASE_URL=https://insights-cardapio-default-rtdb.firebaseio.com"
set "CENSO_PAINEL_ORIGIN=https://menugestor.web.app"
set "PORT=5500"
node site-menugestor/dev-server.js
```

Se o servidor precisar ler Google Sheets, configure também
`CENSO_CONTAS_PLANILHAS` antes de iniciar o Node. Para testar o painel e a API
na mesma máquina, abra `http://localhost:5500/dashboard.html#integracoes`.

Para o painel publicado, exponha o Node com um endereço HTTPS, por exemplo com
um proxy reverso ou túnel HTTPS estável configurado para encaminhar à porta 5500.
Se o proxy estiver na mesma máquina, o Node pode continuar em `127.0.0.1`.
Em instalações com proxy separado, configure `CENSO_PAINEL_HOST` para o
endereço de escuta apropriado. Em `site-menugestor/config.js`, defina:

```js
backendUrl: "https://SEU-ENDERECO-DO-NODE",
```

Depois publique o painel com `firebase deploy --only hosting:menugestor --project insights-cardapio`.
Para conferir a conexão, abra a URL do Node seguida de `/api/censo-painel/sources`.
Sem sessão, um `401` com resposta JSON confirma que a chamada chegou ao serviço.
Mantenha `CENSO_PAINEL_ORIGIN` igual ao endereço HTTPS do painel, sem barra final.
Essa implantação usa o Firebase para autenticação e banco, sem Cloud Functions.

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

### Configuração por fonte e monitoramento durante o serviço

Em **Censo alimentar → Mapear colunas**, a dieta pode vir de uma coluna,
de um valor padrão configurado para a fonte ou do preenchimento por pessoa
na prévia. Qualquer exceção digitada na prévia vale para aquela publicação.
Em fontes com seções de altas, informe um texto exato em **Parar ao encontrar**
ou preencha **Última linha**. Os títulos repetidos da coluna de nome são ignorados.

Na planilha pública da Maternidade, o cabeçalho **LEITOS / NOME DA
PACIENTE** é identificado automaticamente. Mapeie **Leitos** e **Nome da
paciente**, use **Altas** em **Parar ao encontrar** e escolha as refeições e a
origem da dieta. A leitura mantém os blocos com pacientes, pula cabeçalhos
repetidos e ignora leitos interditados. Use **Rótulos a ignorar em nome ou leito**
se outra planilha tiver marcadores diferentes, separados por vírgulas.

O monitoramento está disponível para Google Sheets e começa após
confirmar a primeira publicação da fonte. Sem virada agendada, cada novo dia
começa depois que o gestor publica a prévia da data. Para reaproveitar o
mapeamento todos os dias, marque **Iniciar um novo censo todos os dias** e
escolha o horário, sugerido às 05:00 no fuso da empresa. A primeira consulta
do novo dia ocorre no próximo ciclo da função agendada, executada a cada dois
minutos. Ela lê a planilha novamente e preserva os registros do dia anterior.
O modo revisão aguarda confirmação do gestor. O modo automático publica os
registros da leitura válida e segue atualizando no intervalo escolhido por fonte.

- **Aguardar revisão no painel** mostra a quantidade de novas refeições em
  Integrações e no mapeamento da fonte. O gestor abre a prévia e confirma.
- **Incluir e avisar** adiciona novos registros usando a dieta da coluna ou
  o padrão aprovado. Em caso de conflito com nome ou leito já presente
  na mesma refeição, a inclusão fica para revisão. A sincronização automática
  preserva registros existentes, inclusive entregas concluídas.

A notificação chega somente a perfis da copeiragem com censo habilitado,
vinculados à unidade e com o **Setor** igual ao da fonte em **Usuários**.
O horário usa o fuso da empresa e a escala registrada. Para as escalas
alternadas, configure a **Referência de plantão A/B** do painel. Contas sem
horário ou escala determinável ficam fora do envio. A jornada 5×2 respeita
os dias úteis. O aviso se refere à refeição em andamento e usa prazo curto de
entrega no FCM para evitar avisos após a troca de turno.

Em produção, publique o painel, as funções `censoApi`, `monitorCensus`,
`notifyCensus` e `registerPushDevice`, e as regras do Realtime Database.
A função agendada requer o Cloud Scheduler e o plano Blaze. O Android
atualizado abre o censo ao tocar no aviso.

### Fila por refeição e histórico no Android

A tela abre na refeição em atendimento. Os blocos recolhíveis aparecem na
ordem Emergência, Internação e Maternidade. Outros setores aparecem depois.
Dentro do setor, os quartos e leitos são ordenados do menor para o maior,
incluindo sufixos numéricos como 101-2 e 101-10.

| Refeição | Abertura da fila | Horário previsto |
| --- | --- | --- |
| Café da manhã | 06:00 | 09:00 |
| Almoço | 11:00 | 12:00 |
| Lanche | 15:00 | 15:00 |
| Jantar | 18:00 | 19:00 |
| Ceia | 21:00 | 21:00 |

A fila e os avisos usam o fuso da empresa. A inclusão detectada pelo
monitoramento ou pela prévia do dia gera apenas refeições cujo horário previsto
ainda não passou. Quem sai da lista em uma leitura válida deixa a fila atual e
as próximas, com a situação **Saiu do censo**. As refeições já servidas mantêm
seus dados. No modo revisão, o gestor confirma as mudanças na nova prévia.
Use **Histórico** para escolher a data e filtrar por refeição.

### Dados faltantes no censo

Ao encontrar uma pessoa sem nome, leito ou dieta, a importação mantém as
refeições válidas da origem e marca a linha identificável como **Dados
pendentes**. Um leito vazio com somente o número continua fora da lista.
Um dado ausente na coluna de dieta fica pendente. Uma dieta padrão só é usada
quando foi definida para aquela fonte. Se a planilha inteira não tiver essa
coluna, selecione **Completar no aplicativo** em **Origem da dieta**, ou use
uma dieta padrão definida pelo gestor.

No Android, **Completar dados** mostra os campos em branco na refeição da
vez. A copeiragem autorizada pode salvar os dados confirmados, inclusive em
etapas. O censo registra a autoria e mantém o complemento nas releituras
em que a planilha ainda deixa o campo em branco. Enquanto houver dados
pendentes, o atendimento fica bloqueado para serviço. Os dados são
gravados no censo do dia no Firebase.

Para publicar, atualize as regras, o painel, o APK e as funções `censoApi`,
`monitorCensus` e `completeCensusData`.
