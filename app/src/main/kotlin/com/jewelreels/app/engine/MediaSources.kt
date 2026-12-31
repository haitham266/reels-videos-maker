package com.jewelreels.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.opengl.GLES11Ext
import android.opengl.GLES30.glDeleteTextures
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import com.jewelreels.core.MediaRef
import java.io.IOException
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.math.max

/** The original file can no longer be read: it was deleted or access was revoked. */
class MissingMediaException(val media: MediaRef?, cause: Throwable? = null) : IOException("missing: ${media?.name}", cause)

object Images {
    private const val ASSET = "file:///android_asset/"

    /** Bounded decode with EXIF rotation applied; a 108 MP photo never enters memory at full size. */
    fun decode(ctx: Context, uri: String, maxDim: Int): Bitmap = try {
        val src = if (uri.startsWith(ASSET)) ImageDecoder.createSource(ctx.assets, uri.removePrefix(ASSET)) else ImageDecoder.createSource(ctx.contentResolver, Uri.parse(uri))
        ImageDecoder.decodeBitmap(src) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
            val big = max(info.size.width, info.size.height)
            if (big > maxDim) {
                val k = maxDim.toFloat() / big
                d.setTargetSize(max(1, (info.size.width * k).toInt()), max(1, (info.size.height * k).toInt()))
            }
        }.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
    } catch (e: IOException) { throw MissingMediaException(null, e) } catch (e: SecurityException) { throw MissingMediaException(null, e) }

    fun size(ctx: Context, uri: Uri): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        return o.outWidth to o.outHeight
    }

    fun setSource(ctx: Context, x: MediaExtractor, uri: String) {
        if (uri.startsWith(ASSET)) ctx.assets.openFd(uri.removePrefix(ASSET)).use { x.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        else x.setDataSource(ctx, Uri.parse(uri), null)
    }
}

/** Frame-accurate forward decoder. The same class feeds the preview and the export, so both show the same frame. */
class VideoSource(ctx: Context, private val media: MediaRef, private val oes: Program, maxSide: Int) {
    private val x = MediaExtractor()
    private val codec: MediaCodec
    private val texId: Int
    private val st: SurfaceTexture
    private val surface: Surface
    private val arrived = Semaphore(0)
    private val info = MediaCodec.BufferInfo()
    private val matrix = FloatArray(16)
    private val target: Fbo
    private var shown = Long.MIN_VALUE
    private var held = -1
    private var heldPts = 0L
    private var inputDone = false
    private var outputDone = false
    private var ready = false
    private var lastUs = 0L
    val tex get() = target.tex

    init {
        try {
            Images.setSource(ctx, x, media.uri)
        } catch (e: Exception) { x.release(); throw MissingMediaException(media, e) }
        val track = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("video/") } ?: throw IOException("no video track")
        x.selectTrack(track)
        val f = x.getTrackFormat(track)
        val rot = if (f.containsKey(MediaFormat.KEY_ROTATION)) f.getInteger(MediaFormat.KEY_ROTATION) else 0
        var w = f.getInteger(MediaFormat.KEY_WIDTH); var h = f.getInteger(MediaFormat.KEY_HEIGHT)
        if (rot % 180 != 0) { val t = w; w = h; h = t }
        val k = (maxSide.toFloat() / max(w, h)).coerceAtMost(1f)
        if (Build.VERSION.SDK_INT >= 31 && f.containsKey(MediaFormat.KEY_COLOR_TRANSFER) && f.getInteger(MediaFormat.KEY_COLOR_TRANSFER).let { it == MediaFormat.COLOR_TRANSFER_HLG || it == MediaFormat.COLOR_TRANSFER_ST2084 })
            f.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        if (f.containsKey(MediaFormat.KEY_DURATION)) lastUs = f.getLong(MediaFormat.KEY_DURATION) - 70_000
        texId = GlUtil.external()
        st = SurfaceTexture(texId)
        st.setOnFrameAvailableListener({ arrived.release() }, callbacks)
        surface = Surface(st)
        target = Fbo(max(2, (w * k).toInt()), max(2, (h * k).toInt()), true)
        codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(f, surface, null, 0)
        codec.start()
    }

    /** Shows the last frame at or before [ms]. Past the end of the clip its last frame stays. */
    fun seekTo(ms: Long) {
        val us = if (lastUs > 0) ms.times(1000).coerceIn(0, lastUs) else ms * 1000
        val back = shown != Long.MIN_VALUE && us < shown - 1_000
        if (back || (!outputDone && us > max(shown, 0L) + 1_500_000)) {
            if (held >= 0) { codec.releaseOutputBuffer(held, false); held = -1 }
            x.seekTo(us, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            codec.flush()
            inputDone = false; outputDone = false; shown = Long.MIN_VALUE
        }
        var changed = false
        val deadline = System.nanoTime() + 4_000_000_000L
        while (true) {
            if (held < 0) {
                if (outputDone) break
                held = pull()
                if (held < 0) {
                    if (System.nanoTime() > deadline) break
                    continue
                }
                heldPts = info.presentationTimeUs
            }
            // Before anything was shown even a later first frame is better than an empty screen.
            if (heldPts > us && (ready || changed) && shown != Long.MIN_VALUE) break
            val far = heldPts < us - 120_000 && !outputDone
            codec.releaseOutputBuffer(held, !far); held = -1
            if (!far) {
                if (arrived.tryAcquire(1500, TimeUnit.MILLISECONDS)) { st.updateTexImage(); changed = true }
                shown = heldPts
                if (heldPts > us) break
            }
        }
        if (changed) {
            st.getTransformMatrix(matrix)
            target.bind()
            oes.use().f("uFlip", 1f).matrix("uTexMatrix", matrix).tex("uTex", texId, GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
            GlUtil.draw(); target.done(); ready = true
        }
    }

    private fun pull(): Int {
        if (!inputDone) {
            val i = codec.dequeueInputBuffer(0)
            if (i >= 0) {
                val n = x.readSampleData(codec.getInputBuffer(i)!!, 0)
                if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                else { codec.queueInputBuffer(i, 0, n, x.sampleTime, 0); x.advance() }
            }
        }
        val o = codec.dequeueOutputBuffer(info, 5_000)
        if (o < 0) return -1
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
            outputDone = true
            if (info.size == 0) { codec.releaseOutputBuffer(o, false); return -1 }
        }
        return o
    }

    fun release() {
        runCatching { codec.stop() }; codec.release(); x.release(); surface.release(); st.release(); target.release()
        glDeleteTextures(1, intArrayOf(texId), 0)
    }

    private companion object {
        val callbacks by lazy { Handler(HandlerThread("video-frames").apply { start() }.looper) }
    }
}
