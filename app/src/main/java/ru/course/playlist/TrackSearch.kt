package ru.course.playlist

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

interface NetworkClient {
    suspend fun search(query: String): List<Track>
}

interface TracksRepository {
    suspend fun search(query: String): List<Track>
}

class TracksRepositoryImpl(private val client: NetworkClient) : TracksRepository {
    override suspend fun search(query: String) = client.search(query)
}

class ItunesClient : NetworkClient {
    override suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
        val term = URLEncoder.encode(query, "UTF-8")
        val connection = URL("https://itunes.apple.com/search?entity=song&limit=35&term=$term")
            .openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        try {
            val result = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            val items = result.getJSONArray("results")
            List(items.length()) { index ->
                val item = items.getJSONObject(index)
                Track(
                    item.getLong("trackId"), item.optString("trackName"), item.optString("artistName"),
                    item.optString("collectionName"), item.optInt("trackTimeMillis"),
                    item.optString("artworkUrl100"), item.optString("previewUrl"),
                    item.optString("primaryGenreName"), item.optString("releaseDate").take(4),
                    item.optString("country")
                )
            }
        } finally {
            connection.disconnect()
        }
    }
}
