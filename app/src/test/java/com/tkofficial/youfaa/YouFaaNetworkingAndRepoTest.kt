package com.tkofficial.youfaa

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.InstanceHealthStatus
import com.tkofficial.youfaa.core.model.ProviderInstance
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.network.ApiInstanceRepository
import com.tkofficial.youfaa.core.network.InstanceDiscoveryRepository
import com.tkofficial.youfaa.core.network.InstanceHealthChecker
import com.tkofficial.youfaa.core.network.NetworkStatusMonitor
import com.tkofficial.youfaa.core.network.PaginationCoordinator
import com.tkofficial.youfaa.core.network.ProviderRouter
import com.tkofficial.youfaa.core.network.RateLimitHandler
import com.tkofficial.youfaa.core.network.RequestCache
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.UrlValidator
import com.tkofficial.youfaa.core.network.YouFaaHttpClient
import com.tkofficial.youfaa.core.network.service.InvidiousApiService
import com.tkofficial.youfaa.core.network.service.PipedApiService
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouFaaNetworkingAndRepoTest {

    @Test
    fun `request cache respects ttl expiration and prefix invalidation`() {
        var now = 1000L
        val cache = RequestCache(maxEntries = 3, defaultTtlMs = 5000L, timeProviderMs = { now })

        cache.put("trending:PIPED:US", listOf("v1"))
        cache.put("trending:PIPED:BD", listOf("v2"))
        assertEquals(2, cache.entryCount())
        assertEquals(listOf("v1"), cache.get<List<String>>("trending:PIPED:US"))

        now = 7000L
        assertNull(cache.get<List<String>>("trending:PIPED:US"))

        cache.invalidatePrefix("trending:")
        assertEquals(0, cache.entryCount())
    }

    @Test
    fun `rate limit handler records cooldown and clears after window`() {
        var now = 10_000L
        val handler = RateLimitHandler(timeProviderMs = { now })

        assertFalse(handler.isCoolingDown("https://invidious.f5.si"))
        handler.recordRateLimit("https://invidious.f5.si", retryAfterSeconds = 5L)
        assertTrue(handler.isCoolingDown("https://invidious.f5.si"))
        assertEquals(5L, handler.remainingCooldownSeconds("https://invidious.f5.si"))

        now = 16_000L
        assertFalse(handler.isCoolingDown("https://invidious.f5.si"))
    }

    @Test
    fun `pagination coordinator preserves opaque token prevents concurrent duplicates and detects end`() = runBlocking {
        val coordinator = PaginationCoordinator()
        val initial = coordinator.runInitial("search:all:kotlin") {
            listOf("a", "b") to "opaque_page_2"
        }
        assertEquals(listOf("a", "b"), initial)
        assertEquals("opaque_page_2", coordinator.stateFor("search:all:kotlin").nextPageToken)
        assertFalse(coordinator.stateFor("search:all:kotlin").endReached)

        val second = coordinator.runNextPage("search:all:kotlin") { token, pageNum ->
            assertEquals("opaque_page_2", token)
            assertEquals(2, pageNum)
            listOf("c") to null
        }
        assertEquals(listOf("c"), second)
        assertTrue(coordinator.stateFor("search:all:kotlin").endReached)

        val third = coordinator.runNextPage<List<String>>("search:all:kotlin") { _, _ ->
            error("Should not execute past endReached")
        }
        assertNull(third)
    }

    @Test
    fun `provider router fails over from rate-limited piped instance to healthy invidious instance`() = runBlocking {
        val requestLog = mutableListOf<String>()
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            requestLog.add("${req.url.host}${req.url.encodedPath}")
            val (code, body) = when (req.url.host) {
                "api.piped.private.coffee" -> 429 to """{"error":"too many requests"}"""
                "invidious.f5.si" -> 200 to """[{"videoId":"dQw4w9WgXcQ","title":"Live API Result","author":"Channel","authorId":"UC123","lengthSeconds":212}]"""
                else -> 503 to """{"error":"unavailable"}"""
            }
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }

        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val httpClient = YouFaaHttpClient(okHttpClient = okHttp)
        val piped = PipedApiService(httpClient)
        val invidious = InvidiousApiService(httpClient)
        val discovery = InstanceDiscoveryRepository(httpClient)
        val healthChecker = InstanceHealthChecker(piped, invidious)
        val monitor = object : NetworkStatusMonitor { override fun isOnline(): Boolean = true }
        val instanceRepo = ApiInstanceRepository(discovery, healthChecker, monitor)
        val rateLimitHandler = RateLimitHandler()
        val router = ProviderRouter(instanceRepo, rateLimitHandler, monitor)
        val repo = UnifiedVideoRepository(piped, invidious, router, RequestCache())

        val result = repo.getTrending(
            prefs = UserPreferences(preferredProvider = ApiProviderType.PIPED, autoFailover = true, regionCode = "US"),
            forceRefresh = true,
        )

        assertTrue(result is ApiResult.Success)
        val videos = (result as ApiResult.Success).data
        assertEquals(1, videos.size)
        assertEquals("dQw4w9WgXcQ", videos[0].id)
        assertTrue(requestLog.any { it.startsWith("api.piped.private.coffee/trending") })
        assertTrue(requestLog.any { it.startsWith("invidious.f5.si/api/v1/trending") })
        val failedInstance = instanceRepo.instances.value.first { it.baseUrl == "https://api.piped.private.coffee" }
        assertEquals(InstanceHealthStatus.RATE_LIMITED, failedInstance.healthStatus)
    }

    @Test
    fun `provider router does not blindly retry deterministic content not found error`() = runBlocking {
        val calls = AtomicInteger(0)
        val monitor = object : NetworkStatusMonitor { override fun isOnline(): Boolean = true }
        val httpClient = YouFaaHttpClient()
        val discovery = InstanceDiscoveryRepository(httpClient)
        val piped = PipedApiService(httpClient)
        val invidious = InvidiousApiService(httpClient)
        val instanceRepo = ApiInstanceRepository(discovery, InstanceHealthChecker(piped, invidious), monitor)
        val router = ProviderRouter(instanceRepo, RateLimitHandler(), monitor)

        val res = router.execute<String>(
            preferredProvider = ApiProviderType.PIPED,
            manualInstanceUrl = null,
            autoFailover = true,
            endpointName = "streams/missing",
        ) { _: ProviderInstance ->
            calls.incrementAndGet()
            ApiResult.Failure(AppError.ContentNotFound)
        }

        assertTrue(res is ApiResult.Failure)
        assertEquals(1, calls.get())
    }

    @Test
    fun `instance health checker classifies healthy timeout dns error and http 500 cleanly`() = runBlocking {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            when (req.url.host) {
                "healthy.piped.test" -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body("[]".toResponseBody("application/json".toMediaType()))
                    .build()
                "timeout.inv.test" -> throw SocketTimeoutException("read timed out")
                "dnsfail.inv.test" -> throw UnknownHostException("Unable to resolve host")
                else -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(500).message("Server Error")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }
        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val http = YouFaaHttpClient(okHttp)
        val checker = InstanceHealthChecker(PipedApiService(http), InvidiousApiService(http))

        val healthy = checker.probe(
            ProviderInstance("Healthy", "https://healthy.piped.test", ApiProviderType.PIPED),
        )
        assertEquals(InstanceHealthStatus.HEALTHY, healthy.healthStatus)

        val timedOut = checker.probe(
            ProviderInstance("Slow", "https://timeout.inv.test", ApiProviderType.INVIDIOUS),
        )
        assertEquals(InstanceHealthStatus.DEGRADED, timedOut.healthStatus)

        val dnsFailed = checker.probe(
            ProviderInstance("Offline", "https://dnsfail.inv.test", ApiProviderType.INVIDIOUS),
        )
        assertEquals(InstanceHealthStatus.UNREACHABLE, dnsFailed.healthStatus)

        val server500 = checker.probe(
            ProviderInstance("Broken", "https://broken.inv.test", ApiProviderType.INVIDIOUS),
        )
        assertEquals(InstanceHealthStatus.UNREACHABLE, server500.healthStatus)
    }

    @Test
    fun `invalid json empty stream urls deleted 404 unsupported endpoint and offline short circuit behave accurately`() = runBlocking {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            val (code, body) = when {
                path == "/streams/invalidJson01" -> 200 to "{corrupt json"
                path == "/streams/expired0001" -> 200 to """{"title":"Expired","uploader":"Chan","videoStreams":[],"hls":null,"dash":null}"""
                path == "/streams/deleted0001" -> 404 to """{"error":"Video unavailable"}"""
                path.startsWith("/api/v1/videos/deleted0001") -> 404 to """{"error":"Video not found"}"""
                path.startsWith("/api/v1/mixes/") -> 501 to """{"error":"Not implemented"}"""
                else -> 500 to "{}"
            }
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(code).message("Status")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val http = YouFaaHttpClient(okHttp)
        val piped = PipedApiService(http)
        val invidious = InvidiousApiService(http)
        val discovery = InstanceDiscoveryRepository(http)
        val monitor = object : NetworkStatusMonitor {
            var online = true
            override fun isOnline(): Boolean = online
        }
        val instanceRepo = ApiInstanceRepository(discovery, InstanceHealthChecker(piped, invidious), monitor)
        val router = ProviderRouter(instanceRepo, RateLimitHandler(), monitor)
        val repo = UnifiedVideoRepository(piped, invidious, router, RequestCache())

        // 1. Invalid JSON on manual instance (no failover)
        val noFailoverPrefs = UserPreferences(
            preferredProvider = ApiProviderType.PIPED,
            manualInstanceUrl = "https://api.piped.private.coffee",
            autoFailover = false,
        )
        val invalidJsonRes = repo.getVideoDetail(noFailoverPrefs, "invalidJson01")
        assertTrue(invalidJsonRes is ApiResult.Failure)
        assertTrue((invalidJsonRes as ApiResult.Failure).error is AppError.InvalidResponse)

        // 2. Expired / empty stream URLs -> InvalidResponse
        val expiredRes = repo.getVideoDetail(noFailoverPrefs, "expired0001")
        assertTrue(expiredRes is ApiResult.Failure)
        assertTrue((expiredRes as ApiResult.Failure).error is AppError.InvalidResponse)

        // 3. Deleted / unavailable video -> 404 deterministic ContentNotFound
        val deletedRes = repo.getVideoDetail(
            UserPreferences(preferredProvider = ApiProviderType.PIPED, autoFailover = true),
            "deleted0001",
        )
        assertTrue(deletedRes is ApiResult.Failure)
        assertEquals(AppError.ContentNotFound, (deletedRes as ApiResult.Failure).error)

        // 4. Unsupported endpoint (501) when failover disabled
        val unsupportedRes = repo.getMix(noFailoverPrefs.copy(preferredProvider = ApiProviderType.INVIDIOUS, manualInstanceUrl = "https://invidious.f5.si"), "RD12345")
        assertTrue(unsupportedRes is ApiResult.Failure)
        assertTrue((unsupportedRes as ApiResult.Failure).error is AppError.UnsupportedEndpoint)

        // 5. Offline short-circuit
        monitor.online = false
        val offlineRes = repo.getTrending(noFailoverPrefs, forceRefresh = true)
        assertTrue(offlineRes is ApiResult.Failure)
        assertEquals(AppError.NoNetwork, (offlineRes as ApiResult.Failure).error)
    }

    @Test
    fun `coroutine cancellation propagates cleanly from router without being swallowed`() = runBlocking {
        val monitor = object : NetworkStatusMonitor { override fun isOnline(): Boolean = true }
        val http = YouFaaHttpClient()
        val instanceRepo = ApiInstanceRepository(
            InstanceDiscoveryRepository(http),
            InstanceHealthChecker(PipedApiService(http), InvidiousApiService(http)),
            monitor,
        )
        val router = ProviderRouter(instanceRepo, RateLimitHandler(), monitor)

        val job = async {
            router.execute<String>(
                preferredProvider = ApiProviderType.PIPED,
                manualInstanceUrl = null,
                autoFailover = true,
                endpointName = "trending",
            ) {
                delay(5_000L)
                ApiResult.Success("late")
            }
        }
        delay(50L)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }

    @Test
    fun `invidious channel latest and hashtag decode wrapped json objects cleanly`() = runBlocking {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val body = when {
                req.url.encodedPath.contains("/latest") -> """
                    {
                      "videos": [
                        {"videoId": "latestVid1", "title": "Latest Upload", "author": "Chan", "authorId": "UC1", "lengthSeconds": 180}
                      ],
                      "continuation": "nextTok"
                    }
                """.trimIndent()
                req.url.encodedPath.contains("/hashtag/") -> """
                    {
                      "results": [
                        {"videoId": "hashVid1", "title": "Music Tag Video", "author": "Band", "authorId": "UC2", "lengthSeconds": 210}
                      ]
                    }
                """.trimIndent()
                else -> "[]"
            }
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        val http = YouFaaHttpClient(OkHttpClient.Builder().addInterceptor(interceptor).build())
        val service = InvidiousApiService(http)

        val latest = service.getChannelLatest("https://invidious.f5.si", "UC1")
        assertTrue(latest is ApiResult.Success)
        val latestVideos = (latest as ApiResult.Success).data
        assertEquals(1, latestVideos.size)
        assertEquals("latestVid1", latestVideos.first().videoId)

        val hashtag = service.getHashtag("https://invidious.f5.si", "music")
        assertTrue(hashtag is ApiResult.Success)
        val hashVideos = (hashtag as ApiResult.Success).data
        assertEquals(1, hashVideos.size)
        assertEquals("hashVid1", hashVideos.first().videoId)
    }

    @Test
    fun `piped channel playlists tab maps playlist items instead of dropping them`() = runBlocking {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val body = """
                {
                  "content": [
                    {
                      "url": "/playlist?list=PL_TEST_123",
                      "type": "playlist",
                      "name": "Channel Mixes",
                      "uploaderName": "Creator",
                      "videos": 12
                    }
                  ],
                  "nextpage": false
                }
            """.trimIndent()
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        val http = YouFaaHttpClient(OkHttpClient.Builder().addInterceptor(interceptor).build())
        val piped = PipedApiService(http)
        val invidious = InvidiousApiService(http)
        val monitor = object : NetworkStatusMonitor { override fun isOnline(): Boolean = true }
        val instanceRepo = ApiInstanceRepository(InstanceDiscoveryRepository(http), InstanceHealthChecker(piped, invidious), monitor)
        val router = ProviderRouter(instanceRepo, RateLimitHandler(), monitor)
        val repo = UnifiedVideoRepository(piped, invidious, router, RequestCache())

        val channel = com.tkofficial.youfaa.core.model.Channel(
            id = "UC_CH1",
            name = "Creator",
            provider = ApiProviderType.PIPED,
            pipedTabTokens = mapOf(com.tkofficial.youfaa.core.model.ChannelTabType.PLAYLISTS to "tabTokenPl"),
        )
        val result = repo.getChannelPlaylistsTab(
            prefs = UserPreferences(
                preferredProvider = ApiProviderType.PIPED,
                manualInstanceUrl = "https://api.piped.private.coffee",
                autoFailover = false,
            ),
            channel = channel,
            pinnedInstanceUrl = null,
        )
        assertTrue(result is ApiResult.Success)
        val playlists = (result as ApiResult.Success).data
        assertEquals(1, playlists.size)
        assertEquals("PL_TEST_123", playlists.first().id)
        assertEquals("Channel Mixes", playlists.first().title)
        assertEquals(12, playlists.first().videoCount)
    }

    @Test
    fun `http client attaches optional custom auth headers only to matching host`() = runBlocking {
        val seenHeaders = mutableMapOf<String, String?>()
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            seenHeaders[req.url.host] = req.header("Authorization")
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("{}".toResponseBody("application/json".toMediaType()))
                .build()
        }
        val baseOk = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val client = YouFaaHttpClient(
            okHttpClient = baseOk,
            customAuthHeadersProvider = { url ->
                if (url.host == "private.piped.test") mapOf("Authorization" to "Bearer secret-tok") else emptyMap()
            },
        )

        client.getString(UrlValidator.buildEndpointUrl("https://private.piped.test", listOf("trending"))!!)
        client.getString(UrlValidator.buildEndpointUrl("https://public.piped.test", listOf("trending"))!!)

        assertEquals("Bearer secret-tok", seenHeaders["private.piped.test"])
        assertNull(seenHeaders["public.piped.test"])
    }

    @Test
    fun `video detail fails over cleanly across proxy 403, piped bot-block, and html dash manifest challenge`() = runBlocking {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val host = req.url.host
            val path = req.url.encodedPath
            val (code, contentType, body) = when {
                host == "api.piped.private.coffee" && path.startsWith("/streams/") -> Triple(
                    200,
                    "application/json",
                    """{"error":"SignInConfirmNotBotException: Sign in to confirm you're not a bot"}""",
                )
                host == "api.piped.yt" && path.startsWith("/streams/") -> Triple(
                    403,
                    "text/html",
                    "<html><body>403 Forbidden</body></html>",
                )
                host == "invidious.f5.si" && path.startsWith("/api/v1/videos/") -> Triple(
                    200,
                    "application/json",
                    """
                    {
                      "videoId": "dQw4w9WgXcQ",
                      "title": "F5 Video",
                      "author": "Creator",
                      "authorId": "UC123",
                      "lengthSeconds": 212,
                      "dashUrl": "https://invidious.f5.si/api/manifest/dash/id/dQw4w9WgXcQ",
                      "formatStreams": [],
                      "adaptiveFormats": []
                    }
                    """.trimIndent(),
                )
                host == "invidious.f5.si" && path.contains("/api/manifest/dash/") -> Triple(
                    200,
                    "text/html",
                    "<!doctype html><html><title>Anubis protection challenge</title></html>",
                )
                host == "inv.nadeko.net" && path.startsWith("/api/v1/videos/") -> Triple(
                    200,
                    "application/json",
                    """
                    {
                      "videoId": "dQw4w9WgXcQ",
                      "title": "Nadeko Working Video",
                      "author": "Creator",
                      "authorId": "UC123",
                      "lengthSeconds": 212,
                      "formatStreams": [
                        {"url": "https://inv.nadeko.net/videoplayback?id=1", "qualityLabel": "720p", "type": "video/mp4", "size": "1280x720"}
                      ],
                      "adaptiveFormats": []
                    }
                    """.trimIndent(),
                )
                else -> Triple(503, "application/json", """{"error":"unavailable"}""")
            }
            Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("Status")
                .body(body.toResponseBody(contentType.toMediaType()))
                .build()
        }

        val http = YouFaaHttpClient(OkHttpClient.Builder().addInterceptor(interceptor).build())
        val piped = PipedApiService(http)
        val invidious = InvidiousApiService(http)
        val monitor = object : NetworkStatusMonitor { override fun isOnline(): Boolean = true }
        val instanceRepo = ApiInstanceRepository(InstanceDiscoveryRepository(http), InstanceHealthChecker(piped, invidious), monitor)
        val router = ProviderRouter(instanceRepo, RateLimitHandler(), monitor)
        val repo = UnifiedVideoRepository(piped, invidious, router, RequestCache(), httpClient = http)

        val result = repo.getVideoDetail(
            prefs = UserPreferences(preferredProvider = ApiProviderType.PIPED, autoFailover = true),
            videoId = "dQw4w9WgXcQ",
        )

        assertTrue(result is ApiResult.Success)
        val video = (result as ApiResult.Success).data
        assertEquals("Nadeko Working Video", video.title)
        assertEquals("https://inv.nadeko.net", video.instanceBaseUrl)
    }

    @Test
    fun `channel videos tab uses piped nextpage when initial list empty and falls back to youtube rss`() = runBlocking {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val host = req.url.host
            val path = req.url.encodedPath
            val (code, contentType, body) = when {
                host == "api.piped.private.coffee" && path.contains("/nextpage/channel/") -> Triple(
                    200,
                    "application/json",
                    """
                    {
                      "content": [
                        {"url": "/watch?v=chanVid0001", "type": "stream", "title": "NextPage Upload", "uploaderName": "Creator", "duration": 180}
                      ],
                      "nextpage": "page2tok"
                    }
                    """.trimIndent(),
                )
                host == "www.youtube.com" && path == "/feeds/videos.xml" -> Triple(
                    200,
                    "application/atom+xml",
                    """
                    <feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/">
                      <entry>
                        <yt:videoId>rssVid00001</yt:videoId>
                        <title>RSS Channel Upload &amp; More</title>
                        <author><name>RSS Creator</name></author>
                        <published>2026-12-01T12:00:00+00:00</published>
                        <media:group><media:community><media:statistics views="4200"/></media:community></media:group>
                      </entry>
                    </feed>
                    """.trimIndent(),
                )
                else -> Triple(503, "application/json", """{"error":"unavailable"}""")
            }
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(code).message("OK")
                .body(body.toResponseBody(contentType.toMediaType()))
                .build()
        }
        val http = YouFaaHttpClient(OkHttpClient.Builder().addInterceptor(interceptor).build())
        val piped = PipedApiService(http)
        val invidious = InvidiousApiService(http)
        val monitor = object : NetworkStatusMonitor { override fun isOnline(): Boolean = true }
        val instanceRepo = ApiInstanceRepository(InstanceDiscoveryRepository(http), InstanceHealthChecker(piped, invidious), monitor)
        val router = ProviderRouter(instanceRepo, RateLimitHandler(), monitor)
        val repo = UnifiedVideoRepository(piped, invidious, router, RequestCache(), httpClient = http)

        val pipedChanWithNextPage = com.tkofficial.youfaa.core.model.Channel(
            id = "UC_EMPTY_RELATED",
            name = "Creator",
            provider = ApiProviderType.PIPED,
            videos = emptyList(),
            nextPageToken = "initialNextTok",
        )
        val nextPageRes = repo.getChannelVideosTab(
            prefs = UserPreferences(
                preferredProvider = ApiProviderType.PIPED,
                manualInstanceUrl = "https://api.piped.private.coffee",
                autoFailover = false,
            ),
            channel = pipedChanWithNextPage,
            tab = com.tkofficial.youfaa.core.model.ChannelTabType.VIDEOS,
            pinnedInstanceUrl = null,
        )
        assertTrue(nextPageRes is ApiResult.Success)
        assertEquals("chanVid0001", (nextPageRes as ApiResult.Success).data.videos.first().id)

        val rssFallbackRes = repo.getChannelVideosTab(
            prefs = UserPreferences(preferredProvider = ApiProviderType.PIPED, autoFailover = true),
            channel = com.tkofficial.youfaa.core.model.Channel(
                id = "UC_RSS_FALLBACK",
                name = "RSS Creator",
                provider = ApiProviderType.PIPED,
            ),
            tab = com.tkofficial.youfaa.core.model.ChannelTabType.VIDEOS,
            pinnedInstanceUrl = null,
        )
        assertTrue(rssFallbackRes is ApiResult.Success)
        val rssVideos = (rssFallbackRes as ApiResult.Success).data.videos
        assertEquals(1, rssVideos.size)
        assertEquals("rssVid00001", rssVideos.first().id)
        assertEquals("RSS Channel Upload & More", rssVideos.first().title)
    }

    @Test
    fun `resolveDownloadableVideo fetches direct streams when passed a summary video`() = runBlocking {
        val interceptor = Interceptor { chain ->
            val req = chain.request()
            val body = if (req.url.encodedPath.startsWith("/streams/")) {
                """
                {
                  "title": "Resolved Video",
                  "uploader": "Creator",
                  "duration": 120,
                  "videoStreams": [
                    {"url": "https://cdn.example.com/360.mp4", "quality": "360p", "mimeType": "video/mp4", "videoOnly": false, "bitrate": 400000}
                  ],
                  "audioStreams": [
                    {"url": "https://cdn.example.com/aud.m4a", "quality": "128kbps", "mimeType": "audio/mp4", "bitrate": 128000}
                  ]
                }
                """.trimIndent()
            } else {
                "{}"
            }
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        val http = YouFaaHttpClient(OkHttpClient.Builder().addInterceptor(interceptor).build())
        val piped = PipedApiService(http)
        val invidious = InvidiousApiService(http)
        val monitor = object : NetworkStatusMonitor { override fun isOnline(): Boolean = true }
        val instanceRepo = ApiInstanceRepository(InstanceDiscoveryRepository(http), InstanceHealthChecker(piped, invidious), monitor)
        val router = ProviderRouter(instanceRepo, RateLimitHandler(), monitor)
        val repo = UnifiedVideoRepository(piped, invidious, router, RequestCache(), httpClient = http)

        val summaryOnly = com.tkofficial.youfaa.core.model.Video(id = "dQw4w9WgXcQ", title = "Summary Only")
        val resolved = repo.resolveDownloadableVideo(
            prefs = UserPreferences(
                preferredProvider = ApiProviderType.PIPED,
                manualInstanceUrl = "https://api.piped.private.coffee",
                autoFailover = false,
            ),
            video = summaryOnly,
        )
        assertTrue(resolved.videoStreams.any { !it.videoOnly })
        assertTrue(resolved.audioStreams.isNotEmpty())
    }
}
