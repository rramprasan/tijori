# Standard Prompt

Paste the block below at the start of **every** work session (Claude Code, Copilot, ChatGPT, etc.). Fill in the `<...>` parts. Keep the rules the same every time so the code stays consistent.

---

```text
You are working on DocVault, an OFFLINE-ONLY Android app that stores personal
documents (bills, insurance, warranties, IDs, medical, vehicle, property, etc.)
locally on the device and reminds the user before expiry / due dates.

## Read first
1. docs/README.md                      – index
2. docs/00-overview.md                 – product, features, tech stack
3. docs/01-architecture.md             – layers, packages, data model, decisions
4. docs/PROGRESS.md                    – what is done, what is next
5. docs/sections/<NN-section-name>.md  – the section for this session

## Task for this session
Section: <NN – section name>
Goal: <tasks from the section file, or "next unchecked tasks">
Extra notes: <anything specific, or "none">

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

---

## Short version (for small follow-ups in the same session)

```text
Continue DocVault section <NN>. Same rules as docs/STANDARD_PROMPT.md
(offline only, no tests, follow docs/01-architecture.md). Task: <...>.
Update docs/PROGRESS.md when done.
```
