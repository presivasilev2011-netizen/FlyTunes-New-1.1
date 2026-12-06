package com.flytunes.app.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Track(
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val fileName: String,
)

data class ImportResult(val added: Int, val blocked: Int)

/** Stores the user's uploaded music list. Files stay where they are; only their URIs are saved. */
class LibraryRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("flytunes_library", Context.MODE_PRIVATE)
    private val _tracks = MutableStateFlow(load())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    fun importUris(uris: List<Uri>): ImportResult {
        val current = _tracks.value.toMutableList()
        val known = current.map { it.uri }.toHashSet()
        var added = 0
        var blocked = 0

        for (uri in uris) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: SecurityException) {
                // Some providers do not allow persistable permissions; playback still works this session.
            }

            val track = readTrack(uri)
            if (track.uri in known) continue
            if (!ContentFilter.isAllowed(track)) {
                blocked++
                continue
            }
            current.add(track)
            known.add(track.uri)
            added++
        }

        save(current)
        _tracks.value = current
        return ImportResult(added, blocked)
    }

    fun remove(uri: String) {
        val updated = _tracks.value.filterNot { it.uri == uri }
        save(updated)
        _tracks.value = updated
    }

    private fun readTrack(uri: Uri): Track {
        val fileName = displayName(uri) ?: "track"
        var title: String? = null
        var artist: String? = null
        var duration = 0L

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            // Unreadable metadata: fall back to the file name below.
        } finally {
            retriever.release()
        }

        return Track(
            uri = uri.toString(),
            title = title?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.'),
            artist = artist?.takeIf { it.isNotBlank() } ?: "Unknown artist",
            durationMs = duration,
            fileName = fileName,
        )
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private fun load(): List<Track> {
        val array = JSONArray(prefs.getString("tracks", "[]") ?: "[]")
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Track(
                uri = o.getString("uri"),
                title = o.getString("title"),
                artist = o.getString("artist"),
                durationMs = o.optLong("durationMs"),
                fileName = o.optString("fileName"),
            )
        }
    }

    private fun save(list: List<Track>) {
        val array = JSONArray()
        list.forEach { t ->
            array.put(
                JSONObject()
                    .put("uri", t.uri)
                    .put("title", t.title)
                    .put("artist", t.artist)
                    .put("durationMs", t.durationMs)
                    .put("fileName", t.fileName)
            )
        }
        prefs.edit().putString("tracks", array.toString()).apply()
    }
}
