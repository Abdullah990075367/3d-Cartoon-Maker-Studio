package com.cartoonmaker.studio.engine

import com.cartoonmaker.studio.model.CameraKeyframe
import com.cartoonmaker.studio.model.EasingType
import com.cartoonmaker.studio.model.ProceduralAnimType
import com.cartoonmaker.studio.model.SceneObject
import com.cartoonmaker.studio.model.StudioProject
import com.cartoonmaker.studio.model.Vec3
import kotlin.math.abs
import kotlin.math.sin

data class EvaluatedObjectState(
    val pos: Vec3,
    val rotDeg: Vec3,
    val scale: Vec3,
    val colorRgb: FloatArray,
    val visible: Boolean,
    val eyesOpen: Boolean,
    val lightsOn: Boolean,
    val doorsOpen: Boolean,
    val wheelRotationDeg: Float
)

data class EvaluatedCameraState(
    val target: Vec3,
    val yawDeg: Float,
    val pitchDeg: Float,
    val distance: Float,
    val fovDeg: Float
)

object KeyframeEvaluator {

    fun ease(tRaw: Float, type: EasingType): Float {
        val t = tRaw.coerceIn(0f, 1f)
        return when (type) {
            EasingType.LINEAR -> t
            EasingType.SMOOTH -> t * t * (3f - 2f * t)
            EasingType.BOUNCE -> bounceOut(t)
        }
    }

    private fun bounceOut(t: Float): Float {
        val n1 = 7.5625f
        val d1 = 2.75f
        return when {
            t < 1f / d1 -> n1 * t * t
            t < 2f / d1 -> { val x = t - 1.5f / d1; n1 * x * x + 0.75f }
            t < 2.5f / d1 -> { val x = t - 2.25f / d1; n1 * x * x + 0.9375f }
            else -> { val x = t - 2.625f / d1; n1 * x * x + 0.984375f }
        }
    }

    fun evaluateObject(obj: SceneObject, timeSec: Float): EvaluatedObjectState {
        // 1. If baked physics exists for this object, use deterministic baked physics pose
        if (obj.bakedPhysics.isNotEmpty()) {
            val frames = obj.bakedPhysics
            val idx = frames.indexOfLast { it.timeSec <= timeSec }.coerceAtLeast(0)
            val a = frames[idx]
            val b = frames[(idx + 1).coerceAtMost(frames.lastIndex)]
            val f = if (b.timeSec > a.timeSec) ((timeSec - a.timeSec) / (b.timeSec - a.timeSec)).coerceIn(0f, 1f) else 0f
            return EvaluatedObjectState(
                pos = lerpVec3(a.pos, b.pos, f),
                rotDeg = lerpVec3(a.rotDeg, b.rotDeg, f),
                scale = obj.scale,
                colorRgb = hexToRgb(obj.colorHex),
                visible = obj.visible,
                eyesOpen = computeBlink(obj.eyesOpen, obj.blinkEnabled, timeSec),
                lightsOn = obj.lightsOn,
                doorsOpen = obj.doorsOpen,
                wheelRotationDeg = timeSec * obj.wheelSpeed * 35f
            )
        }

        val kfs = obj.keyframes.sortedBy { it.timeSec }
        if (kfs.isEmpty()) {
            val animPose = applyProceduralAnim(obj.pos, obj.rotDeg, obj.scale, obj.activeAnim, timeSec, 1f)
            return EvaluatedObjectState(
                pos = animPose.first,
                rotDeg = animPose.second,
                scale = animPose.third,
                colorRgb = hexToRgb(obj.colorHex),
                visible = obj.visible,
                eyesOpen = computeBlink(obj.eyesOpen, obj.blinkEnabled, timeSec),
                lightsOn = obj.lightsOn,
                doorsOpen = obj.doorsOpen,
                wheelRotationDeg = timeSec * obj.wheelSpeed * 35f
            )
        }

        val first = kfs.first()
        val last = kfs.last()
        val (k0, k1, rawT) = when {
            timeSec <= first.timeSec -> Triple(first, first, 0f)
            timeSec >= last.timeSec -> Triple(last, last, 0f)
            else -> {
                val i = kfs.indexOfLast { it.timeSec <= timeSec }.coerceAtLeast(0)
                val a = kfs[i]
                val b = kfs[(i + 1).coerceAtMost(kfs.lastIndex)]
                val span = (b.timeSec - a.timeSec).coerceAtLeast(0.0001f)
                Triple(a, b, ((timeSec - a.timeSec) / span).coerceIn(0f, 1f))
            }
        }

        val e = ease(rawT, k1.easing)
        val pos = lerpVec3(k0.pos, k1.pos, e)
        val rot = lerpVec3(k0.rotDeg, k1.rotDeg, e)
        val scl = lerpVec3(k0.scale, k1.scale, e)

        val c0 = hexToRgb(k0.colorHex)
        val c1 = hexToRgb(k1.colorHex)
        val col = if (k1.colorBlend) {
            floatArrayOf(
                c0[0] + (c1[0] - c0[0]) * e,
                c0[1] + (c1[1] - c0[1]) * e,
                c0[2] + (c1[2] - c0[2]) * e
            )
        } else c0

        val animPose = applyProceduralAnim(pos, rot, scl, k0.animType, timeSec, k0.animSpeed)

        // Auto-Sync Wheels calculates wheel spin from actual travel distance!
        val wheelDeg = if (k0.autoSyncWheels) {
            val dx = k1.pos.x - k0.pos.x
            val dz = k1.pos.z - k0.pos.z
            val dist = kotlin.math.sqrt(dx * dx + dz * dz) * e
            dist * 150f + timeSec * k0.wheelSpeed * 35f
        } else {
            timeSec * k0.wheelSpeed * 35f
        }

        return EvaluatedObjectState(
            pos = animPose.first,
            rotDeg = animPose.second,
            scale = animPose.third,
            colorRgb = col,
            visible = k0.visible,
            eyesOpen = computeBlink(k0.eyesOpen, k0.blinkEnabled, timeSec),
            lightsOn = k0.lightsOn,
            doorsOpen = k0.doorsOpen,
            wheelRotationDeg = wheelDeg
        )
    }

    fun evaluateCamera(project: StudioProject, timeSec: Float): EvaluatedCameraState {
        val kfs = project.cameraKeyframes.sortedBy { it.timeSec }
        if (kfs.isEmpty()) {
            return EvaluatedCameraState(
                target = project.cameraTarget,
                yawDeg = project.cameraYawDeg,
                pitchDeg = project.cameraPitchDeg,
                distance = project.cameraDistance,
                fovDeg = project.cameraFovDeg
            )
        }
        val first = kfs.first()
        val last = kfs.last()
        val (k0, k1, rawT) = when {
            timeSec <= first.timeSec -> Triple(first, first, 0f)
            timeSec >= last.timeSec -> Triple(last, last, 0f)
            else -> {
                val i = kfs.indexOfLast { it.timeSec <= timeSec }.coerceAtLeast(0)
                val a = kfs[i]
                val b = kfs[(i + 1).coerceAtMost(kfs.lastIndex)]
                val span = (b.timeSec - a.timeSec).coerceAtLeast(0.0001f)
                Triple(a, b, ((timeSec - a.timeSec) / span).coerceIn(0f, 1f))
            }
        }
        val e = ease(rawT, k1.easing)
        return EvaluatedCameraState(
            target = lerpVec3(k0.target, k1.target, e),
            yawDeg = k0.yawDeg + (k1.yawDeg - k0.yawDeg) * e,
            pitchDeg = k0.pitchDeg + (k1.pitchDeg - k0.pitchDeg) * e,
            distance = k0.distance + (k1.distance - k0.distance) * e,
            fovDeg = k0.fovDeg + (k1.fovDeg - k0.fovDeg) * e
        )
    }

    private fun applyProceduralAnim(
        pos: Vec3, rot: Vec3, scale: Vec3,
        anim: ProceduralAnimType, timeSec: Float, speed: Float
    ): Triple<Vec3, Vec3, Vec3> {
        val t = timeSec * speed.coerceAtLeast(0.1f)
        return when (anim) {
            ProceduralAnimType.NONE -> Triple(pos, rot, scale)
            ProceduralAnimType.WALK_BOUNCE -> Triple(
                pos.copy(y = pos.y + abs(sin(t * 7f)) * 0.22f),
                rot.copy(z = rot.z + sin(t * 7f) * 4.5f),
                scale
            )
            ProceduralAnimType.HAPPY_JUMP -> {
                val jump = abs(sin(t * 4.5f))
                Triple(
                    pos.copy(y = pos.y + jump * 1.15f),
                    rot,
                    scale.copy(y = scale.y * (0.90f + jump * 0.20f), x = scale.x * (1.06f - jump * 0.10f))
                )
            }
            ProceduralAnimType.DANCE_WIGGLE -> Triple(
                pos.copy(y = pos.y + abs(sin(t * 6f)) * 0.18f),
                rot.copy(y = rot.y + sin(t * 5f) * 16f, z = rot.z + sin(t * 10f) * 8f),
                scale
            )
            ProceduralAnimType.SPIN_360 -> Triple(
                pos,
                rot.copy(y = rot.y + (t * 180f) % 360f),
                scale
            )
            ProceduralAnimType.IDLE_BREATHE -> {
                val b = sin(t * 2.8f) * 0.04f
                Triple(pos, rot, scale.copy(y = scale.y * (1f + b), x = scale.x * (1f - b * 0.5f)))
            }
        }
    }

    private fun computeBlink(eyesOpen: Boolean, blinkEnabled: Boolean, timeSec: Float): Boolean {
        if (!eyesOpen) return false
        if (!blinkEnabled) return true
        val cycle = timeSec % 3.4f
        return cycle < 3.22f
    }

    private fun lerpVec3(a: Vec3, b: Vec3, t: Float) = Vec3(
        a.x + (b.x - a.x) * t,
        a.y + (b.y - a.y) * t,
        a.z + (b.z - a.z) * t
    )

    fun hexToRgb(hex: String): FloatArray {
        val clean = hex.removePrefix("#")
        val value = clean.toLongOrNull(16) ?: 0xEF4444L
        val r = ((value shr 16) and 0xFF) / 255f
        val g = ((value shr 8) and 0xFF) / 255f
        val b = (value and 0xFF) / 255f
        return floatArrayOf(r, g, b)
    }
}
