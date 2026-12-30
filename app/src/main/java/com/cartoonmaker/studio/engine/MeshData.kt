package com.cartoonmaker.studio.engine

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

data class CpuMesh(
    val name: String,
    val vertices: FloatArray, // interleaved: x, y, z, nx, ny, nz, r, g, b (9 floats/vertex)
    val indices: IntArray,
    val isPaintable: Boolean = false,
    val isWheel: Boolean = false,
    val isDoorLeft: Boolean = false,
    val isDoorRight: Boolean = false,
    val isFlasherRed: Boolean = false,
    val isFlasherBlue: Boolean = false,
    val isEye: Boolean = false,
    val pivotX: Float = 0f,
    val pivotY: Float = 0f,
    val pivotZ: Float = 0f
)

class GpuMesh(val cpu: CpuMesh) {
    private var vao = 0
    private var vbo = 0
    private var ibo = 0
    val indexCount: Int = cpu.indices.size

    fun uploadIfNeeded() {
        if (vao != 0) return
        val vaos = IntArray(1)
        val buffers = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, buffers, 0)
        vao = vaos[0]
        vbo = buffers[0]
        ibo = buffers[1]

        val vBuf: FloatBuffer = ByteBuffer.allocateDirect(cpu.vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().put(cpu.vertices)
        vBuf.position(0)

        val iBuf: IntBuffer = ByteBuffer.allocateDirect(cpu.indices.size * 4)
            .order(ByteOrder.nativeOrder()).asIntBuffer().put(cpu.indices)
        iBuf.position(0)

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, cpu.vertices.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, cpu.indices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)

        val stride = 9 * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4)

        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        uploadIfNeeded()
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
            GLES30.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0)
            vao = 0
        }
    }
}
