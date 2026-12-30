package com.cartoonmaker.studio.engine

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.cartoonmaker.studio.model.FxType
import com.cartoonmaker.studio.model.PhysicsMode
import com.cartoonmaker.studio.model.SceneObject
import com.cartoonmaker.studio.model.SpinAxis
import com.cartoonmaker.studio.model.StudioProject
import com.cartoonmaker.studio.model.Vec3
import com.cartoonmaker.studio.storage.PermanentStorageManager
import java.util.concurrent.ConcurrentHashMap
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

class StudioRenderer(
    private val storage: PermanentStorageManager,
    private val onFpsUpdate: (Int) -> Unit = {}
) : GLSurfaceView.Renderer {

    private var cartoonShader: ShaderProgram? = null
    private var particleShader: ShaderProgram? = null
    private val particleSystem = ParticleSystem3D()

    private val meshCache = ConcurrentHashMap<String, List<GpuMesh>>()
    private var demoRoadMeshes: List<GpuMesh> = emptyList()
    private var demoCarMeshes: List<GpuMesh> = emptyList()
    private var ballMeshes: List<GpuMesh> = emptyList()
    private var liquidMeshes: List<GpuMesh> = emptyList()

    @Volatile var currentProject: StudioProject = StudioProject()
    @Volatile var currentTimeSec: Float = 0f
    @Volatile var selectedObjectId: String? = null
    @Volatile var isPlaying: Boolean = false
    @Volatile var exportModeOverrideFullQuality: Boolean = false

    private var viewportW = 1280
    private var viewportH = 720
    private var lastFrameNs = System.nanoTime()
    private var fpsFrames = 0
    private var fpsTimerNs = System.nanoTime()
    private var lastFxKey = ""

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val normalMatrix = FloatArray(9)

    fun triggerTestFx(type: FxType, origin: Vec3, colorHex: String, power: Float, size: Float, duration: Float) {
        particleSystem.emitBurst(type, origin, KeyframeEvaluator.hexToRgb(colorHex), power, size, duration)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        initGlResources()
    }

    fun initGlResources() {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        cartoonShader = ShaderProgram(ShaderProgram.CARTOON_VERTEX_SHADER, ShaderProgram.CARTOON_FRAGMENT_SHADER)
        particleShader = ShaderProgram(ShaderProgram.PARTICLE_VERTEX_SHADER, ShaderProgram.PARTICLE_FRAGMENT_SHADER)

        demoRoadMeshes = ProceduralGeometry.buildDemoRoadMeshes().map { GpuMesh(it) }
        demoCarMeshes = ProceduralGeometry.buildDemoCarMeshes().map { GpuMesh(it) }
        ballMeshes = ProceduralGeometry.buildDynamicBallMesh().map { GpuMesh(it) }
        liquidMeshes = ProceduralGeometry.buildLiquidZoneMesh().map { GpuMesh(it) }
        meshCache.clear()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = now

        val proj = currentProject
        if (proj.liteMode && !exportModeOverrideFullQuality && dt < 0.030f) {
            try { Thread.sleep(((0.032f - dt) * 1000f).toLong().coerceIn(1L, 30L)) } catch (_: Exception) {}
        }

        renderScene(proj, currentTimeSec, viewportW, viewportH, dt)

        fpsFrames++
        if (now - fpsTimerNs >= 500_000_000L) {
            val fps = (fpsFrames * 1_000_000_000L / (now - fpsTimerNs)).toInt()
            onFpsUpdate(fps)
            fpsFrames = 0
            fpsTimerNs = now
        }
    }

    fun renderScene(project: StudioProject, timeSec: Float, width: Int, height: Int, dt: Float) {
        val shader = cartoonShader ?: return
        GLES30.glViewport(0, 0, width, height)
        // Bright cheerful cartoon sky blue background
        GLES30.glClearColor(0.46f, 0.76f, 0.98f, 1.0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val cam = KeyframeEvaluator.evaluateCamera(project, timeSec)
        var target = cam.target
        if (project.followSelectedObject && selectedObjectId != null) {
            val sel = project.objects.firstOrNull { it.id == selectedObjectId }
            if (sel != null) {
                val st = KeyframeEvaluator.evaluateObject(sel, timeSec)
                target = Vec3(st.pos.x, st.pos.y + 0.9f, st.pos.z)
            }
        }

        val yawRad = Math.toRadians(cam.yawDeg.toDouble()).toFloat()
        val pitchRad = Math.toRadians(cam.pitchDeg.coerceIn(-80f, 85f).toDouble()).toFloat()
        val camX = target.x + cam.distance * cos(pitchRad) * sin(yawRad)
        val camY = target.y + cam.distance * sin(pitchRad)
        val camZ = target.z + cam.distance * cos(pitchRad) * cos(yawRad)

        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, cam.fovDeg.coerceIn(22f, 70f), aspect, 0.1f, 250f)
        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, target.x, target.y, target.z, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)

        shader.use()
        GLES30.glUniform3f(shader.uniform("uCameraPos"), camX, camY, camZ)
        GLES30.glUniform3f(shader.uniform("uSunDir"), 0.55f, 0.88f, 0.42f)
        val liteFlag = if (project.liteMode && !exportModeOverrideFullQuality) 1f else 0f
        GLES30.glUniform1f(shader.uniform("uLiteMode"), liteFlag)

        for (obj in project.objects) {
            val eval = KeyframeEvaluator.evaluateObject(obj, timeSec)
            if (!eval.visible) continue

            // Trigger keyframed FX bursts when passing FX keyframes
            for (kf in obj.keyframes) {
                if (kf.fxType != FxType.NONE && kotlin.math.abs(timeSec - kf.timeSec) < 0.04f) {
                    val key = "${obj.id}_${kf.id}_${(timeSec * 10).toInt()}"
                    if (key != lastFxKey) {
                        lastFxKey = key
                        val origin = Vec3(
                            eval.pos.x + kf.fxOffset.x,
                            eval.pos.y + kf.fxOffset.y,
                            eval.pos.z + kf.fxOffset.z
                        )
                        particleSystem.emitBurst(
                            kf.fxType, origin, KeyframeEvaluator.hexToRgb(kf.fxColorHex),
                            kf.fxPower, kf.fxSize, kf.fxDuration, kf.id.hashCode()
                        )
                    }
                }
            }

            val meshes = resolveMeshesForObject(obj)
            val baseModel = FloatArray(16)
            Matrix.setIdentityM(baseModel, 0)
            Matrix.translateM(baseModel, 0, eval.pos.x, eval.pos.y, eval.pos.z)
            Matrix.rotateM(baseModel, 0, eval.rotDeg.y, 0f, 1f, 0f)
            Matrix.rotateM(baseModel, 0, eval.rotDeg.x, 1f, 0f, 0f)
            Matrix.rotateM(baseModel, 0, eval.rotDeg.z, 0f, 0f, 1f)
            Matrix.scaleM(baseModel, 0, eval.scale.x, eval.scale.y, eval.scale.z)

            val flashToggle = ((timeSec * 6f).toInt() % 2) == 0

            for (gpuMesh in meshes) {
                val c = gpuMesh.cpu
                if (c.isEye && !eval.eyesOpen) continue

                System.arraycopy(baseModel, 0, modelMatrix, 0, 16)
                if (c.pivotX != 0f || c.pivotY != 0f || c.pivotZ != 0f) {
                    Matrix.translateM(modelMatrix, 0, c.pivotX, c.pivotY, c.pivotZ)
                }
                if (c.isWheel) {
                    Matrix.rotateM(modelMatrix, 0, eval.wheelRotationDeg, 1f, 0f, 0f)
                }
                if (c.isDoorLeft && eval.doorsOpen) {
                    Matrix.rotateM(modelMatrix, 0, -58f, 0f, 1f, 0f)
                }
                if (c.isDoorRight && eval.doorsOpen) {
                    Matrix.rotateM(modelMatrix, 0, 58f, 0f, 1f, 0f)
                }

                // Apply smart part rotations & auto-spin
                val matchingPart = obj.parts.firstOrNull { c.name.contains(it.partName.replace(" ", ""), ignoreCase = true) }
                if (matchingPart != null) {
                    var rx = matchingPart.rotX
                    var ry = matchingPart.rotY
                    var rz = matchingPart.rotZ
                    if (matchingPart.autoSpin) {
                        val spin = (timeSec * matchingPart.spinSpeed) % 360f
                        when (matchingPart.spinAxis) {
                            SpinAxis.X -> rx += spin
                            SpinAxis.Y -> ry += spin
                            SpinAxis.Z -> rz += spin
                        }
                    }
                    Matrix.rotateM(modelMatrix, 0, rx, 1f, 0f, 0f)
                    Matrix.rotateM(modelMatrix, 0, ry, 0f, 1f, 0f)
                    Matrix.rotateM(modelMatrix, 0, rz, 0f, 0f, 1f)
                }

                Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0)
                extractNormalMatrix(modelMatrix, normalMatrix)

                GLES30.glUniformMatrix4fv(shader.uniform("uMVP"), 1, false, mvpMatrix, 0)
                GLES30.glUniformMatrix4fv(shader.uniform("uModel"), 1, false, modelMatrix, 0)
                GLES30.glUniformMatrix3fv(shader.uniform("uNormalMatrix"), 1, false, normalMatrix, 0)

                GLES30.glUniform3f(shader.uniform("uTintColor"), eval.colorRgb[0], eval.colorRgb[1], eval.colorRgb[2])
                GLES30.glUniform1f(shader.uniform("uUseTint"), if (c.isPaintable) 1f else 0f)

                val emissive = when {
                    c.isFlasherRed && eval.lightsOn && flashToggle -> 0.85f
                    c.isFlasherBlue && eval.lightsOn && !flashToggle -> 0.85f
                    else -> 0f
                }
                GLES30.glUniform1f(shader.uniform("uEmissive"), emissive)
                gpuMesh.draw()
            }
        }

        particleSystem.update(dt)
        particleShader?.let { particleSystem.draw(it, viewProjMatrix) }
    }

    private fun resolveMeshesForObject(obj: SceneObject): List<GpuMesh> {
        if (obj.isBuiltInDemoRoad) return demoRoadMeshes
        if (obj.isBuiltInDemoCar) return demoCarMeshes
        if (obj.assetRelativePath == null) {
            return when (obj.physics.mode) {
                PhysicsMode.DYNAMIC_BALLS -> ballMeshes
                PhysicsMode.LIQUID -> liquidMeshes
                else -> demoCarMeshes
            }
        }
        val key = "${obj.assetRelativePath}_${obj.scaleMode}_${obj.frontAlignPlus90}"
        return meshCache.getOrPut(key) {
            val file = storage.resolvePermanentFile(obj.assetRelativePath)
            if (file.exists()) {
                GlbGltfLoader.loadFromFile(file, obj.scaleMode, obj.frontAlignPlus90)
                    .getOrNull()?.meshes?.map { GpuMesh(it) } ?: demoCarMeshes
            } else demoCarMeshes
        }
    }

    private fun extractNormalMatrix(m: FloatArray, out: FloatArray) {
        out[0] = m[0]; out[1] = m[1]; out[2] = m[2]
        out[3] = m[4]; out[4] = m[5]; out[5] = m[6]
        out[6] = m[8]; out[7] = m[9]; out[8] = m[10]
    }
}
