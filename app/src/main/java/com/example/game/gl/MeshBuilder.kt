package com.example.game.gl

import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Generates smooth-normal procedural 3D meshes and supports batching static smooth
 * stadium geometry + cheering crowd into a single StaticColorMesh VAO.
 */
object MeshBuilder {

    class RawMesh(val vertices: FloatArray, val indices: ShortArray)

    private class MeshData {
        val verts = ArrayList<Float>(512)
        val inds = ArrayList<Short>(1024)

        fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float): Short {
            val idx = (verts.size / 8).toShort()
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            verts.add(x); verts.add(y); verts.add(z)
            verts.add(nx / len); verts.add(ny / len); verts.add(nz / len)
            verts.add(u); verts.add(v)
            return idx
        }

        fun addTri(a: Short, b: Short, c: Short) {
            inds.add(a); inds.add(b); inds.add(c)
        }

        fun addQuad(a: Short, b: Short, c: Short, d: Short) {
            inds.add(a); inds.add(b); inds.add(c)
            inds.add(a); inds.add(c); inds.add(d)
        }

        fun buildRaw(): RawMesh = RawMesh(verts.toFloatArray(), inds.toShortArray())
        fun build(): GlMesh = GlMesh(verts.toFloatArray(), inds.toShortArray())
    }

    /** Batches smooth primitives into one single StaticColorMesh VAO for ultra-fast rendering. */
    class StaticBatchBuilder {
        private val verts = ArrayList<Float>(65536)
        private val inds = ArrayList<Int>(65536)
        private val pIn = FloatArray(4)
        private val pOut = FloatArray(4)
        private val nIn = FloatArray(4)
        private val nOut = FloatArray(4)

        fun add(
            raw: RawMesh,
            modelMatrix: FloatArray,
            r: Float,
            g: Float,
            b: Float,
            cheerWeight: Float = 0f,
            phaseOrEmissive: Float = 0f
        ) {
            val baseVertex = verts.size / 11
            val vCount = raw.vertices.size / 8
            for (i in 0 until vCount) {
                val off = i * 8
                pIn[0] = raw.vertices[off]
                pIn[1] = raw.vertices[off + 1]
                pIn[2] = raw.vertices[off + 2]
                pIn[3] = 1f
                Matrix.multiplyMV(pOut, 0, modelMatrix, 0, pIn, 0)

                nIn[0] = raw.vertices[off + 3]
                nIn[1] = raw.vertices[off + 4]
                nIn[2] = raw.vertices[off + 5]
                nIn[3] = 0f
                Matrix.multiplyMV(nOut, 0, modelMatrix, 0, nIn, 0)
                val nLen = sqrt(nOut[0] * nOut[0] + nOut[1] * nOut[1] + nOut[2] * nOut[2]).coerceAtLeast(1e-5f)

                verts.add(pOut[0]); verts.add(pOut[1]); verts.add(pOut[2])
                verts.add(nOut[0] / nLen); verts.add(nOut[1] / nLen); verts.add(nOut[2] / nLen)
                verts.add(r); verts.add(g); verts.add(b)
                verts.add(cheerWeight); verts.add(phaseOrEmissive)
            }
            for (idx in raw.indices) {
                inds.add(baseVertex + (idx.toInt() and 0xFFFF))
            }
        }

        fun build(): StaticColorMesh = StaticColorMesh(verts.toFloatArray(), inds.toIntArray())
    }

    fun createSphereRaw(stacks: Int = 14, slices: Int = 20): RawMesh {
        val m = MeshData()
        for (i in 0..stacks) {
            val v = i.toFloat() / stacks
            val phi = v * PI.toFloat()
            val sinPhi = sin(phi)
            val cosPhi = cos(phi)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = u * (2.0 * PI).toFloat()
                val x = cos(theta) * sinPhi
                val y = cosPhi
                val z = sin(theta) * sinPhi
                m.addVertex(x, y, z, x, y, z, u, v)
            }
        }
        val ring = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * ring + j).toShort()
                val b = ((i + 1) * ring + j).toShort()
                val c = ((i + 1) * ring + j + 1).toShort()
                val d = (i * ring + j + 1).toShort()
                m.addQuad(a, d, c, b)
            }
        }
        return m.buildRaw()
    }

    fun createSphere(stacks: Int = 14, slices: Int = 20): GlMesh =
        createSphereRaw(stacks, slices).let { GlMesh(it.vertices, it.indices) }

    fun createCapsule(
        radius: Float = 0.5f,
        cylinderHeight: Float = 1.0f,
        hemiStacks: Int = 6,
        slices: Int = 16
    ): GlMesh {
        val m = MeshData()
        val halfCyl = cylinderHeight * 0.5f
        val profile = ArrayList<Triple<Float, Float, Float>>()

        for (i in 0..hemiStacks) {
            val angle = (i.toFloat() / hemiStacks) * (PI * 0.5).toFloat()
            profile.add(Triple(radius * sin(angle), halfCyl + radius * cos(angle), cos(angle)))
        }
        for (i in 0..hemiStacks) {
            val angle = (PI * 0.5).toFloat() + (i.toFloat() / hemiStacks) * (PI * 0.5).toFloat()
            profile.add(Triple(radius * sin(angle), -halfCyl + radius * cos(angle), cos(angle)))
        }

        val totalRings = profile.size
        for (i in 0 until totalRings) {
            val (r, y, ny) = profile[i]
            val nr = sqrt((1f - ny * ny).coerceAtLeast(0f))
            val v = i.toFloat() / (totalRings - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = u * (2.0 * PI).toFloat()
                val cx = cos(theta)
                val cz = sin(theta)
                m.addVertex(r * cx, y, r * cz, nr * cx, ny, nr * cz, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until totalRings - 1) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                m.addQuad(a, d, c, b)
            }
        }
        return m.build()
    }

    fun createTorsoRaw(slices: Int = 18): RawMesh {
        val m = MeshData()
        val rings = listOf(
            floatArrayOf(0.52f, 0.00f, 0.00f, 1.00f),
            floatArrayOf(0.49f, 0.24f, 0.20f, 0.80f),
            floatArrayOf(0.41f, 0.44f, 0.34f, 0.45f),
            floatArrayOf(0.28f, 0.50f, 0.37f, 0.12f),
            floatArrayOf(0.08f, 0.46f, 0.35f, -0.05f),
            floatArrayOf(-0.14f, 0.43f, 0.34f, -0.08f),
            floatArrayOf(-0.34f, 0.45f, 0.35f, -0.15f),
            floatArrayOf(-0.46f, 0.38f, 0.30f, -0.55f),
            floatArrayOf(-0.52f, 0.00f, 0.00f, -1.00f)
        )
        for (i in rings.indices) {
            val y = rings[i][0]; val rx = rings[i][1]; val rz = rings[i][2]; val ny = rings[i][3]
            val nr = sqrt((1f - ny * ny).coerceAtLeast(0f))
            val v = i.toFloat() / (rings.size - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = u * (2.0 * PI).toFloat()
                val cx = cos(theta); val cz = sin(theta)
                m.addVertex(rx * cx, y, rz * cz, nr * cx, ny, nr * cz, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until rings.size - 1) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                m.addQuad(a, d, c, b)
            }
        }
        return m.buildRaw()
    }

    fun createTorso(slices: Int = 18): GlMesh =
        createTorsoRaw(slices).let { GlMesh(it.vertices, it.indices) }

    fun createHairCap(stacks: Int = 10, slices: Int = 18): GlMesh {
        val m = MeshData()
        for (i in 0..stacks) {
            val v = i.toFloat() / stacks
            val phi = v * (PI * 0.62).toFloat()
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = u * (2.0 * PI).toFloat()
                val cx = cos(theta); val cz = sin(theta)
                val frontOpen = ((cz + 0.15f).coerceAtLeast(0f)) * v * 0.64f
                val effectivePhi = (phi - frontOpen).coerceAtLeast(0f)
                val sp = sin(effectivePhi); val cp = cos(effectivePhi)
                val quiff = if (cz > 0.1f && cp > 0.35f) 0.14f * cz * cp else 0f
                val sideWave = 0.03f * sin(theta * 5f) * sp
                val r = 1.07f + quiff + sideWave
                m.addVertex(cx * sp * r, cp * (1.06f + quiff * 0.9f), cz * sp * r, cx * sp, cp, cz * sp, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                m.addQuad(a, d, c, b)
            }
        }
        return m.build()
    }

    fun createCylinderRaw(slices: Int = 14): RawMesh {
        val m = MeshData()
        for (i in 0..1) {
            val y = if (i == 0) 0.5f else -0.5f
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = u * (2.0 * PI).toFloat()
                val cx = cos(theta); val cz = sin(theta)
                m.addVertex(cx, y, cz, cx, 0f, cz, u, i.toFloat())
            }
        }
        val stride = slices + 1
        for (j in 0 until slices) {
            m.addQuad(j.toShort(), (j + 1).toShort(), (stride + j + 1).toShort(), (stride + j).toShort())
        }
        val topCenter = m.addVertex(0f, 0.5f, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
        val topStart = (m.verts.size / 8).toShort()
        for (j in 0..slices) {
            val theta = (j.toFloat() / slices) * (2.0 * PI).toFloat()
            m.addVertex(cos(theta), 0.5f, sin(theta), 0f, 1f, 0f, 0.5f, 0.5f)
        }
        for (j in 0 until slices) {
            m.addTri(topCenter, (topStart + j + 1).toShort(), (topStart + j).toShort())
        }
        val botCenter = m.addVertex(0f, -0.5f, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
        val botStart = (m.verts.size / 8).toShort()
        for (j in 0..slices) {
            val theta = (j.toFloat() / slices) * (2.0 * PI).toFloat()
            m.addVertex(cos(theta), -0.5f, sin(theta), 0f, -1f, 0f, 0.5f, 0.5f)
        }
        for (j in 0 until slices) {
            m.addTri(botCenter, (botStart + j).toShort(), (botStart + j + 1).toShort())
        }
        return m.buildRaw()
    }

    fun createCylinder(slices: Int = 14): GlMesh =
        createCylinderRaw(slices).let { GlMesh(it.vertices, it.indices) }

    fun createInvertedCone(slices: Int = 16): GlMesh {
        val m = MeshData()
        val tip = m.addVertex(0f, -0.5f, 0f, 0f, -1f, 0f, 0.5f, 1f)
        val rimStart = (m.verts.size / 8).toShort()
        for (j in 0..slices) {
            val u = j.toFloat() / slices
            val theta = u * (2.0 * PI).toFloat()
            val cx = cos(theta); val cz = sin(theta)
            m.addVertex(cx * 0.5f, 0.5f, cz * 0.5f, cx * 0.89f, -0.45f, cz * 0.89f, u, 0f)
        }
        for (j in 0 until slices) {
            m.addTri(tip, (rimStart + j).toShort(), (rimStart + j + 1).toShort())
        }
        val topCenter = m.addVertex(0f, 0.5f, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
        val capStart = (m.verts.size / 8).toShort()
        for (j in 0..slices) {
            val theta = (j.toFloat() / slices) * (2.0 * PI).toFloat()
            m.addVertex(cos(theta) * 0.5f, 0.5f, sin(theta) * 0.5f, 0f, 1f, 0f, 0.5f, 0.5f)
        }
        for (j in 0 until slices) {
            m.addTri(topCenter, (capStart + j + 1).toShort(), (capStart + j).toShort())
        }
        return m.build()
    }

    fun createHorizontalPlane(width: Float, depth: Float, subX: Int = 1, subZ: Int = 1): GlMesh {
        val m = MeshData()
        val hw = width * 0.5f; val hd = depth * 0.5f
        for (iz in 0..subZ) {
            val vz = iz.toFloat() / subZ
            val z = -hd + vz * depth
            for (ix in 0..subX) {
                val ux = ix.toFloat() / subX
                val x = -hw + ux * width
                m.addVertex(x, 0f, z, 0f, 1f, 0f, ux, vz)
            }
        }
        val stride = subX + 1
        for (iz in 0 until subZ) {
            for (ix in 0 until subX) {
                val a = (iz * stride + ix).toShort()
                val b = ((iz + 1) * stride + ix).toShort()
                val c = ((iz + 1) * stride + ix + 1).toShort()
                val d = (iz * stride + ix + 1).toShort()
                m.addQuad(a, b, c, d)
            }
        }
        return m.build()
    }

    fun createVerticalQuad(width: Float = 1f, height: Float = 1f): GlMesh {
        val m = MeshData()
        val hw = width * 0.5f; val hh = height * 0.5f
        val a = m.addVertex(-hw, -hh, 0f, 0f, 0f, 1f, 0f, 1f)
        val b = m.addVertex(hw, -hh, 0f, 0f, 0f, 1f, 1f, 1f)
        val c = m.addVertex(hw, hh, 0f, 0f, 0f, 1f, 1f, 0f)
        val d = m.addVertex(-hw, hh, 0f, 0f, 0f, 1f, 0f, 0f)
        m.addQuad(a, b, c, d)
        return m.build()
    }

    fun createGoalNet(depth: Float = 1.9f, halfW: Float = 2.85f, height: Float = 2.35f): GlMesh {
        val m = MeshData()
        val topBackX = -depth * 0.72f
        val botBackX = -depth
        val subU = 8
        val subV = 5
        val backBase = (m.verts.size / 8).toShort()
        for (iv in 0..subV) {
            val v = iv.toFloat() / subV
            val y = v * height
            val x = botBackX + (topBackX - botBackX) * v
            for (iu in 0..subU) {
                val u = iu.toFloat() / subU
                val z = -halfW + u * (halfW * 2f)
                m.addVertex(x, y, z, 1f, 0.2f, 0f, u * 18f, v * 8f)
            }
        }
        val stride = subU + 1
        for (iv in 0 until subV) {
            for (iu in 0 until subU) {
                val a = (backBase + iv * stride + iu).toShort()
                val b = (backBase + (iv + 1) * stride + iu).toShort()
                val c = (backBase + (iv + 1) * stride + iu + 1).toShort()
                val d = (backBase + iv * stride + iu + 1).toShort()
                m.addQuad(a, b, c, d)
            }
        }
        val r0 = m.addVertex(0f, height, -halfW, 0f, 1f, 0f, 0f, 0f)
        val r1 = m.addVertex(0f, height, halfW, 0f, 1f, 0f, 18f, 0f)
        val r2 = m.addVertex(topBackX, height, halfW, 0f, 1f, 0f, 18f, 5f)
        val r3 = m.addVertex(topBackX, height, -halfW, 0f, 1f, 0f, 0f, 5f)
        m.addQuad(r0, r1, r2, r3)

        val l0 = m.addVertex(0f, 0f, -halfW, 0f, 0f, -1f, 0f, 0f)
        val l1 = m.addVertex(botBackX, 0f, -halfW, 0f, 0f, -1f, 6f, 0f)
        val l2 = m.addVertex(topBackX, height, -halfW, 0f, 0f, -1f, 5f, 8f)
        val l3 = m.addVertex(0f, height, -halfW, 0f, 0f, -1f, 0f, 8f)
        m.addQuad(l0, l1, l2, l3)

        val s0 = m.addVertex(0f, 0f, halfW, 0f, 0f, 1f, 0f, 0f)
        val s1 = m.addVertex(0f, height, halfW, 0f, 0f, 1f, 0f, 8f)
        val s2 = m.addVertex(topBackX, height, halfW, 0f, 0f, 1f, 5f, 8f)
        val s3 = m.addVertex(botBackX, 0f, halfW, 0f, 0f, 1f, 6f, 0f)
        m.addQuad(s0, s1, s2, s3)

        return m.build()
    }

    fun createRoundedBoxRaw(sx: Float = 1f, sy: Float = 1f, sz: Float = 1f): RawMesh {
        val m = MeshData()
        val stacks = 8
        val slices = 12
        val exp = 0.38f
        fun spow(v: Float, e: Float): Float {
            val s = if (v < 0f) -1f else 1f
            return s * Math.pow(kotlin.math.abs(v).toDouble(), e.toDouble()).toFloat()
        }
        for (i in 0..stacks) {
            val v = i.toFloat() / stacks
            val phi = (v - 0.5f) * PI.toFloat()
            val cPhi = cos(phi); val sPhi = sin(phi)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = u * (2.0 * PI).toFloat()
                val cTh = cos(theta); val sTh = sin(theta)
                val px = spow(cPhi, exp) * spow(cTh, exp) * sx * 0.5f
                val py = spow(sPhi, exp) * sy * 0.5f
                val pz = spow(cPhi, exp) * spow(sTh, exp) * sz * 0.5f
                val nx = spow(cPhi, 2f - exp) * spow(cTh, 2f - exp) / sx
                val ny = spow(sPhi, 2f - exp) / sy
                val nz = spow(cPhi, 2f - exp) * spow(sTh, 2f - exp) / sz
                m.addVertex(px, py, pz, nx, ny, nz, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                m.addQuad(a, b, c, d)
            }
        }
        return m.buildRaw()
    }

    fun createRoundedBox(sx: Float = 1f, sy: Float = 1f, sz: Float = 1f): GlMesh =
        createRoundedBoxRaw(sx, sy, sz).let { GlMesh(it.vertices, it.indices) }
}
