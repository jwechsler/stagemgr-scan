# STAGEMGR SCAN

Android usher app for stagemgr digital tickets. An usher scans the QR code from a
patron's confirmation email with the phone's camera; the app asks the stagemgr
scanner API whether to admit and shows a full-screen green / yellow / red result.

The app is **Stagemgr Scan** (launcher label, `app_name`). The applicationId and Kotlin package are `org.theaterwit.stagemgrscan`; the project folder and Gradle root project are `stagemgr-scan`.

## How it fits
- Server: `../stagemgr` (branch `feature/digital-tickets` until merged). The API
  contract is `../stagemgr/docs/manual/developer/scanner-api.md`; that file is the
  source of truth. Change the server and that document together, then the app.
- The app never fulfills by opening the ticket URL. Only its authenticated scan call does.
- A device is paired once by scanning the pairing QR from stagemgr Admin → Scanner
  devices. The device token is stored in Keystore-backed storage, never in git or logs.

## Decisions (owner, December 2026)
- Phone camera only (CameraX + ML Kit barcode scanning); no scanner hardware.
- Colours: green admitted, yellow already admitted, red not valid or wrong performance
  (red since 14 December 2026; it was yellow).
- Result lists seat labels for reserved seating, the ticket count for general admission.
- No connection must not stop the house opening: results come from the downloaded door
  list, every scan is queued and uploaded when the connection returns.
- A code admits only within the server's admission window of the performance start
  (`admission_window_seconds` in the door list); apply the same rule offline.
- The door list holds patron names: app-private storage, replaced at each sync,
  deleted the day after the performance.
- A scanner device is assigned to one venue, or to all venues, by an administrator in
  stagemgr. The server sends the venue's name (pairing, status and door list answers) and an
  assigned device's door list holds only that venue's tickets. The app keeps the name with the
  pairing, refreshes it at every door list sync, and only displays it (scan header, Paired
  screen, Settings). The usher selects nothing. A ticket for another venue is the server's
  `wrong_performance` with its own message.
- An uploaded offline scan is "Server disagreed" only when the phone's and the server's
  verdicts differ in a way that matters at the door: two different red verdicts are not a
  conflict (`UploadConflict`).
- The owner is new to Android: explain every Android step from zero.

## Rules
- Never commit `.env`, `local.properties`, keystores or tokens.
- GitHub account: jwechsler.
- No theater-specific names or addresses in the code; the server supplies all copy.

## Releasing to operators' phones
- `scripts/build-release.sh` runs the unit tests, builds the signed release app and copies
  it to `dist/stagemgr-scan-<version>.apk`. An operator installs it by tapping the file on
  the phone; no developer mode or cable. `scripts/build-install.sh` remains the debug build
  for the development phone over USB.
- The signing key is outside the repository: `~/.config/stagemgr-scan/release.jks`, with its
  passwords in `keystore.properties` beside it (`STAGEMGR_SCAN_KEYSTORE_PROPERTIES` points
  the build elsewhere). Both files must be backed up: a phone takes an update only from the
  same key, and without it every phone must uninstall, reinstall and pair again.
- Raise `versionCode` (and `versionName`) in `app/build.gradle.kts` for every release sent
  out. A phone refuses a file whose `versionCode` is lower than the one installed.
- Debug and release builds share one applicationId but are signed with different keys, so a
  phone holds one or the other; switching means uninstalling first.
- The release build is HTTPS-only. The server address comes from the pairing code.
