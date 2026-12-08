# Section 15 — Midnight Vault (new visual direction, post-v1)

**Goal:** Give Tijori a security-first look, like a modern password manager: deep navy, one emerald "secure" accent, a geometric sans, crisp bordered cards. Dark is the showcase theme; light gets the same system.

**Depends on:** Sections 10 and 11 (design system, motion). Replaces section 11's "one ink, one metal" palette (teal + brass) and Fraunces type. Section 11's motion system, shapes, rules on touch targets, large text, reduced motion and "urgency never by color alone" all still apply.

**How it was chosen (2026-12-08):** three directions were mocked up with the ui-ux-pro-max skill (A · Paper & Seal, B · Midnight Vault, C · Soft Tactile) next to emulator screenshots of the app at the time: [`design-system/tijori/directions.html`](../../design-system/tijori/directions.html). You picked **B** (D130).

## Design

| Token | Light | Dark | Notes |
|---|---|---|---|
| Background / surface | `#F8FAFC` | `#0B1120` | slate / near-black navy |
| Card fill (`cardSurface()`) | `#FFFFFF` | `#151D2E` | + 1 dp `outlineVariant` hairline |
| Text / secondary text | `#0F172A` / `#475569` | `#E8EDF4` / `#94A3B8` | |
| Primary (actions, links, FAB) | `#047857` | `#34D399` | emerald |
| Brand ink (vault card, card face) | `#1E3A5F` → `#16304F` | `#1E3A5F` → `#111A2E` | `LocalBrandColors.ink`, never replaced by wallpaper colors |
| Signature (brand moments) | `#047857` | `#34D399` | was brass; same rules: one per screen, never on data or urgency |
| Urgency (expired / ≤ 7 d / ≤ 30 d) | `#B91C1C` / `#B45309` / `#A16207` | `#F87171` / `#FB923C` / `#FACC15` | text on cards ≥ 4.5:1 |

- **Type:** Outfit (display, headline, `titleLarge`, numerals) and Work Sans (everything else), both SIL OFL 1.1, bundled variable fonts in `res/font`. Body tracking 0 sp, labels 0.1 sp (Work Sans is already open-set). Fraunces is removed (D131).
- **Contrast:** every text pair checked: ≥ 4.5:1 for text, ≥ 3:1 for `outline` and decorative marks.
- **Home:**
  - Vault card: navy ink with a hairline edge, shield + "Tijori" wordmark, an "Encrypted · Offline" pill (the screen's one emerald moment), and the stat tiles.
  - Search: a bordered 16 dp field instead of the pill.
  - Expiring soon: neutral bordered cards with the category icon, title, provider, a days-left bar (full at 30 days), and "15 days left" / "Today" / "Expired" in the urgency color with its icon.
  - Categories: bordered tiles; the category color only on the icon and its small tile.
  - "Add document" FAB: solid emerald.
- **Everything else** picks the new look up from the theme: colors, type and brand colors. No per-screen restyle yet.

## Not changed (on purpose)
- **App icon, splash and lock-screen icon** keep the teal + gold artwork (`ic_launcher_*`, `avd_vault_opening`). They now differ from the app's navy + emerald; a new icon is a separate task.
- Shapes scale (D57) and the motion system (section 11).
- Default theme stays "follow the phone" (D132).

## Check
- [x] Debug build installs on the API 36 emulator; Home light / dark, Home scrolled and the document page checked by screenshot (`design-system/tijori/after/`).
- [ ] Real phone, release build: scrolling and the bar animation.
- [ ] Font scale 1.5 / 2.0 on Home (category tiles, expiring cards).
- [ ] TalkBack on the vault card (status pill is plain text, the stats are buttons).
- [ ] Screens not looked at yet: Edit, Search, Reminders, Settings, Backup, Viewer, Lock, Onboarding.
