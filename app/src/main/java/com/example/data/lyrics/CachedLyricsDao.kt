package com.example.data.lyrics

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedLyricsDao {
  @Query("SELECT * FROM cached_lyrics WHERE trackKey = :trackKey LIMIT 1")
  fun getByKeyFlow(trackKey: String): Flow<CachedLyricsEntity?>

  @Query("SELECT * FROM cached_lyrics WHERE trackKey = :trackKey LIMIT 1")
  suspend fun getByKey(trackKey: String): CachedLyricsEntity?

  @Upsert
  suspend fun upsert(entity: CachedLyricsEntity)

  @Query("DELETE FROM cached_lyrics WHERE trackKey = :trackKey")
  suspend fun deleteByKey(trackKey: String)

  @Query("DELETE FROM cached_lyrics WHERE isNegative = 1 AND cachedAtMs < :cutoffMs")
  suspend fun pruneExpiredNegative(cutoffMs: Long)

  @Query("DELETE FROM cached_lyrics WHERE cachedAtMs < :cutoffMs")
  suspend fun pruneOlderThan(cutoffMs: Long)

  @Query("DELETE FROM cached_lyrics")
  suspend fun clearAll()
}
