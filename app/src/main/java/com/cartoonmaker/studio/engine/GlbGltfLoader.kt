package com.cartoonmaker.studio.engine

import com.cartoonmaker.studio.model.AssetScaleMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class LoadedModelResult(
    val meshes: List<CpuMesh>,
    val detectedPartNames: List<String>,
    val animationClipNames: List<String>,
    val morphTargetNames: List<String>
)

/**
 * Pure Kotlin native .GLB / .GLTF 2.0 3D asset loader.
 * Zero JavaScript or Three.js dependencies.
 */
object GlbGltfLoader {
    private val json = Json { ignoreUnknownKeys = true }

    fun loadFromFile(
        file: File,
        scaleMode: AssetScaleMode = AssetScaleMode.AUTO_FIT_2_8U,
        frontAlignPlus90: Boolean = false
    ): Result<LoadedModelResult> = runCatching {
        val ext = file.extension.lowercase()
        val (gltfRoot, binData) = if (ext == "glb") {
            parseGlb(file.readBytes())
        } else {
            val rootObj = json.parseToJsonElement(file.readText(Charsets.UTF_8)).jsonObject
            val binBytes = resolveExternalBin(file, rootObj)
            rootObj to binBytes
        }

        val bufferViews = gltfRoot["bufferViews"]?.jsonArray ?: emptyList()
        val accessors = gltfRoot["accessors"]?.jsonArray ?: emptyList()
        val materials = gltfRoot["materials"]?.jsonArray ?: emptyList()
        val meshesJson = gltfRoot["meshes"]?.jsonArray ?: emptyList()
        val animationsJson = gltfRoot["animations"]?.jsonArray ?: emptyList()

        val clipNames = animationsJson.mapIndexed { idx, el ->
            el.jsonObject["name"]?.jsonPrimitive?.content ?: "Clip_${idx + 1}"
        }
        val partNames = mutableListOf<String>()
        val morphNames = mutableListOf<String>()
        val rawMeshes = mutableListOf<CpuMesh>()

        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE

        meshesJson.forEachIndexed { mIdx, mEl ->
            val meshObj = mEl.jsonObject
            val meshName = meshObj["name"]?.jsonPrimitive?.content ?: "Part_${mIdx + 1}"
            partNames.add(meshName)

            val primitives = meshObj["primitives"]?.jsonArray ?: return@forEachIndexed
            primitives.forEachIndexed { pIdx, pEl ->
                val prim = pEl.jsonObject
                val attrs = prim["attributes"]?.jsonObject ?: return@forEachIndexed
                val posAccIdx = attrs["POSITION"]?.jsonPrimitive?.intOrNull ?: return@forEachIndexed
                val normAccIdx = attrs["NORMAL"]?.jsonPrimitive?.intOrNull
                val idxAccIdx = prim["indices"]?.jsonPrimitive?.intOrNull
                val matIdx = prim["material"]?.jsonPrimitive?.intOrNull

                val targets = prim["targets"]?.jsonArray
                if (targets != null && targets.isNotEmpty()) {
                    for (t in targets.indices) {
                        val mName = "${meshName}_Morph_$t"
                        if (!morphNames.contains(mName)) morphNames.add(mName)
                    }
                }

                val positions = readFloatVecAccessor(accessors[posAccIdx].jsonObject, bufferViews, binData, 3)
                val normals = if (normAccIdx != null) {
                    readFloatVecAccessor(accessors[normAccIdx].jsonObject, bufferViews, binData, 3)
                } else {
                    computeFlatNormals(positions)
                }
                val indices = if (idxAccIdx != null) {
                    readIndicesAccessor(accessors[idxAccIdx].jsonObject, bufferViews, binData)
                } else {
                    IntArray(positions.size / 3) { it }
                }

                var r = 0.85f; var g = 0.85f; var b = 0.90f
                if (matIdx != null && matIdx in materials.indices) {
                    val pbr = materials[matIdx].jsonObject["pbrMetallicRoughness"]?.jsonObject
                    val factor = pbr?.get("baseColorFactor")?.jsonArray
                    if (factor != null && factor.size >= 3) {
                        r = factor[0].jsonPrimitive.floatOrNull ?: r
                        g = factor[1].jsonPrimitive.floatOrNull ?: g
                        b = factor[2].jsonPrimitive.floatOrNull ?: b
                    }
                }

                val vCount = positions.size / 3
                val interleaved = FloatArray(vCount * 9)
                for (i in 0 until vCount) {
                    var px = positions[i * 3]
                    val py = positions[i * 3 + 1]
                    var pz = positions[i * 3 + 2]
                    var nx = normals[i * 3]
                    val ny = normals[i * 3 + 1]
                    var nz = normals[i * 3 + 2]
                    if (frontAlignPlus90) {
                        val rx = pz; val rz = -px
                        px = rx; pz = rz
                        val rnx = nz; val rnz = -nx
                        nx = rnx; nz = rnz
                    }
                    minX = min(minX, px); minY = min(minY, py); minZ = min(minZ, pz)
                    maxX = max(maxX, px); maxY = max(maxY, py); maxZ = max(maxZ, pz)

                    val base = i * 9
                    interleaved[base] = px; interleaved[base + 1] = py; interleaved[base + 2] = pz
                    interleaved[base + 3] = nx; interleaved[base + 4] = ny; interleaved[base + 5] = nz
                    interleaved[base + 6] = r; interleaved[base + 7] = g; interleaved[base + 8] = b
                }

                val lower = meshName.lowercase()
                rawMeshes.add(
                    CpuMesh(
                        name = if (primitives.size > 1) "${meshName}_$pIdx" else meshName,
                        vertices = interleaved,
                        indices = indices,
                        isPaintable = lower.contains("body") || lower.contains("chassis") || lower.contains("paint") || mIdx == 0,
                        isWheel = lower.contains("wheel") || lower.contains("tire") || lower.contains("tyre"),
                        isEye = lower.contains("eye") || lower.contains("face"),
                        isFlasherRed = lower.contains("siren") || lower.contains("beacon") || lower.contains("light")
                    )
                )
            }
        }

        if (rawMeshes.isEmpty()) error("No readable 3D geometry found in file")

        // Normalize / Auto-Fit 2.8u so imported models sit cleanly on Y=0 ground
        val finalMeshes = if (scaleMode == AssetScaleMode.AUTO_FIT_2_8U && minX < maxX) {
            val spanX = maxX - minX
            val spanY = maxY - minY
            val spanZ = maxZ - minZ
            val maxSpan = max(spanX, max(spanY, spanZ)).coerceAtLeast(0.001f)
            val s = 2.8f / maxSpan
            val cx = (minX + maxX) * 0.5f
            val cz = (minZ + maxZ) * 0.5f
            rawMeshes.map { mesh ->
                val v = mesh.vertices.copyOf()
                for (i in 0 until v.size / 9) {
                    v[i * 9] = (v[i * 9] - cx) * s
                    v[i * 9 + 1] = (v[i * 9 + 1] - minY) * s
                    v[i * 9 + 2] = (v[i * 9 + 2] - cz) * s
                }
                mesh.copy(vertices = v)
            }
        } else {
            rawMeshes
        }

        LoadedModelResult(
            meshes = finalMeshes,
            detectedPartNames = partNames.distinct().take(16),
            animationClipNames = clipNames,
            morphTargetNames = morphNames.take(12)
        )
    }

    private fun parseGlb(bytes: ByteArray): Pair<JsonObject, ByteArray> {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int
        if (magic != 0x46546C67) error("Invalid GLB file header")
        buf.int // version
        buf.int // total length

        var jsonObj: JsonObject? = null
        var binBytes = ByteArray(0)
        while (buf.remaining() >= 8) {
            val chunkLen = buf.int
            val chunkType = buf.int
            val chunkData = ByteArray(chunkLen.coerceAtMost(buf.remaining()))
            buf.get(chunkData)
            when (chunkType) {
                0x4E4F534A -> jsonObj = json.parseToJsonElement(String(chunkData, Charsets.UTF_8)).jsonObject
                0x004E4942 -> binBytes = chunkData
            }
        }
        return (jsonObj ?: error("Missing JSON chunk in GLB")) to binBytes
    }

    private fun resolveExternalBin(gltfFile: File, root: JsonObject): ByteArray {
        val buffers = root["buffers"]?.jsonArray ?: return ByteArray(0)
        if (buffers.isEmpty()) return ByteArray(0)
        val uri = buffers[0].jsonObject["uri"]?.jsonPrimitive?.content ?: return ByteArray(0)
        val binFile = File(gltfFile.parentFile, uri)
        return if (binFile.exists()) binFile.readBytes() else ByteArray(0)
    }

    private fun readFloatVecAccessor(
        acc: JsonObject,
        bufferViews: List<kotlinx.serialization.json.JsonElement>,
        bin: ByteArray,
        components: Int
    ): FloatArray {
        val bvIdx = acc["bufferView"]?.jsonPrimitive?.intOrNull ?: return FloatArray(0)
        val bv = bufferViews[bvIdx].jsonObject
        val bvOffset = bv["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
        val accOffset = acc["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
        val stride = bv["byteStride"]?.jsonPrimitive?.intOrNull ?: (components * 4)
        val count = acc["count"]?.jsonPrimitive?.intOrNull ?: 0
        val out = FloatArray(count * components)
        val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until count) {
            val pos = bvOffset + accOffset + i * stride
            if (pos + components * 4 <= bin.size) {
                for (c in 0 until components) {
                    out[i * components + c] = bb.getFloat(pos + c * 4)
                }
            }
        }
        return out
    }

    private fun readIndicesAccessor(
        acc: JsonObject,
        bufferViews: List<kotlinx.serialization.json.JsonElement>,
        bin: ByteArray
    ): IntArray {
        val bvIdx = acc["bufferView"]?.jsonPrimitive?.intOrNull ?: return IntArray(0)
        val bv = bufferViews[bvIdx].jsonObject
        val bvOffset = bv["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
        val accOffset = acc["byteOffset"]?.jsonPrimitive?.intOrNull ?: 0
        val count = acc["count"]?.jsonPrimitive?.intOrNull ?: 0
        val compType = acc["componentType"]?.jsonPrimitive?.intOrNull ?: 5123
        val out = IntArray(count)
        val bb = ByteBuffer.wrap(bin).order(ByteOrder.LITTLE_ENDIAN)
        val base = bvOffset + accOffset
        for (i in 0 until count) {
            out[i] = when (compType) {
                5121 -> if (base + i < bin.size) (bb.get(base + i).toInt() and 0xFF) else 0
                5123 -> if (base + i * 2 + 1 < bin.size) (bb.getShort(base + i * 2).toInt() and 0xFFFF) else 0
                5125 -> if (base + i * 4 + 3 < bin.size) bb.getInt(base + i * 4) else 0
                else -> 0
            }
        }
        return out
    }

    private fun computeFlatNormals(positions: FloatArray): FloatArray {
        val norms = FloatArray(positions.size)
        var i = 0
        while (i + 8 < positions.size) {
            val ax = positions[i]; val ay = positions[i + 1]; val az = positions[i + 2]
            val bx = positions[i + 3]; val by = positions[i + 4]; val bz = positions[i + 5]
            val cx = positions[i + 6]; val cy = positions[i + 7]; val cz = positions[i + 8]
            val ux = bx - ax; val uy = by - ay; val uz = bz - az
            val vx = cx - ax; val vy = cy - ay; val vz = cz - az
            var nx = uy * vz - uz * vy
            var ny = uz * vx - ux * vz
            var nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            nx /= len; ny /= len; nz /= len
            for (k in 0..2) {
                norms[i + k * 3] = nx; norms[i + k * 3 + 1] = ny; norms[i + k * 3 + 2] = nz
            }
            i += 9
        }
        return norms
    }
}
