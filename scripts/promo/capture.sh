#!/usr/bin/env bash
set -euo pipefail
pkg=com.tertap.app
# Only operate on a fresh emulator. Never overwrite an existing Tertap installation.
[[ $(adb get-serialno) == emulator-* ]]
if adb shell pm path "$pkg" | grep -q "^package:"; then exit 1; fi
adb shell wm size 1080x2400
adb shell wm density 440
adb shell settings put secure show_ime_with_hard_keyboard 0
adb shell settings put system show_touches 1
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
    adb shell settings put global "$setting" 0.75
done
# Leave the screen edges to the drawer, not Android's back gesture.
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install app/build/outputs/apk/debug/app-debug.apk
adb install "$RUNNER_TEMP/promo-driver.apk"
adb shell am instrument -w video.tertap/.Promo > "$RUNNER_TEMP/promo.log" 2>&1 &
driver=$!

wait_for_file() {
    for _ in {1..240}; do
        if adb shell "run-as $pkg sh -c 'test -s files/$1'"; then return; fi
        kill -0 "$driver" 2>/dev/null || break
        sleep 0.2
    done
    cat "$RUNNER_TEMP/promo.log"
    adb logcat -d -t 100
    exit 1
}
wait_for_file ready
# Warm up the encoder before the first keystroke. Some software AVC encoders
# only support a 1920px long edge, so retry at the same aspect ratio.
for size in 1080x2400 864x1920; do
    adb shell screenrecord --bit-rate 16000000 --size "$size" --time-limit 90 /sdcard/tertap-raw.mp4 &
    recorder=$!
    sleep 1
    if kill -0 "$recorder" 2>/dev/null; then break; fi
    wait "$recorder" || true
done
kill -0 "$recorder"
adb shell run-as "$pkg" touch files/go
wait_for_file cues
adb shell run-as "$pkg" cat files/cues > "$RUNNER_TEMP/cues.txt"
adb shell 'kill -2 $(pidof screenrecord)'
wait "$recorder"
adb pull /sdcard/tertap-raw.mp4 tertap-raw.mp4
adb shell run-as "$pkg" touch files/stop
wait "$driver"
cat "$RUNNER_TEMP/promo.log"
grep -q 'INSTRUMENTATION_CODE: -1' "$RUNNER_TEMP/promo.log"
