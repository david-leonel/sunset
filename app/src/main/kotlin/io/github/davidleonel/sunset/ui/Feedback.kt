package io.github.davidleonel.sunset.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import io.github.davidleonel.sunset.data.DebugLog
import io.github.davidleonel.sunset.data.Prefs
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** What just happened, for [Feedback]: each has its own sound and vibration. */
enum class Cue { MOVE, PAGE, SELECT, BACK, OPEN, CLOSE, BUMP, LAUNCH, TOGGLE_ON, TOGGLE_OFF, ERROR }

/**
 * Menu sounds and vibration. The sounds are made in code, not recorded: in the Retro theme square
 * and pulse waves like an 8-bit console's sound chip, in Modern soft sine ticks. They are written
 * once as small WAV files and played through a [SoundPool], on the media volume, mixed over
 * whatever else plays.
 *
 * Most feedback comes from the keys ([beginKey] / [endKey], called by the activity for every key
 * press): a key that did something gets the sound of its kind. A screen that knows better (a
 * different console, the edge of a list, a key it ignores) says so with [play] or [silent] while it
 * handles the key, and that replaces the default.
 */
object Feedback {
    private lateinit var prefs: Prefs
    private var pool: SoundPool? = null
    private var vibrator: Vibrator? = null
    /** Sound ids by style and cue, filled in as the pool finishes loading them. */
    private val sounds = HashMap<String, Int>()
    private val loaded = HashSet<Int>()
    private var lastStream = 0
    private var lastMoveAt = 0L

    /** Set by the activity from the theme: pick the 8-bit sounds or the soft ones. */
    @Volatile var retro: Boolean = false

    /** True once something has answered the key being handled (see [endKey]). */
    private var claimed = false

    fun init(context: Context, prefs: Prefs) {
        this.prefs = prefs
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val soundPool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attributes).build()
        soundPool.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(loaded) { loaded += id } }
        pool = soundPool
        // Making the sounds takes a few milliseconds; off the main thread all the same.
        val folder = File(context.cacheDir, "sfx")
        thread(name = "sfx", isDaemon = true) {
            try {
                folder.mkdirs()
                for (style in listOf(RETRO, MODERN)) {
                    for (cue in Cue.entries) {
                        val file = File(folder, "v${SFX_VERSION}_${style}_${cue.name.lowercase()}.wav")
                        if (!file.isFile) writeWav(file, synthesize(style, cue))
                        val id = soundPool.load(file.path, 1)
                        synchronized(sounds) { sounds[key(style, cue)] = id }
                    }
                }
            } catch (e: Exception) {
                DebugLog.add("Sounds: ${e.message}")
            }
        }
    }

    /** Plays [cue] now (sound and vibration, as the settings allow) and answers the key being handled. */
    fun play(cue: Cue) {
        claimed = true
        if (!::prefs.isInitialized) return
        // Held directions repeat quickly; a blip for each would turn into a buzz.
        if (cue == Cue.MOVE || cue == Cue.PAGE) {
            val now = SystemClock.uptimeMillis()
            if (now - lastMoveAt < 45) return
            lastMoveAt = now
        }
        if (prefs.sounds) sound(cue)
        if (prefs.vibration) vibrate(cue)
    }

    /** Answers the key being handled without a sound: it did nothing that needs one. */
    fun silent() {
        claimed = true
    }

    /** Called by the activity before a key goes to the screens. */
    fun beginKey() {
        claimed = false
    }

    /** Called by the activity after the screens had the key: the default sound, unless one answered it. */
    fun endKey(event: KeyEvent, handled: Boolean, swapAB: Boolean) {
        if (claimed || !handled || event.action != KeyEvent.ACTION_DOWN) return
        val confirm = if (swapAB) KeyEvent.KEYCODE_BUTTON_B else KeyEvent.KEYCODE_BUTTON_A
        val back = if (swapAB) KeyEvent.KEYCODE_BUTTON_A else KeyEvent.KEYCODE_BUTTON_B
        val cue = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> Cue.MOVE
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2 -> Cue.PAGE
            confirm, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y -> if (event.repeatCount == 0) Cue.SELECT else null
            back, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> if (event.repeatCount == 0) Cue.BACK else null
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_MENU ->
                if (event.repeatCount == 0) Cue.OPEN else null
            else -> null
        } ?: return
        play(cue)
    }

    private fun sound(cue: Cue) {
        val soundPool = pool ?: return
        val id = synchronized(sounds) { sounds[key(if (retro) RETRO else MODERN, cue)] } ?: return
        if (synchronized(loaded) { id !in loaded }) return
        // The launch jingle cuts off the blip of the button that started it.
        if (cue == Cue.LAUNCH && lastStream != 0) soundPool.stop(lastStream)
        val volume = prefs.soundVolume.coerceIn(0f, 1f)
        lastStream = soundPool.play(id, volume, volume, 1, 0, 1f)
    }

    private fun vibrate(cue: Cue) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(
                when (cue) {
                    Cue.MOVE, Cue.PAGE, Cue.BUMP -> VibrationEffect.EFFECT_TICK
                    Cue.LAUNCH -> VibrationEffect.EFFECT_HEAVY_CLICK
                    Cue.ERROR -> VibrationEffect.EFFECT_DOUBLE_CLICK
                    else -> VibrationEffect.EFFECT_CLICK
                },
            )
        } else {
            val ms = when (cue) {
                Cue.MOVE, Cue.PAGE, Cue.BUMP -> 8L
                Cue.LAUNCH -> 40L
                else -> 16L
            }
            VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        try {
            v.vibrate(effect)
        } catch (e: Exception) {
            // Some devices refuse vibration for apps in certain modes; the sound is enough.
        }
    }

    private fun key(style: String, cue: Cue) = "$style/${cue.name}"

    private const val RETRO = "retro"
    private const val MODERN = "modern"
    /** Bump when the sounds change, so the old files aren't used. */
    private const val SFX_VERSION = 1
}

// ------------------------------------------------------------------ synthesis

private const val RATE = 44100

/** The pulse waves are named by duty cycle, as on the NES: 12.5%, 25% and 50% (the plain square). */
private enum class Wave { PULSE12, PULSE25, PULSE50, TRIANGLE, SINE }

/**
 * One piece of a sound: a tone from [hz] to [toHz] (a slide when they differ) for [ms], fading by
 * [decay] (0 holds the volume; higher dies away faster). [hz] 0 is a rest.
 */
private class Note(val hz: Float, val ms: Int, val wave: Wave, val volume: Float = 1f, val toHz: Float = hz, val decay: Float = 3f)

/** The notes of each sound. Retro: an 8-bit sound chip. Modern: short, soft sine tones. */
private fun notes(style: String, cue: Cue): List<Note> = if (style == "retro") when (cue) {
    Cue.MOVE -> listOf(Note(1568f, 28, Wave.PULSE25, 0.7f, decay = 5f))
    Cue.PAGE -> listOf(Note(988f, 26, Wave.PULSE25, 0.7f, decay = 1f), Note(1319f, 40, Wave.PULSE25, 0.7f, decay = 4f))
    Cue.SELECT -> listOf(Note(1319f, 45, Wave.PULSE50, 0.7f, decay = 1f), Note(1976f, 75, Wave.PULSE50, 0.7f, decay = 4f))
    Cue.BACK -> listOf(Note(1319f, 40, Wave.PULSE50, 0.65f, decay = 1f), Note(880f, 70, Wave.PULSE50, 0.65f, decay = 4f))
    Cue.OPEN -> listOf(Note(523f, 90, Wave.PULSE12, 0.75f, toHz = 1568f, decay = 1.5f))
    Cue.CLOSE -> listOf(Note(1568f, 80, Wave.PULSE12, 0.7f, toHz = 523f, decay = 1.5f))
    Cue.BUMP -> listOf(Note(131f, 55, Wave.PULSE50, 0.5f, toHz = 98f, decay = 4f))
    Cue.LAUNCH -> listOf(
        Note(1047f, 60, Wave.PULSE25, 0.7f, decay = 0.5f),
        Note(1319f, 60, Wave.PULSE25, 0.7f, decay = 0.5f),
        Note(1568f, 60, Wave.PULSE25, 0.7f, decay = 0.5f),
        Note(2093f, 260, Wave.PULSE25, 0.7f, decay = 3f),
    )
    Cue.TOGGLE_ON -> listOf(Note(880f, 35, Wave.PULSE25, 0.7f, decay = 1f), Note(1760f, 55, Wave.PULSE25, 0.7f, decay = 4f))
    Cue.TOGGLE_OFF -> listOf(Note(1760f, 35, Wave.PULSE25, 0.7f, decay = 1f), Note(880f, 55, Wave.PULSE25, 0.7f, decay = 4f))
    Cue.ERROR -> listOf(Note(196f, 90, Wave.PULSE50, 0.55f, decay = 0.5f), Note(0f, 30, Wave.PULSE50), Note(185f, 130, Wave.PULSE50, 0.55f, decay = 2f))
} else when (cue) {
    Cue.MOVE -> listOf(Note(1400f, 16, Wave.SINE, 0.45f, decay = 6f))
    Cue.PAGE -> listOf(Note(900f, 24, Wave.SINE, 0.5f, decay = 5f))
    Cue.SELECT -> listOf(Note(880f, 40, Wave.SINE, 0.5f, decay = 1f), Note(1320f, 70, Wave.SINE, 0.5f, decay = 4f))
    Cue.BACK -> listOf(Note(1320f, 35, Wave.SINE, 0.45f, decay = 1f), Note(880f, 60, Wave.SINE, 0.45f, decay = 4f))
    Cue.OPEN -> listOf(Note(600f, 70, Wave.SINE, 0.5f, toHz = 1000f, decay = 2f))
    Cue.CLOSE -> listOf(Note(1000f, 60, Wave.SINE, 0.45f, toHz = 600f, decay = 2f))
    Cue.BUMP -> listOf(Note(180f, 40, Wave.SINE, 0.6f, decay = 5f))
    Cue.LAUNCH -> listOf(
        Note(523f, 60, Wave.TRIANGLE, 0.6f, decay = 0.5f),
        Note(659f, 60, Wave.TRIANGLE, 0.6f, decay = 0.5f),
        Note(784f, 60, Wave.TRIANGLE, 0.6f, decay = 0.5f),
        Note(1047f, 240, Wave.TRIANGLE, 0.6f, decay = 3f),
    )
    Cue.TOGGLE_ON -> listOf(Note(660f, 35, Wave.SINE, 0.5f, decay = 1f), Note(990f, 50, Wave.SINE, 0.5f, decay = 4f))
    Cue.TOGGLE_OFF -> listOf(Note(990f, 35, Wave.SINE, 0.5f, decay = 1f), Note(660f, 50, Wave.SINE, 0.5f, decay = 4f))
    Cue.ERROR -> listOf(Note(220f, 90, Wave.TRIANGLE, 0.6f, decay = 1f), Note(196f, 120, Wave.TRIANGLE, 0.6f, decay = 2f))
}

private fun synthesize(style: String, cue: Cue): ShortArray {
    val notes = notes(style, cue)
    val total = notes.sumOf { it.ms } * RATE / 1000
    val out = ShortArray(total)
    var i = 0
    var phase = 0.0
    for (note in notes) {
        val length = note.ms * RATE / 1000
        val attack = RATE * 2 / 1000
        val release = RATE * 4 / 1000
        for (n in 0 until length) {
            if (i >= total) break
            val t = n.toFloat() / length
            val hz = note.hz + (note.toHz - note.hz) * t
            phase = (phase + hz / RATE) % 1.0
            val p = phase.toFloat()
            val sample = when {
                note.hz <= 0f -> 0f
                else -> when (note.wave) {
                    Wave.PULSE12 -> if (p < 0.125f) 1f else -1f
                    Wave.PULSE25 -> if (p < 0.25f) 1f else -1f
                    Wave.PULSE50 -> if (p < 0.5f) 1f else -1f
                    Wave.TRIANGLE -> if (p < 0.5f) 4f * p - 1f else 3f - 4f * p
                    Wave.SINE -> sin(2.0 * PI * p).toFloat()
                }
            }
            // A quick fade in and out at the ends of each note, so it doesn't click.
            val edge = minOf(1f, n.toFloat() / attack, (length - n).toFloat() / release)
            val envelope = exp(-note.decay * t) * edge
            out[i++] = (sample * envelope * note.volume * 0.42f * Short.MAX_VALUE).toInt().toShort()
        }
    }
    return out
}

private fun writeWav(file: File, samples: ShortArray) {
    val data = samples.size * 2
    val buffer = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
    buffer.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
    buffer.put("data".toByteArray()).putInt(data)
    samples.forEach { buffer.putShort(it) }
    val temp = File(file.path + ".tmp")
    temp.writeBytes(buffer.array())
    temp.renameTo(file)
}
