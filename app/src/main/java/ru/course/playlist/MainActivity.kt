package ru.course.playlist

import android.app.Application
import android.content.Context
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
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PlaylistHost(viewModel()) }
    }
}

private val Context.searchStore by preferencesDataStore(name = "search")

enum class SearchState { Initial, Searching, Success, Fail }

class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("settings", 0)
    private val database = Room.databaseBuilder(application, MusicDatabase::class.java, "music.db").build()
    private val repository = MusicRepository(database)
    private val tracksRepository: TracksRepository = TracksRepositoryImpl(ItunesClient())
    val playlists = repository.playlists
    val favorites = repository.favorites
    var query by mutableStateOf("")
        private set
    var results by mutableStateOf(emptyList<Track>())
        private set
    private val searchStore = application.searchStore
    private val historyKey = stringPreferencesKey("history")
    val history = searchStore.data.map { preferences ->
        preferences[historyKey].orEmpty().lines().filter(String::isNotBlank)
    }
    var searchState by mutableStateOf(SearchState.Initial)
        private set
    var message by mutableStateOf("")
    var dark by mutableStateOf(preferences.getBoolean("dark", false))
        private set
    var selectedTrack by mutableStateOf<Track?>(null)
    var selectedPlaylist by mutableStateOf<Playlist?>(null)
    private var searchJob: Job? = null

    fun search(text: String) {
        query = text
        searchJob?.cancel()
        results = emptyList()
        if (text.isBlank()) {
            searchState = SearchState.Initial
            return
        }
        searchState = SearchState.Searching
        searchJob = viewModelScope.launch {
            delay(400)
            try {
                results = tracksRepository.search(text.trim())
                searchState = SearchState.Success
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                searchState = SearchState.Fail
            }
        }
    }

    fun rememberSearch() {
        val term = query.trim()
        if (term.isEmpty()) return
        save {
            searchStore.edit { preferences ->
                val previous = preferences[historyKey].orEmpty().lines().filter(String::isNotBlank)
                preferences[historyKey] = (listOf(term) + previous.filterNot { it == term })
                    .take(10).joinToString("\n")
            }
        }
    }

    fun clearHistory() = save {
        searchStore.edit { it.remove(historyKey) }
    }

    fun toggleTheme(enabled: Boolean) {
        dark = enabled
        preferences.edit().putBoolean("dark", dark).apply()
    }

    fun tracks(id: Long) = repository.tracks(id)
    fun remove(playlistId: Long, trackId: Long) = save { repository.remove(playlistId, trackId) }
    fun favorite(track: Track, isFavorite: Boolean) = save { repository.toggleFavorite(track, isFavorite) }
    fun create(name: String, description: String, cover: String) = save {
        repository.create(name, description, cover)
    }
    fun add(playlistId: Long, track: Track) = save {
        message = if (repository.add(playlistId, track)) "Трек добавлен" else "Трек уже есть в плейлисте"
    }

    private fun save(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = "Не удалось сохранить изменения"
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun PlaylistHost(model: MusicViewModel) {
    var pages by rememberSaveable { mutableStateOf(arrayListOf("Главная")) }
    val page = pages.last()
    LaunchedEffect(page) {
        if ((page == "Трек" && model.selectedTrack == null) ||
            (page == "Плейлист" && model.selectedPlaylist == null)
        ) {
            pages = arrayListOf("Главная")
        }
    }
    val playlists by model.playlists.collectAsState(initial = emptyList())
    val favorites by model.favorites.collectAsState(initial = emptyList())
    val history by model.history.collectAsState(initial = emptyList())
    val snackbar = remember { SnackbarHostState() }

    fun open(next: String) {
        pages = ArrayList(pages + next)
    }

    fun back() {
        if (pages.size > 1) pages = ArrayList(pages.dropLast(1))
    }

    fun show(track: Track) {
        model.selectedTrack = track
        open("Трек")
    }

    LaunchedEffect(model.message) {
        if (model.message.isNotEmpty()) {
            snackbar.showSnackbar(model.message)
            model.message = ""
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
        BackHandler(page != "Главная") { back() }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (page == "Главная") "Playlist Maker" else page) },
                    navigationIcon = {
                        if (page != "Главная") TextButton(onClick = { back() }) { Text(stringResource(R.string.back)) }
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                if (page == "Плейлисты") FloatingActionButton(onClick = { open("Новый плейлист") }) {
                    Text(stringResource(R.string.add))
                }
            }
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (page) {
                    "Главная" -> {
                        MenuRow("Поиск", "⌕") { open("Поиск") }
                        MenuRow("Плейлисты", "♫") { open("Плейлисты") }
                        MenuRow("Избранное", "♡") { open("Избранное") }
                        MenuRow("Настройки", "⚙") { open("Настройки") }
                    }
                    "Поиск" -> SearchScreen(model, history, ::show)
                    "Настройки" -> Settings(model)
                    "Избранное" -> TrackList(favorites, ::show) { model.favorite(it, true) }
                    "Плейлисты" -> LazyColumn {
                        items(playlists, key = { it.playlist.id }) { summary ->
                            val playlist = summary.playlist
                            ListItem(
                                headlineContent = { Text(playlist.name) },
                                supportingContent = { Text("Треков: ${summary.trackCount}") },
                                leadingContent = { Cover(playlist.cover) },
                                modifier = Modifier.combinedClickable(onClick = {
                                    model.selectedPlaylist = playlist
                                    open("Плейлист")
                                })
                            )
                        }
                    }
                    "Новый плейлист" -> NewPlaylist { name, description, cover ->
                        model.create(name, description, cover)
                        back()
                    }
                    "Плейлист" -> model.selectedPlaylist?.let { playlist ->
                        val flow = remember(playlist.id) { model.tracks(playlist.id) }
                        val tracks by flow.collectAsState(initial = emptyList())
                        Cover(playlist.cover, 220)
                        Text(playlist.name, style = MaterialTheme.typography.headlineSmall)
                        if (playlist.description.isNotBlank()) Text(playlist.description)
                        Text("Треков: ${tracks.size} · ${minutes(tracks.sumOf { it.duration })}")
                        TrackList(tracks, ::show) { track -> model.remove(playlist.id, track.id) }
                    }
                    "Трек" -> model.selectedTrack?.let { track ->
                        TrackDetails(
                            track = track, playlists = playlists,
                            favorite = favorites.any { it.id == track.id },
                            onFavorite = { model.favorite(track, it) },
                            onAdd = { model.add(it, track) },
                            onCreate = { open("Новый плейлист") }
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
        trailingContent = { Text("›", style = MaterialTheme.typography.titleLarge) },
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
                supportingContent = { Text("${track.artist} · ${minutes(track.duration)}") },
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
                AsyncImage(url, contentDescription = "Обложка", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
private fun Settings(model: MusicViewModel) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.dark_theme), Modifier.weight(1f))
        Switch(checked = model.dark, onCheckedChange = model::toggleTheme)
    }
    TextButton(onClick = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://practicum.yandex.ru/android-developer/")
        }
        context.startActivity(Intent.createChooser(intent, null))
    }) { Text(stringResource(R.string.share)) }
    TextButton(onClick = {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:android@practicum.yandex.ru?subject=Playlist%20Maker&body=Здравствуйте!"))
        if (intent.resolveActivity(context.packageManager) != null) context.startActivity(intent)
    }) { Text(stringResource(R.string.contact)) }
    TextButton(onClick = {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://yandex.ru/legal/practicum_termsofuse/")))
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
    Text("Альбом: ${track.album.ifBlank { "—" }}\nДлительность: ${minutes(track.duration)}\nГод: ${track.year}\nЖанр: ${track.genre}\nСтрана: ${track.country}")
    Button(enabled = ready, onClick = {
        if (playing) player.pause() else player.start()
        playing = !playing
    }) { Text(if (playing) "Пауза" else "Воспроизвести") }
    Text(if (failed || track.preview.isBlank()) "Фрагмент недоступен" else minutes(elapsed))
    TextButton(onClick = { onFavorite(favorite) }) {
        Text(if (favorite) "Убрать из избранного" else "В избранное")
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

private fun minutes(milliseconds: Int): String {
    val seconds = milliseconds / 1000
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}
