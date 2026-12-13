package org.theaterwit.stagemgrscan.ui.result

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.os.VibratorManager
import android.os.VibrationEffect
import android.util.Log
import org.theaterwit.stagemgrscan.scan.VerdictColour

/** The sound and buzz that go with a result, so the usher knows the colour without looking. */
interface ResultFeedback {
    fun play(colour: VerdictColour)

    fun release()
}

/**
 * [ResultFeedback] with the phone's built-in tones and vibrator (no audio files): green one
 * short beep and buzz, yellow three, red one long. Either may be missing or muted on a phone;
 * the colour on screen is what counts, so a failure here is logged and otherwise ignored.
 */
class AndroidResultFeedback(context: Context) : ResultFeedback {
    private val handler = Handler(Looper.getMainLooper())
    private var isReleased = false
    private val vibrator: Vibrator? = vibratorOf(context)
    private val tones: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_NOTIFICATION, TONE_VOLUME)
    } catch (e: RuntimeException) {
        Log.w(LOG_TAG, "No tone generator; results will be silent", e)
        null
    }

    override fun play(colour: VerdictColour) {
        when (colour) {
            VerdictColour.GREEN -> {
                tones?.startTone(ToneGenerator.TONE_PROP_BEEP, SHORT_MS)
                vibrate(VibrationEffect.createOneShot(SHORT_MS.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
            }
            VerdictColour.YELLOW -> {
                // TONE_PROP_BEEP2 is Android's double beep; cut off after its first burst
                // (BLIP_MS) and repeated three times, evenly spaced.
                repeat(BLIP_COUNT) { i ->
                    val blip = Runnable { if (!isReleased) tones?.startTone(ToneGenerator.TONE_PROP_BEEP2, BLIP_MS) }
                    if (i == 0) blip.run() else handler.postDelayed(blip, BLIP_INTERVAL_MS * i)
                }
                vibrate(VibrationEffect.createWaveform(TRIPLE_BUZZ_PATTERN, NO_REPEAT))
            }
            VerdictColour.RED -> {
                tones?.startTone(ToneGenerator.TONE_SUP_ERROR, LONG_MS)
                vibrate(VibrationEffect.createOneShot(LONG_MS.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    override fun release() {
        isReleased = true
        handler.removeCallbacksAndMessages(null)
        tones?.release()
    }

    private fun vibrate(effect: VibrationEffect) {
        val target = vibrator?.takeIf { it.hasVibrator() } ?: return
        try {
            target.vibrate(effect)
        } catch (e: SecurityException) {
            Log.w(LOG_TAG, "Vibration not allowed", e)
        }
    }

    private companion object {
        const val LOG_TAG = "StagemgrScanFeedback"
        const val TONE_VOLUME = ToneGenerator.MAX_VOLUME
        const val SHORT_MS = 150
        const val LONG_MS = 800
        const val BLIP_MS = 60
        const val BLIP_INTERVAL_MS = 235L
        const val BLIP_COUNT = 3
        const val GAP_MS = 120L
        const val NO_REPEAT = -1

        /** Off, on, off, on, off, on: three short buzzes. */
        val TRIPLE_BUZZ_PATTERN =
            longArrayOf(0L, SHORT_MS.toLong(), GAP_MS, SHORT_MS.toLong(), GAP_MS, SHORT_MS.toLong())

        fun vibratorOf(context: Context): Vibrator? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
    }
}
