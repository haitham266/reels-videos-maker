package com.jewelreels.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.opengl.GLES30.*
import com.jewelreels.core.*
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.max
import kotlin.math.min

/**
 * Draws a project at a moment. Preview, thumbnails and export all call [render], which is what keeps them identical.
 * Create and use on one GL thread. [strict]: a missing file is an error (export) instead of an empty scene (preview).
 */
class FrameRenderer(private val ctx: Context, val w: Int, val h: Int, private val strict: Boolean, private val maxImage: Int = 1600) {
    private val oes = Program(ctx, "quad.vert", "oes.frag", false)
    private val scene = Program(ctx, "quad.vert", "scene.frag")
    private val trans = Program(ctx, "quad.vert", "transition.frag")
    private val bright = Program(ctx, "quad.vert", "bright.frag")
    private val star = Program(ctx, "quad.vert", "star.frag")
    private val blur = Program(ctx, "quad.vert", "blur.frag")
    private val final = Program(ctx, "quad.vert", "final.frag")
    private val over = Program(ctx, "overlay.vert", "overlay.frag")
    private val a = Fbo(w, h, true); private val b = Fbo(w, h, true); private val c = Fbo(w, h, true)
    private val s1 = Fbo(w / 3, h / 3, false); private val s2 = Fbo(w / 3, h / 3, false)
    private val b1 = Fbo(w / 6, h / 6, false); private val b2 = Fbo(w / 6, h / 6, false)
    private val empty = Fbo(2, 2, true).also { it.bind(); glClearColor(0f, 0f, 0f, 1f); glClear(GL_COLOR_BUFFER_BIT); it.done() }
    private val aspect = w.toFloat() / h
    private val io = Executors.newFixedThreadPool(2)
    private val decoding = HashMap<String, Future<Bitmap>>()
    private val images = LinkedHashMap<String, Tex>()
    private val clips = HashMap<String, VideoSource>()
    private val overlays = HashMap<Any, Pair<Tex, TextImage?>>()
    private var overlaysSeen = HashSet<Any>()
    /** Scenes whose file could not be read, for the editor to offer a replacement. */
    val missing = HashSet<String>()

    fun render(p: Project, ms: Float, out: Fbo?) {
        val act = Timeline.activeAt(p, ms)
        val flip = if (out == null) -1f else 1f
        fun target() { if (out != null) out.bind() else { glBindFramebuffer(GL_FRAMEBUFFER, 0); glViewport(0, 0, w, h) } }
        if (act.a < 0) { target(); glClearColor(0f, 0f, 0f, 1f); glClear(GL_COLOR_BUFFER_BIT); return }
        glDisable(GL_BLEND)
        retain(p, act)
        drawScene(p, act.a, ms, a)
        var src = a
        if (act.b >= 0) {
            drawScene(p, act.b, ms, b)
            c.bind()
            trans.use().f("uFlip", 1f).tex("uA", a.tex.id).tex("uB", b.tex.id).f("uMix", act.mix).f("uAspect", aspect).f("uTime", ms / 1000f)
                .i("uType", act.type.ordinal).rgb("uLight", GlUtil.rgb(p.light))
            GlUtil.draw(); c.done(); src = c
        }
        val fx = FloatArray(32)
        for (f in Fx.entries) {
            fun of(i: Int) = max(p.fx[f] ?: 0f, p.scenes[i].fx[f] ?: 0f)
            fx[f.ordinal] = if (act.b < 0) of(act.a) else of(act.a) * (1 - act.mix) + of(act.b) * act.mix
        }
        val time = ms / 1000f
        val beat = Timeline.pulseAt(p, ms)
        fx[Fx.GLINT.ordinal] *= 1f + .9f * beat; fx[Fx.BLOOM.ordinal] *= 1f + .6f * beat
        if (fx[Fx.GLINT.ordinal] > 0f) {
            s1.bind(); bright.use().f("uFlip", 1f).tex("uTex", src.tex.id).f("uTime", time).f("uAspect", aspect); GlUtil.draw()
            s2.bind(); star.use().f("uFlip", 1f).tex("uTex", s1.tex.id).f("uAspect", aspect); GlUtil.draw()
        }
        val wantBloom = fx[Fx.BLOOM.ordinal] > 0f || fx[Fx.SOFT_GLOW.ordinal] > 0f
        if (wantBloom) {
            b1.bind(); blur.use().f("uFlip", 1f).tex("uTex", src.tex.id).f("uDir", .0068f / aspect, 0f).f("uThreshold", .6f); GlUtil.draw()
            b2.bind(); blur.use().f("uFlip", 1f).tex("uTex", b1.tex.id).f("uDir", 0f, .0068f).f("uThreshold", 0f); GlUtil.draw()
        }
        target()
        val g = p.effectiveGrade()
        final.use().f("uFlip", flip).tex("uTex", src.tex.id).tex("uStar", if (fx[Fx.GLINT.ordinal] > 0f) s2.tex.id else empty.tex.id).tex("uBloom", if (wantBloom) b2.tex.id else empty.tex.id)
            .f("uAspect", aspect).f("uTime", time).array("uFxG", fx).f("uPx", 1f / w, 1f / h).rgb("uLight", GlUtil.rgb(p.light))
            .rgb("uSplitS", GlUtil.rgb(g.splitShadow)).rgb("uSplitH", GlUtil.rgb(g.splitHighlight)).f("uSplit", g.split)
            .f("uExposure", g.exposure + .10f * beat).f("uContrast", g.contrast).f("uSaturation", g.saturation).f("uTemp", g.temperature)
            .f("uShadows", g.shadows).f("uHighlights", g.highlights).f("uSharp", g.sharpness)
        GlUtil.draw()
        drawOverlays(p, ms, flip)
    }

    private fun drawScene(p: Project, i: Int, ms: Float, out: Fbo) {
        val s = p.scenes[i]
        val prog = Timeline.progress(p, i, ms)
        val local = max(0f, ms - p.startOf(i) + Timeline.halfOf(p, i)) / 1000f
        val tex = s.media?.let { m -> media(p, i, s, m, ms) }
        val focus = s.focus ?: s.media?.focus ?: Pt(.5f, .5f)
        val pts = s.media?.highlights.orEmpty().take(8)
        var cam = Camera.evaluate(s.motion, prog, local, focus, pts)
        cam = cam.copy(zoom = cam.zoom * (1f + .045f * Timeline.pulseAt(p, ms)))
        if (tex != null && s.fit == Fit.COVER) cam = Camera.clampCover(cam, aspect, tex.aspect)
        val fx = FloatArray(32)
        for (f in Fx.entries) fx[f.ordinal] = max(p.fx[f] ?: 0f, s.fx[f] ?: 0f)
        // Product Fidelity Mode: dispersion shifts colour, so it stays subtle; reflections must not hide the piece.
        if (p.fidelity) { fx[Fx.DIAMOND_FIRE.ordinal] = min(.45f, fx[Fx.DIAMOND_FIRE.ordinal]); fx[Fx.METAL_SHINE.ordinal] = min(.7f, fx[Fx.METAL_SHINE.ordinal]) }
        val bg = s.bg ?: p.bg
        val xy = FloatArray(16); pts.forEachIndexed { n, q -> xy[2 * n] = q.x; xy[2 * n + 1] = q.y }
        out.bind()
        scene.use().f("uFlip", 1f).tex("uMedia", (tex ?: empty.tex).id).i("uHasMedia", if (tex != null) 1 else 0)
            .f("uAspect", aspect).f("uMediaAspect", tex?.aspect ?: 1f).f("uTime", if (s.motion.type == MotionType.LOOP) loopTime(prog, s) else local).f("uP", prog)
            .f("uSweep", cam.sweep).f("uSeed", (p.seed % 97).toFloat() + 1f)
            .f("uCam", cam.zoom, cam.cx, cam.cy, Math.toRadians(cam.rot.toDouble()).toFloat()).f("uCam2", cam.blur, cam.depthX, cam.depthY, cam.dark)
            .i("uFit", if (s.fit == Fit.CARD) 1 else 0).i("uBgType", bg.pattern.ordinal).rgb("uBg1", GlUtil.rgb(bg.c1)).rgb("uBg2", GlUtil.rgb(bg.c2))
            .rgb("uLight", GlUtil.rgb(p.light).let { l -> if (p.fidelity) FloatArray(3) { 1f - (1f - l[it]) * .4f } else l }).f("uFocus", focus.x, focus.y).i("uPtN", pts.size).points("uPts", xy).array("uFx", fx)
        GlUtil.draw(); out.done()
    }

    /** Light that runs back and forth, so that a loop has no visible seam. */
    private fun loopTime(p: Float, s: Scene) = s.durationMs / 2000f * (1 - kotlin.math.cos(2 * Math.PI.toFloat() * p)) / 2f * 1.4f + .5f

    private fun media(p: Project, i: Int, s: Scene, m: MediaRef, ms: Float): Tex? = try {
        if (m.kind == MediaKind.VIDEO) {
            val src = clips.getOrPut(s.id) { VideoSource(ctx, m, oes, if (strict) max(w, h).coerceAtMost(2560) else 1280) }
            src.seekTo(Timeline.sourceMs(p, i, ms)); src.tex
        } else image(m)
    } catch (e: Exception) {
        if (strict) throw if (e is MissingMediaException) MissingMediaException(m, e) else e
        missing += m.uri; null
    }

    private fun image(m: MediaRef): Tex? {
        images[m.uri]?.let { return it }
        if (m.uri in missing) return null
        val bmp = try { decode(m.uri).get() } catch (e: java.util.concurrent.ExecutionException) { decoding.remove(m.uri); throw e.cause as? Exception ?: e }
        decoding.remove(m.uri)
        return GlUtil.texture(bmp).also { images[m.uri] = it; bmp.recycle() }
    }

    private fun decode(uri: String) = decoding.getOrPut(uri) { io.submit<Bitmap> { Images.decode(ctx, uri, maxImage) } }

    /** Keeps what is on screen plus the next scene; everything else is freed, so long projects stay small. */
    private fun retain(p: Project, act: Active) {
        val keep = listOf(act.a, act.b, max(act.a, act.b) + 1).mapNotNull { p.scenes.getOrNull(it) }
        val uris = keep.mapNotNull { it.media?.uri }.toSet(); val ids = keep.map { it.id }.toSet()
        images.keys.filter { it !in uris }.forEach { images.remove(it)!!.release() }
        clips.keys.filter { it !in ids }.forEach { clips.remove(it)!!.release() }
        decoding.keys.filter { it !in uris }.forEach { decoding.remove(it)!!.cancel(false) }
        p.scenes.getOrNull(max(act.a, act.b) + 1)?.media?.let { if (it.kind == MediaKind.IMAGE && it.uri !in images && it.uri !in missing) decode(it.uri) }
    }

    /** Scene media may change under the same scene id while editing. */
    fun forgetMedia() {
        clips.values.forEach { it.release() }; clips.clear(); missing.clear()
        images.values.forEach { it.release() }; images.clear()
    }

    private fun drawOverlays(p: Project, ms: Float, flip: Float) {
        glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        overlaysSeen = HashSet()
        p.watermark?.let { logo(it, p, ms, flip) }
        p.logo?.let { logo(it, p, ms, flip) }
        p.texts.forEach { if (ms >= it.startMs && ms < it.endMs) text(it, p, ms, flip) }
        glDisable(GL_BLEND)
        overlays.keys.filter { it !in overlaysSeen }.forEach { overlays.remove(it)!!.first.release() }
    }

    private fun fade(ms: Float, end: Int, total: Int) = if (end >= total - 60) 1f else ((end - ms) / 380f).coerceIn(0f, 1f)

    private fun quad(t: Tex, cx: Float, cy: Float, hw: Float, hh: Float, flip: Float, alpha: Float, light: FloatArray, r: RectF = FULL, blurry: Float = 0f, reveal: Float = 1f, rtl: Boolean = false, shine: Float = -2f, dissolve: Float = 1f, dark: Float = 0f) {
        over.use().f("uFlip", flip).f("uRect", cx, cy, hw, hh).f("uTexRect", r.left, r.top, r.right, r.bottom).tex("uTex", t.id).f("uAlpha", alpha.coerceIn(0f, 1f))
            .f("uBlur", blurry).f("uReveal", reveal).i("uRtl", if (rtl) 1 else 0).f("uShine", shine).f("uDissolve", dissolve).f("uDark", dark).rgb("uLight", light)
        GlUtil.draw()
    }

    private fun text(t: TextLayer, p: Project, ms: Float, flip: Float) {
        if (t.text.isBlank()) return
        val key = t.copy(startMs = 0, endMs = 0, x = 0f, y = 0f, anim = TextAnim.NONE) to p.brandColor
        overlaysSeen += key
        val (tex, img) = overlays.getOrPut(key) { Overlays.text(ctx, t, w, h, p.brandColor).let { i -> (GlUtil.texture(i.bitmap) to i).also { i.bitmap.recycle() } } }
        val el = ms - t.startMs
        val dur = min(900f, (t.endMs - t.startMs) * .5f)
        val q = (el / dur).coerceIn(0f, 1f); val e = Easing.EASE_OUT.at(q)
        val out = fade(ms, t.endMs, p.durationMs)
        val hw = tex.w / 2f / w; val hh = tex.h / 2f / h
        val light = GlUtil.rgb(p.light)
        val shine = if (t.shine && el > dur * .8f) ((el - dur * .8f) % 3800f) / 1100f * 1.7f - .2f else -2f
        when (t.anim) {
            TextAnim.WORDS -> if (q < 1f && img != null && img.words.size > 1) {
                val step = .65f / img.words.size
                img.words.forEachIndexed { n, r ->
                    val k = Easing.EASE_OUT.at(((q - n * step) / .35f).coerceIn(0f, 1f))
                    if (k > 0f) quad(tex, t.x + (r.centerX() - .5f) * 2 * hw, t.y + (r.centerY() - .5f) * 2 * hh + (1 - k) * .018f, r.width() * hw, r.height() * hh, flip, k * out, light, r, (1 - k) * .5f)
                }
            } else quad(tex, t.x, t.y, hw, hh, flip, (if (img != null && img.words.size > 1) 1f else e) * out, light, shine = shine)
            TextAnim.WRITE -> quad(tex, t.x, t.y, hw, hh, flip, out, light, reveal = q, rtl = img?.rtl ?: false, shine = shine)
            TextAnim.RISE -> quad(tex, t.x, t.y + (1 - e) * .028f, hw, hh, flip, e * out, light, shine = shine)
            TextAnim.DROP -> { val k = 1 + (1 - Easing.EXPO.at(q)) * .9f; quad(tex, t.x, t.y, hw * k, hh * k, flip, min(1f, q * 4) * out, light, blurry = (1 - Easing.EXPO.at(q)) * .6f, shine = shine) }
            TextAnim.SCALE -> { val k = .86f + .14f * e; quad(tex, t.x, t.y, hw * k, hh * k, flip, e * out, light, shine = shine) }
            TextAnim.BLUR_IN -> quad(tex, t.x, t.y, hw, hh, flip, e * out, light, blurry = (1 - e), shine = shine)
            TextAnim.FADE -> quad(tex, t.x, t.y, hw, hh, flip, q * out, light, shine = shine)
            TextAnim.NONE -> quad(tex, t.x, t.y, hw, hh, flip, if (out < 1f) out else 1f, light, shine = shine)
        }
    }

    private fun logo(l: LogoLayer, p: Project, ms: Float, flip: Float) {
        if (ms < l.startMs || ms >= l.endMs) return
        overlaysSeen += l.path
        val tex = (overlays[l.path] ?: (GlUtil.texture((Overlays.logo(l.path, 1024) ?: return)) to null).also { overlays[l.path] = it }).first
        val el = ms - l.startMs
        val q = (el / min(1300f, (l.endMs - l.startMs) * .6f)).coerceIn(0f, 1f); val e = Easing.EASE_OUT.at(q)
        val side = l.size * min(w, h)
        val k = side / max(tex.w, tex.h)
        val hw = tex.w * k / 2 / w; val hh = tex.h * k / 2 / h
        val al = l.alpha * fade(ms, l.endMs, p.durationMs)
        val light = GlUtil.rgb(p.light)
        val pass = if (q >= .55f) (el - .55f * 1300f) / 1200f * 1.7f - .2f else -2f
        when (l.anim) {
            LogoAnim.FADE -> quad(tex, l.x, l.y, hw, hh, flip, q * al, light)
            LogoAnim.GOLD_SHINE -> quad(tex, l.x, l.y, hw * (.94f + .06f * e), hh * (.94f + .06f * e), flip, e * al, light, shine = pass)
            LogoAnim.FROM_DARK -> quad(tex, l.x, l.y, hw, hh, flip, min(1f, q * 2.5f) * al, light, dark = 1 - Easing.EASE.at(q), shine = pass)
            LogoAnim.DIAMOND_PARTICLES -> quad(tex, l.x, l.y, hw, hh, flip, al, light, dissolve = q, shine = pass)
            LogoAnim.WRITE -> quad(tex, l.x, l.y, hw, hh, flip, al, light, reveal = Easing.EASE.at(q), shine = pass)
            LogoAnim.LIGHT_REFLECTION -> quad(tex, l.x, l.y, hw, hh, flip, min(1f, q * 2) * al, light, shine = el % 1900f / 1500f * 1.7f - .2f)
            LogoAnim.CINEMATIC -> quad(tex, l.x, l.y, hw * (1.14f - .14f * e), hh * (1.14f - .14f * e), flip, e * al, light, blurry = (1 - e) * .8f, shine = pass)
        }
    }

    fun release() {
        io.shutdownNow()
        clips.values.forEach { it.release() }; images.values.forEach { it.release() }; overlays.values.forEach { it.first.release() }
        listOf(a, b, c, s1, s2, b1, b2, empty).forEach { it.release() }
    }

    private companion object { val FULL = RectF(0f, 0f, 1f, 1f) }
}
