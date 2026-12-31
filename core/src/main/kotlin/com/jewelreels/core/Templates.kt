package com.jewelreels.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/** MEDIA takes the next item, HERO the best one, SAME stays on the previous item, END is the brand card. */
enum class Slot { MEDIA, HERO, SAME, BLANK, END }

@Serializable
data class TemplateScene(
    val slot: Slot = Slot.MEDIA,
    val weight: Float = 1f,
    val motion: Motion = Motion(),
    val transition: Transition = Transition(),
    val fx: Map<Fx, Float> = emptyMap(),
    val fit: Fit = Fit.COVER,
    val bg: Background? = null,
    /** Scenes marked repeat are cycled until every chosen item has been shown. */
    val repeat: Boolean = false,
    val speed: Float = 1f,
)

/** [text] may contain {placeholders}; a layer whose placeholder is empty is dropped, never filled with a guess. */
@Serializable
data class TemplateText(
    val text: String,
    val from: Float = 0f,
    val to: Float = 1f,
    val onEnd: Boolean = false,
    val style: TextStyle = TextStyle.GOLD,
    val font: FontKey? = null,
    val size: Float = .06f,
    val x: Float = .5f,
    val y: Float = .74f,
    val anim: TextAnim = TextAnim.RISE,
    val shine: Boolean = true,
)

@Serializable
data class Template(
    val formatVersion: Int = 1,
    val id: String,
    val name: String,
    val nameEn: String = "",
    val description: String = "",
    val descriptionEn: String = "",
    val categories: List<String> = emptyList(),
    val durationMs: Int = 15000,
    val aspect: String = "9:16",
    val minMedia: Int = 1,
    val maxMedia: Int = 20,
    val look: LookPreset = LookPreset.NATURAL_PRODUCT,
    val light: String = "#FFE3B0",
    val bg: Background = Background(),
    val fx: Map<Fx, Float> = emptyMap(),
    val scenes: List<TemplateScene>,
    val texts: List<TemplateText> = emptyList(),
    val logoAnim: LogoAnim = LogoAnim.GOLD_SHINE,
    val loop: Boolean = false,
) {
    val slots: Int get() = scenes.count { it.slot == Slot.MEDIA || it.slot == Slot.HERO }
}

@Serializable
data class TemplatePack(val formatVersion: Int = 1, val name: String = "", val templates: List<Template>, val checksum: String = "")

object TemplateIO {
    private val ID = Regex("[a-z0-9_\\-]{2,64}")
    private val COLOR = Regex("#[0-9A-Fa-f]{6}")

    /** Empty when the template can be rendered safely. */
    fun problems(t: Template): List<String> = buildList {
        if (t.formatVersion != 1) add("formatVersion ${t.formatVersion}")
        if (!ID.matches(t.id)) add("id")
        if (t.name.isBlank()) add("name")
        if (t.durationMs !in 2000..180_000) add("durationMs")
        if (t.scenes.isEmpty() || t.scenes.size > 80) add("scenes")
        if (t.scenes.none { it.slot == Slot.MEDIA || it.slot == Slot.HERO }) add("no media scene")
        if (t.scenes.any { it.weight !in .05f..20f || it.speed !in .1f..4f || it.transition.ms !in 0..3000 }) add("scene values")
        if (t.scenes.any { s -> s.motion.keys.any { it.zoom !in .2f..8f || it.t !in 0f..1f } }) add("keyframes")
        if ((t.fx.values + t.scenes.flatMap { it.fx.values }).any { it !in 0f..2f }) add("fx range")
        if ((t.scenes.mapNotNull { it.bg } + t.bg).any { !COLOR.matches(it.c1) || !COLOR.matches(it.c2) } || !COLOR.matches(t.light)) add("colour")
        if (t.texts.any { it.size !in .01f..0.3f || it.text.length > 400 }) add("texts")
    }

    fun parse(json: String): Template = AppJson.decodeFromString<Template>(json)

    private fun digest(list: List<Template>) = java.security.MessageDigest.getInstance("SHA-256")
        .digest(AppJson.encodeToString(list).toByteArray()).joinToString("") { "%02x".format(it) }

    fun exportPack(name: String, list: List<Template>): String = AppJson.encodeToString(TemplatePack(1, name, list, digest(list)))

    /** Throws with a readable reason when a pack is damaged or holds a template the engine cannot render. */
    fun importPack(json: String): List<Template> {
        require(json.length < 5_000_000) { "too large" }
        val pack = AppJson.decodeFromString<TemplatePack>(json)
        require(pack.templates.isNotEmpty()) { "empty" }
        if (pack.checksum.isNotEmpty()) require(pack.checksum == digest(pack.templates)) { "checksum" }
        pack.templates.forEach { t -> problems(t).let { require(it.isEmpty()) { "${t.id}: ${it.joinToString()}" } } }
        return pack.templates
    }
}

object TemplateEngine {
    fun build(
        t: Template, media: List<MediaRef>, brand: BrandKit, product: ProductInfo = ProductInfo(),
        id: String, name: String = t.name, now: Long = 0, seed: Int = 0, durationMs: Int = t.durationMs,
        width: Int = 1080, height: Int = 1920, fps: Int = 30, keepOrder: Boolean = false,
    ): Project {
        require(media.isNotEmpty()) { "no media" }
        val hasEnd = brand.autoApply && (brand.logoPath.isNotEmpty() || brand.name.isNotBlank())
        val plan = expand(t, media.size).filter { it.slot != Slot.END || hasEnd }
        val hero = if (keepOrder) media.first() else media.maxBy { it.score }
        val rest = if (keepOrder) media else order(media, hero)
        var next = 0
        var last: MediaRef = hero
        val used = HashMap<String, Int>()
        val scenes = plan.mapIndexed { i, s ->
            val m = when (s.slot) {
                Slot.MEDIA -> rest[next++ % rest.size]
                Slot.HERO -> { if (rest[next % rest.size] == hero) next++; hero }
                Slot.SAME -> last
                Slot.BLANK, Slot.END -> null
            }
            if (m != null) last = m
            val times = if (m == null) 0 else used.merge(m.uri, 1, Int::plus)!! - 1
            Scene(
                id = "s$i-$seed", media = m, motion = s.motion, transition = if (i == 0) Transition(TransitionType.CUT, 0) else s.transition,
                fx = s.fx, fit = if (m == null) Fit.COVER else s.fit, bg = s.bg, speed = s.speed, isEnd = s.slot == Slot.END,
                // A second visit to the same picture looks at another detail; to the same clip, at a later moment.
                focus = m?.highlights?.getOrNull(times - 1)?.takeIf { times > 0 && s.slot != Slot.HERO },
                trimStartMs = m?.bestStartMs ?: 0,
            )
        }
        val weights = plan.map { it.weight }
        val timed = allot(scenes, weights, durationMs, fps)
        return finish(t, timed, brand, product, id, name, now, seed, durationMs, width, height, fps)
    }

    private fun order(media: List<MediaRef>, hero: MediaRef): List<MediaRef> {
        // Open with the best shot, then keep the owner's order but never two near-identical shots in a row.
        val left = media.filter { it != hero }.toMutableList()
        val out = mutableListOf(hero)
        while (left.isNotEmpty()) {
            val pick = left.firstOrNull { !MediaScorer.isDuplicate(it.hash, out.last().hash) } ?: left.first()
            out += pick; left -= pick
        }
        return out
    }

    /** Repeats or trims the repeatable scenes so the number of slots follows the number of items. */
    fun expand(t: Template, count: Int): List<TemplateScene> {
        val rep = t.scenes.withIndex().filter { it.value.repeat }
        // HERO brings a new item only when it opens the reel; later it returns to one already shown.
        val fixed = t.scenes.count { !it.repeat && it.slot == Slot.MEDIA } + if (t.scenes.first { it.slot == Slot.MEDIA || it.slot == Slot.HERO }.slot == Slot.HERO) 1 else 0
        if (rep.isEmpty()) return t.scenes
        val repMedia = rep.count { it.value.slot == Slot.MEDIA || it.value.slot == Slot.HERO }
        if (repMedia == 0) return t.scenes
        val want = (count - fixed).coerceIn(max(1, minOf(repMedia, 3 - fixed)), max(1, t.maxMedia - fixed))
        val block = ArrayList<TemplateScene>()
        var got = 0; var i = 0
        while (got < want) {
            val s = rep[i % rep.size].value
            block += s
            if (s.slot == Slot.MEDIA || s.slot == Slot.HERO) got++
            i++
        }
        // Scenes that stay on the same item finish the block with it.
        while (i % rep.size != 0 && rep[i % rep.size].value.slot == Slot.SAME) block += rep[i++ % rep.size].value
        val at = rep.first().index
        val others = t.scenes.withIndex().filter { !it.value.repeat }
        return others.filter { it.index < at }.map { it.value } + block + others.filter { it.index > at }.map { it.value }
    }

    private fun allot(scenes: List<Scene>, w: List<Float>, total: Int, fps: Int): List<Scene> {
        val sum = w.sum(); var acc = 0f; var prev = 0
        return scenes.mapIndexed { i, s ->
            acc += w[i]
            val end = if (i == scenes.lastIndex) total else (Math.round(total * acc / sum * fps / 1000f) * 1000f / fps).toInt()
            s.copy(durationMs = max(300, end - prev)).also { prev = end }
        }
    }

    private fun finish(
        t: Template, scenes: List<Scene>, brand: BrandKit, product: ProductInfo, id: String, name: String, now: Long, seed: Int,
        total: Int, width: Int, height: Int, fps: Int,
    ): Project {
        val endStart = scenes.indexOfFirst { it.isEnd }.takeIf { it >= 0 }?.let { i -> scenes.take(i).sumOf { it.durationMs } }
        val bodyEnd = endStart ?: total
        val hasLogo = brand.autoApply && brand.logoPath.isNotEmpty() && endStart != null
        val values = values(brand, product)
        val texts = t.texts.mapIndexedNotNull { i, x ->
            if (x.onEnd && endStart == null) return@mapIndexedNotNull null
            if (x.onEnd && hasLogo && x.text == "{brand}") return@mapIndexedNotNull null
            val body = fill(x.text, values) ?: return@mapIndexedNotNull null
            val a = if (x.onEnd) endStart!! + 250 + 200 * i.coerceAtMost(3) else (bodyEnd * x.from).toInt()
            val b = if (x.onEnd) total else (bodyEnd * x.to).toInt()
            TextLayer("t$i-$seed", body, a, max(a + 500, b), x.style, x.font ?: brand.font, x.size, x.x, x.y, x.anim, x.shine)
        }
        return Project(
            id = id, name = name, templateId = t.id, seed = seed, createdAt = now, updatedAt = now, width = width, height = height, fps = fps,
            scenes = scenes, texts = texts,
            logo = if (hasLogo) LogoLayer(brand.logoPath, endStart!! + 150, total, brand.logoAnim ?: t.logoAnim) else null,
            watermark = if (brand.autoApply && brand.watermark && brand.logoPath.isNotEmpty())
                LogoLayer(brand.logoPath, 0, bodyEnd, LogoAnim.FADE, .14f, .86f, .08f, .75f) else null,
            look = t.look, fx = t.fx, bg = t.bg, light = t.light, brandColor = brand.color,
        )
    }

    fun values(b: BrandKit, p: ProductInfo): Map<String, String> {
        fun money(v: String) = if (v.isBlank()) "" else listOf(v.trim(), p.currency.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        return mapOf(
            "brand" to b.name, "slogan" to b.slogan.ifBlank { "" }, "contact" to b.contact, "website" to b.website, "address" to b.address,
            "product" to p.name, "collection" to p.collection, "code" to p.code, "weight" to p.weight, "karat" to p.karat, "stone" to p.stone,
            "price" to money(p.price), "old_price" to money(p.oldPrice), "discount" to p.discount, "offer" to p.offer, "tagline" to p.tagline,
        )
    }

    private val HOLE = Regex("\\{([a-z_]+)\\}")
    fun fill(text: String, v: Map<String, String>): String? {
        if (HOLE.findAll(text).any { v[it.groupValues[1]].isNullOrBlank() }) return null
        return HOLE.replace(text) { v.getValue(it.groupValues[1]).trim() }
    }

    /** Turns an edited project into a reusable template. */
    fun fromProject(p: Project, id: String, name: String): Template {
        val end = p.scenes.indexOfFirst { it.isEnd }.takeIf { it >= 0 }?.let { p.startOf(it) }
        val body = max(1, end ?: p.durationMs).toFloat()
        var last: String? = null
        return Template(
            id = id, name = name, categories = listOf("custom"), durationMs = p.durationMs, look = p.look, light = p.light, bg = p.bg, fx = p.fx,
            scenes = p.scenes.map { s ->
                val slot = when { s.isEnd -> Slot.END; s.media == null -> Slot.BLANK; s.media.uri == last -> Slot.SAME; else -> Slot.MEDIA }
                last = s.media?.uri ?: last
                TemplateScene(slot, s.durationMs / 1000f, s.motion, s.transition, s.fx, s.fit, s.bg, false, s.speed)
            },
            texts = p.texts.map {
                val onEnd = end != null && it.startMs >= end - 400
                TemplateText(it.text, (it.startMs / body).coerceIn(0f, 1f), (it.endMs / body).coerceIn(0f, 1f), onEnd, it.style, it.font, it.size, it.x, it.y, it.anim, it.shine)
            },
            logoAnim = p.logo?.anim ?: LogoAnim.GOLD_SHINE,
        )
    }
}

/** Rule engine for real variations: new camera work, cuts, rhythm, order and light, inside what suits the template. */
object Variator {
    private val calm = listOf(MotionType.PUSH_IN, MotionType.PULL_BACK, MotionType.ORBIT, MotionType.PARALLAX, MotionType.FLOAT, MotionType.DEPTH, MotionType.SLIDE, MotionType.DETAIL_ZOOM, MotionType.TILT_UP, MotionType.TILT_DOWN, MotionType.CIRCULAR, MotionType.MACRO, MotionType.FOCUS_PULL, MotionType.LIGHT_REVEAL)
    private val lively = listOf(MotionType.DYNAMIC, MotionType.WHIP_PAN, MotionType.SPEED_RAMP, MotionType.MACRO, MotionType.PUSH_IN, MotionType.DETAIL_ZOOM, MotionType.ROTATE, MotionType.DOLLY_ZOOM, MotionType.TRACK, MotionType.PAN_LEFT, MotionType.PAN_RIGHT)
    private val calmCuts = listOf(TransitionType.DISSOLVE, TransitionType.LIGHT_SWEEP, TransitionType.BLUR, TransitionType.LUMA_FADE, TransitionType.LUXURY_REVEAL, TransitionType.BLACKOUT, TransitionType.GOLD_DUST, TransitionType.MORPH, TransitionType.CIRCLE_REVEAL)
    private val livelyCuts = listOf(TransitionType.WHIP_PAN, TransitionType.SEAMLESS_ZOOM, TransitionType.WHITE_FLASH, TransitionType.SPIN, TransitionType.MOTION_BLUR, TransitionType.CRYSTAL, TransitionType.DIAMOND_REVEAL, TransitionType.SLIDE, TransitionType.MATCH_CUT, TransitionType.GLASS)

    fun vary(p: Project, seed: Int, id: String = p.id): Project {
        val r = Random(seed * 7919 + 13)
        val avg = p.durationMs / max(1, p.scenes.size)
        val fast = avg < 1300
        val motions = (if (fast) lively else calm).shuffled(r)
        val cuts = (if (fast) livelyCuts else calmCuts).shuffled(r).take(3)
        val body = p.scenes.filter { it.media != null }
        val media = body.map { Triple(it.media, it.focus, it.trimStartMs) }.let { m -> if (m.size > 2) m.take(1).let { h -> if (r.nextBoolean()) m.reversed() else h + m.drop(1).shuffled(r) } else m }
        var k = 0; var mi = 0
        val scenes = p.scenes.mapIndexed { i, s ->
            val tr = if (i == 0 || s.isEnd) s.transition else Transition(cuts[(i + r.nextInt(2)) % cuts.size], (s.transition.ms.coerceAtLeast(200) * (.8f + .4f * r.nextFloat())).toInt())
            if (s.media == null) return@mapIndexed s.copy(transition = tr)
            val (m, f, tm) = media[mi++]
            var type = motions[k++ % motions.size]
            if (type == s.motion.type) type = motions[k++ % motions.size]
            s.copy(id = "s$i-$seed", media = m, focus = f, trimStartMs = tm, transition = tr, motion = s.motion.copy(type = type, keys = emptyList(), reverse = false, intensity = (s.motion.intensity * (.85f + .3f * r.nextFloat())).coerceIn(.3f, 1.4f)))
        }
        // Shift time between neighbours for a different rhythm while the total stays exact.
        val d = scenes.map { it.durationMs }.toIntArray()
        for (i in 0 until d.lastIndex) {
            if (scenes[i + 1].isEnd) break
            val move = ((r.nextFloat() - .5f) * .5f * minOf(d[i], d[i + 1])).toInt()
            if (d[i] + move > 400 && d[i + 1] - move > 400) { d[i] += move; d[i + 1] -= move }
        }
        val fx = p.fx.mapValues { (_, v) -> (v * (.7f + .6f * r.nextFloat())).coerceIn(0f, 1.3f) }
        return p.copy(id = id, seed = seed, fx = fx, scenes = scenes.mapIndexed { i, s -> s.copy(durationMs = d[i]) })
    }
}

/** Local director: ranks the templates for what was actually measured in the chosen media. */
object Director {
    fun rank(all: List<Template>, media: List<MediaRef>, tone: MetalTone, taste: Map<String, Int> = emptyMap(), seed: Int = 0): List<Template> {
        val r = Random(seed)
        val avg = media.map { it.score }.average().toFloat()
        val clips = media.count { it.kind == MediaKind.VIDEO }
        return all.map { t ->
            var s = 0f
            s -= abs(t.slots - media.size).coerceAtMost(8) * .09f
            if (media.size < t.minMedia) s -= 2f
            if (media.size > t.maxMedia) s -= .6f
            if (media.size == 1 && "single" in t.categories) s += .7f
            if (media.size > 4 && "multi" in t.categories) s += .4f
            when (tone) {
                MetalTone.YELLOW_GOLD -> if ("gold" in t.categories) s += .45f
                MetalTone.ROSE_GOLD -> if ("rose_gold" in t.categories) s += .55f
                MetalTone.WHITE -> if ("white_gold" in t.categories || "diamond" in t.categories) s += .45f
                MetalTone.UNKNOWN -> {}
            }
            // A soft source falls apart in a macro shot.
            if (avg < .4f && "macro" in t.categories) s -= .5f
            if (clips > media.size / 2 && "calm" in t.categories) s += .15f
            s += (taste[t.id] ?: 0).coerceIn(-3, 6) * .08f + r.nextFloat() * .35f
            t to s
        }.sortedByDescending { it.second }.map { it.first }
    }

    /** [count] proposals, each from a different template while there are enough of them. */
    fun propose(
        all: List<Template>, media: List<MediaRef>, tone: MetalTone, brand: BrandKit, product: ProductInfo, count: Int,
        seed: Int, now: Long, durationMs: Int? = null, taste: Map<String, Int> = emptyMap(), newId: () -> String,
    ): List<Project> {
        val ranked = rank(all, media, tone, taste, seed)
        return (0 until count).map { i ->
            val t = ranked[i % ranked.size]
            val base = TemplateEngine.build(t, media, brand, product, newId(), t.name, now, seed + i, durationMs ?: t.durationMs)
            if (i < ranked.size) base else Variator.vary(base, seed + i)
        }
    }
}
