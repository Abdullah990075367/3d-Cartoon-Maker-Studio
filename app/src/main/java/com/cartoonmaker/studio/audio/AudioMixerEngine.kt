package com.cartoonmaker.studio.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.cartoonmaker.studio.model.BuiltInSfxType
import com.cartoonmaker.studio.model.StudioProject
import com.cartoonmaker.studio.storage.PermanentStorageManager
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.tanh

/**
 * Pure native Android AudioTrack preview + 3-Track SFX Timeline offline mixer & WAV exporter.
 */
class AudioMixerEngine(private val storage: PermanentStorageManager) {

    fun playBuiltInSfxAsync(type: BuiltInSfxType, volume: Float = 0.85f) {
        if (type == BuiltInSfxType.NONE) return
        Thread {
            val mono = ProceduralSfxSynth.synthesize(type)
            val pcm = ShortArray(mono.size) { i ->
                (mono[i] * volume * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            }
            playPcmMono(pcm)
        }.start()
    }

    private fun playPcmMono(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        val minBuf = AudioTrack.getMinBufferSize(
            ProceduralSfxSynth.SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(pcm.size * 2)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(ProceduralSfxSynth.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        track.write(pcm, 0, pcm.size)
        track.play()
        try { Thread.sleep((pcm.size * 1000L / ProceduralSfxSynth.SAMPLE_RATE) + 80L) } catch (_: Exception) {}
        track.stop()
        track.release()
    }

    /**
     * Mixes all 3 audio tracks + object keyframed built-in SFX across [startSec..endSec]
     * into stereo 44.1kHz 16-bit PCM with Master Volume & Limiter.
     */
    fun mixProjectToStereoPcm(project: StudioProject, startSec: Float, endSec: Float): Pair<ShortArray, Float> {
        val sr = ProceduralSfxSynth.SAMPLE_RATE
        val duration = (endSec - startSec).coerceAtLeast(0.5f)
        val totalFrames = (duration * sr).toInt()
        val left = FloatArray(totalFrames)
        val right = FloatArray(totalFrames)

        val anySolo = project.audioTracks.any { it.solo }
        val activeTracks = project.audioTracks.filter { t ->
            if (anySolo) t.solo else !t.muted
        }.map { it.trackIndex }.toSet()

        // 1. Mix 3-track audio clips
        for (clip in project.audioClips) {
            if (clip.trackIndex !in activeTracks) continue
            val srcMono = when {
                clip.builtInSfx != null && clip.builtInSfx != BuiltInSfxType.NONE ->
                    ProceduralSfxSynth.synthesize(clip.builtInSfx)
                clip.soundId != null -> loadWavMonoIfPossible(clip.soundId)
                else -> FloatArray(0)
            }
            if (srcMono.isEmpty()) continue

            val clipStartFrame = ((clip.startSec - startSec) * sr).toInt()
            val clipFrames = (clip.durationSec * sr).toInt().coerceAtLeast(1)
            val panL = ((1f - clip.pan) * 0.5f).coerceIn(0f, 1f) * 1.414f
            val panR = ((1f + clip.pan) * 0.5f).coerceIn(0f, 1f) * 1.414f
            val pitch = clip.pitch.coerceIn(0.4f, 2.5f)
            val fadeInFrames = (clip.fadeInSec * sr).toInt()
            val fadeOutFrames = (clip.fadeOutSec * sr).toInt()

            for (i in 0 until clipFrames) {
                val outIdx = clipStartFrame + i
                if (outIdx !in 0 until totalFrames) continue
                val srcPos = (i * pitch).toInt()
                val sampleIdx = if (clip.loop) srcPos % srcMono.size else srcPos
                if (sampleIdx !in srcMono.indices) break

                var env = 1f
                if (fadeInFrames > 0 && i < fadeInFrames) env *= i.toFloat() / fadeInFrames
                if (fadeOutFrames > 0 && i > clipFrames - fadeOutFrames) {
                    env *= ((clipFrames - i).toFloat() / fadeOutFrames).coerceIn(0f, 1f)
                }
                val s = srcMono[sampleIdx] * clip.volume * env
                left[outIdx] += s * panL
                right[outIdx] += s * panR
            }
        }

        // 2. Mix keyframed object built-in SFX
        for (obj in project.objects) {
            for (kf in obj.keyframes) {
                if (kf.sfxType == BuiltInSfxType.NONE) continue
                val src = ProceduralSfxSynth.synthesize(kf.sfxType)
                val startFrame = ((kf.timeSec - startSec) * sr).toInt()
                for (i in src.indices) {
                    val outIdx = startFrame + i
                    if (outIdx in 0 until totalFrames) {
                        val s = src[i] * kf.sfxVolume
                        left[outIdx] += s
                        right[outIdx] += s
                    }
                }
            }
        }

        // 3. Master Bus + Soft-Clipping Limiter + Peak Meter
        val stereo = ShortArray(totalFrames * 2)
        var peak = 0f
        for (i in 0 until totalFrames) {
            var l = left[i] * project.masterVolume
            var r = right[i] * project.masterVolume
            if (project.limiterEnabled) {
                l = tanh(l.toDouble()).toFloat()
                r = tanh(r.toDouble()).toFloat()
            } else {
                l = l.coerceIn(-1f, 1f)
                r = r.coerceIn(-1f, 1f)
            }
            peak = maxOf(peak, abs(l), abs(r))
            stereo[i * 2] = (l * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            stereo[i * 2 + 1] = (r * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
        return stereo to peak
    }

    fun exportProjectWav(project: StudioProject, startSec: Float, endSec: Float): File {
        val (stereo, _) = mixProjectToStereoPcm(project, startSec, endSec)
        val safeName = project.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val outFile = File(storage.exportsDir, "${safeName}_audio_${System.currentTimeMillis()}.wav")
        writeStereoWav(outFile, stereo, ProceduralSfxSynth.SAMPLE_RATE)
        return outFile
    }

    private fun loadWavMonoIfPossible(soundId: String): FloatArray {
        val item = storage.listSoundBank().firstOrNull { it.id == soundId } ?: return FloatArray(0)
        val file = storage.resolvePermanentFile(item.relativePath)
        if (!file.exists()) return FloatArray(0)
        val bytes = file.readBytes()
        if (file.extension.lowercase() == "wav" && bytes.size > 44) {
            val count = (bytes.size - 44) / 2
            val bb = ByteBuffer.wrap(bytes, 44, count * 2).order(ByteOrder.LITTLE_ENDIAN)
            return FloatArray(count) { bb.short / 32768f }
        }
        return ProceduralSfxSynth.synthesize(BuiltInSfxType.POP)
    }

    private fun writeStereoWav(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(2) // Stereo
        header.putInt(sampleRate)
        header.putInt(sampleRate * 4)
        header.putShort(4)
        header.putShort(16)
        header.put("data".toByteArray())
        header.putInt(dataSize)

        val body = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) body.putShort(s)

        FileOutputStream(file).use { fos ->
            fos.write(header.array())
            fos.write(body.array())
        }
    }
}
