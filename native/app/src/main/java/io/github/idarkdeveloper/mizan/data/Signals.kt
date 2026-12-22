package io.github.idarkdeveloper.mizan.data

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import java.util.Locale

/** The sound and buzz at the end of a rest or a timer. Every call is guarded: a phone that refuses simply stays quiet. */
object Signals {
    /** Two short beeps, like the web app's. */
    fun beep() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            val later = Handler(Looper.getMainLooper())
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
            later.postDelayed({ runCatching { tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150) } }, 250)
            later.postDelayed({ runCatching { tone.release() } }, 700)
        }
    }

    @Suppress("DEPRECATION")
    fun buzz(context: Context) {
        runCatching {
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            val pattern = longArrayOf(0, 200, 100, 200)
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, -1)) else v.vibrate(pattern, -1)
        }
    }
}

/** The voice coach: the phone's own text-to-speech reads out sets and counts down rests. */
class VoiceCoach(context: Context) {
    private var ready = false
    private var waiting: String? = null
    private var tts: TextToSpeech? = null

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    runCatching { tts?.language = Locale.UK }
                    waiting?.let { say(it) }; waiting = null
                }
            }
        }
    }

    fun say(text: String) {
        if (!ready) { waiting = text; return }
        runCatching { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mizan") }
    }

    fun hush() { waiting = null; runCatching { tts?.stop() } }
    fun close() { waiting = null; runCatching { tts?.shutdown() } }
}
