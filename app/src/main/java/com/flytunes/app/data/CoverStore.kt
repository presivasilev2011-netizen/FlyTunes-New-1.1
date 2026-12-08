package com.flytunes.app.data

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/**
 * Covers for songs. A custom cover picked by the user wins; otherwise the picture
 * embedded in the audio file is used. Custom covers are saved on this phone only.
 */
object CoverStore {

    private const val PREFS = "flytunes_covers"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun customUri(context: Context, fileName: String): Uri? =
        prefs(context).getString(fileName, null)?.let { Uri.parse(it) }

    fun setCustom(context: Context, fileName: String, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            // The picker did not allow a permanent grant; the cover still shows for now.
        }
        prefs(context).edit().putString(fileName, uri.toString()).apply()
    }

    fun remove(context: Context, fileName: String) {
        prefs(context).edit().remove(fileName).apply()
    }

    fun removeAll(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun load(context: Context, track: Track): ImageBitmap? {
        customUri(context, track.fileName)?.let { uri ->
            decode(context, uri)?.let { return it }
        }
        return embedded(context, track)
    }

    private fun decode(context: Context, uri: Uri): ImageBitmap? = try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)?.asImageBitmap()
        }
    } catch (e: Exception) {
        null
    }

    private fun embedded(context: Context, track: Track): ImageBitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(track.uri))
            retriever.embeddedPicture?.let { bytes ->
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        } catch (e: Exception) {
            null
        } finally {
            retriever.release()
        }
    }
}
