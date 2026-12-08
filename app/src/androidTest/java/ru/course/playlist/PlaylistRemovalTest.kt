package ru.course.playlist

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.course.playlist.data.MusicDatabase
import ru.course.playlist.data.MusicRepository
import ru.course.playlist.domain.Track
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaylistRemovalTest {
    @Test
    fun removalAffectsOnlyTheOpenPlaylist() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            MusicDatabase::class.java
        ).build()
        try {
            val repository = MusicRepository(database)
            repository.create("Первый", "", "")
            repository.create("Второй", "", "")
            val first = repository.playlists.first().first { it.playlist.name == "Первый" }.playlist
            val second = repository.playlists.first().first { it.playlist.name == "Второй" }.playlist
            val track = Track(10, "Song", "Artist", "", 120000, "", "", "", "", "", "02:00")
            repository.add(first.id, track)
            repository.add(second.id, track)
            repository.toggleFavorite(track, isFavorite = false)

            repository.remove(first.id, track.id)
            repository.remove(first.id, track.id)

            assertTrue(repository.tracks(first.id).first().isEmpty())
            assertEquals(listOf(track.copy(favorite = true)), repository.tracks(second.id).first())
            assertEquals(listOf(track.copy(favorite = true)), repository.favorites.first())
            assertEquals(0, repository.playlists.first().first { it.playlist.id == first.id }.trackCount)
        } finally {
            database.close()
        }
    }
}
