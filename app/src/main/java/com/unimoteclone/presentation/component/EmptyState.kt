package com.unimoteclone.presentation.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.TvOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EmptyState(
    variant: Variant,
    modifier: Modifier = Modifier,
    message: String? = null,
    onActionClick: (() -> Unit)? = null,
    actionLabel: String? = null
) {
    val (icon, title, description) = when (variant) {
        Variant.NO_TVS_FOUND -> Triple(
            Icons.Rounded.TvOff,
            "No TVs Found",
            "Make sure your TV is on and connected to the same Wi-Fi network"
        )
        Variant.NO_SAVED_TVS -> Triple(
            Icons.Rounded.StarBorder,
            "No Saved TVs",
            "Add a TV to get started"
        )
        Variant.NO_CASTING_HISTORY -> Triple(
            Icons.Rounded.CastConnected,
            "No Casting History",
            "Start casting to see history here"
        )
        Variant.PERMISSION_DENIED -> Triple(
            Icons.Rounded.Lock,
            "Permission Required",
            message ?: "Grant network permissions to discover TVs"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                modifier = Modifier.size(46.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = title,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            textAlign = TextAlign.Center
        )
        if (onActionClick != null && actionLabel != null) {
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onActionClick,
                modifier = Modifier.height(50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = actionLabel,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    }
}

enum class Variant {
    NO_TVS_FOUND,
    NO_SAVED_TVS,
    NO_CASTING_HISTORY,
    PERMISSION_DENIED
}
