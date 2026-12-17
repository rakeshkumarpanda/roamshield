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
GUARD_APP=com.roamshield.guard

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
  open_tab 1; shot "$mode-2-rules"
  open_tab 2; shot "$mode-3-history"
  open_tab 3; shot "$mode-4-settings"
done
adb shell cmd uimode night no

echo "== RoamShield Guard: Quick Settings and the power menu close while locked"
open_tab 3; shot "light-5-settings-guard-missing"
adb install -r "$APKS/guard/build/outputs/apk/debug/guard-debug.apk"
adb shell am start -W -n "$GUARD_APP/.MainActivity" > /dev/null; shot "guard-0-app-off"
GUARD="$GUARD_APP/$GUARD_APP.LockGuardService"
adb shell settings put secure enabled_accessibility_services "$GUARD"
adb shell settings put secure accessibility_enabled 1
sleep 3
adb shell dumpsys accessibility > "$LOGS/accessibility.txt" || true
grep -qi "lock screen guard\|LockGuardService" "$LOGS/accessibility.txt" || { echo "::error::Lock screen guard service is not bound"; exit 1; }
adb shell am start -W -n "$GUARD_APP/.MainActivity" > /dev/null; shot "guard-0-app-on"
open_tab 3; shot "light-5-settings-guard-on"
adb shell input keyevent KEYCODE_HOME
adb shell locksettings set-pin 1234
# Make a long press on power open the power menu, as on most phones, not the assistant.
echo "power_button_long_press was $(adb shell settings get global power_button_long_press | tr -d '\r')"
adb shell settings put global power_button_long_press 1
ui_dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true; adb exec-out cat /sdcard/ui.xml > "$LOGS/$1.xml" 2>/dev/null || true; }
# Prints the panel-related nodes of a dump, with their bounds, for tuning the detector.
panel_nodes() {
  echo "-- $1: focus $(adb shell dumpsys window | grep -m1 mCurrentFocus | tr -d '\r')"
  grep -o '<node [^>]*>' "$LOGS/$1.xml" 2>/dev/null \
    | grep -iE 'qs_|quick_|tile_|brightness|global_actions|power|restart|emergency|lockdown|screenshot' \
    | sed -E 's/.*(text="[^"]*").*(resource-id="[^"]*").*(content-desc="[^"]*").*(bounds="[^"]*").*/\1 \2 \3 \4/' | head -40 || true
}
# Opens the power menu. Holding the emulator's power button does not open it, so the debug
# build's test hook opens the same system power menu through accessibility.
long_power() {
  adb shell am broadcast -n "$GUARD_APP/.GuardTestReceiver" > /dev/null
}
lock_phone() { adb shell input keyevent KEYCODE_SLEEP; sleep 2; adb shell input keyevent KEYCODE_WAKEUP; sleep 3; }
guard_log() { adb logcat -d -s RoamShieldGuard:* > "$LOGS/logcat-guard-$1.txt" || true; cat "$LOGS/logcat-guard-$1.txt"; }
lock_phone
adb shell dumpsys window | grep -iE "mDreamingLockscreen|isKeyguardShowing|mShowingLockscreen|KeyguardShowing" | head -5 || true
ui_dump guard-0-locked
echo "-- System UI ids and labels on the plain lock screen"
grep -o 'resource-id="[^"]*"\|text="[^"]\+"\|content-desc="[^"]\+"' "$LOGS/guard-0-locked.xml" | sort | uniq -c | head -80 || true
adb logcat -c
sleep 4
guard_log idle
if grep -q "Closed" "$LOGS/logcat-guard-idle.txt"; then
  echo "::error::Lock screen guard acted while nothing was open"; exit 1
fi

adb logcat -c
adb shell cmd statusbar expand-settings
sleep 1; ui_dump guard-1-quick-settings
panel_nodes guard-1-quick-settings
sleep 2; shot "guard-1-quick-settings-locked"
guard_log qs
sleep 2; ui_dump guard-1b-after-close; panel_nodes guard-1b-after-close
grep -q "Closed Quick Settings" "$LOGS/logcat-guard-qs.txt" || { echo "::error::Quick Settings was not detected on the lock screen"; exit 1; }
if grep -q "tile_label" "$LOGS/guard-1b-after-close.xml"; then echo "::error::Quick Settings stayed open on the lock screen"; exit 1; fi

adb logcat -c
long_power
sleep 1; ui_dump guard-2-power-menu; panel_nodes guard-2-power-menu
sleep 2; shot "guard-2-power-menu-locked"
guard_log power
adb shell dumpsys window | grep -iE "mCurrentFocus|GlobalActions|ActionsDialog" | head -5 || true
grep -q "Closed the power menu" "$LOGS/logcat-guard-power.txt" || { echo "::error::The power menu stayed open on the lock screen"; exit 1; }

echo "-- after a restart, before the first unlock, the power menu must still close"
adb reboot
adb wait-for-device
for i in $(seq 1 90); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
sleep 20
adb shell dumpsys accessibility > "$LOGS/accessibility-after-reboot.txt" || true
guard_log boot
grep -q "connected, switch on" "$LOGS/logcat-guard-boot.txt" || { echo "::error::Lock screen guard did not start before the first unlock"; exit 1; }
adb logcat -c
adb shell input keyevent KEYCODE_WAKEUP
long_power
sleep 3; shot "guard-4-power-menu-after-restart"
guard_log reboot
grep -q "Closed the power menu" "$LOGS/logcat-guard-reboot.txt" || { echo "::error::The power menu stayed open after a restart"; exit 1; }

echo "-- unlocked: Quick Settings must stay open"
adb shell input keyevent KEYCODE_BACK
adb shell input keyevent KEYCODE_WAKEUP
adb shell input swipe 160 560 160 120 200
sleep 2
adb shell input text 1234
adb shell input keyevent KEYCODE_ENTER
sleep 3
adb logcat -c
adb shell cmd statusbar expand-settings
sleep 3; shot "guard-3-quick-settings-unlocked"
guard_log unlocked
if grep -q "Closed" "$LOGS/logcat-guard-unlocked.txt"; then
  echo "::error::Lock screen guard closed Quick Settings on an unlocked phone"; exit 1
fi
adb shell cmd statusbar collapse
adb shell locksettings clear --old 1234
adb shell settings delete secure enabled_accessibility_services || true
echo "Lock screen guard passed"
adb uninstall "$GUARD_APP" || true

echo "== Release build: install, open, and block a real call using the downloaded spam list"
adb uninstall com.roamshield.test || true
adb uninstall "$APP"
RELEASE_APK=$(ls "$APKS"/RoamShield-*.apk | grep -v RoamShieldGuard | head -1)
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
