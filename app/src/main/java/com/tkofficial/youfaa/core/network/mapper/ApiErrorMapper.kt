package com.tkofficial.youfaa.core.network.mapper

import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.AppFailure
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.serialization.SerializationException

object ApiErrorMapper {

    fun mapHttpError(
        statusCode: Int,
        instanceUrl: String,
        endpoint: String,
        retryAfterHeader: String? = null,
        bodySnippet: String? = null,
    ): AppError {
        val lowerBody = bodySnippet.orEmpty().lowercase()
        return when (statusCode) {
            429 -> AppError.RateLimited(retryAfterSeconds = retryAfterHeader?.trim()?.toLongOrNull())
            404 -> {
                if (lowerBody.contains("not found") || lowerBody.contains("video unavailable") ||
                    lowerBody.contains("does not exist")
                ) {
                    AppError.ContentNotFound
                } else if (endpoint.contains("shorts") || endpoint.contains("captions") ||
                    endpoint.contains("mixes") || endpoint.contains("community") ||
                    endpoint.contains("popular") || endpoint.contains("hashtag") ||
                    endpoint.contains("resolveurl") || endpoint.contains("tabs")
                ) {
                    AppError.UnsupportedEndpoint(endpoint)
                } else {
                    AppError.ContentNotFound
                }
            }
            403, 451 -> AppError.RestrictedContent(
                reason = if (statusCode == 451) "Content unavailable in this region" else "Access restricted by provider",
            )
            400, 422 -> AppError.InvalidRequest("Invalid parameters for $endpoint")
            501 -> AppError.UnsupportedEndpoint(endpoint)
            in 500..599 -> AppError.ProviderUnavailable(instanceUrl = instanceUrl, httpCode = statusCode)
            else -> AppError.ProviderUnavailable(instanceUrl = instanceUrl, httpCode = statusCode)
        }
    }

    fun mapThrowable(throwable: Throwable, instanceUrl: String? = null): AppError {
        return when (throwable) {
            is SocketTimeoutException -> AppError.Timeout
            is UnknownHostException -> AppError.ProviderUnavailable(instanceUrl = instanceUrl)
            is SSLException -> AppError.ProviderUnavailable(instanceUrl = instanceUrl)
            is SerializationException -> AppError.InvalidResponse("Unexpected JSON structure")
            is IOException -> AppError.ProviderUnavailable(instanceUrl = instanceUrl)
            else -> AppError.InvalidResponse(throwable.javaClass.simpleName)
        }
    }

    fun toAppFailure(error: AppError): AppFailure {
        return when (error) {
            AppError.NoNetwork -> AppFailure.NoNetwork
            AppError.Timeout -> AppFailure.Timeout
            is AppError.RateLimited -> AppFailure.RateLimited
            is AppError.ProviderUnavailable -> AppFailure.ProviderUnavailable
            is AppError.InvalidResponse -> AppFailure.InvalidResponse
            AppError.ContentNotFound,
            is AppError.RestrictedContent,
            is AppError.UnsupportedEndpoint,
            is AppError.InvalidRequest -> AppFailure.ContentUnavailable
        }
    }
}
