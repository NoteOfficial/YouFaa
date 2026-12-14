package com.tkofficial.youfaa.core.model

import androidx.annotation.StringRes
import com.example.R

enum class EmptyReason(
    @StringRes val titleRes: Int,
    @StringRes val messageRes: Int,
) {
    DEFAULT(R.string.state_empty_title, R.string.state_empty_message),
    HOME_FEED(R.string.home_empty_title, R.string.home_empty_subtitle),
    SHORTS_FEED(R.string.shorts_empty_title, R.string.shorts_empty_subtitle),
    EXPLORE_FEED(R.string.explore_empty_title, R.string.explore_empty_subtitle),
    SEARCH(R.string.search_empty_title, R.string.search_empty_subtitle),
    LIBRARY(R.string.library_empty_title, R.string.library_empty_subtitle),
}

sealed class AppFailure(
    @StringRes val titleRes: Int,
    @StringRes val messageRes: Int,
    val retryable: Boolean,
    val diagnosticTag: String,
) {
    data object NoNetwork : AppFailure(
        titleRes = R.string.state_no_network_title,
        messageRes = R.string.state_no_network_message,
        retryable = true,
        diagnosticTag = "no_network",
    )

    data object Timeout : AppFailure(
        titleRes = R.string.state_timeout_title,
        messageRes = R.string.state_timeout_message,
        retryable = true,
        diagnosticTag = "timeout",
    )

    data object ProviderUnavailable : AppFailure(
        titleRes = R.string.state_provider_unavailable_title,
        messageRes = R.string.state_provider_unavailable_message,
        retryable = true,
        diagnosticTag = "provider_unavailable",
    )

    data object RateLimited : AppFailure(
        titleRes = R.string.state_rate_limited_title,
        messageRes = R.string.state_rate_limited_message,
        retryable = true,
        diagnosticTag = "rate_limited",
    )

    data object InvalidResponse : AppFailure(
        titleRes = R.string.state_invalid_response_title,
        messageRes = R.string.state_invalid_response_message,
        retryable = true,
        diagnosticTag = "invalid_response",
    )

    data object ContentUnavailable : AppFailure(
        titleRes = R.string.state_content_unavailable_title,
        messageRes = R.string.state_content_unavailable_message,
        retryable = false,
        diagnosticTag = "content_unavailable",
    )

    data object OfflineLocalOnly : AppFailure(
        titleRes = R.string.state_offline_local_title,
        messageRes = R.string.state_offline_local_message,
        retryable = true,
        diagnosticTag = "offline_local_only",
    )

    data object AuthRequired : AppFailure(
        titleRes = R.string.state_auth_required_title,
        messageRes = R.string.state_auth_required_message,
        retryable = true,
        diagnosticTag = "auth_required",
    )
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Empty(val reason: EmptyReason = EmptyReason.DEFAULT) : UiState<Nothing>
    data class Error(val failure: AppFailure) : UiState<Nothing>
}
