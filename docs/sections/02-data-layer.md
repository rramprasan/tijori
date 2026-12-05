# Section 2 — Data Layer

**Goal:** Room database with categories, documents, attachments, and reminders, plus repositories that the UI can use.

**Depends on:** Section 1.

See the data model in [../01-architecture.md](../01-architecture.md#data-model-room).

## Tasks
- [x] Entities: `CategoryEntity`, `DocumentEntity`, `AttachmentEntity`, `ReminderEntity` with foreign keys and indexes (`documents.categoryId`, `documents.expiryDate`, `attachments.documentId`, `reminders.documentId`, `reminders.triggerDate`).
- [x] `TypeConverters` for `LocalDate`, `Instant`, enums.
- [x] FTS4 table `documents_fts` (contentEntity = `DocumentEntity`) on `title, provider, referenceNumber, notes`.
- [x] DAOs:
  - `CategoryDao`: observe all (with document counts), insert, update, delete.
  - `DocumentDao`: observe all, by category, favorites, recent, expiring between dates, by id with attachments + reminders (`@Relation`), search via FTS, insert/update/delete.
  - `AttachmentDao`: by document, insert, delete.
  - `ReminderDao`: by document, due on or before a date and enabled, insert/update/delete.
- [x] `AppDatabase` (version 1, `exportSchema = true`, schema dir `app/schemas`).
- [x] Seed default categories on first create (`RoomDatabase.Callback`).
- [x] Domain models (`Document`, `Category`, `Attachment`, `Reminder`) and mappers from entities. UI uses domain models only.
- [x] Repository interfaces + implementations: `CategoryRepository`, `DocumentRepository`, `ReminderRepository`.
- [x] Hilt `DatabaseModule` providing DB, DAOs, repositories.
- [x] Deleting a document also deletes its attachment files (call `FileStore` from section 3; leave a TODO until then). → `TODO(section-3)` left in `DocumentRepositoryImpl.delete` / `deleteAttachment`.

## Key files
- `core/database/AppDatabase.kt`, `Converters.kt`
- `feature/*/data/*Entity.kt`, `*Dao.kt`, `*RepositoryImpl.kt`
- `feature/*/domain/*.kt`
- `core/di/DatabaseModule.kt`

## Done when
- App launches and the database file is created with 10 seeded categories (check with Android Studio → App Inspection → Database Inspector).
- A temporary debug button (removed later) can insert a document and it shows up in the Database Inspector.
- Schema JSON is generated in `app/schemas/`.

## Out of scope
Files on disk, UI screens, reminder scheduling.
