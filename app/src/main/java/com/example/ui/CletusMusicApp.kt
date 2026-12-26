package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.Song
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.MiniPlayer
import com.example.ui.components.SongDetailsDialog
import com.example.ui.screens.AlbumDetailScreen
import com.example.ui.screens.AlbumsScreen
import com.example.ui.screens.ArtistDetailScreen
import com.example.ui.screens.ArtistsScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SongsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.CletusMusicTheme
import com.example.ui.theme.CletusThemeExtras
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val SONGS = "songs"
    const val ALBUMS = "albums"
    const val ARTISTS = "artists"
    const val PLAYLISTS = "playlists"
    const val FAVOURITES = "favourites"
    const val SETTINGS = "settings"
    const val EQUALIZER = "equalizer"
    const val ALBUM_DETAIL = "album_detail/{albumKey}"
    const val ARTIST_DETAIL = "artist_detail/{artistName}"
    const val PLAYLIST_DETAIL = "playlist_detail/{playlistId}"

    fun albumDetail(key: String) = "album_detail/${Uri.encode(key)}"
    fun artistDetail(name: String) = "artist_detail/${Uri.encode(name)}"
    fun playlistDetail(id: Long) = "playlist_detail/$id"
}

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val allMainDestinations = listOf(
    NavDestination(Routes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    NavDestination(Routes.SONGS, "Songs", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
    NavDestination(Routes.ALBUMS, "Albums", Icons.Filled.Album, Icons.Outlined.Album),
    NavDestination(Routes.ARTISTS, "Artists", Icons.Filled.Person, Icons.Outlined.Person),
    NavDestination(Routes.PLAYLISTS, "Playlists", Icons.AutoMirrored.Filled.QueueMusic, Icons.AutoMirrored.Filled.QueueMusic),
    NavDestination(Routes.FAVOURITES, "Favourites", Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder),
    NavDestination(Routes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
)

private val compactBottomDestinations = listOf(
    allMainDestinations[0], // Home
    allMainDestinations[1], // Songs
    allMainDestinations[4], // Playlists
    allMainDestinations[5], // Favourites
    allMainDestinations[6], // Settings
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CletusMusicApp(
    viewModel: MainViewModel,
    openPlayerTrigger: Int,
    externalAudioUri: Uri?,
    onExternalAudioHandled: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val themeState by viewModel.themeState.collectAsStateWithLifecycle()
    val autoResume by viewModel.autoResume.collectAsStateWithLifecycle()
    val allSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    val filteredSongs by viewModel.filteredSortedSongs.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayed.collectAsStateWithLifecycle()
    val statsMap by viewModel.statsMap.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val eqState by viewModel.eqState.collectAsStateWithLifecycle()

    var showSplash by remember { mutableStateOf(true) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var addToPlaylistTarget by remember { mutableStateOf<Song?>(null) }
    var detailsTarget by remember { mutableStateOf<Song?>(null) }

    // Permissions helper
    val requiredAudioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permissionsToRequest = remember {
        buildList {
            add(requiredAudioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val granted = results[requiredAudioPermission] == true
        viewModel.onPermissionUpdated(granted, triggerScan = true)
    }

    // Check existing permission on first composition
    LaunchedEffect(Unit) {
        val alreadyGranted = ContextCompat.checkSelfPermission(context, requiredAudioPermission) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionUpdated(alreadyGranted, triggerScan = alreadyGranted)
    }

    // Handle notification tap to open Now Playing
    LaunchedEffect(openPlayerTrigger) {
        if (openPlayerTrigger > 0 && playbackState.currentSong != null) {
            showNowPlaying = true
        }
    }

    // Handle external VIEW audio intent
    LaunchedEffect(externalAudioUri) {
        if (externalAudioUri != null) {
            viewModel.openExternalAudioUri(externalAudioUri)
            showNowPlaying = true
            onExternalAudioHandled()
        }
    }

    // Toast/Snackbar messages
    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // SAF Import Launchers
    val importFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importAudioFiles(uris)
    }

    val importFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) viewModel.importAudioFolder(treeUri)
    }

    val requestAudioPermissions: () -> Unit = {
        permissionLauncher.launch(permissionsToRequest)
    }
    val launchImportFiles: () -> Unit = {
        importFilesLauncher.launch(arrayOf("audio/*"))
    }
    val launchImportFolder: () -> Unit = {
        importFolderLauncher.launch(null)
    }

    CletusMusicTheme(
        themeMode = themeState.themeMode,
        accentPalette = themeState.accentPalette,
    ) {
        val colors = CletusThemeExtras.colors
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME

        val isTopLevel = allMainDestinations.any { it.route == currentRoute } || currentRoute == Routes.EQUALIZER

        val screenTitle = when {
            currentRoute == Routes.HOME -> "Cletus Music"
            currentRoute == Routes.SONGS -> "Songs"
            currentRoute == Routes.ALBUMS -> "Albums"
            currentRoute == Routes.ARTISTS -> "Artists"
            currentRoute == Routes.PLAYLISTS -> "Playlists"
            currentRoute == Routes.FAVOURITES -> "Favourites"
            currentRoute == Routes.SETTINGS -> "Settings"
            currentRoute == Routes.EQUALIZER -> "Equalizer"
            currentRoute.startsWith("album_detail") -> "Album"
            currentRoute.startsWith("artist_detail") -> "Artist"
            currentRoute.startsWith("playlist_detail") -> "Playlist"
            else -> "Cletus Music"
        }

        val navigateTopLevel: (String) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(Routes.HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        // Global dialogs
        addToPlaylistTarget?.let { song ->
            AddToPlaylistDialog(
                song = song,
                playlists = playlists,
                onDismiss = { addToPlaylistTarget = null },
                onSelectPlaylist = { pl -> viewModel.addSongToPlaylist(pl.id, pl.name, song.id) },
                onCreateNew = { name -> viewModel.createPlaylist(name, initialSongId = song.id) },
            )
        }

        detailsTarget?.let { song ->
            SongDetailsDialog(
                song = song,
                playCount = statsMap[song.id]?.playCount ?: 0,
                onDismiss = { detailsTarget = null },
            )
        }

        Box(modifier = Modifier.fillMaxSize().background(colors.subtleSurfaceGradient)) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isExpanded = maxWidth >= 700.dp

                val mainScaffold: @Composable () -> Unit = {
                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                                title = {
                                    Text(
                                        text = screenTitle,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                navigationIcon = {
                                    if (!isTopLevel) {
                                        IconButton(onClick = { navController.popBackStack() }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                        }
                                    } else if (!isExpanded) {
                                        IconButton(
                                            onClick = { scope.launch { drawerState.open() } },
                                            modifier = Modifier.testTag("drawer_menu_button"),
                                        ) {
                                            Icon(Icons.Filled.Menu, contentDescription = "Open menu")
                                        }
                                    }
                                },
                                actions = {
                                    if (currentRoute != Routes.EQUALIZER) {
                                        IconButton(
                                            onClick = { navigateTopLevel(Routes.EQUALIZER) },
                                            modifier = Modifier.testTag("topbar_eq_button"),
                                        ) {
                                            Icon(
                                                Icons.Filled.GraphicEq,
                                                contentDescription = "Equalizer",
                                                tint = if (eqState.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                },
                            )
                        },
                        bottomBar = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                MiniPlayer(
                                    playbackState = playbackState,
                                    onExpand = { showNowPlaying = true },
                                    onTogglePlayPause = { viewModel.playback.togglePlayPause() },
                                    onPrevious = { viewModel.playback.seekToPrevious() },
                                    onNext = { viewModel.playback.seekToNext() },
                                )
                                if (!isExpanded) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
                                        tonalElevation = 4.dp,
                                    ) {
                                        compactBottomDestinations.forEach { dest ->
                                            val selected = currentRoute == dest.route
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { navigateTopLevel(dest.route) },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                        contentDescription = dest.label,
                                                    )
                                                },
                                                label = { Text(dest.label, maxLines = 1) },
                                                modifier = Modifier.testTag("bottom_nav_${dest.route}"),
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    ) { innerPadding ->
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (isExpanded) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
                                    modifier = Modifier.fillMaxHeight(),
                                ) {
                                    Spacer(Modifier.height(12.dp))
                                    allMainDestinations.forEach { dest ->
                                        val selected = currentRoute == dest.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateTopLevel(dest.route) },
                                            icon = {
                                                Icon(
                                                    if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = dest.label,
                                                )
                                            },
                                            label = { Text(dest.label) },
                                        )
                                    }
                                    NavigationRailItem(
                                        selected = currentRoute == Routes.EQUALIZER,
                                        onClick = { navigateTopLevel(Routes.EQUALIZER) },
                                        icon = { Icon(Icons.Filled.GraphicEq, contentDescription = "Equalizer") },
                                        label = { Text("EQ") },
                                    )
                                }
                            }

                            NavHost(
                                navController = navController,
                                startDestination = Routes.HOME,
                                modifier = Modifier.weight(1f),
                            ) {
                                composable(Routes.HOME) {
                                    HomeScreen(
                                        allSongs = allSongs,
                                        recentlyPlayed = recentlyPlayed,
                                        mostPlayed = mostPlayed,
                                        favorites = favorites,
                                        playlists = playlists,
                                        favoriteIds = favoriteIds,
                                        statsMap = statsMap,
                                        playbackState = playbackState,
                                        hasAudioPermission = hasAudioPermission,
                                        isScanning = isScanning,
                                        onRequestPermission = requestAudioPermissions,
                                        onRescan = { viewModel.rescanLibrary(silent = false) },
                                        onImportFiles = launchImportFiles,
                                        onImportFolder = launchImportFolder,
                                        onPlaySong = { song, q -> viewModel.playSong(song, q) },
                                        onShuffleAll = { viewModel.shuffleAndPlay(allSongs) },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onPlayNext = viewModel::playNext,
                                        onAddToQueue = viewModel::addToQueue,
                                        onAddToPlaylist = { addToPlaylistTarget = it },
                                        onShowDetails = { detailsTarget = it },
                                        onOpenAlbums = { navigateTopLevel(Routes.ALBUMS) },
                                        onOpenArtists = { navigateTopLevel(Routes.ARTISTS) },
                                        onOpenPlaylists = { navigateTopLevel(Routes.PLAYLISTS) },
                                        onOpenFavorites = { navigateTopLevel(Routes.FAVOURITES) },
                                        onOpenEqualizer = { navigateTopLevel(Routes.EQUALIZER) },
                                        onOpenSettings = { navigateTopLevel(Routes.SETTINGS) },
                                        onOpenPlaylist = { id -> navController.navigate(Routes.playlistDetail(id)) },
                                        onOpenNowPlaying = { showNowPlaying = true },
                                        contentPadding = innerPadding,
                                    )
                                }

                                composable(Routes.SONGS) {
                                    SongsScreen(
                                        songs = filteredSongs,
                                        searchQuery = searchQuery,
                                        sortOrder = themeState.sortOrder,
                                        favoriteIds = favoriteIds,
                                        playbackState = playbackState,
                                        isScanning = isScanning,
                                        hasAudioPermission = hasAudioPermission,
                                        onSearchChange = viewModel::updateSearchQuery,
                                        onSortChange = viewModel::setSortOrder,
                                        onPlaySong = { song, q -> viewModel.playSong(song, q) },
                                        onPlayAll = { filteredSongs.firstOrNull()?.let { viewModel.playSong(it, filteredSongs) } },
                                        onShuffleAll = { viewModel.shuffleAndPlay(filteredSongs) },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onPlayNext = viewModel::playNext,
                                        onAddToQueue = viewModel::addToQueue,
                                        onAddToPlaylist = { addToPlaylistTarget = it },
                                        onShowDetails = { detailsTarget = it },
                                        onImportFiles = launchImportFiles,
                                        onImportFolder = launchImportFolder,
                                        onRescan = { viewModel.rescanLibrary(silent = false) },
                                        onRequestPermission = requestAudioPermissions,
                                        contentPadding = innerPadding,
                                    )
                                }

                                composable(Routes.ALBUMS) {
                                    AlbumsScreen(
                                        albums = albums,
                                        onAlbumClick = { album -> navController.navigate(Routes.albumDetail(album.key)) },
                                        contentPadding = innerPadding,
                                    )
                                }

                                composable(
                                    route = Routes.ALBUM_DETAIL,
                                    arguments = listOf(navArgument("albumKey") { type = NavType.StringType }),
                                ) { entry ->
                                    val key = Uri.decode(entry.arguments?.getString("albumKey").orEmpty())
                                    val album = albums.firstOrNull { it.key == key }
                                    if (album != null) {
                                        AlbumDetailScreen(
                                            album = album,
                                            favoriteIds = favoriteIds,
                                            playbackState = playbackState,
                                            onPlaySong = { song, q -> viewModel.playSong(song, q) },
                                            onShuffleAll = { viewModel.shuffleAndPlay(album.songs) },
                                            onToggleFavorite = viewModel::toggleFavorite,
                                            onPlayNext = viewModel::playNext,
                                            onAddToQueue = viewModel::addToQueue,
                                            onAddToPlaylist = { addToPlaylistTarget = it },
                                            onShowDetails = { detailsTarget = it },
                                            contentPadding = innerPadding,
                                        )
                                    }
                                }

                                composable(Routes.ARTISTS) {
                                    ArtistsScreen(
                                        artists = artists,
                                        onArtistClick = { artist -> navController.navigate(Routes.artistDetail(artist.name)) },
                                        contentPadding = innerPadding,
                                    )
                                }

                                composable(
                                    route = Routes.ARTIST_DETAIL,
                                    arguments = listOf(navArgument("artistName") { type = NavType.StringType }),
                                ) { entry ->
                                    val name = Uri.decode(entry.arguments?.getString("artistName").orEmpty())
                                    val artist = artists.firstOrNull { it.name == name }
                                    if (artist != null) {
                                        ArtistDetailScreen(
                                            artist = artist,
                                            favoriteIds = favoriteIds,
                                            playbackState = playbackState,
                                            onPlaySong = { song, q -> viewModel.playSong(song, q) },
                                            onShuffleAll = { viewModel.shuffleAndPlay(artist.songs) },
                                            onToggleFavorite = viewModel::toggleFavorite,
                                            onPlayNext = viewModel::playNext,
                                            onAddToQueue = viewModel::addToQueue,
                                            onAddToPlaylist = { addToPlaylistTarget = it },
                                            onShowDetails = { detailsTarget = it },
                                            contentPadding = innerPadding,
                                        )
                                    }
                                }

                                composable(Routes.PLAYLISTS) {
                                    PlaylistsScreen(
                                        playlists = playlists,
                                        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                        onRenamePlaylist = viewModel::renamePlaylist,
                                        onDeletePlaylist = viewModel::deletePlaylist,
                                        onOpenPlaylist = { pl -> navController.navigate(Routes.playlistDetail(pl.id)) },
                                        onPlayPlaylist = { pl -> pl.songs.firstOrNull()?.let { viewModel.playSong(it, pl.songs) } },
                                        contentPadding = innerPadding,
                                    )
                                }

                                composable(
                                    route = Routes.PLAYLIST_DETAIL,
                                    arguments = listOf(navArgument("playlistId") { type = NavType.LongType }),
                                ) { entry ->
                                    val id = entry.arguments?.getLong("playlistId") ?: -1L
                                    val playlist = playlists.firstOrNull { it.id == id }
                                    if (playlist != null) {
                                        PlaylistDetailScreen(
                                            playlist = playlist,
                                            allSongs = allSongs,
                                            favoriteIds = favoriteIds,
                                            playbackState = playbackState,
                                            onPlaySong = { song, q -> viewModel.playSong(song, q) },
                                            onShuffleAll = { viewModel.shuffleAndPlay(playlist.songs) },
                                            onToggleFavorite = viewModel::toggleFavorite,
                                            onPlayNext = viewModel::playNext,
                                            onAddToQueue = viewModel::addToQueue,
                                            onAddToPlaylist = { addToPlaylistTarget = it },
                                            onShowDetails = { detailsTarget = it },
                                            onAddSongToThisPlaylist = { song -> viewModel.addSongToPlaylist(playlist.id, playlist.name, song.id) },
                                            onRemoveSong = { song -> viewModel.removeSongFromPlaylist(playlist.id, song.id) },
                                            onRenamePlaylist = { newName -> viewModel.renamePlaylist(playlist.id, newName) },
                                            onDeletePlaylist = {
                                                viewModel.deletePlaylist(playlist.id, playlist.name)
                                                navController.popBackStack()
                                            },
                                            contentPadding = innerPadding,
                                        )
                                    }
                                }

                                composable(Routes.FAVOURITES) {
                                    FavoritesScreen(
                                        favorites = favorites,
                                        recentlyPlayed = recentlyPlayed,
                                        mostPlayed = mostPlayed,
                                        favoriteIds = favoriteIds,
                                        statsMap = statsMap,
                                        playbackState = playbackState,
                                        onPlaySong = { song, q -> viewModel.playSong(song, q) },
                                        onShuffleSongs = { list -> viewModel.shuffleAndPlay(list) },
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onPlayNext = viewModel::playNext,
                                        onAddToQueue = viewModel::addToQueue,
                                        onAddToPlaylist = { addToPlaylistTarget = it },
                                        onShowDetails = { detailsTarget = it },
                                        contentPadding = innerPadding,
                                    )
                                }

                                composable(Routes.EQUALIZER) {
                                    EqualizerScreen(
                                        eqState = eqState,
                                        onToggleEnabled = viewModel::setEqEnabled,
                                        onSelectPreset = viewModel::selectEqPreset,
                                        onBandLevelChange = viewModel::setEqBandLevel,
                                        onBassBoostChange = viewModel::setBassBoost,
                                        onTrebleChange = viewModel::setTrebleGain,
                                        onVirtualizerChange = viewModel::setVirtualizer,
                                        onReset = viewModel::resetEq,
                                        contentPadding = innerPadding,
                                    )
                                }

                                composable(Routes.SETTINGS) {
                                    SettingsScreen(
                                        themeMode = themeState.themeMode,
                                        accentPalette = themeState.accentPalette,
                                        autoResume = autoResume,
                                        songCount = allSongs.size,
                                        playlistCount = playlists.size,
                                        hasAudioPermission = hasAudioPermission,
                                        onThemeModeChange = viewModel::setThemeMode,
                                        onAccentPaletteChange = viewModel::setAccentPalette,
                                        onAutoResumeChange = viewModel::setAutoResume,
                                        onRescan = { viewModel.rescanLibrary(silent = false) },
                                        onRequestPermission = requestAudioPermissions,
                                        onImportFiles = launchImportFiles,
                                        onImportFolder = launchImportFolder,
                                        onOpenEqualizer = { navigateTopLevel(Routes.EQUALIZER) },
                                        onClearHistory = viewModel::clearHistory,
                                        contentPadding = innerPadding,
                                    )
                                }
                            }
                        }
                    }
                }

                if (isExpanded) {
                    mainScaffold()
                } else {
                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        drawerContent = {
                            ModalDrawerSheet(
                                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.width(290.dp),
                            ) {
                                Spacer(Modifier.height(20.dp))
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AsyncImage(
                                        model = R.drawable.ic_cletus_logo,
                                        contentDescription = "Logo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text("Cletus Music", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        Text("Offline Audio Player", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                allMainDestinations.forEach { dest ->
                                    val selected = currentRoute == dest.route
                                    NavigationDrawerItem(
                                        label = { Text(dest.label) },
                                        selected = selected,
                                        onClick = {
                                            scope.launch { drawerState.close() }
                                            navigateTopLevel(dest.route)
                                        },
                                        icon = {
                                            Icon(
                                                if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = null,
                                            )
                                        },
                                        modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                NavigationDrawerItem(
                                    label = { Text("Equalizer") },
                                    selected = currentRoute == Routes.EQUALIZER,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        navigateTopLevel(Routes.EQUALIZER)
                                    },
                                    icon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
                                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding),
                                )
                            }
                        },
                    ) {
                        mainScaffold()
                    }
                }
            }

            // Full-Screen Now Playing Sheet
            AnimatedVisibility(
                visible = showNowPlaying,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            ) {
                BackHandler { showNowPlaying = false }
                NowPlayingScreen(
                    playbackState = playbackState,
                    isFavorite = playbackState.currentSong?.id in favoriteIds,
                    onClose = { showNowPlaying = false },
                    onTogglePlayPause = { viewModel.playback.togglePlayPause() },
                    onPrevious = { viewModel.playback.seekToPrevious() },
                    onNext = { viewModel.playback.seekToNext() },
                    onSeekTo = { viewModel.playback.seekTo(it) },
                    onToggleShuffle = { viewModel.playback.toggleShuffle() },
                    onCycleRepeat = { viewModel.playback.cycleRepeatMode() },
                    onVolumeChange = { viewModel.playback.setVolumeFraction(it) },
                    onRefreshVolume = { viewModel.playback.refreshVolume() },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onAddToPlaylist = { addToPlaylistTarget = it },
                    onOpenEqualizer = {
                        showNowPlaying = false
                        navigateTopLevel(Routes.EQUALIZER)
                    },
                    onSelectSleepTimer = viewModel::setSleepTimer,
                    onQueueItemClick = { idx -> viewModel.playback.playQueueItemAt(idx) },
                    onMoveQueueItem = { from, to -> viewModel.playback.moveQueueItem(from, to) },
                    onRemoveQueueItem = { idx -> viewModel.playback.removeFromQueue(idx) },
                )
            }

            // Animated Splash Overlay
            AnimatedVisibility(
                visible = showSplash,
                exit = fadeOut(),
            ) {
                SplashScreen(onFinished = { showSplash = false })
            }
        }
    }
}
