package ru.course.playlist.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import ru.course.playlist.R
import ru.course.playlist.data.ItunesClient
import ru.course.playlist.data.MusicDatabase
import ru.course.playlist.data.MusicRepository
import ru.course.playlist.data.TracksRepositoryImpl
import ru.course.playlist.data.migration1To2
import ru.course.playlist.domain.Playlist
import ru.course.playlist.domain.Track
import ru.course.playlist.domain.TracksRepository

private val Context.searchStore by preferencesDataStore(name = "search")

enum class SearchState { Initial, Searching, Success, Fail }

class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("settings", 0)
    private val database = Room.databaseBuilder(application, MusicDatabase::class.java, "music.db")
        .addMigrations(migration1To2).build()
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
    var message by mutableStateOf<Int?>(null)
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
        message = if (repository.add(playlistId, track)) R.string.track_added else R.string.track_already_added
    }

    private fun save(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = R.string.save_error
            }
        }
    }
}
