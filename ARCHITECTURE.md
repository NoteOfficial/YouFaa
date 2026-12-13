# Software Architecture — YouFaa v1.6.8

YouFaa follows a clean, modular **MVVM + AppContainer** architecture written in 100% Kotlin using Jetpack Compose, Material 3, Coroutines/Flow, Room, DataStore, OkHttp, Kotlinx Serialization, Coil, and AndroidX Media3.

---

## 1. Dependency & App Entry Layer
- **`YouFaaApplication` / `AppContainer` (`com.tkofficial.youfaa`):** Initializes `YouFaaDatabase`, `UserPreferencesRepository`, `LocalLibraryRepository`, `YouFaaHttpClient`, `InstanceDiscoveryRepository`, `InstanceHealthChecker`, `ProviderRouter`, `UnifiedVideoRepository`, and `YouFaaPlayerController`. No heavy DI framework boilerplate.
- **`MainActivity` (`com.example` manifest entry forwarding to `YouFaaApp`):** Enables edge-to-edge system bars, applies runtime English/Bengali locale configuration without intermediate flicker, and triggers Android 8.0+ Picture-in-Picture (`onUserLeaveHint`).

---

## 2. Core Modules (`com.tkofficial.youfaa.core`)

### Design System (`core.designsystem`)
- **6 Curated Soft UI Themes:** `SOFT_CLOUD`, `SLATE_PULSE`, `MIDNIGHT_OLED`, `WARM_MIST`, `EMERALD_MINT`, and `CRIMSON_INK`—each providing full `Light` and `Dark` `YouFaaThemeTokens` (`surfaceBase`, `surfaceRaised`, `surfaceInset`, `shadowLight`, `shadowDark`, `accentPrimary`, `statusHealthy`, `statusWarning`, `statusError`, etc.) mapped into Material 3 `ColorScheme`.
- **Motion Engine (`MotionTokens`):** Centralized spring/tween specs (`pressSpring`, `sheetEnterSpec`, `navItemSpring`, `contentFadeTween`) plus `reducedMotion` scaling across screens, dialogs, tabs, and player controls.
- **Modifiers (`SoftUiModifiers`):** Custom `softRaised`, `softInset`, and animated press-scale modifiers that degrade cleanly when `reducedMotion` is enabled.

### Network & Multi-Provider Engine (`core.network`)
- **`UrlValidator`:** Strips unsafe schemes (`http://`, `javascript:`, localhost/loopback), normalizes HTTPS base URLs, validates video/channel/playlist IDs against path traversal, and builds safe share/external URLs.
- **`YouFaaHttpClient`:** Configured OkHttp client with strict timeouts, HTTPS enforcement, `kotlinx.serialization` tolerant JSON parser (`ignoreUnknownKeys = true`), HTML gateway error page detection, and coroutine `CancellationException` rethrow protection.
- **`PipedApiService` (13 endpoints) & `InvidiousApiService` (19 `/api/v1/` endpoints):** Typed service wrappers with normalized DTOs (`ResponseMappers`).
- **`RateLimitHandler` & `InstanceHealthChecker`:** Tracks `HTTP 429` cooldown windows per instance and runs live `/trending` / `/api/v1/stats` latency & status probes.
- **`ProviderRouter` & `UnifiedVideoRepository`:** Routes requests according to `ProviderPreference` (`PIPED_FIRST`, `INVIDIOUS_FIRST`, `PIPED_ONLY`, `INVIDIOUS_ONLY`), checks `NetworkStatusMonitor`, fails over on transient/server/rate-limit errors while passing deterministic content errors cleanly, pins pagination cursors to their originating instance, and caches non-stream feeds in bounded TTL `RequestCache`.
- **`PaginationCoordinator`:** Preserves opaque `nextpage` / `continuation` tokens verbatim, guards against duplicate concurrent next-page fetches, and deduplicates merged items by stable ID.

### Local Storage (`core.database` & `core.preferences`)
- **`YouFaaDatabase` (Room):** Entities and DAOs for Watch History + Watch Progress, Watch Later, Local Playlists + ordered playlist items, Local Subscriptions, and Search History.
- **`UserPreferencesRepository` (DataStore):** Persists theme choice, dark mode, dynamic Soft UI surface tuning, region, language (`SYSTEM`/`EN`/`BN`), quality cap, autoplay, reduced motion, provider preference, and active/discovered Piped & Invidious instances.

---

## 3. Media3 Playback (`com.tkofficial.youfaa.player`)
- **`YouFaaPlayerController`:** Resolves streams via `UnifiedVideoRepository`, selects best playback mode (HLS -> DASH -> `MergingMediaSource(videoOnly + audioOnly)` -> progressive MP4 fallback), attaches `.vtt` subtitle tracks, manages up-next queue (`previous`/`next`), persists playback progress to `LocalLibraryRepository`, and exposes unified `PlayerUiState`.
- **`PlaybackService`:** AndroidX Media3 `MediaSessionService` providing background media playback and system media controls.

---

## 4. Navigation & Feature Screens
- **Adaptive Shell (`YouFaaApp` + `navigation/`):** Uses `@Serializable` `YouFaaRoute` type-safe routes with 5 primary destinations (*Home*, *Shorts*, *Explore*, *Library*, *You*), switching between a floating Soft UI bottom bar on compact phones and a `NavigationRail` on medium/expanded screens.
- **Secondary Screens:** `SearchScreen`, `ChannelScreen`, `PublicPlaylistScreen`, `LocalPlaylistDetailScreen`, `WatchLaterScreen`, `WatchHistoryScreen`, `LocalSubscriptionsScreen`, `SettingsScreen`, `ApiSettingsScreen`, plus expandable `VideoPlayerOverlay`, `MiniPlayerBar`, and `CommentsSheet`.
