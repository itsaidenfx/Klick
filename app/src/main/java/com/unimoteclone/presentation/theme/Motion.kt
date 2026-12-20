package com.unimoteclone.presentation.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Every motion number in the app lives here, so timings and curves stay
 * consistent and can be tuned in one place.
 */
object MotionDurations {
    /** Press / hover / colour feedback. */
    const val Press = 150

    /** Small state changes (tab colours, indicator dots). */
    const val Quick = 150

    /** Moving between tab pages. */
    const val Tab = 200

    /** Page and step changes, items moving in place. */
    const val Page = 300

    /** One move of a rare choreographed moment (onboarding, first success). */
    const val Celebration = 400

    /** Gap between items that enter one after another. */
    const val Stagger = 60

    /** One tap ripple or swipe nudge on the touchpad. */
    const val Ripple = 360
}

object MotionEasings {
    /** Apple-inspired: slightly overshoot-free ease-out for entrances/press. */
    val EaseOut: Easing = CubicBezierEasing(0.25f, 0.46f, 0.45f, 0.94f)

    /** Apple-inspired: natural ease-in-out for page/container transitions. */
    val EaseInOut: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    /** Subtle spring curve for micro-interactions. */
    val Springy: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
}

object MotionSprings {
    /** Press and release: no bounce, settles quickly. */
    val Press = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    /** A tab icon popping in; playful but still settles fast. */
    val TabPop = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )

    /** Non-text parts settling just after their container. */
    val Settle = spring<Float>(
        dampingRatio = 0.8f,
        stiffness = Spring.StiffnessMediumLow
    )

    /** A small icon dip on press that springs back out with a little pop. */
    val Dip = spring<Float>(
        dampingRatio = 0.55f,
        stiffness = Spring.StiffnessMedium
    )
}

/** True when the system animator scale is off (Remove animations / reduce motion). */
@Composable
fun rememberReducedMotion(): State<Boolean> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(readReducedMotion(context)) }

    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                state.value = readReducedMotion(context)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    return state
}

private fun readReducedMotion(context: Context): Boolean =
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) == 0f

/**
 * Scales a control down slightly while it is pressed so it answers on the same
 * frame as the touch. Disabled when the system reduces motion.
 */
@Composable
fun Modifier.pressScale(
    interaction: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val reducedMotion by rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) pressedScale else 1f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MotionDurations.Press, easing = MotionEasings.EaseOut)
        },
        label = "pressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Gives the icon (or other content) inside a button a small "dip" while the
 * button is pressed and springs it back on release. Pair with [pressScale] on
 * the container so the button presses in and its icon answers a beat later.
 */
@Composable
fun Modifier.pressDip(
    interaction: MutableInteractionSource,
    dipScale: Float = 0.84f
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val reducedMotion by rememberReducedMotion()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) dipScale else 1f,
        animationSpec = if (reducedMotion) snap() else MotionSprings.Dip,
        label = "pressDip"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Nudges content a few dp in the pressed direction. Arrow keys use this so a
 * press reads as movement before the TV responds.
 */
@Composable
fun Modifier.pressNudge(
    interaction: MutableInteractionSource,
    dxDp: Float = 0f,
    dyDp: Float = 0f
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val reducedMotion by rememberReducedMotion()
    val progress by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MotionDurations.Press, easing = MotionEasings.EaseOut)
        },
        label = "pressNudge"
    )
    return this.graphicsLayer {
        translationX = dxDp.dp.toPx() * progress
        translationY = dyDp.dp.toPx() * progress
    }
}

/** Light physical tap for remote keys. */
fun View.keyHaptic() {
    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
}

/** Slightly stronger tap for primary buttons. */
fun View.confirmHaptic() {
    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
}
