# Section 7 — Local Backup & Restore

**Goal:** Users can move all their documents to a new phone or keep a safe copy, without any cloud.

**Depends on:** Sections 2, 3, 6.

## Backup format
A single file `Tijori-backup-YYYY-MM-DD.dvbak` (a zip, optionally password-encrypted; user-facing name per D11):
```
manifest.json      // app version, DB schema version, created at, counts
data.json          // categories, documents, attachments, reminders (kotlinx-serialization)
files/<attachmentId>.<ext>   // decrypted originals
skipped.json       // optional, last: attachments whose file couldn't be read while writing
```
JSON instead of copying the raw DB file keeps backups readable across schema versions and independent of the device Keystore.

## Tasks
- [x] Export: `ActivityResultContracts.CreateDocument("application/octet-stream")` → user picks location (Downloads, SD card, USB).
- [x] Optional backup password: encrypt the zip with AES-GCM using a key from PBKDF2(password, salt). Warn that a lost password = lost backup.
- [x] Run export/import in a foreground `CoroutineWorker` with a progress notification (big backups).
- [x] Import: `OpenDocument` → validate manifest → ask "Replace all data" or "Merge" → write DB rows in one transaction, re-import files through `FileStore` (re-encrypting with this device's key).
- [x] Map old IDs to new IDs on merge; skip exact duplicates (same title + reference number + category).
- [x] Recompute reminder trigger dates after restore and re-enqueue the worker.
- [x] Settings shows "Last backup: date" and an optional monthly "Time to back up" reminder.

## Done when
- Backup file created on device storage and can be copied to a computer.
- Fresh install + restore brings back all documents, files, categories, and reminders.
- Wrong password gives a clear error, not a crash.

## Out of scope
Automatic cloud backup, Google Drive.

## Notes
- Done 2026-12-04. Choices recorded in PROGRESS.md D42–D46:
  - No password = a plain zip any computer can open. With a password the whole zip is encrypted:
    header `DVBK` + PBKDF2-HMAC-SHA256 (310,000 iterations, stored in the header) + the same
    64 KiB AES-GCM segments as vault files (D37). The password dialog has "Use a password" on by default.
  - Passwords are never written to disk or put in WorkManager data; they live in memory until the
    worker starts. If the app is killed mid-way the job ends as "interrupted" and isn't re-run silently.
  - Restore stages every file (encrypted with this phone's key) in `filesDir/restore/<uuid>/`, then
    writes all rows in one transaction and renames the files into `vault/<newId>/`. Any failure rolls
    back and leaves the app as it was.
  - Replace deletes current documents and custom categories; the 10 seeded categories take the
    backup's names/icons/colors/order. Merge maps seeded categories by id, others by name.
  - Reminder recompute: EXPIRY trigger = expiry − offset (rows are not re-created, so ones the user
    deleted stay deleted, D31); repeating custom reminders move to their next date ≥ today; `lastFiredAt` is kept.
  - Monthly reminder: off by default, checked by the daily reminder job.
