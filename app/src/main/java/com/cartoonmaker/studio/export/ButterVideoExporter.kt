package com.cartoonmaker.studio.export

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import com.cartoonmaker.studio.audio.AudioMixerEngine
import com.cartoonmaker.studio.audio.ProceduralSfxSynth
import com.cartoonmaker.studio.engine.StudioRenderer
import com.cartoonmaker.studio.model.AspectRatioMode
import com.cartoonmaker.studio.model.ExportSettings
import com.cartoonmaker.studio.model.StudioProject
import com.cartoonmaker.studio.storage.PermanentStorageManager
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

data class ExportProgress(
    val percent: Int,
    val currentFrame: Int,
    val totalFrames: Int,
    val etaSeconds: Int,
    val statusText: String
)

/**
 * Pure native Android "Butter Export" hardware H.264 + AAC MP4 exporter.
 * Renders OpenGL ES 3.0 frames deterministically to an offscreen EGL14 Surface
 * connected directly to MediaCodec (always full quality even when Lite Mode is enabled)
 * and saves permanently into Android/data/com.cartoonmaker.studio/files/exports/.
 */
class ButterVideoExporter(
    private val storage: PermanentStorageManager,
    private val audioMixer: AudioMixerEngine
) {
    private val cancelled = AtomicBoolean(false)
    private val stopAndSaveEarly = AtomicBoolean(false)

    fun cancel() { cancelled.set(true) }
    fun stopAndSave() { stopAndSaveEarly.set(true) }

    fun exportMp4(
        project: StudioProject,
        settings: ExportSettings,
        onProgress: (ExportProgress) -> Unit
    ): Result<File> = runCatching {
        cancelled.set(false)
        stopAndSaveEarly.set(false)

        val (width, height) = computeDimensions(settings)
        val fps = settings.fps.coerceIn(24, 60)
        val startSec = settings.startSec.coerceAtLeast(0f)
        val endSec = settings.endSec.coerceAtLeast(startSec + 0.5f)
        val totalFrames = ((endSec - startSec) * fps).toInt().coerceAtLeast(1)

        val safeName = project.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val outFile = File(storage.exportsDir, "${safeName}_${width}x${height}_${fps}fps_${System.currentTimeMillis()}.mp4")

        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (width * height * fps * 0.16f).toInt().coerceIn(1_500_000, 18_000_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val videoEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = videoEncoder.createInputSurface()
        videoEncoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrackIdx = -1
        var muxerStarted = false

        // Initialize Offscreen EGL14 context bound to MediaCodec inputSurface
        val eglDisplay: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(eglDisplay, version, 0, version, 1)
        val attribList = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_RENDERABLE_TYPE, 0x0040, // EGL_OPENGL_ES3_BIT_KHR
            0x3142, 1, // EGL_RECORDABLE_ANDROID
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)
        val eglContext: EGLContext = EGL14.eglCreateContext(
            eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0
        )
        val eglSurface: EGLSurface = EGL14.eglCreateWindowSurface(
            eglDisplay, configs[0], inputSurface, intArrayOf(EGL14.EGL_NONE), 0
        )
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)

        val renderer = StudioRenderer(storage).apply {
            exportModeOverrideFullQuality = true
            initGlResources()
        }

        val bufferInfo = MediaCodec.BufferInfo()
        val startMs = System.currentTimeMillis()
        val dt = 1f / fps

        try {
            for (frame in 0 until totalFrames) {
                if (cancelled.get()) {
                    outFile.delete()
                    error("Export cancelled by user")
                }
                if (stopAndSaveEarly.get() && frame > 10) break

                val t = startSec + frame * dt
                renderer.renderScene(project, t, width, height, dt)
                val ptsNs = (frame * 1_000_000_000L) / fps
                EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, ptsNs)
                EGL14.eglSwapBuffers(eglDisplay, eglSurface)

                drainEncoder(videoEncoder, bufferInfo, muxer, { track ->
                    videoTrackIdx = track
                    if (!muxerStarted) {
                        muxer.start()
                        muxerStarted = true
                    }
                }, { videoTrackIdx }, false)

                val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000f).coerceAtLeast(0.1f)
                val fpsRate = (frame + 1) / elapsedSec
                val eta = ((totalFrames - frame - 1) / fpsRate).toInt().coerceAtLeast(0)
                onProgress(
                    ExportProgress(
                        percent = ((frame + 1) * 100 / totalFrames).coerceIn(0, 99),
                        currentFrame = frame + 1,
                        totalFrames = totalFrames,
                        etaSeconds = eta,
                        statusText = "Rendering frame ${frame + 1} / $totalFrames"
                    )
                )
            }

            videoEncoder.signalEndOfInputStream()
            drainEncoder(videoEncoder, bufferInfo, muxer, { track ->
                videoTrackIdx = track
                if (!muxerStarted) {
                    muxer.start()
                    muxerStarted = true
                }
            }, { videoTrackIdx }, true)

            if (settings.includeAudio) {
                onProgress(ExportProgress(99, totalFrames, totalFrames, 0, "Saving companion WAV audio mix..."))
                audioMixer.exportProjectWav(project, startSec, endSec)
            }

            onProgress(ExportProgress(100, totalFrames, totalFrames, 0, "Export complete!"))
        } finally {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
            EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
            videoEncoder.stop()
            videoEncoder.release()
            inputSurface.release()
            if (muxerStarted) muxer.stop()
            muxer.release()
        }

        outFile
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        info: MediaCodec.BufferInfo,
        muxer: MediaMuxer,
        onFormatChanged: (Int) -> Unit,
        getTrackIdx: () -> Int,
        endOfStream: Boolean
    ) {
        while (true) {
            val status = encoder.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)
            when {
                status == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val track = muxer.addTrack(encoder.outputFormat)
                    onFormatChanged(track)
                }
                status >= 0 -> {
                    val data = encoder.getOutputBuffer(status)
                    if (data != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                        val track = getTrackIdx()
                        if (track >= 0) {
                            data.position(info.offset)
                            data.limit(info.offset + info.size)
                            muxer.writeSampleData(track, data, info)
                        }
                    }
                    encoder.releaseOutputBuffer(status, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun computeDimensions(settings: ExportSettings): Pair<Int, Int> {
        val shortEdge = settings.quality.shortEdge
        val longEdge = ((shortEdge * 16) / 9) and -2
        return if (settings.ratio == AspectRatioMode.LANDSCAPE_16_9) {
            longEdge to (shortEdge and -2)
        } else {
            (shortEdge and -2) to longEdge
        }
    }
}
