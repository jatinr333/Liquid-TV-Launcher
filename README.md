# Liquid TV Launcher + Fire TV Debloat

Local toolkit for a **Xiaomi QLED TV FX Pro 43" (Fire TV Edition, Fire OS 8)**.
It does two things, both reversible:

1. **Debloat** — disables Amazon's ad / tracking / telemetry / shopping packages with
   `pm disable-user --user 0` (nothing is uninstalled or deleted).
2. **Liquid TV Launcher** — a custom, ad-free home screen built in this repo
   (`custom-launcher/`) that takes over the Home button, shows your own family
   photos or online wallpapers with a frosted-glass dock, and can remap remote
   buttons (1× / 2× / 3× taps) — all with no Gradle and no third-party libraries.

All PowerShell commands are run from **Windows PowerShell** in this folder.

---

## Before you start (on the TV)

1. **Settings → Device & Software → About** → highlight the device name and press
   Select/OK **7 times**. Developer options appears.
2. **Developer options → ADB debugging: ON**.
3. Note the TV's **IP address** (About → Network, or your router's device list).
4. The PC and TV must be on the **same Wi‑Fi/network**.
5. When the PC first connects, accept the **"Allow USB debugging?"** prompt on the TV
   (tick "Always allow from this computer" if offered).

> Xiaomi Fire TVs often stop ADB listening after a reboot. If a later command says
> "device offline", toggle **ADB debugging off and on again** on the TV and re-run
> `scripts\connect.ps1`.

---

## One-time setup on this PC

1. Copy **`tv.conf.example.ps1`** to **`tv.conf.ps1`**, then set `TV_HOST` to
   your TV's IP (e.g. `192.168.1.50`). (`tv.conf.ps1` is git-ignored so your
   real TV IP is never committed.)
2. Put a few family photos (JPEG/PNG) into the **`photos\`** folder. They can be any
   size; the launcher crops them to fill the screen.

Then, from this folder, in PowerShell:

```powershell
# 1. Download Google's ADB (platform-tools) — no Java/SDK needed
powershell -ExecutionPolicy Bypass -File .\scripts\bootstrap-adb.ps1

# 2. Connect and identify the TV (writes state\device.json)
powershell -ExecutionPolicy Bypass -File .\scripts\connect.ps1

# 3. Save a package inventory for reference / troubleshooting
powershell -ExecutionPolicy Bypass -File .\scripts\inventory.ps1

# 4. See exactly what the debloat would do, then apply it
powershell -ExecutionPolicy Bypass -File .\scripts\debloat.ps1 -DryRun
powershell -ExecutionPolicy Bypass -File .\scripts\debloat.ps1 -Apply

# 5. Install Liquid TV Launcher and turn on the Home-button redirect
powershell -ExecutionPolicy Bypass -File .\scripts\install-custom-launcher.ps1

# 6. Push family photos to the launcher background
powershell -ExecutionPolicy Bypass -File .\scripts\push-photos.ps1
```

Finally, on the TV press **Home**. Liquid TV Launcher should appear.

---

## Commands reference

| Script | What it does |
|---|---|
| `bootstrap-adb.ps1` | Downloads `tools\platform-tools\adb.exe` from Google and verifies it. |
| `connect.ps1` | Connects over Wi-Fi, prints model / Fire OS version, saves `state\device.json`. |
| `inventory.ps1` | Saves system/user/disabled package lists under `state\`. |
| `debloat.ps1 -DryRun` | Shows what would be disabled. **Default mode — no changes.** |
| `debloat.ps1 -Apply` | Disables the tested packages, logging each to `state\disabled.txt`. |
| `debloat.ps1 -Restore` | Re-enables everything logged in `state\disabled.txt`. |
| `install-custom-launcher.ps1` | Installs Liquid TV Launcher, grants permissions, enables the Home redirect. |
| `push-photos.ps1` | Pushes `photos\` to `/sdcard/Pictures/LiquidTV/` on the TV. |
| `photos.ps1` | Legacy Homestead photo pusher for `install-launcher.ps1`. |
| `restore.ps1` | Undo: re-enable packages, restore accessibility, remove background. |

---

## Safety notes

- **Never-touch guard:** `lists\never-touch.txt` is checked before any package is
  disabled. Amazon's launcher, Settings, keyboard, Appstore, Live TV / HDMI inputs,
  Alexa, OTA and WebView are refused even if someone adds them to the debloat list.
- The default list in `lists\xiaomi-fx-pro-debloat.txt` is the tested 38-package list
  for Xiaomi Fire TV `AFTNE4E43F` / Fire OS 8.1.8.5 (codename `ginzaeu`), sourced from
  [CleanYourTV](https://github.com/Gathin23/cleanyourtv) (MIT). It deliberately keeps
  Alexa, casting, Prime Video, **Amazon Photos**, Kids, Live TV, OTA and the Appstore.
- Fire OS protects some packages (`pm disable-user` refuses them). Those are reported
  and skipped; nothing is "half-disabled".
- **Fire OS updates and app updates can clear `enabled_accessibility_services`.** Re-arm
  the Home redirect over ADB:
  `settings put secure enabled_accessibility_services com.xfire.tvhome/.HomeKeyService:io.github.hatim.firestickfixer/.HijackService`
  then `settings put secure accessibility_enabled 1`.
- A factory reset always restores everything.

---

## Your built custom launcher: Liquid TV Launcher

`custom-launcher\` contains **Liquid TV Launcher**, built for this TV (Xiaomi FX Pro 43,
Fire OS 8 / Android 11, 32-bit, 2 GB RAM): plain Java + Android framework only,
no Gradle, no AndroidX, ~330 KB APK. GitHub:
[`jatinr333/Liquid-TV-Launcher`](https://github.com/jatinr333/Liquid-TV-Launcher).

- **Liquid Glass everywhere:** dock (both PS5 and macOS styles) and the top
  clock / quick-pill capsules are frosted glass. The current wallpaper is downscaled
  and box-blurred once per photo, then drawn behind an accent tint, a top sheen and a
  hairline light edge (no `RenderEffect` needed — Fire OS 8 is API 30).
- **Upper layout:** clock, date and status icons sit in a frosted capsule top-left;
  the quick pills sit in a matching capsule top-right. The greeting and hint lines
  are gone, and ambient mode keeps the clock capsule whole.
- **Wallpapers:** *Family photos* from `/sdcard/Pictures/LiquidTV/` (the old
  `/sdcard/Pictures/Xfire/` folder is still read too), **Online** (Wallhaven's public
  SFW API — 16:9, ≥1920×1080 — with Lorem Picsum as a no-key fallback), or **Mixed**
  alternating both. Three wallpapers are prefetched into the app cache at a time so
  the 1.1 s crossfade + Ken Burns never waits on the network. Settings rows:
  **Wallpapers**, **Online theme** (Nature / Space / City / Abstract / Any),
  **Family photos slideshow** (Off / 30 sec / 1 min / 5 min / 1 hour) and
  **Auto slideshow**. Eight **Wallpaper gradient** styles for the aurora backdrop.
- **Remote button mapper (1× / 2× / 3×):** Settings → **Remote button mapper**.
  Choose any remote button (Home, All Apps, Menu, Back, D-pad Up/Down/Left/Right,
  OK, Guide/TV, Settings, TV Input, Play/Pause, Next, Previous) and assign
  independent **Single tap**, **Double tap** and **Triple tap** actions: None,
  Liquid TV Home, Liquid TV Settings, All Apps, TV Inputs, Fire TV panel, Fire TV
  Settings, Back, Notifications, Recent apps, Play / Pause, Next track, Previous
  track, or **Launch app…** (any installed app). Handled inside the existing
  `HomeKeyService` accessibility service, so it works over any app. Only mapped
  buttons are intercepted — D-pad navigation passes straight through by default.
  When 2× or 3× is set, a single tap waits ~0.42 s so the sequence can be detected.
  Holding Home still leaves Amazon's launcher in front.
- **Spotify music player on the home screen:** a frosted-glass music card sits under
  the clock capsule (Settings → **Spotify player** switches it On/Off). It shows
  what the Spotify app is playing (title, artist, album art, read from Spotify's
  media notification via the built-in `NowPlayingService`) and controls it with the
  remote: **OK** = play/pause, **◀ / ▶** = previous/next track. **Hold OK** opens
  the song search overlay (system TV keyboard, no account or API key needed —
  iTunes Search API): pick a result and the 30-second preview plays inside the
  launcher with album art, auto-advancing through the result list; hold OK on a
  result to open that song in the installed Spotify app. If the notification
  listener cannot be self-enabled on the firmware, the card still works in its
  idle / in-app preview mode and the media keys still control Spotify.
- **Dock:** 4 rows of 7 apps; **Down** expands the next row (up to 28 apps), **Up**
  collapses one row, extras live in the All Apps drawer. Long-press **OK** (or
  **Menu**) on a dock card opens its context menu (Pin/Unpin, Move Left/Right,
  App Info). Settings → **Dock style** switches between the PS5 strip dock and the
  macOS dock (centered frosted bars, proximity magnification, floating labels).
  Dock icons are borderless and full-size.
- **Motion:** animated aurora particles (Motes / Snow / Fire ashes / Stars / Off),
  Ken Burns photo pan/zoom, photo-tinted scrim and motes, gliding focus pill with
  sheen, staggered dock entrance, cinematic app-opening flight, D-pad parallax,
  75 s idle ambient mode, and PS5 menu sounds (toggle in Settings). All motion
  respects the system animations-off setting.
- **Fire TV options** pill: HDMI input picker/player (own TvView), Live TV, Fire TV
  Settings, Amazon Home and device info shortcuts, plus quick-toggle chips for
  Wi-Fi, Bluetooth, system animations and AdGuard Private DNS (via the ADB-granted
  `WRITE_SECURE_SETTINGS` permission).
- **Home redirect:** declares HOME + LEANBACK_LAUNCHER and uses its own accessibility
  `HomeKeyService` for the Fire OS 8 Home-button redirect, with boot/update
  self-heal, a Settings escape so Amazon's Settings screen can open, and the button
  mapper built in.

Build and install:

```powershell
# one-time portable toolchain (~600 MB: JDK 21 + Android SDK into tools\)
powershell -ExecutionPolicy Bypass -File .\scripts\setup-toolchain.ps1

# build custom-launcher\out\liquid-tv.apk (aapt2 + javac + d8 + zipalign + sign)
powershell -ExecutionPolicy Bypass -File .\custom-launcher\build.ps1

# install Liquid TV Launcher, grant permissions and enable its Home redirect
powershell -ExecutionPolicy Bypass -File .\scripts\install-custom-launcher.ps1

# push photos from the photos\ folder to the TV
powershell -ExecutionPolicy Bypass -File .\scripts\push-photos.ps1
```

Linux/Termux works too (`bash custom-launcher/build.sh`, needs JDK 21 +
`aapt2`/`d8`/`apksigner` and an API-35 `android.jar`), and
`.github/workflows/build.yml` builds both APKs in CI on every push —
pushing a `v*` tag publishes a GitHub release with `liquid-tv.apk` and
`TV-Settings.apk` attached.

Edit the Java in `custom-launcher/src/com/xfire/tvhome/` (`MainActivity`,
`AuroraView`, `GlassDrawable`, `WallpaperSource`, `ButtonMapper`,
`HomeKeyService`) and re-run the build — updates install over the old APK with the
same local signing key (`tools/xfire-debug.keystore`, keep it: a different key
cannot update in place; back it up). The Android package id stays
`com.xfire.tvhome` on purpose so existing installs and the Home redirect
upgrade in place.

> Homestead (the original scripted option) is still available via
> `scripts\install-launcher.ps1`. Pick **one** Home-button redirect at a time.

### Emulator screenshots

`scripts\emulator-shots.ps1` boots an **Android TV API 30 (x86)** AVD — the same
Android version/bitness as the FX Pro — installs Liquid TV Launcher with three test
photos, drives it with D-pad keyevents and saves PNGs to `custom-launcher\screenshots\`,
plus crash + memory checks.

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\emulator-shots.ps1
```

### Latest tweaks for this TV (optional)

- **Optional extra debloat** (`lists\xiaomi-fx-pro-optional-v2.txt`) — 11 more
  packages verified on other Fire OS 8.1.5.8 / 7.7.1.7 devices. Untested on this
  exact model, so it is **not** in the default list:
  `debloat.ps1 -DryRun -ListFile .\lists\xiaomi-fx-pro-optional-v2.txt`
- **Settings tweaks** (`scripts\tweaks.ps1`, backs up previous values first):
  featured-content autoplay off, animation scales 0.5×, and optional
  `-PrivateDns` (AdGuard system-wide ad/tracker blocking):
  `tweaks.ps1` (preview) · `tweaks.ps1 -Apply` · `tweaks.ps1 -Restore`

Manual FX Pro tips: Filmmaker mode for movies, Game mode + motion smoothing
(MEMC) off for lowest input lag, and re-toggle ADB debugging after every
reboot (Xiaomi sets stop network ADB until you do).

---

## Why not just a screensaver?

Amazon Photos can show family photos whenever the TV is idle
(**Settings → Display & Sounds → Screensaver → Amazon Photos → your album**) with no
ADB at all. Liquid TV Launcher goes further: it replaces the home screen itself
with your photos, online wallpapers, apps and remote shortcuts.
