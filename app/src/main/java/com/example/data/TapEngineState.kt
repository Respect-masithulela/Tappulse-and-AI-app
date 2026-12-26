package com.example.data

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.text.TextUtils
import com.example.service.AutoTapAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TapRuntimeState(
    val isBubbleShowing: Boolean = false,
    val sessionPhase: SessionPhase = SessionPhase.IDLE,
    val isPanelOpen: Boolean = false,
    val isPickingTarget: Boolean = false,
    val spots: List<TapSpot> = listOf(
        TapSpot(
            id = 1,
            label = "Spot 1",
            x = 540,
            y = 1200,
            minTps = TapEngineState.DEFAULT_MIN_TPS,
            maxTps = TapEngineState.DEFAULT_MAX_TPS,
            enabled = true,
            colorHex = TapSpot.colorForIndex(0),
        ),
    ),
    val selectedSpotId: Int = 1,
    val bubbleX: Int = 780,
    val bubbleY: Int = 520,
    val screenWidth: Int = 1080,
    val screenHeight: Int = 2400,
    val showTargetWhileTapping: Boolean = true,
    val timerEnabled: Boolean = false,
    val runDurationMinutes: Int = 30,
    val restDurationMinutes: Int = 0,
    val remainingSeconds: Long = 0L,
    val completedCycles: Int = 0,
    val lastDelayUsedMs: Long = 0L,
    val totalTapsDispatched: Long = 0L,
    val hasOverlayPermission: Boolean = false,
    val hasAccessibilityPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val targetAppPackage: String = "",
    val targetAppLabel: String = "",
    val currentForegroundPackage: String = "",
    val lastStopNotice: String? = null,
    val notificationsOnboardingHandled: Boolean = false,
) {
    val hasTargetAppLock: Boolean
        get() = targetAppPackage.isNotBlank()

    val targetAppDisplayName: String
        get() = when {
            !hasTargetAppLock -> "Any app"
            targetAppLabel.isNotBlank() -> targetAppLabel
            else -> targetAppPackage
        }
    val isSessionActive: Boolean
        get() = sessionPhase != SessionPhase.IDLE

    val isTapping: Boolean
        get() = sessionPhase == SessionPhase.TAPPING

    val isResting: Boolean
        get() = sessionPhase == SessionPhase.RESTING

    val enabledSpots: List<TapSpot>
        get() = spots.filter { it.enabled }

    val selectedSpot: TapSpot
        get() = spots.firstOrNull { it.id == selectedSpotId } ?: spots.first()

    val formattedRemaining: String
        get() {
            val total = remainingSeconds.coerceAtLeast(0L)
            val mins = total / 60L
            val secs = total % 60L
            return "%02d:%02d".format(mins, secs)
        }

    val timerSummaryLabel: String
        get() = when {
            !timerEnabled -> "Continuous"
            restDurationMinutes <= 0 -> "Stop after ${runDurationMinutes}m"
            else -> "${runDurationMinutes}m on / ${restDurationMinutes}m rest"
        }

    val allRequiredPermissionsReady: Boolean
        get() = hasOverlayPermission && hasAccessibilityPermission
}

object TapEngineState {
    const val MIN_TPS = 1
    const val MAX_TPS = 25
    const val DEFAULT_MIN_TPS = 3
    const val DEFAULT_MAX_TPS = 5
    const val MAX_RUN_MINUTES = 180
    const val MAX_REST_MINUTES = 60

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var preferences: TapPreferences? = null
    private var initialized = false

    private val _state = MutableStateFlow(TapRuntimeState())
    val state: StateFlow<TapRuntimeState> = _state.asStateFlow()

    fun init(context: Context) {
        val appContext = context.applicationContext
        val bounds = ScreenBoundsProvider.getScreenBounds(appContext)
        _state.update {
            it.copy(
                screenWidth = bounds.widthPx,
                screenHeight = bounds.heightPx,
            )
        }
        if (initialized) {
            refreshScreenBounds(appContext)
            return
        }
        initialized = true
        val prefs = TapPreferences(appContext)
        preferences = prefs
        scope.launch {
            val saved = prefs.loadInitial()
            _state.update { current ->
                val clampedSpots = saved.spots.map { spot ->
                    spot.copy(
                        x = spot.x.coerceIn(0, current.screenWidth),
                        y = spot.y.coerceIn(0, current.screenHeight),
                    )
                }
                current.copy(
                    spots = clampedSpots,
                    selectedSpotId = clampedSpots.first().id,
                    bubbleX = saved.bubbleX.coerceIn(0, current.screenWidth),
                    bubbleY = saved.bubbleY.coerceIn(0, current.screenHeight),
                    showTargetWhileTapping = saved.showTargetWhileTapping,
                    timerEnabled = saved.timerEnabled,
                    runDurationMinutes = saved.runDurationMinutes,
                    restDurationMinutes = saved.restDurationMinutes,
                    targetAppPackage = saved.targetAppPackage,
                    targetAppLabel = saved.targetAppLabel,
                    notificationsOnboardingHandled = saved.notificationsOnboardingHandled,
                )
            }
        }
    }

    fun refreshScreenBounds(context: Context) {
        val bounds = ScreenBoundsProvider.getScreenBounds(context)
        _state.update { current ->
            current.copy(
                screenWidth = bounds.widthPx,
                screenHeight = bounds.heightPx,
                spots = current.spots.map { spot ->
                    spot.copy(
                        x = spot.x.coerceIn(0, bounds.widthPx),
                        y = spot.y.coerceIn(0, bounds.heightPx),
                    )
                },
            )
        }
    }

    fun setPermissions(
        overlayGranted: Boolean,
        accessibilityGranted: Boolean,
        notificationGranted: Boolean,
    ) {
        _state.update {
            it.copy(
                hasOverlayPermission = overlayGranted,
                hasAccessibilityPermission = accessibilityGranted,
                hasNotificationPermission = notificationGranted,
            )
        }
    }

    fun isAccessibilityServiceEnabledInSettings(context: Context): Boolean {
        val expectedComponent = ComponentName(context, AutoTapAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentName = ComponentName.unflattenFromString(splitter.next())
            if (componentName == expectedComponent) {
                return true
            }
        }
        return false
    }

    fun selectSpot(spotId: Int) {
        _state.update { current ->
            if (current.spots.any { it.id == spotId }) {
                current.copy(selectedSpotId = spotId)
            } else {
                current
            }
        }
    }

    fun addSpot() {
        var updatedSpots: List<TapSpot>? = null
        _state.update { current ->
            if (current.spots.size >= TapSpot.MAX_SPOTS) return@update current
            val nextId = (current.spots.maxOfOrNull { it.id } ?: 0) + 1
            val slot = current.spots.size
            // Spread newly added spots cleanly across a 3x5 grid so up to 15 spots don't stack on top of each other.
            val xFractions = listOf(
                0.50f, 0.24f, 0.76f, 0.24f, 0.76f,
                0.50f, 0.24f, 0.76f, 0.50f, 0.24f,
                0.76f, 0.50f, 0.24f, 0.76f, 0.50f,
            )
            val yFractions = listOf(
                0.58f, 0.44f, 0.44f, 0.72f, 0.72f,
                0.44f, 0.58f, 0.58f, 0.72f, 0.30f,
                0.30f, 0.30f, 0.84f, 0.84f, 0.84f,
            )
            val newSpot = TapSpot(
                id = nextId,
                label = "Spot $nextId",
                x = (current.screenWidth * xFractions[slot % xFractions.size]).toInt(),
                y = (current.screenHeight * yFractions[slot % yFractions.size]).toInt(),
                minTps = DEFAULT_MIN_TPS,
                maxTps = DEFAULT_MAX_TPS,
                enabled = true,
                colorHex = TapSpot.colorForIndex(slot),
            )
            val list = current.spots + newSpot
            updatedSpots = list
            current.copy(spots = list, selectedSpotId = newSpot.id)
        }
        updatedSpots?.let { list -> scope.launch { preferences?.saveSpots(list) } }
    }

    fun removeSpot(spotId: Int) {
        var updatedSpots: List<TapSpot>? = null
        _state.update { current ->
            if (current.spots.size <= 1) return@update current
            val filtered = current.spots.filterNot { it.id == spotId }
            if (filtered.isEmpty()) return@update current
            updatedSpots = filtered
            val nextSelected = if (current.selectedSpotId == spotId) filtered.first().id else current.selectedSpotId
            current.copy(spots = filtered, selectedSpotId = nextSelected)
        }
        updatedSpots?.let { list -> scope.launch { preferences?.saveSpots(list) } }
    }

    fun setSpotEnabled(spotId: Int, enabled: Boolean) {
        updateSpot(spotId, persist = true) { it.copy(enabled = enabled) }
    }

    fun setSpotTpsRange(spotId: Int, minTps: Int, maxTps: Int) {
        val safeMin = minTps.coerceIn(MIN_TPS, MAX_TPS)
        val safeMax = maxTps.coerceIn(safeMin, MAX_TPS)
        updateSpot(spotId, persist = true) { it.copy(minTps = safeMin, maxTps = safeMax) }
    }

    fun setSpotMinTps(spotId: Int, minTps: Int) {
        val spot = _state.value.spots.firstOrNull { it.id == spotId } ?: return
        val safeMin = minTps.coerceIn(MIN_TPS, MAX_TPS)
        val safeMax = spot.maxTps.coerceAtLeast(safeMin)
        setSpotTpsRange(spotId, safeMin, safeMax)
    }

    fun setSpotMaxTps(spotId: Int, maxTps: Int) {
        val spot = _state.value.spots.firstOrNull { it.id == spotId } ?: return
        val safeMax = maxTps.coerceIn(MIN_TPS, MAX_TPS)
        val safeMin = spot.minTps.coerceAtMost(safeMax)
        setSpotTpsRange(spotId, safeMin, safeMax)
    }

    fun setSpotPosition(spotId: Int, x: Int, y: Int, persist: Boolean = true) {
        val current = _state.value
        val clampedX = x.coerceIn(0, current.screenWidth.coerceAtLeast(1))
        val clampedY = y.coerceIn(0, current.screenHeight.coerceAtLeast(1))
        updateSpot(spotId, persist = persist) { it.copy(x = clampedX, y = clampedY) }
    }

    fun persistSpots() {
        val snapshot = _state.value.spots
        scope.launch { preferences?.saveSpots(snapshot) }
    }

    private fun updateSpot(spotId: Int, persist: Boolean, transform: (TapSpot) -> TapSpot) {
        var updatedList: List<TapSpot>? = null
        _state.update { current ->
            val newList = current.spots.map { if (it.id == spotId) transform(it) else it }
            updatedList = newList
            current.copy(spots = newList)
        }
        if (persist) {
            updatedList?.let { list -> scope.launch { preferences?.saveSpots(list) } }
        }
    }

    fun setBubblePosition(x: Int, y: Int, persist: Boolean = false) {
        _state.update { it.copy(bubbleX = x, bubbleY = y) }
        if (persist) {
            scope.launch { preferences?.saveBubblePosition(x, y) }
        }
    }

    fun setShowTargetWhileTapping(show: Boolean) {
        _state.update { it.copy(showTargetWhileTapping = show) }
        scope.launch { preferences?.saveShowTarget(show) }
    }

    fun setTimerEnabled(enabled: Boolean) {
        val current = _state.value
        _state.update { it.copy(timerEnabled = enabled) }
        scope.launch { preferences?.saveTimer(enabled, current.runDurationMinutes, current.restDurationMinutes) }
    }

    fun setRunDurationMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(1, MAX_RUN_MINUTES)
        val current = _state.value
        _state.update { it.copy(runDurationMinutes = clamped) }
        scope.launch { preferences?.saveTimer(current.timerEnabled, clamped, current.restDurationMinutes) }
    }

    fun setRestDurationMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(0, MAX_REST_MINUTES)
        val current = _state.value
        _state.update { it.copy(restDurationMinutes = clamped) }
        scope.launch { preferences?.saveTimer(current.timerEnabled, current.runDurationMinutes, clamped) }
    }

    fun setTargetApp(packageName: String, label: String) {
        val cleanPkg = packageName.trim()
        val cleanLabel = if (cleanPkg.isEmpty()) "" else label.trim().ifEmpty { cleanPkg }
        _state.update {
            it.copy(
                targetAppPackage = cleanPkg,
                targetAppLabel = cleanLabel,
                lastStopNotice = null,
            )
        }
        scope.launch { preferences?.saveTargetApp(cleanPkg, cleanLabel) }
    }

    fun clearTargetApp() {
        setTargetApp("", "")
    }

    fun setCurrentForegroundPackage(packageName: String) {
        _state.update {
            if (it.currentForegroundPackage == packageName) it else it.copy(currentForegroundPackage = packageName)
        }
    }

    fun setLastStopNotice(notice: String?) {
        _state.update { it.copy(lastStopNotice = notice) }
    }

    fun markNotificationsOnboardingHandled() {
        _state.update { it.copy(notificationsOnboardingHandled = true) }
        scope.launch { preferences?.saveNotificationsOnboardingHandled(true) }
    }

    fun setBubbleShowing(showing: Boolean) {
        _state.update {
            it.copy(
                isBubbleShowing = showing,
                isPanelOpen = if (!showing) false else it.isPanelOpen,
                isPickingTarget = if (!showing) false else it.isPickingTarget,
                sessionPhase = if (!showing) SessionPhase.IDLE else it.sessionPhase,
                remainingSeconds = if (!showing) 0L else it.remainingSeconds,
            )
        }
    }

    fun setPanelOpen(open: Boolean) {
        _state.update {
            it.copy(
                isPanelOpen = open,
                isPickingTarget = if (open) false else it.isPickingTarget,
            )
        }
    }

    fun setPickingTarget(picking: Boolean) {
        _state.update {
            it.copy(
                isPickingTarget = picking,
                isPanelOpen = if (picking) false else it.isPanelOpen,
            )
        }
    }

    fun setSessionPhase(phase: SessionPhase, remainingSeconds: Long = 0L, incrementCycle: Boolean = false) {
        _state.update { current ->
            val startingFresh = phase == SessionPhase.TAPPING && current.sessionPhase == SessionPhase.IDLE
            current.copy(
                sessionPhase = phase,
                isPanelOpen = if (phase != SessionPhase.IDLE) false else current.isPanelOpen,
                isPickingTarget = if (phase != SessionPhase.IDLE) false else current.isPickingTarget,
                remainingSeconds = remainingSeconds,
                lastStopNotice = if (phase == SessionPhase.TAPPING) null else current.lastStopNotice,
                completedCycles = if (startingFresh) 0 else if (incrementCycle) current.completedCycles + 1 else current.completedCycles,
                totalTapsDispatched = if (startingFresh) 0L else current.totalTapsDispatched,
                spots = if (startingFresh) current.spots.map { it.copy(tapCount = 0L) } else current.spots,
            )
        }
    }

    fun setRemainingSeconds(seconds: Long) {
        _state.update {
            if (it.remainingSeconds == seconds) it else it.copy(remainingSeconds = seconds.coerceAtLeast(0L))
        }
    }

    fun recordSpotTapDispatched(spotId: Int, delayUsedMs: Long) {
        _state.update { current ->
            current.copy(
                totalTapsDispatched = current.totalTapsDispatched + 1L,
                lastDelayUsedMs = delayUsedMs,
                spots = current.spots.map { spot ->
                    if (spot.id == spotId) {
                        spot.copy(
                            lastPulseId = spot.lastPulseId + 1L,
                            tapCount = spot.tapCount + 1L,
                        )
                    } else {
                        spot
                    }
                },
            )
        }
    }
}
