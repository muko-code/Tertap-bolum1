#!/usr/bin/env bash
# Compile a test-only instrumentation APK, separate from the camera subject.
set -euo pipefail
tools="$ANDROID_HOME/build-tools/36.0.0"
platform="$ANDROID_HOME/platforms/android-36/android.jar"
out=$(mktemp -d)
mkdir -p "$out/classes"
cat > "$out/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="video.tertap">
    <uses-sdk android:minSdkVersion="34" android:targetSdkVersion="34"/>
    <instrumentation android:name=".Promo" android:targetPackage="com.tertap.app"/>
    <application android:label="Tertap UI driver"/>
</manifest>
XML
javac --release 11 -encoding UTF-8 -classpath "$platform" -d "$out/classes" scripts/promo/Promo.java
"$tools/d8" --lib "$platform" --min-api 34 --output "$out" "$out"/classes/video/tertap/*.class
"$tools/aapt2" link -I "$platform" --manifest "$out/AndroidManifest.xml" -o "$out/test.apk"
zip -qj "$out/test.apk" "$out/classes.dex"
"$tools/zipalign" -f 4 "$out/test.apk" "$out/aligned.apk"
"$tools/apksigner" sign --ks "${ANDROID_USER_HOME:-$HOME/.android}/debug.keystore" \
    --ks-pass pass:android --out "$RUNNER_TEMP/promo-driver.apk" "$out/aligned.apk"
