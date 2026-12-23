package com.example.data.lyrics

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "track_lyrics_offsets")
data class TrackLyricsOffsetEntity(
  @PrimaryKey val trackKey: String,
  val offsetMs: Int,
  val updatedAtMs: Long
)
