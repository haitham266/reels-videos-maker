package com.jewelreels.core

import kotlinx.serialization.Serializable

/** The structured plan a written request turns into; the video engine runs it as is. */
@Serializable
data class EditPlan(
    val durationMs: Int? = null, val background: Background? = null, val look: LookPreset? = null, val light: String? = null,
    val pace: String? = null, val motion: MotionType? = null, val sparkle: Float? = null, val transition: TransitionType? = null,
    val fx: Map<Fx, Float> = emptyMap(), val category: String? = null, val beatSync: Boolean = false, val logoAtEnd: Boolean = false,
    val understood: List<String> = emptyList(),
)

/** Offline Arabic/English parser for common requests. [EditPlan.understood] tells the owner exactly what was picked up. */
object PromptParser {
    private val digits = "٠١٢٣٤٥٦٧٨٩"
    fun normalize(s: String) = s.lowercase().map { c -> val i = digits.indexOf(c); if (i >= 0) '0' + i else c }.joinToString("")
        .replace(Regex("[\u064B-\u0652\u0640]"), "").replace(Regex("[أإآ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')

    fun parse(text: String): EditPlan {
        val q = normalize(text)
        val got = ArrayList<String>()
        fun has(vararg w: String) = w.any { q.contains(normalize(it)) }
        fun <T> pick(label: String, v: T): T { got += label; return v }
        val dur = Regex("(\\d{1,3})\\s*(ثاني|ثوان|ثواني|sec|s\\b)").find(q)?.groupValues?.get(1)?.toInt()?.takeIf { it in 3..120 }?.let { pick("duration=${it}s", it * 1000) }
        val dark = has("اسود", "سوداء", "black"); val white = has("ابيض", "بيضاء", "white")
        val red = has("احمر", "حمراء", "red "); val green = has("اخضر", "خضراء", "زمرد", "green", "emerald")
        val bg = when {
            has("مخمل", "velvet") -> pick("velvet", when { red -> Background(BgPattern.VELVET, "#2A0508", "#7A1520"); green -> Background(BgPattern.VELVET, "#041A12", "#125A3E"); else -> Background(BgPattern.VELVET, "#060506", "#2A2628") })
            has("رخام", "marble") -> pick("marble", if (dark) Background(BgPattern.MARBLE, "#0D0D0F", "#B89A62") else Background(BgPattern.MARBLE, "#F3F0EC", "#A9A39B"))
            has("حرير", "ساتان", "silk", "satin") -> pick("silk", if (dark) Background(BgPattern.SILK, "#0A0909", "#4A423A") else Background(BgPattern.SILK, "#8F7A5C", "#F2E4CC"))
            has("رمال", "رمل", "sand") -> pick("sand", Background(BgPattern.SAND, "#8A6A3C", "#E6CB94"))
            has("ماء", "مياه", "water") -> pick("water", Background(BgPattern.WATER, "#071A22", "#5FA6B5"))
            has("خلفي", "background") && dark -> pick("black background", Background(BgPattern.STAGE, "#040404", "#2B241A"))
            has("خلفي", "background") && white -> pick("white background", Background(BgPattern.STAGE, "#E9E5DF", "#FFFFFF"))
            else -> null
        }
        val look = when {
            has("ذهب وردي", "rose gold") -> pick("rose gold", LookPreset.ROSE_GOLD)
            has("ذهب ابيض", "white gold") -> pick("white gold", LookPreset.WHITE_GOLD)
            has("ملكي", "royal") -> pick("royal", LookPreset.ROYAL_GOLD)
            has("سينما", "cinematic") -> pick("cinematic", LookPreset.CINEMATIC_JEWELRY)
            has("مجل", "editorial", "magazine") -> pick("editorial", LookPreset.LUXURY_EDITORIAL)
            green -> pick("emerald", LookPreset.EMERALD_LUXURY)
            dark -> pick("luxury black", LookPreset.LUXURY_BLACK)
            has("لؤلؤ", "لولو", "pearl") || white -> pick("pearl white", LookPreset.PEARL_WHITE)
            else -> null
        }
        val pace = when {
            has("سريع", "حماس", "fast", "energetic") -> pick("fast", "fast")
            has("بطيء", "بطي", "هادئ", "هادي", "slow", "calm") -> pick("calm", "calm")
            else -> null
        }
        val motion = when {
            has("ماكرو", "macro") -> pick("macro", MotionType.MACRO)
            has("تقريب", "قرب", "zoom in", "push in", "close") -> pick("push in", MotionType.PUSH_IN)
            has("دوران", "orbit") -> pick("orbit", MotionType.ORBIT)
            has("ابعاد", "zoom out") -> pick("pull back", MotionType.PULL_BACK)
            else -> null
        }
        val sparkle = when {
            has("بدون لمعان", "no sparkle") -> pick("no sparkle", 0f)
            has("خفف اللمعان", "لمعان خفيف", "لمعان طبيعي", "natural sparkle", "less sparkle") -> pick("natural sparkle", .35f)
            has("لمعان", "بريق", "sparkle", "shine") -> pick("sparkle", .7f)
            else -> null
        }
        val fx = buildMap {
            if (has("اضاءه ذهبي", "ضوء ذهبي", "golden light", "gold light")) put(Fx.LIGHT_SWEEP, pick("golden light", .7f))
            if (has("غبار", "ذرات", "dust")) put(Fx.GOLD_DUST, pick("gold dust", .6f))
            if (has("ضباب", "fog")) put(Fx.FOG, pick("fog", .5f))
            if (has("دخان", "smoke")) put(Fx.SMOKE, pick("smoke", .5f))
            if (has("مطر", "rain")) put(Fx.RAIN, pick("rain", .5f))
            if (has("بوكيه", "bokeh")) put(Fx.BOKEH, pick("bokeh", .5f))
        }
        val cat = when {
            has("خاتم", "خواتم", "دبل", "ring") -> "ring"; has("اسوار", "اساور", "سوار", "bracelet") -> "bracelet"
            has("عقد", "عقود", "سلاسل", "سلسال", "necklace", "chain") -> "necklace"; has("اقراط", "حلق", "earring") -> "earring"
            has("عروس", "عرايس", "زواج", "bridal", "wedding") -> "bridal"; has("رمضان", "ramadan") -> "ramadan"; has("عيد", "eid") -> "eid"
            has("خصم", "تخفيض", "عرض سعر", "sale", "discount") -> "sale"; else -> null
        }?.also { got += it }
        val beat = has("الموسيق", "ايقاع", "music", "beat").also { if (it) got += "beat sync" }
        val logo = has("شعار", "logo").also { if (it) got += "logo at end" }
        return EditPlan(dur, bg, look, if (has("ذهبي", "golden")) "#FFD48A" else null, pace, motion, sparkle, null, fx, cat, beat, logo, got)
    }

    fun rankFor(plan: EditPlan, ranked: List<Template>): List<Template> = ranked.withIndex().sortedByDescending { (i, t) ->
        var s = -i * .06f
        if (plan.category != null && plan.category in t.categories) s += 1f
        if (plan.pace != null && plan.pace in t.categories) s += .9f
        if (plan.look != null && plan.look == t.look) s += .4f
        s
    }.map { it.value }

    fun apply(plan: EditPlan, p: Project): Project {
        var q = p
        plan.background?.let { b -> q = q.copy(bg = b, scenes = q.scenes.map { it.copy(bg = null, fit = if (it.media?.kind == MediaKind.IMAGE && it.media.hasAlpha) Fit.CARD else it.fit) }) }
        plan.look?.let { q = q.copy(look = it, grade = null) }
        plan.light?.let { q = q.copy(light = it) }
        plan.motion?.let { m ->
            val i = q.scenes.indexOfFirst { it.media != null && it.durationMs >= 1200 }.takeIf { it >= 0 } ?: q.scenes.indexOfFirst { it.media != null }
            q = q.copy(scenes = q.scenes.mapIndexed { n, s -> if (n == i) s.copy(motion = s.motion.copy(type = m, keys = emptyList())) else s })
        }
        plan.sparkle?.let { v ->
            val set = listOf(Fx.GLINT, Fx.SPARKLES, Fx.DIAMOND_FIRE)
            q = q.copy(fx = q.fx.filterKeys { it !in set } + (Fx.GLINT to v), scenes = q.scenes.map { s -> s.copy(fx = s.fx.filterKeys { it !in set }) })
        }
        if (plan.fx.isNotEmpty()) q = q.copy(fx = q.fx + plan.fx)
        plan.durationMs?.let { q = Timeline.withDuration(q, it) }
        return q
    }
}

/** Cut-out PNGs are recognised by name: only they can sit on another background without a matting step. */
val MediaRef.hasAlpha: Boolean get() = name.endsWith(".png", true) || name.endsWith(".webp", true)

/** Short original lines per tone, written for this app. They state nothing about weight, karat, stones or price. */
object Taglines {
    val tones = listOf("luxury", "royal", "romantic", "modern", "short", "formal", "gulf", "yemeni", "sales")
    private val ar = mapOf(
        "luxury" to listOf("تألقي بتفاصيل تليق بكِ", "فخامة تُروى بالذهب", "لأنك تستحقين الأجمل", "تفاصيل صغيرة تصنع حضوراً استثنائياً", "بريق يرافق أجمل لحظاتك"),
        "royal" to listOf("حضور ملكي في كل تفصيلة", "تاجك يبدأ من هنا", "إرث من البريق"),
        "romantic" to listOf("وعدٌ يلمع إلى الأبد", "لأن الحب يستحق أن يُرى", "لحظة واحدة وذكرى لا تُنسى"),
        "modern" to listOf("بسيطة ولافتة", "ارتدي ضوءكِ", "أناقة بلا مبالغة"),
        "short" to listOf("ببساطة، بريق", "لكِ وحدكِ", "لمسة ذهب"),
        "formal" to listOf("صياغة متقنة وذوق رفيع", "نقدّم لكم أحدث تشكيلاتنا", "عناية بأدق التفاصيل"),
        "gulf" to listOf("كشختج تبدأ من هني", "زينة تستاهلج", "دلّعي روحج بالذهب"),
        "yemeni" to listOf("زينة العروسة على أصولها", "ذهب يفرّح القلب", "جمالك يستاهل"),
        "sales" to listOf("وصلت التشكيلة الجديدة", "اختاري قطعتك اليوم", "تواصلي معنا لحجز قطعتك"),
    )
    private val en = mapOf(
        "luxury" to listOf("Details worthy of you", "Luxury, told in gold"), "royal" to listOf("A royal presence"), "romantic" to listOf("A promise that shines"),
        "modern" to listOf("Wear your light"), "short" to listOf("Simply brilliant"), "formal" to listOf("Refined craftsmanship"),
        "sales" to listOf("The new collection is here", "Reserve yours today"),
    )
    fun of(tone: String, arabic: Boolean = true): List<String> = (if (arabic) ar else en)[tone] ?: (if (arabic) ar else en).getValue("luxury")
}
