package com.jewelreels.app.ui

import com.jewelreels.core.*

fun MotionType.label() = when (this) {
    MotionType.STATIC -> tr("ثابت", "Static"); MotionType.ZOOM_IN -> tr("تقريب بطيء", "Slow zoom in"); MotionType.ZOOM_OUT -> tr("ابتعاد بطيء", "Slow zoom out"); MotionType.PUSH_IN -> tr("دخول سينمائي", "Push in")
    MotionType.PULL_BACK -> tr("انسحاب كاشف", "Pull back"); MotionType.DOLLY_ZOOM -> tr("دولي زوم", "Dolly zoom"); MotionType.PAN_LEFT -> tr("تحريك لليسار", "Pan left"); MotionType.PAN_RIGHT -> tr("تحريك لليمين", "Pan right")
    MotionType.TILT_UP -> tr("إمالة لأعلى", "Tilt up"); MotionType.TILT_DOWN -> tr("إمالة لأسفل", "Tilt down"); MotionType.ORBIT -> tr("قوس بالعمق", "Depth arc"); MotionType.CIRCULAR -> tr("حركة دائرية", "Circular")
    MotionType.MACRO -> tr("ماكرو", "Macro"); MotionType.ROTATE -> tr("دوران ناعم", "Smooth rotation"); MotionType.PARALLAX -> tr("بارالاكس 2.5D", "Parallax 2.5D"); MotionType.DEPTH -> tr("حركة العمق", "Depth motion")
    MotionType.FLOAT -> tr("طفو", "Floating"); MotionType.FOCUS_PULL -> tr("سحب التركيز", "Focus pull"); MotionType.RACK_FOCUS -> tr("تبديل التركيز", "Rack focus"); MotionType.WHIP_PAN -> tr("انتقال خاطف", "Whip pan")
    MotionType.SPEED_RAMP -> tr("تسارع", "Speed ramp"); MotionType.DETAIL_ZOOM -> tr("تكبير تفاصيل الألماس", "Diamond detail"); MotionType.REVEAL -> tr("كشف فاخر", "Luxury reveal"); MotionType.SLIDE -> tr("انزلاق", "Slide")
    MotionType.LIGHT_REVEAL -> tr("كشف بالضوء", "Light reveal"); MotionType.LOOP -> tr("حلقة", "Loop"); MotionType.DYNAMIC -> tr("ديناميكي", "Dynamic"); MotionType.TRACK -> tr("تتبع اللمعات", "Highlight tour"); MotionType.CUSTOM -> tr("مخصصة", "Keyframes")
}
fun Easing.label() = when (this) { Easing.LINEAR -> tr("منتظم", "Linear"); Easing.EASE -> tr("ناعم", "Ease"); Easing.EASE_IN -> tr("تسارع", "Ease in"); Easing.EASE_OUT -> tr("تباطؤ", "Ease out"); Easing.EXPO -> tr("حاد", "Expo"); Easing.SMOOTH -> tr("انسيابي", "Smooth") }
fun TransitionType.label() = when (this) {
    TransitionType.CUT -> tr("قطع", "Cut"); TransitionType.DISSOLVE -> tr("تلاشٍ", "Dissolve"); TransitionType.BLUR -> tr("ضبابي", "Blur"); TransitionType.ZOOM -> tr("زوم", "Zoom"); TransitionType.WHITE_FLASH -> tr("وميض أبيض", "White flash")
    TransitionType.LIGHT_SWEEP -> tr("مرور ضوء", "Light sweep"); TransitionType.GOLD_DUST -> tr("غبار الذهب", "Gold dust"); TransitionType.DIAMOND_SPARK -> tr("شرار الألماس", "Diamond spark"); TransitionType.GLITCH -> tr("تشويش", "Glitch"); TransitionType.SPIN -> tr("دوران", "Spin")
    TransitionType.SLIDE -> tr("انزلاق", "Slide"); TransitionType.SLIDE_UP -> tr("انزلاق لأعلى", "Slide up"); TransitionType.SWIPE -> tr("مسح", "Swipe"); TransitionType.CIRCLE_REVEAL -> tr("كشف دائري", "Circle reveal"); TransitionType.DIAMOND_REVEAL -> tr("كشف ماسي", "Diamond reveal")
    TransitionType.CAMERA_SHAKE -> tr("اهتزاز", "Shake"); TransitionType.WHIP_PAN -> tr("خاطف", "Whip pan"); TransitionType.MATCH_CUT -> tr("قطع متطابق", "Match cut"); TransitionType.LUMA_FADE -> tr("تلاشٍ ضوئي", "Luma fade"); TransitionType.MORPH -> tr("تحوّل", "Morph")
    TransitionType.LIQUID -> tr("سائل", "Liquid"); TransitionType.GLASS -> tr("زجاج", "Glass"); TransitionType.LUXURY_REVEAL -> tr("فتح العلبة", "Luxury reveal"); TransitionType.BLACKOUT -> tr("إظلام", "Blackout"); TransitionType.SEAMLESS_ZOOM -> tr("عبور متصل", "Seamless zoom")
    TransitionType.MOTION_BLUR -> tr("ضباب حركة", "Motion blur"); TransitionType.CRYSTAL -> tr("كريستال", "Crystal")
}
fun Fx.label() = when (this) {
    Fx.LIGHT_SWEEP -> tr("مرور الضوء", "Light sweep"); Fx.GLINT -> tr("لمعان على الانعكاسات", "Glints"); Fx.METAL_SHINE -> tr("بريق المعدن", "Metal shine"); Fx.SPOTLIGHT -> tr("بقعة ضوء", "Spotlight"); Fx.RIM_LIGHT -> tr("إضاءة الحواف", "Rim light")
    Fx.FROM_DARK -> tr("ظهور من الظلام", "From dark"); Fx.FOCUS_BLUR -> tr("عزل الخلفية", "Soft periphery"); Fx.DEPTH -> tr("عمق", "Depth"); Fx.TILT_SHIFT -> tr("عمق ماكرو", "Macro depth"); Fx.FLOOR_REFLECTION -> tr("انعكاس أرضي", "Floor reflection")
    Fx.CAUSTICS -> tr("ضوء كاوستيك", "Caustics"); Fx.WATER_RIPPLE -> tr("تموج الماء", "Water ripple"); Fx.SATIN_WAVES -> tr("أمواج ساتان", "Satin waves"); Fx.SHADOW_MOTION -> tr("ظلال متحركة", "Moving shadows"); Fx.DIAMOND_FIRE -> tr("نار الألماس", "Diamond fire")
    Fx.BLOOM -> tr("توهج", "Bloom"); Fx.SPARKLES -> tr("نجوم محددة", "Sparkles"); Fx.GOLD_DUST -> tr("ذرات ذهب", "Gold dust"); Fx.DIAMOND_DUST -> tr("غبار ألماس", "Diamond dust"); Fx.BOKEH -> tr("بوكيه", "Bokeh"); Fx.LIGHT_LEAK -> tr("تسرب ضوء", "Light leak")
    Fx.LENS_FLARE -> tr("وهج عدسة", "Lens flare"); Fx.FOG -> tr("ضباب", "Fog"); Fx.SMOKE -> tr("دخان", "Smoke"); Fx.RAIN -> tr("مطر خفيف", "Light rain"); Fx.LIGHT_RAYS -> tr("أشعة ضوء", "Light rays"); Fx.GRAIN -> tr("حبيبات فيلم", "Film grain")
    Fx.VIGNETTE -> tr("تعتيم الأطراف", "Vignette"); Fx.LETTERBOX -> tr("إطار سينمائي", "Letterbox"); Fx.SOFT_GLOW -> tr("نعومة", "Soft glow")
}
/** Presets keep the English names the owner chose. */
fun LookPreset.label() = when (this) { LookPreset.NATURAL_PRODUCT -> "Natural Product"; LookPreset.ROYAL_GOLD -> "Royal Gold"; LookPreset.PURE_DIAMOND -> "Pure Diamond"; LookPreset.WHITE_GOLD -> "White Gold"; LookPreset.ROSE_GOLD -> "Rose Gold"; LookPreset.LUXURY_BLACK -> "Luxury Black"
    LookPreset.PEARL_WHITE -> "Pearl White"; LookPreset.EMERALD_LUXURY -> "Emerald Luxury"; LookPreset.SOFT_CHAMPAGNE -> "Soft Champagne"; LookPreset.CINEMATIC_JEWELRY -> "Cinematic Jewelry"; LookPreset.PREMIUM_MACRO -> "Premium Macro"; LookPreset.LUXURY_EDITORIAL -> "Luxury Editorial" }
fun TextStyle.label() = when (this) { TextStyle.GOLD -> tr("ذهبي", "Gold"); TextStyle.PEARL -> tr("لؤلؤي", "Pearl"); TextStyle.ROSE -> tr("وردي", "Rose"); TextStyle.SILVER -> tr("فضي", "Silver"); TextStyle.EMERALD -> tr("زمردي", "Emerald"); TextStyle.BLACK -> tr("أسود", "Black"); TextStyle.BRAND -> tr("لون العلامة", "Brand") }
fun TextAnim.label() = when (this) { TextAnim.NONE -> tr("بدون", "None"); TextAnim.FADE -> tr("تلاشٍ", "Fade"); TextAnim.RISE -> tr("صعود", "Rise"); TextAnim.WRITE -> tr("كتابة", "Write on"); TextAnim.WORDS -> tr("كلمة كلمة", "Word by word"); TextAnim.BLUR_IN -> tr("من الضباب", "From blur"); TextAnim.SCALE -> tr("تكبير", "Scale"); TextAnim.DROP -> tr("ضربة", "Hit") }
fun FontKey.label() = when (this) { FontKey.AMIRI -> tr("أميري", "Amiri"); FontKey.AMIRI_BOLD -> tr("أميري عريض", "Amiri Bold"); FontKey.TAJAWAL -> tr("تجوال", "Tajawal"); FontKey.TAJAWAL_BOLD -> tr("تجوال عريض", "Tajawal Bold"); FontKey.EL_MESSIRI -> tr("المسيري", "El Messiri"); FontKey.REEM_KUFI -> tr("ريم كوفي", "Reem Kufi"); FontKey.AREF_RUQAA -> tr("عارف رقعة", "Aref Ruqaa"); FontKey.CINZEL -> "Cinzel"; FontKey.PLAYFAIR -> "Playfair" }
fun LogoAnim.label() = when (this) { LogoAnim.FADE -> tr("ظهور ناعم", "Soft fade"); LogoAnim.GOLD_SHINE -> tr("ظهور ذهبي", "Gold shine"); LogoAnim.FROM_DARK -> tr("من الظلام", "From dark"); LogoAnim.DIAMOND_PARTICLES -> tr("جزيئات الألماس", "Diamond particles"); LogoAnim.WRITE -> tr("كتابة", "Write on"); LogoAnim.LIGHT_REFLECTION -> tr("انعكاس ضوئي", "Light reflection"); LogoAnim.CINEMATIC -> tr("سينمائي", "Cinematic") }

val backgrounds: List<Pair<Background, () -> String>> = listOf(
    Background(BgPattern.GRADIENT, "#050505", "#1E1A15") to { tr("أسود", "Black") }, Background(BgPattern.STAGE, "#040404", "#4B3E2A") to { tr("منصة داكنة", "Dark stage") }, Background(BgPattern.STAGE, "#D9D4CC", "#FFFFFF") to { tr("أبيض نظيف", "Clean white") },
    Background(BgPattern.VELVET, "#060506", "#2A2628") to { tr("مخمل أسود", "Black velvet") }, Background(BgPattern.VELVET, "#2A0508", "#7A1520") to { tr("مخمل أحمر", "Red velvet") }, Background(BgPattern.VELVET, "#041A12", "#125A3E") to { tr("مخمل أخضر", "Green velvet") },
    Background(BgPattern.MARBLE, "#F3F0EC", "#A9A39B") to { tr("رخام أبيض", "White marble") }, Background(BgPattern.MARBLE, "#0D0D0F", "#B89A62") to { tr("رخام أسود ذهبي", "Black & gold marble") }, Background(BgPattern.SILK, "#8F7A5C", "#F2E4CC") to { tr("حرير شامبين", "Champagne silk") },
    Background(BgPattern.SILK, "#0A0909", "#4A423A") to { tr("حرير أسود", "Black silk") }, Background(BgPattern.SILK, "#8A5F58", "#F3D9D0") to { tr("ساتان وردي", "Rose satin") }, Background(BgPattern.SAND, "#8A6A3C", "#E6CB94") to { tr("رمال ذهبية", "Golden sand") },
    Background(BgPattern.WATER, "#071A22", "#5FA6B5") to { tr("ماء", "Water") }, Background(BgPattern.GRADIENT, "#E9E2D8", "#FFFDF9") to { tr("لؤلؤي", "Pearl") }, Background(BgPattern.GRADIENT, "#03130D", "#0F4632") to { tr("زمردي", "Emerald") }, Background(BgPattern.BLURRED_MEDIA, "#000000", "#000000") to { tr("الصورة مموهة", "Blurred photo") },
)

val categories: List<Pair<String, () -> String>> = listOf(
    "" to { tr("الكل", "All") }, "fav" to { tr("المفضلة", "Favourites") }, "custom" to { tr("قوالبي", "Mine") }, "single" to { tr("قطعة واحدة", "One piece") }, "multi" to { tr("عدة قطع", "Several pieces") }, "ring" to { tr("خواتم", "Rings") }, "bridal" to { tr("عرائس وخطوبة", "Bridal") },
    "necklace" to { tr("عقود وسلاسل", "Necklaces") }, "bracelet" to { tr("أساور", "Bracelets") }, "earring" to { tr("أقراط", "Earrings") }, "set" to { tr("أطقم", "Sets") }, "diamond" to { tr("ألماس", "Diamond") }, "gold" to { tr("ذهب أصفر", "Yellow gold") }, "white_gold" to { tr("ذهب أبيض", "White gold") },
    "rose_gold" to { tr("ذهب وردي", "Rose gold") }, "pearl" to { tr("لؤلؤ", "Pearl") }, "gemstone" to { tr("أحجار كريمة", "Gemstones") }, "women" to { tr("نسائي", "Women") }, "men" to { tr("رجالي", "Men") }, "kids" to { tr("أطفال", "Kids") }, "royal" to { tr("ملكي", "Royal") }, "heritage" to { tr("تراثي", "Heritage") },
    "yemeni" to { tr("يمني", "Yemeni") }, "gulf" to { tr("خليجي", "Gulf") }, "new" to { tr("وصول جديد", "New in") }, "launch" to { tr("إطلاق", "Launch") }, "price" to { tr("أسعار", "Prices") }, "sale" to { tr("عروض", "Offers") }, "catalog" to { tr("كتالوج", "Catalogue") }, "compare" to { tr("مقارنة", "Compare") }, "before_after" to { tr("قبل وبعد", "Before/after") },
    "gift" to { tr("هدايا", "Gifts") }, "eid" to { tr("العيد", "Eid") }, "ramadan" to { tr("رمضان", "Ramadan") }, "romantic" to { tr("رومانسي", "Romantic") }, "box" to { tr("فتح العلبة", "Box opening") }, "store" to { tr("إعلان متجر", "Store ad") }, "detail" to { tr("تفاصيل", "Details") }, "macro" to { tr("ماكرو", "Macro") }, "cinematic" to { tr("سينمائي", "Cinematic") },
    "fast" to { tr("سريع", "Fast") }, "calm" to { tr("هادئ", "Calm") }, "music" to { tr("على الإيقاع", "On the beat") }, "silent" to { tr("بدون موسيقى", "No music") }, "magazine" to { tr("مجلات", "Editorial") }, "mystery" to { tr("غامض", "Mystery") }, "white" to { tr("أبيض", "White") }, "black" to { tr("أسود", "Black") }, "loop" to { tr("حلقة", "Loop") },
)
val tones = mapOf<String, () -> String>("luxury" to { tr("فاخر", "Luxury") }, "royal" to { tr("ملكي", "Royal") }, "romantic" to { tr("رومانسي", "Romantic") }, "modern" to { tr("عصري", "Modern") }, "short" to { tr("مختصر", "Short") }, "formal" to { tr("رسمي", "Formal") }, "gulf" to { tr("خليجي", "Gulf") }, "yemeni" to { tr("يمني", "Yemeni") }, "sales" to { tr("تسويقي", "Sales") })
fun Template.title() = if (Lang.ar) name else nameEn.ifBlank { name }
fun Template.about() = if (Lang.ar) description else descriptionEn.ifBlank { description }
