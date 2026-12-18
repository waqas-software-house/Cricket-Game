package com.example.ui.render3d

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class GlShaderProgram(vertexCode: String, fragmentCode: String) {
    val programId: Int
    private val attrCache = HashMap<String, Int>(8)
    private val uniCache = HashMap<String, Int>(16)

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexCode)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentCode)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
    }

    private fun compileShader(type: Int, code: String): Int {
        return GLES20.glCreateShader(type).also { shader ->
            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)
        }
    }

    fun use() = GLES20.glUseProgram(programId)
    fun attr(name: String): Int = attrCache.getOrPut(name) { GLES20.glGetAttribLocation(programId, name) }
    fun uni(name: String): Int = uniCache.getOrPut(name) { GLES20.glGetUniformLocation(programId, name) }

    companion object {
        const val VERTEX_SHADER = """
            uniform mat4 uMVPMatrix;
            uniform mat4 uModelMatrix;
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec2 aTexCoord;
            varying vec3 vNormal;
            varying vec3 vWorldPos;
            varying vec2 vTexCoord;
            void main() {
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vNormal = normalize(mat3(uModelMatrix) * aNormal);
                vTexCoord = aTexCoord;
                gl_Position = uMVPMatrix * vec4(aPosition, 1.0);
            }
        """

        // PBR-inspired Cook-Torrance/GGX + Hemisphere Environment + Fresnel Rim + Atmospheric Sky & Fog
        const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec4 uColor;
            uniform vec3 uLightDir;
            uniform vec3 uLightColor;
            uniform vec3 uViewPos;
            uniform vec3 uFogColor;
            uniform vec3 uSkyZenith;
            uniform vec3 uSkyHorizon;
            uniform float uFogDensity;
            uniform float uRoughness;
            uniform float uMetallic;
            uniform float uSpecIntensity;
            uniform int uUseTexture;
            uniform int uMode; // 0 = PBR Lit, 1 = Unlit/Emissive, 2 = SkyDome
            uniform sampler2D uTexture;
            varying vec3 vNormal;
            varying vec3 vWorldPos;
            varying vec2 vTexCoord;

            void main() {
                if (uMode == 2) {
                    float h = clamp(normalize(vWorldPos - uViewPos).y * 1.4, 0.0, 1.0);
                    vec3 skyCol = mix(uSkyHorizon, uSkyZenith, pow(h, 0.65));
                    gl_FragColor = vec4(skyCol, 1.0);
                    return;
                }

                vec4 baseColor = uColor;
                if (uUseTexture == 1) {
                    vec4 texColor = texture2D(uTexture, vTexCoord);
                    baseColor = vec4(texColor.rgb * uColor.rgb, texColor.a * uColor.a);
                }

                vec3 litRgb = baseColor.rgb;
                if (uMode == 0) {
                    vec3 N = normalize(vNormal);
                    vec3 V = normalize(uViewPos - vWorldPos);
                    vec3 L = normalize(uLightDir);
                    vec3 H = normalize(L + V);

                    float NdotL = max(dot(N, L), 0.0);
                    float NdotV = max(dot(N, V), 0.001);
                    float NdotH = max(dot(N, H), 0.0);
                    float VdotH = max(dot(V, H), 0.0);

                    // Secondary fill bounce from stadium floodlights / turf
                    vec3 L2 = normalize(vec3(-L.x, 0.65, -L.z));
                    float fillDiff = max(dot(N, L2), 0.0) * 0.28;

                    // GGX-style specular lobe & Schlick Fresnel
                    float alpha = max(uRoughness * uRoughness, 0.04);
                    float shininess = mix(140.0, 8.0, clamp(uRoughness, 0.0, 1.0));
                    float specLobe = pow(NdotH, shininess) * ((shininess + 8.0) / 25.13);
                    vec3 F0 = mix(vec3(0.04), baseColor.rgb, uMetallic);
                    vec3 F = F0 + (1.0 - F0) * pow(1.0 - VdotH, 5.0);
                    vec3 spec = F * specLobe * NdotL * uSpecIntensity * uLightColor;

                    // Sky-ground hemisphere irradiance
                    vec3 skyAmb = mix(vec3(0.18, 0.25, 0.16), uSkyZenith * 0.65 + vec3(0.28), N.y * 0.5 + 0.5);
                    vec3 diffColor = baseColor.rgb * (1.0 - uMetallic * 0.7);
                    float rim = pow(1.0 - NdotV, 3.5) * 0.20;

                    litRgb = diffColor * (skyAmb * 0.65 + (NdotL * uLightColor * 0.88) + fillDiff) + spec + uLightColor * rim * (1.0 - uRoughness * 0.5);
                }

                float dist = length(uViewPos - vWorldPos);
                float fogFactor = clamp(1.0 - exp(-dist * uFogDensity), 0.0, 0.68);
                vec3 finalRgb = mix(litRgb, uFogColor, fogFactor);
                gl_FragColor = vec4(finalRgb, baseColor.a);
            }
        """
    }
}

class GlMesh(vertices: FloatArray, val drawMode: Int = GLES20.GL_TRIANGLES) {
    val vertexCount: Int = vertices.size / STRIDE_FLOATS
    private val buffer: FloatBuffer = ByteBuffer
        .allocateDirect(vertices.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(vertices)
            position(0)
        }

    fun draw(posHandle: Int, normalHandle: Int, uvHandle: Int) {
        buffer.position(0)
        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, buffer)

        buffer.position(3)
        GLES20.glEnableVertexAttribArray(normalHandle)
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, buffer)

        buffer.position(6)
        GLES20.glEnableVertexAttribArray(uvHandle)
        GLES20.glVertexAttribPointer(uvHandle, 2, GLES20.GL_FLOAT, false, STRIDE_BYTES, buffer)

        GLES20.glDrawArrays(drawMode, 0, vertexCount)
    }

    companion object {
        const val STRIDE_FLOATS = 8 // x,y,z, nx,ny,nz, u,v
        const val STRIDE_BYTES = STRIDE_FLOATS * 4
    }
}

object CricketMeshFactory {

    private fun MutableList<Float>.addVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float
    ) {
        add(x); add(y); add(z)
        add(nx); add(ny); add(nz)
        add(u); add(v)
    }

    private fun addQuad(
        v: MutableList<Float>,
        p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
        nx: Float, ny: Float, nz: Float
    ) {
        v.addVertex(p0[0], p0[1], p0[2], nx, ny, nz, 0f, 1f)
        v.addVertex(p1[0], p1[1], p1[2], nx, ny, nz, 1f, 1f)
        v.addVertex(p2[0], p2[1], p2[2], nx, ny, nz, 1f, 0f)
        v.addVertex(p0[0], p0[1], p0[2], nx, ny, nz, 0f, 1f)
        v.addVertex(p2[0], p2[1], p2[2], nx, ny, nz, 1f, 0f)
        v.addVertex(p3[0], p3[1], p3[2], nx, ny, nz, 0f, 0f)
    }

    fun createBox(): GlMesh {
        val v = mutableListOf<Float>()
        val h = 0.5f
        addQuad(v, floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h), floatArrayOf(-h, h, h), 0f, 0f, 1f)
        addQuad(v, floatArrayOf(h, -h, -h), floatArrayOf(-h, -h, -h), floatArrayOf(-h, h, -h), floatArrayOf(h, h, -h), 0f, 0f, -1f)
        addQuad(v, floatArrayOf(h, -h, h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h), 1f, 0f, 0f)
        addQuad(v, floatArrayOf(-h, -h, -h), floatArrayOf(-h, -h, h), floatArrayOf(-h, h, h), floatArrayOf(-h, h, -h), -1f, 0f, 0f)
        addQuad(v, floatArrayOf(-h, h, h), floatArrayOf(h, h, h), floatArrayOf(h, h, -h), floatArrayOf(-h, h, -h), 0f, 1f, 0f)
        addQuad(v, floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h), 0f, -1f, 0f)
        return GlMesh(v.toFloatArray())
    }

    fun createCylinder(segments: Int = 16): GlMesh {
        val v = mutableListOf<Float>()
        val halfH = 0.5f
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            val r = 0.5f
            val u0 = i.toFloat() / segments
            val u1 = (i + 1).toFloat() / segments

            v.addVertex(r * c0, -halfH, r * s0, c0, 0f, s0, u0, 1f)
            v.addVertex(r * c1, -halfH, r * s1, c1, 0f, s1, u1, 1f)
            v.addVertex(r * c1, halfH, r * s1, c1, 0f, s1, u1, 0f)
            v.addVertex(r * c0, -halfH, r * s0, c0, 0f, s0, u0, 1f)
            v.addVertex(r * c1, halfH, r * s1, c1, 0f, s1, u1, 0f)
            v.addVertex(r * c0, halfH, r * s0, c0, 0f, s0, u0, 0f)

            v.addVertex(0f, halfH, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
            v.addVertex(r * c0, halfH, r * s0, 0f, 1f, 0f, 0.5f + 0.5f * c0, 0.5f + 0.5f * s0)
            v.addVertex(r * c1, halfH, r * s1, 0f, 1f, 0f, 0.5f + 0.5f * c1, 0.5f + 0.5f * s1)
        }
        return GlMesh(v.toFloatArray())
    }

    /**
     * Tapered organic skeletal limb pivoted at origin (0,0,0) extending along -Y to -1.0
     * with smooth muscular bulge and spherical joint caps so limbs never show hard box seams.
     */
    fun createSkeletalLimbSegment(
        topRadius: Float = 0.52f,
        midRadius: Float = 0.56f,
        botRadius: Float = 0.36f,
        segments: Int = 14
    ): GlMesh {
        val v = mutableListOf<Float>()
        val ySteps = floatArrayOf(0.06f, -0.18f, -0.52f, -0.86f, -1.04f)
        val rSteps = floatArrayOf(topRadius * 0.65f, topRadius, midRadius, botRadius, botRadius * 0.60f)

        for (band in 0 until ySteps.size - 1) {
            val y0 = ySteps[band]
            val y1 = ySteps[band + 1]
            val r0 = rSteps[band]
            val r1 = rSteps[band + 1]
            val nySlope = (r0 - r1) / ((y0 - y1).coerceAtLeast(0.05f))

            for (i in 0 until segments) {
                val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)

                val n0Len = sqrt(c0 * c0 + nySlope * nySlope + s0 * s0).coerceAtLeast(0.01f)
                val n1Len = sqrt(c1 * c1 + nySlope * nySlope + s1 * s1).coerceAtLeast(0.01f)

                val u0 = i.toFloat() / segments
                val u1 = (i + 1).toFloat() / segments
                val v0 = band.toFloat() / (ySteps.size - 1)
                val v1 = (band + 1).toFloat() / (ySteps.size - 1)

                v.addVertex(r0 * c0, y0, r0 * s0, c0 / n0Len, nySlope / n0Len, s0 / n0Len, u0, v0)
                v.addVertex(r1 * c0, y1, r1 * s0, c0 / n0Len, nySlope / n0Len, s0 / n0Len, u0, v1)
                v.addVertex(r1 * c1, y1, r1 * s1, c1 / n1Len, nySlope / n1Len, s1 / n1Len, u1, v1)

                v.addVertex(r0 * c0, y0, r0 * s0, c0 / n0Len, nySlope / n0Len, s0 / n0Len, u0, v0)
                v.addVertex(r1 * c1, y1, r1 * s1, c1 / n1Len, nySlope / n1Len, s1 / n1Len, u1, v1)
                v.addVertex(r0 * c1, y0, r0 * s1, c1 / n1Len, nySlope / n1Len, s1 / n1Len, u1, v0)
            }
        }
        return GlMesh(v.toFloatArray())
    }

    /**
     * Athletic contoured torso pivoted at pelvis (y = 0) rising to shoulders/neck (y = +1.0).
     * V-tapered ribcage, rounded shoulders, pectoral depth, and waist contour.
     */
    fun createAthleticTorso(segments: Int = 18): GlMesh {
        val v = mutableListOf<Float>()
        val yLevels = floatArrayOf(0.0f, 0.25f, 0.55f, 0.85f, 1.00f)
        val rxLevels = floatArrayOf(0.38f, 0.36f, 0.44f, 0.50f, 0.24f)
        val rzLevels = floatArrayOf(0.28f, 0.26f, 0.31f, 0.29f, 0.20f)

        for (band in 0 until yLevels.size - 1) {
            val y0 = yLevels[band]
            val y1 = yLevels[band + 1]
            val rx0 = rxLevels[band]; val rz0 = rzLevels[band]
            val rx1 = rxLevels[band + 1]; val rz1 = rzLevels[band + 1]

            for (i in 0 until segments) {
                val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)

                val u0 = i.toFloat() / segments
                val u1 = (i + 1).toFloat() / segments
                val v0 = 1f - y0
                val v1 = 1f - y1

                v.addVertex(rx0 * c0, y0, rz0 * s0, c0, 0.1f, s0, u0, v0)
                v.addVertex(rx1 * c0, y1, rz1 * s0, c0, 0.15f, s0, u0, v1)
                v.addVertex(rx1 * c1, y1, rz1 * s1, c1, 0.15f, s1, u1, v1)

                v.addVertex(rx0 * c0, y0, rz0 * s0, c0, 0.1f, s0, u0, v0)
                v.addVertex(rx1 * c1, y1, rz1 * s1, c1, 0.15f, s1, u1, v1)
                v.addVertex(rx0 * c1, y0, rz0 * s1, c1, 0.1f, s1, u1, v0)
            }
        }
        return GlMesh(v.toFloatArray())
    }

    /**
     * Authentic English-willow cricket bat pivoted at handle top (0,0,0) extending down -Y to -1.0:
     * oval grip handle (-0.30..0), contoured shoulders, flat front face, angled spine ridge on back.
     */
    fun createCricketBatMesh(): GlMesh {
        val v = mutableListOf<Float>()
        // Flat front hitting face (-0.30 -> -0.98)
        val w = 0.056f
        val topY = -0.28f
        val botY = -0.98f
        val spineZ = -0.044f
        val faceZ = 0.016f

        // Front face (+Z)
        addQuad(v, floatArrayOf(-w, botY, faceZ), floatArrayOf(w, botY, faceZ), floatArrayOf(w, topY, faceZ), floatArrayOf(-w, topY, faceZ), 0f, 0f, 1f)
        // Left bevel to back spine
        addQuad(v, floatArrayOf(0f, botY, spineZ), floatArrayOf(-w, botY, faceZ), floatArrayOf(-w, topY, faceZ), floatArrayOf(0f, topY, spineZ * 0.7f), -0.7f, 0f, -0.7f)
        // Right bevel to back spine
        addQuad(v, floatArrayOf(w, botY, faceZ), floatArrayOf(0f, botY, spineZ), floatArrayOf(0f, topY, spineZ * 0.7f), floatArrayOf(w, topY, faceZ), 0.7f, 0f, -0.7f)
        // Shoulders & toe cap
        addQuad(v, floatArrayOf(-w, topY, faceZ), floatArrayOf(w, topY, faceZ), floatArrayOf(0.018f, -0.22f, faceZ * 0.5f), floatArrayOf(-0.018f, -0.22f, faceZ * 0.5f), 0f, 0.7f, 0.7f)
        addQuad(v, floatArrayOf(-w, botY, faceZ), floatArrayOf(0f, botY, spineZ), floatArrayOf(w, botY, faceZ), floatArrayOf(-w, botY, faceZ), 0f, -1f, 0f)
        return GlMesh(v.toFloatArray())
    }

    /**
     * Sculpted curved batting helmet shell with front peak visor.
     */
    fun createHelmetWithPeak(rings: Int = 8, sectors: Int = 14): GlMesh {
        val v = mutableListOf<Float>()
        val radius = 0.54f
        for (r in 0 until (rings * 0.68f).toInt()) {
            val phi0 = (r.toFloat() / rings) * PI.toFloat()
            val phi1 = ((r + 1).toFloat() / rings) * PI.toFloat()
            for (s in 0 until sectors) {
                val theta0 = (s.toFloat() / sectors) * 2f * PI.toFloat()
                val theta1 = ((s + 1).toFloat() / sectors) * 2f * PI.toFloat()
                fun pt(phi: Float, theta: Float): FloatArray {
                    val nx = sin(phi) * cos(theta)
                    val ny = cos(phi)
                    val nz = sin(phi) * sin(theta)
                    return floatArrayOf(radius * nx, radius * ny, radius * nz, nx, ny, nz)
                }
                val p00 = pt(phi0, theta0); val p10 = pt(phi1, theta0)
                val p11 = pt(phi1, theta1); val p01 = pt(phi0, theta1)
                v.addVertex(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5], 0f, 0f)
                v.addVertex(p10[0], p10[1], p10[2], p10[3], p10[4], p10[5], 0f, 1f)
                v.addVertex(p11[0], p11[1], p11[2], p11[3], p11[4], p11[5], 1f, 1f)

                v.addVertex(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5], 0f, 0f)
                v.addVertex(p11[0], p11[1], p11[2], p11[3], p11[4], p11[5], 1f, 1f)
                v.addVertex(p01[0], p01[1], p01[2], p01[3], p01[4], p01[5], 1f, 0f)
            }
        }
        // Visor peak projecting toward +Z
        addQuad(
            v,
            floatArrayOf(-0.42f, 0.08f, 0.44f),
            floatArrayOf(0.42f, 0.08f, 0.44f),
            floatArrayOf(0.30f, -0.02f, 0.72f),
            floatArrayOf(-0.30f, -0.02f, 0.72f),
            0f, 0.9f, 0.4f
        )
        return GlMesh(v.toFloatArray())
    }

    /**
     * Triangular prism padded boundary cushion (Toblerone advertising boards around the oval).
     */
    fun createBoundaryCushion(): GlMesh {
        val v = mutableListOf<Float>()
        val hw = 0.5f; val h = 0.5f; val d = 0.5f
        // Front slope facing the field (-Z/+Z symmetric prism)
        addQuad(v, floatArrayOf(-hw, -h, d), floatArrayOf(hw, -h, d), floatArrayOf(hw, h, 0f), floatArrayOf(-hw, h, 0f), 0f, 0.7f, 0.7f)
        addQuad(v, floatArrayOf(hw, -h, -d), floatArrayOf(-hw, -h, -d), floatArrayOf(-hw, h, 0f), floatArrayOf(hw, h, 0f), 0f, 0.7f, -0.7f)
        // Left & right end caps
        v.addVertex(-hw, -h, -d, -1f, 0f, 0f, 0f, 1f)
        v.addVertex(-hw, -h, d, -1f, 0f, 0f, 1f, 1f)
        v.addVertex(-hw, h, 0f, -1f, 0f, 0f, 0.5f, 0f)
        v.addVertex(hw, -h, d, 1f, 0f, 0f, 0f, 1f)
        v.addVertex(hw, -h, -d, 1f, 0f, 0f, 1f, 1f)
        v.addVertex(hw, h, 0f, 1f, 0f, 0f, 0.5f, 0f)
        return GlMesh(v.toFloatArray())
    }

    fun createSphere(rings: Int = 12, sectors: Int = 18): GlMesh {
        val v = mutableListOf<Float>()
        val radius = 0.5f
        for (r in 0 until rings) {
            val phi0 = (r.toFloat() / rings) * PI.toFloat()
            val phi1 = ((r + 1).toFloat() / rings) * PI.toFloat()
            for (s in 0 until sectors) {
                val theta0 = (s.toFloat() / sectors) * 2f * PI.toFloat()
                val theta1 = ((s + 1).toFloat() / sectors) * 2f * PI.toFloat()

                fun pt(phi: Float, theta: Float): FloatArray {
                    val nx = sin(phi) * cos(theta)
                    val ny = cos(phi)
                    val nz = sin(phi) * sin(theta)
                    return floatArrayOf(radius * nx, radius * ny, radius * nz, nx, ny, nz, theta / (2f * PI.toFloat()), phi / PI.toFloat())
                }
                val p00 = pt(phi0, theta0); val p10 = pt(phi1, theta0)
                val p11 = pt(phi1, theta1); val p01 = pt(phi0, theta1)

                v.addVertex(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5], p00[6], p00[7])
                v.addVertex(p10[0], p10[1], p10[2], p10[3], p10[4], p10[5], p10[6], p10[7])
                v.addVertex(p11[0], p11[1], p11[2], p11[3], p11[4], p11[5], p11[6], p11[7])

                v.addVertex(p00[0], p00[1], p00[2], p00[3], p00[4], p00[5], p00[6], p00[7])
                v.addVertex(p11[0], p11[1], p11[2], p11[3], p11[4], p11[5], p11[6], p11[7])
                v.addVertex(p01[0], p01[1], p01[2], p01[3], p01[4], p01[5], p01[6], p01[7])
            }
        }
        return GlMesh(v.toFloatArray())
    }

    fun createDisc(segments: Int = 56): GlMesh {
        val v = mutableListOf<Float>()
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            v.addVertex(0f, 0f, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
            v.addVertex(c1, 0f, s1, 0f, 1f, 0f, 0.5f + 0.5f * c1, 0.5f + 0.5f * s1)
            v.addVertex(c0, 0f, s0, 0f, 1f, 0f, 0.5f + 0.5f * c0, 0.5f + 0.5f * s0)
        }
        return GlMesh(v.toFloatArray())
    }

    fun createStadiumTierRing(
        innerR: Float,
        outerR: Float,
        yBottom: Float,
        yTop: Float,
        segments: Int = 48,
        steps: Int = 5
    ): GlMesh {
        val v = mutableListOf<Float>()
        val dr = (outerR - innerR) / steps.coerceAtLeast(1)
        val dy = (yTop - yBottom) / steps.coerceAtLeast(1)
        for (st in 0 until steps) {
            val r0 = innerR + st * dr
            val r1 = r0 + dr
            val yb = yBottom + st * dy
            val yt = yb + dy
            val v0 = 1f - (st.toFloat() / steps)
            val v1 = 1f - ((st + 1).toFloat() / steps)
            for (i in 0 until segments) {
                val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
                val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val u0 = (i.toFloat() / segments) * 8f
                val u1 = ((i + 1).toFloat() / segments) * 8f

                val nx = -(c0 + c1) * 0.5f
                val nz = -(s0 + s1) * 0.5f

                // Step riser facing field
                v.addVertex(r0 * c0, yb, r0 * s0, nx, 0.25f, nz, u0, v0)
                v.addVertex(r1 * c0, yt, r1 * s0, nx, 0.75f, nz, u0, v1)
                v.addVertex(r1 * c1, yt, r1 * s1, nx, 0.75f, nz, u1, v1)

                v.addVertex(r0 * c0, yb, r0 * s0, nx, 0.25f, nz, u0, v0)
                v.addVertex(r1 * c1, yt, r1 * s1, nx, 0.75f, nz, u1, v1)
                v.addVertex(r0 * c1, yb, r0 * s1, nx, 0.25f, nz, u1, v0)
            }
        }
        return GlMesh(v.toFloatArray())
    }

    fun createCone(segments: Int = 14): GlMesh {
        val v = mutableListOf<Float>()
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * 2f * PI.toFloat()
            val a1 = ((i + 1).toFloat() / segments) * 2f * PI.toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            v.addVertex(0f, 0.5f, 0f, 0f, 1f, 0f, 0.5f, 0f)
            v.addVertex(0.5f * c0, -0.5f, 0.5f * s0, c0, 0.4f, s0, 0f, 1f)
            v.addVertex(0.5f * c1, -0.5f, 0.5f * s1, c1, 0.4f, s1, 1f, 1f)
        }
        return GlMesh(v.toFloatArray())
    }
}
