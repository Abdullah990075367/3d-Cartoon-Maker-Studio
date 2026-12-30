package com.cartoonmaker.studio.engine

import android.opengl.GLES30

class ShaderProgram(vertexSource: String, fragmentSource: String) {
    val programId: Int

    init {
        val vShader = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fShader = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        programId = GLES30.glCreateProgram()
        GLES30.glAttachShader(programId, vShader)
        GLES30.glAttachShader(programId, fShader)
        GLES30.glLinkProgram(programId)
        val status = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(programId)
            GLES30.glDeleteProgram(programId)
            throw RuntimeException("Shader link failed: $log")
        }
        GLES30.glDeleteShader(vShader)
        GLES30.glDeleteShader(fShader)
    }

    fun use() = GLES30.glUseProgram(programId)
    fun uniform(name: String): Int = GLES30.glGetUniformLocation(programId, name)
    fun release() = GLES30.glDeleteProgram(programId)

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw RuntimeException("Shader compile failed: $log")
        }
        return shader
    }

    companion object {
        const val CARTOON_VERTEX_SHADER = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aColor;

uniform mat4 uMVP;
uniform mat4 uModel;
uniform mat3 uNormalMatrix;

out vec3 vNormal;
out vec3 vWorldPos;
out vec3 vColor;

void main() {
    vec4 worldPos = uModel * vec4(aPosition, 1.0);
    vWorldPos = worldPos.xyz;
    vNormal = normalize(uNormalMatrix * aNormal);
    vColor = aColor;
    gl_Position = uMVP * vec4(aPosition, 1.0);
}
"""

        const val CARTOON_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec3 vNormal;
in vec3 vWorldPos;
in vec3 vColor;

uniform vec3 uTintColor;
uniform float uUseTint;
uniform vec3 uCameraPos;
uniform vec3 uSunDir;
uniform float uEmissive;
uniform float uLiteMode;

out vec4 fragColor;

void main() {
    vec3 N = normalize(vNormal);
    vec3 L = normalize(uSunDir);
    vec3 V = normalize(uCameraPos - vWorldPos);
    vec3 baseCol = mix(vColor, uTintColor, uUseTint);

    float ndotl = max(dot(N, L), 0.0);
    // Crisp cartoon hemisphere + directional lighting
    float hemi = N.y * 0.5 + 0.5;
    vec3 ambient = mix(vec3(0.28, 0.32, 0.42), vec3(0.72, 0.82, 0.96), hemi) * 0.55;
    vec3 diffuse = vec3(1.0, 0.97, 0.92) * (ndotl * 0.78);

    vec3 spec = vec3(0.0);
    if (uLiteMode < 0.5) {
        vec3 H = normalize(L + V);
        float s = pow(max(dot(N, H), 0.0), 28.0);
        float rim = pow(1.0 - max(dot(N, V), 0.0), 3.0) * 0.22;
        spec = vec3(1.0) * (s * 0.35 + rim);
    }

    vec3 color = baseCol * (ambient + diffuse) + spec + baseCol * uEmissive;
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
"""

        const val PARTICLE_VERTEX_SHADER = """#version 300 es
precision highp float;
layout(location = 0) in vec3 aPosition;
layout(location = 1) in vec4 aColor;
layout(location = 2) in float aSize;

uniform mat4 uViewProj;
out vec4 vColor;

void main() {
    vColor = aColor;
    gl_Position = uViewProj * vec4(aPosition, 1.0);
    gl_PointSize = clamp(aSize * 260.0 / max(gl_Position.w, 0.5), 4.0, 64.0);
}
"""

        const val PARTICLE_FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec4 vColor;
out vec4 fragColor;

void main() {
    vec2 uv = gl_PointCoord - vec2(0.5);
    float d = length(uv);
    if (d > 0.5) discard;
    float alpha = smoothstep(0.5, 0.15, d) * vColor.a;
    fragColor = vec4(vColor.rgb, alpha);
}
"""
    }
}
