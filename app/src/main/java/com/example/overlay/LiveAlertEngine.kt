package com.example.overlay

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.core.SignalDirection
import java.util.Locale

private const val TAG = "LiveAlertEngine"

/**
 * Tactile haptic vibration + concise Voice Alert engine so traders can keep
 * their eyes locked on the broker chart while hearing/feeling UP/DOWN/PREPARE cues.
 * Deduplicates alerts so it never spams repeatedly on the same direction/candle.
 */
class LiveAlertEngine(private val context: Context) {

    @Volatile
    var alertsEnabled: Boolean = true

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isBengaliVoice = false
    private var lastAlertKey = ""
    private var lastAlertMs = 0L

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val bnRes = engine.setLanguage(Locale("bn", "BD"))
                    if (bnRes != TextToSpeech.LANG_MISSING_DATA && bnRes != TextToSpeech.LANG_NOT_SUPPORTED) {
                        isBengaliVoice = true
                    } else {
                        val bnIn = engine.setLanguage(Locale("bn", "IN"))
                        if (bnIn != TextToSpeech.LANG_MISSING_DATA && bnIn != TextToSpeech.LANG_NOT_SUPPORTED) {
                            isBengaliVoice = true
                        } else {
                            engine.language = Locale.US
                            isBengaliVoice = false
                        }
                    }
                    engine.setSpeechRate(1.05f)
                    ttsReady = true
                }
            }
        }.onFailure { Log.w(TAG, "TTS init skipped", it) }
    }

    fun onLiveSignal(
        direction: SignalDirection,
        winRatePct: Int,
        timerUrgency: TimerUrgency,
        vetoedToWait: Boolean,
    ) {
        if (!alertsEnabled) return
        val now = System.currentTimeMillis()
        val key = "${direction.name}_${timerUrgency.name}_$vetoedToWait"
        val cooldownMs = when (timerUrgency) {
            TimerUrgency.ENTER_NOW -> 12_000L
            TimerUrgency.PREPARE -> 14_000L
            else -> 24_000L
        }
        if (key == lastAlertKey && (now - lastAlertMs) < cooldownMs) return
        lastAlertKey = key
        lastAlertMs = now

        when {
            vetoedToWait -> {
                vibratePattern(longArrayOf(0, 140), intArrayOf(0, 140))
                speak(if (isBengaliVoice) "সতর্কতা, নো ট্রেড।" else "Warning, no trade.")
            }
            timerUrgency == TimerUrgency.ENTER_NOW && direction == SignalDirection.CALL_BUY -> {
                vibratePattern(longArrayOf(0, 90, 70, 110), intArrayOf(0, 220, 0, 255))
                speak(if (isBengaliVoice) "এখনই আপ এন্ট্রি নিন" else "Enter up now")
            }
            timerUrgency == TimerUrgency.ENTER_NOW && direction == SignalDirection.PUT_SELL -> {
                vibratePattern(longArrayOf(0, 70, 60, 70, 60, 90), intArrayOf(0, 210, 0, 210, 0, 255))
                speak(if (isBengaliVoice) "এখনই ডাউন এন্ট্রি নিন" else "Enter down now")
            }
            timerUrgency == TimerUrgency.PREPARE && direction == SignalDirection.CALL_BUY -> {
                vibratePattern(longArrayOf(0, 65), intArrayOf(0, 170))
                speak(if (isBengaliVoice) "আপ সিগন্যালের জন্য তৈরি হোন" else "Prepare for up")
            }
            timerUrgency == TimerUrgency.PREPARE && direction == SignalDirection.PUT_SELL -> {
                vibratePattern(longArrayOf(0, 65), intArrayOf(0, 170))
                speak(if (isBengaliVoice) "ডাউন সিগন্যালের জন্য তৈরি হোন" else "Prepare for down")
            }
            direction == SignalDirection.CALL_BUY && winRatePct >= 68 -> {
                vibratePattern(longArrayOf(0, 80, 70, 80), intArrayOf(0, 180, 0, 180))
            }
            direction == SignalDirection.PUT_SELL && winRatePct >= 68 -> {
                vibratePattern(longArrayOf(0, 65, 55, 65, 55, 65), intArrayOf(0, 180, 0, 180, 0, 180))
            }
        }
    }

    private fun speak(text: String) {
        if (!ttsReady || !alertsEnabled) return
        runCatching {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sp_${System.currentTimeMillis()}")
        }
    }

    @Suppress("DEPRECATION")
    private fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() != true) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                vibrator.vibrate(timings, -1)
            }
        }
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ttsReady = false
    }
}
