package ru.course.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SearchState {
    data object Initial : SearchState
    data object Searching : SearchState
    data class Success(val tracks: List<Track>) : SearchState
    data object Fail : SearchState
}

class SearchViewModel : ViewModel() {
    private val repository: TracksRepository = TracksRepositoryImpl(Storage())
    private val currentState = MutableStateFlow<SearchState>(SearchState.Initial)
    val state = currentState.asStateFlow()
    private var job: Job? = null

    fun search(query: String) {
        clear()
        if (query.isBlank()) return
        job = viewModelScope.launch {
            currentState.value = SearchState.Searching
            try {
                delay(250)
                currentState.value = SearchState.Success(repository.search(query))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                currentState.value = SearchState.Fail
            }
        }
    }

    fun clear() {
        job?.cancel()
        currentState.value = SearchState.Initial
    }
}
