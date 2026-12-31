package com.jewelreels.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Egl {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: EGLContext
    private var surface: EGLSurface = EGL14.EGL_NO_SURFACE

    init {
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1)) { "eglInitialize" }
        val attr = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            0x3142 /* EGL_RECORDABLE_ANDROID */, 1, EGL14.EGL_NONE,
        )
        val c = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        check(EGL14.eglChooseConfig(display, attr, 0, c, 0, 1, n, 0) && n[0] > 0) { "no GLES3 config" }
        config = c[0]!!
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
    }

    fun window(s: Surface) = bind(EGL14.eglCreateWindowSurface(display, config, s, intArrayOf(EGL14.EGL_NONE), 0))
    fun offscreen() = bind(EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 16, EGL14.EGL_HEIGHT, 16, EGL14.EGL_NONE), 0))

    private fun bind(s: EGLSurface) {
        check(s != EGL14.EGL_NO_SURFACE) { "egl surface ${EGL14.eglGetError()}" }
        val old = surface
        surface = s
        check(EGL14.eglMakeCurrent(display, s, s, context)) { "eglMakeCurrent ${EGL14.eglGetError()}" }
        if (old != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, old)
    }

    fun time(ns: Long) { EGLExt.eglPresentationTimeANDROID(display, surface, ns) }
    fun swap() = EGL14.eglSwapBuffers(display, surface)

    fun release() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread()
    }
}

class Program(ctx: Context, vert: String, frag: String, common: Boolean = true) {
    private val id: Int
    private val loc = HashMap<String, Int>()
    private var unit = 0

    init {
        fun read(n: String) = ctx.assets.open("shaders/$n").bufferedReader().use { it.readText() }
        val v = compile(GL_VERTEX_SHADER, read(vert), vert)
        val f = compile(GL_FRAGMENT_SHADER, (if (common) read("common.glsl") else "") + read(frag), frag)
        id = glCreateProgram()
        glAttachShader(id, v); glAttachShader(id, f); glBindAttribLocation(id, 0, "aPos"); glLinkProgram(id)
        val ok = IntArray(1); glGetProgramiv(id, GL_LINK_STATUS, ok, 0)
        check(ok[0] == GL_TRUE) { "$frag link: ${glGetProgramInfoLog(id)}" }
        glDeleteShader(v); glDeleteShader(f)
    }

    private fun compile(type: Int, src: String, name: String): Int {
        val s = glCreateShader(type)
        glShaderSource(s, src); glCompileShader(s)
        val ok = IntArray(1); glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0)
        check(ok[0] == GL_TRUE) { "$name: ${glGetShaderInfoLog(s)}" }
        return s
    }

    fun use(): Program { glUseProgram(id); unit = 0; return this }
    private fun l(n: String) = loc.getOrPut(n) { glGetUniformLocation(id, n) }
    fun f(n: String, a: Float) = apply { glUniform1f(l(n), a) }
    fun f(n: String, a: Float, b: Float) = apply { glUniform2f(l(n), a, b) }
    fun f(n: String, a: Float, b: Float, c: Float) = apply { glUniform3f(l(n), a, b, c) }
    fun f(n: String, a: Float, b: Float, c: Float, d: Float) = apply { glUniform4f(l(n), a, b, c, d) }
    fun rgb(n: String, c: FloatArray) = f(n, c[0], c[1], c[2])
    fun i(n: String, a: Int) = apply { glUniform1i(l(n), a) }
    fun array(n: String, a: FloatArray) = apply { glUniform1fv(l("$n[0]"), a.size, a, 0) }
    fun points(n: String, a: FloatArray) = apply { glUniform2fv(l("$n[0]"), a.size / 2, a, 0) }
    fun matrix(n: String, m: FloatArray) = apply { glUniformMatrix4fv(l(n), 1, false, m, 0) }
    fun tex(n: String, t: Int, target: Int = GL_TEXTURE_2D) = apply {
        glActiveTexture(GL_TEXTURE0 + unit); glBindTexture(target, t); glUniform1i(l(n), unit++)
    }
}

class Tex(val id: Int, val w: Int, val h: Int) {
    val aspect get() = w.toFloat() / h
    fun release() = glDeleteTextures(1, intArrayOf(id), 0)
}

class Fbo(val w: Int, val h: Int, private val mips: Boolean) {
    val tex = GlUtil.texture(w, h, mips)
    private val id: Int
    init {
        val f = IntArray(1); glGenFramebuffers(1, f, 0); id = f[0]
        glBindFramebuffer(GL_FRAMEBUFFER, id)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex.id, 0)
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "framebuffer $w x $h" }
    }
    fun bind() { glBindFramebuffer(GL_FRAMEBUFFER, id); glViewport(0, 0, w, h) }
    fun done() { if (mips) { glBindTexture(GL_TEXTURE_2D, tex.id); glGenerateMipmap(GL_TEXTURE_2D) } }
    /** Rows come back top first because working buffers keep v = 0 at the top. */
    fun read(): Bitmap {
        bind()
        val b = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, b)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(b) }
    }
    fun release() { glDeleteFramebuffers(1, intArrayOf(id), 0); tex.release() }
}

object GlUtil {
    private fun params(mips: Boolean) {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, if (mips) GL_LINEAR_MIPMAP_LINEAR else GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
    }
    private fun gen(target: Int): Int { val t = IntArray(1); glGenTextures(1, t, 0); glActiveTexture(GL_TEXTURE0); glBindTexture(target, t[0]); return t[0] }

    fun texture(w: Int, h: Int, mips: Boolean): Tex {
        val id = gen(GL_TEXTURE_2D)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, null)
        params(mips); if (mips) glGenerateMipmap(GL_TEXTURE_2D)
        return Tex(id, w, h)
    }

    fun texture(b: Bitmap): Tex {
        val id = gen(GL_TEXTURE_2D)
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, b, 0)
        params(true); glGenerateMipmap(GL_TEXTURE_2D)
        val e = glGetError(); check(e == GL_NO_ERROR) { "upload ${b.width}x${b.height}: $e" }
        return Tex(id, b.width, b.height)
    }

    fun external(): Int = gen(GLES11Ext.GL_TEXTURE_EXTERNAL_OES).also {
        glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
    }

    private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)).apply { position(0) }
    fun draw() {
        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glEnableVertexAttribArray(0)
        synchronized(quad) { glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, quad.duplicate()); glDrawArrays(GL_TRIANGLE_STRIP, 0, 4) }
    }

    fun rgb(hex: String): FloatArray = runCatching { android.graphics.Color.parseColor(hex) }.getOrDefault(0).let {
        floatArrayOf((it shr 16 and 255) / 255f, (it shr 8 and 255) / 255f, (it and 255) / 255f)
    }
}
