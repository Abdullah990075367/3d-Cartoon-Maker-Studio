package com.cartoonmaker.studio.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object ProceduralGeometry {

    class MeshBuilder {
        private val verts = ArrayList<Float>()
        private val idxs = ArrayList<Int>()

        fun addBox(
            cx: Float, cy: Float, cz: Float,
            sx: Float, sy: Float, sz: Float,
            r: Float, g: Float, b: Float
        ) {
            val hx = sx * 0.5f; val hy = sy * 0.5f; val hz = sz * 0.5f
            val faces = arrayOf(
                Triple(floatArrayOf(0f, 0f, 1f), arrayOf(
                    floatArrayOf(-hx, -hy, hz), floatArrayOf(hx, -hy, hz),
                    floatArrayOf(hx, hy, hz), floatArrayOf(-hx, hy, hz)), 0),
                Triple(floatArrayOf(0f, 0f, -1f), arrayOf(
                    floatArrayOf(hx, -hy, -hz), floatArrayOf(-hx, -hy, -hz),
                    floatArrayOf(-hx, hy, -hz), floatArrayOf(hx, hy, -hz)), 1),
                Triple(floatArrayOf(0f, 1f, 0f), arrayOf(
                    floatArrayOf(-hx, hy, hz), floatArrayOf(hx, hy, hz),
                    floatArrayOf(hx, hy, -hz), floatArrayOf(-hx, hy, -hz)), 2),
                Triple(floatArrayOf(0f, -1f, 0f), arrayOf(
                    floatArrayOf(-hx, -hy, -hz), floatArrayOf(hx, -hy, -hz),
                    floatArrayOf(hx, -hy, hz), floatArrayOf(-hx, -hy, hz)), 3),
                Triple(floatArrayOf(1f, 0f, 0f), arrayOf(
                    floatArrayOf(hx, -hy, hz), floatArrayOf(hx, -hy, -hz),
                    floatArrayOf(hx, hy, -hz), floatArrayOf(hx, hy, hz)), 4),
                Triple(floatArrayOf(-1f, 0f, 0f), arrayOf(
                    floatArrayOf(-hx, -hy, -hz), floatArrayOf(-hx, -hy, hz),
                    floatArrayOf(-hx, hy, hz), floatArrayOf(-hx, hy, -hz)), 5)
            )
            for ((n, corners, _) in faces) {
                val base = verts.size / 9
                for (c in corners) {
                    verts.add(cx + c[0]); verts.add(cy + c[1]); verts.add(cz + c[2])
                    verts.add(n[0]); verts.add(n[1]); verts.add(n[2])
                    verts.add(r); verts.add(g); verts.add(b)
                }
                idxs.add(base); idxs.add(base + 1); idxs.add(base + 2)
                idxs.add(base); idxs.add(base + 2); idxs.add(base + 3)
            }
        }

        fun addWheelCylinder(
            cx: Float, cy: Float, cz: Float,
            radius: Float, width: Float,
            segments: Int = 18
        ) {
            val hw = width * 0.5f
            val base = verts.size / 9
            // Tire ring along X axis
            for (i in 0..segments) {
                val a = (i.toFloat() / segments) * (2f * PI.toFloat())
                val ny = cos(a); val nz = sin(a)
                val py = cy + ny * radius; val pz = cz + nz * radius
                // Left rim edge
                verts.add(cx - hw); verts.add(py); verts.add(pz)
                verts.add(0f); verts.add(ny); verts.add(nz)
                verts.add(0.12f); verts.add(0.14f); verts.add(0.18f)
                // Right rim edge
                verts.add(cx + hw); verts.add(py); verts.add(pz)
                verts.add(0f); verts.add(ny); verts.add(nz)
                verts.add(0.12f); verts.add(0.14f); verts.add(0.18f)
            }
            for (i in 0 until segments) {
                val k = base + i * 2
                idxs.add(k); idxs.add(k + 1); idxs.add(k + 3)
                idxs.add(k); idxs.add(k + 3); idxs.add(k + 2)
            }
            // Hubcap discs
            for (side in listOf(-1f, 1f)) {
                val cIdx = verts.size / 9
                val px = cx + side * hw
                verts.add(px); verts.add(cy); verts.add(cz)
                verts.add(side); verts.add(0f); verts.add(0f)
                verts.add(0.86f); verts.add(0.90f); verts.add(0.95f)
                for (i in 0..segments) {
                    val a = (i.toFloat() / segments) * (2f * PI.toFloat())
                    val py = cy + cos(a) * radius * 0.65f
                    val pz = cz + sin(a) * radius * 0.65f
                    verts.add(px); verts.add(py); verts.add(pz)
                    verts.add(side); verts.add(0f); verts.add(0f)
                    verts.add(0.75f); verts.add(0.80f); verts.add(0.88f)
                }
                for (i in 0 until segments) {
                    if (side > 0) {
                        idxs.add(cIdx); idxs.add(cIdx + 1 + i); idxs.add(cIdx + 2 + i)
                    } else {
                        idxs.add(cIdx); idxs.add(cIdx + 2 + i); idxs.add(cIdx + 1 + i)
                    }
                }
            }
        }

        fun addSphere(
            cx: Float, cy: Float, cz: Float,
            radius: Float, r: Float, g: Float, b: Float,
            stacks: Int = 10, slices: Int = 14
        ) {
            val base = verts.size / 9
            for (st in 0..stacks) {
                val phi = PI.toFloat() * st / stacks
                for (sl in 0..slices) {
                    val theta = 2f * PI.toFloat() * sl / slices
                    val nx = sin(phi) * cos(theta)
                    val ny = cos(phi)
                    val nz = sin(phi) * sin(theta)
                    verts.add(cx + nx * radius); verts.add(cy + ny * radius); verts.add(cz + nz * radius)
                    verts.add(nx); verts.add(ny); verts.add(nz)
                    verts.add(r); verts.add(g); verts.add(b)
                }
            }
            val row = slices + 1
            for (st in 0 until stacks) {
                for (sl in 0 until slices) {
                    val a = base + st * row + sl
                    val bIdx = a + row
                    idxs.add(a); idxs.add(bIdx); idxs.add(a + 1)
                    idxs.add(a + 1); idxs.add(bIdx); idxs.add(bIdx + 1)
                }
            }
        }

        fun build(
            name: String,
            isPaintable: Boolean = false,
            isWheel: Boolean = false,
            isDoorLeft: Boolean = false,
            isDoorRight: Boolean = false,
            isFlasherRed: Boolean = false,
            isFlasherBlue: Boolean = false,
            isEye: Boolean = false,
            pivotX: Float = 0f,
            pivotY: Float = 0f,
            pivotZ: Float = 0f
        ) = CpuMesh(
            name = name,
            vertices = verts.toFloatArray(),
            indices = idxs.toIntArray(),
            isPaintable = isPaintable,
            isWheel = isWheel,
            isDoorLeft = isDoorLeft,
            isDoorRight = isDoorRight,
            isFlasherRed = isFlasherRed,
            isFlasherBlue = isFlasherBlue,
            isEye = isEye,
            pivotX = pivotX,
            pivotY = pivotY,
            pivotZ = pivotZ
        )
    }

    fun buildDemoRoadMeshes(): List<CpuMesh> {
        val b = MeshBuilder()
        // Green cartoon grass ground plane
        b.addBox(0f, -0.25f, 0f, 60f, 0.4f, 80f, 0.24f, 0.68f, 0.34f)
        // 3-lane modular dark asphalt deck
        b.addBox(0f, -0.02f, 0f, 11.5f, 0.08f, 76f, 0.20f, 0.24f, 0.30f)
        // Sidewalk curbs
        b.addBox(-6.1f, 0.08f, 0f, 0.7f, 0.22f, 76f, 0.82f, 0.85f, 0.90f)
        b.addBox(6.1f, 0.08f, 0f, 0.7f, 0.22f, 76f, 0.82f, 0.85f, 0.90f)
        // Dashed lane markings (3 lanes)
        for (z in -34..34 step 4) {
            b.addBox(-1.9f, 0.03f, z.toFloat(), 0.20f, 0.02f, 2.0f, 0.98f, 0.85f, 0.20f)
            b.addBox(1.9f, 0.03f, z.toFloat(), 0.20f, 0.02f, 2.0f, 0.98f, 0.85f, 0.20f)
        }
        return listOf(b.build("DemoRoad"))
    }

    fun buildDemoCarMeshes(): List<CpuMesh> {
        val list = mutableListOf<CpuMesh>()

        // 1. Paintable primary body chassis + cabin
        val body = MeshBuilder()
        body.addBox(0f, 0.62f, 0f, 1.85f, 0.68f, 3.60f, 0.94f, 0.27f, 0.27f)
        body.addBox(0f, 1.24f, -0.18f, 1.56f, 0.62f, 1.95f, 0.94f, 0.27f, 0.27f)
        list.add(body.build("CarBody", isPaintable = true))

        // 2. Non-paintable details: windshield, bumpers, headlights
        val trim = MeshBuilder()
        trim.addBox(0f, 1.26f, 0.82f, 1.42f, 0.46f, 0.08f, 0.72f, 0.90f, 0.98f) // windshield
        trim.addBox(0f, 0.40f, 1.84f, 1.92f, 0.24f, 0.16f, 0.85f, 0.88f, 0.92f) // front bumper
        trim.addBox(0f, 0.40f, -1.84f, 1.92f, 0.24f, 0.16f, 0.85f, 0.88f, 0.92f) // rear bumper
        trim.addBox(-0.62f, 0.68f, 1.82f, 0.34f, 0.22f, 0.10f, 1.0f, 0.96f, 0.65f) // L headlight
        trim.addBox(0.62f, 0.68f, 1.82f, 0.34f, 0.22f, 0.10f, 1.0f, 0.96f, 0.65f) // R headlight
        list.add(trim.build("CarTrim"))

        // 3. Cute cartoon eyes on windshield
        val eyes = MeshBuilder()
        eyes.addSphere(-0.32f, 1.28f, 0.88f, 0.16f, 1f, 1f, 1f)
        eyes.addSphere(0.32f, 1.28f, 0.88f, 0.16f, 1f, 1f, 1f)
        eyes.addSphere(-0.32f, 1.28f, 1.00f, 0.07f, 0.08f, 0.10f, 0.15f)
        eyes.addSphere(0.32f, 1.28f, 1.00f, 0.07f, 0.08f, 0.10f, 0.15f)
        list.add(eyes.build("CarEyes", isEye = true))

        // 4. Roof emergency flashers (Red + Blue)
        val redLight = MeshBuilder()
        redLight.addBox(-0.30f, 1.66f, -0.15f, 0.46f, 0.20f, 0.34f, 0.98f, 0.18f, 0.18f)
        list.add(redLight.build("FlasherRed", isFlasherRed = true))

        val blueLight = MeshBuilder()
        blueLight.addBox(0.30f, 1.66f, -0.15f, 0.46f, 0.20f, 0.34f, 0.16f, 0.52f, 0.98f)
        list.add(blueLight.build("FlasherBlue", isFlasherBlue = true))

        // 5. Swinging Left & Right Doors
        val doorL = MeshBuilder()
        doorL.addBox(0f, 0.68f, -0.45f, 0.12f, 0.60f, 0.95f, 0.94f, 0.27f, 0.27f)
        list.add(doorL.build("LeftDoor", isPaintable = true, isDoorLeft = true, pivotX = -0.94f, pivotY = 0f, pivotZ = 0.45f))

        val doorR = MeshBuilder()
        doorR.addBox(0f, 0.68f, -0.45f, 0.12f, 0.60f, 0.95f, 0.94f, 0.27f, 0.27f)
        list.add(doorR.build("RightDoor", isPaintable = true, isDoorRight = true, pivotX = 0.94f, pivotY = 0f, pivotZ = 0.45f))

        // 6. 4 independently spinning wheels
        val wheelPositions = listOf(
            Triple(-0.98f, 0.38f, 1.15f),
            Triple(0.98f, 0.38f, 1.15f),
            Triple(-0.98f, 0.38f, -1.15f),
            Triple(0.98f, 0.38f, -1.15f)
        )
        wheelPositions.forEachIndexed { idx, (wx, wy, wz) ->
            val w = MeshBuilder()
            w.addWheelCylinder(0f, 0f, 0f, 0.38f, 0.28f)
            list.add(w.build("Wheel_$idx", isWheel = true, pivotX = wx, pivotY = wy, pivotZ = wz))
        }

        return list
    }

    fun buildDynamicBallMesh(): List<CpuMesh> {
        val b = MeshBuilder()
        b.addSphere(0f, 0.55f, 0f, 0.55f, 0.98f, 0.65f, 0.16f, 12, 16)
        return listOf(b.build("DynamicBall", isPaintable = true))
    }

    fun buildLiquidZoneMesh(): List<CpuMesh> {
        val b = MeshBuilder()
        b.addBox(0f, 0.25f, 0f, 4.5f, 0.5f, 4.5f, 0.14f, 0.75f, 0.96f)
        return listOf(b.build("LiquidPaintPit", isPaintable = true))
    }
}
