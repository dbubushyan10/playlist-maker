package ru.course.playlist

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = getSharedPreferences("settings", MODE_PRIVATE)
        setContent {
            var dark by remember { mutableStateOf(settings.getBoolean("dark", false)) }
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                PlaylistHost(viewModel(), dark) {
                    dark = it
                    settings.edit().putBoolean("dark", it).apply()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistHost(model: SearchViewModel, dark: Boolean, changeTheme: (Boolean) -> Unit) {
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
                "Настройки" -> SettingsScreen(dark, changeTheme)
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

@Composable
private fun SettingsScreen(dark: Boolean, changeTheme: (Boolean) -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Тёмная тема", Modifier.weight(1f))
        Switch(checked = dark, onCheckedChange = changeTheme)
    }
    TextButton(onClick = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://practicum.yandex.ru/android-developer/")
        }
        context.startActivity(Intent.createChooser(intent, null))
    }) { Text("Поделиться приложением") }
    TextButton(onClick = {
        val email = Uri.parse("mailto:android@practicum.yandex.ru?subject=Playlist%20Maker")
        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, email)) }
    }) { Text("Написать разработчикам") }
    TextButton(onClick = {
        val url = Uri.parse("https://yandex.ru/legal/practicum_termsofuse/")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
    }) { Text("Пользовательское соглашение") }
}
