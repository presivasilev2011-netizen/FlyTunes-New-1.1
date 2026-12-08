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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.flytunes.app.data.AuthRepository
import com.flytunes.app.data.ContentFilter
import com.flytunes.app.data.CoverStore
import com.flytunes.app.data.LibraryRepository
import com.flytunes.app.data.Playlist
import com.flytunes.app.data.Profile
import com.flytunes.app.data.ProfileRepository
import com.flytunes.app.data.Track
import com.flytunes.app.overlay.FloatingWindowService
import com.flytunes.app.player.MusicService
import com.flytunes.app.player.PlaybackState
import com.flytunes.app.player.PlayerController
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var library: LibraryRepository
    private lateinit var auth: AuthRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = LibraryRepository(this)
        auth = AuthRepository()
        setContent {
            FlyTunesTheme {
                FlyTunesApp(
                    library = library,
                    auth = auth,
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

/** Login screen, then profile picker, then the main screen for the chosen profile. */
@Composable
fun FlyTunesApp(
    library: LibraryRepository,
    auth: AuthRepository,
    onStartFloating: () -> Unit,
    onStopFloating: () -> Unit,
) {
    val uid by auth.uid.collectAsState()
    val currentUid = uid
    if (currentUid == null) {
        AuthScreen(auth)
        return
    }

    val profiles = remember(currentUid) { ProfileRepository(currentUid) }
    DisposableEffect(profiles) {
        onDispose { profiles.close() }
    }

    val allProfiles by profiles.profiles.collectAsState()
    var activeProfileId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeProfile = allProfiles.find { it.id == activeProfileId }

    if (activeProfile == null) {
        ProfileScreen(
            profiles = allProfiles,
            onPick = { activeProfileId = it.id },
            onCreate = { profiles.addProfile(it) },
            onDelete = { profiles.deleteProfile(it.id) },
            onLogOut = { auth.logOut() },
        )
    } else {
        MainScreen(
            profile = activeProfile,
            library = library,
            profiles = profiles,
            onSwitchProfile = { activeProfileId = null },
            onLogOut = { auth.logOut() },
            onStartFloating = onStartFloating,
            onStopFloating = onStopFloating,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(auth: AuthRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSignUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val googleClient = remember {
        GoogleSignIn.getClient(
            context,
            GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(context.getString(R.string.default_web_client_id))
                .requestEmail()
                .build()
        )
    }

    val googleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                .getResult(ApiException::class.java)
            val token = account.idToken
            if (token == null) {
                error = "Google sign-in failed. Try again."
            } else {
                busy = true
                scope.launch {
                    try {
                        auth.signInWithGoogle(token)
                    } catch (e: Exception) {
                        error = e.message ?: "Google sign-in failed."
                    } finally {
                        busy = false
                    }
                }
            }
        } catch (e: ApiException) {
            error = "Google sign-in was cancelled or failed (code ${e.statusCode})."
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("FlyTunes", fontWeight = FontWeight.Bold) }) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text(
                if (isSignUp) "Create your account" else "Log in to your account",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password (at least 6 characters)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            Button(
                enabled = !busy && email.isNotBlank() && password.isNotBlank(),
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            if (isSignUp) auth.signUp(email.trim(), password)
                            else auth.logIn(email.trim(), password)
                        } catch (e: Exception) {
                            error = e.message ?: "Something went wrong."
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (isSignUp) "Sign up" else "Log in")
            }
            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                enabled = !busy,
                onClick = { googleLauncher.launch(googleClient.signInIntent) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Continue with Google")
            }
            Spacer(Modifier.height(4.dp))

            TextButton(onClick = {
                isSignUp = !isSignUp
                error = null
            }) {
                Text(if (isSignUp) "Already have an account? Log in" else "No account? Sign up")
            }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    profiles: List<Profile>,
    onPick: (Profile) -> Unit,
    onCreate: (String) -> Unit,
    onDelete: (Profile) -> Unit,
    onLogOut: () -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Profile?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("FlyTunes", fontWeight = FontWeight.Bold) },
                actions = { TextButton(onClick = onLogOut) { Text("Log out") } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Button(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Create profile")
            }
            Spacer(Modifier.height(12.dp))
            if (profiles.isEmpty()) {
                Text("No profiles yet. Create one to start. Each profile has its own playlists.")
            } else {
                Text("Who's listening?", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
            }
            LazyColumn(Modifier.weight(1f)) {
                items(profiles, key = { it.id }) { profile ->
                    ListItem(
                        modifier = Modifier.combinedClickable(
                            onClick = { onPick(profile) },
                            onLongClick = { pendingDelete = profile },
                        ),
                        headlineContent = { Text(profile.name) },
                        supportingContent = { Text("Tap to open · long-press to delete") },
                        leadingContent = { Icon(Icons.Filled.Person, contentDescription = null) },
                    )
                }
            }
        }
    }

    if (creating) {
        NameDialog(
            title = "New profile",
            label = "Profile name",
            onDismiss = { creating = false },
            onConfirm = { name ->
                onCreate(name)
                creating = false
            },
        )
    }

    pendingDelete?.let { profile ->
        ConfirmDialog(
            text = "Delete profile \"${profile.name}\" and all its playlists?",
            onConfirm = {
                onDelete(profile)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    profile: Profile,
    library: LibraryRepository,
    profiles: ProfileRepository,
    onSwitchProfile: () -> Unit,
    onLogOut: () -> Unit,
    onStartFloating: () -> Unit,
    onStopFloating: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val allTracks by library.tracks.collectAsState()
    val allPlaylists by profiles.playlists.collectAsState()
    val playback by PlayerController.state.collectAsState()

    val myPlaylists = allPlaylists.filter { it.profileId == profile.id }
    val playable = allTracks.filter { ContentFilter.isAllowed(it) }

    var tab by rememberSaveable { mutableStateOf(0) } // 0 = Songs, 1 = Playlists
    var openPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    val openPlaylist = myPlaylists.find { it.id == openPlaylistId }

    var showNowPlaying by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var coverVersion by remember { mutableStateOf(0) }
    var coverTarget by remember { mutableStateOf<Track?>(null) }

    var message by remember { mutableStateOf<String?>(null) }
    var floating by remember { mutableStateOf(FloatingWindowService.isRunning) }
    var addingFile by remember { mutableStateOf<String?>(null) }
    var creatingPlaylist by remember { mutableStateOf(false) }
    var pendingDeletePlaylist by remember { mutableStateOf<Playlist?>(null) }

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

    val coverPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = coverTarget
        if (uri != null && target != null) {
            CoverStore.setCustom(context, target.fileName, uri)
            coverVersion++
            message = "Cover updated."
        }
        coverTarget = null
    }

    BackHandler(enabled = showNowPlaying || showSettings) {
        if (showNowPlaying) showNowPlaying = false else showSettings = false
    }

    if (showSettings) {
        SettingsScreen(
            onBack = { showSettings = false },
            onRemoveAllCovers = {
                CoverStore.removeAll(context)
                coverVersion++
                message = "All custom covers removed."
            },
        )
        return
    }

    if (showNowPlaying && playback.track != null) {
        NowPlayingScreen(
            state = playback,
            coverVersion = coverVersion,
            onBack = { showNowPlaying = false },
            onChangeCover = { track ->
                coverTarget = track
                coverPicker.launch(arrayOf("image/*"))
            },
            onRemoveCover = { track ->
                CoverStore.remove(context, track.fileName)
                coverVersion++
            },
        )
        return
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Text(
                    "FlyTunes",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(16.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Settings") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        showSettings = true
                    },
                )
                NavigationDrawerItem(
                    label = { Text("Switch profile") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onSwitchProfile()
                    },
                )
                NavigationDrawerItem(
                    label = { Text("Log out") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onLogOut()
                    },
                )
            }
        },
    ) {
        Scaffold(
            topBar = {
                if (openPlaylist != null) {
                    TopAppBar(
                        title = { Text(openPlaylist.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = {
                            IconButton(onClick = { openPlaylistId = null }) {
                                Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                    )
                } else {
                    TopAppBar(
                        title = { Text("${profile.name}'s FlyTunes", fontWeight = FontWeight.Bold) },
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Filled.Menu, contentDescription = "Menu")
                            }
                        },
                        actions = {
                            IconButton(onClick = { showProfileDialog = true }) {
                                Icon(Icons.Filled.Person, contentDescription = "Profile")
                            }
                        },
                    )
                }
            },
            bottomBar = {
                NowPlayingBar(state = playback, onOpen = { showNowPlaying = true })
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                if (openPlaylist != null) {
                    // Playlist detail: songs are matched by file name on this phone
                    val tracks = openPlaylist.tracks.mapNotNull { name -> playable.find { it.fileName == name } }
                    val missing = openPlaylist.tracks.count { name -> playable.none { it.fileName == name } }
                    if (missing > 0) {
                        Text(
                            "$missing song(s) are not on this phone yet. Upload the same files in Songs to add them back.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    if (tracks.isEmpty() && missing == 0) {
                        Text(
                            "This playlist is empty. Go to Songs and tap + Playlist on a song.",
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    LazyColumn(Modifier.weight(1f)) {
                        items(tracks, key = { it.uri }) { track ->
                            TrackRow(
                                track = track,
                                isCurrent = playback.track?.uri == track.uri,
                                coverVersion = coverVersion,
                                onClick = { playList(context, tracks, tracks.indexOf(track)) },
                            ) {
                                IconButton(onClick = { profiles.removeTrack(openPlaylist.id, track.fileName) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove from playlist")
                                }
                            }
                        }
                    }
                } else {
                    TabRow(selectedTabIndex = tab) {
                        Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Songs") })
                        Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Playlists") })
                    }

                    if (tab == 0) {
                        Row(
                            Modifier.padding(12.dp),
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
                        Text(
                            "NSFW and 18+ tracks are blocked on upload and never play.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        if (playable.isEmpty()) {
                            Text(
                                "No music yet. Tap Upload music and pick audio files from your phone.",
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                        LazyColumn(Modifier.weight(1f)) {
                            items(playable, key = { it.uri }) { track ->
                                TrackRow(
                                    track = track,
                                    isCurrent = playback.track?.uri == track.uri,
                                    coverVersion = coverVersion,
                                    onClick = { playList(context, playable, playable.indexOf(track)) },
                                ) {
                                    TextButton(onClick = { addingFile = track.fileName }) { Text("+ Playlist") }
                                    IconButton(onClick = {
                                        library.remove(track.uri)
                                        message = "Removed ${track.title} from FlyTunes."
                                    }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove from library")
                                    }
                                }
                            }
                        }
                    } else {
                        Row(Modifier.padding(12.dp)) {
                            Button(onClick = { creatingPlaylist = true }) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("New playlist")
                            }
                        }
                        if (myPlaylists.isEmpty()) {
                            Text("No playlists yet for ${profile.name}.", modifier = Modifier.padding(16.dp))
                        }
                        LazyColumn(Modifier.weight(1f)) {
                            items(myPlaylists, key = { it.id }) { pl ->
                                ListItem(
                                    modifier = Modifier.clickable { openPlaylistId = pl.id },
                                    headlineContent = { Text(pl.name) },
                                    supportingContent = { Text("${pl.tracks.size} track(s)") },
                                    trailingContent = {
                                        IconButton(onClick = { pendingDeletePlaylist = pl }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete playlist")
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProfileDialog) {
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text(profile.name) },
            text = { Text("This is your profile. Your playlists belong only to this profile.") },
            confirmButton = {
                TextButton(onClick = {
                    showProfileDialog = false
                    onSwitchProfile()
                }) { Text("Switch profile") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showProfileDialog = false
                    onLogOut()
                }) { Text("Log out") }
            },
        )
    }

    if (creatingPlaylist) {
        NameDialog(
            title = "New playlist",
            label = "Playlist name",
            onDismiss = { creatingPlaylist = false },
            onConfirm = { name ->
                profiles.addPlaylist(profile.id, name)
                creatingPlaylist = false
            },
        )
    }

    pendingDeletePlaylist?.let { pl ->
        ConfirmDialog(
            text = "Delete playlist \"${pl.name}\"? Your music files stay on the phone.",
            onConfirm = {
                profiles.deletePlaylist(pl.id)
                pendingDeletePlaylist = null
            },
            onDismiss = { pendingDeletePlaylist = null },
        )
    }

    addingFile?.let { fileName ->
        AlertDialog(
            onDismissRequest = { addingFile = null },
            title = { Text("Add to playlist") },
            text = {
                Column {
                    if (myPlaylists.isEmpty()) {
                        Text("Create a playlist first, in the Playlists tab.")
                    }
                    myPlaylists.forEach { pl ->
                        TextButton(onClick = {
                            profiles.addTrack(pl.id, fileName)
                            addingFile = null
                            message = "Added to ${pl.name}."
                        }) {
                            Text(pl.name)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { addingFile = null }) { Text("Close") } },
        )
    }
}

@Composable
fun NameDialog(
    title: String,
    label: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.isNotBlank()) onConfirm(text.trim())
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConfirmDialog(text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    coverVersion: Int,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { CoverImage(track = track, size = 48.dp, version = coverVersion) },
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCurrent) Icon(Icons.Filled.PlayArrow, contentDescription = "Now playing")
                trailing()
            }
        },
    )
}

@Composable
fun NowPlayingBar(state: PlaybackState, onOpen: () -> Unit) {
    val track = state.track ?: return
    val progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f

    Surface(
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
    ) {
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

private fun playList(context: Context, tracks: List<Track>, index: Int) {
    PlayerController.setQueue(tracks, index)
    ContextCompat.startForegroundService(context, Intent(context, MusicService::class.java))
}
