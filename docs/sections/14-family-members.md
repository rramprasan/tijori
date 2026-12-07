# Section 14 — Family members (post-v1)

**Goal:** Say whose document it is. Each document can belong to one family member ("Amma", "Riya", "Me"). Home, Documents and Reminders can show just that person's papers, and reminders say whose document is due ("Passport · Riya expires in 30 days"). If you never add a family member, nothing in the app changes.

**Depends on:** Sections 2 (data), 4 (document UI), 5 (reminders), 7 (backup), 12 (text recognition, for the "For" suggestion).

**Principle:** Keep it to a name and a color. A person is a label for sorting papers, not a profile. Details like date of birth or blood group belong to a later "emergency sheet" idea, not here.

**Order with section 13:** both change the database and the backup format. This section can be done before or after 13. The one coded first takes **Room v3 / backup format v2**, and the other moves to **Room v4 / backup format v3**. Doing this one first is recommended: it is smaller, and cards (and later ID documents) are better once documents have an owner.

## Questions (answered 2026-12-07: all as recommended, D101–D105)

| # | Question | Answer |
|---|----------|--------|
| Q1 | Can a document belong to **several people** (a joint account, a family floater health policy)? | **One person or no one.** No one means shared by the household (property papers, the electricity bill, a family floater policy). Several owners needs a join table and makes every filter harder; add it later only if it's missed. (D101) |
| Q2 | Picking a person on Home: does it **filter the whole app** (a "viewing as" mode) or **only the screen** you're on? | **Only the screen, and not saved.** A whole-app mode you forget about hides other people's reminders without you noticing. Each screen starts on "Everyone" when the app starts. (D102) |
| Q3 | Filtering by a person: do **shared documents** (no one set) show too? | **No, only that person's.** Shared documents show under "Everyone". A "Shared" chip at the end of the person row shows only the shared ones. (D103) |
| Q4 | Is there a built-in **"Me"**? | **No built-in person.** The list starts empty; the add sheet suggests "Me" as the first name. The user's own documents can also simply stay unassigned. (D104) |
| Q5 | **Deleting a person**: what happens to their documents? | **Documents stay, with no one set.** The confirm dialog says so: "Riya's 6 documents will stay, with no one set." Never delete documents with a person. (D105) |

## Design

### Data model (Room v2 → v3; see "Order with section 13")
- New table **`people`**:

```kotlin
@Entity(tableName = "people", indices = [Index(value = ["name"], unique = true)])
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(collate = ColumnInfo.NOCASE) val name: String,   // unique, like category names
    val colorHex: String,                                          // from CategoryStyle.palette
    val sortOrder: Int,
    val createdAt: Instant,
)
```

- `documents` gets a nullable **`personId`** column: a foreign key to `people.id` with **`ON DELETE SET NULL`** (Q5), plus an index. Null = no one / shared (Q1).
- The migration: `CREATE TABLE people`, then `ALTER TABLE documents ADD COLUMN personId INTEGER REFERENCES people(id) ON DELETE SET NULL` and `CREATE INDEX`. SQLite allows adding a column with a foreign key this way because its default is NULL, so the documents table doesn't need to be rebuilt. Check that the migrated schema matches Room's exported `3.json` (the foreign key must be listed the same way, or Room's check fails on open). If it doesn't match, rebuild `documents` the standard way (new table, copy, drop, rename) and recreate `documents_fts`'s triggers.
- No seed rows: fresh installs and upgraded ones both start with no people.
- `Document` (domain) gains `personId: Long?`. New domain `Person`, `PersonRepository` (observe all with document counts, add, rename, recolor, reorder, delete).
- The person's name is **not** added to `documents_fts` (it would go stale on rename). Search handles names separately (see Screens → Search).

### When person features show
- **No people yet:** nothing new on Home, Documents, Reminders, cards or notifications. Only two places mention people: Settings → **Family members**, and a quiet **"For"** row in Add / Edit whose sheet offers "Add family member".
- **One person or more:** everything below appears.

### Screens
- **Settings → Family members** (new screen, like Categories): one rounded group, each row a colored initial circle, the name and the document count; tap to rename or change the color, arrows to reorder, delete with the Q5 confirm. An "Add family member" button opens a small sheet (name, color chips). The first time, the name field suggests "Me".
- **Add / Edit:** a **"For"** row in the "What" group under the category: shows the person's initial circle and name, or "Everyone" when no one is set. Tapping it opens a sheet: Everyone, each person, then "Add family member" (adds and picks in one go). New documents opened from a person-filtered list start with that person.
  - **Suggestion (section 12):** when a file's read text contains a person's name as a whole word (case- and accent-insensitive, the full name or a first name of 3+ letters), and **exactly one** person matches, the "Found in your file" card adds a **"For: Riya"** chip. It's never filled without a tap, like the other suggestions (D98).
- **Home:** a **person row** under the search pill: Everyone · each person · Shared, as small initial circles with names, scrolling sideways. Picking one filters the hero stats, Expiring soon, Favorites, Recent and the category tile counts. Tapping a category tile then opens that category's list for that person. Not saved (Q2).
- **Documents list:** the person filter as a chip row (same choices) above the existing sort / filter chips. `DocumentListRoute` gets `personId: Long?` and `sharedOnly: Boolean` so Home can open the list already filtered. Kept in `SavedStateHandle` like the other filters.
- **Document card:** a small initial circle in the person's color at the thumbnail's corner, and the name first in the subtitle ("Riya · Star Health"). TalkBack: "For Riya".
- **Detail:** a "For Riya" chip with the circle, next to the category chip (D106; planned as a fact row). Tapping it opens the Documents list filtered to that person.
- **Reminders:** each row's subtitle starts with the person's name. The same person chip row at the top filters the list. Not saved (Q2).
- **Search:** typing a person's name finds their documents: a word that starts any word of a person's name matches (D109; done in memory rather than the planned `LIKE` query), merged with the FTS results. Results show the name like the document card does.
- **Colors:** chosen from `CategoryStyle.palette`. New people get the next color nobody uses yet. The initial circle uses the same tinting as category badges, so it reads in light and dark themes.

### Reminders and notifications
- Notification title: **"Passport · Riya"** (the document title, then the name). Writing it as "Riya's passport" breaks for names ending in "s" and for other languages, so the name stays separate.
- With the app lock on, the existing rule applies (D41): no titles, and no names either.
- No per-person reminder settings.

### Backup & restore (format version 1 → 2; see "Order with section 13")
- `manifest.json`: `formatVersion = 2`, new `personCount`.
- `data.json`: new `people: List<BackupPerson>` (id, name, colorHex, sortOrder, createdAt); `BackupDocument.personId: Long? = null`.
- **Replace:** people are restored as they are, and documents point at them through an id map (like categories).
- **Merge:** a person is matched **by name** (NOCASE). Names not found are added; a matched person keeps this phone's color.
- Version 1 backups restore with no one set on any document. An older app opening a version 2 backup shows the existing "made by a newer version" error.

## Tasks (done 2026-12-07, except the TalkBack check)

### Session 1 — Data
- [x] Room v3: `people`, `documents.personId` (foreign key, index), `MIGRATION_2_3`. Export the `3.json` schema and check the migrated database against it.
- [x] Domain: `Person`, `PersonRepository`. `Document.personId` through the entity, mappers, repository and DAO queries (filtered versions of observe-all / recent / favorites / expiring / by category, or one filter applied in the view models).
- [x] Backup format v2: export and import (Replace and Merge, the id map, matching by name), and version 1 still restores.

### Session 2 — Screens
- [x] Settings → Family members screen and the add / edit sheet; delete confirm (Q5).
- [x] Add / Edit "For" row and sheet; the "For: …" suggestion chip.
- [x] Person row on Home, chip rows on Documents and Reminders, the `DocumentListRoute` arguments.
- [x] Initial circle on document cards, the Detail fact row, name search, TalkBack labels, notification title.
- [x] Hide all of it while there are no people (see "When person features show").

### Session 3 — Check
- [x] On the emulator: upgrade from the current build (documents kept, no one set, nothing new visible), add two people, assign, filter on every screen, rename (cards update), delete (documents stay), a reminder notification shows "· Riya".
- [x] Backup with people → Replace on a fresh install, and Merge into a phone that already has a "Riya". Restore a version 1 backup. (Replace was run on the same emulator, not a fresh install.)
- [ ] Light / dark, font scale 2.0 (the person row and chips scroll, nothing clipped), TalkBack on the new rows. (Light / dark and font scale 2.0 done; TalkBack not yet.)
- [x] Record any new decisions made while coding (next free D numbers) in PROGRESS.md. Q1–Q5 are already D101–D105; new ones are D106–D112.

## Key files
- New: `feature/people/{data,domain,ui}/…` (`PersonEntity`, `PersonDao`, `PersonRepositoryImpl`, `Person`, `PersonRepository`, `PeopleScreen`, `PeopleViewModel`, `PersonAvatar`, `PersonFilterRow`), `app/schemas/…/3.json`.
- Changed: `core/database/{AppDatabase,DatabaseMigrations}.kt`, `core/di/DatabaseModule.kt`, `feature/documents/data/{DocumentEntity,DocumentDao,DocumentMappers,DocumentRepositoryImpl}.kt`, `feature/documents/domain/{Document,DocumentRepository}.kt`, `feature/documents/ui/edit/*` (incl. `FormSuggestions.kt`), `feature/documents/ui/detail/*`, `feature/documents/ui/components/DocumentCard.kt`, `feature/documents/ui/list/*`, `feature/home/ui/*`, `feature/reminders/ui/*`, `feature/reminders/work/ReminderChecker.kt`, `feature/search/ui/SearchViewModel.kt`, `feature/settings/ui/SettingsScreen.kt`, `feature/backup/data/{BackupFormat,BackupExporter,BackupImporter}.kt`, `navigation/{Routes,DocVaultNavHost}.kt`, `res/values/strings.xml`.

## Done when
- Upgrading keeps every document, sets no one on them, and shows nothing new until a family member is added.
- A document can be given to a person, and Home, Documents, Reminders and Search can each show just that person's documents.
- Deleting a person keeps their documents.
- Reminder notifications name the person (and hide it with the app lock on).
- A backup with people restores them on a fresh install (Replace) and matches them by name (Merge). Version 1 backups still restore.
- No new permission, no new library, release build has no INTERNET.

## Out of scope
Several owners per document (Q1); profile details (date of birth, blood group, relation, photo); a separate app lock or hidden documents per person; sharing a person's documents with them (offline only); per-person reminder settings.
