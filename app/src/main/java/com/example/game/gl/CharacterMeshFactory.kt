package com.example.game.gl

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Studio-grade procedural 3D character mesh sculptor inspired by the reference Pixar-style
 * chibi football athlete:
 * - Sculpted organic head with cheeks, eye sockets, nose bridge, button nose, chin, and smooth normals
 * - Sculpted curved ears, expressive dual eyes, arched eyelashes, sculpted eyebrows, and smiling lips
 * - Multi-lock layered sweeping hair with bangs, crown tufts, and sideburns
 * - Tailored flared raglan V-neck jersey, athletic shorts, ribbed high socks, 5-fingered hands,
 *   and detailed pro striped sneakers with 3D criss-cross laces.
 */
object CharacterMeshFactory {

    data class ProCharacterMeshes(
        val head: GlMesh,
        val ears: GlMesh,
        val eyes: GlMesh,
        val eyeLashes: GlMesh,
        val eyebrows: GlMesh,
        val mouth: GlMesh,
        val hairLayered: GlMesh,
        val neck: GlMesh,
        val jerseyTorso: GlMesh,
        val raglanSleeve: GlMesh,
        val armLimb: GlMesh,
        val handLeft: GlMesh,
        val handRight: GlMesh,
        val goalieGlove: GlMesh,
        val shortsPelvis: GlMesh,
        val shortsLeg: GlMesh,
        val legSkin: GlMesh,
        val ribbedSock: GlMesh,
        val proSneaker: GlMesh,
        val sneakerLaces: GlMesh
    ) {
        fun release() {
            head.release()
            ears.release()
            eyes.release()
            eyeLashes.release()
            eyebrows.release()
            mouth.release()
            hairLayered.release()
            neck.release()
            jerseyTorso.release()
            raglanSleeve.release()
            armLimb.release()
            handLeft.release()
            handRight.release()
            goalieGlove.release()
            shortsPelvis.release()
            shortsLeg.release()
            legSkin.release()
            ribbedSock.release()
            proSneaker.release()
            sneakerLaces.release()
        }
    }

    fun buildAll(): ProCharacterMeshes = ProCharacterMeshes(
        head = createSculptedHead(),
        ears = createSculptedEarsPair(),
        eyes = createEyesPair(),
        eyeLashes = createEyeLashesPair(),
        eyebrows = createEyebrowsPair(),
        mouth = createSmilingMouth(),
        hairLayered = createLayeredSweptHair(),
        neck = createSmoothNeck(),
        jerseyTorso = createTailoredJerseyTorso(),
        raglanSleeve = createRaglanSleeve(),
        armLimb = createTaperedArmLimb(),
        handLeft = createSculptedHand(mirrorX = 1f),
        handRight = createSculptedHand(mirrorX = -1f),
        goalieGlove = createGoalieGlove(),
        shortsPelvis = createShortsPelvis(),
        shortsLeg = createShortsLeg(),
        legSkin = createTaperedLegSkin(),
        ribbedSock = createRibbedHighSock(),
        proSneaker = createProSneaker(),
        sneakerLaces = createSneakerLaces()
    )

    /**
     * Mutable sculpted mesh builder that computes exact area-weighted smooth vertex normals
     * from triangle topology so organic deformations catch light without any faceting.
     */
    private class SculptBuilder {
        val px = ArrayList<Float>(1024)
        val py = ArrayList<Float>(1024)
        val pz = ArrayList<Float>(1024)
        val uArr = ArrayList<Float>(1024)
        val vArr = ArrayList<Float>(1024)
        val indices = ArrayList<Short>(2048)

        fun addVert(x: Float, y: Float, z: Float, u: Float = 0f, v: Float = 0f): Short {
            val id = px.size.toShort()
            px.add(x); py.add(y); pz.add(z)
            uArr.add(u); vArr.add(v)
            return id
        }

        fun addTri(a: Short, b: Short, c: Short) {
            indices.add(a); indices.add(b); indices.add(c)
        }

        fun addQuad(a: Short, b: Short, c: Short, d: Short) {
            indices.add(a); indices.add(b); indices.add(c)
            indices.add(a); indices.add(c); indices.add(d)
        }

        /** Adds a smooth deformed ellipsoid blob positioned, rotated, and scaled in local space. */
        fun addEllipsoid(
            cx: Float, cy: Float, cz: Float,
            rx: Float, ry: Float, rz: Float,
            rotXDeg: Float = 0f, rotYDeg: Float = 0f, rotZDeg: Float = 0f,
            stacks: Int = 10, slices: Int = 14,
            deform: ((Float, Float, Float) -> Triple<Float, Float, Float>)? = null
        ) {
            val base = px.size
            val rxRad = Math.toRadians(rotXDeg.toDouble()).toFloat()
            val ryRad = Math.toRadians(rotYDeg.toDouble()).toFloat()
            val rzRad = Math.toRadians(rotZDeg.toDouble()).toFloat()
            val crx = cos(rxRad); val srx = sin(rxRad)
            val cry = cos(ryRad); val sry = sin(ryRad)
            val crz = cos(rzRad); val srz = sin(rzRad)

            for (i in 0..stacks) {
                val v = i.toFloat() / stacks
                val phi = v * PI.toFloat()
                val sp = sin(phi); val cp = cos(phi)
                for (j in 0..slices) {
                    val u = j.toFloat() / slices
                    val th = u * (2.0 * PI).toFloat()
                    var lx = cos(th) * sp * rx
                    var ly = cp * ry
                    var lz = sin(th) * sp * rz
                    if (deform != null) {
                        val d = deform(lx, ly, lz)
                        lx = d.first; ly = d.second; lz = d.third
                    }
                    // Rotate Z -> X -> Y
                    val x1 = lx * crz - ly * srz
                    val y1 = lx * srz + ly * crz
                    val z1 = lz

                    val y2 = y1 * crx - z1 * srx
                    val z2 = y1 * srx + z1 * crx
                    val x2 = x1

                    val x3 = x2 * cry + z2 * sry
                    val z3 = -x2 * sry + z2 * cry
                    val y3 = y2

                    addVert(cx + x3, cy + y3, cz + z3, u, v)
                }
            }
            val stride = slices + 1
            for (i in 0 until stacks) {
                for (j in 0 until slices) {
                    val a = (base + i * stride + j).toShort()
                    val b = (base + (i + 1) * stride + j).toShort()
                    val c = (base + (i + 1) * stride + j + 1).toShort()
                    val d = (base + i * stride + j + 1).toShort()
                    addQuad(a, d, c, b)
                }
            }
        }

        /** Adds a tapered smooth organic tube along a 3D spine (for hair locks, eyebrows, laces, fingers). */
        fun addTaperedStrand(
            points: List<FloatArray>, // each: [x, y, z, rx, ry]
            radialSegments: Int = 10,
            capEnds: Boolean = true
        ) {
            if (points.size < 2) return
            val base = px.size
            val ringCount = points.size

            for (i in 0 until ringCount) {
                val pt = points[i]
                val prev = points[(i - 1).coerceAtLeast(0)]
                val next = points[(i + 1).coerceAtMost(ringCount - 1)]

                // Tangent vector
                var tx = next[0] - prev[0]
                var ty = next[1] - prev[1]
                var tz = next[2] - prev[2]
                val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
                tx /= tLen; ty /= tLen; tz /= tLen

                // Reference up vector not parallel to tangent
                val refX = if (abs(ty) > 0.92f) 1f else 0f
                val refY = if (abs(ty) > 0.92f) 0f else 1f
                val refZ = 0f

                // Right = normalize(cross(tangent, ref))
                var rx = ty * refZ - tz * refY
                var ry = tz * refX - tx * refZ
                var rz = tx * refY - ty * refX
                val rLen = sqrt(rx * rx + ry * ry + rz * rz).coerceAtLeast(1e-5f)
                rx /= rLen; ry /= rLen; rz /= rLen

                // Up = cross(right, tangent)
                val ux = ry * tz - rz * ty
                val uy = rz * tx - rx * tz
                val uz = rx * ty - ry * tx

                val radA = pt[3]
                val radB = pt[4]
                val v = i.toFloat() / (ringCount - 1)

                for (j in 0..radialSegments) {
                    val u = j.toFloat() / radialSegments
                    val ang = u * (2.0 * PI).toFloat()
                    val ca = cos(ang) * radA
                    val sa = sin(ang) * radB
                    val vx = pt[0] + rx * ca + ux * sa
                    val vy = pt[1] + ry * ca + uy * sa
                    val vz = pt[2] + rz * ca + uz * sa
                    addVert(vx, vy, vz, u, v)
                }
            }

            val stride = radialSegments + 1
            for (i in 0 until ringCount - 1) {
                for (j in 0 until radialSegments) {
                    val a = (base + i * stride + j).toShort()
                    val b = (base + (i + 1) * stride + j).toShort()
                    val c = (base + (i + 1) * stride + j + 1).toShort()
                    val d = (base + i * stride + j + 1).toShort()
                    addQuad(a, b, c, d)
                }
            }

            if (capEnds) {
                val p0 = points.first()
                val startTip = addVert(p0[0], p0[1], p0[2], 0.5f, 0f)
                for (j in 0 until radialSegments) {
                    addTri(startTip, (base + j).toShort(), (base + j + 1).toShort())
                }
                val pLast = points.last()
                val endTip = addVert(pLast[0], pLast[1], pLast[2], 0.5f, 1f)
                val lastRing = base + (ringCount - 1) * stride
                for (j in 0 until radialSegments) {
                    addTri(endTip, (lastRing + j + 1).toShort(), (lastRing + j).toShort())
                }
            }
        }

        fun build(weldGridStride: Int = 0): GlMesh {
            val vCount = px.size
            val nx = FloatArray(vCount)
            val ny = FloatArray(vCount)
            val nz = FloatArray(vCount)

            var k = 0
            while (k < indices.size) {
                val ia = indices[k].toInt() and 0xFFFF
                val ib = indices[k + 1].toInt() and 0xFFFF
                val ic = indices[k + 2].toInt() and 0xFFFF

                val e1x = px[ib] - px[ia]; val e1y = py[ib] - py[ia]; val e1z = pz[ib] - pz[ia]
                val e2x = px[ic] - px[ia]; val e2y = py[ic] - py[ia]; val e2z = pz[ic] - pz[ia]

                val fnx = e1y * e2z - e1z * e2y
                val fny = e1z * e2x - e1x * e2z
                val fnz = e1x * e2y - e1y * e2x

                nx[ia] += fnx; ny[ia] += fny; nz[ia] += fnz
                nx[ib] += fnx; ny[ib] += fny; nz[ib] += fnz
                nx[ic] += fnx; ny[ic] += fny; nz[ic] += fnz
                k += 3
            }

            // Weld wrap-around UV seam normals on single-surface rotational meshes
            if (weldGridStride > 1) {
                val rings = vCount / weldGridStride
                for (r in 0 until rings) {
                    val i0 = r * weldGridStride
                    val i1 = i0 + weldGridStride - 1
                    val sx = nx[i0] + nx[i1]
                    val sy = ny[i0] + ny[i1]
                    val sz = nz[i0] + nz[i1]
                    nx[i0] = sx; ny[i0] = sy; nz[i0] = sz
                    nx[i1] = sx; ny[i1] = sy; nz[i1] = sz
                }
            }

            val verts = FloatArray(vCount * 8)
            for (i in 0 until vCount) {
                val len = sqrt(nx[i] * nx[i] + ny[i] * ny[i] + nz[i] * nz[i]).coerceAtLeast(1e-5f)
                val off = i * 8
                verts[off] = px[i]
                verts[off + 1] = py[i]
                verts[off + 2] = pz[i]
                verts[off + 3] = nx[i] / len
                verts[off + 4] = ny[i] / len
                verts[off + 5] = nz[i] / len
                verts[off + 6] = uArr[i]
                verts[off + 7] = vArr[i]
            }
            return GlMesh(verts, indices.toShortArray())
        }
    }

    private fun gauss2(x: Float, y: Float, cx: Float, cy: Float, sx: Float, sy: Float): Float {
        val dx = (x - cx) / sx
        val dy = (y - cy) / sy
        return exp(-(dx * dx + dy * dy).toDouble()).toFloat()
    }

    // =========================================================================
    // 1. SCULPTED PIXAR-STYLE CHIBI HEAD (unit scale ~1.0, scaled by ~0.39)
    // =========================================================================
    private fun createSculptedHead(): GlMesh {
        val sb = SculptBuilder()
        val stacks = 30
        val slices = 38

        for (i in 0..stacks) {
            val v = i.toFloat() / stacks
            val phi = v * PI.toFloat()
            val sp = sin(phi)
            val cp = cos(phi)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                val dirX = cos(th) * sp
                val dirY = cp
                val dirZ = sin(th) * sp

                // Base chibi cranium proportions: wide soft cheeks, slightly taller dome, cute tapered chin
                var x = dirX * 1.00f
                var y = dirY * 1.03f
                var z = dirZ * 0.96f

                // Forehead fullness (upper front)
                if (dirY > 0.15f && dirZ > 0f) {
                    val fh = gauss2(dirX, dirY, 0f, 0.45f, 0.75f, 0.45f) * dirZ
                    z += fh * 0.06f
                    x *= (1f + fh * 0.03f)
                }

                // Soft cute chibi cheeks (lower sides + front)
                val cheekL = gauss2(dirX, dirY, 0.56f, -0.24f, 0.36f, 0.32f)
                val cheekR = gauss2(dirX, dirY, -0.56f, -0.24f, 0.36f, 0.32f)
                val cheeks = (cheekL + cheekR) * (dirZ * 0.65f + 0.45f).coerceAtLeast(0f)
                x += (if (dirX >= 0f) 1f else -1f) * cheeks * 0.105f
                z += cheeks * 0.085f

                // Gently tapered cute chin at the very bottom front
                if (dirY < -0.35f) {
                    val chinFactor = ((-dirY - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    x *= (1f - chinFactor * 0.19f)
                    if (dirZ > 0f) {
                        val chinTip = gauss2(dirX, dirY, 0f, -0.78f, 0.36f, 0.25f) * dirZ
                        z += chinTip * 0.065f
                        y -= chinTip * 0.03f
                    }
                }

                // Front facial sculpting (only on +Z hemisphere)
                if (dirZ > 0.12f) {
                    val frontMask = ((dirZ - 0.12f) / 0.88f).coerceIn(0f, 1f)

                    // Subtle eye socket recesses so glossy eyes nestle cleanly inside eyelids
                    val sockL = gauss2(dirX, dirY, 0.36f, -0.02f, 0.23f, 0.19f)
                    val sockR = gauss2(dirX, dirY, -0.36f, -0.02f, 0.23f, 0.19f)
                    z -= (sockL + sockR) * 0.115f * frontMask

                    // Soft brow ridge above the sockets
                    val browL = gauss2(dirX, dirY, 0.36f, 0.23f, 0.24f, 0.09f)
                    val browR = gauss2(dirX, dirY, -0.36f, 0.23f, 0.24f, 0.09f)
                    z += (browL + browR) * 0.045f * frontMask

                    // Cute sculpted Pixar button nose + soft bridge
                    val noseTip = gauss2(dirX, dirY, 0f, -0.17f, 0.135f, 0.105f)
                    val noseBridge = gauss2(dirX, dirY, 0f, -0.04f, 0.09f, 0.15f)
                    val nostrils = (gauss2(dirX, dirY, 0.085f, -0.20f, 0.065f, 0.05f) +
                            gauss2(dirX, dirY, -0.085f, -0.20f, 0.065f, 0.05f))
                    z += (noseTip * 0.165f + noseBridge * 0.06f + nostrils * 0.05f) * frontMask
                    y += noseTip * 0.015f * frontMask

                    // Gentle upper lip pillow & warm smile crease
                    val smileCurveY = -0.44f + dirX * dirX * 0.42f
                    val mouthCrease = exp(-(((dirY - smileCurveY) / 0.045f).pow(2)).toDouble()).toFloat() *
                            exp(-((dirX / 0.30f).pow(2)).toDouble()).toFloat()
                    val upperLip = gauss2(dirX, dirY, 0f, -0.38f, 0.22f, 0.06f)
                    val lowerLip = gauss2(dirX, dirY, 0f, -0.49f, 0.19f, 0.065f)
                    z += (upperLip * 0.045f + lowerLip * 0.052f - mouthCrease * 0.055f) * frontMask
                }

                // Slight back-of-cranium taper near neck
                if (dirZ < -0.2f && dirY < -0.35f) {
                    val backNeck = ((-dirY - 0.35f) * (-dirZ - 0.2f)).coerceIn(0f, 1f)
                    z += backNeck * 0.16f
                }

                sb.addVert(x, y, z, u, v)
            }
        }

        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }
        return sb.build(weldGridStride = stride)
    }

    // =========================================================================
    // 2. SCULPTED CURVED EARS PAIR (in head local space)
    // =========================================================================
    private fun createSculptedEarsPair(): GlMesh {
        val sb = SculptBuilder()
        for (side in floatArrayOf(-1f, 1f)) {
            sb.addEllipsoid(
                cx = side * 0.99f, cy = -0.11f, cz = -0.02f,
                rx = 0.16f, ry = 0.26f, rz = 0.15f,
                rotXDeg = -6f, rotYDeg = side * 24f, rotZDeg = side * -12f,
                stacks = 12, slices = 16
            ) { lx, ly, lz ->
                // Carve subtle front concha hollow so the ear rim looks sculpted
                val hollow = if (lz > 0f) {
                    gauss2(lx * side, ly, 0.02f, -0.02f, 0.09f, 0.13f) * 0.075f
                } else 0f
                Triple(lx, ly, lz - hollow)
            }
        }
        return sb.build()
    }

    // =========================================================================
    // 3. EXPRESSIVE BIG PIXAR EYES PAIR (rendered with dedicated Iris/Catchlight shader)
    // =========================================================================
    private fun createEyesPair(): GlMesh {
        val sb = SculptBuilder()
        for (side in floatArrayOf(-1f, 1f)) {
            sb.addEllipsoid(
                cx = side * 0.355f, cy = -0.025f, cz = 0.805f,
                rx = 0.215f, ry = 0.232f, rz = 0.165f,
                rotYDeg = side * 14f,
                stacks = 14, slices = 18
            )
        }
        return sb.build()
    }

    // =========================================================================
    // 4. UPPER EYELASH / EYELID ARCS (frames those big brown eyes cleanly!)
    // =========================================================================
    private fun createEyeLashesPair(): GlMesh {
        val sb = SculptBuilder()
        for (side in floatArrayOf(-1f, 1f)) {
            val pts = ArrayList<FloatArray>()
            val steps = 10
            for (s in 0..steps) {
                val t = s.toFloat() / steps // 0 = inner corner, 1 = outer corner
                val ang = (PI * 0.12f + t * PI * 0.78f).toFloat()
                val ex = side * (0.355f - cos(ang) * 0.232f)
                val ey = -0.015f + sin(ang) * 0.228f
                val ez = 0.86f + sin(ang) * 0.105f
                val thick = 0.024f + sin(t * PI.toFloat()) * 0.020f
                pts.add(floatArrayOf(ex, ey, ez, thick, thick * 0.75f))
            }
            sb.addTaperedStrand(pts, radialSegments = 8, capEnds = true)
        }
        return sb.build()
    }

    // =========================================================================
    // 5. SCULPTED ARCHED EYEBROWS (uses character hair color)
    // =========================================================================
    private fun createEyebrowsPair(): GlMesh {
        val sb = SculptBuilder()
        for (side in floatArrayOf(-1f, 1f)) {
            val pts = ArrayList<FloatArray>()
            val steps = 8
            for (s in 0..steps) {
                val t = s.toFloat() / steps
                val bx = side * (0.15f + t * 0.42f)
                val arch = sin(t * PI.toFloat()) * 0.065f
                val by = 0.255f + arch - t * 0.025f
                val bz = 0.905f - t * t * 0.16f
                val rad = 0.036f * (1f - t * 0.48f) * (0.65f + sin(t * PI.toFloat()) * 0.45f)
                pts.add(floatArrayOf(bx, by, bz, rad, rad * 0.72f))
            }
            sb.addTaperedStrand(pts, radialSegments = 8, capEnds = true)
        }
        return sb.build()
    }

    // =========================================================================
    // 6. WARM SMILING MOUTH CURVE
    // =========================================================================
    private fun createSmilingMouth(): GlMesh {
        val sb = SculptBuilder()
        val pts = ArrayList<FloatArray>()
        val steps = 10
        for (s in 0..steps) {
            val t = s.toFloat() / steps
            val mx = (t - 0.5f) * 0.50f
            val smile = mx * mx * 0.72f
            val my = -0.455f + smile
            val mz = 0.895f - mx * mx * 0.52f
            val rad = 0.020f + sin(t * PI.toFloat()) * 0.015f
            pts.add(floatArrayOf(mx, my, mz, rad * 0.85f, rad))
        }
        sb.addTaperedStrand(pts, radialSegments = 8, capEnds = true)
        return sb.build()
    }

    // =========================================================================
    // 7. MULTI-LOCK LAYERED SWEPT HAIR (exact silhouette of reference boy!)
    // =========================================================================
    private fun createLayeredSweptHair(): GlMesh {
        val sb = SculptBuilder()

        // A. Sculpted volumetric hair base helmet hugging cranium with soft wave & hairline
        val stacks = 18
        val slices = 28
        val baseStart = sb.px.size
        for (i in 0..stacks) {
            val v = i.toFloat() / stacks
            val phi = v * (PI * 0.68).toFloat()
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                val cx = cos(th)
                val cz = sin(th)
                // Open nicely around the face (+Z), dip lower on back & temples
                val faceOpen = (cz + 0.18f).coerceAtLeast(0f) * v * 0.46f
                val earNotch = exp(-(((abs(cx) - 0.92f) / 0.25f).pow(2)).toDouble()).toFloat() *
                        (1f - abs(cz) * 1.4f).coerceAtLeast(0f) * v * 0.14f
                val effPhi = (phi - faceOpen - earNotch).coerceAtLeast(0f)
                val sp = sin(effPhi)
                val cp = cos(effPhi)

                // Asymmetric stylish crown lift (slightly fuller on upper-left sweeping right)
                val crownWave = 0.095f * cp * (0.7f + 0.4f * cos(th + 0.7f))
                val strandRidges = 0.022f * sin(th * 9f + v * 4.5f) * sp
                val r = 1.075f + crownWave + strandRidges
                val x = cx * sp * r * 1.03f
                val y = cp * (1.13f + crownWave * 0.85f) + 0.04f
                val z = cz * sp * r * 1.02f - 0.03f
                sb.addVert(x, y, z, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (baseStart + i * stride + j).toShort()
                val b = (baseStart + (i + 1) * stride + j).toShort()
                val c = (baseStart + (i + 1) * stride + j + 1).toShort()
                val d = (baseStart + i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }

        // B. Sculpted layered front sweeping bangs (just like the reference portrait!)
        val frontBangs = listOf(
            // Main thick central-right sweeping wave across upper forehead
            listOf(
                floatArrayOf(-0.68f, 0.96f, 0.46f, 0.22f, 0.14f),
                floatArrayOf(-0.22f, 0.90f, 0.84f, 0.26f, 0.15f),
                floatArrayOf(0.28f, 0.76f, 0.92f, 0.23f, 0.13f),
                floatArrayOf(0.68f, 0.56f, 0.78f, 0.15f, 0.10f),
                floatArrayOf(0.92f, 0.34f, 0.52f, 0.07f, 0.06f)
            ),
            // Lower soft forehead lock sweeping down above left eye
            listOf(
                floatArrayOf(-0.56f, 0.76f, 0.68f, 0.17f, 0.11f),
                floatArrayOf(-0.18f, 0.64f, 0.95f, 0.19f, 0.11f),
                floatArrayOf(0.18f, 0.50f, 0.98f, 0.14f, 0.085f),
                floatArrayOf(0.45f, 0.38f, 0.90f, 0.065f, 0.045f)
            ),
            // Delicate central bang tuft dipping softly toward brow center
            listOf(
                floatArrayOf(-0.26f, 0.82f, 0.80f, 0.14f, 0.10f),
                floatArrayOf(-0.08f, 0.62f, 0.99f, 0.13f, 0.085f),
                floatArrayOf(0.05f, 0.43f, 0.99f, 0.085f, 0.055f),
                floatArrayOf(0.14f, 0.32f, 0.94f, 0.035f, 0.025f)
            ),
            // Right-temple feathered fringe lock
            listOf(
                floatArrayOf(-0.84f, 0.78f, 0.34f, 0.18f, 0.13f),
                floatArrayOf(-0.74f, 0.55f, 0.70f, 0.16f, 0.10f),
                floatArrayOf(-0.54f, 0.38f, 0.86f, 0.10f, 0.065f),
                floatArrayOf(-0.36f, 0.33f, 0.91f, 0.045f, 0.035f)
            ),
            // Top voluminous crown crest swoop (gives that Pixar messy charm!)
            listOf(
                floatArrayOf(-0.58f, 1.12f, -0.05f, 0.24f, 0.16f),
                floatArrayOf(-0.12f, 1.24f, 0.35f, 0.27f, 0.17f),
                floatArrayOf(0.42f, 1.14f, 0.45f, 0.24f, 0.15f),
                floatArrayOf(0.84f, 0.86f, 0.30f, 0.16f, 0.11f),
                floatArrayOf(1.06f, 0.54f, 0.12f, 0.08f, 0.06f)
            ),
            // Back crown swirl layer
            listOf(
                floatArrayOf(-0.62f, 1.02f, -0.42f, 0.24f, 0.16f),
                floatArrayOf(0.02f, 1.14f, -0.52f, 0.26f, 0.17f),
                floatArrayOf(0.62f, 0.96f, -0.38f, 0.22f, 0.14f),
                floatArrayOf(0.98f, 0.62f, -0.14f, 0.13f, 0.09f)
            ),
            // Left sideburn tuft framing ear
            listOf(
                floatArrayOf(0.95f, 0.56f, 0.34f, 0.14f, 0.11f),
                floatArrayOf(1.03f, 0.26f, 0.32f, 0.12f, 0.09f),
                floatArrayOf(0.96f, -0.02f, 0.26f, 0.08f, 0.06f),
                floatArrayOf(0.86f, -0.18f, 0.22f, 0.04f, 0.035f)
            ),
            // Right sideburn tuft framing ear
            listOf(
                floatArrayOf(-0.95f, 0.56f, 0.34f, 0.14f, 0.11f),
                floatArrayOf(-1.03f, 0.26f, 0.32f, 0.12f, 0.09f),
                floatArrayOf(-0.96f, -0.02f, 0.26f, 0.08f, 0.06f),
                floatArrayOf(-0.86f, -0.18f, 0.22f, 0.04f, 0.035f)
            ),
            // Cute flyaway hair flick on upper left (matching reference silhouette!)
            listOf(
                floatArrayOf(0.55f, 1.06f, 0.05f, 0.12f, 0.09f),
                floatArrayOf(0.90f, 1.04f, 0.00f, 0.09f, 0.07f),
                floatArrayOf(1.16f, 0.92f, -0.04f, 0.035f, 0.03f)
            ),
            // Cute flyaway tuft on upper right
            listOf(
                floatArrayOf(-0.62f, 1.02f, 0.08f, 0.12f, 0.09f),
                floatArrayOf(-0.95f, 0.94f, 0.04f, 0.085f, 0.065f),
                floatArrayOf(-1.16f, 0.78f, 0.00f, 0.035f, 0.028f)
            )
        )
        for (lock in frontBangs) {
            sb.addTaperedStrand(lock, radialSegments = 9, capEnds = true)
        }

        return sb.build()
    }

    // =========================================================================
    // 8. SMOOTH TAPERED NECK
    // =========================================================================
    private fun createSmoothNeck(): GlMesh {
        val sb = SculptBuilder()
        val rings = listOf(
            floatArrayOf(0.52f, 0.115f, 0.115f),
            floatArrayOf(0.20f, 0.105f, 0.102f),
            floatArrayOf(-0.15f, 0.112f, 0.108f),
            floatArrayOf(-0.48f, 0.155f, 0.145f)
        )
        val slices = 16
        for (i in rings.indices) {
            val y = rings[i][0]; val rx = rings[i][1]; val rz = rings[i][2]
            val v = i.toFloat() / (rings.size - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                sb.addVert(cos(th) * rx, y, sin(th) * rz, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until rings.size - 1) {
            for (j in 0 until slices) {
                sb.addQuad(
                    (i * stride + j).toShort(),
                    (i * stride + j + 1).toShort(),
                    ((i + 1) * stride + j + 1).toShort(),
                    ((i + 1) * stride + j).toShort()
                )
            }
        }
        return sb.build(weldGridStride = stride)
    }

    // =========================================================================
    // 9. TAILORED FLARED RAGLAN V-NECK JERSEY TORSO
    //    Matches the reference's slightly A-line chibi football shirt with stitched hem!
    // =========================================================================
    private fun createTailoredJerseyTorso(): GlMesh {
        val sb = SculptBuilder()
        val slices = 28
        // [y, rx, rz, zOffset] from top neck opening down to flared bottom hem
        val profile = listOf(
            floatArrayOf(0.50f, 0.00f, 0.00f, 0.00f),
            floatArrayOf(0.49f, 0.22f, 0.19f, 0.00f),
            floatArrayOf(0.44f, 0.44f, 0.30f, 0.00f),
            floatArrayOf(0.35f, 0.54f, 0.34f, 0.01f),
            floatArrayOf(0.18f, 0.50f, 0.35f, 0.015f),
            floatArrayOf(-0.02f, 0.49f, 0.355f, 0.02f),
            floatArrayOf(-0.22f, 0.51f, 0.365f, 0.015f),
            floatArrayOf(-0.39f, 0.535f, 0.375f, 0.01f), // slight jersey hem flare
            floatArrayOf(-0.46f, 0.545f, 0.38f, 0.005f), // stitched bottom hem lip
            floatArrayOf(-0.50f, 0.49f, 0.34f, 0.00f),
            floatArrayOf(-0.51f, 0.00f, 0.00f, 0.00f)
        )

        for (i in profile.indices) {
            val y = profile[i][0]
            val rx = profile[i][1]
            val rz = profile[i][2]
            val zOff = profile[i][3]
            val v = i.toFloat() / (profile.size - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                val cx = cos(th)
                val cz = sin(th)
                // Gentle natural jersey drape folds near lower hem
                val drape = if (i in 4..8) sin(th * 6f + 0.4f) * 0.010f * ((i - 3) / 5f) else 0f
                val x = cx * (rx + drape)
                val z = zOff + cz * (rz + drape)
                sb.addVert(x, y, z, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until profile.size - 1) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }
        return sb.build(weldGridStride = stride)
    }

    // =========================================================================
    // 10. FLARED SHORT RAGLAN SLEEVE (open cuff look!)
    // =========================================================================
    private fun createRaglanSleeve(): GlMesh {
        val sb = SculptBuilder()
        val slices = 18
        val profile = listOf(
            floatArrayOf(0.45f, 0.00f, 0.00f),
            floatArrayOf(0.42f, 0.46f, 0.46f),
            floatArrayOf(0.25f, 0.56f, 0.54f),
            floatArrayOf(0.00f, 0.54f, 0.52f),
            floatArrayOf(-0.28f, 0.58f, 0.56f), // subtle athletic sleeve cuff flare
            floatArrayOf(-0.46f, 0.60f, 0.58f),
            floatArrayOf(-0.50f, 0.48f, 0.46f),
            floatArrayOf(-0.44f, 0.00f, 0.00f)
        )
        for (i in profile.indices) {
            val y = profile[i][0]; val rx = profile[i][1]; val rz = profile[i][2]
            val v = i.toFloat() / (profile.size - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                sb.addVert(cos(th) * rx, y, sin(th) * rz, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until profile.size - 1) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }
        return sb.build(weldGridStride = stride)
    }

    // =========================================================================
    // 11. ORGANIC TAPERED ARM LIMB
    // =========================================================================
    private fun createTaperedArmLimb(): GlMesh {
        val sb = SculptBuilder()
        val slices = 14
        val profile = listOf(
            floatArrayOf(0.50f, 0.00f, 0.00f),
            floatArrayOf(0.46f, 0.42f, 0.42f),
            floatArrayOf(0.24f, 0.46f, 0.45f),
            floatArrayOf(0.00f, 0.44f, 0.43f),
            floatArrayOf(-0.26f, 0.39f, 0.38f),
            floatArrayOf(-0.46f, 0.35f, 0.34f),
            floatArrayOf(-0.50f, 0.00f, 0.00f)
        )
        for (i in profile.indices) {
            val y = profile[i][0]; val rx = profile[i][1]; val rz = profile[i][2]
            val v = i.toFloat() / (profile.size - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                sb.addVert(cos(th) * rx, y, sin(th) * rz, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until profile.size - 1) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }
        return sb.build(weldGridStride = stride)
    }

    // =========================================================================
    // 12. SCULPTED 5-FINGERED EXPRESSIVE HAND (replaces round ball hands!)
    //     mirrorX = +1 for left hand (+X arm), -1 for right hand (-X arm)
    // =========================================================================
    private fun createSculptedHand(mirrorX: Float): GlMesh {
        val sb = SculptBuilder()
        // Sculpted slightly cupped palm
        sb.addEllipsoid(
            cx = 0f, cy = -0.06f, cz = 0f,
            rx = 0.44f, ry = 0.46f, rz = 0.28f,
            stacks = 10, slices = 14
        )
        // Thumb extending inward & slightly forward
        sb.addTaperedStrand(
            listOf(
                floatArrayOf(-mirrorX * 0.24f, -0.06f, 0.14f, 0.145f, 0.135f),
                floatArrayOf(-mirrorX * 0.44f, -0.24f, 0.28f, 0.125f, 0.115f),
                floatArrayOf(-mirrorX * 0.50f, -0.44f, 0.34f, 0.095f, 0.090f)
            ),
            radialSegments = 7
        )
        // 4 curved cute chibi fingers
        val fingerSpecs = listOf(
            // [xOffset, zOffset, length, spreadAngleX]
            floatArrayOf(-mirrorX * 0.26f, 0.10f, 0.52f, -mirrorX * 0.06f),
            floatArrayOf(-mirrorX * 0.08f, 0.06f, 0.58f, -mirrorX * 0.01f),
            floatArrayOf(mirrorX * 0.11f, 0.02f, 0.55f, mirrorX * 0.04f),
            floatArrayOf(mirrorX * 0.28f, -0.04f, 0.44f, mirrorX * 0.09f)
        )
        for (f in fingerSpecs) {
            val fx = f[0]; val fz = f[1]; val fl = f[2]; val spx = f[3]
            sb.addTaperedStrand(
                listOf(
                    floatArrayOf(fx, -0.34f, fz, 0.105f, 0.10f),
                    floatArrayOf(fx + spx, -0.34f - fl * 0.52f, fz + 0.08f, 0.092f, 0.088f),
                    floatArrayOf(fx + spx * 1.4f, -0.34f - fl, fz + 0.18f, 0.072f, 0.070f)
                ),
                radialSegments = 7
            )
        }
        return sb.build()
    }

    private fun createGoalieGlove(): GlMesh {
        val sb = SculptBuilder()
        sb.addEllipsoid(0f, -0.10f, 0f, 0.56f, 0.62f, 0.38f, stacks = 10, slices = 14)
        sb.addEllipsoid(0.46f, -0.18f, 0.20f, 0.22f, 0.30f, 0.20f, rotZDeg = -28f, stacks = 8, slices = 10)
        return sb.build()
    }

    // =========================================================================
    // 13. TAILORED ATHLETIC SHORTS (Pelvis + Hemmed Shorts Legs)
    // =========================================================================
    private fun createShortsPelvis(): GlMesh {
        val sb = SculptBuilder()
        val slices = 22
        val profile = listOf(
            floatArrayOf(0.48f, 0.00f, 0.00f),
            floatArrayOf(0.45f, 0.48f, 0.36f),
            floatArrayOf(0.18f, 0.53f, 0.39f),
            floatArrayOf(-0.14f, 0.55f, 0.40f),
            floatArrayOf(-0.42f, 0.50f, 0.36f),
            floatArrayOf(-0.48f, 0.00f, 0.00f)
        )
        for (i in profile.indices) {
            val y = profile[i][0]; val rx = profile[i][1]; val rz = profile[i][2]
            val v = i.toFloat() / (profile.size - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                sb.addVert(cos(th) * rx, y, sin(th) * rz, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until profile.size - 1) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }
        return sb.build(weldGridStride = stride)
    }

    private fun createShortsLeg(): GlMesh {
        val sb = SculptBuilder()
        val slices = 20
        val profile = listOf(
            floatArrayOf(0.50f, 0.00f, 0.00f),
            floatArrayOf(0.46f, 0.52f, 0.50f),
            floatArrayOf(0.16f, 0.54f, 0.52f),
            floatArrayOf(-0.18f, 0.56f, 0.54f),
            floatArrayOf(-0.44f, 0.58f, 0.56f), // Crisp athletic shorts leg opening (red trim here!)
            floatArrayOf(-0.50f, 0.55f, 0.53f),
            floatArrayOf(-0.46f, 0.00f, 0.00f)
        )
        for (i in profile.indices) {
            val y = profile[i][0]; val rx = profile[i][1]; val rz = profile[i][2]
            val v = i.toFloat() / (profile.size - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                sb.addVert(cos(th) * rx, y, sin(th) * rz, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until profile.size - 1) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }
        return sb.build(weldGridStride = stride)
    }

    // =========================================================================
    // 14. ORGANIC KNEE / SKIN CALF TRANSITION
    // =========================================================================
    private fun createTaperedLegSkin(): GlMesh {
        val sb = SculptBuilder()
        val slices = 14
        val profile = listOf(
            floatArrayOf(0.50f, 0.00f, 0.00f),
            floatArrayOf(0.44f, 0.44f, 0.44f),
            floatArrayOf(0.10f, 0.46f, 0.48f), // subtle knee cap fullness
            floatArrayOf(-0.24f, 0.43f, 0.44f),
            floatArrayOf(-0.48f, 0.40f, 0.40f),
            floatArrayOf(-0.50f, 0.00f, 0.00f)
        )
        for (i in profile.indices) {
            val y = profile[i][0]; val rx = profile[i][1]; val rz = profile[i][2]
            val v = i.toFloat() / (profile.size - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                sb.addVert(cos(th) * rx, y, sin(th) * rz, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until profile.size - 1) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }
        return sb.build(weldGridStride = stride)
    }

    // =========================================================================
    // 15. RIBBED HIGH FOOTBALL SOCK (with sculpted top cuff & vertical knit ribs!)
    // =========================================================================
    private fun createRibbedHighSock(): GlMesh {
        val sb = SculptBuilder()
        val slices = 24
        val profile = listOf(
            floatArrayOf(0.52f, 0.00f, 0.00f, 0.0f),
            floatArrayOf(0.50f, 0.48f, 0.48f, 0.0f),
            floatArrayOf(0.42f, 0.52f, 0.52f, 1.0f), // thick folded top sock cuff
            floatArrayOf(0.32f, 0.47f, 0.47f, 1.0f),
            floatArrayOf(0.08f, 0.48f, 0.50f, 0.8f), // athletic calf swell
            floatArrayOf(-0.22f, 0.42f, 0.44f, 0.6f),
            floatArrayOf(-0.46f, 0.39f, 0.40f, 0.3f),
            floatArrayOf(-0.50f, 0.00f, 0.00f, 0.0f)
        )
        for (i in profile.indices) {
            val y = profile[i][0]; val rx = profile[i][1]; val rz = profile[i][2]; val ribW = profile[i][3]
            val v = i.toFloat() / (profile.size - 1)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                val rib = 1f + sin(th * 12f) * 0.025f * ribW
                sb.addVert(cos(th) * rx * rib, y, sin(th) * rz * rib, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until profile.size - 1) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }
        return sb.build(weldGridStride = stride)
    }

    // =========================================================================
    // 16. SCULPTED PRO STRIPED SNEAKER / FOOTBALL SHOE
    //     Flat grippy rubber midsole, sleek rounded toe box, higher heel collar
    // =========================================================================
    private fun createProSneaker(): GlMesh {
        val sb = SculptBuilder()
        val stacks = 18
        val slices = 24

        for (i in 0..stacks) {
            val v = i.toFloat() / stacks
            val phi = v * PI.toFloat()
            val sp = sin(phi)
            val cp = cos(phi)
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val th = u * (2.0 * PI).toFloat()
                val cx = cos(th)
                val cz = sin(th)

                var x = cx * sp * 0.56f
                var y = cp * 0.44f
                var z = cz * sp * 1.00f

                // Flatten bottom rubber sole cleanly
                if (y < -0.22f) {
                    y = -0.22f + (y + 0.22f) * 0.22f
                    // Slight midsole bumper lip flare
                    x *= 1.08f
                    z *= 1.05f
                }

                // Taper forefoot slightly lower for sleek athletic sneaker profile, keep ankle collar higher in back
                if (z > 0.15f && y > -0.15f) {
                    val toeFrac = ((z - 0.15f) / 0.85f).coerceIn(0f, 1f)
                    y *= (1f - toeFrac * 0.34f)
                    x *= (1f + sin(toeFrac * PI.toFloat()) * 0.08f)
                } else if (z < -0.10f && y > 0.0f) {
                    val heelFrac = ((-z - 0.10f) / 0.90f).coerceIn(0f, 1f)
                    y += heelFrac * 0.14f // padded ankle collar
                }

                // Subtle tongue bump on top instep
                if (y > 0.10f && z in -0.25f..0.38f) {
                    val tongue = gauss2(x, z, 0f, 0.08f, 0.32f, 0.26f)
                    y += tongue * 0.09f
                }

                sb.addVert(x, y, z, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = (i * stride + j).toShort()
                val b = ((i + 1) * stride + j).toShort()
                val c = ((i + 1) * stride + j + 1).toShort()
                val d = (i * stride + j + 1).toShort()
                sb.addQuad(a, d, c, b)
            }
        }
        return sb.build(weldGridStride = stride)
    }

    // =========================================================================
    // 17. SCULPTED 3D CRISS-CROSS SHOELACES + BOW LOOPS (crisp white!)
    // =========================================================================
    private fun createSneakerLaces(): GlMesh {
        val sb = SculptBuilder()
        // 3 crisp criss-cross lace bars over the instep
        val zRows = floatArrayOf(0.36f, 0.20f, 0.04f)
        for (idx in zRows.indices) {
            val zMid = zRows[idx]
            val yTop = 0.33f + idx * 0.065f
            sb.addTaperedStrand(
                listOf(
                    floatArrayOf(-0.24f, yTop - 0.04f, zMid + 0.06f, 0.036f, 0.024f),
                    floatArrayOf(0.00f, yTop + 0.03f, zMid, 0.038f, 0.026f),
                    floatArrayOf(0.24f, yTop - 0.04f, zMid - 0.06f, 0.036f, 0.024f)
                ),
                radialSegments = 6
            )
            sb.addTaperedStrand(
                listOf(
                    floatArrayOf(0.24f, yTop - 0.04f, zMid + 0.06f, 0.036f, 0.024f),
                    floatArrayOf(0.00f, yTop + 0.03f, zMid, 0.038f, 0.026f),
                    floatArrayOf(-0.24f, yTop - 0.04f, zMid - 0.06f, 0.036f, 0.024f)
                ),
                radialSegments = 6
            )
        }
        // Cute sculpted bow loops at top of tongue
        for (side in floatArrayOf(-1f, 1f)) {
            sb.addTaperedStrand(
                listOf(
                    floatArrayOf(0f, 0.49f, -0.04f, 0.04f, 0.03f),
                    floatArrayOf(side * 0.20f, 0.56f, -0.02f, 0.048f, 0.035f),
                    floatArrayOf(side * 0.26f, 0.48f, 0.06f, 0.042f, 0.032f),
                    floatArrayOf(0.02f * side, 0.47f, -0.02f, 0.035f, 0.028f)
                ),
                radialSegments = 6
            )
        }
        return sb.build()
    }
}
