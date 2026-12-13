package com.tkofficial.youfaa.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tkofficial.youfaa.core.designsystem.LocalHapticsEnabled
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.designsystem.softInsetSurface
import com.tkofficial.youfaa.core.designsystem.softPressScale
import com.tkofficial.youfaa.core.designsystem.softRaisedSurface

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    cornerRadius: Dp = LocalYouFaaDimens.current.radiusMedium,
    contentPadding: PaddingValues = PaddingValues(LocalYouFaaDimens.current.md),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalYouFaaColors.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(cornerRadius)
    val surfaceColor = if (elevated) colors.elevatedCard else colors.card

    val baseModifier = modifier
        .then(
            if (onClick != null) {
                Modifier.softPressScale(interactionSource = interactionSource, targetScale = 0.985f)
            } else {
                Modifier
            },
        )
        .softRaisedSurface(
            colors = colors,
            shape = shape,
            containerColor = surfaceColor,
            cornerRadius = cornerRadius,
            shadowOffset = if (elevated) 4.dp else 2.5.dp,
            pressed = isPressed && onClick != null,
        )
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = colors.primary.copy(alpha = 0.16f)),
                    role = Role.Button,
                    onClick = {
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onClick()
                    },
                )
            } else {
                Modifier
            },
        )

    Column(
        modifier = baseModifier.padding(contentPadding),
        content = content,
    )
}

@Composable
fun ThemeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    accentSwatch: Color? = null,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(dimens.radiusPill)

    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.primary.copy(alpha = 0.16f) else colors.surface,
        animationSpec = motion.colorSpec(),
        label = "chip_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.textSecondary,
        animationSpec = motion.colorSpec(),
        label = "chip_fg",
    )

    Surface(
        onClick = {
            if (hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        },
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .softPressScale(interactionSource = interactionSource, targetScale = 0.96f)
            .semantics { this.selected = selected },
        interactionSource = interactionSource,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) colors.primary else colors.outline.copy(alpha = 0.6f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (accentSwatch != null) {
                Surface(
                    modifier = Modifier.size(12.dp),
                    shape = RoundedCornerShape(50),
                    color = accentSwatch,
                    content = {},
                )
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(dimens.iconSm),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) colors.textPrimary else colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SoftBrandBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .softInsetSurface(colors = colors, shape = shape, cornerRadius = 12.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .softRaisedSurface(
                    colors = colors,
                    shape = RoundedCornerShape(6.dp),
                    containerColor = colors.primary,
                    cornerRadius = 6.dp,
                    shadowOffset = 1.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(12.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )
    }
}
