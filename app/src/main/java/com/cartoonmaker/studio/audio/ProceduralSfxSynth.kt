package com.cartoonmaker.studio.audio

import com.cartoonmaker.studio.model.BuiltInSfxType
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin 44.1kHz mono float DSP synthesizer for all 18 built-in cartoon SFX.
 */
object ProceduralSfxSynth {
    const val SAMPLE_RATE = 44100

    fun synthesize(type: BuiltInSfxType): FloatArray {
        val rng = Random(type.ordinal * 997 + 13)
        return when (type) {
            BuiltInSfxType.NONE -> FloatArray(0)
            BuiltInSfxType.WHOOSH -> gen(0.45f) { t, d ->
                val env = sin((t / d) * PI).toFloat()
                val noise = (rng.nextFloat() * 2f - 1f) * 0.45f
                val sweep = sin(2.0 * PI * (180.0 + 620.0 * (t / d)) * t).toFloat() * 0.35f
                (noise + sweep) * env
            }
            BuiltInSfxType.DROP_THUD -> gen(0.32f) { t, _ ->
                val freq = 150.0 * exp(-t * 14.0) + 42.0
                sin(2.0 * PI * freq * t).toFloat() * exp(-t * 11.0).toFloat() * 0.9f
            }
            BuiltInSfxType.POP -> gen(0.14f) { t, d ->
                val freq = 260.0 + 780.0 * (t / d)
                sin(2.0 * PI * freq * t).toFloat() * exp(-t * 22.0).toFloat() * 0.85f
            }
            BuiltInSfxType.SHUTTER_UP -> gen(0.55f) { t, d ->
                val rattle = sin(2.0 * PI * 32.0 * t).toFloat()
                val noise = (rng.nextFloat() * 2f - 1f) * 0.35f
                val pitch = sin(2.0 * PI * (120.0 + 260.0 * (t / d)) * t).toFloat() * 0.3f
                (noise * (0.6f + 0.4f * rattle) + pitch) * sin((t / d) * PI).toFloat()
            }
            BuiltInSfxType.CUBE_SMASH -> gen(0.42f) { t, _ ->
                val click = sin(2.0 * PI * (480.0 + 220.0 * sin(t * 40.0)) * t).toFloat()
                val noise = (rng.nextFloat() * 2f - 1f) * 0.6f
                (click * 0.5f + noise) * exp(-t * 9.5).toFloat()
            }
            BuiltInSfxType.PAINT_SPLASH -> gen(0.48f) { t, _ ->
                val bloop = sin(2.0 * PI * (280.0 + 420.0 * exp(-t * 12.0)) * t).toFloat() * 0.4f
                val splash = (rng.nextFloat() * 2f - 1f) * 0.55f
                (bloop + splash) * exp(-t * 6.5).toFloat()
            }
            BuiltInSfxType.BOING -> gen(0.52f) { t, _ ->
                val freq = 180.0 + 290.0 * (1.0 - exp(-t * 8.0)) + 90.0 * sin(2.0 * PI * 14.0 * t)
                sin(2.0 * PI * freq * t).toFloat() * exp(-t * 4.5).toFloat() * 0.85f
            }
            BuiltInSfxType.BONK -> gen(0.24f) { t, _ ->
                val freq = 220.0 * exp(-t * 9.0) + 110.0
                sin(2.0 * PI * freq * t).toFloat() * exp(-t * 14.0).toFloat() * 0.9f
            }
            BuiltInSfxType.TIRE_ROLL -> gen(0.65f) { t, d ->
                val rumble = sin(2.0 * PI * 68.0 * t).toFloat() * 0.4f + (rng.nextFloat() * 2f - 1f) * 0.25f
                rumble * sin((t / d) * PI).toFloat()
            }
            BuiltInSfxType.EGG_SHAKE -> gen(0.36f) { t, _ ->
                val pulse = if (((t * 18).toInt() % 2) == 0) 1f else 0.15f
                (rng.nextFloat() * 2f - 1f) * 0.5f * pulse * exp(-t * 4.0).toFloat()
            }
            BuiltInSfxType.EGG_CRACK -> gen(0.22f) { t, _ ->
                val snap = (rng.nextFloat() * 2f - 1f) * exp(-t * 28.0).toFloat()
                val pop = sin(2.0 * PI * 920.0 * t).toFloat() * exp(-t * 18.0).toFloat() * 0.5f
                (snap + pop) * 0.9f
            }
            BuiltInSfxType.SPARKLE_CHIME -> gen(0.65f) { t, _ ->
                val c1 = sin(2.0 * PI * 1046.5 * t)
                val c2 = sin(2.0 * PI * 1318.5 * t)
                val c3 = sin(2.0 * PI * 1568.0 * t)
                val c4 = sin(2.0 * PI * 2093.0 * t)
                ((c1 + c2 + c3 + c4) * 0.25 * exp(-t * 4.2)).toFloat()
            }
            BuiltInSfxType.KEY_TURN -> gen(0.18f) { t, _ ->
                val f = if (t < 0.08f) 1400.0 else 1950.0
                sin(2.0 * PI * f * t).toFloat() * exp(-t * 20.0).toFloat() * 0.7f
            }
            BuiltInSfxType.DOOR_OPEN -> gen(0.45f) { t, _ ->
                val creak = sin(2.0 * PI * (320.0 + 180.0 * t) * t).toFloat() * 0.35f
                val thump = if (t > 0.30f) sin(2.0 * PI * 95.0 * (t - 0.30f)).toFloat() * exp(-(t - 0.30f) * 18.0).toFloat() else 0f
                (creak * exp(-t * 3.0).toFloat() + thump * 0.8f)
            }
            BuiltInSfxType.CONFETTI_YAY -> gen(0.75f) { t, _ ->
                val note = when {
                    t < 0.16f -> 523.25
                    t < 0.32f -> 659.25
                    t < 0.48f -> 783.99
                    else -> 1046.50
                }
                (sin(2.0 * PI * note * t) * 0.5 + sin(2.0 * PI * note * 1.5 * t) * 0.25).toFloat() * exp(-t * 2.2).toFloat()
            }
            BuiltInSfxType.CAR_ZOOM -> gen(0.65f) { t, d ->
                val norm = t / d
                val freq = 95.0 + 360.0 * sin(norm * PI)
                (sin(2.0 * PI * freq * t) * 0.5 + sin(2.0 * PI * freq * 2.0 * t) * 0.25).toFloat() * sin(norm * PI).toFloat()
            }
            BuiltInSfxType.HORN_BEEP -> gen(0.46f) { t, _ ->
                val gate = if ((t in 0.0f..0.16f) || (t in 0.24f..0.42f)) 1f else 0f
                (sin(2.0 * PI * 440.0 * t) * 0.45 + sin(2.0 * PI * 554.37 * t) * 0.35).toFloat() * gate
            }
            BuiltInSfxType.SIREN_SHORT -> gen(0.70f) { t, _ ->
                val freq = 680.0 + 260.0 * sin(2.0 * PI * 3.2 * t)
                sin(2.0 * PI * freq * t).toFloat() * 0.55f * exp(-t * 1.2).toFloat()
            }
        }
    }

    private inline fun gen(durationSec: Float, block: (t: Float, dur: Float) -> Float): FloatArray {
        val count = (SAMPLE_RATE * durationSec).toInt().coerceAtLeast(1)
        return FloatArray(count) { i ->
            block(i.toFloat() / SAMPLE_RATE, durationSec).coerceIn(-1f, 1f)
        }
    }
}
