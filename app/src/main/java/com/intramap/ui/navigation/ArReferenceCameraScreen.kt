package com.intramap.ui.navigation

import android.Manifest
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLSurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.intramap.ar.ArAvailability
import com.intramap.ar.ArAvailabilityChecker
import com.intramap.ar.ArCameraRenderer
import com.intramap.ar.ArReferenceSession
import com.intramap.ar.ArSessionState
import com.intramap.ar.ReferenceBitmap
import com.intramap.data.model.Building
import com.intramap.data.supabase.ReferenceRegistrationSource
import com.intramap.data.supabase.SupabaseClientFactory
import com.intramap.domain.localization.PlanarPose
import com.intramap.domain.localization.ReferenceAlignmentResult
import com.intramap.domain.localization.RegisteredReferencePose
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ArReferenceCameraScreen(
    building: Building,
    versionId: String,
    registrations: List<RegisteredReferencePose>,
    onAcceptedPose: (floorId: String, pose: PlanarPose) -> Unit
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val activity = context as? Activity
    var permission by remember { mutableStateOf(ArAvailabilityChecker.hasCameraPermission(context)) }
    var availability by remember { mutableStateOf<ArAvailability?>(null) }
    var session by remember { mutableStateOf<ArReferenceSession?>(null) }
    var images by remember { mutableStateOf<Map<String, ReferenceBitmap>?>(null) }
    var status by remember {
        mutableStateOf("Loading reference images…")
    }
    val state = session?.state?.collectAsState()?.value
        ?: com.intramap.ar.ArSessionEvent(com.intramap.ar.ArSessionState.IDLE, "AR not started.")

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permission = granted
        status = if (granted) "Camera permission granted. Start AR positioning." else "Camera permission is required."
    }

    LaunchedEffect(activity, permission) {
        if (activity != null) availability = ArAvailabilityChecker.check(activity)
    }

    LaunchedEffect(versionId, registrations) {
        val client = SupabaseClientFactory.client
        if (client == null) {
            images = emptyMap()
            status = "Supabase is not configured."
            return@LaunchedEffect
        }
        try {
            val assets = withContext(Dispatchers.IO) { ReferenceRegistrationSource(client).imageAssets(versionId) }
            val wanted = registrations.map { it.referenceKey }.toSet()
            val decoded = withContext(Dispatchers.Default) {
                assets.filter { it.referenceKey in wanted }.mapNotNull { asset ->
                    BitmapFactory.decodeByteArray(asset.bytes, 0, asset.bytes.size)?.let { bitmap ->
                        val argb = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
                        asset.referenceKey to ReferenceBitmap(argb, asset.widthM.toFloat())
                    }
                }.toMap()
            }
            images = decoded
            status = if (decoded.isEmpty()) "No reference images could be loaded."
            else "${decoded.size} reference image(s) ready. Start AR positioning."
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            images = emptyMap()
            status = "Could not download the reference images. Check your connection."
        }
    }

    DisposableEffect(owner, session) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> session?.pause()
                Lifecycle.Event.ON_RESUME ->
                    if (session?.state?.value?.state == ArSessionState.PAUSED) session?.resume()
                else -> {}
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            session?.close()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Reference positioning", style = MaterialTheme.typography.titleLarge)
            Text(status)
            Text("State: ${state.state}")

            val currentAvailability = availability
            when (currentAvailability) {
                ArAvailability.Supported -> {
                    if (!permission) {
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Grant camera permission")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = images?.isNotEmpty() == true && (session == null || state.state in listOf(
                                    ArSessionState.IDLE,
                                    ArSessionState.FAILED,
                                    ArSessionState.CLOSED
                                )),
                                onClick = {
                                    val created = ArReferenceSession(
                                        context,
                                        building.buildingId,
                                        versionId,
                                        registrations,
                                        images.orEmpty()
                                    ) { result ->
                                        if (result is ReferenceAlignmentResult.Accepted) {
                                            onAcceptedPose(
                                                result.candidate.floorId,
                                                result.candidate.cameraMapPose
                                            )
                                        }
                                    }
                                    session = created
                                    status = if (created.start()) {
                                        "AR started. Point the camera at a registered sign."
                                    } else {
                                        created.state.value.message
                                    }
                                }
                            ) { Text("Start AR positioning") }

                            if (session != null) {
                                OutlinedButton(onClick = {
                                    session?.close()
                                    session = null
                                    status = "AR closed."
                                }) { Text("Stop") }
                            }
                        }
                    }
                }

                is ArAvailability.InstallNeeded, is ArAvailability.UpdateNeeded ->
                    Text("Install or update Google Play Services for AR, then reopen this screen.")

                ArAvailability.Unsupported -> Text("This device does not support ARCore.")
                is ArAvailability.Error -> Text(currentAvailability.message, color = MaterialTheme.colorScheme.error)
                null -> Text("Checking AR availability…")
            }
        }

        val activeSession = session
        if (activeSession != null && state.state == ArSessionState.RUNNING) {
            key(activeSession) {
                AndroidView(
                    factory = { preview ->
                        GLSurfaceView(preview).apply {
                            setEGLContextClientVersion(2)
                            preserveEGLContextOnPause = true
                            val renderer = ArCameraRenderer(
                                sessionProvider = { activeSession.activeSession() },
                                displayRotation = {
                                    activity?.windowManager?.defaultDisplay?.rotation ?: 0
                                },
                                onFrame = { frame -> activeSession.onFrameReady(frame) }
                            )
                            setRenderer(renderer)
                            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                            tag = renderer
                        }
                    },
                    onRelease = { view ->
                        (view.tag as? ArCameraRenderer)?.release()
                        activeSession.pause()
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            Box(Modifier.fillMaxSize())
        }
    }
}
