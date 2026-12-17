# RoamShield for iPhone

The iPhone version of RoamShield. It blocks spam calls and whole number series before the phone rings, labels suspected spam, and reads the same shared spam list and rules backup file as the Android app.

To put it on your phone, follow [INSTALL.md](INSTALL.md).

## How it works on iPhone

iPhone does not let apps see or answer incoming calls. Instead an app gives iPhone a sorted list of numbers to block and numbers to label, through a Call Directory extension, and iPhone applies the list on its own, offline.

1. You edit rules, Roaming mode and the spam list settings in the app.
2. The app turns them into number ranges (`RoamShieldKit`), with allow rules cut out of every block range.
3. It saves the result to the App Group container shared with the extension and asks iPhone to reload the extension.
4. The extension (`CallDirectory/CallDirectoryHandler.swift`) streams every number to iPhone in ascending order.
5. If iPhone refuses a large list, the app rebuilds with a smaller entry limit and tries again, so single numbers and small series always load.

The shared spam list (`spam-list/v1/list.json` on `main`) is downloaded when the app opens, at most every 12 hours, and by a daily background refresh.

### Differences from Android

| | Android | iPhone |
| --- | --- | --- |
| Series, patterns, country codes | Matched at ring time | Expanded to every number, within the entry limit (default 12,000,000) |
| Roaming | Detected | Switched by hand (Roaming mode) |
| Time windows, spam score, call history | Yes | Not possible with iPhone's APIs |
| Contacts | Never screened | Never blocked. Numbers you have called are never blocked either |

## Project layout

| Path | What it holds |
| --- | --- |
| `RoamShieldKit/` | Swift package with no UI: number parsing, series expansion, range sets, the builder, spam list and backup formats, the number checker. Unit tested. |
| `RoamShield/` | The SwiftUI app: Home, Rules, Spam list and Settings tabs. |
| `CallDirectory/` | The Call Directory extension that hands the list to iPhone. |
| `Config/` | Signing settings, Info.plist additions and entitlements (App Group). |
| `RoamShield.xcodeproj` | Xcode project. Folders are synced, so new Swift files need no project change. `scripts/generate-xcodeproj.py` rewrites it when targets or settings change. |
| `scripts/simulator-screenshots.sh` | Takes simulator screenshots with demo data (CI uses it). |

## Build and test

Requirements: Xcode 16 or newer on a Mac.

```bash
cd ios/RoamShieldKit && swift test     # core tests, no simulator needed
xcodebuild build -project ios/RoamShield.xcodeproj -scheme RoamShield \
  -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO
```

Launch the app with the arguments `-RSDemo YES -RSTab rules` to see it with sample data.

GitHub Actions (`.github/workflows/ios.yml`) runs the core tests, builds for the simulator and for iPhone, takes screenshots in light and dark mode, and leaves a draft release with an unsigned IPA and the screenshots.
