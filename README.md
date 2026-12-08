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

The app isn't on the Play Store yet. Install the APK from the [`apk/`](apk/) folder on an Android phone:

| File | For |
|------|-----|
| [`Tijori-preview-arm64.apk`](apk/Tijori-preview-arm64.apk) (19.5 MB) | Almost every phone made since 2017. **Start with this one.** |
| [`Tijori-preview-armv7.apk`](apk/Tijori-preview-armv7.apk) (14.2 MB) | Older 32-bit phones. Use it if the arm64 one says "App not installed". |

1. Open the link on your phone and tap **View raw** (or the download icon) to download the APK.
2. Open the downloaded file. When Android asks, allow installing apps from your browser or file manager.
3. Android may warn that the app is from an unknown developer. That's because it isn't from the Play Store yet.

**Needs** Android 8.0 or newer. Document scanning needs Google Play services; without them you can still take photos or pick files.

### Upgrading from a preview build

Version 1.0.0 has a new app ID (`com.rramprasan.tijori`; the preview builds were `com.docvault`), so Android installs it as **a separate app** and it can't see the preview's data. To move your documents across:

1. In the old preview app, open **Settings → Backup & restore** and make a backup. Save the file somewhere outside the app (Downloads, an SD card or a cloud drive app).
2. Install the new version.
3. In the new app, open **Settings → Backup & restore → Restore from backup** and pick that backup file.
4. Check your documents, cards and reminders are there, then uninstall the old preview app (uninstalling deletes its data).

Card numbers are included in a backup only when the backup has a password, so set one if you want to keep them.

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

Tijori collects nothing. See the [privacy policy](docs/privacy-policy.md).

| Permission | Why |
|-----------|-----|
| Notifications | To send expiry and due-date reminders |
| Biometrics | Only if you turn on app lock, or to show a card number |
| Foreground service (data sync) | So a large backup or restore can finish in the background. It's local only; nothing goes over the network. |

That's the whole list: no Internet, storage, contacts, camera or location permission. Files come in through Android's own file picker and scanner, so Tijori never gets broad access to your storage.

---

## Status

Tijori is a personal project in active development. Everything above works; it's been tested on an emulator and a Galaxy S23, and is still being tried on more phones.

**Ideas for later:** a home-screen widget for documents expiring soon, tags and custom fields, and a monthly bill summary.

**Feedback is very welcome.** If something breaks or feels off, tell me or [open an issue](https://github.com/rramprasan/tijori/issues).

---

## Build from source

Kotlin · Jetpack Compose · Material 3 · Hilt · Room + SQLCipher · Coroutines & Flow · Navigation Compose · DataStore · WorkManager · AndroidX Biometric · ML Kit Document Scanner · ML Kit Text Recognition (on-device) · Coil · `PdfRenderer`

Single-activity MVVM with one-way data flow, organised by feature (`documents`, `reminders`, `cards`, `people`, `security`, `backup`, ...). No network libraries.

```bash
git clone https://github.com/rramprasan/tijori.git
cd tijori
./gradlew assembleDebug
```

Use a recent Android Studio or JDK 17+. The APK is written to `app/build/outputs/apk/debug/`.

> The project's code name is **DocVault**, which is why the Kotlin package is `com.docvault`. The app ID on phones and in stores is `com.rramprasan.tijori`, and the name you see in the app is Tijori.

More detail: [product overview](docs/00-overview.md) · [architecture](docs/01-architecture.md).
