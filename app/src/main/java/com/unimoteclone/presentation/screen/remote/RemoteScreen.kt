package com.unimoteclone.presentation.screen.remote

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.unimoteclone.domain.model.RemoteCommand
import com.unimoteclone.presentation.component.ChannelRocker
import com.unimoteclone.presentation.component.Dpad
import com.unimoteclone.presentation.component.ModeSwitcherTabs
import com.unimoteclone.presentation.component.RemoteMode
import com.unimoteclone.presentation.component.RoundKey
import com.unimoteclone.presentation.component.VolumeRocker
import com.unimoteclone.presentation.component.glassSurface
import com.unimoteclone.presentation.theme.MotionDurations
import com.unimoteclone.presentation.theme.MotionEasings
import com.unimoteclone.presentation.theme.MotionSprings
import com.unimoteclone.presentation.theme.confirmHaptic
import com.unimoteclone.presentation.theme.danger
import com.unimoteclone.presentation.theme.keyHaptic
import com.unimoteclone.presentation.theme.pressDip
import com.unimoteclone.presentation.theme.pressScale
import com.unimoteclone.presentation.theme.rememberReducedMotion
import com.unimoteclone.presentation.theme.success
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun RemoteScreen(
    tvId: Long,
    viewModel: RemoteViewModel = hiltViewModel()
) {
    val modes = remember {
        listOf(
            RemoteMode.DPAD,
            RemoteMode.TOUCHPAD,
            RemoteMode.MEDIA,
            RemoteMode.APPS
        )
    }
    // Swipe sideways between remote modes; the pager is the source of truth.
    val pagerState = rememberPagerState(initialPage = 0) { modes.size }
    val scope = rememberCoroutineScope()
    val currentMode = modes[pagerState.currentPage]
    val reducedMotion by rememberReducedMotion()

    // Real saved TV + live connection state from the repository.
    val tv = viewModel.tv
    val isConnected = viewModel.isConnected && tv != null
    val isConnecting = viewModel.isConnecting
    val sendCommand: (RemoteCommand) -> Unit = { command -> viewModel.sendCommand(command) }

    // Phone-as-keyboard sheet, opened from the keyboard button in the header.
    var showKeyboard by remember { mutableStateOf(false) }

    // The sheet floats above the remote; a Box lets it sit over the dock too.
    Box(modifier = Modifier.fillMaxSize()) {
        // Transparent so the shared GlassBackground shows through the glass controls.
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            RemoteHeader(
                tvName = tv?.name ?: "Your TV",
                isConnected = isConnected,
                isConnecting = isConnecting,
                onPower = { sendCommand(RemoteCommand.KeyPress(RemoteCommand.Key.POWER)) },
                onReconnect = { viewModel.connect() },
                onKeyboard = { showKeyboard = true }
            )

            // Subtle page indicator dot row for the swipeable tabs.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val dotSpec = if (reducedMotion) {
                    snap<Color>()
                } else {
                    tween(durationMillis = MotionDurations.Quick, easing = MotionEasings.EaseOut)
                }
                val dotWidthSpec = if (reducedMotion) {
                    snap<androidx.compose.ui.unit.Dp>()
                } else {
                    tween(durationMillis = MotionDurations.Quick, easing = MotionEasings.EaseInOut)
                }
                modes.indices.forEach { index ->
                    val active = index == pagerState.currentPage
                    val dotColor by animateColorAsState(
                        targetValue = if (active) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                        animationSpec = dotSpec,
                        label = "dotColor"
                    )
                    val dotWidth by animateDpAsState(
                        targetValue = if (active) 18.dp else 6.dp,
                        animationSpec = dotWidthSpec,
                        label = "dotWidth"
                    )
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(width = dotWidth, height = 6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(dotColor)
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                when (modes[page]) {
                    RemoteMode.DPAD -> DpadRemote(isConnected = isConnected, onCommand = sendCommand)
                    RemoteMode.TOUCHPAD -> TouchpadRemote(isConnected = isConnected, onCommand = sendCommand)
                    RemoteMode.MEDIA -> MediaRemote(isConnected = isConnected, onCommand = sendCommand)
                    RemoteMode.APPS -> AppsRemote(isConnected = isConnected, onCommand = sendCommand)
                }
            }

            ModeSwitcherTabs(
                currentMode = currentMode,
                onModeChange = { mode ->
                    val index = modes.indexOf(mode)
                    if (index >= 0) {
                        if (reducedMotion) {
                            scope.launch { pagerState.scrollToPage(index) }
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = index,
                                    animationSpec = tween(
                                        durationMillis = MotionDurations.Tab,
                                        easing = MotionEasings.EaseOut
                                    )
                                )
                            }
                        }
                    }
                },
                onShortcut = sendCommand,
                supportedModes = modes
            )
        }
        }

        PhoneKeyboardPanel(
            visible = showKeyboard,
            tvName = tv?.name ?: "Your TV",
            isSending = viewModel.isSendingText,
            error = viewModel.textError,
            onTyping = { viewModel.clearTextError() },
            onDismiss = {
                showKeyboard = false
                viewModel.clearTextError()
            },
            onSend = { text, pressEnter, onResult ->
                viewModel.sendText(text, pressEnter, onResult)
            }
        )
    }
}

@Composable
private fun RemoteHeader(
    tvName: String,
    isConnected: Boolean,
    isConnecting: Boolean,
    onPower: () -> Unit,
    onReconnect: () -> Unit,
    onKeyboard: () -> Unit
) {
    val reducedMotion by rememberReducedMotion()
    // A slow breath on the connection dot: the one always-on cue on this screen.
    val statusTransition = rememberInfiniteTransition(label = "statusDot")
    val statusPulse by statusTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "statusPulse"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .glassSurface(shape = CircleShape, elevation = 4.dp, strength = 0.85f),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Tv,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = tvName,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val statusColor = when {
                isConnected -> MaterialTheme.colorScheme.success
                isConnecting -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.danger
            }
            val statusText = when {
                isConnected -> "Connected · Wi-Fi"
                isConnecting -> "Connecting…"
                else -> "Disconnected · Tap to retry"
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .then(
                        if (!isConnected && !isConnecting) {
                            Modifier.clickable(onClick = onReconnect)
                        } else {
                            Modifier
                        }
                    )
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .graphicsLayer {
                            val s = if (reducedMotion) 1f else statusPulse
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isConnected || isConnecting) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    } else {
                        MaterialTheme.colorScheme.danger.copy(alpha = 0.9f)
                    }
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        val interaction = remember { MutableInteractionSource() }
        val view = LocalView.current
        val dangerColor = MaterialTheme.colorScheme.danger

        // Phone keyboard: opens the typing sheet for whatever field is
        // focused on the TV. Sits beside power so it is one tap from any mode.
        val keyboardInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(48.dp)
                .pressScale(keyboardInteraction, pressedScale = 0.92f)
                .glassSurface(
                    shape = CircleShape,
                    elevation = if (isConnected) 6.dp else 0.dp,
                    strength = if (isConnected) 0.9f else 0.5f
                )
                .clickable(
                    interactionSource = keyboardInteraction,
                    indication = null,
                    enabled = isConnected,
                    role = Role.Button,
                    onClick = {
                        view.keyHaptic()
                        onKeyboard()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Keyboard,
                contentDescription = "Open phone keyboard",
                tint = if (isConnected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                },
                modifier = Modifier
                    .size(24.dp)
                    .pressDip(keyboardInteraction, dipScale = 0.86f)
            )
        }

        Spacer(Modifier.width(10.dp))

        Box(
            modifier = Modifier
                .size(48.dp)
                .pressScale(interaction, pressedScale = 0.94f)
                // Raised rounded glass with a faint red tint, so the power key
                // sits visibly on top of the header without competing with OK.
                .shadow(
                    elevation = if (isConnected) 6.dp else 0.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = dangerColor.copy(alpha = 0.32f),
                    spotColor = dangerColor.copy(alpha = 0.42f)
                )
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            dangerColor.copy(alpha = 0.24f),
                            dangerColor.copy(alpha = 0.10f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.24f),
                            dangerColor.copy(alpha = 0.30f)
                        )
                    ),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = isConnected,
                    onClick = {
                        view.confirmHaptic()
                        onPower()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PowerSettingsNew,
                contentDescription = "Power",
                tint = MaterialTheme.colorScheme.danger,
                modifier = Modifier
                    .size(24.dp)
                    .pressDip(interaction, dipScale = 0.84f)
            )
        }
    }
}

@Composable
fun DpadRemote(
    isConnected: Boolean,
    onCommand: (RemoteCommand) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        // Centre the block like the other pages so the composition does not
        // jump up and down when swiping between tabs; still scrolls if short.
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(Modifier.height(4.dp))

        Dpad(onCommand = onCommand, enabled = isConnected)

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VolumeRocker(
                onCommand = onCommand,
                enabled = isConnected,
                modifier = Modifier.weight(1f)
            )
            ChannelRocker(
                onCommand = onCommand,
                enabled = isConnected,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionButton(
                icon = Icons.Rounded.Home,
                label = "Home",
                enabled = isConnected,
                onClick = { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.HOME)) }
            )
            QuickActionButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                label = "Back",
                enabled = isConnected,
                onClick = { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.BACK)) }
            )
            QuickActionButton(
                icon = Icons.Rounded.Input,
                label = "Input",
                enabled = isConnected,
                onClick = { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.INPUT)) }
            )
            QuickActionButton(
                icon = Icons.Rounded.Menu,
                label = "Menu",
                enabled = isConnected,
                onClick = { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.MENU)) }
            )
        }

        Spacer(Modifier.height(4.dp))
    }
}

/**
 * Playback page: the transport keys most people reach for while watching.
 * Play/Pause is one large key that swaps its icon and springs on each tap.
 */
@Composable
fun MediaRemote(
    isConnected: Boolean,
    onCommand: (RemoteCommand) -> Unit
) {
    var isPlaying by remember { mutableStateOf(false) }
    val view = LocalView.current
    val reducedMotion by rememberReducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val iconTint = if (isConnected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    }
    val primary = MaterialTheme.colorScheme.primary

    // The big key gives a quick pop every time playback state flips.
    val playPop = remember { Animatable(1f) }
    LaunchedEffect(isPlaying) {
        if (!reducedMotion) {
            playPop.snapTo(0.9f)
            playPop.animateTo(1f, animationSpec = MotionSprings.TabPop)
        } else {
            playPop.snapTo(1f)
        }
    }
    // Shadow deepens while playing so the key looks "lit"; dead flat when disconnected.
    val playElevation by animateDpAsState(
        targetValue = when {
            !isConnected -> 0.dp
            isPlaying -> 14.dp
            else -> 8.dp
        },
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MotionDurations.Press, easing = MotionEasings.EaseOut)
        },
        label = "playElevation"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Playback",
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        )

        Spacer(Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundKey(
                icon = Icons.Rounded.FastRewind,
                description = "Rewind",
                size = 68,
                iconSize = 32,
                tint = iconTint,
                enabled = isConnected,
                nudgeX = -3f
            ) { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.REWIND)) }

            Spacer(Modifier.width(22.dp))

            // Play/Pause is the page's one primary action, so it wears the same
            // accent face as the remote's OK key: the eye lands on it first.
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .pressScale(interaction, pressedScale = 0.94f)
                    .graphicsLayer {
                        scaleX = playPop.value
                        scaleY = playPop.value
                    }
                    .shadow(
                        elevation = playElevation,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = primary.copy(alpha = 0.45f),
                        spotColor = primary.copy(alpha = 0.6f)
                    )
                    .clip(CircleShape)
                    .background(
                        if (isConnected) {
                            Brush.verticalGradient(
                                listOf(
                                    lerp(primary, Color.White, 0.22f),
                                    primary,
                                    lerp(primary, Color.Black, 0.08f)
                                )
                            )
                        } else {
                            SolidColor(primary.copy(alpha = 0.3f))
                        }
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = isConnected,
                        onClick = {
                            view.confirmHaptic()
                            isPlaying = !isPlaying
                            onCommand(
                                RemoteCommand.KeyPress(
                                    if (isPlaying) RemoteCommand.Key.PLAY
                                    else RemoteCommand.Key.PAUSE
                                )
                            )
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = {
                            if (reducedMotion) {
                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            } else {
                                (fadeIn(tween(MotionDurations.Quick, easing = MotionEasings.EaseOut)) +
                                    scaleIn(initialScale = 0.7f, animationSpec = tween(MotionDurations.Quick, easing = MotionEasings.EaseOut))) togetherWith
                                    (fadeOut(tween(MotionDurations.Quick)) +
                                        scaleOut(targetScale = 0.7f, animationSpec = tween(MotionDurations.Quick)))
                            }
                        },
                        label = "playPauseIcon"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause" else "Play",
                            tint = if (!isConnected) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                            } else {
                                MaterialTheme.colorScheme.onPrimary
                            },
                            modifier = Modifier.size(46.dp)
                        )
                    }
            }

            Spacer(Modifier.width(22.dp))

            RoundKey(
                icon = Icons.Rounded.FastForward,
                description = "Fast forward",
                size = 68,
                iconSize = 32,
                tint = iconTint,
                enabled = isConnected,
                nudgeX = 3f
            ) { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.FAST_FORWARD)) }
        }

        Spacer(Modifier.height(22.dp))

        RoundKey(
            icon = Icons.Rounded.Stop,
            description = "Stop",
            size = 60,
            iconSize = 26,
            tint = iconTint,
            enabled = isConnected
        ) {
            isPlaying = false
            onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.STOP))
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = if (isPlaying) "Playing" else "Paused",
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        )
    }
}

/**
 * Streaming apps page: four brand shortcuts as large glass tiles. Each tile
 * is tinted by its brand and dipped on press, so the grid still feels like
 * part of the remote rather than a plain list.
 */
@Composable
fun AppsRemote(
    isConnected: Boolean,
    onCommand: (RemoteCommand) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Same quiet section label as the Media page, so both pages read as
        // siblings instead of one having a heading and the other not.
        Text(
            text = "Streaming apps",
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        )

        Spacer(Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppTile(
                label = "Netflix",
                icon = Icons.Rounded.Movie,
                brandColor = Color(0xFFFF4D57),
                enabled = isConnected,
                modifier = Modifier.weight(1f),
                onClick = { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.NETFLIX)) }
            )
            AppTile(
                label = "YouTube",
                icon = Icons.Rounded.PlayCircle,
                brandColor = Color(0xFFFF4444),
                enabled = isConnected,
                modifier = Modifier.weight(1f),
                onClick = { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.YOUTUBE)) }
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppTile(
                label = "Prime Video",
                icon = Icons.Rounded.ShoppingBag,
                brandColor = Color(0xFF2BB8F0),
                enabled = isConnected,
                modifier = Modifier.weight(1f),
                onClick = { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.PRIME)) }
            )
            AppTile(
                label = "Disney+",
                icon = Icons.Rounded.AutoAwesome,
                brandColor = Color(0xFF8B9BFF),
                enabled = isConnected,
                modifier = Modifier.weight(1f),
                onClick = { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.DISNEY)) }
            )
        }
    }
}

@Composable
private fun AppTile(
    label: String,
    icon: ImageVector,
    brandColor: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    Column(
        modifier = modifier
            .height(148.dp)
            .pressScale(interaction, pressedScale = 0.95f)
            .glassSurface(
                shape = shape,
                elevation = if (enabled) 6.dp else 2.dp,
                strength = 0.85f,
                border = brandColor.copy(alpha = if (enabled) 0.32f else 0.12f)
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = {
                    view.confirmHaptic()
                    onClick()
                }
            )
            .padding(horizontal = 12.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .pressDip(interaction, dipScale = 0.86f)
                .shadow(
                    elevation = if (enabled) 6.dp else 0.dp,
                    shape = RoundedCornerShape(18.dp),
                    clip = false,
                    ambientColor = brandColor.copy(alpha = 0.45f),
                    spotColor = brandColor.copy(alpha = 0.55f)
                )
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            brandColor.copy(alpha = 0.30f),
                            brandColor.copy(alpha = 0.14f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) brandColor else brandColor.copy(alpha = 0.4f),
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.92f else 0.35f),
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun TouchpadRemote(
    isConnected: Boolean,
    onCommand: (RemoteCommand) -> Unit
) {
    // Keep the latest callback without restarting in-flight gestures when the
    // screen recomposes (e.g. when the readout label changes).
    val currentOnCommand by rememberUpdatedState(onCommand)
    var lastGesture by remember { mutableStateOf("Tap to select") }
    var isTouching by remember { mutableStateOf(false) }
    var hasTouched by remember { mutableStateOf(false) }
    var followOffset by remember { mutableStateOf(Offset.Zero) }
    val ripple = remember { Animatable(1f) }
    var rippleCenter by remember { mutableStateOf(Offset.Zero) }
    val reducedMotion by rememberReducedMotion()
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val padShape = RoundedCornerShape(28.dp)
    val padHighlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)

    // The pad content leans a little toward the finger while swiping, then
    // settles back when released. Held still under reduced motion.
    val followX by animateFloatAsState(
        targetValue = if (reducedMotion) 0f else followOffset.x,
        animationSpec = if (reducedMotion) snap() else MotionSprings.Settle,
        label = "padFollowX"
    )
    val followY by animateFloatAsState(
        targetValue = if (reducedMotion) 0f else followOffset.y,
        animationSpec = if (reducedMotion) snap() else MotionSprings.Settle,
        label = "padFollowY"
    )

    // The glass surface carries its own light border; this extra outline only
    // lights up while a finger is down on the pad.
    val borderColor by animateColorAsState(
        targetValue = if (isTouching) {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = MotionDurations.Press, easing = MotionEasings.EaseOut),
        label = "padBorder"
    )

    // Idle hint: a gentle drift on the hand icon shows the gesture without
    // words. It stops for good the first time the pad is touched.
    val hint = rememberInfiniteTransition(label = "padHint")
    val hintDrift by hint.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hintDrift"
    )
    val showHint = !hasTouched && !reducedMotion && isConnected

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .glassSurface(shape = padShape, elevation = 10.dp, strength = 0.9f)
                .border(1.dp, borderColor, padShape)
                // A soft ripple spreads from wherever the finger landed.
                .drawBehind {
                    if (ripple.value < 1f) {
                        drawCircle(
                            color = padHighlight.copy(alpha = (1f - ripple.value) * 0.5f),
                            radius = 18.dp.toPx() + 120.dp.toPx() * ripple.value,
                            center = rippleCenter
                        )
                    }
                }
                .pointerInput(isConnected) {
                    if (!isConnected) return@pointerInput
                    detectTapGestures(onTap = { tapOffset ->
                        hasTouched = true
                        view.keyHaptic()
                        lastGesture = "Tap · OK"
                        currentOnCommand(RemoteCommand.KeyPress(RemoteCommand.Key.OK))
                        if (!reducedMotion) {
                            rippleCenter = tapOffset
                            scope.launch {
                                ripple.snapTo(0f)
                                ripple.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = MotionDurations.Ripple,
                                        easing = MotionEasings.EaseOut
                                    )
                                )
                            }
                        }
                    })
                }
                .pointerInput(isConnected) {
                    if (!isConnected) return@pointerInput
                    var total = Offset.Zero
                    val swipeThreshold = 28.dp.toPx()
                    detectDragGestures(
                        onDragStart = {
                            total = Offset.Zero
                            hasTouched = true
                            isTouching = true
                            lastGesture = "Swipe…"
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            total += dragAmount
                            followOffset = Offset(
                                x = total.x.coerceIn(-14f, 14f),
                                y = total.y.coerceIn(-14f, 14f)
                            )
                            lastGesture = when {
                                abs(total.x) > abs(total.y) ->
                                    if (total.x > 0) "Swipe right" else "Swipe left"
                                else ->
                                    if (total.y > 0) "Swipe down" else "Swipe up"
                            }
                        },
                        onDragEnd = {
                            isTouching = false
                            followOffset = Offset.Zero
                            val dx = total.x
                            val dy = total.y
                            if (dx * dx + dy * dy > swipeThreshold * swipeThreshold) {
                                val key = if (abs(dx) > abs(dy)) {
                                    if (dx > 0) RemoteCommand.Key.RIGHT else RemoteCommand.Key.LEFT
                                } else {
                                    if (dy > 0) RemoteCommand.Key.DOWN else RemoteCommand.Key.UP
                                }
                                lastGesture = when (key) {
                                    RemoteCommand.Key.RIGHT -> "Swipe right"
                                    RemoteCommand.Key.LEFT -> "Swipe left"
                                    RemoteCommand.Key.DOWN -> "Swipe down"
                                    else -> "Swipe up"
                                }
                                view.keyHaptic()
                                currentOnCommand(RemoteCommand.KeyPress(key))
                            } else {
                                lastGesture = "Tap to select"
                            }
                        },
                        onDragCancel = {
                            isTouching = false
                            followOffset = Offset.Zero
                            lastGesture = "Tap to select"
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.graphicsLayer {
                    translationX = followX
                    translationY = followY
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .graphicsLayer {
                            translationY = if (showHint) hintDrift else 0f
                        }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = "Swipe to navigate",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap anywhere to select",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // The readout changes in place; a short cross-fade explains the swap.
        AnimatedContent(
            targetState = lastGesture,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    fadeIn(tween(MotionDurations.Quick, easing = MotionEasings.EaseOut)) togetherWith
                        fadeOut(tween(MotionDurations.Quick, easing = MotionEasings.EaseInOut))
                }
            },
            label = "gestureReadout"
        ) { gesture ->
            Text(
                text = gesture,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
fun RowScope.QuickActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    Column(
        modifier = Modifier
            .weight(1f)
            .pressScale(interaction, pressedScale = 0.96f)
            .glassSurface(shape = shape, elevation = 5.dp, strength = 0.8f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = {
                    view.keyHaptic()
                    onClick()
                }
            )
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
            modifier = Modifier
                .size(22.dp)
                .pressDip(interaction, dipScale = 0.82f)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.7f else 0.3f)
        )
    }
}
