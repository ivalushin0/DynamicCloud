package app.dynamiccloud.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max

/**
 * Bands from the real output mix (audio session 0). Ref-counted: it runs only while some visible
 * composable holds it, so nothing listens when the capsule is collapsed or the screen is off.
 */
class AudioVisualizer(private val context: Context) {
    private val _bands = MutableStateFlow(FloatArray(BANDS))
    val bands: StateFlow<FloatArray> = _bands

    private var visualizer: Visualizer? = null
    private var users = 0
    private val lock = Any()

    /**
     * Off while the capsule is not on screen (screen off, shade, hidden). Compose is paused then and
     * would never release its hold, so the service switches capture off directly.
     */
    var paused = false
        set(value) {
            synchronized(lock) {
                field = value
                visualizer?.let { v -> runCatching { v.enabled = !value } }
            }
        }
    private val smooth = FloatArray(BANDS)
    private val ceiling = FloatArray(BANDS) { MIN_CEILING_DB }

    fun available() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Returns false when the visualizer can't run; the caller falls back to an idle animation. */
    fun acquire(): Boolean = synchronized(lock) {
        if (!available()) return false
        users++
        if (visualizer != null) return true
        runCatching {
            val v = Visualizer(0)
            v.captureSize = Visualizer.getCaptureSizeRange()[0].coerceAtLeast(256)
            v.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer, waveform: ByteArray, rate: Int) = Unit
                override fun onFftDataCapture(v: Visualizer, fft: ByteArray, rate: Int) = onFft(fft)
            }, (Visualizer.getMaxCaptureRate() * 0.9).toInt(), false, true)
            v.enabled = !paused
            visualizer = v
            true
        }.getOrElse {
            users--
            false
        }
    }

    fun release() {
        synchronized(lock) {
            if (users == 0) return
            users--
            if (users > 0) return
            visualizer?.let { runCatching { it.enabled = false; it.release() } }
            visualizer = null
            smooth.fill(0f)
            ceiling.fill(MIN_CEILING_DB)
            _bands.value = FloatArray(BANDS)
        }
    }

    private fun onFft(fft: ByteArray) {
        synchronized(lock) {
            if (visualizer == null || fft.size < 4) return
            // fft = [dc, nyquist, re1, im1, re2, im2, …]; bands are spread logarithmically.
            val bins = fft.size / 2 - 1
            if (bins <= 0) return
            val out = FloatArray(BANDS)
            var start = 1
            for (b in 0 until BANDS) {
                val target = (bins * Math.pow((b + 1).toDouble() / BANDS, 2.2)).toInt().coerceAtMost(bins)
                val end = max(start + 1, target).coerceAtMost(bins)
                if (start >= end) break
                var peak = 0f
                for (i in start until end) {
                    val re = fft[2 * i].toFloat()
                    val im = fft[2 * i + 1].toFloat()
                    peak = max(peak, hypot(re, im))
                }
                start = end
                // Decibels against a slowly falling loudness ceiling (simple AGC), so loud and quiet
                // tracks both use the whole height instead of sitting at the top.
                val db = 20f * log10(1f + peak)
                ceiling[b] = max(db, ceiling[b] - 0.15f).coerceAtLeast(MIN_CEILING_DB)
                val floor = ceiling[b] - RANGE_DB
                val level = ((db - floor) / RANGE_DB).coerceIn(0f, 1f).let { it * it }
                // Fast attack, slower fall, like a real meter.
                smooth[b] = if (level > smooth[b]) level else smooth[b] * 0.82f + level * 0.18f
                out[b] = smooth[b]
            }
            _bands.value = out
        }
    }

    companion object {
        const val BANDS = 6
        private const val RANGE_DB = 22f
        private const val MIN_CEILING_DB = 26f
    }
}
