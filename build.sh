#!/bin/bash
# No-Gradle build: javac + d8 + aapt2 + zipalign + apksigner.
# Toolchain lookup (first match wins):
#   JAVA_HOME / ANDROID_SDK_ROOT / ANDROID_HOME env vars,
#   else $HOME/workspace/tools/{jdk,android-sdk} (author's layout).
# Output APK: $OUT, default ./gaogao-poster-wall-v0.4.18.apk
# Signing: debug.keystore next to this script; auto-generated if absent.
# NOTE: in-app updates only install over builds signed with the SAME key.
set -e
cd "$(dirname "$0")"
TOOLS="$HOME/workspace/tools"
if [ -z "$JAVA_HOME" ] && [ -d "$TOOLS/jdk" ]; then JAVA_HOME="$TOOLS/jdk"; fi
SDK="${ANDROID_SDK_ROOT:-$ANDROID_HOME}"
if [ -z "$SDK" ] && [ -d "$TOOLS/android-sdk" ]; then SDK="$TOOLS/android-sdk"; fi
if [ -z "$JAVA_HOME" ] || [ -z "$SDK" ]; then
  echo "Set JAVA_HOME (JDK 17) and ANDROID_SDK_ROOT (SDK with build-tools 34.0.0 + platform android-34)" >&2
  exit 1
fi
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"
JAVAC="$JAVA_HOME/bin/javac"; JAVA="$JAVA_HOME/bin/java"; KEYTOOL="$JAVA_HOME/bin/keytool"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
OUT="${OUT:-$PWD/gaogao-poster-wall-v0.4.18.apk}"
rm -rf build && mkdir -p build/classes build/dex
"$JAVAC" -encoding UTF-8 -source 8 -target 8 -cp "$ANDROID_JAR" -d build/classes \
  $(find src -name '*.java')
"$JAVA" -Xmx512m -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 \
  --lib "$ANDROID_JAR" --min-api 26 --output build/dex \
  $(find build/classes -name '*.class')
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/unsigned.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml build/res.zip
python3 - <<'PYEOF'
import os, zipfile
with zipfile.ZipFile("build/unsigned.apk", "a", zipfile.ZIP_DEFLATED) as z:
    z.write("build/dex/classes.dex", "classes.dex")
    # Assets stored uncompressed so AssetManager.openFd() can hand the
    # splash video straight to MediaPlayer.
    if os.path.isdir("assets"):
        for root, _dirs, files in os.walk("assets"):
            for f in files:
                p = os.path.join(root, f)
                z.write(p, p, compress_type=zipfile.ZIP_STORED)
PYEOF
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [ ! -f debug.keystore ]; then
  "$KEYTOOL" -genkeypair -keystore debug.keystore -storepass android -keypass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
mkdir -p "$(dirname "$OUT")"
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out "$OUT" build/aligned.apk
"$BT/apksigner" verify --verbose "$OUT" | head -4
"$BT/aapt2" dump badging "$OUT" | head -6
ls -lh "$OUT"; sha256sum "$OUT"
