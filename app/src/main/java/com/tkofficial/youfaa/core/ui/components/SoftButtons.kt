package com.tkofficial.youfaa.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tkofficial.youfaa.core.designsystem.LocalHapticsEnabled
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.designsystem.softInsetSurface
import com.tkofficial.youfaa.core.designsystem.softPressScale
import com.tkofficial.youfaa.core.designsystem.softRaisedSurface

enum class SoftButtonVariant {
    PRIMARY,
    SECONDARY,
    TONAL,
}

@Composable
fun SoftButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: SoftButtonVariant = SoftButtonVariant.PRIMARY,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    loadingIndicator: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val interactive = enabled && !loading
    val shape = RoundedCornerShape(dimens.radiusMedium)

    val targetContainer = when {
        !enabled -> colors.insetSurface
        variant == SoftButtonVariant.PRIMARY -> colors.primary
        variant == SoftButtonVariant.TONAL -> colors.primary.copy(alpha = 0.16f)
        else -> colors.elevatedCard
    }
    val targetContent = when {
        !enabled -> colors.textDisabled
        variant == SoftButtonVariant.PRIMARY -> colors.onPrimary
        variant == SoftButtonVariant.TONAL -> colors.primary
        else -> colors.textPrimary
    }

    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = motion.colorSpec(),
        label = "soft_btn_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = motion.colorSpec(),
        label = "soft_btn_fg",
    )

    val surfaceMod = if (enabled) {
        Modifier.softRaisedSurface(
            colors = colors,
            shape = shape,
            containerColor = containerColor,
            cornerRadius = dimens.radiusMedium,
            shadowOffset = if (isFocused) 4.dp else 2.5.dp,
            pressed = isPressed,
        )
    } else {
        Modifier
            .clip(shape)
            .background(containerColor, shape)
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = dimens.touchTargetMin, minHeight = dimens.touchTargetMin)
            .softPressScale(interactionSource = interactionSource, enabled = interactive)
            .then(surfaceMod)
            .clickable(
                enabled = interactive,
                interactionSource = interactionSource,
                indication = ripple(color = contentColor.copy(alpha = 0.22f)),
                role = Role.Button,
                onClick = {
                    if (hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (loading) {
                if (loadingIndicator != null) {
                    loadingIndicator()
                } else {
                    ScallopedStarburstLoader(
                        size = YouFaaLoaderSize.SMALL,
                        tint = contentColor,
                    )
                }
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(dimens.iconSm),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SoftIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    tint: Color? = null,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.insetSurface
            active -> colors.primary.copy(alpha = 0.18f)
            else -> colors.card
        },
        animationSpec = motion.colorSpec(),
        label = "soft_icon_bg",
    )
    val iconColor by animateColorAsState(
        targetValue = tint ?: when {
            !enabled -> colors.textDisabled
            active -> colors.primary
            else -> colors.textPrimary
        },
        animationSpec = motion.colorSpec(),
        label = "soft_icon_fg",
    )

    val surfaceModifier = if (active) {
        Modifier.softInsetSurface(
            colors = colors,
            shape = CircleShape,
            containerColor = bgColor,
            cornerRadius = 24.dp,
            focused = true,
        )
    } else {
        Modifier.softRaisedSurface(
            colors = colors,
            shape = CircleShape,
            containerColor = bgColor,
            cornerRadius = 24.dp,
            shadowOffset = 2.dp,
            pressed = isPressed,
        )
    }

    Box(
        modifier = modifier
            .size(dimens.touchTargetMin)
            .softPressScale(interactionSource = interactionSource, enabled = enabled, targetScale = 0.93f)
            .then(surfaceModifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colors.primary.copy(alpha = 0.2f)),
                role = Role.Button,
                onClick = {
                    if (hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(dimens.iconMd),
        )
    }
}
