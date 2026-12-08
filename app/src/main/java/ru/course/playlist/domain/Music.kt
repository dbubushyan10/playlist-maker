package ru.course.playlist.domain

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Int,
    val cover: String,
    val preview: String,
    val genre: String,
    val year: String,
    val country: String,
    val durationLabel: String,
    val favorite: Boolean = false
)

data class Playlist(val id: Long, val name: String, val description: String, val cover: String)

data class PlaylistSummary(val playlist: Playlist, val trackCount: Int)

interface TracksRepository {
    suspend fun search(query: String): List<Track>
}

fun minutes(milliseconds: Int): String {
    val seconds = milliseconds / 1000
    return "%02d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
}
