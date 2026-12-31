package com.jewelreels.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true; isLenient = true }

enum class MediaKind { IMAGE, VIDEO }

@Serializable
data class Pt(val x: Float, val y: Float)

/** A reference to the untouched original. [highlights] are bright facets/reflections found by [MediaScorer]. */
@Serializable
data class MediaRef(
    val uri: String,
    val kind: MediaKind = MediaKind.IMAGE,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0,
    val focus: Pt = Pt(.5f, .5f),
    val highlights: List<Pt> = emptyList(),
    val score: Float = .5f,
    val bestStartMs: Long = 0,
    val hash: Long = 0,
    val name: String = "",
)

/** Every camera move the engine can really perform on a still or a clip. */
enum class MotionType {
    STATIC, ZOOM_IN, ZOOM_OUT, PUSH_IN, PULL_BACK, DOLLY_ZOOM, PAN_LEFT, PAN_RIGHT, TILT_UP, TILT_DOWN,
    ORBIT, CIRCULAR, MACRO, ROTATE, PARALLAX, DEPTH, FLOAT, FOCUS_PULL, RACK_FOCUS, WHIP_PAN, SPEED_RAMP,
    DETAIL_ZOOM, REVEAL, SLIDE, LIGHT_REVEAL, LOOP, DYNAMIC, TRACK, CUSTOM
}

enum class Easing { LINEAR, EASE, EASE_IN, EASE_OUT, EXPO, SMOOTH }

/** One camera keyframe: [t] is 0..1 inside the scene, [x]/[y] is the media point at the centre of the frame. */
@Serializable
data class CamKey(val t: Float, val zoom: Float = 1f, val x: Float = .5f, val y: Float = .5f, val rot: Float = 0f)

@Serializable
data class Motion(
    val type: MotionType = MotionType.PUSH_IN,
    val intensity: Float = 1f,
    val easing: Easing = Easing.SMOOTH,
    val reverse: Boolean = false,
    val keys: List<CamKey> = emptyList(),
)

enum class TransitionType {
    CUT, DISSOLVE, BLUR, ZOOM, WHITE_FLASH, LIGHT_SWEEP, GOLD_DUST, DIAMOND_SPARK, GLITCH, SPIN, SLIDE, SLIDE_UP,
    SWIPE, CIRCLE_REVEAL, DIAMOND_REVEAL, CAMERA_SHAKE, WHIP_PAN, MATCH_CUT, LUMA_FADE, MORPH, LIQUID, GLASS,
    LUXURY_REVEAL, BLACKOUT, SEAMLESS_ZOOM, MOTION_BLUR, CRYSTAL
}

@Serializable
data class Transition(val type: TransitionType = TransitionType.DISSOLVE, val ms: Int = 500)

/** The order is the index into the shader's uFx array: append only. */
enum class Fx {
    LIGHT_SWEEP, GLINT, METAL_SHINE, SPOTLIGHT, RIM_LIGHT, FROM_DARK, FOCUS_BLUR, DEPTH, TILT_SHIFT, FLOOR_REFLECTION,
    CAUSTICS, WATER_RIPPLE, SATIN_WAVES, SHADOW_MOTION, DIAMOND_FIRE,
    BLOOM, SPARKLES, GOLD_DUST, DIAMOND_DUST, BOKEH, LIGHT_LEAK, LENS_FLARE, FOG, SMOKE, RAIN, LIGHT_RAYS, GRAIN,
    VIGNETTE, LETTERBOX, SOFT_GLOW
}

enum class Fit { COVER, CARD }

enum class BgPattern { BLURRED_MEDIA, GRADIENT, VELVET, MARBLE, SILK, SAND, WATER, STAGE }

@Serializable
data class Background(val pattern: BgPattern = BgPattern.GRADIENT, val c1: String = "#0B0A0A", val c2: String = "#1C1814")

@Serializable
data class Scene(
    val id: String,
    val media: MediaRef? = null,
    val durationMs: Int = 2000,
    val trimStartMs: Long = 0,
    val speed: Float = 1f,
    val motion: Motion = Motion(),
    val transition: Transition = Transition(),
    val fx: Map<Fx, Float> = emptyMap(),
    val fit: Fit = Fit.COVER,
    val bg: Background? = null,
    val focus: Pt? = null,
    val keepAudio: Boolean = false,
    val isEnd: Boolean = false,
)

enum class TextStyle { GOLD, PEARL, ROSE, SILVER, EMERALD, BLACK, BRAND }
enum class TextAnim { NONE, FADE, RISE, WRITE, WORDS, BLUR_IN, SCALE, DROP }
enum class FontKey { AMIRI, AMIRI_BOLD, TAJAWAL, TAJAWAL_BOLD, EL_MESSIRI, REEM_KUFI, AREF_RUQAA, CINZEL, PLAYFAIR }

@Serializable
data class TextLayer(
    val id: String,
    val text: String,
    val startMs: Int,
    val endMs: Int,
    val style: TextStyle = TextStyle.GOLD,
    val font: FontKey = FontKey.EL_MESSIRI,
    val size: Float = .06f,
    val x: Float = .5f,
    val y: Float = .74f,
    val anim: TextAnim = TextAnim.RISE,
    val shine: Boolean = true,
    val shadow: Boolean = true,
    val outline: Boolean = false,
)

enum class LogoAnim { FADE, GOLD_SHINE, FROM_DARK, DIAMOND_PARTICLES, WRITE, LIGHT_REFLECTION, CINEMATIC }

@Serializable
data class LogoLayer(
    val path: String,
    val startMs: Int,
    val endMs: Int,
    val anim: LogoAnim = LogoAnim.GOLD_SHINE,
    val size: Float = .42f,
    val x: Float = .5f,
    val y: Float = .42f,
    val alpha: Float = 1f,
)

@Serializable
data class MusicTrack(
    val uri: String,
    val name: String = "",
    val volume: Float = 1f,
    val startMs: Long = 0,
    val fadeInMs: Int = 300,
    val fadeOutMs: Int = 1200,
    val bpm: Float = 0f,
    /** Sync points in reel time (ms): detected, or tapped by hand when [manual]. */
    val beats: List<Int> = emptyList(),
    val manual: Boolean = false,
    /** Cuts follow the music again whenever the track or its start changes. */
    val autoSync: Boolean = true,
    /** How strongly camera and light answer each beat. */
    val pulse: Float = 0f,
)

enum class LookPreset {
    NATURAL_PRODUCT, ROYAL_GOLD, PURE_DIAMOND, WHITE_GOLD, ROSE_GOLD, LUXURY_BLACK, PEARL_WHITE, EMERALD_LUXURY,
    SOFT_CHAMPAGNE, CINEMATIC_JEWELRY, PREMIUM_MACRO, LUXURY_EDITORIAL
}

@Serializable
data class Grade(
    val exposure: Float = 0f, val contrast: Float = 0f, val saturation: Float = 0f, val temperature: Float = 0f,
    val shadows: Float = 0f, val highlights: Float = 0f, val sharpness: Float = .2f,
    val splitShadow: String = "#000000", val splitHighlight: String = "#FFFFFF", val split: Float = 0f,
) {
    /** Product Fidelity Mode: light may change, the metal and stone colour may not. */
    fun faithful() = copy(
        exposure = exposure.coerceIn(-.35f, .35f), contrast = contrast.coerceIn(-.15f, .22f),
        saturation = saturation.coerceIn(-.06f, .08f), temperature = temperature.coerceIn(-.05f, .05f),
        highlights = highlights.coerceIn(-.4f, .15f), split = 0f,
    )
}

fun LookPreset.grade(): Grade = when (this) {
    LookPreset.NATURAL_PRODUCT -> Grade()
    LookPreset.ROYAL_GOLD -> Grade(.06f, .16f, .10f, .16f, -.10f, .05f, .30f, "#1A0F05", "#FFE2A0", .22f)
    LookPreset.PURE_DIAMOND -> Grade(.12f, .20f, -.12f, -.12f, .02f, .10f, .45f, "#0A1220", "#EAF4FF", .18f)
    LookPreset.WHITE_GOLD -> Grade(.10f, .10f, -.16f, -.07f, .08f, .02f, .32f, "#16181C", "#F4F7FA", .14f)
    LookPreset.ROSE_GOLD -> Grade(.08f, .08f, .06f, .09f, .06f, .0f, .25f, "#241013", "#FFD9CC", .20f)
    LookPreset.LUXURY_BLACK -> Grade(-.06f, .30f, -.04f, .03f, -.30f, .06f, .35f, "#050505", "#F6E7C8", .15f)
    LookPreset.PEARL_WHITE -> Grade(.20f, -.04f, -.08f, .02f, .18f, -.08f, .22f, "#2A2623", "#FFFBF3", .12f)
    LookPreset.EMERALD_LUXURY -> Grade(-.02f, .20f, .08f, -.03f, -.14f, .04f, .30f, "#03170F", "#EFF5DC", .24f)
    LookPreset.SOFT_CHAMPAGNE -> Grade(.14f, .02f, -.02f, .10f, .12f, -.10f, .18f, "#1E1812", "#FFF0D6", .18f)
    LookPreset.CINEMATIC_JEWELRY -> Grade(-.03f, .22f, .02f, .06f, -.16f, -.06f, .28f, "#07141A", "#FFDDAE", .26f)
    LookPreset.PREMIUM_MACRO -> Grade(.05f, .18f, .05f, .02f, -.05f, -.12f, .55f, "#0B0B0D", "#FFF6E6", .08f)
    LookPreset.LUXURY_EDITORIAL -> Grade(.08f, .12f, -.22f, .02f, .06f, -.06f, .24f, "#14130F", "#F7F2E8", .16f)
}

@Serializable
data class Project(
    val id: String,
    val name: String,
    val templateId: String = "",
    val seed: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val width: Int = 1080,
    val height: Int = 1920,
    val fps: Int = 30,
    val scenes: List<Scene> = emptyList(),
    val texts: List<TextLayer> = emptyList(),
    val logo: LogoLayer? = null,
    val watermark: LogoLayer? = null,
    val music: MusicTrack? = null,
    val look: LookPreset = LookPreset.NATURAL_PRODUCT,
    val grade: Grade? = null,
    val fx: Map<Fx, Float> = emptyMap(),
    val bg: Background = Background(),
    val light: String = "#FFE3B0",
    val fidelity: Boolean = true,
    val brandColor: String = "#D9B777",
) {
    val durationMs: Int get() = scenes.sumOf { it.durationMs }
    val aspect: Float get() = width.toFloat() / height
    fun effectiveGrade(): Grade = (grade ?: look.grade()).let { if (fidelity) it.faithful() else it }
    fun startOf(index: Int): Int = scenes.take(index).sumOf { it.durationMs }
}

@Serializable
data class BrandKit(
    val name: String = "", val slogan: String = "", val phone: String = "", val whatsapp: String = "",
    val instagram: String = "", val website: String = "", val address: String = "",
    val logoPath: String = "", val color: String = "#D9B777", val color2: String = "#0B0A0A",
    val font: FontKey = FontKey.EL_MESSIRI, val logoAnim: LogoAnim? = null,
    val autoApply: Boolean = true, val watermark: Boolean = false,
) {
    val contact: String get() = listOf(whatsapp, phone, instagram, website).firstOrNull { it.isNotBlank() } ?: ""
}

/** Only what the owner typed. Empty fields stay empty: nothing about the piece is ever invented. */
@Serializable
data class ProductInfo(
    val name: String = "", val code: String = "", val weight: String = "", val karat: String = "", val stone: String = "",
    val price: String = "", val oldPrice: String = "", val discount: String = "", val offer: String = "",
    val currency: String = "", val tagline: String = "", val collection: String = "",
)
