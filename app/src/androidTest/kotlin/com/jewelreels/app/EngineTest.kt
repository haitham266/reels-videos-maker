package com.jewelreels.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jewelreels.app.data.AppDb
import com.jewelreels.app.data.ProjectRepo
import com.jewelreels.app.engine.*
import com.jewelreels.app.export.ExportService
import com.jewelreels.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import kotlin.math.abs

object TestData {
    val ins get() = InstrumentationRegistry.getInstrumentation()
    val c: Context get() = ins.targetContext
    val evidence get() = File(c.getExternalFilesDir(null), "evidence").apply { mkdirs() }

    /** Puts a real entry in the phone's gallery, as if it had been shot there. */
    fun gallery(name: String, mime: String, write: (java.io.OutputStream) -> Unit): Uri {
        val v = mime.startsWith("video"); val au = mime.startsWith("audio")
        val base = if (v) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else if (au) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val u = c.contentResolver.insert(base, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name); put(MediaStore.MediaColumns.MIME_TYPE, mime) })!!
        c.contentResolver.openOutputStream(u)!!.use(write); return u
    }
    fun photos() = listOf("ring", "emerald", "bangles", "rose", "pearls").map { n -> gallery("$n-${System.nanoTime()}.jpg", "image/jpeg") { o -> c.assets.open("demo/$n.jpg").use { it.copyTo(o) } } }
    fun clips() = listOf("clip1", "clip2", "clip3").map { n -> gallery("$n-${System.nanoTime()}.mp4", "video/mp4") { o -> ins.context.assets.open("$n.mp4").use { it.copyTo(o) } } }
    fun music() = gallery("beat120-${System.nanoTime()}.m4a", "audio/mp4") { o -> ins.context.assets.open("beat120.m4a").use { it.copyTo(o) } }
    fun logo(): String {
        val b = Bitmap.createBitmap(600, 420, Bitmap.Config.ARGB_8888); val k = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE4BE72.toInt(); style = Paint.Style.STROKE; strokeWidth = 12f }
        val path = android.graphics.Path().apply { moveTo(200f, 60f); lineTo(400f, 60f); lineTo(470f, 140f); lineTo(300f, 330f); lineTo(130f, 140f); close(); moveTo(130f, 140f); lineTo(470f, 140f) }
        k.drawPath(path, p); p.style = Paint.Style.FILL; p.textSize = 60f; p.textAlign = Paint.Align.CENTER; k.drawText("MY STORE", 300f, 405f, p)
        return File(c.filesDir, "logo-test.png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }.path
    }
}

@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class EngineTest {
    private val c get() = TestData.c
    private lateinit var templates: List<Template>
    private val product = ProductInfo(name = "خاتم سوليتير", tagline = "تفاصيل صغيرة تصنع حضوراً استثنائياً", collection = "مجموعة الشتاء", price = "١٢٥٠", currency = "ريال")

    @Before fun load() { templates = c.assets.list("templates")!!.sorted().map { n -> TemplateIO.parse(c.assets.open("templates/$n").bufferedReader().readText()) } }
    private fun t(id: String) = templates.first { it.id == id }
    private fun brand() = BrandKit(name = "متجري", whatsapp = "777 000 000", slogan = "بريق يرافق أجمل لحظاتك", logoPath = TestData.logo())
    private fun demo(id: String = "mens_edge") = Stills.demoProject(t(id), brand())
    private fun save(b: Bitmap, name: String) = File(TestData.evidence, name).outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }

    /** Section 25: 5 photos + 3 clips, template, 15 s, reorder, new motion, logo, Arabic text, audio, save, reopen, 1080x1920 MP4, another version. */
    @Test fun a_acceptance_full_reel(): Unit = runBlocking {
        val uris = TestData.photos() + TestData.clips()
        val media = uris.map { Analyzer.analyze(c, it).media }
        assertEquals(5, media.count { it.kind == MediaKind.IMAGE }); assertEquals(3, media.count { it.kind == MediaKind.VIDEO })
        assertTrue("rotated clip is portrait", media.last().let { it.height > it.width })
        val music = TestData.music()
        var p = TemplateEngine.build(t("gulf_glamour"), media, brand(), product, "accept", durationMs = 15000)
        assertEquals("all 8 files are used", 8, p.scenes.mapNotNull { it.media?.uri }.toSet().size)
        p = p.copy(music = MusicTrack(music.toString(), "beat"))
        val beats = Audio.beats(c, music.toString(), 0, 15000)
        assertEquals(120f, beats.bpm, 2f)
        p = Timeline.snapToBeats(p, beats.beatsMs)
        val first = p.scenes[1].id
        p = Timeline.replaceScenes(p, p.scenes.toMutableList().apply { add(3, removeAt(1)) }); assertEquals(first, p.scenes[3].id)
        p = p.copy(scenes = p.scenes.mapIndexed { i, s -> if (i == 0) s.copy(motion = Motion(MotionType.MACRO)) else s })
        assertTrue(p.texts.any { it.text == product.tagline }); assertNotNull(p.logo)

        val db = Room.inMemoryDatabaseBuilder(c, AppDb::class.java).build()
        val repo = ProjectRepo(db.projects(), c); repo.save(p)
        val back = repo.load("accept")!!; assertEquals(p, back.copy(updatedAt = p.updatedAt)); db.close()

        val marks = back.scenes.indices.map { back.startOf(it) + back.scenes[it].durationMs * .6f }
        val frames = Stills.frames(c, back, marks, 270)
        val out = File(c.cacheDir, "accept.mp4"); var last = 0f; var steps = 0
        val fps = 24
        val t0 = System.nanoTime()
        Exporter.export(c, back, ExportOptions(1080, fps), out, { false }) { assertTrue(it >= last); last = it; steps++ }
        println("EXPORT_SECONDS ${(System.nanoTime() - t0) / 1e9}")
        assertEquals(1f, last, .001f); assertEquals(15 * fps, steps)
        val r = MediaMetadataRetriever().apply { setDataSource(out.path) }
        assertEquals("1080", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)); assertEquals("1920", r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
        val x = MediaExtractor().apply { setDataSource(out.path) }
        assertEquals(setOf("video/avc", "audio/mp4a-latm"), (0 until x.trackCount).map { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME) }.toSet()); x.release()
        // Preview frame and exported frame are the same picture.
        marks.forEachIndexed { i, ms ->
            val e = r.getScaledFrameAtTime((ms * 1000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST, 270, 480)!!
            assertTrue("frame $i differs by ${diff(frames[i], e)}", diff(frames[i], e) < 16)
        }
        r.release()
        out.copyTo(File(TestData.evidence, "acceptance.mp4"), true)
        val uri = ExportService.save(c, out, "JewelReel_test_${System.nanoTime()}.mp4")
        MediaMetadataRetriever().apply { setDataSource(c, uri); assertNotNull(getFrameAtTime(3_000_000)); release() }
        out.delete()

        val v = Variator.vary(back, 77, "other")
        assertEquals(back.durationMs, v.durationMs); assertNotEquals(back.scenes.map { it.motion.type }, v.scenes.map { it.motion.type })
    }

    private fun diff(a: Bitmap, b: Bitmap): Double {
        val x = Bitmap.createScaledBitmap(a, 54, 96, true); val y = Bitmap.createScaledBitmap(b, 54, 96, true); var s = 0.0
        for (j in 0 until 96) for (i in 0 until 54) { val p = x.getPixel(i, j); val q = y.getPixel(i, j); s += abs(Color.red(p) - Color.red(q)) + abs(Color.green(p) - Color.green(q)) + abs(Color.blue(p) - Color.blue(q)) }
        return s / (54 * 96 * 3)
    }

    @Test fun b_every_template_renders(): Unit = runBlocking {
        val w = 108; val h = 192; val cols = 8
        val sheet = Bitmap.createBitmap(w * cols * 2, h * ((templates.size + 1) / 2), Bitmap.Config.ARGB_8888); val k = Canvas(sheet)
        templates.forEachIndexed { n, tp ->
            val p = Stills.demoProject(tp, brand())
            val f = Stills.frames(c, p, List(cols) { p.durationMs * (it + .55f) / cols }, w)
            assertTrue("${tp.id} is not blank", f.any { b -> (0 until 40).map { b.getPixel(it * 2 + 10, it * 4 + 10) }.toSet().size > 8 })
            f.forEachIndexed { i, b -> k.drawBitmap(b, ((n % 2) * cols + i) * w.toFloat(), (n / 2) * h.toFloat(), null) }
        }
        save(sheet, "templates.jpg")
    }

    @Test fun c_arabic_text_is_shaped_and_rtl() {
        val sheet = Bitmap.createBitmap(1080, 1500, Bitmap.Config.ARGB_8888); val k = Canvas(sheet); k.drawColor(0xFF14110E.toInt()); var y = 10f
        FontKey.entries.forEachIndexed { i, f ->
            val im = Overlays.text(c, TextLayer("t", "لأنكِ تستحقين الأجمل ١٢٥٠ Gold", 0, 1, TextStyle.entries[i % 5], f, .062f), 1080, 1920, "#D9B777")
            assertTrue(im.rtl); assertEquals(5, im.words.size)
            if (f != FontKey.CINZEL) assertTrue("first word is on the right", im.words[0].centerX() > im.words[1].centerX())
            // Joined letters are narrower than the same letters drawn apart.
            val pt = Paint().apply { typeface = Overlays.face(c, f, "ت"); textSize = 100f }
            assertTrue(pt.measureText("تستحقين") < "تستحقين".sumOf { pt.measureText(it.toString()).toDouble() } * .92)
            k.drawBitmap(im.bitmap, 540f - im.bitmap.width / 2f, y, null); y += im.bitmap.height
        }
        save(sheet, "arabic.jpg")
    }

    @Test fun d_no_space_is_reported_before_work() {
        val out = File(c.cacheDir, "x.mp4")
        try { Exporter.export(c, demo(), ExportOptions(720), out, { false }, { 1_000_000 }) {}; fail() } catch (e: NoSpaceException) { assertTrue(e.needMb > 40) }
        assertFalse(out.exists())
    }

    @Test fun e_cancel_removes_the_partial_file() {
        val out = File(c.cacheDir, "y.mp4"); var n = 0
        try { Exporter.export(c, Timeline.withDuration(demo(), 3000), ExportOptions(270, 24), out, { n > 5 }) { n++ }; fail() } catch (e: ExportCancelled) { }
        assertTrue(n > 5); assertFalse(out.exists())
    }

    @Test fun f_deleted_photo_is_named_and_preview_survives(): Unit = runBlocking {
        val u = TestData.photos().first(); val m = Analyzer.analyze(c, u).media
        val p = TemplateEngine.build(t("clean_white"), listOf(m), BrandKit(), product, "gone", durationMs = 4000)
        c.contentResolver.delete(u, null, null)
        val out = File(c.cacheDir, "z.mp4")
        try { Exporter.export(c, p, ExportOptions(270, 24), out, { false }) {}; fail() } catch (e: MissingMediaException) { assertEquals(m.name, e.media?.name) }
        assertFalse(out.exists()); assertEquals(1, Stills.frames(c, p, listOf(1000f), 120).size)
    }

    @Test fun g_very_large_photo(): Unit = runBlocking {
        val b = Bitmap.createBitmap(9000, 7000, Bitmap.Config.RGB_565); Canvas(b).apply { drawColor(0xFF402010.toInt()); drawCircle(6000f, 2500f, 900f, Paint().apply { color = 0xFFFFD070.toInt() }) }
        val u = TestData.gallery("huge-${System.nanoTime()}.jpg", "image/jpeg") { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle()
        val r = Analyzer.analyze(c, u); assertEquals(9000, r.media.width); assertEquals(6000f / 9000, r.media.focus.x, .12f)
        val p = TemplateEngine.build(t("hook_two_seconds"), listOf(r.media), BrandKit(), product, "huge", durationMs = 3000)
        val out = File(c.cacheDir, "h.mp4"); Exporter.export(c, p, ExportOptions(270, 24), out, { false }) {}; assertTrue(out.length() > 10_000); out.delete(); Unit
    }

    @Test fun h_other_sizes_rates_and_silence() {
        for ((w, h) in listOf(1080 to 1080, 1920 to 1080, 1080 to 1350)) {
            val p = Timeline.withDuration(demo("beat_flash"), 2500).copy(width = w, height = h); val out = File(c.cacheDir, "s.mp4")
            Exporter.export(c, p, ExportOptions(360, 30), out, { false }) {}; val x = MediaExtractor().apply { setDataSource(out.path) }; assertEquals(1, x.trackCount); x.release(); out.delete()
        }
    }

    /** Hue and saturation shift of the gold, and likeness of shape, between the original photo and a finished frame. */
    private fun compare(src: Bitmap, out: Bitmap, m: MediaRef): Triple<Double, Double, Double> {
        val asp = out.width.toFloat() / out.height; val ma = src.width.toFloat() / src.height
        val cam = Camera.clampCover(Camera.evaluate(Motion(MotionType.STATIC), .5f, 1f, m.focus, emptyList()), asp, ma); val (w, h) = Camera.coverSize(asp, ma)
        var hue = 0.0; var n = 0; var s0 = 0.0; var s1 = 0.0; val a = ArrayList<Double>(); val b = ArrayList<Double>(); val x = FloatArray(3); val y = FloatArray(3)
        for (j in 4 until out.height - 4 step 3) for (i in 4 until out.width - 4 step 3) {
            val u = cam.cx + ((i + .5f) / out.width - .5f) * asp / (w * cam.zoom); val v = cam.cy + ((j + .5f) / out.height - .5f) / (h * cam.zoom)
            val p = src.getPixel((u * src.width).toInt().coerceIn(0, src.width - 1), (v * src.height).toInt().coerceIn(0, src.height - 1)); val q = out.getPixel(i, j)
            fun y(v: Int) = .299 * Color.red(v) + .587 * Color.green(v) + .114 * Color.blue(v)
            a += y(p); b += y(q)
            Color.colorToHSV(p, x); Color.colorToHSV(q, y)
            if (x[0] in 25f..60f && x[1] > .4f && x[2] > .35f && y[2] > .2f) { hue += ((y[0] - x[0] + 540) % 360) - 180; s0 += x[1]; s1 += y[1]; n++ }
        }
        assertTrue("gold pixels: $n", n > 200)
        val ma0 = a.average(); val mb = b.average(); var ab = 0.0; var aa = 0.0; var bb = 0.0
        for (k in a.indices) { ab += (a[k] - ma0) * (b[k] - mb); aa += (a[k] - ma0) * (a[k] - ma0); bb += (b[k] - mb) * (b[k] - mb) }
        return Triple(hue / n, s1 / s0, ab / Math.sqrt(aa * bb))
    }

    /** Decodes one frame with the colour matrix written in the file. The platform thumbnail reader ignores it on the emulator. */
    private fun frame709(f: File, us: Long): Bitmap {
        val x = MediaExtractor().apply { setDataSource(f.path) }; val t = (0 until x.trackCount).first { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("video/") }; x.selectTrack(t)
        val fmt = x.getTrackFormat(t); assertEquals(MediaFormat.COLOR_STANDARD_BT709, fmt.getInteger(MediaFormat.KEY_COLOR_STANDARD))
        fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, android.media.MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
        val d = android.media.MediaCodec.createDecoderByType("video/avc"); d.configure(fmt, null, null, 0); d.start(); val info = android.media.MediaCodec.BufferInfo()
        while (true) {
            val i = d.dequeueInputBuffer(10_000)
            if (i >= 0) { val n = x.readSampleData(d.getInputBuffer(i)!!, 0); if (n < 0) d.queueInputBuffer(i, 0, 0, 0, 4) else { d.queueInputBuffer(i, 0, n, x.sampleTime, 0); x.advance() } }
            val o = d.dequeueOutputBuffer(info, 10_000); if (o < 0) continue
            if (info.presentationTimeUs < us - 20_000) { d.releaseOutputBuffer(o, false); continue }
            val im = d.getOutputImage(o)!!; val (yp, up, vp) = im.planes; val w = im.cropRect.width() / 2; val h = im.cropRect.height() / 2
            fun at(p: android.media.Image.Plane, a: Int, b: Int) = p.buffer.get(b * p.rowStride + a * p.pixelStride).toInt() and 255
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            for (j in 0 until h) for (k in 0 until w) {
                val y = 1.164 * ((at(yp, 2 * k, 2 * j) + at(yp, 2 * k + 1, 2 * j) + at(yp, 2 * k, 2 * j + 1) + at(yp, 2 * k + 1, 2 * j + 1)) / 4.0 - 16); val u = at(up, k, j) - 128; val v = at(vp, k, j) - 128
                b.setPixel(k, j, Color.rgb((y + 1.793 * v).toInt().coerceIn(0, 255), (y - .213 * u - .533 * v).toInt().coerceIn(0, 255), (y + 2.112 * u).toInt().coerceIn(0, 255)))
            }
            im.close(); d.stop(); d.release(); x.release(); return b
        }
    }

    /** Known metal colours go in, and the same colours must come out of the MP4. */
    @Test fun i0_file_keeps_exact_metal_colours() {
        val cols = listOf("yellow gold" to "#C8962E", "dark gold" to "#825F1E", "rose gold" to "#B97A62", "white gold" to "#A8ACB0", "emerald" to "#0F7A48")
        val report = StringBuilder("metal wanted inFile\n"); var worst = 0
        cols.forEach { (n, hex) ->
            val p = Project("c", "c", scenes = listOf(Scene("a", null, 600, bg = Background(BgPattern.GRADIENT, hex, hex)))); val out = File(c.cacheDir, "c.mp4")
            Exporter.export(c, p, ExportOptions(360, 24), out, { false }) {}
            val b = frame709(out, 300_000); out.delete(); val w = Color.parseColor(hex); var r = 0; var g = 0; var l = 0
            for (j in 0 until 20) for (i in 0 until 20) { val q = b.getPixel(b.width / 2 + i, b.height / 2 + j); r += Color.red(q); g += Color.green(q); l += Color.blue(q) }
            r /= 400; g /= 400; l /= 400; report.append("$n $hex #%02X%02X%02X\n".format(r, g, l)); worst = maxOf(worst, abs(r - Color.red(w)), abs(g - Color.green(w)), abs(l - Color.blue(w)))
        }
        File(TestData.evidence, "colours.txt").writeText(report.toString()); assertTrue("$worst of 255\n$report", worst <= 5)
    }

    // The emulator's software encoder rounds chroma down by up to one step, which on thin dark gold reads as 2-3 degrees; hence the wider limit for the file.
    @Test fun i_gold_colour_and_shape_stay_true(): Unit = runBlocking {
        val report = StringBuilder("photo look hueShiftDeg saturationRatio shapeLikeness\n")
        val fx = mapOf(Fx.LIGHT_SWEEP to .8f, Fx.METAL_SHINE to .6f, Fx.GLINT to .5f, Fx.BLOOM to .3f, Fx.RIM_LIGHT to .4f, Fx.DIAMOND_FIRE to .8f)
        val names = listOf("ring", "bangles"); val media = TestData.photos().filterIndexed { i, _ -> i == 0 || i == 2 }.map { Analyzer.analyze(c, it).media }
        var bad = ""
        media.forEachIndexed { k, m ->
            // The original at the size it has inside the frame, so only light and colour can differ.
            val src = Images.decode(c, m.uri, if (m.width > m.height) 490 * m.width / m.height else 490)
            fun p(l: LookPreset) = Project("f", "f", scenes = listOf(Scene("a", m, 1500, motion = Motion(MotionType.STATIC))), look = l, fx = fx)
            fun check(name: String, b: Bitmap) { val (h, s, r) = compare(src, b, m); report.append("${names[k]} $name ${"%.2f".format(java.util.Locale.US, h)} ${"%.2f".format(java.util.Locale.US, s)} ${"%.3f".format(java.util.Locale.US, r)}\n"); if (abs(h) > (if (name == "EXPORTED_MP4") 6 else 3) || s !in .88..1.12 || r < .94) bad += "${names[k]}/$name " }
            LookPreset.entries.forEach { check(it.name, Stills.frames(c, p(it), listOf(750f), 270).first()) }
            val out = File(c.cacheDir, "f.mp4"); Exporter.export(c, p(LookPreset.ROYAL_GOLD), ExportOptions(540, 24), out, { false }) {}
            check("EXPORTED_MP4", frame709(out, 750_000)); out.delete()
        }
        File(TestData.evidence, "fidelity.txt").writeText(report.toString()); assertEquals(report.toString(), "", bad)
    }

    /** Nothing can leave the phone: the installed package has no internet permission. */
    @Test fun j_no_internet() { assertEquals(android.content.pm.PackageManager.PERMISSION_DENIED, c.checkSelfPermission("android.permission.INTERNET")) }

    /** The proof asked for before the library grows: one photo and one clip, offline, saved to the gallery and played from there. */
    @Test fun k_sample_one_photo_one_clip(): Unit = runBlocking {
        assertEquals("airplane mode is on", 1, android.provider.Settings.Global.getInt(c.contentResolver, android.provider.Settings.Global.AIRPLANE_MODE_ON, 0))
        val media = listOf(TestData.photos()[0], TestData.clips()[0]).map { Analyzer.analyze(c, it).media }
        val music = TestData.music().toString(); val beats = Audio.beats(c, music, 0, 8000)
        var p = TemplateEngine.build(t("royal_ring_ad"), media, brand(), product, "sample", durationMs = 8000).copy(music = MusicTrack(music, pulse = .4f))
        p = Timeline.syncTo(p, beats.beatsMs, beats.bpm)
        assertTrue((1..p.scenes.lastIndex).count { i -> beats.beatsMs.any { abs(it - p.startOf(i)) < 25 } } >= p.scenes.size - 2)
        val out = File(c.cacheDir, "sample.mp4"); Exporter.export(c, p, ExportOptions(1080, 30), out, { false }) {}
        val uri = ExportService.save(c, out, "JewelReel_sample_${System.nanoTime()}.mp4"); out.copyTo(File(TestData.evidence, "sample.mp4"), true); out.delete()
        val st = android.graphics.SurfaceTexture(0).apply { setDefaultBufferSize(1080, 1920) }; val done = java.util.concurrent.CountDownLatch(1); var err = 0
        val pl = android.media.MediaPlayer().apply { setDataSource(c, uri); setSurface(android.view.Surface(st)); setOnCompletionListener { done.countDown() }; setOnErrorListener { _, w, _ -> err = w; done.countDown(); true }; prepare(); start() }
        assertEquals(1080, pl.videoWidth); assertEquals(1920, pl.videoHeight); assertEquals(8000.0, pl.duration.toDouble(), 300.0)
        assertTrue("plays to the end", done.await(90, java.util.concurrent.TimeUnit.SECONDS)); assertEquals(0, err); pl.release()
    }
}
