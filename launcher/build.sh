#!/usr/bin/env bash
# Build ORBIT TV without Gradle.
#
# Requirements:
#   - Android SDK with platforms;android-28 and build-tools
#   - JDK 17+ (JAVA_HOME, or Android Studio's bundled JBR)
#   - Python 3 (packages classes.dex + assets into the APK)
#
# Optional environment variables:
#   ANDROID_SDK_ROOT / ANDROID_HOME   SDK location
#   BUILD_TOOLS                       build-tools version directory name
#   JAVA_HOME                         JDK location
#   PYTHON                            python executable (default: python3, then python)
#
# Output: launcher/build/diy-os.apk
set -euo pipefail
cd "$(dirname "$0")"

die() { echo "error: $*" >&2; exit 1; }

# version sort (BSD/macOS sort has no -V)
vsort() {
  if printf '10\n9\n' | sort -V >/dev/null 2>&1; then sort -V; else sort; fi
}

# ---------- locate the Android SDK ----------
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -z "$SDK" ]; then
  for c in "${LOCALAPPDATA:-}/Android/Sdk" "$HOME/Android/Sdk" \
           "$HOME/Library/Android/sdk" "/opt/android-sdk"; do
    if [ -n "$c" ] && [ -d "$c" ]; then SDK="$c"; break; fi
  done
fi
[ -n "$SDK" ] && [ -d "$SDK" ] || die "Android SDK not found; set ANDROID_SDK_ROOT"

# ---------- build-tools (highest installed version, or BUILD_TOOLS) ----------
BT_DIR=""
if [ -n "${BUILD_TOOLS:-}" ]; then
  BT_DIR="$SDK/build-tools/$BUILD_TOOLS"
fi
if [ -z "$BT_DIR" ] || [ ! -d "$BT_DIR" ]; then
  BT_DIR=$(ls -1d "$SDK"/build-tools/*/ 2>/dev/null | vsort | tail -n 1 || true)
  BT_DIR="${BT_DIR%/}"
fi
[ -n "$BT_DIR" ] && [ -d "$BT_DIR" ] || die "no build-tools found under $SDK/build-tools"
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

# ---------- platform android.jar ----------
AJ="$SDK/platforms/android-28/android.jar"
if [ ! -f "$AJ" ]; then
  AJ=$(ls -1 "$SDK"/platforms/android-*/android.jar 2>/dev/null | vsort | tail -n 1 || true)
fi
[ -n "$AJ" ] && [ -f "$AJ" ] || die "android.jar not found; install platforms;android-28"

# ---------- bundled ZXing core (QR codes) ----------
LIB="$(cd .. && pwd)/libs/zxing-core-3.5.3.jar"
[ -f "$LIB" ] || die "missing $LIB"
if command -v cygpath >/dev/null 2>&1; then
  LIB="$(cygpath -w "$LIB")"
fi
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
      PYTHON="$c"
      break
    fi
  done
fi
[ -n "$PYTHON" ] || die "python 3 not found; set PYTHON"

echo "SDK        : $SDK"
echo "build-tools: $BT"
echo "android.jar: $AJ"
echo "javac      : $JAVAC"
echo "python     : $PYTHON"

rm -rf build/classes build/dex build/base.apk build/unaligned.apk build/aligned.apk
mkdir -p build/classes build/dex

"$AAPT2" link -o build/base.apk -I "$AJ" \
  --manifest AndroidManifest.xml --min-sdk-version 28 --target-sdk-version 28

"$JAVAC" --release 8 -encoding UTF-8 -classpath "$AJ$CP_SEP$LIB" \
  -d build/classes src/com/diy/tv/launcher/*.java

"$D8" --lib "$AJ" --min-api 28 --output build/dex \
  build/classes/com/diy/tv/launcher/*.class "$LIB"

"$PYTHON" - <<'EOF'
import os, shutil, zipfile
shutil.copy('build/base.apk', 'build/unaligned.apk')
with zipfile.ZipFile('build/unaligned.apk', 'a', zipfile.ZIP_DEFLATED) as z:
    z.write('build/dex/classes.dex', 'classes.dex')
    for root, dirs, files in os.walk('assets'):
        dirs.sort()
        for name in sorted(files):
            path = os.path.join(root, name).replace('\\', '/')
            z.write(path, path)
EOF

"$ZIPALIGN" -f 4 build/unaligned.apk build/aligned.apk

if [ ! -f build/launcher.keystore ]; then
  [ -n "$KEYTOOL" ] || die "keytool not found"
  "$KEYTOOL" -genkeypair -keystore build/launcher.keystore \
    -alias launcher -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android -dname "CN=ORBIT TV"
fi

"$APKSIGNER" sign --ks build/launcher.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out build/diy-os.apk build/aligned.apk

echo "Done: launcher/build/diy-os.apk"
