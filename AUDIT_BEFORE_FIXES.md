# Pre-Upgrade Audit Report — `AUDIT_BEFORE_FIXES.md`

- **Audit Date:** 2026-12-13
- **Audited Project:** `YouFaa` (`com.tkofficial.youfaa`, `versionName = "1.6.8"`, `versionCode = 2`)
- **Language Verification:** 100% Kotlin (`0` `.java` files in `app/src`)

---

## 1. Baseline Build, Lint & Test Observations (Before Fixes)
- **Unit Tests (`:app:testDebugUnitTest` pure-JVM suites):** `21/21` passed across `YouFaaDesignSystemTest` (3), `YouFaaViewModelTest` (1), `YouFaaMappersAndDtoTest` (7), `YouFaaNetworkingAndRepoTest` (8), `LocalLibraryAndPlayerLogicTest` (1), and `ExampleUnitTest` (1).
- **Robolectric Tests:** `YouFaaPreferencesAndUiTest` and `ExampleRobolectricTest` compile cleanly, but runtime execution in the offline container fails at `MavenArtifactFetcher` attempting to fetch Android SDK 36 `android-all` artifacts.
- **Android Lint (`:app:lintDebug`):** `0` errors, `71` warnings (non-blocking).
- **Debug APK (`:app:assembleDebug`):** Succeeds (`app/build/outputs/apk/debug/app-debug.apk`).
- **Release APK:** Signing requires external keystore credentials (`KEYSTORE_PATH` / `STORE_PASSWORD` / `KEY_PASSWORD`) not present in the container.

---

## 2. Feature & Architecture Inventory

| Feature / Area | Pre-Fix Status | Evidence / Findings |
| --- | --- | --- |
| **App Identity & Strings** | Working | `YouFaa`, `com.tkofficial.youfaa`, `1.6.8`, `versionCode 2`, Mr TK / TK OFFICIAL, EN + BN strings present |
| **6 Fixed Soft UI Themes** | Working | `Obsidian Red` (default), `Lavender Dream`, `Mint Aura`, `Ocean Breeze`, `Sunset Coral`, `Champagne Gold`, each with Light/Dark/System tokens in `YouFaaColors.kt` |
| **Soft UI / 3D Navigation** | Working | 5 top-level destinations (`Home`, `Shorts`, `Explore`, `Library`, `You`) in floating `YouFaaNavigationBar` / `YouFaaNavigationRail` (`YouFaaNavigationBar.kt`) |
| **Piped (13) & Invidious (19) API Clients** | Working | `PipedApiService`, `InvidiousApiService`, `ProviderRouter`, `RateLimitHandler`, `RequestCache`, `PaginationCoordinator`, `InstanceDiscoveryRepository`, `InstanceHealthChecker` implemented |
| **4 Reference Loading Animations** | **Missing** | `StateComponents.kt` and `OverlayComponents.kt` use only rectangular shimmer skeletons and stock M3 `CircularProgressIndicator`/`LinearProgressIndicator`. None of Morphing Blob, Pulsing Ripple, Rotating Scalloped/Starburst, or Liquid Wave Fill exist yet |
| **Main Player & PiP** | Partially Working | `YouFaaPlayerController` supports HLS/DASH/`MergingMediaSource`, quality/audio/caption/speed, queue, resume progress, and PiP (`MainActivity`) |
| **Background Audio & Audio-Only Mode** | **Partially Working / Missing Controls** | `PlaybackService` (`MediaSessionService`) exists with `USAGE_MEDIA` & noisy audio handling, **but**: (1) no `backgroundAudioEnabled` or `audioOnlyMode` DataStore settings/UI toggles; (2) leaving app without PiP does not respect a Background Audio off state; (3) `PlaybackService` lacks session activity `PendingIntent` and explicit teardown on `dismissPlayer()`; (4) `POST_NOTIFICATIONS` & `WAKE_LOCK` (`C.WAKE_MODE_NETWORK`) missing from manifest |
| **Rights-Aware Video Download** | **Missing** | No Room `DownloadEntity`/`DownloadDao`, no transfer engine, no player download button, no Library Downloads tab, no SAF/MediaStore destination handling |
| **Auto Backup Rule Bug** | **Broken** | `YouFaaDatabase.kt:34` creates `"youfaa_local_library.db"`, whereas `backup_rules.xml` & `data_extraction_rules.xml` reference `"youfaa.db"` — mismatch would skip Room backup |
| **Accessibility & Localization** | Working (Baseline) | EN & BN resources complete, 48dp targets & semantic descriptions present; new loading/download/audio controls must preserve full EN/BN parity & accessibility |
| **Offline Live Probing** | Not testable in container | No outbound internet in sandboxed container; logic verified via OkHttp mock `Interceptor` tests |

---

## 3. Concrete Upgrade Plan
1. Fix `backup_rules.xml` & `data_extraction_rules.xml` database path (`youfaa_local_library.db`).
2. Implement all 4 reference loading animations natively in Compose Canvas (`core/ui/components/LoadingAnimations.kt`), lifecycle-paused when offscreen/backgrounded and honoring `Reduce Motion`, and wire each into its exact semantic place:
   - **Morphing Blob:** Initial app/Home/Explore/Library/Shorts loading headers.
   - **Pulsing Ripple:** API health checks, network wait, instance probing, and retry states.
   - **Rotating Scalloped/Starburst:** Pagination (`Load More`) & player/stream metadata preparation.
   - **Liquid Wave Fill:** Determinate real byte download progress (`bytesTransferred / totalBytes`) and indeterminate wave without fake % when total size is unknown.
3. Upgrade `PlaybackService` + `YouFaaPlayerController` + `UserPreferences`:
   - Add `POST_NOTIFICATIONS` (with runtime request on Android 13+) and `WAKE_LOCK` (`setWakeMode(C.WAKE_MODE_NETWORK)`).
   - Add `backgroundAudioEnabled` and `audioOnlyMode` preferences + toggles in Settings, API/Playback Settings, and Video Player overlay.
   - Pause active playback on background (`ON_STOP` when not in PiP) if Background Audio is OFF; continue cleanly via `MediaSessionService` notification with `PendingIntent` back to `MainActivity` when Background Audio is ON; stop service cleanly when player is dismissed.
4. Implement honest, rights-aware Downloads (`core/download/` + `DownloadEntity`/`DownloadDao` Room v2 migration):
   - Show Download action in `VideoPlayerOverlay`; inspect real stream eligibility (`!isLive` + direct downloadable HTTPS muxed/audio stream returned by provider). Display clear explanation sheet when unavailable (live streams, DRM/restricted, or no direct file stream).
   - Require confirmation & terms acknowledgment; download via OkHttp streaming to MediaStore `Downloads/YouFaa` (API 29+) or app-external `Downloads/YouFaa` (API 24–28), with optional SAF export, low-storage & content-type validation, pause/cancel/retry, partial file cleanup, and delete (removes file + Room record).
   - Add **Downloads** tab in `LibraryScreen` displaying live **Liquid Wave Fill** progress.
5. Expand unit tests (4 animations math/progress calculation, Room v2 migration + `DownloadDao`/`DownloadRepository` storage/eligibility/cleanup, DataStore `backgroundAudioEnabled`/`audioOnlyMode`), run all JVM tests + `lintDebug` + `assembleDebug`, and update all final documentation.
