package dev.aether.feature.wallpapers.render

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import dev.aether.feature.wallpapers.model.ScaleMode
import dev.aether.feature.wallpapers.model.WallpaperAdjustments
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight OpenGL ES 2.0 video renderer that sits between ExoPlayer and an output Surface
 * (WallpaperService SurfaceHolder or TextureView Surface) to apply real-time GPU color grading
 * (Brightness, Contrast, Saturation, Hue Shift) and Crop/Fit scaling with zero extra dependencies.
 */
class VideoGlSurfaceRenderer(
    private val outputSurface: Surface,
    initialWidth: Int,
    initialHeight: Int,
    initialScaleMode: ScaleMode,
    initialAdjustments: WallpaperAdjustments,
    private val onInputSurfaceReady: (Surface) -> Unit,
    private val onInitError: (Throwable) -> Unit = {},
    private val onFirstFrameRendered: () -> Unit = {}
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val handlerToken = Any()
    private val released = AtomicBoolean(false)

    private var glThread: HandlerThread? = null
    private var glHandler: Handler? = null

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var programId: Int = 0
    private var oesTextureId: Int = 0
    private var aPositionLoc: Int = -1
    private var aTexCoordLoc: Int = -1
    private var uTexMatrixLoc: Int = -1
    private var uScaleLoc: Int = -1
    private var uColorMatrixLoc: Int = -1
    private var uColorOffsetLoc: Int = -1
    private var uBlurRadiusLoc: Int = -1
    private var uTexelSizeLoc: Int = -1

    private var inputSurfaceTexture: SurfaceTexture? = null
    private var inputSurface: Surface? = null

    private val texMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val queryBuf = IntArray(1)

    @Volatile
    private var viewportW: Int = initialWidth.coerceAtLeast(1)

    @Volatile
    private var viewportH: Int = initialHeight.coerceAtLeast(1)

    @Volatile
    private var videoW: Int = 0

    @Volatile
    private var videoH: Int = 0

    @Volatile
    private var scaleMode: ScaleMode = initialScaleMode

    @Volatile
    private var colorUniforms: GlColorUniforms = WallpaperColorMath.toGlUniforms(initialAdjustments)

    @Volatile
    private var blurRadiusPx: Float = WallpaperBlurHelper.blurRadiusPx(initialAdjustments.blur)

    private var hasReceivedFrame: Boolean = false
    private var hasFiredFirstFrame: Boolean = false
    private var swapErrorLogged: Boolean = false
    private var glReady: Boolean = false

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(QUAD_VERTICES.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_VERTICES)
            position(0)
        }

    fun start() {
        if (released.get()) return
        val thread = HandlerThread("AetherVideoGl").also { it.start() }
        val handler = Handler(thread.looper)
        glThread = thread
        glHandler = handler
        handler.post { initGlOnThread(handler) }
    }

    fun updateViewport(width: Int, height: Int) {
        if (released.get()) return
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        glHandler?.post {
            if (glReady && hasReceivedFrame) {
                drawFrame(updateTexImage = false)
            }
        }
    }

    fun updateVideoSize(width: Int, height: Int) {
        if (released.get() || width <= 0 || height <= 0) return
        videoW = width
        videoH = height
        glHandler?.post {
            if (glReady && hasReceivedFrame) {
                drawFrame(updateTexImage = false)
            }
        }
    }

    fun updateScaleMode(mode: ScaleMode) {
        if (released.get()) return
        scaleMode = mode
        glHandler?.post {
            if (glReady && hasReceivedFrame) {
                drawFrame(updateTexImage = false)
            }
        }
    }

    fun updateAdjustments(adjustments: WallpaperAdjustments) {
        if (released.get()) return
        colorUniforms = WallpaperColorMath.toGlUniforms(adjustments)
        blurRadiusPx = WallpaperBlurHelper.blurRadiusPx(adjustments.blur)
        glHandler?.post {
            if (glReady && hasReceivedFrame) {
                drawFrame(updateTexImage = false)
            }
        }
    }

    fun requestRender() {
        if (released.get()) return
        glHandler?.post {
            if (glReady && hasReceivedFrame) {
                drawFrame(updateTexImage = false)
            }
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        mainHandler.removeCallbacksAndMessages(handlerToken)
        val handler = glHandler
        val thread = glThread
        glHandler = null
        glThread = null

        if (handler != null && thread != null && thread.isAlive) {
            handler.removeCallbacksAndMessages(null)
            val latch = CountDownLatch(1)
            val posted = handler.post {
                try {
                    teardownGlOnThread()
                } finally {
                    latch.countDown()
                }
            }
            if (posted) {
                runCatching { latch.await(500L, TimeUnit.MILLISECONDS) }
            }
            runCatching { thread.quitSafely() }
        }
    }

    private fun postToMain(action: () -> Unit) {
        if (released.get()) return
        mainHandler.postAtTime(
            Runnable {
                if (!released.get()) {
                    action()
                }
            },
            handlerToken,
            SystemClock.uptimeMillis()
        )
    }

    private fun initGlOnThread(handler: Handler) {
        if (released.get()) return
        try {
            if (!outputSurface.isValid) {
                error("Output surface is not valid")
            }

            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
                error("eglGetDisplay failed")
            }
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
                error("eglInitialize failed")
            }

            val config = chooseEglConfig(eglDisplay) ?: error("No compatible EGLConfig found")

            val ctxAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            )
            eglContext = EGL14.eglCreateContext(
                eglDisplay,
                config,
                EGL14.EGL_NO_CONTEXT,
                ctxAttribs,
                0
            )
            if (eglContext == EGL14.EGL_NO_CONTEXT) {
                error("eglCreateContext failed")
            }

            val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(
                eglDisplay,
                config,
                outputSurface,
                surfaceAttribs,
                0
            )
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                error("eglCreateWindowSurface failed")
            }

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                error("eglMakeCurrent failed")
            }

            programId = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition")
            aTexCoordLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
            uTexMatrixLoc = GLES20.glGetUniformLocation(programId, "uTexMatrix")
            uScaleLoc = GLES20.glGetUniformLocation(programId, "uScale")
            uColorMatrixLoc = GLES20.glGetUniformLocation(programId, "uColorMatrix")
            uColorOffsetLoc = GLES20.glGetUniformLocation(programId, "uColorOffset")
            uBlurRadiusLoc = GLES20.glGetUniformLocation(programId, "uBlurRadius")
            uTexelSizeLoc = GLES20.glGetUniformLocation(programId, "uTexelSize")

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            oesTextureId = textures[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE
            )

            val st = SurfaceTexture(oesTextureId)
            st.setOnFrameAvailableListener(
                {
                    if (!released.get() && glReady) {
                        drawFrame(updateTexImage = true)
                    }
                },
                handler
            )
            val createdInputSurface = Surface(st)
            inputSurfaceTexture = st
            inputSurface = createdInputSurface
            glReady = true

            // Clear initial frame to pure black so no garbage pixels appear before first decoded frame
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)

            postToMain { onInputSurfaceReady(createdInputSurface) }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize VideoGlSurfaceRenderer", t)
            teardownGlOnThread()
            postToMain { onInitError(t) }
        }
    }

    private fun drawFrame(updateTexImage: Boolean) {
        if (released.get() || !glReady || eglDisplay == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE) {
            return
        }
        val st = inputSurfaceTexture ?: return

        try {
            if (updateTexImage) {
                st.updateTexImage()
                st.getTransformMatrix(texMatrix)
                hasReceivedFrame = true
            }
            if (!hasReceivedFrame) return

            val actualW = querySurfaceDim(EGL14.EGL_WIDTH, viewportW)
            val actualH = querySurfaceDim(EGL14.EGL_HEIGHT, viewportH)
            GLES20.glViewport(0, 0, actualW, actualH)

            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            GLES20.glUseProgram(programId)

            updateScaleFactors(actualW, actualH, videoW, videoH, scaleMode)
            GLES20.glUniform2f(uScaleLoc, cachedScaleX, cachedScaleY)
            GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)

            val uniforms = colorUniforms
            GLES20.glUniformMatrix3fv(uColorMatrixLoc, 1, false, uniforms.matrix3x3ColMajor, 0)
            GLES20.glUniform3fv(uColorOffsetLoc, 1, uniforms.offsetRgb, 0)
            GLES20.glUniform1f(uBlurRadiusLoc, blurRadiusPx)
            GLES20.glUniform2f(uTexelSizeLoc, 1f / actualW.coerceAtLeast(1), 1f / actualH.coerceAtLeast(1))

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)

            vertexBuffer.position(0)
            GLES20.glEnableVertexAttribArray(aPositionLoc)
            GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, STRIDE_BYTES, vertexBuffer)

            vertexBuffer.position(2)
            GLES20.glEnableVertexAttribArray(aTexCoordLoc)
            GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, STRIDE_BYTES, vertexBuffer)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            GLES20.glDisableVertexAttribArray(aPositionLoc)
            GLES20.glDisableVertexAttribArray(aTexCoordLoc)

            val swapped = EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            if (swapped) {
                swapErrorLogged = false
                if (!hasFiredFirstFrame) {
                    hasFiredFirstFrame = true
                    postToMain { onFirstFrameRendered() }
                }
            } else if (!swapErrorLogged) {
                swapErrorLogged = true
                Log.w(TAG, "eglSwapBuffers failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "GL drawFrame warning: ${t.message}")
        }
    }

    private fun querySurfaceDim(attrib: Int, fallback: Int): Int {
        return if (EGL14.eglQuerySurface(eglDisplay, eglSurface, attrib, queryBuf, 0) && queryBuf[0] > 0) {
            queryBuf[0]
        } else {
            fallback.coerceAtLeast(1)
        }
    }

    private var cachedViewW = -1
    private var cachedViewH = -1
    private var cachedVidW = -1
    private var cachedVidH = -1
    private var cachedScaleMode: ScaleMode? = null
    private var cachedScaleX = 1f
    private var cachedScaleY = 1f

    private fun updateScaleFactors(
        viewW: Int,
        viewH: Int,
        vidW: Int,
        vidH: Int,
        mode: ScaleMode
    ) {
        if (viewW == cachedViewW && viewH == cachedViewH &&
            vidW == cachedVidW && vidH == cachedVidH && mode == cachedScaleMode
        ) {
            return
        }
        cachedViewW = viewW
        cachedViewH = viewH
        cachedVidW = vidW
        cachedVidH = vidH
        cachedScaleMode = mode
        val (sx, sy) = computeScaleFactors(viewW, viewH, vidW, vidH, mode)
        cachedScaleX = sx
        cachedScaleY = sy
    }

    private fun teardownGlOnThread() {
        glReady = false
        hasReceivedFrame = false
        hasFiredFirstFrame = false

        runCatching {
            inputSurfaceTexture?.setOnFrameAvailableListener(null)
        }
        runCatching { inputSurface?.release() }
        inputSurface = null
        runCatching { inputSurfaceTexture?.release() }
        inputSurfaceTexture = null

        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            runCatching {
                if (oesTextureId != 0) {
                    queryBuf[0] = oesTextureId
                    GLES20.glDeleteTextures(1, queryBuf, 0)
                    oesTextureId = 0
                }
                if (programId != 0) {
                    GLES20.glDeleteProgram(programId)
                    programId = 0
                }
            }
            runCatching {
                EGL14.eglMakeCurrent(
                    eglDisplay,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
            }
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                runCatching { EGL14.eglDestroySurface(eglDisplay, eglSurface) }
                eglSurface = EGL14.EGL_NO_SURFACE
            }
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                runCatching { EGL14.eglDestroyContext(eglDisplay, eglContext) }
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            // Do NOT call eglTerminate() on EGL_DEFAULT_DISPLAY: it is process-global and
            // shared between AetherWallpaperService and WallpaperPreviewScreen. Calling
            // eglTerminate() on preview close can kill the active live wallpaper's EGL context.
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
        runCatching { EGL14.eglReleaseThread() }
    }

    private fun chooseEglConfig(display: EGLDisplay): EGLConfig? {
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        val rgba8888 = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        if (EGL14.eglChooseConfig(display, rgba8888, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0) {
            return configs[0]
        }
        val rgb888 = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        if (EGL14.eglChooseConfig(display, rgb888, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0) {
            return configs[0]
        }
        return null
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vertexShader)
        GLES20.glAttachShader(program, fragmentShader)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)
        if (linkStatus[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            error("GL program link failed: $log")
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            error("GL shader compile failed: $log")
        }
        return shader
    }

    companion object {
        private const val TAG = "AetherVideoGl"
        private const val STRIDE_BYTES = 4 * 4

        internal fun computeScaleFactors(
            viewW: Int,
            viewH: Int,
            vidW: Int,
            vidH: Int,
            mode: ScaleMode
        ): Pair<Float, Float> {
            if (viewW <= 0 || viewH <= 0 || vidW <= 0 || vidH <= 0) {
                return 1f to 1f
            }
            val videoRatio = vidW.toFloat() / vidH.toFloat()
            val viewRatio = viewW.toFloat() / viewH.toFloat()
            return when (mode) {
                ScaleMode.CROP -> {
                    if (videoRatio > viewRatio) {
                        (videoRatio / viewRatio) to 1f
                    } else {
                        1f to (viewRatio / videoRatio)
                    }
                }
                ScaleMode.FIT -> {
                    if (videoRatio > viewRatio) {
                        1f to (viewRatio / videoRatio)
                    } else {
                        (videoRatio / viewRatio) to 1f
                    }
                }
            }
        }

        // Interleaved NDC (x, y) + OpenGL bottom-left texture coords (u, v)
        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f
        )

        private const val VERTEX_SHADER =
            "attribute vec4 aPosition;\n" +
            "attribute vec4 aTexCoord;\n" +
            "uniform mat4 uTexMatrix;\n" +
            "uniform vec2 uScale;\n" +
            "varying vec2 vTexCoord;\n" +
            "void main() {\n" +
            "    gl_Position = vec4(aPosition.x * uScale.x, aPosition.y * uScale.y, 0.0, 1.0);\n" +
            "    vTexCoord = (uTexMatrix * aTexCoord).xy;\n" +
            "}\n"

        private const val FRAGMENT_SHADER =
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "varying vec2 vTexCoord;\n" +
            "uniform samplerExternalOES sTexture;\n" +
            "uniform mat3 uColorMatrix;\n" +
            "uniform vec3 uColorOffset;\n" +
            "uniform float uBlurRadius;\n" +
            "uniform vec2 uTexelSize;\n" +
            "void main() {\n" +
            "    vec3 sampled;\n" +
            "    if (uBlurRadius <= 0.001) {\n" +
            "        sampled = texture2D(sTexture, vTexCoord).rgb;\n" +
            "    } else {\n" +
            "        vec2 r = uTexelSize * uBlurRadius;\n" +
            "        vec3 acc = texture2D(sTexture, vTexCoord).rgb * 0.16;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2( r.x,  0.0) * 0.5, 0.0, 1.0)).rgb * 0.09;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2(-r.x,  0.0) * 0.5, 0.0, 1.0)).rgb * 0.09;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2( 0.0,  r.y) * 0.5, 0.0, 1.0)).rgb * 0.09;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2( 0.0, -r.y) * 0.5, 0.0, 1.0)).rgb * 0.09;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2( 0.707,  0.707) * r * 0.75, 0.0, 1.0)).rgb * 0.06;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2(-0.707,  0.707) * r * 0.75, 0.0, 1.0)).rgb * 0.06;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2( 0.707, -0.707) * r * 0.75, 0.0, 1.0)).rgb * 0.06;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2(-0.707, -0.707) * r * 0.75, 0.0, 1.0)).rgb * 0.06;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2( r.x,  0.0), 0.0, 1.0)).rgb * 0.06;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2(-r.x,  0.0), 0.0, 1.0)).rgb * 0.06;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2( 0.0,  r.y), 0.0, 1.0)).rgb * 0.06;\n" +
            "        acc += texture2D(sTexture, clamp(vTexCoord + vec2( 0.0, -r.y), 0.0, 1.0)).rgb * 0.06;\n" +
            "        sampled = acc;\n" +
            "    }\n" +
            "    vec3 rgb = clamp(uColorMatrix * sampled + uColorOffset, 0.0, 1.0);\n" +
            "    gl_FragColor = vec4(rgb, 1.0);\n" +
            "}\n"
    }
}
