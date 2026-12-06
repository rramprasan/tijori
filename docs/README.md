# Tijori — Documentation

**Tijori** (Hindi/Urdu for a home safe) is an **offline-only Android app** for keeping all personal documents in one place: bills, insurance policies, warranties, IDs, medical records, vehicle papers, and more. It also **reminds you** before things expire or fall due (insurance renewal, warranty end, bill due date).

> The working/code name is **DocVault**: the project folder, Kotlin package `com.docvault` and class names (`DocVaultApp`, `DocVaultTheme`, ...) keep it. Only the user-facing name is Tijori (decision D11).

Nothing ever leaves the device. The app does not request the `INTERNET` permission.

## How to use these docs

| File | What it is for |
|------|----------------|
| [00-overview.md](00-overview.md) | Product vision, features, non-goals, tech stack |
| [01-architecture.md](01-architecture.md) | Layers, package layout, data model, key technical decisions |
| [sections/](sections/) | The project split into build sections, one file per section |
| [STANDARD_PROMPT.md](STANDARD_PROMPT.md) | The prompt to paste at the start of every AI/dev work session |
| [PROGRESS.md](PROGRESS.md) | Live status of every section, work log, decisions, open questions |

## Build sections (in order)

| # | Section | File |
|---|---------|------|
| 1 | Project setup & app shell | [sections/01-project-setup.md](sections/01-project-setup.md) |
| 2 | Data layer (Room DB, repositories) | [sections/02-data-layer.md](sections/02-data-layer.md) |
| 3 | File storage (import, camera, viewer) | [sections/03-file-storage.md](sections/03-file-storage.md) |
| 4 | Document UI (home, list, detail, add/edit, search) | [sections/04-document-ui.md](sections/04-document-ui.md) |
| 5 | Reminders & notifications | [sections/05-reminders.md](sections/05-reminders.md) |
| 6 | Security (app lock, encryption) | [sections/06-security.md](sections/06-security.md) |
| 7 | Local backup & restore | [sections/07-backup-restore.md](sections/07-backup-restore.md) |
| 8 | Settings, polish & release | [sections/08-polish-release.md](sections/08-polish-release.md) |
| 9 | Document scanner (post-v1) | [sections/09-document-scanner.md](sections/09-document-scanner.md) |
| 10 | UI refresh (post-v1) | [sections/10-ui-refresh.md](sections/10-ui-refresh.md) |
| 11 | Signature look & motion (post-v1) | [sections/11-signature-ui-motion.md](sections/11-signature-ui-motion.md) |
| 12 | Text recognition: autofill & search in files (post-v1) | [sections/12-text-recognition.md](sections/12-text-recognition.md) |
| 13 | Credit & debit cards (post-v1, planned) | [sections/13-cards.md](sections/13-cards.md) |
| 14 | Family members (post-v1, planned) | [sections/14-family-members.md](sections/14-family-members.md) |

Sections 1 → 5 make the **MVP**. Sections 6 → 8 harden and ship it. Sections 9 → 13 come after v1.0.

> **Tests are skipped for now.** No section should add test code until PROGRESS.md says otherwise.
