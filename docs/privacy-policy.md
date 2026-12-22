# Tijori — Privacy policy

_Last updated: 2026-12-22. Applies to Tijori for Android, version 1.0 and later._

Tijori does not collect, share or sell any data.

- **Everything stays on your phone.** The documents, files, dates, amounts, money entries and notes you add are stored only in the app's private storage on your device, encrypted (AES-256; the database with SQLCipher).
- **No internet.** The app does not request the Android `INTERNET` permission, so it cannot send anything anywhere. There are no accounts, ads, analytics or crash reporting. (The Google document scanner library includes Google's usage-logging code; without the internet permission it can't send anything from Tijori.)
- **No cloud backup.** Android's automatic cloud backup and device-to-device transfer are switched off for Tijori.
- **You decide what leaves the phone.** Data leaves the device only when you choose to: when you share a file with another app, when you save a money report as a CSV file (not encrypted), or when you save a backup file to a place you pick (optionally protected with a password). Tijori never sees where that file goes afterwards.
- **Permissions:**
  - Notifications — to remind you before documents expire or bills fall due, and about budgets and money lent or borrowed if you use Money.
  - Biometrics — for the optional app lock; fingerprints and face data never reach the app.
  - Foreground service (data sync) — so a backup or restore can finish while the app is in the background. It only reads and writes local files.
  - The camera and the file picker open only when you tap them.
  - "Scan document" opens Google's document scanner, which is part of Google Play services and works on this phone; Tijori receives only the scanned pages. Google Play services is covered by Google's own privacy policy.
- **Reading text in your files.** To suggest dates and amounts and to let you search inside files, Tijori reads the text in your photos and PDFs with a text recognizer built into the app. This happens entirely on your phone; the text is kept in the encrypted database and never leaves the device.
- **Deleting your data.** Uninstalling Tijori (or clearing its storage in Android settings) deletes all of its data from the phone. Backup files you saved elsewhere are not touched.
- **Children.** Tijori is a general-purpose app and does not knowingly collect information from anyone, including children.
- **Changes.** If this policy changes, the new version will be published with the app update and on the store listing.

Contact: questions about this policy or the app can be raised at [github.com/rramprasan/tijori/issues](https://github.com/rramprasan/tijori/issues).

This policy is also published at <https://rramprasan.github.io/tijori/privacy.html>.
