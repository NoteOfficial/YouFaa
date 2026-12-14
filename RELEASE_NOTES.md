# Release Notes — YouFaa v1.6.8 (versionCode 2)

**Release Identifier:** `com.tkofficial.youfaa` · Version `1.6.8` (`2`)  
**Developer / Brand:** Mr TK / **TK OFFICIAL**  
**Support:** `tkofficial68@gmail.com` · `https://t.me/tkParsonalChatBot`

---

## Highlights & Final Audit Fixes in v1.6.8

### Live-Verified Multi-Provider Discovery & Smart Failover
- Full **Piped** and **Invidious** integration over strict HTTPS (`usesCleartextTraffic="false"`), verified live against public instances (`api.piped.private.coffee`, `invidious.f5.si`, `inv.nadeko.net`, `yt.chocolatemoo53.com`).
- Fixed Invidious `/api/v1/channels/{id}/latest` (`{"videos":[...]}`) and `/api/v1/hashtag/{tag}` (`{"results":[...]}`) schema parsing, plus Piped boolean `false` tolerance on `hls`/`dash`/`nextpage` via `FlexibleNullableStringSerializer`.
- Fixed Piped `ChannelTabType.PLAYLISTS` channel tab mapping so creator playlists load properly instead of being dropped.
- Upgraded `ApiErrorMapper` and `ProviderRouter` (up to 6 attempts) to handle `401 AuthRequired`, `403 Endpoint disabled`, non-stream `403 Forbidden`, and Invidious `400 TCPSocket Connection reset` errors cleanly with automatic failover.
- Added optional host-scoped custom auth headers (`Authorization` / `X-API-Key`) in `YouFaaHttpClient` for private self-hosted instances.

### Media3 Playback, Quality Presets, Background Audio & PiP
- Added persistent **Preferred Video Quality** (`Auto`, `1080p`, `720p`, `480p`, `360p`) in `UserPreferences` + `ApiSettingsScreen` integrated cleanly with **Data Saver** clamping in `YouFaaPlayerController`.
- Adaptive HLS, DASH, `MergingMediaSource` (video + audio), progressive MP4 playback (verified HTTP 206 range CDN streaming), **Audio-Only Mode**, `PlaybackService` (`MediaSessionService`) background audio notification controls, and Android 8.0+ PiP.
- Updated `ShortsViewModel` and Invidious item mapping to detect `"type": "shortVideo"` items from `/api/v1/popular` as well as channel shorts and trending feeds.

### Rights-Aware Downloads & Real-Time Speed Tracking
- Live transfer speed calculation (`downloadSpeedsBytesPerSec`) displayed alongside formatted byte progress in **Library → Downloads** and the Player overlay, plus `LiquidWaveFillLoader` and full Pause/Resume (`Range`), Cancel, Retry, SAF Export, and Delete cleanup.
- Strict eligibility guard refusing live, HLS/DASH-only, `videoOnly`-only, and non-HTTPS sources with explicit explanations.

### Soft UI, Localization & Quality Verification
- 6 Soft UI Light/Dark themes, 4 lifecycle-aware Compose Canvas semantic loaders, full **English** & **Bengali (`bn`)** UI localization, and local-only Room v2 storage (`MIGRATION_1_2`).
- Validated **Custom HTTPS Instance URL** editor in **API & Playback Settings** alongside live instance latency diagnostics and cache clearing.
- Final verification: **31 / 31 pure-JVM unit tests passed**, **0 Lint errors** (`:app:lintDebug`), **0 `.java` files** (100% Kotlin), and verified **Debug APK** (`app/build/outputs/apk/debug/app-debug.apk`, 25 MB).
