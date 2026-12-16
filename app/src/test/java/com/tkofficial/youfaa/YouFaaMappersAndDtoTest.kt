package com.tkofficial.youfaa

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.AppFailure
import com.tkofficial.youfaa.core.model.ChannelTabType
import com.tkofficial.youfaa.core.model.InstanceHealthStatus
import com.tkofficial.youfaa.core.network.InnertubeFallbackExtractor
import com.tkofficial.youfaa.core.network.InstanceDiscoveryRepository
import com.tkofficial.youfaa.core.network.UrlValidator
import com.tkofficial.youfaa.core.network.YouFaaHttpClient
import com.tkofficial.youfaa.core.network.dto.InvidiousChannelDto
import com.tkofficial.youfaa.core.network.dto.InvidiousCommentsResponseDto
import com.tkofficial.youfaa.core.network.dto.InvidiousVideoDetailDto
import com.tkofficial.youfaa.core.network.dto.PipedChannelResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedSearchResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedStreamsResponseDto
import com.tkofficial.youfaa.core.network.dto.PipedPlaylistResponseDto
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import com.tkofficial.youfaa.core.network.mapper.ResponseMappers
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouFaaMappersAndDtoTest {

    private val json = YouFaaHttpClient.defaultJson()

    @Test
    fun `url validator normalizes https base urls and prevents double slashes`() {
        assertEquals("https://api.piped.private.coffee", UrlValidator.normalizeHttpsBaseUrl("https://api.piped.private.coffee///"))
        assertNull(UrlValidator.normalizeHttpsBaseUrl("http://insecure.example.com"))
        assertNull(UrlValidator.normalizeHttpsBaseUrl("https://localhost:8080"))

        val built = UrlValidator.buildEndpointUrl(
            baseUrl = "https://invidious.f5.si/",
            pathSegments = listOf("/api/", "v1", "/trending"),
            queryParams = mapOf("region" to "US", "empty" to ""),
        )
        assertEquals("https://invidious.f5.si/api/v1/trending?region=US", built.toString())

        assertEquals(
            "https://api.piped.private.coffee/proxy/thumb.jpg",
            UrlValidator.resolveRelativeOrHttpsUrl("/proxy/thumb.jpg", "https://api.piped.private.coffee/"),
        )
    }

    @Test
    fun `url validator extracts and validates video channel and playlist ids`() {
        assertEquals("dQw4w9WgXcQ", UrlValidator.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", UrlValidator.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("abc123_XYZ", UrlValidator.extractVideoId("/shorts/abc123_XYZ"))
        assertEquals("UC_x5XG1OV2P6uZZ5FSM9Ttw", UrlValidator.extractChannelId("https://youtube.com/channel/UC_x5XG1OV2P6uZZ5FSM9Ttw"))
        assertEquals("PL1234567890", UrlValidator.extractPlaylistId("https://www.youtube.com/playlist?list=PL1234567890"))
        assertNull(UrlValidator.validateId("../evil/path"))
    }

    @Test
    fun `piped stream detail and search dto tolerate missing fields and preserve nextpage`() {
        val rawStreams = """
            {
              "title": "Sample Video",
              "uploader": "Channel Name",
              "uploaderUrl": "/channel/UC12345678",
              "duration": 185,
              "hls": "https://cdn.example.com/master.m3u8",
              "videoStreams": [
                {"url": "https://cdn.example.com/720p.mp4", "quality": "720p", "height": 720, "videoOnly": false},
                {"url": "https://cdn.example.com/1080p.mp4", "quality": "1080p", "height": 1080, "videoOnly": true}
              ],
              "audioStreams": [
                {"url": "https://cdn.example.com/audio.m4a", "bitrate": 128000, "audioTrackName": "English"}
              ],
              "subtitles": [
                {"url": "/captions/en.vtt", "code": "en", "name": "English", "mimeType": "text/vtt"}
              ],
              "unknownFutureField": {"nested": true}
            }
        """.trimIndent()
        val dto = json.decodeFromString<PipedStreamsResponseDto>(rawStreams)
        val mapped = ResponseMappers.mapPipedStreamDetail("vid12345", dto, "https://api.piped.private.coffee")
        assertNotNull(mapped)
        assertEquals("Sample Video", mapped!!.title)
        assertEquals("UC12345678", mapped.channelId)
        assertTrue(mapped.hasPlayableMedia)
        assertEquals(2, mapped.videoStreams.size)
        assertEquals(1, mapped.audioStreams.size)
        assertEquals("https://api.piped.private.coffee/captions/en.vtt", mapped.captions.first().url)

        val searchDto = json.decodeFromString<PipedSearchResponseDto>(
            """{"items":[{"url":"/watch?v=abc1234","title":"Test","type":"stream","duration":42}],"nextpage":"{\"token\":\"opaque\"}"}""",
        )
        val searchPage = ResponseMappers.mapPipedSearchResponse(searchDto, "https://api.piped.private.coffee")
        assertEquals(1, searchPage.videos.size)
        assertTrue(searchPage.videos.first().isShort)
        assertEquals("""{"token":"opaque"}""", searchPage.nextPageToken)
    }

    @Test
    fun `invidious detail channel comments and markdown discovery parse cleanly`() {
        val invVideo = json.decodeFromString<InvidiousVideoDetailDto>(
            """
            {
              "videoId": "xyz98765",
              "title": "Invidious Sample",
              "author": "MR TK",
              "authorId": "UC_MKTK_01",
              "lengthSeconds": 300,
              "videoThumbnails": [{"url": "/vi/xyz98765/hqdefault.jpg", "width": 480}, {"url": "/vi/xyz98765/maxres.jpg", "width": 1280}],
              "formatStreams": [{"url": "https://invidious.f5.si/latest_version?id=xyz98765", "qualityLabel": "360p", "type": "video/mp4"}],
              "adaptiveFormats": [{"url": "https://invidious.f5.si/videoplayback?a=1", "type": "audio/webm; codecs=\"opus\"", "bitrate": "160000"}]
            }
            """.trimIndent(),
        )
        val mappedVideo = ResponseMappers.mapInvidiousVideoDetail("xyz98765", invVideo, "https://invidious.f5.si")!!
        assertEquals("https://invidious.f5.si/vi/xyz98765/maxres.jpg", mappedVideo.thumbnailUrl)
        assertEquals("https://invidious.f5.si/vi/xyz98765/hqdefault.jpg", mappedVideo.lowResThumbnailUrl)
        assertEquals(1, mappedVideo.audioStreams.size)

        val pipedChannel = json.decodeFromString<PipedChannelResponseDto>(
            """{"id":"UC_123","name":"Creator","tabs":[{"name":"shorts","data":"tabTokenShorts"}]}""",
        )
        val channel = ResponseMappers.mapPipedChannel("UC_123", pipedChannel, "https://api.piped.private.coffee")
        assertTrue(channel.supportedTabs.contains(ChannelTabType.SHORTS))
        assertEquals("tabTokenShorts", channel.pipedTabTokens[ChannelTabType.SHORTS])

        val invComments = json.decodeFromString<InvidiousCommentsResponseDto>(
            """{"comments":[{"author":"Viewer","content":"Nice!","commentId":"c1","likeCount":4}],"continuation":"nextCont123"}""",
        )
        val commentsPage = ResponseMappers.mapInvidiousComments(invComments, "https://invidious.f5.si")
        assertEquals(1, commentsPage.comments.size)
        assertEquals("nextCont123", commentsPage.nextPageToken)

        val invChannel = json.decodeFromString<InvidiousChannelDto>(
            """{"authorId":"UC_INV_1","author":"Inv Chan","tabs":["shorts","playlists","community"]}""",
        )
        val mappedInvChan = ResponseMappers.mapInvidiousChannel("UC_INV_1", invChannel, "https://invidious.f5.si")
        assertTrue(mappedInvChan.supportedTabs.contains(ChannelTabType.COMMUNITY))

        val discovery = InstanceDiscoveryRepository(YouFaaHttpClient())
        val mdSample = """
            | Name | API URL | Locations |
            | --- | --- | --- |
            | [Private Coffee](https://piped.private.coffee) | https://api.piped.private.coffee/ | AT |
            | Example 2 | https://pipedapi.example.org | DE |
        """.trimIndent()
        val parsedMd = discovery.parsePipedMarkdown(mdSample)
        assertEquals(2, parsedMd.size)
        assertEquals("https://api.piped.private.coffee", parsedMd[0].baseUrl)
        assertEquals(ApiProviderType.PIPED, parsedMd[0].provider)

        val invListJson = """
            [
              ["invidious.f5.si", {"type": "https", "api": true, "uri": "https://invidious.f5.si", "region": "JP", "monitor": {"statusClass": "success"}}],
              ["onion.inv", {"type": "onion", "api": true}]
            ]
        """.trimIndent()
        val parsedInv = discovery.parseInvidiousInstancesJson(invListJson)
        assertEquals(1, parsedInv.size)
        assertEquals(InstanceHealthStatus.HEALTHY, parsedInv[0].healthStatus)
        assertEquals("JP", parsedInv[0].region)
    }

    @Test
    fun `api error mapper classifies 429 404 403 500 and html errors accurately`() {
        val rateLimited = ApiErrorMapper.mapHttpError(429, "https://a.test", "trending", retryAfterHeader = "20")
        assertTrue(rateLimited is AppError.RateLimited)
        assertEquals(20L, (rateLimited as AppError.RateLimited).retryAfterSeconds)
        assertEquals(AppFailure.RateLimited, ApiErrorMapper.toAppFailure(rateLimited))

        val unsupported = ApiErrorMapper.mapHttpError(404, "https://a.test", "/api/v1/channels/1/shorts")
        assertTrue(unsupported is AppError.UnsupportedEndpoint)
        assertFalse(unsupported.retryable)

        val proxyForbidden = ApiErrorMapper.mapHttpError(403, "https://a.test", "streams/1")
        assertTrue(proxyForbidden is AppError.ProviderUnavailable)

        val ageRestricted = ApiErrorMapper.mapHttpError(
            403,
            "https://a.test",
            "streams/1",
            bodySnippet = """{"error":"This video is age-restricted"}""",
        )
        assertTrue(ageRestricted is AppError.RestrictedContent)

        val serverErr = ApiErrorMapper.mapHttpError(502, "https://a.test", "trending")
        assertEquals(AppFailure.ProviderUnavailable, ApiErrorMapper.toAppFailure(serverErr))

        val htmlErr = ApiErrorMapper.mapHttpError(200, "https://a.test", "trending", bodySnippet = "<html>502 Bad Gateway</html>")
        assertTrue(htmlErr is AppError.ProviderUnavailable)

        assertEquals(AppError.Timeout, ApiErrorMapper.mapThrowable(SocketTimeoutException("timeout")))
        val dnsError = ApiErrorMapper.mapThrowable(UnknownHostException("offline"), "https://a.test")
        assertTrue(dnsError is AppError.ProviderUnavailable)
        assertTrue(ApiErrorMapper.mapThrowable(SerializationException("bad json")) is AppError.InvalidResponse)
    }

    @Test
    fun `discovery handles empty or malformed responses safely and enforces https external links`() {
        val discovery = InstanceDiscoveryRepository(YouFaaHttpClient())
        assertTrue(discovery.parsePipedMarkdown("").isEmpty())
        assertTrue(discovery.parsePipedMarkdown("no table here\nhttp://insecure.example").isEmpty())
        assertTrue(discovery.parseInvidiousInstancesJson("not valid json").isEmpty())
        assertTrue(discovery.parseInvidiousInstancesJson("""[["bad", {"type": "http", "uri": "http://bad.test"}]]""").isEmpty())

        assertTrue(UrlValidator.isSafeExternalHttpsUrl("https://t.me/tkParsonalChatBot"))
        assertFalse(UrlValidator.isSafeExternalHttpsUrl("http://insecure.example.com"))
        assertFalse(UrlValidator.isSafeExternalHttpsUrl("javascript:alert(1)"))
        assertNull(UrlValidator.buildVideoShareUrl("../../etc/passwd"))
        assertNull(UrlValidator.buildChannelShareUrl("invalid path/!"))
        assertNull(UrlValidator.buildPlaylistShareUrl("PL?bad"))
    }

    @Test
    fun `piped playlist mapper preserves opaque nextpage token and deduplicates stable video ids`() {
        val raw = """
            {
              "name": "Kotlin Talks",
              "uploader": "JetBrains",
              "videos": 20,
              "relatedStreams": [
                {"url": "/watch?v=vidA1111111", "title": "First", "type": "stream", "duration": 120},
                {"url": "/watch?v=vidA1111111", "title": "First Duplicate", "type": "stream", "duration": 120},
                {"url": "/watch?v=vidB2222222", "title": "Second", "type": "stream", "duration": 240}
              ],
              "nextpage": "{\"cursor\":\"abc%3D123\",\"page\":2}"
            }
        """.trimIndent()
        val dto = json.decodeFromString<PipedPlaylistResponseDto>(raw)
        val playlist = ResponseMappers.mapPipedPlaylist("PL12345", dto, "https://api.piped.private.coffee")
        assertEquals(2, playlist.videos.size)
        assertEquals(listOf("vidA1111111", "vidB2222222"), playlist.videos.map { it.id })
        assertEquals("""{"cursor":"abc%3D123","page":2}""", playlist.nextPageToken)
    }

    @Test
    fun `piped stream and playlist dtos handle boolean false for hls dash and nextpage`() {
        val rawStreams = """
            {
              "title": "Boolean Fields Video",
              "uploader": "Channel",
              "uploaderUrl": "/channel/UC12345678",
              "duration": 95,
              "hls": false,
              "dash": false,
              "videoStreams": [
                {"url": "https://cdn.example.com/720p.mp4", "quality": "720p", "height": 720, "videoOnly": false}
              ]
            }
        """.trimIndent()
        val streamsDto = json.decodeFromString<PipedStreamsResponseDto>(rawStreams)
        assertNull(streamsDto.hls)
        assertNull(streamsDto.dash)
        val mapped = ResponseMappers.mapPipedStreamDetail("vidFalse1", streamsDto, "https://api.piped.private.coffee")
        assertNotNull(mapped)
        assertNull(mapped!!.hlsUrl)
        assertNull(mapped.dashUrl)

        val playlistRaw = """
            {
              "name": "No Nextpage Boolean",
              "uploader": "Creator",
              "relatedStreams": [
                {"url": "/watch?v=vidC3333333", "title": "Item", "type": "stream", "duration": 100}
              ],
              "nextpage": false
            }
        """.trimIndent()
        val playlistDto = json.decodeFromString<PipedPlaylistResponseDto>(playlistRaw)
        assertNull(playlistDto.nextpage)
    }

    @Test
    fun `invidious shortVideo type is tagged as short even when duration is zero`() {
        val item = json.decodeFromString<com.tkofficial.youfaa.core.network.dto.InvidiousVideoItemDto>(
            """
            {
              "type": "shortVideo",
              "videoId": "shortId999",
              "title": "Quick Clip",
              "author": "Creator",
              "authorId": "UC_SHORT",
              "lengthSeconds": 0
            }
            """.trimIndent(),
        )
        val mapped = ResponseMappers.mapInvidiousVideoItem(item, "https://invidious.f5.si")
        assertNotNull(mapped)
        assertTrue(mapped!!.isShort)
    }

    @Test
    fun `api error mapper distinguishes 401 auth, 403 endpoint disabled, and 400 invidious socket reset`() {
        val authErr = ApiErrorMapper.mapHttpError(401, "https://private.test", "trending")
        assertTrue(authErr is AppError.AuthRequired)
        assertEquals(AppFailure.AuthRequired, ApiErrorMapper.toAppFailure(authErr))

        val disabledErr = ApiErrorMapper.mapHttpError(
            403,
            "https://inv.nadeko.net",
            "/api/v1/trending",
            bodySnippet = """{"error":"Endpoint disabled"}""",
        )
        assertTrue(disabledErr is AppError.UnsupportedEndpoint)

        val generic403Feed = ApiErrorMapper.mapHttpError(
            403,
            "https://yt.chocolatemoo53.com",
            "/api/v1/trending",
            bodySnippet = """{"error":"Forbidden"}""",
        )
        assertTrue(generic403Feed is AppError.ProviderUnavailable)

        val tcpReset = ApiErrorMapper.mapHttpError(
            400,
            "https://invidious.f5.si",
            "/api/v1/search",
            bodySnippet = """{"error":"TCPSocket Connection reset by peer"}""",
        )
        assertTrue(tcpReset is AppError.ProviderUnavailable)
    }

    @Test
    fun `discovery parses piped markdown without leading pipe and invidious array monitor safely`() {
        val discovery = InstanceDiscoveryRepository(YouFaaHttpClient())
        val noLeadingPipeMd = """
            Name | API URL | Locations | CDN
            --- | --- | --- | ---
            Private Coffee | https://api.piped.private.coffee/ | AT | No
            Example Mirror | https://pipedapi.example.net | US | Yes
        """.trimIndent()
        val pipedParsed = discovery.parsePipedMarkdown(noLeadingPipeMd)
        assertEquals(2, pipedParsed.size)
        assertEquals("https://api.piped.private.coffee", pipedParsed[0].baseUrl)
        assertEquals("https://pipedapi.example.net", pipedParsed[1].baseUrl)

        val emptyMonitorInvJson = """
            [
              ["inv.nadeko.net", {"type": "https", "api": true, "uri": "https://inv.nadeko.net", "region": "CL", "monitor": []}]
            ]
        """.trimIndent()
        val invParsed = discovery.parseInvidiousInstancesJson(emptyMonitorInvJson)
        assertEquals(1, invParsed.size)
        assertEquals("https://inv.nadeko.net", invParsed[0].baseUrl)
        assertEquals(InstanceHealthStatus.UNKNOWN, invParsed[0].healthStatus)
    }

    @Test
    fun `mappers normalize proxy thumbnails for 11-char canonical video ids and deprioritize 3gpp`() {
        val canonicalItem = json.decodeFromString<com.tkofficial.youfaa.core.network.dto.InvidiousVideoItemDto>(
            """
            {
              "videoId": "dQw4w9WgXcQ",
              "title": "Canonical Video",
              "author": "Artist",
              "authorId": "UCuAXFkgsw1L7xaCfnd5JJOw",
              "lengthSeconds": 212,
              "videoThumbnails": [
                {"url": "https://inv.nadeko.net/vi/dQw4w9WgXcQ/mqdefault.jpg", "width": 320, "height": 180}
              ]
            }
            """.trimIndent(),
        )
        val mappedCanonical = ResponseMappers.mapInvidiousVideoItem(canonicalItem, "https://inv.nadeko.net")!!
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", mappedCanonical.thumbnailUrl)

        val streamsDto = json.decodeFromString<PipedStreamsResponseDto>(
            """
            {
              "title": "Stream Filter Test",
              "uploader": "Channel",
              "duration": 180,
              "videoStreams": [
                {"url": "https://cdn.example.com/tiny.3gp", "quality": "144p", "height": 144, "mimeType": "video/3gpp", "videoOnly": false},
                {"url": "https://cdn.example.com/720p.mp4", "quality": "720p", "height": 720, "mimeType": "video/mp4", "videoOnly": false}
              ]
            }
            """.trimIndent(),
        )
        val detail = ResponseMappers.mapPipedStreamDetail("dQw4w9WgXcQ", streamsDto, "https://api.piped.private.coffee")!!
        assertEquals(1, detail.videoStreams.size)
        assertEquals("720p", detail.videoStreams.first().qualityLabel)
    }

    @Test
    fun `discovery fallback parsers handle upptime yml and libredirect json`() {
        val discovery = InstanceDiscoveryRepository(YouFaaHttpClient())
        val upptimeYml = """
            sites:
              - name: Private Coffee
                url: https://api.piped.private.coffee/healthcheck
              - name: Ducks Party
                url: https://pipedapi.ducks.party/healthcheck
              - name: Frontend Skip
                url: https://piped.video/healthcheck
        """.trimIndent()
        val pipedParsed = discovery.parsePipedUpptimeYml(upptimeYml)
        assertEquals(2, pipedParsed.size)
        assertEquals("https://api.piped.private.coffee", pipedParsed[0].baseUrl)
        assertEquals("https://pipedapi.ducks.party", pipedParsed[1].baseUrl)

        val libRedirectJson = """
            {
              "invidious": {
                "clearnet": [
                  "https://inv.nadeko.net",
                  "http://insecure.invidious.test",
                  "https://invidious.nerdvpn.de/"
                ]
              }
            }
        """.trimIndent()
        val invParsed = discovery.parseLibRedirectInvidiousJson(libRedirectJson)
        assertEquals(2, invParsed.size)
        assertEquals(listOf("https://inv.nadeko.net", "https://invidious.nerdvpn.de"), invParsed.map { it.baseUrl })
    }

    @Test
    fun `innertube fallback parser propagates user agent headers onto video and streams`() {
        val extractor = InnertubeFallbackExtractor(YouFaaHttpClient())
        val ua = "com.google.android.apps.youtube.vr.oculus/1.61.48"
        val rawPlayerJson = """
            {
              "playabilityStatus": {"status": "OK"},
              "videoDetails": {
                "videoId": "dQw4w9WgXcQ",
                "title": "Sample Track",
                "author": "Artist",
                "channelId": "UCuAXFkgsw1L7xaCfnd5JJOw",
                "lengthSeconds": "212",
                "viewCount": "1000"
              },
              "streamingData": {
                "formats": [
                  {"url": "https://rr1.googlevideo.com/videoplayback?itag=18", "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "height": 360, "width": 640, "qualityLabel": "360p", "bitrate": 500000}
                ],
                "adaptiveFormats": [
                  {"url": "https://rr1.googlevideo.com/videoplayback?itag=140", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 128000}
                ]
              }
            }
        """.trimIndent()
        val parsed = extractor.parsePlayerJson("dQw4w9WgXcQ", rawPlayerJson, userAgent = ua)
        assertNotNull(parsed)
        assertEquals(ua, parsed!!.httpHeaders["User-Agent"])
        assertEquals(ua, parsed.videoStreams.first().httpHeaders["User-Agent"])
        assertEquals(ua, parsed.audioStreams.first().httpHeaders["User-Agent"])
    }
}
