package com.jewelreels.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

data class BeatInfo(val bpm: Float, val confidence: Float, val beatsMs: List<Int>)

/** Tempo from the autocorrelation of an onset envelope. No model, no network. */
object BeatDetector {
    fun analyze(mono: FloatArray, rate: Int): BeatInfo {
        val hop = rate / 100 // 10 ms
        val n = mono.size / hop
        if (n < 300) return BeatInfo(0f, 0f, emptyList())
        val low = FloatArray(n); val high = FloatArray(n)
        var lp = 0f
        val a = exp(-2.0 * Math.PI * 160 / rate).toFloat()
        for (i in 0 until n) {
            var el = 0f; var eh = 0f
            for (j in i * hop until (i + 1) * hop) {
                val x = mono[j]; lp = a * lp + (1 - a) * x
                el += lp * lp; eh += (x - lp) * (x - lp)
            }
            low[i] = ln(1e-5f + el / hop); high[i] = ln(1e-5f + eh / hop)
        }
        val onset = FloatArray(n) { if (it < 2) 0f else max(0f, low[it] - low[it - 2]) * 1.5f + max(0f, high[it] - high[it - 2]) }
        val mean = onset.average().toFloat()
        for (i in 0 until n) onset[i] = max(0f, onset[i] - mean)
        val energy = onset.fold(0f) { s, v -> s + v * v }
        if (energy < 1e-3f) return BeatInfo(0f, 0f, emptyList())
        fun ac(lag: Int): Float { var s = 0f; for (i in lag until n) s += onset[i] * onset[i - lag]; return s / energy }
        var best = 0; var bestV = 0f
        for (lag in 30..100) { // 60..200 BPM
            val pref = exp(-.5f * (ln(lag / 52f) / .55f).let { it * it })
            val v = (ac(lag) + .5f * ac(lag * 2)) * pref
            if (v > bestV) { bestV = v; best = lag }
        }
        // Refine the period on a long multiple, where one frame of error is spread over many beats.
        val mult = (n / 2 / best).coerceIn(1, 8)
        val fine = ((best * mult - mult / 2 - 1)..(best * mult + mult / 2 + 1)).maxByOrNull { ac(it) } ?: (best * mult)
        val period = fine.toFloat() / mult
        var phase = 0f; var pv = -1f
        var ph = 0f
        while (ph < period) {
            var s = 0f; var t = ph
            while (t < n - 1) { s += onset[t.toInt()] + .5f * onset[minOf(n - 1, t.toInt() + 1)]; t += period }
            if (s > pv) { pv = s; phase = ph }
            ph += 1f
        }
        val beats = ArrayList<Int>()
        var t = phase
        while (t < n) { beats += (t * 10).toInt(); t += period }
        return BeatInfo(6000f / period, ac(best).coerceIn(0f, 1f), beats)
    }
}
