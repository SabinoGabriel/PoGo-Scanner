[CmdletBinding()]
param([string]$GradlePath = 'gradle')

$ErrorActionPreference = 'Stop'
$gradle = Get-Command -Name $GradlePath -CommandType Application -ErrorAction SilentlyContinue |
    Select-Object -First 1
if (-not $gradle) {
    throw 'Gradle 8.9 nao encontrado. Configure o PATH ou use -GradlePath. Consulte CONTRIBUTING.md.'
}

Push-Location -LiteralPath $PSScriptRoot
try {
    & $gradle.Source ':app:testDebugUnitTest' ':app:assembleDebug' '--console' 'plain'
    if ($LASTEXITCODE -ne 0) { throw "O Gradle falhou com o codigo $LASTEXITCODE." }
    $apk = Join-Path $PSScriptRoot 'app\build\outputs\apk\debug\app-debug.apk'
    if (-not (Test-Path -LiteralPath $apk -PathType Leaf)) { throw "APK nao encontrado em $apk" }
    Write-Output "APK de teste: $apk"
} finally {
    Pop-Location
}
