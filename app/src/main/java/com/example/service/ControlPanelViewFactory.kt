package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.ScreenBoundsProvider
import com.example.data.TapEngineState
import com.example.data.TapRuntimeState
import com.example.data.TapSpot

data class ControlPanelRefs(
    val root: View,
    val scrollView: ScrollView,
    val targetAppText: TextView,
    val targetAppBtn: TextView,
    val spotsContainer: LinearLayout,
    val addSpotBtn: TextView,
    val timerStatusText: TextView,
    val timerToggleBtn: TextView,
    val runPresetButtons: Map<Int, TextView>,
    val restPresetButtons: Map<Int, TextView>,
    val targetAppWarningText: TextView,
    val permissionBanner: TextView,
    val startButton: TextView,
    var renderedSpotSignature: String = "",
    var lastSpotCount: Int = 0,
)

/**
 * Compact scrollable floating control window supporting multiple numbered spots,
 * per-spot randomized TPS ranges, and run/rest session timers.
 */
object ControlPanelViewFactory {

    private val bgCard = Color.parseColor("#F6121821")
    private val bgSurface = Color.parseColor("#FF1B2431")
    private val bgBtn = Color.parseColor("#FF253244")
    private val borderSubtle = Color.parseColor("#FF2B384A")
    private val cyan = Color.parseColor("#FF2EE6C5")
    private val cyanDim = Color.parseColor("#FF184A45")
    private val amber = Color.parseColor("#FFFFB648")
    private val amberDim = Color.parseColor("#FF3B2B14")
    private val textPrimary = Color.parseColor("#FFF1F5F9")
    private val textSecondary = Color.parseColor("#FF94A3B8")
    private val darkText = Color.parseColor("#FF042620")

    private val runPresets = listOf(5, 15, 30, 60)
    private val restPresets = listOf(0, 2, 5, 10)

    fun create(
        context: Context,
        initialState: TapRuntimeState,
        onClose: () -> Unit,
        onAddSpot: () -> Unit,
        onSelectSpot: (Int) -> Unit,
        onSpotRangeChanged: (spotId: Int, minTps: Int, maxTps: Int) -> Unit,
        onToggleSpotEnabled: (spotId: Int, enabled: Boolean) -> Unit,
        onRemoveSpot: (spotId: Int) -> Unit,
        onPickTargets: () -> Unit,
        onToggleTimer: (Boolean) -> Unit,
        onSetRunMinutes: (Int) -> Unit,
        onSetRestMinutes: (Int) -> Unit,
        onOpenAppPicker: () -> Unit,
        onOpenAccessibility: () -> Unit,
        onStartTapping: () -> Unit,
        onHideBubble: () -> Unit,
    ): ControlPanelRefs {
        val density = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * density).toInt()
        fun dpF(v: Float) = v * density

        val displayFont = ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
        val monoFont = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
        val bodyFont = ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.DEFAULT

        fun roundedBg(fill: Int, strokeColor: Int = Color.TRANSPARENT, strokeW: Float = 0f, radius: Float = 14f) =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpF(radius)
                setColor(fill)
                if (strokeW > 0f) setStroke(dp(strokeW), strokeColor)
            }

        fun blendPressed(base: Int): Int {
            val a = Color.alpha(base)
            if (a == 0) return Color.argb(46, 255, 255, 255)
            val r = (Color.red(base) + (255 - Color.red(base)) * 0.16f).toInt().coerceIn(0, 255)
            val g = (Color.green(base) + (255 - Color.green(base)) * 0.16f).toInt().coerceIn(0, 255)
            val b = (Color.blue(base) + (255 - Color.blue(base)) * 0.16f).toInt().coerceIn(0, 255)
            return Color.argb(a, r, g, b)
        }

        fun ripple(fill: Int, strokeColor: Int = Color.TRANSPARENT, strokeW: Float = 0f, radius: Float = 12f) =
            StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    roundedBg(blendPressed(fill), strokeColor, strokeW, radius),
                )
                addState(
                    intArrayOf(),
                    roundedBg(fill, strokeColor, strokeW, radius),
                )
            }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(bgCard, borderSubtle, 1.2f, 20f)
            setPadding(dp(14f), dp(12f), dp(14f), dp(10f))
            elevation = dpF(16f)
        }

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleBlock = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleBlock.addView(TextView(context).apply {
            text = "TapPulse"
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = displayFont
        })
        titleBlock.addView(TextView(context).apply {
            text = "Spots, rates & rest timer"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = bodyFont
        })

        val closeBtn = TextView(context).apply {
            text = "✕"
            gravity = Gravity.CENTER
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = ripple(bgSurface, borderSubtle, 1f, 24f)
            contentDescription = context.getString(R.string.cd_close_panel)
            layoutParams = LinearLayout.LayoutParams(dp(44f), dp(44f))
            setOnClickListener { onClose() }
        }
        header.addView(titleBlock)
        header.addView(closeBtn)
        root.addView(header)

        root.addView(space(context, 8))

        // Scrollable middle section supporting up to 15 spots cleanly on any screen size
        val scrollView = MaxHeightScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = false
            scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_ALWAYS
            isNestedScrollingEnabled = true
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                verticalScrollbarThumbDrawable = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpF(3f)
                    setColor(Color.argb(135, 46, 230, 197))
                    setSize(dp(3.5f), dp(28f))
                }
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }
        val scrollContent = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(8f), dp(4f))
        }

        // Compact Target App Lock selector card
        val targetAppCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = roundedBg(bgSurface, borderSubtle, 1f, 12f)
            setPadding(dp(10f), dp(8f), dp(8f), dp(8f))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(8f) }
        }
        val targetAppLabels = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        targetAppLabels.addView(TextView(context).apply {
            text = "TARGET APP"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = monoFont
            letterSpacing = 0.08f
        })
        val targetAppText = TextView(context).apply {
            text = initialState.targetAppDisplayName
            setTextColor(if (initialState.hasTargetAppLock) cyan else textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = bodyFont
            maxLines = 1
        }
        targetAppLabels.addView(targetAppText)

        val targetAppBtn = TextView(context).apply {
            text = if (initialState.hasTargetAppLock) "Change" else "Choose"
            gravity = Gravity.CENTER
            setTextColor(cyan)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = monoFont
            background = ripple(cyanDim, cyan, 1f, 9f)
            minimumHeight = dp(34f)
            setPadding(dp(10f), 0, dp(10f), 0)
            setOnClickListener { onOpenAppPicker() }
        }
        targetAppCard.addView(targetAppLabels)
        targetAppCard.addView(targetAppBtn)
        scrollContent.addView(targetAppCard)

        val spotsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollContent.addView(spotsContainer)

        // Add Spot + Aim All buttons
        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(6f) }
        }
        val addSpotBtn = TextView(context).apply {
            text = "+ Add spot"
            gravity = Gravity.CENTER
            setTextColor(cyan)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = displayFont
            background = ripple(cyanDim, cyan, 1f, 12f)
            minimumHeight = dp(42f)
            layoutParams = LinearLayout.LayoutParams(0, dp(42f), 1f).apply { marginEnd = dp(6f) }
            setOnClickListener { onAddSpot() }
        }
        val aimBtn = TextView(context).apply {
            text = "Aim all"
            gravity = Gravity.CENTER
            setTextColor(amber)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = displayFont
            background = ripple(amberDim, amber, 1f, 12f)
            minimumHeight = dp(42f)
            layoutParams = LinearLayout.LayoutParams(0, dp(42f), 1f)
            setOnClickListener { onPickTargets() }
        }
        actionsRow.addView(addSpotBtn)
        actionsRow.addView(aimBtn)
        scrollContent.addView(actionsRow)

        scrollContent.addView(space(context, 10))

        // Compact Timer & Rest Card
        val timerCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(bgSurface, borderSubtle, 1f, 14f)
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
        }
        val timerHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val timerLabels = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        timerLabels.addView(TextView(context).apply {
            text = "TIMER & REST"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = monoFont
            letterSpacing = 0.08f
        })
        val timerStatusText = TextView(context).apply {
            text = initialState.timerSummaryLabel
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = monoFont
        }
        timerLabels.addView(timerStatusText)

        val timerToggleBtn = TextView(context).apply {
            text = if (initialState.timerEnabled) "ON" else "OFF"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = monoFont
            minimumHeight = dp(34f)
            setPadding(dp(12f), 0, dp(12f), 0)
            setOnClickListener {
                onToggleTimer(!TapEngineState.state.value.timerEnabled)
            }
        }
        timerHeader.addView(timerLabels)
        timerHeader.addView(timerToggleBtn)
        timerCard.addView(timerHeader)

        timerCard.addView(space(context, 6))
        timerCard.addView(TextView(context).apply {
            text = "Tap for"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = bodyFont
        })
        val runRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(3f) }
        }
        val runPresetButtons = mutableMapOf<Int, TextView>()
        runPresets.forEachIndexed { idx, mins ->
            val btn = TextView(context).apply {
                text = "${mins}m"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = monoFont
                layoutParams = LinearLayout.LayoutParams(0, dp(34f), 1f).apply {
                    if (idx < runPresets.lastIndex) marginEnd = dp(4f)
                }
                setOnClickListener {
                    onToggleTimer(true)
                    onSetRunMinutes(mins)
                }
            }
            runPresetButtons[mins] = btn
            runRow.addView(btn)
        }
        timerCard.addView(runRow)

        timerCard.addView(space(context, 6))
        timerCard.addView(TextView(context).apply {
            text = "Rest after"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = bodyFont
        })
        val restRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(3f) }
        }
        val restPresetButtons = mutableMapOf<Int, TextView>()
        restPresets.forEachIndexed { idx, mins ->
            val btn = TextView(context).apply {
                text = if (mins == 0) "Stop" else "${mins}m"
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = monoFont
                layoutParams = LinearLayout.LayoutParams(0, dp(34f), 1f).apply {
                    if (idx < restPresets.lastIndex) marginEnd = dp(4f)
                }
                setOnClickListener {
                    onToggleTimer(true)
                    onSetRestMinutes(mins)
                }
            }
            restPresetButtons[mins] = btn
            restRow.addView(btn)
        }
        timerCard.addView(restRow)
        scrollContent.addView(timerCard)

        scrollView.addView(scrollContent)
        root.addView(scrollView)

        root.addView(space(context, 8))

        // Warning banner when user hits Start outside the locked target app
        val targetAppWarningText = TextView(context).apply {
            text = ""
            gravity = Gravity.CENTER
            setTextColor(amber)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f)
            typeface = bodyFont
            background = roundedBg(amberDim, amber, 1f, 10f)
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(6f) }
        }
        root.addView(targetAppWarningText)

        // Permission banner
        val permissionBanner = TextView(context).apply {
            text = "Enable Accessibility Service to tap →"
            gravity = Gravity.CENTER
            setTextColor(amber)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = bodyFont
            background = ripple(amberDim, amber, 1f, 12f)
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            minimumHeight = dp(44f)
            visibility = if (initialState.hasAccessibilityPermission) View.GONE else View.VISIBLE
            setOnClickListener { onOpenAccessibility() }
        }
        root.addView(permissionBanner)

        root.addView(space(context, 8))

        val startButton = TextView(context).apply {
            text = context.getString(R.string.action_start_tapping)
            gravity = Gravity.CENTER
            setTextColor(darkText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = displayFont
            background = ripple(cyan, radius = 14f)
            minimumHeight = dp(48f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48f),
            )
            setOnClickListener { onStartTapping() }
        }
        root.addView(startButton)

        val hideBtn = TextView(context).apply {
            text = "Hide bubble"
            gravity = Gravity.CENTER
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = bodyFont
            minimumHeight = dp(36f)
            background = ripple(Color.TRANSPARENT, radius = 10f)
            setOnClickListener { onHideBubble() }
        }
        root.addView(hideBtn)

        val refs = ControlPanelRefs(
            root = root,
            scrollView = scrollView,
            targetAppText = targetAppText,
            targetAppBtn = targetAppBtn,
            spotsContainer = spotsContainer,
            addSpotBtn = addSpotBtn,
            timerStatusText = timerStatusText,
            timerToggleBtn = timerToggleBtn,
            runPresetButtons = runPresetButtons,
            restPresetButtons = restPresetButtons,
            targetAppWarningText = targetAppWarningText,
            permissionBanner = permissionBanner,
            startButton = startButton,
            lastSpotCount = initialState.spots.size,
        )

        bind(
            context = context,
            refs = refs,
            state = initialState,
            onSelectSpot = onSelectSpot,
            onSpotRangeChanged = onSpotRangeChanged,
            onToggleSpotEnabled = onToggleSpotEnabled,
            onRemoveSpot = onRemoveSpot,
        )
        return refs
    }

    fun bind(
        context: Context,
        refs: ControlPanelRefs,
        state: TapRuntimeState,
        onSelectSpot: (Int) -> Unit,
        onSpotRangeChanged: (spotId: Int, minTps: Int, maxTps: Int) -> Unit,
        onToggleSpotEnabled: (spotId: Int, enabled: Boolean) -> Unit,
        onRemoveSpot: (spotId: Int) -> Unit,
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * density).toInt()
        fun roundedBg(fill: Int, strokeColor: Int, strokeW: Float, radius: Float) =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radius * density
                setColor(fill)
                if (strokeW > 0f) setStroke((strokeW * density).toInt(), strokeColor)
            }

        val sig = buildString {
            append(state.selectedSpotId).append('|')
            state.spots.forEach {
                append(it.id).append(':').append(it.enabled).append(':')
                    .append(it.minTps).append('-').append(it.maxTps).append(':')
                    .append(it.x).append(',').append(it.y).append(';')
            }
        }

        val addedSpot = state.spots.size > refs.lastSpotCount
        refs.lastSpotCount = state.spots.size

        if (refs.renderedSpotSignature != sig) {
            refs.renderedSpotSignature = sig
            rebuildSpotsList(
                context = context,
                container = refs.spotsContainer,
                state = state,
                onSelectSpot = onSelectSpot,
                onSpotRangeChanged = onSpotRangeChanged,
                onToggleSpotEnabled = onToggleSpotEnabled,
                onRemoveSpot = onRemoveSpot,
            )
            if (addedSpot) {
                refs.scrollView.post {
                    val lastChild = refs.spotsContainer.getChildAt(refs.spotsContainer.childCount - 1)
                    if (lastChild != null) {
                        val targetY = (lastChild.bottom - refs.scrollView.height + lastChild.height / 2)
                            .coerceAtLeast(0)
                        refs.scrollView.smoothScrollTo(0, targetY)
                    }
                }
            }
        }

        refs.targetAppText.text = state.targetAppDisplayName
        refs.targetAppText.setTextColor(if (state.hasTargetAppLock) cyan else textPrimary)
        refs.targetAppBtn.text = if (state.hasTargetAppLock) "Change" else "Choose"

        val canAdd = state.spots.size < TapSpot.MAX_SPOTS
        refs.addSpotBtn.isEnabled = canAdd
        refs.addSpotBtn.alpha = if (canAdd) 1f else 0.45f
        refs.addSpotBtn.text = if (canAdd) "+ Add spot (${state.spots.size}/${TapSpot.MAX_SPOTS})" else "Max ${TapSpot.MAX_SPOTS} spots"

        refs.timerStatusText.text = state.timerSummaryLabel
        refs.timerToggleBtn.text = if (state.timerEnabled) "ON" else "OFF"
        refs.timerToggleBtn.background = roundedBg(
            fill = if (state.timerEnabled) cyanDim else bgBtn,
            strokeColor = if (state.timerEnabled) cyan else borderSubtle,
            strokeW = 1f,
            radius = 10f,
        )
        refs.timerToggleBtn.setTextColor(if (state.timerEnabled) cyan else textSecondary)

        refs.runPresetButtons.forEach { (mins, btn) ->
            val selected = state.timerEnabled && state.runDurationMinutes == mins
            btn.background = roundedBg(
                fill = if (selected) cyanDim else bgCard,
                strokeColor = if (selected) cyan else borderSubtle,
                strokeW = if (selected) 1.2f else 1f,
                radius = 8f,
            )
            btn.setTextColor(if (selected) cyan else textSecondary)
        }

        refs.restPresetButtons.forEach { (mins, btn) ->
            val selected = state.timerEnabled && state.restDurationMinutes == mins
            btn.background = roundedBg(
                fill = if (selected) amberDim else bgCard,
                strokeColor = if (selected) amber else borderSubtle,
                strokeW = if (selected) 1.2f else 1f,
                radius = 8f,
            )
            btn.setTextColor(if (selected) amber else textSecondary)
        }

        val enabledCount = state.enabledSpots.size
        refs.permissionBanner.visibility = if (state.hasAccessibilityPermission) View.GONE else View.VISIBLE
        refs.startButton.text = if (enabledCount == 0) {
            "Enable a spot"
        } else {
            "Start ($enabledCount spot${if (enabledCount == 1) "" else "s"})"
        }
        refs.startButton.alpha = if (state.hasAccessibilityPermission && enabledCount > 0) 1f else 0.65f
    }

    private fun rebuildSpotsList(
        context: Context,
        container: LinearLayout,
        state: TapRuntimeState,
        onSelectSpot: (Int) -> Unit,
        onSpotRangeChanged: (spotId: Int, minTps: Int, maxTps: Int) -> Unit,
        onToggleSpotEnabled: (spotId: Int, enabled: Boolean) -> Unit,
        onRemoveSpot: (spotId: Int) -> Unit,
    ) {
        container.removeAllViews()
        val density = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * density).toInt()
        val monoFont = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
        val displayFont = ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD

        fun roundedBg(fill: Int, strokeColor: Int, strokeW: Float, radius: Float) =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radius * density
                setColor(fill)
                if (strokeW > 0f) setStroke((strokeW * density).toInt(), strokeColor)
            }

        state.spots.forEachIndexed { idx, spot ->
            val accent = Color.parseColor(spot.colorHex)
            val isExpanded = spot.id == state.selectedSpotId
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBg(
                    fill = if (isExpanded) Color.parseColor("#FF202B3A") else bgSurface,
                    strokeColor = if (isExpanded) accent else borderSubtle,
                    strokeW = if (isExpanded) 1.3f else 1f,
                    radius = 12f,
                )
                setPadding(dp(10f), dp(8f), dp(8f), dp(8f))
                alpha = if (spot.enabled) 1f else 0.55f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (idx > 0) topMargin = dp(6f)
                }
                setOnClickListener { onSelectSpot(spot.id) }
            }

            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val numBadge = TextView(context).apply {
                text = "${spot.id}"
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#0B0F14"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (spot.id >= 10) 10.2f else 11.5f)
                typeface = displayFont
                background = roundedBg(accent, Color.TRANSPARENT, 0f, 13f)
                layoutParams = LinearLayout.LayoutParams(dp(26f), dp(26f)).apply {
                    marginEnd = dp(8f)
                }
            }

            val infoCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            infoCol.addView(TextView(context).apply {
                text = "${spot.label}  •  ${spot.rateLabel}/s"
                setTextColor(textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = monoFont
            })
            infoCol.addView(TextView(context).apply {
                text = "${spot.x}, ${spot.y}  (${spot.delayRangeLabel})"
                setTextColor(textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = monoFont
            })

            val toggleBtn = TextView(context).apply {
                text = if (spot.enabled) "ON" else "OFF"
                gravity = Gravity.CENTER
                setTextColor(if (spot.enabled) accent else textSecondary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = monoFont
                background = roundedBg(
                    fill = bgBtn,
                    strokeColor = if (spot.enabled) accent else borderSubtle,
                    strokeW = 1f,
                    radius = 8f,
                )
                layoutParams = LinearLayout.LayoutParams(dp(42f), dp(32f))
                setOnClickListener { onToggleSpotEnabled(spot.id, !spot.enabled) }
            }

            topRow.addView(numBadge)
            topRow.addView(infoCol)
            topRow.addView(toggleBtn)

            if (state.spots.size > 1) {
                val removeBtn = TextView(context).apply {
                    text = "✕"
                    gravity = Gravity.CENTER
                    setTextColor(textSecondary)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    layoutParams = LinearLayout.LayoutParams(dp(30f), dp(32f)).apply { marginStart = dp(2f) }
                    setOnClickListener { onRemoveSpot(spot.id) }
                }
                topRow.addView(removeBtn)
            }

            card.addView(topRow)

            // Expand inline MIN / MAX steppers when selected
            if (isExpanded) {
                val controlsRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { topMargin = dp(8f) }
                }

                fun addMiniStepper(label: String, value: Int, onDelta: (Int) -> Unit, marginEndDp: Float) {
                    val box = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = roundedBg(bgCard, borderSubtle, 1f, 8f)
                        setPadding(dp(4f), dp(2f), dp(4f), dp(2f))
                        layoutParams = LinearLayout.LayoutParams(0, dp(36f), 1f).apply {
                            marginEnd = dp(marginEndDp)
                        }
                    }
                    box.addView(TextView(context).apply {
                        text = "−"
                        gravity = Gravity.CENTER
                        setTextColor(textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = monoFont
                        layoutParams = LinearLayout.LayoutParams(dp(30f), dp(32f))
                        setOnClickListener { onDelta(-1) }
                    })
                    box.addView(TextView(context).apply {
                        text = "$label $value"
                        gravity = Gravity.CENTER
                        setTextColor(accent)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                        typeface = monoFont
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    box.addView(TextView(context).apply {
                        text = "+"
                        gravity = Gravity.CENTER
                        setTextColor(textPrimary)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = monoFont
                        layoutParams = LinearLayout.LayoutParams(dp(30f), dp(32f))
                        setOnClickListener { onDelta(+1) }
                    })
                    controlsRow.addView(box)
                }

                addMiniStepper(
                    label = "MIN",
                    value = spot.minTps,
                    marginEndDp = 6f,
                    onDelta = { delta ->
                        val nextMin = (spot.minTps + delta).coerceIn(TapEngineState.MIN_TPS, TapEngineState.MAX_TPS)
                        val nextMax = spot.maxTps.coerceAtLeast(nextMin)
                        onSpotRangeChanged(spot.id, nextMin, nextMax)
                    },
                )
                addMiniStepper(
                    label = "MAX",
                    value = spot.maxTps,
                    marginEndDp = 0f,
                    onDelta = { delta ->
                        val nextMax = (spot.maxTps + delta).coerceIn(TapEngineState.MIN_TPS, TapEngineState.MAX_TPS)
                        val nextMin = spot.minTps.coerceAtMost(nextMax)
                        onSpotRangeChanged(spot.id, nextMin, nextMax)
                    },
                )
                card.addView(controlsRow)
            }

            container.addView(card)
        }
    }

    private fun space(context: Context, heightDp: Int): View {
        val h = (heightDp * context.resources.displayMetrics.density).toInt()
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, h)
        }
    }

    private class MaxHeightScrollView(context: Context) : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val screenH = ScreenBoundsProvider.getScreenBounds(context).heightPx
            val density = context.resources.displayMetrics.density
            // Reserve room for header, bottom buttons, and screen margins so the list scrolls cleanly.
            val reservedPx = (240f * density).toInt()
            val maxH = minOf(
                (screenH * 0.48f).toInt(),
                (screenH - reservedPx).coerceAtLeast((140f * density).toInt()),
            )
            val boundedHeightSpec = MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST)
            super.onMeasure(widthMeasureSpec, boundedHeightSpec)
        }
    }
}
