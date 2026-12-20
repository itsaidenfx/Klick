package com.unimoteclone.presentation.screen.pairing

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unimoteclone.data.network.TvProtocol
import com.unimoteclone.data.network.protocolForBrand
import com.unimoteclone.domain.model.PairingState
import com.unimoteclone.presentation.component.PrimaryActionButton
import com.unimoteclone.presentation.component.glassSurface
import com.unimoteclone.presentation.theme.MotionDurations
import com.unimoteclone.presentation.theme.MotionEasings
import com.unimoteclone.presentation.theme.MotionSprings
import com.unimoteclone.presentation.theme.confirmHaptic
import com.unimoteclone.presentation.theme.danger
import com.unimoteclone.presentation.theme.rememberReducedMotion
import androidx.hilt.navigation.compose.hiltViewModel
import java.util.Locale

@Composable
fun PairingScreen(
    onPaired: (Long) -> Unit,
    onCancel: () -> Unit = {},
    viewModel: PairingViewModel = hiltViewModel()
) {
    val pairingState = viewModel.state
    val tvName = viewModel.tvName
    val tvIp = viewModel.tvIp
    val tvBrand = viewModel.tvBrand
    val isSubmittingCode = viewModel.isSubmittingCode

    // Code typed for Android TV / Google TV. It's cleared when a wrong code
    // comes back so the field is ready for the next attempt.
    var code by remember { mutableStateOf("") }
    LaunchedEffect(pairingState) {
        if (pairingState is PairingState.EnterCode && pairingState.error != null) code = ""
    }
    val canSubmitCode = code.length == 6 && !isSubmittingCode

    // Pairing is a live handshake with the TV: Samsung/LG show an Allow prompt
    // on screen and return a token; Roku just needs a reachability check;
    // Android TV shows a code that gets typed in here.
    // Transparent so the shared GlassBackground shows through the glass emblem.
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                when (val state = pairingState) {
                    is PairingState.Waiting -> WaitingBlock(
                        tvName = tvName,
                        tvBrand = tvBrand,
                        tvIp = tvIp,
                        pairingCode = state.pairingCode
                    )

                    is PairingState.EnterCode -> CodeEntryBlock(
                        tvName = tvName,
                        tvBrand = tvBrand,
                        tvModel = viewModel.tvService,
                        tvIp = tvIp,
                        code = code,
                        onCodeChange = { code = it },
                        error = state.error,
                        enabled = !isSubmittingCode,
                        onSubmit = { if (canSubmitCode) viewModel.submitCode(code) }
                    )

                    is PairingState.Confirmed -> StatusBlock(
                        icon = Icons.Filled.CheckCircle,
                        title = "You're connected",
                        description = "$tvName is ready to use",
                        celebrate = true
                    )

                    is PairingState.Timeout -> StatusBlock(
                        icon = Icons.Filled.TimerOff,
                        title = "Pairing timed out",
                        description = "The TV didn't respond in time. Make sure it's on and on the same Wi-Fi, then try again."
                    )

                    is PairingState.Rejected -> StatusBlock(
                        icon = Icons.Filled.Cancel,
                        title = "Pairing declined",
                        description = "The connection was declined on your TV. Try again when you're ready."
                    )

                    is PairingState.Error -> StatusBlock(
                        icon = Icons.Filled.Error,
                        title = "Pairing failed",
                        description = state.message
                    )
                }
            }

            // One main button, anchored at the bottom.
            when (pairingState) {
                is PairingState.Waiting -> PrimaryButton(
                    text = "Cancel",
                    onClick = {
                        viewModel.cancel()
                        onCancel()
                    }
                )

                is PairingState.EnterCode -> Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PrimaryButton(
                        text = if (isSubmittingCode) "Checking code…" else "Connect",
                        enabled = canSubmitCode,
                        onClick = { viewModel.submitCode(code) }
                    )
                    TextButton(
                        onClick = {
                            viewModel.cancel()
                            onCancel()
                        }
                    ) {
                        Text(
                            text = "Cancel",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                }

                is PairingState.Confirmed -> PrimaryButton(
                    text = "Open Remote",
                    onClick = {
                        val id = viewModel.pairedTvId
                        if (id != null) onPaired(id)
                    }
                )

                else -> Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PrimaryButton(
                        text = "Try Again",
                        onClick = { viewModel.startPairing() }
                    )
                    TextButton(onClick = onCancel) {
                        Text(
                            text = "Back to devices",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                }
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
    PrimaryActionButton(text = text, onClick = onClick, enabled = enabled)
}

/**
 * Android TV / Google TV pairing step: the TV displays a 6-character hex code
 * and the user types it here. A wrong code shows an inline hint and a fresh
 * code is requested automatically.
 */
@Composable
private fun CodeEntryBlock(
    tvName: String,
    tvBrand: String,
    tvModel: String,
    tvIp: String,
    code: String,
    onCodeChange: (String) -> Unit,
    error: String?,
    enabled: Boolean,
    onSubmit: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val fieldShape = RoundedCornerShape(20.dp)
    val borderColor = when {
        error != null -> MaterialTheme.colorScheme.danger.copy(alpha = 0.85f)
        focused -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .glassSurface(shape = CircleShape, elevation = 8.dp, strength = 0.9f),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Tv,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(38.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "Pairing with",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        )

        Spacer(Modifier.height(2.dp))

        Text(
            text = tvName,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tvBrand.isNotBlank()) InfoChip(tvBrand)
            if (tvModel.isNotBlank() && !tvModel.equals(tvBrand, ignoreCase = true)) {
                InfoChip(tvModel, maxWidth = 150.dp)
            }
            if (tvIp.isNotBlank()) InfoChip(tvIp)
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "Enter the 6-character code shown on your TV.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .glassSurface(
                    shape = fieldShape,
                    elevation = 6.dp,
                    strength = 0.85f,
                    tint = MaterialTheme.colorScheme.surfaceVariant
                )
                .border(if (focused || error != null) 1.5.dp else 1.dp, borderColor, fieldShape)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = code,
                onValueChange = { raw ->
                    onCodeChange(
                        raw.filter { it.isLetterOrDigit() }
                            .uppercase(Locale.US)
                            .take(6)
                    )
                },
                enabled = enabled,
                singleLine = true,
                interactionSource = interaction,
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 6.sp,
                    textAlign = TextAlign.Center,
                    fontFamily = FontFamily.Monospace
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    if (code.length == 6 && enabled) onSubmit()
                }),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = error,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.danger,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WaitingBlock(
    tvName: String,
    tvBrand: String,
    tvIp: String,
    pairingCode: String?
) {
    val reducedMotion by rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "pairing")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            tween(1400, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(148.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(148.dp)
                    .graphicsLayer {
                        // Waiting is a work-in-progress cue; it stays still under reduced motion.
                        scaleX = if (reducedMotion) 1f else pulse
                        scaleY = if (reducedMotion) 1f else pulse
                    }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            )
            Box(
                modifier = Modifier
                    .size(108.dp)
                    .glassSurface(shape = CircleShape, elevation = 10.dp, strength = 0.9f),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tv,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(46.dp)
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        Text(
            text = "Pairing with",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        )

        Spacer(Modifier.height(4.dp))

        Text(
            text = tvName,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tvBrand.isNotBlank()) InfoChip(tvBrand)
            if (tvIp.isNotBlank()) InfoChip(tvIp)
        }

        Spacer(Modifier.height(22.dp))

        Text(
            text = when {
                tvBrand.contains("Roku", ignoreCase = true) ->
                    "Connecting to your Roku over Wi-Fi…"
                protocolForBrand(tvBrand) == TvProtocol.ANDROID_TV ->
                    "Connecting to your TV over Wi-Fi…"
                else ->
                    "Confirm the connection on your TV screen."
            },
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(26.dp))

        if (pairingCode != null) {
            Box(
                modifier = Modifier.glassSurface(
                    shape = RoundedCornerShape(20.dp),
                    elevation = 6.dp,
                    strength = 0.85f,
                    tint = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = pairingCode,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp)
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    strokeWidth = 2.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Waiting for TV response…",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }
        }
    }
}

@Composable
private fun InfoChip(text: String, maxWidth: Dp = Dp.Unspecified) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .widthIn(max = maxWidth)
            .glassSurface(
                shape = RoundedCornerShape(999.dp),
                elevation = 2.dp,
                strength = 0.75f,
                tint = MaterialTheme.colorScheme.surfaceVariant
            )
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun StatusBlock(
    icon: ImageVector,
    title: String,
    description: String,
    celebrate: Boolean = false
) {
    val reducedMotion by rememberReducedMotion()
    val view = LocalView.current

    // Peak-end: the success moment lands with a short pop, a light haptic and
    // one quiet ring that expands and fades. All of it rests under reduced motion.
    val iconScale = remember { Animatable(if (reducedMotion) 1f else 0.92f) }
    val ring = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (celebrate) view.confirmHaptic()
        if (reducedMotion) {
            iconScale.snapTo(1f)
            ring.snapTo(if (celebrate) 1f else 0f)
        } else {
            iconScale.animateTo(1f, animationSpec = MotionSprings.Settle)
            if (celebrate) {
                ring.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = MotionDurations.Celebration + 100,
                        easing = MotionEasings.EaseOut
                    )
                )
            }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            if (celebrate && ring.value > 0f) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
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
                    .size(112.dp)
                    .graphicsLayer {
                        scaleX = iconScale.value
                        scaleY = iconScale.value
                    }
                    .glassSurface(
                        shape = CircleShape,
                        elevation = if (celebrate) 12.dp else 6.dp,
                        strength = 0.9f
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(54.dp)
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            textAlign = TextAlign.Center
        )
    }
}
