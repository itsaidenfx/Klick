package com.unimoteclone.presentation.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unimoteclone.domain.model.DiscoveredTv
import com.unimoteclone.presentation.theme.MotionDurations
import com.unimoteclone.presentation.theme.MotionEasings
import com.unimoteclone.presentation.theme.MotionSprings
import com.unimoteclone.presentation.theme.keyHaptic
import com.unimoteclone.presentation.theme.pressDip
import com.unimoteclone.presentation.theme.pressScale
import com.unimoteclone.presentation.theme.rememberReducedMotion

/**
 * One selectable TV row. Every card looks and behaves the same: tapping selects it,
 * the primary button at the bottom of the screen performs the connection.
 */
@Composable
fun DeviceCard(
    tv: DiscoveredTv,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    badge: String? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val reducedMotion by rememberReducedMotion()
    val borderWidth = if (selected) 1.5.dp else 1.dp
    val colorSpec = tween<Color>(
        durationMillis = MotionDurations.Quick,
        easing = MotionEasings.EaseOut
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        },
        animationSpec = colorSpec,
        label = "cardBorder"
    )
    val backgroundColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surfaceVariant
        else MaterialTheme.colorScheme.surface,
        animationSpec = colorSpec,
        label = "cardBackground"
    )
    // The chosen card lifts off the backdrop a little; the lift follows the tint.
    val elevation by animateDpAsState(
        targetValue = if (selected) 10.dp else 4.dp,
        animationSpec = if (reducedMotion) {
            snap<androidx.compose.ui.unit.Dp>()
        } else {
            tween(durationMillis = MotionDurations.Quick, easing = MotionEasings.EaseOut)
        },
        label = "cardElevation"
    )
    val fillTop = backgroundColor.copy(alpha = if (selected) 0.84f else 0.64f)
    val fillBottom = backgroundColor.copy(alpha = if (selected) 0.62f else 0.38f)
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            // A wide card only sinks a hair; the tint, the lift and the check
            // badge do the real work of showing the selection changed.
            .pressScale(interaction, pressedScale = 0.985f)
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.5f),
                spotColor = Color.Black.copy(alpha = 0.6f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(fillTop, fillBottom)))
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (selected) 0.10f else 0.07f),
                    0.5f to Color.Transparent
                )
            )
            .border(borderWidth, borderColor, shape)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = {
                    view.keyHaptic()
                    onClick()
                }
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .pressDip(interaction, dipScale = 0.88f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Tv,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = tv.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = "${tv.brand} · ${tv.ipAddress}",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(8.dp))

        if (selected) {
            val reducedMotion by rememberReducedMotion()
            val checkScale = remember { Animatable(if (reducedMotion) 1f else 0.85f) }
            LaunchedEffect(Unit) {
                if (!reducedMotion) {
                    checkScale.animateTo(1f, animationSpec = MotionSprings.TabPop)
                } else {
                    checkScale.snapTo(1f)
                }
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        scaleX = checkScale.value
                        scaleY = checkScale.value
                    }
                    .shadow(
                        elevation = 3.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.5f),
                        spotColor = Color.Black.copy(alpha = 0.6f)
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(17.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun AddIrPlaceholder(onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.98f)
            // Quiet glass: this is a secondary path, so it sits flatter than the TV cards.
            .glassSurface(shape = shape, elevation = 2.dp, strength = 0.5f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = {
                    view.keyHaptic()
                    onClick()
                }
            )
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.AddCircleOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier
                .size(22.dp)
                .pressDip(interaction, dipScale = 0.82f)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Add IR remote for a non-smart TV",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
    }
}
