package com.tkofficial.youfaa.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.designsystem.softRaisedSurface
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoftBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = colors.elevatedCard,
        contentColor = colors.textPrimary,
        scrimColor = Color.Black.copy(alpha = 0.48f),
        shape = RoundedCornerShape(topStart = dimens.radiusLarge, topEnd = dimens.radiusLarge),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.md)
                .padding(bottom = dimens.lg),
            verticalArrangement = Arrangement.spacedBy(dimens.sm),
        ) {
            if (!title.isNullOrBlank()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                )
            }
            content()
        }
    }
}

@Composable
fun SoftDialog(
    onDismissRequest: () -> Unit,
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String? = null,
    icon: ImageVector? = null,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { visible = true }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = motion.dialogEnter(),
            exit = motion.dialogExit(),
        ) {
            SoftCard(
                modifier = modifier
                    .padding(horizontal = dimens.lg)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                elevated = true,
                cornerRadius = dimens.radiusLarge,
                contentPadding = PaddingValues(dimens.lg),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.sm)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                    ) {
                        if (icon != null) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(dimens.iconMd),
                            )
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                        )
                    }
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(dimens.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(dimens.sm, Alignment.End),
                    ) {
                        if (dismissLabel != null) {
                            SoftButton(
                                text = dismissLabel,
                                onClick = onDismissRequest,
                                variant = SoftButtonVariant.SECONDARY,
                            )
                        }
                        SoftButton(
                            text = confirmLabel,
                            onClick = onConfirm,
                            variant = SoftButtonVariant.PRIMARY,
                        )
                    }
                }
            }
        }
    }
}

data class SoftToastMessage(
    val id: Long,
    val text: String,
    val isError: Boolean = false,
)

@Composable
fun SoftSnackbarHost(
    message: SoftToastMessage?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val motion = LocalYouFaaMotion.current

    LaunchedEffect(message?.id) {
        if (message != null) {
            delay(2800)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = message != null,
        enter = motion.snackbarEnter(),
        exit = motion.snackbarExit(),
        modifier = modifier,
    ) {
        if (message != null) {
            Row(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .softRaisedSurface(
                        colors = colors,
                        shape = RoundedCornerShape(dimens.radiusMedium),
                        containerColor = colors.elevatedCard,
                        cornerRadius = dimens.radiusMedium,
                        shadowOffset = 3.dp,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                    .padding(horizontal = dimens.md, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (message.isError) colors.error else colors.primary),
                )
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun SoftProgressIndicator(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    circular: Boolean = false,
) {
    val colors = LocalYouFaaColors.current
    val motion = LocalYouFaaMotion.current

    if (circular) {
        if (progress != null) {
            val animated by animateFloatAsState(
                targetValue = progress.coerceIn(0f, 1f),
                animationSpec = motion.mediumTween(),
                label = "circular_progress",
            )
            CircularProgressIndicator(
                progress = { animated },
                modifier = modifier,
                color = colors.primary,
                trackColor = colors.insetSurface,
                strokeCap = StrokeCap.Round,
            )
        } else {
            ScallopedStarburstLoader(
                size = YouFaaLoaderSize.MEDIUM,
                modifier = modifier,
            )
        }
    } else {
        if (progress != null) {
            val animated by animateFloatAsState(
                targetValue = progress.coerceIn(0f, 1f),
                animationSpec = motion.mediumTween(),
                label = "linear_progress",
            )
            LinearProgressIndicator(
                progress = { animated },
                modifier = modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = colors.primary,
                trackColor = colors.insetSurface,
                strokeCap = StrokeCap.Round,
            )
        } else {
            LinearProgressIndicator(
                modifier = modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = colors.primary,
                trackColor = colors.insetSurface,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

data class SoftMenuAction(
    val label: String,
    val icon: ImageVector? = null,
    val onClick: () -> Unit,
)

@Composable
fun SoftPopupMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    actions: List<SoftMenuAction>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier
            .background(colors.elevatedCard, RoundedCornerShape(dimens.radiusMedium)),
    ) {
        actions.forEach { action ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                    )
                },
                leadingIcon = action.icon?.let { icon ->
                    {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(dimens.iconSm),
                        )
                    }
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                onClick = {
                    onDismissRequest()
                    action.onClick()
                },
            )
        }
    }
}
