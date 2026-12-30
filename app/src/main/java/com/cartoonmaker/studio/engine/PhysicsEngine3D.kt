package com.cartoonmaker.studio.engine

import com.cartoonmaker.studio.model.BakedPhysicsFrame
import com.cartoonmaker.studio.model.LiquidMode
import com.cartoonmaker.studio.model.PhysicsMode
import com.cartoonmaker.studio.model.SceneObject
import com.cartoonmaker.studio.model.StudioProject
import com.cartoonmaker.studio.model.Vec3
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pure Kotlin deterministic 30fps 3D physics solver matching cannon-es behavior:
 * Static colliders, Kinematic keyframed vehicles, Dynamic chain-reaction balls,
 * and Liquid Zones (Float buoyancy / Sink drag).
 */
object PhysicsEngine3D {

    private data class DynamicBody(
        val objectId: String,
        var x: Float, var y: Float, var z: Float,
        var vx: Float = 0f, var vy: Float = 0f, var vz: Float = 0f,
        var rx: Float = 0f, var ry: Float = 0f, var rz: Float = 0f,
        val radius: Float = 0.65f,
        val mass: Float = 1.5f,
        val bounce: Float = 0.65f,
        val friction: Float = 0.35f,
        val frames: MutableList<BakedPhysicsFrame> = mutableListOf()
    )

    fun bakeProjectPhysics(project: StudioProject, fps: Int = 30): StudioProject {
        val dt = 1f / fps
        val totalSteps = (project.durationSec * fps).toInt().coerceIn(30, 36000)

        val dynamicBodies = project.objects
            .filter { it.physics.mode == PhysicsMode.DYNAMIC_BALLS }
            .map { obj ->
                DynamicBody(
                    objectId = obj.id,
                    x = obj.pos.x, y = obj.pos.y.coerceAtLeast(0.6f), z = obj.pos.z,
                    rx = obj.rotDeg.x, ry = obj.rotDeg.y, rz = obj.rotDeg.z,
                    mass = obj.physics.mass.coerceAtLeast(0.2f),
                    bounce = obj.physics.bounce.coerceIn(0f, 1f),
                    friction = obj.physics.friction.coerceIn(0f, 1f)
                )
            }

        if (dynamicBodies.isEmpty()) return project

        val kinematicObjects = project.objects.filter { it.physics.mode == PhysicsMode.KINEMATIC }
        val liquidZones = project.objects.filter { it.physics.mode == PhysicsMode.LIQUID }

        for (step in 0..totalSteps) {
            val t = step * dt

            // Sample kinematic vehicle positions
            val kinematicPos = kinematicObjects.map { obj ->
                val cur = KeyframeEvaluator.evaluateObject(obj, t).pos
                val prev = KeyframeEvaluator.evaluateObject(obj, (t - dt).coerceAtLeast(0f)).pos
                Triple(cur, Vec3((cur.x - prev.x) / dt, (cur.y - prev.y) / dt, (cur.z - prev.z) / dt), 1.45f)
            }

            // Integrate dynamic bodies
            for (b in dynamicBodies) {
                b.vy -= 9.81f * dt

                // Liquid zone buoyancy or heavy sink drag
                for (liq in liquidZones) {
                    val dx = abs(b.x - liq.pos.x)
                    val dz = abs(b.z - liq.pos.z)
                    if (dx < 2.25f * liq.scale.x && dz < 2.25f * liq.scale.z && b.y < liq.pos.y + 0.8f) {
                        if (liq.physics.liquidMode == LiquidMode.FLOAT) {
                            b.vy += 15.5f * dt
                            b.vx *= (1f - 2.2f * dt).coerceAtLeast(0.5f)
                            b.vy *= (1f - 3.0f * dt).coerceAtLeast(0.5f)
                            b.vz *= (1f - 2.2f * dt).coerceAtLeast(0.5f)
                        } else {
                            b.vx *= (1f - 4.0f * dt).coerceAtLeast(0.4f)
                            b.vy *= (1f - 4.0f * dt).coerceAtLeast(0.4f)
                            b.vz *= (1f - 4.0f * dt).coerceAtLeast(0.4f)
                        }
                    }
                }

                b.x += b.vx * dt
                b.y += b.vy * dt
                b.z += b.vz * dt

                // Ground / Static track plane collision
                if (b.y < b.radius) {
                    b.y = b.radius
                    if (b.vy < 0f) b.vy = -b.vy * b.bounce
                    val damp = (1f - b.friction * 4f * dt).coerceIn(0.6f, 0.995f)
                    b.vx *= damp
                    b.vz *= damp
                }

                // Kinematic vehicle push impulses
                for ((kPos, kVel, kRad) in kinematicPos) {
                    val dx = b.x - kPos.x
                    val dy = b.y - (kPos.y + 0.7f)
                    val dz = b.z - kPos.z
                    val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)
                    val minDist = b.radius + kRad
                    if (dist < minDist) {
                        val nx = dx / dist; val ny = dy / dist; val nz = dz / dist
                        val pen = minDist - dist
                        b.x += nx * pen; b.y += ny * pen; b.z += nz * pen
                        b.vx += nx * 4.5f + kVel.x * 0.85f
                        b.vy += abs(ny) * 2.5f + 1.2f
                        b.vz += nz * 4.5f + kVel.z * 0.85f
                    }
                }

                b.rx += b.vz * dt * 80f
                b.rz -= b.vx * dt * 80f
            }

            // Ball-to-ball chain reaction collisions
            for (i in dynamicBodies.indices) {
                for (j in i + 1 until dynamicBodies.size) {
                    val a = dynamicBodies[i]
                    val b = dynamicBodies[j]
                    val dx = b.x - a.x; val dy = b.y - a.y; val dz = b.z - a.z
                    val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)
                    val minDist = a.radius + b.radius
                    if (dist < minDist) {
                        val nx = dx / dist; val ny = dy / dist; val nz = dz / dist
                        val pen = (minDist - dist) * 0.5f
                        a.x -= nx * pen; a.y -= ny * pen; a.z -= nz * pen
                        b.x += nx * pen; b.y += ny * pen; b.z += nz * pen
                        val rvx = b.vx - a.vx; val rvy = b.vy - a.vy; val rvz = b.vz - a.vz
                        val velAlongNormal = rvx * nx + rvy * ny + rvz * nz
                        if (velAlongNormal < 0f) {
                            val e = (a.bounce + b.bounce) * 0.5f
                            val imp = -(1f + e) * velAlongNormal / (1f / a.mass + 1f / b.mass)
                            a.vx -= (imp / a.mass) * nx; a.vy -= (imp / a.mass) * ny; a.vz -= (imp / a.mass) * nz
                            b.vx += (imp / b.mass) * nx; b.vy += (imp / b.mass) * ny; b.vz += (imp / b.mass) * nz
                        }
                    }
                }
            }

            for (b in dynamicBodies) {
                b.frames.add(BakedPhysicsFrame(t, Vec3(b.x, b.y, b.z), Vec3(b.rx, b.ry, b.rz)))
            }
        }

        val bakedMap = dynamicBodies.associate { it.objectId to it.frames.toList() }
        val updatedObjects = project.objects.map { obj ->
            val baked = bakedMap[obj.id]
            if (baked != null) obj.copy(bakedPhysics = baked) else obj
        }
        return project.copy(objects = updatedObjects)
    }

    fun clearBakedPhysics(project: StudioProject): StudioProject {
        return project.copy(objects = project.objects.map { it.copy(bakedPhysics = emptyList()) })
    }
}
