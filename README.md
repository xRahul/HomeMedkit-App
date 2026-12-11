<div align="center">

# Medicine Kit

Medicine Kit is a modern application designed for easy storage and management of your medicines.

</div>

<div align="left">

# Description

Monitor expiration dates, schedule intakes, and receive reliable reminders — after reboot, across time zones, on Android 8–16. Local-first: core features work fully offline with no account.

![Screenshot](fastlane/metadata/android/en-US/images/phoneScreenshots/01.jpg)

# Main features

:white_check_mark: **AI-Powered Recognition:** Extract medicine details from photos with on-device ML Kit OCR, or with Google Gemini using your own API key. AI results always go to a review screen first — nothing is saved unreviewed, and fields that are not visible on the packaging stay empty.\
:white_check_mark: **Material 3 UI:** Modern interface built with Material Design 3 and Jetpack Compose.\
:white_check_mark: **Cloud Sync:** Back up all data and photos to Yandex Disk (OAuth2/PKCE, no client secret in the app). Google Drive sync is not available.\
:white_check_mark: **Privacy First:** Works perfectly offline. Cloud and AI features stay off until you enable them.\
:white_check_mark: **Smart Scanning:** Add medicines by scanning GS1 DataMatrix or EAN-13 barcodes.\
:white_check_mark: **Reliable Reminders:** Dose notifications with Taken / Not taken actions, lock-screen confirmation, and stock tracking that decrements exactly once per confirmed dose.\
:white_check_mark: **Inventory Management:** Expiration dates with 30-day warnings, remaining quantities, and kits/categories.\
:white_check_mark: **Import/Export:** Validated local backup/restore (ZIP with database + images, or database file) with rollback on failure.

# Privacy — what leaves your phone

| Feature | Data that leaves the device | Where |
|---|---|---|
| Barcode lookup | the scanned code only | crpt.ru medicine registry |
| AI parsing (Gemini mode) | medicine photo **or** OCR text of the packaging | Google Gemini, with your API key |
| Yandex Disk sync (optional) | full medicine/intake database + medicine photos | your Yandex Disk |
| Android Auto Backup | Room database + medicine photos (tokens and Gemini key are excluded) | your Google backup / device transfer |

Tokens and the Gemini API key are stored encrypted on-device and are excluded from cloud backup and device transfer — after moving devices you sign in to Yandex again and re-enter the Gemini key.

# Permissions — why each one is requested

| Permission | Why |
|---|---|
| Notifications | dose, pre-dose, and expiry reminders |
| Exact alarms (`SCHEDULE_EXACT_ALARM`) | dose reminders at the exact scheduled minute on Android 12+ |
| Full-screen intent | lock-screen dose confirmation when enabled |
| Ignore battery optimizations | keeps exact alarms punctual on aggressive OEM battery savers |
| Camera | scanning codes and photographing packaging |
| Internet / network state | barcode lookup, optional Yandex sync, optional AI parsing |

# Build from source

Requirements: JDK 21, Android SDK 37.

```bash
./gradlew assembleDebug
```

Optional build-time settings:

- `YANDEX_CLIENT_ID` — Yandex OAuth client id. Required for release builds (the build fails when blank on release tasks); debug builds work without it, sync then stays disabled. Pass as environment variable or `-PYANDEX_CLIENT_ID=...`.
- Gemini API key is **not** a build setting: enter your own key in app Settings → AI. It is stored encrypted on-device only.

# Documentation

- [PRD.md](PRD.md) — product requirements, shipped vs planned features, roadmap.
- [TD.md](TD.md) — technical design: data model, alarm system, sync, security, migrations, known limitations.
- [GITHUB_SETUP.md](GITHUB_SETUP.md) — release signing and GitHub secrets setup.

# Credits & License

This project is a fork of the original HomeMedkit application. We are grateful to the original contributors for their work.

Medicine Kit is licensed under the **GNU General Public License v3.0 (GPL-3.0)**.
See the [LICENSE](LICENSE) file for more details.

---
*Note: This application is maintained by Rahul Jain.*
</div>
