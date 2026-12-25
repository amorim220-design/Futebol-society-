package com.example.game.gl

import android.opengl.Matrix
import com.example.game.engine.PitchSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Builds the neighborhood society arena at night: concrete stands with a seated crowd, wire
 * fences on low walls, team shelters, printed boards, leafy trees and dim city blocks.
 *
 * Vertex color convention: r <= -2 means "away club shirt" and -2 < r < 0 means "home club
 * shirt"; in both cases g holds a brightness factor. The shader replaces it with the kit color.
 */
object StadiumBuilder {
    const val MAT_LAMP = -1f
    const val MAT_BUILDING = -2f

    /** Lamp head centers; the renderer places glows and beams on the same spots. */
    val towers = arrayOf(
        floatArrayOf(-15.0f, 11.6f, -23.0f),
        floatArrayOf(15.0f, 11.6f, -23.0f),
        floatArrayOf(-41.0f, 13.0f, 8.0f),
        floatArrayOf(41.0f, 13.0f, 8.0f)
    )

    private const val WALL_Z = -18.1f
    private const val WALL_X = 27.6f

    private class Batch {
        val v = FloatList(900_000)
        private val idx = IntList(400_000)
        private val extra = IntList(200_000)

        /** While true, triangles go to the end of the mesh, which weak devices do not draw. */
        var optional = false
        private val p = FloatArray(4)
        private val q = FloatArray(4)

        fun vert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, b: Float, w: Float, ph: Float): Int {
            val id = v.size / 11
            val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
            v.add(x); v.add(y); v.add(z)
            v.add(nx / l); v.add(ny / l); v.add(nz / l)
            v.add(r); v.add(g); v.add(b)
            v.add(w); v.add(ph)
            return id
        }

        fun tri(a: Int, b: Int, c: Int) {
            val out = if (optional) extra else idx
            out.add(a); out.add(b); out.add(c)
        }

        /** Adds a unit mesh under a matrix; normals use the inverse scale so stretched shapes shade right. */
        fun mesh(raw: MeshBuilder.RawMesh, m: FloatArray, r: Float, g: Float, b: Float, w: Float = 0f, ph: Float = 0f) {
            val base = v.size / 11
            val sx = m[0] * m[0] + m[1] * m[1] + m[2] * m[2]
            val sy = m[4] * m[4] + m[5] * m[5] + m[6] * m[6]
            val sz = m[8] * m[8] + m[9] * m[9] + m[10] * m[10]
            for (i in 0 until raw.vertices.size / 8) {
                val o = i * 8
                p[0] = raw.vertices[o]; p[1] = raw.vertices[o + 1]; p[2] = raw.vertices[o + 2]; p[3] = 1f
                Matrix.multiplyMV(q, 0, m, 0, p, 0)
                val x = q[0]; val y = q[1]; val z = q[2]
                p[0] = raw.vertices[o + 3] / sx; p[1] = raw.vertices[o + 4] / sy; p[2] = raw.vertices[o + 5] / sz; p[3] = 0f
                Matrix.multiplyMV(q, 0, m, 0, p, 0)
                vert(x, y, z, q[0], q[1], q[2], r, g, b, w, ph)
            }
            for (i in raw.indices) idx.add(base + (i.toInt() and 0xFFFF))
        }

        fun build() = StaticColorMesh(v.toArray(), idx.toArray() + extra.toArray(), essentialCount = idx.size)
    }

    private class FloatList(cap: Int) {
        private var a = FloatArray(cap)
        var size = 0
            private set
        fun add(f: Float) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = f }
        fun toArray(): FloatArray = a.copyOf(size)
    }

    private class IntList(cap: Int) {
        private var a = IntArray(cap)
        var size = 0
            private set
        fun add(i: Int) { if (size == a.size) a = a.copyOf(size * 2); a[size++] = i }
        fun toArray(): IntArray = a.copyOf(size)
    }

    private val m = FloatArray(16)
    private fun at(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float): FloatArray {
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, x, y, z)
        Matrix.scaleM(m, 0, sx, sy, sz)
        return m
    }

    /** Sharp-edged unit box with outward winding. */
    private val hardBox: MeshBuilder.RawMesh by lazy {
        val verts = ArrayList<Float>()
        val inds = ArrayList<Short>()
        fun face(n: FloatArray, u: FloatArray) {
            val w = floatArrayOf(n[1] * u[2] - n[2] * u[1], n[2] * u[0] - n[0] * u[2], n[0] * u[1] - n[1] * u[0])
            val base = verts.size / 8
            for ((a, b) in listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)) {
                for (k in 0..2) verts.add((n[k] + u[k] * a + w[k] * b) * 0.5f)
                for (k in 0..2) verts.add(n[k])
                verts.add(a * 0.5f + 0.5f); verts.add(b * 0.5f + 0.5f)
            }
            for (i in intArrayOf(0, 1, 2, 0, 2, 3)) inds.add((base + i).toShort())
        }
        for (s in floatArrayOf(-1f, 1f)) {
            face(floatArrayOf(s, 0f, 0f), floatArrayOf(0f, 1f, 0f))
            face(floatArrayOf(0f, s, 0f), floatArrayOf(0f, 0f, 1f))
            face(floatArrayOf(0f, 0f, s), floatArrayOf(1f, 0f, 0f))
        }
        MeshBuilder.RawMesh(verts.toFloatArray(), inds.toShortArray())
    }

    fun buildArena(crowdDensity: Float): StaticColorMesh {
        val b = Batch()
        val cyl = MeshBuilder.createCylinderRaw(slices = 10)
        wallsAndFence(b, cyl)
        farStands(b, crowdDensity)
        sideStands(b, crowdDensity)
        clubhouse(b)
        shelters(b, cyl)
        floodlights(b, cyl)
        trees(b)
        skyline(b)
        return b.build()
    }

    private fun box(b: Batch, x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, c: FloatArray, mat: Float = 0f) =
        b.mesh(hardBox, at(x, y, z, sx, sy, sz), c[0], c[1], c[2], 0f, mat)

    private val concrete = floatArrayOf(0.50f, 0.52f, 0.54f)
    private val concreteDark = floatArrayOf(0.36f, 0.38f, 0.41f)
    private val paintedBlue = floatArrayOf(0.25f, 0.34f, 0.46f)
    private val steel = floatArrayOf(0.40f, 0.44f, 0.48f)
    private val wood = floatArrayOf(0.58f, 0.36f, 0.20f)

    private fun wallsAndFence(b: Batch, cyl: MeshBuilder.RawMesh) {
        box(b, 0f, 0.62f, WALL_Z - 0.2f, WALL_X * 2f + 0.8f, 1.24f, 0.4f, concrete)
        for (s in floatArrayOf(-1f, 1f)) box(b, s * (WALL_X + 0.2f), 0.62f, 0.6f, 0.4f, 1.24f, 37.4f, concrete)
        fun post(x: Float, z: Float) = b.mesh(cyl, at(x, 3.7f, z, 0.075f, 5.0f, 0.075f), steel[0], steel[1], steel[2])
        for (i in -6..6) post(i * WALL_X / 6f, WALL_Z - 0.2f)
        for (s in floatArrayOf(-1f, 1f)) for (i in 1..8) post(s * (WALL_X + 0.2f), WALL_Z - 0.2f + i * 4.6f)
        for (y in floatArrayOf(3.7f, 6.2f)) {
            box(b, 0f, y, WALL_Z - 0.2f, WALL_X * 2f, 0.07f, 0.07f, steel)
            for (s in floatArrayOf(-1f, 1f)) box(b, s * (WALL_X + 0.2f), y, 0.6f, 0.07f, 0.07f, 37.0f, steel)
        }
    }

    /** Two concrete blocks behind the far fence, with people standing in the gaps between them. */
    private fun farStands(b: Batch, density: Float) {
        val rnd = Random(13)
        for (s in floatArrayOf(-1f, 1f)) {
            val cx = s * 13.4f
            val half = 6.6f
            for (i in 0..4) {
                val top = 1.3f + i * 0.78f
                val z = WALL_Z - 2.4f - i * 1.05f
                box(b, cx, top * 0.5f, z, half * 2f, top, 1.06f, if (i % 2 == 0) concrete else concreteDark)
                var x = cx - half + 0.55f
                while (x < cx + half - 0.3f) {
                    if (rnd.nextFloat() < density) seated(b, rnd, x + (rnd.nextFloat() - 0.5f) * 0.18f, top, z + 0.12f, 0f, 1f)
                    x += 0.86f
                }
            }
            for (e in floatArrayOf(-1f, 1f)) box(b, cx + e * (half + 0.2f), 2.6f, WALL_Z - 4.4f, 0.4f, 5.2f, 6.2f, paintedBlue)
            box(b, cx, 3.2f, WALL_Z - 7.6f, half * 2f + 0.8f, 6.4f, 0.4f, paintedBlue)
        }
        for (x in floatArrayOf(-24.6f, -23.2f, -21.9f, -4.9f, -2.2f, 2.0f, 3.1f, 5.2f, 21.8f, 23.4f, 24.5f)) {
            standing(b, rnd, x + rnd.nextFloat() * 0.4f, 0f, WALL_Z - 1.4f - rnd.nextFloat() * 0.8f, 0f, 1f)
        }
    }

    private fun sideStands(b: Batch, density: Float) {
        val rnd = Random(29)
        for (s in floatArrayOf(-1f, 1f)) {
            for (i in 0..6) {
                val top = 1.2f + i * 0.72f
                val x = s * (WALL_X + 2.0f + i * 1.08f)
                box(b, x, top * 0.5f, 0.4f, 1.09f, top, 33.0f, if (i % 2 == 0) concrete else concreteDark)
                var z = -15.4f
                while (z < 16.4f) {
                    val aisle = ((z + 15.4f) % 8.2f) < 1.0f
                    if (!aisle && rnd.nextFloat() < density) seated(b, rnd, x - s * 0.12f, top, z + (rnd.nextFloat() - 0.5f) * 0.16f, -s, 0f)
                    z += 0.86f
                }
            }
            box(b, s * (WALL_X + 10.2f), 3.6f, 0.4f, 0.4f, 7.2f, 33.8f, paintedBlue)
            box(b, s * (WALL_X + 5.4f), 3.0f, -16.3f, 9.8f, 6.0f, 0.4f, paintedBlue)
        }
    }

    private fun clubhouse(b: Batch) {
        val wall = floatArrayOf(0.46f, 0.48f, 0.52f)
        val dark = floatArrayOf(0.10f, 0.12f, 0.15f)
        box(b, 0f, 3.3f, -24.6f, 9.4f, 6.6f, 5.0f, wall)
        box(b, 0f, 6.75f, -24.4f, 10.2f, 0.4f, 5.8f, concrete)
        for (x in floatArrayOf(-2.6f, 2.6f)) {
            box(b, x, 1.6f, -22.08f, 3.6f, 3.1f, 0.12f, dark)
            box(b, x, 4.9f, -22.08f, 3.8f, 1.3f, 0.12f, floatArrayOf(0.30f, 0.33f, 0.36f))
        }
        for (x in floatArrayOf(-4.55f, 0f, 4.55f)) box(b, x, 3.3f, -22.0f, 0.4f, 6.6f, 0.4f, concrete)
        // Warm light under the eaves.
        box(b, 0f, 3.55f, -21.95f, 1.4f, 0.10f, 0.12f, floatArrayOf(0.89f, 0.62f, 0.30f), MAT_LAMP)
    }

    private fun shelters(b: Batch, cyl: MeshBuilder.RawMesh) {
        val glass = floatArrayOf(0.50f, 0.56f, 0.62f)
        for (cx in floatArrayOf(-6.5f, 6.5f)) {
            val z = WALL_Z + 0.75f
            for (k in 0..2) box(b, cx, 0.52f, z + 0.12f - k * 0.2f, 5.6f, 0.07f, 0.17f, wood)
            for (k in 0..2) box(b, cx, 0.78f + k * 0.2f, z - 0.42f, 5.6f, 0.15f, 0.06f, wood)
            for (i in 0..4) {
                val x = cx - 2.9f + i * 1.45f
                box(b, x, 0.25f, z - 0.05f, 0.09f, 0.5f, 0.6f, steel)
                b.mesh(cyl, at(x, 1.2f, z - 0.55f, 0.045f, 2.4f, 0.045f), steel[0], steel[1], steel[2])
                // Curved rib carrying the roof forward.
                for (r in 0..3) {
                    val a0 = r * 0.36f
                    box(b, x, 2.1f + sin(a0) * 0.62f, z - 0.55f + (1f - cos(a0)) * 1.4f + r * 0.16f, 0.07f, 0.26f, 0.32f, steel)
                }
            }
            box(b, cx, 2.74f, z + 0.35f, 6.1f, 0.07f, 1.5f, glass)
            box(b, cx, 2.70f, z + 1.1f, 6.2f, 0.14f, 0.07f, steel)
        }
        box(b, 0f, 0.52f, WALL_Z + 0.95f, 2.3f, 1.04f, 0.9f, floatArrayOf(0.13f, 0.28f, 0.52f))
        box(b, 0f, 1.06f, WALL_Z + 0.95f, 2.4f, 0.06f, 1.0f, floatArrayOf(0.18f, 0.36f, 0.62f))
        box(b, 0.1f, 1.2f, WALL_Z + 0.95f, 0.5f, 0.24f, 0.34f, wood)
        box(b, -2.6f, 0.28f, WALL_Z + 0.9f, 0.62f, 0.56f, 0.5f, floatArrayOf(0.62f, 0.26f, 0.16f))
        box(b, 2.6f, 0.25f, WALL_Z + 0.9f, 0.66f, 0.5f, 0.5f, floatArrayOf(0.20f, 0.42f, 0.70f))
        box(b, 2.6f, 0.54f, WALL_Z + 0.9f, 0.70f, 0.09f, 0.54f, floatArrayOf(0.88f, 0.90f, 0.92f))
    }

    private val skins = arrayOf(
        floatArrayOf(0.86f, 0.66f, 0.52f), floatArrayOf(0.74f, 0.52f, 0.38f),
        floatArrayOf(0.56f, 0.37f, 0.25f), floatArrayOf(0.36f, 0.24f, 0.17f)
    )
    private val shirts = arrayOf(
        floatArrayOf(0.70f, 0.70f, 0.70f), floatArrayOf(0.16f, 0.18f, 0.24f), floatArrayOf(0.52f, 0.16f, 0.16f),
        floatArrayOf(0.20f, 0.44f, 0.28f), floatArrayOf(0.20f, 0.40f, 0.62f), floatArrayOf(0.70f, 0.52f, 0.18f),
        floatArrayOf(0.44f, 0.24f, 0.46f), floatArrayOf(0.62f, 0.34f, 0.18f), floatArrayOf(0.36f, 0.40f, 0.44f)
    )
    private val pants = arrayOf(floatArrayOf(0.14f, 0.18f, 0.28f), floatArrayOf(0.12f, 0.12f, 0.14f), floatArrayOf(0.40f, 0.36f, 0.28f))

    private class Look(val shirt: FloatArray, val pants: FloatArray, val skin: FloatArray, val hair: FloatArray, val long: Boolean, val phase: Float)

    private fun look(rnd: Random): Look {
        // One in four wears the colors of a team: negative red selects the kit in the shader.
        val kit = rnd.nextFloat()
        val br = 0.55f + rnd.nextFloat() * 0.35f
        val shirt = when {
            kit < 0.15f -> floatArrayOf(-1f, br, 0f)
            kit < 0.25f -> floatArrayOf(-3f, br, 0f)
            else -> shirts[rnd.nextInt(shirts.size)].let { c -> val k = 0.8f + rnd.nextFloat() * 0.35f; floatArrayOf(c[0] * k, c[1] * k, c[2] * k) }
        }
        val h = 0.04f + rnd.nextFloat() * rnd.nextFloat() * 0.34f
        return Look(shirt, pants[rnd.nextInt(pants.size)], skins[rnd.nextInt(skins.size)], floatArrayOf(h, h * 0.70f, h * 0.48f), rnd.nextFloat() < 0.35f, 0.1f + rnd.nextFloat() * 6.1f)
    }

    /** A spectator sitting on a step and facing (fx, fz). */
    private fun seated(b: Batch, rnd: Random, x: Float, y: Float, z: Float, fx: Float, fz: Float) {
        b.optional = rnd.nextFloat() < 0.42f
        val l = look(rnd)
        val sx = -fz; val sz = fx // sideways
        body(b, x, y, z, l)
        for (s in floatArrayOf(-1f, 1f)) {
            val hx = x + sx * s * 0.12f; val hz = z + sz * s * 0.12f
            val kx = hx + fx * 0.42f; val kz = hz + fz * 0.42f
            limb(b, hx, y + 0.12f, hz, kx, y + 0.14f, kz, 0.095f, l.pants, l.phase, 0.5f)
            limb(b, kx, y + 0.14f, kz, kx + fx * 0.03f, y - 0.40f, kz + fz * 0.03f, 0.075f, l.pants, l.phase, 0f)
        }
        arms(b, rnd, x, y, z, fx, fz, sx, sz, l)
        headAndHair(b, x, y + 1.02f, z, fx, fz, l)
        b.optional = false
    }

    private fun standing(b: Batch, rnd: Random, x: Float, y: Float, z: Float, fx: Float, fz: Float) {
        val l = look(rnd)
        val sx = -fz; val sz = fx
        for (s in floatArrayOf(-1f, 1f)) {
            limb(b, x + sx * s * 0.11f, y + 0.85f, z + sz * s * 0.11f, x + sx * s * 0.14f, y, z + sz * s * 0.14f, 0.10f, l.pants, l.phase, 0f)
        }
        body(b, x, y + 0.80f, z, l)
        arms(b, rnd, x, y + 0.80f, z, fx, fz, sx, sz, l)
        headAndHair(b, x, y + 1.84f, z, fx, fz, l)
    }

    private fun body(b: Batch, x: Float, y: Float, z: Float, l: Look) =
        tube(b, x, y, z, floatArrayOf(0.0f, 0.10f, 0.42f, 0.66f, 0.76f), floatArrayOf(0.16f, 0.19f, 0.20f, 0.22f, 0.08f), 1f, 8, l.phase, l.shirt[0], l.shirt[1], l.shirt[2])

    private fun arms(b: Batch, rnd: Random, x: Float, y: Float, z: Float, fx: Float, fz: Float, sx: Float, sz: Float, l: Look) {
        val mood = rnd.nextFloat()
        for (s in floatArrayOf(-1f, 1f)) {
            val ax = x + sx * s * 0.23f; val az = z + sz * s * 0.23f; val ay = y + 0.62f
            if (mood < 0.14f) { // cheering
                limb(b, ax, ay, az, ax + sx * s * 0.10f, ay + 0.34f, az + sz * s * 0.10f, 0.065f, l.shirt, l.phase, 1f)
                limb(b, ax + sx * s * 0.10f, ay + 0.34f, az + sz * s * 0.10f, ax + sx * s * 0.06f, ay + 0.68f, az + sz * s * 0.06f, 0.05f, l.skin, l.phase, 1.5f)
            } else {
                val ex = ax + sx * s * 0.05f + fx * 0.06f; val ez = az + sz * s * 0.05f + fz * 0.06f
                val hand = if (mood < 0.42f) 0.02f else 0.13f // clapping or resting on the knees
                limb(b, ax, ay, az, ex, ay - 0.30f, ez, 0.065f, l.shirt, l.phase, 1f)
                limb(b, ex, ay - 0.30f, ez, x + sx * s * hand + fx * 0.36f, ay - (if (mood < 0.42f) 0.14f else 0.40f), z + sz * s * hand + fz * 0.36f, 0.05f, l.skin, l.phase, 1f)
            }
        }
    }

    private fun headAndHair(b: Batch, x: Float, y: Float, z: Float, fx: Float, fz: Float, l: Look) {
        ellipsoid(b, x, y, z, 0.185f, 0.22f, 0.185f, l.skin, l.phase, 6, 9)
        ellipsoid(b, x - fx * 0.035f, y + 0.055f, z - fz * 0.035f, 0.200f, 0.205f, 0.200f, l.hair, l.phase, 5, 9, cut = if (l.long) -0.75f else -0.10f, fx = fx, fz = fz)
    }

    /** Sphere-like blob. With [cut], vertices in front of the face collapse so hair leaves it open. */
    private fun ellipsoid(
        b: Batch, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, c: FloatArray, ph: Float,
        rings: Int, seg: Int, cut: Float = -2f, fx: Float = 0f, fz: Float = 0f
    ) {
        val base = b.v.size / 11
        for (i in 0..rings) for (j in 0..seg) {
            val t = PI.toFloat() * (1f - i / rings.toFloat())
            val a = j * 2f * PI.toFloat() / seg
            val nx = cos(a) * sin(t); val nz = sin(a) * sin(t)
            var ny = cos(t)
            var k = 1f
            if (cut > -1.5f) {
                val front = nx * fx + nz * fz
                val floor = if (front > 0.25f) 0.42f else cut
                if (ny < floor) { ny = floor; k = 0.80f }
            }
            b.vert(x + nx * rx * k, y + ny * ry, z + nz * rz * k, nx, ny, nz, c[0], c[1], c[2], 1f, ph)
        }
        grid(b, base, rings, seg)
    }

    private fun limb(b: Batch, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, rad: Float, c: FloatArray, ph: Float, w: Float) {
        val dx = x1 - x0; val dy = y1 - y0; val dz = z1 - z0
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.001f)
        // Any two vectors perpendicular to the limb.
        val upright = kotlin.math.abs(dy) / len > 0.9f
        var ux = if (upright) 1f else dz / len; var uz = if (upright) 0f else -dx / len
        val ul = sqrt(ux * ux + uz * uz).coerceAtLeast(0.001f); ux /= ul; uz /= ul
        val vx = (dy * uz) / len; val vy = (dz * ux - dx * uz) / len; val vz = (-dy * ux) / len
        val base = b.v.size / 11
        val seg = 5
        for (i in 0..1) for (j in 0..seg) {
            val a = j * 2f * PI.toFloat() / seg
            val nx = ux * cos(a) + vx * sin(a); val ny = vy * sin(a); val nz = uz * cos(a) + vz * sin(a)
            val px = if (i == 0) x0 else x1; val py = if (i == 0) y0 else y1; val pz = if (i == 0) z0 else z1
            b.vert(px + nx * rad, py + ny * rad, pz + nz * rad, nx, ny, nz, c[0], c[1], c[2], w, ph)
        }
        for (j in 0 until seg) {
            val p = base + j; val q = p + seg + 1
            b.tri(p, q + 1, q); b.tri(p, p + 1, q + 1)
        }
    }

    private fun tube(b: Batch, x: Float, y: Float, z: Float, ys: FloatArray, rs: FloatArray, k: Float, seg: Int, ph: Float, r: Float, g: Float, bl: Float) {
        val base = b.v.size / 11
        for (i in ys.indices) for (j in 0..seg) {
            val a = j * 2f * PI.toFloat() / seg
            b.vert(x + cos(a) * rs[i], y + ys[i] * k, z + sin(a) * rs[i], cos(a), if (i == ys.size - 1) 1.4f else 0.1f, sin(a), r, g * (0.62f + 0.38f * i / (ys.size - 1)), bl, 1f, ph)
        }
        grid(b, base, ys.size - 1, seg)
    }

    private fun grid(b: Batch, base: Int, rings: Int, seg: Int) {
        val st = seg + 1
        for (i in 0 until rings) for (j in 0 until seg) {
            val a = base + i * st + j
            b.tri(a, a + st, a + st + 1)
            b.tri(a, a + st + 1, a + 1)
        }
    }

    private fun floodlights(b: Batch, cyl: MeshBuilder.RawMesh) {
        for (t in towers) {
            val yaw = Math.toDegrees(kotlin.math.atan2(-t[0].toDouble() * 0.5, -t[2].toDouble())).toFloat()
            b.mesh(cyl, at(t[0], t[1] * 0.5f, t[2], 0.17f, t[1], 0.17f), steel[0], steel[1], steel[2])
            fun head(ox: Float, oy: Float, oz: Float, sx: Float, sy: Float, sz: Float): FloatArray {
                Matrix.setIdentityM(m, 0)
                Matrix.translateM(m, 0, t[0], t[1], t[2])
                Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f)
                Matrix.rotateM(m, 0, 26f, 1f, 0f, 0f)
                Matrix.translateM(m, 0, ox, oy, oz)
                Matrix.scaleM(m, 0, sx, sy, sz)
                return m
            }
            b.mesh(hardBox, head(0f, -0.52f, 0f, 4.2f, 0.12f, 0.12f), steel[0], steel[1], steel[2])
            for (c in 0..3) {
                val x = -1.62f + c * 1.08f
                b.mesh(hardBox, head(x, 0f, 0f, 0.88f, 0.80f, 0.26f), 0.16f, 0.18f, 0.21f)
                b.mesh(hardBox, head(x, 0f, 0.14f, 0.74f, 0.66f, 0.03f), 1f, 0.98f, 0.93f, 0f, MAT_LAMP)
            }
        }
        // Small street lamps in the background.
        for ((x, z) in listOf(-5.6f to -30f, 6.4f to -30f, -30f to -27f, 31f to -27f)) {
            b.mesh(cyl, at(x, 4.4f, z, 0.07f, 8.8f, 0.07f), 0.20f, 0.22f, 0.25f)
            b.mesh(hardBox, at(x, 8.8f, z, 0.55f, 0.16f, 0.28f), 0.89f, 0.60f, 0.26f, 0f, MAT_LAMP)
        }
    }

    /** Round-crowned trees made of many small leaves, lit as if each crown were a soft sphere. */
    private fun trees(b: Batch) {
        val rnd = Random(5)
        val spots = listOf(
            -22.5f to -30.0f, -17.0f to -32.5f, -9.6f to -29.6f, -6.8f to -33.0f, 9.2f to -29.8f, 13.6f to -32.0f, 19.4f to -30.2f, 25.6f to -31.5f,
            -31.0f to -24.5f, 32.0f to -24.0f, -40.5f to -13.0f, -41.5f to 1.5f, 40.8f to -12.0f, 42.0f to 0.5f
        )
        for ((x, z) in spots) {
            val h = 7.4f + rnd.nextFloat() * 2.8f
            limb(b, x, 0f, z, x + 0.2f, h * 0.62f, z, 0.24f, floatArrayOf(0.20f, 0.15f, 0.11f), 0f, 0f)
            val tone = 0.75f + rnd.nextFloat() * 0.5f
            repeat(6) { k ->
                val r = 1.45f + rnd.nextFloat() * 0.75f
                val cx = x + (rnd.nextFloat() - 0.5f) * 3.6f
                val cy = h * 0.74f + (k % 3) * 0.95f + rnd.nextFloat() * 0.5f
                val cz = z + (rnd.nextFloat() - 0.5f) * 2.6f
                repeat(105) { leaf(b, rnd, cx, cy, cz, r, tone) }
            }
        }
    }

    private fun leaf(b: Batch, rnd: Random, cx: Float, cy: Float, cz: Float, r: Float, tone: Float) {
        val ny = rnd.nextFloat() * 1.7f - 0.7f
        val a = rnd.nextFloat() * 2f * PI.toFloat()
        val q = sqrt((1f - (ny * ny).coerceAtMost(1f)))
        val nx = cos(a) * q; val nz = sin(a) * q
        val d = r * (0.78f + rnd.nextFloat() * 0.28f)
        val x = cx + nx * d; val y = cy + ny * d * 0.86f; val z = cz + nz * d
        val size = 0.24f + rnd.nextFloat() * 0.20f
        val t = rnd.nextFloat() * 6.28f
        val ux = cos(t) * size; val uy = sin(t) * size * 0.8f; val uz = sin(t * 1.7f) * size * 0.5f
        val vx = -sin(t) * size; val vy = cos(t) * size; val vz = cos(t * 1.3f) * size * 0.5f
        val shade = tone * (0.55f + 0.45f * (ny * 0.5f + 0.5f)) * (0.8f + rnd.nextFloat() * 0.4f)
        val c0 = 0.16f * shade; val c1 = 0.32f * shade; val c2 = 0.12f * shade
        val base = b.v.size / 11
        b.vert(x - ux, y - uy, z - uz, nx, ny + 0.2f, nz, c0, c1, c2, 0f, 0f)
        b.vert(x + vx * 0.6f, y + vy * 0.6f, z + vz, nx, ny + 0.2f, nz, c0, c1, c2, 0f, 0f)
        b.vert(x + ux, y + uy, z + uz, nx, ny + 0.2f, nz, c0, c1, c2, 0f, 0f)
        b.vert(x - vx * 0.6f, y - vy * 0.6f, z - vz, nx, ny + 0.2f, nz, c0, c1, c2, 0f, 0f)
        b.tri(base, base + 1, base + 2); b.tri(base, base + 2, base + 3)
        b.tri(base, base + 2, base + 1); b.tri(base, base + 3, base + 2)
    }

    private fun skyline(b: Batch) {
        val rnd = Random(31)
        fun tower(x: Float, z: Float, w: Float, d: Float, h: Float) {
            val c = 0.13f + rnd.nextFloat() * 0.07f
            b.mesh(hardBox, at(x, h * 0.5f, z, w, h, d), c, c * 1.08f, c * 1.26f, 0f, MAT_BUILDING - rnd.nextFloat())
        }
        var x = -78f
        while (x < 78f) {
            val w = 8f + rnd.nextFloat() * 7f
            tower(x + w * 0.5f, -44f - rnd.nextFloat() * 6f, w, 7f, 13f + rnd.nextFloat() * 12f)
            x += w + 1.2f + rnd.nextFloat() * 3.5f
        }
        for (s in floatArrayOf(-1f, 1f)) {
            var z = -34f
            while (z < 40f) {
                val d = 8f + rnd.nextFloat() * 6f
                tower(s * (56f + rnd.nextFloat() * 5f), z, 8f, d, 12f + rnd.nextFloat() * 12f)
                z += d + 2f
            }
        }
    }

    /** Goal frames and corner flags, kept apart so they can also cast shadows. */
    fun buildGoals(): StaticColorMesh {
        val b = Batch()
        val cyl = MeshBuilder.createCylinderRaw(slices = 14)
        val ball = MeshBuilder.createSphereRaw(stacks = 8, slices = 12)
        val hw = PitchSpec.GOAL_HALF_WIDTH; val gh = PitchSpec.GOAL_HEIGHT; val gd = PitchSpec.GOAL_DEPTH
        fun bar(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, rad: Float, w: Float) {
            val dx = x1 - x0; val dy = y1 - y0; val dz = z1 - z0
            val len = sqrt(dx * dx + dy * dy + dz * dz)
            Matrix.setIdentityM(m, 0)
            Matrix.translateM(m, 0, (x0 + x1) * 0.5f, (y0 + y1) * 0.5f, (z0 + z1) * 0.5f)
            // Rotate +Y onto the bar direction.
            val ax = dz / len; val az = -dx / len
            val s = sqrt(ax * ax + az * az)
            if (s > 1e-4f) Matrix.rotateM(m, 0, Math.toDegrees(kotlin.math.atan2(s.toDouble(), (dy / len).toDouble())).toFloat(), ax / s, 0f, az / s)
            Matrix.scaleM(m, 0, rad, len, rad)
            b.mesh(cyl, m, w, w, w)
        }
        for (s in floatArrayOf(-1f, 1f)) {
            val gx = s * PitchSpec.HALF_LENGTH
            for (z in floatArrayOf(-hw, hw)) {
                bar(gx, 0f, z, gx, gh, z, 0.085f, 0.95f)
                b.mesh(ball, at(gx, gh, z, 0.09f, 0.09f, 0.09f), 0.95f, 0.95f, 0.95f)
                bar(gx, 0.05f, z, gx + s * gd, 0.05f, z, 0.045f, 0.80f)
                bar(gx, gh, z, gx + s * gd * 0.72f, gh, z, 0.045f, 0.80f)
                bar(gx + s * gd, 0.05f, z, gx + s * gd * 0.72f, gh, z, 0.045f, 0.80f)
            }
            bar(gx, gh, -hw, gx, gh, hw, 0.085f, 0.95f)
            bar(gx + s * gd, 0.05f, -hw, gx + s * gd, 0.05f, hw, 0.045f, 0.80f)
            bar(gx + s * gd * 0.72f, gh, -hw, gx + s * gd * 0.72f, gh, hw, 0.045f, 0.80f)
            for (z in floatArrayOf(-PitchSpec.HALF_WIDTH, PitchSpec.HALF_WIDTH)) {
                bar(gx, 0f, z, gx, 1.45f, z, 0.035f, 0.95f)
                b.mesh(hardBox, at(gx + 0.24f, 1.27f, z, 0.46f, 0.32f, 0.025f), 0.95f, 0.24f, 0.10f)
            }
        }
        return b.build()
    }

    /** Printed boards on the walls. Each face shows one cell of the 2 x 4 board atlas. */
    fun buildBoards(): GlMesh {
        val v = ArrayList<Float>()
        val i = ArrayList<Short>()
        fun board(x0: Float, z0: Float, x1: Float, z1: Float, cell: Int, nx: Float, nz: Float) {
            val base = v.size / 8
            val u0 = (cell % 2) * 0.5f; val v0 = (cell / 2 % 4) * 0.25f
            for ((t, y) in listOf(0f to 0.07f, 1f to 0.07f, 1f to 1.17f, 0f to 1.17f)) {
                v.add(x0 + (x1 - x0) * t); v.add(y); v.add(z0 + (z1 - z0) * t)
                v.add(nx); v.add(0f); v.add(nz)
                v.add(u0 + 0.5f * (0.004f + t * 0.992f)); v.add(v0 + 0.25f * (if (y > 0.5f) 0.012f else 0.988f))
            }
            for (k in intArrayOf(0, 1, 2, 0, 2, 3)) i.add((base + k).toShort())
        }
        val w = 4.3f
        var cell = 1
        // Far wall: three on each side, leaving the shelters and the table clear.
        for (k in 0..3) board(-27.2f + k * (w + 0.06f), WALL_Z + 0.02f, -27.2f + k * (w + 0.06f) + w, WALL_Z + 0.02f, cell++ % 8, 0f, 1f)
        for (k in 0..3) board(9.9f + k * (w + 0.06f), WALL_Z + 0.02f, 9.9f + k * (w + 0.06f) + w, WALL_Z + 0.02f, cell++ % 8, 0f, 1f)
        // The board in front of each shelter end stays hidden behind it; sides run past the goals.
        for (k in 0..6) {
            val z = -17.6f + k * (w + 0.5f)
            board(-WALL_X + 0.02f, z + w, -WALL_X + 0.02f, z, (k * 3) % 8, 1f, 0f)
            board(WALL_X - 0.02f, z, WALL_X - 0.02f, z + w, (k * 3 + 2) % 8, -1f, 0f)
        }
        return GlMesh(v.toFloatArray(), i.toShortArray())
    }

    /** Individual blades around the center spot, only drawn in the player close-up. */
    fun buildGrassBlades(): GlMesh {
        val rnd = Random(3)
        val count = 21000
        val v = FloatArray(count * 3 * 8)
        val idx = ShortArray(count * 3)
        var o = 0
        for (k in 0 until count) {
            val near = rnd.nextFloat()
            val x = -2.6f + rnd.nextFloat() * 7.0f
            val z = 3.1f - near * near * 9.0f
            val a = rnd.nextFloat() * PI.toFloat()
            val w = 0.010f + rnd.nextFloat() * 0.008f + near * 0.006f
            val h = 0.045f + rnd.nextFloat() * 0.055f
            val lx = (rnd.nextFloat() - 0.5f) * 0.06f
            val lz = (rnd.nextFloat() - 0.5f) * 0.06f
            val cx = cos(a) * w; val cz = sin(a) * w
            val pts = floatArrayOf(x - cx, 0f, z - cz, x + cx, 0f, z + cz, x + lx, h, z + lz)
            for (p in 0..2) {
                v[o++] = pts[p * 3]; v[o++] = pts[p * 3 + 1]; v[o++] = pts[p * 3 + 2]
                v[o++] = lx * 4f; v[o++] = 1f; v[o++] = lz * 4f
                v[o++] = if (p == 2) 1f else 0f; v[o++] = rnd.nextFloat()
                idx[k * 3 + p] = (k * 3 + p).toShort()
            }
        }
        return GlMesh(v, idx)
    }
}
