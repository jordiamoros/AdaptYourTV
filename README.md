# AdaptYourTV — experimental beta

[Español](README.es.md) · [Installation](INSTALLATION.md) · [Security](SECURITY.md) · [Contributing](CONTRIBUTING.md) · [Changelog](CHANGELOG.md)

Self-hosted Android TV administration and customization extending the independent [CleanYourTV](https://github.com/Gathin23/cleanyourtv) launcher. Web 0.3.27 / Agent 0.4.8 (release candidate; not yet built or validated). No shared maintainer server.

Features: web theme editor, custom app icons, dock and layout, online CC0 photo rotation using Openverse (StockSnap/Flickr), two-second wallpaper crossfade, clock screensaver, Bluetooth controls where permitted, device inventory, CPU/RAM/storage telemetry subject to platform permissions, configuration backups and seven-day communication log. Preview is approximate; backups cover configuration only. No arbitrary remote shell. Privileged package actions generate local ADB commands; Shizuku is not integrated.

## Compatibility
Development baseline: Sony BRAVIA ATV3 4K, Android TV 9 (API 28). Earlier builds have been tested there; the current release candidate requires a fresh build and device validation. The upstream [device reports](https://github.com/Gathin23/cleanyourtv/tree/main/docs/devices) are useful but do not certify AdaptYourTV.

| Device / OS | AdaptYourTV status |
|---|---|
| Sony BRAVIA Android TV 9 | Partially tested development baseline |
| Sony Google TV, TCL, Philips, Xiaomi, Hisense Android TV, NVIDIA Shield | Not tested; community reports welcome |
| Samsung Tizen, LG webOS, Hisense VIDAA, Roku | Unsupported (not Android TV) |

Android API 28 minimum for the agent; theme file writing is currently restricted to Android 9. Newer Android versions may restrict storage, boot, Bluetooth and background services. Do not assume compatibility from installation alone. Keep the stock launcher and recovery options; no root or mass debloat required.

## Architecture
Browser → your HTTPS Cloudflare Worker → D1 + Durable Object → Android agent (HTTPS/WSS) → locally patched CleanYourTV. A computer is needed for installation and privileged local ADB actions, not routine supported customization.

## Credits
CleanYourTV by Gathin and contributors (MIT). Retain upstream notices and the Outfit font license. AdaptYourTV is independent, AI-assisted development under human direction. Not endorsed by Sony, Google, Cloudflare or CleanYourTV. [Third-party notices](docs/THIRD_PARTY_ICONS.md). [License](LICENSE).
