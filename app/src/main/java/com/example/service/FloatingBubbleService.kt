package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.res.ResourcesCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ScreenBoundsProvider
import com.example.data.SessionPhase
import com.example.data.TapEngineState
import com.example.data.TapRuntimeState
import com.example.data.TapSpot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class TargetOverlayHolder(
    val view: TargetCrosshairView,
    val params: WindowManager.LayoutParams,
    val interactive: Boolean,
    var lastPulseId: Long,
)

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var bubbleView: FloatingBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var panelRefs: ControlPanelRefs? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private val targetOverlays = mutableMapOf<Int, TargetOverlayHolder>()

    private var pickBarView: View? = null
    private var pickBarParams: WindowManager.LayoutParams? = null
    private var pickBarLabel: TextView? = null
    private var lastShownStopNotice: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        TapEngineState.init(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        startForeground(NOTIFICATION_ID, buildNotification(TapEngineState.state.value))
        TapEngineState.setBubbleShowing(true)
        attachBubble()

        serviceScope.launch {
            TapEngineState.state.collectLatest { state ->
                syncOverlayUi(state)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_TAPPING -> {
                AutoTapAccessibilityService.stopTapping()
                vibrateShort()
            }
            ACTION_STOP_SERVICE -> {
                AutoTapAccessibilityService.stopTapping()
                stopSelf()
            }
            ACTION_START_PICKING -> {
                if (!TapEngineState.state.value.isSessionActive) {
                    TapEngineState.setPickingTarget(true)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        AutoTapAccessibilityService.stopTapping()
        detachAll()
        TapEngineState.setBubbleShowing(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun syncOverlayUi(state: TapRuntimeState) {
        // Bubble state & sub-label
        bubbleView?.let { bubble ->
            bubble.sessionPhase = state.sessionPhase
            bubble.isPanelOpen = state.isPanelOpen
            bubble.subLabel = when (state.sessionPhase) {
                SessionPhase.RESTING -> state.formattedRemaining
                SessionPhase.TAPPING -> when {
                    state.timerEnabled && state.remainingSeconds > 0L -> state.formattedRemaining
                    state.enabledSpots.size > 1 -> "${state.enabledSpots.size} pts"
                    else -> "${state.enabledSpots.firstOrNull()?.rateLabel ?: "3–5"}/s"
                }
                SessionPhase.IDLE -> ""
            }
        }

        // Control panel visibility & bindings
        if (state.isPanelOpen && !state.isSessionActive) {
            if (panelRefs == null) {
                attachPanel(state)
            } else {
                panelRefs?.let { refs ->
                    ControlPanelViewFactory.bind(
                        context = this,
                        refs = refs,
                        state = state,
                        onSelectSpot = { TapEngineState.selectSpot(it) },
                        onSpotRangeChanged = { id, min, max -> TapEngineState.setSpotTpsRange(id, min, max) },
                        onToggleSpotEnabled = { id, enabled -> TapEngineState.setSpotEnabled(id, enabled) },
                        onRemoveSpot = { TapEngineState.removeSpot(it) },
                    )
                }
            }
        } else {
            detachPanel()
        }

        // Sync multi-spot numbered target crosshairs
        val shouldShowTargets = state.isPickingTarget || (state.isTapping && state.showTargetWhileTapping)
        if (shouldShowTargets) {
            val activeSpots = state.enabledSpots
            val interactive = state.isPickingTarget
            val activeIds = activeSpots.map { it.id }.toSet()

            // Remove stale or mode-switched target views
            val toRemove = targetOverlays.filter { (id, holder) ->
                id !in activeIds || holder.interactive != interactive
            }.keys.toList()
            toRemove.forEach { removeTargetOverlay(it) }

            activeSpots.forEach { spot ->
                val existing = targetOverlays[spot.id]
                if (existing == null) {
                    attachTargetOverlay(spot, interactive)
                } else {
                    existing.view.spotNumber = spot.id
                    existing.view.accentColor = Color.parseColor(spot.colorHex)
                    val desiredX = spot.x - existing.params.width / 2
                    val desiredY = spot.y - existing.params.height / 2
                    if (!interactive && (existing.params.x != desiredX || existing.params.y != desiredY)) {
                        existing.params.x = desiredX
                        existing.params.y = desiredY
                        runCatching { windowManager.updateViewLayout(existing.view, existing.params) }
                    }
                    if (!interactive && spot.lastPulseId != existing.lastPulseId) {
                        existing.lastPulseId = spot.lastPulseId
                        existing.view.triggerTapRipple()
                    }
                }
            }
        } else {
            detachAllTargets()
        }

        // Floating top bar while aiming multiple spots
        if (state.isPickingTarget) {
            if (pickBarView == null) {
                attachPickBar(state)
            } else {
                val count = state.enabledSpots.size
                pickBarLabel?.text = "Drag $count target${if (count == 1) "" else "s"} into place"
            }
        } else {
            detachPickBar()
        }

        // Vibrate & toast briefly if auto-stopped by Target App Lock
        val stopNotice = state.lastStopNotice
        if (stopNotice != null && stopNotice != lastShownStopNotice && !state.isSessionActive) {
            lastShownStopNotice = stopNotice
            vibrateShort()
            Toast.makeText(this, stopNotice, Toast.LENGTH_SHORT).show()
        } else if (stopNotice == null) {
            lastShownStopNotice = null
        }

        // Refresh notification text/actions
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(state))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachBubble() {
        val sizePx = dp(BUBBLE_SIZE_DP)
        val bounds = ScreenBoundsProvider.getScreenBounds(this)
        val state = TapEngineState.state.value
        val startX = state.bubbleX.coerceIn(0, (bounds.widthPx - sizePx).coerceAtLeast(0))
        val startY = state.bubbleY.coerceIn(dp(48f), (bounds.heightPx - sizePx - dp(48f)).coerceAtLeast(dp(48f)))

        val params = baseOverlayParams(
            width = sizePx,
            height = sizePx,
            touchable = true,
        ).apply {
            x = startX
            y = startY
        }

        val view = FloatingBubbleView(this).apply {
            sessionPhase = state.sessionPhase
            isPanelOpen = state.isPanelOpen
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downRawX = 0f
        var downRawY = 0f
        var startParamX = 0
        var startParamY = 0
        var dragging = false

        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startParamX = params.x
                    startParamY = params.y
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        dragging = true
                    }
                    if (dragging) {
                        val screen = ScreenBoundsProvider.getScreenBounds(this)
                        params.x = (startParamX + dx.toInt()).coerceIn(0, (screen.widthPx - sizePx).coerceAtLeast(0))
                        params.y = (startParamY + dy.toInt()).coerceIn(0, (screen.heightPx - sizePx).coerceAtLeast(0))
                        runCatching { windowManager.updateViewLayout(view, params) }
                        TapEngineState.setBubblePosition(params.x, params.y, persist = false)
                        if (TapEngineState.state.value.isPanelOpen) {
                            repositionPanelNearBubble(params.x, params.y)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        TapEngineState.setBubblePosition(params.x, params.y, persist = true)
                    } else {
                        onBubbleClicked()
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = view
        bubbleParams = params
        runCatching { windowManager.addView(view, params) }
    }

    private fun onBubbleClicked() {
        val state = TapEngineState.state.value
        vibrateShort()
        when {
            state.isSessionActive -> {
                // Stop immediately during either TAPPING or RESTING.
                AutoTapAccessibilityService.stopTapping()
            }
            state.isPickingTarget -> {
                TapEngineState.persistSpots()
                TapEngineState.setPickingTarget(false)
                TapEngineState.setPanelOpen(true)
            }
            else -> {
                TapEngineState.setPanelOpen(!state.isPanelOpen)
            }
        }
    }

    private fun attachPanel(state: TapRuntimeState) {
        val widthPx = dp(PANEL_WIDTH_DP)
        val params = baseOverlayParams(
            width = widthPx,
            height = WindowManager.LayoutParams.WRAP_CONTENT,
            touchable = true,
        )

        val refs = ControlPanelViewFactory.create(
            context = this,
            initialState = state,
            onClose = { TapEngineState.setPanelOpen(false) },
            onAddSpot = { TapEngineState.addSpot() },
            onSelectSpot = { TapEngineState.selectSpot(it) },
            onSpotRangeChanged = { id, min, max -> TapEngineState.setSpotTpsRange(id, min, max) },
            onToggleSpotEnabled = { id, enabled -> TapEngineState.setSpotEnabled(id, enabled) },
            onRemoveSpot = { TapEngineState.removeSpot(it) },
            onPickTargets = {
                vibrateShort()
                TapEngineState.setPickingTarget(true)
            },
            onToggleTimer = { TapEngineState.setTimerEnabled(it) },
            onSetRunMinutes = { TapEngineState.setRunDurationMinutes(it) },
            onSetRestMinutes = { TapEngineState.setRestDurationMinutes(it) },
            onOpenAppPicker = {
                TapEngineState.setPanelOpen(false)
                openTargetAppPicker()
            },
            onOpenAccessibility = {
                TapEngineState.setPanelOpen(false)
                openAccessibilitySettings()
            },
            onStartTapping = {
                val current = TapEngineState.state.value
                when (AutoTapAccessibilityService.startTapping()) {
                    AutoTapAccessibilityService.Companion.StartResult.STARTED -> {
                        vibrateShort()
                        panelRefs?.targetAppWarningText?.visibility = View.GONE
                        TapEngineState.setPanelOpen(false)
                    }
                    AutoTapAccessibilityService.Companion.StartResult.WRONG_APP -> {
                        val msg = "Open ${current.targetAppDisplayName} first to start tapping."
                        panelRefs?.targetAppWarningText?.apply {
                            text = msg
                            visibility = View.VISIBLE
                        }
                        vibrateShort()
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    }
                    AutoTapAccessibilityService.Companion.StartResult.NOT_CONNECTED -> {
                        TapEngineState.setPanelOpen(false)
                        openAccessibilitySettings()
                    }
                    AutoTapAccessibilityService.Companion.StartResult.NO_SPOTS -> Unit
                }
            },
            onHideBubble = {
                AutoTapAccessibilityService.stopTapping()
                stopSelf()
            },
        )

        panelRefs = refs
        panelParams = params
        positionPanelParamsNearBubble(params, state.bubbleX, state.bubbleY)
        runCatching { windowManager.addView(refs.root, params) }
    }

    private fun positionPanelParamsNearBubble(
        params: WindowManager.LayoutParams,
        bubbleX: Int,
        bubbleY: Int,
    ) {
        val screen = ScreenBoundsProvider.getScreenBounds(this)
        val panelW = dp(PANEL_WIDTH_DP)
        val approxPanelH = minOf(
            (screen.heightPx * 0.48f).toInt() + dp(185f),
            (screen.heightPx - dp(88f)).coerceAtLeast(dp(260f)),
        )
        val bubbleSize = dp(BUBBLE_SIZE_DP)
        val margin = dp(12f)

        val bubbleCenterX = bubbleX + bubbleSize / 2
        val targetX = if (bubbleCenterX > screen.widthPx / 2) {
            bubbleX - panelW - margin
        } else {
            bubbleX + bubbleSize + margin
        }

        params.x = if (targetX < margin || targetX + panelW > screen.widthPx - margin) {
            ((screen.widthPx - panelW) / 2).coerceAtLeast(margin)
        } else {
            targetX
        }
        params.y = (bubbleY - dp(40f)).coerceIn(dp(44f), (screen.heightPx - approxPanelH - dp(44f)).coerceAtLeast(dp(44f)))
    }

    private fun repositionPanelNearBubble(bubbleX: Int, bubbleY: Int) {
        val view = panelRefs?.root ?: return
        val params = panelParams ?: return
        positionPanelParamsNearBubble(params, bubbleX, bubbleY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachTargetOverlay(spot: TapSpot, interactive: Boolean) {
        val sizePx = dp(if (interactive) TARGET_PICK_SIZE_DP else TARGET_PASSIVE_SIZE_DP)
        val params = baseOverlayParams(
            width = sizePx,
            height = sizePx,
            touchable = interactive,
        ).apply {
            x = spot.x - sizePx / 2
            y = spot.y - sizePx / 2
        }

        val view = TargetCrosshairView(this).apply {
            spotNumber = spot.id
            accentColor = Color.parseColor(spot.colorHex)
            isPickingMode = interactive
        }

        if (interactive) {
            var downRawX = 0f
            var downRawY = 0f
            var startCenterX = 0
            var startCenterY = 0

            view.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startCenterX = params.x + sizePx / 2
                        startCenterY = params.y + sizePx / 2
                        TapEngineState.selectSpot(spot.id)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val screen = ScreenBoundsProvider.getScreenBounds(this)
                        val newCenterX = (startCenterX + (event.rawX - downRawX).toInt())
                            .coerceIn(dp(12f), screen.widthPx - dp(12f))
                        val newCenterY = (startCenterY + (event.rawY - downRawY).toInt())
                            .coerceIn(dp(12f), screen.heightPx - dp(12f))
                        params.x = newCenterX - sizePx / 2
                        params.y = newCenterY - sizePx / 2
                        runCatching { windowManager.updateViewLayout(view, params) }
                        TapEngineState.setSpotPosition(spot.id, newCenterX, newCenterY, persist = false)
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        TapEngineState.persistSpots()
                        true
                    }
                    else -> false
                }
            }
        }

        targetOverlays[spot.id] = TargetOverlayHolder(
            view = view,
            params = params,
            interactive = interactive,
            lastPulseId = spot.lastPulseId,
        )
        runCatching { windowManager.addView(view, params) }
    }

    private fun removeTargetOverlay(spotId: Int) {
        targetOverlays.remove(spotId)?.let { holder ->
            runCatching { windowManager.removeView(holder.view) }
        }
    }

    private fun detachAllTargets() {
        targetOverlays.values.forEach { holder ->
            runCatching { windowManager.removeView(holder.view) }
        }
        targetOverlays.clear()
    }

    private fun attachPickBar(state: TapRuntimeState) {
        val displayFont = ResourcesCompat.getFont(this, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
        val bodyFont = ResourcesCompat.getFont(this, R.font.inter) ?: Typeface.DEFAULT

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(26f).toFloat()
                setColor(Color.parseColor("#F5121821"))
                setStroke(dp(1.2f), Color.parseColor("#FFFFB648"))
            }
            setPadding(dp(16f), dp(6f), dp(8f), dp(6f))
            elevation = dp(14f).toFloat()
        }

        val count = state.enabledSpots.size
        val label = TextView(this).apply {
            text = "Drag $count target${if (count == 1) "" else "s"} into place"
            setTextColor(Color.parseColor("#FFF1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = bodyFont
            setPadding(0, 0, dp(12f), 0)
        }

        val doneBtn = TextView(this).apply {
            text = getString(R.string.action_done)
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FF0C1015"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = displayFont
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20f).toFloat()
                setColor(Color.parseColor("#FFFFB648"))
            }
            minimumHeight = dp(40f)
            setPadding(dp(16f), 0, dp(16f), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(40f),
            )
            setOnClickListener {
                vibrateShort()
                TapEngineState.persistSpots()
                TapEngineState.setPickingTarget(false)
                TapEngineState.setPanelOpen(true)
            }
        }

        container.addView(label)
        container.addView(doneBtn)

        val screen = ScreenBoundsProvider.getScreenBounds(this)
        val approxW = dp(260f)
        val params = baseOverlayParams(
            width = WindowManager.LayoutParams.WRAP_CONTENT,
            height = WindowManager.LayoutParams.WRAP_CONTENT,
            touchable = true,
        ).apply {
            x = ((screen.widthPx - approxW) / 2).coerceAtLeast(dp(12f))
            y = dp(64f)
        }

        pickBarView = container
        pickBarParams = params
        pickBarLabel = label
        runCatching { windowManager.addView(container, params) }
    }

    private fun detachPickBar() {
        pickBarView?.let { runCatching { windowManager.removeView(it) } }
        pickBarView = null
        pickBarParams = null
        pickBarLabel = null
    }

    private fun baseOverlayParams(width: Int, height: Int, touchable: Boolean): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        if (!touchable) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }

        return WindowManager.LayoutParams(
            width,
            height,
            type,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun openAccessibilitySettings() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_SHOW_DISCLOSURE, true)
        }
        startActivity(intent)
    }

    private fun openTargetAppPicker() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_OPEN_APP_PICKER, true)
        }
        startActivity(intent)
    }

    private fun detachPanel() {
        panelRefs?.root?.let { runCatching { windowManager.removeView(it) } }
        panelRefs = null
        panelParams = null
    }

    private fun detachAll() {
        detachPickBar()
        detachAllTargets()
        detachPanel()
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
        bubbleParams = null
    }

    private fun vibrateShort() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createOneShot(22L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                @Suppress("DEPRECATION")
                v.vibrate(22L)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: TapRuntimeState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val hideIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingBubbleService::class.java).apply { action = ACTION_STOP_SERVICE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopTapIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, FloatingBubbleService::class.java).apply { action = ACTION_STOP_TAPPING },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        when (state.sessionPhase) {
            SessionPhase.TAPPING -> {
                builder
                    .setContentTitle(getString(R.string.notif_title_tapping, state.enabledSpots.size))
                    .setContentText(
                        if (state.timerEnabled) {
                            getString(R.string.notif_text_tapping_timer, state.formattedRemaining, state.totalTapsDispatched)
                        } else {
                            getString(R.string.notif_text_tapping_continuous, state.totalTapsDispatched)
                        },
                    )
                    .addAction(0, getString(R.string.action_stop_tapping), stopTapIntent)
            }
            SessionPhase.RESTING -> {
                builder
                    .setContentTitle(getString(R.string.notif_title_resting, state.formattedRemaining))
                    .setContentText(getString(R.string.notif_text_resting, state.completedCycles))
                    .addAction(0, getString(R.string.action_stop_tapping), stopTapIntent)
            }
            SessionPhase.IDLE -> {
                val notice = state.lastStopNotice
                if (notice != null) {
                    builder
                        .setContentTitle("TapPulse stopped")
                        .setContentText(notice)
                } else {
                    builder
                        .setContentTitle(getString(R.string.notif_title_idle))
                        .setContentText(getString(R.string.notif_text_idle))
                }
            }
        }
        builder.addAction(0, "Hide Bubble", hideIntent)
        return builder.build()
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val CHANNEL_ID = "tappulse_overlay_channel"
        private const val NOTIFICATION_ID = 4102

        private const val BUBBLE_SIZE_DP = 64f
        private const val PANEL_WIDTH_DP = 292f
        private const val TARGET_PICK_SIZE_DP = 68f
        private const val TARGET_PASSIVE_SIZE_DP = 46f

        const val ACTION_STOP_TAPPING = "com.example.action.STOP_TAPPING"
        const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
        const val ACTION_START_PICKING = "com.example.action.START_PICKING"

        fun start(context: Context) {
            val intent = Intent(context, FloatingBubbleService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }

        fun startPicking(context: Context) {
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_START_PICKING
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
