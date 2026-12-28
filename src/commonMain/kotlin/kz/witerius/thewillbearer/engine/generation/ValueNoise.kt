package kz.witerius.thewillbearer.engine.generation

import kotlin.math.floor
import kotlin.random.Random

class ValueNoise(
    private val worldSeed: Long
) {
    private fun getSeed(x: Int, y: Int): Long {
        return worldSeed xor
                (x.toLong() * 73856093L) xor
                (y.toLong() * 19349663L)
    }

    private fun randomValue(x: Int, y: Int): Double {
        return Random(getSeed(x, y)).nextDouble()
    }

    private fun lerp(
        a: Double,
        b: Double,
        t: Double
    ): Double {
        return a + (b - a) * t
    }

    private fun smoothstep(t: Double): Double {
        return t * t * (3.0 - 2.0 * t)
    }

    fun noise(x: Double, y: Double): Double {
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()

        val x1 = x0 + 1
        val y1 = y0 + 1

        val tx = smoothstep(x - x0)
        val ty = smoothstep(y - y0)

        val topLeft = randomValue(x0, y0)
        val topRight = randomValue(x1, y0)
        val bottomLeft = randomValue(x0, y1)
        val bottomRight = randomValue(x1, y1)

        val top = lerp(topLeft, topRight, tx)
        val bottom = lerp(bottomLeft, bottomRight, tx)

        return lerp(top, bottom, ty)
    }
}