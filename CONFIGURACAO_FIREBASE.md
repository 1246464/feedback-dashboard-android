# Configuração do Firebase

Este projeto usa Firebase Authentication e Realtime Database com separação por empresa.

## Estrutura principal

Os dados operacionais ficam em:

```text
/empresas/{empresaId}/...
```

Exemplos:

```text
/empresas/{empresaId}/cardapios
/empresas/{empresaId}/avaliacoes
/empresas/{empresaId}/escolhas
/empresas/{empresaId}/reservas
/empresas/{empresaId}/ingredientes
/empresas/{empresaId}/usuarios
/empresas/{empresaId}/funcionarios
```

O nó global `/usuarios/{uid}` continua existindo para login, redirecionamento e descoberta da empresa do usuário.

## Código da empresa

Ao criar uma empresa, o app gera um `codigoCadastro`.

Esse código é salvo em dois lugares:

```text
/empresas/{empresaId}/codigoCadastro
/codigosEmpresa/{codigoCadastro}
```

No cadastro de usuário, o código é obrigatório. O app valida `/codigosEmpresa/{codigo}` e grava o usuário já vinculado à empresa correta.

Para empresas antigas, use no app:

```text
Painel Administrativo -> Código da Empresa
```

Se a empresa ainda não tiver código, o app gera e salva automaticamente.

## Regras do Realtime Database

As regras ficam em:

```text
database.rules.json
```

O `firebase.json` já aponta para esse arquivo:

```json
{
  "database": {
    "rules": "database.rules.json"
  }
}
```

Para publicar:

```bash
firebase deploy --only database
```

## Migração de dados antigos

Se o banco ainda tem dados nos nós globais antigos, exporte o JSON do Realtime Database e rode:

```powershell
.\scripts\migrar-realtime-multiempresa.ps1 `
  -InputJson .\export-antigo.json `
  -OutputJson .\export-migrado.json `
  -EmpresaId principal `
  -EmpresaNome "Empresa Principal" `
  -CodigoCadastro EMPRESA123
```

Depois revise o arquivo gerado e importe no Firebase Console.

## Checklist

- Firebase Authentication habilitado.
- Realtime Database criado.
- Regras publicadas a partir de `database.rules.json`.
- Cada empresa possui `codigoCadastro`.
- Usuários novos entram usando o código da empresa.
- Dados antigos foram migrados para `/empresas/{empresaId}/...`.
