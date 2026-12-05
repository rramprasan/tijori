# Section 4 — Document UI

**Goal:** The main screens to browse, add, edit, find, and delete documents.

**Depends on:** Sections 2 and 3.

## Screens

### Home
- "Expiring soon" cards (next 30 days, plus anything already expired), sorted by date, colored by urgency (expired = red, ≤7 days = orange, ≤30 days = yellow).
- Category grid with icon, name, and document count.
- Recent documents (last 10) and Favorites row.
- FAB "Add document".

### Document list
- Opened from a category, "All", or Favorites.
- Item: thumbnail, title, provider, expiry badge.
- Sort: recently added, title, expiry date. Filter chips: has expiry, expired, favorites.

### Document detail
- Attachments carousel (tap → viewer from section 3).
- All metadata fields; "Expires in N days" badge.
- Reminders list for this document (managed in section 5).
- Actions: edit, favorite, share file, delete (with confirm dialog).

### Add / Edit document
- Attach files: pick file, take photo (from section 3); remove attachment.
- Fields: title*, category* (dropdown), provider, reference number, issue date, expiry/due date (Material 3 DatePicker), amount + currency, notes, favorite.
- Field labels change by category (e.g. Insurance → "Insurer", "Policy number", "Renewal date"; Warranty → "Shop / brand", "Serial number", "Warranty ends"; Bills → "Biller", "Bill number", "Due date"). Keep a simple `CategoryFieldLabels` map.
- Save validates title + category; on save with an expiry date, create default reminders (section 5 hook; TODO until then).
- Unsaved-changes dialog on back.

### Search
- Search bar with live results from FTS (debounced 300 ms).
- Recent searches stored in DataStore (optional).

### Manage categories
- List, add, rename, change icon/color, reorder, delete custom categories (documents move to "Other").

## Tasks
- [x] `HomeScreen` + `HomeViewModel`
- [x] `DocumentListScreen` + VM (sort/filter state)
- [x] `DocumentDetailScreen` + VM
- [x] `DocumentEditScreen` + VM (handles both add and edit; `documentId: Long?` in route)
- [x] `SearchScreen` + VM (with recent searches in DataStore)
- [x] `CategoriesScreen` + VM
- [x] Shared composables: `DocumentCard`, `ExpiryBadge`, `CategoryChip`, `EmptyState`, `ConfirmDialog`, `DateField`
- [x] Wire routes into the NavHost; remove the debug button from section 2 (and the section 3 files lab).
- [x] Share-in ("Share to Tijori") opens Add Document with the shared files attached.

## Done when
- A user can add a document with files, see it on Home and in its category, open it, edit it, search for it, and delete it.
- Expiring-soon list updates immediately after editing a date.
- Rotating the device keeps form input (state in ViewModel / `SavedStateHandle`).

## Out of scope
Scheduling notifications (section 5), app lock (section 6).
