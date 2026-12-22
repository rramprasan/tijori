# Google Play: Data safety answers

Answers for **Play Console → App content → Data safety**, checked against the code of version 1.1.0 (`com.rramprasan.tijori`). Re-check them whenever a dependency or permission changes.

Play's definitions that matter here:

- **Collected** means data is *transmitted off the device* by the app or by a library inside it. Data processed only on the phone is not "collected".
- **Shared** means data is transferred to a third party. Transfers the user starts themselves (the share sheet, saving a file with the system file picker) are not "sharing".

## What the code actually does

| Check | Finding | Where |
|---|---|---|
| Internet access | `INTERNET` is removed from the merged manifest with `tools:node="remove"`, even if a library asks for it. Confirmed in the built release APK (`aapt dump permissions`). Without it the app process can't open any network socket. | `app/src/main/AndroidManifest.xml` |
| Network code | No HTTP clients, sockets or network libraries in the app's code. Coil is used without its network fetcher. | `app/src/main/java`, `app/build.gradle.kts` |
| Accounts, ads, analytics, crash reporting | None. Errors go to a local log only. | — |
| Storage of user data | App-private storage only. Files: AES-256-GCM with a key in the Android Keystore. Database: SQLCipher. Card numbers: additionally sealed with an auth-bound Keystore key. | `core/security`, `core/database` |
| Android backup / device transfer | Off: `allowBackup="false"`, plus `data_extraction_rules.xml` / `backup_rules.xml`. | Manifest |
| Data leaving the phone | Only when the user does it: sharing a document through the Android share sheet, saving a money report as a CSV file (not encrypted), or saving a backup file to a place they pick (optionally password-protected, AES-256). | `feature/backup`, `feature/money`, `core/files` |
| Text recognition | ML Kit Text Recognition with the model bundled in the APK; runs on the device. The text is stored in the encrypted database. | `com.google.mlkit:text-recognition` |
| Document scanner | Google's ML Kit Document Scanner runs inside Google Play services (a separate app); Tijori only receives the scanned pages. | `play-services-mlkit-document-scanner` |
| Permissions in the release APK | `POST_NOTIFICATIONS`, `USE_BIOMETRIC`, `USE_FINGERPRINT`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, plus from libraries: `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED` (WorkManager) and `ACCESS_NETWORK_STATE` (ML Kit / WorkManager; it only reads whether a network exists and can't transmit anything). | merged manifest |

### About ML Kit's own diagnostics

Google's [ML Kit data disclosure](https://developers.google.com/ml-kit/android-data-disclosure) says the ML Kit SDK collects device information, app package name and version, per-installation identifiers, and performance / error metrics "for diagnostics and usage analytics", sent to Google over HTTPS. It lists no image or recognised text as collected. The bundled text recognizer would send these from **Tijori's own process**, which has no `INTERNET` permission, so they can't leave the phone. The document scanner runs in Google Play services, which is covered by Google's own privacy policy and Data safety entry, not Tijori's.

On that basis the answer below is **"No data collected"**. This is your call as the developer, not a legal opinion. If you'd rather be conservative, the alternative is to declare *App info and performance → Diagnostics* and *Device or other IDs* as collected (not shared), purpose *Analytics*, processed ephemerally: **No**, required: **Yes**, encrypted in transit: **Yes**. If the app ever gets the `INTERNET` permission, that alternative becomes mandatory.

## The form

### Data collection and security

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | **No** |

Answering **No** ends the data-types part of the form. Play then shows the listing as *"No data collected"* and *"No data shared with third parties"*. The follow-up questions below only appear if you answer Yes; they're here in case you take the conservative route above.

| Follow-up question | Answer |
|---|---|
| Is all of the user data collected by your app encrypted in transit? | Yes (ML Kit uses HTTPS) |
| Do you provide a way for users to request that their data is deleted? | Yes: all data is on the device; uninstalling the app or clearing its storage deletes it |

### Data types (for reference: none are collected)

| Category | Collected? | Notes |
|---|---|---|
| Location | No | No location permission |
| Personal info (name, email, IDs, address, phone…) | No | Names and ID numbers the user types stay in the encrypted on-device database |
| Financial info (card numbers, purchase history…) | No | Card numbers stay on the device, sealed behind biometrics; never in a backup without a password |
| Health and fitness | No | Medical documents the user adds stay on the device |
| Messages, contacts, calendar | No | No such permissions |
| Photos and videos / Files and docs | No | Stored encrypted on the device only; leave it only when the user shares or backs up |
| Audio | No | — |
| App activity, web browsing | No | — |
| App info and performance (crash logs, diagnostics) | No | Local log only; see "About ML Kit" above |
| Device or other IDs | No | See "About ML Kit" above |

### Other App content declarations you'll meet

- **Privacy policy URL:** `https://rramprasan.github.io/tijori/privacy.html`
- **Ads:** No ads.
- **App access:** All functionality is available without special access (no login). App lock is optional and set up by the user.
- **Foreground service permissions** (required because the app targets Android 14+ and uses `FOREGROUND_SERVICE_DATA_SYNC`): type *Data sync*; use case: "Backing up and restoring the user's documents to and from a file they choose on the device, which can take minutes for large vaults; the user starts it and sees a progress notification." Play asks for a short video of the backup running with its notification.
- **Target audience:** 18+ (or 13+); the app is general-purpose and not designed for children.
- **Financial features:** The app stores card details and, if the user turns Money on, spending, bills, loans and budgets they type in, for their own reference only; it doesn't offer payments, loans or banking. Choose *"My app doesn't provide any financial features"* unless Play's current wording says otherwise.
- **Health apps:** Not a health app (medical records are just one document category).
