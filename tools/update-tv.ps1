param(
 [Parameter(Mandatory=$true)][string]$TvHost,
 [string]$ControlUrl,
 [string]$CleanYourTVPath,
 [switch]$LauncherOnly
)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$base = (Get-Location).Path
$original = $CleanYourTVPath
if (-not $original) { $original = Join-Path (Split-Path $base -Parent) 'cleanyourtv' }
$original = (Resolve-Path $original).Path
if ($TvHost -notmatch '^[a-zA-Z0-9][a-zA-Z0-9.-]*$') { throw 'Use TV hostname or IPv4 without port.' }
if (-not $LauncherOnly) {
 if (-not $ControlUrl) { throw 'ControlUrl required for agent installation.' }
 $uri = [uri]$ControlUrl
 if (-not $uri.IsAbsoluteUri -or $uri.Scheme -ne 'https' -or $uri.UserInfo -or $uri.AbsolutePath -ne '/' -or $uri.Query -or $uri.Fragment) { throw 'Use an HTTPS Worker origin without a path or credentials.' }
}
$tv = "${TvHost}:5555"
if (-not (Test-Path "$original\launcher\gradlew.bat")) { throw 'No se encuentra el repositorio original' }
if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME\bin\java.exe")) { $env:JAVA_HOME = Split-Path (Split-Path (Get-Command java.exe).Source) }
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }
adb connect $tv
if ($LASTEXITCODE -ne 0) { throw 'No se ha conectado al televisor' }
$state = (adb -s $tv get-state | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $state -ne 'device') { throw 'TV desconectada o ADB no autorizado' }
$backup = Join-Path (Split-Path $base -Parent) ("backup-launcher-"+(Get-Date -Format yyyyMMdd-HHmmss))
New-Item -ItemType Directory -Path $backup | Out-Null
$apk = (adb -s $tv shell pm path com.gathin.tvhome | Select-Object -First 1).Trim() -replace '^package:', ''
if (-not $apk) { throw 'No se encuentra el launcher actual' }
adb -s $tv pull $apk "$backup\launcher.apk"
if ($LASTEXITCODE -ne 0) { throw 'No se pudo guardar la copia del APK' }
$src = "$original\launcher\app\src\main\java\com\gathin\tvhome"
foreach ($f in @('MainActivity.java','AppAdapter.java','Config.java','WallpaperPlayer.java','ClockScene.java')) { Copy-Item "$src\$f" "$backup\$f" }
Copy-Item "$original\launcher\app\src\main\AndroidManifest.xml" "$backup\AndroidManifest.xml"
if (Test-Path "$src\CcOnlineWallpaper.java") { Copy-Item "$src\CcOnlineWallpaper.java" "$backup\CcOnlineWallpaper.java" }
if (Test-Path "$src\CcBluetooth.java") { Copy-Item "$src\CcBluetooth.java" "$backup\CcBluetooth.java" }
if (Test-Path "$src\CcWallpaperFade.java") { Copy-Item "$src\CcWallpaperFade.java" "$backup\CcWallpaperFade.java" }
python "$base\tools\patch_launcher.py" $original
if ($LASTEXITCODE -ne 0) { throw 'Parche incompatible; no se ha instalado nada' }
& "$original\launcher\build-and-install.ps1" -TvHost $TvHost -StockLauncher none
if ($LASTEXITCODE -ne 0) { throw 'No se ha actualizado el launcher' }
Set-Location $base
if (-not $LauncherOnly) {
    & "$base\tools\install-agent.ps1" -TvHost $TvHost -ControlUrl $ControlUrl -CleanYourTVPath $original
    if ($LASTEXITCODE -ne 0) { throw 'No se ha actualizado el agente' }
} else { Write-Host 'Solo launcher: agente sin cambios.' }
adb -s $tv shell am start -n com.gathin.tvhome/.MainActivity
Write-Host "Copia de seguridad: $backup"
Write-Host 'Actualización instalada sin reiniciar la TV. Prueba fondo, columnas y dock desde la web.'
