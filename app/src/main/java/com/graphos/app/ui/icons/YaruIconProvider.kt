package com.graphos.app.ui.icons

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.graphos.app.data.AppKind
import org.json.JSONObject

/**
 * Loads curated Yaru 48x48 PNG icons bundled in assets/icons/yaru/48x48
 * using the app-id -> filename mapping in assets/icons/mappings/app-icons.json.
 * Decoded bitmaps are cached in memory; missing assets return null so callers
 * can render the Material vector fallback.
 */
object YaruIconProvider {
    private const val MAPPINGS = "icons/mappings/app-icons.json"
    private const val ASSET_SIZE = "48x48"
    private val cache = LruCache<String, ImageBitmap>(48)
    @Volatile private var mappings: Map<String, String>? = null

    private fun loadMappings(context: Context): Map<String, String> {
        mappings?.let { return it }
        return synchronized(this) {
            mappings?.let { return it }
            val map = runCatching {
                val text = context.assets.open(MAPPINGS).bufferedReader().use { it.readText() }
                val json = JSONObject(text)
                json.keys().asSequence().associate { id ->
                    val entry = json.getJSONObject(id)
                    id to entry.optString("yaru").ifBlank { entry.optString("file") }
                }
            }.getOrDefault(emptyMap())
            mappings = map
            map
        }
    }

    fun iconFile(context: Context, app: AppKind): String? = loadMappings(context)[app.id]?.takeIf {
        it.endsWith(".png") && !it.contains('/') && !it.contains('\\')
    }

    fun load(context: Context, app: AppKind, theme: String = "yaru"): ImageBitmap? {
        if (theme != "yaru") return null
        val file = iconFile(context, app) ?: return null
        val key = "$theme/$file"
        cache.get(key)?.let { return it }
        val path = "icons/$theme/$ASSET_SIZE/$file"
        val decoded = runCatching {
            context.assets.open(path).use { BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return null
        val bitmap = decoded.asImageBitmap()
        cache.put(key, bitmap)
        return bitmap
    }

    fun clearCache() = synchronized(this) { cache.evictAll() }
}
