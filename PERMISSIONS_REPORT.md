# Permissions & Privacy Audit Report — YouFaa v1.6.8

- **Package / Application ID:** `com.tkofficial.youfaa`
- **Target / Min SDK:** `36` / `24`
- **Network Transport Rule:** `android:usesCleartextTraffic="false"` (strict HTTPS-only)

---

## 1. Declared Manifest Permissions (`app/src/main/AndroidManifest.xml`)

| Permission | Classification | Justification & Scope | Code Verification |
| --- | --- | --- | --- |
| `android.permission.INTERNET` | Install-time (Normal) | Connects over HTTPS to public Piped and Invidious APIs, loads video/audio streams, captions, thumbnails, and refreshes public instance lists. | Enforced HTTPS via `UrlValidator` & `YouFaaHttpClient`. |
| `android.permission.ACCESS_NETWORK_STATE` | Install-time (Normal) | Enables `NetworkStatusMonitor` (`ConnectivityManager`) to detect offline state prior to API calls and surface an instant offline UI state without futile retries. | `YouFaaNetworking.kt` (`ConnectivityNetworkStatusMonitor`). |
| `android.permission.FOREGROUND_SERVICE` | Install-time (Normal) | Permits Media3 `PlaybackService` (`MediaSessionService`) to keep background audio/media session playback active cleanly. | `PlaybackService.kt` (`foregroundServiceType="mediaPlayback"`). |
| `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Install-time (Normal, API 34+) | Mandatory Android 14+ foreground service type declaration for `mediaPlayback` services. | `AndroidManifest.xml` service declaration verified. |
| `android.permission.POST_NOTIFICATIONS` | Runtime (Android 13+ / API 33+) | Requested cleanly at runtime via `ActivityResultContracts.RequestPermission` only when background audio playback is active so system media controls appear in the notification shade. Denied state degrades gracefully with a Soft UI toast and zero crash. | `YouFaaApp.kt` (`ContextCompat.checkSelfPermission` + `RequestPermission()`). |
| `android.permission.WAKE_LOCK` | Install-time (Normal) | Allows ExoPlayer (`C.WAKE_MODE_NETWORK`) to keep background audio streaming stable when the display is off. | `YouFaaExoPlayerStore.kt`. |

---

## 2. Sensitive / Prohibited Permissions Explicitly Absent

- **Zero Broad Storage Permissions:** Does **not** declare `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, or `READ_MEDIA_VIDEO`.
  - Direct file downloads save via Android `MediaStore.Downloads` (`Downloads/YouFaa` on API 29+), app-scoped external storage (`getExternalFilesDir` on API 24–28), and optional user-selected export via Storage Access Framework (`ActivityResultContracts.CreateDocument`).
- **Zero Identity / Tracking / Sensor Permissions:** No Camera, Microphone (`RECORD_AUDIO`), Location (`ACCESS_FINE_LOCATION`/`ACCESS_COARSE_LOCATION`), Contacts, Phone State, Calendar, Nearby Devices/Bluetooth, or `AD_ID`.
- **Zero Cleartext HTTP:** All non-HTTPS URLs are rejected by `UrlValidator` and `AndroidManifest.xml` (`usesCleartextTraffic="false"`).
- **Backup & Data Extraction Scope:** `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml` strictly back up only local `youfaa_local_library.db` and `datastore/` preferences while excluding transient staging `.part` downloads and HTTP caches.
