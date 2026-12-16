# 01 — Architecture

## Layers

```
UI (Compose screens)  ──observes──▶  ViewModel (StateFlow<UiState>)
                                         │ calls
                                         ▼
                                  Repository (interfaces in domain, impl in data)
                                    │                 │
                                    ▼                 ▼
                              Room DAOs         FileStore (app-private files)
                                                      
WorkManager workers ──▶ Repository ──▶ NotificationHelper
```

- **UI** knows nothing about Room or files. It renders `UiState` and sends events to the ViewModel.
- **ViewModels** hold screen state, call repositories, and expose `StateFlow`.
- **Repositories** are the single source of truth. They return `Flow` for reads and `suspend` functions for writes.
- **Data** layer: Room entities/DAOs and a `FileStore` that copies, reads, and deletes files in app-private storage.

## Package layout (single `app` module, package-by-feature)

```
com.docvault                    // Kotlin package; the app ID is com.rramprasan.tijori
├── DocVaultApp.kt              // @HiltAndroidApp, notification channels, WorkManager init
├── MainActivity.kt             // single activity, hosts NavHost
├── core/
│   ├── database/               // AppDatabase, converters, migrations
│   ├── files/                  // FileStore, MIME helpers, thumbnail generation
│   ├── scanner/                // DocumentScanner: ML Kit document scanner wrapper (section 9, D55)
│   ├── notifications/          // NotificationHelper, channels
│   ├── security/               // CryptoManager (Keystore), VaultCipher, decrypting file descriptors (section 6)
│   ├── datastore/              // SettingsRepository + AppSettings (app_prefs DataStore, section 8)
│   ├── di/                     // Hilt modules
│   ├── designsystem/           // theme, colors, typography, shared composables
│   └── util/                   // date formatting, Result helpers
├── feature/
│   ├── home/                   // home screen: expiring soon, categories, recent
│   ├── documents/              // list, detail, add/edit, viewer
│   ├── categories/             // manage categories
│   ├── search/
│   ├── reminders/              // reminder list, worker, scheduling
│   ├── security/               // app lock (section 6)
│   ├── backup/                 // backup file export/import, worker, monthly reminder (section 7)
│   ├── onboarding/             // first-launch introduction (section 8)
│   └── settings/               // settings screen, storage usage, licenses (section 8)
└── navigation/                 // routes, NavHost, bottom bar
```

Each feature folder holds its own `data/` (entity, DAO, repository impl), `domain/` (models, repository interface) and `ui/` (screens, ViewModels) where needed. Keep it flat until a folder grows past ~10 files.

## Data model (Room)

### `categories`
| Column | Type | Notes |
|--------|------|-------|
| id | Long PK | auto |
| name | String | unique |
| iconKey | String | maps to a Material icon |
| colorHex | String | |
| isDefault | Boolean | seeded categories cannot be deleted |
| sortOrder | Int | |
| systemKey | String? | unique; marks a category the app relies on: `cards` (section 13, D118) |

Seeded on first launch: Bills, Insurance, Warranty, Identity, Medical, Vehicle, Property, Education, Tax, Cards, Other (Cards has an auto id and `systemKey = cards`).

### `documents`
| Column | Type | Notes |
|--------|------|-------|
| id | Long PK | auto |
| title | String | required |
| categoryId | Long FK → categories | `ON DELETE SET DEFAULT` to "Other" |
| provider | String? | insurer, shop, utility, issuing authority |
| referenceNumber | String? | policy / invoice / serial / ID number |
| issueDate | LocalDate? | purchase date, policy start, bill date |
| expiryDate | LocalDate? | expiry, warranty end, renewal, due date |
| amount | Long? | in minor units (paise/cents) |
| currency | String? | ISO code, default from settings |
| notes | String? | |
| isFavorite | Boolean | |
| createdAt | Instant | |
| updatedAt | Instant | |

### `attachments`
| Column | Type | Notes |
|--------|------|-------|
| id | Long PK | |
| documentId | Long FK → documents | `ON DELETE CASCADE` (also delete file) |
| displayName | String | original file name |
| mimeType | String | `application/pdf`, `image/jpeg`, ... |
| storedPath | String | path **relative** to `filesDir/vault/` |
| sizeBytes | Long | |
| pageCount | Int? | for PDFs |
| createdAt | Instant | |
| recognizedText | String? | text read on the device (section 12, D97): null = not read yet, "" = none found; not in backups |

### `reminders`
| Column | Type | Notes |
|--------|------|-------|
| id | Long PK | |
| documentId | Long FK → documents | `ON DELETE CASCADE` |
| type | enum | `EXPIRY`, `CUSTOM`, `CARD_BILL` (section 13: days before a credit card's due day, monthly, D121) |
| offsetDays | Int? | for EXPIRY: days before `expiryDate` (0 = on the day, -1 = the day after, D30) |
| triggerDate | LocalDate | the computed date to notify |
| repeat | enum | `NONE`, `MONTHLY`, `YEARLY` |
| message | String? | for custom reminders |
| isEnabled | Boolean | |
| lastFiredAt | Instant? | to avoid double notifications: fired = its local date ≥ `triggerDate` (D32) |

### `card_details` (section 13)
| Column | Type | Notes |
|--------|------|-------|
| documentId | Long PK, FK → documents | `ON DELETE CASCADE`; 1:1 with a document in Cards |
| cardType / network | enum | `CREDIT` / `DEBIT` / `PREPAID`; `VISA`, `MASTERCARD`, `RUPAY`, … |
| holderName | String? | |
| last4 | String | shown everywhere, searchable |
| numberSealed | ByteArray? | full number sealed by `CardNumberCipher` (auth-bound Keystore RSA key); null = last 4 only; 1-byte marker = lost (D119) |
| expiryMonth / expiryYear | Int | the document's `expiryDate` is the last day of that month |
| statementDay / dueDay | Int? | credit only; 1–28 or 31 = last day |
| creditLimit | Long? | minor units, currency = the document's |
| helplinePhone | String? | the bank's "block my card" number |

Dates are stored as epoch days (`LocalDate`) and epoch millis (`Instant`) via `TypeConverter`s (D13). Search uses a Room **FTS4** table over `title, provider, referenceNumber, notes`, and a second one (`attachments_fts`) over the text read from each file (section 12); a document matches if either does. Schema changes go through `core/database/DatabaseMigrations.kt` (v1 → v2: section 12, v2 → v3: section 14, v3 → v4: section 13).

## File storage

- Imported files are **copied** into `context.filesDir/vault/<documentId>/<uuid>.<ext>`. The original stays where it was.
- Files not yet attached to a document (camera photos, picked or shared files, document scans) wait in a staging area: `cacheDir/camera/` and `cacheDir/incoming/`. Shared files are copied on arrival because the sender's read grant is temporary. Leftovers older than a day are deleted on app start (D16).
- **Document scanner (section 9, D55):** "Scan document" opens the ML Kit scanner (Google Play services) via `StartIntentSenderForResult`. It writes its page JPEGs and one PDF into `cacheDir/mlkit_docscan_ui_client/` and returns `file://` URIs. `PendingFilesRepository.stageScan` moves them into `cacheDir/incoming/` right away (`StagingArea.stageScannerOutput`), so the scanner's URIs are never kept. Pages become pending files; for scans of 2+ pages the PDF is staged too but kept aside. On Save, "Save photos as one PDF" decides: checked → each scan whose pages are all still attached is saved as the scanner's PDF (other photos are combined by `PdfTools` as before); unchecked → the page images are saved and the scanner's PDF is dropped. Scanner leftovers older than a day are cleaned up with the rest of staging.
- Only `content://` URIs are imported; `file://` is rejected (D17). The one exception is scanner output, and only from inside `cacheDir/mlkit_docscan_ui_client/` (D55). Max 50 MB per file.
- Deleted documents wait in `context.filesDir/trash/<documentId>/` while the Undo snackbar shows, then are removed; leftovers are removed on app start (D50).
- Thumbnails cached in `context.cacheDir/thumbs/` (safe to delete, encrypted since section 6). Images are decoded by Coil; PDFs get page 1 rendered with `PdfRenderer` (D19).
- Opening a file in another app ("Share" / "Open with") decrypts a temporary copy into `cacheDir/share/` and hands out a `FileProvider` (`VaultFileProvider`) URI with a temporary read grant. Only `share/` and `camera/` are mapped, and the receiver sees the original file name (D18, D38). Copies are deleted about an hour after the latest share (`ShareCleanupWorker`) and on app start.

## Security (section 6)

- **Keys (D36):** one AES-256-GCM key in the Android Keystore (alias `docvault_master_v1`, no user authentication, so the reminder worker can run while the phone is locked). It wraps two random 256-bit secrets kept in `noBackupFilesDir/keys/`: `files.key` and `database.key` (`CryptoManager`). Losing the Keystore key makes the data unrecoverable; only the section 7 backup can help.
- **Files (D37):** every vault file and thumbnail is encrypted by `VaultCipher`: AES-256-GCM in 64 KiB segments, header `DVE1 | salt(16) | nonce prefix(7)`, per-file key = HKDF-SHA256(file key, salt), nonce = prefix | segment index | last-segment flag. Images and thumbnails reach Coil as decrypting streams; PDFs reach `PdfRenderer` through a read-only proxy descriptor (`StorageManager.openProxyFileDescriptor`), so nothing plain is written for viewing. Staged files (`cacheDir/camera`, `cacheDir/incoming`) stay plain until saved (at most a day).
- **Database (D39):** Room opens `docvault.db` through SQLCipher (`SupportOpenHelperFactory`) with the raw 32-byte key (`x'…'`, no passphrase derivation). A plain database from before section 6 is converted once with `sqlcipher_export` and swapped in with an atomic rename.
- **Migration:** vault files written before section 6 are encrypted in the background at start (`VaultMaintenance`, DataStore flag `vault_files_encrypted`); reads accept both formats meanwhile.
- **App lock (D40):** `AppLockManager` (process-wide) locks on cold start and after the chosen time in the background (`ProcessLifecycleOwner`, `elapsedRealtime`). `MainActivity` (a `FragmentActivity`) draws `LockScreen` over the still-composed screens, which are hidden from accessibility and keyboard focus while locked. Unlock = `BiometricPrompt` with strong biometrics or the device PIN/pattern/password. "Hide in recent apps" = `FLAG_SECURE`.
- **Notifications (D41):** always `VISIBILITY_PRIVATE` with a generic public version; with the app lock on, the notification itself names no document.

## Backup & restore (section 7)

- **Format (D42):** one file the user saves through the system picker (`CreateDocument`), named `Tijori-backup-YYYY-MM-DD.dvbak`: a zip with `manifest.json` (first), `data.json` (categories, documents, attachments, reminders as JSON), `files/<attachmentId>.<ext>` (decrypted originals) and an optional `skipped.json`. JSON instead of the DB file keeps backups readable across schema versions and independent of the device Keystore.
- **Password (D43):** optional. The zip is then wrapped in `DVBK | version | iterations | salt | nonce prefix` + AES-256-GCM segments (as D37) with a key from PBKDF2-HMAC-SHA256(password, salt). A wrong password fails the first segment's tag → "Wrong password", never a crash.
- **Running (D44):** `BackupWorker` is unique WorkManager work in the foreground (type `dataSync`) with a progress notification on the low-importance "Backup & restore" channel. The password stays in memory (`BackupWorkScheduler`), never in WorkManager's database.
- **Restore (D45):** files are encrypted into `filesDir/restore/<uuid>/` first, then one Room transaction writes all rows (new ids; ids are AUTOINCREMENT so old folders are never reused) and renames the files into `vault/<newId>/`. Replace or Merge (duplicates = same title + reference number + category). Reminder dates are recomputed and the daily reminder work is re-enqueued.
- **Code:** `feature/backup/` — `domain/` (`BackupRepository`, models), `data/` (`BackupFormat`, `BackupCipher`, `BackupExporter`, `BackupImporter`, `BackupPreferences`), `work/` (`BackupWorker`, `BackupWorkScheduler`, `BackupReminder`), `ui/` (`BackupScreen`, dialogs, ViewModel). Settings shows the last backup date and the monthly reminder switch (D46).

## Settings, polish & release (section 8)

- **Settings (D47):** `SettingsRepository` (DataStore `app_prefs`) holds theme, dynamic color, reminder days-before and time, default currency and the onboarding flag. `ReminderScheduler` reads the days-before set; `ReminderWorkScheduler` the time. Storage usage comes from `StorageRepository` (DB files + vault + thumbnail cache).
- **Theme (D48):** `DocVaultTheme(themeMode, dynamicColor)`; on Android 12+ the choice is also the app night mode so the platform splash follows it.
- **Delete with Undo (D50):** `DocumentRepository.deleteWithUndo / undoDelete / finishDelete`; the snackbar is run by the activity-scoped `DeletedDocumentViewModel` in the NavHost so it survives leaving the detail screen.
- **Release (D51):** R8 + resource shrinking; signing from git-ignored `keystore.properties`; versionCode = MAJOR·10000 + MINOR·100 + PATCH. Keep each release's `mapping.txt` to read stack traces.

## Key decisions

| # | Decision | Why |
|---|----------|-----|
| D1 | No `INTERNET` permission | Guarantees offline; users can verify it in app info |
| D2 | `android:allowBackup="false"` plus data extraction rules that exclude everything | Stops Android cloud backup from uploading documents; backup is our own zip (section 7) |
| D3 | Copy files into app storage instead of keeping URIs | URIs break when the source is moved/deleted; we own the copy |
| D4 | Daily WorkManager job for reminders instead of exact alarms | Date-level precision is enough; no `SCHEDULE_EXACT_ALARM` permission; survives reboot |
| D5 | Single Gradle module | App is small; split into modules later only if build time hurts |
| D6 | Money stored as `Long` minor units | Avoids floating-point errors |
| D7 | Tests skipped for now, except unit tests of plain Kotlin since section 17 part C (D190) | Speed up MVP; add later |

## Permissions

| Permission | When | Why |
|------------|------|-----|
| `POST_NOTIFICATIONS` | Android 13+, asked once automatically: on the onboarding reminders page ("Allow notifications", D49) or else the first time a document has reminders; afterwards from the "Notifications are off" banner (D34) | Reminder notifications |
| *(no `CAMERA`)* | — | "Take photo" uses the system camera app (`TakePicture`) and "Scan document" uses the ML Kit scanner inside Google Play services (D55); neither needs the permission in Tijori |
| `USE_BIOMETRIC` (and `USE_FINGERPRINT` on old versions) | Added by AndroidX Biometric (section 6) | App lock prompt |
| `RECEIVE_BOOT_COMPLETED` | Added by WorkManager | Keep reminders after reboot |
| `FOREGROUND_SERVICE_DATA_SYNC` (plus `FOREGROUND_SERVICE` from WorkManager) | Section 7 | Backup / restore run as a foreground job (Android 14+ needs a service type); local files only |

`INTERNET` is removed in the manifest with `tools:node="remove"` (D1); the ML Kit scanner's logging library (`transport-backend-cct`) would otherwise merge it in (D55). `ACCESS_NETWORK_STATE`, `WAKE_LOCK` and `FOREGROUND_SERVICE` come from WorkManager and don't allow network access.

No storage permission is needed: the system file picker (Storage Access Framework) and app-private storage cover everything.
