#!/usr/bin/env bash
# Runs on the CI emulator. Installs the app, runs the instrumented tests, then places real
# incoming calls with the emulator console and checks what RoamShield did with them.
set -euo pipefail

APKS="${1:-apks}"
APP=com.roamshield
RUNNER=com.roamshield.test/androidx.test.runner.AndroidJUnitRunner
LOGS=device-logs
mkdir -p "$LOGS"

instrument() {
  local name="$1"; shift
  adb shell am instrument -w -r "$@" "$RUNNER" | tee "$LOGS/$name.txt"
  if grep -q "FAILURES!!!" "$LOGS/$name.txt" || ! grep -q "^OK (" "$LOGS/$name.txt"; then
    echo "::error::Instrumented step '$name' failed"
    adb logcat -d > "$LOGS/logcat-$name.txt" || true
    exit 1
  fi
}

adb install -r -g "$APKS/app/build/outputs/apk/debug/app-debug.apk"
adb install -r "$APKS/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"

echo "== Instrumented tests"
instrument instrumented

echo "== End-to-end: seed rules"
instrument e2e-seed -e e2e true -e class com.roamshield.EndToEndTest#seed

echo "== End-to-end: make RoamShield the Caller ID and spam app"
adb shell cmd role add-role-holder --user 0 android.app.role.CALL_SCREENING "$APP"
adb shell cmd role get-role-holders --user 0 android.app.role.CALL_SCREENING | tee "$LOGS/role.txt"
grep -q "$APP" "$LOGS/role.txt"

adb logcat -c
place_call() {
  echo "-- incoming call from $1"
  adb emu gsm call "$1"
  sleep 8
  adb emu gsm cancel "$1" || true
  sleep 4
}
place_call 1401234567
place_call 7011122233
place_call 9876543210
adb logcat -d -s RoamShield:* > "$LOGS/logcat-screening.txt" || true
cat "$LOGS/logcat-screening.txt"

echo "== End-to-end: verify decisions"
instrument e2e-verify -e e2e true -e class com.roamshield.EndToEndTest#verify
echo "== Screenshots of every screen, light and dark"
mkdir -p "$LOGS/screens"
adb shell pm grant "$APP" android.permission.POST_NOTIFICATIONS || true
shot() { sleep 3; adb exec-out screencap -p > "$LOGS/screens/$1.png"; }
open_tab() { adb shell am start -W -n "$APP/.ui.MainActivity" -f 0x10008000 --ei tab "$1" > /dev/null; }
for mode in light dark; do
  if [ "$mode" = dark ]; then adb shell cmd uimode night yes; else adb shell cmd uimode night no; fi
  sleep 2
  open_tab 0; shot "$mode-1-home"
  adb shell am start -W -n "$APP/.ui.MainActivity" -f 0x10008000 --es lookup "+911401234567" > /dev/null; shot "$mode-2-lookup"
  open_tab 2; shot "$mode-3-rules"
  open_tab 3; shot "$mode-4-history"
  open_tab 4; shot "$mode-5-settings"
done
adb shell cmd uimode night no

echo "== Release build: install, open, and block a real call using the downloaded spam list"
adb uninstall com.roamshield.test || true
adb uninstall "$APP"
RELEASE_APK=$(ls "$APKS"/RoamShield-*.apk | head -1)
adb install "$RELEASE_APK"
adb logcat -c
adb shell am start -W -n "$APP/.ui.MainActivity" > /dev/null
shot "light-0-onboarding"
sleep 40   # first launch downloads the spam list in the background
if ! adb shell pidof "$APP" > /dev/null; then
  adb logcat -d > "$LOGS/logcat-release.txt"
  echo "::error::Release build is not running after launch"; exit 1
fi
adb shell cmd role add-role-holder --user 0 android.app.role.CALL_SCREENING "$APP"
# The emulator SIM is American, so send the number in international form.
place_call +911401234567
adb logcat -d > "$LOGS/logcat-release.txt"
grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $APP" "$LOGS/logcat-release.txt" && { echo "::error::Release build crashed"; exit 1; }
grep "RoamShield:" "$LOGS/logcat-release.txt" || true
grep -q "REJECT Telemarketing 140 series (TRAI)" "$LOGS/logcat-release.txt" || { echo "::error::Release build did not block the 140 call with the downloaded spam list"; exit 1; }
echo "All device tests passed"
