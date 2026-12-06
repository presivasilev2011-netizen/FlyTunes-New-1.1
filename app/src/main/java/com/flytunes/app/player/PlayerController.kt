package com.flytunes.app.player

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import com.flytunes.app.data.ContentFilter
import com.flytunes.app.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PlaybackState(
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

/** Single shared player used by the app screen, the notification and the floating window. */
object PlayerController {

    private var appContext: Context? = null
    private var player: MediaPlayer? = null
    private var queue: List<Track> = emptyList()
    private var index = -1
    private var progressJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun setQueue(tracks: List<Track>, startIndex: Int) {
        queue = tracks.filter { ContentFilter.isAllowed(it) }
        playAt(startIndex)
    }

    fun playAt(i: Int) {
        val ctx = appContext ?: return
        if (i !in queue.indices) {
            stop()
            return
        }
        index = i
        val track = queue[i]
        if (!ContentFilter.isAllowed(track)) {
            next()
            return
        }

        releasePlayer()
        _state.value = PlaybackState(track = track)

        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setDataSource(ctx, Uri.parse(track.uri))
            mp.setOnPreparedListener { p ->
                _state.value = _state.value.copy(durationMs = p.duration.toLong())
                p.start()
                publish(true)
                startProgress()
            }
            mp.setOnCompletionListener { next() }
            mp.setOnErrorListener { _, _, _ ->
                next()
                true
            }
            mp.prepareAsync()
            player = mp
        } catch (e: Exception) {
            mp.release()
            next()
        }
    }

    fun toggle() {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
            publish(false)
        } else {
            p.start()
            publish(true)
            startProgress()
        }
    }

    fun next() = playAt(index + 1)

    fun previous() {
        val p = player
        if (p != null && p.currentPosition > 3000) {
            p.seekTo(0)
            _state.value = _state.value.copy(positionMs = 0L)
        } else {
            playAt(index - 1)
        }
    }

    fun seekTo(ms: Long) {
        player?.seekTo(ms.toInt())
        _state.value = _state.value.copy(positionMs = ms)
    }

    fun stop() {
        releasePlayer()
        index = -1
        _state.value = PlaybackState()
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        player?.release()
        player = null
    }

    private fun publish(playing: Boolean) {
        _state.value = _state.value.copy(isPlaying = playing)
    }

    private fun startProgress() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                val p = player ?: break
                if (p.isPlaying) {
                    _state.value = _state.value.copy(positionMs = p.currentPosition.toLong())
                }
                delay(500)
            }
        }
    }
}
