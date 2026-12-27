# Changelog

Reefora Hub shows the four newest releases from this file under "What's new".

## 1.4.2 - 2026-12-27

### Fixed
- Updates no longer stop with "Too many active sessions". Reefora Hub now closes old installs that were never confirmed, also the ones that are already stuck.

## 1.4.1 - 2026-12-27

### New
- A pop-up tells you when a new version of Reefora Hub is out and installs it when you press Update. You can skip a version, or turn the pop-up off in Settings.
- Settings has Check now for a new version of Reefora Hub.

### Improved
- Every download is compared with the checksum that GitHub gives for it.
- After you allow Reefora Hub to install apps, the update goes on by itself, also when Android restarts the app.

## 1.4.0 - 2026-12-24

### New
- Update checks no longer need a GitHub login. They go through the developer's own server, so GitHub's limit of 60 checks an hour is no longer in the way.
- The app counts how many devices use it: once a day it sends its version, the system and a code that changes every month, no name and no files. Turn it off with Count this device in Settings.

### Removed
- Reefora Office was removed from the list. Its successors are Reefora Writer, Slides and Sheets.

## 1.3.0 - 2026-12-24

### New
- Reefora Hub looks for updates after your phone starts and tells you with a notification.
- Settings shows whether update notifications are allowed, and one tap opens the switch.

### Improved
- Tapping an update notification opens the Updates page.

## 1.2.0 - 2026-12-24

### New
- App Hub is now called Reefora Hub.
- The apps in the list show their new Reefora names and icons.

### Improved
- The icon you know stays, with a small coral added.
- Your settings, added apps and installed apps stay as they are.

## 1.1.0 - 2026-12-23

### New
- Tablet layout: a side menu, app cards in columns, and details next to the list in landscape.
- Phone layout: a bottom bar for Apps, Updates and Settings, within thumb reach.
- Search, and filters for installed and not installed apps.
- An Updates page with everything that needs updating, and its progress.
- What's new: opens once after an update, and stays available in Settings.

### Improved
- Bigger text and buttons, and better support for large font sizes and screen readers.
- App details have their own panel, with readable release notes.
- Settings are saved as soon as you change them.
- Turning the screen no longer checks every app again.

### Fixed
- Harbor Files showed "No release with an APK yet" when many desktop releases were newer. App Hub now looks further back for the Android version.
- A download that stalls now says so, instead of only "timeout".

## 1.0.10 - 2026-12-15

### New
- Office Writer, Office Slides and Office Sheets.

## 1.0.9 - 2026-11-30

### New
- Inkwell PDF.

### Removed
- Markd.

## 1.0.8 - 2026-11-22

### Improved
- Apps in the catalog are checked against their known signing key before installing.

### Fixed
- Test versions such as 1.0.0-rc1 are no longer treated as newer than the final version.
- An app whose installed version can't be read is no longer updated automatically.
- A failed install no longer stays on "Installing…".
