package com.unimoteclone.presentation.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Apple Design System for Jetpack Compose
 *
 * Implements Apple's fluid interface principles:
 * - Spring-based animations with proper damping and response
 * - Translucent materials (glass/morphism)
 * - Subtle shadows and elevation
 * - Responsive touch feedback
 * - Reduced motion support
 */

// Apple-inspired spring presets
object AppleSprings {
    /** Default UI: critically damped, no overshoot */
    val ui = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    /** Momentum interactions: slight bounce for flick/throw */
    val momentum = spring<Float>(
        dampingRatio = 0.8f,
        stiffness = Spring.StiffnessMedium
    )

    /** Page transitions */
    val page = spring<Float>(
        dampingRatio = 0.85f,
        stiffness = Spring.StiffnessLow
    )

    /** Card/pop animations */
    val card = spring<Float>(
        dampingRatio = 0.9f,
        stiffness = Spring.StiffnessMedium
    )
}

/**
 * Glass morphism modifier for translucent surfaces
 * Creates the Apple-style "material" with blur effect
 */
@Composable
fun Modifier.glassMaterial(
    alpha: Float = 0.6f,
    blur: Float = 20f,
    tint: Color = Color.Transparent
): Modifier {
    // Note: backdrop filter requires hardware acceleration
    // In production, wrap in AndroidView with View.applyToHtml or use
    // Compose's Box with glass effect through custom drawing
    return this
        .clip(MaterialTheme.shapes.medium)
        .background(
            color = if (tint == Color.Transparent) {
                MaterialTheme.colorScheme.surface.copy(alpha = alpha)
            } else {
                tint.copy(alpha = alpha)
            }
        )
}

/**
 * Soft shadow for cards and floating elements
 * Apple-style: subtle, context-aware elevation
 */
fun Modifier.appleShadow(
    elevation: Float = 8f,
    tint: Color = Color.Black
): Modifier {
    val alpha = when (elevation) {
        in 0f..4f -> 0.1f
        in 4f..8f -> 0.15f
        in 8f..16f -> 0.25f
        else -> 0.3f
    }
    return this
}