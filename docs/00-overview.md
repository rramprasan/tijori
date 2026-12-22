# 00 — Product Overview

## Vision

One private, offline place on your phone for every important document, and a reminder before anything expires.

## Who it is for

Anyone who loses track of paper or PDF documents spread across WhatsApp, email, Downloads, and drawers, and misses renewal dates for insurance, warranties, or bills.

## Core principles

1. **Offline only.** No network permission, no accounts, no cloud, no analytics.
2. **Your files stay yours.** Files are copied into app-private storage; backups are files *you* choose where to save.
3. **Fast capture.** Adding a document should take under 15 seconds: pick or scan a file, choose a category, optionally set an expiry date.
4. **Never miss a date.** Expiry and due dates turn into reminders automatically.
5. **Simple first.** Ship the MVP (sections 1–5) before adding extras.

## Features

### MVP (sections 1–5)
- Add a document with one or more files (PDF, images) from the file picker or camera.
- Categories: Bills, Insurance, Warranty, Identity, Medical, Vehicle, Property, Education, Tax, Other (user can add their own).
- Metadata per document: title, category, provider/issuer, document/policy number, issue date, expiry/due date, amount, notes, favorite.
- Browse by category, list of recent items, favorites.
- Search by title, provider, number, and notes.
- View files inside the app (images and PDFs); share a file out on purpose.
- Reminders: automatic reminder N days before expiry/due date (default 30, 7, 1 days); custom reminders; repeat yearly/monthly for recurring bills and policies.
- "Expiring soon" section on the home screen.

### After the MVP (sections 6–8)
- App lock with biometrics / device PIN.
- Encrypted files and database at rest.
- Backup to a single `.zip` file (to a folder or USB / SD card the user picks) and restore from it.
- Settings: theme, default reminder days, reminder time of day.
- Polish: empty states, accessibility, dark mode, app icon, release build.

### After v1.0 (sections 9–14)
- Document scanner (section 9), new look and motion (sections 10–11).
- On-device text recognition (section 12): suggests dates, numbers, amounts, issuer and category from a file, and Search finds words inside files.
- Credit & debit cards with a second lock on the card number (section 13, planned).
- Family members: say whose document it is and filter by person (section 14, planned).

### Money (section 17, from 1.1.0)
- Income and expenses in a few taps, with receipts read on the phone; a Money tab that stays hidden until turned on.
- Monthly, quarterly and yearly bills and subscriptions with due notifications, Mark paid and auto-debit.
- Loans and EMIs: repayment schedule, balance still owed, prepayment and rate changes.
- Credit card bills, month and year reports with CSV export, budgets, lend and borrow.

### Later ideas (not planned yet)
- Tags and custom fields per category.
- Home screen widget for expiring items.

## Non-goals
- No cloud sync, login, or sharing between devices (backup file is the only way data moves).
- No iOS / web version for now.
- No automated tests for now (they will come later).

## Tech stack

| Concern | Choice |
|---------|--------|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM, single-activity, unidirectional data flow (StateFlow) |
| DI | Hilt |
| Database | Room (SQLite) |
| Async | Kotlin Coroutines + Flow |
| Navigation | Navigation Compose (type-safe routes) |
| Preferences | DataStore (Preferences) |
| Background work | WorkManager |
| Camera / scan | "Scan document": ML Kit Document Scanner inside Google Play services (edge detection, crop, filters, multi-page, PDF; section 9, D55). "Take photo": system camera intent (`TakePicture`), also the fallback on phones without Play services |
| Text recognition | ML Kit Text Recognition v2 (Latin), model bundled in the APK, runs on the device (section 12, D96) |
| PDF viewing | `android.graphics.pdf.PdfRenderer` (built in, offline) |
| Image loading | Coil |
| Security | AndroidX Biometric; Android Keystore AES-GCM for files; SQLCipher for DB (section 6) |
| Build | Gradle Kotlin DSL + version catalog (`libs.versions.toml`) |
| Min SDK | 26 (Android 8.0) |
| Target / compile SDK | latest stable |
