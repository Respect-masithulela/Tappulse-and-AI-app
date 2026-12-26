package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.example.data.SessionPhase
import com.example.data.TapEngineState
import com.example.data.TapSpot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

class AutoTapAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var sessionJob: Job? = null

    @Volatile
    private var currentForegroundPackage: String = ""

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        TapEngineState.init(this)
        TapEngineState.setPermissions(
            overlayGranted = android.provider.Settings.canDrawOverlays(this),
            accessibilityGranted = true,
            notificationGranted = TapEngineState.state.value.hasNotificationPermission,
        )
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Least-privilege: reads only the active window's package name (never screen text or content).
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return
        val cls = event.className?.toString().orEmpty()

        // Ignore TapPulse's own non-Activity overlay windows (floating bubble, panel, target rings, toasts).
        if (pkg == packageName && !cls.contains("MainActivity")) {
            return
        }

        currentForegroundPackage = pkg
        TapEngineState.setCurrentForegroundPackage(pkg)

        val runtime = TapEngineState.state.value
        val targetPkg = runtime.targetAppPackage
        if (targetPkg.isNotBlank() && pkg != targetPkg && runtime.isSessionActive) {
            val stopNotice = if (pkg == "com.android.systemui") {
                "Stopped — notification or system popup opened."
            } else {
                "Stopped — left ${runtime.targetAppDisplayName}."
            }
            stopSession(notice = stopNotice)
        }
    }

    override fun onInterrupt() {
        stopSession()
    }

    override fun onDestroy() {
        stopSession()
        _isConnected.value = false
        if (instance === this) {
            instance = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    fun startSession() {
        if (sessionJob?.isActive == true) return
        val initialSpots = TapEngineState.state.value.enabledSpots
        if (initialSpots.isEmpty()) return

        sessionJob = serviceScope.launch {
            while (isActive) {
                val cfg = TapEngineState.state.value
                val runSeconds = if (cfg.timerEnabled) cfg.runDurationMinutes * 60L else 0L
                val runEndsAtMs = if (runSeconds > 0L) {
                    SystemClock.elapsedRealtime() + runSeconds * 1000L
                } else {
                    Long.MAX_VALUE
                }

                TapEngineState.setSessionPhase(SessionPhase.TAPPING, remainingSeconds = runSeconds)

                val countdownJob = if (runSeconds > 0L) {
                    launch {
                        while (isActive && TapEngineState.state.value.isTapping) {
                            val leftSec = ((runEndsAtMs - SystemClock.elapsedRealtime()) + 999L) / 1000L
                            TapEngineState.setRemainingSeconds(leftSec.coerceAtLeast(0L))
                            if (leftSec <= 0L) break
                            delay(500L)
                        }
                    }
                } else {
                    null
                }

                // Sequential round-robin scheduler: taps spots one by one in order (1 → 2 → 3 → … → 1).
                var lastSpotId: Int? = null
                var nextFireAtMs = 0L

                while (isActive && TapEngineState.state.value.isTapping) {
                    val now = SystemClock.elapsedRealtime()
                    if (now >= runEndsAtMs) break

                    val activeSpots = TapEngineState.state.value.enabledSpots.sortedBy { it.id }
                    if (activeSpots.isEmpty()) {
                        delay(100L)
                        continue
                    }

                    val waitMs = nextFireAtMs - now
                    if (waitMs > 0L) {
                        val boundedWait = minOf(waitMs, (runEndsAtMs - now).coerceAtLeast(1L))
                        delay(boundedWait)
                        continue
                    }

                    val nextSpot: TapSpot = selectNextSequentialSpot(activeSpots, lastSpotId)

                    val minMs = nextSpot.minIntervalMs
                    val maxMs = nextSpot.maxIntervalMs
                    val randomGapMs = if (maxMs > minMs) {
                        Random.nextLong(minMs, maxMs + 1L)
                    } else {
                        minMs
                    }

                    val baseDuration = (minMs * 0.35).toLong().coerceIn(14L, 38L)
                    val durationVariance = if (maxMs > minMs) Random.nextLong(-2L, 5L) else 0L
                    val strokeMs = (baseDuration + durationVariance)
                        .coerceIn(12L, (randomGapMs - 10L).coerceAtLeast(12L))

                    val latestState = TapEngineState.state.value
                    val lockedPkg = latestState.targetAppPackage
                    if (lockedPkg.isNotBlank() &&
                        currentForegroundPackage.isNotEmpty() &&
                        currentForegroundPackage != lockedPkg
                    ) {
                        val stopNotice = if (currentForegroundPackage == "com.android.systemui") {
                            "Stopped — notification or system popup opened."
                        } else {
                            "Stopped — left ${latestState.targetAppDisplayName}."
                        }
                        TapEngineState.setLastStopNotice(stopNotice)
                        TapEngineState.setSessionPhase(SessionPhase.IDLE, remainingSeconds = 0L)
                        break
                    }

                    dispatchSingleTap(
                        x = nextSpot.x.toFloat(),
                        y = nextSpot.y.toFloat(),
                        durationMs = strokeMs,
                    )
                    val dispatchedAt = SystemClock.elapsedRealtime()
                    lastSpotId = nextSpot.id
                    // Wait for this spot's gesture and randomized gap before moving to the next spot.
                    val minimumNextGapMs = if (activeSpots.size > 1) {
                        maxOf(randomGapMs, strokeMs + MIN_DISPATCH_GAP_MS)
                    } else {
                        randomGapMs
                    }
                    nextFireAtMs = dispatchedAt + minimumNextGapMs
                    TapEngineState.recordSpotTapDispatched(nextSpot.id, randomGapMs)
                }

                countdownJob?.cancel()

                // Decide whether to stop or enter the rest phase.
                val afterRunCfg = TapEngineState.state.value
                if (!isActive || afterRunCfg.sessionPhase == SessionPhase.IDLE) {
                    break
                }

                if (!afterRunCfg.timerEnabled || afterRunCfg.restDurationMinutes <= 0) {
                    TapEngineState.setSessionPhase(SessionPhase.IDLE, remainingSeconds = 0L)
                    break
                }

                // Enter RESTING phase before resuming next cycle.
                val restSeconds = afterRunCfg.restDurationMinutes * 60L
                val restEndsAtMs = SystemClock.elapsedRealtime() + restSeconds * 1000L
                TapEngineState.setSessionPhase(
                    phase = SessionPhase.RESTING,
                    remainingSeconds = restSeconds,
                    incrementCycle = true,
                )

                while (isActive && TapEngineState.state.value.isResting) {
                    val leftSec = ((restEndsAtMs - SystemClock.elapsedRealtime()) + 999L) / 1000L
                    TapEngineState.setRemainingSeconds(leftSec.coerceAtLeast(0L))
                    if (leftSec <= 0L) break
                    delay(500L)
                }

                if (!isActive || !TapEngineState.state.value.isResting) {
                    break
                }
            }
        }
    }

    fun stopSession(notice: String? = null) {
        sessionJob?.cancel()
        sessionJob = null
        if (notice != null) {
            TapEngineState.setLastStopNotice(notice)
        }
        if (TapEngineState.state.value.isSessionActive) {
            TapEngineState.setSessionPhase(SessionPhase.IDLE, remainingSeconds = 0L)
        }
    }

    private fun selectNextSequentialSpot(activeSpots: List<TapSpot>, lastSpotId: Int?): TapSpot {
        if (lastSpotId == null) return activeSpots.first()
        val lastIdx = activeSpots.indexOfFirst { it.id == lastSpotId }
        if (lastIdx >= 0) {
            return activeSpots[(lastIdx + 1) % activeSpots.size]
        }
        return activeSpots.firstOrNull { it.id > lastSpotId } ?: activeSpots.first()
    }

    private fun dispatchSingleTap(x: Float, y: Float, durationMs: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        val path = Path().apply {
            moveTo(safeX, safeY)
            lineTo(safeX + 0.5f, safeY + 0.5f)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()
        dispatchGesture(gesture, null, null)
    }

    companion object {
        // Ensures back-to-back multi-spot gestures don't cancel each other on Android's input dispatcher.
        private const val MIN_DISPATCH_GAP_MS = 28L

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        private var instance: AutoTapAccessibilityService? = null

        enum class StartResult {
            STARTED,
            NOT_CONNECTED,
            NO_SPOTS,
            WRONG_APP,
        }

        fun startTapping(): StartResult {
            val service = instance ?: return StartResult.NOT_CONNECTED
            val runtime = TapEngineState.state.value
            if (runtime.enabledSpots.isEmpty()) return StartResult.NO_SPOTS

            val targetPkg = runtime.targetAppPackage
            val fgPkg = service.currentForegroundPackage
            if (targetPkg.isNotBlank() && fgPkg.isNotEmpty() && fgPkg != targetPkg) {
                return StartResult.WRONG_APP
            }

            service.startSession()
            return StartResult.STARTED
        }

        fun stopTapping() {
            instance?.stopSession()
            if (instance == null && TapEngineState.state.value.isSessionActive) {
                TapEngineState.setSessionPhase(SessionPhase.IDLE, remainingSeconds = 0L)
            }
        }
    }
}
