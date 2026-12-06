package com.flytunes.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.flytunes.app.data.ContentFilter
import com.flytunes.app.data.LibraryRepository
import com.flytunes.app.data.Track
import com.flytunes.app.overlay.FloatingWindowService
import com.flytunes.app.player.MusicService
import com.flytunes.app.player.PlaybackState
import com.flytunes.app.player.PlayerController

class MainActivity : ComponentActivity() {

    private lateinit var library: LibraryRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = LibraryRepository(this)
        setContent {
            FlyTunesTheme {
                FlyTunesScreen(
                    library = library,
                    onStartFloating = ::startFloating,
                    onStopFloating = ::stopFloating,
                )
            }
        }
    }

    private fun startFloating() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "Allow 'Display over other apps' for FlyTunes, then tap again.",
                Toast.LENGTH_LONG
            ).show()
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        startService(Intent(this, FloatingWindowService::class.java))
    }

    private fun stopFloating() {
        stopService(Intent(this, FloatingWindowService::class.java))
    }
}

@Composable
fun FlyTunesTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlyTunesScreen(
    library: LibraryRepository,
    onStartFloating: () -> Unit,
    onStopFloating: () -> Unit,
) {
    val context = LocalContext.current
    val allTracks by library.tracks.collectAsState()
    val playback by PlayerController.state.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var floating by remember { mutableStateOf(FloatingWindowService.isRunning) }

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val result = library.importUris(uris)
            message = "Added ${result.added} track(s). Blocked ${result.blocked} (NSFW / 18+ content is not allowed)."
        }
    }

    val playable = allTracks.filter { ContentFilter.isAllowed(it) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("FlyTunes", fontWeight = FontWeight.Bold) }) },
        bottomBar = { NowPlayingBar(playback) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = { picker.launch(arrayOf("audio/*")) }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Upload music")
                }
                OutlinedButton(onClick = {
                    if (floating) {
                        onStopFloating()
                        floating = false
                    } else {
                        onStartFloating()
                        floating = Settings.canDrawOverlays(context)
                    }
                }) {
                    Text(if (floating) "Close float" else "Float window")
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "Content filter ON: NSFW and 18+ tracks are blocked on upload and never play.",
                style = MaterialTheme.typography.bodySmall,
            )
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(12.dp))

            if (playable.isEmpty()) {
                Text("No music yet. Tap Upload music and pick audio files from your phone.")
            }

            LazyColumn(Modifier.weight(1f)) {
                items(playable, key = { it.uri }) { track ->
                    TrackRow(
                        track = track,
                        isCurrent = playback.track?.uri == track.uri,
                        onClick = {
                            PlayerController.setQueue(playable, playable.indexOf(track))
                            startPlayback(context)
                        },
                        onLongClick = {
                            library.remove(track.uri)
                            message = "Removed ${track.title}."
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        headlineContent = {
            Text(
                track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        },
        supportingContent = { Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            if (isCurrent) Icon(Icons.Filled.PlayArrow, contentDescription = "Now playing")
        },
    )
}

@Composable
fun NowPlayingBar(state: PlaybackState) {
    val track = state.track ?: return
    val progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f

    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(track.artist, maxLines = 1, style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(onClick = { PlayerController.previous() }) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous")
                }
                IconButton(onClick = { PlayerController.toggle() }) {
                    Icon(
                        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                    )
                }
                IconButton(onClick = { PlayerController.next() }) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Next")
                }
            }
        }
    }
}

private fun startPlayback(context: Context) {
    ContextCompat.startForegroundService(context, Intent(context, MusicService::class.java))
}
