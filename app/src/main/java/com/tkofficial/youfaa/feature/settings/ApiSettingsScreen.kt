package com.tkofficial.youfaa.feature.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalAppPreferences
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.InstanceHealthStatus
import com.tkofficial.youfaa.core.model.PreferredVideoQuality
import com.tkofficial.youfaa.core.model.ProviderInstance
import com.tkofficial.youfaa.core.network.UrlValidator
import com.tkofficial.youfaa.core.ui.components.PulsingRippleLoader
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.SoftSwitch
import com.tkofficial.youfaa.core.ui.components.ThemeChip
import com.tkofficial.youfaa.core.ui.components.YouFaaLoaderSize
import com.tkofficial.youfaa.core.util.ShareHelper
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApiSettingsScreen(
    instances: List<ProviderInstance>,
    activeInstance: ProviderInstance?,
    lastHealthCheckEpochMs: Long?,
    lastDiscoveryError: String?,
    isProbing: Boolean,
    cacheEntryCount: Int,
    onBack: () -> Unit,
    onSelectProvider: (ApiProviderType) -> Unit,
    onSelectManualInstance: (String?) -> Unit,
    onSetAutoFailover: (Boolean) -> Unit,
    onSetAutoplayNext: (Boolean) -> Unit,
    onSetDataSaver: (Boolean) -> Unit,
    onSelectPreferredQuality: (PreferredVideoQuality) -> Unit = {},
    onSetBackgroundAudio: (Boolean) -> Unit = {},
    onSetAudioOnlyMode: (Boolean) -> Unit = {},
    onSelectRegion: (String) -> Unit,
    onRefreshAndProbe: () -> Unit,
    onClearCache: () -> Unit,
    onRefreshCacheCount: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    val prefs = LocalAppPreferences.current
    val context = LocalContext.current

    var customUrlInput by remember(prefs.manualInstanceUrl) {
        mutableStateOf(prefs.manualInstanceUrl.orEmpty())
    }
    var customUrlError by remember { mutableStateOf(false) }

    val regions = listOf("US", "GB", "IN", "BD", "CA", "DE", "JP", "BR")

    LaunchedEffect(Unit) {
        onRefreshCacheCount()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = dimens.contentMaxWidth)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(dimens.md),
            verticalArrangement = Arrangement.spacedBy(dimens.md),
        ) {
            item(key = "api_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                ) {
                    SoftIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_icon),
                        onClick = onBack,
                        modifier = Modifier.testTag("api_settings_back"),
                    )
                    Text(
                        text = stringResource(R.string.api_settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                }
            }

            item(key = "api_provider_pick") {
                SoftCard {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Text(
                            text = stringResource(R.string.api_preferred_provider),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                            ApiProviderType.entries.forEach { provider ->
                                ThemeChip(
                                    label = provider.displayName,
                                    selected = prefs.preferredProvider == provider,
                                    onClick = { onSelectProvider(provider) },
                                    modifier = Modifier.testTag("provider_chip_${provider.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "api_diagnostics") {
                SoftCard(elevated = true) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = null,
                                    tint = colors.primary,
                                )
                                Text(
                                    text = stringResource(R.string.api_active_diagnostics),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                )
                            }
                            if (isProbing) {
                                PulsingRippleLoader(size = YouFaaLoaderSize.SMALL)
                            }
                        }
                        val activeLabel = activeInstance?.let {
                            val statusText = stringResource(healthStatusLabelRes(it.healthStatus))
                            "${it.provider.displayName} · ${it.baseUrl} · $statusText" +
                                (it.latencyMs?.let { ms -> " (${ms}ms)" } ?: "")
                        } ?: stringResource(R.string.api_no_active_instance)
                        Text(
                            text = activeLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                        )
                        lastHealthCheckEpochMs?.let { ts ->
                            val formatted = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(ts))
                            Text(
                                text = stringResource(R.string.api_last_checked, formatted),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                            )
                        }
                        if (!lastDiscoveryError.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.api_discovery_note, lastDiscoveryError),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.warning,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                        ) {
                            SoftButton(
                                text = stringResource(R.string.api_refresh_instances),
                                leadingIcon = Icons.Rounded.Refresh,
                                loading = isProbing,
                                loadingIndicator = {
                                    PulsingRippleLoader(
                                        size = YouFaaLoaderSize.SMALL,
                                        tint = colors.onPrimary,
                                    )
                                },
                                onClick = onRefreshAndProbe,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("api_probe_button"),
                            )
                            SoftButton(
                                text = stringResource(R.string.api_clear_cache, cacheEntryCount),
                                leadingIcon = Icons.Rounded.Cached,
                                variant = SoftButtonVariant.TONAL,
                                onClick = onClearCache,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("api_clear_cache_button"),
                            )
                        }
                    }
                }
            }

            item(key = "api_toggles") {
                SoftCard {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        ToggleRow(
                            title = stringResource(R.string.api_auto_failover),
                            description = stringResource(R.string.api_auto_failover_desc),
                            checked = prefs.autoFailover,
                            onCheckedChange = onSetAutoFailover,
                        )
                        ToggleRow(
                            title = stringResource(R.string.api_autoplay_next),
                            description = stringResource(R.string.api_autoplay_next_desc),
                            checked = prefs.autoplayNext,
                            onCheckedChange = onSetAutoplayNext,
                        )
                        ToggleRow(
                            title = stringResource(R.string.api_data_saver),
                            description = stringResource(R.string.api_data_saver_desc),
                            checked = prefs.dataSaver,
                            onCheckedChange = onSetDataSaver,
                        )
                        ToggleRow(
                            title = stringResource(R.string.api_background_audio),
                            description = stringResource(R.string.api_background_audio_desc),
                            checked = prefs.backgroundAudioEnabled,
                            onCheckedChange = onSetBackgroundAudio,
                            testTag = "api_background_audio_switch",
                        )
                        ToggleRow(
                            title = stringResource(R.string.api_audio_only_mode),
                            description = stringResource(R.string.api_audio_only_mode_desc),
                            checked = prefs.audioOnlyMode,
                            onCheckedChange = onSetAudioOnlyMode,
                            testTag = "api_audio_only_switch",
                        )
                    }
                }
            }

            item(key = "api_preferred_quality") {
                SoftCard {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Text(
                            text = stringResource(R.string.api_preferred_quality),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                            verticalArrangement = Arrangement.spacedBy(dimens.xs),
                        ) {
                            PreferredVideoQuality.entries.forEach { quality ->
                                ThemeChip(
                                    label = stringResource(quality.labelRes),
                                    selected = prefs.preferredQuality == quality,
                                    onClick = { onSelectPreferredQuality(quality) },
                                    modifier = Modifier.testTag("quality_pref_${quality.storageKey}"),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "api_region") {
                SoftCard {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Text(
                            text = stringResource(R.string.api_region_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                            verticalArrangement = Arrangement.spacedBy(dimens.xs),
                        ) {
                            regions.forEach { code ->
                                ThemeChip(
                                    label = code,
                                    selected = prefs.regionCode == code,
                                    onClick = { onSelectRegion(code) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "api_custom_instance") {
                val savedMsg = stringResource(
                    R.string.api_custom_instance_saved,
                    UrlValidator.normalizeHttpsBaseUrl(customUrlInput).orEmpty(),
                )
                val resetMsg = stringResource(R.string.api_custom_instance_reset)
                SoftCard {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Text(
                            text = stringResource(R.string.api_custom_instance_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        OutlinedTextField(
                            value = customUrlInput,
                            onValueChange = {
                                customUrlInput = it
                                customUrlError = false
                            },
                            placeholder = { Text(stringResource(R.string.api_custom_instance_hint)) },
                            isError = customUrlError,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("api_custom_instance_input"),
                        )
                        if (customUrlError) {
                            Text(
                                text = stringResource(R.string.api_custom_instance_invalid),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.error,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                        ) {
                            SoftButton(
                                text = stringResource(R.string.action_apply),
                                onClick = {
                                    val normalized = UrlValidator.normalizeHttpsBaseUrl(customUrlInput)
                                    if (normalized == null) {
                                        customUrlError = true
                                    } else {
                                        customUrlError = false
                                        customUrlInput = normalized
                                        onSelectManualInstance(normalized)
                                        onShowMessage(savedMsg)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("api_custom_instance_apply"),
                            )
                            if (prefs.manualInstanceUrl != null || customUrlInput.isNotBlank()) {
                                SoftButton(
                                    text = stringResource(R.string.action_clear),
                                    variant = SoftButtonVariant.SECONDARY,
                                    onClick = {
                                        customUrlInput = ""
                                        customUrlError = false
                                        onSelectManualInstance(null)
                                        onShowMessage(resetMsg)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("api_custom_instance_clear"),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "api_instance_list_header") {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.xs)) {
                    Text(
                        text = stringResource(R.string.api_auto_instance),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    SoftButton(
                        text = stringResource(R.string.api_auto_instance),
                        onClick = { onSelectManualInstance(null) },
                        variant = if (prefs.manualInstanceUrl == null) SoftButtonVariant.PRIMARY else SoftButtonVariant.SECONDARY,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            items(instances, key = { it.baseUrl }) { instance ->
                val selected = prefs.manualInstanceUrl == instance.baseUrl
                val targetStatusColor = when (instance.healthStatus) {
                    InstanceHealthStatus.HEALTHY -> colors.success
                    InstanceHealthStatus.DEGRADED, InstanceHealthStatus.RATE_LIMITED -> colors.warning
                    InstanceHealthStatus.UNREACHABLE -> colors.error
                    InstanceHealthStatus.UNKNOWN -> colors.textSecondary
                }
                val statusColor by animateColorAsState(
                    targetValue = targetStatusColor,
                    animationSpec = motion.colorSpec(),
                    label = "instance_health_color",
                )
                val statusIcon = when (instance.healthStatus) {
                    InstanceHealthStatus.HEALTHY -> Icons.Rounded.CheckCircle
                    InstanceHealthStatus.DEGRADED -> Icons.Rounded.WarningAmber
                    InstanceHealthStatus.RATE_LIMITED -> Icons.Rounded.Speed
                    InstanceHealthStatus.UNREACHABLE -> Icons.Rounded.ErrorOutline
                    InstanceHealthStatus.UNKNOWN -> Icons.Rounded.HelpOutline
                }
                SoftCard(
                    elevated = selected,
                    onClick = {
                        onSelectProvider(instance.provider)
                        onSelectManualInstance(instance.baseUrl)
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "${instance.provider.displayName} · ${instance.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) colors.primary else colors.textPrimary,
                            )
                            Text(
                                text = instance.baseUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(healthStatusLabelRes(instance.healthStatus)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                )
                            }
                            instance.latencyMs?.let { ms ->
                                Text(
                                    text = "${ms}ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "api_docs_links") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                ) {
                    SoftButton(
                        text = stringResource(R.string.api_docs_piped),
                        leadingIcon = Icons.Rounded.OpenInNew,
                        variant = SoftButtonVariant.SECONDARY,
                        onClick = { ShareHelper.openExternalHttpsUrl(context, "https://docs.piped.video/") },
                        modifier = Modifier.weight(1f),
                    )
                    SoftButton(
                        text = stringResource(R.string.api_docs_invidious),
                        leadingIcon = Icons.Rounded.OpenInNew,
                        variant = SoftButtonVariant.SECONDARY,
                        onClick = { ShareHelper.openExternalHttpsUrl(context, "https://docs.invidious.io/") },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        SoftSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
        )
    }
}

private fun healthStatusLabelRes(status: InstanceHealthStatus): Int = when (status) {
    InstanceHealthStatus.HEALTHY -> R.string.health_status_healthy
    InstanceHealthStatus.DEGRADED -> R.string.health_status_degraded
    InstanceHealthStatus.RATE_LIMITED -> R.string.health_status_rate_limited
    InstanceHealthStatus.UNREACHABLE -> R.string.health_status_unreachable
    InstanceHealthStatus.UNKNOWN -> R.string.health_status_unknown
}
