package com.intramap.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.intramap.sensors.HeadingMath
import com.intramap.sensors.ImuRecorder
import java.io.File
import kotlin.math.abs

/**
 * Step tracking with route-relative heading calibration.
 *
 * Calibration: the user states where the next route direction is relative to the way they
 * are physically facing (ahead, right, behind, left). The app then knows the map heading of
 * the phone, instead of assuming that "forward" means map-up.
 *
 * While walking, the heading is gently trimmed towards the route direction when the user
 * is walking roughly along it (map matching), which removes slow gyroscope drift. If the
 * user walks the opposite way the trim is not applied and a warning is shown.
 *
 * When [headingState] is given, the calibrated heading is shared with camera guidance.
 * When [sensorLogFile] returns a file, raw sensor rows for that tracking run are written to it.
 */
@Composable
fun NavigationMotionControls(
    enabled: Boolean,
    onStep: (Double, Double) -> Unit,
    onRunningChanged: (Boolean) -> Unit,
    routeBearingDeg: () -> Double? = { null },
    headingState: HeadingState? = null,
    sensorLogFile: () -> File? = { null }
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnStep by rememberUpdatedState(onStep)
    val currentOnRunning by rememberUpdatedState(onRunningChanged)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentBearing by rememberUpdatedState(routeBearingDeg)
    val currentSensorFile by rememberUpdatedState(sensorLogFile)

    var running by remember { mutableStateOf(false) }
    var calibrated by remember { mutableStateOf(false) }
    var azimuth by remember { mutableFloatStateOf(0f) }
    var offset by remember { mutableFloatStateOf(0f) }
    var headingAtNs by remember { mutableLongStateOf(-1L) }
    var acceptAfterNs by remember { mutableLongStateOf(Long.MAX_VALUE) }
    var lastStepNs by remember { mutableLongStateOf(-1L) }
    var awayCount by remember { mutableIntStateOf(0) }
    var needsFigureEight by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Start tracking to begin.") }

    val recorder = remember(context) {
        ImuRecorder(
            context.applicationContext,
            onAccel = { _, _, _, _ -> },
            onAzimuth = { value ->
                azimuth = value
                headingAtNs = SystemClock.elapsedRealtimeNanos()
                headingState?.azimuthDeg = value
                headingState?.touch()
            },
            onStep = { timestamp ->
                val now = SystemClock.elapsedRealtimeNanos()
                if (
                    currentEnabled && running && calibrated &&
                    timestamp >= acceptAfterNs && timestamp > lastStepNs &&
                    now - timestamp in 0L..2_000_000_000L &&
                    headingAtNs >= 0 && now - headingAtNs in 0L..2_000_000_000L
                ) {
                    lastStepNs = timestamp
                    var heading = HeadingMath.normalize(azimuth.toDouble() + offset)
                    val route = currentBearing()
                    if (route != null) {
                        val d = HeadingMath.diff(heading, route)
                        when {
                            abs(d) <= 30.0 -> {
                                val trim = (-0.12 * d).coerceIn(-2.0, 2.0)
                                offset += trim.toFloat()
                                headingState?.offsetDeg = offset
                                heading = HeadingMath.normalize(heading + trim)
                                awayCount = 0
                            }
                            abs(d) >= 135.0 -> awayCount++
                            else -> awayCount = 0
                        }
                    }
                    currentOnStep(0.70, heading)
                }
            },
            onAccuracy = { accuracy ->
                needsFigureEight = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
            }
        )
    }

    fun stop(message: String) {
        running = false
        calibrated = false
        headingState?.calibrated = false
        headingAtNs = -1L
        acceptAfterNs = Long.MAX_VALUE
        lastStepNs = -1L
        awayCount = 0
        recorder.stop()
        currentOnRunning(false)
        status = message
    }

    fun start() {
        if (!currentEnabled || !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            status = "Start navigation while this screen is active."
            return
        }

        calibrated = false
        headingState?.calibrated = false
        headingAtNs = -1L
        acceptAfterNs = Long.MAX_VALUE
        lastStepNs = -1L
        awayCount = 0
        recorder.autoOrientation = true
        running = recorder.start(currentSensorFile())
        currentOnRunning(running)
        status = if (running) "Hold the phone in front of you as you walk."
        else recorder.lastError ?: "Sensors unavailable."
    }

    /**
     * @param relative where the next route direction is, relative to the way the user is
     * facing: 0 ahead, -90 on the right, 180 behind, +90 on the left.
     */
    fun calibrate(relative: Double) {
        val route = currentBearing()
        if (route == null) {
            status = "Route direction unavailable. Stand at the route start and try again."
            return
        }
        val facing = HeadingMath.normalize(route + relative)
        offset = (facing - azimuth).toFloat()
        headingState?.offsetDeg = offset
        headingState?.calibrated = true
        acceptAfterNs = SystemClock.elapsedRealtimeNanos()
        lastStepNs = -1L
        awayCount = 0
        calibrated = true
        status = "Tracking active."
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        status = if (granted) "Permission granted. Tap Start."
        else "Permission denied. Tap Start to use the accelerometer fallback."
    }
    var permissionAsked by remember { mutableStateOf(false) }

    DisposableEffect(recorder, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                stop("Tracking paused.")
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            recorder.stop()
            headingState?.calibrated = false
            currentOnRunning(false)
        }
    }

    LaunchedEffect(enabled) {
        if (!enabled && running) stop("Tracking stopped.")
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    if (running) {
                        stop("Tracking stopped.")
                    } else {
                        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                            recorder.hasSystemStepDetector && context.checkSelfPermission(
                                Manifest.permission.ACTIVITY_RECOGNITION
                            ) != PackageManager.PERMISSION_GRANTED

                        if (needsPermission && !permissionAsked) {
                            permissionAsked = true
                            permission.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                        } else {
                            start()
                        }
                    }
                }
            ) {
                Text(if (running) "Stop" else "Start")
            }

            Text(
                if (running && calibrated) "Tracking active"
                else if (running) "Set direction"
                else status,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        if (running && !calibrated) {
            Text("Stand still and face the way you will walk. Where is the next point on the route?")
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                listOf(
                    "Ahead of me" to 0.0,
                    "On my right" to -90.0,
                    "Behind me" to 180.0,
                    "On my left" to 90.0
                ).forEach { (label, relative) ->
                    AssistChip(onClick = { calibrate(relative) }, label = { Text(label) })
                }
            }
        }

        if (running && calibrated) {
            if (awayCount >= 3) {
                Text(
                    "You seem to be walking away from the route. Turn around, or face the route and tap Re-align.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            OutlinedButton(onClick = { calibrate(0.0) }) { Text("Re-align: I am facing the route") }
        }

        if (running && needsFigureEight) {
            Text(
                "Compass accuracy is low. Move the phone in a figure-8 motion, then re-align.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
