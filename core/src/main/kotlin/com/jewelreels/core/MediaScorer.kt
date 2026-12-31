package com.jewelreels.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class MetalTone { YELLOW_GOLD, ROSE_GOLD, WHITE, UNKNOWN }

data class ImageReport(
    val sharpness: Float, val exposure: Float, val clipped: Float, val focus: Pt, val spread: Float,
    val highlights: List<Pt>, val tone: MetalTone, val hash: Long, val score: Float,
)

/** Measures a small ARGB picture. It scores and locates; it does not claim to recognise the type of piece. */
object MediaScorer {
    fun analyze(px: IntArray, w: Int, h: Int): ImageReport {
        val l = FloatArray(w * h) { i -> val c = px[i]; (.299f * (c shr 16 and 255) + .587f * (c shr 8 and 255) + .114f * (c and 255)) / 255f }
        var lap = 0.0; var clip = 0; var sum = 0.0
        val sal = FloatArray(w * h)
        val mean = blur(l, w, h, max(2, w / 12))
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val v = 4 * l[i] - l[i - 1] - l[i + 1] - l[i - w] - l[i + w]
            lap += v * v; sum += l[i]
            if (l[i] > .985f) clip++
            val c = px[i]
            val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            val sat = (max(r, max(g, b)) - min(r, min(g, b))) / 255f
            val grad = abs(l[i + 1] - l[i - 1]) + abs(l[i + w] - l[i - w])
            val dx = (x - w / 2f) / w; val dy = (y - h / 2f) / h
            sal[i] = (grad * 1.4f + abs(l[i] - mean[i]) + .35f * sat) * exp(-(dx * dx + dy * dy) * 3.2f)
        }
        val n = ((w - 2) * (h - 2)).toDouble()
        val soft = blur(sal, w, h, max(2, w / 16))
        val peak = soft.max().coerceAtLeast(1e-6f)
        var sx = 0.0; var sy = 0.0; var sw = 0.0
        for (y in 0 until h) for (x in 0 until w) {
            val s = soft[y * w + x]
            if (s > peak * .45f) { val q = (s - peak * .45f).toDouble(); sx += x * q; sy += y * q; sw += q }
        }
        val fx = if (sw > 0) (sx / sw / w).toFloat() else .5f; val fy = if (sw > 0) (sy / sw / h).toFloat() else .5f
        var sp = 0.0
        for (y in 0 until h) for (x in 0 until w) {
            val s = soft[y * w + x]
            if (s > peak * .45f) sp += (s - peak * .45f) * hypot(x.toFloat() / w - fx, y.toFloat() / h - fy)
        }
        val spread = if (sw > 0) (sp / sw).toFloat() else .25f
        val sharp = min(1f, (sqrt(lap / n) * 9).toFloat())
        val exposure = (sum / n).toFloat(); val clipped = (clip / n).toFloat()
        val score = (.55f * sharp + .25f * (1 - min(1f, abs(exposure - .45f) * 1.6f)) + .2f * (1 - min(1f, clipped * 5))).coerceIn(0f, 1f)
        return ImageReport(sharp, exposure, clipped, Pt(fx, fy), spread, highlights(l, mean, w, h, Pt(fx, fy)), tone(px, soft, peak), dHash(l, w, h), score)
    }

    /** Small spots much brighter than their surroundings: facets and metal reflections, near the piece. */
    private fun highlights(l: FloatArray, mean: FloatArray, w: Int, h: Int, f: Pt): List<Pt> {
        val c = ArrayList<Pair<Float, Pt>>()
        for (y in 2 until h - 2) for (x in 2 until w - 2) {
            val i = y * w + x; val v = l[i]
            if (v < .62f || v - mean[i] < .18f) continue
            if (v < l[i - 1] || v < l[i + 1] || v < l[i - w] || v < l[i + w]) continue
            val d = hypot(x.toFloat() / w - f.x, y.toFloat() / h - f.y)
            c += (v - mean[i]) * exp(-d * d * 6) to Pt((x + .5f) / w, (y + .5f) / h)
        }
        val out = ArrayList<Pt>()
        for ((_, p) in c.sortedByDescending { it.first }) {
            if (out.all { hypot(it.x - p.x, it.y - p.y) > .07f }) out += p
            if (out.size == 8) break
        }
        return out
    }

    private fun tone(px: IntArray, sal: FloatArray, peak: Float): MetalTone {
        var y = 0; var ro = 0; var wh = 0; var n = 0
        for (i in px.indices) {
            if (sal[i] < peak * .4f) continue
            val c = px[i]; val r = (c shr 16 and 255) / 255f; val g = (c shr 8 and 255) / 255f; val b = (c and 255) / 255f
            val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
            if (mx < .3f) continue
            n++
            val s = (mx - mn) / mx
            if (s < .16f) { wh++; continue }
            if (r != mx) continue
            val hue = 60 * (g - b) / (mx - mn)
            if (hue in 28f..62f) y++ else if (hue in 2f..28f) ro++
        }
        if (n < 20) return MetalTone.UNKNOWN
        return when {
            y > n * .3f && y >= ro -> MetalTone.YELLOW_GOLD
            ro > n * .3f -> MetalTone.ROSE_GOLD
            wh > n * .5f -> MetalTone.WHITE
            else -> MetalTone.UNKNOWN
        }
    }

    private fun dHash(l: FloatArray, w: Int, h: Int): Long {
        fun cell(cx: Int, cy: Int): Float {
            var s = 0f; var n = 0
            for (y in cy * h / 8 until max(cy * h / 8 + 1, (cy + 1) * h / 8)) for (x in cx * w / 9 until max(cx * w / 9 + 1, (cx + 1) * w / 9)) { s += l[y * w + x]; n++ }
            return s / n
        }
        var r = 0L
        for (y in 0 until 8) for (x in 0 until 8) r = (r shl 1) or if (cell(x, y) < cell(x + 1, y)) 1L else 0L
        return r
    }

    fun isDuplicate(a: Long, b: Long) = a != 0L && b != 0L && java.lang.Long.bitCount(a xor b) <= 5

    private fun blur(s: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val t = FloatArray(s.size); val o = FloatArray(s.size); val k = 2 * r + 1
        for (y in 0 until h) {
            var a = 0f
            for (x in -r..r) a += s[y * w + x.coerceIn(0, w - 1)]
            for (x in 0 until w) { t[y * w + x] = a / k; a += s[y * w + min(w - 1, x + r + 1)] - s[y * w + max(0, x - r)] }
        }
        for (x in 0 until w) {
            var a = 0f
            for (y in -r..r) a += t[y.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) { o[y * w + x] = a / k; a += t[min(h - 1, y + r + 1) * w + x] - t[max(0, y - r) * w + x] }
        }
        return o
    }
}
