# Section 5 — Reminders & Notifications

**Goal:** Users get a notification before an insurance renewal, warranty end, bill due date, or any custom reminder — fully offline.

**Depends on:** Sections 2 and 4.

## How it works
1. When a document with an `expiryDate` is saved, create `EXPIRY` reminders for the default offsets (30, 7, 1 days before; configurable in settings). `triggerDate = expiryDate - offsetDays`.
2. When the expiry date changes, recompute those reminders. When it is cleared, delete them.
3. Users can add `CUSTOM` reminders on any date with a message, and choose repeat `NONE` / `MONTHLY` / `YEARLY`.
4. A **daily** `PeriodicWorkRequest` (`ReminderWorker`) runs once a day, ideally around the user's chosen time (default 9:00, set via initial delay):
   - Query enabled reminders with `triggerDate <= today` and not yet fired for this date.
   - Post one notification per document (group them if more than 3).
   - Set `lastFiredAt`. For repeating reminders, move `triggerDate` forward one month/year.
5. Also show a notification on the day of expiry ("expires today") and once after ("expired yesterday").
6. WorkManager survives reboots on its own. Enqueue with `ExistingPeriodicWorkPolicy.KEEP` on app start.

## Tasks
- [x] `ReminderScheduler`: create/recompute/delete reminders for a document (used by `DocumentRepository.save`).
- [x] `ReminderWorker` (`@HiltWorker`, `CoroutineWorker`) + `HiltWorkerFactory` setup in `DocVaultApp` (disable default WorkManager initializer in manifest).
- [x] `NotificationHelper`: channel "Reminders" (default importance); notification with title, "Expires in N days", tap → deep link to document detail; action "Mark as renewed" (opens edit screen).
- [x] Ask `POST_NOTIFICATIONS` (Android 13+) the first time a reminder is created; show a gentle banner if denied.
- [x] Reminders tab screen: upcoming reminders grouped by "This week / This month / Later", toggle on/off, delete.
- [x] Reminder section in Document detail: list + "Add reminder" dialog (date, message, repeat).
- [x] Debug-only menu item "Run reminder check now" (`OneTimeWorkRequest`) to try it without waiting a day.

> Status (2026-12-03): all tasks done and verified on the API 36 emulator. Implementation notes:
> "on the day" / "the day after" are EXPIRY reminders with offset 0 / -1 (D30); sync rules in D31;
> firing rules in D32. Debug menu item lives in the Reminders tab's overflow menu.

## Key files
- `feature/reminders/data/ReminderScheduler.kt`
- `feature/reminders/work/ReminderWorker.kt`
- `core/notifications/NotificationHelper.kt`
- `feature/reminders/ui/RemindersScreen.kt`, `RemindersViewModel.kt`
- Also: `feature/reminders/work/{ReminderChecker,ReminderWorkScheduler}.kt`, `core/notifications/NotificationTarget.kt`,
  `feature/reminders/ui/{ReminderDialog,ReminderRow,ReminderTexts,NotificationAccess}.kt`

## Done when
- Saving a document with expiry date 10 days from today creates reminders; the 7-day and 1-day ones are upcoming, the 30-day one fires on the next check.
- "Run reminder check now" posts the notification; tapping it opens the document.
- The same reminder does not fire twice.
- A yearly reminder moves to next year after firing.
- Reminders still fire after a device reboot.

## Out of scope
Exact-time alarms, snooze (later idea).
