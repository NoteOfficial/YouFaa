package com.tkofficial.youfaa.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalAppPreferences
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.designsystem.softRaisedSurface
import com.tkofficial.youfaa.core.model.Video

@Composable
fun ChannelAvatar(
    name: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalYouFaaColors.current
    val motion = LocalYouFaaMotion.current
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Y"

    Box(
        modifier = modifier
            .size(size)
            .softRaisedSurface(
                colors = colors,
                shape = CircleShape,
                containerColor = colors.elevatedCard,
                cornerRadius = size / 2,
                shadowOffset = 1.5.dp,
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleSmall,
            color = colors.primary,
        )
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(avatarUrl)
                    .crossfade(if (motion.reducedMotion) 0 else 220)
                    .build(),
                contentDescription = stringResource(R.string.cd_channel_avatar, name),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        }
    }
}

@Composable
fun VideoCard(
    video: Video,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onChannelClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    progressFraction: Float? = null,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    val prefs = LocalAppPreferences.current
    val thumbUrl = if (prefs.dataSaver) {
        video.lowResThumbnailUrl ?: video.thumbnailUrl
    } else {
        video.thumbnailUrl ?: video.lowResThumbnailUrl
    }

    SoftCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(dimens.sm),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(dimens.radiusSmall))
                .background(colors.playerBackground),
        ) {
            if (!thumbUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(thumbUrl)
                        .crossfade(if (motion.reducedMotion) 0 else 240)
                        .build(),
                    contentDescription = stringResource(R.string.cd_video_thumbnail, video.title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (video.durationSeconds > 0 || video.isLive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (video.isLive) colors.error else Color(0xCC090B10),
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = if (video.isLive) stringResource(R.string.player_live) else formatDuration(video.durationSeconds),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
            if (progressFraction != null && progressFraction > 0.02f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.28f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(colors.primary),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(dimens.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
            verticalAlignment = Alignment.Top,
        ) {
            ChannelAvatar(
                name = video.channelName.ifBlank { "Y" },
                avatarUrl = video.channelAvatarUrl,
                size = 38.dp,
                onClick = if (video.channelId.isNotBlank()) onChannelClick else null,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaParts = listOfNotNull(
                    video.channelName.takeIf { it.isNotBlank() },
                    video.viewsText?.takeIf { it.isNotBlank() },
                    video.publishedText?.takeIf { it.isNotBlank() },
                )
                if (metaParts.isNotEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (video.channelVerified) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = stringResource(R.string.cd_verified_badge),
                                tint = colors.primary,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                        Text(
                            text = metaParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (onMoreClick != null) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
fun PlayerControl(
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondaryIcon: ImageVector? = null,
    secondaryContentDescription: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
) {
    val colors = LocalYouFaaColors.current
    val motion = LocalYouFaaMotion.current

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (secondaryIcon != null && onSecondaryClick != null && secondaryContentDescription != null) {
            SoftIconButton(
                icon = secondaryIcon,
                contentDescription = secondaryContentDescription,
                onClick = onSecondaryClick,
                enabled = enabled,
            )
        }
        SoftIconButton(
            icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) {
                stringResource(R.string.cd_pause_control)
            } else {
                stringResource(R.string.cd_play_control)
            },
            onClick = onTogglePlay,
            enabled = enabled,
            active = isPlaying,
            tint = if (isPlaying) colors.primary else colors.textPrimary,
        )
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                if (motion.reducedMotion) {
                    fadeIn(motion.fastTween()) togetherWith fadeOut(motion.fastTween())
                } else {
                    (fadeIn(motion.fastTween()) + scaleIn(initialScale = 0.9f)) togetherWith
                        (fadeOut(motion.fastTween()) + scaleOut(targetScale = 0.9f))
                }
            },
            label = "player_control_state",
        ) { playing ->
            Text(
                text = if (playing) {
                    stringResource(R.string.cd_pause_control)
                } else {
                    stringResource(R.string.cd_play_control)
                },
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
            )
        }
    }
}

fun formatDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val secs = safe % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, secs)
    } else {
        "%d:%02d".format(minutes, secs)
    }
}
