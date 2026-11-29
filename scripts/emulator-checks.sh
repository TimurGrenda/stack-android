#!/usr/bin/env bash
# Runs the device tests on a booted emulator, recording the screen, and gathers everything
# into emulator-output/: screenshots, screen recordings, the test report and logcat.
set -u
OUT=emulator-output
mkdir -p "$OUT"

# Show the on-screen keyboard even though the emulator has a hardware keyboard.
adb shell settings put secure show_ime_with_hard_keyboard 1

# screenrecord stops after 3 minutes, so record in pieces until told to stop.
adb shell rm -f /sdcard/stop-recording /sdcard/run-*.mp4
adb shell 'i=1; while [ ! -f /sdcard/stop-recording ] && [ $i -le 8 ]; do screenrecord --bit-rate 4000000 --time-limit 180 /sdcard/run-$i.mp4; i=$((i+1)); done' &

./gradlew --no-daemon :app:connectedDebugAndroidTest
STATUS=$?

adb shell touch /sdcard/stop-recording
adb shell pkill -INT screenrecord || true
sleep 5
for f in $(adb shell ls /sdcard/ | tr -d '\r' | grep '^run-.*\.mp4$'); do adb pull "/sdcard/$f" "$OUT/" || true; done

mkdir -p "$OUT/screenshots"
find app/build/outputs/connected_android_test_additional_output -name '*.png' -exec cp {} "$OUT/screenshots/" \; || true
cp -r app/build/reports/androidTests/connected "$OUT/report" 2>/dev/null || true
adb logcat -d > "$OUT/logcat.txt" || true
ls -la "$OUT" "$OUT/screenshots"
exit $STATUS
