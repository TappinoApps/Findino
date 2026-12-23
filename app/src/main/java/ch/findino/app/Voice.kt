package ch.findino.app

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import org.json.JSONObject
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** Something Fips says: the id of a fixed sentence (for its recording) and the text, in German, French or English. */
class Line(val id: String?, val text: String?, val lang: String = "de")

/** A fixed sentence by its id; [text] replaces the words shown or spoken by the device voice. */
fun phrase(id: String, text: String? = null): Line {
    val lang = when {
        id.startsWith("fr_") || id == "fox_fr" -> "fr"
        id.startsWith("en_") || id == "fox_en" -> "en"
        else -> "de"
    }
    return Line(id, text ?: Rules.PHRASES[id], lang)
}

/**
 * Fips' voice. When every sentence has a recording (assets/audio/clips.json), the recordings play one after
 * the other; otherwise the device's text-to-speech reads the texts.
 */
object Voice {
    private lateinit var app: Context
    private var clips: Map<String, String> = emptyMap()
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var player: MediaPlayer? = null
    private var token = 0

    /** Last problem of the device voice, for the parents' area. */
    var error = ""
        private set

    fun init(context: Context) {
        app = context.applicationContext
        clips = try {
            val j = JSONObject(app.assets.open("audio/clips.json").bufferedReader().use { it.readText() })
            j.keys().asSequence().associateWith { j.getString(it) }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun ensureTts(then: (() -> Unit)? = null) {
        if (tts != null) {
            if (ttsReady) then?.invoke()
            return
        }
        tts = TextToSpeech(app) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (!ttsReady) error = "Die Sprachausgabe startet nicht."
            then?.invoke()
        }
    }

    /** Says [lines], stopping whatever Fips was saying. [force] speaks even when muted (voice test). */
    fun speak(lines: List<Line>, force: Boolean = false) {
        if (!force && (Store.mute || !Store.voice)) return
        hush()
        if (lines.isNotEmpty() && lines.all { it.id != null && clips.containsKey(it.id) }) {
            playClips(lines.map { clips.getValue(it.id!!) }, token)
            return
        }
        val my = token
        ensureTts {
            Handler(Looper.getMainLooper()).post { if (my == token) ttsSpeak(lines) }
        }
    }

    private fun ttsSpeak(lines: List<Line>) {
        val t = tts ?: return
        if (!ttsReady) return
        t.setSpeechRate(Store.rate + 0.05f)
        t.setPitch(1.05f)
        for ((i, line) in lines.withIndex()) {
            val text = line.text ?: continue
            val locale = when (line.lang) {
                "fr" -> Locale.FRANCE
                "en" -> Locale.UK
                else -> Locale.GERMANY
            }
            val ok = t.setLanguage(locale)
            if (ok == TextToSpeech.LANG_MISSING_DATA || ok == TextToSpeech.LANG_NOT_SUPPORTED) {
                // Without a voice for the language, the word is only shown as text.
                if (line.lang != "de") continue
                error = "Auf diesem Gerät fehlt die deutsche Stimme."
            }
            t.speak(text, TextToSpeech.QUEUE_ADD, null, "findino-$token-$i")
        }
    }

    private fun playClips(files: List<String>, my: Int) {
        if (files.isEmpty() || my != token) return
        try {
            val fd = app.assets.openFd("audio/${files[0]}")
            val mp = MediaPlayer()
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            fd.close()
            val next = {
                mp.release()
                if (player === mp) player = null
                if (my == token) playClips(files.drop(1), my)
            }
            mp.setOnCompletionListener { next() }
            mp.setOnErrorListener { _, _, _ -> next(); true }
            mp.setOnPreparedListener { if (my == token) it.start() else next() }
            player = mp
            mp.prepareAsync()
        } catch (_: Exception) {
            playClips(files.drop(1), my)
        }
    }

    /** Stops speaking. */
    fun hush() {
        token++
        player?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        player = null
        if (ttsReady) tts?.stop()
    }

    /** Whether the device voice can speak German; null while it is still starting. */
    fun germanStatus(result: (String) -> Unit) {
        ensureTts {
            Handler(Looper.getMainLooper()).post {
                val t = tts
                var text = if (!ttsReady || t == null) "Die Sprachausgabe von Android konnte nicht geladen werden."
                else when (t.isLanguageAvailable(Locale.GERMANY)) {
                    TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED ->
                        "Auf diesem Handy fehlt die deutsche Stimme. Tippe auf «Deutsche Stimme installieren»."
                    else -> "Deutsche Stimme ist bereit."
                }
                if (error.isNotEmpty()) text += " Letzter Fehler: $error"
                result(text)
            }
        }
    }

    fun installVoice(context: Context) {
        try {
            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        }
    }

    /** Recordings cover all fixed sentences, so Fips sounds the same on every device. */
    val hasRecordings get() = clips.isNotEmpty()

    /** Whether a recording exists for the sentence [id]. */
    fun has(id: String) = clips.containsKey(id)
}

/** The little tunes of the game, synthesized like the original's Web Audio tones. */
object Sfx {
    private const val RATE = 22050

    private class Tone(val f: Double, val at: Double, val d: Double, val triangle: Boolean = false, val v: Double = 0.16)

    private fun render(tones: List<Tone>): ShortArray {
        val len = ceil(tones.maxOf { it.at + it.d + 0.05 } * RATE).toInt()
        val buf = DoubleArray(len)
        for (t in tones) {
            val start = (t.at * RATE).toInt()
            val n = ((t.d + 0.05) * RATE).toInt()
            for (i in 0 until n) {
                val k = start + i
                if (k >= len) break
                val time = i.toDouble() / RATE
                val gain = when {
                    time < 0.02 -> t.v * time / 0.02
                    time < t.d -> t.v * (0.001 / t.v).pow((time - 0.02) / (t.d - 0.02))
                    else -> 0.0
                }
                val ph = 2 * PI * t.f * time
                val wave = if (t.triangle) 2 / PI * asin(sin(ph)) else sin(ph)
                buf[k] += wave * gain
            }
        }
        val peak = max(1.0, buf.maxOf { abs(it) })
        return ShortArray(len) { (buf[it] / peak * 32767 * 0.9).toInt().toShort() }
    }

    private val sounds = HashMap<String, AudioTrack>()

    private fun track(name: String, tones: () -> List<Tone>): AudioTrack? = sounds[name] ?: try {
        val pcm = render(tones())
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build().also {
                it.write(pcm, 0, pcm.size)
                sounds[name] = it
            }
    } catch (_: Exception) {
        null
    }

    private fun play(name: String, tones: () -> List<Tone>) {
        if (Store.mute) return
        val t = track(name, tones) ?: return
        try {
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        } catch (_: Exception) {
        }
    }

    fun ok() = play("ok") { listOf(Tone(660.0, 0.0, 0.15), Tone(880.0, 0.09, 0.15), Tone(1320.0, 0.18, 0.25)) }
    fun no() = play("no") { listOf(Tone(210.0, 0.0, 0.22, true, 0.1)) }
    /** A soft bell: the note with two quiet overtones, ringing out slowly. */
    private fun bell(f: Double, at: Double, d: Double, v: Double) =
        listOf(Tone(f, at, d, false, v), Tone(f * 2, at, d * 0.6, false, v * 0.35), Tone(f * 3, at, d * 0.35, false, v * 0.12))

    /** Level solved: a rising bell arpeggio, then a warm chord that rings out, with a few sparkles on top. */
    fun win() = play("win") {
        val run = listOf(392.0, 523.3, 659.3, 784.0).flatMapIndexed { i, f -> bell(f, i * 0.11, 0.55, 0.14) }
        val chord = listOf(523.3, 659.3, 784.0, 1046.5).flatMap { bell(it, 0.48, 1.8, 0.11) } + bell(261.6, 0.48, 1.8, 0.09)
        val sparkle = listOf(1568.0 to 0.62, 2093.0 to 0.74, 2637.0 to 0.86).flatMap { (f, at) -> bell(f, at, 0.45, 0.05) }
        run + chord + sparkle
    }
    fun hint() = play("hint") { listOf(Tone(990.0, 0.0, 0.25, false, 0.08), Tone(1180.0, 0.12, 0.3, false, 0.08)) }
}
