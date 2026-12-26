package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.TestPadState
import java.util.Locale

@Composable
fun TapTestPadCard(
    padState: TestPadState,
    onTap: (xFraction: Float, yFraction: Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var frameNowMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(padState.ripples) {
        if (padState.ripples.isEmpty()) return@LaunchedEffect
        var active = true
        while (active) {
            withFrameMillis {
                frameNowMs = SystemClock.elapsedRealtime()
            }
            active = padState.ripples.any { frameNowMs - it.createdAtMs < 700L }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.section_test_pad),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.test_pad_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onReset,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reset_test_pad_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_reset),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Metrics strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetricTile(
                    label = stringResource(R.string.label_total_taps),
                    value = "${padState.tapCount}",
                    accent = false,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.label_measured_tps),
                    value = String.format(Locale.US, "%.1f", padState.measuredTps),
                    accent = false,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.label_last_gap),
                    value = padState.lastGapMs?.let { "${it}ms" } ?: "—",
                    accent = true,
                    modifier = Modifier.weight(1f),
                )
            }

            if (padState.recentGapsMs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    padState.recentGapsMs.forEach { gapMs ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        ) {
                            Text(
                                text = "${gapMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Interactive ripple pad
            val primaryColor = MaterialTheme.colorScheme.primary
            val outlineColor = MaterialTheme.colorScheme.outlineVariant
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val fx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val fy = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onTap(fx, fy)
                        }
                    }
                    .testTag("tap_test_pad"),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Subtle center crosshair guide
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    drawCircle(
                        color = outlineColor,
                        radius = 36.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )
                    drawLine(
                        color = outlineColor,
                        start = Offset(cx - 48.dp.toPx(), cy),
                        end = Offset(cx + 48.dp.toPx(), cy),
                        strokeWidth = 1.dp.toPx(),
                    )
                    drawLine(
                        color = outlineColor,
                        start = Offset(cx, cy - 48.dp.toPx()),
                        end = Offset(cx, cy + 48.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                    )

                    padState.ripples.forEach { ripple ->
                        val ageMs = (frameNowMs - ripple.createdAtMs).coerceAtLeast(0L)
                        val progress = (ageMs / 650f).coerceIn(0f, 1f)
                        if (progress < 1f) {
                            val center = Offset(
                                x = ripple.xFraction * size.width,
                                y = ripple.yFraction * size.height,
                            )
                            val radius = (10f + 44f * progress).dp.toPx()
                            drawCircle(
                                color = primaryColor.copy(alpha = (1f - progress) * 0.85f),
                                radius = radius,
                                center = center,
                                style = Stroke(width = 2.4.dp.toPx()),
                            )
                            drawCircle(
                                color = primaryColor.copy(alpha = (1f - progress) * 0.35f),
                                radius = 6.dp.toPx(),
                                center = center,
                            )
                        }
                    }
                }

                if (padState.tapCount == 0) {
                    Text(
                        text = "Tap here to test",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (accent) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}
