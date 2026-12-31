package com.jewelreels.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

fun Easing.at(tIn: Float): Float {
    val t = tIn.coerceIn(0f, 1f)
    return when (this) {
        Easing.LINEAR -> t
        Easing.EASE -> t * t * (3 - 2 * t)
        Easing.EASE_IN -> t * t * t
        Easing.EASE_OUT -> 1 - (1 - t).pow(3)
        Easing.EXPO -> if (t >= 1f) 1f else 1 - 2f.pow(-10 * t)
        // Mostly linear with soft ends: slow product moves must never visibly stop.
        Easing.SMOOTH -> .65f * t + .35f * (t * t * (3 - 2 * t))
    }
}

/** What the camera sees: [cx],[cy] is the media point in the middle of the frame. */
data class Cam(
    val zoom: Float = 1f, val cx: Float = .5f, val cy: Float = .5f, val rot: Float = 0f,
    val blur: Float = 0f, val depthX: Float = 0f, val depthY: Float = 0f, val dark: Float = 0f, val sweep: Float = -1f,
)

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

object Camera {
    /** [p] is raw 0..1 progress through the scene, [time] seconds since scene start. */
    fun evaluate(m: Motion, p: Float, time: Float, focus: Pt, points: List<Pt>): Cam {
        val t = m.easing.at(if (m.reverse) 1 - p else p)
        val k = m.intensity
        val f = focus
        fun toward(a: Float, amt: Float) = mix(.5f, a, amt)
        return when (m.type) {
            MotionType.STATIC -> Cam(1.02f, toward(f.x, .4f), toward(f.y, .4f))
            MotionType.ZOOM_IN -> Cam(1.02f + .16f * k * t, toward(f.x, .5f), toward(f.y, .5f))
            MotionType.ZOOM_OUT -> Cam(1.18f + .06f * k - .2f * k * t, toward(f.x, .5f), toward(f.y, .5f))
            MotionType.PUSH_IN -> Cam(1.03f + .42f * k * t, mix(toward(f.x, .4f), f.x, t), mix(toward(f.y, .4f), f.y, t), .6f * k * t)
            MotionType.PULL_BACK -> Cam(1.55f + .1f * k - .6f * k * t, mix(f.x, toward(f.x, .3f), t), mix(f.y, toward(f.y, .3f), t))
            MotionType.DOLLY_ZOOM -> Cam(1.42f - .3f * k * t, f.x, f.y, depthY = 0f, depthX = 0f, blur = 0f).copy(depthY = .55f * k * (t - .5f))
            MotionType.PAN_LEFT -> Cam(1.28f, f.x + .17f * k * (.5f - t), f.y)
            MotionType.PAN_RIGHT -> Cam(1.28f, f.x + .17f * k * (t - .5f), f.y)
            MotionType.TILT_UP -> Cam(1.28f, f.x, f.y + .17f * k * (.5f - t))
            MotionType.TILT_DOWN -> Cam(1.28f, f.x, f.y + .17f * k * (t - .5f))
            MotionType.ORBIT -> { // Parallax arc on a still; it never claims to show an unseen side.
                val a = (t - .5f) * k
                Cam(1.2f + .05f * cos(a * PI.toFloat()), f.x + .05f * a, f.y, -3.2f * a, depthX = 1.1f * a)
            }
            MotionType.CIRCULAR -> {
                val a = 2 * PI.toFloat() * t
                Cam(1.24f, f.x + .035f * k * cos(a), f.y + .025f * k * sin(a), depthX = .35f * k * cos(a), depthY = .3f * k * sin(a))
            }
            MotionType.MACRO -> Cam(mix(1.7f, 2.35f, t * min(k, 1.4f)), mix(toward(f.x, .8f), f.x, t), mix(toward(f.y, .8f), f.y, t), 1.2f * k * (t - .5f))
            MotionType.ROTATE -> Cam(1.3f + .06f * t, f.x, f.y, 9f * k * (t - .5f))
            MotionType.PARALLAX -> Cam(1.16f + .05f * t, f.x + .02f * k * (t - .5f), f.y, depthX = .9f * k * (t - .5f), depthY = .15f * k * (t - .5f))
            MotionType.DEPTH -> Cam(1.08f + .16f * k * t, f.x, f.y, depthY = .6f * k * (t - .5f), depthX = .3f * k * sin(t * PI.toFloat()))
            MotionType.FLOAT -> Cam(1.14f + .03f * k * t, f.x + .012f * k * sin(time * 1.1f), f.y + .016f * k * sin(time * .8f + 1f), .7f * k * sin(time * .7f))
            MotionType.FOCUS_PULL -> Cam(1.1f + .12f * k * t, toward(f.x, .8f), toward(f.y, .8f), blur = k * (1 - Easing.EASE.at(p * 2.2f)))
            MotionType.RACK_FOCUS -> Cam(1.22f, toward(f.x, .8f), toward(f.y, .8f), blur = k * .9f * abs(cos(p * PI.toFloat())).pow(3f))
            MotionType.WHIP_PAN -> {
                val s = 1 - Easing.EXPO.at(p * 2.4f)
                Cam(1.35f + .05f * t, f.x - .4f * k * s, f.y, blur = .8f * s)
            }
            MotionType.SPEED_RAMP -> {
                val r = if (p < .28f) .55f * Easing.EASE_IN.at(p / .28f) else .55f + .45f * (p - .28f) / .72f
                Cam(1.02f + .6f * k * r, mix(.5f, f.x, r), mix(.5f, f.y, r), 1.5f * k * r)
            }
            MotionType.DETAIL_ZOOM, MotionType.TRACK -> {
                val path = (points.take(if (m.type == MotionType.TRACK) 4 else 2) + f).ifEmpty { listOf(f, f) }.let { if (it.size == 1) it + it else it }
                val s = Easing.EASE.at(t) * (path.size - 1)
                val i = min(s.toInt(), path.size - 2)
                val u = Easing.EASE.at(s - i)
                Cam(mix(1.55f, 1.55f + .55f * k, if (m.type == MotionType.TRACK) .35f else t), mix(path[i].x, path[i + 1].x, u), mix(path[i].y, path[i + 1].y, u))
            }
            MotionType.REVEAL -> Cam(1.26f - .16f * k * t, toward(f.x, .8f), toward(f.y, .8f), dark = 1 - Easing.EASE.at(p * 1.7f))
            MotionType.SLIDE -> Cam(1.18f, f.x + .09f * k * (1 - Easing.EASE_OUT.at(p)), f.y, depthX = .4f * (t - .5f))
            MotionType.LIGHT_REVEAL -> Cam(1.12f + .08f * k * t, toward(f.x, .8f), toward(f.y, .8f), dark = .9f * (1 - Easing.EASE.at(p * 1.5f)), sweep = p)
            MotionType.LOOP -> Cam(1.12f + .14f * k * (.5f - .5f * cos(2 * PI.toFloat() * p)), f.x, f.y, depthX = .3f * k * sin(2 * PI.toFloat() * p))
            MotionType.DYNAMIC -> {
                val hit = exp(-p * 9f)
                Cam(1.08f + .22f * k * t + .16f * k * hit, mix(toward(f.x, .5f), f.x, t), f.y, 2.2f * k * hit * sin(p * 40f))
            }
            MotionType.CUSTOM -> custom(m, p)
        }
    }

    private fun custom(m: Motion, p: Float): Cam {
        val keys = m.keys.sortedBy { it.t }
        if (keys.isEmpty()) return Cam(1.02f)
        val next = keys.indexOfFirst { it.t >= p }
        if (next == 0) return keys[0].let { Cam(it.zoom, it.x, it.y, it.rot) }
        if (next < 0) return keys.last().let { Cam(it.zoom, it.x, it.y, it.rot) }
        val a = keys[next - 1]; val b = keys[next]
        val u = m.easing.at((p - a.t) / max(1e-4f, b.t - a.t))
        return Cam(mix(a.zoom, b.zoom, u), mix(a.x, b.x, u), mix(a.y, b.y, u), mix(a.rot, b.rot, u))
    }

    /** Media size in frame-height units when it covers a frame of [frameAspect]. */
    fun coverSize(frameAspect: Float, mediaAspect: Float): Pair<Float, Float> {
        val h = max(1f, frameAspect / mediaAspect)
        return mediaAspect * h to h
    }

    /** Keeps the frame inside the picture so an edge can never show, whatever the move. */
    fun clampCover(c: Cam, frameAspect: Float, mediaAspect: Float): Cam {
        val (w, h) = coverSize(frameAspect, mediaAspect)
        val r = Math.toRadians(c.rot.toDouble())
        val cs = abs(cos(r)).toFloat(); val sn = abs(sin(r)).toFloat()
        val hx = (frameAspect * cs + sn) / 2 + .012f; val hy = (cs + frameAspect * sn) / 2 + .012f
        val zoom = max(c.zoom, max(2 * hx / w, 2 * hy / h))
        val ex = hx / (w * zoom); val ey = hy / (h * zoom)
        return c.copy(zoom = zoom, cx = if (ex >= .5f) .5f else c.cx.coerceIn(ex, 1 - ex), cy = if (ey >= .5f) .5f else c.cy.coerceIn(ey, 1 - ey))
    }
}

/** The scenes on screen at a moment: [b]/[mix] are set only while a transition runs. */
data class Active(val a: Int, val b: Int = -1, val mix: Float = 0f, val type: TransitionType = TransitionType.CUT)

object Timeline {
    /** A transition straddles its cut, so cuts (and beats) never move when its length changes. */
    fun activeAt(p: Project, ms: Float): Active {
        if (p.scenes.isEmpty()) return Active(-1)
        var start = 0
        val i = p.scenes.indexOfFirst { s -> (ms < start + s.durationMs).also { if (!it) start += s.durationMs } }
            .let { if (it < 0) { start = p.durationMs - p.scenes.last().durationMs; p.scenes.lastIndex } else it }
        val end = start + p.scenes[i].durationMs
        if (i > 0) {
            val half = halfOf(p, i)
            if (half > 0 && ms < start + half) return Active(i - 1, i, .5f + (ms - start) / (2 * half), p.scenes[i].transition.type)
        }
        if (i < p.scenes.lastIndex) {
            val half = halfOf(p, i + 1)
            if (half > 0 && ms >= end - half) return Active(i, i + 1, .5f - (end - ms) / (2 * half), p.scenes[i + 1].transition.type)
        }
        return Active(i)
    }

    /** Half the transition into scene [i], limited so that neighbours never overlap each other. */
    fun halfOf(p: Project, i: Int): Float {
        if (i !in 1..p.scenes.lastIndex || p.scenes[i].transition.type == TransitionType.CUT) return 0f
        return min(p.scenes[i].transition.ms / 2f, min(p.scenes[i].durationMs, p.scenes[i - 1].durationMs) * .45f)
    }

    /** Progress runs across the visible span including both transitions, so motion never freezes. */
    fun progress(p: Project, i: Int, ms: Float): Float {
        val s = p.startOf(i)
        val from = s - halfOf(p, i)
        val to = s + p.scenes[i].durationMs + halfOf(p, i + 1)
        return ((ms - from) / max(1f, to - from)).coerceIn(0f, 1f)
    }

    /** Position in the source clip. */
    fun sourceMs(p: Project, i: Int, ms: Float): Long {
        val s = p.scenes[i]
        val from = p.startOf(i) - halfOf(p, i)
        return (s.trimStartMs + max(0f, ms - from) * s.speed).toLong()
    }

    fun withDuration(p: Project, targetMs: Int): Project {
        val old = p.durationMs
        if (old <= 0 || targetMs == old) return p
        val k = targetMs.toFloat() / old
        val scenes = p.scenes.map { it.copy(durationMs = max(300, (it.durationMs * k).toInt())) }.toMutableList()
        val last = scenes.lastIndex
        scenes[last] = scenes[last].copy(durationMs = max(300, scenes[last].durationMs + targetMs - scenes.sumOf { it.durationMs }))
        fun f(v: Int) = (v * k).toInt()
        return p.copy(
            scenes = scenes, texts = p.texts.map { it.copy(startMs = f(it.startMs), endMs = f(it.endMs)) },
            logo = p.logo?.let { it.copy(startMs = f(it.startMs), endMs = f(it.endMs)) },
            watermark = p.watermark?.copy(endMs = targetMs),
        )
    }

    /** Text and logo that belonged to the end card stay on it after any edit of the scenes before it. */
    fun replaceScenes(p: Project, scenes: List<Scene>): Project {
        if (scenes.isEmpty()) return p
        val oldEnd = p.scenes.indexOfFirst { it.isEnd }.takeIf { it >= 0 }?.let { p.startOf(it) } ?: p.durationMs
        val q = p.copy(scenes = scenes)
        val newEnd = scenes.indexOfFirst { it.isEnd }.takeIf { it >= 0 }?.let { q.startOf(it) } ?: q.durationMs
        val d = newEnd - oldEnd; val total = q.durationMs
        fun move(s: Int, e: Int): Pair<Int, Int> {
            val (a, b) = if (s >= oldEnd - 400) s + d to e + d else s to e
            val a2 = a.coerceIn(0, max(0, total - 500))
            return a2 to b.coerceIn(a2 + 300, max(a2 + 300, total))
        }
        return q.copy(
            texts = p.texts.map { t -> move(t.startMs, t.endMs).let { t.copy(startMs = it.first, endMs = it.second) } },
            logo = p.logo?.let { l -> move(l.startMs, l.endMs).let { l.copy(startMs = it.first, endMs = it.second) } },
            watermark = p.watermark?.copy(endMs = total),
        )
    }

    /** 1 on a beat, falling to 0 within a third of a second; scaled by the track's pulse setting. */
    fun pulseAt(p: Project, ms: Float): Float {
        val m = p.music ?: return 0f
        if (m.pulse <= 0f || m.beats.isEmpty()) return 0f
        val i = m.beats.binarySearch(ms.toInt()).let { if (it >= 0) it else -it - 2 }
        if (i < 0) return 0f
        return m.pulse * exp(-(ms - m.beats[i]).coerceAtLeast(0f) / 110f)
    }

    /** Stores the sync points and moves every cut to the nearest one. */
    fun syncTo(p: Project, beats: List<Int>, bpm: Float, manual: Boolean = false): Project {
        val inside = beats.filter { it in 0..p.durationMs }.distinct().sorted()
        return snapToBeats(p, inside).let { q -> q.copy(music = q.music?.copy(beats = inside, bpm = bpm, manual = manual)) }
    }

    fun snapToBeats(p: Project, beats: List<Int>, minScene: Int = 450): Project {
        if (beats.isEmpty() || p.scenes.size < 2) return p
        val total = p.durationMs
        val cuts = ArrayList<Int>()
        var prev = 0
        for (i in 1..p.scenes.lastIndex) {
            val want = p.startOf(i)
            val room = total - minScene * (p.scenes.size - i)
            val c = beats.filter { it in (prev + minScene)..room }.minByOrNull { abs(it - want) }?.takeIf { abs(it - want) < 700 }
                ?: want.coerceIn(prev + 1, max(prev + 1, room))
            cuts += c; prev = c
        }
        val b = listOf(0) + cuts + total
        return replaceScenes(p, p.scenes.mapIndexed { i, s -> s.copy(durationMs = b[i + 1] - b[i]) })
    }
}
