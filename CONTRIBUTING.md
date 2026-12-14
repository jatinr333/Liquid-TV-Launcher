# Contributing to Liquid TV Launcher

Thanks for wanting to make Fire TV better! Issues and PRs are welcome.

## Quick start

1. Fork the repo and create a branch from `main`.
2. Build the launcher:
   - Linux / Termux: `bash custom-launcher/build.sh` → `custom-launcher/out/liquid-tv.apk`
   - Windows: `powershell -ExecutionPolicy Bypass -File .\custom-launcher\build.ps1`
3. Install on a TV or emulator with `adb install -r custom-launcher/out/liquid-tv.apk`.
4. Open a PR describing what changed and which TV / Fire OS version you tested on.

## Ground rules

- No Gradle, no AndroidX, no third-party dependencies — plain Java + Android framework only.
- Keep the Android package id `com.xfire.tvhome` and the `PREFS = "xfire"` preference file so updates stay in place.
- UI motion should be smooth (spring/decelerate), never abrupt or flickery.
- Test D-pad navigation, because that is how most people use a TV.
- Never commit your TV's IP (`tv.conf.ps1`), `state/` logs or `tools/android-sdk/`.

## Reporting bugs

Include your TV model, Fire OS / Android version, launcher version, and (if possible) `adb logcat` output. Use the issue templates — they ask for exactly that.
