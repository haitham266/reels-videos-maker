package com.jewelreels.app.engine

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import android.view.TextureView
import com.jewelreels.core.MediaRef
import com.jewelreels.core.Project
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** Plays the project with the export renderer at a lower resolution, with the real sound mix as its clock partner. */
class PreviewPlayer(private val ctx: Context, private val shortSide: Int = 540) : TextureView.SurfaceTextureListener {
    private val thread = HandlerThread("preview").apply { start() }
    private val h = Handler(thread.looper)
    private val sound = Executors.newSingleThreadExecutor()
    private var egl: Egl? = null
    private var ren: FrameRenderer? = null
    private var window: Surface? = null
    private var project: Project? = null
    private var playing = false
    private var baseMs = 0f
    private var baseNs = 0L
    private var track: AudioTrack? = null
    @Volatile private var pcm: ShortArray? = null
    @Volatile private var pcmKey: Any? = null
    @Volatile private var feed = 0

    private val _pos = MutableStateFlow(0f); val position: StateFlow<Float> = _pos
    private val _playing = MutableStateFlow(false); val isPlaying: StateFlow<Boolean> = _playing
    private val _missing = MutableStateFlow<Set<String>>(emptySet()); val missing: StateFlow<Set<String>> = _missing
    private val _error = MutableStateFlow<String?>(null); val error: StateFlow<String?> = _error

    fun attach(v: TextureView) { v.surfaceTextureListener = this; v.surfaceTexture?.let { onSurfaceTextureAvailable(it, v.width, v.height) } }

    fun set(p: Project) = h.post {
        val old = project
        project = p
        if (old != null && media(old) != media(p)) ren?.forgetMedia()
        if (old != null && (old.width != p.width || old.height != p.height)) rebuild()
        if (baseMs >= p.durationMs) seekInternal(0f)
        prepareSound(p)
        if (!playing) draw()
    }

    private fun media(p: Project): Map<String, MediaRef?> = p.scenes.associate { it.id to it.media }

    private fun prepareSound(p: Project) {
        val key = listOf(p.music, p.durationMs, p.scenes.filter { it.keepAudio }.map { Triple(it, 0, 0) })
        if (key == pcmKey) return
        pcmKey = key
        sound.execute {
            val m = runCatching { Audio.mix(ctx, p) { pcmKey != key } }.onFailure { Log.w("preview", "sound", it) }.getOrNull()
            if (pcmKey == key) { pcm = m; h.post { if (playing) startSound() } }
        }
    }

    fun play() = h.post { if (!playing && project != null) { playing = true; _playing.value = true; baseNs = System.nanoTime(); startSound(); h.post(tick) } }
    fun pause() = h.post { pauseInternal() }
    private fun pauseInternal() { if (playing) { baseMs = now(); playing = false; _playing.value = false; stopSound() } }
    fun toggle() = if (_playing.value) pause() else play()
    fun seek(ms: Float) { _pos.value = ms; h.removeCallbacksAndMessages(SEEK); h.postAtTime({ seekInternal(ms); draw() }, SEEK, android.os.SystemClock.uptimeMillis()) }
    private fun seekInternal(ms: Float) { baseMs = ms; baseNs = System.nanoTime(); _pos.value = ms; if (playing) startSound() }

    private fun now(): Float { val d = project?.durationMs ?: 0; return if (playing) min(d.toFloat(), baseMs + (System.nanoTime() - baseNs) / 1e6f) else baseMs }

    private val tick = object : Runnable {
        override fun run() {
            if (!playing) return
            val p = project ?: return
            val t0 = System.nanoTime()
            if (now() >= p.durationMs) seekInternal(0f)
            draw()
            val left = 33 - (System.nanoTime() - t0) / 1_000_000
            h.postDelayed(this, max(1L, left))
        }
    }

    private fun draw() {
        val p = project ?: return; val r = ren ?: return
        val ms = now()
        try {
            r.render(p, min(ms, p.durationMs - 1f), null)
            egl!!.swap(); _pos.value = ms
            if (r.missing != _missing.value) _missing.value = r.missing.toSet()
        } catch (e: Exception) { Log.e("preview", "draw", e); _error.value = e.message ?: e.toString() }
    }

    private fun startSound() {
        stopSound()
        val data = pcm ?: return
        val from = (now() / 1000f * Audio.RATE).toInt() * 2
        if (from >= data.size) return
        val id = ++feed
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(Audio.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(max(AudioTrack.getMinBufferSize(Audio.RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT), 32768)).build()
        track = t; t.play()
        Thread {
            var at = from
            while (feed == id && at < data.size) { val n = runCatching { t.write(data, at, min(8192, data.size - at)) }.getOrDefault(-1); if (n <= 0) break; at += n }
        }.start()
    }
    private fun stopSound() { feed++; track?.let { t -> runCatching { t.pause(); t.flush() }; t.release() }; track = null }

    private fun rebuild() {
        val p = project ?: return
        if (window == null) return
        ren?.release(); ren = null
        try {
            val k = shortSide.toFloat() / min(p.width, p.height)
            val w = (p.width * k).toInt() / 2 * 2; val hh = (p.height * k).toInt() / 2 * 2
            texture?.setDefaultBufferSize(w, hh)
            val e = egl ?: Egl().also { egl = it }
            e.window(window!!)
            ren = FrameRenderer(ctx, w, hh, false)
        } catch (e: Exception) { Log.e("preview", "gl", e); _error.value = e.message ?: e.toString() }
    }

    private var texture: SurfaceTexture? = null
    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, hh: Int) { h.post { texture = s; window = Surface(s); if (project != null) { rebuild(); draw() } else waiting() } }
    private fun waiting() { h.postDelayed({ if (project != null && ren == null) { rebuild(); draw() } else if (ren == null && window != null) waiting() }, 60) }
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, hh: Int) { h.post { project?.let { rebuild(); if (!playing) draw() } } }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
        h.post { pauseInternal(); ren?.release(); ren = null; egl?.release(); egl = null; window?.release(); window = null; texture = null; s.release() }
        return false
    }

    fun release() { h.post { pauseInternal(); ren?.release(); ren = null; egl?.release(); egl = null; window?.release(); window = null; thread.quitSafely() }; pcmKey = null; sound.shutdownNow() }

    private companion object { val SEEK = Any() }
}
