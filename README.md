# Tijori

**A private, offline vault on your phone for every important document, with a reminder before anything expires.**

*Tijori* (तिजोरी) is the Hindi/Urdu word for a home safe.

Bills, insurance policies, warranties, ID cards, medical records, vehicle papers and property documents usually end up scattered across WhatsApp chats, email, the Downloads folder and a drawer. And renewal dates get missed. Tijori keeps them all in one place, locked and encrypted on your phone, and reminds you before a policy, warranty or bill falls due.

> **Fully offline.** Tijori does not have the Internet permission. There's no account, no cloud, no analytics and no tracking. Your documents never leave your phone unless you share or back them up yourself.

---

## Features

### Keep every document in one place
- Add a document in seconds: **scan it** with the camera (edge detection, cropping, multiple pages), **take a photo**, or **pick PDFs and images** from your phone.
- Attach several files to one document, for example the front and back of an ID card.
- Ready-made categories: **Bills, Insurance, Warranty, Identity, Medical, Vehicle, Property, Education, Tax, Other**. You can add, rename and reorder your own.
- Save the details that matter: title, provider or issuer, document or policy number, issue date, expiry or due date, amount and currency, notes, and a favorite flag.

### Find anything quickly
- The **Home** screen shows what's expiring soon, your favorites and recent documents.
- Browse by category, sort the list, and mark favorites.
- **Search** by title, provider, number or notes, **and by any word inside your files**: Tijori reads the text in your photos and PDFs on the phone. Matches are highlighted and recent searches are saved.
- **Fill in less by hand:** when you add a file, Tijori suggests the dates, policy or bill number, amount, issuer and category it found. Tap a suggestion to use it.
- A built-in viewer for PDFs and images with zoom and page count. Share a file only when you choose to.

### Never miss a renewal
- Expiry and due dates turn into reminders automatically (30, 7 and 1 day before by default; you can change this).
- Add your own reminders, including **monthly or yearly repeats** for recurring bills and policies.
- A **Reminders** tab lists everything coming up, and you pick the time of day notifications arrive.

### Locked and encrypted
- **App lock** with fingerprint, face unlock or your phone's PIN, with an auto-lock timer you choose.
- **Every file is encrypted** with AES-256-GCM using a key kept in the Android Keystore.
- **The database is encrypted** with SQLCipher.
- Files are stored in the app's private storage, so other apps can't see them.

### Back up on your terms
- Make a **single backup file** and save it wherever you like: a folder, an SD card, a USB drive, or a cloud drive app you already use.
- **Password-protect** the backup if you want to (AES-256, with the key derived from your password by PBKDF2).
- Restore by **replacing** everything or **merging** with what's already on the phone.
- An optional monthly reminder to make a fresh backup.

### Made to feel calm
- A quiet design built on Material 3, with light and dark themes.
- Small, purposeful animations: the vault opening on first launch, cards expanding into documents, a seal when you save, and an Undo when you delete.
- Follows the system "Remove animations" setting and is built with TalkBack in mind.

---

## Try it

The app isn't on the Play Store yet. To try it, install the APK from the [`apk/`](apk/) folder:

- [`Tijori-preview-arm64.apk`](apk/Tijori-preview-arm64.apk) is the latest release build for almost every phone made since 2017 (recommended).
- [`Tijori-preview-armv7.apk`](apk/Tijori-preview-armv7.apk) is the same build for older 32-bit phones. If the arm64 one says "App not installed", use this one.
- [`Tijori-debug.apk`](apk/Tijori-debug.apk) is an older debug build (from 5 Dec 2026, before text recognition).

There's one APK per phone CPU type because the built-in text recognizer is large; each phone only needs its own.

Download it on an Android phone, open it, and allow installing from that source when Android asks.

**Requires** Android 8.0 (API 26) or newer. Document scanning needs Google Play services; without them, you can still take photos or pick files.

### Permissions it asks for

| Permission | Why |
|-----------|-----|
| Notifications | To send expiry and due-date reminders |
| Biometrics | Only if you turn on app lock |
| Foreground service (data sync) | So a large backup or restore can finish in the background. It's local only; nothing is sent over the network. |

That's the whole list. There's no Internet, storage, contacts or location permission. Files come in through Android's own file picker and scanner, so Tijori never gets broad access to your storage.

---

## Status

Version **1.0** is code-complete. Before a public release, it still needs a run-through on real devices, a full TalkBack pass and a release signing key. Document scanning and the new look and motion are being tested now.

**Ideas for later:** credit and debit cards with a second lock on the card number, a home-screen widget for documents expiring soon, tags and custom fields, and a monthly bill summary.

Feedback and suggestions are very welcome. Please [open an issue](https://github.com/rramprasan/tijori/issues).

---

## Built with

Kotlin · Jetpack Compose · Material 3 · Hilt · Room + SQLCipher · Coroutines & Flow · Navigation Compose · DataStore · WorkManager · AndroidX Biometric · ML Kit Document Scanner · ML Kit Text Recognition (on-device) · Coil · `PdfRenderer`

The app is single-activity MVVM with unidirectional data flow and is organised by feature (`documents`, `reminders`, `security`, `backup`, ...). There are no network libraries.

### Build from source

```bash
git clone https://github.com/rramprasan/tijori.git
cd tijori
./gradlew assembleDebug
```

Open the project in a recent Android Studio, or run the command above with JDK 17+. The APK is written to `app/build/outputs/apk/debug/`.

> The project's code name is **DocVault**, which is why the package is `com.docvault`. Only the name users see is Tijori.

Design notes, architecture and the development log are in [`docs/`](docs/).

---

## Privacy

Tijori collects nothing. See the [privacy policy](docs/privacy-policy.md).
