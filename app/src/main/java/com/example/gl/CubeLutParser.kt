package com.example.gl

import com.example.model.LutProfile
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader

/**
 * Parses standard Adobe .cube 3D LUT files for real-time OpenGL ES 3.2 and still image grading.
 */
object CubeLutParser {
    fun parse(input: InputStream, fallbackName: String = "Custom LUT"): Result<LutProfile> {
        return runCatching {
            val reader = BufferedReader(InputStreamReader(input))
            var title = fallbackName
            var size = 0
            val domainMin = floatArrayOf(0f, 0f, 0f)
            val domainMax = floatArrayOf(1f, 1f, 1f)
            val entries = ArrayList<Float>(33 * 33 * 33 * 3)

            reader.useLines { lines ->
                for (rawLine in lines) {
                    val line = rawLine.trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    when {
                        line.startsWith("TITLE") -> {
                            title = line.removePrefix("TITLE").trim().trim('"').ifBlank { fallbackName }
                        }
                        line.startsWith("LUT_3D_SIZE") -> {
                            size = line.split(Regex("\\s+")).getOrNull(1)?.toIntOrNull()
                                ?: error("Invalid LUT_3D_SIZE")
                            if (size !in 2..65) error("Unsupported LUT size: $size")
                        }
                        line.startsWith("DOMAIN_MIN") -> {
                            val parts = line.split(Regex("\\s+"))
                            if (parts.size >= 4) {
                                domainMin[0] = parts[1].toFloat()
                                domainMin[1] = parts[2].toFloat()
                                domainMin[2] = parts[3].toFloat()
                            }
                        }
                        line.startsWith("DOMAIN_MAX") -> {
                            val parts = line.split(Regex("\\s+"))
                            if (parts.size >= 4) {
                                domainMax[0] = parts[1].toFloat()
                                domainMax[1] = parts[2].toFloat()
                                domainMax[2] = parts[3].toFloat()
                            }
                        }
                        line.startsWith("LUT_1D_SIZE") -> {
                            error("1D LUTs are not supported yet — please import a 3D .cube LUT.")
                        }
                        else -> {
                            val parts = line.split(Regex("\\s+"))
                            if (parts.size >= 3) {
                                val r = parts[0].toFloatOrNull()
                                val g = parts[1].toFloatOrNull()
                                val b = parts[2].toFloatOrNull()
                                if (r != null && g != null && b != null) {
                                    entries.add(r.coerceIn(0f, 1f))
                                    entries.add(g.coerceIn(0f, 1f))
                                    entries.add(b.coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
            }

            if (size == 0) error("Missing LUT_3D_SIZE header")
            val expected = size * size * size * 3
            if (entries.size < expected) error("LUT incomplete: expected ${expected / 3} RGB triplets, got ${entries.size / 3}")

            LutProfile(
                name = title,
                size = size,
                data = entries.subList(0, expected).toFloatArray(),
                domainMin = domainMin,
                domainMax = domainMax
            )
        }
    }

    /**
     * Generates a clean built-in 17×17×17 3D LUT for offline demonstration of LUT mixing.
     */
    fun createBuiltInLut(name: String, style: String): LutProfile {
        val size = 17
        val data = FloatArray(size * size * size * 3)
        var idx = 0
        for (bi in 0 until size) {
            val b0 = bi.toFloat() / (size - 1)
            for (gi in 0 until size) {
                val g0 = gi.toFloat() / (size - 1)
                for (ri in 0 until size) {
                    val r0 = ri.toFloat() / (size - 1)
                    val luma = 0.2126f * r0 + 0.7152f * g0 + 0.0722f * b0
                    var r = r0
                    var g = g0
                    var b = b0
                    when (style) {
                        "teal_orange" -> {
                            val sh = (1f - luma).coerceIn(0f, 1f)
                            val hi = luma.coerceIn(0f, 1f)
                            r += hi * 0.09f - sh * 0.07f
                            g += hi * 0.02f + sh * 0.02f
                            b += sh * 0.09f - hi * 0.08f
                        }
                        "kodak_2383" -> {
                            r = smoothSCurve(r0, 1.16f) * 1.03f
                            g = smoothSCurve(g0, 1.12f)
                            b = smoothSCurve(b0, 1.08f) * 0.94f + 0.02f
                        }
                        "fuji_eterna" -> {
                            r = luma + (r0 - luma) * 0.82f + 0.01f
                            g = luma + (g0 - luma) * 0.90f + 0.025f
                            b = luma + (b0 - luma) * 0.88f + 0.03f
                            r = 0.03f + r * 0.92f
                            g = 0.03f + g * 0.92f
                            b = 0.04f + b * 0.91f
                        }
                        "noir_silver" -> {
                            val m = smoothSCurve(luma, 1.35f)
                            r = m * 0.98f
                            g = m * 0.99f
                            b = (m * 1.03f).coerceAtMost(1f)
                        }
                    }
                    data[idx++] = r.coerceIn(0f, 1f)
                    data[idx++] = g.coerceIn(0f, 1f)
                    data[idx++] = b.coerceIn(0f, 1f)
                }
            }
        }
        return LutProfile(name = name, size = size, data = data)
    }

    private fun smoothSCurve(x: Float, k: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return (0.5f + (c - 0.5f) * k + (c * c * (3f - 2f * c) - c) * 0.28f).coerceIn(0f, 1f)
    }
}
