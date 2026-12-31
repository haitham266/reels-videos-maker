package com.jewelreels.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.jewelreels.core.*
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.max

/** Off-screen frames from the real engine: template previews, project covers, reel covers. */
object Stills {
    private val gl = Executors.newSingleThreadExecutor { Thread(it, "stills") }.asCoroutineDispatcher()
    private val lock = Mutex()

    suspend fun frames(ctx: Context, p: Project, times: List<Float>, shortSide: Int): List<Bitmap> = lock.withLock {
        withContext(gl) {
            val k = shortSide.toFloat() / minOf(p.width, p.height)
            val w = max(16, (p.width * k).toInt()); val h = max(16, (p.height * k).toInt())
            val egl = Egl(); egl.offscreen()
            val r = FrameRenderer(ctx, w, h, false, max(720, shortSide * 2)); val out = Fbo(w, h, false)
            try { times.map { r.render(p, it, out); out.read() } } finally { out.release(); r.release(); egl.release() }
        }
    }

    private val demo = listOf("ring", "emerald", "bangles", "rose", "pearls")
    private fun demoMedia(t: Template): List<MediaRef> {
        val first = when { "bracelet" in t.categories && "ring" !in t.categories -> "bangles"; "rose_gold" in t.categories -> "rose"; "pearl" in t.categories || "earring" in t.categories -> "pearls"
            "gemstone" in t.categories || "necklace" in t.categories -> "emerald"; else -> "ring" }
        val focus = mapOf("ring" to Pt(.5f, .19f), "emerald" to Pt(.5f, .64f), "bangles" to Pt(.5f, .55f), "rose" to Pt(.52f, .4f), "pearls" to Pt(.5f, .5f))
        return (listOf(first) + demo.filter { it != first }).take(max(1, minOf(t.maxMedia, max(t.slots, 3)))).mapIndexed { i, n ->
            val b = n == "bangles"
            MediaRef("file:///android_asset/demo/$n.jpg", MediaKind.IMAGE, if (b) 1500 else 1200, if (b) 1200 else 1500, focus = focus.getValue(n), highlights = listOf(focus.getValue(n)), score = 1f - i * .1f, name = n)
        }
    }

    fun demoProject(t: Template, b: BrandKit): Project = TemplateEngine.build(
        t, demoMedia(t), if (b.name.isBlank()) b.copy(name = "JEWEL", autoApply = true) else b.copy(autoApply = true),
        ProductInfo(name = "اسم القطعة", collection = "مجموعتك", tagline = "تفاصيل تليق بكِ"), id = "demo-${t.id}",
    )

    /** Small looping frames for the template grid, rendered once and cached. */
    suspend fun templateFrames(ctx: Context, t: Template, b: BrandKit): List<File> {
        val dir = File(ctx.cacheDir, "tpl/${t.id}-${t.hashCode()}-${b.hashCode()}")
        val files = (0 until 8).map { File(dir, "$it.jpg") }
        if (files.all { it.exists() }) return files
        val p = demoProject(t, b)
        val list = frames(ctx, p, List(8) { p.durationMs * (it + .55f) / 8f }, 216)
        dir.mkdirs()
        list.forEachIndexed { i, bmp -> files[i].outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 84, it) }; bmp.recycle() }
        return files
    }
}

object Analyzer {
    data class Result(val media: MediaRef, val tone: MetalTone, val soft: Boolean)

    fun analyze(ctx: Context, uri: Uri): Result {
        val s = uri.toString()
        val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment ?: ""
        val video = ctx.contentResolver.getType(uri)?.startsWith("video/") ?: name.endsWith(".mp4", true)
        if (!video) {
            val bmp = Images.decode(ctx, s, 256)
            val (w, h) = Images.size(ctx, uri)
            val r = report(bmp); bmp.recycle()
            return Result(MediaRef(s, MediaKind.IMAGE, w, h, focus = r.focus, highlights = r.highlights, score = r.score, hash = r.hash, name = name), r.tone, r.sharpness < .16f)
        }
        val m = MediaMetadataRetriever()
        try {
            try { m.setDataSource(ctx, uri) } catch (e: Exception) { throw MissingMediaException(MediaRef(s, name = name), e) }
            val dur = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            val n = (dur / 700).toInt().coerceIn(3, 14)
            val list = (0 until n).mapNotNull { i ->
                val at = dur * (2 * i + 1) / (2 * n)
                m.getScaledFrameAtTime(at * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 256, 256)?.let { b -> val r = report(b); val a = b.width to b.height; b.recycle(); Triple(at, r, a) }
            }
            if (list.isEmpty()) throw MissingMediaException(MediaRef(s, name = name))
            // The best stretch: sharp frames whose neighbours are sharp and similar, so not a shake or a cut.
            val best = list.indices.maxBy { i ->
                val near = listOfNotNull(list.getOrNull(i - 1), list.getOrNull(i + 1))
                list[i].second.score + .5f * near.map { it.second.score }.average().toFloat() - near.sumOf { java.lang.Long.bitCount(it.second.hash xor list[i].second.hash) }.toFloat() / 64f / max(1, near.size) * .5f
            }
            val (at, r, size) = list[best]
            val start = (at - 1200).coerceIn(0, max(0, dur - 2500))
            return Result(MediaRef(s, MediaKind.VIDEO, size.first, size.second, dur, r.focus, emptyList(), r.score, start, r.hash, name), r.tone, r.sharpness < .14f)
        } finally { m.release() }
    }

    private fun report(b: Bitmap): ImageReport {
        val a = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false)
        val px = IntArray(a.width * a.height); a.getPixels(px, 0, a.width, 0, 0, a.width, a.height)
        return MediaScorer.analyze(px, a.width, a.height)
    }
}
