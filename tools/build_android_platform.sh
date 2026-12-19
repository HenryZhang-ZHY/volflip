#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

if [[ -n "${ANDROID_HOME:-}" ]]; then
  SDK="$ANDROID_HOME"
elif [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then
  SDK="$ANDROID_SDK_ROOT"
elif [[ -d "$HOME/Android/Sdk" ]]; then
  SDK="$HOME/Android/Sdk"
elif [[ -d "/tmp/android-sdk" ]]; then
  SDK="/tmp/android-sdk"
else
  echo "Android SDK not found; set ANDROID_HOME" >&2
  exit 1
fi

ANDROID_JAR=""
for api in 35 36 34; do
  if [[ -f "$SDK/platforms/android-$api/android.jar" ]]; then
    ANDROID_JAR="$SDK/platforms/android-$api/android.jar"
    break
  fi
done
if [[ -z "$ANDROID_JAR" ]]; then
  echo "android.jar not found under $SDK/platforms" >&2
  exit 1
fi

if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/javac" ]]; then
  JAVAC="$JAVA_HOME/bin/javac"
  JAR="$JAVA_HOME/bin/jar"
else
  JAVAC="$(command -v javac)"
  JAR="$(command -v jar)"
fi

OUT="$ROOT/android/classes"
JAR_OUT="$ROOT/android/libs/volflip-platform.jar"
rm -rf "$OUT"
mkdir -p "$OUT" "$ROOT/android/libs"

mapfile -t SOURCES < <(find "$ROOT/android/src" -name '*.java' -print | sort)
"$JAVAC" --release 11 -Xlint:none -classpath "$ANDROID_JAR" -d "$OUT" "${SOURCES[@]}"
"$JAR" cf "$JAR_OUT" -C "$OUT" .

# A minimal AAR whose manifest declares BLUETOOTH_SCAN with neverForLocation,
# a manifest attribute nsh.json's permission list cannot express.
AAR_OUT="$ROOT/android/libs/volflip-scan-permission.aar"
AAR_TMP="$(mktemp -d)"
trap 'rm -rf "$AAR_TMP"' EXIT
: > "$AAR_TMP/R.txt"
mkdir -p "$AAR_TMP/empty" "$AAR_TMP/res"
"$JAR" cf "$AAR_TMP/classes.jar" -C "$AAR_TMP/empty" .
python3 - "$ROOT/android/aar-manifest/AndroidManifest.xml" "$AAR_OUT" "$AAR_TMP" <<'PY'
import os, sys, zipfile
manifest, out, base = sys.argv[1:4]
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    z.write(manifest, "AndroidManifest.xml")
    for name in ("classes.jar", "R.txt"):
        z.write(os.path.join(base, name), name)
    z.writestr("res/", "")
PY
echo "built $JAR_OUT"
echo "built $AAR_OUT"
