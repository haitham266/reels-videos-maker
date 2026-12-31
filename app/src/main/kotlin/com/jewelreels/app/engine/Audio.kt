package com.jewelreels.app.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import com.jewelreels.core.BeatDetector
import com.jewelreels.core.BeatInfo
import com.jewelreels.core.MediaKind
import com.jewelreels.core.Project
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min

object Audio {
    const val RATE = 44100

    /** Interleaved stereo at [RATE]; null when the file has no audio track. */
    fun decode(ctx: Context, uri: String, startMs: Long, maxMs: Long, stop: () -> Boolean = { false }): FloatArray? {
        val x = MediaExtractor()
        try {
            try { Images.setSource(ctx, x, uri) } catch (e: Exception) { throw MissingMediaException(null, e) }
            val tr = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") } ?: return null
            x.selectTrack(tr)
            if (startMs > 0) x.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val f = x.getTrackFormat(tr)
            val codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(f, null, null, 0); codec.start()
            var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var float = false
            val want = (maxMs * RATE / 1000).toInt()
            val out = FloatArray(want * 2)
            var n = 0; var pos = 0.0; var pl = 0f; var pr = 0f
            val info = MediaCodec.BufferInfo(); var inDone = false
            loop@ while (n < want && !stop()) {
                if (!inDone) {
                    val i = codec.dequeueInputBuffer(5000)
                    if (i >= 0) {
                        val r = x.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (r < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { codec.queueInputBuffer(i, 0, r, x.sampleTime, 0); x.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 5000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val g = codec.outputFormat
                    rate = g.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    float = g.containsKey(MediaFormat.KEY_PCM_ENCODING) && g.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                }
                if (o < 0) continue
                val b = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                b.position(info.offset); b.limit(info.offset + info.size)
                val frames = info.size / (if (float) 4 else 2) / ch
                val sh = if (float) null else b.asShortBuffer(); val fl = if (float) b.asFloatBuffer() else null
                fun s(k: Int) = fl?.get(k) ?: (sh!!.get(k) / 32768f)
                val skip = if (info.presentationTimeUs < startMs * 1000) ((startMs * 1000 - info.presentationTimeUs) * rate / 1_000_000).toInt().coerceAtMost(frames) else 0
                val step = rate.toDouble() / RATE
                for (k in skip until frames) {
                    val l = s(k * ch); val r = if (ch > 1) s(k * ch + 1) else l
                    while (pos < 1.0 && n < want) { // linear resampling between neighbouring samples
                        val u = pos.toFloat()
                        out[2 * n] = pl + (l - pl) * u; out[2 * n + 1] = pr + (r - pr) * u
                        n++; pos += step
                    }
                    pos -= 1.0; pl = l; pr = r
                }
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break@loop
            }
            codec.stop(); codec.release()
            return if (n == want) out else out.copyOf(n * 2)
        } finally { x.release() }
    }

    /** The finished stereo track of a reel, or null when the reel is silent. */
    fun mix(ctx: Context, p: Project, stop: () -> Boolean = { false }): ShortArray? {
        val total = (p.durationMs.toLong() * RATE / 1000).toInt()
        val bus = FloatArray(total * 2); var any = false
        p.music?.let { m ->
            val pcm = decode(ctx, m.uri, m.startMs, p.durationMs.toLong(), stop)
            if (pcm != null && pcm.isNotEmpty()) {
                any = true
                val len = pcm.size / 2
                val fi = m.fadeInMs * RATE / 1000f; val fo = m.fadeOutMs * RATE / 1000f
                for (i in 0 until total) {
                    val j = i % len // a short track repeats
                    val g = m.volume * min(1f, if (fi > 0) i / fi else 1f) * min(1f, if (fo > 0) (total - i) / fo else 1f)
                    bus[2 * i] += pcm[2 * j] * g; bus[2 * i + 1] += pcm[2 * j + 1] * g
                }
            }
        }
        p.scenes.forEachIndexed { i, s ->
            val v = s.media
            if (!s.keepAudio || v == null || v.kind != MediaKind.VIDEO || s.speed != 1f) return@forEachIndexed
            val pcm = decode(ctx, v.uri, s.trimStartMs, s.durationMs.toLong(), stop) ?: return@forEachIndexed
            any = true
            val at = (p.startOf(i).toLong() * RATE / 1000).toInt(); val n = min(pcm.size / 2, total - at); val ramp = RATE / 50f
            for (k in 0 until n) { val g = min(1f, min(k / ramp, (n - k) / ramp)); bus[2 * (at + k)] += pcm[2 * k] * g; bus[2 * (at + k) + 1] += pcm[2 * k + 1] * g }
        }
        if (!any) return null
        return ShortArray(bus.size) { val x = bus[it]; ((if (abs(x) < .85f) x else x.compareTo(0f) * (.85f + .15f * kotlin.math.tanh((abs(x) - .85f) / .15f))) * 32700).toInt().toShort() }
    }

    fun beats(ctx: Context, uri: String, startMs: Long, lengthMs: Long): BeatInfo {
        val pcm = decode(ctx, uri, startMs, lengthMs.coerceAtLeast(12_000)) ?: return BeatInfo(0f, 0f, emptyList())
        val r = BeatDetector.analyze(FloatArray(pcm.size / 4) { (pcm[4 * it] + pcm[4 * it + 1]) * .5f }, RATE / 2)
        // A track shorter than the reel repeats in the mix, so its beats repeat with it.
        val len = (pcm.size / 2 * 1000L / RATE).toInt()
        return if (r.beatsMs.isEmpty() || len < 1000) r else r.copy(beatsMs = (0..(lengthMs / len).toInt()).flatMap { k -> r.beatsMs.map { it + k * len } })
    }

    class Encoded(val format: MediaFormat, val samples: List<Pair<ByteBuffer, MediaCodec.BufferInfo>>)

    fun encode(pcm: ShortArray, bitrate: Int, stop: () -> Boolean): Encoded {
        val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC); setInteger(MediaFormat.KEY_BIT_RATE, bitrate); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); c.start()
        val list = ArrayList<Pair<ByteBuffer, MediaCodec.BufferInfo>>(); var fmt: MediaFormat? = null
        var at = 0; var inDone = false; val info = MediaCodec.BufferInfo()
        try {
            while (true) {
                if (stop()) throw ExportCancelled()
                if (!inDone) {
                    val i = c.dequeueInputBuffer(5000)
                    if (i >= 0) {
                        val b = c.getInputBuffer(i)!!.order(ByteOrder.nativeOrder()); val n = min(b.capacity() / 4 * 2, pcm.size - at)
                        val pts = at / 2 * 1_000_000L / RATE
                        if (n <= 0) { c.queueInputBuffer(i, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { b.asShortBuffer().put(pcm, at, n); c.queueInputBuffer(i, 0, n * 2, pts, 0); at += n }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 5000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) fmt = c.outputFormat
                if (o < 0) continue
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    val src = c.getOutputBuffer(o)!!; src.position(info.offset); src.limit(info.offset + info.size)
                    val copy = ByteBuffer.allocateDirect(info.size); copy.put(src); copy.flip()
                    list += copy to MediaCodec.BufferInfo().apply { set(0, info.size, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()) }
                }
                c.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        } finally { runCatching { c.stop() }; c.release() }
        return Encoded(fmt!!, list)
    }
}
