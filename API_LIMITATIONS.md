# API Limitations & Provider Behavior — YouFaa v1.6.8

YouFaa does **not** connect to private Google/YouTube APIs or embed a proprietary backend. All online discovery, streams, channel metadata, playlists, and comments come from third-party public **Piped** and **Invidious** instances over HTTPS.

---

## 1. Third-Party Instance Availability & Rate Limits
- **Dynamic Availability:** Public instances (`https://api.piped.private.coffee/`, `https://invidious.f5.si`, and instances discovered from TeamPiped documentation or `api.invidious.io/instances.json`) are community-operated and may go offline, throttle requests, or return HTML gateway errors (`502`/`503`).
- **Rate-Limit Cooldowns (`HTTP 429`):** When an instance returns `429`, `RateLimitHandler` honors `Retry-After` (or a bounded backoff window) and `ProviderRouter` automatically fails over to another healthy instance without hammering the throttled host.
- **No Unbounded Retries:** Deterministic client errors (such as invalid IDs, content unavailable `404` on a video stream, or unsupported endpoints) fail cleanly without pointless retry loops.

## 2. Provider Feature Differences
- **Channel Tabs:** Support for *Videos*, *Shorts*, *Live*, *Playlists*, and *Community* varies by provider and instance version. YouFaa checks the returned channel tabs and shows only tabs the active provider exposes (or displays clean empty/unsupported messaging).
- **Shorts Discovery:** Shorts are normalized from Piped trending/search/channel short items or Invidious `/channels/{id}/shorts` and short-duration stream markers. Availability depends on what the selected public instance exposes.
- **Live & Upcoming Streams:** Live playback relies on HLS manifest URLs exposed by Piped/Invidious. Live chat, Super Chat, and live stream notifications are intentionally not offered because public unauthenticated APIs do not support authenticated interactive chat.
- **Captions:** Captions are parsed from Piped `/streams/{videoId}` subtitles or fetched via Invidious `/api/v1/captions/{videoId}`. Some instances proxy `.vtt`/`.ttml` caption tracks while others omit them if blocked upstream.

## 3. Ephemeral Stream URLs
- Resolved media stream URLs (`/streams/{videoId}` and `/api/v1/videos/{videoId}`) contain upstream CDN signatures with limited lifetimes. YouFaa intentionally **excludes stream detail responses from long-lived request caching** and re-resolves streams on retry if playback expires.

## 4. Read-Only Unauthenticated Model
- **No YouTube Account Sync:** YouFaa never asks for Google credentials or imitates Google Sign-In.
- **Unauthenticated Feed:** The Home feed merges Trending/Popular responses with local subscription channels (`GET /feed/unauthenticated?channels=...` on Piped, or batched channel streams fallback on Invidious).
- **Read-Only Comments:** Users can view comments and expand replies via opaque continuation tokens, but cannot post comments, vote/like on YouTube, or subscribe remotely.

## 5. Runtime Container Note
- In sandboxed offline build environments (no internet egress), remote public instances cannot be probed live during build time; all HTTP routing, parsing, 429 cooldowns, HTML error detection, download transfer/validation, and failover logic are verified deterministically via unit tests with mock OkHttp `Interceptor`s, and live probing runs automatically on a connected device under **Settings → API Settings & Diagnostics**.

## 6. Download Eligibility & Stream Constraints
- YouFaa only permits downloading when the active provider exposes a direct, unencrypted-container HTTPS progressive video stream or direct HTTPS audio stream on a non-live item.
- Live streams, HLS-only (`.m3u8`), DASH-only (`.mpd`), `videoOnly`-only feeds without a muxed stream, and invalid/non-HTTPS URLs are cleanly marked **Download unavailable for this source** with the explicit reason.
- YouFaa never embeds DRM decryption, HTML scraping, or external extraction tools.

