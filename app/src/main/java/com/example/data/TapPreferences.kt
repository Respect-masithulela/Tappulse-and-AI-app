package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.tapPulseDataStore: DataStore<Preferences> by preferencesDataStore(name = "tappulse_prefs")

data class SavedTapConfig(
    val spots: List<TapSpot>,
    val bubbleX: Int,
    val bubbleY: Int,
    val showTargetWhileTapping: Boolean,
    val timerEnabled: Boolean,
    val runDurationMinutes: Int,
    val restDurationMinutes: Int,
    val targetAppPackage: String,
    val targetAppLabel: String,
    val notificationsOnboardingHandled: Boolean,
)

class TapPreferences(private val context: Context) {
    private val keySpotsJson = stringPreferencesKey("spots_json")
    private val keyBubbleX = intPreferencesKey("bubble_x")
    private val keyBubbleY = intPreferencesKey("bubble_y")
    private val keyShowTarget = booleanPreferencesKey("show_target_while_tapping")
    private val keyTimerEnabled = booleanPreferencesKey("timer_enabled")
    private val keyRunMinutes = intPreferencesKey("run_duration_minutes")
    private val keyRestMinutes = intPreferencesKey("rest_duration_minutes")
    private val keyTargetAppPackage = stringPreferencesKey("target_app_package")
    private val keyTargetAppLabel = stringPreferencesKey("target_app_label")
    private val keyNotifOnboardingHandled = booleanPreferencesKey("notifications_onboarding_handled")

    // Legacy single-spot migration keys
    private val keyMinTps = intPreferencesKey("min_tps")
    private val keyMaxTps = intPreferencesKey("max_tps")
    private val keyTargetX = intPreferencesKey("target_x")
    private val keyTargetY = intPreferencesKey("target_y")

    val configFlow: Flow<SavedTapConfig> = context.tapPulseDataStore.data.map { prefs ->
        val bounds = ScreenBoundsProvider.getScreenBounds(context)
        val defaultBubbleX = (bounds.widthPx * 0.78f).toInt()
        val defaultBubbleY = (bounds.heightPx * 0.34f).toInt()

        val rawSpots = prefs[keySpotsJson]
        val parsedSpots = rawSpots?.let { decodeSpots(it, bounds) }.orEmpty()
        val spots = if (parsedSpots.isNotEmpty()) {
            parsedSpots
        } else {
            val legacyMin = (prefs[keyMinTps] ?: TapEngineState.DEFAULT_MIN_TPS)
                .coerceIn(TapEngineState.MIN_TPS, TapEngineState.MAX_TPS)
            val legacyMax = (prefs[keyMaxTps] ?: TapEngineState.DEFAULT_MAX_TPS)
                .coerceIn(legacyMin, TapEngineState.MAX_TPS)
            val legacyX = (prefs[keyTargetX] ?: (bounds.widthPx / 2)).coerceIn(0, bounds.widthPx)
            val legacyY = (prefs[keyTargetY] ?: (bounds.heightPx * 0.62f).toInt()).coerceIn(0, bounds.heightPx)
            listOf(
                TapSpot(
                    id = 1,
                    label = "Spot 1",
                    x = legacyX,
                    y = legacyY,
                    minTps = legacyMin,
                    maxTps = legacyMax,
                    enabled = true,
                    colorHex = TapSpot.colorForIndex(0),
                ),
            )
        }

        SavedTapConfig(
            spots = spots,
            bubbleX = prefs[keyBubbleX] ?: defaultBubbleX,
            bubbleY = prefs[keyBubbleY] ?: defaultBubbleY,
            showTargetWhileTapping = prefs[keyShowTarget] ?: true,
            timerEnabled = prefs[keyTimerEnabled] ?: false,
            runDurationMinutes = (prefs[keyRunMinutes] ?: 30).coerceIn(1, TapEngineState.MAX_RUN_MINUTES),
            restDurationMinutes = (prefs[keyRestMinutes] ?: 0).coerceIn(0, TapEngineState.MAX_REST_MINUTES),
            targetAppPackage = prefs[keyTargetAppPackage].orEmpty(),
            targetAppLabel = prefs[keyTargetAppLabel].orEmpty(),
            notificationsOnboardingHandled = prefs[keyNotifOnboardingHandled] ?: false,
        )
    }

    suspend fun loadInitial(): SavedTapConfig = configFlow.first()

    suspend fun saveSpots(spots: List<TapSpot>) {
        val json = encodeSpots(spots)
        context.tapPulseDataStore.edit { it[keySpotsJson] = json }
    }

    suspend fun saveBubblePosition(x: Int, y: Int) {
        context.tapPulseDataStore.edit {
            it[keyBubbleX] = x
            it[keyBubbleY] = y
        }
    }

    suspend fun saveShowTarget(show: Boolean) {
        context.tapPulseDataStore.edit { it[keyShowTarget] = show }
    }

    suspend fun saveTimer(enabled: Boolean, runMinutes: Int, restMinutes: Int) {
        context.tapPulseDataStore.edit {
            it[keyTimerEnabled] = enabled
            it[keyRunMinutes] = runMinutes.coerceIn(1, TapEngineState.MAX_RUN_MINUTES)
            it[keyRestMinutes] = restMinutes.coerceIn(0, TapEngineState.MAX_REST_MINUTES)
        }
    }

    suspend fun saveTargetApp(packageName: String, label: String) {
        context.tapPulseDataStore.edit {
            it[keyTargetAppPackage] = packageName.trim()
            it[keyTargetAppLabel] = label.trim()
        }
    }

    suspend fun saveNotificationsOnboardingHandled(handled: Boolean) {
        context.tapPulseDataStore.edit {
            it[keyNotifOnboardingHandled] = handled
        }
    }

    private fun encodeSpots(spots: List<TapSpot>): String {
        val array = JSONArray()
        spots.forEach { spot ->
            val obj = JSONObject()
                .put("id", spot.id)
                .put("label", spot.label)
                .put("x", spot.x)
                .put("y", spot.y)
                .put("minTps", spot.minTps)
                .put("maxTps", spot.maxTps)
                .put("enabled", spot.enabled)
                .put("colorHex", spot.colorHex)
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeSpots(json: String, bounds: ScreenBounds): List<TapSpot> = runCatching {
        val array = JSONArray(json)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optInt("id", i + 1)
                val minTps = obj.optInt("minTps", TapEngineState.DEFAULT_MIN_TPS)
                    .coerceIn(TapEngineState.MIN_TPS, TapEngineState.MAX_TPS)
                val maxTps = obj.optInt("maxTps", TapEngineState.DEFAULT_MAX_TPS)
                    .coerceIn(minTps, TapEngineState.MAX_TPS)
                add(
                    TapSpot(
                        id = id,
                        label = obj.optString("label", "Spot ${i + 1}"),
                        x = obj.optInt("x", bounds.widthPx / 2).coerceIn(0, bounds.widthPx),
                        y = obj.optInt("y", (bounds.heightPx * 0.55f).toInt()).coerceIn(0, bounds.heightPx),
                        minTps = minTps,
                        maxTps = maxTps,
                        enabled = obj.optBoolean("enabled", true),
                        colorHex = obj.optString("colorHex", TapSpot.colorForIndex(i)),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}
