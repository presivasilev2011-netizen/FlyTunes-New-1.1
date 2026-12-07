package com.flytunes.app.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Profile(val id: String, val name: String)

/**
 * A playlist belongs to one profile.
 * [tracks] holds file names of songs. Songs are matched by file name on this phone,
 * so after a reinstall you only need to pick the same files again.
 */
data class Playlist(
    val id: String,
    val profileId: String,
    val name: String,
    val tracks: List<String>,
)

/**
 * Profiles and playlists for the logged-in user, stored in Firestore under users/{uid}.
 * Firestore keeps a local cache, so the lists also work offline.
 */
class ProfileRepository(uid: String) {

    private val db = FirebaseFirestore.getInstance()
    private val userDoc = db.collection("users").document(uid)
    private val profilesRef = userDoc.collection("profiles")
    private val playlistsRef = userDoc.collection("playlists")

    private val _profiles = MutableStateFlow<List<Profile>>(emptyList())
    val profiles: StateFlow<List<Profile>> = _profiles.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val listeners = mutableListOf<ListenerRegistration>()

    init {
        listeners += profilesRef.addSnapshotListener { snap, _ ->
            _profiles.value = snap?.documents?.map { d ->
                Profile(d.id, d.getString("name") ?: "")
            } ?: emptyList()
        }
        listeners += playlistsRef.addSnapshotListener { snap, _ ->
            _playlists.value = snap?.documents?.map { d ->
                Playlist(
                    id = d.id,
                    profileId = d.getString("profileId") ?: "",
                    name = d.getString("name") ?: "",
                    tracks = (d.get("tracks") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                )
            } ?: emptyList()
        }
    }

    fun close() {
        listeners.forEach { it.remove() }
        listeners.clear()
    }

    fun addProfile(name: String) {
        profilesRef.add(mapOf("name" to name.trim()))
    }

    /** Deleting a profile also deletes its playlists. */
    fun deleteProfile(id: String) {
        val batch = db.batch()
        batch.delete(profilesRef.document(id))
        _playlists.value.filter { it.profileId == id }.forEach {
            batch.delete(playlistsRef.document(it.id))
        }
        batch.commit()
    }

    fun addPlaylist(profileId: String, name: String) {
        playlistsRef.add(
            mapOf(
                "profileId" to profileId,
                "name" to name.trim(),
                "tracks" to emptyList<String>(),
            )
        )
    }

    fun deletePlaylist(id: String) {
        playlistsRef.document(id).delete()
    }

    fun addTrack(playlistId: String, fileName: String) {
        playlistsRef.document(playlistId).update("tracks", FieldValue.arrayUnion(fileName))
    }

    fun removeTrack(playlistId: String, fileName: String) {
        playlistsRef.document(playlistId).update("tracks", FieldValue.arrayRemove(fileName))
    }
}
