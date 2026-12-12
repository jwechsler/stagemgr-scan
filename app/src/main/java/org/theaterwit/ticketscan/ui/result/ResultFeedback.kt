package org.theaterwit.ticketscan.ui.result

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import android.os.VibrationEffect
import android.util.Log
import org.theaterwit.ticketscan.scan.VerdictColour

/** The sound and buzz that go with a result, so the usher knows the colour without looking. */
interface ResultFeedback {
    fun play(colour: VerdictColour)

    fun release()
}

/**
 * [ResultFeedback] with the phone's built-in tones and vibrator (no audio files): green one
 * short beep and buzz, yellow two, red one long. Either may be missing or muted on a phone;
 * the colour on screen is what counts, so a failure here is logged and otherwise ignored.
 */
class AndroidResultFeedback(context: Context) : ResultFeedback {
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
                // TONE_PROP_BEEP2 is Android's own double beep.
                tones?.startTone(ToneGenerator.TONE_PROP_BEEP2, DOUBLE_TONE_MS)
                vibrate(VibrationEffect.createWaveform(DOUBLE_BUZZ_PATTERN, NO_REPEAT))
            }
            VerdictColour.RED -> {
                tones?.startTone(ToneGenerator.TONE_SUP_ERROR, LONG_MS)
                vibrate(VibrationEffect.createOneShot(LONG_MS.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    override fun release() {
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
        const val LOG_TAG = "TicketScanFeedback"
        const val TONE_VOLUME = ToneGenerator.MAX_VOLUME
        const val SHORT_MS = 150
        const val LONG_MS = 800
        const val DOUBLE_TONE_MS = 400
        const val GAP_MS = 120L
        const val NO_REPEAT = -1

        /** Off, on, off, on: two short buzzes. */
        val DOUBLE_BUZZ_PATTERN = longArrayOf(0L, SHORT_MS.toLong(), GAP_MS, SHORT_MS.toLong())

        fun vibratorOf(context: Context): Vibrator? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
    }
}
