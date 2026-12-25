package com.example.game.gl

import android.opengl.Matrix
import com.example.game.engine.PitchSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Builds the night arena: raked stands with a dense crowd, LED boards, floodlight towers,
 * palm trees and a lit skyline. Everything static ends up in very few draw calls.
 *
 * Vertex color convention: r <= -2 means "away club shirt" and -2 < r < 0 means "home club
 * shirt"; in both cases g holds a brightness factor. The shader replaces it with the kit color.
 */
object StadiumBuilder {
    const val MAT_LAMP = -1f
    const val MAT_BUILDING = -2f

    /** Lamp head centers; the renderer places glows and beams on the same spots. */
    val towers = arrayOf(
        floatArrayOf(-31.5f, 11.2f, -23.5f),
        floatArrayOf(31.5f, 11.2f, -23.5f),
        floatArrayOf(-38.5f, 13.0f, 12.0f),
        floatArrayOf(38.5f, 13.0f, 12.0f)
    )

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
        val ball = MeshBuilder.createSphereRaw(stacks = 6, slices = 9)
        stands(b, crowdDensity)
        benchesAndFence(b, cyl)
        floodlights(b, cyl, ball)
        palms(b)
        skyline(b)
        return b.build()
    }

    private fun stands(b: Batch, density: Float) {
        val rnd = Random(13)
        val concrete = floatArrayOf(0.30f, 0.33f, 0.38f)
        val rows = 9
        fun row(i: Int, back: Boolean, side: Float) {
            val top = 1.15f + i * 0.62f
            val off = i * 0.98f
            val half = if (back) 27.0f else 15.8f
            val shade = 0.85f + (i % 2) * 0.12f
            if (back) b.mesh(hardBox, at(0f, top * 0.5f, -20.0f - off, half * 2f, top, 1.0f), concrete[0] * shade, concrete[1] * shade, concrete[2] * shade)
            else b.mesh(hardBox, at(side * (28.6f + off), top * 0.5f, 0f, 1.0f, top, half * 2f), concrete[0] * shade, concrete[1] * shade, concrete[2] * shade)

            var s = -half + 0.5f
            while (s < half - 0.3f) {
                // Stairways break the stand into sectors.
                val sector = ((s + half) % 9.0f)
                if (sector > 0.95f) {
                    val home = if (back) s < 0f else side < 0f
                    seatAndFan(b, rnd, density, if (back) s else side * (28.6f + off), top, if (back) -20.0f - off else s, back, side, home)
                }
                s += 0.62f
            }
        }
        for (i in 0 until rows) {
            row(i, true, 0f)
            if (i < rows - 2) { row(i, false, -1f); row(i, false, 1f) }
        }
        // Back walls and handrails close the top of each stand.
        b.mesh(hardBox, at(0f, 3.9f, -29.1f, 54.6f, 7.8f, 0.35f), 0.17f, 0.20f, 0.26f)
        b.mesh(hardBox, at(0f, 7.86f, -29.05f, 54.6f, 0.12f, 0.5f), 0.55f, 0.75f, 0.95f, 0f, MAT_LAMP)
        for (side in floatArrayOf(-1f, 1f)) {
            b.mesh(hardBox, at(side * 35.9f, 3.2f, 0f, 0.35f, 6.4f, 32.2f), 0.17f, 0.20f, 0.26f)
            b.mesh(hardBox, at(side * 35.85f, 6.46f, 0f, 0.5f, 0.12f, 32.2f), 0.55f, 0.75f, 0.95f, 0f, MAT_LAMP)
        }
    }

    private val skins = arrayOf(
        floatArrayOf(0.90f, 0.71f, 0.57f), floatArrayOf(0.76f, 0.54f, 0.39f),
        floatArrayOf(0.60f, 0.40f, 0.27f), floatArrayOf(0.40f, 0.26f, 0.18f)
    )
    private val casual = arrayOf(
        floatArrayOf(0.92f, 0.93f, 0.95f), floatArrayOf(0.14f, 0.16f, 0.20f),
        floatArrayOf(0.95f, 0.76f, 0.15f), floatArrayOf(0.20f, 0.42f, 0.72f), floatArrayOf(0.35f, 0.38f, 0.42f)
    )

    private fun seatAndFan(b: Batch, rnd: Random, density: Float, x: Float, y: Float, z: Float, back: Boolean, side: Float, home: Boolean) {
        val tone = if (home) -1f else -3f
        val bx = if (back) 0f else side * 0.30f
        val bz = if (back) -0.30f else 0f
        b.mesh(hardBox, at(x + bx, y + 0.26f, z + bz, if (back) 0.5f else 0.08f, 0.5f, if (back) 0.08f else 0.5f), tone, 0.42f, 0f)
        if (rnd.nextFloat() > density) return

        b.optional = rnd.nextFloat() < 0.42f
        val ph = 0.1f + rnd.nextFloat() * 6.1f
        val wearsKit = rnd.nextFloat() < 0.68f
        val c = casual[rnd.nextInt(casual.size)]
        val br = 0.75f + rnd.nextFloat() * 0.4f
        val r = if (wearsKit) tone else c[0]
        val g = if (wearsKit) br else c[1]
        val bl = if (wearsKit) 0f else c[2]
        val sk = skins[rnd.nextInt(skins.size)]
        val fx = x + (rnd.nextFloat() - 0.5f) * 0.14f
        val fz = z + (rnd.nextFloat() - 0.5f) * 0.14f
        val tall = 0.9f + rnd.nextFloat() * 0.22f

        // Torso: three-ring body, narrow at the waist and rounded at the shoulders.
        tube(b, fx, y, fz, floatArrayOf(0.02f, 0.45f, 0.72f, 0.84f), floatArrayOf(0.15f, 0.18f, 0.21f, 0.08f), tall, 7, ph, r, g, bl)
        // Head with a hair cap on the upper rings.
        val hair = 0.05f + rnd.nextFloat() * 0.16f
        head(b, fx, y + 1.03f * tall, fz, ph, sk, floatArrayOf(hair, hair * 0.72f, hair * 0.5f), if (back) 0f else -side, if (back) 1f else 0f)
        // Some fans keep their arms up.
        if (rnd.nextFloat() < 0.34f) {
            for (s in floatArrayOf(-1f, 1f)) {
                val ax = if (back) s * 0.24f else 0f
                val az = if (back) 0f else s * 0.24f
                arm(b, fx + ax, y + 0.72f * tall, fz + az, fx + ax * 1.7f, y + 1.38f * tall, fz + az * 1.7f, ph, sk)
            }
        }
        b.optional = false
    }

    private fun tube(b: Batch, x: Float, y: Float, z: Float, ys: FloatArray, rs: FloatArray, k: Float, seg: Int, ph: Float, r: Float, g: Float, bl: Float) {
        val base = b.v.size / 11
        for (i in ys.indices) for (j in 0..seg) {
            val a = j * 2f * PI.toFloat() / seg
            b.vert(x + cos(a) * rs[i], y + ys[i] * k, z + sin(a) * rs[i], cos(a), if (i == ys.size - 1) 1.4f else 0.1f, sin(a), r, g * (0.62f + 0.38f * i / (ys.size - 1)), bl, 1f, ph)
        }
        grid(b, base, ys.size - 1, seg)
    }

    private fun head(b: Batch, x: Float, y: Float, z: Float, ph: Float, skin: FloatArray, hair: FloatArray, faceX: Float, faceZ: Float) {
        val base = b.v.size / 11
        for (i in 0..5) for (j in 0..8) {
            val t = PI.toFloat() * (1f - i / 5f)
            val a = j * 2f * PI.toFloat() / 8
            val nx = cos(a) * sin(t); val ny = cos(t); val nz = sin(a) * sin(t)
            val c = if (i >= 4 || (i >= 2 && nx * faceX + nz * faceZ < -0.1f)) hair else skin
            b.vert(x + nx * 0.215f, y + ny * 0.23f, z + nz * 0.215f, nx, ny, nz, c[0], c[1], c[2], 1f, ph)
        }
        grid(b, base, 5, 8)
    }

    private fun arm(b: Batch, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, ph: Float, c: FloatArray) {
        val base = b.v.size / 11
        for (i in 0..1) for (j in 0..3) {
            val a = j * 2f * PI.toFloat() / 3
            b.vert((if (i == 0) x0 else x1) + cos(a) * 0.055f, if (i == 0) y0 else y1, (if (i == 0) z0 else z1) + sin(a) * 0.055f, cos(a), 0.1f, sin(a), c[0], c[1], c[2], if (i == 0) 1f else 1.5f, ph)
        }
        grid(b, base, 1, 3)
    }

    private fun grid(b: Batch, base: Int, rings: Int, seg: Int) {
        val st = seg + 1
        for (i in 0 until rings) for (j in 0 until seg) {
            val a = base + i * st + j
            b.tri(a, a + st, a + st + 1)
            b.tri(a, a + st + 1, a + 1)
        }
    }

    private fun benchesAndFence(b: Batch, cyl: MeshBuilder.RawMesh) {
        for (dx in floatArrayOf(-8.2f, 8.2f)) {
            b.mesh(hardBox, at(dx, 0.5f, -18.35f, 5.4f, 0.12f, 0.6f), 0.20f, 0.24f, 0.30f)
            b.mesh(hardBox, at(dx, 0.95f, -18.68f, 5.4f, 0.7f, 0.08f), 0.20f, 0.24f, 0.30f)
            b.mesh(hardBox, at(dx, 2.15f, -18.4f, 5.9f, 0.08f, 1.3f), 0.70f, 0.78f, 0.86f)
            for (px in floatArrayOf(dx - 2.85f, dx + 2.85f)) b.mesh(cyl, at(px, 1.07f, -18.85f, 0.05f, 2.14f, 0.05f), 0.60f, 0.66f, 0.72f)
        }
        // LED board housings.
        b.mesh(hardBox, at(0f, 0.58f, -17.42f, 49.4f, 1.16f, 0.16f), 0.05f, 0.06f, 0.08f)
        for (s in floatArrayOf(-1f, 1f)) for (z in floatArrayOf(-9.9f, 9.9f)) {
            b.mesh(hardBox, at(s * 26.45f, 0.58f, z, 0.16f, 1.16f, 12.4f), 0.05f, 0.06f, 0.08f)
        }
        val steel = floatArrayOf(0.34f, 0.39f, 0.45f)
        for (i in -6..6) b.mesh(cyl, at(i * 4.4f, 2.7f, -17.65f, 0.055f, 5.4f, 0.055f), steel[0], steel[1], steel[2])
        for (s in floatArrayOf(-1f, 1f)) for (i in -4..4) b.mesh(cyl, at(s * 26.65f, 2.7f, i * 4.3f, 0.055f, 5.4f, 0.055f), steel[0], steel[1], steel[2])
        b.mesh(hardBox, at(0f, 5.4f, -17.65f, 53.4f, 0.08f, 0.08f), steel[0], steel[1], steel[2])
        for (s in floatArrayOf(-1f, 1f)) b.mesh(hardBox, at(s * 26.65f, 5.4f, 0f, 0.08f, 0.08f, 35.4f), steel[0], steel[1], steel[2])
    }

    private fun floodlights(b: Batch, cyl: MeshBuilder.RawMesh, ball: MeshBuilder.RawMesh) {
        for (t in towers) {
            val yaw = Math.toDegrees(kotlin.math.atan2(-t[0].toDouble(), -t[2].toDouble())).toFloat()
            b.mesh(cyl, at(t[0], t[1] * 0.5f, t[2], 0.24f, t[1], 0.24f), 0.30f, 0.34f, 0.40f)
            fun head(ox: Float, oy: Float, oz: Float, sx: Float, sy: Float, sz: Float): FloatArray {
                Matrix.setIdentityM(m, 0)
                Matrix.translateM(m, 0, t[0], t[1], t[2])
                Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f)
                Matrix.rotateM(m, 0, 24f, 1f, 0f, 0f)
                Matrix.translateM(m, 0, ox, oy, oz)
                Matrix.scaleM(m, 0, sx, sy, sz)
                return m
            }
            b.mesh(hardBox, head(0f, 0f, 0f, 3.7f, 2.0f, 0.22f), 0.16f, 0.18f, 0.22f)
            for (r in -1..1) for (c in -2..2) {
                b.mesh(ball, head(c * 0.68f, r * 0.6f, 0.14f, 0.26f, 0.23f, 0.08f), 1f, 0.96f, 0.86f, 0f, MAT_LAMP)
            }
        }
    }

    private fun palms(b: Batch) {
        val rnd = Random(5)
        val spots = ArrayList<FloatArray>()
        for (i in 0..10) spots.add(floatArrayOf(-31f + i * 6.2f + rnd.nextFloat() * 2.4f, -32.5f - rnd.nextFloat() * 3.5f))
        for (s in floatArrayOf(-1f, 1f)) for (i in 0..5) spots.add(floatArrayOf(s * (39.5f + rnd.nextFloat() * 3f), -17f + i * 6.4f))
        for (p in spots) {
            val h = 6.6f + rnd.nextFloat() * 3.2f
            val lean = (rnd.nextFloat() - 0.5f) * 1.3f
            val base = b.v.size / 11
            for (i in 0..5) for (j in 0..6) {
                val t = i / 5f
                val a = j * 2f * PI.toFloat() / 6
                val rad = 0.24f - t * 0.11f
                b.vert(p[0] + lean * t * t + cos(a) * rad, h * t, p[1] + sin(a) * rad, cos(a), 0.05f, sin(a), 0.34f, 0.27f, 0.20f, 0f, 0f)
            }
            grid(b, base, 5, 6)
            val fronds = 13
            for (f in 0 until fronds) {
                val a = f * 2f * PI.toFloat() / fronds + rnd.nextFloat() * 0.3f
                val len = 2.5f + rnd.nextFloat() * 0.8f
                val rise = 0.35f + (f % 3) * 0.55f
                val green = 0.75f + rnd.nextFloat() * 0.5f
                frond(b, p[0] + lean, h, p[1], a, len, rise, green)
            }
        }
    }

    /** A drooping leaf folded along its spine, drawn on both sides. */
    private fun frond(b: Batch, x: Float, y: Float, z: Float, ang: Float, len: Float, rise: Float, shade: Float) {
        val dx = cos(ang); val dz = sin(ang)
        val base = b.v.size / 11
        val steps = 5
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val w = 0.42f * sin((0.12f + t * 0.88f) * PI.toFloat())
            val cx = x + dx * len * t; val cz = z + dz * len * t
            val cy = y + rise * t * 1.8f - 2.6f * t * t
            for (k in -1..1) {
                b.vert(cx - dz * w * k, cy - kotlin.math.abs(k) * w * 0.55f, cz + dx * w * k, -dz * k * 0.6f + dx * t * 0.6f, 1f, dx * k * 0.6f + dz * t * 0.6f, 0.10f * shade, 0.30f * shade, 0.12f * shade, 0f, 0f)
            }
        }
        for (i in 0 until steps) for (k in 0..1) {
            val a = base + i * 3 + k
            b.tri(a, a + 3, a + 4); b.tri(a, a + 4, a + 1)
            b.tri(a, a + 4, a + 3); b.tri(a, a + 1, a + 4)
        }
    }

    private fun skyline(b: Batch) {
        val rnd = Random(31)
        fun tower(x: Float, z: Float, w: Float, d: Float, h: Float) {
            val c = 0.09f + rnd.nextFloat() * 0.07f
            b.mesh(hardBox, at(x, h * 0.5f, z, w, h, d), c, c * 1.12f, c * 1.4f, 0f, MAT_BUILDING - rnd.nextFloat())
            if (rnd.nextFloat() < 0.4f) b.mesh(hardBox, at(x, h + 0.8f, z, w * 0.4f, 1.6f, d * 0.4f), c, c, c * 1.2f)
        }
        var x = -74f
        while (x < 74f) {
            val w = 5f + rnd.nextFloat() * 5f
            tower(x + w * 0.5f, -45f - rnd.nextFloat() * 6f, w, 6f, 9f + rnd.nextFloat() * 13f)
            tower(x + w * 0.7f, -60f - rnd.nextFloat() * 6f, w * 1.1f, 7f, 18f + rnd.nextFloat() * 20f)
            x += w + 0.6f + rnd.nextFloat() * 2.4f
        }
        for (s in floatArrayOf(-1f, 1f)) {
            var z = -34f
            while (z < 40f) {
                val d = 6f + rnd.nextFloat() * 5f
                tower(s * (56f + rnd.nextFloat() * 6f), z, 7f, d, 9f + rnd.nextFloat() * 16f)
                z += d + 1.5f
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

    /** Board faces with u in meters along the board and v from top to bottom. */
    fun buildLedBoards(): GlMesh {
        val v = ArrayList<Float>()
        val i = ArrayList<Short>()
        fun board(x0: Float, z0: Float, x1: Float, z1: Float, u0: Float, nx: Float, nz: Float) {
            val len = sqrt((x1 - x0) * (x1 - x0) + (z1 - z0) * (z1 - z0))
            val base = v.size / 8
            for ((t, y) in listOf(0f to 0.10f, 1f to 0.10f, 1f to 1.10f, 0f to 1.10f)) {
                v.add(x0 + (x1 - x0) * t); v.add(y); v.add(z0 + (z1 - z0) * t)
                v.add(nx); v.add(0f); v.add(nz)
                v.add(u0 + len * t); v.add(if (y > 0.5f) 0f else 1f)
            }
            for (k in intArrayOf(0, 1, 2, 0, 2, 3)) i.add((base + k).toShort())
        }
        board(-24.6f, -17.32f, 24.6f, -17.32f, 0f, 0f, 1f)
        board(-26.35f, 16.0f, -26.35f, 3.8f, 60f, 1f, 0f)
        board(-26.35f, -3.8f, -26.35f, -16.0f, 80f, 1f, 0f)
        board(26.35f, -16.0f, 26.35f, -3.8f, 100f, -1f, 0f)
        board(26.35f, 3.8f, 26.35f, 16.0f, 120f, -1f, 0f)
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
