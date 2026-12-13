package com.tkofficial.youfaa.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.model.Comment
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.ui.components.ChannelAvatar
import com.tkofficial.youfaa.core.ui.components.EmptyState
import com.tkofficial.youfaa.core.ui.components.ErrorState
import com.tkofficial.youfaa.core.ui.components.LoadingSkeleton
import com.tkofficial.youfaa.core.ui.components.SoftBottomSheet
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard

@Composable
fun CommentsSheet(
    videoId: String,
    viewModel: CommentsViewModel,
    onDismissRequest: () -> Unit,
    onOpenChannel: (String) -> Unit,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()

    LaunchedEffect(videoId) {
        viewModel.loadForVideo(videoId)
    }

    SoftBottomSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.player_comments),
    ) {
        Text(
            text = stringResource(R.string.player_comments_readonly),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )

        when (val state = uiState) {
            UiState.Loading -> {
                LoadingSkeleton(itemCount = 2)
            }

            is UiState.Error -> {
                ErrorState(
                    failure = state.failure,
                    onRetry = { viewModel.loadForVideo(videoId) },
                )
            }

            is UiState.Empty -> {
                EmptyState(
                    icon = Icons.AutoMirrored.Rounded.Comment,
                    title = stringResource(R.string.player_comments),
                    message = stringResource(R.string.player_comments_unavailable),
                )
            }

            is UiState.Success -> {
                val page = state.data
                if (page.commentsDisabled || page.comments.isEmpty()) {
                    EmptyState(
                        icon = Icons.AutoMirrored.Rounded.Comment,
                        title = stringResource(R.string.player_comments),
                        message = stringResource(R.string.player_comments_unavailable),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(dimens.sm),
                        contentPadding = PaddingValues(vertical = dimens.xs),
                    ) {
                        items(page.comments, key = { it.id }) { comment ->
                            CommentItemCard(
                                comment = comment,
                                onChannelClick = {
                                    comment.authorChannelId?.takeIf { it.isNotBlank() }?.let { cid ->
                                        onDismissRequest()
                                        onOpenChannel(cid)
                                    }
                                },
                            )
                        }
                        if (page.nextPageToken != null) {
                            item(key = "comments_load_more") {
                                SoftButton(
                                    text = stringResource(R.string.action_load_more),
                                    onClick = viewModel::loadNextPage,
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

@Composable
private fun CommentItemCard(
    comment: Comment,
    onChannelClick: () -> Unit,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current

    SoftCard(contentPadding = PaddingValues(dimens.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(dimens.sm),
            verticalAlignment = Alignment.Top,
        ) {
            ChannelAvatar(
                name = comment.authorName.ifBlank { "U" },
                avatarUrl = comment.authorAvatarUrl,
                size = 34.dp,
                onClick = if (!comment.authorChannelId.isNullOrBlank()) onChannelClick else null,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = comment.authorName,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary,
                    )
                    if (comment.isVerified) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = stringResource(R.string.cd_verified_badge),
                            tint = colors.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (comment.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = stringResource(R.string.cd_pinned_comment),
                            tint = colors.info,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (comment.isCreatorHearted) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = stringResource(R.string.cd_creator_hearted),
                            tint = colors.error,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    comment.publishedText?.let { pub ->
                        Text(
                            text = "· $pub",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
                Text(
                    text = comment.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    comment.likeCount?.let { likes ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ThumbUp,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = likes.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    if (comment.replyCount > 0) {
                        Text(
                            text = stringResource(R.string.comments_replies_count, comment.replyCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.primary,
                        )
                    }
                }
                if (comment.replies.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    comment.replies.take(3).forEach { reply ->
                        Column(
                            modifier = Modifier.padding(start = 8.dp, top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = reply.authorName,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.primary,
                            )
                            Text(
                                text = reply.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
