package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistSongCrossRef::class,
        SongStatsEntity::class,
        ImportedTrackEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class CletusDatabase : RoomDatabase() {
    abstract fun musicDao(): MusicDao

    companion object {
        @Volatile
        private var INSTANCE: CletusDatabase? = null

        fun getInstance(context: Context): CletusDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CletusDatabase::class.java,
                    "cletus_music_player.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
