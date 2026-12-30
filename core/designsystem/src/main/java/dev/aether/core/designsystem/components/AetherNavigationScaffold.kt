package dev.aether.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.aether.core.designsystem.theme.AetherMotion
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.rememberReducedMotion

data class AetherNavItem(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon
)

val LocalAetherWindowMargin = compositionLocalOf<Dp> { 16.dp }
val LocalAetherIsWideScreen = compositionLocalOf { false }

@Composable
fun AetherNavigationScaffold(
    items: List<AetherNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    showChrome: Boolean,
    fabIcon: ImageVector?,
    fabContentDescription: String?,
    onFabClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (contentPadding: PaddingValues) -> Unit
) {
    val haptics = rememberAetherHaptics()
    val reducedMotion = rememberReducedMotion()
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp
        val windowMargin = if (isWideScreen) 24.dp else 16.dp

        CompositionLocalProvider(
            LocalAetherWindowMargin provides windowMargin,
            LocalAetherIsWideScreen provides isWideScreen
        ) {
            if (isWideScreen) {
                val railInsets = WindowInsets.statusBars
                    .union(WindowInsets.navigationBars)
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)
                val railStartInset = WindowInsets.statusBars
                    .union(WindowInsets.navigationBars)
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Start)
                val wideContentPadding = WindowInsets.navigationBars
                    .union(WindowInsets.displayCutout.only(WindowInsetsSides.Bottom))
                    .only(WindowInsetsSides.Bottom)
                    .asPaddingValues()

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    AnimatedVisibility(
                        visible = showChrome,
                        enter = if (reducedMotion) fadeIn() else fadeIn(AetherMotion.defaultEffectsSpring()) + expandHorizontally(AetherMotion.defaultSpatialSpring()),
                        exit = if (reducedMotion) fadeOut() else fadeOut(AetherMotion.fastEffectsSpring()) + shrinkHorizontally(AetherMotion.defaultSpatialSpring())
                    ) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            windowInsets = railInsets,
                            header = if (fabIcon != null) {
                                {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    FloatingActionButton(
                                        onClick = {
                                            haptics.tick()
                                            onFabClick()
                                        },
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ) {
                                        Icon(
                                            imageVector = fabIcon,
                                            contentDescription = fabContentDescription
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            } else null
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            items.forEachIndexed { index, item ->
                                val selected = index == selectedIndex
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        if (!selected) {
                                            haptics.tick()
                                            onSelect(index)
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.icon,
                                            contentDescription = null
                                        )
                                    },
                                    label = {
                                        CompositionLocalProvider(
                                            LocalDensity provides Density(
                                                density = density.density,
                                                fontScale = density.fontScale.coerceAtMost(1.15f)
                                            )
                                        ) {
                                            Text(
                                                text = item.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .consumeWindowInsets(railStartInset)
                    ) {
                        content(wideContentPadding)
                    }
                }
            } else {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        AnimatedVisibility(
                            visible = showChrome,
                            enter = if (reducedMotion) fadeIn() else fadeIn(AetherMotion.defaultEffectsSpring()) + expandVertically(AetherMotion.defaultSpatialSpring(), expandFrom = Alignment.Bottom),
                            exit = if (reducedMotion) fadeOut() else fadeOut(AetherMotion.fastEffectsSpring()) + shrinkVertically(AetherMotion.defaultSpatialSpring(), shrinkTowards = Alignment.Bottom)
                        ) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                tonalElevation = 0.dp
                            ) {
                                items.forEachIndexed { index, item ->
                                    val selected = index == selectedIndex
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            if (!selected) {
                                                haptics.tick()
                                                onSelect(index)
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.icon,
                                                contentDescription = null
                                            )
                                        },
                                        label = {
                                            CompositionLocalProvider(
                                                LocalDensity provides Density(
                                                    density = density.density,
                                                    fontScale = density.fontScale.coerceAtMost(1.45f)
                                                )
                                            ) {
                                                Text(
                                                    text = item.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                        }
                    },
                    floatingActionButton = {
                        AnimatedVisibility(
                            visible = showChrome && fabIcon != null,
                            enter = if (reducedMotion) fadeIn() else fadeIn(AetherMotion.fastEffectsSpring()) + scaleIn(initialScale = 0.85f, animationSpec = AetherMotion.fastSpatialSpring()),
                            exit = if (reducedMotion) fadeOut() else fadeOut(AetherMotion.fastEffectsSpring()) + scaleOut(targetScale = 0.85f, animationSpec = AetherMotion.fastSpatialSpring())
                        ) {
                            val icon = fabIcon ?: return@AnimatedVisibility
                            FloatingActionButton(
                                onClick = {
                                    haptics.tick()
                                    onFabClick()
                                },
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = fabContentDescription
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        content(innerPadding)
                    }
                }
            }
        }
    }
}
