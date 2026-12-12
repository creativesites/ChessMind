package app.chessmind.board3d.mesh

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** An indexed triangle mesh: positions and normals (xyz each) plus counter-clockwise triangles. */
class Mesh(val positions: FloatArray, val normals: FloatArray, val indices: IntArray) {
    val vertexCount: Int get() = positions.size / 3

    fun min(axis: Int): Float = (axis until positions.size step 3).minOf { positions[it] }
    fun max(axis: Int): Float = (axis until positions.size step 3).maxOf { positions[it] }
}

/** Accumulates vertices and triangles; [transform] applies to everything added after it. */
class MeshBuilder {
    private var pos = FloatArray(3 * 1024)
    private var nrm = FloatArray(3 * 1024)
    private var idx = IntArray(3 * 1024)
    private var nv = 0
    private var ni = 0

    val vertexCount: Int get() = nv

    fun vertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float): Int {
        if (3 * (nv + 1) > pos.size) {
            pos = pos.copyOf(pos.size * 2)
            nrm = nrm.copyOf(nrm.size * 2)
        }
        val l = sqrt(nx * nx + ny * ny + nz * nz).takeIf { it > 1e-12f } ?: 1f
        pos[3 * nv] = x; pos[3 * nv + 1] = y; pos[3 * nv + 2] = z
        nrm[3 * nv] = nx / l; nrm[3 * nv + 1] = ny / l; nrm[3 * nv + 2] = nz / l
        return nv++
    }

    fun triangle(a: Int, b: Int, c: Int) {
        if (ni + 3 > idx.size) idx = idx.copyOf(idx.size * 2)
        idx[ni++] = a; idx[ni++] = b; idx[ni++] = c
    }

    /** Appends [mesh], moved by [t]. */
    fun add(mesh: Mesh, t: Transform = Transform.IDENTITY) {
        val base = nv
        for (i in 0 until mesh.vertexCount) {
            val p = t.point(mesh.positions[3 * i], mesh.positions[3 * i + 1], mesh.positions[3 * i + 2])
            val n = t.direction(mesh.normals[3 * i], mesh.normals[3 * i + 1], mesh.normals[3 * i + 2])
            vertex(p[0], p[1], p[2], n[0], n[1], n[2])
        }
        for (i in mesh.indices) {
            if (ni + 1 > idx.size) idx = idx.copyOf(idx.size * 2)
            idx[ni++] = base + i
        }
    }

    fun build(): Mesh = Mesh(pos.copyOf(3 * nv), nrm.copyOf(3 * nv), idx.copyOf(ni))
}

/** Rotation about Y (radians) then translation: all the placement the chess set needs. */
data class Transform(val rotateY: Float = 0f, val dx: Float = 0f, val dy: Float = 0f, val dz: Float = 0f) {
    fun point(x: Float, y: Float, z: Float): FloatArray {
        val c = cos(rotateY); val s = sin(rotateY)
        return floatArrayOf(x * c + z * s + dx, y + dy, -x * s + z * c + dz)
    }

    fun direction(x: Float, y: Float, z: Float): FloatArray {
        val c = cos(rotateY); val s = sin(rotateY)
        return floatArrayOf(x * c + z * s, y, -x * s + z * c)
    }

    companion object {
        val IDENTITY = Transform()
        fun at(x: Float, y: Float, z: Float, rotateY: Float = 0f) = Transform(rotateY, x, y, z)
    }
}

/** 2D point of a lathe profile (radius, height) or an extrusion outline (x, y). */
data class P2(val x: Float, val y: Float)

internal fun pts(vararg v: Double): List<P2> = v.toList().chunked(2).map { P2(it[0].toFloat(), it[1].toFloat()) }

object Shapes {
    /**
     * A Catmull-Rom spline through [points], sampled at [n] + 1 evenly spaced parameters: the same curve as three.js
     * `SplineCurve.getPoints(n)` that the prototype's piece profiles use. Radii are clamped at zero.
     */
    fun spline(points: List<P2>, n: Int = 70): List<P2> {
        val last = points.size - 1
        return (0..n).map { i ->
            val p = last * (i.toFloat() / n)
            val k = p.toInt().coerceAtMost(last)
            val w = p - k
            val p0 = points[if (k == 0) 0 else k - 1]
            val p1 = points[k]
            val p2 = points[if (k > last - 1) last else k + 1]
            val p3 = points[if (k > last - 2) last else k + 2]
            P2(max(0f, catmull(w, p0.x, p1.x, p2.x, p3.x)), catmull(w, p0.y, p1.y, p2.y, p3.y))
        }
    }

    private fun catmull(t: Float, p0: Float, p1: Float, p2: Float, p3: Float): Float {
        val v0 = (p2 - p0) * 0.5f
        val v1 = (p3 - p1) * 0.5f
        val t2 = t * t
        val t3 = t * t2
        return (2 * p1 - 2 * p2 + v0 + v1) * t3 + (-3 * p1 + 3 * p2 - 2 * v0 - v1) * t2 + v0 * t + p1
    }

    /**
     * Revolves a profile (radius, height), listed from the bottom centre outwards and up to the top centre, around Y.
     * Corners sharper than [creaseDegrees] get split normals so rims stay crisp; gentle curves are smooth.
     */
    fun lathe(profile: List<P2>, segments: Int = 64, creaseDegrees: Float = 40f): Mesh {
        val p = profile.fold(mutableListOf<P2>()) { acc, q -> if (acc.isEmpty() || dist(acc.last(), q) > 1e-5f) acc += q; acc }
        // Outward normal of each profile segment: (dy, -dr).
        val seg = (0 until p.size - 1).map { i ->
            val dr = p[i + 1].x - p[i].x
            val dy = p[i + 1].y - p[i].y
            val l = sqrt(dr * dr + dy * dy)
            P2(dy / l, -dr / l)
        }
        val creaseCos = cos(Math.toRadians(creaseDegrees.toDouble())).toFloat()
        val b = MeshBuilder()
        fun ring(i: Int, n: P2): Int {
            val first = b.vertexCount
            for (j in 0..segments) {
                val phi = (2 * Math.PI * j / segments).toFloat()
                val sn = sin(phi)
                val cs = cos(phi)
                b.vertex(p[i].x * sn, p[i].y, p[i].x * cs, n.x * sn, n.y, n.x * cs)
            }
            return first
        }
        // One shared ring per point on smooth curves; a corner sharper than the crease angle gets a ring per side.
        val ringIn = IntArray(p.size)
        val ringOut = IntArray(p.size)
        for (i in p.indices) {
            val before = seg.getOrNull(i - 1)
            val after = seg.getOrNull(i)
            if (before != null && after != null && before.x * after.x + before.y * after.y >= creaseCos) {
                val x = before.x + after.x
                val y = before.y + after.y
                val l = sqrt(x * x + y * y)
                ringIn[i] = ring(i, P2(x / l, y / l))
                ringOut[i] = ringIn[i]
            } else {
                if (before != null) ringIn[i] = ring(i, before)
                if (after != null) ringOut[i] = ring(i, after)
            }
        }
        for (s in seg.indices) {
            for (j in 0 until segments) {
                val a = ringOut[s] + j
                val c = ringIn[s + 1] + j
                if (p[s].x > 0f) b.triangle(a, a + 1, c)
                if (p[s + 1].x > 0f) b.triangle(a + 1, c + 1, c)
            }
        }
        return b.build()
    }

    fun sphere(r: Float, widthSegments: Int = 40, heightSegments: Int = 24): Mesh {
        val b = MeshBuilder()
        for (iy in 0..heightSegments) {
            val v = iy.toFloat() / heightSegments
            val theta = (Math.PI * v).toFloat()
            for (ix in 0..widthSegments) {
                val u = ix.toFloat() / widthSegments
                val phi = (2 * Math.PI * u).toFloat()
                val x = -cos(phi) * sin(theta)
                val y = cos(theta)
                val z = sin(phi) * sin(theta)
                b.vertex(r * x, r * y, r * z, x, y, z)
            }
        }
        val row = widthSegments + 1
        for (iy in 0 until heightSegments) for (ix in 0 until widthSegments) {
            val a = iy * row + ix + 1
            val bb = iy * row + ix
            val c = (iy + 1) * row + ix
            val d = (iy + 1) * row + ix + 1
            if (iy != 0) b.triangle(a, bb, d)
            if (iy != heightSegments - 1) b.triangle(bb, c, d)
        }
        return b.build()
    }

    fun box(w: Float, h: Float, d: Float): Mesh {
        val b = MeshBuilder()
        val x = w / 2; val y = h / 2; val z = d / 2
        // Each face: normal, then four corners counter-clockwise seen from outside.
        val faces = listOf(
            floatArrayOf(1f, 0f, 0f, x, -y, z, x, -y, -z, x, y, -z, x, y, z),
            floatArrayOf(-1f, 0f, 0f, -x, -y, -z, -x, -y, z, -x, y, z, -x, y, -z),
            floatArrayOf(0f, 1f, 0f, -x, y, z, x, y, z, x, y, -z, -x, y, -z),
            floatArrayOf(0f, -1f, 0f, -x, -y, -z, x, -y, -z, x, -y, z, -x, -y, z),
            floatArrayOf(0f, 0f, 1f, -x, -y, z, x, -y, z, x, y, z, -x, y, z),
            floatArrayOf(0f, 0f, -1f, x, -y, -z, -x, -y, -z, -x, y, -z, x, y, -z),
        )
        for (f in faces) {
            val first = b.vertexCount
            for (k in 0 until 4) b.vertex(f[3 + 3 * k], f[4 + 3 * k], f[5 + 3 * k], f[0], f[1], f[2])
            b.triangle(first, first + 1, first + 2)
            b.triangle(first, first + 2, first + 3)
        }
        return b.build()
    }

    /**
     * Extrudes a closed outline along +Z from 0 to [depth], with a rounded bevel of [bevelThickness] (along Z) and
     * [bevelSize] (outwards) on both faces, like three.js `ExtrudeGeometry` with `bevelEnabled`.
     */
    fun extrude(outline: List<P2>, depth: Float, bevelThickness: Float, bevelSize: Float, bevelSegments: Int): Mesh {
        val c = outline.fold(mutableListOf<P2>()) { acc, q -> if (acc.isEmpty() || dist(acc.last(), q) > 1e-5f) acc += q; acc }
            .let { if (dist(it.first(), it.last()) < 1e-5f) it.dropLast(1) else it }
            .let { if (area(it) < 0) it.reversed() else it } // counter-clockwise
        val n = c.size
        val en = (0 until n).map { i ->
            val a = c[i]; val bq = c[(i + 1) % n]
            val dx = bq.x - a.x; val dy = bq.y - a.y
            val l = sqrt(dx * dx + dy * dy)
            P2(dy / l, -dx / l)
        }
        val vn = (0 until n).map { i ->
            val a = en[(i + n - 1) % n]; val bq = en[i]
            val x = a.x + bq.x; val y = a.y + bq.y
            val l = sqrt(x * x + y * y).takeIf { it > 1e-6f } ?: 1f
            P2(x / l, y / l)
        }
        // Layers from the back face round to the front face: (z, outward offset, angle of the normal from -Z).
        data class Layer(val z: Float, val off: Float, val theta: Float)
        val layers = buildList {
            for (s in 0..bevelSegments) {
                val t = (s.toFloat() / bevelSegments) * (Math.PI / 2).toFloat()
                add(Layer(-bevelThickness * cos(t), bevelSize * sin(t), t))
            }
            for (s in bevelSegments downTo 0) {
                val t = (s.toFloat() / bevelSegments) * (Math.PI / 2).toFloat()
                add(Layer(depth + bevelThickness * cos(t), bevelSize * sin(t), Math.PI.toFloat() - t))
            }
        }
        val b = MeshBuilder()
        val rows = layers.map { l ->
            val first = b.vertexCount
            for (i in 0 until n) {
                val s = sin(l.theta); val cz = -cos(l.theta)
                b.vertex(c[i].x + vn[i].x * l.off, c[i].y + vn[i].y * l.off, l.z, vn[i].x * s, vn[i].y * s, cz)
            }
            first
        }
        for (k in 0 until rows.size - 1) for (i in 0 until n) {
            val j = (i + 1) % n
            val a = rows[k] + i; val a2 = rows[k] + j
            val u = rows[k + 1] + i; val u2 = rows[k + 1] + j
            b.triangle(a, a2, u)
            b.triangle(a2, u2, u)
        }
        val tris = triangulate(c)
        for ((z, nz) in listOf(-bevelThickness to -1f, depth + bevelThickness to 1f)) {
            val first = b.vertexCount
            for (q in c) b.vertex(q.x, q.y, z, 0f, 0f, nz)
            for (t in tris.indices step 3) {
                if (nz > 0) b.triangle(first + tris[t], first + tris[t + 1], first + tris[t + 2])
                else b.triangle(first + tris[t], first + tris[t + 2], first + tris[t + 1])
            }
        }
        return b.build()
    }

    /** Ear clipping for a simple counter-clockwise polygon. Returns counter-clockwise index triples. */
    fun triangulate(poly: List<P2>): IntArray {
        val out = ArrayList<Int>()
        val v = poly.indices.toMutableList()
        var guard = 0
        while (v.size > 3 && guard++ < 100_000) {
            var clipped = false
            for (k in v.indices) {
                val i0 = v[(k + v.size - 1) % v.size]; val i1 = v[k]; val i2 = v[(k + 1) % v.size]
                val a = poly[i0]; val bq = poly[i1]; val cq = poly[i2]
                if (cross(a, bq, cq) <= 1e-9f) continue
                if (v.any { it != i0 && it != i1 && it != i2 && inside(poly[it], a, bq, cq) }) continue
                out += listOf(i0, i1, i2)
                v.removeAt(k)
                clipped = true
                break
            }
            if (!clipped) { // numerically stuck: drop the flattest vertex
                val k = v.indices.minBy { k -> abs(cross(poly[v[(k + v.size - 1) % v.size]], poly[v[k]], poly[v[(k + 1) % v.size]])) }
                v.removeAt(k)
            }
        }
        if (v.size == 3) out += v
        return out.toIntArray()
    }

    private fun cross(a: P2, b: P2, c: P2) = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
    private fun inside(p: P2, a: P2, b: P2, c: P2): Boolean =
        cross(a, b, p) >= 0 && cross(b, c, p) >= 0 && cross(c, a, p) >= 0
    internal fun area(poly: List<P2>): Float =
        poly.indices.sumOf { i -> val a = poly[i]; val b = poly[(i + 1) % poly.size]; (a.x * b.y - b.x * a.y).toDouble() }.toFloat() / 2
    private fun dist(a: P2, b: P2) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))

    /** Points of a closed Catmull-Rom outline through [points] (three.js `Shape.splineThru` back to the start). */
    fun closedSpline(points: List<P2>, perPoint: Int = 8): List<P2> = spline(points, perPoint * points.size) + points.first()

    /** A rounded rectangle with quadratic corners, as the prototype's `rrect`. */
    fun roundedRect(x: Float, y: Float, w: Float, h: Float, r: Float, corner: Int = 16): List<P2> {
        fun quad(p0: P2, c: P2, p1: P2) = (1..corner).map { i ->
            val t = i.toFloat() / corner
            val u = 1 - t
            P2(u * u * p0.x + 2 * u * t * c.x + t * t * p1.x, u * u * p0.y + 2 * u * t * c.y + t * t * p1.y)
        }
        return buildList {
            add(P2(x + r, y)); add(P2(x + w - r, y))
            addAll(quad(P2(x + w - r, y), P2(x + w, y), P2(x + w, y + r)))
            add(P2(x + w, y + h - r))
            addAll(quad(P2(x + w, y + h - r), P2(x + w, y + h), P2(x + w - r, y + h)))
            add(P2(x + r, y + h))
            addAll(quad(P2(x + r, y + h), P2(x, y + h), P2(x, y + h - r)))
            add(P2(x, y + r))
            addAll(quad(P2(x, y + r), P2(x, y), P2(x + r, y)).dropLast(1))
        }
    }

    internal fun clampUnit(v: Float) = min(1f, max(0f, v))
}
