package com.witerius.kit.engine.rendering

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.skiaCanvas
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.VertexMode

// Mipmaps are not an option: the software renderer does not pick their level for a mesh.
private val smoothSampling = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)

// Two triangles per quad. Grows to the largest batch drawn so far. Render thread only.
private var quadIndices = ShortArray(0)

private fun ShortArray.exactly(length: Int) = if (size == length) this else copyOf(length)
private fun FloatArray.exactly(length: Int) = if (size == length) this else copyOf(length)

private fun indicesFor(count: Int): ShortArray {
    if (quadIndices.size < count * 6) {
        quadIndices = ShortArray(count * 6) { i ->
            val corner = when (i % 6) {
                0, 3 -> 0
                1 -> 1
                2, 4 -> 2
                else -> 3
            }
            (i / 6 * 4 + corner).toShort()
        }
    }
    return quadIndices.exactly(count * 6)
}

// The texture number is in the x coordinate, see TEXTURE_STRIDE.
private val multiTexture by lazy {
    RuntimeEffect.makeForShader(
        buildString {
            for (i in 0 until MAX_TEXTURES) appendLine("uniform shader t$i;")
            appendLine("half4 main(float2 p) {")
            appendLine("float n = floor(p.x / $TEXTURE_STRIDE.0);")
            appendLine("p.x -= n * $TEXTURE_STRIDE.0;")
            for (i in 0 until MAX_TEXTURES - 1) appendLine("if (n < $i.5) return t$i.eval(p);")
            appendLine("return t${MAX_TEXTURES - 1}.eval(p);")
            appendLine("}")
        }
    )
}

private fun shaderOf(images: List<ImageBitmap>, sampling: SamplingMode): Shader {
    val shaders = images.map { it.asSkiaBitmap().makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, sampling) }
    if (shaders.size == 1) return shaders[0]
    // Unused inputs repeat the first texture: one GPU program then serves any number of textures.
    val children = Array<Shader?>(MAX_TEXTURES) { shaders.getOrElse(it) { shaders[0] } }
    return multiTexture.makeShader(null, children, null).also { shaders.forEach(Shader::close) }
}

internal actual fun DrawScope.drawSpriteMesh(
    images: List<ImageBitmap>, xy: FloatArray, uv: FloatArray, count: Int, smooth: Boolean
) {
    val sampling = if (smooth) smoothSampling else SamplingMode.DEFAULT
    shaderOf(images, sampling).use { shader ->
        Paint().use { paint ->
            paint.shader = shader
            paint.isAntiAlias = false
            drawContext.canvas.skiaCanvas.drawVertices(
                vertexMode = VertexMode.TRIANGLES,
                positions = xy.exactly(count * 8),
                texCoords = uv.exactly(count * 8),
                indices = indicesFor(count),
                blendMode = BlendMode.SRC_OVER,
                paint = paint
            )
        }
    }
}
