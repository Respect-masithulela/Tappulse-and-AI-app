package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.SessionPhase
import com.example.data.TapRuntimeState

@Composable
fun HeroStatusCard(
    state: TapRuntimeState,
    onShowBubble: () -> Unit,
    onHideBubble: () -> Unit,
    onStopTapping: () -> Unit,
    onOpenTargetAppPicker: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusText = when {
        state.sessionPhase == SessionPhase.TAPPING -> stringResource(R.string.status_tapping)
        state.sessionPhase == SessionPhase.RESTING -> stringResource(R.string.status_resting)
        state.isBubbleShowing -> stringResource(R.string.status_bubble_active)
        state.allRequiredPermissionsReady -> stringResource(R.string.status_ready)
        else -> stringResource(R.string.status_setup_needed)
    }

    val statusColor by animateColorAsState(
        targetValue = when {
            state.isTapping -> MaterialTheme.colorScheme.error
            state.isResting -> MaterialTheme.colorScheme.secondary
            state.isBubbleShowing -> MaterialTheme.colorScheme.primary
            state.allRequiredPermissionsReady -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.secondary
        },
        label = "status_color",
    )

    val pulseTransition = rememberInfiniteTransition(label = "status_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (state.isSessionActive) 0.25f else 0.72f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state.isTapping) 420 else 1200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "dot_alpha",
    )

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_pulse)
    } else {
        null
    }

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            statusColor.copy(alpha = if (state.isSessionActive || state.isBubbleShowing) 0.65f else 0.35f),
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f),
            MaterialTheme.colorScheme.outlineVariant,
        ),
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, borderBrush),
        tonalElevation = 2.dp,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp),
            ) {
                AsyncImage(
                    model = R.drawable.img_hero_pulse,
                    contentDescription = stringResource(R.string.cd_hero_banner),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.56f),
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
                                ),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                ),
                            ),
                        ),
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = statusColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .alpha(dotAlpha)
                                        .background(statusColor, CircleShape),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (state.isSessionActive && state.timerEnabled && state.remainingSeconds > 0L) {
                                        "$statusText • ${state.formattedRemaining}"
                                    } else {
                                        statusText
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        if (state.isSessionActive) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Text(
                                    text = "${state.totalTapsDispatched} taps",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    Column {
                        Text(
                            text = if (state.isTapping) {
                                "Sequential auto-tap running"
                            } else if (state.isResting) {
                                "Resting before next cycle"
                            } else {
                                "Ready to automate"
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.hero_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(0.94f),
                        )
                    }
                }
            }

            // Primary action button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                when {
                    state.isSessionActive -> {
                        Button(
                            onClick = onStopTapping,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("stop_tapping_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isResting) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                contentColor = if (state.isResting) {
                                    MaterialTheme.colorScheme.onSecondary
                                } else {
                                    MaterialTheme.colorScheme.onError
                                },
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_stop_tapping),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    state.isBubbleShowing -> {
                        OutlinedButton(
                            onClick = onHideBubble,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("hide_bubble_button"),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_hide_bubble),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    else -> {
                        Button(
                            onClick = onShowBubble,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("show_bubble_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BubbleChart,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_show_bubble),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // Quick-glance 3-metric strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickStatTile(
                    label = stringResource(R.string.label_stat_spots),
                    value = "${state.enabledSpots.size} active",
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = null,
                    modifier = Modifier.weight(1f),
                )
                QuickStatTile(
                    label = stringResource(R.string.label_stat_app_lock),
                    value = if (state.hasTargetAppLock) state.targetAppDisplayName else "Any app",
                    accentColor = if (state.hasTargetAppLock) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    onClick = onOpenTargetAppPicker,
                    modifier = Modifier.weight(1f),
                )
                QuickStatTile(
                    label = stringResource(R.string.label_stat_timer),
                    value = when {
                        !state.timerEnabled -> "Off"
                        state.restDurationMinutes <= 0 -> "${state.runDurationMinutes}m stop"
                        else -> "${state.runDurationMinutes}m / ${state.restDurationMinutes}m"
                    },
                    accentColor = if (state.timerEnabled) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun QuickStatTile(
    label: String,
    value: String,
    accentColor: Color,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val clickModifier = if (onClick != null) {
        Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        modifier = modifier.then(clickModifier),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
