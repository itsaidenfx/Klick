package com.unimoteclone.presentation.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unimoteclone.domain.model.RemoteCommand
import com.unimoteclone.presentation.theme.MotionDurations
import com.unimoteclone.presentation.theme.MotionEasings
import com.unimoteclone.presentation.theme.MotionSprings
import com.unimoteclone.presentation.theme.keyHaptic
import com.unimoteclone.presentation.theme.pressScale
import com.unimoteclone.presentation.theme.rememberReducedMotion

/**
 * Floating pill navigation dock with only working destinations:
 * - filled icon for the active tab, outlined icon for inactive tabs
 * - springy icon bounce on activation (skipped when the system reduces motion)
 * - long-press a tab for quick shortcuts, with haptic feedback
 * - >= 48dp tap targets and Tab semantics for screen readers
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ModeSwitcherTabs(
    currentMode: RemoteMode,
    onModeChange: (RemoteMode) -> Unit,
    onShortcut: (RemoteCommand) -> Unit = {},
    supportedModes: List<RemoteMode> = listOf(
        RemoteMode.DPAD,
        RemoteMode.TOUCHPAD,
        RemoteMode.MEDIA,
        RemoteMode.APPS
    ),
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(34.dp)

    // Floating pill: it hugs its tabs instead of stretching edge to edge, and
    // sits centred above the bottom edge so the remote content stays visible
    // around it. The strongest glass layer on the screen, so it reads as a
    // deck resting over the controls.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .glassSurface(shape = pillShape, elevation = 22.dp, strength = 0.95f)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            // A little air between tabs so neighbouring labels never touch.
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            supportedModes.forEach { mode ->
                ModeTab(
                    mode = mode,
                    selected = mode == currentMode,
                    onClick = { onModeChange(mode) },
                    onShortcut = onShortcut
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModeTab(
    mode: RemoteMode,
    selected: Boolean,
    onClick: () -> Unit,
    onShortcut: (RemoteCommand) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val reducedMotion by rememberReducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val colorSpec = tween<Color>(
        durationMillis = MotionDurations.Quick,
        easing = MotionEasings.EaseOut
    )

    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface
        // 0.62 instead of 0.5: unselected labels stay clearly readable at 12sp.
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
        animationSpec = colorSpec,
        label = "tabColor"
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
        else Color.Transparent,
        animationSpec = colorSpec,
        label = "tabIndicator"
    )

    // Filled icon when active, outlined icon otherwise.
    val icon = if (selected) mode.filledIcon else mode.outlinedIcon

    // A quick pop when the tab becomes active: the icon and the pill behind it
    // both start slightly small and spring to full size. Kept short because
    // tabs are tapped many times a day; skipped entirely under reduced motion.
    val iconScale = remember { Animatable(1f) }
    val indicatorScale = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected && !reducedMotion) {
            iconScale.snapTo(0.9f)
            indicatorScale.snapTo(0.82f)
            iconScale.animateTo(targetValue = 1f, animationSpec = MotionSprings.TabPop)
            indicatorScale.animateTo(targetValue = 1f, animationSpec = MotionSprings.TabPop)
        } else {
            iconScale.snapTo(1f)
            indicatorScale.snapTo(1f)
        }
    }

    var menuExpanded by remember { mutableStateOf(false) }

    Box {
        Column(
            modifier = modifier
                .pressScale(interaction, pressedScale = 0.95f)
                .clip(RoundedCornerShape(28.dp))
                .combinedClickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = {
                        view.keyHaptic()
                        onClick()
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    }
                )
                .semantics(mergeDescendants = true) {
                    role = Role.Tab
                    this.selected = selected
                }
                .padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = indicatorScale.value
                        scaleY = indicatorScale.value
                    }
                    .clip(RoundedCornerShape(999.dp))
                    .background(indicatorColor)
                    // Roomier now that the pill hugs its content instead of
                    // stretching across the whole screen.
                    .padding(horizontal = 22.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = mode.label,
                    tint = contentColor,
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            scaleX = iconScale.value
                            scaleY = iconScale.value
                        }
                )
            }
            Text(
                text = mode.label,
                fontSize = 12.sp,
                // Explicit line height leaves room for descenders (p, y) so the
                // single-line label never gets trimmed at the baseline.
                lineHeight = 16.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        TabShortcutMenu(
            mode = mode,
            expanded = menuExpanded,
            onDismiss = { menuExpanded = false },
            onShortcut = onShortcut
        )
    }
}

@Composable
private fun TabShortcutMenu(
    mode: RemoteMode,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onShortcut: (RemoteCommand) -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        mode.shortcuts.forEach { (label, key) ->
            DropdownMenuItem(
                text = { Text(text = label, fontSize = 14.sp) },
                onClick = {
                    onShortcut(RemoteCommand.KeyPress(key))
                    onDismiss()
                }
            )
        }
    }
}

enum class RemoteMode(
    val filledIcon: ImageVector,
    val outlinedIcon: ImageVector,
    val label: String,
    val shortcuts: List<Pair<String, RemoteCommand.Key>> = emptyList()
) {
    TOUCHPAD(
        filledIcon = Icons.Rounded.TouchApp,
        outlinedIcon = Icons.Outlined.TouchApp,
        label = "Touchpad",
        shortcuts = listOf(
            "Select (OK)" to RemoteCommand.Key.OK,
            "Back" to RemoteCommand.Key.BACK
        )
    ),
    DPAD(
        filledIcon = Icons.Rounded.GridView,
        outlinedIcon = Icons.Outlined.GridView,
        label = "D-pad",
        shortcuts = listOf(
            "Power" to RemoteCommand.Key.POWER,
            "Home" to RemoteCommand.Key.HOME,
            "Back" to RemoteCommand.Key.BACK,
            "Input" to RemoteCommand.Key.INPUT
        )
    ),
    MEDIA(
        filledIcon = Icons.Rounded.PlayCircle,
        outlinedIcon = Icons.Outlined.PlayCircle,
        label = "Media",
        shortcuts = listOf(
            "Play / Pause" to RemoteCommand.Key.PLAY,
            "Rewind" to RemoteCommand.Key.REWIND,
            "Fast forward" to RemoteCommand.Key.FAST_FORWARD,
            "Stop" to RemoteCommand.Key.STOP
        )
    ),
    APPS(
        filledIcon = Icons.Rounded.Apps,
        outlinedIcon = Icons.Outlined.Apps,
        label = "Apps",
        shortcuts = listOf(
            "Netflix" to RemoteCommand.Key.NETFLIX,
            "YouTube" to RemoteCommand.Key.YOUTUBE,
            "Prime Video" to RemoteCommand.Key.PRIME,
            "Disney+" to RemoteCommand.Key.DISNEY
        )
    )
}
