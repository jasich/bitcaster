package dev.projectx.arcade

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.SurfaceView
import kotlinx.coroutines.*
import kotlin.coroutines.resume
import kotlin.math.abs

/** Look for a short bright or red flash that returns to the previous scene. */
internal class FlashDetector {
    private var previous = -1
    private var baseline = -1
    private var started = 0L
    private var lastHit = -1000L

    fun sample(pixels: IntArray, now: Long): Boolean {
        var sum = 0
        for (color in pixels) {
            val r = color shr 16 and 255
            val g = color shr 8 and 255
            val b = color and 255
            sum += (r * 2 + g * 5 + b) / 8 + (r - maxOf(g, b)).coerceAtLeast(0) / 2
        }
        val level = sum / pixels.size
        val before = previous
        previous = level
        if (before < 0 || now - lastHit < 550) return false
        if (baseline >= 0) {
            if (now - started > 180) baseline = -1
            else if (abs(level - baseline) <= 18) {
                baseline = -1
                lastHit = now
                return true
            }
        } else if (level - before >= 48) {
            baseline = before
            started = now
        }
        return false
    }
}

/** Only sample the game's rendering surface. Keep one tiny readback in flight at a time. */
internal suspend fun watchImpacts(view: SurfaceView, feedback: Feedback) {
    val handler = Handler(Looper.getMainLooper())
    val bitmap = Bitmap.createBitmap(24, 18, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(bitmap.width * bitmap.height)
    val detector = FlashDetector()
    delay(500)
    while (currentCoroutineContext().isActive) {
        val status = withContext(Dispatchers.Default) {
            suspendCancellableCoroutine { continuation ->
                try {
                    PixelCopy.request(view, bitmap, { continuation.resume(it) }, handler)
                } catch (_: IllegalArgumentException) {
                    continuation.resume(PixelCopy.ERROR_SOURCE_INVALID)
                }
            }
        }
        if (status == PixelCopy.SUCCESS) {
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            if (detector.sample(pixels, SystemClock.elapsedRealtime())) feedback.impact()
        }
        delay(if (status == PixelCopy.SUCCESS) 40L else 250L)
    }
}
