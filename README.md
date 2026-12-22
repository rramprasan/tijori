<p align="center">
  <img src="design-system/tijori/icon/tijori-play-store-512.png" alt="Tijori app icon" width="120">
</p>

<h1 align="center">Tijori</h1>

<p align="center"><b>A private, offline vault on your phone for every important document, with a reminder before anything expires.</b></p>

<p align="center"><a href="#try-it">Try it</a> · <a href="#features">Features</a> · <a href="#privacy">Privacy</a> · <a href="#build-from-source">Build from source</a></p>

*Tijori* (तिजोरी) is the Hindi/Urdu word for a home safe.

Bills, insurance policies, warranties, ID cards, medical records, vehicle papers and property documents usually end up scattered across WhatsApp chats, email, the Downloads folder and a drawer, and renewal dates get missed. Tijori keeps them all in one place, locked and encrypted on your phone, and reminds you before a policy, warranty or bill falls due.

> **Fully offline.** Tijori doesn't even have the Internet permission. There's no account, no cloud, no ads, no analytics and no tracking. Your documents never leave your phone unless you share or back them up yourself.

---

## Try it

The app isn't on the Play Store yet. Download it from the **[latest release](https://github.com/rramprasan/tijori/releases/latest)** on an Android phone. Under **Assets**, pick one file:

| File | For |
|------|-----|
| `Tijori-<version>-arm64.apk` (about 20 MB) | Almost every phone made since 2017. **Start with this one.** |
| `Tijori-<version>-armv7.apk` (about 14 MB) | Older 32-bit phones. Use it if the arm64 one says "App not installed". |

The `.aab` file is for Google Play and can't be installed directly.

1. Open [github.com/rramprasan/tijori/releases/latest](https://github.com/rramprasan/tijori/releases/latest) on your phone, scroll to **Assets** and tap the APK to download it.
2. Open the downloaded file. When Android asks, allow installing apps from your browser or file manager.
3. Android may warn that the app is from an unknown developer. That's because it isn't from the Play Store yet.
4. Later versions install over the top and keep your data: download the new APK from the same page and open it.

**Needs** Android 8.0 or newer. Document scanning needs Google Play services; without them you can still take photos or pick files.

### Upgrading from a preview build

Version 1.0.0 has a new app ID (`com.rramprasan.tijori`; the preview builds were `com.docvault`), so Android installs it as **a separate app** and it can't see the preview's data. To move your documents across:

1. In the old preview app, open **Settings → Backup & restore** and make a backup. Save the file somewhere outside the app (Downloads, an SD card or a cloud drive app).
2. Install the new version.
3. In the new app, open **Settings → Backup & restore → Restore from backup** and pick that backup file.
4. Check your documents, cards and reminders are there, then uninstall the old preview app (uninstalling deletes its data).

Card numbers are included in a backup only when the backup has a password, so set one if you want to keep them.

### Verify your download

Every release lists the SHA-256 checksum of each file in its release notes and in `SHA256SUMS.txt` under **Assets**. To check that your APK wasn't changed or corrupted on the way, compute its checksum and compare it with the one listed for that file name. They must match exactly.

- **Windows** (PowerShell): `Get-FileHash .\Tijori-1.0.0-arm64.apk -Algorithm SHA256`
- **macOS**: `shasum -a 256 Tijori-1.0.0-arm64.apk`
- **Linux**: `sha256sum Tijori-1.0.0-arm64.apk`, or download `SHA256SUMS.txt` next to the APKs and run `sha256sum --check --ignore-missing SHA256SUMS.txt`

Android itself also checks that every update is signed with the same key as the version you have installed, and refuses it otherwise.

---

## Features

### Keep every document in one place
- **Scan** a document with the camera (edge detection, cropping, several pages into one PDF), **take a photo**, or **pick PDFs and images** from your phone.
- Attach several files to one document, for example the front and back of an ID card.
- Ready-made categories: **Bills, Insurance, Warranty, Identity, Medical, Vehicle, Property, Education, Tax, Cards, Other**. Add, rename and reorder your own.
- Save what matters: title, provider or issuer, policy or document number, issue date, expiry or due date, amount and currency, notes and a favourite star.

### Less typing
- Tijori **reads the text in your photos and PDFs** on the phone itself.
- When you add a file, it suggests the dates, policy or bill number, amount, issuer, category and even who the document is for. Tap one suggestion, or **Fill all**.

### Find anything fast
- **Home** shows your vault at a glance: what's expiring soon (with a days-left bar), your categories, favourites as shortcut tiles, and a timeline of what you recently added or edited.
- **Documents** has category tabs with counts, sorting, filters (has expiry, expired, favourites), and groups the list by when things expire.
- **Search** by title, provider, number, notes, a person's name, **or any word inside your files**. Matches are highlighted.
- A built-in viewer for PDFs and images with zoom and page count.

### Never miss a renewal
- Expiry and due dates become reminders automatically (30, 7 and 1 day before by default; you choose).
- Add your own reminders, with **monthly or yearly repeats** for recurring bills and policies.
- The **Reminders** tab shows a 7-day strip and an agenda of everything coming up. Swipe a reminder away to delete it, with Undo.
- Pick the time of day your reminders arrive.

### Credit and debit cards
- Keep your cards alongside your documents: bank, network, holder name, expiry, statement and due day, limit and the bank's helpline.
- The **card number is locked behind your fingerprint or PIN**. It's shown or copied only after you unlock, hides itself again after 30 seconds, and a copied number is wiped from the clipboard after a minute.
- Card screens can't be screenshotted or seen in the recent apps list.
- Tijori never asks for your CVV or card PIN.
- A **bill reminder** before each due date, and a "Card lost? Call the bank" button.
- Find a card by typing its last 4 digits.

### Money: spending, bills, loans and budgets

> **New in version 1.1.0.**

- **Off until you turn it on** in Settings → Track money. Until then there's no Money tab and no money notifications.
- **Note what you spend and receive** in a few taps: amount, category, how you paid, who it was for. You enter it yourself; Tijori never reads your SMS or connects to your bank.
- **Add a receipt** and Tijori suggests the amount, date and shop, read on the phone itself. The receipt is kept as a document in your vault.
- **See each month at a glance**: in, out and what's left, where it went by category, and how it compares with the month before. **Reports** also cover a whole year and each family member, and can be saved as a CSV file.
- **Bills & subscriptions**: add rent, electricity, subscriptions or SIPs once, as monthly, quarterly, half-yearly or yearly bills. See what's overdue and due this week, and what your bills come to each month.
- **Get reminded before a bill is due**, then tap **Mark paid** or skip it this time. Fixed auto-debits are noted by themselves on their date.
- **Track a premium or monthly bill straight from its document**, with the details filled in.
- **Loans & EMIs**: see what you still owe, the full schedule and the interest to come. Record a prepayment or a rate change to see what it saves or costs.
- **Credit card bills**: enter the statement amount when it arrives, then see what's due, what's left after a part payment, and what you've spent since.
- **Budgets**: set a monthly limit for a category and get one notification when you reach it.
- **Lend & borrow**: note money you lent or borrowed, record what's been paid back, and get a reminder on the day you pick.

### For the whole family
- Add family members, then mark who each document belongs to.
- Filter Home, Documents and Reminders by person, and see their name in reminders.
- None of this shows up until you add your first family member, so the app stays simple if you don't need it.

### Locked and encrypted
- **App lock** with fingerprint, face unlock or your phone's PIN, and an auto-lock timer you choose.
- **Every file is encrypted** (AES-256-GCM) with a key kept in the Android Keystore, and **the database is encrypted** too (SQLCipher).
- Optionally hide the app's contents in the recent apps list.
- A **vault health check** in Settings tells you if app lock is off, the app shows in recent apps, or your last backup is old, with a one-tap fix for each.

### Back up on your terms
- One **backup file** you can save anywhere: a folder, SD card, USB drive, or a cloud drive app you already use.
- **Password-protect** it if you like (AES-256). Card numbers go into a backup only when it has a password.
- Restore by **replacing** everything or **merging** with what's already on the phone.
- An optional monthly reminder to make a fresh backup.

### Looks and feels good
- A clean sapphire-blue design with light and dark themes, or your wallpaper's colours on Android 12+.
- Small, purposeful animations: documents that open out of their cards, a seal when you save, Undo when you delete.
- Follows the system "Remove animations" setting, works with large text, and is built with TalkBack in mind.

---

## Privacy

Tijori collects nothing. See the [privacy policy](https://rramprasan.github.io/tijori/privacy.html) (source: [`docs/privacy-policy.md`](docs/privacy-policy.md)).

| Permission | Why |
|-----------|-----|
| Notifications | To send expiry, due-date and bill reminders |
| Biometrics | Only if you turn on app lock, or to show a card number |
| Foreground service (data sync) | So a large backup or restore can finish in the background. It's local only; nothing goes over the network. |

That's the whole list: no Internet, storage, contacts, camera or location permission. Files come in through Android's own file picker and scanner, so Tijori never gets broad access to your storage.

---

## Status

Tijori is a personal project in active development. Everything above works; it's been tested on an emulator and a Galaxy S23, and is still being tried on more phones. Money is new in 1.1.0 and has had less testing than the rest.

**Ideas for later:** a home-screen widget for documents expiring soon, and tags and custom fields.

**Feedback is very welcome.** If something breaks or feels off, tell me or [open an issue](https://github.com/rramprasan/tijori/issues).

---

## Build from source

Kotlin · Jetpack Compose · Material 3 · Hilt · Room + SQLCipher · Coroutines & Flow · Navigation Compose · DataStore · WorkManager · AndroidX Biometric · ML Kit Document Scanner · ML Kit Text Recognition (on-device) · Coil · `PdfRenderer`

Single-activity MVVM with one-way data flow, organised by feature (`documents`, `reminders`, `cards`, `money`, `people`, `security`, `backup`, ...). No network libraries.

```bash
git clone https://github.com/rramprasan/tijori.git
cd tijori
./gradlew assembleDebug
```

Use a recent Android Studio or JDK 17+. The APK is written to `app/build/outputs/apk/debug/`.

> The project's code name is **DocVault**, which is why the Kotlin package is `com.docvault`. The app ID on phones and in stores is `com.rramprasan.tijori`, and the name you see in the app is Tijori.

More detail: [product overview](docs/00-overview.md) · [architecture](docs/01-architecture.md).

---

## License

Tijori is free software: you can redistribute it and/or modify it under the terms of the [GNU General Public License v3.0](LICENSE) (or, at your option, any later version). It comes with no warranty.

Bundled third-party components keep their own licences, listed in the app under **Settings → Open-source licenses**: the Outfit and Work Sans fonts (SIL Open Font License 1.1), SQLCipher (BSD-style), AndroidX and Google ML Kit (Apache 2.0 / Google's terms).

