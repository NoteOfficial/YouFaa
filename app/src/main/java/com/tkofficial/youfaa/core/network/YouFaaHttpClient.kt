package com.tkofficial.youfaa.core.network

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class YouFaaHttpClient(
    val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    val json: Json = defaultJson(),
    private val customAuthHeadersProvider: (HttpUrl) -> Map<String, String> = { emptyMap() },
) {
    suspend fun getString(
        url: HttpUrl,
        provider: ApiProviderType? = null,
        instanceBaseUrl: String? = null,
        endpointLabel: String = url.encodedPath,
        extraHeaders: Map<String, String> = emptyMap(),
    ): ApiResult<String> {
        if (!url.isHttps) {
            return ApiResult.Failure(AppError.InvalidRequest("Only HTTPS endpoints are permitted"))
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/markdown;q=0.9, */*;q=0.8")
            .header("User-Agent", MOBILE_CHROME_USER_AGENT)
            .get()

        extraHeaders.forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank()) {
                reqBuilder.header(key, value)
            }
        }

        customAuthHeadersProvider(url).forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank() &&
                (key.equals("Authorization", ignoreCase = true) || key.equals("X-API-Key", ignoreCase = true))
            ) {
                reqBuilder.header(key, value)
            }
        }
        return executeStringCall(
            request = reqBuilder.build(),
            url = url,
            provider = provider,
            instanceBaseUrl = instanceBaseUrl,
            endpointLabel = endpointLabel,
        )
    }

    suspend fun postJson(
        url: HttpUrl,
        jsonBody: String,
        provider: ApiProviderType? = null,
        instanceBaseUrl: String? = null,
        endpointLabel: String = url.encodedPath,
        extraHeaders: Map<String, String> = emptyMap(),
    ): ApiResult<String> {
        if (!url.isHttps) {
            return ApiResult.Failure(AppError.InvalidRequest("Only HTTPS endpoints are permitted"))
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", MOBILE_CHROME_USER_AGENT)
            .post(jsonBody.toRequestBody(mediaType))

        extraHeaders.forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank()) {
                reqBuilder.header(key, value)
            }
        }

        return executeStringCall(
            request = reqBuilder.build(),
            url = url,
            provider = provider,
            instanceBaseUrl = instanceBaseUrl,
            endpointLabel = endpointLabel,
        )
    }

    private suspend fun executeStringCall(
        request: Request,
        url: HttpUrl,
        provider: ApiProviderType?,
        instanceBaseUrl: String?,
        endpointLabel: String,
    ): ApiResult<String> {
        return suspendCancellableCoroutine { continuation ->
            val call = okHttpClient.newCall(request)
            continuation.invokeOnCancellation {
                call.cancel()
            }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (continuation.isCancelled) return
                        continuation.resume(
                            ApiResult.Failure(
                                ApiErrorMapper.mapThrowable(e, instanceBaseUrl ?: url.host),
                            ),
                        )
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use { res ->
                            val bodyText = runCatching { res.body?.string().orEmpty() }.getOrDefault("")
                            if (!res.isSuccessful) {
                                val error = ApiErrorMapper.mapHttpError(
                                    statusCode = res.code,
                                    instanceUrl = instanceBaseUrl ?: "https://${url.host}",
                                    endpoint = endpointLabel,
                                    retryAfterHeader = res.header("Retry-After"),
                                    bodySnippet = bodyText.take(300),
                                )
                                continuation.resume(ApiResult.Failure(error))
                                return
                            }
                            if (bodyText.isBlank()) {
                                continuation.resume(
                                    ApiResult.Failure(AppError.InvalidResponse("Empty response body")),
                                )
                                return
                            }
                            continuation.resume(
                                ApiResult.Success(
                                    data = bodyText,
                                    provider = provider,
                                    instanceUrl = instanceBaseUrl,
                                ),
                            )
                        }
                    }
                },
            )
        }
    }

    inline fun <reified T> decodeJson(raw: String): ApiResult<T> {
        val trimmed = raw.trimStart()
        if (trimmed.startsWith("<")) {
            return ApiResult.Failure(
                AppError.ProviderUnavailable(httpCode = null),
            )
        }
        return try {
            ApiResult.Success(json.decodeFromString<T>(raw))
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            ApiResult.Failure(ApiErrorMapper.mapThrowable(t))
        }
    }

    companion object {
        const val MOBILE_CHROME_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun defaultJson(): Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(false)
            .build()
    }
}
