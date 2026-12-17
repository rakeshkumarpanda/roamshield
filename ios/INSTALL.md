# Install RoamShield on an iPhone

RoamShield for iPhone needs iOS 17 or newer. You install it from a Mac with Xcode. There is no App Store listing yet.

## Choose how to sign it

| Apple account | Cost | How long the app keeps working | Notes |
| --- | --- | --- | --- |
| Free Apple ID (Personal Team) | Free | 7 days, then run it again from Xcode | Up to 3 of your own apps on the phone at once |
| Apple Developer Program | US$99 a year | 1 year from Xcode, or 90 days per TestFlight build | Needed for TestFlight and the App Store |

The free route is fine for trying RoamShield. Your rules stay on the phone when you reinstall.

## What you need

1. A Mac with Xcode 16 or newer from the Mac App Store. Xcode 26 is recommended.
2. Your iPhone and its cable.
3. An Apple ID.

## Steps

1. Get the code. On GitHub open the RoamShield repository, click Code, then Download ZIP, and unzip it. Or run:

   ```bash
   git clone https://github.com/rakeshkumarpanda/roamshield.git
   ```

2. Open `ios/RoamShield.xcodeproj` in Xcode. Wait until Xcode finishes "Resolving packages" in the top bar.
3. Add your Apple ID: Xcode menu, Settings, Accounts, the + button, Apple Account.
4. Pick your team for both parts of the app:
   1. Click the blue RoamShield project at the top of the left sidebar.
   2. Under Targets select RoamShield, open Signing & Capabilities, keep "Automatically manage signing" on, and set Team to your name (Personal Team).
   3. Select the RoamShieldCallDirectory target and set the same Team.

   The bundle IDs end with your team ID, so they are unique to you. Nothing else needs changing.
5. Connect the iPhone with the cable, unlock it and tap Trust when it asks about the computer.
6. Turn on Developer Mode on the iPhone: Settings, Privacy & Security, Developer Mode, switch it on and restart. The switch appears after the iPhone has been connected to Xcode once.
7. In Xcode choose your iPhone in the device menu at the top, then press the Run button (or Command R).
8. The first time, the iPhone may say "Untrusted Developer". Open Settings, General, VPN & Device Management, tap your Apple ID under Developer App, and tap Trust. Then open RoamShield again.
9. Turn on call blocking: Settings, Apps, Phone, Call Blocking & Identification, and switch on RoamShield. The Turn on in Settings button on the RoamShield home screen takes you close to it.
10. In RoamShield, pull down on the home screen to download the shared spam list, add your own rules, and use Test a number to check them.

With a free Apple ID, connect the phone and press Run again within 7 days to keep the app working.

## Using it

1. Home shows whether iPhone is using RoamShield and how many numbers it blocks.
2. Roaming mode switches on the rules you marked "Only in Roaming mode". iPhone does not tell apps when it is roaming, so switch it on when you land and off when you are home.
3. Rules block or always allow a number, a series such as +91 140, a country code or a pattern. Swipe a rule to turn it off or delete it.
4. Spam list shows the shared list and lets you block, label or ignore each category.
5. Settings has backup export and import. The file is the same as on Android, so rules move between your phones.
6. While abroad, also set Settings, Apps, Phone, Screen Unknown Callers to Silence (iOS 26) for numbers that no rule covers. Saved contacts still ring.

## What iPhone allows, compared with Android

| Feature | Android | iPhone |
| --- | --- | --- |
| Block single numbers, series, patterns, country codes | Yes | Yes. Series are loaded as every number in them, within the entry limit |
| Allow rules win over block rules | Yes | Yes |
| Saved contacts always ring | Yes | Yes. Numbers you have called also always ring |
| Roaming detection | Automatic | You switch Roaming mode yourself |
| Time windows, such as 22:00 to 07:00 | Yes | No. Rules from Android with a window apply all day |
| Spam score for unknown numbers, call history, notifications | Yes | No. iPhone does not show incoming calls to apps |
| Spam labels on incoming calls | Notification | Shown under the number while it rings |

## Series and the entry limit

iPhone blocks exact numbers only. RoamShield turns each series into the full list of numbers, so +91 140 becomes 10,000,000 numbers. The default entry limit is 12,000,000. If iPhone refuses a list that large, RoamShield loads a smaller one automatically and shows which series were left out on the home screen. You can lower or raise the limit in Settings. Loading a large series can take a few minutes after you change rules.

## TestFlight or the App Store (paid account)

1. Join the Apple Developer Program and choose that team in step 4.
2. In Xcode choose Any iOS Device as the destination, then Product, Archive.
3. In the Organizer click Distribute App, then App Store Connect, and follow the steps. The build appears in TestFlight in App Store Connect.
4. For the App Store you also need a privacy policy URL, screenshots and the App Privacy answers. RoamShield collects no data, and the app already declares that it uses no encryption beyond Apple's.

## If something goes wrong

| Problem | Fix |
| --- | --- |
| "Failed to register bundle identifier" | Open `ios/Config/Signing.xcconfig` and change `RS_BUNDLE_ID_PREFIX` to something unique such as `com.yourname.roamshield` |
| "Maximum App ID limit reached" with a free Apple ID | Free accounts can make 10 App IDs in 7 days. Wait, or reuse the same team without changing bundle IDs |
| "Signing requires a development team" | Set the Team on both targets (step 4) |
| RoamShield is missing from Call Blocking & Identification | Delete the app, restart the iPhone and press Run again |
| A number in a blocked series still rings | It may be a saved contact or a number you called. iPhone always lets those through. Check it with Test a number |
| Home shows "rules left out" | The series is bigger than the entry limit allows. Raise the limit in Settings or block a narrower series |

## Unsigned build from GitHub Actions

Every iOS build in GitHub Actions leaves a draft release with an unsigned `RoamShield-unsigned.ipa`. Tools such as Sideloadly or AltStore can sign it with your Apple ID, but the call blocker needs an App Group, which those tools do not always set up. Xcode is the reliable route.
