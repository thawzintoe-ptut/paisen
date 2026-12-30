<p align="center">
  <img src="docs/readme/banner.svg" width="100%" alt="PaiSeN. Android, iOS, on-device. Your bank slips become your spending record. No typing, no account needed.">
</p>

<p align="center">
  <img src="iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png" width="88" alt="PaiSeN app icon">
</p>

<p align="center">
  <a href="https://github.com/thawzintoe-ptut/PaiSen/actions/workflows/pull-request.yml"><img src="https://github.com/thawzintoe-ptut/PaiSen/actions/workflows/pull-request.yml/badge.svg" alt="Pull Request"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-blue" alt="License: GPL-3.0"></a>
  <img src="https://img.shields.io/badge/Kotlin-2.3.21-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.3.21">
  <img src="https://img.shields.io/badge/Compose%20Multiplatform-1.11.1-4285F4?logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform 1.11.1">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/iOS-16%2B-000000?logo=apple&logoColor=white" alt="iOS 16+">
</p>

<h3 align="center">
  <a href="#features">Features</a> ·
  <a href="#privacy">Privacy</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#build-it-yourself">Build</a> ·
  <a href="CONTRIBUTING.md">Contributing</a>
</h3>

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/to-check.png" width="260" alt="To check: slips read from your photos wait here until you confirm them"><br>Slips to check</td>
    <td align="center"><img src="docs/screenshots/home.png" width="260" alt="Today: what you spent today, how it compares with a usual day, and the slips to check"><br>Today</td>
    <td align="center"><img src="docs/screenshots/quick-add.png" width="260" alt="Quick add: type coffee 60 and it fills the amount and the category"><br>Quick add</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/reports.png" width="260" alt="Reports: spending by week, month, 3 months, 6 months or a year"><br>Reports</td>
    <td align="center"><img src="docs/screenshots/shared.png" width="260" alt="Shared: what you are owed and what you owe across groups"><br>Shared</td>
    <td align="center"><img src="docs/screenshots/group.png" width="260" alt="A shared group: balances, settle up and each expense"><br>A shared group</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/settings.png" width="260" alt="Settings: search, and topics that each show how they are set now"><br>Settings</td>
  </tr>
</table>

## Why PaiSeN

In Thailand, a QR payment or a transfer usually ends with a slip saved to your photos. PaiSeN reads
those slips and turns them into a record of where your money went.

<p align="center">
  <img src="docs/readme/promises.svg" width="100%" alt="1. On the phone: slips are read by ML Kit and Apple Vision, and nothing is uploaded. 2. No account: your own spending needs no sign-in or ads. 3. Nothing lost: a slip it cannot read waits in To check with its picture.">
</p>

## Features

<table>
  <tr><td><b>Slips become transactions</b></td><td>Reads K PLUS slips from your photos — amount, shop or person, date and transaction id. ML Kit and Apple Vision read on the phone.</td></tr>
  <tr><td><b>It learns your shops</b></td><td>Pick a category for a shop once; the next slip from that shop gets the same one.</td></tr>
  <tr><td><b>To check</b></td><td>A slip it cannot read waits with its picture, so you can fix it by hand.</td></tr>
  <tr><td><b>Today, week, month</b></td><td>What you spent, your top categories, and how today compares with a usual day.</td></tr>
  <tr><td><b>Reports</b></td><td>3 months, 6 months or a year, by category and sub-category.</td></tr>
  <tr><td><b>Quick add</b></td><td>Type or say “coffee 60” in English, Thai or Burmese. “Change coffee to 70” and “delete the taxi” open that expense for you to check. On Android, a language your phone cannot recognise offline, like Burmese, is recognised online by Google.</td></tr>
  <tr><td><b>Say expense (Android)</b></td><td>Tap the home screen widget and talk: add, change, delete, or ask “how much today”. It answers, asks for what is missing, and listens again without opening the app. A change or a delete waits for your yes, and each one can be undone. In debug builds only, until it hears well enough.</td></tr>
  <tr><td><b>Shared groups (optional)</b></td><td>Split a bill or a trip. Join by link or QR, settle up with a PromptPay QR.</td></tr>
  <tr><td><b>Your file</b></td><td>Export the whole record and import it on a new phone.</td></tr>
  <tr><td><b>English and မြန်မာ</b></td><td>Burmese digits. ไทย, with Buddhist Era years, is in test builds until a native reader signs it off.</td></tr>
</table>

## Privacy

> [!NOTE]
> Your own spending, slips and reports stay on the phone. No ads, and Android and iCloud backups
> of the app's data are turned off. The app sends a few usage counts with no amounts or names, and
> you can turn them off in Settings. There are two
> exceptions you choose, both on Android. Saying an expense in a language your phone cannot recognise
> offline, or in all three languages at once, sends your voice to Google, and PaiSeN says so first. Asking Gemini to add, change or
> delete an expense tells Gemini what you said. Gemini is in debug builds only for now.

PaiSeN itself uses the network for shared groups, after you sign in to share, to check with
Firebase Remote Config which features are on, and to send usage counts (#115). None of these
sends anything about your spending. Everything
that is sent, and where, is in [PRIVACY.md](PRIVACY.md).

#### CI checks these promises on every push

- [x] No analytics or crash-reporting SDK, and no HTTP client except the one shared groups, the feature check and the usage counts use
- [x] Network code only inside the sync module
- [x] No telemetry upload service in the merged Android manifest
- [x] No account number in the slip test data

## Architecture

One Kotlin Multiplatform codebase. The UI is Compose Multiplatform on both platforms; only what
must be native is written per platform.

```mermaid
graph TD
  androidApp --> composeApp
  iosApp["iosApp (SwiftUI shell)"] --> composeApp
  composeApp --> features["10 feature modules<br/>today · ledger · reports · record · add<br/>review · shared · settings · categories · onboarding"]
  features --> domain["domain (use cases)"]
  features --> services
  features --> ui["core:ui"]
  domain --> services["core:importer · core:sync · core:agent"]
  domain --> data
  services --> data["data → core:platform · core:util · core:locale"]
  ui --> data
  classDef module fill:#DFDFDC,stroke:#414140,color:#232322
  class androidApp,iosApp,composeApp,features,domain,services,ui,data module
```

<details>
<summary><b>Stack</b></summary>
<br>

The module layout follows [android/architecture-samples](https://github.com/android/architecture-samples).

- Feature modules never depend on each other. CI fails if a feature reaches past the repositories
  into Room.
- `data` holds the Room database and the repositories. Money is stored as whole satang, never as a
  floating-point number.
- `core:importer` is the slip pipeline: read the photo, parse the text, apply the shop rules.
- `core:sync` is the only module that talks to the network.

| Area | Tools |
|---|---|
| UI | Compose Multiplatform, Material 3, the Geist typeface |
| Storage | Room (KMP) with bundled SQLite |
| Dependency injection | Koin |
| Slip reading | ML Kit Text Recognition (Android), Apple Vision (iOS) |
| Shared groups | Firebase Auth and Firestore over REST with Ktor, Firebase Cloud Messaging |
| Push delivery | A Cloudflare Worker in [`firebase/push-worker`](firebase/push-worker) |
| Security rules | Firestore rules tested against the emulator in [`firebase/rules-test`](firebase/rules-test) |
| Quality | Spotless, custom Gradle checks, host tests on Android and the iOS simulator |

</details>

## Install

**Android.** Download `PaiSeN-<version>.apk` from [Releases](https://github.com/thawzintoe-ptut/paisen/releases)
and open it on the phone.

**iPhone, without the App Store.** Each release also has `PaiSeN-<version>.ipa`. It is not signed,
so you sign it with your own Apple ID in [SideStore](https://sidestore.io) or
[AltStore](https://altstore.io):

1. Set up SideStore on the iPhone with its own guide. It needs a computer once.
2. On the iPhone, download the `.ipa` from [Releases](https://github.com/thawzintoe-ptut/paisen/releases).
3. In SideStore, open **My Apps**, tap **+** and pick the file.
4. Open SideStore at least once a week and tap **Refresh All**. A free Apple ID signs an app for 7
   days, and after that PaiSeN won't open until you refresh. Your data stays on the phone.

A free Apple ID can't sign Sign in with Apple, push notifications or links that open an app. So in
this build Sign in with Apple and push don't work, and an invite link opens in Safari first: tap
**Open in PaiSen** there. A free Apple ID can also keep only 3 sideloaded apps at a time.

## Build it yourself

You need JDK 17 and Android Studio — and on a Mac, Xcode for the iOS app.

```bash
git clone https://github.com/thawzintoe-ptut/PaiSen.git
cd PaiSen
git config core.hooksPath .githooks
```

> [!TIP]
> **Shared groups** stay off until you connect your own
> [Firebase project](firebase/README.md) — everything else works without it.

<details>
<summary><b>Run it on Android or iOS, and run the tests</b></summary>
<br>

**Android**

```bash
./gradlew :androidApp:installDebug
```

**iOS.** Xcode copies `GoogleService-Info.plist` into the app, and the real one is not in the repo.
An empty file is enough to build:

```bash
plutil -create xml1 iosApp/iosApp/GoogleService-Info.plist
```

Then open `iosApp/iosApp.xcodeproj` in Xcode and run the `iosApp` scheme. The build phase runs
Gradle for the Kotlin framework.

**iOS on your iPhone, with a free Apple ID.** Add your Apple ID in Xcode › Settings › Accounts,
then copy the local settings file and put your team ID in it. The file says how to find the ID.

```bash
cp iosApp/Configuration/Local.xcconfig.example iosApp/Configuration/Local.xcconfig
```

1. Plug in the iPhone and pick it in Xcode's device menu.
2. On the iPhone, turn on Settings › Privacy & Security › Developer Mode. The phone restarts.
3. Run the `iosApp` scheme. The first time, trust your Apple ID on the iPhone in Settings ›
   General › VPN & Device Management.

A free Apple ID signs the app for 7 days. After that it won't open until you run it from Xcode
again, and your data stays. Like the SideStore build, this build has no Sign in with Apple or push
notifications, and an invite link opens in Safari first, with an **Open in PaiSen** button.

**Tests**

```bash
./gradlew spotlessCheck testAndroidHostTest
./gradlew iosSimulatorArm64Test
```

</details>

## License

PaiSeN is free software under the [GNU General Public License v3.0](LICENSE). Copyright © 2026
Thaw Zin Toe.

> [!IMPORTANT]
> The license covers the code, not the name **PaiSeN** or its icon. If you publish your own build or a
> fork, give it a different name and icon.
