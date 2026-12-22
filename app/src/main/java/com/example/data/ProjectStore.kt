package com.example.data

import android.content.Context
import com.example.model.ExportedVideoRecord
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight local persistence for exported video history and draft studio settings.
 */
class ProjectStore(context: Context) {

    private val prefs = context.getSharedPreferences("asmr_studio_prefs", Context.MODE_PRIVATE)

    fun saveExports(records: List<ExportedVideoRecord>) {
        val array = JSONArray()
        records.forEach { rec ->
            val obj = JSONObject().apply {
                put("id", rec.id)
                put("title", rec.title)
                put("filePath", rec.filePath)
                put("resolutionLabel", rec.resolutionLabel)
                put("aspectLabel", rec.aspectLabel)
                put("fps", rec.fps)
                put("sceneCount", rec.sceneCount)
                put("totalDurationSeconds", rec.totalDurationSeconds)
                put("hasAmbientAudio", rec.hasAmbientAudio)
                put("ambientName", rec.ambientName)
                put("fileSizeBytes", rec.fileSizeBytes)
                put("createdAtMillis", rec.createdAtMillis)
                put("thumbnailUri", rec.thumbnailUri ?: "")
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_EXPORTS, array.toString()).apply()
    }

    fun loadExports(): List<ExportedVideoRecord> {
        val raw = prefs.getString(KEY_EXPORTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val path = obj.getString("filePath")
                    if (File(path).exists()) {
                        add(
                            ExportedVideoRecord(
                                id = obj.getString("id"),
                                title = obj.getString("title"),
                                filePath = path,
                                resolutionLabel = obj.getString("resolutionLabel"),
                                aspectLabel = obj.getString("aspectLabel"),
                                fps = obj.getInt("fps"),
                                sceneCount = obj.getInt("sceneCount"),
                                totalDurationSeconds = obj.getInt("totalDurationSeconds"),
                                hasAmbientAudio = obj.getBoolean("hasAmbientAudio"),
                                ambientName = obj.optString("ambientName", "Simmering Soup"),
                                fileSizeBytes = obj.getLong("fileSizeBytes"),
                                createdAtMillis = obj.getLong("createdAtMillis"),
                                thumbnailUri = obj.optString("thumbnailUri").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val KEY_EXPORTS = "exported_videos_json"
    }
}
