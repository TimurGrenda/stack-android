#!/usr/bin/env bash
# Runs the device tests on a booted emulator, recording the screen, and gathers everything
# into emulator-output/: screenshots, screen recordings, the test report and logcat.
set -u
OUT=emulator-output
mkdir -p "$OUT"

# Let Android finish starting up: right after boot it is often too busy to answer, and shows
# "Process system isn't responding", which then swallows every real tap and key press.
adb wait-for-device
adb shell 'while [ "$(getprop init.svc.bootanim)" != "stopped" ]; do sleep 2; done'
sleep 45
# Don't show crash / not-responding dialogs during the run, and wake and unlock the screen.
adb shell settings put global hide_error_dialogs 1
adb shell input keyevent KEYCODE_WAKEUP
adb shell input keyevent 82

# Show the on-screen keyboard even though the emulator has a hardware keyboard.
adb shell settings put secure show_ime_with_hard_keyboard 1

# screenrecord stops after 3 minutes, so record in pieces until told to stop.
adb shell rm -f /sdcard/stop-recording /sdcard/run-*.mp4
adb shell 'i=1; while [ ! -f /sdcard/stop-recording ] && [ $i -le 8 ]; do screenrecord --bit-rate 4000000 --time-limit 180 /sdcard/run-$i.mp4; i=$((i+1)); done' &

# ONLY=<test class> runs just those tests (the workflow's "only" input), to save CI minutes.
./gradlew --no-daemon :app:connectedDebugAndroidTest ${ONLY:+-Pandroid.testInstrumentationRunnerArguments.class=$ONLY}
STATUS=$?

adb shell touch /sdcard/stop-recording
adb shell pkill -INT screenrecord || true
sleep 5
for f in $(adb shell ls /sdcard/ | tr -d '\r' | grep '^run-.*\.mp4$'); do adb pull "/sdcard/$f" "$OUT/" || true; done

mkdir -p "$OUT/screenshots"
find app/build/outputs/connected_android_test_additional_output -name '*.png' -exec cp {} "$OUT/screenshots/" \; || true
# Frame timings from FrameRateTest.
find app/build/outputs/connected_android_test_additional_output -name '*.txt' -exec cp {} "$OUT/" \; || true
cp -r app/build/reports/androidTests/connected "$OUT/report" 2>/dev/null || true
adb logcat -d > "$OUT/logcat.txt" || true
ls -la "$OUT" "$OUT/screenshots"
exit $STATUS
