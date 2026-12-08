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
import androidx.compose.ui.res.stringResource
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
    var page by rememberSaveable { mutableStateOf(R.string.app_name) }
    val home = page == R.string.app_name
    BackHandler(!home) { page = R.string.app_name }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(page)) },
            navigationIcon = {
                if (!home) TextButton(onClick = { page = R.string.app_name }) { Text(stringResource(R.string.back)) }
            }
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (page) {
                R.string.search -> SearchScreen(model)
                R.string.playlists -> Text(stringResource(R.string.no_playlists))
                R.string.settings -> SettingsScreen(dark, changeTheme)
                else -> listOf(R.string.search, R.string.playlists, R.string.settings).forEach { title ->
                    Button(onClick = { page = title }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(title)) }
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
        placeholder = { Text(stringResource(R.string.search)) },
        leadingIcon = { TextButton(onClick = ::submit) { Text(stringResource(R.string.search_symbol)) } },
        trailingIcon = {
            if (query.isNotEmpty()) TextButton(onClick = {
                query = ""
                model.clear()
            }) { Text(stringResource(R.string.clear_symbol)) }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() })
    )

    when (val result = state) {
        SearchState.Initial -> Text(stringResource(R.string.search_hint))
        SearchState.Searching -> CircularProgressIndicator()
        SearchState.Fail -> Text(stringResource(R.string.search_error))
        is SearchState.Success -> {
            if (result.tracks.isEmpty()) Text(stringResource(R.string.no_results))
            LazyColumn {
                items(result.tracks) { track ->
                    TextButton(onClick = { selected = track }) {
                        Text(stringResource(R.string.track_result, track.title, track.artist, track.duration))
                    }
                }
            }
        }
    }
    selected?.let { track ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(track.title) },
            text = { Text(stringResource(R.string.track_details, track.artist, track.duration)) },
            confirmButton = { TextButton(onClick = { selected = null }) { Text(stringResource(R.string.close)) } }
        )
    }
}

@Composable
private fun SettingsScreen(dark: Boolean, changeTheme: (Boolean) -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.dark_theme), Modifier.weight(1f))
        Switch(checked = dark, onCheckedChange = changeTheme)
    }
    TextButton(onClick = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, context.getString(R.string.share_url))
        }
        context.startActivity(Intent.createChooser(intent, null))
    }) { Text(stringResource(R.string.share)) }
    TextButton(onClick = {
        val address = context.getString(R.string.support_email)
        val subject = Uri.encode(context.getString(R.string.support_subject))
        val body = Uri.encode(context.getString(R.string.support_body))
        val email = Uri.parse("mailto:$address?subject=$subject&body=$body")
        runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, email)) }
    }) { Text(stringResource(R.string.contact)) }
    TextButton(onClick = {
        val url = Uri.parse(context.getString(R.string.terms_url))
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
    }) { Text(stringResource(R.string.terms)) }
}
