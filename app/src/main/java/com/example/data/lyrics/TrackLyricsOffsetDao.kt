package com.example.data.lyrics

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface TrackLyricsOffsetDao {
  @Query("SELECT * FROM track_lyrics_offsets WHERE trackKey = :trackKey LIMIT 1")
  suspend fun getByKey(trackKey: String): TrackLyricsOffsetEntity?

  @Upsert
  suspend fun upsert(entity: TrackLyricsOffsetEntity)

  @Query("DELETE FROM track_lyrics_offsets WHERE trackKey = :trackKey")
  suspend fun deleteByKey(trackKey: String)

  @Query("DELETE FROM track_lyrics_offsets")
  suspend fun clearAll()
}
