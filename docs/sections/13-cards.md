# Section 13 — Credit & debit cards (post-v1)

**Goal:** Keep your credit, debit and prepaid cards in Tijori next to your other documents. Get a reminder before a card expires and before a credit card bill is due. Find the bank's "block my card" number in one tap. The full card number gets **a second lock**: even with the app open, showing it needs a fresh fingerprint or PIN.

**Depends on:** Sections 2 (data), 4 (document UI), 5 (reminders), 6 (security), 7 (backup).

**Principle:** Store only what helps the user. Make the risky part, the full number, hard to read.

## Never stored (not even optional)
- **CVV / CVC.** A number + expiry + CVV is enough for online fraud. Banks and RBI say never keep it anywhere.
- **ATM / card PIN.**
- **Photos of the card's back** are not blocked, but adding a file to a card shows a one-line warning: "Don't add the back of the card: it shows the CVV."

## Questions (answered 2026-12-07: all as recommended, D113–D117)

| # | Question | Answer |
|---|----------|----------------|
| Q1 | Store the **full card number** at all, or only the last 4 digits? | **Full number, behind the second lock** (see Design → Crypto). Last 4 only is the fallback on phones with no screen lock. |
| Q2 | Backups **without a password**: what happens to card numbers? | **Leave full numbers out** and keep only the last 4. The backup dialog says so. A plain zip must never contain a full card number. |
| Q3 | Where do cards live in the app? | **A new seeded "Cards" category** (Home tile, Documents filter, Search, Reminders all work as is). Not a new bottom-bar tab. |
| Q4 | Credit card **bill due day** on the 29th–31st: monthly reminders drift (Feb 28 → Mar 28; already an open question). | **Allow days 1–28 plus "Last day of month"** for now. Fix the drift properly later with an anchor-day column. |
| Q5 | If the user **removes the phone's screen lock**, Android deletes the card key and saved numbers can't be read. | **Accept it and handle it:** keep everything except the full number, show "Card number needs to be entered again", restoring a password backup brings it back. |

## Design

### Data model (Room v3 → v4; section 14 took v3)
Section 14 (family members) was coded first (D112), so this is Room v3 → v4 and backup format v2 → v3.

- `categories` gets a nullable **`systemKey`** column. The migration inserts **Cards** (`systemKey = "cards"`, `isDefault = true`, icon `credit_card`, placed before Other). If the user already has a custom category named "Cards" (the name is unique, NOCASE), it is **adopted** instead: that row gets `systemKey = "cards"`. Fresh installs seed it with the rest.
  - Why not a fixed id like D12: custom categories are AUTOINCREMENT, so id 11+ may already belong to the user.
  - `CategoryFieldLabels` gains a lookup by `systemKey` (D23 is keyed by fixed ids). Cards: provider → "Bank / issuer"; title hint "e.g. HDFC Millennia".
- New table **`card_details`** (1:1 with a document, `ON DELETE CASCADE`):

```kotlin
@Entity(tableName = "card_details", foreignKeys = [ForeignKey(DocumentEntity::class, ["id"], ["documentId"], onDelete = ForeignKey.CASCADE)])
data class CardDetailsEntity(
    @PrimaryKey val documentId: Long,
    val cardType: CardType,          // CREDIT, DEBIT, PREPAID
    val network: CardNetwork,        // VISA, MASTERCARD, RUPAY, AMEX, DINERS, DISCOVER, OTHER
    val holderName: String?,
    val last4: String,               // shown everywhere; never needs the second lock
    val numberSealed: ByteArray?,    // full number, sealed by CardNumberCipher; null = last 4 only / key lost
    val expiryMonth: Int,            // 1..12
    val expiryYear: Int,             // 4 digits
    val statementDay: Int?,          // credit only
    val dueDay: Int?,                // credit only; 1..28, or 31 = last day of month (Q4)
    val creditLimit: Long?,          // minor units, currency = documents.currency
    val helplinePhone: String?,      // "Block card" number
)
```

- What stays on `documents`: title, provider (bank), notes, favorite, currency. **`expiryDate` = the last day of the expiry month**, so expiry reminders, badges, Home's "Expiring soon" and sorting work with no changes.
- **`referenceNumber` stays null for cards.** It is indexed by FTS (`documents_fts`) and shown in plain text; the card number must never go there.

### Crypto: `core/security/CardNumberCipher.kt`
The database is already encrypted (SQLCipher), but its key needs no user check, so the daily reminder job can open it. The card number gets its own key that **does** need a user check:

- **Keystore RSA-2048 key pair**, alias `docvault_cards_v1`, OAEP padding (digest SHA-256, MGF1 SHA-1 for Keystore compatibility).
  - `setUserAuthenticationRequired(true)`, valid for **30 s after unlocking** (API 30+: `setUserAuthenticationParameters(30, AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL)`; API 26–29: `setUserAuthenticationValidityDurationSeconds(30)`), `setInvalidatedByBiometricEnrollment(false)` (Q5).
- **Sealing uses the public key in software, so it needs no prompt.** Saving a card and restoring a backup in the background worker both work. Only **reading** a number needs the private key, so it needs a recent fingerprint or PIN.
  - Why a time window instead of a check on every use: making a backup reads every card at once, and one check per card would be bad.
- Format: `version(1) | RSA-OAEP ciphertext(256)`; the plaintext is the digits only, as ASCII. Decrypted numbers live in a `CharArray` that is wiped after use; they never go into a `String`, log, saved state or WorkManager data.
- **No screen lock on the phone** (`KeyguardManager.isDeviceSecure == false`): the key can't be made. Card form shows "Set a screen lock to save the full number. For now only the last 4 digits are kept."
- **Errors:** `UserNotAuthenticatedException` → show the prompt, then retry. `KeyPermanentlyInvalidatedException` (screen lock removed) → delete the key, set `numberSealed = null` on every card, and show Q5's message.
- **API 26–29 catch:** the app lock there uses `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`, and a weak biometric does **not** unlock a Keystore key. For cards on those versions, use `BIOMETRIC_STRONG`; if that's unavailable or fails with "not authenticated", fall back to `KeyguardManager.createConfirmDeviceCredentialIntent`.

### Showing and copying the number
- Masked by default: `•••• •••• •••• 4821` (Amex `•••• •••••• •4821`).
- **Reveal:** prompt → show the formatted number for **30 s**, then mask again. Also masks when the screen leaves, the app goes to the background, or the lock screen covers it.
- **Copy:** prompt → copy with `EXTRA_IS_SENSITIVE` (already done for reference numbers in `DocumentDetailScreen`). Then **clear the clipboard after 60 s** if Android lets the app do it in the background. Check this on a phone; Android 13+ clears sensitive clips itself after a while anyway.
- **Card detail and edit screens always set `FLAG_SECURE`**, even when "Hide in recent apps" is off, and restore the setting when they close.
- **Typing the number:** `KeyboardType.NumberPassword` (keyboards don't learn or suggest it), auto-spacing in groups, excluded from autofill. A **Luhn check** shows "Check the number" but doesn't block saving. The **network is guessed from the first digits** (4 Visa · 51–55 / 2221–2720 Mastercard · 34 / 37 Amex · 60, 65, 81, 82, 508 RuPay · 36 / 300–305 Diners) and can be changed, since RuPay and Discover share ranges.
- **TalkBack** reads "Visa credit card ending in 4 8 2 1", never the full number unless it is revealed.
- **Notifications** never contain the number. A card reminder reads "HDFC Millennia (•• 4821): bill due in 3 days". With the app lock on, the existing rule applies and no details are shown.

### Screens
- **Add / Edit:** choosing the Cards category swaps the date fields for a **Card** group: number, expiry `MM / YY`, holder name, type (credit / debit / prepaid chips), network, and for credit cards statement day, due day and credit limit, plus the helpline. Moving an existing card to another category asks first: "Card details will be removed."
- **Detail:** a **card face** at the top (bank, masked number, `MM/YY`, holder, network written as text, **no network logos**: they're trademarks), with **Reveal** and **Copy** buttons below. Below that:
  - **"Card lost? Call the bank"**, which opens the dialer with `ACTION_DIAL`, so no permission is needed. It is shown only when a helpline is set.
  - Then the usual facts, reminders and files.
- **Lists:** `DocumentCard` for a card shows "•• 4821 · Visa credit · Expires 08/28".
- **Search:** title / bank / notes already match through FTS. Also match **the last 4 digits** (typing `4821` finds the card) with a small query on `card_details.last4`.

### Reminders
- **Card expiry:** free, via `documents.expiryDate` (default 30 / 7 / 1 days before).
- **Bill due (credit cards):** new `ReminderType.CARD_BILL`, kept in sync from `dueDay` the way EXPIRY rows follow `expiryDate`. The first trigger is the next due date minus 3 days (offset setting: 3 / 5 / 7), repeat MONTHLY, message "Bill due on the 18th". Turning it off keeps it off (like D31).

### Backup & restore (format version 2 → 3)
- `manifest.json`: `formatVersion = 3`, new `cardCount`.
- `data.json`: `BackupCategory.systemKey` (optional) and new `cards: List<BackupCard>`. `BackupCard.number` is the **plain digits only when the backup has a password**; otherwise it is null and only the last 4 digits are kept (Q2). The password dialog adds: "Without a password, card numbers are left out (only the last 4 digits are kept)."
- **Export with a password** and at least one full number: the backup screen asks for a fingerprint or PIN before starting. It then reads all numbers within the 30 s window and gives them to the worker in memory, the way the password is handled now (D42–D46). They are never written to disk except inside the encrypted zip.
- **Import:** numbers are sealed with this phone's public key, with no prompt, so the background worker is fine. Version 1 and 2 backups still restore. Cards keep the document's `personId` (section 14) like any other document. The Cards category is matched by `systemKey`. Merge treats a card as a duplicate when it has the same bank + last 4 + expiry.
- An older app version opening a version 3 backup shows the existing "made by a newer version" error.

## Tasks

### Session 1 — Data and crypto
- [x] Room v4: `categories.systemKey`, `card_details`, `MIGRATION_3_4` (insert or adopt "Cards"), update the seed. Export the `4.json` schema.
- [x] Domain: `Card`, `CardType`, `CardNetwork`, `CardRepository` (observe card by document, save, last-4 search, `revealNumber()` / `hasFullNumber()`).
- [x] `CardNumberCipher` (key pair, seal, unseal, no-screen-lock and key-lost handling) + `CardNumberFormat` (Luhn, network guess, grouping, masking).
- [x] `CategoryFieldLabels` lookup by `systemKey`; Cards labels in `strings.xml`.

### Session 2 — Screens
- [x] Edit form Card group, validation, "remove card details?" confirm.
- [x] Card face composable (light / dark, font scale 1.0 / 1.5 previews), Reveal / Copy with the prompt (including the API 26–29 fallback), 30 s auto-mask, forced `FLAG_SECURE`.
- [x] Block-card button, list row text, last-4 search, TalkBack labels, the "don't add the back" hint.

### Session 3 — Reminders, backup, check
- [x] `ReminderType.CARD_BILL` + sync from `dueDay`; notification text with "•• 4821".
- [x] Backup format v3: export (number only with a password, prompt first), import (seal, match Cards by `systemKey`, card duplicates), dialog text.
- [ ] Check on a phone: add / reveal / copy / call, screen lock removed → message, backup with and without a password → restore on a fresh install.
- [x] Record decisions made while coding (D118–D129) (next free D numbers after D117) in PROGRESS.md. Q1–Q5 are already D113–D117.

## Key files
- New: `feature/cards/{data,domain,ui}/…`, `core/security/CardNumberCipher.kt`, `core/util/CardNumberFormat.kt`, `app/schemas/…/4.json`.
- Changed: `core/database/AppDatabase.kt` (+ migration), `feature/categories/data/{CategoryEntity,DefaultCategories}.kt`, `core/database/SeedDatabaseCallback.kt`, `feature/documents/ui/CategoryFieldLabels.kt`, `feature/documents/ui/edit/*`, `feature/documents/ui/detail/*`, `feature/documents/ui/components/DocumentCard.kt`, `feature/search/*`, `feature/reminders/{domain,data,work}/*`, `feature/backup/data/*`, `feature/backup/ui/BackupDialogs.kt`, `res/values/strings.xml`.

## Done when
- A card can be added, shown masked, revealed and copied only after a fingerprint or PIN, and it hides again by itself.
- Pulling the DB off the phone and decrypting it (as the app could) still doesn't show a full card number.
- Expiry and bill-due reminders fire; notifications never show the number.
- A password backup restored on a fresh install brings back full numbers. A plain backup has only the last 4 digits (checked by opening the zip on a computer).
- Removing the screen lock doesn't crash the app; cards show the "enter again" message.
- No new permission, no new library, release build has no INTERNET.

## Out of scope
CVV / PIN storage; reading cards by NFC (needs the NFC permission); scanning a card with the camera (could reuse section 12's text recognizer later); acting as an Android autofill service; Google Wallet / payments.
