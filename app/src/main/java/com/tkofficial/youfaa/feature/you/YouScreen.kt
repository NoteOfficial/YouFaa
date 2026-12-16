package com.tkofficial.youfaa.feature.you

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.tkofficial.youfaa.core.database.DownloadEntity
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.designsystem.LocalAppPreferences
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.softInsetSurface
import com.tkofficial.youfaa.core.download.DownloadRepository
import com.tkofficial.youfaa.core.model.DownloadStatus
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.SoftSwitch
import kotlinx.coroutines.flow.flowOf

@Composable
fun YouScreen(
    onOpenSettings: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onToggleReduceMotion: (Boolean) -> Unit,
    onSupportNotice: (String) -> Unit,
    modifier: Modifier = Modifier,
    localLibraryRepository: LocalLibraryRepository? = null,
    downloadRepository: DownloadRepository? = null,
    onOpenVideo: (Video, List<Video>) -> Unit = { _, _ -> },
    onPlayLocalDownload: (DownloadEntity) -> Unit = {},
    onOpenLibrary: () -> Unit = {},
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val prefs = LocalAppPreferences.current
    val context = LocalContext.current

    val watchHistory by (localLibraryRepository?.watchHistory ?: flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val allDownloads by (downloadRepository?.downloads ?: flowOf(emptyList()))
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val historyVideos = remember(watchHistory) {
        watchHistory.map { item ->
            Video(
                id = item.videoId,
                title = item.title,
                channelId = item.channelId,
                channelName = item.channelName,
                thumbnailUrl = item.thumbnailUrl,
                durationSeconds = item.durationSeconds,
            )
        }
    }
    val completedDownloads = remember(allDownloads) {
        allDownloads.filter {
            it.status == DownloadStatus.COMPLETED.name && !it.savedUriString.isNullOrBlank()
        }
    }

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

            item(key = "you_profile_hero") {
                SoftCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("you_profile_hero_card"),
                    elevated = true,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = dimens.xs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(dimens.md),
                    ) {
                        val heroLogoShape = RoundedCornerShape(22.dp)
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(heroLogoShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            colors.primary.copy(alpha = 0.25f),
                                            colors.elevatedCard,
                                        ),
                                    ),
                                )
                                .border(
                                    width = 2.dp,
                                    color = colors.primary.copy(alpha = 0.7f),
                                    shape = heroLogoShape,
                                )
                                .padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.youfaa_brand_logo),
                                contentDescription = stringResource(R.string.cd_profile_logo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(18.dp)),
                            )
                        }

                        Text(
                            text = stringResource(R.string.profile_stylized_name),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("you_profile_stylized_name"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                        ) {
                            SoftButton(
                                text = stringResource(R.string.profile_telegram_label),
                                onClick = {
                                    openExternalLink(
                                        context = context,
                                        uri = "https://t.me/tkParsonalChatBot",
                                        action = Intent.ACTION_VIEW,
                                        onError = { onSupportNotice("Telegram") },
                                    )
                                },
                                variant = SoftButtonVariant.PRIMARY,
                                leadingIcon = Icons.AutoMirrored.Rounded.Send,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("you_telegram_support_button"),
                            )
                            SoftButton(
                                text = stringResource(R.string.profile_email_label),
                                onClick = {
                                    openExternalLink(
                                        context = context,
                                        uri = "mailto:tkofficial68@gmail.com",
                                        action = Intent.ACTION_SENDTO,
                                        onError = { onSupportNotice("Email") },
                                    )
                                },
                                variant = SoftButtonVariant.TONAL,
                                leadingIcon = Icons.Rounded.Email,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("you_email_support_button"),
                            )
                        }
                    }
                }
            }

            item(key = "you_watch_history") {
                SoftCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("you_history_section"),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .softInsetSurface(
                                            colors = colors,
                                            shape = CircleShape,
                                            cornerRadius = 18.dp,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.profile_watch_history),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                )
                            }
                            if (historyVideos.isNotEmpty()) {
                                TextButton(onClick = onOpenLibrary) {
                                    Text(
                                        text = stringResource(R.string.profile_see_all),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.primary,
                                    )
                                }
                            }
                        }

                        if (historyVideos.isEmpty()) {
                            Text(
                                text = stringResource(R.string.profile_no_history),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(vertical = dimens.xs),
                            )
                        } else {
                            val previewHistory = historyVideos.take(4)
                            previewHistory.forEachIndexed { index, video ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = colors.divider.copy(alpha = 0.4f),
                                    )
                                }
                                ProfileHistoryRow(
                                    video = video,
                                    onClick = { onOpenVideo(video, historyVideos) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "you_downloads") {
                SoftCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("you_downloads_section"),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .softInsetSurface(
                                            colors = colors,
                                            shape = CircleShape,
                                            cornerRadius = 18.dp,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DownloadDone,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.profile_downloads),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                )
                            }
                            if (completedDownloads.isNotEmpty()) {
                                TextButton(onClick = onOpenLibrary) {
                                    Text(
                                        text = stringResource(R.string.profile_see_all),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.primary,
                                    )
                                }
                            }
                        }

                        if (completedDownloads.isEmpty()) {
                            Text(
                                text = stringResource(R.string.profile_no_downloads),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(vertical = dimens.xs),
                            )
                        } else {
                            val previewDownloads = completedDownloads.take(4)
                            previewDownloads.forEachIndexed { index, entity ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = colors.divider.copy(alpha = 0.4f),
                                    )
                                }
                                ProfileDownloadRow(
                                    entity = entity,
                                    formattedSize = Formatter.formatShortFileSize(
                                        context,
                                        entity.bytesDownloaded.coerceAtLeast(0L),
                                    ),
                                    onClick = { onPlayLocalDownload(entity) },
                                )
                            }
                        }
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
                                imageVector = Icons.Rounded.Tune,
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
                                text = stringResource(R.string.you_api_card_subtitle),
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

            item(key = "you_developer_footer") {
                SoftCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("you_developer_footer"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = dimens.xs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.brand_name),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                        }
                        Text(
                            text = stringResource(R.string.profile_developer_credit),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.primary,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "${stringResource(R.string.app_name)} · ${stringResource(R.string.app_version_label)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileHistoryRow(
    video: Video,
    onClick: () -> Unit,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(dimens.radiusSmall))
            .clickable(onClick = onClick)
            .padding(vertical = dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
    ) {
        Box(
            modifier = Modifier
                .width(88.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(dimens.radiusSmall))
                .background(colors.insetSurface),
            contentAlignment = Alignment.Center,
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = stringResource(R.string.cd_video_thumbnail, video.title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayCircleOutline,
                    contentDescription = null,
                    tint = colors.textSecondary,
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (video.channelName.isNotBlank()) {
                Text(
                    text = video.channelName,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.PlayCircleOutline,
            contentDescription = stringResource(R.string.cd_play_control),
            tint = colors.primary,
        )
    }
}

@Composable
private fun ProfileDownloadRow(
    entity: DownloadEntity,
    formattedSize: String,
    onClick: () -> Unit,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(dimens.radiusSmall))
            .clickable(onClick = onClick)
            .padding(vertical = dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .softInsetSurface(
                    colors = colors,
                    shape = RoundedCornerShape(dimens.radiusSmall),
                    cornerRadius = dimens.radiusSmall,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (entity.isAudioOnly) Icons.Rounded.AudioFile else Icons.Rounded.VideoFile,
                contentDescription = null,
                tint = colors.primary,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = entity.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${entity.qualityLabel} · $formattedSize",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.PlayCircleOutline,
            contentDescription = stringResource(R.string.download_action_play_local),
            tint = colors.primary,
        )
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
