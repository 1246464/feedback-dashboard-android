# Documentação Geral do Projeto

Este arquivo consolida a visão geral do sistema, o estado atual da implementação e os principais pontos de acesso para uso e manutenção.

## 1. Visão Geral

O projeto é um aplicativo Android para gestão de cardápios, reservas, feedback, estoque e operações administrativas, com integração ao Firebase.

## 2. Funcionalidades principais

- Cadastro e autenticação de usuários
- Gestão de cardápios e reservas
- Painel administrativo
- Gestão de funcionários e cargos
- Gestão de unidades por empresa
- Integração com Firebase Realtime Database e Authentication

## 3. Melhorias recentes implementadas

### Empresas e unidades
- Suporte a empresas com múltiplas unidades
- Criação automática de unidade inicial no cadastro da empresa
- Geração automática de código para cada unidade
- Associação de funcionários a uma unidade específica
- Armazenamento dos dados de unidade em estrutura organizada no Firebase

### Administração
- Botão para gerenciar unidades no painel administrativo
- Diálogo para criar novas unidades
- Persistência de unidade no cadastro e edição de funcionários

## 4. Estrutura atual do projeto

- App Android: pasta app
- Documentação: arquivos MD na raiz do projeto
- Backend: Firebase Realtime Database, Authentication e Storage

## 5. Arquivos principais do sistema

- [README.md](README.md) — visão geral do projeto
- [MELHORIAS_UNIDADES.md](MELHORIAS_UNIDADES.md) — resumo das melhorias de unidades
- [INDICE.md](INDICE.md) — índice antigo de documentação
- [app/src/main/java/com/example/visualizadorapp/AdminActivity.java](app/src/main/java/com/example/visualizadorapp/AdminActivity.java) — painel administrativo
- [app/src/main/java/com/example/visualizadorapp/GerenciarUsuariosActivity.java](app/src/main/java/com/example/visualizadorapp/GerenciarUsuariosActivity.java) — gestão de funcionários

## 6. Como usar a documentação

- Para entender o projeto de forma geral, comece por [README.md](README.md)
- Para ver as melhorias de empresas e unidades, consulte [MELHORIAS_UNIDADES.md](MELHORIAS_UNIDADES.md)
- Para referência operacional, use os arquivos específicos restantes da pasta raiz

## 7. Validação

A compilação do projeto foi validada com sucesso com o comando:

- .\gradlew.bat :app:compileDebugJavaWithJavac

## 8. Observação

A documentação antiga foi mantida como referência histórica, mas esta página funciona como o ponto central de entrada para o entendimento do sistema.
