package com.jewelreels.app.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import com.jewelreels.core.Project
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class ExportCancelled : Exception("cancelled")
class NoSpaceException(val needMb: Long) : IOException("need $needMb MB")
class InvalidOutputException(msg: String) : IOException(msg)

data class ExportOptions(val shortSide: Int = 1080, val fps: Int = 30, val hevc: Boolean = false, val mbps: Float = 0f, val audioKbps: Int = 192) {
    fun size(p: Project): Pair<Int, Int> {
        val k = shortSide.toFloat() / min(p.width, p.height)
        fun even(v: Float) = Math.round(v / 2) * 2
        return even(p.width * k) to even(p.height * k)
    }
    fun videoBitrate(p: Project): Int {
        if (mbps > 0) return (mbps * 1_000_000).toInt()
        val (w, h) = size(p)
        return (w.toLong() * h * fps * (if (hevc) .13f else .21f)).toInt().coerceIn(3_000_000, 90_000_000)
    }
    fun estimateBytes(p: Project): Long = (videoBitrate(p) + audioKbps * 1000L) * p.durationMs / 8000
}

object Exporter {
    private fun mime(hevc: Boolean) = if (hevc) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC

    /** What this phone's encoder really accepts. */
    fun supported(w: Int, h: Int, fps: Int, hevc: Boolean): Boolean = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { c ->
        c.isEncoder && c.supportedTypes.any { it.equals(mime(hevc), true) } && c.getCapabilitiesForType(mime(hevc)).let {
            MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface in it.colorFormats && runCatching { it.videoCapabilities.areSizeAndRateSupported(w, h, fps.toDouble()) || (fps <= 30 && it.videoCapabilities.isSizeSupported(w, h)) }.getOrDefault(false)
        }
    }

    /** Renders every frame at full quality and returns a checked MP4. Progress is frames written / frames total. */
    fun export(ctx: Context, p: Project, opt: ExportOptions, out: File, stop: () -> Boolean, freeBytes: () -> Long = { out.parentFile!!.usableSpace }, progress: (Float) -> Unit): File {
        val (w, h) = opt.size(p)
        val need = opt.estimateBytes(p) * 22 / 10 + 40_000_000 // working file, gallery copy, headroom
        if (freeBytes() < need) throw NoSpaceException(need / 1_000_000)
        if (!supported(w, h, opt.fps, opt.hevc)) throw IOException("encoder does not support ${w}x$h@${opt.fps}")
        var egl: Egl? = null; var enc: MediaCodec? = null; var mux: MediaMuxer? = null; var ren: FrameRenderer? = null; var started = false
        var ok = false
        try {
            val audio = Audio.mix(ctx, p, stop)?.let { Audio.encode(it, opt.audioKbps * 1000, stop) }
            if (stop()) throw ExportCancelled()
            val f = MediaFormat.createVideoFormat(mime(opt.hevc), w, h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, opt.videoBitrate(p)); setInteger(MediaFormat.KEY_FRAME_RATE, opt.fps); setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709); setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED); setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }
            enc = MediaCodec.createEncoderByType(mime(opt.hevc))
            enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val input = enc.createInputSurface()
            egl = Egl().also { it.window(input) }
            enc.start()
            mux = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            ren = FrameRenderer(ctx, w, h, true, (max(w, h) * 1.7f).toInt().coerceIn(2048, 4096))
            val info = MediaCodec.BufferInfo(); var vt = -1; var at = -1; var ai = 0
            val frames = (p.durationMs.toLong() * opt.fps / 1000).toInt().coerceAtLeast(1)
            var written = 0

            fun audioUntil(us: Long) { val a = audio ?: return; while (ai < a.samples.size && a.samples[ai].second.presentationTimeUs <= us) { val (b, i) = a.samples[ai++]; mux.writeSampleData(at, b, i) } }
            fun drain(end: Boolean) {
                val limit = System.nanoTime() + 20_000_000_000L
                while (true) {
                    val o = enc.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                    if (o == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end) return; if (System.nanoTime() > limit) throw IOException("encoder stalled"); if (stop()) throw ExportCancelled(); continue }
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { vt = mux.addTrack(enc.outputFormat); audio?.let { at = mux.addTrack(it.format) }; mux.start(); started = true; continue }
                    if (o < 0) continue
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0) {
                        val b = enc.getOutputBuffer(o)!!; b.position(info.offset); b.limit(info.offset + info.size)
                        audioUntil(info.presentationTimeUs); mux.writeSampleData(vt, b, info)
                        written++; progress(written.toFloat() / frames)
                    }
                    enc.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
            for (i in 0 until frames) {
                if (stop()) throw ExportCancelled()
                if (i % 60 == 59 && freeBytes() < 30_000_000) throw NoSpaceException(need / 1_000_000)
                ren.render(p, i * 1000f / opt.fps, null)
                egl.time(i * 1_000_000_000L / opt.fps)
                check(egl.swap()) { "swap" }
                drain(false)
            }
            enc.signalEndOfInputStream(); drain(true); audioUntil(Long.MAX_VALUE)
            mux.stop(); started = false
            ok = true
        } finally {
            runCatching { ren?.release() }; runCatching { enc?.stop() }; runCatching { enc?.release() }; runCatching { egl?.release() }
            if (started) runCatching { mux?.stop() }
            runCatching { mux?.release() }
            if (!ok) out.delete()
        }
        try { verify(out, w, h, p.durationMs) } catch (e: Exception) { out.delete(); throw e }
        return out
    }

    /** Success is only reported for a file a player can open. */
    fun verify(f: File, w: Int, h: Int, ms: Int) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(f.path)
            fun n(k: Int) = r.extractMetadata(k)?.toIntOrNull() ?: 0
            val rw = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH); val rh = n(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT); val d = n(MediaMetadataRetriever.METADATA_KEY_DURATION)
            if (rw != w || rh != h) throw InvalidOutputException("size ${rw}x$rh")
            if (abs(d - ms) > 400) throw InvalidOutputException("duration $d of $ms")
            if (r.getFrameAtTime(ms * 500L) == null) throw InvalidOutputException("no decodable frame")
        } finally { r.release() }
    }
}
