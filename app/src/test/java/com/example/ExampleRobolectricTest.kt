package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.CletusDatabase
import com.example.data.local.db.PlaylistEntity
import com.example.data.local.db.PlaylistSongCrossRef
import com.example.data.local.db.SongStatsEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: CletusDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, CletusDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun appName_matchesCletusMusicPlayer() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Cletus Music Player", appName)
    }

    @Test
    fun roomDao_supportsPlaylistCrudAndFavorites() = runTest {
        val dao = db.musicDao()
        val playlistId = dao.insertPlaylist(PlaylistEntity(name = "Night Drive"))
        assertTrue(playlistId > 0L)

        dao.insertPlaylistSong(PlaylistSongCrossRef(playlistId = playlistId, songId = "ms_42", position = 0))
        dao.renamePlaylist(playlistId, "Late Night Mix")

        val playlists = dao.observePlaylists().first()
        assertEquals(1, playlists.size)
        assertEquals("Late Night Mix", playlists.first().name)

        val joins = dao.observeAllPlaylistSongs().first()
        assertEquals(1, joins.size)
        assertEquals("ms_42", joins.first().songId)

        dao.upsertStats(SongStatsEntity(songId = "ms_42", playCount = 3, lastPlayedAt = 12345L, isFavorite = true))
        val stats = dao.getStatsForSong("ms_42")
        assertEquals(true, stats?.isFavorite)
        assertEquals(3, stats?.playCount)

        dao.deletePlaylist(playlistId)
        assertTrue(dao.observePlaylists().first().isEmpty())
        assertTrue(dao.observeAllPlaylistSongs().first().isEmpty())
    }
}
