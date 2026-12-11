# MedicineKit — Product Requirements Document

Status: living document. Version truth at writing: app 1.4.1 (versionCode 22), Room schema 40 in the next release. Every feature claim below maps to merged code; planned items are marked PLANNED.

## 1. Problem

People managing regular medication forget doses, lose track of expiry dates and remaining stock, and retype medicine details from packaging. Existing reminder apps often require accounts, ads, or subscriptions, and many silently fail after reboot or on older Android versions.

## 2. Users

- **Primary:** one person managing their own daily medication on one Android phone.
- **Secondary:** a person managing medicines for a household member on the same device (kits/groups organize this today; multi-profile is PLANNED, not shipped).
- **Not a target today:** clinicians, pharmacists, multi-device care teams. Cloud sync exists for backup/second device, not real-time sharing.

## 3. Goals

1. A dose reminder fires on time, including after reboot, on every supported API level (26–37).
2. Medicine data survives app upgrades, backup restore, and device clock/timezone changes.
3. Adding a medicine takes under a minute: scan barcode/DataMatrix, photograph packaging, or type manually.
4. No account required for core use. No ads, no tracking SDKs.
5. Privacy by default: data stays on device unless the user enables Yandex Disk sync or AI parsing with their own Gemini key.

## 4. Non-goals

- Medical advice, diagnosis, or interaction safety guarantees. Interaction checking is PLANNED only with a licensed data source (see §9).
- iOS/web clients.
- Prescription ordering or pharmacy integration.

## 5. Shipped features

| Area | Feature | Notes |
|---|---|---|
| Medicines | CRUD, kits/groups, photos, search (FTS prefix), sort/filter, duplicate detection by CIS | Search matches per-token prefixes |
| Intakes | Schedules (daily/weekly/custom interval, picked days/times, start/end dates), amounts, food timing | Alarm rows generated per dose |
| Reminders | 30-min pre-alarm snapshot, dose notification with Taken / Not taken actions, lock-screen full-screen confirm, group confirm-all, boot/timezone rescheduling | Exact-alarm permission flow on API 31+; inexact fallback with settings warning |
| Stock | Remaining amount decrements once per confirmed dose, clamped at 0; low-stock hides confirm actions | Atomic guarded transaction |
| Expiry | Expiry date per medicine, 30-day-ahead warning, expired indication | Unknown expiry (unset) never alerts |
| Quick add | Camera scan of GS1 DataMatrix (SGTIN-96) and EAN-13 via crpt.ru lookup; manual entry on lookup failure | Requires network for lookup |
| AI parsing | ML Kit OCR (on-device) or Gemini vision/text with user's own API key; result goes to a review dialog before applying | Model never auto-saves; fields not visible stay empty |
| Backup | Export/import all data + images as ZIP; export/import database file; validated atomic restore with rollback | Restore validates SQLite integrity before touching live DB |
| Sync | Yandex Disk sync (OAuth PKCE): full data + images, manual force up/down and auto on app open | Google Drive sync is disabled and removed |
| Settings | Theme, sorting, start page, kits, language (per-app locale API 33+), permission management | 15 locales, coverage varies (see TD §10) |

## 6. Key user journeys

1. **First launch:** permission screen (exact alarms, notifications on API 33+, battery, full-screen) → add first medicine.
2. **Add medicine:** scan code or photograph box → review prefilled form → set intake schedule → save. Alarms schedule immediately.
3. **Daily dose:** pre-alarm (silent, 30 min before, if enabled) → dose notification → Taken / Not taken, or lock-screen confirm. Stock decrements exactly once.
4. **Refill/expiry:** schedule list shows remaining stock; expiry warning arrives 30 days ahead.
5. **New phone:** export ZIP → import on new device → validated restore → alarms rebuilt → re-login to Yandex (tokens do not transfer).

## 7. Functional requirements (next release)

- FR1: Room DB upgrades 38→39→40 preserve all data. Pre-38 databases are wiped by explicit destructive fallback (documented limitation; real migration chain is PLANNED behind MigrationTestHelper harness).
- FR2: After reboot, every intake's next future dose alarm is rescheduled without opening the app.
- FR3: Notifications deliver on API 26–32 (no runtime notification permission exists there) and API 33+ when granted.
- FR4: Backup restore never destroys the current database on corrupt input; failed swap rolls back.
- FR5: Sync failures are visible as failures (no false success); transient network errors retry with WorkManager backoff.
- FR6: Token and Gemini key writes complete before dependent network calls proceed.

## 8. Non-functional requirements

- Privacy: tokens/API key in encrypted storage, excluded from cloud backup and device transfer. Autosave of DB/images by Android backup is documented in README.
- Reliability: dose path must not depend on network. AI/sync failures degrade to manual entry.
- Performance: no blocking DB calls in composition; lists keyed; startup does no network.
- Accessibility: icon-only controls labeled; ≥48dp targets; works at 200% font scale (ongoing, see TD).
- Compatibility: minSdk 26, targetSdk 37, Java 21.

## 9. Roadmap (prioritized, PLANNED — not shipped)

1. **Snooze** a dose notification (benchmark parity: Medisafe/MyTherapy/DoseLoop all have it).
2. **Missed-dose follow-up:** second reminder if a dose stays unconfirmed; caregiver alert design study.
3. **Refill forecast:** days-of-stock remaining from intake schedule + low-stock warning date.
4. **Adherence view:** taken/missed statistics and shareable clinician report.
5. **Health Connect write:** Medication resources (FHIR) via `READ_MEDICAL_DATA_MEDICATIONS`. Android has no dose-event type; single-person only.
6. **Interaction checking:** only with licensed content. NLM RxNav interaction API was discontinued 2024-01-02 (returns 404); DrugBank checker retired 2026-03. Free-tier candidate examined: rxcheck.dev (100 pairs/month). No claim until a source is contracted.
7. **AI platform migration:** Firebase AI Logic SDK (`com.google.firebase:firebase-ai`) replaces deprecated `com.google.ai.client.generativeai`; structured output via `responseSchema`. Needs Firebase project setup (see TD §8).
8. **Keystore-direct secret store** replacing deprecated EncryptedSharedPreferences.
9. **Real Room migration chain** for versions <38 with instrumented MigrationTestHelper tests.

## 10. Success metrics

- Zero data-loss reports on upgrade/restore (measured: support issues tagged migration/restore).
- Dose notification delivery verified on API 26, 28, 33, 35, 37 test devices each release.
- Crash-free sessions on existing release dashboards; no increase after releases.

## 11. Open decisions

- Firebase project ownership for AI Logic (user account vs project account).
- Whether pre-38 destructive upgrade remains acceptable or funds the full migration chain.
- Store policy answers for exact-alarm / full-screen-intent / battery-exemption declarations (Play Console, manual).
