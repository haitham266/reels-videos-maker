package com.jewelreels.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.caverock.androidsvg.SVG
import com.jewelreels.app.R
import com.jewelreels.core.FontKey
import com.jewelreels.core.TextLayer
import com.jewelreels.core.TextStyle
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class TextImage(val bitmap: Bitmap, /** Word boxes, 0..1 of the bitmap, in reading order. */ val words: List<RectF>, val rtl: Boolean)

object Overlays {
    fun fontRes(k: FontKey) = when (k) {
        FontKey.AMIRI -> R.font.amiri_regular; FontKey.AMIRI_BOLD -> R.font.amiri_bold
        FontKey.TAJAWAL -> R.font.tajawal_medium; FontKey.TAJAWAL_BOLD -> R.font.tajawal_bold
        FontKey.EL_MESSIRI -> R.font.el_messiri; FontKey.REEM_KUFI -> R.font.reem_kufi
        FontKey.AREF_RUQAA -> R.font.aref_ruqaa; FontKey.CINZEL -> R.font.cinzel; FontKey.PLAYFAIR -> R.font.playfair
    }

    /** Latin display faces hold no Arabic glyphs: Arabic text then uses an Arabic face instead of a system fallback. */
    fun face(ctx: Context, k: FontKey, text: String): Typeface {
        val arabic = text.any { it in '\u0600'..'\u06FF' }
        return ResourcesCompat.getFont(ctx, fontRes(if (arabic && (k == FontKey.CINZEL || k == FontKey.PLAYFAIR)) FontKey.EL_MESSIRI else k))!!
    }

    fun colors(s: TextStyle, brand: String): IntArray = when (s) {
        TextStyle.GOLD -> intArrayOf(0xFFFFF3CF.toInt(), 0xFFE9C46F.toInt(), 0xFFB98A35.toInt(), 0xFFF7DC95.toInt())
        TextStyle.ROSE -> intArrayOf(0xFFFFEDE6.toInt(), 0xFFE8AE98.toInt(), 0xFFB9735F.toInt(), 0xFFF6CDBD.toInt())
        TextStyle.SILVER -> intArrayOf(0xFFFFFFFF.toInt(), 0xFFD5DAE0.toInt(), 0xFF9AA2AC.toInt(), 0xFFF0F3F6.toInt())
        TextStyle.EMERALD -> intArrayOf(0xFFD9F5E4.toInt(), 0xFF5FBF92.toInt(), 0xFF1F7A54.toInt(), 0xFFA6E3C4.toInt())
        TextStyle.PEARL -> intArrayOf(0xFFFFFDF8.toInt(), 0xFFF6EFE4.toInt())
        TextStyle.BLACK -> intArrayOf(0xFF1A1714.toInt(), 0xFF2B2621.toInt())
        TextStyle.BRAND -> runCatching { Color.parseColor(brand) }.getOrDefault(0xFFD9B777.toInt()).let { intArrayOf(it, it) }
    }

    fun text(ctx: Context, layer: TextLayer, w: Int, h: Int, brand: String): TextImage {
        // Reem Kufi's own space is so narrow that neighbouring Arabic words read as one.
        val t = if (layer.font == FontKey.REEM_KUFI) layer.copy(text = layer.text.replace(" ", "  ")) else layer
        val px = t.size * min(w, h) * 1.12f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face(ctx, t.font, t.text); textSize = px }
        val maxW = (w * .88f).toInt()
        val want = t.text.split('\n').maxOf { Layout.getDesiredWidth(it, paint) }
        val width = min(maxW, ceil(want + px * .1f).toInt()).coerceAtLeast(8)
        val lay = StaticLayout.Builder.obtain(t.text, 0, t.text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.06f).setIncludePad(true).setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED).build()
        val pad = ceil(px * .42f).toInt()
        val bmp = Bitmap.createBitmap(lay.width + 2 * pad, lay.height + 2 * pad, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.translate(pad.toFloat(), pad.toFloat())
        if (t.shadow && t.style != TextStyle.BLACK) {
            paint.color = 0x99000000.toInt(); paint.setShadowLayer(px * .16f, 0f, px * .045f, 0xB0000000.toInt())
            lay.draw(c); paint.clearShadowLayer()
        }
        if (t.outline) {
            paint.style = Paint.Style.STROKE; paint.strokeWidth = px * .05f; paint.strokeJoin = Paint.Join.ROUND
            paint.color = if (t.style == TextStyle.BLACK) Color.WHITE else 0xFF2A1D08.toInt()
            lay.draw(c); paint.style = Paint.Style.FILL
        }
        paint.color = Color.WHITE
        val lineH = (lay.height.toFloat() / lay.lineCount).coerceAtLeast(1f)
        paint.shader = LinearGradient(0f, lineH * .14f, 0f, lineH * 1.14f, colors(t.style, brand), null, Shader.TileMode.REPEAT)
        lay.draw(c)
        val words = Regex("\\S+").findAll(t.text).map { m ->
            val p = Path(); val r = RectF()
            lay.getSelectionPath(m.range.first, m.range.last + 1, p); p.computeBounds(r, true)
            RectF((r.left + pad - px * .06f) / bmp.width, (r.top + pad - px * .12f) / bmp.height, (r.right + pad + px * .06f) / bmp.width, (r.bottom + pad + px * .16f) / bmp.height)
        }.toList()
        return TextImage(bmp, words, lay.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT)
    }

    fun logo(path: String, maxSide: Int): Bitmap? {
        val f = File(path)
        if (!f.exists()) return null
        if (path.endsWith(".svg", true)) return runCatching {
            val svg = f.inputStream().use { SVG.getFromInputStream(it) }
            val box = svg.documentViewBox
            val w = if (svg.documentWidth > 0) svg.documentWidth else box?.width() ?: 512f
            val h = if (svg.documentHeight > 0) svg.documentHeight else box?.height() ?: 512f
            val k = maxSide / max(w, h)
            if (box == null) svg.setDocumentViewBox(0f, 0f, w, h)
            svg.setDocumentWidth("100%"); svg.setDocumentHeight("100%")
            Bitmap.createBitmap(max(1, (w * k).toInt()), max(1, (h * k).toInt()), Bitmap.Config.ARGB_8888).also { svg.renderToCanvas(Canvas(it)) }
        }.getOrNull()
        return runCatching {
            android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(f)) { d, i, _ ->
                d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                val k = maxSide.toFloat() / max(i.size.width, i.size.height)
                if (k < 1) d.setTargetSize(max(1, (i.size.width * k).toInt()), max(1, (i.size.height * k).toInt()))
            }
        }.getOrNull()
    }
}
