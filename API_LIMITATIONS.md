# API Limitations & Provider Behavior — YouFaa v1.6.8

YouFaa does **not** connect to private Google/YouTube APIs or embed a proprietary backend. All online discovery, streams, channel metadata, playlists, and comments come from third-party public **Piped** and **Invidious** instances over HTTPS.

---

## 1. Live-Observed Instance Availability & Upstream Errors
During live probing on **2026-12-14**, real-world third-party limitations were observed and handled in code:
- **Offline / Retired Public Hosts:** Several historically popular Piped instances (`pipedapi.kavin.rocks` SSL HTTP 525, `pipedapi.adminforge.de` HTTP 410 Gone, `pipedapi.leptons.xyz` HTTP 502, `api.piped.yt` DNS NXDOMAIN) are currently unavailable. `InstanceHealthChecker` marks them `UNREACHABLE`, and `ProviderRouter` (up to 6 attempts) automatically routes around them to healthy instances such as `https://api.piped.private.coffee` and `https://invidious.f5.si`.
- **Disabled / Restricted Endpoints per Instance:** `inv.nadeko.net` returns `HTTP 403 {"error":"Endpoint disabled"}` on `/api/v1/trending`, while `yt.chocolatemoo53.com` returns `HTTP 403 Forbidden` on `/api/v1/videos/{id}`. `ApiErrorMapper` classifies these accurately (`UnsupportedEndpoint` / `ProviderUnavailable` / `RestrictedContent`) and triggers automatic failover when enabled.
- **Transient Upstream Socket Errors & Timeouts:** `invidious.f5.si` returned occasional `HTTP 400 TCPSocket Connection reset by peer` on search and timed out (>10s) on `/api/v1/videos/{id}` and `/api/v1/captions/{id}` during the probe window, plus `HTTP 500 Missing hash key: "browseEndpoint"` on `/api/v1/mixes/{id}`. `ProviderRouter` transparently fails over to Piped `/streams/{id}` and `/trending` when enabled.
- **Anti-Bot Checks on Legacy/Restricted Videos:** Piped `api.piped.private.coffee` returned `HTTP 500 SignInConfirmNotBotException` for legacy test video `jNQXAC9IVRw`, while `dQw4w9WgXcQ` succeeded (`200 OK`, CDN `HTTP 206` verified). YouFaa surfaces an explicit retryable/unavailable state rather than attempting any unauthorized circumvention.
- **Rate-Limit Cooldowns (`HTTP 429`):** `RateLimitHandler` honors `Retry-After` (or a bounded backoff window) and `ProviderRouter` automatically fails over to another healthy instance.

---

## 2. Provider Feature Differences
- **Channel Tabs:** Support for *Videos*, *Latest*, *Shorts*, *Live*, *Playlists*, and *Community* varies by provider and instance version. YouFaa now parses both Piped `/channels/tabs` playlist objects (`ChannelTabType.PLAYLISTS`) and Invidious wrapped objects (`{"videos":[...]}`, `{"results":[...]}`).
- **Shorts Discovery:** Shorts are normalized from Piped trending/search/channel short items as well as Invidious `/channels/{id}/shorts` and `/api/v1/popular` (`"type": "shortVideo"`). Availability remains bounded by what public instances expose.
- **Live & Upcoming Streams:** Live playback relies on HLS manifest URLs exposed by Piped/Invidious. Live chat, Super Chat, and live stream notifications are intentionally excluded because public unauthenticated APIs do not support interactive YouTube chat.
- **Captions:** Captions are parsed from Piped `/streams/{videoId}` subtitles or fetched via Invidious `/api/v1/captions/{videoId}` (with cross-provider fallback).

---

## 3. Ephemeral Stream URLs & Read-Only Model
- **Stream Caching Policy:** Resolved stream detail responses (`/streams/{videoId}` and `/api/v1/videos/{videoId}`) contain signed CDN URLs that expire and are intentionally excluded from TTL caching.
- **Read-Only Unauthenticated Design:** YouFaa never asks for Google/YouTube login credentials, never posts comments/likes remotely, and keeps Watch History, Watch Later, Subscriptions, Playlists, and Downloads strictly local to the device. (Optional HTTP auth headers in `YouFaaHttpClient` apply only when a user configures a private self-hosted instance.)

---

## 4. Download Eligibility & Stream Constraints
- YouFaa only permits downloading when the active provider exposes a direct, unencrypted-container HTTPS progressive video stream or direct HTTPS audio stream on a non-live item.
- Live streams, HLS-only (`.m3u8`), DASH-only (`.mpd`), `videoOnly`-only feeds without a muxed stream, and invalid/non-HTTPS URLs are cleanly marked **Download unavailable for this source** with the explicit reason.
- YouFaa never embeds DRM decryption, HTML scraping, or external extraction tools.
