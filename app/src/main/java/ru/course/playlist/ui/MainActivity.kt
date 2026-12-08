package ru.course.playlist.ui

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import ru.course.playlist.R
import ru.course.playlist.domain.PlaylistSummary
import ru.course.playlist.domain.Track
import ru.course.playlist.domain.minutes

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PlaylistHost(viewModel()) }
    }
}

private enum class Page(val title: Int) {
    Home(R.string.app_name),
    Search(R.string.search),
    Playlists(R.string.playlists),
    Favorites(R.string.favorites),
    Settings(R.string.settings),
    NewPlaylist(R.string.new_playlist),
    Playlist(R.string.playlist),
    Track(R.string.track)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun PlaylistHost(model: MusicViewModel) {
    var pages by rememberSaveable { mutableStateOf(arrayListOf(Page.Home)) }
    val page = pages.last()
    LaunchedEffect(page) {
        if ((page == Page.Track && model.selectedTrack == null) ||
            (page == Page.Playlist && model.selectedPlaylist == null)
        ) {
            pages = arrayListOf(Page.Home)
        }
    }
    val playlists by model.playlists.collectAsState(initial = emptyList())
    val favorites by model.favorites.collectAsState(initial = emptyList())
    val history by model.history.collectAsState(initial = emptyList())
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    fun open(next: Page) {
        pages = ArrayList(pages + next)
    }

    fun back() {
        if (pages.size > 1) pages = ArrayList(pages.dropLast(1))
    }

    fun show(track: Track) {
        model.selectedTrack = track
        open(Page.Track)
    }

    LaunchedEffect(model.message) {
        model.message?.let {
            snackbar.showSnackbar(context.getString(it))
            model.message = null
        }
    }

    val colors = if (model.dark) {
        darkColorScheme(
            primary = Color(0xFFA8BDFF),
            background = Color(0xFF1A1B22),
            surface = Color(0xFF1A1B22)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF3772E7),
            background = Color.White,
            surface = Color.White
        )
    }
    MaterialTheme(colorScheme = colors) {
        BackHandler(page != Page.Home) { back() }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(page.title)) },
                    navigationIcon = {
                        if (page != Page.Home) TextButton(onClick = { back() }) { Text(stringResource(R.string.back)) }
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                if (page == Page.Playlists) FloatingActionButton(onClick = { open(Page.NewPlaylist) }) {
                    Text(stringResource(R.string.add))
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (page) {
                    Page.Home -> {
                        MenuRow(stringResource(R.string.search), stringResource(R.string.search_symbol)) { open(Page.Search) }
                        MenuRow(stringResource(R.string.playlists), stringResource(R.string.playlists_symbol)) { open(Page.Playlists) }
                        MenuRow(stringResource(R.string.favorites), stringResource(R.string.favorite_symbol)) { open(Page.Favorites) }
                        MenuRow(stringResource(R.string.settings), stringResource(R.string.settings_symbol)) { open(Page.Settings) }
                    }
                    Page.Search -> SearchScreen(model, history, ::show)
                    Page.Settings -> Settings(model)
                    Page.Favorites -> TrackList(favorites, ::show) { model.favorite(it, true) }
                    Page.Playlists -> LazyColumn {
                        items(playlists, key = { it.playlist.id }) { summary ->
                            val playlist = summary.playlist
                            ListItem(
                                headlineContent = { Text(playlist.name) },
                                supportingContent = { Text(stringResource(R.string.track_count, summary.trackCount)) },
                                leadingContent = { Cover(playlist.cover) },
                                modifier = Modifier.combinedClickable(onClick = {
                                    model.selectedPlaylist = playlist
                                    open(Page.Playlist)
                                })
                            )
                        }
                    }
                    Page.NewPlaylist -> NewPlaylist { name, description, cover ->
                        model.create(name, description, cover)
                        back()
                    }
                    Page.Playlist -> model.selectedPlaylist?.let { playlist ->
                        val flow = remember(playlist.id) { model.tracks(playlist.id) }
                        val tracks by flow.collectAsState(initial = emptyList())
                        Cover(playlist.cover, 220)
                        Text(playlist.name, style = MaterialTheme.typography.headlineSmall)
                        if (playlist.description.isNotBlank()) Text(playlist.description)
                        Text(stringResource(R.string.playlist_duration, tracks.size, minutes(tracks.sumOf { it.duration })))
                        TrackList(tracks, ::show) { track -> model.remove(playlist.id, track.id) }
                    }
                    Page.Track -> model.selectedTrack?.let { track ->
                        TrackDetails(
                            track = track, playlists = playlists,
                            favorite = favorites.any { it.id == track.id },
                            onFavorite = { model.favorite(track, it) },
                            onAdd = { model.add(it, track) },
                            onCreate = { open(Page.NewPlaylist) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(title: String, icon: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = { Text(icon, style = MaterialTheme.typography.titleLarge) },
        trailingContent = { Text(stringResource(R.string.forward_symbol), style = MaterialTheme.typography.titleLarge) },
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    )
}

@Composable
private fun SearchScreen(model: MusicViewModel, history: List<String>, show: (Track) -> Unit) {
    OutlinedTextField(
        value = model.query, onValueChange = model::search, singleLine = true,
        placeholder = { Text(stringResource(R.string.search)) }, modifier = Modifier.fillMaxWidth(),
        leadingIcon = { TextButton(onClick = { model.search(model.query) }) { Text(stringResource(R.string.search_symbol)) } },
        trailingIcon = {
            if (model.query.isNotEmpty()) TextButton(onClick = { model.search("") }) { Text(stringResource(R.string.clear_symbol)) }
        }
    )
    when (model.searchState) {
        SearchState.Searching -> CircularProgressIndicator()
        SearchState.Fail -> {
            Text(stringResource(R.string.search_error))
            Button(onClick = { model.search(model.query) }) { Text(stringResource(R.string.retry)) }
        }
        SearchState.Initial -> {
            if (history.isNotEmpty()) {
                Text(stringResource(R.string.search_history))
                history.forEach { term ->
                    TextButton(onClick = { model.search(term) }) { Text(term) }
                }
                TextButton(onClick = model::clearHistory) { Text(stringResource(R.string.clear_history)) }
            }
        }
        SearchState.Success -> {
            if (model.results.isEmpty()) {
                Text(stringResource(R.string.no_results))
            } else {
                TrackList(model.results, onClick = {
                    model.rememberSearch()
                    show(it)
                })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackList(tracks: List<Track>, onClick: (Track) -> Unit, onLongClick: ((Track) -> Unit)? = null) {
    if (tracks.isEmpty()) Text(stringResource(R.string.no_tracks))
    LazyColumn {
        items(tracks, key = { it.id }) { track ->
            ListItem(
                headlineContent = { Text(track.title) },
                supportingContent = { Text(stringResource(R.string.track_subtitle, track.artist, track.durationLabel)) },
                leadingContent = { Cover(track.cover) },
                modifier = Modifier.combinedClickable(
                    onClick = { onClick(track) },
                    onLongClick = onLongClick?.let { action -> { action(track) } }
                )
            )
        }
    }
}

@Composable
private fun Cover(url: String, size: Int = 48) {
    Surface(Modifier.size(size.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Box(contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.cover_placeholder))
            if (url.isNotBlank()) {
                AsyncImage(url, contentDescription = stringResource(R.string.cover), modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
private fun Settings(model: MusicViewModel) {
    val context = LocalContext.current
    val shareText = stringResource(R.string.share_text)
    val email = stringResource(R.string.support_email)
    val subject = stringResource(R.string.support_subject)
    val body = stringResource(R.string.support_body)
    val terms = stringResource(R.string.terms_url)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.dark_theme), Modifier.weight(1f))
        Switch(checked = model.dark, onCheckedChange = model::toggleTheme)
    }
    TextButton(onClick = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }) { Text(stringResource(R.string.share)) }
    TextButton(onClick = {
        val address = Uri.parse("mailto:$email?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}")
        try {
            context.startActivity(Intent(Intent.ACTION_SENDTO, address))
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, R.string.no_email_app, android.widget.Toast.LENGTH_SHORT).show()
        }
    }) { Text(stringResource(R.string.contact)) }
    TextButton(onClick = {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(terms)))
    }) { Text(stringResource(R.string.terms)) }
}

@Composable
private fun NewPlaylist(onSave: (String, String, String) -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var cover by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            cover = uri.toString()
        }
    }
    Cover(cover, 112)
    TextButton(onClick = { picker.launch(arrayOf("image/*")) }) { Text(stringResource(R.string.choose_cover)) }
    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true)
    OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.description)) })
    Button(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), description.trim(), cover) }) {
        Text(stringResource(R.string.create))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackDetails(
    track: Track, playlists: List<PlaylistSummary>, favorite: Boolean,
    onFavorite: (Boolean) -> Unit, onAdd: (Long) -> Unit, onCreate: () -> Unit
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var elapsed by remember { mutableIntStateOf(0) }
    val player = remember(track.id) { MediaPlayer() }
    DisposableEffect(player) {
        if (track.preview.isNotBlank()) {
            player.setOnPreparedListener { ready = true }
            player.setOnCompletionListener {
                playing = false
                elapsed = 0
                it.seekTo(0)
            }
            player.setOnErrorListener { _, _, _ ->
                playing = false
                ready = false
                failed = true
                true
            }
            runCatching {
                player.setDataSource(track.preview)
                player.prepareAsync()
            }.onFailure { failed = true }
        }
        onDispose { player.release() }
    }
    LaunchedEffect(playing) {
        while (playing) {
            elapsed = player.currentPosition
            delay(200)
        }
    }
    Cover(track.cover, 190)
    Text(track.title, style = MaterialTheme.typography.headlineSmall)
    Text(track.artist)
    Text(
        stringResource(
            R.string.track_metadata, track.album.ifBlank { stringResource(R.string.unknown) },
            track.durationLabel, track.year, track.genre, track.country
        )
    )
    Button(enabled = ready, onClick = {
        if (playing) player.pause() else player.start()
        playing = !playing
    }) { Text(stringResource(if (playing) R.string.pause else R.string.play)) }
    Text(if (failed || track.preview.isBlank()) stringResource(R.string.preview_unavailable) else minutes(elapsed))
    IconButton(onClick = { onFavorite(favorite) }) {
        Icon(
            painterResource(if (favorite) R.drawable.favorite_filled else R.drawable.favorite_outline),
            contentDescription = stringResource(if (favorite) R.string.remove_favorite else R.string.add_favorite)
        )
    }
    TextButton(onClick = { choosing = true }) { Text(stringResource(R.string.add_to_playlist)) }
    if (choosing) ModalBottomSheet(onDismissRequest = { choosing = false }) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(stringResource(R.string.choose_playlist), style = MaterialTheme.typography.titleLarge)
            LazyColumn(Modifier.heightIn(max = 240.dp)) {
                items(playlists, key = { it.playlist.id }) { summary ->
                    val playlist = summary.playlist
                    TextButton(onClick = {
                        onAdd(playlist.id)
                        choosing = false
                    }) { Text(playlist.name) }
                }
            }
            TextButton(onClick = {
                choosing = false
                onCreate()
            }) { Text(stringResource(R.string.new_playlist)) }
        }
    }
}
