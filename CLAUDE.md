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
- Colours: green admitted, yellow already admitted or wrong performance, red not valid.
- Result lists seat labels for reserved seating, the ticket count for general admission.
- No connection must not stop the house opening: results come from the downloaded door
  list, every scan is queued and uploaded when the connection returns.
- A code admits only within the server's admission window of the performance start
  (`admission_window_seconds` in the door list); apply the same rule offline.
- The door list holds patron names: app-private storage, replaced at each sync,
  deleted the day after the performance.
- The owner is new to Android: explain every Android step from zero.

## Rules
- Never commit `.env`, `local.properties`, keystores or tokens.
- GitHub account: jwechsler.
- No theater-specific names or addresses in the code; the server supplies all copy.
