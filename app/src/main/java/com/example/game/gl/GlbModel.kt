package com.example.game.gl

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Loader GLB (glTF 2.0 binário) contido, sem dependência nova.
 *
 * Suporta exatamente o formato do modelo do P1 empacotado em
 * `assets/models/jogador_p1.glb`: uma malha estática com POSITION/NORMAL/
 * TEXCOORD_0 em float, índices uint32 (ou uint16) e uma textura base
 * embutida (JPEG/PNG). Qualquer desvio ou erro de leitura retorna null e o
 * jogo volta ao jogador procedural — nunca crasha por causa do modelo.
 */
class GlbMesh private constructor(
    private val vaoId: Int,
    private val vboId: Int,
    private val iboId: Int,
    private val textureId: Int,
    val indexCount: Int
) {
    fun draw() {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glBindVertexArray(vaoId)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    fun release() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
        GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
        GLES30.glDeleteBuffers(1, intArrayOf(iboId), 0)
        if (textureId != 0) GLES30.glDeleteTextures(1, intArrayOf(textureId), 0)
    }

    companion object {
        private const val TAG = "GlbModel"

        /** Deve ser chamado na thread GL (cria VAO/VBO/textura). */
        fun load(assets: AssetManager, path: String): GlbMesh? {
            return try {
                val bytes = assets.open(path).use { it.readBytes() }
                parseAndUpload(bytes)
            } catch (t: Throwable) {
                Log.e(TAG, "Falha ao carregar $path; usando jogador procedural", t)
                null
            }
        }

        private fun parseAndUpload(bytes: ByteArray): GlbMesh {
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(bytes.size >= 20) { "GLB curto demais" }
            require(buf.getInt(0) == 0x46546C67) { "magic GLB inválido" }
            require(buf.getInt(4) == 2) { "versão GLB não suportada" }

            var json: JSONObject? = null
            var binStart = -1
            var binLength = 0
            var offset = 12
            while (offset + 8 <= bytes.size) {
                val chunkLength = buf.getInt(offset)
                val chunkType = buf.getInt(offset + 4)
                val dataStart = offset + 8
                require(chunkLength >= 0 && dataStart + chunkLength <= bytes.size) { "chunk truncado" }
                when (chunkType) {
                    0x4E4F534A -> json = JSONObject(String(bytes, dataStart, chunkLength, Charsets.UTF_8))
                    0x004E4942 -> {
                        binStart = dataStart
                        binLength = chunkLength
                    }
                }
                offset = dataStart + chunkLength
            }
            val gltf = json ?: error("GLB sem chunk JSON")
            require(binStart >= 0) { "GLB sem chunk BIN" }

            val primitive = gltf.getJSONArray("meshes")
                .getJSONObject(0)
                .getJSONArray("primitives")
                .getJSONObject(0)
            val attributes = primitive.getJSONObject("attributes")

            val positions = readFloatAccessor(gltf, buf, binStart, binLength, attributes.getInt("POSITION"), 3)
            val normals = readFloatAccessor(gltf, buf, binStart, binLength, attributes.getInt("NORMAL"), 3)
            val uvs = readFloatAccessor(gltf, buf, binStart, binLength, attributes.getInt("TEXCOORD_0"), 2)
            val indices = readIndices(gltf, buf, binStart, binLength, primitive.getInt("indices"))
            val vertexCount = positions.size / 3
            require(normals.size == vertexCount * 3 && uvs.size == vertexCount * 2) { "atributos inconsistentes" }
            require(indices.all { it in 0 until vertexCount }) { "índice fora do intervalo" }

            // Interleaved: pos3 + normal3 + uv2 (mesmo layout do GlMesh).
            val interleaved = FloatArray(vertexCount * 8)
            for (i in 0 until vertexCount) {
                val dst = i * 8
                interleaved[dst] = positions[i * 3]
                interleaved[dst + 1] = positions[i * 3 + 1]
                interleaved[dst + 2] = positions[i * 3 + 2]
                interleaved[dst + 3] = normals[i * 3]
                interleaved[dst + 4] = normals[i * 3 + 1]
                interleaved[dst + 5] = normals[i * 3 + 2]
                interleaved[dst + 6] = uvs[i * 2]
                interleaved[dst + 7] = uvs[i * 2 + 1]
            }

            val textureId = uploadBaseColorTexture(gltf, bytes, binStart, binLength)
            require(textureId != 0) { "textura base não carregou" }

            val vaos = IntArray(1); val vbos = IntArray(1); val ibos = IntArray(1)
            GLES30.glGenVertexArrays(1, vaos, 0)
            GLES30.glGenBuffers(1, vbos, 0)
            GLES30.glGenBuffers(1, ibos, 0)

            val vertexBuffer = ByteBuffer.allocateDirect(interleaved.size * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer().put(interleaved)
            vertexBuffer.position(0)
            val indexBuffer = ByteBuffer.allocateDirect(indices.size * 4)
                .order(ByteOrder.nativeOrder()).asIntBuffer().put(indices)
            indexBuffer.position(0)

            GLES30.glBindVertexArray(vaos[0])
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, interleaved.size * 4, vertexBuffer, GLES30.GL_STATIC_DRAW)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ibos[0])
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, indexBuffer, GLES30.GL_STATIC_DRAW)
            val stride = 8 * 4
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
            GLES30.glBindVertexArray(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)

            Log.i(TAG, "Modelo GLB carregado: $vertexCount vértices, ${indices.size / 3} triângulos")
            return GlbMesh(vaos[0], vbos[0], ibos[0], textureId, indices.size)
        }

        private fun accessorSlice(
            gltf: JSONObject, binStart: Int, binLength: Int, accessorIndex: Int
        ): Triple<Int, Int, Int> {
            val accessor = gltf.getJSONArray("accessors").getJSONObject(accessorIndex)
            val view = gltf.getJSONArray("bufferViews").getJSONObject(accessor.getInt("bufferView"))
            val start = binStart + view.optInt("byteOffset", 0) + accessor.optInt("byteOffset", 0)
            val count = accessor.getInt("count")
            require(start >= binStart && start <= binStart + binLength) { "accessor fora do BIN" }
            return Triple(start, count, accessor.getInt("componentType"))
        }

        private fun readFloatAccessor(
            gltf: JSONObject, buf: ByteBuffer, binStart: Int, binLength: Int,
            accessorIndex: Int, components: Int
        ): FloatArray {
            val (start, count, componentType) = accessorSlice(gltf, binStart, binLength, accessorIndex)
            require(componentType == 5126) { "atributo não-float não suportado" }
            require(start + count * components * 4 <= binStart + binLength) { "atributo truncado" }
            val out = FloatArray(count * components)
            val slice = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            slice.position(start)
            slice.asFloatBuffer().get(out)
            return out
        }

        private fun readIndices(
            gltf: JSONObject, buf: ByteBuffer, binStart: Int, binLength: Int, accessorIndex: Int
        ): IntArray {
            val (start, count, componentType) = accessorSlice(gltf, binStart, binLength, accessorIndex)
            val out = IntArray(count)
            when (componentType) {
                5125 -> { // uint32
                    require(start + count * 4 <= binStart + binLength) { "índices truncados" }
                    val slice = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                    slice.position(start)
                    slice.asIntBuffer().get(out)
                }
                5123 -> { // uint16
                    require(start + count * 2 <= binStart + binLength) { "índices truncados" }
                    val slice = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                    slice.position(start)
                    val shorts = slice.asShortBuffer()
                    for (i in 0 until count) out[i] = shorts.get(i).toInt() and 0xFFFF
                }
                else -> error("tipo de índice não suportado: $componentType")
            }
            return out
        }

        private fun uploadBaseColorTexture(
            gltf: JSONObject, bytes: ByteArray, binStart: Int, binLength: Int
        ): Int {
            val material = gltf.getJSONArray("materials").getJSONObject(0)
            val texIndex = material.getJSONObject("pbrMetallicRoughness")
                .getJSONObject("baseColorTexture").getInt("index")
            val imageIndex = gltf.getJSONArray("textures").getJSONObject(texIndex).getInt("source")
            val image = gltf.getJSONArray("images").getJSONObject(imageIndex)
            val view = gltf.getJSONArray("bufferViews").getJSONObject(image.getInt("bufferView"))
            val start = binStart + view.optInt("byteOffset", 0)
            val length = view.getInt("byteLength")
            require(start + length <= binStart + binLength) { "imagem truncada" }
            val bitmap = BitmapFactory.decodeByteArray(bytes, start, length)
                ?: error("BitmapFactory não decodificou a textura")
            val textures = IntArray(1)
            GLES30.glGenTextures(1, textures, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
            bitmap.recycle()
            return textures[0]
        }
    }
}
