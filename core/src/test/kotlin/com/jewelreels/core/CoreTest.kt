package com.jewelreels.core

import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.encodeToString
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class CoreTest {
    private val templates by lazy {
        File(System.getProperty("templatesDir") ?: "../app/src/main/assets/templates").listFiles()!!.filter { it.extension == "json" }.sorted().map { TemplateIO.parse(it.readText()) }
    }
    private fun media(n: Int) = List(n) { i ->
        MediaRef("m$i", if (i >= 5) MediaKind.VIDEO else MediaKind.IMAGE, 1000, 1400, 6000, Pt(.4f, .3f), listOf(Pt(.4f, .2f), Pt(.6f, .3f)), .3f + i * .05f, hash = 0x1357L * (i + 1) * 7919)
    }
    private val brand = BrandKit(name = "متجري", logoPath = "/logo.png", phone = "777")
    private val product = ProductInfo(name = "خاتم", tagline = "فخامة تُروى بالذهب")
    private fun make(t: Template, n: Int = 8, b: BrandKit = brand, p: ProductInfo = product) = TemplateEngine.build(t, media(n), b, p, "id", durationMs = 15000)

    @Test fun `thirty or more valid templates that differ in direction not only colour`() {
        assertTrue(templates.size >= 30)
        templates.forEach { assertEquals(it.id, emptyList<String>(), TemplateIO.problems(it)) }
        assertEquals(templates.size, templates.map { it.id }.toSet().size)
        val direction = templates.map { t -> t.scenes.map { listOf(it.motion.type, it.transition.type, it.fit, it.weight) } }
        assertEquals(templates.size, direction.toSet().size)
    }

    @Test fun `every template gives an exact 15 s reel for 1, 3 and 8 items`() = templates.forEach { t ->
        for (n in listOf(1, 3, 8)) {
            val p = make(t, n)
            assertTrue("${t.id}/$n: ${p.durationMs}", abs(p.durationMs - 15000) <= 35)
            assertTrue(t.id, p.scenes.all { it.durationMs >= 300 })
            assertTrue(t.id, p.texts.all { it.endMs > it.startMs && it.endMs <= p.durationMs + 600 })
            if (n == 8 && t.maxMedia >= 10) assertEquals(t.id, 8, p.scenes.mapNotNull { it.media?.uri }.toSet().size)
        }
    }

    @Test fun `product facts are never invented`() = templates.forEach { t ->
        val p = make(t, 4, BrandKit(), ProductInfo())
        assertTrue(t.id, p.texts.none { it.text.contains('{') })
        assertTrue(t.id, p.texts.none { x -> x.text.any { it.isDigit() } })
        assertNull(p.logo)
    }

    @Test fun `the camera never shows an edge`() {
        for (type in MotionType.entries) for (ma in listOf(.5f, .75f, 1.33f, 1.78f)) for (f in listOf(Pt(.05f, .05f), Pt(.95f, .9f), Pt(.5f, .5f))) for (i in 0..40) {
            val c = Camera.clampCover(Camera.evaluate(Motion(type, 1.4f), i / 40f, i / 10f, f, listOf(Pt(.1f, .9f))), .5625f, ma)
            val (w, h) = Camera.coverSize(.5625f, ma)
            val r = Math.toRadians(c.rot.toDouble())
            for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) {
                val x = sx * .5625 / 2; val y = sy * .5
                val mx = c.cx + (x * Math.cos(r) + y * Math.sin(r)) / (w * c.zoom); val my = c.cy + (-x * Math.sin(r) + y * Math.cos(r)) / (h * c.zoom)
                assertTrue("$type $mx $my", mx in -1e-3..1.001 && my in -1e-3..1.001)
            }
        }
    }

    @Test fun `transitions are continuous and never overlap`() {
        val p = make(templates[3])
        var ms = 0f; var prev: Active? = null
        while (ms < p.durationMs) {
            val a = Timeline.activeAt(p, ms)
            assertTrue(a.a in p.scenes.indices && a.mix in 0f..1f)
            prev?.let { assertTrue(a.a - it.a in 0..1) }
            prev = a; ms += 5f
        }
    }

    @Test fun `loop motion returns to its first frame`() {
        val m = Motion(MotionType.LOOP, easing = Easing.LINEAR)
        val a = Camera.evaluate(m, 0f, 0f, Pt(.5f, .5f), emptyList()); val b = Camera.evaluate(m, 1f, 8f, Pt(.5f, .5f), emptyList())
        assertEquals(a.zoom, b.zoom, 1e-3f); assertEquals(a.depthX, b.depthX, 1e-3f)
    }

    @Test fun `variations differ and keep the length`() {
        val p = make(templates[4])
        val v = (1..10).map { Variator.vary(p, it) }
        v.forEach { assertEquals(p.durationMs, it.durationMs) }
        assertEquals(10, v.map { q -> q.scenes.map { Triple(it.motion.type, it.transition.type, it.durationMs) } }.toSet().size)
    }

    @Test fun `ten proposals come from ten templates`() {
        var n = 0
        val list = Director.propose(templates, media(8), MetalTone.YELLOW_GOLD, brand, product, 10, 5, 0, 15000) { "p${n++}" }
        assertEquals(10, list.map { it.templateId }.toSet().size)
    }

    @Test fun `tempo is found and cuts land on beats`() {
        val rate = 22050
        for (bpm in listOf(84f, 120f, 128f)) {
            val x = FloatArray(rate * 20) { i -> val t = i / rate.toFloat(); val b = t % (60f / bpm); (sin(2 * PI * 70 * b) * exp(-b * 18.0)).toFloat() * .8f + .02f * sin(i * .3f) }
            val r = BeatDetector.analyze(x, rate)
            assertEquals(bpm, r.bpm, 1.5f)
            val p = Timeline.snapToBeats(make(templates[3]), r.beatsMs)
            assertTrue(abs(p.durationMs - 15000) <= 35)
            val onBeat = (1..p.scenes.lastIndex).count { i -> r.beatsMs.any { abs(it - p.startOf(i)) < 25 } }
            assertTrue("$bpm: $onBeat/${p.scenes.size - 1}", onBeat >= (p.scenes.size - 1) * .8)
        }
        assertEquals(0f, BeatDetector.analyze(FloatArray(rate * 10), rate).bpm, 0f)
    }

    @Test fun `the two sample requests are understood`() {
        val a = PromptParser.parse("اصنع لي ريلز فاخراً لمدة 15 ثانية لهذا الخاتم، بخلفية مخملية سوداء، وإضاءة ذهبية متحركة، مع تقريب بطيء على الألماس، ولمعان طبيعي، وفي النهاية يظهر شعار متجري بطريقة سينمائية.")
        assertEquals(15000, a.durationMs); assertEquals(BgPattern.VELVET, a.background?.pattern); assertEquals("calm", a.pace); assertEquals("ring", a.category)
        assertEquals(MotionType.PUSH_IN, a.motion); assertEquals(.35f, a.sparkle); assertTrue(a.logoAtEnd && Fx.LIGHT_SWEEP in a.fx)
        val b = PromptParser.parse("اصنع إعلاناً سريعاً لمدة ١٠ ثوانٍ لهذه الأساور، بانتقالات متزامنة مع الموسيقى، وخلفية رخامية بيضاء وألوان راقية.")
        assertEquals(10000, b.durationMs); assertEquals(BgPattern.MARBLE, b.background?.pattern); assertEquals("fast", b.pace); assertTrue(b.beatSync); assertEquals("bracelet", b.category)
    }

    @Test fun `fidelity mode limits colour change`() {
        LookPreset.entries.map { it.grade().faithful() }.forEach { assertTrue(abs(it.temperature) <= .02f && it.saturation in -.02f..0.06f && it.split == 0f) }
    }

    @Test fun `scorer finds the piece and prefers the sharp picture`() {
        val w = 120; val h = 160
        fun pic(soft: Boolean) = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val inside = (x - 80) * (x - 80) + (y - 50) * (y - 50) < 400
            val v = if (!inside) 20 else if (soft) 120 else if ((x / 3 + y / 3) % 2 == 0) 250 else 90
            (255 shl 24) or (v shl 16) or ((v * .8).toInt() shl 8) or (v * .4).toInt()
        }
        val a = MediaScorer.analyze(pic(false), w, h); val b = MediaScorer.analyze(pic(true), w, h)
        assertEquals(80f / w, a.focus.x, .09f); assertEquals(50f / h, a.focus.y, .09f)
        assertTrue(a.sharpness > b.sharpness && a.score > b.score); assertEquals(MetalTone.YELLOW_GOLD, a.tone)
    }

    @Test fun `editing scenes keeps the end card in place`() {
        val p = make(templates[0], 3)
        val q = Timeline.replaceScenes(p, p.scenes.toMutableList().apply { removeAt(1) })
        assertEquals(q.startOf(q.scenes.indexOfFirst { it.isEnd }) + 150, q.logo!!.startMs)
        assertEquals(10000, Timeline.withDuration(p, 10000).durationMs)
    }

    @Test fun `packs round trip and damage is rejected`() {
        val s = TemplateIO.exportPack("x", templates.take(2))
        assertEquals(templates.take(2), TemplateIO.importPack(s))
        assertTrue(runCatching { TemplateIO.importPack(s.replaceFirst("ROYAL_GOLD", "ROSE_GOLD")) }.isFailure)
        val p = make(templates[2]); assertEquals(p, AppJson.decodeFromString<Project>(AppJson.encodeToString(p)))
        assertEquals(emptyList<String>(), TemplateIO.problems(TemplateEngine.fromProject(p, "my_one", "x")))
    }

    @Test fun `new music re-times the cuts and the pulse follows its beats`() {
        val p = make(templates[3]).copy(music = MusicTrack("a", pulse = 1f))
        val a = Timeline.syncTo(p, List(40) { it * 500 }, 120f); val b = Timeline.syncTo(a, List(30) { 100 + it * 700 }, 86f)
        assertNotEquals(a.scenes.map { it.durationMs }, b.scenes.map { it.durationMs }); assertTrue(abs(b.durationMs - 15000) <= 35)
        assertTrue(Timeline.pulseAt(b, 800f) > .95f && Timeline.pulseAt(b, 1300f) < .05f); assertEquals(0f, Timeline.pulseAt(p, 800f), 0f)
        val m = Timeline.syncTo(p, listOf(3000, 1000, 20000), 0f, true).music!!; assertEquals(listOf(1000, 3000), m.beats); assertTrue(m.manual)
    }
}
