package com.example.data.lyrics

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [CachedLyricsEntity::class],
  version = 2,
  exportSchema = false
)
abstract class LyricsDatabase : RoomDatabase() {
  abstract fun cachedLyricsDao(): CachedLyricsDao

  companion object {
    @Volatile
    private var instance: LyricsDatabase? = null

    fun getInstance(context: Context): LyricsDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          LyricsDatabase::class.java,
          "dynamic_capsule_lyrics.db"
        )
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { instance = it }
      }
    }
  }
}
