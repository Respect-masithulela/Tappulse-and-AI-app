package com.example.data

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager

data class ScreenBounds(
    val widthPx: Int,
    val heightPx: Int,
)

object ScreenBoundsProvider {
    fun getScreenBounds(context: Context): ScreenBounds {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            ScreenBounds(
                widthPx = bounds.width().coerceAtLeast(1),
                heightPx = bounds.height().coerceAtLeast(1),
            )
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            ScreenBounds(
                widthPx = metrics.widthPixels.coerceAtLeast(1),
                heightPx = metrics.heightPixels.coerceAtLeast(1),
            )
        }
    }
}
