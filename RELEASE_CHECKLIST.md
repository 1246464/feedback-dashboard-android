# Checklist de Release - 2.2.0

Data alvo: 2026-07-07

## Build
- [ ] Confirmar `versionName 2.2.0` e `versionCode 22`.
- [ ] Rodar testes unitarios: `gradlew testDebugUnitTest`.
- [ ] Gerar APK debug para teste em aparelho: `gradlew assembleDebug`.
- [ ] Gerar release somente com `local.properties` configurado com keystore.

## Teste em aparelho
- [ ] Instalar a build em um aparelho Android real.
- [ ] Entrar com usuario da Empresa A e confirmar dashboard correto por cargo.
- [ ] Abrir Cardapio do Dia, Visao Semanal, Reservas, Sugestoes e Comentarios sem dados de outra empresa.
- [ ] Abrir Gestao de Ingredientes e confirmar que o estoque mostrado pertence apenas a empresa logada.
- [ ] Abrir Lista de Compras Semanal, marcar item como comprado e depois recebido.
- [ ] Conferir no Firebase que o item foi salvo em `/empresas/{empresaId}/listaCompras`.
- [ ] Conferir no Firebase que a movimentacao foi salva em `/empresas/{empresaId}/movimentacoesEstoque`.
- [ ] Sair, entrar com usuario da Empresa B e repetir as telas principais.
- [ ] Confirmar que dados da Empresa A nao aparecem para usuario da Empresa B.

## Firebase
- [ ] Publicar `database.rules.json` no projeto correto.
- [ ] Validar cadastro de usuario comum com codigo de empresa.
- [ ] Validar usuario admin alterando apenas usuarios da propria empresa.
- [ ] Testar tentativa de gravar `empresaId` diferente no simulador de regras do Firebase.

## Fechamento
- [ ] Atualizar notas da versao com os pontos do `CHANGELOG.md`.
- [ ] Registrar resultado do teste em aparelho antes de distribuir a release.
