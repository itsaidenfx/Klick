package com.unimoteclone.presentation.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unimoteclone.domain.model.RemoteCommand
import com.unimoteclone.presentation.theme.MotionDurations
import com.unimoteclone.presentation.theme.MotionEasings
import com.unimoteclone.presentation.theme.keyHaptic
import com.unimoteclone.presentation.theme.pressDip
import com.unimoteclone.presentation.theme.pressNudge
import com.unimoteclone.presentation.theme.pressScale
import com.unimoteclone.presentation.theme.rememberReducedMotion

@Composable
internal fun RoundKey(
    icon: ImageVector,
    description: String,
    size: Int,
    iconSize: Int,
    tint: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    nudgeX: Float = 0f,
    nudgeY: Float = 0f,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    val reducedMotion by rememberReducedMotion()
    val pressed by interaction.collectIsPressedAsState()

    // The key physically sinks toward the plate while held: the shadow shortens
    // at the same pace as the scale, so it reads as depth rather than a shrink.
    val elevation by animateDpAsState(
        targetValue = when {
            !enabled -> 0.dp
            pressed -> 1.dp
            else -> 3.dp
        },
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MotionDurations.Press, easing = MotionEasings.EaseOut)
        },
        label = "keyElevation"
    )

    Box(
        modifier = modifier
            .size(size.dp)
            .pressScale(interaction, pressedScale = 0.92f)
            // Small raised glass key: low strength so the plate beneath it stays the hero.
            .glassSurface(
                shape = CircleShape,
                elevation = elevation,
                strength = 0.78f,
                tint = MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = {
                    view.keyHaptic()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier
                .size(iconSize.dp)
                // Arrow keys lean toward the direction they send.
                .pressNudge(interaction, dxDp = nudgeX, dyDp = nudgeY)
        )
    }
}

/** Circular D-pad with directional keys around a raised OK button. */
@Composable
fun Dpad(
    onCommand: (RemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val iconTint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    }

    // Plate 264dp, arrow keys 60dp tucked 12dp from the edge, OK 96dp in the
    // middle: a clear 12dp band separates OK from every arrow so the keys
    // never look crowded.
    Box(
        modifier = modifier
            .size(264.dp)
            .glassSurface(
                shape = CircleShape,
                elevation = 14.dp,
                strength = 0.95f,
                tint = MaterialTheme.colorScheme.surface
            ),
        contentAlignment = Alignment.Center
    ) {
        RoundKey(
            icon = Icons.Default.KeyboardArrowUp,
            description = "Navigate Up",
            size = 60,
            iconSize = 32,
            tint = iconTint,
            enabled = enabled,
            nudgeY = -3f,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
        ) { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.UP)) }

        RoundKey(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            description = "Navigate Left",
            size = 60,
            iconSize = 32,
            tint = iconTint,
            enabled = enabled,
            nudgeX = -3f,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
        ) { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.LEFT)) }

        RoundKey(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            description = "Navigate Right",
            size = 60,
            iconSize = 32,
            tint = iconTint,
            enabled = enabled,
            nudgeX = 3f,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
        ) { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.RIGHT)) }

        RoundKey(
            icon = Icons.Default.KeyboardArrowDown,
            description = "Navigate Down",
            size = 60,
            iconSize = 32,
            tint = iconTint,
            enabled = enabled,
            nudgeY = 3f,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp)
        ) { onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.DOWN)) }

        val okInteraction = remember { MutableInteractionSource() }
        val view = LocalView.current
        val primary = MaterialTheme.colorScheme.primary
        val reducedMotion by rememberReducedMotion()
        val okPressed by okInteraction.collectIsPressedAsState()
        // The main key sits high on its accent shadow and drops when pressed.
        val okElevation by animateDpAsState(
            targetValue = when {
                !enabled -> 0.dp
                okPressed -> 6.dp
                else -> 12.dp
            },
            animationSpec = if (reducedMotion) {
                snap()
            } else {
                tween(durationMillis = MotionDurations.Press, easing = MotionEasings.EaseOut)
            },
            label = "okElevation"
        )
        Box(
            modifier = Modifier
                .size(96.dp)
                .pressScale(okInteraction, pressedScale = 0.95f)
                // The one vivid key: raised on an accent-tinted shadow with a
                // softly lit face so it reads as the main button of the remote.
                .shadow(
                    elevation = okElevation,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = primary.copy(alpha = 0.45f),
                    spotColor = primary.copy(alpha = 0.6f)
                )
                .clip(CircleShape)
                .background(
                    if (enabled) {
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
                    interactionSource = okInteraction,
                    indication = null,
                    enabled = enabled
                ) {
                    view.keyHaptic()
                    onCommand(RemoteCommand.KeyPress(RemoteCommand.Key.OK))
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "OK",
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.pressDip(okInteraction, dipScale = 0.92f)
            )
        }
    }
}

@Composable
private fun RockerCard(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .glassSurface(shape = shape, elevation = 6.dp, strength = 0.85f)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Readable small label: sentence case and a little more contrast, not
        // a faint tracked caption. It names the control, so it has to be legible.
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            letterSpacing = 0.2.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
        )
        content()
    }
}

@Composable
fun VolumeRocker(
    onCommand: (RemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val iconTint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    }
    RockerCard(label = "Volume", modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundKey(
                icon = Icons.AutoMirrored.Filled.VolumeDown,
                description = "Volume Down",
                size = 44,
                iconSize = 22,
                tint = iconTint,
                enabled = enabled,
                nudgeY = 1.5f
            ) { onCommand(RemoteCommand.Volume(RemoteCommand.VolumeDirection.DOWN)) }

            RoundKey(
                icon = Icons.AutoMirrored.Filled.VolumeOff,
                description = "Mute",
                size = 44,
                iconSize = 22,
                tint = iconTint,
                enabled = enabled
            ) { onCommand(RemoteCommand.Volume(RemoteCommand.VolumeDirection.MUTE)) }

            RoundKey(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                description = "Volume Up",
                size = 44,
                iconSize = 22,
                tint = iconTint,
                enabled = enabled,
                nudgeY = -1.5f
            ) { onCommand(RemoteCommand.Volume(RemoteCommand.VolumeDirection.UP)) }
        }
    }
}

@Composable
fun ChannelRocker(
    onCommand: (RemoteCommand) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val iconTint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    }
    RockerCard(label = "Channel", modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundKey(
                icon = Icons.Default.KeyboardArrowDown,
                description = "Channel Down",
                size = 44,
                iconSize = 26,
                tint = iconTint,
                enabled = enabled,
                nudgeY = 1.5f
            ) { onCommand(RemoteCommand.Channel(RemoteCommand.ChannelDirection.DOWN)) }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CH",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f) else iconTint
                )
            }

            RoundKey(
                icon = Icons.Default.KeyboardArrowUp,
                description = "Channel Up",
                size = 44,
                iconSize = 26,
                tint = iconTint,
                enabled = enabled,
                nudgeY = -1.5f
            ) { onCommand(RemoteCommand.Channel(RemoteCommand.ChannelDirection.UP)) }
        }
    }
}
