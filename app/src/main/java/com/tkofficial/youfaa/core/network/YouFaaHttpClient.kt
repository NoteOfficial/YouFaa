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
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

class YouFaaHttpClient(
    val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    val json: Json = defaultJson(),
) {
    suspend fun getString(
        url: HttpUrl,
        provider: ApiProviderType? = null,
        instanceBaseUrl: String? = null,
        endpointLabel: String = url.encodedPath,
    ): ApiResult<String> {
        if (!url.isHttps) {
            return ApiResult.Failure(AppError.InvalidRequest("Only HTTPS endpoints are permitted"))
        }

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/markdown;q=0.9, */*;q=0.8")
            .header("User-Agent", "YouFaa/1.6.8 (Android; TK OFFICIAL)")
            .get()
            .build()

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
