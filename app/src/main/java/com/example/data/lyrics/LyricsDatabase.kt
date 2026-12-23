package com.example.data.lyrics

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [CachedLyricsEntity::class, TrackLyricsOffsetEntity::class],
  version = 3,
  exportSchema = false
)
abstract class LyricsDatabase : RoomDatabase() {
  abstract fun cachedLyricsDao(): CachedLyricsDao
  abstract fun trackLyricsOffsetDao(): TrackLyricsOffsetDao

  companion object {
    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `track_lyrics_offsets` (
            `trackKey` TEXT NOT NULL,
            `offsetMs` INTEGER NOT NULL,
            `updatedAtMs` INTEGER NOT NULL,
            PRIMARY KEY(`trackKey`)
          )
          """.trimIndent()
        )
      }
    }

    @Volatile
    private var instance: LyricsDatabase? = null

    fun getInstance(context: Context): LyricsDatabase {
      return instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          LyricsDatabase::class.java,
          "dynamic_capsule_lyrics.db"
        )
          .addMigrations(MIGRATION_2_3)
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { instance = it }
      }
    }
  }
}
