# Iron Anchor Android Handoff

Status: Planning artifact  
Date: 2026-12-09

## Current state

The repository is a Jetpack Compose Android template. It has a single `MainActivity`, theme files, Gradle configuration, and two example tests. It has no navigation graph, feature packages, view models, repositories, API client, authentication, persistence, maps, or storage integration.

## Baseline build facts

- Namespace/application ID/package: `com.ironanchor.landsome`
- `compileSdk=37`, `targetSdk=37`, `minSdk=26`
- Java 11
- AGP `9.5.3`
- Kotlin `2.2.10`
- Compose BOM `2026.02.01`
- Gradle `9.6.0`
- Dynamic Material 3 colors are enabled on Android 12+.
- No `android.permission.INTERNET` permission is declared.
- No map, auth, networking, persistence, navigation, or storage libraries are declared.
- Existing theme uses generated `Purple80/Purple40` values and does not import the web Landsome tokens.

## API contract

Use `../iron-anchor-specs/design/api/reference.md` as the contract baseline and `../iron-anchor-api` as the implementation authority. The API uses:

- `/api/listings`
- `/api/favorites`
- `/api/alerts`
- `/api/inquiries`
- `/api/reports`
- `/api/moderation/*`
- `/api/admin/*`
- `/api/sync/*`

Native feature mutations need bearer authentication and idempotency keys. Sync pushes use UUID and `updated_at` LWW instead. No Android API configuration or networking dependency exists yet.

The web proxy is not an Android contract. Android should call the native API directly unless a later security-approved adapter is introduced.

### Offline sync timestamp contract

- Send sync rows to `POST /api/sync/<table>` under `{ "items": [...] }`; do not add an `Idempotency-Key` for sync push.
- Every sync row is identified by its table-specific `*_uuid`.
- `updated_at` is required for meaningful conflict handling and must be an ISO-8601 timestamp with a timezone, for example `2026-12-09T08:50:48Z` or `2026-12-09T16:50:48+08:00`.
- Android should generate `updated_at` from the actual local mutation time, represented as UTC (for example `Instant.now().toString()`), and include it in newly changed rows. It must not use server reception time or a wall-clock text with no timezone.
- For a newly inserted sync row with no `updated_at`, the API server stamps `_iso_now()`; Android should avoid relying on this fallback because subsequent offline changes need a local timestamp it controls.
- On pull, store the server-returned `updated_at` and use it for the next local modification.
- Newer `updated_at` wins; equal timestamps use archive-over-live tie behavior. Android must never resurrect an archived row.

## Security and privacy

- Do not log tokens, session JSON, API keys, exact coordinates, document paths, or inquiry bodies.
- Enforce public/private response handling independently from the API.
- The Android manifest currently lacks `INTERNET`.
- Backup rules and secret exclusions require an explicit design decision.
- Authentication must be production sign-in, not `SESSION_TOKENS_JSON`, before release.

## Existing tests

- `app/src/test/java/com/ironanchor/landsome/ExampleUnitTest.kt`
- `app/src/androidTest/java/com/ironanchor/landsome/ExampleInstrumentedTest.kt`

Run later with the smallest applicable target:

```powershell
.\gradlew test
.\gradlew connectedAndroidTest
.\gradlew assembleDebug
```

Do not run or author implementation work under this planning-only handoff.

## Code-backed implementation gaps

- The app contains no feature screen or data layer.
- The manifest and Gradle dependencies do not permit network work as configured.
- The API bearer stub is not production authentication.
- The owner listing PATCH contract and feature/favorite/alert/report route validation have known cross-repository drift that later Android milestones must not mask.
- Storage/object lifecycle endpoints do not exist.
- No Android environment/build-variant configuration exists.

## Recommended milestone acceptance

1. Build foundation and API models from the checked-in reference.
2. Implement public discovery with filter/loading/error/empty states.
3. Implement owner listing workflows and private data.
4. Implement favorites, alerts, inquiries, and reports.
5. Implement moderation/admin only with explicit roles and scoped tests.
6. Implement offline sync and storage only after API lifecycle endpoints exist.
7. Complete accessibility, lifecycle, test, and release gates.

For final milestone acceptance, reference the measurable conditions in `../iron-anchor-specs/maintenance/traceability-audit.md`.
