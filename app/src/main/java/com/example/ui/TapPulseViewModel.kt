package com.example.ui

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TapEngineState
import com.example.data.TapRuntimeState
import com.example.service.AutoTapAccessibilityService
import com.example.util.InstalledAppInfo
import com.example.util.InstalledAppsLoader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TestRipple(
    val id: Long,
    val xFraction: Float,
    val yFraction: Float,
    val createdAtMs: Long,
)

data class TestPadState(
    val tapCount: Int = 0,
    val measuredTps: Double = 0.0,
    val lastGapMs: Long? = null,
    val recentGapsMs: List<Long> = emptyList(),
    val ripples: List<TestRipple> = emptyList(),
)

class TapPulseViewModel(application: Application) : AndroidViewModel(application) {

    val engineState: StateFlow<TapRuntimeState> = TapEngineState.state

    private val _testPadState = MutableStateFlow(TestPadState())
    val testPadState: StateFlow<TestPadState> = _testPadState.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    private val tapTimestamps = ArrayDeque<Long>()
    private var nextRippleId = 1L

    init {
        TapEngineState.init(application)
        refreshPermissions()
    }

    fun refreshPermissions() {
        val ctx = getApplication<Application>()
        TapEngineState.refreshScreenBounds(ctx)

        val overlayGranted = Settings.canDrawOverlays(ctx)
        val accessibilityGranted = AutoTapAccessibilityService.isConnected.value ||
            TapEngineState.isAccessibilityServiceEnabledInSettings(ctx)
        val notificationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        TapEngineState.setPermissions(
            overlayGranted = overlayGranted,
            accessibilityGranted = accessibilityGranted,
            notificationGranted = notificationGranted,
        )
    }

    fun addSpot() = TapEngineState.addSpot()

    fun removeSpot(spotId: Int) = TapEngineState.removeSpot(spotId)

    fun selectSpot(spotId: Int) = TapEngineState.selectSpot(spotId)

    fun setSpotEnabled(spotId: Int, enabled: Boolean) = TapEngineState.setSpotEnabled(spotId, enabled)

    fun setSpotTpsRange(spotId: Int, minTps: Int, maxTps: Int) =
        TapEngineState.setSpotTpsRange(spotId, minTps, maxTps)

    fun setSpotMinTps(spotId: Int, minTps: Int) = TapEngineState.setSpotMinTps(spotId, minTps)

    fun setSpotMaxTps(spotId: Int, maxTps: Int) = TapEngineState.setSpotMaxTps(spotId, maxTps)

    fun setSpotPosition(spotId: Int, x: Int, y: Int, persist: Boolean = true) =
        TapEngineState.setSpotPosition(spotId, x, y, persist)

    fun persistSpots() = TapEngineState.persistSpots()

    fun setShowTargetWhileTapping(show: Boolean) = TapEngineState.setShowTargetWhileTapping(show)

    fun setTimerEnabled(enabled: Boolean) = TapEngineState.setTimerEnabled(enabled)

    fun setRunDurationMinutes(minutes: Int) = TapEngineState.setRunDurationMinutes(minutes)

    fun setRestDurationMinutes(minutes: Int) = TapEngineState.setRestDurationMinutes(minutes)

    fun loadInstalledApps() {
        if (_isLoadingApps.value) return
        _isLoadingApps.value = true
        viewModelScope.launch {
            val loaded = runCatching {
                InstalledAppsLoader.loadLaunchableApps(getApplication())
            }.getOrDefault(emptyList())
            _installedApps.value = loaded
            _isLoadingApps.value = false
        }
    }

    fun setTargetApp(app: InstalledAppInfo) = TapEngineState.setTargetApp(app.packageName, app.label)

    fun clearTargetApp() = TapEngineState.clearTargetApp()

    fun dismissStopNotice() = TapEngineState.setLastStopNotice(null)

    fun markNotificationsOnboardingHandled() = TapEngineState.markNotificationsOnboardingHandled()

    fun registerTestPadTap(xFraction: Float, yFraction: Float) {
        val now = SystemClock.elapsedRealtime()
        val gap = if (tapTimestamps.isNotEmpty()) now - tapTimestamps.last() else null
        tapTimestamps.addLast(now)
        while (tapTimestamps.size > 20 || (tapTimestamps.isNotEmpty() && now - tapTimestamps.first() > 2500L)) {
            tapTimestamps.removeFirst()
        }

        val measuredTps = if (tapTimestamps.size >= 2) {
            val spanMs = (tapTimestamps.last() - tapTimestamps.first()).coerceAtLeast(1L)
            ((tapTimestamps.size - 1) * 1000.0) / spanMs.toDouble()
        } else {
            0.0
        }

        val ripple = TestRipple(
            id = nextRippleId++,
            xFraction = xFraction.coerceIn(0f, 1f),
            yFraction = yFraction.coerceIn(0f, 1f),
            createdAtMs = now,
        )

        _testPadState.update { current ->
            val updatedGaps = if (gap != null) (current.recentGapsMs + gap).takeLast(5) else current.recentGapsMs
            current.copy(
                tapCount = current.tapCount + 1,
                measuredTps = measuredTps,
                lastGapMs = gap,
                recentGapsMs = updatedGaps,
                ripples = (current.ripples + ripple).takeLast(12),
            )
        }
    }

    fun resetTestPad() {
        tapTimestamps.clear()
        _testPadState.value = TestPadState()
    }
}
