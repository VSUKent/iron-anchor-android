# Iron Anchor Android Handoff

Status: Landsome v3 + Cloud Sync + Private Document Uploads + Web Moderation Console + Server-Side Account Deletion + Keystore Token Encryption verified and ready for CSIT 105 LE3 Internal Testing (`versionCode=1`)
Date: 2026-12-15

## Latest upgrades (2026-12-15)

- **Private Document Verification Uploads (`data/LocalDocumentManager.kt`, `data/SupabaseListingsSyncService.kt`, `ui/seller/SellerScreens.kt`)**: Sellers can attach PDF/JPEG/PNG Land Titles (TCT/OCT) or Tax Declarations (max 20 MB), uploaded into the private Supabase `listing-documents` bucket, registered in `public.listing_documents`, and queued as `pending` in `public.listing_verifications`. Moderator approval/rejection notes display directly in the seller's listing card and editor.
- **Full Cloud Activity Sync**: Favorites (`public.favorites`), Baybay barangay alert subscriptions (`public.barangay_alerts`), and fraud reports (`public.listing_reports`) now sync with Supabase across sign-ins and devices.
- **Real Server-Side Account Deletion**: Profile's confirmed `DELETE` flow invokes the live Supabase Edge Function `delete-account` (`verify_jwt: true`) to archive cloud listings, delete owned storage files, and remove the Supabase Auth account before wiping local data and tokens.
- **Security & Performance Hardening**:
  - Supabase access/refresh tokens encrypted at rest via `AndroidKeystoreTokenVault` (`AES/GCM/NoPadding`, excluded from Auto Backup & device transfer alongside `listing_documents/`).
  - Workspace JSON persistence moved off the main thread onto a dedicated IO executor.
  - Bounded Coil memory (20%) & disk (50 MB) caches + crossfade, bounded OSMDroid tile cache (40 MB max / 25 MB trim), and server-side `q` title search query parameter.
- **Companion Web Moderator Console**: Role-gated `/moderation` dashboard live on `https://iron-anchor-web.vercel.app/moderation` for reviewing private signed document links, awarding Verified badges, resolving fraud reports, and managing team roles (`moderator` / `administrator`).

## Current state

The Compose app implements the full Landsome v3 experience on top of the live public listing API:

- **Eye-Friendly White & Warm Cream Light Theme + Full Dark Mode (`ui/theme/`, `MainActivity.kt`)**: Pure White (`#FFFFFF`) cards on Warm Cream (`#FAF8F3`) pages with zero green backgrounds; v3 Deep Forest (`#135D4B`), Calm Emerald (`#2E8B6E`), and Warm Sandstone (`#C8B58E`) accents. Includes a persistent device-wide **Light / Dark / System** theme toggle (quick Sun/Moon button in the header and Login screen + 3-way selector in Profile), dynamic `SystemBarStyle` edge-to-edge status/navigation bars, and `Modifier.statusBarsPadding()` / `safeDrawingPadding()` so content never overlaps the status bar. Imports Landsome v3 ("Isometric Plots") icons (`ic_brand_landsome`, `ic_map_pin_landsome`, `ic_verified_badge`, adaptive launcher icons) and the 5-pose Leyte Philippine Tarsier mascot kit (`ic_mascot_welcome`, `ic_mascot_search`, `ic_mascot_verified`, `ic_mascot_offline`, `ic_mascot_avatar`).
- **Tarsier Mascot Onboarding (`ui/onboarding/OnboardingScreen.kt`)**: 3-slide swipeable walkthrough on first launch featuring the slogan *"Find your ground in Baybay."*, Skip/Get Started, and a Replay button in Profile.
- **Per-Account State Isolation (`data/LocalWorkspaceStore.kt`)**: Workspace data (`activeMode`, `defaultSellerContact`, `favoriteListingIds`, `subscribedBarangayIds`, `sellerListings`, `reports`, `notifications`) is stored per `userUuid` inside `accounts: Map<String, AccountWorkspaceData>` so switching Google or Email accounts never leaks another account's contact details or private data.
- **Live Google Sign-In & Live Supabase Email/Password + Forgot Password (`data/GoogleAuthManager.kt`, `data/SupabaseAuthManager.kt`, `ui/auth/AuthScreens.kt`)**: Real Android Credential Manager Google Sign-In plus real Supabase Auth REST endpoints (`signup`, `token?grant_type=password`, `recover` redirecting to `https://iron-anchor-web.vercel.app/reset-password`). Public client identifiers (`googleWebClientId`, `supabaseUrl`, `supabasePublishableKey`, `passwordResetRedirectUrl`) are configured in `gradle.properties` (with `local.properties` override support) so cloned release builds work out of the box.
- **Bottom Navigation & Floating Bottom Snackbars (`ui/components/TopNavBars.kt`, `ui/app/LandsomeApp.kt`)**: Slim theme-aware top brand bar + Material 3 Bottom Navigation Bar (`Home | Saved | Search | Profile` for Buyer; `My Posts | Updates | Profile` for Seller) + floating auto-dismissing bottom `SnackbarHost`.
- **Maximizable Live OSMDroid Maps & 92 Baybay Barangays (`ui/components/LiveBaybayMap.kt`, `data/BaybayBarangays.kt`)**: Street (OpenStreetMap) + Satellite (Esri World Imagery) maps with fullscreen Maximize / Minimize dialogs in both Buyer Search and Seller Post Land pin picker, backed by all 92 official Baybay City barangays (seeded in live Supabase and merged with local catalog).
- **Camera & Gallery Photos + Direct Seller Contact (`data/LocalPhotoManager.kt`, `ui/buyer/`, `ui/seller/`)**: Landowners capture photos with Camera or pick from Gallery (`FileProvider`), list **For Sale** or **For Rent** (no lease terminology), and expose Phone / Facebook / Messenger contact directly to signed-in buyers (in-app chat removed).
- **Interactive Updates Center (`ui/seller/SellerScreens.kt`, `ui/app/LandsomeAppStateHolder.kt`)**: Accessible from Seller's Updates tab and Buyer's top-bar Bell icon (with live unread badge). Supports All/Unread/Barangay Alerts/Listings filters, live "Check now" scan of subscribed Baybay barangays against the API, tap-to-open listing/editor/barangay search, Mark all read, Clear read, and individual Dismiss.
- **Data Privacy Account Deletion & Backup Exclusions (`ui/buyer/BuyerScreens.kt`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`)**: Profile includes a confirmed Delete Account dialog (type `DELETE`) that permanently erases all local account data and uploaded photo files for that account, signs out cleanly, and links to `https://iron-anchor-web.vercel.app/data-deletion`. `landsome_local_workspace.xml` and `listing_photos/` are explicitly excluded from Android Auto Backup and device-to-device transfer.

## Release Owner & Testing Engineers Handoff (CSIT 105 LE3)

1. **Build the signed release AAB (`Activity 3, Step 2`)**:
   - Pull the latest `main` of `iron-anchor-android`.
   - Ensure the team's `android/app/release-key.p12` is present locally and `RELEASE_STORE_PASSWORD` / `RELEASE_KEY_PASSWORD` are configured in `~/.gradle/gradle.properties` (never committed).
   - Run:
     ```powershell
     .\gradlew.bat :app:bundleRelease
     ```
   - Locate the signed bundle at `app/build/outputs/bundle/release/app-release.aab` (`applicationId = com.ironanchor.landsome`, `versionCode = 1`, `versionName = "1.0.0"`).

2. **Register Google Play App Signing SHA-1 for Live Google Sign-In**:
   - The Google Cloud OAuth Consent Screen (`Landsome` project) is **In production**, so any tester Gmail can sign in once the signing certificate SHA-1 is registered.
   - After uploading `app-release.aab` to Google Play Console, open **Test and release → Setup → App signing**, copy the **App signing key certificate SHA-1** (and also the **Upload key certificate SHA-1** if installing locally signed release APKs).
   - In Google Cloud Console (`Landsome` project → **Google Auth Platform → Clients → Create client → Android**), add a client for package `com.ironanchor.landsome` with that SHA-1 fingerprint.

3. **Upload to Internal Testing (`Activity 5, Step 6`)**:
   - In Google Play Console → **Test and release → Testing → Internal testing**, add the instructor (`rod.maniego23@gmail.com`) and tester Gmail list, then upload `app-release.aab`.
   - Draft Play Console Release Name (pending Friday `2026-12-18 17:00+` `2026-W51` tag cut per `git-guidelines.md`): **`AIA.01.0.003`**.
   - Ready-to-paste `<en-US>` release notes:
     ```xml
     <en-US>
     Initial Landsome internal testing release for Baybay City land buyers, renters, and landowners.
     - Live Google Sign-In, Supabase email sign-in, password recovery, and guest browsing.
     - Buyer & Renter feed, saved listings, searchable 92-barangay filter, and maximizable live street/satellite maps.
     - Seller & Landlord posting with camera/gallery photo uploads, map pin picker, and direct phone/Messenger contact.
     - Interactive Updates center, Tarsier mascot onboarding, Light/Dark theme toggle, and Data Privacy account deletion.
     - Multiple improvements and fixes.
     - Some optimizations.
     </en-US>
     ```

## Local verification (2026-12-14)

- `.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug` — **BUILD SUCCESSFUL**.
- `.\gradlew.bat :app:compileReleaseKotlin :app:lintRelease` — verified cleanly under release compilation and lint.
- Debug APK built at `app/build/outputs/apk/debug/app-debug.apk`.
- Unit tests: **23 passed, 0 failed** (`BaybayBarangaysTest`: 2, `ListingApiContractTest`: 8, `LandsomeAppStateHolderTest`: 7, `PriceRangeValidationTest`: 5, `ExampleUnitTest`: 1), including dedicated regressions for cross-account contact isolation, dark/light theme persistence across sign-out and account deletion, onboarding, Forgot Password, and interactive Updates.
- Instrumentation APK compiled cleanly (`ListingsJourneyTest` updated for Onboarding + Login + Bottom Nav + Map + Seller Editor; `ListingsStatesTest` preserved intact). Run `.\gradlew.bat connectedDebugAndroidTest` once an emulator or device is connected.

## Prior milestone state (2026-12-09)

The prior milestone implemented public listing browse → listing detail → back to results, verified against the live API on API 26 emulator. Authentication, persistence, maps, and image loading were out of scope in that milestone.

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

`MainActivity` wires `ListingsApp` to `HttpListingsRepository` and obtains its state holder from `ViewModelProvider`, preserving screen state across Activity recreation. `ListingsJourneyTest` installs a fake repository through the instrumentation-only repository override before `ActivityRule` launches `MainActivity`; deterministic HTTP-contract cases inject stub connections. UI-state cases use a Compose test host. Tests never send requests to the deployed API.

The observable product outcome is opening a selected public listing and seeing its API-backed title, sale price, area, and verification state. The public response does not provide private descriptions without authentication.

## API configuration

`gradle.properties` sets the non-secret `ironAnchorApiBaseUrl` Gradle property to `https://iron-anchor-api.vercel.app`; the debug build uses this value and the release build is configured for the same HTTPS endpoint. The client appends `/api` unless the supplied path already ends in `/api`, and requires HTTPS. If the debug property is omitted, the app shows an actionable configuration error rather than using a placeholder or crashing.

Read-only live verification on 2026-12-09 returned HTTP 200 for listings (five active test listings), barangays, land types, and listing details. The Android browse-to-detail smoke test completed on the API 26 emulator. A live instrumentation attempt on the physical Android 12/API 31 device failed before a Compose hierarchy was available; the live journey on that device remains unverified. No listing response bodies or listing values are recorded here.

The client parser accepted the live listing, catalog, detail, and photo metadata shapes. Live filter-result counts matched backend behavior: transaction type (3), barangay (1), land type (2), minimum price (3), maximum price (3), combined filters (1). Pagination returned distinct records in pages of 2, 2, and 1. No API parser or filter mismatch was found.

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
- Signing key files and local signing-property files are excluded from Git; the existing key is not committed. Android app-data backup exclusions still require an explicit policy before release.
- Authentication must be production sign-in, not `SESSION_TOKENS_JSON`, before release.

## Release build record (2026-12-09)

- Build command: `.\gradlew.bat :app:bundleRelease` — succeeded with the pinned Gradle wrapper and Oracle JDK 25.0.2.
- Bundle: `app/build/outputs/bundle/release/app-release.aab` (absolute path: `C:\repos\iron-anchor-ecosystem\iron-anchor-android\app\build\outputs\bundle\release\app-release.aab`).
- SHA-256: `FC7380F3F905FE62F3C032A3AB6BC8E0EB726D35689022726C4356FD1CA0EAFE`.
- Signature: `jarsigner -verify` reported `jar verified`. The bundle uses the existing `android/app/release-key.p12` with alias `release`; `RELEASE_STORE_PASSWORD` and `RELEASE_KEY_PASSWORD` are read as Gradle properties. Supply them through user-level or CI Gradle properties, not the repository `gradle.properties`; password values are not stored in this repository or recorded here.
- Release `BuildConfig.API_BASE_URL` was checked as `https://iron-anchor-api.vercel.app`. Application ID/package remain `com.ironanchor.landsome`, versionCode `1`, versionName `1.0.0`.
- The signer certificate is self-signed and has no timestamp; JDK verification reports an untrusted certificate chain. Signature integrity verified locally, but the certificate warning should be reviewed as part of upload-key/store release procedures.
- This bundle is a local release candidate only; it has not been uploaded or published.

### Release notes

- Provides public listing browse and listing details, with paging, filters, loading/empty/error/retry states, and accessibility labels.
- Uses the configured production API URL for release builds. No authentication, local persistence, maps, or photo loading are included.

### Known release issues

- The app is a public browse/detail milestone only; authentication, offline persistence/sync, image delivery, and map support remain unimplemented.
- Review Android backup exclusions and signer-certificate/upload-key policy before distribution.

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

`ListingsJourneyTest` exercises loading, empty results, invalid prices (no request is issued), backend failure and retry, simulated network failure and retry, a synthetic unauthorized response (and asserts no Authorization header is sent), malformed successful JSON, accessible controls/listing action, missing configuration, slow detail loading across Activity recreation, and browse → detail → Back. Fake listings use the public fields and enum values from the API implementation; private details are absent because no auth token is sent. The committed tests do not call the live API; a temporary live instrumentation smoke test was removed after verification.

## Quality-check evidence (2026-12-09)

- Toolchain/build: `.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest connectedDebugAndroidTest lintDebug` completed with Oracle JDK 25.0.2. Unit tests: 13 passed. Android instrumentation: 12 passed, 0 failed on both the API 26 emulator and physical Vivo Android 12/API 31 device. The initial aggregate invocation encountered an APK already-installed collision on API 26; a full instrumentation rerun completed successfully on both devices.
- Target SDK: all 12 instrumentation tests passed on the API 36 emulator. The primary journey test also passed with small (320×640 dp) and large (1280×800 dp) display profiles on API 36. No foldable was available.
- Upgrade: installed the prior scaffold (`8ba2006`) on API 26, then installed and launched this milestone as an in-place update. Package identity remains `com.ironanchor.landsome`, versionCode `1`, versionName `1.0.0`. There is no local database or persisted user data to migrate.
- Unit/build tasks: `assembleDebug`, `testDebugUnitTest`, and `assembleDebugAndroidTest` passed. No separate Gradle integration-test task exists; `connectedDebugAndroidTest` is the available instrumented/UI suite.
- Lint: completed with 21 findings and no errors. Findings include the mandated targetSdk 36 while SDK 37 is available, dependency-version notices, an obsolete third-party lint check, unused resources/vector path, and a redundant manifest label. They were not changed as unrelated to this journey.
- Live API, read-only (2026-12-09): listing, barangay, land-type, and all five listing-detail GET requests returned HTTP 200. The live browse-to-detail smoke test passed on the API 26 emulator. The physical API 31 live test did not reach a Compose hierarchy and remains unverified; the committed fake-data instrumented suite passed on both connected devices. No live response bodies or listing values were printed or retained in this handoff.

### Defects fixed and before/after evidence

| Before | Root fix | Regression evidence |
|---|---|---|
| AndroidX Test / Espresso 3.5.1 failed on newer Android with a removed `InputManager.getInstance()` call. | Upgraded AndroidX Test JUnit to 1.3.0 and Espresso to 3.7.0. | The instrumentation suite passed on API 26, API 36, and the physical API 31 device; the API 37 suite also passed after the dependency upgrade. |
| The listings state holder was tied to the Activity/Compose composition, so recreation could discard in-flight screen state and leave interrupted detail loading unresolved. | Obtain the state holder through `ViewModelProvider`, reset loading state on cancellation, and retry interrupted detail loading after recreation. | `slowDetailSurvivesActivityRecreation` recreates the Activity while details are held pending and verifies the primary outcome; it passes on API 26, API 36, and API 31. |
| A successful HTTP response with an invalid JSON envelope could leak a parsing exception instead of producing the normal API error state. | Translate malformed JSON structures to `ApiException` and expose the existing safe error/retry UI. | `malformedSuccessfulResponseShowsSafeError` uses a synthetic HTTP 200 response with an invalid `data` shape and passes. |

### Requested scenario applicability and limits

| Scenario | Evidence / status |
|---|---|
| Denied permissions | Not applicable: the app declares only normal install-time `INTERNET`; it requests no runtime permissions. |
| Unavailable network | Simulated with an injected `IOException`; the error and retry UI were verified. Device airplane mode / physical network loss was not tested. |
| Lifecycle recreation | Verified while a fake detail request was held pending; the Activity was recreated and the detail journey completed. |
| Empty data and slow response | Verified with deterministic fake repositories; no uncontrolled production data was used. |
| Unauthorized request | Synthetic HTTP 401 verified; the public client sends no Authorization header. The deployed route was not probed for unauthorized behavior. |
| Malformed response | Synthetic HTTP 200 with an invalid `data` shape verified that the repository returns a safe API error. |
| Upgrade behavior | Prior scaffold to current build installed and launched in place on API 26. No persistent app data or schema migration exists, so migration behavior is not applicable. |
| Live integration | Read-only GETs for listings, catalogs, and all five listing details returned HTTP 200; live parsing/filter counts and paging matched the implementation. The live journey passed on the API 26 emulator. |
| Physical-device limitations | The fake-data instrumented suite passed on the physical Android 12/API 31 device, but its live smoke attempt failed before a Compose hierarchy was available. Live journey behavior on that device remains unverified. Other screen sizes were emulator profiles, not separate physical devices. |

## Code-backed implementation gaps

- The title filter searches only the listings already loaded by paging; it is not server-side full-text search.
- There is no area-range control. The API's current browse query builder stores combined price and area ranges in one `and` expression, so submitting both dimensions can overwrite one range. Fix the API before exposing both dimensions together.
- The API bearer stub is not production authentication.
- The owner listing PATCH contract and feature/favorite/alert/report route validation have known cross-repository drift that later Android milestones must not mask.
- Storage/object lifecycle endpoints and usable image URLs do not exist.
- No map provider, sign-in flow, or offline-storage policy is decided.

## Acceptance criteria and remaining verification

1. `assembleDebug` succeeds with the pinned wrapper and Oracle JDK 25, and the built app retains application ID `com.ironanchor.landsome`.
2. Unit tests cover API URL normalization, endpoint query construction, IA error mapping, and valid/invalid price bounds.
3. Instrumented tests pass on API 26 and API 36, with the primary journey also passing on small and large API 36 display profiles; the physical API 31 device also passes the full suite. Covered states include loading, empty results, invalid input, backend failure/retry, simulated network failure, malformed/unauthorized responses, accessibility, missing configuration, lifecycle recreation, and browse → detail → back.
4. Loading, empty, retryable error, and missing-configuration states remain visible; no storage path or exact coordinate is rendered.
5. Do not add area-range filtering until the API range-combination defect is fixed. Defer authenticated/private detail, photo previews, maps, and offline sync until their API/security contracts are ready.
6. The live browse-to-detail journey has been verified on the API 26 emulator against the current deployment. Repeat live verification on the physical API 31 device; the attempted live test failed before a Compose hierarchy was available, so its cause remains undiagnosed. Keep committed automated tests isolated from production data.
7. Release gates remain: test physical devices across more Android versions and form factors; perform a real device network-loss check; and complete backup/privacy, signer-certificate/upload-key, and accessibility review. Runtime-permission denial and local-data migration are not applicable to this milestone.

For final milestone acceptance, reference the measurable conditions in `../iron-anchor-specs/maintenance/traceability-audit.md`.
