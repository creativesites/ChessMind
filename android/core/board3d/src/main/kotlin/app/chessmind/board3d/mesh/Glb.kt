package app.chessmind.board3d.mesh

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

/**
 * Writes binary glTF 2.0: one node per part, each with its own material. The same bytes are loaded by Filament's
 * gltfio on the device and by any glTF viewer, which is how the set is checked off-device.
 */
object Glb {
    class Part(val name: String, val mesh: Mesh, val material: SetMaterial)

    fun write(parts: List<Part>): ByteArray {
        val bin = ByteArrayOutputStream()
        val accessors = mutableListOf<String>()
        val views = mutableListOf<String>()
        fun view(bytes: ByteArray, target: Int): Int {
            while (bin.size() % 4 != 0) bin.write(0)
            views += """{"buffer":0,"byteOffset":${bin.size()},"byteLength":${bytes.size},"target":$target}"""
            bin.write(bytes)
            return views.size - 1
        }
        val materials = parts.map { it.material }.distinct()
        val meshes = parts.map { part ->
            val m = part.mesh
            val pos = view(floats(m.positions), 34962)
            val min = (0..2).joinToString(",") { num(m.min(it)) }
            val max = (0..2).joinToString(",") { num(m.max(it)) }
            accessors += """{"bufferView":$pos,"componentType":5126,"count":${m.vertexCount},"type":"VEC3","min":[$min],"max":[$max]}"""
            val posAcc = accessors.size - 1
            accessors += """{"bufferView":${view(floats(m.normals), 34962)},"componentType":5126,"count":${m.vertexCount},"type":"VEC3"}"""
            val nrmAcc = accessors.size - 1
            val wide = m.vertexCount > 65535
            accessors += """{"bufferView":${view(indices(m.indices, wide), 34963)},"componentType":${if (wide) 5125 else 5123},"count":${m.indices.size},"type":"SCALAR"}"""
            val idxAcc = accessors.size - 1
            """{"name":"${part.name}","primitives":[{"attributes":{"POSITION":$posAcc,"NORMAL":$nrmAcc},"indices":$idxAcc,"material":${materials.indexOf(part.material)}}]}"""
        }
        while (bin.size() % 4 != 0) bin.write(0)
        val usesClearcoat = materials.any { it.clearcoat > 0f }
        val json = buildString {
            append("""{"asset":{"version":"2.0","generator":"ChessMind"},""")
            val ext = listOfNotNull("KHR_materials_clearcoat".takeIf { usesClearcoat }, "KHR_materials_unlit".takeIf { materials.any { it.unlitAlpha != null } })
            if (ext.isNotEmpty()) append(""""extensionsUsed":[${ext.joinToString(",") { "\"$it\"" }}],""")
            append(""""scene":0,"scenes":[{"nodes":[${parts.indices.joinToString(",")}]}],""")
            append(""""nodes":[${parts.mapIndexed { i, p -> """{"name":"${p.name}","mesh":$i}""" }.joinToString(",")}],""")
            append(""""meshes":[${meshes.joinToString(",")}],""")
            append(""""materials":[${materials.joinToString(",") { material(it) }}],""")
            append(""""accessors":[${accessors.joinToString(",")}],""")
            append(""""bufferViews":[${views.joinToString(",")}],""")
            append(""""buffers":[{"byteLength":${bin.size()}}]}""")
        }
        return pack(json.toByteArray(Charsets.UTF_8), bin.toByteArray())
    }

    private fun material(m: SetMaterial): String {
        val c = linear(m.color)
        m.unlitAlpha?.let { a ->
            return """{"name":"${m.name}","alphaMode":"BLEND","doubleSided":true,"extensions":{"KHR_materials_unlit":{}},""" +
                """"pbrMetallicRoughness":{"baseColorFactor":[${num(c[0])},${num(c[1])},${num(c[2])},${num(a)}],"metallicFactor":0,"roughnessFactor":1}}"""
        }
        val clearcoat = if (m.clearcoat > 0f) {
            ""","extensions":{"KHR_materials_clearcoat":{"clearcoatFactor":${num(m.clearcoat)},"clearcoatRoughnessFactor":${num(m.clearcoatRoughness)}}}"""
        } else {
            ""
        }
        return """{"name":"${m.name}","pbrMetallicRoughness":{"baseColorFactor":[${num(c[0])},${num(c[1])},${num(c[2])},1],""" +
            """"metallicFactor":${num(m.metallic)},"roughnessFactor":${num(m.roughness)}}$clearcoat}"""
    }

    /** sRGB hex to linear RGB, as three.js does with colour management on. */
    fun linear(rgb: Int): FloatArray = intArrayOf((rgb shr 16) and 255, (rgb shr 8) and 255, rgb and 255).let { a ->
        FloatArray(3) { i ->
            val c = a[i] / 255f
            if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        }
    }

    private fun num(f: Float): String = if (f == f.toInt().toFloat()) f.toInt().toString() else "%.6f".format(java.util.Locale.ROOT, f)

    private fun floats(a: FloatArray): ByteArray =
        ByteBuffer.allocate(a.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { asFloatBuffer().put(a) }.array()

    private fun indices(a: IntArray, wide: Boolean): ByteArray = if (wide) {
        ByteBuffer.allocate(a.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { asIntBuffer().put(a) }.array()
    } else {
        ByteBuffer.allocate(a.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply { a.forEach { putShort(it.toShort()) } }.array()
    }

    private fun pack(json: ByteArray, bin: ByteArray): ByteArray {
        val jsonPad = (4 - json.size % 4) % 4
        val binPad = (4 - bin.size % 4) % 4
        val total = 12 + 8 + json.size + jsonPad + 8 + bin.size + binPad
        val out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0x46546C67).putInt(2).putInt(total)
        out.putInt(json.size + jsonPad).putInt(0x4E4F534A).put(json)
        repeat(jsonPad) { out.put(' '.code.toByte()) }
        out.putInt(bin.size + binPad).putInt(0x004E4942).put(bin)
        repeat(binPad) { out.put(0) }
        return out.array()
    }
}
