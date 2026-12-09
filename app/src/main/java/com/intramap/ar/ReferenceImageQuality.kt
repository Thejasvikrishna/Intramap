package com.intramap.ar

import android.content.Context
import android.graphics.Bitmap
import com.google.ar.core.AugmentedImageDatabase
import com.google.ar.core.Session
import com.google.ar.core.exceptions.ImageInsufficientQualityException

object ReferenceImageQuality {
    /**
     * Returns a problem description when ARCore cannot track the photo, or null when it is
     * acceptable or when ARCore is unavailable on this device so the check could not run.
     */
    fun check(context: Context, image: Bitmap, widthM: Float): String? {
        val session = try {
            Session(context.applicationContext)
        } catch (_: Exception) {
            return null
        }
        return try {
            val copy = image.copy(Bitmap.Config.ARGB_8888, false) ?: image
            AugmentedImageDatabase(session).addImage("quality-check", copy, widthM)
            null
        } catch (_: ImageInsufficientQualityException) {
            "This photo has too few distinct details for AR to recognise. Use a sign or poster with text and graphics, photographed straight on in good light."
        } catch (_: Exception) {
            null
        } finally {
            try { session.close() } catch (_: Exception) {}
        }
    }
}
