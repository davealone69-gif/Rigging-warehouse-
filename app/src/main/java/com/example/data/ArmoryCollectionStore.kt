package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.model.ArmorPiece
import com.example.model.CollectedArmoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

private const val TAG = "ArmoryCollectionStore"
private const val COLLECTION_DIR = "armory_collection"
private const val INDEX_FILE = "items.json"
private const val MAX_THUMBNAIL_EDGE = 512

class ArmoryCollectionStore(private val context: Context) {

    private val baseDir: File
        get() = File(context.filesDir, COLLECTION_DIR).apply { mkdirs() }

    private val indexFile: File
        get() = File(baseDir, INDEX_FILE)

    suspend fun loadAll(): List<CollectedArmoryItem> = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) return@withContext emptyList()
        try {
            val raw = indexFile.readText(Charsets.UTF_8)
            parseItemsJson(raw)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read armory collection index", e)
            emptyList()
        }
    }

    suspend fun saveItem(item: CollectedArmoryItem, bitmap: Bitmap): CollectedArmoryItem = withContext(Dispatchers.IO) {
        check(!bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
            "The selected image is no longer available. Please select it again."
        }
        check(baseDir.isDirectory) { "Unable to create the Armory collection folder." }

        val safeName = item.id.replace(Regex("[^a-zA-Z0-9_-]"), "_") + ".jpg"
        val thumbFile = File(baseDir, safeName)
        val tempFile = File(baseDir, "$safeName.tmp")
        val maxEdge = maxOf(bitmap.width, bitmap.height)
        val thumbnail = if (maxEdge > MAX_THUMBNAIL_EDGE) {
            val scale = MAX_THUMBNAIL_EDGE.toFloat() / maxEdge.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        try {
            FileOutputStream(tempFile).use { fos ->
                check(thumbnail.compress(Bitmap.CompressFormat.JPEG, 82, fos)) {
                    "Unable to encode the collection thumbnail."
                }
                fos.flush()
                fos.fd.sync()
            }
            if (thumbFile.exists() && !thumbFile.delete()) {
                throw IOException("Unable to replace the previous collection thumbnail.")
            }
            check(tempFile.renameTo(thumbFile)) {
                "Unable to finish saving the collection thumbnail."
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        } finally {
            if (thumbnail !== bitmap && !thumbnail.isRecycled) thumbnail.recycle()
        }

        val saved = item.copy(thumbnailPath = thumbFile.absolutePath)
        val existing = loadAll().filterNot { it.id == saved.id }
        val updated = listOf(saved) + existing
        writeIndex(updated)
        saved
    }

    suspend fun deleteItem(id: String): List<CollectedArmoryItem> = withContext(Dispatchers.IO) {
        val existing = loadAll()
        val removed = existing.firstOrNull { it.id == id }
        if (removed != null && removed.thumbnailPath.isNotBlank()) {
            val file = File(removed.thumbnailPath)
            if (file.exists() && file.canonicalPath.startsWith(baseDir.canonicalPath)) {
                file.delete()
            }
        }
        val updated = existing.filterNot { it.id == id }
        writeIndex(updated)
        updated
    }

    suspend fun loadThumbnail(path: String): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext null
        try {
            val file = File(path)
            if (!file.isFile) return@withContext null

            // Older collection entries may point at full-resolution source images.
            // Read their bounds first and sample during decode so opening the collection
            // never allocates a full-size bitmap for every saved entry.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > MAX_THUMBNAIL_EDGE) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return@withContext null
            val maxEdge = maxOf(decoded.width, decoded.height)
            if (maxEdge <= MAX_THUMBNAIL_EDGE) {
                decoded
            } else {
                val scale = MAX_THUMBNAIL_EDGE.toFloat() / maxEdge.toFloat()
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                ).also { scaled ->
                    if (scaled !== decoded && !decoded.isRecycled) decoded.recycle()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode thumbnail $path", e)
            null
        }
    }

    private fun writeIndex(items: List<CollectedArmoryItem>) {
        val tempFile = File(baseDir, "$INDEX_FILE.tmp")
        try {
            FileOutputStream(tempFile).use { fos ->
                fos.write(serializeItemsJson(items).toByteArray(Charsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
            if (indexFile.exists() && !indexFile.delete()) {
                throw IOException("Unable to replace the Armory collection index.")
            }
            check(tempFile.renameTo(indexFile)) {
                "Unable to finish saving the Armory collection index."
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    companion object {
        fun serializeItemsJson(items: List<CollectedArmoryItem>): String {
            val arr = JSONArray()
            for (item in items) {
                val obj = JSONObject()
                obj.put("id", item.id)
                obj.put("title", item.title)
                obj.put("styleTag", item.styleTag)
                obj.put("category", item.category)
                obj.put("sourceLabel", item.sourceLabel)
                obj.put("summary", item.summary)
                obj.put("calloutPrompt", item.calloutPrompt)
                obj.put("thumbnailPath", item.thumbnailPath)
                obj.put("createdAtMs", item.createdAtMs)

                val paletteArr = JSONArray()
                item.paletteHexes.forEach { paletteArr.put(it) }
                obj.put("paletteHexes", paletteArr)

                val piecesArr = JSONArray()
                item.pieces.forEach { piece ->
                    piecesArr.put(
                        JSONObject().apply {
                            put("name", piece.name)
                            put("slot", piece.slot)
                            put("material", piece.material)
                            put("colorHex", piece.colorHex)
                        }
                    )
                }
                obj.put("pieces", piecesArr)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun parseItemsJson(raw: String): List<CollectedArmoryItem> {
            val arr = JSONArray(raw)
            val list = mutableListOf<CollectedArmoryItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val palette = mutableListOf<String>()
                obj.optJSONArray("paletteHexes")?.let { pArr ->
                    for (j in 0 until pArr.length()) {
                        pArr.optString(j).takeIf { it.isNotBlank() }?.let(palette::add)
                    }
                }
                val pieces = mutableListOf<ArmorPiece>()
                obj.optJSONArray("pieces")?.let { pcArr ->
                    for (j in 0 until pcArr.length()) {
                        val p = pcArr.optJSONObject(j) ?: continue
                        pieces.add(
                            ArmorPiece(
                                name = p.optString("name", "Piece"),
                                slot = p.optString("slot", "Torso"),
                                material = p.optString("material", "Steel"),
                                colorHex = p.optString("colorHex", "#94A3B8")
                            )
                        )
                    }
                }
                list.add(
                    CollectedArmoryItem(
                        id = obj.optString("id"),
                        title = obj.optString("title", "Collected Outfit"),
                        styleTag = obj.optString("styleTag", "Custom"),
                        category = obj.optString("category", "Custom"),
                        sourceLabel = obj.optString("sourceLabel", "Imported"),
                        summary = obj.optString("summary", ""),
                        calloutPrompt = obj.optString("calloutPrompt", ""),
                        paletteHexes = palette,
                        pieces = pieces,
                        thumbnailPath = obj.optString("thumbnailPath", ""),
                        createdAtMs = obj.optLong("createdAtMs", 0L)
                    )
                )
            }
            return list
        }
    }
}
