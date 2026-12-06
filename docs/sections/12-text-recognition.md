# Section 12 — Text recognition: autofill and search inside files (post-v1)

**Goal:** Tijori reads the text in your files on the phone. Adding a document then suggests its dates, number, amount, issuer and category, and Search also finds words that only appear inside a file ("nominee", a policy number, "kWh").

**Depends on:** Sections 3 (staging, FileStore), 4 (Add/Edit, Search), 6 (encrypted files), 7 (backup), 9 (scanner).

## Decisions (asked 2026-12-06)
| # | Question | Answer |
|---|----------|--------|
| Q1 | Recognizer: bundled in the app, or downloaded by Play services? | **Bundled** (`com.google.mlkit:text-recognition`, D96). Works offline from the first launch, and on phones without Play services. |
| Q2 | Search text of files already in the vault, or only new ones? | **Existing files too:** a one-time background job reads them (D97). |
| Q3 | Fill the form automatically, or suggest? | **Suggest, tap to apply** (D98). Nothing is filled without a tap. |

## Tasks
- [x] Add ML Kit Text Recognition v2 (Latin, bundled) to the version catalog; licenses list entry.
- [x] `core/ocr/TextReader`: images (scaled to ≤ 2400 px, EXIF-upright) and PDF pages (rendered ~180 dpi) of staged or vault files. Vault files are decrypted on the fly through `DecryptedFileDescriptors`, so no plain copy is written. One read at a time.
- [x] `core/ocr/DocumentTextParser`: rules for dates (day-first, month names, labels such as "Due date", "Valid till", "Bill date"; dates of birth ignored; "From X to Y" ranges), amounts (₹ / Rs / INR, lakh grouping, labels such as "Amount payable", "Total premium"), reference numbers (labelled, then PAN / DL / vehicle / passport patterns), common Indian issuers and a category guess.
- [x] Room v1 → v2 (`DatabaseMigrations.MIGRATION_1_2`): `attachments.recognizedText` + `attachments_fts` (FTS4, unicode61, Room's sync triggers).
- [x] `TextIndexWorker` + `TextIndexScheduler`: reads every attachment with no text yet; enqueued at app start, after files are saved and after a restore.
- [x] Add/Edit: "Found in your file" card under Files with a chip per suggestion, "Fill all", and a close button; a thin progress line while reading.
- [x] Search: documents match on their fields **or** their files' text; results found through a file show an "In file: …" excerpt.
- [x] Check on the emulator (debug and release builds): migration from v1, background read of an existing photo, suggestions from a photo and a PDF, Fill all and single chips, search in photo and PDF text. Permissions unchanged (no INTERNET / CAMERA).

## Done when
- Adding a photo of an insurance policy suggests insurer, dates, policy number, premium and category.
- Adding a PDF bill suggests biller, bill and due date, account number and amount.
- After updating, files already in the vault become searchable by their text without the user doing anything.
- Release APK has the same permissions as before.

## Notes
- Done 2026-12-06. Decisions D96–D99 in PROGRESS.md.
- Read text is **not** in backups: restored files are read again on the new phone (the backup format stays version 1).
- Only the first 3 pages of a PDF, and at most 4 files per add, are read for suggestions; up to 20 pages per PDF are indexed for search; text is capped at 100,000 characters per file.
- Latin script only: Hindi / other Indic text is not recognised yet (ML Kit has a separate Devanagari model).

## Out of scope
Highlighting matches inside the viewer; editing the read text; Devanagari / other scripts; reading text from the card numbers of section 13.
