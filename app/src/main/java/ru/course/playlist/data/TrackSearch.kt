package ru.course.playlist.data

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import ru.course.playlist.domain.Track
import ru.course.playlist.domain.TracksRepository
import ru.course.playlist.domain.minutes

data class TrackDto(
    val trackId: Long,
    val trackName: String,
    val artistName: String,
    val collectionName: String,
    val trackTimeMillis: Int,
    val artworkUrl: String,
    val previewUrl: String,
    val genre: String,
    val releaseDate: String,
    val country: String
)

interface NetworkClient {
    suspend fun search(query: String): List<TrackDto>
}

class TracksRepositoryImpl(private val client: NetworkClient) : TracksRepository {
    override suspend fun search(query: String): List<Track> = client.search(query).map { dto ->
        Track(
            dto.trackId, dto.trackName, dto.artistName, dto.collectionName, dto.trackTimeMillis,
            dto.artworkUrl, dto.previewUrl, dto.genre, dto.releaseDate.take(4), dto.country,
            minutes(dto.trackTimeMillis)
        )
    }
}

class ItunesClient : NetworkClient {
    private val client = OkHttpClient.Builder()
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    override suspend fun search(query: String): List<TrackDto> = suspendCancellableCoroutine { result ->
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("entity", "song")
            .addQueryParameter("limit", "35")
            .addQueryParameter("term", query)
            .build()
        val call = client.newCall(Request.Builder().url(url).build())
        result.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                result.resumeWith(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                result.resumeWith(runCatching {
                    response.use {
                        if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
                        val items = JSONObject(it.body?.string().orEmpty()).getJSONArray("results")
                        List(items.length()) { index ->
                            val item = items.getJSONObject(index)
                            TrackDto(
                                item.getLong("trackId"), item.optString("trackName"),
                                item.optString("artistName"), item.optString("collectionName"),
                                item.optInt("trackTimeMillis"), item.optString("artworkUrl100"),
                                item.optString("previewUrl"), item.optString("primaryGenreName"),
                                item.optString("releaseDate"), item.optString("country")
                            )
                        }
                    }
                })
            }
        })
    }
}
