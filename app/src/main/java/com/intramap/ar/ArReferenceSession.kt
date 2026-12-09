package com.intramap.ar

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.google.ar.core.AugmentedImageDatabase
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.ImageInsufficientQualityException
import com.google.ar.core.exceptions.SessionPausedException
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableSdkTooOldException
import com.intramap.data.model.Building
import com.intramap.domain.localization.ReferenceAlignmentResult
import com.intramap.domain.localization.ReferencePoseAligner
import com.intramap.domain.localization.RegisteredReferencePose
import com.intramap.vision.ArCoreReferenceAdapter
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class ArSessionState { IDLE, STARTING, RUNNING, PAUSED, FAILED, CLOSED }

data class ArSessionEvent(
    val state: ArSessionState,
    val message: String,
    val trackingFailure: TrackingFailureReason? = null
)

/** A decoded reference photo and the real-world width of the printed sign, in metres. */
class ReferenceBitmap(val bitmap: Bitmap, val widthM: Float)

class ArReferenceSession(
    context: Context,
    private val buildingId: String,
    private val versionId: String,
    private val registrations: List<RegisteredReferencePose>,
    private val images: Map<String, ReferenceBitmap> = emptyMap(),
    private val onObservation: (ReferenceAlignmentResult) -> Unit
) : AutoCloseable {
    private val appContext = context.applicationContext
    private val closed = AtomicBoolean(false)
    private val lock = Any()
    private var session: Session? = null
    private var aligner: ReferencePoseAligner? = null
    private var adapter: ArCoreReferenceAdapter? = null
    private val _state = MutableStateFlow(ArSessionEvent(ArSessionState.IDLE, "AR not started."))
    val state: StateFlow<ArSessionEvent> = _state
    private val _frames = MutableSharedFlow<Frame>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val frames: SharedFlow<Frame> = _frames

    init {
        require(buildingId.isNotBlank() && versionId.isNotBlank())
        require(registrations.all { it.buildingId == buildingId && it.versionId == versionId })
    }

    fun activeSession(): Session? = synchronized(lock) {
        if (closed.get() || _state.value.state != ArSessionState.RUNNING) null else session
    }

    fun start(): Boolean {
        if (closed.get()) return false
        synchronized(lock) {
            if (_state.value.state == ArSessionState.RUNNING) return true
            _state.value = ArSessionEvent(ArSessionState.STARTING, "Starting AR…")
            try {
                val created = Session(appContext)
                val config = Config(created)
                config.focusMode = Config.FocusMode.AUTO
                config.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE

                // Without an image database ARCore never reports AugmentedImage trackables.
                val database = AugmentedImageDatabase(created)
                var added = 0
                for ((key, reference) in images) {
                    if (registrations.none { it.referenceKey == key }) continue
                    try {
                        database.addImage(key, reference.bitmap, reference.widthM)
                        added++
                    } catch (_: ImageInsufficientQualityException) {
                    } catch (_: IllegalArgumentException) {
                    }
                }
                if (added == 0) {
                    try { created.close() } catch (_: Exception) {}
                    fail("No usable reference images. Register clear signs in the Studio first.")
                    return false
                }
                config.augmentedImageDatabase = database
                created.configure(config)
                created.resume()
                session = created
                val token = "ar-session-${System.nanoTime()}"
                adapter = ArCoreReferenceAdapter(buildingId, versionId, token)
                aligner = ReferencePoseAligner(
                    Building(buildingId, "", "", emptyList(), emptyList(), emptyList()),
                    versionId,
                    token,
                    registrations
                )
                _state.value = ArSessionEvent(
                    ArSessionState.RUNNING,
                    "Point the camera at a registered reference image."
                )
                return true
            } catch (e: UnavailableArcoreNotInstalledException) {
                fail("ARCore is not installed.")
            } catch (e: UnavailableApkTooOldException) {
                fail("ARCore must be updated.")
            } catch (e: UnavailableDeviceNotCompatibleException) {
                fail("This device does not support ARCore.")
            } catch (e: UnavailableSdkTooOldException) {
                fail("The ARCore SDK is too old.")
            } catch (e: CameraNotAvailableException) {
                fail("Camera unavailable. Close other camera apps and retry.")
            } catch (e: Exception) {
                fail(e.message ?: "Could not start AR.")
            }
            return false
        }
    }

    fun pause() {
        synchronized(lock) {
            val current = session ?: return
            try {
                current.pause()
                _state.value = ArSessionEvent(ArSessionState.PAUSED, "AR paused.")
            } catch (_: SessionPausedException) {
                _state.value = ArSessionEvent(ArSessionState.PAUSED, "AR already paused.")
            }
        }
    }

    fun resume() {
        synchronized(lock) {
            val current = session ?: return
            try {
                current.resume()
                _state.value = ArSessionEvent(ArSessionState.RUNNING, "AR resumed.")
            } catch (e: CameraNotAvailableException) {
                fail("Camera unavailable on resume.")
            }
        }
    }

    fun onFrameReady(frame: Frame) {
        if (closed.get()) return
        _frames.tryEmit(frame)

        val currentAligner = aligner ?: return
        val currentAdapter = adapter ?: return
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val now = SystemClock.elapsedRealtime()

        for (image in frame.getUpdatedTrackables(com.google.ar.core.AugmentedImage::class.java)) {
            val reference = registrations.firstOrNull { it.referenceKey == image.name } ?: continue
            val capturedAtElapsedMs = arFrameTimestampToElapsedMs(
                frameTimestampNanos = frame.timestamp,
                nowElapsedNanos = nowNanos,
                nowElapsedMs = now
            ) ?: continue

            val observation = currentAdapter.observation(
                frame = frame,
                image = image,
                reference = reference,
                capturedAtElapsedMs = capturedAtElapsedMs,
                nowElapsedMs = now
            ) ?: continue

            onObservation(currentAligner.observe(observation, now))
        }
    }

    private fun fail(message: String) {
        closeQuietly()
        _state.value = ArSessionEvent(ArSessionState.FAILED, message)
    }

    private fun closeQuietly() {
        synchronized(lock) {
            session?.let { try { it.close() } catch (_: Exception) {} }
            session = null
            aligner = null
            adapter = null
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        closeQuietly()
        _state.value = ArSessionEvent(ArSessionState.CLOSED, "AR closed.")
    }
}
