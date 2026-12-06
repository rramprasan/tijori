# Section 11 — Signature look & motion (post-v1)

**Goal:** Make Tijori feel *finished and memorable* the first time someone opens it — striking but minimal. Section 10 made the screens calm and consistent; this section gives the app a **signature** (a recognisable brand look, a few "wow" moments) and brings it to life with a complete **motion system**, while keeping the screens as uncluttered as they are now.

**Depends on:** Section 10 groups A–G (foundation, cards, Home, detail, list, reminders, lock screen). Section 10's motion and final-check groups (H, I) are **folded into this section** (D65), so there is one place for all motion work.

**Principle:** *Minimal, with moments.* Fewer things on screen, each made with more care; one accent; a handful of moments that feel special. Flashy comes from **motion and craft**, never from more color, more decoration or more elements.

## Why the app still feels "basic" (diagnosis)

Found by reading the code after you tried the APK on your phone (2026-12-05):

| # | Cause | Evidence |
|---|-------|----------|
| W1 | **Nothing moves.** There is not a single `animate*`, `AnimatedVisibility`, `AnimatedContent` or nav transition in the app. Screens cut, lists jump, numbers swap, favorites flip instantly. Static apps read as "unfinished" no matter how good each frame is. | `grep animate` → only the onboarding pager scroll. `Motion.kt` tokens exist but are unused. |
| W2 | **The brand disappears on most phones.** Dynamic color (Material You) is **on by default**, so on Android 12+ the teal + gold identity is replaced by wallpaper tones — the app looks like any stock Material app. | `AppSettings.dynamicColor = true`. |
| W3 | **Half the screens never got the refresh.** Edit (8 stacked `OutlinedTextField`s), Settings (9 plain `ListItem`s), Search, Categories, Backup, Viewer still use stock top bars and default components, next to the restyled Home / Detail. The mix is what makes it feel incomplete. | Component survey per screen. |
| W4 | **The brand is timid.** The gold of the icon's clasp (D60) appears nowhere in the app; Fraunces is only on a few headlines; the "vault" idea has no visual moment (opening, locking, saving). | `Color.kt`, `Type.kt`, `LockScreen.kt`. |
| W5 | **Spinners and hard cuts in key moments.** 7 bare `CircularProgressIndicator`s; system splash cuts straight to Home; save / delete / unlock have no visual confirmation beyond a snackbar. | `grep CircularProgressIndicator`. |
| W6 | **Debug build on the phone.** `Tijori-debug.apk` runs Compose un-optimised (no R8, debug checks on), so scrolling and any animation stutters on a real phone. Motion must be judged on an optimised build. | `apk/Tijori-debug.apk`. `assembleRelease` already signs with the debug key when no release keystore exists, so it installs fine. |

## Constraints for this section
- **Section 10 rules still apply** (no schema change, D54 large text, ≥ 48 dp targets, urgency never color-only, `FLAG_SECURE`, previews light/dark × font scale 1.0/1.5, strings in `strings.xml`).
- **No new third-party library.** Allowed: everything already in the Compose BOM / Material 3 / foundation (`SharedTransitionLayout`, `AnimatedContent`, `Modifier.animateItem()`, `graphicsLayer`, `Canvas` + `PathMeasure`), Navigation Compose's transitions and predictive back, and framework `AnimatedVectorDrawable` XML (splash). **Ask first** before adding any artifact, even a first-party one (e.g. `compose-animation-graphics` for `animatedVectorResource`, `profileinstaller` for baseline profiles) and record it in PROGRESS.md.
- **Material 3 Expressive APIs** (`MotionScheme`, `LoadingIndicator`, `ButtonGroup`, shape morphing) are still `@ExperimentalMaterial3ExpressiveApi` in the BOM in use. Don't build on them without asking; the motion here is done with stable APIs and the `Motion.kt` tokens.
- **Performance is part of the look.** Every animation runs at the display's frame rate on a mid-range phone in the **release** build: animate `graphicsLayer` (alpha, scale, translation) rather than layout size where possible; no recomposition per frame (use lambda modifiers / `drawWithCache`); no animation over long lists.
- **Everything respects "Remove animations"** (`rememberReducedMotion()` → snap) and nothing loops forever except a skeleton shimmer while something is actually loading.

## Design direction — "Minimal, with moments"

Keeps section 10's "quiet luxury" and adds a signature on top. Every change must pass these rules:

1. **One ink, one metal.** Deep teal is the ink (surfaces, text, primary action). **Brass gold** (from the icon's clasp, D60) is the metal: used for *brand moments only* — the wordmark's hairline, the lock / unlock keyhole, onboarding, splash, the "saved" seal, the selected-tab dot. Never on data, never on urgency (amber/red keep that meaning), at most one gold thing per screen.
2. **Brand first, wallpaper optional.** The app's own palette is the default; Material You becomes an opt-in ("Match wallpaper colors") — *decision to confirm, see below*.
3. **A real dark mode.** Dark is the showcase: "midnight vault" — near-black teal background, surfaces stepping up in tone, teal light instead of shadows, gold slightly warmer. It should look intentional, not inverted.
4. **Editorial type.** Fraunces for every screen title, big numbers (days left, counts) and empty-state headlines; system font for everything you read or type. Big, confident titles; quiet body text. Two weights per screen.
5. **Fewer, larger things.** Prefer one big number to three small labels; one hero per screen; group settings and form fields into a few rounded groups instead of long ruled lists. Remove every divider that spacing can replace.
6. **Motion explains, then gets out of the way.** Things come from where you tapped and go back there. Navigation 300–450 ms emphasized; feedback 100–200 ms; nothing slower than 600 ms except the one-time opening moment.
7. **Three motion characters only:**
   - *Standard* — tweens with `Motion.Emphasized*` for state changes and navigation.
   - *Feedback* — `Motion.feedbackSpring` (no bounce) for presses, toggles, chips.
   - *Signature* — a new `Motion.signatureSpring` (damping ≈ 0.7, ≤ 4 % overshoot, a visible but tiny settle) reserved for **the five signature moments** in group D. Nowhere else.
8. **Touch feels physical.** Every tappable card / tile / pill shrinks slightly while pressed (0.97) and springs back; key moments pair with a haptic.

## Decisions to make before session 1

Answer these at the start of session 1 (the session should ask). Recommendation first.

| # | Question | Options |
|---|----------|---------|
| Q1 | Dynamic color default (W2) | **A. Off by default for new installs and existing ones**, toggle renamed "Match wallpaper colors" (recommended: the brand is the classy part) · B. Off for new installs only · C. Keep on |
| Q2 | Gold accent value | **A. Brass `#C9A227`-ish tuned for contrast in light/dark** (recommended) · B. Exactly the icon's `#F9A825` · C. No gold, teal only |
| Q3 | Signature spring with a tiny overshoot (rule 7) | **A. Yes, only for the five signature moments** (recommended) · B. No overshoot anywhere (section 10 rule) |
| Q4 | Opening moment (D1) on every cold start or once per day? | **A. Every cold start, ≤ 700 ms, skippable by touch** (recommended) · B. Only the first launch after install/update |

**Answered 2026-12-05 (session 1):** Q1 **A** (off for everyone, D66) · Q2 **A** (brass, D67) · Q3 **A** (signature spring only for group D, D69) · Q4 **B** — the opening moment plays only on the first launch after an install or update (D70); other cold starts go straight to Home.

## Tasks

### A. Signature foundation (do first)
- [x] **Brand-first color (Q1).** Default `dynamicColor = false` (migrate per the Q1 answer); Settings label "Match wallpaper colors" with a one-line hint. Everything below must still look right with it on.
- [x] **Brass accent.** Add a `BrandColors` (`brass`, `onBrass`, `brassSoft` for light and dark) exposed through a `LocalBrandColors` CompositionLocal (not an M3 role, so dynamic color never overrides it). Contrast ≥ 3:1 against the surfaces it sits on.
- [x] **Midnight dark palette.** Retune the dark scheme: background/surface ≈ `#0A1214`, containers stepping up in ~4 % tone, `primary` slightly brighter teal, `outlineVariant` subtler. Keep D56 (every role set). Check contrast of `onSurfaceVariant` text ≥ 4.5:1.
- [x] **Type system finish.** Fraunces also for `titleLarge` (screen titles) and a new `numeralLarge` / `numeralMedium` style (Fraunces, tabular, used by days-left, counts, amounts in hero spots). Body/labels stay system. Document the 7 styles actually used; remove ad-hoc `copy(fontSize=…)`.
- [x] **Motion tokens v2 (`Motion.kt`).** Add `DURATION_XSHORT = 100`, `DURATION_XLONG = 600`, `signatureSpring` (Q3), `stagger(index, step = 35 ms, max = 6)`, and ready-made specs: `enterFade`, `exitFade`, `sharedAxisX`, `fadeThrough`, `containerTransform` bounds spec. Every task below uses only these.
- [x] **`Modifier.pressScale()`** in `core/designsystem` (interaction-source driven, 0.97, feedback spring, `graphicsLayer` only) and apply it to every clickable `Card`, tile, pill and list row with a background.
- [x] **Shared top bar.** *(Search keeps a small bar with the query field as its title, the shared back button and colors, until group B docks the field.)* One `DocVaultTopBar` (large collapsing, Fraunces title, consistent back icon / actions / scroll behaviour) used by **every** secondary screen: Documents, Reminders, Settings, Categories, Backup, Search results, Licenses, Edit. The title cross-fades into the small bar on scroll.
- [x] **"Optimised" build for judging the look (W6).** *(Install `apk/Tijori-preview.apk` = `app/build/outputs/apk/release/app-release.apk`, copied after every session.)* Document `./gradlew assembleRelease` (already debug-signed without a keystore) as the build to install on the phone for every check in this section; rename the output in `apk/` to `Tijori-preview.apk`. No new build type unless needed.

### B. Unify the untouched screens (W3)
- [x] **Add / Edit document.** Grouped form: a header with the category as a big tinted icon + Fraunces title field (borderless, large); fields in 2–3 filled groups (`surfaceContainerLow`, `shapes.large`) — *What* (title, category, provider) · *Dates* (issue, expiry with quick chips "+1 year", "+6 months") · *Details* (number, amount, notes). Category picker as a horizontal chip row with icons. Files as the same strip as Detail. A sticky bottom bar with the Save button (full width, 56 dp) that lifts above the keyboard. Same fields and behaviour as today — layout only.
- [x] **Settings.** Grouped rounded sections (Appearance · Security · Reminders · Backup · About), each row with a 40 dp tinted icon circle, title + current value, chevron or switch; no dividers. A small header card at the top: app icon + "Tijori" + "Offline · Encrypted · Version x" in quiet text.
- [x] **Search.** Search field docked at the top, auto-focused, `shapes.extraLarge`; before typing: recent searches as chips + "Browse by category" icon row; results as `DocumentCard`s with the **matched text highlighted** (brand-tinted background, not bold only); "No results" empty state with the query echoed.
- [x] **Viewer.** Immersive: true black behind pages in both themes, chrome (top bar + page pill) fades out after 3 s / on tap and back on tap, page indicator pill `x / n` in tabular figures.
- [x] **Categories & Backup.** Same shared top bar, grouped rows, tinted icon circles; Backup's status as one hero card ("Last backup 3 days ago" in Fraunces numerals + button) instead of several cards.
- [x] **Dialogs → sheets where it reads better.** Sort options, reminder add/edit, theme picker and "Add files" choices become `ModalBottomSheet`s with a drag handle and large rows; confirm dialogs stay dialogs (Fraunces title, already).
- [x] **One snackbar style.** App-wide `DocVaultSnackbar`: inverse surface, `shapes.large`, leading icon (check / undo / warning), slides up 16 dp + fades; action text in `inversePrimary`.
- [x] **Icon consistency.** One style: outlined for unselected / filled for selected, 24 dp, same stroke. Replace any icon that clashes with a drawable vector in the same style (no extended icons library).

### C. Living Home
- [x] **Hero header 2.0.** Deep teal card (`primary` → slightly darker teal, two close tones) with `onPrimary` text in light *and* dark; the "Tijori" wordmark in Fraunces display with a short **brass hairline** under it; the stats as big Fraunces numerals ("12" documents · "2" expiring · "1" expired) with small labels, still tappable (D58). A very soft radial light in the top corner (static `Brush.radialGradient`, ≤ 8 % alpha) for depth.
- [x] **Days-left ring on "Expiring soon" cards.** A thin circular arc around the big number: full = 30 days, empty = today; colored by urgency (with the existing icon, so not color-only). Draws in once (450 ms) when the card first appears.
- [x] **Greeting line** above the header in quiet text: "Good morning" / "afternoon" / "evening" + the date — makes Home feel alive without data.
- [x] **Collapsing header.** On scroll the hero shrinks and fades, the wordmark moves into a small top bar (with the search icon), which gains a `surfaceContainer` background only once content scrolls under it.
- [x] **FAB.** "Add document" extended FAB collapses to the icon on scroll down and expands on scroll up (`animateContentSize`, standard tween).

### D. The five signature moments (`Motion.signatureSpring` allowed only here)
- [x] **D1. Opening the vault (cold start).** Android 12+ splash uses an `AnimatedVectorDrawable` of the app icon: the clasp's keyhole turns and the folder flap lifts (≤ 700 ms, framework XML, no library). Then the splash icon hands off to Home: the hero header scales from 0.94 and fades in while the sections below rise 12 dp in a stagger (max 6 items). Older Android: just the Home entrance. Q4 decides how often.
- [x] **D2. Unlock.** The lock badge's keyhole rotates a quarter turn (brass), the lock screen scales to 1.06 and fades while the app underneath fades/scales in from 0.96 (≈ 400 ms). Failure: one short horizontal shake (3 × 6 dp, 300 ms) + error haptic. Locking again (timeout) plays the reverse quickly (200 ms).
- [x] **D3. Card → document (container transform).** `SharedTransitionLayout` around the NavHost: tapping a `DocumentCard` / expiring card expands the **card's container** into the detail screen (bounds + corner radius morph), the thumbnail into the first attachment preview, the title into the large title (`sharedBounds`, keys `doc-card-$id`, `doc-thumb-$id`, `doc-title-$id`). Back (including predictive back) reverses it into the same card. Attachment preview → Viewer the same way. If the card isn't on screen (notification, search deep link) fall back to shared-axis.
- [x] **D4. FAB → Add document.** The "Add document" FAB expands into the Edit screen (container transform from the FAB's bounds and shape); cancel shrinks it back into the FAB.
- [x] **D5. Saved.** On save, a brass **seal** (circle + check, drawn with `PathMeasure` path-trim, 500 ms) appears briefly on the Edit screen before it closes; the new / updated card then lands in the list with a soft teal highlight that fades out over 1.2 s. Delete: the card collapses (height + fade) and the Undo snackbar slides in; Undo re-expands it in place.

### E. Motion everywhere else (from section 10 group H, expanded)
- [x] **Navigation.** *(Session 3: tab fade-through and shared axis X (D82). Session 4: bottom bar icon cross-fade + pop and the brass dot.)* Tabs = fade-through (out 90 ms, in 210 ms + 0.96→1 scale). Pushed screens = shared axis X (30 dp + fade, 300 ms, emphasized); pop reverses. Bottom bar: selected icon cross-fades outlined → filled with a small scale, plus a brass dot under the label (rule 1).
- [x] **Predictive back.** *(Session 4, D88: pushed screens pop with `Motion.popExit` (slide + 0.9 + late fade) and 28 dp corners, which the gesture seeks; container screens reverse their transform. The edit-discard, onboarding and lock-screen `BackHandler`s still intercept as before.)* `android:enableOnBackInvokedCallback="true"`; while dragging back the current screen scales to 0.9 with rounded corners and follows the finger (Navigation Compose seekable transitions); the previous screen is visible underneath. Check the existing `BackHandler`s (onboarding, edit-discard dialog).
- [x] **No spinner flash → skeletons.** *(Session 4, D89: `LoadingContent` on Home, Documents, Reminders, Categories, Edit, Viewer and each PDF page; Detail keeps "nothing" while loading; the backup "Checking…" dialog keeps its indeterminate indicator.)* A `LoadingContent` wrapper: nothing for the first 200 ms, then skeleton shapes of the real layout (cards, tiles, header) with a slow single-direction shimmer (1.2 s, low contrast); content cross-fades in (150 ms). Replaces all 7 `CircularProgressIndicator`s except inside the backup progress dialog (keep a determinate indicator there).
- [x] **Lists.** *(Session 3: Home and Documents. Session 4: Reminders, Search, Categories, and the first-appearance rise on Documents, Reminders and Categories (D94).)* `Modifier.animateItem()` (fade + placement with the tokens) in Home, Documents, Reminders, Search, Categories, so filter / sort / favorite / delete-undo animate. First appearance of a screen: rows rise 8 dp + fade, staggered, max 6 rows, once per screen visit (not on every recomposition, not on back navigation).
- [x] **Numbers.** *(Session 4, D91: hero stats, list / reminder group counts, the viewer page pill and Backup's days roll; the Expiring ring's days don't.)* Counts, days left and page counters change with an odometer roll (`AnimatedContent`, per digit, slide up/down by direction + fade). On cold start only, the Home header stats count up once (≤ 600 ms).
- [x] **Micro-interactions.** Favorite heart: scale 1 → 1.2 → 1 (feedback spring) + color cross-fade + `ToggleOn` haptic. Chips: check icon slides/fades in, container color animates. Switches: row's secondary text fades. Expand/collapse (automatic reminders, D61): chevron rotates 180°, content `AnimatedVisibility` expand + fade. Text fields: helper/error text slides in.
- [x] **Empty states.** *(The icon draws in with a clockwise sweep instead of a path trim, D90.)* The icon disc scales in from 0.9 and its icon draws in (path trim) once; text fades in 80 ms later.
- [x] **Onboarding.** Illustration parallax at 0.5× the swipe; page indicator: current dot widens to a pill (brass); the last page's "Get started" button morphs from the "Next" button (width + text cross-fade). Finishing onboarding plays the D1 Home entrance.
- [x] **Scroll polish.** Top bars gain their container color only when content scrolls under them (`TopAppBarDefaults` scroll behaviour colors); lists overscroll with the platform stretch (default — make sure nothing disables it).
- [x] **Reduced motion.** *(Checked on the emulator with all three animation scales at 0: screens complete at once. The splash AVD's end frame needs a fresh install on a phone.)* With "Remove animations" on, every item in C, D and E snaps; the splash AVD shows its end frame. Check with `adb shell settings put global animator_duration_scale 0`.

### F. Craft details (the "completed" feel)
- [x] Status / navigation bar icons always contrast with what's under them (light icons over the hero header and the viewer, dark elsewhere in light theme).
- [x] Every screen has a designed empty, loading and error state (list them in PROGRESS.md as checked). — *Session 2: empty and error states. Session 4: loading skeletons (list in PROGRESS.md, session 4 work log).*
- [x] Text never truncates mid-word where a 2nd line is possible (titles, chips); numbers use tabular figures everywhere.
- [x] Ripples tinted with the content color (default M3), never grey boxes on colored surfaces; no visible focus/ripple overflow outside rounded shapes (`clip` before `clickable`).
- [x] Consistent edge spacing: every screen's content starts at the same 16 dp (24 dp for hero headers), titles align with content.
- [x] Haptics map: Confirm (save, unlock), Reject (unlock fail), ToggleOn/Off (favorite, switches), LongPress (copy), SegmentTick (sort/filter chip). Nothing else vibrates.
- [x] App-wide audit at font scale 2.0, light/dark, wallpaper colors on/off. — *Session 4 on the emulator: Home, Documents, Detail, Add document at 2.0×; Home / Documents dark; wallpaper colors on (brass stays brass).*

### G. Check
- [x] `./gradlew assembleDebug assembleRelease` with no new warnings; release APK copied to `apk/Tijori-preview.apk`.
- [x] Previews (light/dark, font scale 1.5) for every new or reworked component, incl. skeletons and the seal.
- [x] *(Passed 2026-12-06 on a Galaxy S23: 0.9 % scroll Home · 3.9 % tabs · 4.4 % open a document. Session 4: not measurable on this emulator — even the session 3 build has 14–25 % janky frames and a 26–32 ms median there; this session's build was equal or better (8.6 / 13.4 / 16.6 % vs 14.2 / 25.0 / 15.4 %). Needs a real phone.)* Frame check on the emulator: `adb shell dumpsys gfxinfo com.docvault` after opening a document, scrolling Home and switching tabs on the **release** build — janky frames < 5 %.
- [x] Reduced-motion pass (E, last task).
- [x] Ask me to review on my phone, with the list of the five signature moments to try. *(Session 4 hand-off.)*

## Out of scope
- Features, data, reminders logic, file handling — layout and motion only.
- Tablet / foldable layouts, widgets, Wear OS.
- Custom illustrations beyond simple vector icons (ask if you want hand-made artwork for onboarding / empty states — would be a separate task).
- Sound effects.
- Baseline profiles (`profileinstaller` / macrobenchmark) — worth it later for start-up smoothness, but new dependencies: ask first.

## How to run this section

Four sessions, one after the other, each in a **new chat** with the full standard prompt (it works from the docs, not a long history). Install the **release** build on your phone after each session (W6).

### Before you start
- Back up the project (zip, or better `git init` + first commit — it's still not a git repo).
- Read "Design direction" and "Decisions to make" and change anything you disagree with now.

### The task block
Paste the full block from `docs/STANDARD_PROMPT.md` and replace its "Task for this session" part with this (only the `Goal:` line changes per session):

```text
## Task for this session
Section: 11 – Signature look & motion
Goal: <see the session below>
Feel: minimal, with moments — striking but uncluttered; flashy comes from
      motion and craft, never from more color or more elements.
Extra notes:
- No new libraries (incl. first-party artifacts) without asking; no schema change.
- Section 10 rules still apply: dynamic color on/off, light/dark, font scale
  1.5–2.0 (D54), urgency never color-only, previews for every changed
  component (FLAG_SECURE blocks screenshots).
- Gold (brass) only for brand moments, max one per screen.
- Every animation uses Motion.kt tokens, snaps with "Remove animations",
  animates graphicsLayer where possible, and is smooth in the RELEASE build.
- signatureSpring only for the five signature moments (group D).
- Record decisions (next free number after D65) in PROGRESS.md.
- Stop at the end of the goal, build debug + release, copy the release APK
  to apk/Tijori-preview.apk, and tell me exactly what to look at on my phone.
```

### Session 1 — signature foundation + Home (A, C)
```text
Goal: Ask me Q1–Q4 first. Then groups A (signature foundation) and C (living Home).
```
- Check on your phone: Home in light and dark, with "Match wallpaper colors" off and on; scroll Home (header collapses, FAB shrinks); a large font size.

### Session 2 — unify the untouched screens (B, F)
```text
Goal: Groups B (unify the untouched screens) and F (craft details).
```
- Check: Add document, Settings, Search (type a word that matches), open a PDF in the viewer, Categories, Backup, a snackbar (delete + Undo).

### Session 3 — the five signature moments (D)
```text
Goal: Group D (the five signature moments).
```
- Check: cold start, unlock (right and wrong), open a document from Home and from the list and swipe back slowly, Add document from the FAB, save a document, delete + Undo.

### Session 4 — motion everywhere + final check (E, G)
```text
Goal: Group E (motion everywhere else), then G (check).
```
- Check: tab switching, back gesture on every screen, filtering / sorting the list, favorites, onboarding (on the emulator or a fresh install — don't clear data on your real phone), then turn on Settings → Accessibility → **Remove animations** and repeat a few.

### Fixes inside a session
```text
Continue DocVault section 11. Same rules as docs/STANDARD_PROMPT.md. Task: <what to fix>. Update docs/PROGRESS.md when done.
```

### When all four are done
Mark sections 10 and 11 ✅ in `PROGRESS.md`, then return to the open release items: real-device run, TalkBack pass, release keystore.
