# MedicineKit — Technical Design

Status: living document, describes shipped code after the Dec 2026 audit fixes. Version truth: app 1.4.1 (22) at writing, next release bumps via release workflow. Room schema 40.

## 1. Stack

| Layer | Choice | Version (gradle/libs.versions.toml) |
|---|---|---|
| Language / build | Kotlin, Java 21, Gradle wrapper | Kotlin 2.3.21 |
| Android | compileSdk / targetSdk 37, minSdk 26, per-app locales generated | AGP via catalog `gradle` 9.2.1 |
| UI | Jetpack Compose (BOM 2026.02.00), Material 3 1.4.0, Navigation3 1.0.0 | custom per-tab backstacks |
| DI | Koin | 4.2.1 |
| DB | Room, exportSchema to `app/schemas` | 2.8.5, DB version 40 |
| Network | Ktor Android + OkHttp engines, kotlinx-serialization JSON | 3.4.3 |
| Images | Coil 3 | 3.4.0 |
| Background | WorkManager (sync only; alarms are AlarmManager) | 2.11.2 |
| Vision/QR | ML Kit text recognition, ZXing-cpp barcode | 16.0.1 / 3.0.2 |
| AI | Google Generative AI client (deprecated upstream) | 0.9.0 — migration planned, §8 |
| Secrets | AndroidX Security EncryptedSharedPreferences (deprecated upstream) | 1.1.0 — migration planned, §9 |

## 2. Architecture

Single module `:app`, package `in.rahulja.medicinekit` (~194 Kotlin files).

- `ui/` — screens, elements, navigation (per-top-level-tab `NavBackStack`s in `NavigationState`, `Navigator` mutations, deep-link matcher/decoder for `app://auth/auth_yandex` and `app://notification/full_screen_intake`).
- `models/` — ViewModels (StateFlow + events/actions), states, validation. No Android `Context` fields; no `runBlocking` in ViewModels.
- `domain/usecases/` — `MedicineParserUseCase` (OCR + Gemini orchestration, path-safe image resolution).
- `data/` — Room entities/DAO/repository/queries. Repository writes run in `withTransaction`.
- `network/` — Ktor clients (crpt.ru medicine lookup, Yandex Disk + OAuth), custom Ktor auth provider with mutex token cache/refresh.
- `receivers/` — `AlarmSetter` (single schedule helper), pre-alarm/alarm/action/group/expiry/boot/locale receivers.
- `worker/` — `SyncWorker` (Yandex sync), `WorkerManager` unique-work factory.
- `dialogs/`, `utils/` — pickers, preferences, secure store, formatting, backup/restore (`DataManager`), permission helpers.
- `di/` — Koin modules: app (IO scope `SupervisorJob`, prefs, alarm, WorkManager), database, domain, viewmodel, worker.

Patterns: constructor injection, DTOs in `data/dto`, UI models in `data/model`, enum titles as string resources (`@StringRes` in enums), persisted via enum `name` (prefs) / `valueOf` converters (Room) — renaming an enum entry breaks stored data.

## 3. Data model

Room entities: `Medicine`, `Intake`, `Alarm`, `IntakeDay`, `Kit`, `MedicineKit` (junction PK), `IntakeTime`, `IntakeTaken`, `Image`, `MedicineFTS` (FTS4 external content on medicines, columns incl. `salts`).

Invariants and sentinels:

- Dates in `Intake` are formatted strings (`dd.MM.yyyy`, `H:mm`) — parsers must tolerate legacy values.
- `Medicine.expDate <= 0` means unknown expiry: excluded from expiry warnings and sorted last.
- `IntakeTaken` is a denormalized snapshot (no FKs) created 30 min before the dose; `taken=0, notified=0` initially.
- Stock: `prodAmount` decreases only inside guarded transactions (§5); `intakeMedicine` clamps at 0 and ignores non-positive/NaN amounts at SQL level.
- Images: `images.position` orders gallery; position 0 is the list thumbnail (subquery, not bare-column join).

## 4. Room migrations

Current registered path: 38→39→40.

- 38→39 creates four FK indexes. Names must match generated schema exactly (`index_*`, per `40.json`/`39.json`). The originally shipped `idx_*` names failed Room validation on upgrade — fixed, plus defensive 39→40 drops `idx_*` and ensures `index_*`.
- Destructive fallback is scoped with `fallbackToDestructiveMigrationFrom(1..37)`: databases ≤37 have no registered migrations and are recreated empty on upgrade (documented limitation). Databases ≥38 must follow the real path and never wipe.
- Planned: full 9→39 chain. Schema diffs are mostly additive (columns/tables/indexes); hard steps are 16→17 (kitId→junction data move), 17→18 (amount/time→intake_time), 28→29 (schedule→days), FTS recreations at 32→33 and column adds 36→38. Requires instrumented MigrationTestHelper harness per step before shipping.

## 5. Reminder/alarm design

Flow per dose:

1. `Intake` schedule generates `Alarm` rows (epoch-ms `trigger`).
2. `AlarmSetter.setPreAlarm` schedules the next future alarm's pre-alarm at `trigger − 30 min` (`getNextFutureAlarmByIntakeId`).
3. `PreAlarmReceiver` atomically consumes the alarm row and inserts pending `IntakeTaken`, then schedules the main alarm keyed by `takenId`. Null intake/medicine consumes the alarm and chains to the next dose instead of stalling.
4. `AlarmReceiver` posts the dose notification (Taken / Not taken actions, optional full-screen intent), or a stock warning when inventory is insufficient; schedules next pre-alarm.
5. Confirm paths (`ActionReceiver`, `ActionGroupReceiver`, lock-screen screen, manual edit) all go through guarded transactions: `confirmTakenOnce` (`UPDATE ... WHERE taken=0`, decrement only when exactly one row changed) or `applyTakenTransition` for take/untake edits. Group confirm skips insufficient-stock items.

Rescheduling: `TimeZoneBootReceiver` handles BOOT/TIMEZONE/TIME_SET. `resetAll()` reschedules every intake's next future pre-alarm plus all pending taken main alarms — this is what makes reminders survive reboot. Timezone rebuild (regenerating alarm rows from picked times) runs only when the auto-reschedule preference is on.

Exactness: single `schedule()` helper in `AlarmSetter` — `canScheduleExactAlarms()` → alarm-clock preference ? `setAlarmClock` : `setExactAndAllowWhileIdle`; otherwise inexact `setAndAllowWhileIdle`. Manifest declares `SCHEDULE_EXACT_ALARM` only (not pre-granted on fresh API 33+ installs; onboarding requests it, settings explain disabled state). Revocation after onboarding silently degrades to inexact — known limitation.

Missed doses: backlog is not burst-fired (next-future selection). A dose whose pre-alarm already created a pending taken row still notifies at its trigger. No snooze and no escalation today (planned, PRD §9): unconfirmed dose ends as `taken=0, notified=1`.

## 6. Notifications and permissions by API level

| API | POST_NOTIFICATIONS | Exact alarms | Full-screen intent |
|---|---|---|---|
| 26–30 | does not exist; `safeNotify` posts when notifications enabled | `canScheduleExactAlarms` = true | install-time |
| 31–32 | does not exist; same gate | runtime grant needed (`SCHEDULE_EXACT_ALARM`) | install-time |
| 33+ | runtime permission; `safeNotify` requires grant | runtime grant needed | install-time |
| 34+ | runtime | runtime | Play-policy restricted; settings deep link |

`Permission.kt` treats POST_NOTIFICATIONS as granted below 33. First-launch Save gate mirrors this. Channels: dose (high), pre-alarm (silent), expiry, general — created in Application.

## 7. Sync design (Yandex Disk only)

Google Drive code paths are disabled (`isYandex` guard throws) and Drive dependencies were removed. `SyncWorker` modes: AUTO and FORCE_UPLOAD / FORCE_DOWNLOAD via unique WorkManager (CONNECTED constraint, expedited non-expedited-run).

- Upload: serialize `FullBackupData` (all 9 tables) → MD5 space checks → folder creates → data file → images (3-way parallel).
- AUTO arbitration: remote metadata 404 = no remote file (upload). Any other metadata failure throws `IOException` → `Result.retry()`. Identical MD5 = no-op. Remote `modified > lastSyncMillis` → download, else upload. This is file-level last-writer-wins: no per-row merge (see limitations).
- Download: temp JSON → schema version gate (newer backup than app = hard failure, no timestamp advance) → single-transaction `syncAllBackup` (per-table upsert + delete-missing).
- Failure semantics: `IOException` → retry with backoff; other exceptions → failure. `lastSyncMillis` advances only on real success. Non-Yandex configuration fails explicitly.
- Images: upload/download gated on MD5 differ + mtime newer; failed downloads throw and never mark mtime current. Same-timestamp divergent images do not converge (known limitation).

Limitations (accepted, documented): two-device concurrent edits lose to file-level LWW (whole-row upsert, local-only rows deleted by delete-missing); empty-backup snapshots do not delete local rows (delete-missing skipped on empty input); device-clock skew affects AUTO arbitration. Planned: per-row `updatedAt` + merge rules.

## 8. AI parsing design

Modes (`AiMode`): ML_KIT = on-device OCR only (result name = first 50 chars, full text as comment). GEMINI = image XOR OCR text sent to Gemini with the user's own API key from SecureStore; ML Kit text is extracted first but only one input is sent.

- Model/SDK: `gemini-1.5-flash` via `com.google.ai.client.generativeai` 0.9.0. Upstream deprecates this SDK in favor of Firebase AI Logic (`com.google.firebase:firebase-ai`, firebase.google.com/docs/ai-logic/migrate-from-google-ai-client-sdks). Migration is PLANNED and needs a Firebase project + `google-services.json` (user-side setup). Current code already requests structured JSON: `GenerationConfig` builder with `responseMimeType="application/json"` and `responseSchema` (`Schema.obj` with the 9 `AiMedicineResult` string fields).
- Prompt contract: use only visible/OCR information; never invent indications/storage/composition; unknown fields are empty strings. The prompt is a soft control — the review dialog is the hard control: results land in `aiResult` state and only copy into the form on explicit Apply, keeping user-typed values on blanks.
- Parsing: `parseAiJson` strips fences, extracts first `{...}` span, decodes with `ignoreUnknownKeys`; malformed input returns null → error snackbar, no DB write.
- Privacy: packaging photos/OCR text leave the device only in GEMINI mode with a user key. Store listing discloses this (see README).

## 9. Security design

- Secrets at rest: access/refresh tokens and Gemini key in `SecureStore` (EncryptedSharedPreferences, AES256-SIV keys / AES256-GCM values, Keystore master key). Plain→encrypted migration runs once and deletes plaintext keys. Token saves are suspending and complete before the token is cached/returned; auth provider cache clears on logout. Upstream deprecates EncryptedSharedPreferences (security-crypto 1.1.0 release notes: use platform APIs / direct Keystore) — planned migration to a Keystore-direct store with read-old/write-new/delete-old rollout. Rule #707 in project memory must be updated when that lands.
- OAuth: Yandex public client + PKCE S256 (`SecureRandom` 32-byte verifier, SHA-256 challenge). No client secret in the APK: only `CLIENT_ID_YANDEX` BuildConfig from optional env/gradle property (empty allowed; login disabled). Verifier is short-lived plain prefs, removed in `finally` after exchange (planned move into SecureStore).
- Redirect: `app://auth/auth_yandex` deep link to exported MainActivity. Token endpoint exchanges `code`+`code_verifier`; refresh dedupes via mutex + stored-token comparison, 3-attempt IO retry.
- Backup: `backup_rules.xml` (pre-API31) and `data_extraction_rules.xml` (API31+, cloud + device-transfer) exclude only the secure-prefs file. Consequence: Room DB and images are included in Auto Backup / device transfer by default; tokens and Gemini key are not (re-login/re-enter key after device migration). This is disclosed in README.
- Restore safety: zip entries validated (image allowlist, canonical containment, basename staging); DB validated for SQLite integrity + Room identity hash before swap; current DB backed up, staged file renamed in-place, WAL/SHM removed, reopen verified, rollback on failure.

## 10. Internationalization

Default `values/strings.xml`: 289 strings + 2 plurals. Locales (keys present of 291): de 258, es 200, fr 164, in 261, it 150, nl 53, pt 203, pt-rBR 203, ru 270, ta 160, tr 195, vi 77, zh-rCN 201, zh-rTW 69. Placeholder indices verified consistent across locales (0 mismatches). Missing: both plurals in fr/nl; `intake_interval_in_day` in 11 locales (English fallback). Per-app locales list is generated at build (`generateLocaleConfig=true`, 15 locales in merged manifest). Date/number formatting goes through `Formatter` with the composition locale on all patterns; the decimal formatter is created per call (thread-safe).

## 11. Testing

- Unit (JUnit 5 + MockK, `src/test`): Formatter, validation, AppUtils, DrugType, DataManager helpers, StringFts, Main/Settings/Medicine/Intake ViewModels (mocked DAO), AI JSON parser, notification gate. 34+ tests at writing.
- Missing (planned): instrumented tests (`src/androidTest` absent) — Room migrations (MigrationTestHelper), DAO stock transactions, AlarmManager behavior, restore round-trip. CI does not run connected tests today.
- Design rule added by audit: risky logic gets one small pure test or assert-based check (parser, gates); SQL/Android-bound behavior needs device/emulator verification listed in PRD manual checks.

## 12. Build and release

- CI (`.github/workflows/ci.yml`, push/PR to master): lint job, unit-test job (`./gradlew test`), build job (`assembleDebug assembleRelease bundleRelease`).
- Release (`.github/workflows/release.yml`, manual dispatch): bump versionCode/name → commit+push bump → validation (`lintRelease testDebugUnitTest`) → build release/debug APK + AAB → sign with `ilharp/sign-android-release` → GitHub Release. Known hardening backlog: validate before bump (today a failed validation leaves master bumped), pin signing action by SHA, verify signatures with `apksigner verify`, release-variant unit tests.
- Lint: `abortOnError=true` with baseline (294 entries at audit time). Baseline entries are debt, not suppressions to copy: `MissingTranslation`×250 tracks §10 gaps, `BatteryLife`×1 tracks the Play-restricted battery permission in `Permission.kt`.
- Signing secrets live in GitHub Secrets (see GITHUB_SETUP.md). Yandex client id is an optional build env/property, not a secret and not enforced. No Yandex client secret is used anywhere.

## 13. Known limitations (honest list)

1. Pre-38 Room upgrades wipe data (destructive fallback scope, §4).
2. Sync is file-level LWW without per-row merge (§7).
3. Generative AI SDK deprecated; Firebase AI Logic migration pending user Firebase setup (§8).
4. EncryptedSharedPreferences deprecated upstream; Keystore-direct store pending (§9).
5. No snooze, no missed-dose escalation, no refill forecast, no adherence stats (PRD §9).
6. No instrumented tests; alarm/boot/restore behavior verified by device checks, not CI.
7. Exact-alarm revocation degrades to inexact alarms with only a settings explanation.
