# Installation / Instalación

Experimental source; build on a test environment before relying on it. Use your own Worker and TV. Never forward ADB ports to the Internet.

## Requirements / Requisitos
Git, Python 3, JDK 17, Android SDK 34, ADB, PowerShell on Windows; Cloudflare Workers, D1 and Durable Objects. Install and configure upstream CleanYourTV following its [official instructions](https://github.com/Gathin23/cleanyourtv). Keep the original Home app, existing signing key and recovery instructions. The patch depends on the source checkout; a tested upstream commit is not yet pinned. Stop on incompatible anchors; do not overwrite local changes.

## Web (your own account)
From cloudflare/:
```powershell
npx wrangler login
npx wrangler d1 create adaptyourtv
Copy-Item wrangler.example.toml wrangler.toml
# Replace database_id in the local file.
npx wrangler d1 execute adaptyourtv --remote --file=schema.sql
npx wrangler secret put ADMIN_SECRET
npx wrangler deploy
```
Set a strong random admin secret, minimum 24 characters. Keep credentials and wrangler.toml out of Git. The schema contains current tables including icons and log; on existing databases apply only missing migrations. Retain the D1 and Durable Object bindings and migration on updates. Check billing/limits in your account.

## TV
From repository root, with the upstream launcher already installed and the upstream checkout next to this repository:
```powershell
$tv = Read-Host "TV IP or hostname (no port)"
$url = Read-Host "Your HTTPS Worker origin (no path)"
powershell -ExecutionPolicy Bypass -File .\tools\update-tv.ps1 -TvHost $tv -ControlUrl $url
```
Use -CleanYourTVPath if elsewhere. The updater backs up the APK and edited sources, patches, builds and installs both apps. Keep the same signing key. For launcher-only, use -LauncherOnly and -TvHost; for agent-only use tools/install-agent.ps1 with -TvHost and -ControlUrl. Use a fresh independent pairing; before switching servers revoke the old association and clear the agent's old pairing locally. Do not reuse tokens across servers. Pair using a code from your own admin panel. Allow required permissions and verify each feature. Disable debugging when not needed. Do not uninstall or factory-reset to fix a signature mismatch. Restore from backup using upstream instructions if necessary.

## Validation / Validación
Test login, pairing, foreground service, reboot, Home reload, offline behavior, independent wallpaper intervals, CC0 photo downloads, fade, clock, Bluetooth, backups and restoration. Record exact TV model, firmware, Android/API, and upstream commit; report results via the issue template. No full Android build or real device verification of this candidate is claimed.
