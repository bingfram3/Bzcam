package com.example.gl

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.util.Log
import com.example.model.CameraSettings
import com.example.model.CurveControlPoints
import com.example.model.HistogramData
import com.example.model.LutProfile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real-time OpenGL ES 3.x (3.2 capable on KL5) camera viewfinder renderer.
 * Owns the external OES camera SurfaceTexture, 256×1 RGBA tone-curve texture,
 * optional 3D .cube LUT texture, live FPS measurement, and throttled RGB histogram readout.
 */
class CameraGlSurfaceView(
    context: Context,
    private val onSurfaceTextureReady: (SurfaceTexture) -> Unit,
    private val onGlVersionDetected: (String) -> Unit,
    private val onFpsMeasured: (Float) -> Unit,
    private val onHistogramUpdated: (HistogramData) -> Unit
) : GLSurfaceView(context) {

    private val renderer = GradingRenderer()

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(false)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    override fun onDetachedFromWindow() {
        renderer.releaseResources()
        super.onDetachedFromWindow()
    }

    fun updateSettings(settings: CameraSettings) {
        if (renderer.pendingSettings == settings) return
        renderer.pendingSettings = settings
        requestRender()
    }

    fun updateLut(lut: LutProfile?) {
        renderer.pendingLut = lut
        renderer.lutDirty.set(true)
        requestRender()
    }

    fun setPreviewAspect(bufferWidth: Int, bufferHeight: Int, sensorOrientation: Int) {
        if (bufferWidth <= 0 || bufferHeight <= 0) return
        val rotated = sensorOrientation == 90 || sensorOrientation == 270
        renderer.bufferAspect = if (rotated) {
            bufferHeight.toFloat() / bufferWidth.toFloat()
        } else {
            bufferWidth.toFloat() / bufferHeight.toFloat()
        }
        requestRender()
    }

    fun setLensDistortionK1(k1: Float) {
        renderer.lensDistortionK1 = k1.coerceIn(-0.35f, 0.35f)
        requestRender()
    }

    fun sampleWhiteBalanceAt(
        normX: Float,
        normY: Float,
        onSampled: (kelvin: Float, tint: Float, rGain: Float, bGain: Float) -> Unit
    ) {
        renderer.pendingWbSample = WbSampleRequest(
            normX.coerceIn(0.05f, 0.95f),
            normY.coerceIn(0.05f, 0.95f),
            onSampled
        )
        requestRender()
    }

    private data class WbSampleRequest(
        val normX: Float,
        val normY: Float,
        val onSampled: (Float, Float, Float, Float) -> Unit
    )

    private inner class GradingRenderer : Renderer {
        @Volatile var pendingSettings: CameraSettings = CameraSettings()
        @Volatile var pendingLut: LutProfile? = null
        @Volatile var bufferAspect: Float = 0f
        @Volatile var lensDistortionK1: Float = 0f
        @Volatile var pendingWbSample: WbSampleRequest? = null
        val lutDirty = AtomicBoolean(false)

        private var program = 0
        private var temporalProgram = 0
        private var uTempCurrent = -1
        private var uTempHistory = -1
        private var uTempEcho = -1
        private var uTempBulb = -1
        private var uTempCopyOnly = -1
        private var currFbo = 0
        private var currTex = 0
        private val histFbos = IntArray(2)
        private val histTexs = IntArray(2)
        private var fboWidth = 0
        private var fboHeight = 0
        private var histWriteIdx = 0
        private var histPrimed = false
        private var gwGainR = 1f
        private var gwGainG = 1f
        private var gwGainB = 1f
        private var oesTexId = 0
        private var curveTexId = 0
        private var lutTexId = 0
        private var hasLut = false
        private var lastCurveHash = 0
        private var surfaceTexture: SurfaceTexture? = null
        private val texMatrix = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }
        private val frameAvailable = AtomicBoolean(false)
        private val hslArray = FloatArray(8 * 3)

        private val curveBuffer = ByteBuffer.allocateDirect(256 * 4)
        private val histW = 64
        private val histH = 48
        private val histByteSize = histW * histH * 4
        private val pboIds = IntArray(2)
        private var pboWriteIdx = 0
        private var pboPrimed = false
        private val sampleBuffer = ByteBuffer.allocateDirect(histByteSize).order(ByteOrder.nativeOrder())

        private var viewWidth = 1080
        private var viewHeight = 1440
        private var frameCount = 0
        private var fpsWindowStart = SystemClock.elapsedRealtime()
        private var lastHistogramMs = 0L
        private val startMs = SystemClock.elapsedRealtime()

        private val quadBuffer: FloatBuffer = ByteBuffer.allocateDirect(16 * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                // interleaved: x, y, u, v
                put(
                    floatArrayOf(
                        -1f, -1f, 0f, 0f,
                        1f, -1f, 1f, 0f,
                        -1f, 1f, 0f, 1f,
                        1f, 1f, 1f, 1f
                    )
                )
                position(0)
            }

        private val uniformLocs = HashMap<String, Int>()

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            val version = GLES30.glGetString(GLES30.GL_VERSION) ?: "OpenGL ES 3.x"
            post { onGlVersionDetected(version) }

            program = createProgram(ColorGradingShaders.VERTEX_SHADER, ColorGradingShaders.FRAGMENT_SHADER)
            if (program == 0) {
                Log.e(TAG, "Shader program failed to link")
                return
            }

            // External OES texture for Camera2 preview frames
            val texIds = IntArray(3)
            GLES30.glGenTextures(3, texIds, 0)
            oesTexId = texIds[0]
            curveTexId = texIds[1]
            lutTexId = texIds[2]

            GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            // 1D Curve LUT texture (256x1 RGBA)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, curveTexId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            uploadCurves(pendingSettings.curves)

            // 3D LUT texture placeholder
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTexId)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES30.GL_CLAMP_TO_EDGE)
            val dummyLut = ByteBuffer.allocateDirect(3).apply {
                put(0); put(0); put(0)
                position(0)
            }
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage3D(
                GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGB,
                1, 1, 1, 0,
                GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, dummyLut
            )

            // Double-buffered PBOs for non-blocking GPU->CPU histogram readback
            GLES30.glGenBuffers(2, pboIds, 0)
            for (id in pboIds) {
                GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, id)
                GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, histByteSize, null, GLES30.GL_STREAM_READ)
            }
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
            pboWriteIdx = 0
            pboPrimed = false

            cacheUniformLocations()

            temporalProgram = createProgram(
                ColorGradingShaders.TEMPORAL_VERTEX_SHADER,
                ColorGradingShaders.TEMPORAL_BLEND_FRAGMENT_SHADER
            )
            if (temporalProgram != 0) {
                uTempCurrent = GLES30.glGetUniformLocation(temporalProgram, "uCurrentTex")
                uTempHistory = GLES30.glGetUniformLocation(temporalProgram, "uHistoryTex")
                uTempEcho = GLES30.glGetUniformLocation(temporalProgram, "uEchoAmount")
                uTempBulb = GLES30.glGetUniformLocation(temporalProgram, "uBulbAmount")
                uTempCopyOnly = GLES30.glGetUniformLocation(temporalProgram, "uCopyOnly")
            }
            histPrimed = false
            fboWidth = 0
            fboHeight = 0

            surfaceTexture?.let { old ->
                old.setOnFrameAvailableListener(null)
                try {
                    old.release()
                } catch (_: Exception) {
                }
            }
            val st = SurfaceTexture(oesTexId)
            st.setOnFrameAvailableListener {
                frameAvailable.set(true)
                requestRender()
            }
            surfaceTexture = st
            post { onSurfaceTextureReady(st) }
        }

        fun releaseResources() {
            frameAvailable.set(false)
            surfaceTexture?.let { st ->
                st.setOnFrameAvailableListener(null)
                try {
                    st.release()
                } catch (_: Exception) {
                }
            }
            surfaceTexture = null
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            viewWidth = width.coerceAtLeast(1)
            viewHeight = height.coerceAtLeast(1)
            GLES30.glViewport(0, 0, viewWidth, viewHeight)
        }

        override fun onDrawFrame(gl: GL10?) {
            GLES30.glClearColor(0.04f, 0.043f, 0.06f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            if (program == 0) return

            val st = surfaceTexture
            if (st != null && frameAvailable.compareAndSet(true, false)) {
                try {
                    st.updateTexImage()
                    st.getTransformMatrix(texMatrix)
                } catch (_: Exception) {
                }
            }

            val settings = pendingSettings
            if (settings.curves.hashCode() != lastCurveHash) {
                uploadCurves(settings.curves)
            }
            if (lutDirty.compareAndSet(true, false)) {
                uploadLut(pendingLut)
            }

            val echoAmt = settings["fx_echo_trail"]
            val bulbAmt = settings["fx_live_bulb"]
            val useTemporal = temporalProgram != 0 && (echoAmt > 0.005f || bulbAmt > 0.005f)
            if (useTemporal) {
                ensureTemporalFbos(viewWidth, viewHeight)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, currFbo)
                GLES30.glViewport(0, 0, fboWidth, fboHeight)
            } else {
                histPrimed = false
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glViewport(0, 0, viewWidth, viewHeight)
            }

            GLES30.glUseProgram(program)

            // Bind textures
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
            GLES30.glUniform1i(u("uCameraTex"), 0)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, curveTexId)
            GLES30.glUniform1i(u("uCurveTex"), 1)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTexId)
            GLES30.glUniform1i(u("uLutTex"), 2)
            GLES30.glUniform1i(u("uHasLut"), if (hasLut) 1 else 0)
            GLES30.glUniform1f(u("uLutIntensity"), settings["col_lut_intensity"])

            GLES30.glUniformMatrix4fv(u("uTexMatrix"), 1, false, texMatrix, 0)
            val (fitX, fitY) = computeFitScale(viewWidth, viewHeight, bufferAspect)
            GLES30.glUniform2f(u("uFitScale"), fitX, fitY)
            val loupe = settings["foc_assist_zoom"].coerceIn(1f, 4f)
            GLES30.glUniform2f(u("uCropScale"), 1f / loupe, 1f / loupe)
            val activeViewW = (viewWidth * fitX).coerceAtLeast(1f)
            val activeViewH = (viewHeight * fitY).coerceAtLeast(1f)
            GLES30.glUniform2f(u("uTexelSize"), 1f / activeViewW, 1f / activeViewH)
            GLES30.glUniform1f(u("uTime"), (SystemClock.elapsedRealtime() - startMs) / 1000f)

            // Bind grading uniforms
            GLES30.glUniform1f(u("uExposureEv"), settings["exp_brightness"])
            GLES30.glUniform1f(u("uShadowBoost"), settings["exp_shadow_boost"])
            GLES30.glUniform1f(u("uWarmth"), settings["wb_warmth_preview"])
            GLES30.glUniform1f(u("uTint"), settings["wb_tint"])
            GLES30.glUniform1f(u("uSkinProtect"), settings["wb_skin_protect"])
            val gwOn = settings["wb_auto_gray_world"] >= 0.5f
            GLES30.glUniform1i(u("uGrayWorld"), if (gwOn) 1 else 0)
            GLES30.glUniform3f(u("uGrayWorldGains"), gwGainR, gwGainG, gwGainB)
            GLES30.glUniform1f(u("uAutoDistortK1"), lensDistortionK1)

            GLES30.glUniform1f(u("uContrast"), settings["tone_contrast"])
            GLES30.glUniform1f(u("uHighlights"), settings["tone_highlights"])
            GLES30.glUniform1f(u("uShadows"), settings["tone_shadows"])
            GLES30.glUniform1f(u("uWhites"), settings["tone_whites"])
            GLES30.glUniform1f(u("uBlacks"), settings["tone_blacks"])
            GLES30.glUniform1f(u("uGamma"), settings["tone_gamma"])
            GLES30.glUniform1f(u("uMidtones"), settings["tone_midtones"])
            GLES30.glUniform1f(u("uFade"), settings["tone_fade"])
            GLES30.glUniform1f(u("uRolloff"), settings["tone_rolloff"])
            GLES30.glUniform1f(u("uCurveStrength"), settings["tone_curve_strength"])
            GLES30.glUniform1f(u("uLogProfile"), settings["tone_log_profile"])

            GLES30.glUniform1f(u("uSaturation"), settings["col_saturation"])
            GLES30.glUniform1f(u("uVibrance"), settings["col_vibrance"])
            GLES30.glUniform1f(u("uHueShift"), settings["col_hue_shift"])
            GLES30.glUniform3f(
                u("uRgbBalance"),
                settings["col_red_bal"] + settings["col_red_cyan"] * 0.5f,
                settings["col_green_bal"] + settings["col_green_magenta"] * 0.5f,
                settings["col_blue_bal"] + settings["col_blue_yellow"] * 0.5f
            )
            val mRG = settings["col_mix_rg"] * 0.5f
            val mRB = settings["col_mix_rb"] * 0.5f
            val mGR = settings["col_mix_gr"] * 0.5f
            val mGB = settings["col_mix_gb"] * 0.5f
            val mBR = settings["col_mix_br"] * 0.5f
            val mBG = settings["col_mix_bg"] * 0.5f
            val hasMix = mRG != 0f || mRB != 0f || mGR != 0f || mGB != 0f || mBR != 0f || mBG != 0f
            GLES30.glUniform1i(u("uHasChannelMix"), if (hasMix) 1 else 0)
            if (hasMix) {
                GLES30.glUniform3f(u("uMixRowR"), 1f, mRG, mRB)
                GLES30.glUniform3f(u("uMixRowG"), mGR, 1f, mGB)
                GLES30.glUniform3f(u("uMixRowB"), mBR, mBG, 1f)
            }
            GLES30.glUniform1f(u("uMonoMix"), settings["col_mono_mix"])
            GLES30.glUniform1i(u("uBwFilter"), settings["col_bw_filter"].toInt())
            GLES30.glUniform1f(u("uColorDensity"), settings["col_density"])

            GLES30.glUniform3f(u("uShadowWheel"), settings.shadowWheel.x, settings.shadowWheel.y, settings.shadowWheel.luminance)
            GLES30.glUniform3f(u("uMidtoneWheel"), settings.midtoneWheel.x, settings.midtoneWheel.y, settings.midtoneWheel.luminance)
            GLES30.glUniform3f(u("uHighlightWheel"), settings.highlightWheel.x, settings.highlightWheel.y, settings.highlightWheel.luminance)

            val (sr, sg, sb) = hueSatToRgb(settings["col_split_shadow_hue"], settings["col_split_shadow_sat"])
            val (hr, hg, hb) = hueSatToRgb(settings["col_split_highlight_hue"], settings["col_split_highlight_sat"])
            GLES30.glUniform3f(u("uSplitShadow"), sr, sg, sb)
            GLES30.glUniform3f(u("uSplitHighlight"), hr, hg, hb)
            GLES30.glUniform1f(u("uSplitBalance"), settings["col_split_balance"])

            var anyHsl = false
            for (i in 0 until 8) {
                val ch = settings.hslChannels.getOrNull(i)
                val h = ch?.hue ?: 0f
                val s = ch?.saturation ?: 0f
                val l = ch?.luminance ?: 0f
                if (h != 0f || s != 0f || l != 0f) anyHsl = true
                hslArray[i * 3] = h
                hslArray[i * 3 + 1] = s
                hslArray[i * 3 + 2] = l
            }
            GLES30.glUniform1i(u("uHasHsl"), if (anyHsl) 1 else 0)
            if (anyHsl) {
                GLES30.glUniform3fv(u("uHslBands"), 8, hslArray, 0)
            }

            GLES30.glUniform1f(u("uSkyBoost"), settings["col_sky_boost"])
            GLES30.glUniform1f(u("uFoliageBoost"), settings["col_foliage_boost"])
            GLES30.glUniform1f(u("uSharpen"), settings["det_sharpen"])
            GLES30.glUniform1f(u("uClarity"), settings["det_clarity"])
            GLES30.glUniform1f(u("uDehaze"), settings["det_dehaze"])
            GLES30.glUniform1f(u("uVignette"), settings["fx_vignette"])
            GLES30.glUniform1f(u("uVignetteFeather"), settings["fx_vignette_feather"])
            GLES30.glUniform1f(u("uVignetteRound"), settings["fx_vignette_round"])
            GLES30.glUniform1f(u("uGrainAmount"), settings["fx_grain_amount"])
            GLES30.glUniform1f(u("uGrainSize"), settings["fx_grain_size"])
            GLES30.glUniform1f(u("uBloom"), settings["fx_bloom"])
            GLES30.glUniform1f(u("uGlow"), settings["fx_glow"])
            GLES30.glUniform1f(u("uHalation"), settings["fx_halation"])
            GLES30.glUniform1f(u("uAnamorphicFlare"), settings["fx_anamorphic_flare"])
            GLES30.glUniform1f(u("uStarburst"), settings["fx_starburst"])
            GLES30.glUniform1f(u("uTiltShift"), settings["fx_tilt_shift"])
            GLES30.glUniform1f(u("uRadialBlur"), settings["fx_radial_blur"])
            GLES30.glUniform1i(u("uKaleidoscope"), settings["fx_kaleidoscope"].toInt())
            GLES30.glUniform1i(u("uMirrorMode"), settings["fx_mirror_mode"].toInt())
            GLES30.glUniform1f(u("uLightLeak"), settings["fx_light_leak"])
            GLES30.glUniform1f(u("uCrtScanlines"), settings["fx_crt_scanlines"])
            GLES30.glUniform1f(u("uPixelate"), settings["fx_pixelate"])
            GLES30.glUniform1f(u("uNeonEdge"), settings["fx_neon_edge"])
            GLES30.glUniform1f(u("uThermal"), settings["fx_thermal"])
            GLES30.glUniform1f(u("uNightVision"), settings["fx_night_vision"])
            GLES30.glUniform1f(u("uDistortion"), settings["fx_distortion"])
            GLES30.glUniform1f(u("uGlitch"), settings["fx_glitch"])
            GLES30.glUniform1f(u("uDuotone"), settings["fx_duotone"])
            GLES30.glUniform1f(u("uPosterize"), settings["fx_posterize"])
            GLES30.glUniform1f(u("uSolarize"), settings["fx_solarize"])
            GLES30.glUniform1f(u("uVhsBleed"), settings["fx_vhs_bleed"])
            GLES30.glUniform1f(u("uHalftone"), settings["fx_halftone"])
            GLES30.glUniform1f(u("uCrosshatch"), settings["fx_crosshatch"])
            GLES30.glUniform1f(u("uPrismSplit"), settings["fx_prism_split"])
            GLES30.glUniform1f(u("uOilPaint"), settings["fx_oil_paint"])
            GLES30.glUniform1f(u("uEmboss"), settings["fx_emboss"])
            GLES30.glUniform1f(u("uTritone"), settings["fx_tritone"])
            GLES30.glUniform1f(u("uRaindrop"), settings["fx_raindrop"])
            GLES30.glUniform1f(u("uSwirlyBokeh"), settings["fx_swirly_bokeh"])
            GLES30.glUniform1f(u("uChromaticAb"), settings["fx_chromatic_ab"])
            GLES30.glUniform1f(u("uFilmStock"), settings["fx_film_stock"])

            GLES30.glUniform1i(u("uShowBeforeAfter"), if (settings.showBeforeAfter) 1 else 0)
            GLES30.glUniform1f(u("uSplitPos"), settings.splitPosition)
            GLES30.glUniform1f(u("uPeakingStrength"), settings["foc_peaking_strength"])
            GLES30.glUniform1f(u("uPeakingThreshold"), settings["foc_peaking_threshold"])
            GLES30.glUniform1i(u("uPeakingColor"), settings["foc_peaking_color"].toInt())
            GLES30.glUniform1i(u("uZebraEnable"), if (settings["mon_zebra_enable"] >= 0.5f) 1 else 0)
            GLES30.glUniform1f(u("uZebraThreshold"), settings["mon_zebra_threshold"])
            GLES30.glUniform1i(u("uZebraSkin"), if (settings["mon_zebra_skin"] >= 0.5f) 1 else 0)
            GLES30.glUniform1i(u("uFalseColor"), if (settings["mon_false_color"] >= 0.5f) 1 else 0)
            GLES30.glUniform1i(u("uClipping"), if (settings["mon_clipping"] >= 0.5f) 1 else 0)
            GLES30.glUniform1i(u("uDocEdge"), if (settings["mon_doc_edge"] >= 0.5f) 1 else 0)
            GLES30.glUniform1i(u("uAebPreview"), if (settings["mon_aeb_preview"] >= 0.5f) 1 else 0)
            GLES30.glUniform1i(u("uGlareWarn"), if (settings["mon_glare_warn"] >= 0.5f) 1 else 0)

            // Draw fullscreen quad
            quadBuffer.position(0)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)
            quadBuffer.position(2)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, quadBuffer)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

            if (useTemporal && currFbo != 0 && histFbos[0] != 0 && histFbos[1] != 0) {
                val readIdx = (histWriteIdx + 1) and 1
                // Blend current graded frame + previous history into histFbos[histWriteIdx]
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, histFbos[histWriteIdx])
                GLES30.glViewport(0, 0, fboWidth, fboHeight)
                GLES30.glUseProgram(temporalProgram)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, currTex)
                GLES30.glUniform1i(uTempCurrent, 0)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, histTexs[readIdx])
                GLES30.glUniform1i(uTempHistory, 1)
                GLES30.glUniform1f(uTempEcho, echoAmt)
                GLES30.glUniform1f(uTempBulb, bulbAmt)
                GLES30.glUniform1i(uTempCopyOnly, if (histPrimed) 0 else 1)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

                // Blit blended frame to default screen framebuffer
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glViewport(0, 0, viewWidth, viewHeight)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, histTexs[histWriteIdx])
                GLES30.glUniform1i(uTempCurrent, 0)
                GLES30.glUniform1i(uTempCopyOnly, 1)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

                histWriteIdx = readIdx
                histPrimed = true
            }

            // Update FPS & Histogram
            frameCount++
            val now = SystemClock.elapsedRealtime()
            val elapsed = now - fpsWindowStart
            if (elapsed >= 750L) {
                val fps = frameCount * 1000f / elapsed.toFloat()
                frameCount = 0
                fpsWindowStart = now
                post { onFpsMeasured(fps) }
            }
            val needScopes = settings["mon_histogram"] >= 0.5f ||
                settings["mon_waveform"] >= 0.5f ||
                settings["mon_vectorscope"] >= 0.5f ||
                settings["mon_flicker_warn"] >= 0.5f ||
                settings["wb_auto_gray_world"] >= 0.5f
            if (needScopes && now - lastHistogramMs >= 320L) {
                lastHistogramMs = now
                computeHistogramFromCenter()
            }
            val wbReq = pendingWbSample
            if (wbReq != null) {
                pendingWbSample = null
                readGrayCardWbPatch(wbReq)
            }
        }

        private fun readGrayCardWbPatch(req: WbSampleRequest) {
            val patch = 16
            val x = ((req.normX * viewWidth).toInt() - patch / 2).coerceIn(0, (viewWidth - patch).coerceAtLeast(0))
            // GL origin is bottom-left
            val y = (((1f - req.normY) * viewHeight).toInt() - patch / 2).coerceIn(0, (viewHeight - patch).coerceAtLeast(0))
            val buf = ByteBuffer.allocateDirect(patch * patch * 4).order(ByteOrder.nativeOrder())
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
            GLES30.glReadPixels(x, y, patch, patch, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
            buf.position(0)
            var rSum = 0.0
            var gSum = 0.0
            var bSum = 0.0
            val count = patch * patch
            for (i in 0 until count) {
                rSum += buf.get().toInt() and 0xFF
                gSum += buf.get().toInt() and 0xFF
                bSum += buf.get().toInt() and 0xFF
                buf.get()
            }
            val rAvg = (rSum / count).coerceAtLeast(8.0)
            val gAvg = (gSum / count).coerceAtLeast(8.0)
            val bAvg = (bSum / count).coerceAtLeast(8.0)
            val rGain = (gAvg / rAvg).toFloat().coerceIn(0.6f, 2.8f)
            val bGain = (gAvg / bAvg).toFloat().coerceIn(0.6f, 2.8f)
            val rbRatio = (rGain / bGain).coerceIn(0.45f, 2.2f)
            val kelvin = (5600f + (rbRatio - 1f) * 3200f).coerceIn(2200f, 9500f)
            val tint = (((rAvg + bAvg) * 0.5 - gAvg) / 128.0).toFloat().coerceIn(-0.6f, 0.6f)
            post { req.onSampled(kelvin, tint, rGain, bGain) }
        }

        private fun computeHistogramFromCenter() {
            if (viewWidth < histW || viewHeight < histH) return
            val x0 = ((viewWidth - histW) / 2).coerceAtLeast(0)
            val y0 = ((viewHeight - histH) / 2).coerceAtLeast(0)
            if (pboIds[0] != 0 && pboIds[1] != 0) {
                val readIdx = (pboWriteIdx + 1) and 1
                // Trigger async DMA readback into current write PBO
                GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, pboIds[pboWriteIdx])
                GLES30.glReadPixels(x0, y0, histW, histH, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, 0)

                if (pboPrimed) {
                    // Read previous frame's PBO without stalling the active GPU draw
                    GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, pboIds[readIdx])
                    val mapped = GLES30.glMapBufferRange(
                        GLES30.GL_PIXEL_PACK_BUFFER,
                        0,
                        histByteSize,
                        GLES30.GL_MAP_READ_BIT
                    ) as? ByteBuffer
                    if (mapped != null) {
                        mapped.order(ByteOrder.nativeOrder())
                        processHistogramBytes(mapped)
                        GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER)
                    }
                } else {
                    pboPrimed = true
                }
                GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
                pboWriteIdx = readIdx
            } else {
                sampleBuffer.position(0)
                GLES30.glReadPixels(x0, y0, histW, histH, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, sampleBuffer)
                processHistogramBytes(sampleBuffer)
            }
        }

        private fun processHistogramBytes(buffer: ByteBuffer) {
            val rBins = FloatArray(64)
            val gBins = FloatArray(64)
            val bBins = FloatArray(64)
            val lBins = FloatArray(64)
            val wfCols = 32
            val wfRows = 16
            val wfGrid = FloatArray(wfCols * wfRows)
            val vsSize = 24
            val vsGrid = FloatArray(vsSize * vsSize)

            val rowLuma = FloatArray(histH)
            var hiClip = 0
            var shClip = 0
            var lSum = 0.0
            var rSum = 0.0
            var gSum = 0.0
            var bSum = 0.0
            val total = histW * histH
            buffer.position(0)
            for (row in 0 until histH) {
                var rowSum = 0f
                for (col in 0 until histW) {
                    val r = buffer.get().toInt() and 0xFF
                    val g = buffer.get().toInt() and 0xFF
                    val b = buffer.get().toInt() and 0xFF
                    buffer.get() // alpha
                    rSum += r; gSum += g; bSum += b
                    val lumF = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val lum = lumF.toInt().coerceIn(0, 255)
                    rowSum += lumF
                    rBins[r shr 2] += 1f
                    gBins[g shr 2] += 1f
                    bBins[b shr 2] += 1f
                    lBins[lum shr 2] += 1f
                    if (lum >= 248) hiClip++
                    if (lum <= 7) shClip++
                    lSum += lum

                    // Waveform column × luma bucket (top row = bright)
                    val wfCol = (col * wfCols) / histW
                    val wfRow = (lum * (wfRows - 1)) / 255
                    wfGrid[wfRow * wfCols + wfCol] += 1f

                    // Vectorscope Cb/Cr (UV) projection centered at (0.5, 0.5)
                    val rn = r / 255f
                    val gn = g / 255f
                    val bn = b / 255f
                    val uVal = (-0.168736f * rn - 0.331264f * gn + 0.5f * bn) // -0.5..0.5
                    val vVal = (0.5f * rn - 0.418688f * gn - 0.081312f * bn) // -0.5..0.5
                    val vx = (((uVal + 0.5f) * (vsSize - 1)).toInt()).coerceIn(0, vsSize - 1)
                    val vy = (((0.5f - vVal) * (vsSize - 1)).toInt()).coerceIn(0, vsSize - 1)
                    vsGrid[vy * vsSize + vx] += 1f
                }
                rowLuma[row] = (rowSum / histW) / 255f
            }
            val (tR, tG, tB) = computeGrayWorldGains(
                (rSum / total).toFloat(),
                (gSum / total).toFloat(),
                (bSum / total).toFloat()
            )
            gwGainR = gwGainR * 0.78f + tR * 0.22f
            gwGainG = gwGainG * 0.78f + tG * 0.22f
            gwGainB = gwGainB * 0.78f + tB * 0.22f
            val flickerScore = computeFlickerScore(rowLuma)
            val maxPeak = maxOf(rBins.maxOrNull() ?: 1f, gBins.maxOrNull() ?: 1f, bBins.maxOrNull() ?: 1f, lBins.maxOrNull() ?: 1f, 1f)
            for (i in 0 until 64) {
                rBins[i] /= maxPeak
                gBins[i] /= maxPeak
                bBins[i] /= maxPeak
                lBins[i] /= maxPeak
            }
            val wfMax = (wfGrid.maxOrNull() ?: 1f).coerceAtLeast(1f)
            for (i in wfGrid.indices) wfGrid[i] = (wfGrid[i] / wfMax).coerceIn(0f, 1f)
            val vsMax = (vsGrid.maxOrNull() ?: 1f).coerceAtLeast(1f)
            for (i in vsGrid.indices) vsGrid[i] = kotlin.math.sqrt((vsGrid[i] / vsMax).coerceIn(0f, 1f))

            val hist = HistogramData(
                red = rBins,
                green = gBins,
                blue = bBins,
                luma = lBins,
                highlightClipPercent = hiClip * 100f / total,
                shadowClipPercent = shClip * 100f / total,
                avgLuma = (lSum / total / 255.0).toFloat(),
                waveformGrid = wfGrid,
                vectorscopeGrid = vsGrid,
                flickerScore = flickerScore
            )
            post { onHistogramUpdated(hist) }
        }

        private fun computeFitScale(vW: Int, vH: Int, bufAspect: Float): Pair<Float, Float> {
            return computeFitScaleForAspect(vW, vH, bufAspect)
        }

        private fun uploadCurves(curves: CurveControlPoints) {
            lastCurveHash = curves.hashCode()
            val mLut = StillGradingProcessor.sampleCurveLut(curves.master)
            val rLut = StillGradingProcessor.sampleCurveLut(curves.red)
            val gLut = StillGradingProcessor.sampleCurveLut(curves.green)
            val bLut = StillGradingProcessor.sampleCurveLut(curves.blue)
            curveBuffer.position(0)
            for (i in 0 until 256) {
                curveBuffer.put((mLut[i] * 255f).toInt().coerceIn(0, 255).toByte())
                curveBuffer.put((rLut[i] * 255f).toInt().coerceIn(0, 255).toByte())
                curveBuffer.put((gLut[i] * 255f).toInt().coerceIn(0, 255).toByte())
                curveBuffer.put((bLut[i] * 255f).toInt().coerceIn(0, 255).toByte())
            }
            curveBuffer.position(0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, curveTexId)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, 256, 1, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, curveBuffer
            )
        }

        private fun uploadLut(lut: LutProfile?) {
            if (lut == null) {
                hasLut = false
                return
            }
            val size = lut.size
            val bytes = ByteBuffer.allocateDirect(size * size * size * 3)
            for (v in lut.data) {
                bytes.put((v.coerceIn(0f, 1f) * 255f).toInt().toByte())
            }
            bytes.position(0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_3D, lutTexId)
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage3D(
                GLES30.GL_TEXTURE_3D, 0, GLES30.GL_RGB,
                size, size, size, 0,
                GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, bytes
            )
            hasLut = true
        }

        private fun hueSatToRgb(hueDeg: Float, sat: Float): Triple<Float, Float, Float> {
            val rad = Math.toRadians(hueDeg.toDouble())
            val r = (0.5 + 0.5 * cos(rad)) * sat
            val g = (0.5 + 0.5 * cos(rad - 2.094)) * sat
            val b = (0.5 + 0.5 * cos(rad + 2.094)) * sat
            return Triple(r.toFloat(), g.toFloat(), b.toFloat())
        }

        private fun cacheUniformLocations() {
            val names = listOf(
                "uCameraTex", "uCurveTex", "uLutTex", "uHasLut", "uLutIntensity",
                "uTexelSize", "uTime", "uTexMatrix", "uFitScale", "uCropScale",
                "uExposureEv", "uShadowBoost", "uWarmth", "uTint", "uSkinProtect",
                "uGrayWorld", "uGrayWorldGains", "uAutoDistortK1",
                "uContrast", "uHighlights", "uShadows", "uWhites", "uBlacks",
                "uGamma", "uMidtones", "uFade", "uRolloff", "uCurveStrength", "uLogProfile",
                "uSaturation", "uVibrance", "uHueShift", "uRgbBalance", "uHasChannelMix",
                "uMixRowR", "uMixRowG", "uMixRowB", "uMonoMix", "uBwFilter", "uColorDensity",
                "uShadowWheel", "uMidtoneWheel", "uHighlightWheel",
                "uSplitShadow", "uSplitHighlight", "uSplitBalance",
                "uHasHsl", "uHslBands", "uSkyBoost", "uFoliageBoost",
                "uSharpen", "uClarity", "uDehaze", "uVignette", "uVignetteFeather", "uVignetteRound",
                "uGrainAmount", "uGrainSize", "uBloom", "uGlow", "uHalation",
                "uAnamorphicFlare", "uStarburst", "uTiltShift", "uRadialBlur",
                "uKaleidoscope", "uMirrorMode", "uLightLeak", "uCrtScanlines",
                "uPixelate", "uNeonEdge", "uThermal", "uNightVision",
                "uDistortion", "uGlitch", "uDuotone", "uPosterize", "uSolarize",
                "uVhsBleed", "uHalftone", "uCrosshatch", "uPrismSplit",
                "uOilPaint", "uEmboss", "uTritone", "uRaindrop", "uSwirlyBokeh",
                "uChromaticAb", "uFilmStock",
                "uShowBeforeAfter", "uSplitPos", "uPeakingStrength", "uPeakingThreshold",
                "uPeakingColor", "uZebraEnable", "uZebraThreshold", "uZebraSkin", "uFalseColor",
                "uClipping", "uDocEdge", "uAebPreview", "uGlareWarn"
            )
            names.forEach { uniformLocs[it] = GLES30.glGetUniformLocation(program, it) }
        }

        private fun u(name: String): Int = uniformLocs[name] ?: -1

        private fun ensureTemporalFbos(vW: Int, vH: Int) {
            // Half-resolution FBO keeps temporal trails fast and RAM-light on MT6769.
            val tw = (vW / 2).coerceAtLeast(160)
            val th = (vH / 2).coerceAtLeast(160)
            if (tw == fboWidth && th == fboHeight && currFbo != 0 && histFbos[0] != 0) return
            if (currFbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(currFbo), 0)
            if (currTex != 0) GLES30.glDeleteTextures(1, intArrayOf(currTex), 0)
            if (histFbos[0] != 0) GLES30.glDeleteFramebuffers(2, histFbos, 0)
            if (histTexs[0] != 0) GLES30.glDeleteTextures(2, histTexs, 0)

            val fbos = IntArray(3)
            val texs = IntArray(3)
            GLES30.glGenFramebuffers(3, fbos, 0)
            GLES30.glGenTextures(3, texs, 0)
            for (i in 0 until 3) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texs[i])
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexImage2D(
                    GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, tw, th, 0,
                    GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null
                )
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[i])
                GLES30.glFramebufferTexture2D(
                    GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                    GLES30.GL_TEXTURE_2D, texs[i], 0
                )
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            currFbo = fbos[0]; currTex = texs[0]
            histFbos[0] = fbos[1]; histTexs[0] = texs[1]
            histFbos[1] = fbos[2]; histTexs[1] = texs[2]
            fboWidth = tw
            fboHeight = th
            histPrimed = false
        }

        private fun createProgram(vsSource: String, fsSource: String): Int {
            val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSource)
            val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSource)
            if (vs == 0 || fs == 0) {
                if (vs != 0) GLES30.glDeleteShader(vs)
                if (fs != 0) GLES30.glDeleteShader(fs)
                return 0
            }
            val p = GLES30.glCreateProgram()
            GLES30.glAttachShader(p, vs)
            GLES30.glAttachShader(p, fs)
            GLES30.glLinkProgram(p)
            GLES30.glDeleteShader(vs)
            GLES30.glDeleteShader(fs)
            val status = IntArray(1)
            GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                Log.e(TAG, "Program link error: ${GLES30.glGetProgramInfoLog(p)}")
                GLES30.glDeleteProgram(p)
                return 0
            }
            return p
        }

        private fun compileShader(type: Int, src: String): Int {
            val shader = GLES30.glCreateShader(type)
            GLES30.glShaderSource(shader, src)
            GLES30.glCompileShader(shader)
            val status = IntArray(1)
            GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                Log.e(TAG, "Shader compile error: ${GLES30.glGetShaderInfoLog(shader)}")
                GLES30.glDeleteShader(shader)
                return 0
            }
            return shader
        }
    }

    companion object {
        private const val TAG = "CameraGlSurfaceView"

        /**
         * Detects horizontal rolling-shutter AC banding (typically 50Hz/60Hz LED/fluorescent flicker)
         * from per-row average luma values (0..1). Detrends linear gradient, then checks the
         * strongest sinusoidal DFT component in 4..12 cycles per frame relative to total energy.
         * Returns a score in 0..1 where >= 0.42 indicates strong periodic banding.
         */
        internal fun computeFlickerScore(rowLuma: FloatArray): Float {
            val n = rowLuma.size
            if (n < 16) return 0f

            // Remove linear trend (mean + slope) so sky-to-ground gradients don't trigger false alarms.
            val meanX = (n - 1) * 0.5
            var meanY = 0.0
            for (i in 0 until n) meanY += rowLuma[i]
            meanY /= n
            var sxx = 0.0
            var sxy = 0.0
            for (i in 0 until n) {
                val dx = i - meanX
                sxx += dx * dx
                sxy += dx * (rowLuma[i] - meanY)
            }
            val slope = if (sxx > 1e-9) sxy / sxx else 0.0
            val residual = DoubleArray(n)
            var energy = 0.0
            for (i in 0 until n) {
                val v = (rowLuma[i] - (meanY + slope * (i - meanX)))
                residual[i] = v
                energy += v * v
            }
            val rms = kotlin.math.sqrt(energy / n)
            if (rms < 0.012) return 0f // Ignore flat/noise-floor frames

            var peakMag = 0.0
            val twoPiOverN = (2.0 * Math.PI) / n
            val maxK = minOf(12, n / 3)
            for (k in 4..maxK) {
                var re = 0.0
                var im = 0.0
                for (i in 0 until n) {
                    val angle = twoPiOverN * k * i
                    re += residual[i] * cos(angle)
                    im -= residual[i] * sin(angle)
                }
                val mag = kotlin.math.hypot(re, im) * 2.0 / n
                if (mag > peakMag) peakMag = mag
            }
            // Ratio of sinusoidal amplitude to RMS (pure sine = sqrt(2) ≈ 1.414) + minimum contrast gate.
            val concentration = (peakMag / (rms * 1.414)).coerceIn(0.0, 1.0)
            val ampFactor = ((peakMag - 0.012) / 0.055).coerceIn(0.0, 1.0)
            return (concentration * (0.45 + 0.55 * ampFactor)).toFloat().coerceIn(0f, 1f)
        }

        /**
         * Computes bounded Auto Gray-World RGB inverse multipliers to stabilize color cast
         * without aggressively crushing intentionally monochrome or low-light frames.
         */
        internal fun computeFitScaleForAspect(vW: Int, vH: Int, bufAspect: Float): Pair<Float, Float> {
            if (bufAspect <= 0.01f || vW <= 0 || vH <= 0) return 1f to 1f
            val viewAspect = vW.toFloat() / vH.toFloat()
            return if (viewAspect < bufAspect) {
                1f to (viewAspect / bufAspect).coerceIn(0.1f, 1f)
            } else {
                (bufAspect / viewAspect).coerceIn(0.1f, 1f) to 1f
            }
        }

        internal fun computeGrayWorldGains(rAvg: Float, gAvg: Float, bAvg: Float): Triple<Float, Float, Float> {
            val mean = (rAvg + gAvg + bAvg) / 3f
            if (mean < 12f) return Triple(1f, 1f, 1f)
            val gr = (mean / rAvg.coerceAtLeast(8f)).coerceIn(0.75f, 1.35f)
            val gg = (mean / gAvg.coerceAtLeast(8f)).coerceIn(0.75f, 1.35f)
            val gb = (mean / bAvg.coerceAtLeast(8f)).coerceIn(0.75f, 1.35f)
            return Triple(gr, gg, gb)
        }
    }
}
