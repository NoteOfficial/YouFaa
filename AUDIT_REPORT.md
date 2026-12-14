# YouFaa Master Audit Report (`AUDIT_REPORT.md`) — Pre-Fix Baseline

- **অ্যাপের নাম:** YouFaa
- **প্যাকেজ / Application ID:** `com.tkofficial.youfaa`
- **সংস্করণ:** `1.6.8` (`versionCode = 2`)
- **ডেভেলপার / ব্র্যান্ড:** Mr TK · TK OFFICIAL
- **প্রোগ্রামিং ভাষা:** ১০০% Kotlin (`0` `.java` ফাইল)
- **টার্গেট / মিন SDK:** `minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`
- **অডিট তারিখ:** 2026-12-13 / 2026-12-14 (সকল কোড ফাইল + লাইভ ইন্টারনেট API প্রোবিং ভিত্তিক)

---

## ১. সামগ্রিক অবস্থা সারসংক্ষেপ (৪টি বাধ্যতামূলক শ্রেণিবিন্যাস অনুযায়ী)

### সম্পূর্ণ কাজ করছে (Fully Working)
1. **অ্যাপ আইডেন্টিটি, নেভিগেশন ও ৬টি থিম সিস্টেম:** `com.tkofficial.youfaa`, `1.6.8`, Mr TK / TK OFFICIAL ব্র্যান্ডিং, `Obsidian Red`, `Lavender Dream`, `Mint Aura`, `Ocean Breeze`, `Sunset Coral`, `Champagne Gold` (Light/Dark/System মোড), Adaptive `NavigationBar` / `NavigationRail`, এবং Type-safe Navigation Compose রুটগুলো সম্পূর্ণভাবে কাজ করছে।
2. **৪টি সেমান্টিক ক্যানভাস লোডিং অ্যানিমেশন:** `MorphingBlobLoader`, `PulsingRippleLoader`, `ScallopedStarburstLoader`, এবং `LiquidWaveFillLoader` লাইফসাইকেল-সচেতন এবং `Reduce Motion` সমর্থনসহ সঠিকভাবে কাজ করছে।
3. **স্থানীয় Room v2 লাইব্রেরি ও DataStore সেটিংস:** Watch History, Watch Progress (>=96% হলে অটো-ক্লিয়ার), Watch Later, Local Playlists (তৈরি/নাম বদল/মুছে ফেলা/ক্রম পরিবর্তন), Local Subscriptions, Search History, এবং Auto Backup XML (`youfaa_local_library.db`) সঠিকভাবে কাজ করছে।
4. **দ্বিভাষিক (EN / BN) UI ও অ্যাক্সেসিবিলিটি:** `values/strings.xml` ও `values-bn/strings.xml` প্রায় সব স্ট্রিং, 48dp টাচ টার্গেট এবং `contentDescription` সমেত সম্পূর্ণভাবে কাজ করছে।
5. **ক্লিয়ারটেক্সট ও সিক্রেট সুরক্ষা:** `android:usesCleartextTraffic="false"`, `UrlValidator` HTTPS এনফোর্সমেন্ট, এবং অ্যাপ সোর্সকোডে কোনো হার্ডকোডেড API Key/Secret না থাকার নিরাপত্তা নীতি সঠিকভাবে বজায় আছে।

### আংশিক কাজ করছে (Partially Working — নির্দিষ্ট বাগ বা ঘাটতি পাওয়া গেছে)
1. **Piped + Invidious API ডিকোডিং ও রাউটিং (BUG-1, BUG-2, BUG-3, BUG-4, BUG-5, BUG-10):**
   - **BUG-1:** `InvidiousApiService.getChannelLatest` সরাসরি `List<InvidiousVideoItemDto>` ডিকোড করে, কিন্তু লাইভ `invidious.f5.si/api/v1/channels/{id}/latest` `{"videos": [...], "continuation": ...}` JSON অবজেক্ট পাঠায় — ফলে রানটাইমে ডিকোডিং ব্যর্থ হয়।
   - **BUG-2:** `InvidiousApiService.getHashtag` সরাসরি `List<InvidiousVideoItemDto>` ডিকোড করে, কিন্তু লাইভ `invidious.f5.si` ও `inv.nadeko.net`-এ `/api/v1/hashtag/{tag}` `{"results": [...]}` অবজেক্ট পাঠায় — ফলে হ্যাশট্যাগ ফিড ব্যর্থ হয়।
   - **BUG-3:** `PipedStreamsResponseDto`-তে `hls` ও `dash` ফিল্ড `String?` হিসেবে টাইপ করা; কোনো Piped ফর্ক/এন্ডপয়েন্ট `"hls": false` বা `"dash": false` (boolean) পাঠালে `SerializationException` হতে পারে।
   - **BUG-4:** `ApiErrorMapper` ও `ProviderRouter`-এ `401` (AuthRequired) শ্রেণিবিন্যাস নেই; `403 Endpoint disabled` (`inv.nadeko.net`) বা `403 forbidden` (`yt.chocolatemoo53.com`) এবং Invidious `400` আপস্ট্রিম সকেট এরর (`Connection reset by peer`) non-retryable হিসেবে ধরায় অটো-ফেইলওভার থেমে যায়; পাশাপাশি `ProviderRouter` সর্বোচ্চ ৪টি ইনস্ট্যান্স চেষ্টা করে যেখানে বর্তমান পাবলিক লিস্টের ৪টি Piped ইনস্ট্যান্স (`kavin.rocks`, `adminforge.de`, `piped.yt`, `leptons.xyz`) অকার্যকর।
   - **BUG-5:** `ResponseMappers.mapInvidiousVideoItem` এ `"type": "shortVideo"` (যা লাইভ `/api/v1/popular` রিটার্ন করে) `isShort` হিসেবে শনাক্ত হয় না যদি দৈর্ঘ্য ১–৬০ সেকেন্ডের বাইরে বা অনুপস্থিত থাকে।
   - **BUG-10:** `ShortsViewModel` কেবল সাবস্ক্রাইব করা চ্যানেলের `/shorts` ও `/trending` দেখে; `autoFailover` চালু থাকা অবস্থায় `/api/v1/popular`-এর `"shortVideo"` আইটেম নেয় না।
2. **চ্যানেল Playlists ট্যাব — Piped (BUG-6):**
   - `ChannelViewModel` Piped চ্যানেলের `PLAYLISTS` ট্যাবে `loadPipedOrInvidiousVideoTab` কল করে, যা কেবল ভিডিও (`mapPipedStreamItem`) পার্স করে ও প্লেলিস্ট (`"type": "playlist"`) ফেলে দেয়। লাইভ `api.piped.private.coffee/channels/tabs` প্লেলিস্ট রিটার্ন করলেও স্ক্রিনে প্লেলিস্ট দেখায় না।
3. **রাইটস-অ্যাওয়্যার ভিডিও ডাউনলোড ইঞ্জিন (BUG-7):**
   - OkHttp রেঞ্জ-ভিত্তিক ডাউনলোড, বিরতি/পুনরায় শুরু, বাতিল, মুছে ফেলা, SAF এক্সপোর্ট ও `LiquidWaveFillLoader` কাজ করে, তবে লাইভ ট্রান্সফার গতি (**Bytes/sec — KB/s বা MB/s**) হিসাব ও UI-তে দেখানো নেই।
4. **প্লেয়ার ও API সেটিংস কন্ট্রোল (BUG-8, BUG-9):**
   - **BUG-8:** `UserPreferences`-এ `preferredQuality` (যেমন Auto, 1080p, 720p, 480p, 360p) সেভ ও নির্বাচন করার ব্যবস্থা নেই (`YouFaaPlayerController.pickDefaultQuality` কেবল `dataSaver` boolean দেখে); এবং `ApiSettingsScreen`-এ ম্যানুয়ালি কাস্টম HTTPS ইনস্ট্যান্স URL টাইপ করে সেভ করার টেক্সট ইনপুট নেই।
   - **BUG-9:** প্রাইভেট/সেলফ-হোস্টেড ইনস্ট্যান্সের জন্য ঐচ্ছিক স্থানীয় Auth Token / API Key হেডার সমর্থন নেই (সিস্টেমে পাবলিক ইনস্ট্যান্সে কোনো কী লাগে না, তবে প্রাইভেট ইনস্ট্যান্স সমর্থনে ঐচ্ছিক নিরাপদ মেকানিজম রাখা প্রয়োজন)।
5. **প্লাটফর্ম টেস্টিং অবস্থা:**
   - ২৪টি Pure-JVM ইউনিট টেস্ট পাস করলেও নতুন ফিক্সের আগে এই বাগগুলোর রিগ্রেশন টেস্ট নেই; আর ফিজিক্যাল ডিভাইস না থাকায় Media3 নোটিফিকেশন/স্ক্রিন-অফ অডিও ও MediaStore লেখা কেবল সোর্স অডিট ও লিন্ট/কম্পাইলে যাচাইযোগ্য।

### কাজ করছে না (Not Working — লাইভ প্রোব ও কোড অডিটে শনাক্ত)
1. **Invidious চ্যানেল Latest ট্যাব (`BUG-1`) এবং Hashtag এক্সপ্লোর (`BUG-2`):** লাইভ `invidious.f5.si` ও `inv.nadeko.net`-এ JSON schema mismatch-এর কারণে ডিকোডিং `SerializationException` দিয়ে ব্যর্থ হচ্ছে।
2. **Piped চ্যানেল Playlists ট্যাব (`BUG-6`):** `/channels/tabs` থেকে আসা `"type": "playlist"` রেসপন্স আইটেমগুলো কোডে ড্রপ হয়ে যায়, ফলে ট্যাব খালি বা অসম্পূর্ণ দেখায়।
3. **ডেড পাবলিক ইনস্ট্যান্সগুলোর সাথে ফেইলওভার (`BUG-4`):**
   - লাইভ প্রোবে দেখা গেছে: `pipedapi.kavin.rocks` (`HTTP 525`), `pipedapi.adminforge.de` (`HTTP 410 Gone`), `pipedapi.leptons.xyz` (`HTTP 502`), `api.piped.yt` (DNS NXDOMAIN) — সবগুলোই ডাউন।
   - `inv.nadeko.net` (`/trending`, `/search`, `/videos`, `/channels`)-এ `HTTP 403 Endpoint disabled` দিচ্ছে, যা বর্তমান `ApiErrorMapper`-এ ভুলবশত `RestrictedContent` (non-retryable) হয়ে ফেইলওভার থামিয়ে দেয়।

### API বা প্রযুক্তিগত সীমাবদ্ধতার কারণে সম্ভব নয় (Blocked by Upstream API / Platform Constraints)
1. **YouTube / Google অ্যাকাউন্ট লগইন, ব্যক্তিগত সাবস্ক্রিপশন সিঙ্ক, কমেন্ট পোস্ট, লাইক/ডিসলাইক ও ক্রিয়েটর স্টুডিও:** পাবলিক আনঅথেনটিকেটেড Piped/Invidious API-তে এগুলোর সমর্থন নেই এবং নীতিগতভাবে নিষিদ্ধ।
2. **YouTube বট-প্রতিরক্ষা (`SignInConfirmNotBotException` / `403` আপস্ট্রিম ব্লক) ও রিয়েল-টাইম YouTube স্ট্রিম প্রাপ্যতা:** লাইভ প্রোবে `api.piped.private.coffee/streams/jNQXAC9IVRw` HTTP `500` (`SignInConfirmNotBotException`) এবং `invidious.f5.si/api/v1/videos/{id}` টাইমআউট দিয়েছে (তবে LBRY-সমর্থিত `dQw4w9WgXcQ` ও CDN `player.odycdn.com` Range HTTP 206 দিয়েছে এবং `PL...` প্লেলিস্টের কিছু আইটেম YouTube আপস্ট্রিম এক্সট্র্যাকশন ব্লকের কারণে `relatedStreams: []` ফেরত দিয়েছে)। এটি সম্পূর্ণ তৃতীয় পক্ষের সার্ভার ও YouTube-এর আপস্ট্রিম এক্সট্র্যাকশন অবস্থার ওপর নির্ভরশীল; ক্লায়েন্ট অ্যাপ থেকে বাইপাস করা সম্ভব নয় বা বৈধ নয়।
3. **DRM / Encrypted / HLS-only / DASH-only ভিডিও একক ফাইল হিসেবে সরাসরি ডাউনলোড:** YouFaa DRM ডিক্রিপ্ট বা সেগমেন্ট ম্যাক্সিং/বাইপাস করে না।
4. **কন্টেইনারে Release APK সাইনিং ও ফিজিক্যাল ইমুলেটর রান:** কন্টেইনারে রিলিজ কীস্টোর ও ADB/ইমুলেটর নেই।

---

## ২. ফিক্সের জন্য নির্ধারিত অগ্রাধিকার তালিকা (Bug-Fix Queue)
- **BUG-1:** `InvidiousApiService.getChannelLatest` — `{"videos":[...]}` ও Array উভয় ফরম্যাট ডিকোড করা।
- **BUG-2:** `InvidiousApiService.getHashtag` — `{"results":[...]}` ও Array উভয় ফরম্যাট ডিকোড করা।
- **BUG-3:** `PipedDtos.kt` — `hls`/`dash` ও সংশ্লিষ্ট স্ট্রিং ফিল্ডে `Boolean` (`false`) টলারেন্ট সিরিয়ালাইজার।
- **BUG-4:** `ApiErrorMapper`, `AppError`, `AppFailure`, `ProviderRouter` — `401 AuthRequired`, `403 Endpoint disabled` → `UnsupportedEndpoint`, `403 forbidden` গেটওয়ে ব্লক → retryable `ProviderUnavailable`, Invidious `400` সকেট এরর → retryable `ProviderUnavailable`, এবং `maxAttempts = 6`।
- **BUG-5:** `ResponseMappers.mapInvidiousVideoItem` — `"shortVideo"` / `"shorts"` টাইপ সাপোর্ট।
- **BUG-6:** `UnifiedVideoRepository` & `ChannelViewModel` — Piped চ্যানেল `PLAYLISTS` ট্যাব থেকে `Playlist` মডেল পার্স ও রেন্ডার।
- **BUG-7:** `DownloadRepository`, `LibraryScreen`, `VideoPlayerOverlay` — লাইভ ডাউনলোড স্পিড (`B/s`, `KB/s`, `MB/s`) ট্র্যাক ও ডিসপ্লে।
- **BUG-8:** `UserPreferences`, `YouFaaPlayerController`, `ApiSettingsScreen` — `PreferredVideoQuality` সিলেক্টর + কাস্টম HTTPS ইনস্ট্যান্স URL ইনপুট ফিল্ড।
- **BUG-9:** `YouFaaHttpClient` + `InstanceAuthConfig` — কাস্টম প্রাইভেট ইনস্ট্যান্সের জন্য ঐচ্ছিক নিরাপদ Auth Header (ডিফল্ট খালি, কখনোই হার্ডকোড বা পাবলিক সার্ভারে লিক হবে না, এবং ব্যাকআপ থেকে বাদ রাখা)।
- **BUG-10:** `ShortsViewModel` — Invidious `/api/v1/popular` থেকে `"shortVideo"` ফলব্যাক ডিসকভারি।
