#!/bin/bash
# İptvO APK'sını derler: çıktı android/out/IptvO.apk
set -euo pipefail
cd "$(dirname "$0")"
BT="$ANDROID_HOME/build-tools/35.0.0"; JAR="$ANDROID_HOME/platforms/android-35/android.jar"
rm -rf out; mkdir -p out/assets out/gen out/classes
cp ../index.html out/assets/
# Oynatıcı kitaplıkları uygulamanın içine konur, internetten kod çalıştırılmaz
(cd out; npm pack --silent hls.js@1.5.17 mpegts.js@1.7.3 >/dev/null
 tar xzf hls.js-1.5.17.tgz package/dist/hls.min.js -O > assets/hls.min.js
 tar xzf mpegts.js-1.7.3.tgz package/dist/mpegts.js -O > assets/mpegts.js)
sed -i 's#https://cdn.jsdelivr.net/npm/hls.js@1/dist/hls.min.js#hls.min.js#;s#https://cdn.jsdelivr.net/npm/mpegts.js@1/dist/mpegts.js#mpegts.js#' out/assets/index.html
if grep -q cdn.jsdelivr out/assets/index.html; then echo "CDN adresi kaldı"; exit 1; fi
test -s out/assets/hls.min.js && test -s out/assets/mpegts.js
"$BT/aapt2" compile --dir res -o out/res.zip
"$BT/aapt2" link -o out/base.apk -I "$JAR" --manifest AndroidManifest.xml --java out/gen -A out/assets out/res.zip \
  --min-sdk-version 23 --target-sdk-version 34 --version-code "${VERSION:-1}" --version-name "1.${VERSION:-1}"
javac -nowarn -source 8 -target 8 -encoding UTF-8 -bootclasspath "$JAR" -d out/classes $(find java out/gen -name '*.java')
"$BT/d8" --release --lib "$JAR" --min-api 23 --output out $(find out/classes -name '*.class')
(cd out && zip -qj base.apk classes.dex)
"$BT/zipalign" -p -f 4 out/base.apk out/aligned.apk
PW=$(openssl rand -hex 16)
keytool -genkeypair -keystore out/key.p12 -storetype PKCS12 -storepass "$PW" -alias k -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=IptvO" 2>/dev/null
"$BT/apksigner" sign --ks out/key.p12 --ks-pass "pass:$PW" --out out/IptvO.apk out/aligned.apk
rm out/key.p12
"$BT/apksigner" verify out/IptvO.apk
"$BT/aapt2" dump badging out/IptvO.apk | grep -E "^package|application-label:|targetSdk"
ls -l out/IptvO.apk
