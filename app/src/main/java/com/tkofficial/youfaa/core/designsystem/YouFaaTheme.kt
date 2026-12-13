package com.tkofficial.youfaa.core.designsystem

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.tkofficial.youfaa.core.model.AppLanguage
import com.tkofficial.youfaa.core.model.ThemeMode
import com.tkofficial.youfaa.core.model.UserPreferences

val LocalYouFaaColors = staticCompositionLocalOf<YouFaaColorTokens> {
    error("YouFaaColorTokens not provided")
}

val LocalYouFaaDimens = staticCompositionLocalOf { YouFaaDimens() }

val LocalYouFaaMotion = staticCompositionLocalOf { YouFaaMotionTokens(reducedMotion = false) }

val LocalHapticsEnabled = staticCompositionLocalOf { true }

val LocalAppPreferences = staticCompositionLocalOf { UserPreferences() }

@Composable
fun YouFaaTheme(
    preferences: UserPreferences,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (preferences.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val reducedMotion = preferences.reduceMotion || isSystemAnimatorDisabled(context)
    val motionTokens = YouFaaMotionTokens(reducedMotion = reducedMotion)

    val rawColors = YouFaaPalettes.resolve(
        themeId = preferences.themeId,
        darkTheme = useDark,
    )
    val animatedColors = animateYouFaaColors(target = rawColors, motion = motionTokens)

    val currentLocaleLang = context.resources.configuration.locales[0]?.language.orEmpty()
    val useBengaliFont = preferences.language == AppLanguage.BENGALI ||
        (preferences.language == AppLanguage.SYSTEM && currentLocaleLang == "bn")

    val typography = buildYouFaaTypography(useBengaliPrimary = useBengaliFont)
    val dimens = YouFaaDimens()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !animatedColors.isDark
                insetsController.isAppearanceLightNavigationBars = !animatedColors.isDark
            }
        }
    }

    CompositionLocalProvider(
        LocalYouFaaColors provides animatedColors,
        LocalYouFaaDimens provides dimens,
        LocalYouFaaMotion provides motionTokens,
        LocalHapticsEnabled provides preferences.hapticsEnabled,
        LocalAppPreferences provides preferences,
    ) {
        MaterialTheme(
            colorScheme = animatedColors.toMaterialColorScheme(),
            typography = typography,
            shapes = YouFaaShapes,
            content = content,
        )
    }
}

object YouFaaThemeAccessor {
    val colors: YouFaaColorTokens
        @Composable get() = LocalYouFaaColors.current

    val dimens: YouFaaDimens
        @Composable get() = LocalYouFaaDimens.current

    val motion: YouFaaMotionTokens
        @Composable get() = LocalYouFaaMotion.current
}
