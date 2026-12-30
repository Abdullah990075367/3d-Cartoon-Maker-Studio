package com.cartoonmaker.studio.engine

import android.opengl.GLES30
import com.cartoonmaker.studio.model.FxType
import com.cartoonmaker.studio.model.Vec3
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class Particle3D(
    var x: Float, var y: Float, var z: Float,
    var vx: Float, var vy: Float, var vz: Float,
    var r: Float, var g: Float, var b: Float, var a: Float,
    var size: Float,
    var age: Float,
    var life: Float,
    var gravity: Float
)

class ParticleSystem3D {
    private val particles = ArrayList<Particle3D>(512)
    private val confettiPalette = arrayOf(
        floatArrayOf(0.95f, 0.25f, 0.25f),
        floatArrayOf(0.15f, 0.80f, 0.35f),
        floatArrayOf(0.20f, 0.55f, 0.98f),
        floatArrayOf(0.98f, 0.82f, 0.12f),
        floatArrayOf(0.75f, 0.35f, 0.96f)
    )

    fun emitBurst(
        type: FxType,
        origin: Vec3,
        colorRgb: FloatArray,
        power: Float,
        size: Float,
        duration: Float,
        seed: Int = System.nanoTime().toInt()
    ) {
        if (type == FxType.NONE) return
        val rng = Random(seed)
        val count = when (type) {
            FxType.SMOKE -> 28
            FxType.SPARKLES -> 36
            FxType.CONFETTI -> 48
            FxType.DUST -> 16
            FxType.NONE -> 0
        }
        for (i in 0 until count) {
            val angle = rng.nextFloat() * 6.28318f
            val speed = (0.8f + rng.nextFloat() * 2.4f) * power
            val vy = when (type) {
                FxType.SMOKE -> (0.8f + rng.nextFloat() * 1.6f) * power
                FxType.SPARKLES -> (1.2f + rng.nextFloat() * 2.5f) * power
                FxType.CONFETTI -> (2.2f + rng.nextFloat() * 3.0f) * power
                FxType.DUST -> (0.3f + rng.nextFloat() * 0.8f) * power
                FxType.NONE -> 0f
            }
            val col = if (type == FxType.CONFETTI) confettiPalette[i % confettiPalette.size] else colorRgb
            val grav = when (type) {
                FxType.SMOKE -> -0.35f
                FxType.SPARKLES -> 1.8f
                FxType.CONFETTI -> 3.6f
                FxType.DUST -> 0.5f
                FxType.NONE -> 0f
            }
            particles.add(
                Particle3D(
                    x = origin.x + (rng.nextFloat() - 0.5f) * 0.35f,
                    y = origin.y + (rng.nextFloat() - 0.5f) * 0.25f,
                    z = origin.z + (rng.nextFloat() - 0.5f) * 0.35f,
                    vx = cos(angle) * speed,
                    vy = vy,
                    vz = sin(angle) * speed,
                    r = col[0], g = col[1], b = col[2], a = 1f,
                    size = (0.7f + rng.nextFloat() * 0.8f) * size,
                    age = 0f,
                    life = (0.5f + rng.nextFloat() * 0.5f) * duration.coerceAtLeast(0.25f),
                    gravity = grav
                )
            )
        }
        if (particles.size > 900) {
            particles.subList(0, particles.size - 900).clear()
        }
    }

    fun update(dt: Float) {
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.age += dt
            if (p.age >= p.life) {
                it.remove()
                continue
            }
            p.vy -= p.gravity * dt
            p.x += p.vx * dt
            p.y = (p.y + p.vy * dt).coerceAtLeast(0.05f)
            p.z += p.vz * dt
            p.a = (1f - (p.age / p.life)).coerceIn(0f, 1f)
        }
    }

    fun draw(shader: ShaderProgram, viewProj: FloatArray) {
        if (particles.isEmpty()) return
        shader.use()
        GLES30.glUniformMatrix4fv(shader.uniform("uViewProj"), 1, false, viewProj, 0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        val floatsPerParticle = 8 // x, y, z, r, g, b, a, size
        val data = FloatArray(particles.size * floatsPerParticle)
        particles.forEachIndexed { idx, p ->
            val b = idx * 8
            data[b] = p.x; data[b + 1] = p.y; data[b + 2] = p.z
            data[b + 3] = p.r; data[b + 4] = p.g; data[b + 5] = p.b; data[b + 6] = p.a
            data[b + 7] = p.size
        }
        val fb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data)
        fb.position(0)
        val stride = 8 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, fb)
        fb.position(3)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, fb)
        fb.position(7)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, stride, fb)

        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, particles.size)

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glDisableVertexAttribArray(2)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun clear() = particles.clear()
}
