param(
    [Parameter(Mandatory = $true)]
    [string]$InputJson,

    [Parameter(Mandatory = $true)]
    [string]$OutputJson,

    [string]$EmpresaId = "principal",
    [string]$EmpresaNome = "Empresa Principal",
    [string]$CodigoCadastro = ""
)

$ErrorActionPreference = "Stop"

function Normalize-Code([string]$value) {
    if ([string]::IsNullOrWhiteSpace($value)) {
        $suffix = [guid]::NewGuid().ToString("N").Substring(0, 6).ToUpperInvariant()
        return "EMP$suffix"
    }
    return ($value.ToUpperInvariant() -replace "[^A-Z0-9]", "")
}

function Ensure-ObjectProperty($object, [string]$name) {
    if ($null -eq $object.$name) {
        $object | Add-Member -NotePropertyName $name -NotePropertyValue ([pscustomobject]@{})
    }
    return $object.$name
}

function Set-ObjectProperty($object, [string]$name, $value) {
    if ($object.PSObject.Properties.Name -contains $name) {
        $object.$name = $value
    } else {
        $object | Add-Member -NotePropertyName $name -NotePropertyValue $value
    }
}

$resolvedInput = Resolve-Path -LiteralPath $InputJson
$json = Get-Content -LiteralPath $resolvedInput -Raw | ConvertFrom-Json

$empresaIdNormalizado = if ([string]::IsNullOrWhiteSpace($EmpresaId)) { "principal" } else { $EmpresaId.Trim() }
$empresaNomeNormalizado = if ([string]::IsNullOrWhiteSpace($EmpresaNome)) { "Empresa Principal" } else { $EmpresaNome.Trim() }
$codigoNormalizado = Normalize-Code $CodigoCadastro

$empresas = Ensure-ObjectProperty $json "empresas"
$empresa = Ensure-ObjectProperty $empresas $empresaIdNormalizado

Set-ObjectProperty $empresa "id" $empresaIdNormalizado
Set-ObjectProperty $empresa "nome" $empresaNomeNormalizado
Set-ObjectProperty $empresa "ativo" $true
Set-ObjectProperty $empresa "codigoCadastro" $codigoNormalizado

$nodesToMove = @(
    "cardapios",
    "cardapios_turno",
    "avaliacoes",
    "escolhas",
    "reservas",
    "ingredientes",
    "tarefasPreparo",
    "passagemTurno",
    "mudancas_cardapio",
    "sugestoes",
    "comentarios",
    "listaCompras",
    "movimentacoesEstoque",
    "planejamentoDesperdicio",
    "notifications"
)

foreach ($node in $nodesToMove) {
    if ($null -ne $json.$node) {
        Set-ObjectProperty $empresa $node $json.$node
    }
}

if ($null -ne $json.configuracoes) {
    $empresaConfig = Ensure-ObjectProperty $empresa "configuracoes"
    if ($null -ne $json.configuracoes.plantaoReferencia) {
        Set-ObjectProperty $empresaConfig "plantaoReferencia" $json.configuracoes.plantaoReferencia
    }
    if ($null -ne $json.configuracoes.mensagemDoDia) {
        Set-ObjectProperty $empresaConfig "mensagemDoDia" $json.configuracoes.mensagemDoDia
    }
}

if ($null -ne $json.usuarios) {
    $usuariosEmpresa = Ensure-ObjectProperty $empresa "usuarios"
    foreach ($prop in $json.usuarios.PSObject.Properties) {
        $usuario = $prop.Value
        Set-ObjectProperty $usuario "empresaId" $empresaIdNormalizado
        Set-ObjectProperty $usuario "empresaNome" $empresaNomeNormalizado
        Set-ObjectProperty $usuario "codigoCadastro" $codigoNormalizado
        Set-ObjectProperty $usuariosEmpresa $prop.Name $usuario
    }
}

if ($null -ne $json.funcionarios) {
    $funcionariosEmpresa = Ensure-ObjectProperty $empresa "funcionarios"
    foreach ($prop in $json.funcionarios.PSObject.Properties) {
        $funcionario = $prop.Value
        Set-ObjectProperty $funcionario "empresaId" $empresaIdNormalizado
        Set-ObjectProperty $funcionario "empresaNome" $empresaNomeNormalizado
        Set-ObjectProperty $funcionariosEmpresa $prop.Name $funcionario
    }
}

$codigosEmpresa = Ensure-ObjectProperty $json "codigosEmpresa"
$codigoNode = [pscustomobject]@{
    empresaId = $empresaIdNormalizado
    empresaNome = $empresaNomeNormalizado
    ativo = $true
    migradoEm = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
}
Set-ObjectProperty $codigosEmpresa $codigoNormalizado $codigoNode

$json | ConvertTo-Json -Depth 100 | Set-Content -LiteralPath $OutputJson -Encoding UTF8

Write-Output "Migração concluída."
Write-Output "Empresa: $empresaNomeNormalizado ($empresaIdNormalizado)"
Write-Output "Código de cadastro: $codigoNormalizado"
Write-Output "Arquivo gerado: $OutputJson"
