package com.unimoteclone.presentation.screen.home

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.unimoteclone.domain.model.SavedTv
import com.unimoteclone.presentation.component.EmptyState
import com.unimoteclone.presentation.component.PrimaryActionButton
import com.unimoteclone.presentation.component.Variant
import com.unimoteclone.presentation.component.glassSurface
import com.unimoteclone.presentation.theme.confirmHaptic
import com.unimoteclone.presentation.theme.danger
import com.unimoteclone.presentation.theme.keyHaptic
import com.unimoteclone.presentation.theme.pressScale
import com.unimoteclone.presentation.theme.success

/**
 * Home: the TVs you've paired. Tap one to open its remote, hold the menu for
 * rename / wake / forget, or add another TV. Settings sits top-right.
 */
@Composable
fun HomeScreen(
    onOpenTv: (Long) -> Unit,
    onAddTv: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val tvs by viewModel.savedTvs.collectAsState()
    val reachable = viewModel.reachable
    val wakingId = viewModel.wakingId
    var renameTarget by remember { mutableStateOf<SavedTv?>(null) }
    var forgetTarget by remember { mutableStateOf<SavedTv?>(null) }
    var menuOpenId by remember { mutableStateOf<Long?>(null) }

    // Re-check which TVs are online each time Home comes back to the front.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshReachability()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 10.dp, top = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Your TVs",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (tvs.isEmpty()) {
                            "Pair a TV to start using your phone as a remote."
                        } else {
                            "Tap a TV to open its remote."
                        },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                }
                val headerView = LocalView.current
                IconButton(
                    onClick = {
                        headerView.keyHaptic()
                        onOpenSettings()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                }
            }

            if (viewModel.wakeMessage != null) {
                Text(
                    text = viewModel.wakeMessage.orEmpty(),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.danger.copy(alpha = 0.9f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp)
            ) {
                if (tvs.isEmpty()) {
                    EmptyState(
                        variant = Variant.NO_SAVED_TVS,
                        message = "Pair a TV once and it shows up here, ready for next time."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp)
                    ) {
                        items(tvs, key = { it.id }) { tv ->
                            val status = reachable[tv.id]
                            SavedTvCard(
                                tv = tv,
                                isOnline = status == true,
                                isChecking = viewModel.isChecking && status == null,
                                isWaking = wakingId == tv.id,
                                menuExpanded = menuOpenId == tv.id,
                                onMenuDismiss = { menuOpenId = null },
                                onMenuClick = { menuOpenId = tv.id },
                                onClick = { onOpenTv(tv.id) },
                                onRename = {
                                    menuOpenId = null
                                    renameTarget = tv
                                },
                                onWake = {
                                    menuOpenId = null
                                    viewModel.wakeTv(tv) { onOpenTv(tv.id) }
                                },
                                onToggleAutoReconnect = {
                                    menuOpenId = null
                                    viewModel.setAutoReconnect(tv, !tv.autoReconnect)
                                },
                                onForget = {
                                    menuOpenId = null
                                    forgetTarget = tv
                                }
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                PrimaryActionButton(
                    text = if (tvs.isEmpty()) "Add your first TV" else "Add a TV",
                    onClick = onAddTv
                )
            }
        }
    }

    renameTarget?.let { tv ->
        RenameTvDialog(
            tv = tv,
            onDismiss = { renameTarget = null },
            onRename = { name ->
                renameTarget = null
                viewModel.renameTv(tv, name)
            }
        )
    }

    forgetTarget?.let { tv ->
        AlertDialog(
            onDismissRequest = { forgetTarget = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Forget ${tv.name}?",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "You'll need to pair it again to control it from this phone.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = tv
                        forgetTarget = null
                        viewModel.forgetTv(target)
                    }
                ) {
                    Text(
                        text = "Forget",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.danger
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { forgetTarget = null }) {
                    Text(text = "Cancel")
                }
            }
        )
    }
}

@Composable
private fun SavedTvCard(
    tv: SavedTv,
    isOnline: Boolean,
    isChecking: Boolean,
    isWaking: Boolean,
    menuExpanded: Boolean,
    onMenuDismiss: () -> Unit,
    onMenuClick: () -> Unit,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onWake: () -> Unit,
    onToggleAutoReconnect: () -> Unit,
    onForget: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    val statusColor = when {
        isWaking || isChecking -> MaterialTheme.colorScheme.primary
        isOnline -> MaterialTheme.colorScheme.success
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    }
    val statusText = when {
        isWaking -> "Waking TV…"
        isChecking -> "Checking…"
        isOnline -> "Online"
        else -> "Offline"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.985f)
            .glassSurface(shape = shape, elevation = 6.dp, strength = 0.85f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = {
                    view.keyHaptic()
                    onClick()
                }
            )
            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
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
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = tv.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val detail = buildString {
                append(tv.brand)
                tv.model?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
            }
            Text(
                text = detail,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
                lastConnectedLabel(tv.lastConnectedAt)?.let { label ->
                    Text(
                        text = " · $label",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Box {
            IconButton(
                onClick = {
                    view.keyHaptic()
                    if (menuExpanded) onMenuDismiss() else onMenuClick()
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More actions for ${tv.name}",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = onMenuDismiss
            ) {
                DropdownMenuItem(
                    text = { Text("Rename") },
                    onClick = onRename
                )
                DropdownMenuItem(
                    text = { Text(if (isWaking) "Waking…" else "Wake TV") },
                    enabled = !isWaking,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = onWake
                )
                DropdownMenuItem(
                    text = {
                        Text(if (tv.autoReconnect) "Don't auto-reconnect" else "Auto-reconnect")
                    },
                    onClick = onToggleAutoReconnect
                )
                DropdownMenuItem(
                    text = {
                        Text(text = "Forget", color = MaterialTheme.colorScheme.danger)
                    },
                    onClick = onForget
                )
            }
        }
    }
}

@Composable
private fun RenameTvDialog(
    tv: SavedTv,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var name by remember { mutableStateOf(tv.name) }
    val valid = name.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Rename TV",
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text("TV name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onRename(name) },
                enabled = valid
            ) {
                Text(text = "Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel")
            }
        }
    )
}

private fun lastConnectedLabel(timestamp: Long?): String? {
    if (timestamp == null || timestamp <= 0L) return null
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff < 60_000L -> "just now"
        diff < 3_600_000L -> "${diff / 60_000L} min ago"
        diff < 86_400_000L -> "${diff / 3_600_000L} h ago"
        else -> "${diff / 86_400_000L} d ago"
    }
}
