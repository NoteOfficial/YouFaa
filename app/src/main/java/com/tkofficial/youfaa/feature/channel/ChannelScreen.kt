package com.tkofficial.youfaa.feature.channel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.model.ChannelTabType
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.ui.components.ChannelAvatar
import com.tkofficial.youfaa.core.ui.components.EmptyState
import com.tkofficial.youfaa.core.ui.components.ErrorState
import com.tkofficial.youfaa.core.ui.components.LoadingSkeleton
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.ThemeChip
import com.tkofficial.youfaa.core.ui.components.VideoCard
import com.tkofficial.youfaa.core.util.ShareHelper

@Composable
fun ChannelScreen(
    viewModel: ChannelViewModel,
    onBack: () -> Unit,
    onOpenVideo: (Video, List<Video>) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val context = LocalContext.current

    val channelState by viewModel.channelState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val tabState by viewModel.tabState.collectAsStateWithLifecycle()
    val isSubscribed by viewModel.isSubscribed.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()

    val tabLabels = mapOf(
        ChannelTabType.VIDEOS to stringResource(R.string.channel_tab_videos),
        ChannelTabType.LATEST to stringResource(R.string.channel_tab_latest),
        ChannelTabType.SHORTS to stringResource(R.string.channel_tab_shorts),
        ChannelTabType.STREAMS to stringResource(R.string.channel_tab_streams),
        ChannelTabType.PLAYLISTS to stringResource(R.string.channel_tab_playlists),
        ChannelTabType.COMMUNITY to stringResource(R.string.channel_tab_community),
    )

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
            item(key = "channel_top_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SoftIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_icon),
                        onClick = onBack,
                        modifier = Modifier.testTag("channel_back_button"),
                    )
                    (channelState as? UiState.Success)?.data?.let { channel ->
                        SoftIconButton(
                            icon = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.action_share),
                            onClick = { ShareHelper.shareChannel(context, channel) },
                            modifier = Modifier.testTag("channel_share_button"),
                        )
                    }
                }
            }

            when (val chState = channelState) {
                UiState.Loading -> {
                    item(key = "channel_loading") { LoadingSkeleton(itemCount = 2) }
                }

                is UiState.Empty -> {
                    item(key = "channel_empty") {
                        EmptyState(
                            icon = Icons.Rounded.VideoLibrary,
                            title = stringResource(R.string.state_content_unavailable_title),
                            message = stringResource(R.string.state_content_unavailable_message),
                        )
                    }
                }

                is UiState.Error -> {
                    item(key = "channel_error") {
                        ErrorState(
                            failure = chState.failure,
                            onRetry = viewModel::loadChannel,
                        )
                    }
                }

                is UiState.Success -> {
                    val channel = chState.data
                    item(key = "channel_profile") {
                        SoftCard(elevated = true) {
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                                if (!channel.bannerUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = channel.bannerUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(110.dp)
                                            .clip(RoundedCornerShape(dimens.radiusSmall))
                                            .background(colors.playerBackground),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                ) {
                                    ChannelAvatar(
                                        name = channel.name.ifBlank { "C" },
                                        avatarUrl = channel.avatarUrl,
                                        size = 56.dp,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = channel.name,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = colors.textPrimary,
                                                maxLines = 2,
                                            )
                                            if (channel.verified) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Verified,
                                                    contentDescription = stringResource(R.string.cd_verified_badge),
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        channel.subscriberCountText?.let { subText ->
                                            Text(
                                                text = subText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                            )
                                        }
                                    }
                                }
                                if (!channel.description.isNullOrBlank()) {
                                    Text(
                                        text = channel.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                SoftButton(
                                    text = stringResource(
                                        if (isSubscribed) R.string.player_subscribed_local else R.string.player_subscribe_local,
                                    ),
                                    onClick = viewModel::toggleLocalSubscription,
                                    variant = if (isSubscribed) SoftButtonVariant.TONAL else SoftButtonVariant.PRIMARY,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("channel_subscribe_button"),
                                )
                                Text(
                                    text = stringResource(R.string.library_subscriptions_note),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }

                    item(key = "channel_tabs") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                            items(ChannelTabType.entries) { tab ->
                                ThemeChip(
                                    label = tabLabels[tab] ?: tab.name,
                                    selected = selectedTab == tab,
                                    onClick = { viewModel.selectTab(tab) },
                                )
                            }
                        }
                    }

                    when (val tState = tabState) {
                        UiState.Loading -> {
                            item(key = "tab_loading") { LoadingSkeleton(itemCount = 2) }
                        }

                        is UiState.Empty -> {
                            item(key = "tab_empty") {
                                EmptyState(
                                    icon = Icons.Rounded.VideoLibrary,
                                    title = stringResource(R.string.state_empty_title),
                                    message = stringResource(R.string.state_empty_message),
                                )
                            }
                        }

                        is UiState.Error -> {
                            item(key = "tab_error") {
                                ErrorState(
                                    failure = tState.failure,
                                    onRetry = { viewModel.selectTab(selectedTab) },
                                )
                            }
                        }

                        is UiState.Success -> {
                            val payload = tState.data
                            if (payload.unsupportedMessage) {
                                item(key = "tab_unsupported") {
                                    EmptyState(
                                        icon = Icons.Rounded.Info,
                                        title = tabLabels[selectedTab] ?: selectedTab.name,
                                        message = stringResource(R.string.channel_tab_unsupported),
                                    )
                                }
                            } else if (payload.videos.isEmpty() && payload.playlists.isEmpty() && payload.communityPosts.isEmpty()) {
                                item(key = "tab_no_items") {
                                    EmptyState(
                                        icon = Icons.Rounded.VideoLibrary,
                                        title = stringResource(R.string.state_empty_title),
                                        message = stringResource(R.string.state_empty_message),
                                    )
                                }
                            } else {
                                items(payload.videos, key = { "ch_vid_${it.id}" }) { video ->
                                    VideoCard(
                                        video = video,
                                        onClick = { onOpenVideo(video, payload.videos) },
                                    )
                                }

                                items(payload.playlists, key = { "ch_pl_${it.id}" }) { playlist ->
                                    SoftCard(onClick = { onOpenPlaylist(playlist.id) }) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlaylistPlay,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                modifier = Modifier.size(dimens.iconLg),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = playlist.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = colors.textPrimary,
                                                )
                                                playlist.videoCount?.let { count ->
                                                    Text(
                                                        text = stringResource(R.string.playlist_videos_count, count),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textSecondary,
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.ChevronRight,
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                            )
                                        }
                                    }
                                }

                                items(payload.communityPosts, key = { "ch_post_${it.id}" }) { post ->
                                    SoftCard {
                                        Column(verticalArrangement = Arrangement.spacedBy(dimens.xs)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Forum,
                                                    contentDescription = null,
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = post.authorName,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = colors.textPrimary,
                                                )
                                                post.publishedText?.let { pub ->
                                                    Text(
                                                        text = "· $pub",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.textSecondary,
                                                    )
                                                }
                                            }
                                            Text(
                                                text = post.contentText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.textPrimary,
                                            )
                                            if (!post.attachmentImageUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = post.attachmentImageUrl,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(180.dp)
                                                        .clip(RoundedCornerShape(dimens.radiusSmall)),
                                                )
                                            }
                                        }
                                    }
                                }

                                if (payload.nextPageToken != null) {
                                    item(key = "ch_load_more") {
                                        SoftButton(
                                            text = stringResource(R.string.action_load_more),
                                            onClick = viewModel::loadMoreVideos,
                                            loading = isLoadingMore,
                                            variant = SoftButtonVariant.TONAL,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
