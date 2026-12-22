package com.example.data.lyrics

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_lyrics")
data class CachedLyricsEntity(
  @PrimaryKey val trackKey: String,
  val artist: String,
  val title: String,
  val durationSec: Long,
  val lrcContent: String,
  val plainContent: String,
  val isSynced: Boolean,
  val detectedLanguage: String,
  val sourceName: String,
  val cachedAtMs: Long,
  val isNegative: Boolean
)
