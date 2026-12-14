<p align="center">
  <a href="https://github.com/jatinr333/Liquid-TV-Launcher/releases/latest">
    <img src="docs/media/hero.png" alt="Liquid TV Launcher — frosted glass Fire TV launcher" width="100%">
  </a>
</p>

<p align="center">
  <a href="https://github.com/jatinr333/Liquid-TV-Launcher/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/jatinr333/Liquid-TV-Launcher?style=for-the-badge&labelColor=0b1020&color=4cc9f0"></a>
  <a href="https://github.com/jatinr333/Liquid-TV-Launcher/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/jatinr333/Liquid-TV-Launcher/total?style=for-the-badge&labelColor=0b1020&color=7b61ff"></a>
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/github/license/jatinr333/Liquid-TV-Launcher?style=for-the-badge&labelColor=0b1020&color=22d3ee"></a>
  <a href="https://github.com/jatinr333/Liquid-TV-Launcher/stargazers"><img alt="GitHub stars" src="https://img.shields.io/github/stars/jatinr333/Liquid-TV-Launcher?style=for-the-badge&labelColor=0b1020&color=facc15"></a>
</p>

<p align="center">
  <b>Replace Amazon's ad-filled Fire TV home screen with a frosted-glass launcher that feels like a flagship OS.</b><br>
  Family photos + online wallpapers · built-in Spotify controls · 1×/2×/3× remote button mapper · 4-row dock · zero bloat.<br>
  Plain Java, no Gradle, no Play Services, no root — a ~500 KB APK.
</p>

<p align="center">
  <a href="https://github.com/jatinr333/Liquid-TV-Launcher/releases/latest/download/liquid-tv.apk"><b>⬇️ Download liquid-tv.apk</b></a>
  &nbsp;·&nbsp;
  <a href="#-install-in-60-seconds"><b>Install guide</b></a>
  &nbsp;·&nbsp;
  <a href="#-features"><b>Features</b></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/jatinr333/Liquid-TV-Launcher/issues"><b>Report a bug</b></a>
</p>

---

## ✨ Why Liquid TV

Fire TV's stock home screen is a billboard. Liquid TV Launcher turns the TV into something you actually want to look at:

- **Liquid Glass UI** — the dock, clock capsule and quick pills are real frosted glass over your wallpaper (downscaled + blurred once per photo, no `RenderEffect` needed).
- **Your photos, or the world's** — slideshow from `/sdcard/Pictures/LiquidTV/`, or curated 16:9 online wallpapers from Wallhaven (with Picsum fallback), crossfaded with Ken Burns motion and prefetched 3 at a time.
- **Spotify on the home screen** — see what's playing in Spotify, control it with the remote, and hold **OK** to search any song and play a preview right in the launcher.
- **Remote button mapper** — give any remote button its own **1× / 2× / 3×** action. Open an app, jump to inputs, Fire TV settings, media controls — works over any app.
- **PS5 or macOS dock** — two switchable dock designs, 4 expandable rows of 7 apps, long-press to pin/reorder, borderless full-bleed icons.
- **No root, no Play Services, no ads** — everything is built from scratch with the Android framework. The whole launcher is ~500 KB.

> Built for **Xiaomi QLED TV FX Pro 43" (Fire TV Edition, Fire OS 8 / Android 11, 32-bit)** and tested there; also runs on Android TV 8+ (leanback). Includes the ADB debloat toolkit used to prepare the TV.

---

## 🚀 Install in 60 seconds

**You need:** a Fire TV / Android TV on the same Wi-Fi, **ADB debugging** enabled on the TV, and `adb` on your computer.

1. **Enable ADB:** Settings → Device & Software → About → press **OK 7×** on the device name → Developer options → **ADB debugging: ON**.
2. **Download & install** the latest APK:

```bash
curl -LO https://github.com/jatinr333/Liquid-TV-Launcher/releases/latest/download/liquid-tv.apk
adb connect <TV-IP>:5555
adb install -r liquid-tv.apk
```

3. **Grant the two optional permissions** (needed for the Home-button redirect self-heal and quick toggles):

```bash
adb shell pm grant com.xfire.tvhome android.permission.WRITE_SECURE_SETTINGS
adb shell pm grant com.xfire.tvhome android.permission.READ_EXTERNAL_STORAGE
```

4. **Make it your Home screen** — enable **Liquid TV Launcher's accessibility service** (Settings → Accessibility → Liquid TV Launcher → On) and press **Home**. Or let the script do all of it:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\install-custom-launcher.ps1
```

<details>
<summary><b>Build from source (Linux / Termux / Windows)</b></summary>

```bash
# Linux / Termux — needs JDK 21 + aapt2 + d8 + apksigner + android.jar (API 35)
bash custom-launcher/build.sh
# → custom-launcher/out/liquid-tv.apk
```

```powershell
# Windows — full portable toolchain (JDK 21 + Android SDK) into tools\
powershell -ExecutionPolicy Bypass -File .\scripts\setup-toolchain.ps1
powershell -ExecutionPolicy Bypass -File .\custom-launcher\build.ps1
```

No Gradle, no AndroidX, no third-party libraries — `aapt2` + `javac` + `d8` + `zipalign` + `apksigner`. CI rebuilds both APKs on every push and publishes a GitHub Release when a `v*` tag is pushed.

</details>

<details>
<summary><b>Update in place / signing key</b></summary>

The Android package id stays `com.xfire.tvhome` on purpose so existing installs, the Home redirect and the accessibility service upgrade in place. Updates must be signed with the same key: `tools/xfire-debug.keystore` (cert SHA-256 `0b8a1879…`). Keep that file backed up — a different key cannot update over an existing install.

</details>

---

## 🎛️ Remote cheat sheet

| Button | On the home screen | Inside the Spotify card |
|---|---|---|
| **D-pad** | Move between apps / pills / music card | — |
| **OK** | Open app / activate pill | Play / pause (or open search when idle) |
| **Hold OK** | Context menu: Pin, Move Left/Right, App Info | **Search songs** |
| **◀ / ▶** (card focused) | — | Previous / next preview track |
| **Down / Up** | Expand / collapse a dock row (up to 4 rows × 7 apps) | — |
| **Menu** | Settings (or app context menu on a dock card) | — |
| **Hold Home** | Escape to Amazon's launcher (unchanged) | — |

**Settings → Remote button mapper** assigns independent **single / double / triple** tap actions to Home, All Apps, Menu, Back, D-pad, OK, Guide/TV, Settings, TV Input and media keys. Only buttons you map are intercepted; everything else passes through untouched.

---

## 🌟 Features

| | |
|---|---|
| 🧊 **Liquid Glass** | Dock (PS5 + macOS styles), clock capsule, quick pills and music card share one frosted-glass engine: pre-blurred wallpaper backdrop, top sheen, hairline light edge. |
| 🖼️ **Wallpapers** | **Family photos** (`/sdcard/Pictures/LiquidTV/`, legacy `/sdcard/Pictures/Xfire/` still read), **Online** (Wallhaven public SFW API, 16:9 ≥1080p, Picsum fallback), or **Mixed**. 3-ahead prefetch, 1.1 s crossfade, Ken Burns, 8 aurora gradients. |
| 🎵 **Spotify card** | Reads Spotify's media notification via the built-in `NowPlayingService`, controls it with media keys, and offers a keyless song search with in-launcher 30-second previews and "open in Spotify". Toggle in Settings. |
| 🎮 **Button mapper** | 1×/2×/3× taps per remote button inside `HomeKeyService`; actions include open app, All Apps, TV Inputs, Fire TV panel/settings, media keys and panels. |
| 🧱 **Dock** | 4 expandable rows × 7 apps, long-press context menu (Pin/Unpin, Move Left/Right, App Info), PS5 strip or macOS dock with proximity magnification, full-size borderless icons. |
| 🌀 **Motion** | Aurora particles (Motes / Snow / Fire ashes / Stars / Off), staggered dock entrance, cinematic app-open flight, D-pad parallax, gliding focus pill, 75 s idle ambient mode, PS5 UI sounds (toggleable, respects system animation scale). |
| 🔌 **Fire TV panel** | HDMI input picker/player (own `TvView`), Live TV, Fire TV Settings, Amazon Home, device info, plus quick toggles for Wi-Fi, Bluetooth, animations and AdGuard Private DNS. |
| 🏠 **Home redirect** | Declares HOME + LEANBACK_LAUNCHER and uses its own accessibility service `HomeKeyService` with boot/update self-heal and a Settings escape to Amazon Settings. |

---

## 🧹 Optional: Fire TV debloat toolkit

The repo also ships reversible PowerShell scripts used to prepare a Fire TV before installing Liquid TV. Nothing is uninstalled — packages are only disabled with `pm disable-user --user 0`, with a never-touch guard for Amazon launcher, Settings, keyboard, Appstore, Live TV/HDMI, Alexa, OTA and WebView.

```powershell
# One-time: download ADB, connect, save inventory, preview debloat
powershell -ExecutionPolicy Bypass -File .\scripts\bootstrap-adb.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\connect.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\debloat.ps1 -DryRun
powershell -ExecutionPolicy Bypass -File .\scripts\debloat.ps1 -Apply
```

| Script | What it does |
|---|---|
| `connect.ps1` | Connects over Wi-Fi, prints model / Fire OS version, saves `state\device.json`. |
| `inventory.ps1` | Saves system/user/disabled package lists under `state\`. |
| `debloat.ps1 -DryRun` / `-Apply` / `-Restore` | Preview, apply, or undo the tested 38-package list (`lists\xiaomi-fx-pro-debloat.txt`, for `AFTNE4E43F` / Fire OS 8.1.8.5). |
| `install-custom-launcher.ps1` | Installs `liquid-tv.apk`, grants permissions, enables the Home redirect. |
| `push-photos.ps1` | Pushes `photos\` to `/sdcard/Pictures/LiquidTV/` on the TV. |
| `tweaks.ps1 [-Apply|-Restore]` | Featured-content autoplay off, animation scale 0.5×, optional AdGuard Private DNS. |
| `restore.ps1` | Re-enable packages, restore accessibility, undo tweaks. |

**Safety notes**
- Copy `tv.conf.example.ps1` → `tv.conf.ps1` and set `TV_HOST` (git-ignored).
- Fire OS updates and app updates can clear `enabled_accessibility_services`. Re-arm over ADB:
  `settings put secure enabled_accessibility_services com.xfire.tvhome/.HomeKeyService:io.github.hatim.firestickfixer/.HijackService`
  then `settings put secure accessibility_enabled 1`.
- Factory reset always restores everything. Xiaomi Fire TVs often drop Wi-Fi ADB after reboot — toggle ADB debugging off/on and reconnect.

---

## ❓ FAQ

<details>
<summary><b>Does it need root or Google Play Services?</b></summary>

No. It is pure Java against the Android framework, no Play Services, no WebView wrappers, no third-party libraries. The optional online wallpapers and Spotify search use plain `HttpURLConnection` to public endpoints (Wallhaven, Picsum, iTunes Search).
</details>

<details>
<summary><b>How does Home-button takeover work on Fire OS 8?</b></summary>

Fire OS ignores `set-home-activity`, so the launcher runs a lightweight `AccessibilityService` (`HomeKeyService`) that brings itself forward when Home is pressed; it pairs cleanly with FireStick Fixer and self-heals after reboots/updates via the ADB-granted `WRITE_SECURE_SETTINGS`. Holding Home still lets you reach Amazon's launcher.
</details>

<details>
<summary><b>Does the Spotify card play full songs?</b></summary>

It controls the Spotify app that's installed on your TV with real media keys and mirrors its now-playing notification. Searching opens a keyless catalogue and plays 30-second previews inside the launcher, with hold-OK to open the track in Spotify. It doesn't bypass Spotify accounts or DRM.
</details>

<details>
<summary><b>Will it work on other Android TV boxes?</b></summary>

It targets Android TV / Fire OS 8+ (minSdk 26, targetSdk 30, API 30 / Android 11 binary). It was built and tested on a Xiaomi Fire TV Edition FX Pro (32-bit). If your box is API 30+ it should install; some Fire TV-only panel shortcuts may no-op on other vendors.
</details>

<details>
<summary><b>Why is the package still called `com.xfire.tvhome`?</b></summary>

The app was renamed to Liquid TV Launcher at v1.9.0. Keeping the original package id, signing key and preferences means existing installs update in place and keep their Home redirect, photos and settings.
</details>

---

## 🤝 Contributing

PRs, bug reports, icon packs and wallpaper-source ideas are welcome! Open an [issue](https://github.com/jatinr333/Liquid-TV-Launcher/issues) with your TV model + Fire OS version, or fork and send a PR. If Liquid TV Launcher made your TV feel yours again, **a star helps other Fire TV owners find it** ⭐

Related projects and credits: **FireStick Fixer** (Home hijack companion, package `io.github.hatim.firestickfixer`), [Homestead](https://github.com/Sarg338/Homestead) (the original launcher scripts still in `scripts\`), [Wallhaven](https://wallhaven.cc) + [Lorem Picsum](https://picsum.photos) (wallpapers), and the iTunes Search API (song previews).

## 📄 License

Code is [MIT](LICENSE). PlayStation 5 UI sound excerpts in `custom-launcher/res/raw` are included for personal, non-commercial use only — see [`custom-launcher/SOUNDS.md`](custom-launcher/SOUNDS.md).

<p align="center">
  <sub>Made with too much love for the perfect TV home screen. Not affiliated with Amazon, Google, Spotify or Sony.</sub>
</p>
