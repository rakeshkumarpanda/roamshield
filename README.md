# RoamShield

RoamShield is an Android app that rejects unwanted calls before the phone rings. It blocks whole number series, country codes, single numbers and wildcard patterns, switches to stricter rules while the phone is roaming, and gives unknown numbers an on-device spam score with the reasons behind it.

Every decision is made on the phone. RoamShield works with no internet connection, and it never reads or uploads contacts, the call log or messages.

## What it does

1. Rules of four kinds:

   | Rule type | Example | Matches |
   | --- | --- | --- |
   | Series (prefix) | `+91 140` | Every number that starts with +91140 |
   | Country code | `+92` | Every number with country code 92 |
   | Exact number | `+91 98765 43210` | Only that number |
   | Pattern | `+91 1600 ######` | `#` is one digit, `*` is any digits |

   Each rule can reject, silence or allow, and can be active always, only while roaming or only at home, with an optional time window such as 22:00 to 07:00.
2. Allow rules always win over block rules. Saved contacts are never screened, so they always ring.
3. Roaming mode detects roaming from the network (no permission needed) or can be switched on by hand before a trip. Strict roaming blocks every unknown number that no allow rule covers.
4. A spam score for numbers that no rule covers. It uses the number's series (for example India's 140 telemarketing series), how often that series called this week, the network's caller ID verification, the time of day and your own Spam and Not spam marks. Scores above the block level are silenced or rejected, scores above the warn level ring with a warning label.
5. Screened call history with one-tap actions: block number, block series (you pick the prefix length), always allow, Spam, Not spam.
6. A label notification for each blocked or suspicious call, such as "Blocked: Telemarketing 140 series", with Allow and Not spam buttons.
7. RoamShield Guard, a separate optional app (`guard/`). While the phone is locked, its accessibility service closes Quick Settings and the power menu as soon as they open, so nobody can turn on airplane mode or switch the phone off without unlocking it. It only receives System UI events, does nothing while the phone is unlocked and has no permissions. It is separate because Play Protect blocks installing apps with an accessibility service from a file in some regions, India included, so install it with adb. No app can block a forced restart with the hardware buttons or a boot into safe mode. The guard keeps working after a normal restart, before the phone is first unlocked.
8. A shared spam list (`spam-list/v1/list.json` in this repository) that the app downloads whenever the phone is online, at most every 12 hours. Matching calls are rejected offline and still show in the call log as blocked.
9. Rules export to and import from a JSON file.
10. Material 3 design with light and dark themes and optional wallpaper colours.

## Decision order

The engine stops at the first match:

1. Allow rules
2. Exact number block rules
3. Series and pattern block rules, most specific first
4. Country code block rules
5. Strict roaming, when roaming and turned on
6. Downloaded spam list
7. Spam score against your thresholds
8. Default: the call rings

Every number is normalised to E.164 with Google's libphonenumber before matching, so `09876543210`, `+91 98765 43210` and `0091 9876543210` are the same number.

## Install on your phone

See [docs/INSTALL.md](docs/INSTALL.md).

## Project layout

| Path | What it holds |
| --- | --- |
| `engine/` | Plain Kotlin decision engine: rules, number matching, decision order, spam score, JSON backup. No Android code, so it builds and tests anywhere. |
| `app/` | The Android app: call screening service, Room database, settings, notifications and the Compose UI. |
| `app/src/androidTest/` | Tests that run on a device or emulator, including real incoming calls. |
| `scripts/ci-device-tests.sh` | Emulator script used by CI. |
| `.github/workflows/android.yml` | Builds, tests and publishes the APK. |

## Build and test

Requirements: JDK 17 or newer and the Android SDK (Android Studio installs it).

```bash
./gradlew -p engine test          # decision engine tests, no Android SDK needed
./gradlew :app:assembleRelease    # APK at app/build/outputs/apk/release/
./gradlew :app:connectedAndroidTest   # needs a phone or emulator
```

Tests:

1. Engine unit tests for normalisation, prefix, pattern, country and exact matching, time windows, roaming rules and the decision order.
2. Property tests that run random numbers against random rule sets and check that allow rules always win.
3. A regression set of numbers and expected decisions in `engine/src/test/resources/regression.csv`.
4. Speed: the engine decides in well under 1 ms with 1,000 rules on a desktop JVM. On the emulator the full path (settings, database, rules) is checked to stay under 50 ms.
5. Instrumented tests for the Android layer (Room, quick actions, backup, every screen opens).
6. End-to-end on the CI emulator: RoamShield is made the Caller ID and spam app, the emulator receives real calls from a 140 series number, a silenced number and an ordinary number, and the test checks each decision.

### Release signing in CI

Without signing secrets the CI release APK is signed with a throwaway debug key, which is fine for a first install but blocks updates. To sign every CI build with your own key, add these repository secrets in GitHub (Settings, Secrets and variables, Actions):

| Secret | Value |
| --- | --- |
| `RS_KEYSTORE_B64` | The keystore file encoded with `base64 -w0 release.jks` |
| `RS_KEYSTORE_PASSWORD` | Keystore password |
| `RS_KEY_ALIAS` | Key alias |
| `RS_KEY_PASSWORD` | Key password |

Pushing a tag such as `v0.1.1` then publishes a GitHub Release with the signed APK. Every push to `main` also leaves a draft release with its APK, which only people with write access can see.

## Permissions

| Permission or role | Why |
| --- | --- |
| Caller ID and spam role | Screen and block calls from numbers outside the contacts |
| `POST_NOTIFICATIONS` | Show block labels |

| `INTERNET`, `ACCESS_NETWORK_STATE` | Download the spam list. Call decisions never use the network |

Not requested: contacts, call log, SMS, phone state. Roaming is read with `TelephonyManager.isNetworkRoaming`, which needs no permission.

## Roadmap

1. Version 1 (this release): rules, roaming mode, history, quick actions, notifications, backup.
2. Version 2: the weighted spam score in this release is the first step. Next is a small model trained on your own Spam and Not spam marks, run with TensorFlow Lite.
3. Version 3: let users report spam from the app to a small server that merges reports into the shared list.
