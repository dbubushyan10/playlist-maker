package ru.course.playlist

import androidx.room.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Entity
data class Track(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Int,
    val cover: String,
    val preview: String,
    val genre: String,
    val year: String,
    val country: String
)

@Entity
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val cover: String
)

@Entity(
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(entity = Playlist::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Track::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("trackId")]
)
data class PlaylistTrack(val playlistId: Long, val trackId: Long)

data class PlaylistSummary(@Embedded val playlist: Playlist, val trackCount: Int)

@Entity(foreignKeys = [
    ForeignKey(entity = Track::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE)
])
data class Favorite(@PrimaryKey val trackId: Long)

@Dao
interface MusicDao {
    @Upsert suspend fun save(track: Track)
    @Insert suspend fun create(playlist: Playlist)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(item: PlaylistTrack): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun favorite(item: Favorite)
    @Delete suspend fun unfavorite(item: Favorite)
    @Query("SELECT Playlist.*, (SELECT COUNT(*) FROM PlaylistTrack WHERE playlistId = Playlist.id) AS trackCount FROM Playlist ORDER BY id DESC")
    fun playlists(): kotlinx.coroutines.flow.Flow<List<PlaylistSummary>>
    @Query("SELECT Track.* FROM Track JOIN Favorite ON Track.id = Favorite.trackId ORDER BY Favorite.rowid DESC")
    fun favorites(): kotlinx.coroutines.flow.Flow<List<Track>>
    @Query("SELECT Track.* FROM Track JOIN PlaylistTrack ON Track.id = PlaylistTrack.trackId WHERE playlistId = :id ORDER BY PlaylistTrack.rowid DESC")
    fun tracks(id: Long): kotlinx.coroutines.flow.Flow<List<Track>>
    @Query("DELETE FROM PlaylistTrack WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun remove(playlistId: Long, trackId: Long)
    @Query("DELETE FROM Track WHERE id = :id AND NOT EXISTS (SELECT 1 FROM PlaylistTrack WHERE trackId = :id) AND NOT EXISTS (SELECT 1 FROM Favorite WHERE trackId = :id)")
    suspend fun removeUnusedTrack(id: Long)
}

@Database(entities = [Track::class, Playlist::class, PlaylistTrack::class, Favorite::class], version = 1, exportSchema = false)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao
}

class MusicRepository(private val database: MusicDatabase) {
    private val dao = database.musicDao()
    val playlists = dao.playlists()
    val favorites = dao.favorites()

    fun tracks(id: Long) = dao.tracks(id)
    suspend fun create(name: String, description: String, cover: String) =
        dao.create(Playlist(name = name, description = description, cover = cover))

    suspend fun add(playlistId: Long, track: Track) = database.withTransaction {
        dao.save(track)
        dao.add(PlaylistTrack(playlistId, track.id)) != -1L
    }

    suspend fun remove(playlistId: Long, trackId: Long) = database.withTransaction {
        dao.remove(playlistId, trackId)
        dao.removeUnusedTrack(trackId)
    }

    suspend fun toggleFavorite(track: Track, isFavorite: Boolean) = database.withTransaction {
        if (isFavorite) {
            dao.unfavorite(Favorite(track.id))
            dao.removeUnusedTrack(track.id)
        } else {
            dao.save(track)
            dao.favorite(Favorite(track.id))
        }
    }

    suspend fun search(query: String): List<Track> = withContext(Dispatchers.IO) {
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
