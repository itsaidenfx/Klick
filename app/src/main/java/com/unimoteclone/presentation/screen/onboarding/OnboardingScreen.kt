package com.unimoteclone.presentation.screen.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.unimoteclone.presentation.component.PrimaryActionButton
import com.unimoteclone.presentation.component.glassSurface
import com.unimoteclone.presentation.theme.MotionDurations
import com.unimoteclone.presentation.theme.MotionEasings
import com.unimoteclone.presentation.theme.MotionSprings
import com.unimoteclone.presentation.theme.confirmHaptic
import com.unimoteclone.presentation.theme.rememberReducedMotion
import kotlinx.coroutines.delay

private const val STEP_WELCOME = 0
private const val STEP_PERMISSION = 1
private const val STEP_READY = 2

@Composable
fun OnboardingScreen(onPermissionsGranted: () -> Unit) {
    val context = LocalContext.current
    val activity = context.findActivity()

    // Only request runtime permissions that actually exist on this Android version:
    // - Android 13+ (API 33): NEARBY_WIFI_DEVICES
    // - Android 12 and below: ACCESS_FINE_LOCATION (+ COARSE) for Wi-Fi scanning
    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            listOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }

    fun computeMissing(): List<String> = requiredPermissions.filter { permission ->
        ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
    }

    var step by rememberSaveable { mutableIntStateOf(STEP_WELCOME) }
    var missing by remember { mutableStateOf(computeMissing()) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { missing = computeMissing() }

    // Re-check when coming back from the system dialog or from system settings.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                missing = computeMissing()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val allGranted = missing.isEmpty()

    // As soon as the permission is granted, celebrate and finish.
    LaunchedEffect(allGranted, step) {
        if (allGranted && step == STEP_PERMISSION) {
            step = STEP_READY
        }
    }

    // Ask automatically the first time the permission step is shown.
    LaunchedEffect(step) {
        if (step == STEP_PERMISSION && !askedOnce && !allGranted) {
            askedOnce = true
            launcher.launch(requiredPermissions.toTypedArray())
        }
    }

    BackHandler(enabled = step > STEP_WELCOME) {
        step -= 1
    }

    val isAndroid13Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val permissionName = if (isAndroid13Plus) "Nearby devices" else "Location"
    val permanentlyDenied = askedOnce && !allGranted && missing.any { permission ->
        activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
    }

    val reducedMotion by rememberReducedMotion()

    // Goal-gradient: the bar starts already partly filled and only ever grows.
    val progress by animateFloatAsState(
        targetValue = when (step) {
            STEP_WELCOME -> 0.25f
            STEP_PERMISSION -> 0.65f
            else -> 1f
        },
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = MotionDurations.Page, easing = MotionEasings.EaseInOut)
        },
        label = "onboardingProgress"
    )

    // Transparent so the shared GlassBackground shows through the glass cards.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
        ) {
            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.onSurface,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Step ${step + 1} of 3",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }

            // Steps slide in the direction of travel; the content enters from
            // the side it is moving toward, the old step leaves faster.
            AnimatedContent(
                targetState = step,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(MotionDurations.Quick)) togetherWith
                            fadeOut(tween(MotionDurations.Quick))
                    } else {
                        val direction = if (targetState > initialState) 1 else -1
                        val enter = tween<androidx.compose.ui.unit.IntOffset>(
                            durationMillis = MotionDurations.Page,
                            easing = MotionEasings.EaseOut
                        )
                        val exit = tween<androidx.compose.ui.unit.IntOffset>(
                            durationMillis = MotionDurations.Quick,
                            easing = MotionEasings.EaseInOut
                        )
                        (
                            slideInHorizontally(enter) { width -> direction * width / 8 } +
                                fadeIn(
                                    tween(
                                        durationMillis = MotionDurations.Page,
                                        easing = MotionEasings.EaseOut
                                    )
                                )
                            ) togetherWith (
                            slideOutHorizontally(exit) { width -> -direction * width / 8 } +
                                fadeOut(
                                    tween(
                                        durationMillis = MotionDurations.Quick,
                                        easing = MotionEasings.EaseInOut
                                    )
                                )
                            )
                    }
                },
                label = "onboardingStep"
            ) { currentStep ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    when (currentStep) {
                        STEP_WELCOME -> WelcomeStep()
                        STEP_PERMISSION -> PermissionStep(
                            permissionName = permissionName,
                            isAndroid13Plus = isAndroid13Plus,
                            permanentlyDenied = permanentlyDenied
                        )
                        else -> ReadyStep()
                    }
                }
            }

            when (step) {
                STEP_WELCOME -> PrimaryButton(
                    text = "Get started",
                    onClick = { step = STEP_PERMISSION }
                )

                STEP_PERMISSION -> Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PrimaryButton(
                        text = if (permanentlyDenied) "Open Settings" else "Allow Access",
                        onClick = {
                            if (permanentlyDenied) {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                context.startActivity(intent)
                            } else {
                                launcher.launch(missing.toTypedArray())
                            }
                        }
                    )
                    TextButton(onClick = { step = STEP_READY }) {
                        Text(
                            text = "Not now",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                }

                else -> PrimaryButton(
                    text = "Find my TV",
                    onClick = onPermissionsGranted
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    PrimaryActionButton(
        text = text,
        onClick = onClick,
        enabled = enabled
    )
}

/**
 * Fades and lifts one item in, delayed by [index] steps. Used only in the
 * first-run flow, where a short stagger leads the eye down the page.
 */
@Composable
private fun EnterItem(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion by rememberReducedMotion()
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reducedMotion) {
            progress.snapTo(1f)
        } else {
            if (index > 0) delay(index * MotionDurations.Stagger.toLong())
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MotionDurations.Celebration,
                    easing = MotionEasings.EaseOut
                )
            )
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 14.dp.toPx()
        }
    ) {
        content()
    }
}

@Composable
private fun WelcomeStep() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EnterItem(index = 0) {
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .glassSurface(
                        shape = RoundedCornerShape(32.dp),
                        elevation = 10.dp,
                        strength = 0.92f,
                        tint = MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tv,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(56.dp)
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        EnterItem(index = 1) {
            Text(
                text = "Klick",
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(Modifier.height(8.dp))

        EnterItem(index = 2) {
            Text(
                text = "Your phone is the remote.",
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }

        Spacer(Modifier.height(36.dp))

        EnterItem(index = 3, modifier = Modifier.fillMaxWidth()) {
            FeatureRow(Icons.Rounded.Search, "Find TVs on your Wi-Fi")
        }
        Spacer(Modifier.height(12.dp))
        EnterItem(index = 4, modifier = Modifier.fillMaxWidth()) {
            FeatureRow(Icons.Rounded.Wifi, "Pair in seconds")
        }
        Spacer(Modifier.height(12.dp))
        EnterItem(index = 5, modifier = Modifier.fillMaxWidth()) {
            FeatureRow(Icons.Rounded.Tv, "Control everything")
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .glassSurface(
                    shape = CircleShape,
                    elevation = 2.dp,
                    strength = 0.7f,
                    tint = MaterialTheme.colorScheme.surface
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun PermissionStep(
    permissionName: String,
    isAndroid13Plus: Boolean,
    permanentlyDenied: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EnterItem(index = 0) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .glassSurface(
                        shape = CircleShape,
                        elevation = 10.dp,
                        strength = 0.92f,
                        tint = MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isAndroid13Plus) Icons.Rounded.Wifi else Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        EnterItem(index = 1) {
            Text(
                text = "One quick permission",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(8.dp))

        EnterItem(index = 2) {
            Text(
                text = if (isAndroid13Plus) {
                    "Allow “$permissionName” so Klick can see TVs on your Wi-Fi network. Your location is never tracked."
                } else {
                    "Allow location access so Klick can see TVs on your Wi-Fi network. Your location is never tracked."
                },
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
        }

        // The error state is not delayed: recovery information shows at once.
        if (permanentlyDenied) {
            Spacer(Modifier.height(16.dp))
            Box(
                modifier = Modifier.glassSurface(
                    shape = RoundedCornerShape(16.dp),
                    elevation = 3.dp,
                    strength = 0.8f,
                    // A red-tinged edge flags the error without a loud fill.
                    border = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                )
            ) {
                Text(
                    text = "The permission is turned off. Open the app settings and enable “$permissionName” there.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ReadyStep() {
    val reducedMotion by rememberReducedMotion()
    val view = LocalView.current

    // Peak-end: the last step is a quiet win — the check pops in, one ring
    // expands and fades, and a light haptic confirms it. Nothing loops.
    val iconScale = remember { Animatable(if (reducedMotion) 1f else 0.9f) }
    val iconAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val ring = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        view.confirmHaptic()
        if (reducedMotion) {
            iconScale.snapTo(1f)
            iconAlpha.snapTo(1f)
            ring.snapTo(1f)
        } else {
            iconAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MotionDurations.Page,
                    easing = MotionEasings.EaseOut
                )
            )
            iconScale.animateTo(targetValue = 1f, animationSpec = MotionSprings.Settle)
            ring.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = MotionDurations.Celebration + 100,
                    easing = MotionEasings.EaseOut
                )
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EnterItem(index = 0) {
            Box(contentAlignment = Alignment.Center) {
                if (ring.value > 0f) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .graphicsLayer {
                                val grow = 1f + 0.35f * ring.value
                                scaleX = grow
                                scaleY = grow
                                alpha = ((1f - ring.value) * 0.5f).coerceIn(0f, 1f)
                            }
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                    )
                }
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .graphicsLayer {
                            scaleX = iconScale.value
                            scaleY = iconScale.value
                            alpha = iconAlpha.value
                        }
                        .glassSurface(
                            shape = CircleShape,
                            elevation = 12.dp,
                            strength = 0.92f,
                            tint = MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        EnterItem(index = 2) {
            Text(
                text = "You're all set",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(8.dp))

        EnterItem(index = 3) {
            Text(
                text = "Klick is ready to find TVs on your network.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(24.dp))

        EnterItem(index = 4, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassSurface(
                        shape = RoundedCornerShape(20.dp),
                        elevation = 5.dp,
                        strength = 0.62f,
                        border = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ReadyRow("Setup complete")
                    ReadyRow("Wi-Fi ready")
                    ReadyRow("Remote ready")
                }
            }
        }
    }
}

@Composable
private fun ReadyRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
        )
    }
}

private fun Context.findActivity(): android.app.Activity? {
    var current = this
    while (current is android.content.ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return null
}
