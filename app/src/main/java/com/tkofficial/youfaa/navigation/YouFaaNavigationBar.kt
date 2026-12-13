package com.tkofficial.youfaa.navigation

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Whatshot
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalHapticsEnabled
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaMotion
import com.tkofficial.youfaa.core.designsystem.softInsetSurface
import com.tkofficial.youfaa.core.designsystem.softRaisedSurface

enum class TopLevelDestination(
    val route: YouFaaRoute,
    val testKey: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(
        route = YouFaaRoute.Home,
        testKey = "home",
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
    ),
    SHORTS(
        route = YouFaaRoute.Shorts,
        testKey = "shorts",
        labelRes = R.string.nav_shorts,
        selectedIcon = Icons.Filled.Whatshot,
        unselectedIcon = Icons.Outlined.Whatshot,
    ),
    EXPLORE(
        route = YouFaaRoute.Explore(),
        testKey = "explore",
        labelRes = R.string.nav_explore,
        selectedIcon = Icons.Filled.Explore,
        unselectedIcon = Icons.Outlined.Explore,
    ),
    LIBRARY(
        route = YouFaaRoute.Library,
        testKey = "library",
        labelRes = R.string.nav_library,
        selectedIcon = Icons.Filled.VideoLibrary,
        unselectedIcon = Icons.Outlined.VideoLibrary,
    ),
    YOU(
        route = YouFaaRoute.You,
        testKey = "you",
        labelRes = R.string.nav_you,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person,
    ),
}

@Composable
fun YouFaaNavigationBar(
    selectedDestination: TopLevelDestination?,
    onSelectDestination: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val shape = RoundedCornerShape(26.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = dimens.md, vertical = dimens.xs),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .height(dimens.navigationBarHeight)
                .softRaisedSurface(
                    colors = colors,
                    shape = shape,
                    containerColor = colors.navigationBackground,
                    cornerRadius = 26.dp,
                    shadowOffset = 4.dp,
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TopLevelDestination.entries.forEach { destination ->
                NavigationItem(
                    destination = destination,
                    isSelected = destination == selectedDestination,
                    onClick = { onSelectDestination(destination) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun YouFaaNavigationRail(
    selectedDestination: TopLevelDestination?,
    onSelectDestination: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val shape = RoundedCornerShape(26.dp)

    Column(
        modifier = modifier
            .fillMaxHeight()
            .padding(start = dimens.md, top = dimens.lg, bottom = dimens.lg)
            .softRaisedSurface(
                colors = colors,
                shape = shape,
                containerColor = colors.navigationBackground,
                cornerRadius = 26.dp,
                shadowOffset = 4.dp,
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopLevelDestination.entries.forEach { destination ->
            NavigationItem(
                destination = destination,
                isSelected = destination == selectedDestination,
                onClick = { onSelectDestination(destination) },
                modifier = Modifier.widthIn(min = 72.dp),
            )
        }
    }
}

@Composable
fun NavigationItem(
    destination: TopLevelDestination,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val motion = LocalYouFaaMotion.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val itemShape = RoundedCornerShape(18.dp)

    val pillColor by animateColorAsState(
        targetValue = if (isSelected) colors.selectedNavigation else Color.Transparent,
        animationSpec = motion.colorSpec(),
        label = "nav_pill_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) colors.primary else colors.textSecondary,
        animationSpec = motion.colorSpec(),
        label = "nav_item_fg",
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isSelected && !motion.reducedMotion) 1.1f else 1f,
        animationSpec = motion.navSpring(),
        label = "nav_icon_scale",
    )

    val itemBgModifier = if (isSelected) {
        Modifier.softInsetSurface(
            colors = colors,
            shape = itemShape,
            containerColor = pillColor,
            cornerRadius = 18.dp,
            focused = false,
        )
    } else {
        Modifier.clip(itemShape)
    }

    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
            .then(itemBgModifier)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = colors.primary.copy(alpha = 0.16f)),
                role = Role.Tab,
                onClick = {
                    if (hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClick()
                },
            )
            .semantics { selected = isSelected }
            .testTag("nav_item_${destination.testKey}")
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Text(
            text = stringResource(destination.labelRes),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (isSelected) colors.textPrimary else colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
