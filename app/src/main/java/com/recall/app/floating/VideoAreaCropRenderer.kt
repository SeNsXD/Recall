package com.recall.app.floating

import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Hardware-accelerated area cropper for screen recordings using OpenGL ES 2.0.
 *
 * It accepts frames from a VirtualDisplay via an input [SurfaceTexture],
 * crops the video to [cropRect], and renders the cropped region onto
 * [outputSurface] (connected to [android.media.MediaRecorder]).
 */
class VideoAreaCropRenderer private constructor(
    val screenWidth: Int,
    val screenHeight: Int,
    val cropRect: Rect,
    private val outputSurface: Surface,
    private val eglDisplay: EGLDisplay,
    private val eglContext: EGLContext,
    private val eglSurface: EGLSurface,
    private val textureId: Int,
    val surfaceTexture: SurfaceTexture,
    val inputSurface: Surface,
    private val thread: HandlerThread,
    private val handler: Handler,
    private val program: Int,
    private val aPositionLoc: Int,
    private val aTexCoordLoc: Int,
    private val uTexMatrixLoc: Int,
    private val vertexBuffer: FloatBuffer,
    private val texCoordBuffer: FloatBuffer
) {
    private val texMatrix = FloatArray(16)
    @Volatile
    private var released = false

    init {
        surfaceTexture.setOnFrameAvailableListener({
            handler.post { drawFrame() }
        }, handler)
    }

    private fun drawFrame() {
        if (released) return
        try {
            EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
            surfaceTexture.updateTexImage()
            surfaceTexture.getTransformMatrix(texMatrix)

            val cropW = (((cropRect.width() / 16) * 16).coerceAtLeast(160))
            val cropH = (((cropRect.height() / 16) * 16).coerceAtLeast(160))
            GLES20.glViewport(0, 0, cropW, cropH)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            GLES20.glUseProgram(program)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)

            vertexBuffer.position(0)
            GLES20.glEnableVertexAttribArray(aPositionLoc)
            GLES20.glVertexAttribPointer(aPositionLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

            texCoordBuffer.position(0)
            GLES20.glEnableVertexAttribArray(aTexCoordLoc)
            GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)

            GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            GLES20.glDisableVertexAttribArray(aPositionLoc)
            GLES20.glDisableVertexAttribArray(aTexCoordLoc)

            val pts = surfaceTexture.timestamp.takeIf { it > 0L } ?: System.nanoTime()
            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, pts)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        } catch (t: Throwable) {
            Log.e(TAG, "Error drawing cropped video frame", t)
        }
    }

    fun release() {
        if (released) return
        released = true
        handler.post {
            try {
                surfaceTexture.setOnFrameAvailableListener(null)
                inputSurface.release()
                surfaceTexture.release()
                GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
                GLES20.glDeleteProgram(program)
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                EGL14.eglTerminate(eglDisplay)
            } catch (t: Throwable) {
                Log.w(TAG, "Error releasing EGL resources", t)
            } finally {
                thread.quitSafely()
            }
        }
    }

    companion object {
        private const val TAG = "VideoAreaCropRenderer"

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            uniform mat4 uTexMatrix;
            void main() {
                gl_Position = aPosition;
                vTexCoord = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, vTexCoord);
            }
        """

        fun createOrNull(
            screenWidth: Int,
            screenHeight: Int,
            cropRect: Rect,
            outputSurface: Surface
        ): VideoAreaCropRenderer? {
            return try {
                val thread = HandlerThread("CasperVideoCrop").apply { start() }
                val handler = Handler(thread.looper)

                var result: VideoAreaCropRenderer? = null
                var initError: Throwable? = null

                val sync = Object()
                handler.post {
                    try {
                        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
                        if (display == EGL14.EGL_NO_DISPLAY) error("No EGL display")

                        val version = IntArray(2)
                        if (!EGL14.eglInitialize(display, version, 0, version, 1)) error("EGL init failed")

                        val attribList = intArrayOf(
                            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                            EGL14.EGL_RED_SIZE, 8,
                            EGL14.EGL_GREEN_SIZE, 8,
                            EGL14.EGL_BLUE_SIZE, 8,
                            0x3142, 1, // EGL_RECORDABLE_ANDROID
                            EGL14.EGL_NONE
                        )
                        val fallbackAttribList = intArrayOf(
                            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                            EGL14.EGL_RED_SIZE, 8,
                            EGL14.EGL_GREEN_SIZE, 8,
                            EGL14.EGL_BLUE_SIZE, 8,
                            EGL14.EGL_NONE
                        )
                        val configs = arrayOfNulls<EGLConfig>(1)
                        val numConfigs = IntArray(1)
                        if (!EGL14.eglChooseConfig(display, attribList, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
                            if (!EGL14.eglChooseConfig(display, fallbackAttribList, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] == 0) {
                                error("EGL config failed")
                            }
                        }
                        val config = configs[0] ?: error("Null EGL config")

                        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                        val context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
                        if (context == EGL14.EGL_NO_CONTEXT) error("EGL context failed")

                        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
                        val eglSurface = EGL14.eglCreateWindowSurface(display, config, outputSurface, surfaceAttribs, 0)
                        if (eglSurface == EGL14.EGL_NO_SURFACE) error("EGL window surface failed")

                        if (!EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)) error("eglMakeCurrent failed")

                        // Compile shaders
                        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
                        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
                        val prog = GLES20.glCreateProgram()
                        GLES20.glAttachShader(prog, vShader)
                        GLES20.glAttachShader(prog, fShader)
                        GLES20.glLinkProgram(prog)

                        val linkStatus = IntArray(1)
                        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
                        if (linkStatus[0] == 0) error("GLES program link failed")

                        val aPos = GLES20.glGetAttribLocation(prog, "aPosition")
                        val aTex = GLES20.glGetAttribLocation(prog, "aTexCoord")
                        val uTexMat = GLES20.glGetUniformLocation(prog, "uTexMatrix")

                        // Generate texture for SurfaceTexture
                        val textures = IntArray(1)
                        GLES20.glGenTextures(1, textures, 0)
                        val texId = textures[0]
                        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
                        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

                        val st = SurfaceTexture(texId).apply {
                            setDefaultBufferSize(screenWidth, screenHeight)
                        }
                        val inSurface = Surface(st)

                        // Vertex buffer: full quad [-1, -1] to [1, 1]
                        val quadCoords = floatArrayOf(
                            -1.0f, -1.0f,
                             1.0f, -1.0f,
                            -1.0f,  1.0f,
                             1.0f,  1.0f
                        )
                        val vBuf = ByteBuffer.allocateDirect(quadCoords.size * 4)
                            .order(ByteOrder.nativeOrder())
                            .asFloatBuffer()
                            .apply { put(quadCoords); position(0) }

                        // Texture coordinates mapped to crop rectangle:
                        // In SurfaceTexture coordinate space before uTexMatrix,
                        // t=1.0 corresponds to the top of the display and t=0.0 corresponds to the bottom.
                        val u0 = cropRect.left.toFloat() / screenWidth.coerceAtLeast(1)
                        val u1 = cropRect.right.toFloat() / screenWidth.coerceAtLeast(1)
                        val vTop = 1.0f - (cropRect.top.toFloat() / screenHeight.coerceAtLeast(1))
                        val vBottom = 1.0f - (cropRect.bottom.toFloat() / screenHeight.coerceAtLeast(1))

                        val texCoords = floatArrayOf(
                            u0, vBottom, // Bottom-Left (-1, -1)
                            u1, vBottom, // Bottom-Right (1, -1)
                            u0, vTop,    // Top-Left (-1, 1)
                            u1, vTop     // Top-Right (1, 1)
                        )
                        val tBuf = ByteBuffer.allocateDirect(texCoords.size * 4)
                            .order(ByteOrder.nativeOrder())
                            .asFloatBuffer()
                            .apply { put(texCoords); position(0) }

                        result = VideoAreaCropRenderer(
                            screenWidth = screenWidth,
                            screenHeight = screenHeight,
                            cropRect = cropRect,
                            outputSurface = outputSurface,
                            eglDisplay = display,
                            eglContext = context,
                            eglSurface = eglSurface,
                            textureId = texId,
                            surfaceTexture = st,
                            inputSurface = inSurface,
                            thread = thread,
                            handler = handler,
                            program = prog,
                            aPositionLoc = aPos,
                            aTexCoordLoc = aTex,
                            uTexMatrixLoc = uTexMat,
                            vertexBuffer = vBuf,
                            texCoordBuffer = tBuf
                        )
                    } catch (t: Throwable) {
                        initError = t
                        thread.quitSafely()
                    } finally {
                        synchronized(sync) {
                            sync.notifyAll()
                        }
                    }
                }

                synchronized(sync) {
                    sync.wait(2000)
                }

                if (initError != null) {
                    Log.w(TAG, "Area cropper init failed; falling back to full-screen", initError)
                    null
                } else {
                    result
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to instantiate VideoAreaCropRenderer", t)
                null
            }
        }

        private fun compileShader(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val compiled = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                val info = GLES20.glGetShaderInfoLog(shader)
                GLES20.glDeleteShader(shader)
                error("Shader compile error: $info")
            }
            return shader
        }
    }
}
