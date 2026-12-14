package com.tkofficial.youfaa.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalAppPreferences
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.ui.components.EmptyState
import com.tkofficial.youfaa.core.ui.components.ErrorState
import com.tkofficial.youfaa.core.ui.components.LoadingSkeleton
import com.tkofficial.youfaa.core.ui.components.ScallopedStarburstLoader
import com.tkofficial.youfaa.core.ui.components.SoftBottomSheet
import com.tkofficial.youfaa.core.ui.components.SoftBrandBadge
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.SoftMenuAction
import com.tkofficial.youfaa.core.ui.components.SoftPopupMenu
import com.tkofficial.youfaa.core.ui.components.ThemeChip
import com.tkofficial.youfaa.core.ui.components.VideoCard
import com.tkofficial.youfaa.core.ui.components.YouFaaLoaderSize
import com.tkofficial.youfaa.core.util.ShareHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onOpenVideo: (Video, List<Video>) -> Unit,
    onOpenChannel: (String) -> Unit,
    onSaveWatchLater: (Video) -> Unit,
    onEnqueueVideo: (Video) -> Unit,
    onOpenLibrary: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    val prefs = LocalAppPreferences.current
    val context = LocalContext.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val progressMap by viewModel.watchProgressMap.collectAsStateWithLifecycle()
    val pullState = rememberPullToRefreshState()
    val listState = rememberLazyListState()

    var headerVisible by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var actionVideo by remember { mutableStateOf<Video?>(null) }

    LaunchedEffect(Unit) { headerVisible = true }

    val shouldTriggerLoadMore by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible >= total - 4
        }
    }

    LaunchedEffect(shouldTriggerLoadMore, uiState) {
        val success = (uiState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (shouldTriggerLoadMore && success.canLoadMore && !success.isLoadingMore) {
            viewModel.loadMore()
        }
    }

    val categories = listOf(
        HomeFeedCategory.TRENDING to stringResource(R.string.home_filter_all),
        HomeFeedCategory.MUSIC to stringResource(R.string.home_filter_music),
        HomeFeedCategory.GAMING to stringResource(R.string.home_filter_gaming),
        HomeFeedCategory.TECH to stringResource(R.string.home_filter_tech),
        HomeFeedCategory.MOVIES to stringResource(R.string.home_filter_movies),
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = colors.elevatedCard,
                    color = colors.primary,
                )
            },
            modifier = Modifier
                .widthIn(max = dimens.contentMaxWidth)
                .fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = dimens.md,
                    end = dimens.md,
                    top = dimens.md,
                    bottom = dimens.navigationBottomClearance + 72.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(dimens.md),
            ) {
                item(key = "home_header") {
                    AnimatedVisibility(
                        visible = headerVisible,
                        enter = if (motion.reducedMotion) {
                            fadeIn(motion.fastTween())
                        } else {
                            fadeIn(motion.mediumTween()) + slideInVertically(
                                animationSpec = motion.navSpring(),
                                initialOffsetY = { -it / 4 },
                            )
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.xxs)) {
                                Text(
                                    text = stringResource(R.string.home_title),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = colors.textPrimary,
                                )
                                SoftBrandBadge(label = stringResource(R.string.brand_name))
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SoftIconButton(
                                    icon = Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.action_search),
                                    onClick = onOpenSearch,
                                    modifier = Modifier.testTag("home_search_button"),
                                )
                                SoftIconButton(
                                    icon = Icons.Rounded.Settings,
                                    contentDescription = stringResource(R.string.cd_settings_icon),
                                    onClick = onOpenSettings,
                                    modifier = Modifier.testTag("home_settings_button"),
                                )
                                Box {
                                    SoftIconButton(
                                        icon = Icons.Rounded.MoreVert,
                                        contentDescription = stringResource(R.string.action_settings),
                                        onClick = { menuExpanded = true },
                                        modifier = Modifier.testTag("home_overflow_button"),
                                    )
                                    SoftPopupMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false },
                                        actions = listOf(
                                            SoftMenuAction(
                                                label = stringResource(R.string.action_refresh),
                                                icon = Icons.Rounded.Refresh,
                                                onClick = viewModel::refresh,
                                            ),
                                            SoftMenuAction(
                                                label = stringResource(R.string.action_settings),
                                                icon = Icons.Rounded.Settings,
                                                onClick = onOpenSettings,
                                            ),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "home_filters") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                        items(categories.size) { index ->
                            val (cat, label) = categories[index]
                            ThemeChip(
                                label = label,
                                selected = selectedCategory == cat,
                                onClick = { viewModel.selectCategory(cat) },
                                modifier = Modifier.testTag("home_chip_$index"),
                            )
                        }
                    }
                }

                when (val state = uiState) {
                    UiState.Loading -> {
                        item(key = "home_loading") { LoadingSkeleton(itemCount = 3) }
                    }

                    is UiState.Empty -> {
                        item(key = "home_empty") {
                            EmptyState(
                                icon = Icons.Rounded.PlayCircleOutline,
                                title = stringResource(state.reason.titleRes),
                                message = stringResource(state.reason.messageRes),
                                actionLabel = stringResource(R.string.action_refresh),
                                onAction = viewModel::refresh,
                            )
                        }
                    }

                    is UiState.Error -> {
                        item(key = "home_error") {
                            ErrorState(
                                failure = state.failure,
                                onRetry = viewModel::retry,
                                secondaryActionLabel = stringResource(R.string.action_open_library),
                                onSecondaryAction = onOpenLibrary,
                            )
                        }
                    }

                    is UiState.Success -> {
                        val payload = state.data

                        if (payload.subscriptionsFeed.isNotEmpty()) {
                            item(key = "subs_header") {
                                Text(
                                    text = stringResource(R.string.home_section_subscriptions),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                )
                            }
                            item(key = "subs_row") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.sm)) {
                                    items(payload.subscriptionsFeed, key = { "sub_${it.id}" }) { video ->
                                        Box(modifier = Modifier.width(290.dp)) {
                                            VideoCard(
                                                video = video,
                                                onClick = { onOpenVideo(video, payload.subscriptionsFeed) },
                                                onChannelClick = {
                                                    if (video.channelId.isNotBlank()) onOpenChannel(video.channelId)
                                                },
                                                onMoreClick = { actionVideo = video },
                                                progressFraction = progressMap[video.id],
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (payload.popular.isNotEmpty()) {
                            item(key = "popular_header") {
                                Text(
                                    text = stringResource(R.string.home_section_popular),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                )
                            }
                            item(key = "popular_row") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.sm)) {
                                    items(payload.popular, key = { "pop_${it.id}" }) { video ->
                                        Box(modifier = Modifier.width(290.dp)) {
                                            VideoCard(
                                                video = video,
                                                onClick = { onOpenVideo(video, payload.popular) },
                                                onChannelClick = {
                                                    if (video.channelId.isNotBlank()) onOpenChannel(video.channelId)
                                                },
                                                onMoreClick = { actionVideo = video },
                                                progressFraction = progressMap[video.id],
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (payload.trending.isNotEmpty()) {
                            item(key = "trending_header") {
                                Text(
                                    text = stringResource(R.string.home_section_trending, prefs.regionCode),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                )
                            }
                            items(payload.trending, key = { "trend_${it.id}" }) { video ->
                                VideoCard(
                                    video = video,
                                    onClick = { onOpenVideo(video, payload.trending) },
                                    onChannelClick = {
                                        if (video.channelId.isNotBlank()) onOpenChannel(video.channelId)
                                    },
                                    onMoreClick = { actionVideo = video },
                                    progressFraction = progressMap[video.id],
                                )
                            }
                        }

                        if (payload.nextPageToken != null) {
                            item(key = "home_load_more") {
                                if (payload.isLoadingMore) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = dimens.sm),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        ScallopedStarburstLoader(size = YouFaaLoaderSize.SMALL)
                                    }
                                } else {
                                    SoftButton(
                                        text = stringResource(R.string.action_load_more),
                                        onClick = viewModel::loadMore,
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

    actionVideo?.let { video ->
        SoftBottomSheet(
            onDismissRequest = { actionVideo = null },
            title = video.title,
        ) {
            SoftButton(
                text = stringResource(R.string.player_watch_later),
                onClick = {
                    onSaveWatchLater(video)
                    actionVideo = null
                },
                variant = SoftButtonVariant.TONAL,
                modifier = Modifier.fillMaxWidth(),
            )
            SoftButton(
                text = stringResource(R.string.player_related),
                onClick = {
                    onEnqueueVideo(video)
                    actionVideo = null
                },
                variant = SoftButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
            SoftButton(
                text = stringResource(R.string.action_share),
                onClick = {
                    ShareHelper.shareVideo(context, video)
                    actionVideo = null
                },
                variant = SoftButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
