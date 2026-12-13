# YouFaa — Native Android Video Discovery & Playback Client

**YouFaa** (`com.tkofficial.youfaa`, version `1.6.8`, `versionCode 2`) is an independent, 100% Kotlin + Jetpack Compose API-powered discovery and playback client for publicly available video content via **Piped** and **Invidious**, built by **Mr TK** (**TK OFFICIAL**).

- **Developer:** Mr TK
- **Brand:** TK OFFICIAL
- **Support Email:** `tkofficial68@gmail.com`
- **Telegram Support:** `https://t.me/tkParsonalChatBot`
- **Minimum / Target SDK:** Min SDK `24` (Android 7.0) · Target / Compile SDK `36`

> YouFaa is not a video hosting service and does not own YouTube content. It connects directly over HTTPS to public Piped and Invidious instances and keeps all watch history, Watch Later, local playlists, local subscriptions, and preferences strictly on-device.

---

## Key Capabilities

- **Dual-Provider API Engine:** Connects to **Piped** (13 endpoints) and **Invidious** (19 `/api/v1/` endpoints) with normalized domain models, opaque `nextpage` / `continuation` cursor preservation, TTL memory caching, and bounded failover.
- **Runtime Instance Discovery & Diagnostics:** Refreshes instance candidates from the TeamPiped public instances list and `api.invidious.io/instances.json`, probes live health/latency, and enforces per-instance rate-limit cooldowns.
- **Media3 ExoPlayer, Background Audio, Audio-Only Mode & PiP:** Adaptive HLS, DASH, progressive streams, `MergingMediaSource`, caption tracks, quality/audio/speed pickers, up-next queue, persistent mini-player bar, toggleable `MediaSessionService` background audio (`WAKE_LOCK` + Android 13+ notification control), **Audio-Only Mode**, and Picture-in-Picture (PiP).
- **Soft UI / Neumorphism & 4 Reference Loaders:** Six curated themes (*Obsidian Red*, *Lavender Dream*, *Mint Aura*, *Ocean Breeze*, *Sunset Coral*, *Champagne Gold*) with Light/Dark support, centralized `MotionTokens`, Reduced Motion support, and 4 context-matched Compose `Canvas` animations (`MorphingBlobLoader`, `PulsingRippleLoader`, `ScallopedStarburstLoader`, `LiquidWaveFillLoader`).
- **Rights-Aware Direct Downloads:** Inspects real progressive/audio stream eligibility without bypassing DRM/live/adaptive constraints, streams via OkHttp with Pause/Resume (`Range`), Cancel, Retry, `MediaStore.Downloads` saving, SAF export, and **Library → Downloads** management.
- **Bilingual Support:** Runtime **English** and **Bengali (`bn`)** localization across screens, states, diagnostics, downloads, and accessibility labels.
- **Local-Only Library (Room v2):** On-device Watch History, playback resume progress (auto-cleared near completion), Watch Later, Local Playlists (create, rename, delete, reorder), Local Subscriptions (never synced to YouTube), Search History, and Downloads.

---

## Local Build & Verification

### Prerequisites
- JDK 21 (Temurin or equivalent)
- Android SDK 36 (`ANDROID_SDK_ROOT` configured; do **not** create `local.properties` in CI containers)

### Build & Test Commands
```bash
# Run the 7 pure-JVM unit test suites
./gradlew :app:testDebugUnitTest \
  --tests "com.tkofficial.youfaa.YouFaaDesignSystemTest" \
  --tests "com.tkofficial.youfaa.YouFaaViewModelTest" \
  --tests "com.tkofficial.youfaa.YouFaaMappersAndDtoTest" \
  --tests "com.tkofficial.youfaa.YouFaaNetworkingAndRepoTest" \
  --tests "com.tkofficial.youfaa.LocalLibraryAndPlayerLogicTest" \
  --tests "com.tkofficial.youfaa.YouFaaDownloadsAndAnimationsTest" \
  --tests "com.example.ExampleUnitTest"

# Run Android Lint (Debug)
./gradlew :app:lintDebug

# Build installable Debug APK
./gradlew :app:assembleDebug
```
The Debug APK is output to:
`app/build/outputs/apk/debug/app-debug.apk`

---

## GitHub Actions Automatic APK Build (`.github/workflows/android.yml`)

Every push or pull request to `main` / `master` (or manual **Run workflow** dispatch) automatically:
1. Sets up JDK 21 and Gradle caching.
2. Generates a temporary `debug.keystore` on clean runners if one does not exist (matching `debugConfig`).
3. Runs all 7 pure-JVM unit test suites (`testDebugUnitTest`).
4. Runs `./gradlew :app:lintDebug`.
5. Builds and uploads **`youfaa-v1.6.8-debug-apk`** (`app-debug.apk`) + **`youfaa-test-and-lint-reports`** under **Actions → Workflow Run → Artifacts**.
6. Optionally builds and uploads a signed Release APK (**`youfaa-v1.6.8-release-apk`**) when these Repository Secrets are configured in **GitHub Settings → Secrets and variables → Actions**:
   - `KEYSTORE_BASE64`: Base64-encoded `.jks` keystore file containing key alias `upload`
   - `STORE_PASSWORD`: Keystore password
   - `KEY_PASSWORD`: Upload key password

---

## Project Documentation Index

- `ARCHITECTURE.md` — MVVM layers, packages, API failover, player pipeline, Room & DataStore
- `API_LIMITATIONS.md` — Piped & Invidious runtime constraints, rate limits, Shorts & tabs caveats
- `FEATURES_STATUS.md` — Verified status of implemented, local-only, provider-dependent, and excluded features
- `PERMISSIONS.md` — Android manifest permissions and zero-tracking policy
- `TEST_REPORT.md` — Unit test, Lint, and Debug APK verification report
- `RELEASE_NOTES.md` — Version `1.6.8` (`versionCode 2`) changelog
