#!/bin/sh
# Cần: JDK, aapt, dx, zipalign, apksigner. Dùng: ANDROID_JAR=/duong/dan/android.jar(API 29+) sh build.sh
set -e
rm -rf out && mkdir -p out/cls
javac --release 7 -encoding utf8 -cp "$ANDROID_JAR" -d out/cls src/vn/xephinh/*.java
if command -v d8 >/dev/null; then d8 --min-api 19 --lib "$ANDROID_JAR" --output out $(find out/cls -name "*.class")
else dalvik-exchange --dex --output=out/classes.dex out/cls; fi
aapt package -f -M AndroidManifest.xml -S res -I "$ANDROID_JAR" -F out/u.apk
(cd out && aapt add u.apk classes.dex)
zipalign -f 4 out/u.apk out/a.apk
[ -f key.jks ] || keytool -genkeypair -keystore key.jks -storepass android -keypass android -alias k -keyalg RSA -validity 10000 -dname CN=XepHinh
apksigner sign --ks key.jks --ks-pass pass:android --min-sdk-version 19 --out XepHinh.apk out/a.apk
