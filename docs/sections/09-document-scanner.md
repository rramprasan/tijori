# Section 9 — Document Scanner (post-v1)

**Goal:** Replace plain "Take photo" with an Adobe Scan–style scanner: automatic edge detection, crop and straighten, clean-up filters, several pages per scan, and the result saved as one PDF or as separate images.

**Depends on:** Sections 3, 4 and 6 (staging, Add/Edit Document, encryption). Starts after v1.0 ships.

## Decision needed first (ask before coding)

This section adds a library, which the standard prompt's hard rules don't allow without asking. Settle the open question "Camera: simple system camera intent or CameraX / ML Kit document scanner?" in PROGRESS.md and record the answer as a new decision (next free number after D54).

| Option | How it works | Offline / privacy | Cost |
|---|---|---|---|
| **A. ML Kit Document Scanner** (`com.google.android.gms:play-services-mlkit-document-scanner`) — *recommended* | Google's ready-made scanner screen. The app gets back page images and/or one PDF | Processing stays on the device, inside Google Play services. Tijori itself needs **no INTERNET or CAMERA permission**. Play services downloads the scanner model itself. Needs Play services, so it won't run on Huawei or de-Googled phones | Small dependency; about a day of work |
| B. OpenCV + CameraX | We build edge detection, straightening and filters ourselves | Everything stays inside the app, with no Google dependency | +10–30 MB per CPU architecture; several days of work; needs the `CAMERA` permission |
| C. Commercial SDK (Scanbot, Genius Scan SDK, Dynamsoft) | A polished scanner that works offline | Inside the app | Paid licence |

Whichever option is chosen, keep the current `TakePicture` flow as the fallback.

> If A is chosen, record in the decision that Play services is not a "cloud SDK" under the hard rules: nothing leaves the device, and the merged manifest must still have no `INTERNET` permission (check with `aapt dump permissions`). Add the library to the licenses list (D52).

**Decided 2026-12-04: option A (D55).**

## Tasks (assuming option A)
- [x] Add `play-services-mlkit-document-scanner` to `gradle/libs.versions.toml` (latest stable version) and `app/build.gradle.kts`.
- [x] Release build: check that R8 still works (the library brings its own consumer rules) and that the merged manifest has no `INTERNET` or `CAMERA` permission.
- [x] `DocumentScanner` wrapper (in `core/files/` or `core/scanner/`, injected with Hilt):
  - Options: `SCANNER_MODE_FULL`, gallery import allowed, page limit (e.g. 20), result formats JPEG + PDF.
  - Gets the start intent with `getStartScanIntent(activity)`. If that fails (no Play services, or the module isn't ready), reports "unavailable" so the UI can fall back.
- [x] Add/Edit Document (`DocumentEditScreen` + `DocumentEditViewModel`):
  - Add a **"Scan document"** action next to "Pick file" / "Take photo". Rename "Take photo" if it is now only the fallback.
  - Launch the scanner with `ActivityResultContracts.StartIntentSenderForResult()`. Read the result with `GmsDocumentScanningResult.fromActivityResultIntent`.
  - Hand the returned URIs to `PendingFilesRepository.stage(uris)` (copies them into `cacheDir/incoming`, as share-in does). Never keep the scanner's URIs.
  - Several pages: follow the "Save photos as one PDF" checkbox (D29). Checked → stage the scanner's PDF. Unchecked → stage the page JPEGs. Don't build a second PDF with `PdfTools`.
  - Cancel → nothing staged, no error. Failure → snackbar, then offer "Take photo" instead.
- [x] Show "Scan document" only when the scanner is available. Otherwise keep today's UI unchanged.
- [x] Strings in `res/values/strings.xml`. Give the new action a content description for TalkBack.
- [x] Update `docs/01-architecture.md` (staging flow, permissions table) and `docs/00-overview.md` (tech stack, "Camera / scan" row).

## Key files
- `gradle/libs.versions.toml`, `app/build.gradle.kts`
- `core/files/StagingArea.kt`, `feature/documents/domain/PendingFilesRepository.kt` (should need no changes; `stage(uris)` already copies)
- `feature/documents/ui/edit/DocumentEditScreen.kt`, `DocumentEditViewModel.kt`
- `feature/settings/ui/LicensesScreen.kt`, `res/raw/` (licence entry)

Implementation note: the scanner returns `file://` URIs in `cacheDir/mlkit_docscan_ui_client/`, which `stage(uris)` rejects (D17). Scans go through `PendingFilesRepository.stageScan` → `StagingArea.stageScannerOutput` instead, which moves files from that folder only.

## Done when
- On a phone with Play services: Scan document → a 3-page scan → the pages appear as pending files. Saving creates one encrypted PDF (checkbox on) or three encrypted images (checkbox off).
- Cancelling the scanner leaves the form unchanged.
- On an emulator image without Play services, "Scan document" is hidden and "Take photo" still works.
- `aapt dump permissions` on the release APK shows no `INTERNET` and no `CAMERA`.
- Rotating the device or locking the app during a scan doesn't lose the result or the form input.

## Out of scope
OCR and searchable text (possible later section with bundled `com.google.mlkit:text-recognition`), a custom in-app camera UI, and re-editing the pages of a saved document.

---

## Session prompt

Paste this at the start of the session. It is [STANDARD_PROMPT.md](../STANDARD_PROMPT.md) with the task part filled in. The rest is copied from that file unchanged.

```text
You are working on DocVault, an OFFLINE-ONLY Android app that stores personal
documents (bills, insurance, warranties, IDs, medical, vehicle, property, etc.)
locally on the device and reminds the user before expiry / due dates.

## Read first
1. docs/README.md                      – index
2. docs/00-overview.md                 – product, features, tech stack
3. docs/01-architecture.md             – layers, packages, data model, decisions
4. docs/PROGRESS.md                    – what is done, what is next
5. docs/sections/09-document-scanner.md – the section for this session

## Task for this session
Section: 09 – Document scanner
Goal: First confirm the scanner option with me (the "Decision needed first" table;
      recommended: A, ML Kit Document Scanner) and record it as a decision in
      PROGRESS.md. Then do the section's tasks.
Extra notes: ML Kit runs inside Google Play services. Tijori must still have no
      INTERNET permission and no CAMERA permission. Check the merged release
      manifest. Keep TakePicture as the fallback when the scanner is unavailable.
      Scanner output goes through PendingFilesRepository.stage(); never keep its URIs.

## Hard rules
- Offline only. NEVER add the INTERNET permission, network libraries, analytics,
  crash reporting, ads, or any cloud SDK.
- Keep android:allowBackup="false"; documents must not reach Android cloud backup.
- Stack: Kotlin, Jetpack Compose + Material 3, MVVM with StateFlow, Hilt, Room,
  Coroutines/Flow, Navigation Compose (type-safe), DataStore, WorkManager, Coil.
  Do not add other libraries without asking and recording why in PROGRESS.md.
- Follow the package layout in docs/01-architecture.md (package-by-feature).
- UI never touches DAOs or files directly: Screen -> ViewModel -> Repository.
- Files are copied into filesDir/vault/ via FileStore; never keep external URIs.
- Money is stored as Long minor units. Dates use java.time (LocalDate/Instant).
- All versions go in gradle/libs.versions.toml.
- TESTS ARE SKIPPED FOR NOW: do not write unit/UI tests or add test dependencies.
- Do not change the data model or a recorded decision without asking first.
- Strings go in res/values/strings.xml (no hard-coded UI text).
- Keep changes scoped to this section. Leave TODO(section-N) comments for
  work that belongs to a later section.

## Working style
- Before coding, list the files you will create/change in a short plan.
- Write complete, compiling code; no placeholders like "// implement here"
  unless marked TODO(section-N).
- After coding, make sure the project builds (./gradlew assembleDebug).
- Tell me how to check the result manually on a device/emulator.

## When you finish
Update docs/PROGRESS.md:
- Tick finished tasks in the section table and the section file checklist.
- Add a dated entry to the Work Log (what was done, files touched).
- Add any new decisions to the Decisions table and questions to Open Questions.
- Set "Current focus" / "Next up".
```
