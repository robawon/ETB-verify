package com.example.presentation.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpace
import com.example.ui.theme.BrandInk
import com.example.ui.theme.BrandLime
import com.example.ui.theme.ETBTheme

/**
 * Lightweight skeleton row for slow networks / low-end phones (replaces heavy spinners).
 */
@Composable
fun SkeletonListRow(modifier: Modifier = Modifier) {
    val colors = ETBTheme.colors
    val transition = rememberInfiniteTransition(label = "skeleton_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val barColor = colors.cardElevated.copy(alpha = alpha)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 40.dp)
                .clip(AppRadius.smallShape)
                .background(barColor)
        )
        Spacer(modifier = Modifier.width(AppSpace.sm))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(AppSpace.xs)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(14.dp)
                    .clip(AppRadius.pillShape)
                    .background(barColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.30f)
                    .height(12.dp)
                    .clip(AppRadius.pillShape)
                    .background(barColor)
            )
        }
        Box(
            modifier = Modifier
                .size(width = 68.dp, height = 24.dp)
                .clip(AppRadius.smallShape)
                .background(barColor)
        )
    }
}

/**
 * Calm, plain-language error state with explicit retry action.
 */
@Composable
fun ErrorRetryState(
    title: String,
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ETBTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AppSpace.xl, horizontal = AppSpace.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
    ) {
        Icon(
            imageVector = Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = colors.suspectFg,
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(AppSpace.xxs))
        Button(
            onClick = onRetry,
            shape = AppRadius.mediumShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = BrandLime,
                contentColor = BrandInk
            ),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(AppSpace.xs))
            Text(text = retryLabel, style = MaterialTheme.typography.labelLarge)
        }
    }
}
