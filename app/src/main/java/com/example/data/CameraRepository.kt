package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.example.core.SecureKeyStore
import com.example.model.AdjustmentRegistry
import com.example.model.AiApiProtocol
import com.example.model.AiEngineType
import com.example.model.AiProviderCatalog
import com.example.model.AiProviderConfig
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.ColorWheelState
import com.example.model.CurveControlPoints
import com.example.model.HslChannel
import com.example.model.PresetItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class CameraRepository(private val context: Context) {
    private val dao = OptikDatabase.getInstance(context).presetDao()
    val keyStore = SecureKeyStore(context)

    val customPresetsFlow: Flow<List<PresetItem>> = dao.observeCustomPresets().map { entities ->
        entities.mapNotNull { entity ->
            runCatching {
                PresetItem(
                    id = entity.id,
                    name = entity.name,
                    category = entity.category,
                    description = entity.description,
                    isBuiltIn = false,
                    isFavorite = entity.isFavorite,
                    accentHex = entity.accentHex,
                    settings = decodeSettingsJson(entity.settingsJson, entity.id)
                )
            }.getOrNull()
        }
    }

    suspend fun saveCustomPreset(
        name: String,
        category: String,
        description: String,
        settings: CameraSettings,
        accentHex: Long = 0xFF22D3EE,
        existingId: String? = null
    ): PresetItem = withContext(Dispatchers.IO) {
        val id = existingId ?: "custom_${UUID.randomUUID().toString().take(8)}"
        val entity = PresetEntity(
            id = id,
            name = name.trim().ifBlank { "Custom Look" },
            category = category.ifBlank { "Custom" },
            description = description.ifBlank { "User-saved Optik Studio preset" },
            isFavorite = false,
            accentHex = accentHex,
            settingsJson = encodeSettingsJson(settings)
        )
        dao.upsert(entity)
        PresetItem(
            id = entity.id,
            name = entity.name,
            category = entity.category,
            description = entity.description,
            isBuiltIn = false,
            accentHex = accentHex,
            settings = settings.copy(activePresetId = id)
        )
    }

    suspend fun renameCustomPreset(id: String, newName: String) = withContext(Dispatchers.IO) {
        dao.rename(id, newName.trim().ifBlank { "Untitled Preset" })
    }

    suspend fun duplicatePreset(source: PresetItem): PresetItem {
        return saveCustomPreset(
            name = "${source.name} Copy",
            category = "Custom",
            description = source.description,
            settings = source.settings,
            accentHex = source.accentHex
        )
    }

    suspend fun deleteCustomPreset(id: String) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun toggleFavoriteCustom(id: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setFavorite(id, favorite)
    }

    fun exportPresetJson(preset: PresetItem): String {
        val root = JSONObject()
        root.put("format", "optik_studio_preset_v1")
        root.put("name", preset.name)
        root.put("category", preset.category)
        root.put("description", preset.description)
        root.put("accentHex", preset.accentHex)
        root.put("settings", JSONObject(encodeSettingsJson(preset.settings)))
        return root.toString(2)
    }

    suspend fun importPresetJson(rawJson: String): Result<PresetItem> = runCatching {
        val trimmed = rawJson.trim()
        if (trimmed.startsWith(PresetQrCodec.PREFIX)) {
            val decoded = PresetQrCodec.decodeCompactString(trimmed).getOrThrow()
            return@runCatching saveCustomPreset(
                decoded.name,
                decoded.category,
                decoded.description,
                decoded.settings,
                decoded.accentHex
            )
        }
        val root = JSONObject(trimmed)
        val name = root.optString("name", "Imported Preset").take(40)
        val category = root.optString("category", "Imported")
        val description = root.optString("description", "Imported JSON camera preset")
        val accent = root.optLong("accentHex", 0xFF22D3EE)
        val settingsObj = root.optJSONObject("settings") ?: error("Missing settings block in preset JSON")
        val settings = decodeSettingsJson(settingsObj.toString(), "imported")
        saveCustomPreset(name, category, description, settings, accent)
    }

    fun loadAiConfig(): AiProviderConfig {
        val engineName = keyStore.readString("ai_engine", AiEngineType.GEMINI_FIREBASE.name)
        val engine = runCatching { AiEngineType.valueOf(engineName) }.getOrDefault(AiEngineType.GEMINI_FIREBASE)
        val baseUrl = keyStore.readString("ai_base_url", "https://openrouter.ai/api/v1")
        val savedProviderId = keyStore.readString("ai_provider_id", "")
        val providerId = savedProviderId.ifBlank { AiProviderCatalog.inferProviderId(baseUrl) }
        val defaultProtocol = AiProviderCatalog.byId(providerId)?.protocol ?: AiApiProtocol.OPENAI_COMPATIBLE
        val protocolName = keyStore.readString("ai_protocol", defaultProtocol.name)
        val protocol = runCatching { AiApiProtocol.valueOf(protocolName) }.getOrDefault(defaultProtocol)
        return AiProviderConfig(
            engineType = engine,
            providerId = providerId,
            protocol = protocol,
            providerName = keyStore.readString("ai_provider_name", "OpenRouter"),
            baseUrl = baseUrl,
            modelName = keyStore.readString("ai_model_name", "google/gemini-2.5-flash"),
            visionCapable = keyStore.readBoolean("ai_vision_capable", true),
            hasApiKey = keyStore.readSecret("ai_custom_api_key").isNotBlank()
        )
    }

    fun saveAiConfig(config: AiProviderConfig, newApiKey: String?) {
        keyStore.saveString("ai_engine", config.engineType.name)
        keyStore.saveString("ai_provider_id", config.providerId.trim())
        keyStore.saveString("ai_protocol", config.protocol.name)
        keyStore.saveString("ai_provider_name", config.providerName.trim())
        keyStore.saveString("ai_base_url", config.baseUrl.trim())
        keyStore.saveString("ai_model_name", config.modelName.trim())
        keyStore.saveBoolean("ai_vision_capable", config.visionCapable)
        if (newApiKey != null) {
            keyStore.saveSecret("ai_custom_api_key", newApiKey.trim())
        }
    }

    fun readDecryptedCustomApiKey(): String = keyStore.readSecret("ai_custom_api_key")

    suspend fun saveBitmapToGallery(
        bitmap: Bitmap,
        quality: Int,
        suffix: String
    ): Uri? = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val nowSec = nowMs / 1000L
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMs))
        val filename = "OPTIK_${ts}_${suffix}.jpg"
        val clampedQuality = quality.coerceIn(75, 100)
        val resolver = context.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.DATE_TAKEN, nowMs)
                put(MediaStore.Images.Media.DATE_ADDED, nowSec)
                put(MediaStore.Images.Media.DATE_MODIFIED, nowSec)
                put(MediaStore.Images.Media.WIDTH, bitmap.width)
                put(MediaStore.Images.Media.HEIGHT, bitmap.height)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/OptikStudio")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return@withContext null
            try {
                val outStream = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("ContentResolver returned null OutputStream")
                outStream.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, clampedQuality, out)) {
                        "Bitmap JPEG compression returned false"
                    }
                    out.flush()
                }
                val publishValues = ContentValues(1).apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)
                uri
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving JPEG to MediaStore", e)
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        } else {
            @Suppress("DEPRECATION")
            val dcimRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
            val galleryDir = File(dcimRoot, "OptikStudio").apply { mkdirs() }
            val imageFile = File(galleryDir, filename)
            return@withContext try {
                FileOutputStream(imageFile).use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, clampedQuality, out)) {
                        "Bitmap JPEG compression returned false"
                    }
                    out.flush()
                }
                @Suppress("DEPRECATION")
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.DATE_TAKEN, nowMs)
                    put(MediaStore.Images.Media.DATE_ADDED, nowSec)
                    put(MediaStore.Images.Media.DATE_MODIFIED, nowSec)
                    put(MediaStore.Images.Media.WIDTH, bitmap.width)
                    put(MediaStore.Images.Media.HEIGHT, bitmap.height)
                    put(MediaStore.Images.Media.SIZE, imageFile.length())
                    put(MediaStore.Images.Media.DATA, imageFile.absolutePath)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: Uri.fromFile(imageFile)
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(imageFile.absolutePath),
                    arrayOf("image/jpeg"),
                    null
                )
                uri
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving legacy JPEG to gallery", e)
                runCatching { if (imageFile.exists()) imageFile.delete() }
                null
            }
        }
    }

    suspend fun saveVideoToGallery(sourceFile: File): Uri? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return@withContext null
        val nowMs = System.currentTimeMillis()
        val nowSec = nowMs / 1000L
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(nowMs))
        val filename = "OPTIK_${ts}.mp4"
        val resolver = context.contentResolver

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.DATE_TAKEN, nowMs)
                put(MediaStore.Video.Media.DATE_ADDED, nowSec)
                put(MediaStore.Video.Media.DATE_MODIFIED, nowSec)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/OptikStudio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return@withContext null
            try {
                val outStream = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("ContentResolver returned null video OutputStream")
                outStream.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                    out.flush()
                }
                val publishValues = ContentValues(1).apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)
                sourceFile.delete()
                uri
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving MP4 to MediaStore", e)
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        } else {
            @Suppress("DEPRECATION")
            val dcimRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
            val galleryDir = File(dcimRoot, "OptikStudio").apply { mkdirs() }
            val videoFile = File(galleryDir, filename)
            return@withContext try {
                sourceFile.inputStream().use { input ->
                    FileOutputStream(videoFile).use { out ->
                        input.copyTo(out)
                        out.flush()
                    }
                }
                sourceFile.delete()
                @Suppress("DEPRECATION")
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.DATE_TAKEN, nowMs)
                    put(MediaStore.Video.Media.DATE_ADDED, nowSec)
                    put(MediaStore.Video.Media.DATE_MODIFIED, nowSec)
                    put(MediaStore.Video.Media.SIZE, videoFile.length())
                    put(MediaStore.Video.Media.DATA, videoFile.absolutePath)
                }
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: Uri.fromFile(videoFile)
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(videoFile.absolutePath),
                    arrayOf("video/mp4"),
                    null
                )
                uri
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving legacy MP4 to gallery", e)
                null
            }
        }
    }

    private fun encodeSettingsJson(settings: CameraSettings): String {
        val obj = JSONObject()
        val pObj = JSONObject()
        settings.params.forEach { (k, v) -> pObj.put(k, v.toDouble()) }
        obj.put("params", pObj)
        obj.put("shadowWheel", wheelJson(settings.shadowWheel))
        obj.put("midtoneWheel", wheelJson(settings.midtoneWheel))
        obj.put("highlightWheel", wheelJson(settings.highlightWheel))
        obj.put("curves", JSONObject().apply {
            put("master", JSONArray(settings.curves.master.map { it.toDouble() }))
            put("red", JSONArray(settings.curves.red.map { it.toDouble() }))
            put("green", JSONArray(settings.curves.green.map { it.toDouble() }))
            put("blue", JSONArray(settings.curves.blue.map { it.toDouble() }))
        })
        val hslArr = JSONArray()
        settings.hslChannels.forEach { ch ->
            hslArr.put(JSONObject().apply {
                put("h", ch.hue.toDouble())
                put("s", ch.saturation.toDouble())
                put("l", ch.luminance.toDouble())
            })
        }
        obj.put("hsl", hslArr)
        obj.put("autoExposure", settings.autoExposure)
        obj.put("autoWhiteBalance", settings.autoWhiteBalance)
        return obj.toString()
    }

    private fun decodeSettingsJson(jsonStr: String, id: String): CameraSettings {
        val obj = JSONObject(jsonStr)
        val params = AdjustmentRegistry.defaultValues().toMutableMap()
        val pObj = obj.optJSONObject("params")
        if (pObj != null) {
            val keys = pObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val def = AdjustmentRegistry.byKey(k)
                val v = pObj.optDouble(k, def?.default?.toDouble() ?: 0.0).toFloat()
                params[k] = if (def != null) v.coerceIn(def.min, def.max) else v
            }
        }
        val curvesObj = obj.optJSONObject("curves")
        val curves = if (curvesObj != null) {
            CurveControlPoints(
                master = readFloatList(curvesObj.optJSONArray("master")),
                red = readFloatList(curvesObj.optJSONArray("red")),
                green = readFloatList(curvesObj.optJSONArray("green")),
                blue = readFloatList(curvesObj.optJSONArray("blue"))
            )
        } else CurveControlPoints()

        val hslArr = obj.optJSONArray("hsl")
        val hsl = if (hslArr != null && hslArr.length() == 8) {
            (0 until 8).map { i ->
                val o = hslArr.optJSONObject(i)
                HslChannel(
                    hue = (o?.optDouble("h", 0.0) ?: 0.0).toFloat(),
                    saturation = (o?.optDouble("s", 0.0) ?: 0.0).toFloat(),
                    luminance = (o?.optDouble("l", 0.0) ?: 0.0).toFloat()
                )
            }
        } else List(8) { HslChannel() }

        return CameraSettings(
            params = params,
            shadowWheel = readWheel(obj.optJSONObject("shadowWheel")),
            midtoneWheel = readWheel(obj.optJSONObject("midtoneWheel")),
            highlightWheel = readWheel(obj.optJSONObject("highlightWheel")),
            curves = curves,
            hslChannels = hsl,
            autoExposure = obj.optBoolean("autoExposure", true),
            autoWhiteBalance = obj.optBoolean("autoWhiteBalance", true),
            activePresetId = id
        )
    }

    private fun wheelJson(w: ColorWheelState) = JSONObject().apply {
        put("x", w.x.toDouble())
        put("y", w.y.toDouble())
        put("l", w.luminance.toDouble())
    }

    private fun readWheel(o: JSONObject?): ColorWheelState =
        if (o == null) ColorWheelState()
        else ColorWheelState(
            x = o.optDouble("x", 0.0).toFloat().coerceIn(-1f, 1f),
            y = o.optDouble("y", 0.0).toFloat().coerceIn(-1f, 1f),
            luminance = o.optDouble("l", 0.0).toFloat().coerceIn(-1f, 1f)
        )

    private fun readFloatList(arr: JSONArray?): List<Float> =
        if (arr == null || arr.length() < 5) listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        else (0 until 5).map { arr.optDouble(it, it / 4.0).toFloat().coerceIn(0f, 1f) }

    fun getBuiltInPresets(): List<PresetItem> = BuiltInPresets.all

    companion object {
        private const val TAG = "CameraRepository"
    }
}
