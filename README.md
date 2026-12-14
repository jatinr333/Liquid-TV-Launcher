# Fire TV "Family Photo" Launcher + Debloat

Local toolkit for a **Xiaomi QLED TV FX Pro 43" (Fire TV Edition, Fire OS 8)**.
It does two things, both reversible:

1. **Debloat** — disables Amazon's ad / tracking / telemetry / shopping packages with
   `pm disable-user --user 0` (nothing is uninstalled or deleted).
2. **Custom launcher** — installs [Homestead](https://github.com/Sarg338/Homestead),
   a signed, ad-free home screen that takes over the Home button and can use **your own
   family photo as its background**. Optional Windows scheduled task rotates through a
   folder of photos like a slideshow.

All commands are run from **Windows PowerShell** in this folder.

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
   size; Homestead crops them to fill the screen.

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

# 5. Install the launcher and turn on the Home-button redirect
powershell -ExecutionPolicy Bypass -File .\scripts\install-launcher.ps1

# 6. Send a family photo to the launcher background
powershell -ExecutionPolicy Bypass -File .\scripts\photos.ps1 -List
powershell -ExecutionPolicy Bypass -File .\scripts\photos.ps1

# 7. OPTIONAL: rotate through all photos in photos\ every 10 minutes
powershell -ExecutionPolicy Bypass -File .\scripts\schedule.ps1 -Minutes 10
```

Finally, on the TV press **Home**. Homestead should appear. Go to
**Settings → Background → Photo** once to select the photo as the background
(the rotation script only replaces the picture; that one selection makes it show).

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
| `install-launcher.ps1` | Downloads + SHA256-verifies Homestead, installs it, enables the Home redirect. |
| `photos.ps1 -List` | Lists photos found in `photos\`. |
| `photos.ps1` | Sends the first photo to the TV as the launcher background. |
| `photos.ps1 -Rotate` | Sends the next photo (used by the scheduler). |
| `schedule.ps1 -Minutes N` | Registers a Windows task that runs `photos.ps1 -Rotate` every N minutes. |
| `schedule.ps1 -Uninstall` | Removes that scheduled task. |
| `restore.ps1` | Undo: re-enable packages, restore accessibility, remove background. Add `-UninstallLauncher` and/or `-RemoveSchedule`. |

---

## Safety notes

- **Never-touch guard:** `lists\never-touch.txt` is checked before any package is
  disabled. Amazon's launcher, Settings, keyboard, Appstore, Live TV / HDMI inputs,
  Alexa, OTA and WebView are refused even if someone adds them to the debloat list.
- The default list in `lists\xiaomi-fx-pro-debloat.txt` is the tested 38-package list
  for Xiaomi Fire TV `AFTNE4E43F` / Fire OS 8.1.8.5 (codename `ginzaeu`), sourced from
  [CleanYourTV](https://github.com/Gathin23/cleanyourtv) (MIT). It deliberately keeps
  Alexa, casting, Prime Video, **Amazon Photos**, Kids, Live TV, OTA and the Appstore.
  If `connect.ps1` reports a different model (e.g. `AFTMA2857F`, Fire OS 7), use the
  alternative list instead:
  `debloat.ps1 -DryRun -ListFile .\lists\xiaomi-f2-fire-tv-debloat.txt`.
- Fire OS protects some packages (`pm disable-user` refuses them). Those are reported
  and skipped; nothing is "half-disabled".
- **Fire OS updates can re-enable packages and reset the Home redirect.** Re-run
  `connect.ps1`, `debloat.ps1 -Apply` and `install-launcher.ps1` after an update.
  With ADB debugging left on, Homestead's own "Re-apply after reboot" can also do
  this from the TV.
- To give the Home button back to Amazon: on the TV open Homestead →
  **Settings → Setup → Turn off the Home button**, or run `restore.ps1 -UninstallLauncher`.
- A factory reset always restores everything.

---

## Your built custom launcher: Xfire

`custom-launcher\` contains a launcher **built for this TV** (Xiaomi FX Pro 43,
Fire OS 8 / Android 11, 32-bit, 2 GB RAM): plain Java + Android framework only,
no Gradle, no AndroidX, no network permission, ~240 KB APK.

- PS5-inspired animated aurora background with 150 particles in
  near/far depth layers (Canvas, respects the system "animations off"
  setting) — selectable in Settings (**Particles** row) as drifting motes,
  falling snow, red/orange fire-ash sparkles streaming up the whole screen,
  a twinkling star field, or Off — compact dock cards that expand with a
  blue focus glow over a bottom scrim, iOS/macOS-style light clock,
  greeting/date, and PS5 menu sounds (tick on focus,
  select on open, back on close) played through the media stream so the TV
  remote volume controls them — toggle in Settings. See
  `custom-launcher\SOUNDS.md` for the source and usage note.
  App/photo loading and audio run off the main thread, and the aurora
  backdrop is pre-rendered once per screen size, so navigation stays
  responsive on 2 GB hardware.
- **Motion & photo choreography:** Ken Burns zoom/pan (1.0→1.07×) per photo,
  adaptive scrim/mote tint sampled from each photo, EXIF/filename caption
  pill, gliding focus pill with breathing glow + sheen sweep, staggered dock
  entrance, a once-per-launch startup sequence (breathing XFIRE wordmark
  with the startup sound over black, lifts away, then the aurora fades in,
  greeting/clock/date drop in staggered, top-right icon pills cascade in,
  hint rises last),
  D-pad parallax + velocity boosts in the aurora, cinematic centre-flight
  app opening, bottom-flush compact dock (no bottom gap; 112x63dp cards on
  an 8dp bottom pad), slide-in side drawers with 65% photo dim,
  iOS/macOS-style light clock with minute-flip and tiny Wi-Fi/Bluetooth/
  Private-DNS status icons under it, and a 75 s idle ambient mode (dock and
  pills fade out; only the clock numerals and aurora particles remain).
  All motion respects the system animations-off setting.
- **App selection:** focusing a dock app springs it
  to 1.15× with a slight lift, an icon-tinted PS5-style glow (the focused
  icon's dominant colour rims the icon itself and tints its shadow) and a sheen
  sweep, neighbours shrink
  to 0.96× and other cards dim to 0.82, and the dock smooth-scrolls to it.
  The aurora backdrop itself crossfades its gradient toward the focused
  app's dominant colour (PS5-style dynamic backdrop; accent caches build
  off the UI thread, debounced, so particles never stall while moving
  across the dock), with warm gold dust
  motes drifting through the upper background under a soft title vignette.
  A small chevron at the dock's top edge hints at (and flips for) the
  second row below. Long-press **OK** (or **Menu**) on a dock card opens a
  compact frosted context menu: Pin/Unpin, Move Left/Right, App Info.
  Dock icons are borderless and full-size
  (no grey card background); the wallpaper — aurora gradient, or a showing
  family photo — always stays behind the dock. Pressing OK plays a
  cinematic opening: the app icon ghosts free of its
  card and flies to the centre of the screen — growing toward the viewer,
  perspective tilt flattening out, two softer echoes trailing it as motion
  blur — through a brief electric-blue radial glow and one gentle light
  burst, then expands past the screen edges while the HUD fades, and only
  then launches the app natively.
- **Fire TV options** pill: HDMI input picker/player (own TvView, like
  other Fire TV launchers), Live TV, Fire TV Settings, Amazon Home and
  device info shortcuts tuned for Fire TV Edition sets, plus quick-toggle
  chips for Wi-Fi, Bluetooth, system animations and AdGuard Private DNS
  (toggles write system settings via the ADB-granted secure-settings
  permission; Wi-Fi falls back to the Wi-Fi settings page where Android
  refuses direct toggling).
- Family-photo slideshow: photos in `/sdcard/Pictures/Xfire/` crossfade
  every 30 sec / 1 min / 5 min / 1 hour (Settings pill, or **Menu** on the
  remote), with a separate **Auto slideshow** on/off toggle (off keeps the
  current photo as a still wallpaper). Settings → **Wallpapers** switches
  the source between **Family photos**, **Online** and **Mixed**
  (alternating), and **Online theme** picks Nature / Space / City /
  Abstract / Any. Online wallpapers come from Wallhaven's public SFW API
  (16:9, ≥1920×1080) with Lorem Picsum as a no-key fallback; three are
  prefetched at a time into the app cache (12-file cap) so the crossfade
  never waits on the network. The aurora backdrop itself has eight
  selectable **Wallpaper gradient** styles in Settings: PS5 Deep Blue
  (default), Sunset, Ocean, Northern, Ember, Slate, OLED Midnight and
  Emerald.
- Glass: the dock (both styles) and the two top capsules are frosted glass —
  the current wallpaper is downscaled and box-blurred once per photo, then
  drawn behind a tint, a top sheen and a hairline light edge, so the glass
  picks up the photo's colours without RenderEffect (Fire OS 8 is API 30).
- Dock defaults to Netflix/YouTube/Prime Video/Disney+/Spotify/Apple TV when
  installed; hold **OK** (or press **Menu**) on any dock card to open its
  context menu (Pin/Unpin, Move Left/Right, App Info). The dock is two
  rows of 7 apps: row 1 shows the first 7 apps, and pressing **Down**
  expands the next row (up to 4 rows / 28 apps; **Up** collapses one row
  at a time; apps beyond the dock stay in the All Apps drawer). Settings →
  **Dock style** switches between this PS5 strip dock and a macOS-style
  dock (centered bars, upright icons with proximity
  magnification from the baseline and floating tooltip labels; same
  two-row Down/Up behaviour). **Next Photo**,
  **Fire TV**, **Settings** and **Original Settings** are icon-only pills
  top-right (labels kept as content descriptions and shown above the
  focused pill; sliders icon for Original Settings, gear for Xfire's).
  Settings panel also has a 12-hour/24-hour clock toggle. Dock icons are
  borderless and full-size — no card or selection border; focus scales the
  icon up and reveals its label.
- Declares HOME + LEANBACK_LAUNCHER and uses its own accessibility
  `HomeKeyService` for the Fire OS 8 Home-button redirect, with boot/update
  self-heal and a Settings escape so Amazon's Settings screen can open.

Build and install:

```powershell
# one-time portable toolchain (~600 MB: JDK 21 + Android SDK into tools\)
powershell -ExecutionPolicy Bypass -File .\scripts\setup-toolchain.ps1

# build custom-launcher\out\xfire.apk (aapt2 + javac + d8 + zipalign + sign)
powershell -ExecutionPolicy Bypass -File .\custom-launcher\build.ps1

# install Xfire, grant permissions and enable its Home redirect
powershell -ExecutionPolicy Bypass -File .\scripts\install-custom-launcher.ps1

# push photos from the photos\ folder to the TV
powershell -ExecutionPolicy Bypass -File .\scripts\push-photos.ps1
```

Linux/Termux works too (`bash custom-launcher/build.sh`, needs JDK 21 +
`aapt2`/`d8`/`apksigner` and an API-35 `android.jar`), and
`.github/workflows/build.yml` builds both APKs in CI on every push —
pushing a `v*` tag publishes a GitHub release with `xfire.apk` and
`TV-Settings.apk` attached.

Edit the Java in `custom-launcher\src\com\Xfire\tvhome\` (`MainActivity`,
`AuroraView`) and re-run `build.ps1` — updates install over the old APK with the
same local signing key (`tools\xfire-debug.keystore`, keep it: a different
key cannot update in place; back it up).

> Homestead (the original scripted option) is still available via
> `scripts\install-launcher.ps1`. Pick **one** Home-button redirect at a time.

### Emulator screenshots

`scripts\emulator-shots.ps1` boots an **Android TV API 30 (x86)** AVD — the
same Android version/bitness as the FX Pro — installs Xfire with three
test photos, drives it with D-pad keyevents (focus glow, Menu settings,
option cycling, All Apps) and saves PNGs to `custom-launcher\screenshots\`,
plus crash + memory checks. Prerequisites: the emulator + TV image from
`scripts\setup-toolchain.ps1` notes below, and Google's AEHD hypervisor
driver (`accel-check` must report usable — install via
`tools\aehd\silent_install.bat` from an admin prompt if needed). First boot
on a slow CPU can take several minutes; later boots use the saved snapshot.

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\emulator-shots.ps1
```

### Latest tweaks for this TV (optional)

Checked 2026‑12‑05 against current upstream sources. The tested 38-package
list for `AFTNE4E43F` is unchanged upstream. Additionally available:

- **Optional extra debloat** (`lists\xiaomi-fx-pro-optional-v2.txt`) — 11 more
  packages verified on other Fire OS 8.1.5.8 / 7.7.1.7 devices (FireFrame +
  debloatfiretv research: `tigris`, paired shopping client, `logan`,
  `fw.metrics`, `connectivitydiag`, `recess`, printing…). Untested on this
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
ADB at all. This toolkit keeps that working and adds an ad-free home screen on top.
