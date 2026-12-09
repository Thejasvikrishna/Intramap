package com.intramap.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.intramap.sensors.HeadingMath
import kotlin.math.abs

/**
 * Camera view with a direction arrow, in the spirit of live-view walking guidance.
 * The arrow points where the next route point is relative to where the phone is pointing.
 * It is not world-anchored AR: it uses the phone's heading and the estimated map position.
 */
@Composable
fun CameraGuidanceOverlay(
    headingState: HeadingState,
    routeBearingDeg: () -> Double?,
    distanceM: () -> Double?,
    instruction: String,
    trackingRunning: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    DisposableEffect(Unit) { onDispose { provider?.unbindAll() } }

    val bearing = routeBearingDeg()
    val heading = headingState.mapHeadingDeg()
    val relative = if (bearing != null && heading != null) HeadingMath.diff(bearing, heading) else null
    val distance = distanceM()
    val arrowColor = MaterialTheme.colorScheme.primary

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            val cameraProvider = future.get()
                            provider = cameraProvider
                            val preview = Preview.Builder().build().also { it.setSurfaceProvider(surfaceProvider) }
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Surface(
            color = Color(0xCC000000), contentColor = Color.White, shape = MaterialTheme.shapes.medium,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp).fillMaxWidth()
        ) {
            Text(
                if (granted) instruction else "Camera permission is needed for camera guidance.",
                Modifier.padding(14.dp), style = MaterialTheme.typography.titleMedium, maxLines = 4
            )
        }

        if (relative != null) {
            Canvas(Modifier.align(Alignment.Center).size(220.dp)) {
                val r = size.minDimension / 2f
                val c = Offset(size.width / 2f, size.height / 2f)
                val arrow = Path().apply {
                    moveTo(c.x, c.y - r)
                    lineTo(c.x + r * 0.62f, c.y + r * 0.72f)
                    lineTo(c.x, c.y + r * 0.30f)
                    lineTo(c.x - r * 0.62f, c.y + r * 0.72f)
                    close()
                }
                rotate(relative.toFloat(), pivot = c) {
                    drawPath(arrow, arrowColor)
                    drawPath(arrow, Color.White, style = Stroke(width = 6.dp.toPx()))
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(color = Color(0xCC000000), contentColor = Color.White, shape = MaterialTheme.shapes.medium) {
                Text(
                    when {
                        !trackingRunning || heading == null ->
                            "Start tracking and set your direction first, then return here."
                        relative == null -> "Route direction unavailable. Confirm your location."
                        abs(relative) > 135 -> "Turn around"
                        relative > 45 -> "Turn right"
                        relative < -45 -> "Turn left"
                        else -> "Keep going straight"
                    } + (distance?.let { " \u00b7 %.0f m to the next point".format(it) } ?: ""),
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
                )
            }
            Button(onClick = onClose) { Text("Close camera view") }
        }
    }
}
