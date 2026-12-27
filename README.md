# Reefora Hub for Android

*Formerly App Hub.*

One app that installs and updates all my Android apps from their GitHub releases.
It is the Android companion of [Reefora Hub](https://github.com/Hafij-DEU/Application-hub) for Ubuntu.

<p align="center"><img src="docs/screenshots/phone.webp" width="300" alt="Reefora Hub on a phone"></p>

| App | Repository |
|---|---|
| Reefora Player | Hafij-DEU/astra-player-android |
| Reefora Scan | Hafij-DEU/Scan |
| Reefora Translate | Hafij-DEU/live-translate |
| Reefora PDF | Hafij-DEU/inkwell-pdf |
| Extendo | Hafij-BGE/Second-monitor |
| Reefora Drop | Hafij-DEU/multidevice-sharing |
| Reefora Files | Hafij-DEU/harbor |
| Reefora Writer | Hafij-BGE/office-suite-android-apk (pre-releases) |
| Reefora Slides | Hafij-BGE/office-suite-android-apk (pre-releases) |
| Reefora Sheets | Hafij-BGE/office-suite-android-apk (pre-releases) |
| Reefora Hub itself | Hafij-DEU/app-hub-android |

## How updates stay quiet

Reefora Hub installs through a `PackageInstaller` session, the same way ReVanced Manager,
F-Droid and Obtainium do. On Android 12+ each session asks for
`USER_ACTION_NOT_REQUIRED`, and the app holds `UPDATE_PACKAGES_WITHOUT_USER_ACTION`.
Android then installs an update with no dialog when all of these hold:

- Reefora Hub is the app's installer of record (Reefora Hub installed it, or updated it once).
- The app targets a recent SDK (all of these target 34 or 35).
- The new APK is signed with the same key as the installed app.

The first install of each app, or the first update of an app installed some other way
(file manager, adb), shows one system dialog. After that, updates are silent.

Google Play Protect is separate. It may warn about any APK it has not seen before.
No code setting turns that off; see "Play Protect" below.

## Features

- Fits the screen: a bottom bar and one column on phones, a side menu and columns on tablets, and details beside the list in landscape.
- Search and filters, an Updates page, and What's new (built from `CHANGELOG.md`).
- Update all in one tap; Reefora Hub updates itself last.
- A pop-up once a day when a new Reefora Hub is out (Update, Later or Skip this version); off in Settings.
- Picks the APK for the device ABI (arm64-v8a, armeabi-v7a, x86_64, x86), else a universal APK.
- Verifies downloads against GitHub's checksum and the release's `SHA256SUMS` when one is published.
- Background check every 6 hours with a notification. Optional silent auto-install on Wi-Fi.
- Add any other GitHub repo with APK releases (the + button). New catalog apps also need a `<queries>` entry in the manifest, or Reefora Hub only sees them after installing them itself.
- The app list also loads from `catalog.json` in this repo, so new apps show up without an Reefora Hub release.
- ETag caching, so checks rarely count against GitHub's 60/hour limit. An optional token lifts it.

## Adding an app to the catalog

Add an entry to `catalog.json` (repo root, read by installed copies) and to
`app/src/main/assets/catalog.json` (the bundled fallback):

```json
{ "id": "myapp", "name": "My App", "repo": "owner/repo", "package": "com.example.myapp" }
```

`"assetPrefix"` limits an app to APKs with that name, for repos that release several apps.
`"tagPrefix"` limits it to releases with that tag, for repos that also release desktop apps.

`"prerelease": true` makes Reefora Hub also consider GitHub pre-releases for that app.

## Play Protect

Play Protect warnings ("Unsafe app blocked", "Install anyway") depend on the APK's
reputation, not on how it is installed. To reduce them:

- Keep the targetSdk current and never change signing keys.
- Submit each release APK to Google for review through the Play Protect appeals form
  for developers.
- Register the signing keys in the Android Developer Console (Android developer verification).

## Build

Plain Java, no AndroidX, no dependencies (JUnit for the tests only). Builds offline.
Every release adds its entry to `CHANGELOG.md` first; the app shows the newest four.
Debug builds install next to the released app (`com.hafij.apphub.debug`).

```bash
source ~/.android/apphub-release.env
~/.local/opt/gradle-8.11.1/bin/gradle --offline testDebugUnitTest assembleRelease
```

The release key lives outside the repo. Every Reefora Hub release must use the same key,
or installed copies cannot update themselves.

## Privacy

Once a day the app tells the developer that one more device uses it: the app's version, the system and a
code that changes every month. No name, file or address is stored, and nothing is sent on the first day.
**Settings › Privacy › Count this device** turns it off.

## License

MIT, see [LICENSE](LICENSE). Reefora Hub has no third-party libraries. Developed by Md. Hafijur Rahman.
This app was generated with AI; developer support may not be available.
