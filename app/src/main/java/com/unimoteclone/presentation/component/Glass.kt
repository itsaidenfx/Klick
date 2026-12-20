package com.unimoteclone.presentation.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unimoteclone.presentation.theme.MotionDurations
import com.unimoteclone.presentation.theme.MotionEasings
import com.unimoteclone.presentation.theme.confirmHaptic
import com.unimoteclone.presentation.theme.pressScale
import com.unimoteclone.presentation.theme.rememberReducedMotion

/**
 * One calm backdrop for the whole app: the dark base with soft colour
 * glows behind it. Translucent glass surfaces only read as glass because
 * there is something behind them to pick up.
 *
 * [animated] lets the glows drift slowly so setup screens feel alive. The
 * remote screen turns it off: while you are operating a TV, a moving
 * background competes with the controls, so the glows rest there.
 * Motion stops under the system reduced-motion setting either way.
 */
@Composable
fun GlassBackground(
    modifier: Modifier = Modifier,
    animated: Boolean = true
) {
    val base = MaterialTheme.colorScheme.background
    val accentColor = MaterialTheme.colorScheme.primary
    val reducedMotion by rememberReducedMotion()
    val moving = animated && !reducedMotion

    val accentX: State<Float>
    val accentY: State<Float>
    if (moving) {
        val transition = rememberInfiniteTransition(label = "glassBackdrop")
        accentX = transition.animateFloat(
            initialValue = 0.88f,
            targetValue = 0.62f,
            animationSpec = infiniteRepeatable(
                tween(9000, easing = CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)),
                RepeatMode.Reverse
            ),
            label = "accentX"
        )
        accentY = transition.animateFloat(
            initialValue = 0.06f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                tween(11000, easing = CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)),
                RepeatMode.Reverse
            ),
            label = "accentY"
        )
    } else {
        accentX = remember { mutableStateOf(0.88f) }
        accentY = remember { mutableStateOf(0.06f) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(base)
            .drawBehind {
                // Subtle accent glow in upper right
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * accentX.value, size.height * accentY.value),
                        radius = size.width * 0.9f
                    )
                )
            }
    )
}

/**
 * Translucent glass panel:
 * - a soft drop shadow that lifts it off the backdrop
 * - a tinted fill that is lighter at the top and deeper at the bottom
 * - a faint white sheen across the upper half
 * - a 1dp light-catching border, brightest on the top edge
 *
 * [strength] scales fill and border together (0.6 for quiet rows, 1 for
 * floating panels). Keep it low on controls nested inside another glass panel.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape,
    elevation: Dp = 6.dp,
    strength: Float = 1f,
    tint: Color = MaterialTheme.colorScheme.surface,
    border: Color? = null
): Modifier {
    val s = strength.coerceIn(0f, 1f)
    val top = tint.copy(alpha = 0.66f * s)
    val bottom = tint.copy(alpha = 0.38f * s)
    val borderBrush = if (border != null) {
        Brush.verticalGradient(listOf(border, border))
    } else {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.22f * s),
            0.45f to Color.White.copy(alpha = 0.07f * s),
            1f to Color.White.copy(alpha = 0.04f * s)
        )
    }

    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.5f),
            spotColor = Color.Black.copy(alpha = 0.6f)
        )
        .clip(shape)
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .background(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.09f * s),
                0.5f to Color.Transparent
            )
        )
        .border(1.dp, borderBrush, shape)
}

/**
 * The one accent action on a screen. Raised off the surface with a soft
 * accent-tinted shadow and a light-to-dark face, and it drops closer to the
 * surface while pressed. Disabled, it goes flat and quiet.
 */
@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val view = LocalView.current
    val reducedMotion by rememberReducedMotion()
    val primary = MaterialTheme.colorScheme.primary
    val contentColor = MaterialTheme.colorScheme.onPrimary

    val elevation by animateDpAsState(
        targetValue = when {
            !enabled -> 0.dp
            pressed -> 2.dp
            else -> 8.dp
        },
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MotionDurations.Press, easing = MotionEasings.EaseOut)
        },
        label = "primaryElevation"
    )

    val fill = if (enabled) {
        Brush.verticalGradient(
            colors = listOf(
                lerp(primary, Color.White, 0.18f),
                primary,
                lerp(primary, Color.Black, 0.06f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .pressScale(interaction, pressedScale = 0.97f)
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = if (enabled) primary.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.4f),
                spotColor = if (enabled) primary.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.5f)
            )
            .clip(shape)
            .background(fill, shape)
            .border(
                width = 1.dp,
                brush = if (enabled) {
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.38f),
                            Color.White.copy(alpha = 0.05f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.06f), Color.Transparent)
                    )
                },
                shape = shape
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    view.confirmHaptic()
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) leadingIcon()
            Text(
                text = text,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) {
                    contentColor
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                },
                maxLines = 1
            )
        }
    }
}