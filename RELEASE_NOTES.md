# Release Notes — YouFaa v1.6.8 (versionCode 2)

**Release Identifier:** `com.tkofficial.youfaa` · Version `1.6.8` (`2`)  
**Developer / Brand:** Mr TK / **TK OFFICIAL**

---

## Highlights in v1.6.8

### Multi-Provider Discovery & Failover
- Full support for **Piped** (13 endpoints) and **Invidious** (19 `/api/v1/` endpoints) with normalized video, short, channel, playlist, mix, caption, and comment models.
- Runtime instance discovery from TeamPiped public instances markdown and `api.invidious.io/instances.json`, live latency/health probing, and automatic `429` cooldown + failover routing.
- Opaque `nextpage` / `continuation` cursor preservation with duplicate-request protection and stable-ID deduplication.

### Media3 Playback, Background Audio, Audio-Only Mode & PiP
- Adaptive playback supporting HLS, DASH, `MergingMediaSource` (video + audio streams), and progressive MP4 fallbacks.
- Full player overlay and compact `MiniPlayerBar` with quality, audio track, caption, playback speed, 10s seek, up-next queue, toggleable **Background Audio** (`MediaSessionService` with `PendingIntent` notification return, `WAKE_LOCK`, and Android 13+ `POST_NOTIFICATIONS` prompt), **Audio-Only Mode** (disables video decoding/prefers direct audio tracks with Soft UI artwork display), and Android 8.0+ PiP.

### Soft UI / Neumorphism, 4 Semantic Loaders & Bilingual Experience
- Six Soft UI themes (*Obsidian Red*, *Lavender Dream*, *Mint Aura*, *Ocean Breeze*, *Sunset Coral*, *Champagne Gold*) in Light & Dark modes, centralized `MotionTokens`, and Reduced Motion support.
- Four custom Compose `Canvas` loading animations (`MorphingBlobLoader`, `PulsingRippleLoader`, `ScallopedStarburstLoader`, `LiquidWaveFillLoader`) wired exclusively to their semantic contexts with lifecycle pause and Reduced Motion support.
- Full **English** and **Bengali (`bn`)** localization across player labels, download statuses, Explore section headers, diagnostics badges, error recovery actions, and accessibility descriptions.

### Local-Only Room v2 Library & Rights-Aware Downloads
- On-device Watch History, playback resume offset (auto-cleared near completion), Watch Later, Local Playlists (create, rename, delete, reorder), Local Subscriptions, Search History, and **Downloads** (`Room v2` `MIGRATION_1_2`).
- Rights-aware direct-stream downloads using OkHttp (`Range` pause/resume, MIME & storage validation, `MediaStore.Downloads` API 29+ / app Downloads API 24–28, optional SAF export, real byte progress wave, full file + DB deletion cleanup).

### Quality, Security & CI/CD Hardening
- Added coroutine `CancellationException` propagation protection in HTTP JSON decoding.
- Fixed Android Auto Backup (`backup_rules.xml` & `data_extraction_rules.xml`) so only local `youfaa_local_library.db` and `datastore/` are backed up with zero Lint errors (`:app:lintDebug` passes with 0 errors).
- Added ProGuard/R8 keep rules for Kotlinx Serialization DTOs, `@Serializable` navigation routes, Room, and Media3.
- Added automated GitHub Actions CI & APK build workflow (`.github/workflows/android.yml`) running all 7 pure-JVM test suites (24/24 tests), `:app:lintDebug`, and `:app:assembleDebug`.
