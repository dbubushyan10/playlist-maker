package ru.course.playlist

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { PlaylistHost(viewModel()) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistHost(model: SearchViewModel) {
    var page by rememberSaveable { mutableStateOf("Playlist Maker") }
    val home = page == "Playlist Maker"
    BackHandler(!home) { page = "Playlist Maker" }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(page) },
            navigationIcon = {
                if (!home) TextButton(onClick = { page = "Playlist Maker" }) { Text("Назад") }
            }
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (page) {
                "Поиск" -> SearchScreen(model)
                "Плейлисты" -> Text("Плейлистов пока нет")
                "Настройки" -> Text("Настройки Playlist Maker")
                else -> listOf("Поиск", "Плейлисты", "Настройки").forEach { title ->
                    Button(onClick = { page = title }, modifier = Modifier.fillMaxWidth()) { Text(title) }
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(model: SearchViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    val state by model.state.collectAsState()
    val focus = LocalFocusManager.current
    var selected by remember { mutableStateOf<Track?>(null) }

    fun submit() {
        focus.clearFocus()
        model.search(query)
    }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("Поиск") },
        leadingIcon = { TextButton(onClick = ::submit) { Text("⌕") } },
        trailingIcon = {
            if (query.isNotEmpty()) TextButton(onClick = {
                query = ""
                model.clear()
            }) { Text("×") }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() })
    )

    when (val result = state) {
        SearchState.Initial -> Text("Введите название трека или исполнителя")
        SearchState.Searching -> CircularProgressIndicator()
        SearchState.Fail -> Text("Не удалось выполнить поиск")
        is SearchState.Success -> {
            if (result.tracks.isEmpty()) Text("Ничего не найдено")
            LazyColumn {
                items(result.tracks) { track ->
                    TextButton(onClick = { selected = track }) {
                        Text("${track.title} · ${track.artist} · ${track.duration}")
                    }
                }
            }
        }
    }
    selected?.let { track ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(track.title) },
            text = { Text("${track.artist} · ${track.duration}") },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Закрыть") } }
        )
    }
}
