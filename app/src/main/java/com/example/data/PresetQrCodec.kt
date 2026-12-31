package com.example.data

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.model.ColorWheelState
import com.example.model.CurveControlPoints
import com.example.model.HslChannel
import com.example.model.PresetItem
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.abs

/**
 * Compact, lossless OPTIK1 QR preset encoder/decoder using Zlib deflate + URL-safe Base64
 * and ZXing QRCodeWriter / MultiFormatReader. Only non-default parameters, wheels, curves,
 * and HSL adjustments are serialized so exported QR codes stay crisp and fast to scan.
 */
object PresetQrCodec {
    const val PREFIX = "OPTIK1:"

    fun encodeCompactString(preset: PresetItem): String {
        val root = JSONObject()
        root.put("n", preset.name.take(40))
        root.put("c", preset.category.take(24))
        root.put("a", preset.accentHex)

        val pDiff = JSONObject()
        val defaults = AdjustmentRegistry.defaultValues()
        preset.settings.params.forEach { (k, v) ->
            val d = defaults[k] ?: return@forEach
            if (abs(v - d) > 0.0005f) {
                pDiff.put(k, String.format(Locale.US, "%.3f", v).toDouble())
            }
        }
        if (pDiff.length() > 0) root.put("p", pDiff)

        fun putWheel(key: String, w: ColorWheelState) {
            if (!w.isNeutral) {
                root.put(key, JSONArray(listOf(round3(w.x), round3(w.y), round3(w.luminance))))
            }
        }
        putWheel("sw", preset.settings.shadowWheel)
        putWheel("mw", preset.settings.midtoneWheel)
        putWheel("hw", preset.settings.highlightWheel)

        val defCurve = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        val curvesObj = JSONObject()
        if (!approxEq(preset.settings.curves.master, defCurve)) curvesObj.put("m", JSONArray(preset.settings.curves.master.map(::round3)))
        if (!approxEq(preset.settings.curves.red, defCurve)) curvesObj.put("r", JSONArray(preset.settings.curves.red.map(::round3)))
        if (!approxEq(preset.settings.curves.green, defCurve)) curvesObj.put("g", JSONArray(preset.settings.curves.green.map(::round3)))
        if (!approxEq(preset.settings.curves.blue, defCurve)) curvesObj.put("b", JSONArray(preset.settings.curves.blue.map(::round3)))
        if (curvesObj.length() > 0) root.put("cv", curvesObj)

        val hslObj = JSONObject()
        preset.settings.hslChannels.forEachIndexed { idx, ch ->
            if (abs(ch.hue) > 0.01f || abs(ch.saturation) > 0.005f || abs(ch.luminance) > 0.005f) {
                hslObj.put(idx.toString(), JSONArray(listOf(round3(ch.hue), round3(ch.saturation), round3(ch.luminance))))
            }
        }
        if (hslObj.length() > 0) root.put("hs", hslObj)

        val rawBytes = root.toString().toByteArray(Charsets.UTF_8)
        val compressed = deflate(rawBytes)
        val b64 = Base64.encodeToString(compressed, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "$PREFIX$b64"
    }

    fun decodeCompactString(raw: String): Result<PresetItem> = runCatching {
        val trimmed = raw.trim()
        require(trimmed.startsWith(PREFIX)) { "Invalid Optik QR preset header (expected $PREFIX)" }
        val payload = trimmed.removePrefix(PREFIX)
        val compressed = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val jsonStr = String(inflate(compressed), Charsets.UTF_8)
        val root = JSONObject(jsonStr)

        val name = root.optString("n", "QR Preset").take(40)
        val category = root.optString("c", "Imported").take(24)
        val accent = root.optLong("a", 0xFF22D3EE)

        val params = AdjustmentRegistry.defaultValues().toMutableMap()
        val pObj = root.optJSONObject("p")
        if (pObj != null) {
            val it = pObj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val def = AdjustmentRegistry.byKey(k)
                val v = pObj.optDouble(k, def?.default?.toDouble() ?: 0.0).toFloat()
                if (def != null) params[k] = v.coerceIn(def.min, def.max)
            }
        }

        fun readWheel(key: String): ColorWheelState {
            val arr = root.optJSONArray(key) ?: return ColorWheelState()
            if (arr.length() < 3) return ColorWheelState()
            return ColorWheelState(
                x = arr.optDouble(0, 0.0).toFloat().coerceIn(-1f, 1f),
                y = arr.optDouble(1, 0.0).toFloat().coerceIn(-1f, 1f),
                luminance = arr.optDouble(2, 0.0).toFloat().coerceIn(-1f, 1f)
            )
        }

        val defCurve = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        val cv = root.optJSONObject("cv")
        fun readCurve(k: String): List<Float> {
            val arr = cv?.optJSONArray(k) ?: return defCurve
            if (arr.length() < 5) return defCurve
            return (0 until 5).map { arr.optDouble(it, it / 4.0).toFloat().coerceIn(0f, 1f) }
        }

        val hslList = MutableList(8) { HslChannel() }
        val hs = root.optJSONObject("hs")
        if (hs != null) {
            val it = hs.keys()
            while (it.hasNext()) {
                val k = it.next()
                val idx = k.toIntOrNull() ?: continue
                if (idx !in 0..7) continue
                val arr = hs.optJSONArray(k) ?: continue
                if (arr.length() < 3) continue
                hslList[idx] = HslChannel(
                    hue = arr.optDouble(0, 0.0).toFloat().coerceIn(-30f, 30f),
                    saturation = arr.optDouble(1, 0.0).toFloat().coerceIn(-1f, 1f),
                    luminance = arr.optDouble(2, 0.0).toFloat().coerceIn(-1f, 1f)
                )
            }
        }

        val settings = CameraSettings(
            params = params,
            shadowWheel = readWheel("sw"),
            midtoneWheel = readWheel("mw"),
            highlightWheel = readWheel("hw"),
            curves = CurveControlPoints(
                master = readCurve("m"),
                red = readCurve("r"),
                green = readCurve("g"),
                blue = readCurve("b")
            ),
            hslChannels = hslList,
            activePresetId = "qr_imported"
        )
        PresetItem(
            id = "qr_imported",
            name = name,
            category = category,
            description = "Imported via QR preset code",
            isBuiltIn = false,
            accentHex = accent,
            settings = settings
        )
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val offset = y * w
            for (x in 0 until w) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): Result<String> = runCatching {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val source = RGBLuminanceSource(w, h, pixels)
        val binary = BinaryBitmap(HybridBinarizer(source))
        val hints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        MultiFormatReader().decode(binary, hints).text
    }

    private fun round3(v: Float): Double = String.format(Locale.US, "%.3f", v).toDouble()

    private fun approxEq(a: List<Float>, b: List<Float>): Boolean =
        a.size == b.size && a.zip(b).all { (x, y) -> abs(x - y) <= 0.002f }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream(input.size)
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun inflate(input: ByteArray): ByteArray {
        val inflater = Inflater()
        inflater.setInput(input)
        val out = ByteArrayOutputStream(input.size * 2)
        val buf = ByteArray(1024)
        var total = 0
        val maxBytes = 64 * 1024
        while (!inflater.finished() && total < maxBytes) {
            val count = inflater.inflate(buf)
            if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
            out.write(buf, 0, count)
            total += count
        }
        inflater.end()
        return out.toByteArray()
    }
}
