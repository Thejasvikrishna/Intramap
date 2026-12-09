package com.intramap.ui.navigation

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.intramap.sensors.HeadingMath

/** Shared phone heading in the map frame, written by step tracking and read by camera guidance. */
class HeadingState {
    var azimuthDeg by mutableFloatStateOf(0f)
    var offsetDeg by mutableFloatStateOf(0f)
    var calibrated by mutableStateOf(false)
    var updatedAtMs by mutableLongStateOf(0L)

    /** Direction the phone points, in map degrees (0 = map up, 90 = +x), or null when not calibrated. */
    fun mapHeadingDeg(): Double? =
        if (calibrated && updatedAtMs > 0L) HeadingMath.normalize(azimuthDeg.toDouble() + offsetDeg) else null

    fun touch() { updatedAtMs = SystemClock.elapsedRealtime() }
}
