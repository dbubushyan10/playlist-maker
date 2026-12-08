package ru.course.playlist

data class Track(val title: String, val artist: String, val duration: String)

interface NetworkClient {
    suspend fun search(query: String): List<Track>
}

class Storage : NetworkClient {
    private val tracks = listOf(
        Track("Come Together", "The Beatles", "04:20"),
        Track("Let It Be", "The Beatles", "04:03"),
        Track("Yesterday", "The Beatles", "02:05"),
        Track("Here Comes the Sun", "The Beatles", "03:05"),
        Track("Bohemian Rhapsody", "Queen", "05:55"),
        Track("Don't Stop Me Now", "Queen", "03:29"),
        Track("Dreams", "Fleetwood Mac", "04:17"),
        Track("Go Your Own Way", "Fleetwood Mac", "03:38")
    )

    override suspend fun search(query: String): List<Track> {
        val term = query.trim()
        if (term.isEmpty()) return emptyList()
        return tracks.filter {
            it.title.contains(term, ignoreCase = true) ||
                it.artist.contains(term, ignoreCase = true)
        }
    }
}

interface TracksRepository {
    suspend fun search(query: String): List<Track>
}

class TracksRepositoryImpl(private val client: NetworkClient) : TracksRepository {
    override suspend fun search(query: String) = client.search(query)
}
