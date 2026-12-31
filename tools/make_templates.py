#!/usr/bin/env python3
"""Source of the built-in templates. Run from the repository root: python3 tools/make_templates.py
Each template is written to app/src/main/assets/templates/<id>.json (format: docs/TEMPLATES_AR.md)."""
import json, pathlib

OUT = pathlib.Path("app/src/main/assets/templates")
FX = dict(sweep="LIGHT_SWEEP", glint="GLINT", metal="METAL_SHINE", spot="SPOTLIGHT", rim="RIM_LIGHT", dark="FROM_DARK", soft="FOCUS_BLUR", depth="DEPTH",
          tilt="TILT_SHIFT", mirror="FLOOR_REFLECTION", caustics="CAUSTICS", ripple="WATER_RIPPLE", satin="SATIN_WAVES", shadow="SHADOW_MOTION", fire="DIAMOND_FIRE",
          bloom="BLOOM", spark="SPARKLES", gold="GOLD_DUST", ddust="DIAMOND_DUST", bokeh="BOKEH", leak="LIGHT_LEAK", flare="LENS_FLARE", fog="FOG", smoke="SMOKE",
          rain="RAIN", rays="LIGHT_RAYS", grain="GRAIN", vig="VIGNETTE", bars="LETTERBOX", glow="SOFT_GLOW")
TR = dict(cut="CUT", fade="DISSOLVE", blur="BLUR", zoom="ZOOM", flash="WHITE_FLASH", sweep="LIGHT_SWEEP", gold="GOLD_DUST", diamond="DIAMOND_SPARK", glitch="GLITCH",
          spin="SPIN", slide="SLIDE", up="SLIDE_UP", swipe="SWIPE", circle="CIRCLE_REVEAL", rhomb="DIAMOND_REVEAL", shake="CAMERA_SHAKE", whip="WHIP_PAN", match="MATCH_CUT",
          luma="LUMA_FADE", morph="MORPH", liquid="LIQUID", glass="GLASS", lux="LUXURY_REVEAL", black="BLACKOUT", through="SEAMLESS_ZOOM", mblur="MOTION_BLUR", crystal="CRYSTAL")
BG = dict(black=("GRADIENT", "#050505", "#1E1A15"), velvet=("VELVET", "#060506", "#2A2628"), red=("VELVET", "#2A0508", "#7A1520"), green=("VELVET", "#041A12", "#125A3E"),
          marble=("MARBLE", "#F3F0EC", "#A9A39B"), nero=("MARBLE", "#0D0D0F", "#B89A62"), silk=("SILK", "#8F7A5C", "#F2E4CC"), blacksilk=("SILK", "#0A0909", "#4A423A"),
          rosesilk=("SILK", "#8A5F58", "#F3D9D0"), sand=("SAND", "#8A6A3C", "#E6CB94"), water=("WATER", "#071A22", "#5FA6B5"), stage=("STAGE", "#040404", "#4B3E2A"),
          white=("STAGE", "#D9D4CC", "#FFFFFF"), blur=("BLURRED_MEDIA", "#000000", "#000000"), emerald=("GRADIENT", "#03130D", "#0F4632"), pearl=("GRADIENT", "#E9E2D8", "#FFFDF9"),
          rose=("GRADIENT", "#2A1416", "#8A5650"), night=("GRADIENT", "#060A1A", "#24305E"), burgundy=("GRADIENT", "#16060A", "#5A1626"))

def bg(n): p, a, b = BG[n]; return dict(pattern=p, c1=a, c2=b)
def fx(s): return {FX[k]: float(v) for k, v in (x.split(":") for x in s.split())} if s else {}

def S(slot, w, motion, tr="fade", ms=600, f="", k=1.0, card=False, b=None, rep=False, ease=None, speed=1.0, keys=None):
    d = dict(slot=slot, weight=w, motion=dict(type=motion, intensity=k), transition=dict(type=TR[tr], ms=ms))
    if ease: d["motion"]["easing"] = ease
    if keys: d["motion"]["keys"] = [dict(zip(("t", "zoom", "x", "y", "rot"), x)) for x in keys]
    if f: d["fx"] = fx(f)
    if card: d["fit"] = "CARD"
    if b: d["bg"] = bg(b)
    if rep: d["repeat"] = True
    if speed != 1.0: d["speed"] = speed
    return d

def T(text, a=0.0, b=1.0, y=.76, size=.058, anim="RISE", style="GOLD", font=None, end=False, x=.5, shine=True):
    d = {"text": text, "from": a, "to": b, "y": y, "size": size, "anim": anim, "style": style, "x": x}
    if font: d["font"] = font
    if end: d["onEnd"] = True
    if not shine: d["shine"] = False
    return d

END = [T("{brand}", y=.42, size=.085, anim="SCALE", end=True), T("{slogan}", y=.60, size=.040, anim="FADE", end=True, style="PEARL"), T("{contact}", y=.68, size=.038, anim="RISE", end=True)]
ENDK = [T("{brand}", y=.42, size=.085, anim="SCALE", end=True, style="BLACK"), T("{slogan}", y=.60, size=.040, anim="FADE", end=True, style="BLACK", shine=False), T("{contact}", y=.68, size=.038, end=True, style="BLACK", shine=False)]
def E(w, b="black", tr="black", ms=700, f="gold:.35 vig:.4"): return S("END", w, "STATIC", tr, ms, f, b=b)

L = []
def add(id, ar, en, dar, den, cats, sec, look, light, back, f, scenes, texts, logo="GOLD_SHINE", mn=1, mx=20, loop=False):
    L.append(dict(id=id, name=ar, nameEn=en, description=dar, descriptionEn=den, categories=cats.split(), durationMs=int(sec * 1000), look=look, light=light, bg=bg(back),
                  fx=fx(f), scenes=scenes, texts=texts, logoAnim=logo, minMedia=mn, maxMedia=mx, loop=loop))

add("royal_ring_ad", "الإعلان الملكي", "Royal Ad", "ظهور من الظلام ثم ماكرو على الحجر ومرور ضوء على الذهب", "Out of the dark, macro on the stone, light over the gold",
    "single royal ring diamond gold cinematic calm black", 15, "ROYAL_GOLD", "#FFD48A", "black", "vig:.45 bloom:.25",
    [S("HERO", 2, "REVEAL", f="gold:.25", k=.8), S("SAME", 3, "PUSH_IN", "luma", 900, "rim:.4"), S("SAME", 3, "MACRO", "blur", 700, "glint:.55 fire:.4 tilt:.6"),
     S("SAME", 3, "ORBIT", "fade", 900, "sweep:.8 metal:.35"), S("MEDIA", 2, "DEPTH", "sweep", 800, "soft:.6 gold:.3"), E(2, "black", "black", 800)],
    [T("{tagline}", .82, 1, .74, .062, "WRITE")] + END, "FROM_DARK", mx=3)
add("one_take_macro", "لقطة واحدة", "One Take", "حركة واحدة متصلة تسافر فوق تفاصيل القطعة دون أي قطع", "One unbroken move that travels over the details",
    "single macro detail calm silent loop ring diamond", 10, "PREMIUM_MACRO", "#FFF1DA", "black", "vig:.35",
    [S("HERO", 8.2, "CUSTOM", f="glint:.45 tilt:.7 sweep:.4", ease="EASE", keys=[(0, 1.05, .5, .5, 0), (.3, 2.1, .42, .36, 2), (.62, 2.4, .60, .52, -2), (1, 1.1, .5, .5, 0)]), E(1.8, "black", "luma", 900)],
    [T("{product}", .70, 1, .80, .050, "BLUR_IN", "PEARL")] + END, "CINEMATIC", mx=1)
add("mystery_box", "سرّ العلبة", "The Secret Box", "شق ضوء يتسع تدريجياً كأن علبة المجوهرات تُفتح", "A widening slit of light, like a box being opened",
    "mystery box gift romantic single black", 12, "LUXURY_BLACK", "#FFDCA0", "red", "vig:.5 smoke:.3",
    [S("BLANK", 1.6, "STATIC", f="gold:.2 dark:.9"), S("HERO", 2.4, "LIGHT_REVEAL", "lux", 1300, "rim:.6"), S("SAME", 2.4, "DETAIL_ZOOM", "luma", 700, "glint:.6"),
     S("MEDIA", 2.4, "PULL_BACK", "fade", 800, "sweep:.6", rep=True), E(2, "red", "lux", 1200)],
    [T("{tagline}", .02, .24, .50, .060, "BLUR_IN"), T("{product}", .68, .98, .80, .046, "FADE", "PEARL")] + END, "FROM_DARK", mx=5)
add("beat_flash", "نبض الذهب", "Gold Pulse", "قصّات سريعة على الإيقاع مع ومضات قصيرة ودفعات كاميرا", "Rapid cuts on the beat, short flashes and camera hits",
    "fast music multi gold women new bracelet", 10, "ROYAL_GOLD", "#FFE0A0", "black", "bloom:.3 vig:.25",
    [S("HERO", .9, "DYNAMIC", k=1.2, f="glint:.6"), S("MEDIA", .55, "SPEED_RAMP", "flash", 160, rep=True), S("MEDIA", .55, "DYNAMIC", "cut", 0, "sweep:.7", rep=True), S("MEDIA", .8, "WHIP_PAN", "whip", 260, rep=True),
     S("HERO", 1.2, "MACRO", "through", 320, "glint:.7"), E(1.5, "black", "flash", 220)],
    [T("{tagline}", .05, .45, .20, .070, "SCALE", font="TAJAWAL_BOLD"), T("{price}", .60, 1, .80, .070, "DROP", font="TAJAWAL_BOLD")] + END, "LIGHT_REFLECTION", mn=3, mx=16)
add("magazine_cover", "غلاف مجلة", "Magazine", "بطاقات بإطار واسع وفراغ أبيض ونص تحريري صغير", "Framed plates, white space and small editorial type",
    "magazine white calm women set necklace", 14, "LUXURY_EDITORIAL", "#FFFFFF", "pearl", "grain:.25",
    [S("HERO", 3, "ZOOM_OUT", card=True, k=.7), S("MEDIA", 2.2, "SLIDE", "up", 800, card=True, rep=True), S("MEDIA", 2.2, "TILT_UP", "swipe", 800, rep=True), E(2, "pearl", "fade", 700, "")],
    [T("{collection}", 0, .2, .10, .034, "FADE", "BLACK"), T("{tagline}", .04, .48, .855, .050, "WRITE", "BLACK", shine=False), T("{product}", .55, .98, .87, .040, "FADE", "BLACK", shine=False)] + ENDK, "WRITE", mn=2, mx=8)
add("clean_white", "الأبيض النقي", "Clean White", "عرض منتج واضح على خلفية بيضاء بحركات قصيرة دقيقة", "Clear product view on white with short, precise moves",
    "white store diamond white_gold single new", 12, "PEARL_WHITE", "#FFFFFF", "white", "",
    [S("HERO", 2.4, "PUSH_IN", card=True, f="mirror:.8", k=.8), S("MEDIA", 1.9, "PARALLAX", "blur", 500, rep=True), S("MEDIA", 1.9, "ZOOM_IN", "fade", 500, "mirror:.8", card=True, rep=True), E(1.8, "white", "fade", 600, "")],
    [T("{product}", .03, .30, .86, .048, "RISE", "BLACK", shine=False), T("{karat}", .34, .62, .86, .044, "FADE", "BLACK", shine=False), T("{price}", .66, 1, .86, .060, "SCALE", "BLACK", shine=False)] + ENDK, "CINEMATIC", mx=10)
add("diamond_fire", "نار الألماس", "Diamond Fire", "ماكرو بارد مع تحلل ضوئي على الأحجار وغبار ألماس", "Cool macro, dispersion on the stones and diamond dust",
    "diamond white_gold macro detail ring bridal cinematic", 13, "PURE_DIAMOND", "#EAF4FF", "night", "vig:.4 ddust:.35 bloom:.3",
    [S("HERO", 2.2, "FOCUS_PULL", f="fire:.8 glint:.6"), S("SAME", 2.0, "DETAIL_ZOOM", "crystal", 700, "fire:1 glint:.8 tilt:.6"), S("MEDIA", 2.0, "ORBIT", "diamond", 900, "fire:.7 rim:.5", rep=True), S("SAME", 1.8, "MACRO", "blur", 500, "fire:.9 glint:.7", rep=True), E(2, "night", "diamond", 900, "ddust:.7 vig:.4")],
    [T("{stone}", .30, .60, .80, .048, "BLUR_IN", "SILVER"), T("{tagline}", .66, 1, .78, .054, "WORDS", "SILVER")] + END, "DIAMOND_PARTICLES", mx=6)
add("pearl_whisper", "همس اللؤلؤ", "Pearl Whisper", "تلاشيات طويلة وأمواج ساتان ناعمة وضوء دافئ", "Long dissolves, satin light waves, warm light",
    "pearl calm women romantic earring necklace white silent", 15, "PEARL_WHITE", "#FFF4E2", "silk", "glow:.5",
    [S("HERO", 3.4, "FLOAT", f="satin:.8"), S("MEDIA", 3, "ZOOM_OUT", "fade", 1500, "satin:.6 bokeh:.5", rep=True), S("MEDIA", 3, "FLOAT", "morph", 1400, "satin:.7", card=True, rep=True), E(2.4, "silk", "fade", 1200, "satin:.5")],
    [T("{tagline}", .16, .60, .80, .054, "FADE", "PEARL", font="AREF_RUQAA")] + END, "CINEMATIC", mx=6)
add("emerald_court", "بلاط الزمرد", "Emerald Court", "مخمل أخضر وبقعة ضوء تتبع الحجر الكريم", "Green velvet and a spotlight that follows the gemstone",
    "gemstone emerald royal necklace set black", 14, "EMERALD_LUXURY", "#F4E3B0", "green", "vig:.4 bloom:.2",
    [S("HERO", 2.6, "PULL_BACK", f="spot:.7 glint:.4"), S("MEDIA", 2.4, "ZOOM_IN", "gold", 1000, "mirror:.7 sweep:.5", card=True, rep=True), S("SAME", 2.0, "TRACK", "luma", 800, "spot:.5 glint:.5", rep=True), E(2.2, "green", "gold", 1000)],
    [T("{stone}", .06, .34, .80, .056, "WRITE"), T("{tagline}", .55, 1, .84, .050, "RISE")] + END, "GOLD_SHINE", mx=7)
add("bridal_promise", "وعد العروس", "Bridal Promise", "إيقاع رومانسي مع بوكيه وتسريبات ضوء دافئة", "Romantic pacing with bokeh and warm light leaks",
    "bridal romantic ring diamond women calm", 16, "SOFT_CHAMPAGNE", "#FFE9CC", "rosesilk", "glow:.45 bokeh:.5",
    [S("HERO", 2.8, "RACK_FOCUS", f="leak:.4"), S("MEDIA", 2.4, "SLIDE", "blur", 1000, "glint:.35", rep=True), S("MEDIA", 2.4, "CIRCULAR", "circle", 1100, "leak:.35", rep=True), S("HERO", 2.2, "PUSH_IN", "fade", 1000, "glint:.5"), E(2.4, "rosesilk", "fade", 1100, "bokeh:.4")],
    [T("{tagline}", .08, .42, .78, .062, "WORDS", "PEARL", font="AREF_RUQAA"), T("{product}", .62, .98, .80, .044, "FADE", "PEARL")] + END, "WRITE", mn=2, mx=8)
add("twin_rings", "الدبلتان", "Two Bands", "قطعتان بالتناوب يجمعهما مشهد أخير واحد", "Two pieces in dialogue, joined in one last shot",
    "bridal ring compare romantic men women", 12, "ROSE_GOLD", "#FFDCC8", "rose", "vig:.3",
    [S("MEDIA", 1.7, "PAN_RIGHT", f="metal:.5"), S("MEDIA", 1.7, "PAN_LEFT", "swipe", 700, "metal:.5"), S("MEDIA", 1.4, "MACRO", "match", 600), S("MEDIA", 1.4, "MACRO", "match", 600), S("HERO", 2.4, "PULL_BACK", "liquid", 900, "sweep:.6 glint:.4"), E(2, "rose", "fade", 800)],
    [T("{tagline}", .62, 1, .80, .056, "BLUR_IN", "ROSE")] + END, "LIGHT_REFLECTION", mn=2, mx=5)
add("catalog_gallery", "الكتالوج المتحرك", "Moving Catalogue", "كل قطعة في بطاقة أنيقة بإيقاع ثابت", "Each piece on its own card at a steady pace",
    "catalog multi store set price new", 18, "NATURAL_PRODUCT", "#FFF1D8", "marble", "",
    [S("MEDIA", 1.8, "ZOOM_IN", "slide", 550, "mirror:.6", card=True, rep=True, k=.6), S("MEDIA", 1.8, "STATIC", "up", 550, "mirror:.6 sweep:.5", card=True, rep=True), E(2, "marble", "fade", 600, "")],
    [T("{collection}", 0, .95, .09, .044, "FADE", "BLACK", shine=False), T("{contact}", .1, .95, .92, .032, "FADE", "BLACK", shine=False)] + ENDK, "GOLD_SHINE", mn=3, mx=20)
add("offer_countdown", "عرض لا يتكرر", "Special Offer", "السعر السابق ثم الحالي بضربات واضحة مناسبة للعروض", "Old price, then the new one, with clear hits",
    "sale price store fast gold", 10, "ROYAL_GOLD", "#FFDFA0", "burgundy", "vig:.3",
    [S("HERO", 1.6, "SPEED_RAMP", f="sweep:.8"), S("MEDIA", 1.3, "DYNAMIC", "shake", 300, card=True, rep=True), S("MEDIA", 1.3, "PUSH_IN", "mblur", 380, rep=True), S("HERO", 2.2, "ZOOM_IN", "through", 420, "spot:.5 glint:.5", card=True), E(1.7, "burgundy", "flash", 260)],
    [T("{offer}", .0, .30, .14, .064, "DROP", font="TAJAWAL_BOLD"), T("{discount}", .12, .52, .84, .10, "SCALE", font="TAJAWAL_BOLD"), T("{old_price}", .54, .72, .80, .050, "FADE", "PEARL", shine=False), T("{price}", .72, 1, .84, .090, "DROP", font="TAJAWAL_BOLD")] + END, "GOLD_SHINE", mx=8)
add("eid_joy", "فرحة العيد", "Eid Joy", "ليل وغبار ذهبي وعدسات ضوء بروح العيد", "Night, gold dust and soft flares for Eid",
    "eid gift gold women kids new", 13, "ROYAL_GOLD", "#FFD98E", "night", "gold:.55 vig:.35",
    [S("BLANK", 1.8, "STATIC", f="gold:1 bokeh:.8 flare:.5"), S("HERO", 2.4, "DEPTH", "gold", 1100, "glint:.4"), S("MEDIA", 1.9, "FLOAT", "circle", 800, "bokeh:.4", rep=True), S("MEDIA", 1.9, "PAN_RIGHT", "gold", 900, "sweep:.6", rep=True), E(2.1, "night", "gold", 1000, "gold:.8 flare:.4")],
    [T("عيدكم مبارك", 0, .15, .46, .100, "WRITE", font="AREF_RUQAA"), T("{tagline}", .26, .70, .82, .052, "RISE"), T("{offer}", .74, 1, .82, .056, "SCALE")] + END, "DIAMOND_PARTICLES", mx=8)
add("ramadan_nights", "ليالي رمضان", "Ramadan Nights", "أشعة ضوء هادئة وظلال متحركة كضوء الفوانيس", "Quiet rays and moving shadows, like lantern light",
    "ramadan calm gift gold heritage", 15, "CINEMATIC_JEWELRY", "#FFC97A", "emerald", "rays:.6 gold:.25 vig:.4",
    [S("BLANK", 2, "STATIC", f="rays:1 gold:.6"), S("HERO", 2.8, "TILT_DOWN", "luma", 1200, "shadow:.6"), S("MEDIA", 2.4, "PARALLAX", "fade", 1200, "shadow:.5 metal:.3", rep=True), S("MEDIA", 2.4, "TILT_UP", "black", 900, "rim:.4", rep=True), E(2.3, "emerald", "luma", 1100, "rays:.7 gold:.4")],
    [T("رمضان كريم", 0, .15, .46, .100, "BLUR_IN", font="AMIRI_BOLD"), T("{tagline}", .30, .78, .82, .050, "WORDS")] + END, "FROM_DARK", mx=7)
add("yemeni_heritage", "أصالة يمنية", "Yemeni Heritage", "حبيبات فيلم وحركة بطيئة على النقش اليدوي بخط الرقعة", "Film grain and slow moves over hand engraving",
    "yemeni heritage bridal set necklace calm gold", 16, "CINEMATIC_JEWELRY", "#FFCF8C", "sand", "grain:.5 vig:.45",
    [S("HERO", 3, "TILT_UP", f="shadow:.4"), S("SAME", 2.6, "TRACK", "luma", 900, "tilt:.5 metal:.4"), S("MEDIA", 2.4, "PAN_LEFT", "gold", 1100, "shadow:.35", rep=True), S("MEDIA", 2.4, "ZOOM_OUT", "fade", 900, "mirror:.4", card=True, rep=True), E(2.4, "sand", "gold", 1100, "vig:.5")],
    [T("{tagline}", .04, .36, .82, .066, "WRITE", font="AREF_RUQAA"), T("{product}", .55, .95, .86, .044, "FADE", "PEARL")] + END, "WRITE", mx=7)
add("gulf_glamour", "فخامة خليجية", "Gulf Glamour", "رخام أسود وعروق ذهبية ولمعان معدني قوي", "Black marble, gold veins and strong metallic shine",
    "gulf set necklace bracelet gold royal women", 13, "LUXURY_BLACK", "#FFD890", "nero", "bloom:.35 vig:.3",
    [S("HERO", 2.4, "DOLLY_ZOOM", f="metal:.8"), S("MEDIA", 1.9, "SLIDE", "sweep", 700, "metal:.6 mirror:.6", card=True, rep=True), S("MEDIA", 1.7, "ORBIT", "rhomb", 700, "sweep:.8", rep=True), S("HERO", 2, "DETAIL_ZOOM", "sweep", 700, "glint:.7 metal:.5"), E(2, "nero", "sweep", 800, "gold:.4")],
    [T("{tagline}", .05, .42, .82, .060, "SCALE", font="REEM_KUFI"), T("{karat}", .55, .80, .84, .050, "FADE")] + END, "LIGHT_REFLECTION", mx=9)
add("mens_edge", "الحضور الرجالي", "Men's Edge", "تباين عالٍ وزوايا حادة وحركة محسوبة", "High contrast, hard edges, measured motion",
    "men black ring bracelet white_gold cinematic", 11, "LUXURY_BLACK", "#E8EEF5", "black", "bars:.7 smoke:.4 grain:.2",
    [S("HERO", 2.2, "SLIDE", f="rim:.8"), S("MEDIA", 1.7, "TILT_DOWN", "glass", 600, "rim:.6 metal:.4", rep=True), S("MEDIA", 1.5, "SPEED_RAMP", "mblur", 420, "rim:.5", rep=True), E(1.8, "black", "glass", 700, "smoke:.5 vig:.4")],
    [T("{tagline}", .10, .60, .80, .056, "WRITE", "SILVER", font="TAJAWAL_BOLD"), T("{product}", .66, 1, .80, .044, "FADE", "SILVER")] + END, "LIGHT_REFLECTION", mx=8)
add("little_star", "نجمتي الصغيرة", "Little Star", "حركة مرحة وناعمة لمجوهرات الأطفال", "Playful, gentle motion for children's pieces",
    "kids gift white fast bracelet necklace", 10, "SOFT_CHAMPAGNE", "#FFF3D6", "pearl", "bokeh:.6 glow:.3",
    [S("HERO", 1.9, "FLOAT", card=True, k=1.3), S("MEDIA", 1.5, "ROTATE", "circle", 600, "spark:.5", rep=True), S("MEDIA", 1.5, "FLOAT", "up", 500, card=True, rep=True, k=1.3), E(1.7, "pearl", "circle", 600, "bokeh:.5")],
    [T("{tagline}", .05, .60, .86, .058, "WORDS", "ROSE", font="EL_MESSIRI"), T("{price}", .66, 1, .86, .058, "SCALE", "ROSE")] + ENDK, "CINEMATIC", mx=8)
add("before_after", "قبل وبعد", "Before & After", "مقارنة مباشرة بين صورتين بخط مسح واحد", "A direct comparison of two shots with one wipe",
    "before_after compare detail store", 9, "NATURAL_PRODUCT", "#FFFFFF", "black", "",
    [S("MEDIA", 2.6, "STATIC", k=.5), S("MEDIA", 2.6, "STATIC", "swipe", 1300, "glint:.4"), S("SAME", 2, "PUSH_IN", "cut", 0, "sweep:.6"), E(1.8, "black", "fade", 700)],
    [T("قبل", .04, .30, .12, .060, "FADE", "PEARL", shine=False), T("بعد", .42, .70, .12, .060, "FADE"), T("{tagline}", .74, 1, .82, .050, "RISE")] + END, "GOLD_SHINE", mn=2, mx=2)
add("seamless_loop", "الحلقة المستمرة", "Seamless Loop", "ينتهي حيث بدأ فيعاد تشغيله دون ملاحظة القطع", "Ends where it began, so replays are invisible",
    "loop single silent calm ring diamond", 8, "CINEMATIC_JEWELRY", "#FFE2AC", "black", "vig:.4 bloom:.2",
    [S("HERO", 8, "LOOP", f="glint:.5 rim:.3 metal:.3", ease="LINEAR")], [T("{brand}", 0, 1, .90, .034, "NONE", "PEARL", shine=False)], "FADE", mx=1, loop=True)
add("new_arrival", "وصل حديثاً", "Just Arrived", "تقديم مجموعة جديدة: لقطات سريعة ثم توقف على القطعة الأهم", "Fast teasers, then a hold on the key piece",
    "new launch multi store fast women", 12, "SOFT_CHAMPAGNE", "#FFE8C0", "silk", "vig:.2",
    [S("MEDIA", .8, "WHIP_PAN", k=.9), S("MEDIA", .8, "WHIP_PAN", "whip", 260, rep=True), S("MEDIA", .8, "PAN_RIGHT", "slide", 300, card=True, rep=True), S("HERO", 3.2, "PUSH_IN", "through", 500, "sweep:.6 glint:.5"), E(1.9, "silk", "blur", 600, "")],
    [T("وصل حديثاً", .02, .34, .16, .080, "DROP", font="REEM_KUFI"), T("{collection}", .02, .34, .24, .046, "FADE", "PEARL"), T("{product}", .62, 1, .82, .056, "RISE")] + END, "GOLD_SHINE", mn=3, mx=14)
add("collection_launch", "إطلاق المجموعة", "Collection Launch", "بناء سينمائي متصاعد ينتهي بكشف كبير", "A rising cinematic build to a big reveal",
    "launch set royal cinematic mystery", 20, "CINEMATIC_JEWELRY", "#FFD79A", "stage", "bars:.6 vig:.4",
    [S("BLANK", 1.8, "STATIC", f="smoke:.8 rays:.6"), S("MEDIA", 2.2, "LIGHT_REVEAL", "black", 900, "rim:.8"), S("MEDIA", 1.9, "MACRO", "black", 600, "rim:.6 tilt:.6", rep=True), S("MEDIA", 1.6, "TRACK", "luma", 600, "metal:.4", rep=True), S("HERO", 4, "PULL_BACK", "lux", 1300, "sweep:.8 glint:.6 gold:.5"), E(2.6, "stage", "black", 900, "gold:.5 rays:.4")],
    [T("{collection}", .0, .13, .48, .070, "BLUR_IN"), T("{tagline}", .68, 1, .80, .058, "WORDS")] + END, "FROM_DARK", mn=2, mx=9)
add("price_cards", "بطاقات الأسعار", "Price Cards", "المنتج والسعر والمواصفات التي تدخلها أنت بوضوح", "The product, price and specs you typed, clearly",
    "price store catalog single gold", 11, "NATURAL_PRODUCT", "#FFEBC4", "velvet", "vig:.25",
    [S("HERO", 2.8, "ZOOM_IN", f="mirror:.7", card=True, k=.7), S("SAME", 2.2, "MACRO", "slide", 600, "glint:.4"), S("MEDIA", 2.2, "ZOOM_IN", "slide", 600, "mirror:.7 sweep:.5", card=True, rep=True, k=.7), E(1.9, "velvet", "fade", 600)],
    [T("{product}", .0, 1, .10, .054, "FADE"), T("{karat}", .08, .36, .85, .046, "RISE", "PEARL"), T("{weight}", .38, .64, .85, .046, "RISE", "PEARL"), T("{price}", .66, 1, .86, .076, "SCALE")] + END, "GOLD_SHINE", mx=8)
add("water_mirage", "انعكاس الماء", "Water Mirage", "تموّج مائي وضوء كاوستيك حول القطعة", "Water ripple and caustic light around the piece",
    "pearl gemstone calm necklace earring women", 14, "PURE_DIAMOND", "#D8F1F5", "water", "vig:.3",
    [S("HERO", 2.8, "FLOAT", f="caustics:.7 ripple:.5"), S("MEDIA", 2.3, "FLOAT", "liquid", 1200, "caustics:.4", card=True, rep=True), S("MEDIA", 2.3, "DEPTH", "liquid", 1200, "ripple:.7 caustics:.5", rep=True), E(2.2, "water", "liquid", 1100, "")],
    [T("{tagline}", .10, .60, .82, .054, "BLUR_IN", "SILVER")] + END, "CINEMATIC", mx=7)
add("golden_sands", "رمال ذهبية", "Golden Sands", "ضوء شمس منخفض وظلال تعبر فوق الذهب", "Low sun and shadows crossing the gold",
    "gold gulf heritage bracelet necklace white", 13, "ROYAL_GOLD", "#FFD08A", "sand", "leak:.45",
    [S("HERO", 2.6, "PAN_RIGHT", f="shadow:.6"), S("MEDIA", 2.1, "ZOOM_OUT", "sweep", 900, "shadow:.4", card=True, rep=True), S("MEDIA", 2.1, "CIRCULAR", "gold", 1000, "sweep:.7", rep=True), E(2, "sand", "sweep", 900, "leak:.3")],
    [T("{tagline}", .08, .58, .84, .056, "WRITE", "PEARL", font="AMIRI_BOLD"), T("{karat}", .66, 1, .84, .050, "RISE", "PEARL")] + END, "GOLD_SHINE", mx=8)
add("rose_romance", "رومانسية وردية", "Rose Romance", "حرير وردي وتركيز متنقل بين المقدمة والعمق", "Rose silk and focus shifting between planes",
    "rose_gold romantic gift ring women calm", 13, "ROSE_GOLD", "#FFD6C6", "rosesilk", "glow:.35",
    [S("HERO", 2.8, "FOCUS_PULL", f="satin:.5"), S("SAME", 2.2, "ORBIT", "morph", 1000, "metal:.6"), S("MEDIA", 2.2, "RACK_FOCUS", "blur", 900, "satin:.4 glint:.3", rep=True), S("MEDIA", 2.2, "SLIDE", "fade", 900, "mirror:.5", card=True, rep=True), E(2.1, "rosesilk", "blur", 900, "bokeh:.4")],
    [T("{tagline}", .08, .50, .82, .060, "WORDS", "PEARL", font="AREF_RUQAA")] + END, "WRITE", mx=7)
add("compare_trio", "أيّها تختارين؟", "Which One?", "مقارنة أنيقة بين عدة تصاميم بترتيب متوازن", "An even-handed look at several designs",
    "compare multi store new earring ring", 13, "NATURAL_PRODUCT", "#FFF0D4", "marble", "",
    [S("MEDIA", 1.8, "ZOOM_IN", "rhomb", 650, "mirror:.6", card=True, rep=True, k=.6), S("MEDIA", 1.8, "ZOOM_IN", "rhomb", 650, "mirror:.6", card=True, rep=True, k=.6), S("HERO", 1.6, "PULL_BACK", "crystal", 700, "sweep:.6"), E(2, "marble", "fade", 700, "")],
    [T("أيّها تختارين؟", .0, .70, .10, .062, "WORDS", "BLACK", font="REEM_KUFI", shine=False), T("{contact}", .72, 1, .88, .042, "RISE", "PEARL")] + ENDK, "GOLD_SHINE", mn=2, mx=8)
add("hook_two_seconds", "أول ثانيتين", "Two-Second Hook", "يبدأ بأجمل تفصيلة فوراً ثم يبتعد ليكشف القطعة", "Opens on the best detail, then pulls out",
    "fast music single detail women diamond", 9, "PREMIUM_MACRO", "#FFF0D0", "black", "bloom:.3 vig:.25",
    [S("HERO", .7, "MACRO", f="glint:.9", k=1.4), S("SAME", 1.3, "PULL_BACK", "through", 360, "sweep:.9 glint:.5"), S("MEDIA", 1.0, "DYNAMIC", "spin", 420, rep=True), S("MEDIA", 1.0, "WHIP_PAN", "glitch", 260, "glint:.5", rep=True), S("HERO", 1.6, "PUSH_IN", "zoom", 420, "glint:.6"), E(1.5, "black", "flash", 240)],
    [T("{tagline}", .04, .50, .82, .068, "SCALE", font="TAJAWAL_BOLD"), T("{price}", .66, 1, .82, .070, "DROP", font="TAJAWAL_BOLD")] + END, "LIGHT_REFLECTION", mx=10)
add("silk_editorial", "حرير أسود", "Black Silk", "لقطات طويلة صامتة وطيات حرير وضوء يمر ببطء", "Long silent shots, silk folds and slow light",
    "black calm silent magazine necklace set women", 17, "LUXURY_EDITORIAL", "#FFE8C8", "blacksilk", "grain:.2 vig:.35",
    [S("HERO", 3.8, "DEPTH", f="sweep:.5"), S("MEDIA", 3.2, "PULL_BACK", "luma", 1500, "satin:.5", card=True, rep=True), S("MEDIA", 3.2, "PAN_LEFT", "fade", 1500, "rim:.4", rep=True), E(2.6, "blacksilk", "fade", 1300, "")],
    [T("{tagline}", .20, .62, .84, .046, "FADE", "PEARL", font="AMIRI")] + END, "CINEMATIC", mx=6)
add("luxe_cinema", "سينما الفخامة", "Luxe Cinema", "إطار عريض وضباب وتوهج عدسة كإعلان سينمائي", "Widescreen, haze and flares like a film spot",
    "cinematic royal diamond necklace set mystery", 18, "CINEMATIC_JEWELRY", "#FFE0B0", "stage", "bars:1 fog:.45 vig:.35",
    [S("HERO", 3, "REVEAL", f="flare:.5"), S("MEDIA", 2.6, "PARALLAX", "black", 900, "rim:.5", rep=True), S("SAME", 2.2, "DETAIL_ZOOM", "luma", 800, "tilt:.7 glint:.5", rep=True), S("HERO", 2.6, "ORBIT", "fade", 1000, "sweep:.7 flare:.4"), E(2.6, "stage", "black", 1000, "flare:.5 smoke:.4")],
    [T("{tagline}", .55, .98, .80, .050, "BLUR_IN", "PEARL")] + END, "CINEMATIC", mx=7)
add("gift_moment", "لحظة الهدية", "The Gift", "تصاعد لطيف نحو القطعة مع ومضات نجوم محدودة", "A gentle build to the piece with a few star glints",
    "gift romantic box women rose_gold gold", 12, "SOFT_CHAMPAGNE", "#FFE6BE", "burgundy", "bokeh:.45 vig:.3",
    [S("MEDIA", 2, "ZOOM_IN", f="soft:.8"), S("HERO", 2.6, "LIGHT_REVEAL", "circle", 1000, "spark:.6"), S("MEDIA", 2, "FLOAT", "diamond", 900, "spark:.4", card=True, rep=True), E(2, "burgundy", "circle", 900, "bokeh:.5 gold:.3")],
    [T("{tagline}", .22, .70, .84, .060, "WORDS", font="EL_MESSIRI"), T("{offer}", .74, 1, .84, .050, "RISE")] + END, "DIAMOND_PARTICLES", mx=7)

OUT.mkdir(parents=True, exist_ok=True)
for f in OUT.glob("*.json"): f.unlink()
for i, t in enumerate(L): (OUT / f"{i:02d}_{t['id']}.json").write_text(json.dumps(dict(formatVersion=1, **t), ensure_ascii=False, indent=1), "utf-8")
print(len(L), "templates")
