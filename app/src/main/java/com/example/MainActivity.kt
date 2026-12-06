package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.model.UiState
import com.example.data.repository.BingwaRepository
import com.example.ui.screens.ArtistProfileDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FeedbackHubScreen
import com.example.ui.screens.ShareHubScreen
import com.example.ui.screens.SongEditorScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.BingwaMusikaTheme
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_STUDIO = "studio"
const val ROUTE_SHARE = "share"
const val ROUTE_FEEDBACK = "feedback"
const val ROUTE_EDITOR = "editor"
const val ROUTE_EDITOR_WITH_ID = "editor?songId={songId}"

private data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_DESTINATIONS = listOf(
    TopLevelDestination(
        route = ROUTE_STUDIO,
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Rounded.LibraryMusic,
        unselectedIcon = Icons.Outlined.LibraryMusic,
        testTag = "nav_studio"
    ),
    TopLevelDestination(
        route = ROUTE_SHARE,
        labelRes = R.string.nav_share,
        selectedIcon = Icons.Rounded.Share,
        unselectedIcon = Icons.Outlined.Share,
        testTag = "nav_share"
    ),
    TopLevelDestination(
        route = ROUTE_FEEDBACK,
        labelRes = R.string.nav_feedback,
        selectedIcon = Icons.Rounded.Forum,
        unselectedIcon = Icons.Outlined.Forum,
        testTag = "nav_feedback"
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }
        enableEdgeToEdge()
        setContent {
            BingwaMusikaTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Artiste Bingwa"
        key(uid) {
            BingwaStudioShell(
                currentUserId = uid,
                defaultUserName = displayName,
                onSignOutRequested = { releaseAudio ->
                    signOut(
                        credentialManager = credentialManager,
                        scope = scope,
                        onBeforeAuthSignOut = releaseAudio
                    )
                }
            )
        }
    }
}

@Composable
private fun BingwaStudioShell(
    currentUserId: String,
    defaultUserName: String,
    onSignOutRequested: (releaseAudio: () -> Unit) -> Unit
) {
    val context = LocalContext.current
    val viewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                StudioViewModel(BingwaRepository(db), currentUserId)
            }
        }
    )

    val songsState by viewModel.songsState.collectAsStateWithLifecycle()
    val artistProfile by viewModel.artistProfile.collectAsStateWithLifecycle()
    val selectedSongId by viewModel.selectedSongId.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val feedbackState by viewModel.selectedSongFeedbackState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopChrome = currentRoute == ROUTE_STUDIO ||
        currentRoute == ROUTE_SHARE ||
        currentRoute == ROUTE_FEEDBACK

    var showProfileDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(playbackState.errorMessage) {
        val err = playbackState.errorMessage
        if (err != null) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearPlaybackError()
        }
    }

    val navigateTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopChrome && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        TOP_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentRoute == ROUTE_STUDIO) {
                    ExtendedFloatingActionButton(
                        onClick = { navController.navigate(ROUTE_EDITOR) },
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(stringResource(R.string.action_new_song)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("new_song_fab")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TOP_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_STUDIO
                    ) {
                        composable(ROUTE_STUDIO) {
                            StudioScreen(
                                songsState = songsState,
                                artistProfile = artistProfile,
                                selectedSongId = selectedSongId,
                                playbackState = playbackState,
                                defaultUserName = defaultUserName,
                                onSelectSong = viewModel::selectSong,
                                onTogglePlay = { song -> viewModel.togglePlayPause(context, song) },
                                onSeekTo = viewModel::seekTo,
                                onNewSong = { navController.navigate(ROUTE_EDITOR) },
                                onEditSong = { song -> navController.navigate("$ROUTE_EDITOR?songId=${song.id}") },
                                onDeleteSong = { song -> viewModel.deleteSong(song) },
                                onSharePromoCard = { song -> viewModel.sharePromoCard(context, song) },
                                onShareAudio = { song -> viewModel.shareAudioFile(context, song) },
                                onShareTextLink = { song -> viewModel.shareTextAndLink(context, song) },
                                onOpenProfileEditor = { showProfileDialog = true },
                                onSignOut = { onSignOutRequested { viewModel.releaseAudio() } }
                            )
                        }

                        composable(ROUTE_SHARE) {
                            ShareHubScreen(
                                songsState = songsState,
                                selectedSongId = selectedSongId,
                                onSelectSong = viewModel::selectSong,
                                onNewSong = { navController.navigate(ROUTE_EDITOR) },
                                onSharePromoCard = { song -> viewModel.sharePromoCard(context, song) },
                                onShareAudio = { song -> viewModel.shareAudioFile(context, song) },
                                onShareTextLink = { song -> viewModel.shareTextAndLink(context, song) }
                            )
                        }

                        composable(ROUTE_FEEDBACK) {
                            FeedbackHubScreen(
                                songsState = songsState,
                                selectedSongId = selectedSongId,
                                feedbackState = feedbackState,
                                onSelectSong = viewModel::selectSong,
                                onAddFeedback = { songId, name, channel, reaction, comment, rating, onDone ->
                                    viewModel.addFeedback(
                                        songId = songId,
                                        listenerName = name,
                                        channel = channel,
                                        reaction = reaction,
                                        comment = comment,
                                        rating = rating,
                                        onAdded = onDone
                                    )
                                },
                                onDeleteFeedback = viewModel::deleteFeedback
                            )
                        }

                        composable(
                            route = ROUTE_EDITOR_WITH_ID,
                            arguments = listOf(
                                navArgument("songId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val songId = entry.arguments?.getString("songId")
                            val songs = (songsState as? UiState.Success)?.data ?: emptyList()
                            val editingSong = songId?.let { id -> songs.firstOrNull { it.id == id } }
                            SongEditorScreen(
                                existingSong = editingSong,
                                defaultArtistName = artistProfile?.stageName?.ifBlank { defaultUserName }
                                    ?: defaultUserName,
                                defaultPromoTagline = artistProfile?.defaultShareTagline ?: "",
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onSave = { editingId, title, artist, genre, promo, link, preset, coverUri, audioUri, fileName, duration, status ->
                                    viewModel.saveSong(
                                        editingSongId = editingId,
                                        title = title,
                                        artistName = artist,
                                        genre = genre,
                                        promoMessage = promo,
                                        shareLink = link,
                                        coverPreset = preset,
                                        localCoverUri = coverUri,
                                        localAudioUri = audioUri,
                                        audioFileName = fileName,
                                        durationMs = duration,
                                        status = status,
                                        onSaved = { navController.popBackStack() }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showProfileDialog) {
        ArtistProfileDialog(
            initialProfile = artistProfile,
            defaultName = defaultUserName,
            onDismiss = { showProfileDialog = false },
            onSave = { stageName, bio, tagline, avatarUri ->
                viewModel.saveArtistProfile(
                    stageName = stageName,
                    bio = bio,
                    defaultShareTagline = tagline,
                    avatarUri = avatarUri,
                    onSaved = { showProfileDialog = false }
                )
            }
        )
    }
}
