#!/usr/bin/env bash
# بيبني NetMeter.apk من غير Gradle. شغال على GitHub Actions (ANDROID_HOME) أو على دبيان.
set -euo pipefail
cd "$(dirname "$0")"
if [ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME/build-tools" ]; then
  BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
  JAR=$(ls -d "$ANDROID_HOME"/platforms/android-* | sort -V | tail -1)/android.jar
  AAPT2=$BT/aapt2; ALIGN=$BT/zipalign; SIGN=$BT/apksigner
  dex() { "$BT/d8" --min-api 23 --lib "$JAR" --output build "$@"; }
else
  JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
  AAPT2=aapt2; ALIGN=zipalign; SIGN=apksigner
  dex() { (cd build/classes && dalvik-exchange --dex --min-sdk-version=23 --output=../classes.dex .); }
fi
rm -rf build && mkdir -p build/gen build/classes
$AAPT2 compile --dir res -o build/res.zip
$AAPT2 link -I "$JAR" --manifest AndroidManifest.xml -A assets --java build/gen -o build/base.apk build/res.zip
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$JAR" -d build/classes $(find java build/gen -name '*.java')
dex $(find build/classes -name '*.class')
(cd build && zip -q base.apk classes.dex)
$ALIGN -f 4 build/base.apk build/aligned.apk
# مفتاح توقيع ثابت عشان التحديث يتسطب فوق القديم
[ -f signing.keystore ] || keytool -genkeypair -keystore signing.keystore -storepass netmeter -keypass netmeter \
  -alias netmeter -keyalg RSA -keysize 2048 -validity 10000 -dname CN=NetMeter
$SIGN sign --ks signing.keystore --ks-pass pass:netmeter --key-pass pass:netmeter --out build/NetMeter.apk build/aligned.apk
$SIGN verify build/NetMeter.apk
echo "OK: build/NetMeter.apk"
