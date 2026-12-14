# API Key, Token & Secret Security Audit Report (`API_KEY_AUDIT.md`)

- **App Name:** YouFaa (`com.tkofficial.youfaa`, `versionName = "1.6.8"`, `versionCode = 2`)
- **Audit Scope:** Full repository static scan across `app/src/`, `app/build.gradle.kts`, `build.gradle.kts`, `settings.gradle.kts`, `.env.example`, `.gitignore`, `metadata.json`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`.
- **Audit Date:** 2026-12-13 / 2026-12-14

---

## 1. Repository Secret Scan Evidence

Grep scan executed across source and configuration directories (excluding Gradle build artifacts):
- Pattern scanned: `API_KEY`, `apiKey`, `api_key`, `SECRET`, `secret`, `TOKEN`, `token`, `Bearer`, `Authorization`, `X-API-Key`, `AIza`, `sk-`, `http://`
- **Hardcoded secrets found in Kotlin source / Gradle / XML:** **0**
- **`.env` file committed in repository:** **None** (only `.env.example` exists, containing a commented placeholder `# GEMINI_API_KEY=MY_GEMINI_API_KEY` from the base Android template; `YouFaa` does **not** use Gemini or Google APIs).
- **`.gitignore` verification:** `.env` and `local.properties` are both explicitly listed in `/.gitignore` (lines 16–17).

---

## 2. API Key & Token Matrix

| Service / API | Key Needed? | Key Source | Hardcoded? | Stored Securely? | Notes |
| --- | --- | --- | --- | --- | --- |
| **Piped Public API** (`https://api.piped.private.coffee/`, TeamPiped public instances) | No | None | No | N/A | Public community instances require no API key or user token for unauthenticated endpoints. |
| **Invidious Public API** (`https://invidious.f5.si`, `api.invidious.io` public instances) | No | None | No | N/A | Public endpoints (`/api/v1/trending`, `/popular`, `/videos`, `/search`, `/channels`, `/playlists`, `/comments`, `/captions`, `/hashtag`, `/resolveurl`, `/mixes`) do not require an API key unless a host operator disables or gates an endpoint (`403` / `401`). |
| **Optional Custom / Self-Hosted Private Instance Auth** (`X-API-Key` / `Bearer` token when a user points YouFaa at their own gated instance) | Optional (Disabled/Empty by default) | Runtime user-provided input in app (or empty) | No | Held in memory + optional non-backed-up app storage (`youfaa_private_auth_prefs`, excluded from Auto Backup XML) | Attached **only** to the exact normalized HTTPS host configured by the user; **never** sent to public Piped/Invidious servers or instance discovery URLs. |
| **YouTube Data API v3 / Google OAuth** | Not Used | N/A | No | N/A | App does not integrate Google Sign-In or official YouTube Data API v3; zero `AIza...` keys or OAuth client secrets exist. |
| **Gemini / AI API** | Not Used | `.env.example` template comment only | No | N/A | App uses no LLM or generative AI endpoints; `BuildConfig` does not inject any active API secret. |

---

## 3. APK Decompilation, Man-in-the-Middle & Transport Security Analysis

1. **No Embedded Secrets to Extract via APK Decompilation:**
   - Because YouFaa operates on public Piped and Invidious APIs without proprietary API keys, `dex`/string decompilation (`jadx`, `apktool`) reveals **no private developer API keys, OAuth secrets, or backend credentials**.
   - **Limitation / Honest Assessment:** If a user later manually enters an optional token for a private self-hosted instance, that token is stored strictly on-device without Android Cloud Auto Backup (`backup_rules.xml` & `data_extraction_rules.xml` include only `youfaa_local_library.db` and `datastore/`). Like all client-side apps without a developer-operated BFF proxy, any token sent by the mobile client over HTTPS is controlled by the device owner, not embedded in the APK.
2. **Cleartext Traffic Prevention:**
   - `app/src/main/AndroidManifest.xml` explicitly enforces `android:usesCleartextTraffic="false"`.
   - `UrlValidator.normalizeHttpsBaseUrl(...)` rejects `http://`, `localhost`, `127.0.0.1`, `10.0.2.2`, credentials in URLs (`username`/`password`), non-HTTPS schemes, and traversal characters (`..`, whitespace).
   - `YouFaaHttpClient.getString(...)` enforces `if (!url.isHttps) return Failure(InvalidRequest)`.
3. **Logging & Error Hygiene:**
   - OkHttp HTTP logging interceptor is **disabled** (`libs.logging.interceptor` commented out in `app/build.gradle.kts`) so URLs, headers, and custom auth headers are never dumped to Android Logcat.
   - `AppError` & `AppFailure` expose sanitized user-safe diagnostics without dumping full server traces or headers to UI screens.
4. **Signing & Secrets Gradle Plugin:**
   - `app/build.gradle.kts` loads signing keys strictly from environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) for release builds and uses standard `debug.keystore` only for local debug builds.
