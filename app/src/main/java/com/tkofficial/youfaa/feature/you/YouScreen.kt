package com.tkofficial.youfaa.feature.you

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.tkofficial.youfaa.core.designsystem.softInsetSurface
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.SoftSwitch

@Composable
fun YouScreen(
    onOpenSettings: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onToggleReduceMotion: (Boolean) -> Unit,
    onSupportNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val prefs = LocalAppPreferences.current
    val context = LocalContext.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = dimens.contentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = dimens.md,
                end = dimens.md,
                top = dimens.md,
                bottom = dimens.navigationBottomClearance + 72.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(dimens.md),
        ) {
            item(key = "you_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.you_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary,
                    )
                    SoftIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.cd_settings_icon),
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("you_settings_button"),
                    )
                }
            }

            item(key = "you_local_profile") {
                SoftCard(
                    modifier = Modifier.fillMaxWidth(),
                    elevated = true,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(dimens.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .softInsetSurface(colors = colors, shape = CircleShape, cornerRadius = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonOutline,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(dimens.iconLg),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.you_local_profile_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = stringResource(R.string.you_local_profile_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }

            item(key = "you_api_settings") {
                SoftCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("you_api_settings_card"),
                    onClick = onOpenApiSettings,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .softInsetSurface(colors = colors, shape = CircleShape, cornerRadius = 22.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = colors.primary,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.you_api_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "${prefs.preferredProvider.displayName} · ${stringResource(R.string.you_api_card_subtitle)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                        )
                    }
                }
            }

            item(key = "you_appearance") {
                SoftCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("you_appearance_card"),
                    onClick = onOpenSettings,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .softInsetSurface(colors = colors, shape = CircleShape, cornerRadius = 22.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = colors.primary,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.you_appearance_card_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "${stringResource(prefs.themeId.labelRes)} · ${stringResource(prefs.themeMode.labelRes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.textSecondary,
                        )
                    }
                }
            }

            item(key = "you_motion") {
                SoftCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .softInsetSurface(colors = colors, shape = CircleShape, cornerRadius = 22.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = null,
                                tint = colors.primary,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_reduce_motion_title),
                                style = MaterialTheme.typography.titleMedium,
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
                            onCheckedChange = onToggleReduceMotion,
                            modifier = Modifier.testTag("you_reduce_motion_switch"),
                        )
                    }
                }
            }

            item(key = "you_about") {
                SoftCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = colors.primary,
                            )
                            Text(
                                text = stringResource(R.string.you_about_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                            )
                        }
                        Text(
                            text = stringResource(R.string.you_about_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = stringResource(R.string.app_version_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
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
                                        onError = { onSupportNotice("tkofficial68@gmail.com") },
                                    )
                                },
                                variant = SoftButtonVariant.TONAL,
                                leadingIcon = Icons.Rounded.Email,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("you_email_support_button"),
                            )
                            SoftButton(
                                text = stringResource(R.string.action_support_telegram),
                                onClick = {
                                    openExternalLink(
                                        context = context,
                                        uri = "https://t.me/tkParsonalChatBot",
                                        action = Intent.ACTION_VIEW,
                                        onError = { onSupportNotice("https://t.me/tkParsonalChatBot") },
                                    )
                                },
                                variant = SoftButtonVariant.SECONDARY,
                                leadingIcon = Icons.AutoMirrored.Rounded.Send,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("you_telegram_support_button"),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun openExternalLink(
    context: Context,
    uri: String,
    action: String,
    onError: () -> Unit,
) {
    try {
        val intent = Intent(action, Uri.parse(uri)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onError()
    }
}
