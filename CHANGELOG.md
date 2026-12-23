# Changelog

App Hub shows the four newest releases from this file under "What's new".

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
