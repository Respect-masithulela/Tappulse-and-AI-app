package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import com.example.R
import com.example.data.TapEngineState
import com.example.data.TapRuntimeState
import com.example.data.TapSpot
import kotlin.math.hypot
import kotlin.math.roundToInt

private val PRESET_RANGES = listOf(1 to 3, 3 to 5, 5 to 8, 8 to 12, 12 to 20)

@Composable
fun TapConfigSection(
    state: TapRuntimeState,
    onAddSpot: () -> Unit,
    onSelectSpot: (Int) -> Unit,
    onRemoveSpot: (Int) -> Unit,
    onSpotEnabledChanged: (Int, Boolean) -> Unit,
    onSpotRangeChanged: (spotId: Int, minTps: Int, maxTps: Int) -> Unit,
    onSpotMinTpsChanged: (spotId: Int, minTps: Int) -> Unit,
    onSpotMaxTpsChanged: (spotId: Int, maxTps: Int) -> Unit,
    onSpotPositionChanged: (spotId: Int, x: Int, y: Int, persist: Boolean) -> Unit,
    onPersistSpots: () -> Unit,
    onPickWithCrosshair: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // ── Header + Add Spot button ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.section_config),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${state.enabledSpots.size} active • ${state.spots.size}/${TapSpot.MAX_SPOTS} spots",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FilledTonalButton(
                    onClick = onAddSpot,
                    enabled = state.spots.size < TapSpot.MAX_SPOTS,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("add_spot_button"),
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_add_spot),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ── Multi-Spot Interactive Mini-Screen Preview ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val aspect = (state.screenWidth.toFloat() / state.screenHeight.toFloat().coerceAtLeast(1f))
                    .coerceIn(0.42f, 0.72f)
                val previewCd = stringResource(R.string.cd_screen_preview)
                val outlineColor = MaterialTheme.colorScheme.outline
                val surfaceVar = MaterialTheme.colorScheme.surfaceVariant

                Box(
                    modifier = Modifier
                        .width(114.dp)
                        .aspectRatio(aspect)
                        .clip(RoundedCornerShape(16.dp))
                        .background(surfaceVar)
                        .semantics { contentDescription = previewCd }
                        .pointerInput(state.spots, state.selectedSpotId, state.screenWidth, state.screenHeight) {
                            detectTapGestures { offset ->
                                val w = size.width.coerceAtLeast(1)
                                val h = size.height.coerceAtLeast(1)
                                val nearest = state.spots.minByOrNull { spot ->
                                    val sx = (spot.x.toFloat() / state.screenWidth.coerceAtLeast(1)) * w
                                    val sy = (spot.y.toFloat() / state.screenHeight.coerceAtLeast(1)) * h
                                    hypot(offset.x - sx, offset.y - sy)
                                }
                                val nx = (offset.x / w).coerceIn(0f, 1f)
                                val ny = (offset.y / h).coerceIn(0f, 1f)
                                if (nearest != null) {
                                    val sx = (nearest.x.toFloat() / state.screenWidth.coerceAtLeast(1)) * w
                                    val sy = (nearest.y.toFloat() / state.screenHeight.coerceAtLeast(1)) * h
                                    if (hypot(offset.x - sx, offset.y - sy) < 28.dp.toPx()) {
                                        onSelectSpot(nearest.id)
                                        return@detectTapGestures
                                    }
                                }
                                onSpotPositionChanged(
                                    state.selectedSpotId,
                                    (nx * state.screenWidth).roundToInt(),
                                    (ny * state.screenHeight).roundToInt(),
                                    true,
                                )
                            }
                        }
                        .pointerInput(state.spots, state.selectedSpotId, state.screenWidth, state.screenHeight) {
                            var draggedSpotId = state.selectedSpotId
                            detectDragGestures(
                                onDragStart = { start ->
                                    val w = size.width.coerceAtLeast(1)
                                    val h = size.height.coerceAtLeast(1)
                                    val nearest = state.spots.minByOrNull { spot ->
                                        val sx = (spot.x.toFloat() / state.screenWidth.coerceAtLeast(1)) * w
                                        val sy = (spot.y.toFloat() / state.screenHeight.coerceAtLeast(1)) * h
                                        hypot(start.x - sx, start.y - sy)
                                    }
                                    draggedSpotId = nearest?.id ?: state.selectedSpotId
                                    onSelectSpot(draggedSpotId)
                                },
                                onDragEnd = { onPersistSpots() },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    onSpotPositionChanged(
                                        draggedSpotId,
                                        (nx * state.screenWidth).roundToInt(),
                                        (ny * state.screenHeight).roundToInt(),
                                        false,
                                    )
                                },
                            )
                        }
                        .testTag("screen_target_preview"),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        for (c in 1 until 3) {
                            val gx = size.width * c / 3f
                            drawLine(
                                color = outlineColor.copy(alpha = 0.4f),
                                start = Offset(gx, 0f),
                                end = Offset(gx, size.height),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }
                        for (r in 1 until 6) {
                            val gy = size.height * r / 6f
                            drawLine(
                                color = outlineColor.copy(alpha = 0.4f),
                                start = Offset(0f, gy),
                                end = Offset(size.width, gy),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }

                        val textPaint = android.graphics.Paint().apply {
                            isAntiAlias = true
                            color = android.graphics.Color.parseColor("#0B0F14")
                            textAlign = android.graphics.Paint.Align.CENTER
                            isFakeBoldText = true
                            textSize = 9.5.dp.toPx()
                        }

                        state.spots.forEach { spot ->
                            val fx = (spot.x.toFloat() / state.screenWidth.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val fy = (spot.y.toFloat() / state.screenHeight.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val pt = Offset(fx * size.width, fy * size.height)
                            val spotColor = Color(spot.colorHex.toColorInt())
                            val isSelected = spot.id == state.selectedSpotId
                            val alpha = if (spot.enabled) 1f else 0.35f

                            if (isSelected) {
                                drawCircle(
                                    color = spotColor.copy(alpha = 0.28f * alpha),
                                    radius = 15.dp.toPx(),
                                    center = pt,
                                )
                                drawCircle(
                                    color = spotColor.copy(alpha = alpha),
                                    radius = 11.dp.toPx(),
                                    center = pt,
                                    style = Stroke(width = 1.6.dp.toPx()),
                                )
                            }

                            drawCircle(
                                color = spotColor.copy(alpha = alpha),
                                radius = (if (isSelected) 8.5.dp else 7.dp).toPx(),
                                center = pt,
                            )

                            textPaint.textSize = (if (spot.id >= 10) 7.8.dp else 9.5.dp).toPx()
                            val baseline = pt.y - (textPaint.descent() + textPaint.ascent()) / 2f
                            drawContext.canvas.nativeCanvas.drawText("${spot.id}", pt.x, baseline, textPaint)
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.label_target_location),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.label_target_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FilledTonalButton(
                        onClick = onPickWithCrosshair,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("pick_crosshair_button"),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.secondary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GpsFixed,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_pick_crosshair),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // ── Individual Spot Cards ──
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.spots.forEach { spot ->
                    SpotCardItem(
                        spot = spot,
                        isSelected = spot.id == state.selectedSpotId,
                        canDelete = state.spots.size > 1,
                        onSelect = { onSelectSpot(spot.id) },
                        onDelete = { onRemoveSpot(spot.id) },
                        onEnabledChanged = { onSpotEnabledChanged(spot.id, it) },
                        onRangeChanged = { min, max -> onSpotRangeChanged(spot.id, min, max) },
                        onMinChanged = { onSpotMinTpsChanged(spot.id, it) },
                        onMaxChanged = { onSpotMaxTpsChanged(spot.id, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SpotCardItem(
    spot: TapSpot,
    isSelected: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    onEnabledChanged: (Boolean) -> Unit,
    onRangeChanged: (minTps: Int, maxTps: Int) -> Unit,
    onMinChanged: (Int) -> Unit,
    onMaxChanged: (Int) -> Unit,
) {
    val accent = Color(spot.colorHex.toColorInt())

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { onSelect() }
            .alpha(if (spot.enabled) 1f else 0.6f)
            .testTag("spot_card_${spot.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${spot.id}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF0B0F14),
                        fontWeight = FontWeight.Bold,
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = spot.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accent.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "${spot.rateLabel}/s",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "X ${spot.x} • Y ${spot.y}  (${spot.delayRangeLabel})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Switch(
                    checked = spot.enabled,
                    onCheckedChange = onEnabledChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF0B0F14),
                        checkedTrackColor = accent,
                    ),
                    modifier = Modifier.testTag("spot_switch_${spot.id}"),
                )

                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("spot_delete_${spot.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_spot),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isSelected) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.label_random_delay_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (spot.tapCount > 0L) {
                            Text(
                                text = "${spot.tapCount} taps",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                            )
                        }
                    }

                    RangeSlider(
                        value = spot.minTps.toFloat()..spot.maxTps.toFloat(),
                        onValueChange = { range ->
                            val newMin = range.start.roundToInt().coerceIn(TapEngineState.MIN_TPS, TapEngineState.MAX_TPS)
                            val newMax = range.endInclusive.roundToInt().coerceIn(newMin, TapEngineState.MAX_TPS)
                            onRangeChanged(newMin, newMax)
                        },
                        valueRange = TapEngineState.MIN_TPS.toFloat()..TapEngineState.MAX_TPS.toFloat(),
                        steps = TapEngineState.MAX_TPS - TapEngineState.MIN_TPS - 1,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("spot_range_slider_${spot.id}"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BoundStepperCard(
                            label = stringResource(R.string.label_min),
                            value = spot.minTps,
                            accent = accent,
                            onDecrement = { onMinChanged(spot.minTps - 1) },
                            onIncrement = { onMinChanged(spot.minTps + 1) },
                            modifier = Modifier.weight(1f),
                        )
                        BoundStepperCard(
                            label = stringResource(R.string.label_max),
                            value = spot.maxTps,
                            accent = accent,
                            onDecrement = { onMaxChanged(spot.maxTps - 1) },
                            onIncrement = { onMaxChanged(spot.maxTps + 1) },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PRESET_RANGES.forEach { (pMin, pMax) ->
                            val picked = spot.minTps == pMin && spot.maxTps == pMax
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onRangeChanged(pMin, pMax) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (picked) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (picked) accent else MaterialTheme.colorScheme.outlineVariant,
                                ),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "$pMin–$pMax",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (picked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoundStepperCard(
    label: String,
    value: Int,
    accent: Color,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onDecrement) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Decrease $label",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "$value",
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                )
            }
            IconButton(onClick = onIncrement) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Increase $label",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
