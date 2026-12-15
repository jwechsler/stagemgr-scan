# Stagemgr Scan

Stagemgr Scan is the Android door-scanning app for
[Stagemgr](https://github.com/jwechsler/stagemgr), an open-source ticketing platform for
theaters. An usher points the phone's camera at the QR code on a patron's digital ticket,
and the whole screen answers:

| Screen | Meaning |
|---|---|
| **Green** | Admitted. Shows the seats, or the ticket count for general admission. |
| **Yellow** | Already admitted. Shows when, and by which phone. |
| **Red** | Not a valid ticket, or a ticket for a different performance. |

The app is only the scanner. Selling digital tickets, emailing the codes, pairing phones
and reporting all happen in Stagemgr. See [Using it with Stagemgr](#using-it-with-stagemgr).

## What it does

- **Scans with the phone's camera.** No scanner hardware is needed.
- **Keeps working without a connection.** The app downloads the day's door list, answers
  from it when the server cannot be reached, and uploads the queued scans when the
  connection returns.
- **Scans for the venue it is assigned to.** An administrator assigns each phone to one
  venue, or to all venues, in Stagemgr. The app shows the venue and follows a change made
  there; the usher has nothing to choose. A ticket for another venue shows red.
- **Pairs once.** A phone is paired by scanning a code from Stagemgr's admin pages. It
  needs no account or password, and an administrator can revoke it at any time.
- **Keeps patron data on the phone.** The door list is stored in app-private storage, is
  left out of backups, and is deleted the day after the performance.

## Requirements

- An Android phone running Android 8.0 or later, with a camera.
- A Stagemgr server that offers digital tickets and is served over HTTPS. The release
  build refuses plain HTTP.

## Installing on a phone

There is no app store listing. Signed builds are published on the
[Releases page](https://github.com/jwechsler/stagemgr-scan/releases); each release lists
the file's SHA-256 so a download can be checked. The phone does not need developer mode
or a cable.

1. On the phone, open the Releases page and download the `.apk` file of the latest
   release. Or download it on a computer and send it to the phone: a shared drive or an
   email attachment.
2. Tap the file on the phone. Android asks once to allow that app (the browser, Files or
   Drive) to install unknown apps. Allow it, then tap **Install**.
3. Open **Stagemgr Scan** and allow the camera when asked.

Play Protect may warn about an app it has not seen before; choose to install anyway.

### Pairing the phone

1. In Stagemgr, an administrator goes to **Options > Scanner devices**, clicks
   **Add device**, names the phone and assigns its venue. The page then shows a pairing
   code, which works once and expires after 15 minutes.
2. Scan that code with the app. The phone is now paired, shows the venue it is assigned to
   and fetches the day's door list.
3. Tap **Start scanning**.

The pairing code carries the server's address, so there is nothing to type.

### Updating

Download the new release's `.apk` and install it the same way. It installs over the old
version and keeps the pairing, as long as both were signed with the same key. A phone
running a copy you built yourself cannot update to a published release, or the other way
round: uninstall the app first, then install and pair again.

### Removing a phone

Tap **Settings**, then **Unpair this phone**, or revoke the device in Stagemgr. Either
one stops the phone from scanning at once.

## Using it with Stagemgr

Everything outside the scan itself is documented with Stagemgr:

- **Stagemgr project:** <https://github.com/jwechsler/stagemgr>
- **Manual:** <https://stagemgr.theaterwit.org/>
- **[Digital Tickets](https://stagemgr.theaterwit.org/house-management/digital-tickets/)**
  covers turning digital tickets on for a venue, what patrons receive, managing scanner
  devices, and what a scan does to an order.
- **[Scanner API](https://stagemgr.theaterwit.org/developer/scanner-api/)** is the
  contract between this app and the server. Change the server and that page first, then
  the app.

## Building from source

You need [Android Studio](https://developer.android.com/studio), which supplies the JDK
and the Android SDK (platform 37). The scripts use Android Studio's bundled JDK at its
default macOS location; set `JAVA_HOME` and `ANDROID_HOME` if yours are elsewhere.

### Debug build on a development phone

With the phone connected by USB and USB debugging switched on:

```bash
scripts/build-install.sh
```

This builds the debug app, installs it and forwards the phone's `localhost:8080` to a
Stagemgr development server on the same computer. Only the debug build allows plain HTTP,
and only to `localhost`.

### Building a release

Most theaters can install a published release and skip this section. Build your own when
you have changed the code or want to sign the app with your own key.

A release must be signed with a key that you create once and keep. Phones accept an
update only when it is signed with the same key as the installed app, so back up the key
and its passwords. Without them, every phone has to uninstall, reinstall and pair again.

1. Create the key, outside the repository:

   ```bash
   mkdir -p ~/.config/stagemgr-scan
   keytool -genkeypair -keystore ~/.config/stagemgr-scan/release.jks \
     -storetype PKCS12 -alias stagemgr-scan -keyalg RSA -keysize 4096 \
     -validity 18250 -dname "CN=Stagemgr Scan"
   ```

2. Create `~/.config/stagemgr-scan/keystore.properties`:

   ```properties
   storeFile=/full/path/to/release.jks
   storePassword=the password you chose
   keyAlias=stagemgr-scan
   keyPassword=the password you chose
   ```

   To keep the file elsewhere, set `STAGEMGR_SCAN_KEYSTORE_PROPERTIES` to its path.

3. Raise `versionCode` and `versionName` in `app/build.gradle.kts`. A phone refuses a
   file whose `versionCode` is lower than the one installed.

4. Build:

   ```bash
   scripts/build-release.sh
   ```

   The script runs the unit tests, builds and verifies the signed app, and writes it to
   `dist/stagemgr-scan-<version>.apk`.

Debug and release builds share one application id but are signed with different keys, so
a phone holds one or the other. Uninstall the first before installing the second.

Never commit the key, `keystore.properties`, `.env` or `local.properties`.

### Tests

```bash
./gradlew :app:testDebugUnitTest
```

The unit tests run on the computer; they need no phone or emulator.

## How it is built

Kotlin and Jetpack Compose, with CameraX and ML Kit's bundled barcode model for scanning
(so the phone needs no Google account), OkHttp for the scanner API, Room for the door list
and the scan queue, and WorkManager for background uploads. The device token is encrypted
with a key held in the Android Keystore.

## License

Copyright (C) 2026 Theater Wit

Stagemgr Scan is free software: you can redistribute it and/or modify it under the terms
of the GNU General Public License as published by the Free Software Foundation, either
version 3 of the License, or (at your option) any later version. It is distributed in the
hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty
of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See [LICENSE](LICENSE) for the
full text.

### Additional permission under GNU GPL version 3 section 7

If you modify this Program, or any covered work, by linking or combining it with Google
ML Kit (or a modified version of that library), containing parts covered by the terms of
the Google ML Kit Terms of Service, the licensors of this Program grant you additional
permission to convey the resulting work.

This permission is also recorded in [LICENSE-EXCEPTION](LICENSE-EXCEPTION). It covers
only Theater Wit's license: anyone who distributes the app must still follow Google's
terms for ML Kit.

### Third-party libraries

The app links to third-party libraries under their own licenses. Most are Apache 2.0.
ML Kit barcode scanning is distributed by Google under the ML Kit Terms of Service and is
not open source, which is why the permission above exists.
