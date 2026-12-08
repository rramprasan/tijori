# Releasing Tijori

How to sign, version and publish a release. Read the keystore part carefully: **if you lose the release key, no phone that has Tijori installed can ever be updated again** (they would have to uninstall, which deletes their data, unless they made a backup first).

## 1. Create the release keystore (once)

Use `keytool`, which comes with every JDK (also inside Android Studio at `jbr/bin/keytool`). Run it **outside the repository folder**:

```powershell
keytool -genkeypair -v `
  -keystore "$HOME\keys\tijori-release.jks" `
  -storetype PKCS12 `
  -alias tijori `
  -keyalg RSA -keysize 4096 `
  -validity 10000
```

- It asks for a keystore password and your name / organisation (the name is visible to anyone who inspects the APK; a real name or a project name is fine).
- With a PKCS12 keystore the key password is the same as the keystore password.
- `-validity 10000` is about 27 years. Google Play requires the key to be valid until at least 22 October 2033.

## 2. Keep it safe and back it up

The keystore file and its passwords are the only things that let you publish updates.

- **Never** put the `.jks` file or the passwords in the repository. `.gitignore` already ignores `keystore.properties`, `*.jks` and `*.keystore`, but keep the file outside the project folder anyway.
- Make **at least two backups in different places**, for example:
  1. an encrypted USB drive or external disk kept at home, and
  2. your password manager (most can store a file attachment) or an encrypted cloud folder.
- Store the keystore password and the alias (`tijori`) next to each backup, in the password manager.
- Check the backups once in a while: `keytool -list -v -keystore <backup copy>` should ask for the password and show the `tijori` alias.

**Google Play.** When you create the app in Play Console, opt in to **Play App Signing**. Google then keeps the real *app signing key*, and the key above becomes your *upload key*. If you ever lose the upload key, Google can reset it after you prove who you are; that is a safety net for Play users only. Copies installed from GitHub Releases are signed with *your* key and can only be updated with that same key, so the backups above still matter.

## 3. Point the build at the keystore

Create `keystore.properties` in the project root (it is git-ignored):

```properties
storeFile=C:/Users/<you>/keys/tijori-release.jks
storePassword=<keystore password>
keyAlias=tijori
keyPassword=<keystore password>
```

Use forward slashes in the path. Now `./gradlew assembleRelease` and `./gradlew bundleRelease` sign with the release key.

Without `keystore.properties` every release build **fails on purpose**, so a debug-signed APK can't be published by accident. To try a release build locally without the real key (R8, shrinking, size checks), opt in explicitly. Never publish what this produces:

```powershell
./gradlew assembleRelease -PallowDebugSigning=true
```

## 4. Bump the version

The version lives at the top of [`app/build.gradle.kts`](../app/build.gradle.kts):

```kotlin
val appVersionMajor = 1
val appVersionMinor = 0
val appVersionPatch = 0
```

- `versionName` is `MAJOR.MINOR.PATCH` (what users see in Settings → About).
- `versionCode` is computed as `MAJOR*10000 + MINOR*100 + PATCH`, so 1.0.0 → 10000, 1.0.1 → 10001, 1.2.0 → 10200. Android and Play refuse an update whose `versionCode` is not higher than the installed one, so **bump before every release**, and keep MINOR and PATCH below 100.
- Bug fixes only: PATCH + 1. New features: MINOR + 1, PATCH = 0. Big changes: MAJOR + 1, the others 0.

Then:

1. Add the store changelog `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (max 500 characters), e.g. `10001.txt` for 1.0.1. The release workflow also puts it in the GitHub release notes.
2. If you changed what the app does with data, update [`privacy-policy.md`](privacy-policy.md), `site/privacy.html` and [`play-data-safety.md`](play-data-safety.md).
3. Commit: `git commit -am "Release 1.0.1"`.
4. Tag and push (next section).

## 5. Publish on GitHub Releases

Releases are built by GitHub Actions ([`.github/workflows/release.yml`](../.github/workflows/release.yml)) when you push a tag that matches the version:

```powershell
git tag v1.0.1
git push origin main v1.0.1
```

The workflow:

1. decodes the keystore from the secrets below into a temporary file,
2. builds and signs the split APKs and the app bundle,
3. checks that the tag equals `v<versionName>` and that the APKs are **not** debug-signed,
4. creates the GitHub Release with `Tijori-<version>-arm64.apk`, `Tijori-<version>-armv7.apk`, `Tijori-<version>.aab` and `SHA256SUMS.txt`, with the checksums (and the changelog, if there is one) in the release notes,
5. deletes the decoded keystore.

The R8 `mapping.txt` is saved as a workflow artifact (`mapping-<version>`, on the workflow run's page) for 90 days. **Download it and keep it with your release backups**: it's the only way to turn an obfuscated stack trace from the in-app crash log back into readable code.

If the workflow fails before the release is created, fix the problem, then move the tag and push it again:

```powershell
git tag -f v1.0.1
git push -f origin v1.0.1
```

### Secrets the workflow needs

Add these once in the GitHub repository under **Settings → Secrets and variables → Actions → New repository secret**:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | The keystore file encoded as base64 (see below) |
| `KEYSTORE_PASSWORD` | The keystore password |
| `KEY_ALIAS` | `tijori` |
| `KEY_PASSWORD` | The key password (same as the keystore password for PKCS12) |

Avoid backslashes (`\`) in the passwords: the build reads them from a `.properties` file, where a backslash is an escape character.

To make the base64 text on Windows and copy it to the clipboard:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\keys\tijori-release.jks")) | Set-Clipboard
```

On macOS / Linux: `base64 -i tijori-release.jks | pbcopy` (or `base64 -w0 tijori-release.jks`).

Paste it as the value of `KEYSTORE_BASE64`, then clear the clipboard. GitHub never shows a secret again after you save it, and the workflow deletes the decoded keystore when it finishes.

## 6. Website and privacy policy (GitHub Pages)

The landing page and privacy policy live in [`site/`](../site/) (plain HTML/CSS, no external requests) and are published by [`.github/workflows/pages.yml`](../.github/workflows/pages.yml) whenever `site/` changes on `main`.

- One-time setup: **Settings → Pages → Build and deployment → Source: GitHub Actions**.
- Landing page: <https://rramprasan.github.io/tijori/>
- Privacy policy (for Play Console): <https://rramprasan.github.io/tijori/privacy.html>
- `site/privacy.html` is a hand-made copy of [`privacy-policy.md`](privacy-policy.md): change both together.
- The QR code (`site/assets/qr-latest-release.svg`) points at `https://github.com/rramprasan/tijori/releases/latest`, so it never needs regenerating for new versions.

## 7. Publish on Google Play (later)

1. Create the app in Play Console with package name `com.rramprasan.tijori` and opt in to Play App Signing (section 2).
2. Upload `Tijori-<version>.aab` from the GitHub Release to an internal testing track first.
3. Store listing: text and icon from [`fastlane/metadata/android/en-US/`](../fastlane/metadata/android/en-US/); the images still to make are listed in [`play-store-listing.md`](play-store-listing.md).
4. App content: privacy policy URL `https://rramprasan.github.io/tijori/privacy.html`, Data safety and the other declarations from [`play-data-safety.md`](play-data-safety.md).
