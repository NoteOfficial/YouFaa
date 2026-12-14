package com.tkofficial.youfaa.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.designsystem.softInsetSurface
import com.tkofficial.youfaa.core.model.AppFailure

@Composable
fun LoadingSkeleton(
    modifier: Modifier = Modifier,
    itemCount: Int = 3,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isResumed = true
                Lifecycle.Event.ON_STOP -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pulseAlpha = if (motion.reducedMotion || !isResumed) {
        0.55f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "skeleton_pulse")
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.78f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = motion.shimmerMs),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "skeleton_alpha",
        ).value
    }

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            colors.surfaceVariant.copy(alpha = pulseAlpha),
            colors.elevatedCard.copy(alpha = pulseAlpha),
        ),
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(dimens.md),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = dimens.xxs),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MorphingBlobLoader(size = YouFaaLoaderSize.MEDIUM)
        }
        repeat(itemCount) {
            SoftCard(contentPadding = PaddingValues(dimens.sm)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(dimens.radiusSmall))
                        .background(shimmerBrush),
                )
                Spacer(modifier = Modifier.height(dimens.sm))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(shimmerBrush),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerBrush),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(11.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerBrush),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { visible = true }

    SoftCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(dimens.lg),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dimens.sm),
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = if (motion.reducedMotion) {
                    fadeIn(motion.fastTween())
                } else {
                    fadeIn(motion.mediumTween()) + scaleIn(initialScale = 0.92f)
                },
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .softInsetSurface(colors = colors, shape = CircleShape, cornerRadius = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(dimens.iconLg),
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )

            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(dimens.xxs))
                SoftButton(
                    text = actionLabel,
                    onClick = onAction,
                    variant = SoftButtonVariant.TONAL,
                )
            }
        }
    }
}

@Composable
fun ErrorState(
    failure: AppFailure,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { visible = true }

    val icon = when (failure) {
        AppFailure.NoNetwork -> Icons.Rounded.WifiOff
        AppFailure.Timeout -> Icons.Rounded.HourglassEmpty
        AppFailure.ProviderUnavailable -> Icons.Rounded.CloudOff
        AppFailure.RateLimited -> Icons.Rounded.Speed
        AppFailure.InvalidResponse -> Icons.Rounded.ErrorOutline
        AppFailure.ContentUnavailable -> Icons.Rounded.Block
        AppFailure.OfflineLocalOnly -> Icons.Rounded.CloudOff
        AppFailure.AuthRequired -> Icons.Rounded.Lock
    }
    val tint = when (failure) {
        AppFailure.RateLimited, AppFailure.Timeout -> colors.warning
        AppFailure.OfflineLocalOnly -> colors.info
        else -> colors.error
    }

    SoftCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(dimens.lg),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(dimens.sm),
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = if (motion.reducedMotion) {
                    fadeIn(motion.fastTween())
                } else {
                    fadeIn(motion.mediumTween()) + scaleIn(initialScale = 0.92f)
                },
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .softInsetSurface(colors = colors, shape = CircleShape, cornerRadius = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(dimens.iconLg),
                    )
                }
            }

            Text(
                text = stringResource(failure.titleRes),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(failure.messageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )

            if ((failure.retryable && onRetry != null) || (secondaryActionLabel != null && onSecondaryAction != null)) {
                Spacer(modifier = Modifier.height(dimens.xxs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(dimens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (failure.retryable && onRetry != null) {
                        SoftButton(
                            text = stringResource(R.string.action_retry),
                            onClick = onRetry,
                            leadingIcon = Icons.Rounded.Refresh,
                        )
                    }
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        SoftButton(
                            text = secondaryActionLabel,
                            onClick = onSecondaryAction,
                            variant = SoftButtonVariant.TONAL,
                        )
                    }
                }
            }
        }
    }
}
