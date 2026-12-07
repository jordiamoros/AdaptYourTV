param(
 [Parameter(Mandatory=$true)][string]$TvHost,
 [Parameter(Mandatory=$true)][string]$ControlUrl,
 [string]$CleanYourTVPath
)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
if (-not $CleanYourTVPath) { $CleanYourTVPath = Join-Path (Split-Path (Get-Location).Path -Parent) 'cleanyourtv' }
$uri = [uri]$ControlUrl
if (-not $uri.IsAbsoluteUri -or $uri.Scheme -ne 'https' -or $uri.UserInfo -or $uri.AbsolutePath -ne '/' -or $uri.Query -or $uri.Fragment) { throw 'Use an HTTPS Worker origin without a path or credentials.' }
if ($TvHost -notmatch '^[a-zA-Z0-9][a-zA-Z0-9.-]*$') { throw 'Use TV hostname or IPv4 without port.' }
if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME\bin\java.exe")) { $env:JAVA_HOME = Split-Path (Split-Path (Get-Command java.exe).Source) }
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }
$wrapper = Join-Path $CleanYourTVPath 'launcher\gradlew.bat'
if (-not (Test-Path $wrapper)) { throw 'CleanYourTV Gradle wrapper not found.' }
& $wrapper -p .\android "-PtvControlBaseUrl=$($uri.GetLeftPart([System.UriPartial]::Authority))" assembleDebug
if ($LASTEXITCODE -ne 0) { throw 'No se ha compilado el agente' }
$tv = "${TvHost}:5555"
adb connect $tv
if ($LASTEXITCODE -ne 0) { throw 'No se puede conectar a la TV' }
$state = (adb -s $tv get-state | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $state -ne 'device') { throw 'ADB no autorizado o TV desconectada' }
adb -s $tv install -r .\android\app\build\outputs\apk\debug\app-debug.apk
if ($LASTEXITCODE -ne 0) { throw 'No se ha instalado el agente' }
adb -s $tv shell am start -W -n com.jordiamoros.tvagent/.MainActivity
if ($LASTEXITCODE -ne 0) { throw 'No se pudo abrir AdaptYourTV' }
$active = $false
for ($i=0; $i -lt 15; $i++) {
    $services = (adb -s $tv shell dumpsys activity services com.jordiamoros.tvagent | Out-String)
    if ($services -match 'ConnectionService' -and $services -match 'isForeground=true') { $active = $true; break }
    Start-Sleep -Seconds 1
}
if ($active) {
    Write-Host 'ConnectionService activo en primer plano. Pulsa Home para probar.'
} else {
    Write-Warning 'Servicio no confirmado. Comprueba vinculacion y permisos en la pantalla de AdaptYourTV antes de pulsar Home.'
}
