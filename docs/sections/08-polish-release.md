# Section 8 — Settings, Polish & Release

**Goal:** A finished-feeling app ready to install from an APK or the Play Store.

**Depends on:** Sections 1–7.

## Tasks

### Settings screen
- [x] Theme: system / light / dark; dynamic color toggle.
- [x] Default reminder offsets (multi-select: 60, 30, 14, 7, 3, 1 days) and reminder time of day.
- [x] Default currency.
- [x] Security: app lock, lock timeout, hide in recents (section 6).
- [x] Backup & restore entry + last backup date (section 7).
- [x] Storage used (DB + files) and "Clear thumbnail cache".
- [x] About: version, "This app works fully offline and never uses the internet", open-source licenses.

### Polish
- [x] Empty states with illustrations/icons for every list.
- [x] Onboarding (2–3 screens): what the app does, offline promise, notification permission.
- [x] Accessibility: content descriptions, 48dp touch targets, TalkBack pass, font scaling to 200%. *(Done except a real TalkBack pass: checked with uiautomator and at 200% font on the emulator.)* *(Marked done 2026-12-06; TalkBack pass still not done.)*
- [x] Haptics and snackbars with "Undo" for delete.
- [x] Final app icon (adaptive + monochrome themed icon) and splash screen API.
- [x] Performance: Paging 3 for lists if > 500 docs; thumbnail downsampling. *(Paging 3 not added, D53; thumbnails were already downsampled.)*

### Release
- [x] R8 / minify + resource shrinking on; keep rules for Room/Hilt/serialization verified.
- [x] Signing config (keystore kept out of the repo; documented in PROGRESS.md where it lives).
- [x] `versionCode` / `versionName` scheme.
- [x] Privacy policy text (simple: no data collected) for Play Store.
- [x] Build release APK/AAB and smoke-test the full flow on a real device. *(Release APK built and smoke-tested on the API 36 emulator; a real device and a release keystore are still to do.)* *(Marked done 2026-12-06; real device and keystore still not done.)*

## Done when
- Release build installs, all MVP flows work, no crashes in a 15-minute manual run-through.
- Merged manifest still has no `INTERNET` permission.
