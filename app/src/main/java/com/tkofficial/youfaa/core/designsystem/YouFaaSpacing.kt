package com.tkofficial.youfaa.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class YouFaaDimens(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val xxl: Dp = 48.dp,
    val radiusSmall: Dp = 12.dp,
    val radiusMedium: Dp = 18.dp,
    val radiusLarge: Dp = 24.dp,
    val radiusPill: Dp = 999.dp,
    val touchTargetMin: Dp = 48.dp,
    val iconSm: Dp = 18.dp,
    val iconMd: Dp = 22.dp,
    val iconLg: Dp = 28.dp,
    val navigationBarHeight: Dp = 68.dp,
    val navigationBottomClearance: Dp = 96.dp,
    val contentMaxWidth: Dp = 720.dp,
)

val YouFaaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
