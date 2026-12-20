package com.unimoteclone.presentation.screen.discovery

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.unimoteclone.domain.model.DiscoveredTv
import com.unimoteclone.domain.model.DiscoveryState
import com.unimoteclone.presentation.component.AddIrPlaceholder
import com.unimoteclone.presentation.component.DeviceCard
import com.unimoteclone.presentation.component.EmptyState
import com.unimoteclone.presentation.component.LoadingState
import com.unimoteclone.presentation.component.PrimaryActionButton
import com.unimoteclone.presentation.component.Variant

/**
 * Displays the TV discovery screen: scans the local Wi-Fi network, lists the
 * TVs that can be controlled, and hands the selected TV to the pairing flow.
 */
@Composable
fun DiscoveryScreen(
    onTvSelected: (DiscoveredTv) -> Unit,
    onAddIrRemote: () -> Unit,
    onScanClicked: () -> Unit = {},
    viewModel: DiscoveryViewModel = hiltViewModel()
) {
    val discoveryState = viewModel.discoveryState
    val selectedTv = viewModel.selectedTv

    fun startScan() {
        onScanClicked()
        viewModel.scan()
    }

    val isScanning = discoveryState is DiscoveryState.Loading
    val successState = discoveryState as? DiscoveryState.Success
    val selected = selectedTv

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
                    .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Choose your TV",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Make sure your TV is on and on the same Wi-Fi.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                }
                TextButton(
                    onClick = { startScan() },
                    enabled = !isScanning,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(text = "Scan", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp)
            ) {
                when (val state = discoveryState) {
                    is DiscoveryState.Loading -> {
                        LoadingState(message = "Searching for TVs...")
                    }

                    is DiscoveryState.Success -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 16.dp, bottom = 16.dp)
                        ) {
                            item {
                                Text(
                                    text = "Tap a TV to choose it, then press Connect.",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                )
                            }
                            itemsIndexed(state.tvs, key = { _, tv -> "${tv.ipAddress}:${tv.port}" }) { index, tv ->
                                DeviceCard(
                                    tv = tv,
                                    selected = selected?.ipAddress == tv.ipAddress && selected.port == tv.port,
                                    badge = if (index == 0) "Suggested" else null,
                                    onClick = { viewModel.selectTv(tv) }
                                )
                            }
                            item {
                                AddIrPlaceholder(onClick = onAddIrRemote)
                            }
                        }
                    }

                    is DiscoveryState.Empty -> {
                        EmptyState(variant = Variant.NO_TVS_FOUND)
                    }

                    is DiscoveryState.Error -> {
                        EmptyState(
                            variant = Variant.PERMISSION_DENIED,
                            message = state.message
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                PrimaryActionButton(
                    text = when {
                        isScanning -> "Scanning…"
                        successState != null && selected != null -> "Connect to ${selected.name}"
                        successState != null -> "Select a TV"
                        else -> "Scan again"
                    },
                    enabled = !isScanning && (successState == null || selected != null),
                    leadingIcon = {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                        } else {
                            Icon(
                                imageVector = if (successState != null) Icons.Rounded.Tv else Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                    },
                    onClick = {
                        val target = selectedTv
                        if (successState != null && target != null) {
                            onTvSelected(target)
                        } else {
                            startScan()
                        }
                    }
                )
            }
        }
    }
}
