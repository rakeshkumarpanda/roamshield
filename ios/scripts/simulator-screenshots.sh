#!/usr/bin/env bash
# Installs the simulator build and takes screenshots of each tab with demo data.
# Usage: ios/scripts/simulator-screenshots.sh <path to RoamShield.app> <output folder>
set -euo pipefail
APP="$1"
OUT="$2"
mkdir -p "$OUT"

UDID=$(xcrun simctl list devices available -j | python3 -c '
import json, sys
devices = json.load(sys.stdin)["devices"]
phones = [d for runtime, ds in sorted(devices.items(), reverse=True) if "iOS" in runtime for d in ds if d["name"].startswith("iPhone") and "Pro" in d["name"] and "Max" not in d["name"]]
phones = phones or [d for runtime, ds in sorted(devices.items(), reverse=True) if "iOS" in runtime for d in ds if d["name"].startswith("iPhone")]
print(phones[0]["udid"])
')
echo "Simulator: $UDID"
xcrun simctl boot "$UDID" || true
xcrun simctl bootstatus "$UDID" -b
xcrun simctl status_bar "$UDID" override --time "9:41" --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3 || true
xcrun simctl install "$UDID" "$APP"
BUNDLE=$(/usr/libexec/PlistBuddy -c "Print :CFBundleIdentifier" "$APP/Info.plist")

shoot() {
  local name="$1"; shift
  xcrun simctl terminate "$UDID" "$BUNDLE" >/dev/null 2>&1 || true
  xcrun simctl launch "$UDID" "$BUNDLE" -RSDemo YES "$@"
  sleep 5
  xcrun simctl io "$UDID" screenshot "$OUT/$name.png"
}

xcrun simctl ui "$UDID" appearance light
shoot home -RSTab home
shoot rules -RSTab rules
shoot list -RSTab list
shoot settings -RSTab settings
xcrun simctl ui "$UDID" appearance dark
shoot home-dark -RSTab home
shoot rules-dark -RSTab rules
ls -l "$OUT"
