#!/usr/bin/env bash
# Build the Warm TV (暖阳 TV) phone remote app without Gradle.
#
# Requirements:
#   - Android SDK with platforms;android-28 (or newer) and build-tools
#   - JDK 17+ (JAVA_HOME, or Android Studio's bundled JBR)
#   - Python 3 (packages classes.dex into the APK)
#
# Output: warm-tv/phone/build/warm-tv-phone.apk (minSdk 26, targetSdk 34)
set -euo pipefail
cd "$(dirname "$0")"

die() { echo "error: $*" >&2; exit 1; }

vsort() {
  if printf '10\n9\n' | sort -V >/dev/null 2>&1; then sort -V; else sort; fi
}

# ---------- SDK ----------
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -z "$SDK" ]; then
  for c in "${LOCALAPPDATA:-}/Android/Sdk" "$HOME/Android/Sdk" \
           "$HOME/Library/Android/sdk" "/opt/android-sdk"; do
    if [ -n "$c" ] && [ -d "$c" ]; then SDK="$c"; break; fi
  done
fi
[ -n "$SDK" ] && [ -d "$SDK" ] || die "Android SDK not found; set ANDROID_SDK_ROOT"

BT_DIR=""
if [ -n "${BUILD_TOOLS:-}" ]; then BT_DIR="$SDK/build-tools/$BUILD_TOOLS"; fi
if [ -z "$BT_DIR" ] || [ ! -d "$BT_DIR" ]; then
  BT_DIR=$(ls -1d "$SDK"/build-tools/*/ 2>/dev/null | vsort | tail -n 1 || true)
  BT_DIR="${BT_DIR%/}"
fi
[ -n "$BT_DIR" ] && [ -d "$BT_DIR" ] || die "no build-tools found"
BT="$BT_DIR"

tool() {
  local name="$1"
  for f in "$BT/$name" "$BT/$name.exe" "$BT/$name.bat"; do
    [ -f "$f" ] && { echo "$f"; return 0; }
  done
  command -v "$name" 2>/dev/null || true
}
AAPT2=$(tool aapt2); [ -n "$AAPT2" ] || die "aapt2 not found"
D8=$(tool d8);       [ -n "$D8" ]    || die "d8 not found"
ZIPALIGN=$(tool zipalign); [ -n "$ZIPALIGN" ] || die "zipalign not found"
APKSIGNER=$(tool apksigner); [ -n "$APKSIGNER" ] || die "apksigner not found"

AJ="$SDK/platforms/android-28/android.jar"
if [ ! -f "$AJ" ]; then
  AJ=$(ls -1 "$SDK"/platforms/android-*/android.jar 2>/dev/null | vsort | tail -n 1 || true)
fi
[ -n "$AJ" ] && [ -f "$AJ" ] || die "android.jar not found; install platforms;android-28"

LIB="$(cd ../.. && pwd)/libs/zxing-core-3.5.3.jar"
[ -f "$LIB" ] || die "missing $LIB"
if command -v cygpath >/dev/null 2>&1; then LIB="$(cygpath -w "$LIB")"; fi
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) CP_SEP=';' ;;
  *) CP_SEP=':' ;;
esac

# ---------- JDK ----------
JAVAC="${JAVAC:-}"
KEYTOOL="${KEYTOOL:-}"
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
  JAVAC="$JAVA_HOME/bin/javac"
elif [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac.exe" ]; then
  JAVAC="$JAVA_HOME/bin/javac.exe"
else
  for jbr in "/c/Program Files/Android/Android Studio/jbr" \
             "$HOME/Android/Android Studio/jbr" \
             "/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
             "$HOME/android-studio/jbr" \
             "/opt/android-studio/jbr"; do
    if [ -x "$jbr/bin/javac" ]; then JAVA_HOME="$jbr"; break; fi
    if [ -x "$jbr/bin/javac.exe" ]; then JAVA_HOME="$jbr"; break; fi
  done
  if [ -n "${JAVA_HOME:-}" ]; then
    if [ -x "$JAVA_HOME/bin/javac" ]; then JAVAC="$JAVA_HOME/bin/javac"
    else JAVAC="$JAVA_HOME/bin/javac.exe"; fi
  else
    JAVAC=$(command -v javac || true)
  fi
fi
[ -n "$JAVAC" ] || die "javac not found; set JAVA_HOME"
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/keytool" ]; then
  KEYTOOL="$JAVA_HOME/bin/keytool"
elif [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/keytool.exe" ]; then
  KEYTOOL="$JAVA_HOME/bin/keytool.exe"
else
  KEYTOOL=$(command -v keytool || true)
fi

# ---------- python ----------
PYTHON="${PYTHON:-}"
if [ -z "$PYTHON" ]; then
  for c in python3 python py; do
    if command -v "$c" >/dev/null 2>&1 \
       && "$c" -c 'import sys; sys.exit(0 if sys.version_info[0] >= 3 else 1)' >/dev/null 2>&1; then
      PYTHON="$c"; break
    fi
  done
fi
[ -n "$PYTHON" ] || die "python 3 not found; set PYTHON"

echo "SDK        : $SDK"
echo "build-tools: $BT"
echo "android.jar: $AJ"
echo "zxing      : $LIB"
echo "javac      : $JAVAC"

rm -rf build/classes build/dex build/res.zip build/base.apk build/unaligned.apk build/aligned.apk
mkdir -p build/classes build/dex

"$AAPT2" compile --dir res -o build/res.zip
"$AAPT2" link -o build/base.apk -I "$AJ" \
  --manifest AndroidManifest.xml build/res.zip \
  --min-sdk-version 26 --target-sdk-version 34

"$JAVAC" --release 8 -encoding UTF-8 -classpath "$AJ$CP_SEP$LIB" \
  -d build/classes src/com/diy/tv/warm/phone/*.java

"$D8" --lib "$AJ" --min-api 26 --output build/dex \
  build/classes/com/diy/tv/warm/phone/*.class "$LIB"

"$PYTHON" - <<'EOF'
import shutil, zipfile
shutil.copy('build/base.apk', 'build/unaligned.apk')
with zipfile.ZipFile('build/unaligned.apk', 'a', zipfile.ZIP_DEFLATED) as z:
    z.write('build/dex/classes.dex', 'classes.dex')
EOF

"$ZIPALIGN" -f 4 build/unaligned.apk build/aligned.apk

if [ ! -f build/phone.keystore ]; then
  [ -n "$KEYTOOL" ] || die "keytool not found"
  "$KEYTOOL" -genkeypair -keystore build/phone.keystore \
    -alias phone -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android -dname "CN=Warm TV Phone"
fi

"$APKSIGNER" sign --ks build/phone.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out build/warm-tv-phone.apk build/aligned.apk

echo "Done: warm-tv/phone/build/warm-tv-phone.apk"
