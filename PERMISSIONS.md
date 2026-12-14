# Permissions & Privacy Declaration — YouFaa v1.6.8

YouFaa requests only the minimal normal/install-time permissions strictly required for HTTPS API networking and Media3 background audio playback, plus runtime `POST_NOTIFICATIONS` on Android 13+. (Full detailed audit is also available in `PERMISSIONS_REPORT.md`.)

---

## Declared Manifest Permissions (`AndroidManifest.xml`)

| Permission | Type | Why It Is Required |
| --- | --- | --- |
| `android.permission.INTERNET` | Install-time (Normal) | Connects over HTTPS to Piped and Invidious instances, loads video/audio streams, captions, thumbnails, and refreshes public instance lists. |
| `android.permission.ACCESS_NETWORK_STATE` | Install-time (Normal) | Allows `NetworkStatusMonitor` to detect offline device state before attempting API requests, preventing pointless instance failovers and surfacing a clear offline state immediately. |
| `android.permission.FOREGROUND_SERVICE` | Install-time (Normal) | Allows Media3 `PlaybackService` (`MediaSessionService`) to continue audio/video session playback cleanly when the app moves to the background. |
| `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Install-time (Normal, Android 14+) | Declares the foreground service type (`mediaPlayback`) required on Android 14+ when running a `MediaSessionService`. |
| `android.permission.POST_NOTIFICATIONS` | Runtime (Android 13+ / API 33+) | Requested cleanly via `ActivityResultContracts.RequestPermission` when background audio playback is active so system media controls appear in the notification shade. Denied state degrades gracefully without crashing. |
| `android.permission.WAKE_LOCK` | Install-time (Normal) | Allows ExoPlayer (`C.WAKE_MODE_NETWORK`) to maintain reliable background audio streaming when the screen turns off. |

---

## Permissions Intentionally NOT Requested
- **Zero Broad Storage Permissions:** No `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, or `READ_MEDIA_VIDEO`. Completed downloads are saved via `MediaStore.Downloads` (`Downloads/YouFaa`, API 29+), app-scoped external `Downloads/YouFaa` (API 24–28), or the Android Storage Access Framework (`CreateDocument`).
- **Zero Unneeded Hardware/Identity Permissions:** No Camera, Microphone, Location, Contacts, Phone, Calendar, Advertising ID, or Bluetooth scanning permissions.
- **Zero Cleartext Traffic:** `android:usesCleartextTraffic="false"` is enforced in `AndroidManifest.xml` and verified in `UrlValidator` / `YouFaaHttpClient`.
- **Zero Analytics, Ads, or Tracking SDKs:** No telemetry, advertising IDs, or remote crash reporting SDKs are included.

---

## Backup & Data Extraction Scope
- `res/xml/backup_rules.xml` and `res/xml/data_extraction_rules.xml` explicitly include only the local Room library database (`database/youfaa_local_library.db`) and DataStore preferences (`file/datastore/`). Staging `.part` download files and transient HTTP caches are excluded automatically.
