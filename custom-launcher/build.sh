#!/usr/bin/env bash
# Build a Liquid TV Launcher-family APK with raw SDK tools (no Gradle) — Linux port of
# build.ps1. Works with a stock Android SDK (Linux x86_64) and with
# Termux/aarch64 (pkg install openjdk-21 aapt2 apksigner d8), where the SDK's
# native zipalign/aapt2 binaries cannot run.
#
# Usage:
#   custom-launcher/build.sh                          # Liquid TV -> out/liquid-tv.apk
#   custom-launcher/build.sh settings-app TV-Settings.apk
#   (Termux: invoke as `bash custom-launcher/build.sh` — /usr/bin/env differs)
#
# Inputs (first hit wins):
#   javac/jar/keytool  $JAVA_HOME/bin, repo tools/jdk21/bin, then $PATH
#   aapt2              tools/android-sdk/build-tools/35.0.0, then $PATH
#   d8, apksigner      tools/android-sdk/build-tools/35.0.0, then $PATH
#   zipalign           native binary if present, else scripts/zipalign.py
#   android.jar        $ANDROID_JAR, tools/android-sdk/platforms/android-35,
#                      $ANDROID_HOME/$ANDROID_SDK_ROOT platforms/android-35
#   signing key        tools/xfire-debug.keystore (generated if missing —
#                      copy your Windows one here to update the TV in place)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(dirname "$SCRIPT_DIR")"
PROJ="${1:-$SCRIPT_DIR}"
case "$PROJ" in /*) ;; *) PROJ="$(cd "$ROOT/$PROJ" && pwd)" ;; esac
APK_NAME="${2:-liquid-tv.apk}"

# Tool root: repo tools/ first, then ANDROID_SDK_ROOT/ANDROID_HOME (CI, or a
# system SDK install). Probed for build-tools 35.0.0 wherever it lives.
SDK_ROOT=""
for cand in "$ROOT/tools/android-sdk" "${ANDROID_SDK_ROOT:-}" "${ANDROID_HOME:-}"; do
    [ -n "$cand" ] && [ -d "$cand/build-tools/35.0.0" ] && SDK_ROOT="$cand" && break
done
[ -z "$SDK_ROOT" ] && SDK_ROOT="$ROOT/tools/android-sdk"
BT_DIR=""; [ -d "$SDK_ROOT/build-tools/35.0.0" ] && BT_DIR="$SDK_ROOT/build-tools/35.0.0"
JDK_DIR=""
[ -n "${JAVA_HOME:-}" ] && JDK_DIR="$JAVA_HOME"
[ -x "$ROOT/tools/jdk21/bin/javac" ] && JDK_DIR="$ROOT/tools/jdk21"
[ -n "$JDK_DIR" ] && JDK_DIR="$(cd "$JDK_DIR" && pwd)"
if [ -n "$JDK_DIR" ]; then
    JAVAC="$JDK_DIR/bin/javac"; JAR="$JDK_DIR/bin/jar"; KEYTOOL="$JDK_DIR/bin/keytool"
else
    JAVAC="$(command -v javac)"; JAR="$(command -v jar)"; KEYTOOL="$(command -v keytool)"
fi

pick() { # pick <name> : tool dir first, then PATH
    if [ -n "$BT_DIR" ] && [ -e "$BT_DIR/$1" ]; then echo "$BT_DIR/$1";
    elif [ -e "$BT_DIR/$1.bat" ]; then echo "$BT_DIR/$1.bat";
    else command -v "$1"; fi
}
AAPT2="$(pick aapt2)"; D8="$(pick d8)"; APKSIGNER="$(pick apksigner)"

ANDROID_JAR="${ANDROID_JAR:-}"
for cand in "$ANDROID_JAR" "$SDK_ROOT/platforms/android-35/android.jar" \
           "${ANDROID_HOME:-}/platforms/android-35/android.jar" \
           "${ANDROID_SDK_ROOT:-}/platforms/android-35/android.jar"; do
    [ -n "$cand" ] && [ -f "$cand" ] && ANDROID_JAR="$cand" && break
done

BUILD="$PROJ/build"; OUT="$PROJ/out"
KEYSTORE="$ROOT/tools/xfire-debug.keystore"
APK="$OUT/$APK_NAME"
# Native zipalign when the SDK has one (CI/Linux x86_64), else PATH, else
# scripts/zipalign.py (Termux/aarch64 has no native zipalign).
ZIPALIGN=""
[ -n "$BT_DIR" ] && [ -e "$BT_DIR/zipalign" ] && ZIPALIGN="$BT_DIR/zipalign"
[ -z "$ZIPALIGN" ] && ZIPALIGN="$(command -v zipalign || true)"

for pair in "javac:$JAVAC" "jar:$JAR" "keytool:$KEYTOOL" "aapt2:$AAPT2" \
            "d8:$D8" "apksigner:$APKSIGNER" "android.jar:$ANDROID_JAR"; do
    tool="${pair%%:*}"; path="${pair#*:}"
    [ -n "$path" ] && [ -e "$path" ] || {
        echo "Missing $tool ($path)." >&2
        echo "Termux: pkg install openjdk-21 aapt2 apksigner d8" >&2
        echo "SDK:  run scripts/setup-toolchain.ps1 (Windows) or point ANDROID_HOME/ANDROID_JAR at a platform install." >&2
        exit 1; }
done

run() { echo "== $1"; shift; "$@"; }
rm -rf "$BUILD"; mkdir -p "$BUILD" "$OUT"

run "aapt2 compile resources" "$AAPT2" compile --dir "$PROJ/res" -o "$BUILD/res.zip"

run "aapt2 link APK" "$AAPT2" link -o "$BUILD/app-unsigned.apk" -I "$ANDROID_JAR" \
    --manifest "$PROJ/AndroidManifest.xml" "$BUILD/res.zip" \
    --min-sdk-version 26 --target-sdk-version 30 \
    --java "$BUILD/gen" --auto-add-overlay

mapfile -t SOURCES < <(find "$PROJ/src" "$BUILD/gen" -name '*.java' 2>/dev/null)
[ "${#SOURCES[@]}" -gt 0 ] || { echo "No Java sources found under src\\" >&2; exit 1; }

run "javac" "$JAVAC" -encoding UTF-8 -source 8 -target 8 \
    -classpath "$ANDROID_JAR" -d "$BUILD/classes" "${SOURCES[@]}"

mkdir -p "$BUILD/dex"
run "jar classes" "$JAR" cf "$BUILD/classes.jar" -C "$BUILD/classes" .
run "d8 dex" "$D8" --min-api 26 --lib "$ANDROID_JAR" --output "$BUILD/dex" "$BUILD/classes.jar"

cp "$BUILD/app-unsigned.apk" "$BUILD/app-with-dex.apk"
run "jar classes.dex into APK" "$JAR" uf "$BUILD/app-with-dex.apk" -C "$BUILD/dex" classes.dex

if [ -n "$ZIPALIGN" ]; then
    run "zipalign" "$ZIPALIGN" -p -f 4 "$BUILD/app-with-dex.apk" "$BUILD/app-aligned.apk"
else
    run "zipalign (python)" python3 "$ROOT/scripts/zipalign.py" 4 \
        "$BUILD/app-with-dex.apk" "$BUILD/app-aligned.apk"
fi

mkdir -p "$(dirname "$KEYSTORE")"
if [ ! -f "$KEYSTORE" ]; then
    echo "== generating local debug keystore (copy your Windows tools/xfire-debug.keystore here for in-place TV updates)"
    "$KEYTOOL" -genkeypair -keystore "$KEYSTORE" -storepass android \
        -alias androiddebugkey -keypass android \
        -dname 'CN=Xfire Debug,O=Xfire,C=US' -keyalg RSA -keysize 2048 -validity 10000
fi

rm -f "$APK"
run "apksigner sign" "$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass pass:android \
    --key-pass pass:android --out "$APK" "$BUILD/app-aligned.apk"
run "apksigner verify" "$APKSIGNER" verify --print-certs "$APK"

echo; echo "Built: $APK"
if command -v sha256sum >/dev/null; then sha256sum "$APK"; else shasum -a 256 "$APK"; fi
ls -l "$APK"
