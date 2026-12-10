#!/data/data/com.termux/files/usr/bin/bash
# 纯命令行构建 APK：aapt2 -> ecj -> d8 -> zip -> (zipalign) -> apksigner
set -e
cd "$(dirname "$0")"
JAR=tools/android.jar
[ -f "$JAR" ] || { echo "缺少 $JAR"; exit 1; }

rm -rf build/classes build/dex build/res.zip build/base.apk build/aligned.apk gen
mkdir -p build/classes build/dex gen

echo "== 1/6 编译资源 =="
aapt2 compile --dir res -o build/res.zip

echo "== 2/6 链接资源 + 生成 R.java =="
aapt2 link -o build/base.apk -I "$JAR" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 21 --target-sdk-version 28 \
  --version-code 9 --version-name 1.8 \
  --java gen build/res.zip

echo "== 3/6 编译 Java (ecj, 包装器自带 -7) =="
ecj -encoding UTF-8 -nowarn -cp "$JAR" -d build/classes src gen

echo "== 4/6 转 DEX (d8) =="
d8 --release --lib "$JAR" --min-api 21 --output build/dex $(find build/classes -name '*.class')

echo "== 5/6 打包 dex =="
(cd build/dex && zip -q ../base.apk ./*.dex)
if command -v zipalign >/dev/null 2>&1; then
  zipalign -f 4 build/base.apk build/aligned.apk
else
  cp build/base.apk build/aligned.apk
fi

echo "== 6/6 签名 =="
if [ ! -f build/debug.keystore ]; then
  keytool -genkeypair -keystore build/debug.keystore -alias wb \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android -dname "CN=Whiteboard,O=DSH"
fi
apksigner sign --ks build/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out build/whiteboard.apk build/aligned.apk
apksigner verify build/whiteboard.apk && echo "签名验证通过"
ls -la build/whiteboard.apk
echo "完成: build/whiteboard.apk"
