# Test, Lint & Build Verification Report — YouFaa v1.6.8

- **Verification Date:** 2026-12-13
- **Application ID:** `com.tkofficial.youfaa`
- **Version:** `1.6.8` (`versionCode = 2`)
- **Min / Target SDK:** `24` / `36`

---

## 1. Pure-JVM Unit Test Results

Command executed:
```bash
./gradlew :app:testDebugUnitTest \
  --tests "com.tkofficial.youfaa.YouFaaDesignSystemTest" \
  --tests "com.tkofficial.youfaa.YouFaaViewModelTest" \
  --tests "com.tkofficial.youfaa.YouFaaMappersAndDtoTest" \
  --tests "com.tkofficial.youfaa.YouFaaNetworkingAndRepoTest" \
  --tests "com.tkofficial.youfaa.LocalLibraryAndPlayerLogicTest" \
  --tests "com.tkofficial.youfaa.YouFaaDownloadsAndAnimationsTest" \
  --tests "com.example.ExampleUnitTest"
```

**Outcome:** **BUILD SUCCESSFUL — 24 tests run, 24 passed, 0 failed, 0 skipped.**

| Test Suite | Passed | Failed | Skipped | Coverage Focus |
| --- | ---: | ---: | ---: | --- |
| `YouFaaDesignSystemTest` | 3 | 0 | 0 | All 6 Light/Dark palettes, `AppFailure` retry semantics, preference enum round-trips |
| `YouFaaViewModelTest` | 1 | 0 | 0 | DataStore `UserPreferencesRepository` & `MainViewModel` persistence including `backgroundAudioEnabled` and `audioOnlyMode` |
| `YouFaaMappersAndDtoTest` | 7 | 0 | 0 | URL HTTPS/ID validation, Piped & Invidious DTO tolerance/mapping, opaque `nextpage` tokens, `ApiErrorMapper`, discovery parsing |
| `YouFaaNetworkingAndRepoTest` | 8 | 0 | 0 | `RateLimitHandler` cooldowns, coroutine `CancellationException` propagation, `RequestCache` TTL, `PaginationCoordinator`, `ProviderRouter` failover & deterministic error handling, `InstanceHealthChecker` |
| `LocalLibraryAndPlayerLogicTest` | 1 | 0 | 0 | Room-backed `LocalLibraryRepository` behavior (history, >=96% resume clearing, Watch Later, playlists, local subscriptions) |
| `YouFaaDownloadsAndAnimationsTest` | 3 | 0 | 0 | `calculateDownloadProgressFraction` true/indeterminate byte math, `DownloadEligibilityChecker` (live/HLS/videoOnly/insecure-URL blocks + eligible options), `DownloadRepository` streaming, MIME checks, 404 failure, filename sanitization, delete cleanup |
| `ExampleUnitTest` | 1 | 0 | 0 | Baseline JVM sanity check |
| **Total** | **24** | **0** | **0** | **100% Pass** |

---

## 2. Robolectric & Physical-Device Status (Container Constraint)

- Robolectric files on disk:
  - `app/src/test/java/com/tkofficial/youfaa/YouFaaPreferencesAndUiTest.kt`
  - `app/src/test/java/com/example/ExampleRobolectricTest.kt`
- **Offline container constraint:** Robolectric runtime initialization requires downloading Android SDK 36 `android-all` JAR from Maven Central, which fails without outbound internet in this container. Both files compile cleanly with `:app:compileDebugUnitTestKotlin`.
- **Physical device / live network verification required outside container:** Live screen-off background audio with `MediaSessionService` notification, Android 13+ `POST_NOTIFICATIONS` permission sheet, `MediaStore.Downloads` writing, and live probing of `https://api.piped.private.coffee/` & `https://invidious.f5.si` cannot execute inside the offline build container.

---

## 3. Android Lint Results (`:app:lintDebug`)

Command executed:
```bash
./gradlew :app:lintDebug
```

- **Outcome:** **BUILD SUCCESSFUL — 0 errors, 76 warnings**
- **Report Path:** `app/build/reports/lint-results-debug.html`
- **Verified Clean:** Backup XML (`backup_rules.xml`, `data_extraction_rules.xml`) aligned to `youfaa_local_library.db` with 0 `[FullBackupContent]` errors; `POST_NOTIFICATIONS` permission checked via `ContextCompat.checkSelfPermission` + runtime launcher.

---

## 4. APK Build Verification

Command executed:
```bash
./gradlew :app:assembleDebug
```

- **Debug APK Output:** **BUILD SUCCESSFUL**
  - Path: `app/build/outputs/apk/debug/app-debug.apk` (25 MB)
  - Metadata: `applicationId = "com.tkofficial.youfaa"`, `versionCode = 2`, `versionName = "1.6.8"`, `minSdk = 24`, `targetSdk = 36`.
- **Release APK Status:** Signing configuration in `app/build.gradle.kts` (`signingConfigs.release`) requires upload keystore & password secrets (not present in container; configured for CI in `.github/workflows/android.yml`).
