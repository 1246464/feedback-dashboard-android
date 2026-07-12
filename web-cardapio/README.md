# Versao web simples do cardapio

Esta pasta tem uma versao web/PWA para teste com usuarios comuns.

## Como testar

Abra a pasta `web-cardapio` em um servidor local simples ou publique no Firebase Hosting.

Evite abrir o `index.html` direto pelo arquivo, porque alguns navegadores bloqueiam partes do Firebase e do PWA quando roda como arquivo local.

## O que esta versao faz

- Login com email e senha.
- Cadastro de usuario comum.
- Salva o cadastro em `/usuarios/{uid}`.
- Mostra o cardapio do dia em `/cardapios/{yyyy-MM-dd}/tarde` ou `/noite`.
- Aplica o filtro de visibilidade por horario, turno, plantao, fim de semana e limite de 7 dias.
- Permite registrar escolha em `/escolhas/{data}/{uid}`.
- Permite registrar avaliacao em `/avaliacoes/{data}/{uid}`.

## Observacao

Esta versao e temporaria para teste no iPhone/Android pelo navegador. As telas de funcionario, estoque, dashboard e administracao continuam no app Android.
