package com.nexus.studio.rendering

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import com.nexus.studio.timeline.BlendMode
import com.nexus.studio.timeline.LayerPlacement
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * [Compositor] sobre OpenGL ES 2.0. Todo el trabajo gráfico ocurre en un hilo
 * propio; cada entrada es un [SurfaceTexture] ligado a una textura externa, así
 * que el video pasa del decodificador a la pantalla sin copiarse en memoria.
 */
class GlCompositor : Compositor {

    private class Input(val texture: Int, val surfaceTexture: SurfaceTexture, val surface: Surface) {
        val matrix = FloatArray(16)
        var hasFrame = false
    }

    private val thread = HandlerThread("nexus-gl").apply { start() }
    private val handler = Handler(thread.looper)
    private val nextId = AtomicInteger(1)

    // Todo lo siguiente solo se toca desde el hilo gráfico.
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var idleSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var window: EGLSurface = EGL14.EGL_NO_SURFACE
    private var program = 0
    private val inputs = HashMap<Int, Input>()
    private var graph: FrameGraph? = null
    private var drawPosted = false
    private val vertices: FloatBuffer = floatBuffer()
    private val texCoords: FloatBuffer = floatBuffer()

    @Volatile private var released = false

    init {
        runSync { setUpEgl() }
    }

    override fun createInput(): CompositorInput? {
        if (released) return null
        val id = nextId.getAndIncrement()
        var result: CompositorInput? = null
        runSync {
            if (context == EGL14.EGL_NO_CONTEXT) return@runSync
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            val target = GLES11Ext.GL_TEXTURE_EXTERNAL_OES
            GLES20.glBindTexture(target, ids[0])
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            val st = SurfaceTexture(ids[0])
            val input = Input(ids[0], st, Surface(st))
            st.setOnFrameAvailableListener({ onFrame(id) }, handler)
            inputs[id] = input
            result = CompositorInput(id, input.surface)
        }
        return result
    }

    override fun releaseInput(id: Int) = post {
        inputs.remove(id)?.let { dispose(it) }
        requestDraw()
    }

    override fun clearInput(id: Int) = post {
        inputs[id]?.hasFrame = false
    }

    override fun setOutput(surface: Surface?) {
        if (released) return
        // Síncrono: cuando Android destruye la superficie ya no se puede tocar.
        runSync {
            destroyWindow()
            if (surface != null && surface.isValid && context != EGL14.EGL_NO_CONTEXT) {
                window = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
                    ?: EGL14.EGL_NO_SURFACE
                if (window == EGL14.EGL_NO_SURFACE) Log.w(TAG, "No se pudo crear la superficie: ${EGL14.eglGetError()}")
            }
            requestDraw()
        }
    }

    override fun submit(graph: FrameGraph) = post {
        this.graph = graph
        requestDraw()
    }

    override fun redraw() = post { requestDraw() }

    override fun release() {
        if (released) return
        runSync {
            destroyWindow()
            inputs.values.forEach { dispose(it) }
            inputs.clear()
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (idleSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, idleSurface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglReleaseThread()
            }
            context = EGL14.EGL_NO_CONTEXT
        }
        released = true
        thread.quitSafely()
    }

    // --- hilo gráfico --------------------------------------------------------------------------------

    private fun post(block: () -> Unit) {
        if (!released) handler.post { block() }
    }

    private fun runSync(block: () -> Unit) {
        val latch = CountDownLatch(1)
        val posted = handler.post {
            try {
                block()
            } catch (e: RuntimeException) {
                Log.e(TAG, "Fallo gráfico", e)
            } finally {
                latch.countDown()
            }
        }
        if (posted) latch.await(SYNC_TIMEOUT_MS, TimeUnit.MILLISECONDS)
    }

    private fun setUpEgl() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return
        val attributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) || count[0] == 0) return
        config = configs[0]
        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
        )
        idleSurface = EGL14.eglCreatePbufferSurface(
            display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
        )
        EGL14.eglMakeCurrent(display, idleSurface, idleSurface, context)
        program = createProgram()
    }

    private fun destroyWindow() {
        if (window == EGL14.EGL_NO_SURFACE) return
        EGL14.eglMakeCurrent(display, idleSurface, idleSurface, context)
        EGL14.eglDestroySurface(display, window)
        window = EGL14.EGL_NO_SURFACE
    }

    private fun dispose(input: Input) {
        input.surfaceTexture.setOnFrameAvailableListener(null)
        input.surface.release()
        input.surfaceTexture.release()
        GLES20.glDeleteTextures(1, intArrayOf(input.texture), 0)
    }

    private fun onFrame(id: Int) {
        val input = inputs[id] ?: return
        try {
            input.surfaceTexture.updateTexImage()
            input.surfaceTexture.getTransformMatrix(input.matrix)
            input.hasFrame = true
        } catch (e: RuntimeException) {
            Log.w(TAG, "No se pudo leer el fotograma", e)
            return
        }
        requestDraw()
    }

    /** Varios cambios seguidos (varias capas a la vez) producen un solo dibujo. */
    private fun requestDraw() {
        if (drawPosted) return
        drawPosted = true
        handler.post {
            drawPosted = false
            draw()
        }
    }

    private fun draw() {
        val g = graph ?: return
        if (window == EGL14.EGL_NO_SURFACE || g.canvasWidth <= 0 || g.canvasHeight <= 0) return
        if (!EGL14.eglMakeCurrent(display, window, window, context)) return

        val size = IntArray(1)
        EGL14.eglQuerySurface(display, window, EGL14.EGL_WIDTH, size, 0)
        val surfaceWidth = size[0]
        EGL14.eglQuerySurface(display, window, EGL14.EGL_HEIGHT, size, 0)
        val surfaceHeight = size[0]

        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        // El lienzo se centra en la superficie conservando su proporción.
        val fit = min(surfaceWidth.toFloat() / g.canvasWidth, surfaceHeight.toFloat() / g.canvasHeight)
        val width = (g.canvasWidth * fit).roundToInt()
        val height = (g.canvasHeight * fit).roundToInt()
        val left = (surfaceWidth - width) / 2
        val bottom = (surfaceHeight - height) / 2
        GLES20.glViewport(left, bottom, width, height)
        GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
        GLES20.glScissor(left, bottom, width, height)
        val c = g.backgroundColor
        GLES20.glClearColor((c shr 16 and 0xFF) / 255f, (c shr 8 and 0xFF) / 255f, (c and 0xFF) / 255f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(program)
        val aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        val aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
        val uMatrix = GLES20.glGetUniformLocation(program, "uTexMatrix")
        val uOpacity = GLES20.glGetUniformLocation(program, "uOpacity")
        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glEnableVertexAttribArray(aTexCoord)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glEnable(GLES20.GL_BLEND)

        for (layer in g.layers) {
            val input = inputs[layer.inputId] ?: continue
            if (!input.hasFrame) continue
            val t = layer.transform.sanitized()
            val corners = LayerPlacement.of(
                g.canvasWidth.toFloat(), g.canvasHeight.toFloat(), layer.sourceWidth, layer.sourceHeight, t,
            ).corners()

            vertices.clear()
            for (i in 0 until 4) {
                vertices.put(corners[i * 2] / g.canvasWidth * 2f - 1f)
                vertices.put(1f - corners[i * 2 + 1] / g.canvasHeight * 2f)
            }
            vertices.position(0)

            var u0 = t.crop.left
            var u1 = 1f - t.crop.right
            // En texturas de OpenGL la v crece hacia arriba.
            var vTop = 1f - t.crop.top
            var vBottom = t.crop.bottom
            if (t.flipHorizontal) u0 = u1.also { u1 = u0 }
            if (t.flipVertical) vTop = vBottom.also { vBottom = vTop }
            texCoords.clear()
            texCoords.put(floatArrayOf(u0, vTop, u1, vTop, u0, vBottom, u1, vBottom))
            texCoords.position(0)

            // El sombreador entrega color premultiplicado por la opacidad.
            when (t.blend) {
                BlendMode.NORMAL -> GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                BlendMode.MULTIPLY -> GLES20.glBlendFunc(GLES20.GL_DST_COLOR, GLES20.GL_ONE_MINUS_SRC_ALPHA)
                BlendMode.SCREEN -> GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_COLOR)
                BlendMode.ADD -> GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE)
            }
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, input.texture)
            GLES20.glUniformMatrix4fv(uMatrix, 1, false, input.matrix, 0)
            GLES20.glUniform1f(uOpacity, t.opacity)
            GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, vertices)
            GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texCoords)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        GLES20.glDisable(GLES20.GL_BLEND)
        EGL14.eglSwapBuffers(display, window)
    }

    private fun createProgram(): Int {
        fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) Log.e(TAG, "Sombreador: ${GLES20.glGetShaderInfoLog(shader)}")
            return shader
        }
        val vertex = compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragment = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        val result = GLES20.glCreateProgram()
        GLES20.glAttachShader(result, vertex)
        GLES20.glAttachShader(result, fragment)
        GLES20.glLinkProgram(result)
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        return result
    }

    private fun floatBuffer(): FloatBuffer =
        ByteBuffer.allocateDirect(8 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private companion object {
        const val TAG = "GlCompositor"
        const val SYNC_TIMEOUT_MS = 1_000L

        const val VERTEX_SHADER = """
            attribute vec2 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTexMatrix;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
            }
        """

        const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES uTexture;
            uniform float uOpacity;
            void main() {
                vec4 color = texture2D(uTexture, vTexCoord);
                gl_FragColor = vec4(color.rgb * uOpacity, uOpacity);
            }
        """
    }
}
