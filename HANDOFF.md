# Iron Anchor Android Handoff

Status: Listing discovery implemented; live API verification pending
Date: 2026-12-09

## Current state

The Compose app implements public listing browse → listing detail → back to results. It has a testable repository, a Compose state holder, loading/empty/error/retry states, paging, transaction/location/type/price filters, and a local title filter. Authentication, persistence, maps, and image loading remain out of scope.

## Baseline build facts

- Namespace/application ID/package: `com.ironanchor.landsome`
- `compileSdk=36`, `targetSdk=36`, `minSdk=26`
- `versionCode=1`, `versionName=1.0.0`
- Gradle daemon: Oracle JDK `25.0.2`; Java source/target compatibility `17`
- AGP `9.5.3`
- Kotlin `2.2.10`
- Compose BOM `2026.02.01`
- Gradle `9.6.0`
- Android SDK Platform 36 and Build Tools 36.0.0
- Dynamic Material 3 colors are enabled on Android 12+.
- `android.permission.INTERNET` is declared.
- Coroutines Core `1.10.2` is the only added runtime dependency.
- The Gradle daemon uses the repository's generated `gradle/gradle-daemon-jvm.properties` criteria to provision Oracle JDK 25. The Gradle wrapper remains checksum-pinned.
- Existing theme uses generated `Purple80/Purple40` values and does not import the web Landsome tokens.

## Implemented milestone trace

| Requirement | Android implementation | Backend contract |
|---|---|---|
| Browse public listings | `ListingBrowseScreen` in `app/src/main/java/com/ironanchor/landsome/ui/listings/ListingsScreen.kt` | `GET /api/listings?limit=20&offset=...` |
| Filter by transaction, barangay, land type, and price bounds | `ListingFilters` and browse controls in `ListingsScreen.kt` | `transaction_type`, `barangay_uuid`, `land_type_uuid`, `min_price`, `max_price` query parameters |
| Populate browse catalogs | `HttpListingsRepository.getBarangays()` and `getLandTypes()` in `app/src/main/java/com/ironanchor/landsome/data/ListingsRepository.kt` | `GET /api/barangays`, `GET /api/land-types` |
| Open a listing and return to results | `ListingDetailsScreen`, `ListingsStateHolder.openDetails()` and `closeDetails()` | `GET /api/listings/<listing_uuid>` |
| Preserve API contracts and show failures | HTTP repository parses `{data, feedback}`, state holder reports errors and retries; a missing base URL produces a configuration message | Public read endpoints; no bearer token is sent |

`MainActivity` wires `ListingsApp` to `HttpListingsRepository`. `ListingsJourneyTest` installs a fake repository through the instrumentation-only repository override before `ActivityRule` launches `MainActivity`; the UI-state cases use a Compose test host. Tests never send requests to the deployed API.

The observable product outcome is opening a selected public listing and seeing its API-backed title, sale price, area, and verification state. The public response does not provide private descriptions without authentication.

## API configuration

`gradle.properties` sets the non-secret `ironAnchorApiBaseUrl` Gradle property to `https://iron-anchor-api.vercel.app`. The debug build uses this value; the release BuildConfig field stays empty. The client appends `/api` unless the supplied path already ends in `/api`, and requires HTTPS. If the property is omitted, the app shows an actionable configuration error rather than using a placeholder or crashing. Live API verification is pending: the supplied deployment currently returns `IA-502` for listings.

This property is a public base URL, not a credential. Proxy keys, API keys, and tokens are not stored in the Android project or sent by the browse/detail client.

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

Native feature mutations need bearer authentication and idempotency keys. Sync pushes use UUID and `updated_at` LWW instead. This milestone implements only unauthenticated public listing and catalog reads; no native mutations are implemented.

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
- The app displays only the public listing response and does not send bearer credentials. Private detail fields returned only for authenticated requests are therefore not expected.
- Photo metadata contains storage paths but no image URL. The app does not render or display those paths.
- Public browse does not expose exact coordinates; the app does not request or display them.
- Backup rules and secret exclusions require an explicit design decision.
- Authentication must be production sign-in, not `SESSION_TOKENS_JSON`, before release.

## Existing tests

- `app/src/test/java/com/ironanchor/landsome/ExampleUnitTest.kt`
- `app/src/test/java/com/ironanchor/landsome/data/ListingApiContractTest.kt`
- `app/src/test/java/com/ironanchor/landsome/ui/listings/PriceRangeValidationTest.kt`
- `app/src/androidTest/java/com/ironanchor/landsome/ExampleInstrumentedTest.kt`
- `app/src/androidTest/java/com/ironanchor/landsome/ListingsJourneyTest.kt`

Minimum build and test commands, from the Android repository root:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat connectedDebugAndroidTest
```

`ListingsJourneyTest` exercises loading, empty results, invalid prices (no request is issued), backend failure and retry, accessible controls/listing action, missing configuration, and browse → detail → system Back. Fake listings use the public fields and enum values from the API implementation; private details are absent because no auth token is sent. Live API calls are deliberately excluded from tests.

## Verification evidence

- `.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest connectedDebugAndroidTest` — passed with Oracle JDK 25.0.2.
- Unit tests: 13 passed, 0 failures. Connected Android 12 device tests: 8 passed, 0 failures (1 sample instrumented test, 1 journey test, and 6 UI-state tests).
- Tests use the Compose test host and fake repository only; they do not call the configured deployment URL.
- Live API verification is pending because the supplied deployment currently returns `IA-502` for listing reads.

## Code-backed implementation gaps

- The title filter searches only the listings already loaded by paging; it is not server-side full-text search.
- The deployed API currently returns `IA-502` for listing reads; the Android UI will show the API feedback and retry action. Root cause and recovery are unresolved outside this repository.
- There is no area-range control. The API's current browse query builder stores combined price and area ranges in one `and` expression, so submitting both dimensions can overwrite one range. Fix the API before exposing both dimensions together.
- The API bearer stub is not production authentication.
- The owner listing PATCH contract and feature/favorite/alert/report route validation have known cross-repository drift that later Android milestones must not mask.
- Storage/object lifecycle endpoints and usable image URLs do not exist.
- No map provider, sign-in flow, or offline-storage policy is decided.

## Acceptance criteria and remaining verification

1. `assembleDebug` succeeds with the pinned wrapper and Oracle JDK 25, and the built app retains application ID `com.ironanchor.landsome`.
2. Unit tests cover API URL normalization, endpoint query construction, IA error mapping, and valid/invalid price bounds.
3. Instrumented tests pass on a connected device for loading, empty results, invalid input, IA-502 retry, accessible listing controls, missing configuration, and the primary browse → detail → back journey.
4. Loading, empty, retryable error, and missing-configuration states remain visible; no storage path or exact coordinate is rendered.
5. Do not add area-range filtering until the API range-combination defect is fixed. Defer authenticated/private detail, photo previews, maps, and offline sync until their API/security contracts are ready.
6. Live API verification remains pending until `https://iron-anchor-api.vercel.app` stops returning `IA-502`; the debug client is configured but tests do not query production data.
7. Complete accessibility, lifecycle, connected-device tests, and release gates before shipping.

For final milestone acceptance, reference the measurable conditions in `../iron-anchor-specs/maintenance/traceability-audit.md`.
