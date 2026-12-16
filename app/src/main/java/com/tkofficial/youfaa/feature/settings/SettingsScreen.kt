package com.tkofficial.youfaa.feature.settings

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalAppPreferences
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.YouFaaPalettes
import com.tkofficial.youfaa.core.model.AppLanguage
import com.tkofficial.youfaa.core.model.AppThemeId
import com.tkofficial.youfaa.core.model.ThemeMode
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.SoftSwitch
import com.tkofficial.youfaa.core.ui.components.ThemeChip
import com.tkofficial.youfaa.feature.you.openExternalLink

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onSelectTheme: (AppThemeId) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetBackgroundAudio: (Boolean) -> Unit = {},
    onSetAudioOnlyMode: (Boolean) -> Unit = {},
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val prefs = LocalAppPreferences.current
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val previewDark = when (prefs.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = dimens.contentMaxWidth)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("settings_list"),
            contentPadding = PaddingValues(dimens.md),
            verticalArrangement = Arrangement.spacedBy(dimens.md),
        ) {
            item(key = "settings_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                ) {
                    SoftIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_icon),
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    )
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                    )
                }
            }

            item(key = "settings_api_shortcut") {
                SoftCard(
                    onClick = onOpenApiSettings,
                    modifier = Modifier.testTag("settings_open_api_card"),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.xxs)) {
                        Text(
                            text = stringResource(R.string.you_api_card_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = stringResource(R.string.you_api_card_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            item(key = "settings_themes") {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                    Text(
                        text = stringResource(R.string.settings_section_theme),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    AppThemeId.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            pair.forEach { themeId ->
                                val previewTokens = YouFaaPalettes.resolve(themeId, previewDark)
                                val selected = prefs.themeId == themeId
                                val themeName = stringResource(themeId.labelRes)
                                SoftCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_card_${themeId.storageKey}"),
                                    elevated = selected,
                                    contentPadding = PaddingValues(dimens.sm),
                                    onClick = { onSelectTheme(themeId) },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(previewTokens.background)
                                                    .border(1.dp, previewTokens.outline, CircleShape),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(previewTokens.card)
                                                    .border(1.dp, previewTokens.outline, CircleShape),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(previewTokens.primary),
                                            )
                                        }
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(dimens.xs))
                                    Text(
                                        text = themeName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) colors.primary else colors.textPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "settings_mode") {
                SoftCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Text(
                            text = stringResource(R.string.settings_section_mode),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                            verticalArrangement = Arrangement.spacedBy(dimens.xs),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val icon = when (mode) {
                                    ThemeMode.SYSTEM -> Icons.Rounded.SettingsBrightness
                                    ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                    ThemeMode.DARK -> Icons.Rounded.DarkMode
                                }
                                ThemeChip(
                                    label = stringResource(mode.labelRes),
                                    selected = prefs.themeMode == mode,
                                    onClick = { onSelectThemeMode(mode) },
                                    leadingIcon = icon,
                                    modifier = Modifier.testTag("mode_chip_${mode.storageKey}"),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "settings_language") {
                SoftCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Text(
                            text = stringResource(R.string.settings_section_language),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                            verticalArrangement = Arrangement.spacedBy(dimens.xs),
                        ) {
                            AppLanguage.entries.forEach { language ->
                                ThemeChip(
                                    label = stringResource(language.labelRes),
                                    selected = prefs.language == language,
                                    onClick = { onSelectLanguage(language) },
                                    modifier = Modifier.testTag("language_chip_${language.storageKey}"),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "settings_motion") {
                SoftCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Text(
                            text = stringResource(R.string.settings_section_motion),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_reduce_motion_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.settings_reduce_motion_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            SoftSwitch(
                                checked = prefs.reduceMotion,
                                onCheckedChange = onSetReduceMotion,
                                modifier = Modifier.testTag("settings_reduce_motion_switch"),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.divider),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_haptics_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.settings_haptics_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            SoftSwitch(
                                checked = prefs.hapticsEnabled,
                                onCheckedChange = onSetHapticsEnabled,
                                modifier = Modifier.testTag("settings_haptics_switch"),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.divider),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.api_background_audio),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.api_background_audio_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            SoftSwitch(
                                checked = prefs.backgroundAudioEnabled,
                                onCheckedChange = onSetBackgroundAudio,
                                modifier = Modifier.testTag("settings_background_audio_switch"),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.divider),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.api_audio_only_mode),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(R.string.api_audio_only_mode_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                )
                            }
                            SoftSwitch(
                                checked = prefs.audioOnlyMode,
                                onCheckedChange = onSetAudioOnlyMode,
                                modifier = Modifier.testTag("settings_audio_only_switch"),
                            )
                        }
                    }
                }
            }

            item(key = "settings_about") {
                SoftCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Text(
                            text = stringResource(R.string.settings_section_about),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.youfaa_brand_logo),
                                contentDescription = stringResource(R.string.cd_profile_logo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${stringResource(R.string.app_name)} · ${stringResource(R.string.app_version_label)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.primary,
                                )
                                Text(
                                    text = "${stringResource(R.string.developer_name)} · ${stringResource(R.string.brand_name)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_disclaimer),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            SoftButton(
                                text = stringResource(R.string.action_support_email),
                                onClick = {
                                    openExternalLink(
                                        context = context,
                                        uri = "mailto:tkofficial68@gmail.com",
                                        action = Intent.ACTION_SENDTO,
                                        onError = { onShowToast("tkofficial68@gmail.com") },
                                    )
                                },
                                variant = SoftButtonVariant.TONAL,
                                leadingIcon = Icons.Rounded.Email,
                                modifier = Modifier.weight(1f),
                            )
                            SoftButton(
                                text = stringResource(R.string.action_support_telegram),
                                onClick = {
                                    openExternalLink(
                                        context = context,
                                        uri = "https://t.me/tkParsonalChatBot",
                                        action = Intent.ACTION_VIEW,
                                        onError = { onShowToast("https://t.me/tkParsonalChatBot") },
                                    )
                                },
                                variant = SoftButtonVariant.SECONDARY,
                                leadingIcon = Icons.AutoMirrored.Rounded.Send,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
