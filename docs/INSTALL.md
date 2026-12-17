# Install RoamShield on an Android phone

RoamShield needs Android 10 or newer. These steps are for a Pixel and are free.

## 1. Get the APK

Download `RoamShield-<version>.apk` from the latest GitHub Release, or use the APK you were sent.

## 2. Install it

Choose one way. RoamShield itself installs either way. The optional RoamShield Guard app (section 6) must be installed with B in India and other regions with Play Protect's enhanced fraud protection, because Play Protect blocks apps with an accessibility service when they come from a browser, Files or a chat app, with no "Install anyway" button.

### A. Straight on the phone

1. Copy the APK to the phone (for example by Google Drive, a USB cable or a download in Chrome).
2. Open it from the Files app.
3. Android asks to allow installs from that app. Tap Settings, turn on "Allow from this source", then go back and tap Install.
4. If Play Protect warns that the app is unknown, tap "More details" and then "Install anyway". This appears because the app is not from the Play Store.

### B. With a computer and USB (adb)

1. On the phone open Settings, About phone, and tap Build number 7 times to turn on Developer options.
2. Open Settings, System, Developer options, and turn on USB debugging.
3. Connect the phone by USB and accept the "Allow USB debugging" prompt.
4. On the computer, with Android platform tools installed, run:

   ```bash
   adb install -r RoamShield-<version>.apk
   ```

Google is rolling out developer verification for apps installed outside the Play Store. Apps from unregistered developers can still be installed with adb or Google's advanced install flow.

## 3. First run

1. Open RoamShield.
2. Tap "Choose RoamShield" and pick it as the Caller ID and spam app. You can also set it later in Settings, Apps, Default apps, Caller ID and spam app.
3. Allow notifications so you see labels such as "Blocked: Telemarketing 140 series".
4. On the home screen add a first rule, for example "Block India's 140 telemarketing series" and "Always allow UAE numbers (+971)".

## 4. Check that it works

1. On the home screen, type a number in "Test a number" and tap Check. It shows the decision and the reason without a real call.
2. Ask someone who is not in your contacts to call you from a number that matches a block rule. The call should not ring, and History shows "Blocked" with the rule name.
3. Call from a number that matches no rule. It rings normally and History shows "Rang".

## 5. Before you travel

1. On the home screen, Roaming card, leave "Detect" on, or pick "Always roaming" to apply roaming rules straight away.
2. Turn on Strict roaming if you only want allow rules and contacts to ring while abroad.
3. Add allow rules for numbers that must reach you, such as your bank, airline or hotel.
4. Ask your operator to turn off call forwarding and voicemail diversion while roaming. A rejected call can still be diverted to voicemail, and some roaming packs charge for that.

## 6. RoamShield Guard (optional)

A separate app that closes Quick Settings and the power menu while the phone is locked.

1. Install `RoamShieldGuard-<version>.apk` with adb (section 2 B): `adb install -r RoamShieldGuard-<version>.apk`
2. Open RoamShield Guard and tap Turn on. Android opens Accessibility settings. Switch on RoamShield Guard.
3. If Android says the setting is restricted, tap Open App info in RoamShield Guard, then the three-dot menu, choose Allow restricted settings, and repeat step 2.
4. Lock the phone and pull down from the top. Quick Settings should close at once. Holding the power button on the lock screen should close the power menu too.
5. RoamShield's Settings tab shows whether the guard is installed and on.

Limits: a forced restart with the hardware buttons and safe mode can't be blocked by any app. The guard keeps working after a normal restart, before the phone is first unlocked. Your Pixel's own Theft protection settings (Theft Detection Lock, Offline Device Lock, Identity Check) and Lock Quick Settings connectivity under Display and touch, Lock screen, add to it.

## Updating

Install the new APK over the old one. Your rules and history stay. If Android says the package conflicts with an existing one, the new APK was signed with a different key. Export your rules (Settings, Backup), uninstall, install the new APK and import the rules again.

## Troubleshooting

| Problem | What to do |
| --- | --- |
| Home screen says "Protection is off" | Tap "Turn on call screening" and choose RoamShield. Only one app can hold the Caller ID and spam role, so this replaces any other spam app. |
| A wanted caller was blocked | In History tap the call, then "Always allow". Allow rules beat every block rule. |
| No labels appear | Allow notifications for RoamShield in Android settings, and check the switches in Settings, Notifications. |
| A saved contact was not screened | That is by design. Android never sends calls from contacts to screening apps. |

## Signing a CI build yourself

If the GitHub signing secrets are not set, CI signs the APK with a throwaway debug key. To give it your own release key, so that later versions install over it:

```bash
pip install cryptography
python3 scripts/sign-apk.py release.jks PASSWORD ALIAS RoamShield-main.apk RoamShield-signed.apk
apksigner verify -v RoamShield-signed.apk   # optional, from Android SDK build-tools
```
