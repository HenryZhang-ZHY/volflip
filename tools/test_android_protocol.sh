#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT

if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/javac" ]]; then
  JAVAC="$JAVA_HOME/bin/javac"
  JAVA="$JAVA_HOME/bin/java"
else
  JAVAC="$(command -v javac)"
  JAVA="$(command -v java)"
fi

"$JAVAC" -d "$OUT" \
  "$ROOT/android/src/zone/shuzhi/volflip/VolFlipProtocol.java" \
  "$ROOT/android/test/zone/shuzhi/volflip/VolFlipProtocolCheck.java"
"$JAVA" -cp "$OUT" zone.shuzhi.volflip.VolFlipProtocolCheck
