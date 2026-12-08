package ru.course.playlist.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.course.playlist.domain.Playlist
import ru.course.playlist.domain.PlaylistSummary
import ru.course.playlist.domain.Track
import ru.course.playlist.domain.minutes

@Entity(tableName = "Track")
data class TrackEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Int,
    val cover: String,
    val preview: String,
    val genre: String,
    val year: String,
    val country: String,
    @ColumnInfo(defaultValue = "0") val favorite: Boolean = false
)

@Entity(tableName = "Playlist")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val cover: String
)

@Entity(
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(entity = PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TrackEntity::class, parentColumns = ["id"], childColumns = ["trackId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("trackId")]
)
data class PlaylistTrack(val playlistId: Long, val trackId: Long)

data class PlaylistCount(@Embedded val playlist: PlaylistEntity, val trackCount: Int)

@Dao
interface MusicDao {
    @Upsert suspend fun save(track: TrackEntity)
    @Insert suspend fun create(playlist: PlaylistEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(item: PlaylistTrack): Long
    @Query("SELECT favorite FROM Track WHERE id = :id")
    suspend fun isFavorite(id: Long): Boolean?

    @Query("UPDATE Track SET favorite = 0 WHERE id = :id")
    suspend fun unfavorite(id: Long)

    @Query("SELECT Playlist.*, (SELECT COUNT(*) FROM PlaylistTrack WHERE playlistId = Playlist.id) AS trackCount FROM Playlist ORDER BY id DESC")
    fun playlists(): Flow<List<PlaylistCount>>
    @Query("SELECT * FROM Track WHERE favorite = 1 ORDER BY id DESC")
    fun favorites(): Flow<List<TrackEntity>>
    @Query("SELECT Track.* FROM Track JOIN PlaylistTrack ON Track.id = PlaylistTrack.trackId WHERE playlistId = :id ORDER BY PlaylistTrack.rowid DESC")
    fun tracks(id: Long): Flow<List<TrackEntity>>
    @Query("DELETE FROM PlaylistTrack WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun remove(playlistId: Long, trackId: Long)
    @Query("DELETE FROM Track WHERE id = :id AND NOT EXISTS (SELECT 1 FROM PlaylistTrack WHERE trackId = :id) AND favorite = 0")
    suspend fun removeUnusedTrack(id: Long)
}

@Database(entities = [TrackEntity::class, PlaylistEntity::class, PlaylistTrack::class], version = 2, exportSchema = false)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao
}

val migration1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Track ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE Track SET favorite = 1 WHERE id IN (SELECT trackId FROM Favorite)")
        db.execSQL("DROP TABLE Favorite")
    }
}

private fun TrackEntity.toTrack() = Track(
    id, title, artist, album, duration, cover, preview, genre, year, country, minutes(duration), favorite
)

private fun Track.toEntity(favorite: Boolean) = TrackEntity(
    id, title, artist, album, duration, cover, preview, genre, year, country, favorite
)

class MusicRepository(private val database: MusicDatabase) {
    private val dao = database.musicDao()
    val playlists = dao.playlists().map { rows ->
        rows.map {
            val (id, name, description, cover) = it.playlist
            PlaylistSummary(Playlist(id, name, description, cover), it.trackCount)
        }
    }
    val favorites = dao.favorites().map { rows -> rows.map(TrackEntity::toTrack) }

    fun tracks(id: Long) = dao.tracks(id).map { rows -> rows.map(TrackEntity::toTrack) }
    suspend fun create(name: String, description: String, cover: String) =
        dao.create(PlaylistEntity(name = name, description = description, cover = cover))

    suspend fun add(playlistId: Long, track: Track) = database.withTransaction {
        dao.save(track.toEntity(dao.isFavorite(track.id) == true))
        dao.add(PlaylistTrack(playlistId, track.id)) != -1L
    }

    suspend fun remove(playlistId: Long, trackId: Long) = database.withTransaction {
        dao.remove(playlistId, trackId)
        dao.removeUnusedTrack(trackId)
    }

    suspend fun toggleFavorite(track: Track, isFavorite: Boolean) = database.withTransaction {
        if (isFavorite) {
            dao.unfavorite(track.id)
            dao.removeUnusedTrack(track.id)
        } else {
            dao.save(track.toEntity(favorite = true))
        }
    }
}
