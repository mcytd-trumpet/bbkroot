#!/usr/bin/env bash
# 手工构建 APK：aapt2 -> javac -> d8 -> zip -> zipalign -> apksigner
set -euo pipefail

SDK="${ANDROID_SDK_ROOT:-/opt/android-sdk}"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
ROOT="$(cd "$(dirname "$0")" && pwd)"
SHIZUKU_JAR="$ROOT/libs/shizuku-api.jar"
OUT="$ROOT/build"
NAME="BBKOneRoot"
PKG="com.hpplay.happycast"

# 签名密钥必须放在 build/ 之外：build/ 每次 rm -rf，放里面会导致每次签名都变，
# 手机上就无法覆盖安装（INSTALL_FAILED_UPDATE_INCOMPATIBLE）。
KS="$ROOT/.signing/poc.keystore"
mkdir -p "$ROOT/.signing"
rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "[1/8] native"
clang --target=aarch64-linux-android26 -nostdlib -fPIE -O2 \
  -fno-builtin -ffreestanding -fno-stack-protector \
  -Wl,-pie -Wl,--no-dynamic-linker -Wl,-e,_start -Wl,--build-id=none \
  -Wl,-z,max-page-size=4096 \
  -o "$ROOT/jniLibs/arm64-v8a/libterm.so" "$ROOT/native/term.c"

echo "[2/8] aapt2 compile"
"$BT/aapt2" compile --dir "$ROOT/res" -o "$OUT/res.zip"

echo "[3/8] aapt2 link"
"$BT/aapt2" link \
  -o "$OUT/base.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -R "$OUT/res.zip" \
  -A "$ROOT/assets" \
  --java "$OUT/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --auto-add-overlay

echo "[4/8] javac"
find "$ROOT/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
if ! javac -nowarn -source 1.8 -target 1.8 \
  -classpath "$ANDROID_JAR:$SHIZUKU_JAR" \
  -d "$OUT/classes" \
  @"$OUT/sources.txt" > "$OUT/javac.log" 2>&1; then
  grep -v 'bootstrap class path' "$OUT/javac.log" || true
  echo "javac failed"; exit 1
fi

echo "[5/8] d8"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --release --min-api 26 --lib "$ANDROID_JAR" \
  --output "$OUT/dex" @"$OUT/classes.txt" "$SHIZUKU_JAR"

echo "[6/8] package"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
( cd "$OUT" && zip -q -j unsigned.apk dex/classes.dex )
mkdir -p "$OUT/lib/arm64-v8a"
cp "$ROOT"/jniLibs/arm64-v8a/*.so "$OUT/lib/arm64-v8a/"
( cd "$OUT" && zip -q -0 unsigned.apk lib/arm64-v8a/*.so )

echo "[7/8] zipalign"
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "[8/8] sign"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -alias poc -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass poc123456 -keypass poc123456 \
    -dname "CN=Shizuku POC, O=POC, C=CN" >/dev/null 2>&1
fi
"$BT/apksigner" sign \
  --ks "$KS" --ks-pass pass:poc123456 --key-pass pass:poc123456 \
  --out "$ROOT/$NAME.apk" "$OUT/aligned.apk"

"$BT/apksigner" verify --print-certs "$ROOT/$NAME.apk" | head -4
ls -lh "$ROOT/$NAME.apk"
echo "OK -> $ROOT/$NAME.apk"
