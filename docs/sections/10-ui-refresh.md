# Section 10 — UI refresh (post-v1)

**Goal:** Give Tijori a calm, classy, premium feel — like a well-made private vault — and make it easier to scan at a glance, without changing what it does. Fix the theme gaps, give cards and screens a calmer, more consistent look, make expiry urgency clearer, and add smooth, purposeful motion.

**Depends on:** Sections 4, 5 and 8 (all screens exist). No schema change, no new library.

## Constraints for this section
- **No new libraries.** Only `material3`, `material-icons-core` and Compose foundation are available. `material-icons-extended` is **not** a dependency: icons that aren't in core must come from `res/drawable` vectors (e.g. the existing `ic_category_folder.xml`, `ic_offline.xml`) via `painterResource`. Ask before adding anything (e.g. `material3-adaptive-navigation-suite`).
- **No data model change.** Counts and stats are computed in ViewModels from existing repository flows.
- Keep the D54 large-text behavior (font scale ≥ 1.3) and the ≥ 48 dp touch targets. Urgency must never be shown by **color alone**.
- Keep `FLAG_SECURE`. Screenshots on the emulator are black, so add `@Preview`s (light + dark, font scale 1.0 and 1.5) for every new or reworked component, and ask me to look at the real screens on a device.
- Dynamic color (Material You) stays the default on Android 12+; every change must look right with dynamic color **on and off**.

## Design direction — "quiet luxury"
Classy here means **restraint**, not decoration. Every change in this section should pass these rules:
- **Calm color.** Mostly neutral surfaces (teal-tinted greys); the brand teal is used for a few key things (primary action, selected tab, header). Amber/red only for urgency. No gradients except the lock screen and Home header, and those stay subtle (two close tones).
- **Generous space.** 16–24 dp screen padding, 16 dp inside cards, more air between sections (24 dp) than inside them (8 dp). Fewer lines and dividers; spacing and surface tone separate things instead.
- **Typographic hierarchy.** Few sizes, clear contrast: large semibold headlines, quiet `onSurfaceVariant` secondary text, numbers in tabular figures (`fontFeatureSettings = "tnum"`) so amounts and days line up.
- **Soft depth.** Tonal surfaces (`surfaceContainerLow…High`) instead of outlines and shadows; at most one elevated thing per screen (the FAB).
- **Smooth, quiet motion.** Short, eased, never bouncy or flashy; motion explains where things come from and go. Nothing loops, pulses or blinks. Everything turns off with the system "Remove animations" setting.
- **Consistency.** Same corner radii, spacing, icon sizes and motion timings everywhere — that consistency is most of what reads as "premium".

## Findings (what's there today)

| # | Where | Finding |
|---|-------|---------|
| F1 | `core/designsystem/Theme.kt` | The custom `lightColorScheme` / `darkColorScheme` only set ~23 roles. `surfaceContainer*`, `surfaceBright/Dim`, `outlineVariant`, `inverseSurface/OnSurface/Primary`, `scrim` fall back to Material's **baseline purple** palette. With dynamic color off (or Android < 12) the bottom bar (`surfaceContainer`), dialogs (`surfaceContainerHigh`), menus and filled cards get a purple-grey tint that clashes with the teal brand. |
| F2 | `core/designsystem/` | No `Shapes` defined; corners are ad hoc (`RoundedCornerShape(6.dp)` on badges, `8.dp` in categories, defaults elsewhere). |
| F3 | Home, list, search | Every block is an `OutlinedCard` — category tiles, document cards, favorites. Stacked outlines look busy and flat. |
| F4 | `ExpiryBadge`, `ExpiringCard` | Urgency is color only (red / orange / yellow). Hard for color-blind users and in dark mode. |
| F5 | `HomeScreen` | Top bar is just "Tijori" + a search icon. No summary of the vault's state; search is easy to miss. The "offline" footer is plain tertiary text. |
| F6 | `HomeScreen.CategoryTile` | Small badge on an outlined tile; empty categories look the same as full ones. |
| F7 | `DocumentDetailScreen` | Title is a 1-line `TopAppBar` title, so long names get cut. 4 actions + overflow crowd the bar. Attachments, facts and reminders are separate outlined blocks with no visual hierarchy. |
| F8 | `DocumentListScreen` | Sort hides behind a ⋮ icon (looks like "more", not "sort"). Expiry-sorted lists have no grouping. |
| F9 | `RemindersScreen` | Section headers are small primary text; rows have no date anchor, so the list is hard to scan by date. |
| F10 | `LockScreen` | Plain lock icon + text + button on the background; not branded. |
| F11 | `DocVaultNavHost` | No enter/exit transitions; screens cut instantly. |
| F12 | `TopLevelDestination` | Documents tab uses the generic `List` icon. |
| F13 | Whole app | Almost no motion: no shared transitions, no predictive-back animation (`android:enableOnBackInvokedCallback` isn't set), loading shows a spinner that flashes briefly, favorite / toggles change instantly. |

## Tasks

### A. Foundation (do first)
- [x] **Full color schemes (F1).** Fill every M3 role in `Color.kt` / `Theme.kt` for light and dark, derived from the existing teal seed (tone-based: `surfaceContainerLowest…Highest`, `surfaceBright`, `surfaceDim`, `outlineVariant`, `inverseSurface`, `inverseOnSurface`, `inversePrimary`, `scrim`, `surfaceTint = primary`). Keep the current primary / tertiary / error values.
- [x] **Shapes (F2).** Add `DocVaultShapes` (extraSmall 6, small 10, medium 16, large 20, extraLarge 28 dp) and pass it to `MaterialTheme`. Replace hard-coded `RoundedCornerShape`s with `MaterialTheme.shapes.*`.
- [x] **Spacing tokens.** Small `Dimens` object (4 / 8 / 12 / 16 / 24 dp, screen padding 16, card padding 16, section gap 24) used by the screens touched in this section.
- [x] **Typography polish.** In `Type.kt`: headlines slightly tighter letter spacing (-0.25 sp), `titleMedium`/`titleLarge` semibold, `labelSmall` +0.5 sp letter spacing for overlines; a `TextStyle` extension or style for tabular numbers used by amounts, day counts and dates.
- [x] **Motion tokens (`core/designsystem/Motion.kt`).** Durations: short 150 ms, medium 300 ms, long 450 ms. Easings: `Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)`, `EmphasizedDecelerate = (0.05, 0.7, 0.1, 1)`, `EmphasizedAccelerate = (0.3, 0, 0.8, 0.15)`. One spring for small UI feedback: `spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)` (no visible bounce). A `rememberReducedMotion()` helper that is true when `Settings.Global.ANIMATOR_DURATION_SCALE == 0`; every animation below uses these tokens and snaps when reduced motion is on.

### B. Cards and badges
- [x] **Card style (F3).** Replace `OutlinedCard` in `DocumentCard`, Home tiles and favorites with filled `Card` on `surfaceContainerLow` (no outline). Keep outlines only where a card sits on a same-colored container.
- [x] **DocumentCard.** Thumbnail / category badge with `shapes.medium` corners; title `titleMedium`; subtitle + expiry badge on one line when it fits (FlowRow otherwise); favorite heart stays trailing. A 4 dp urgency accent strip on the leading edge for expired / ≤ 7 days.
- [x] **ExpiryBadge (F4).** Add a leading 14 dp icon per urgency — expired: `Icons.Filled.Warning`, ≤ 7 days: `Icons.Filled.DateRange` (or a drawable "schedule" vector), ≤ 30 days: same, later: none. Pill shape (`shapes.extraSmall` → full rounding). Icon has no content description (text already says it).

### C. Home
- [x] **Vault summary header (F5).** Replace the plain title area with a header card on `primaryContainer`: "Tijori" + a short line ("12 documents · 2 expiring this month · 1 expired"). Each stat is a tappable chip that opens the document list with the matching filter (Expired → `EXPIRED` filter; Expiring → expiry sort). Hide stats that are 0. Counts come from `HomeViewModel` (no schema change).
- [x] **Search pill.** Under the header, a full-width search "field" (rounded `shapes.extraLarge`, `surfaceContainerHigh`, search icon + "Search documents") that navigates to `SearchRoute`. It's a button with role, not a real text field. Keep the top-bar search icon only on other tabs.
- [x] **Expiring soon cards.** Big days-left number ("5" + "days left" / "Expired" / "Today") on top, title + provider below, urgency icon from B. Same width (200 dp), equal height in the row.
- [x] **Category tiles (F6).** Filled tile tinted with the category color at ~12 % alpha over `surfaceContainerLow`; icon top-left, name + count below, left-aligned. Categories with 0 documents use `onSurfaceVariant` text and no tint. Keep 3 / 2 columns (D54).
- [x] **Offline footer.** Small `AssistChip`-style label with `ic_offline` drawable: "Works offline · stored only on this phone".

### D. Document detail (F7)
- [x] Use `LargeTopAppBar` with `exitUntilCollapsedScrollBehavior`; the expanded title may wrap to 2 lines.
- [x] Top bar actions: Favorite + overflow only. Move **Edit** to a FAB (`Icons.Filled.Edit`) and **Share** / **Delete** into the overflow (Delete keeps D50 Undo, no dialog).
- [x] **Attachments strip:** horizontal row of large previews (≈ 120×160 dp, `shapes.medium`), page count badge for PDFs, "+ Add files" tile at the end. Tapping opens the viewer as today.
- [x] **Key facts card:** 2-column grid (label `labelMedium` / value `bodyLarge`) for expiry, amount, reference number, provider, issue date, notes — only fields that are set (labels from `CategoryFieldLabels`, so Bills still say "Due date"). Long-press the reference number to copy (snackbar "Copied"; set `ClipDescription.EXTRA_IS_SENSITIVE` on Android 13+ so the system clipboard preview hides it).
- [x] **Reminders:** collapse automatic reminders into one summary row ("30, 7, 1 days before · on the day") with an expand chevron; custom reminders listed under it. (Answers the open question "5 automatic reminders… too many rows?" — record the decision.)

### E. Documents list (F8)
- [x] Replace the ⋮ sort menu with a **sort chip** at the start of the filter row ("Sort: Expiry date ▾") that opens the same menu. Add a `Icons.Filled.Check` on the active option (already there).
- [x] When sorted by expiry, insert headers: Expired · This week · This month · Later · No expiry date (computed in the ViewModel; `stickyHeader` in the LazyColumn).

### F. Reminders (F9)
- [x] Leading **date tile** on each `ReminderRow`: day number (`titleLarge`) over short month (`labelSmall`) on `secondaryContainer`, `shapes.small`, 48 dp.
- [x] Section headers as `titleMedium` with a count ("This week · 3").

### G. Lock screen and polish
- [x] **Lock screen (F10):** vertical gradient `primaryContainer → surface`, app icon in a 96 dp circle, "Tijori is locked" headline, unlock button full width at the bottom (thumb reach).
- [x] **Bottom bar icon (F12):** Documents tab uses `ic_category_folder` (filled + outlined variant drawables if needed) instead of `List`.
- [x] Empty states: tint the icon disc with `secondaryContainer` on secondary screens (Reminders, filtered list) so Home's `primaryContainer` one stays the "hero".

### H. Motion (F11, F13)
> **Moved to [section 11](11-signature-ui-motion.md) (D65)** — groups D and E there cover every item below, expanded. Don't work on H here; it stays as a record.

All with Compose animation APIs already in the BOM (`AnimatedContent`, `animate*AsState`, `SharedTransitionLayout`, `Modifier.animateItem()`) and Navigation Compose's built-in transitions — **no new library**. Use the tokens from group A only.
- [ ] **Screen transitions.** In `DocVaultNavHost`: switching tabs = fade-through (old fades out 90 ms, new fades in 210 ms with a 0.96→1 scale). Pushed screens = shared-axis X (slide 30 dp from the end + fade, 300 ms, Emphasized); pop reverses. Viewer opens with a fade + 0.92→1 scale.
- [ ] **Predictive back.** Add `android:enableOnBackInvokedCallback="true"` to `<application>` so Navigation Compose plays the back-gesture preview (Android 14+). Check the existing `BackHandler`s (onboarding, edit-discard dialog) still work.
- [ ] **Shared element: card → detail.** Wrap the NavHost in `SharedTransitionLayout`; the document's thumbnail/category badge and title in `DocumentCard` / `ExpiringCard` morph into the detail screen's attachment preview and large title (`sharedBounds`, keys `"doc-thumb-$id"` / `"doc-title-$id"`). Also attachment preview → Viewer. If a key isn't on screen (e.g. opened from a notification), fall back to the normal transition.
- [ ] **Home entrance.** On first composition per app start only: sections fade in and rise 8 dp, staggered 40 ms, max ~5 items (not every list row). Not repeated when returning to Home.
- [ ] **No spinner flash.** Local loads are fast: show nothing for the first 200 ms, then a quiet placeholder; content fades in (150 ms). Replace the bare `CircularProgressIndicator` on Home, Documents, Reminders, Detail.
- [ ] **Lists.** `Modifier.animateItem()` (fade + placement, tokens) in Home, Documents, Reminders and Search, so filtering, sorting, delete/undo and favorites reorder smoothly.
- [ ] **Micro-interactions (with the existing haptics):** favorite heart scales 1→1.15→1 with the spring and cross-fades its color; reminder switch fades the row's secondary text; filter / sort chips animate their check icon in; the Detail **Edit** FAB and Home **Add document** extended FAB collapse to icon on scroll down and expand on scroll up (`expanded = …` with `animateContentSize`).
- [ ] **Collapsing headers.** Detail `LargeTopAppBar` and the Home summary header collapse smoothly with scroll (title moves into the small bar, header fades and shrinks).
- [ ] **Expiry numbers.** On Home's "Expiring soon" cards and the summary header, numbers change with `AnimatedContent` (slide up + fade) when they update — no count-up on first show.
- [ ] **Unlock.** On successful unlock the lock icon cross-fades to an open lock and the lock screen fades + scales up to 1.04 while the app fades in beneath (≈ 300 ms). On failure: a single short horizontal shake (no repeat) + error haptic.
- [ ] **Onboarding.** Page illustration moves at 0.5× the page swipe (parallax); the page indicator dot widens for the current page.
- [ ] **Reduced motion.** With "Remove animations" on, every item above snaps (checked on the emulator with `adb shell settings put global animator_duration_scale 0`).

### I. Check
> **Moved to section 11, group G (D65).**

- [ ] `./gradlew assembleDebug assembleRelease` with no new warnings.
- [ ] Previews render for every changed component (light/dark, font scale 1.5).
- [ ] On the emulator (uiautomator): content descriptions unchanged or better, nothing cut off at font scale 2.0, dynamic color on and off.
- [ ] Ask me to review the look on a real phone (FLAG_SECURE blocks screenshots).

## Out of scope
- Tablet / foldable layouts (would want `material3-adaptive-navigation-suite` — ask first).
- ~~Custom fonts.~~ Decided: **Fraunces** for the wordmark, display and headline styles (D59, done in session 1). Original note: a bundled display font in `res/font` (no library, no download) would add a lot to the classy feel — e.g. an elegant serif only for the "Tijori" wordmark and screen headlines, with the system font for everything else. It's a brand decision and adds a font licence (to the licenses list, D52): **ask me first** and propose 2–3 open-licence (OFL) options.
- Any change to features, data, reminders logic or file handling.

## How to run this section

Three sessions, one after the other. Each starts in a **new chat** with the full standard prompt, so it works from the docs (not a long history). Motion goes last so it's tuned on the final layouts.

### Before you start
- Read this file's "Design direction" and task groups; change anything you disagree with now — the sessions follow this file.
- **Back up the project** (it is not a git repo): zip the folder, or better `git init` + a first commit so any session can be undone.
- Have a real phone ready: FLAG_SECURE blocks emulator screenshots, so you check the look yourself.

### The task block
Paste the full block from `docs/STANDARD_PROMPT.md` and replace its "Task for this session" part with this (only the `Goal:` line changes per session):

```text
## Task for this session
Section: 10 – UI refresh
Goal: <see the session below>
Feel: calm, classy, premium ("quiet luxury" in the section file) —
      restraint over decoration; follow the design direction rules.
Extra notes:
- No new libraries, no schema change (see "Constraints" in the section file).
- Icons not in material-icons-core come from res/drawable vectors.
- Must look right with dynamic color ON and OFF, light and dark, and at
  font scale 1.5–2.0 (keep D54).
- Urgency is never color-only.
- Every animation uses the Motion.kt tokens and snaps when "Remove
  animations" is on. Nothing bouncy, looping or flashy.
- Add @Preview (light/dark, fontScale 1.5) for every changed component,
  since FLAG_SECURE makes emulator screenshots black.
- Record new decisions (next free number after D55) in PROGRESS.md, incl.
  the card style and the shapes scale.
- Stop at the end of the goal, build, and tell me exactly what to look at
  on my phone.
```

### Session 1 — foundation, cards, Home (A–C)
```text
Goal: Groups A (foundation incl. typography and motion tokens) and
      B (cards and badges), then C (Home).
```
- It will ask about a bundled font: pick one of its options or say "no font".
- Check on your phone: Home in light and dark, with Settings → "Dynamic color" on and off, and at a large font size.

### Session 2 — detail, list, reminders, lock screen (D–G)
```text
Goal: Groups D–G (detail, list, reminders, lock screen, polish).
```
- Check: the detail screen of a document with a long title and several files, the Documents list sorted by expiry, the Reminders tab, the lock screen.

### Session 3 — motion and final check (H–I)
```text
Goal: Group H (motion), then I (check).
```
- Check: opening/closing documents, the back-swipe gesture, tab switching, unlocking — smooth, nothing bouncy.
- Turn on Settings → Accessibility → **Remove animations**: everything still works, just without motion.

### Fixes inside a session
Stay in the same chat and use the short prompt:
```text
Continue DocVault section 10. Same rules as docs/STANDARD_PROMPT.md. Task: <what to fix>. Update docs/PROGRESS.md when done.
```

### Between sessions
- Check `docs/PROGRESS.md` was updated (tasks ticked here, a Work log entry) — the next session reads it to know where to pick up.
- Commit (or zip a copy) before starting the next session.
- If a session asks to add a library or change the data model, the answer is normally **no**; this section needs neither.

### When all three are done
Mark section 10 ✅ in `PROGRESS.md`, then return to the open release items: real-device run, TalkBack pass, release keystore.
