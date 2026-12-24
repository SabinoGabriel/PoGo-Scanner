$ErrorActionPreference = 'Stop'
$base = (Resolve-Path (Join-Path $PSScriptRoot '..\.build-tools')).Path
$env:JAVA_HOME = "$base\jdk-17.0.21.1+2"
$env:ANDROID_HOME = "$base\sdk"
$env:GRADLE_USER_HOME = "$base\gradle-home"
$env:ANDROID_USER_HOME = "$base\android-user"
Push-Location $PSScriptRoot
try {
    & "$base\gradle-8.9\bin\gradle.bat" :app:testDebugUnitTest :app:assembleDebug --console plain
    if ($LASTEXITCODE -ne 0) { throw 'Falha na compilacao ou nos testes.' }
    Copy-Item -LiteralPath 'app\build\outputs\apk\debug\app-debug.apk' -Destination 'IV-de-bolso.apk'
} finally {
    Pop-Location
}
