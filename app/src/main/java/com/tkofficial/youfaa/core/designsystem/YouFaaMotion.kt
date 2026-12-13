package com.tkofficial.youfaa.core.designsystem

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset

@Immutable
data class YouFaaMotionTokens(
    val reducedMotion: Boolean,
    val fastMs: Int = 160,
    val mediumMs: Int = 260,
    val slowMs: Int = 380,
    val shimmerMs: Int = 1200,
    val staggerStepMs: Int = 36,
    val standardEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f),
    val decelerateEasing: Easing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f),
    val accelerateEasing: Easing = CubicBezierEasing(0.4f, 0.0f, 1.0f, 1.0f),
) {
    fun colorSpec(): AnimationSpec<Color> = if (reducedMotion) {
        snap()
    } else {
        tween(durationMillis = mediumMs, easing = standardEasing)
    }

    fun <T> pressSpring(): FiniteAnimationSpec<T> = if (reducedMotion) {
        snap()
    } else {
        spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium,
        )
    }

    fun <T> navSpring(): FiniteAnimationSpec<T> = if (reducedMotion) {
        snap()
    } else {
        spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow,
        )
    }

    fun <T> sheetSpring(): FiniteAnimationSpec<T> = if (reducedMotion) {
        snap()
    } else {
        spring(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMediumLow,
        )
    }

    fun <T> fastTween(): TweenSpec<T> = tween(
        durationMillis = if (reducedMotion) 1 else fastMs,
        easing = standardEasing,
    )

    fun <T> mediumTween(): TweenSpec<T> = tween(
        durationMillis = if (reducedMotion) 1 else mediumMs,
        easing = standardEasing,
    )

    fun dpSpring(): FiniteAnimationSpec<Dp> = pressSpring()

    fun screenEnter(): EnterTransition = if (reducedMotion) {
        fadeIn(animationSpec = tween(80))
    } else {
        fadeIn(animationSpec = tween(220, easing = decelerateEasing)) +
            scaleIn(initialScale = 0.985f, animationSpec = tween(220, easing = decelerateEasing))
    }

    fun screenExit(): ExitTransition = if (reducedMotion) {
        fadeOut(animationSpec = tween(60))
    } else {
        fadeOut(animationSpec = tween(160, easing = accelerateEasing)) +
            scaleOut(targetScale = 0.99f, animationSpec = tween(160, easing = accelerateEasing))
    }

    fun dialogEnter(): EnterTransition = if (reducedMotion) {
        fadeIn(animationSpec = tween(80))
    } else {
        fadeIn(animationSpec = tween(200, easing = decelerateEasing)) +
            scaleIn(initialScale = 0.96f, animationSpec = tween(220, easing = decelerateEasing))
    }

    fun dialogExit(): ExitTransition = if (reducedMotion) {
        fadeOut(animationSpec = tween(60))
    } else {
        fadeOut(animationSpec = tween(150, easing = accelerateEasing)) +
            scaleOut(targetScale = 0.96f, animationSpec = tween(150, easing = accelerateEasing))
    }

    fun snackbarEnter(): EnterTransition = if (reducedMotion) {
        fadeIn(animationSpec = tween(80))
    } else {
        fadeIn(animationSpec = tween(200, easing = decelerateEasing)) +
            slideInVertically(
                animationSpec = spring<IntOffset>(
                    dampingRatio = 0.84f,
                    stiffness = Spring.StiffnessMedium,
                ),
                initialOffsetY = { it / 2 },
            )
    }

    fun snackbarExit(): ExitTransition = if (reducedMotion) {
        fadeOut(animationSpec = tween(60))
    } else {
        fadeOut(animationSpec = tween(160, easing = accelerateEasing)) +
            slideOutVertically(
                animationSpec = tween(160, easing = accelerateEasing),
                targetOffsetY = { it / 2 },
            )
    }
}

fun isSystemAnimatorDisabled(context: Context): Boolean {
    return try {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
        scale == 0f
    } catch (_: SecurityException) {
        false
    }
}
