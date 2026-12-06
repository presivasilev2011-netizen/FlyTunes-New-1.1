package com.flytunes.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Profile(val id: String, val name: String)

/** A playlist belongs to exactly one profile. trackUris point at tracks in the shared library. */
data class Playlist(
    val id: String,
    val profileId: String,
    val name: String,
    val trackUris: List<String>,
)

/** Stores profiles and their playlists. */
class ProfileRepository(context: Context) {

    companion object {
        private const val KEY_PROFILES = "profiles"
        private const val KEY_PLAYLISTS = "playlists"
    }

    private val prefs = context.getSharedPreferences("flytunes_profiles", Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow(loadProfiles())
    val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()

    private val _playlists = MutableStateFlow(loadPlaylists())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    fun addProfile(name: String) {
        val updated = _profiles.value + Profile(UUID.randomUUID().toString(), name.trim())
        _profiles.value = updated
        saveProfiles(updated)
    }

    /** Deleting a profile also deletes its playlists. */
    fun deleteProfile(id: String) {
        val updatedProfiles = _profiles.value.filterNot { it.id == id }
        _profiles.value = updatedProfiles
        saveProfiles(updatedProfiles)

        val updatedPlaylists = _playlists.value.filterNot { it.profileId == id }
        _playlists.value = updatedPlaylists
        savePlaylists(updatedPlaylists)
    }

    fun addPlaylist(profileId: String, name: String) {
        val updated = _playlists.value + Playlist(
            UUID.randomUUID().toString(), profileId, name.trim(), emptyList()
        )
        _playlists.value = updated
        savePlaylists(updated)
    }

    fun deletePlaylist(id: String) {
        val updated = _playlists.value.filterNot { it.id == id }
        _playlists.value = updated
        savePlaylists(updated)
    }

    fun addTrack(playlistId: String, uri: String) {
        val updated = _playlists.value.map {
            if (it.id == playlistId && uri !in it.trackUris) it.copy(trackUris = it.trackUris + uri) else it
        }
        _playlists.value = updated
        savePlaylists(updated)
    }

    fun removeTrack(playlistId: String, uri: String) {
        val updated = _playlists.value.map {
            if (it.id == playlistId) it.copy(trackUris = it.trackUris - uri) else it
        }
        _playlists.value = updated
        savePlaylists(updated)
    }

    private fun loadProfiles(): List<Profile> {
        val arr = JSONArray(prefs.getString(KEY_PROFILES, "[]") ?: "[]")
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Profile(o.getString("id"), o.getString("name"))
        }
    }

    private fun saveProfiles(list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name)) }
        prefs.edit().putString(KEY_PROFILES, arr.toString()).apply()
    }

    private fun loadPlaylists(): List<Playlist> {
        val arr = JSONArray(prefs.getString(KEY_PLAYLISTS, "[]") ?: "[]")
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val tracks = o.getJSONArray("tracks")
            Playlist(
                id = o.getString("id"),
                profileId = o.getString("profileId"),
                name = o.getString("name"),
                trackUris = List(tracks.length()) { tracks.getString(it) },
            )
        }
    }

    private fun savePlaylists(list: List<Playlist>) {
        val arr = JSONArray()
        list.forEach { p ->
            val tracks = JSONArray()
            p.trackUris.forEach { tracks.put(it) }
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("profileId", p.profileId)
                    .put("name", p.name)
                    .put("tracks", tracks)
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
    }
}
