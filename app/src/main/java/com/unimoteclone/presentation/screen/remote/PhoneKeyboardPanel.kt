package com.unimoteclone.presentation.screen.remote

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unimoteclone.presentation.component.PrimaryActionButton
import com.unimoteclone.presentation.component.glassSurface
import com.unimoteclone.presentation.theme.MotionDurations
import com.unimoteclone.presentation.theme.MotionEasings
import com.unimoteclone.presentation.theme.confirmHaptic
import com.unimoteclone.presentation.theme.danger
import com.unimoteclone.presentation.theme.keyHaptic
import com.unimoteclone.presentation.theme.pressScale
import com.unimoteclone.presentation.theme.rememberReducedMotion
import com.unimoteclone.presentation.theme.success
import kotlinx.coroutines.delay

/**
 * Phone-as-keyboard sheet. Opens over the remote when the keyboard button is
 * tapped: the phone's own keyboard types into a focused field on the TV, and
 * "Send" pushes the text across the local network. "Send + Enter" also presses
 * OK, which submits the TV's field and closes this sheet.
 */
@Composable
fun BoxScope.PhoneKeyboardPanel(
    visible: Boolean,
    tvName: String,
    isSending: Boolean,
    error: String?,
    onTyping: () -> Unit,
    onDismiss: () -> Unit,
    onSend: (text: String, pressEnter: Boolean, onResult: (Boolean) -> Unit) -> Unit
) {
    val reducedMotion by rememberReducedMotion()
    val scrimSpec = tween<Float>(
        durationMillis = if (reducedMotion) 0 else MotionDurations.Quick,
        easing = MotionEasings.EaseOut
    )
    val sheetEnter = tween<IntOffset>(
        durationMillis = if (reducedMotion) 0 else MotionDurations.Page,
        easing = MotionEasings.EaseOut
    )
    val sheetExit = tween<IntOffset>(
        durationMillis = if (reducedMotion) 0 else MotionDurations.Press,
        easing = MotionEasings.EaseOut
    )

    // Dim the remote underneath; tapping it closes the keyboard.
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(scrimSpec),
        exit = fadeOut(scrimSpec)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(sheetEnter) { fullHeight -> fullHeight / 2 } + fadeIn(scrimSpec),
        exit = slideOutVertically(sheetExit) { fullHeight -> fullHeight / 2 } + fadeOut(scrimSpec)
    ) {
        KeyboardSheet(
            tvName = tvName,
            isSending = isSending,
            error = error,
            onTyping = onTyping,
            onDismiss = onDismiss,
            onSend = onSend
        )
    }
}

@Composable
private fun KeyboardSheet(
    tvName: String,
    isSending: Boolean,
    error: String?,
    onTyping: () -> Unit,
    onDismiss: () -> Unit,
    onSend: (text: String, pressEnter: Boolean, onResult: (Boolean) -> Unit) -> Unit
) {
    val fieldInteraction = remember { MutableInteractionSource() }
    val focused by fieldInteraction.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }

    var text by remember { mutableStateOf("") }
    var sentCount by remember { mutableStateOf(0) }
    var showSent by remember { mutableStateOf(false) }

    val currentOnDismiss by rememberUpdatedState(onDismiss)

    // Hide the IME and release focus before the sheet goes away, so the
    // keyboard never lingers over the remote.
    val dismiss: () -> Unit = {
        focusManager.clearFocus()
        keyboard?.hide()
        currentOnDismiss()
    }

    BackHandler(onBack = dismiss)

    // Focus the field and raise the phone keyboard as the sheet settles in.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        try {
            focusRequester.requestFocus()
            keyboard?.show()
        } catch (_: IllegalStateException) {
            // Field wasn't attached yet; the user can still tap it.
        }
    }

    // "Sent to <TV>" confirmation fades back out after a moment.
    LaunchedEffect(sentCount) {
        if (sentCount == 0) return@LaunchedEffect
        showSent = true
        delay(1600)
        showSent = false
    }

    val submit: (Boolean) -> Unit = submit@{ pressEnter ->
        val payload = text
        if (payload.isEmpty() || isSending) return@submit
        view.keyHaptic()
        onSend(payload, pressEnter) { success ->
            if (!success) return@onSend
            if (pressEnter) {
                // OK was pressed on the TV, so its on-screen keyboard is done.
                text = ""
                dismiss()
            } else {
                text = ""
                sentCount++
                onTyping()
            }
        }
    }

    val sheetShape = RoundedCornerShape(28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp)
            .padding(bottom = 10.dp)
            .glassSurface(
                shape = sheetShape,
                elevation = 20.dp,
                strength = 1f,
                tint = MaterialTheme.colorScheme.surfaceVariant
            )
            .padding(top = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Drag handle: a quiet cue that this is a sheet.
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .glassSurface(shape = CircleShape, elevation = 4.dp, strength = 0.8f),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Keyboard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Phone keyboard",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Typing on $tvName",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(12.dp))

            val closeInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .pressScale(closeInteraction, pressedScale = 0.92f)
                    .glassSurface(shape = CircleShape, elevation = 4.dp, strength = 0.8f)
                    .clickable(
                        interactionSource = closeInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            view.keyHaptic()
                            dismiss()
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close keyboard",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Text field: same glass field language as the pairing code entry.
        val fieldShape = RoundedCornerShape(18.dp)
        val borderColor = when {
            error != null -> MaterialTheme.colorScheme.danger.copy(alpha = 0.85f)
            focused -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .glassSurface(
                    shape = fieldShape,
                    elevation = 2.dp,
                    strength = 0.55f,
                    tint = MaterialTheme.colorScheme.surfaceVariant
                )
                .border(if (focused || error != null) 1.5.dp else 1.dp, borderColor, fieldShape)
                .padding(start = 16.dp, end = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 16.dp)
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Type anything…",
                            fontSize = 17.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { next ->
                            text = next
                            onTyping()
                        },
                        singleLine = true,
                        interactionSource = fieldInteraction,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(onSend = { submit(false) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }

                if (text.isNotEmpty()) {
                    val clearInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = clearInteraction,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = {
                                    view.keyHaptic()
                                    text = ""
                                    onTyping()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear text",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = error,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.danger,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 22.dp)
            )
        } else if (showSent) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Sent to $tvName",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.success,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 22.dp)
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SecondaryGlassButton(
                text = "Send + Enter",
                enabled = text.isNotEmpty() && !isSending,
                onClick = { submit(true) },
                modifier = Modifier.weight(1f)
            )
            PrimaryActionButton(
                text = if (isSending) "Sending…" else "Send",
                onClick = { submit(false) },
                enabled = text.isNotEmpty() && !isSending,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = "Open a search box or text field on your TV first, then type here.",
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 26.dp)
        )

        Spacer(Modifier.height(14.dp))
    }
}

/** Quiet glass companion to [PrimaryActionButton] for the secondary send option. */
@Composable
private fun SecondaryGlassButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    val shape = RoundedCornerShape(18.dp)
    val contentColor = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .height(56.dp)
            .pressScale(interaction, pressedScale = 0.97f)
            .glassSurface(
                shape = shape,
                elevation = if (enabled) 4.dp else 0.dp,
                strength = if (enabled) 0.75f else 0.4f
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
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.42f),
            maxLines = 1
        )
    }
}
