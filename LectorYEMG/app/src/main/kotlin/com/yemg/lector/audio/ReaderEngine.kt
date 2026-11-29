package com.yemg.lector.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class VoiceOption(val id: String, val label: String)

data class ReaderState(
    val ready: Boolean = false,
    val hasVoices: Boolean = true,
    val docId: Int = 0,
    val title: String = "",
    val speaking: Boolean = false,
    val paused: Boolean = false,
    val chunkIndex: Int = 0,
    val chunkCount: Int = 0,
    val position: Int = 0,
    val length: Int = 0,
    val rate: Float = 1.0f,
    val voiceId: String? = null,
    val voices: List<VoiceOption> = emptyList(),
    val error: String? = null
)

/**
 * Lectura en voz alta con Android TextToSpeech (solo voces LOCALES, sin red).
 * TTS no tiene "pausa": se detiene y se reanuda desde la última palabra leída.
 */
object ReaderEngine {
    private const val AHEAD = 4
    private lateinit var app: Context
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingPlay = false
    private var focus: AudioFocusRequest? = null
    @Volatile private var generation = 0
    private var queued = 0
    private var text = ""
    private var chunks: List<Chunk> = emptyList()
    private var docCounter = 0

    /** MainActivity lo enlaza con LicenseManager.requireLicensed(). */
    var gate: () -> Unit = { throw SecurityException("Licencia no válida") }

    private val _state = MutableStateFlow(ReaderState())
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

    private val prefs get() = app.getSharedPreferences("reader", Context.MODE_PRIVATE)

    @Synchronized
    fun init(context: Context) {
        if (tts != null) return
        app = context.applicationContext
        _state.update { it.copy(rate = prefs.getFloat("rate", 1.0f)) }
        tts = TextToSpeech(app) { status -> onInit(status) }
    }

    private fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            _state.update { it.copy(ready = false, hasVoices = false, error = "No hay motor de voz instalado o no pudo iniciarse.") }
            return
        }
        t.setAudioAttributes(attrs)
        t.setOnUtteranceProgressListener(listener)
        t.setSpeechRate(_state.value.rate)
        refreshVoices(t)
        ttsReady = true
        if (pendingPlay) { pendingPlay = false; play() }
    }

    private fun refreshVoices(t: TextToSpeech) {
        val deviceLang = Locale.getDefault().language
        val all: Set<Voice> = try { t.voices ?: emptySet() } catch (e: Exception) { emptySet() }
        val sorted = all.filter {
            !it.isNetworkConnectionRequired && !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
        }.sortedWith(compareBy<Voice>({ it.locale.language !in setOf("es", "en") }, { it.locale.language != deviceLang },
            { it.locale.toString() }, { it.name }))
        val counters = HashMap<String, Int>()
        val options = sorted.map { v ->
            val k = v.locale.toString()
            val n = (counters[k] ?: 0) + 1; counters[k] = n
            VoiceOption(v.name, "${v.locale.getDisplayName(Locale("es"))} · voz $n")
        }
        val saved = prefs.getString("voice", null)
        val def = try { t.defaultVoice?.name } catch (e: Exception) { null }
        val chosen = options.firstOrNull { it.id == saved } ?: options.firstOrNull { it.id == def } ?: options.firstOrNull()
        chosen?.let { c -> sorted.firstOrNull { it.name == c.id }?.let { v -> t.setVoice(v) } }
        _state.update {
            it.copy(ready = true, voices = options, voiceId = chosen?.id, hasVoices = options.isNotEmpty(),
                error = if (options.isEmpty()) "No hay voces locales instaladas. Instálalas en los ajustes de voz del teléfono." else null)
        }
    }

    // ---------- documento ----------
    fun load(title: String, content: String) {
        stop()
        text = content.replace("\r\n", "\n")
        chunks = TextChunker.split(text)
        docCounter++
        _state.update {
            it.copy(docId = docCounter, title = title, chunkCount = chunks.size, chunkIndex = 0, position = 0,
                length = text.length, error = if (it.hasVoices) null else it.error)
        }
    }

    fun chunkTexts(): List<String> = chunks.map { text.substring(it.start, it.end) }
    fun chunkStart(i: Int): Int = chunks.getOrNull(i)?.start ?: 0
    private fun chunkIndexOf(offset: Int) = chunks.indexOfLast { it.start <= offset }.coerceAtLeast(0)

    // ---------- control ----------
    fun play() {
        try { gate() } catch (e: SecurityException) { _state.update { it.copy(error = "Licencia no válida") }; return }
        if (!ttsReady) { pendingPlay = true; return }
        if (chunks.isEmpty()) { _state.update { it.copy(error = "No hay texto para leer.") }; return }
        if (!_state.value.hasVoices) return
        if (!requestFocus()) { _state.update { it.copy(error = "No se pudo obtener el audio (¿hay una llamada en curso?).") }; return }
        _state.update { it.copy(error = null) }
        speakFrom(_state.value.position)
        startService()
    }

    fun pause() {
        if (!_state.value.speaking) return
        generation++
        tts?.stop()
        _state.update { it.copy(speaking = false, paused = true) }
    }

    fun stop() {
        generation++
        tts?.stop()
        if (ttsReady) abandonFocus()
        _state.update { it.copy(speaking = false, paused = false) }
    }

    fun seekToOffset(offset: Int) {
        if (chunks.isEmpty()) return
        val o = offset.coerceIn(0, (text.length - 1).coerceAtLeast(0))
        if (_state.value.speaking) speakFrom(o)
        else _state.update { it.copy(position = o, chunkIndex = chunkIndexOf(o)) }
    }

    fun skipChunks(delta: Int) {
        if (chunks.isEmpty()) return
        val i = (_state.value.chunkIndex + delta).coerceIn(0, chunks.size - 1)
        seekToOffset(chunks[i].start)
    }

    fun setRate(r: Float) {
        val v = r.coerceIn(0.5f, 2.0f)
        tts?.setSpeechRate(v)
        prefs.edit().putFloat("rate", v).apply()
        _state.update { it.copy(rate = v) }
        if (_state.value.speaking) speakFrom(_state.value.position)   // el cambio aplica a lo que se encole después
    }

    fun setVoice(id: String) {
        val t = tts ?: return
        val v = (try { t.voices } catch (e: Exception) { null })?.firstOrNull { it.name == id } ?: return
        t.setVoice(v)
        prefs.edit().putString("voice", id).apply()
        _state.update { it.copy(voiceId = id) }
        if (_state.value.speaking) speakFrom(_state.value.position)
    }

    // ---------- cola de síntesis ----------
    private fun uid(idx: Int, base: Int) = "$generation:$idx:$base"

    @Synchronized
    private fun speakFrom(offset: Int) {
        val t = tts ?: return
        generation++
        t.stop()
        val idx = chunkIndexOf(offset)
        val c = chunks[idx]
        val start = offset.coerceIn(c.start, c.end - 1)
        t.speak(text.substring(start, c.end), TextToSpeech.QUEUE_FLUSH, null, uid(idx, start))
        queued = idx + 1
        enqueueAhead(idx)
        _state.update { it.copy(speaking = true, paused = false, chunkIndex = idx, position = start) }
    }

    @Synchronized
    private fun enqueueAhead(current: Int) {
        val t = tts ?: return
        while (queued < chunks.size && queued < current + AHEAD) {
            val c = chunks[queued]
            t.speak(text.substring(c.start, c.end), TextToSpeech.QUEUE_ADD, null, uid(queued, c.start))
            queued++
        }
    }

    private fun finish() {
        abandonFocus()
        _state.update { it.copy(speaking = false, paused = false, chunkIndex = 0, position = 0) }
    }

    private fun parse(id: String?): Triple<Int, Int, Int>? {
        val p = id?.split(":") ?: return null
        if (p.size != 3) return null
        return Triple(p[0].toIntOrNull() ?: return null, p[1].toIntOrNull() ?: return null, p[2].toIntOrNull() ?: return null)
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            val (g, idx, base) = parse(utteranceId) ?: return
            if (g == generation) _state.update { it.copy(chunkIndex = idx, position = base) }
        }

        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
            val (g, _, base) = parse(utteranceId) ?: return
            if (g == generation) _state.update { it.copy(position = base + start) }
        }

        override fun onDone(utteranceId: String?) {
            val (g, idx, _) = parse(utteranceId) ?: return
            if (g != generation) return
            if (idx >= chunks.size - 1) finish() else enqueueAhead(idx + 1)
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) { fail(utteranceId) }
        override fun onError(utteranceId: String?, errorCode: Int) { fail(utteranceId) }

        private fun fail(id: String?) {
            val (g, _, _) = parse(id) ?: return
            if (g != generation) return
            _state.update { it.copy(speaking = false, paused = false, error = "Error del motor de voz.") }
        }
    }

    // ---------- audio / servicio ----------
    private fun requestFocus(): Boolean {
        val am = app.getSystemService(AudioManager::class.java)
        val req = focus ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause()
            }.build().also { focus = it }
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        focus?.let { app.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
    }

    private fun startService() {
        try { ContextCompat.startForegroundService(app, Intent(app, ReaderService::class.java)) }
        catch (e: Exception) { /* sin servicio: seguirá hablando mientras la app esté visible */ }
    }
}
