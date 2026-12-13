package com.tkofficial.youfaa.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.designsystem.softInsetSurface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class YouFaaLoaderSize(val dp: Dp) {
    SMALL(24.dp),
    MEDIUM(44.dp),
    LARGE(64.dp),
}

fun calculateDownloadProgressFraction(bytesDownloaded: Long, totalBytes: Long): Float? {
    if (totalBytes <= 0L) return null
    return (bytesDownloaded.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
}

@Composable
private fun rememberAnimationActive(): Boolean {
    val motion = LocalYouFaaMotion.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isStarted = true
                Lifecycle.Event.ON_STOP -> isStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return isStarted && !motion.reducedMotion
}

/**
 * 1. Morphing Blob Loader — Used exclusively for initial feed / screen loading states.
 */
@Composable
fun MorphingBlobLoader(
    modifier: Modifier = Modifier,
    size: YouFaaLoaderSize = YouFaaLoaderSize.MEDIUM,
    tint: Color? = null,
    accent: Color? = null,
) {
    val colors = LocalYouFaaColors.current
    val active = rememberAnimationActive()
    val a11yDescription = stringResource(R.string.cd_loading_morphing)
    val primaryColor = tint ?: colors.primary
    val secondaryColor = accent ?: colors.secondary

    val phase = if (active) {
        val transition = rememberInfiniteTransition(label = "morphing_blob")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "morph_phase",
        ).value
    } else {
        0.5f
    }

    Canvas(
        modifier = modifier
            .size(size.dp)
            .semantics { contentDescription = a11yDescription },
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val baseRadius = min(cx, cy) * 0.72f
        val pointCount = 10
        val points = Array(pointCount) { index ->
            val theta = (2.0 * PI * index / pointCount).toFloat()
            val wobble = if (active) {
                1f + 0.09f * sin(3f * theta + phase) + 0.055f * cos(2f * theta - phase * 1.25f)
            } else {
                1f + 0.05f * sin(3f * theta + phase)
            }
            val r = baseRadius * wobble
            Offset(cx + r * cos(theta), cy + r * sin(theta))
        }

        val path = Path().apply {
            val k = 1f / 6f
            moveTo(points[0].x, points[0].y)
            for (i in 0 until pointCount) {
                val pPrev = points[(i - 1 + pointCount) % pointCount]
                val pCurr = points[i]
                val pNext = points[(i + 1) % pointCount]
                val pNext2 = points[(i + 2) % pointCount]

                val cp1 = Offset(
                    x = pCurr.x + (pNext.x - pPrev.x) * k,
                    y = pCurr.y + (pNext.y - pPrev.y) * k,
                )
                val cp2 = Offset(
                    x = pNext.x - (pNext2.x - pCurr.x) * k,
                    y = pNext.y - (pNext2.y - pCurr.y) * k,
                )
                cubicTo(cp1.x, cp1.y, cp2.x, cp2.y, pNext.x, pNext.y)
            }
            close()
        }

        drawCircle(
            color = primaryColor.copy(alpha = 0.14f),
            radius = baseRadius * 1.18f,
            center = Offset(cx, cy),
        )
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(primaryColor, secondaryColor),
                start = Offset(0f, 0f),
                end = Offset(this.size.width, this.size.height),
            ),
        )
    }
}

/**
 * 2. Pulsing Ripple Loader — Used exclusively for API instance probing / connection discovery.
 */
@Composable
fun PulsingRippleLoader(
    modifier: Modifier = Modifier,
    size: YouFaaLoaderSize = YouFaaLoaderSize.MEDIUM,
    tint: Color? = null,
) {
    val colors = LocalYouFaaColors.current
    val active = rememberAnimationActive()
    val a11yDescription = stringResource(R.string.cd_loading_ripple)
    val rippleColor = tint ?: colors.primary

    val rawProgress = if (active) {
        val transition = rememberInfiniteTransition(label = "pulsing_ripple")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ripple_phase",
        ).value
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .size(size.dp)
            .semantics { contentDescription = a11yDescription },
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val maxRadius = min(cx, cy) * 0.9f
        val coreRadius = maxRadius * 0.24f

        val ringOffsets = listOf(0f, 0.33f, 0.66f)
        ringOffsets.forEach { offset ->
            val phase = if (active) (rawProgress + offset) % 1f else (0.25f + offset) % 1f
            val ringRadius = coreRadius + (maxRadius - coreRadius) * phase
            val alpha = ((1f - phase) * 0.55f).coerceIn(0f, 1f)
            val strokePx = (maxRadius * 0.12f * (1f - phase * 0.55f)).coerceAtLeast(1.4.dp.toPx())
            drawCircle(
                color = rippleColor.copy(alpha = alpha),
                radius = ringRadius,
                center = Offset(cx, cy),
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }

        drawCircle(
            color = rippleColor,
            radius = coreRadius,
            center = Offset(cx, cy),
        )
    }
}

/**
 * 3. Scalloped Starburst Loader — Used exclusively for pagination ("Load More"),
 * comment loading, channel tab loading, and player stream preparation/buffering.
 */
@Composable
fun ScallopedStarburstLoader(
    modifier: Modifier = Modifier,
    size: YouFaaLoaderSize = YouFaaLoaderSize.MEDIUM,
    tint: Color? = null,
) {
    val colors = LocalYouFaaColors.current
    val active = rememberAnimationActive()
    val a11yDescription = stringResource(R.string.cd_loading_starburst)
    val petalColor = tint ?: colors.primary

    val rotationDeg = if (active) {
        val transition = rememberInfiniteTransition(label = "scalloped_starburst")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "starburst_rotation",
        ).value
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .size(size.dp)
            .semantics { contentDescription = a11yDescription },
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val maxR = min(cx, cy) * 0.88f
        val baseR = maxR * 0.82f
        val amp = maxR * 0.16f
        val holeR = maxR * 0.36f
        val petals = 10
        val steps = 80

        val path = Path().apply {
            fillType = PathFillType.EvenOdd
            for (i in 0..steps) {
                val theta = (2.0 * PI * i / steps).toFloat()
                val r = baseR + amp * cos(petals * theta)
                val x = cx + r * cos(theta)
                val y = cy + r * sin(theta)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
            addOval(Rect(cx - holeR, cy - holeR, cx + holeR, cy + holeR))
        }

        rotate(degrees = rotationDeg, pivot = Offset(cx, cy)) {
            drawPath(
                path = path,
                color = petalColor,
            )
        }
    }
}

/**
 * 4. Liquid Wave Fill Loader — Used exclusively for active download/export progress.
 * Driven strictly by real bytesDownloaded / totalBytes. When totalBytes <= 0, renders
 * an indeterminate wave with no fabricated percentage text.
 */
@Composable
fun LiquidWaveFillLoader(
    bytesDownloaded: Long,
    totalBytes: Long,
    modifier: Modifier = Modifier,
    size: YouFaaLoaderSize = YouFaaLoaderSize.LARGE,
    tint: Color? = null,
    accent: Color? = null,
) {
    val colors = LocalYouFaaColors.current
    val motion = LocalYouFaaMotion.current
    val active = rememberAnimationActive()
    val a11yDescription = stringResource(R.string.cd_loading_liquid_wave)
    val liquidColor = tint ?: colors.primary
    val backWaveColor = accent ?: colors.secondary.copy(alpha = 0.45f)

    val rawFraction = calculateDownloadProgressFraction(bytesDownloaded, totalBytes)
    val targetLevel = rawFraction ?: 0.38f

    val animatedLevel by animateFloatAsState(
        targetValue = targetLevel,
        animationSpec = motion.mediumTween(),
        label = "liquid_level",
    )

    val wavePhase = if (active) {
        val transition = rememberInfiniteTransition(label = "liquid_wave")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1700, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave_phase",
        ).value
    } else {
        0f
    }

    Box(
        modifier = modifier
            .size(size.dp)
            .softInsetSurface(
                colors = colors,
                shape = CircleShape,
                cornerRadius = size.dp / 2,
                containerColor = colors.insetSurface,
            )
            .clip(CircleShape)
            .semantics { contentDescription = a11yDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val baseWaterY = h * (1f - animatedLevel.coerceIn(0f, 1f))
            val amplitudeScale = if (rawFraction == null) {
                0.85f
            } else {
                sin(animatedLevel.coerceIn(0f, 1f) * PI).toFloat()
            }
            val waveAmp = h * 0.065f * amplitudeScale

            fun buildWavePath(phaseShift: Float, ampFactor: Float): Path {
                return Path().apply {
                    moveTo(0f, h)
                    val step = (w / 24f).coerceAtLeast(2f)
                    var x = 0f
                    while (x <= w + step) {
                        val normX = (x / w).coerceIn(0f, 1f)
                        val y = baseWaterY + (waveAmp * ampFactor) *
                            sin((normX * 2.0 * PI + phaseShift).toFloat())
                        if (x == 0f) {
                            lineTo(0f, y)
                        } else {
                            lineTo(x.coerceAtMost(w), y)
                        }
                        x += step
                    }
                    lineTo(w, h)
                    close()
                }
            }

            if (animatedLevel > 0.01f) {
                drawPath(
                    path = buildWavePath(phaseShift = wavePhase + 1.3f, ampFactor = 0.75f),
                    color = backWaveColor,
                )
                drawPath(
                    path = buildWavePath(phaseShift = wavePhase, ampFactor = 1f),
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            liquidColor.copy(alpha = 0.88f),
                            liquidColor,
                        ),
                        startY = baseWaterY.coerceAtLeast(0f),
                        endY = h,
                    ),
                )
            }
        }

        if (rawFraction != null) {
            val percent = (rawFraction * 100f).toInt().coerceIn(0, 100)
            val labelColor = if (animatedLevel > 0.56f) colors.onPrimary else colors.textPrimary
            Text(
                text = "$percent%",
                style = if (size == YouFaaLoaderSize.SMALL) {
                    MaterialTheme.typography.labelSmall
                } else {
                    MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                },
                color = labelColor,
                maxLines = 1,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = null,
                tint = if (animatedLevel > 0.56f) colors.onPrimary else colors.primary,
                modifier = Modifier.size(size.dp * 0.36f),
            )
        }
    }
}
