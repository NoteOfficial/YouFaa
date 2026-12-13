package com.tkofficial.youfaa.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun Modifier.softRaisedSurface(
    colors: YouFaaColorTokens,
    shape: Shape = RoundedCornerShape(18.dp),
    containerColor: Color = colors.card,
    cornerRadius: Dp = 18.dp,
    shadowOffset: Dp = 3.dp,
    pressed: Boolean = false,
): Modifier = this
    .drawBehind {
        val radiusPx = cornerRadius.toPx()
        val offsetPx = if (pressed) 1.dp.toPx() else shadowOffset.toPx()

        // Bottom-right soft depth shadow
        drawRoundRect(
            color = colors.shadowDark,
            topLeft = Offset(offsetPx, offsetPx),
            size = size,
            cornerRadius = CornerRadius(radiusPx, radiusPx),
        )

        // Top-left subtle rim highlight
        drawRoundRect(
            color = colors.shadowLight,
            topLeft = Offset(-offsetPx * 0.55f, -offsetPx * 0.55f),
            size = size,
            cornerRadius = CornerRadius(radiusPx, radiusPx),
        )
    }
    .clip(shape)
    .background(
        brush = Brush.linearGradient(
            colors = listOf(
                containerColor.copy(alpha = 1f),
                if (colors.isDark) containerColor else containerColor.copy(alpha = 0.96f),
            ),
            start = Offset.Zero,
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
        ),
        shape = shape,
    )
    .border(
        width = 1.dp,
        brush = Brush.linearGradient(
            colors = listOf(
                colors.shadowLight.copy(alpha = if (colors.isDark) 0.35f else 0.7f),
                colors.outline.copy(alpha = 0.45f),
            ),
        ),
        shape = shape,
    )

fun Modifier.softInsetSurface(
    colors: YouFaaColorTokens,
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = colors.insetSurface,
    cornerRadius: Dp = 16.dp,
    focused: Boolean = false,
): Modifier = this
    .clip(shape)
    .background(containerColor, shape)
    .drawBehind {
        val radiusPx = cornerRadius.toPx()
        val strokeWidth = 1.5.dp.toPx()
        // Inner top-left shadow simulation for recessed inset feel
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    colors.shadowDark.copy(alpha = if (colors.isDark) 0.55f else 0.25f),
                    Color.Transparent,
                ),
                start = Offset.Zero,
                end = Offset(size.width * 0.6f, size.height * 0.6f),
            ),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = strokeWidth),
        )
    }
    .border(
        width = if (focused) 1.5.dp else 1.dp,
        color = if (focused) colors.primary.copy(alpha = 0.8f) else colors.outline.copy(alpha = 0.5f),
        shape = shape,
    )

fun Modifier.softPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    targetScale: Float = 0.97f,
): Modifier = composed {
    val motion = LocalYouFaaMotion.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !motion.reducedMotion) targetScale else 1f,
        animationSpec = motion.pressSpring(),
        label = "soft_press_scale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
