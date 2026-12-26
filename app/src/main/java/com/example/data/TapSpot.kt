package com.example.data

enum class SessionPhase {
    IDLE,
    TAPPING,
    RESTING,
}

data class TapSpot(
    val id: Int,
    val label: String,
    val x: Int,
    val y: Int,
    val minTps: Int = 3,
    val maxTps: Int = 5,
    val enabled: Boolean = true,
    val colorHex: String = colorForIndex(id - 1),
    val lastPulseId: Long = 0L,
    val tapCount: Long = 0L,
) {
    /** Shortest delay between taps (corresponds to maxTps). */
    val minIntervalMs: Long
        get() = (1000L / maxTps.coerceAtLeast(1)).coerceAtLeast(40L)

    /** Longest delay between taps (corresponds to minTps). */
    val maxIntervalMs: Long
        get() = (1000L / minTps.coerceAtLeast(1)).coerceAtLeast(minIntervalMs)

    val rateLabel: String
        get() = if (minTps == maxTps) "$minTps" else "$minTps–$maxTps"

    val delayRangeLabel: String
        get() = if (minIntervalMs == maxIntervalMs) "${minIntervalMs} ms" else "$minIntervalMs–$maxIntervalMs ms"

    companion object {
        const val MAX_SPOTS = 15

        private val palette = listOf(
            "#2EE6C5", // Cyan
            "#FFB648", // Amber
            "#7AA2FF", // Blue
            "#FF6BC1", // Magenta
            "#A3E635", // Lime
            "#FB7185", // Coral Rose
            "#38BDF8", // Sky
            "#C084FC", // Violet
            "#FACC15", // Yellow
            "#4ADE80", // Emerald
            "#FB923C", // Orange
            "#2DD4BF", // Teal
            "#F472B6", // Pink
            "#93C5FD", // Light Blue
            "#E2E8F0", // Silver
        )

        fun colorForIndex(index: Int): String = palette[index.mod(palette.size)]
    }
}
