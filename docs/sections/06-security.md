# Section 6 — Security (App Lock & Encryption)

**Goal:** Documents are protected if someone else picks up the phone or copies the app's storage.

**Depends on:** Sections 1–5.

## Tasks

### App lock
- [x] Setting "Lock app" (off by default). When on, show a lock screen on cold start and after N minutes in background (default 1 min).
- [x] Use `BiometricPrompt` with `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` (falls back to device PIN/pattern; no app-specific PIN to forget).
- [x] Track background time with `ProcessLifecycleOwner`.
- [x] `FLAG_SECURE` option to hide content in recent apps and block screenshots (on by default when lock is on).
- [x] Hide notification content on lock screen (`VISIBILITY_PRIVATE` with public version "You have a document reminder").

### File encryption
- [x] `CryptoManager`: AES-256-GCM key in Android Keystore (`KeyGenParameterSpec`, no user-auth requirement so reminders still work in background).
- [x] `FileStore` writes encrypted streams (IV prefixed to file) and decrypts on read. Viewer and thumbnails read through `FileStore`.
- [x] Sharing a file out decrypts to a temp file in `cacheDir/share/` and cleans it up later.
- [x] One-time migration: encrypt files created before this section.

### Database encryption
- [x] Add SQLCipher (`net.zetetic:sqlcipher-android`) with a random passphrase, itself encrypted by the Keystore key and kept in app-private storage.
- [x] Migrate the existing plain DB to encrypted (export/attach), or accept a clean start if the app has not been released yet — record the choice in PROGRESS.md.

## Done when
- With lock on, the app asks for biometrics/PIN on start and after the timeout.
- Files under `vault/` are not readable as PDF/JPEG when pulled off the device (`adb`), but open fine in the app.
- The DB file cannot be opened by a plain SQLite browser.
- Reminders still fire while the app is locked.

## Notes
- `androidx.security:security-crypto` (EncryptedFile) is deprecated — use the Keystore directly.
- Done 2026-12-03. Choices recorded in PROGRESS.md D36–D41:
  - The Keystore key wraps two random secrets (file key, DB key) instead of encrypting data itself (speed).
  - File format: AES-256-GCM in 64 KB segments (streaming + random access). PDFs are read through
    `StorageManager.openProxyFileDescriptor`, so no plain copy is written for viewing. Thumbnails are encrypted too.
  - DB: the existing plain DB is **migrated** with `sqlcipher_export` (not a clean start), so test data survives.
  - With the lock on, reminder notifications show no document details at all (`VISIBILITY_PRIVATE`
    alone still shows them on phones set to "show all notification content").
- If the Keystore key is lost (e.g. device reset), data is unrecoverable; the backup in section 7 must handle this.
