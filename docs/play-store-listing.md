# Google Play store listing

The store text lives in [`fastlane/metadata/android/en-US/`](../fastlane/metadata/android/en-US/) (the layout used by fastlane `supply` and by F-Droid):

| File | Limit | Now |
|---|---|---|
| `title.txt` | 30 characters | 30 |
| `short_description.txt` | 80 characters | 77 |
| `full_description.txt` | 4000 characters | 3943 |
| `changelogs/<versionCode>.txt` | 500 characters | `10000.txt` for 1.0.0 |
| `images/icon.png` | 512 × 512 PNG, ≤ 1 MB | done (copied from `design-system/tijori/icon/tijori-play-store-512.png`) |
| `images/featureGraphic.png` | 1024 × 500, no transparency | done (icon, "Tijori", "Your documents, locked on your phone.", Offline · Encrypted · Expiry reminders) |

The description covers Money (spending, bills and subscriptions), which is **not in 1.0.0**: publish this text only together with a version that has it.

Play accepts plain text; keep the `•` bullets and CAPITAL section headings, no emojis, no "best / #1" claims.

## Images

They live under `fastlane/metadata/android/en-US/images/` with these names so tools can upload them. Still to make: the phone screenshots.

| Asset | Size | Format | Required? | File |
|---|---|---|---|---|
| Feature graphic | **1024 × 500** exactly | JPEG or 24-bit PNG, **no transparency** | Yes | `images/featureGraphic.png` — **done** |
| Phone screenshots | 2–8 images; **1080 × 1920** (9:16) recommended. Each side 320–3840 px, long side ≤ 2 × short side | JPEG or 24-bit PNG, no transparency | Yes (at least 2; **4+ at ≥ 1080 px** to be eligible for promotion) | `images/phoneScreenshots/1.png` … `8.png` |
| 7-inch tablet screenshots | e.g. 1200 × 1920 | same | Optional | `images/sevenInchScreenshots/` |
| 10-inch tablet screenshots | e.g. 1600 × 2560 (each side 1080–7680 px) | same | Optional (needed only to be featured for tablets) | `images/tenInchScreenshots/` |

### Suggested phone screenshots (in order)

1. **Home** — expiring-soon list with days-left bars, categories and favourites.
2. **Add document** with text-recognition suggestions showing (dates, number, amount, "Fill all").
3. **Documents** list with category tabs and expiry grouping.
4. **Money** — the Due list with a few bills, and the month's total (turn on Settings → Track money first).
5. **Reminders** — the 7-day strip and agenda.
6. **Document detail / viewer** with an attached PDF.
7. **Settings → Security** or the vault health check (app lock, encryption).
8. Dark theme version of Home.

Tips:

- Use **made-up sample data** only (fake names, policy numbers, amounts, bills and shops), never real documents.
- **Card screens can't be captured**: they set `FLAG_SECURE`, so screenshots (including `adb exec-out screencap`) come out black. Leave cards out, or show them in the feature graphic as an illustration. Also turn **Settings → Hide in recent apps** off while capturing, or every screenshot will be black.
- Capture on an emulator at 1080 × 1920 (e.g. a Pixel 4-sized AVD) or a real phone, with `adb exec-out screencap -p > 1.png`, and turn on Android's demo mode for a clean status bar.
- The feature graphic uses the icon over the site's navy gradient (`#020617` → `#0F172A`, sapphire glow), Outfit / Work Sans and `#93C5FD`, with all text at least 110 px from the edges. If you change it, keep text away from the edges: Play may crop it or overlay a play button.
