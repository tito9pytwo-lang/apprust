package com.example.media

import android.util.Log
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class LyricLine(
  val timeMs: Long,
  val text: String
)

data class LrclibTrackResponse(
  @param:Json(name = "id") val id: Long? = null,
  @param:Json(name = "trackName") val trackName: String? = null,
  @param:Json(name = "artistName") val artistName: String? = null,
  @param:Json(name = "duration") val duration: Double? = null,
  @param:Json(name = "syncedLyrics") val syncedLyrics: String? = null,
  @param:Json(name = "plainLyrics") val plainLyrics: String? = null,
  @param:Json(name = "instrumental") val instrumental: Boolean? = null
)

interface LrclibApiService {
  @GET("api/get")
  suspend fun getLyrics(
    @Query("artist_name") artistName: String,
    @Query("track_name") trackName: String,
    @Query("duration") durationSec: Long? = null
  ): Response<LrclibTrackResponse>

  @GET("api/search")
  suspend fun searchLyrics(
    @Query("track_name") trackName: String,
    @Query("artist_name") artistName: String
  ): Response<List<LrclibTrackResponse>>
}

object LyricsRepository {
  private const val TAG = "LyricsRepository"
  private const val BASE_URL = "https://lrclib.net/"
  private const val MAX_CACHE_ENTRIES = 100
  private const val USER_AGENT = "DynamicCapsule/2.0 (Android)"

  private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
  private val OFFSET_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
  private val WHITESPACE_REGEX = Regex("""\s+""")
  private val TITLE_NOISE_REGEX = Regex(
    """\s*[\(\[](?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?|visualizer|mv|m/v)|lyric(?:s)?(?:\s*video)?|audio|hd|4k|remaster(?:ed)?(?:\s*\d{4})?|feat\.?[^\)\]]*|ft\.?[^\)\]]*)[\)\]]""",
    RegexOption.IGNORE_CASE
  )
  private val TITLE_DASH_SUFFIX_REGEX = Regex(
    """\s+[-–—]\s+(?:remaster(?:ed)?(?:\s*\d{4})?|radio\s*edit|single\s*version|album\s*version|official\s*(?:audio|video)|lyric(?:s)?\s*video|explicit|clean).*$""",
    RegexOption.IGNORE_CASE
  )
  private val ARTIST_TOPIC_REGEX = Regex("""\s*[-–—]?\s*topic$""", RegexOption.IGNORE_CASE)
  private val ARTIST_MULTI_REGEX = Regex("""\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|\bx\b)\s*""", RegexOption.IGNORE_CASE)

  private val cacheLock = Any()
  private val cache = object : LinkedHashMap<String, List<LyricLine>>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<LyricLine>>?): Boolean {
      return size > MAX_CACHE_ENTRIES
    }
  }

  private val apiService: LrclibApiService by lazy {
    val userAgentInterceptor = Interceptor { chain ->
      val request = chain.request().newBuilder()
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json")
        .build()
      chain.proceed(request)
    }

    val okHttpClient = OkHttpClient.Builder()
      .addInterceptor(userAgentInterceptor)
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(8, TimeUnit.SECONDS)
      .callTimeout(10, TimeUnit.SECONDS)
      .build()

    val moshi = Moshi.Builder()
      .addLast(KotlinJsonAdapterFactory())
      .build()

    Retrofit.Builder()
      .baseUrl(BASE_URL)
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(LrclibApiService::class.java)
  }

  /**
   * Optional test override returning null for a transient failure (not cached)
   * or a list (including emptyList for 404/no lyrics, which is cached).
   */
  @Volatile
  internal var customFetcher: (suspend (artist: String, title: String, durationMs: Long) -> List<LyricLine>?)? = null

  fun buildCacheKey(artist: String, title: String): String {
    val normArtist = normalizeForKey(artist)
    val normTitle = normalizeForKey(title)
    return "$normArtist|$normTitle"
  }

  internal fun cleanTitleForSearch(raw: String): String {
    return raw.trim()
      .replace(TITLE_NOISE_REGEX, "")
      .replace(TITLE_DASH_SUFFIX_REGEX, "")
      .replace(WHITESPACE_REGEX, " ")
      .trim()
      .ifBlank { raw.trim() }
  }

  internal fun cleanArtistForSearch(raw: String): String {
    val withoutTopic = raw.trim().replace(ARTIST_TOPIC_REGEX, "").trim()
    val primary = withoutTopic.split(ARTIST_MULTI_REGEX).firstOrNull()?.trim().orEmpty()
    return primary.ifBlank { withoutTopic.ifBlank { raw.trim() } }
  }

  private fun pickBestSyncedMatch(
    candidates: List<LrclibTrackResponse>?,
    targetDurationSec: Long?
  ): String? {
    val withSynced = candidates.orEmpty().filter { !it.syncedLyrics.isNullOrBlank() }
    if (withSynced.isEmpty()) return null
    if (targetDurationSec == null || targetDurationSec <= 0L) {
      return withSynced.first().syncedLyrics
    }
    val best = withSynced.minByOrNull { item ->
      val itemDur = item.duration ?: Double.MAX_VALUE
      kotlin.math.abs(itemDur - targetDurationSec.toDouble())
    } ?: return null
    val bestDiff = best.duration?.let { kotlin.math.abs(it - targetDurationSec.toDouble()) }
    return if (bestDiff == null || bestDiff <= 15.0) best.syncedLyrics else withSynced.first().syncedLyrics
  }

  private fun normalizeForKey(raw: String): String {
    return raw.trim().replace(WHITESPACE_REGEX, " ").lowercase()
  }

  private fun isQueryableValue(raw: String): Boolean {
    val clean = raw.trim()
    if (clean.isEmpty()) return false
    return !clean.equals("Unknown Track", ignoreCase = true) &&
      !clean.equals("Unknown Artist", ignoreCase = true)
  }

  fun getCachedLyrics(artist: String, title: String): List<LyricLine>? {
    val key = buildCacheKey(artist, title)
    return synchronized(cacheLock) { cache[key] }
  }

  fun clearCache() {
    synchronized(cacheLock) { cache.clear() }
  }

  suspend fun fetchSyncedLyrics(
    artist: String,
    title: String,
    durationMs: Long
  ): List<LyricLine> {
    val cleanArtist = artist.trim()
    val cleanTitle = title.trim()
    if (!isQueryableValue(cleanArtist) || !isQueryableValue(cleanTitle)) {
      return emptyList()
    }

    val cacheKey = buildCacheKey(cleanArtist, cleanTitle)
    synchronized(cacheLock) {
      cache[cacheKey]?.let { return it }
    }

    val override = customFetcher
    val fetchedResult: List<LyricLine>? = if (override != null) {
      try {
        override(cleanArtist, cleanTitle, durationMs)
      } catch (e: Exception) {
        Log.w(TAG, "Custom lyrics fetcher failed", e)
        null
      }
    } else {
      withContext(Dispatchers.IO) {
        try {
          val durationSec = (durationMs / 1000L).takeIf { it > 0L }
          val response = apiService.getLyrics(
            artistName = cleanArtist,
            trackName = cleanTitle,
            durationSec = durationSec
          )
          val directSynced = when {
            response.isSuccessful -> response.body()?.syncedLyrics?.takeIf { it.isNotBlank() }
            response.code() == 404 -> null
            else -> {
              Log.w(TAG, "LRCLIB returned HTTP ${response.code()} for $cleanArtist - $cleanTitle")
              return@withContext null
            }
          }
          if (directSynced != null) {
            return@withContext parseLrc(directSynced)
          }

          // Fallback search with normalized artist/title (helps YouTube Music, Square, remasters)
          val searchArtist = cleanArtistForSearch(cleanArtist)
          val searchTitle = cleanTitleForSearch(cleanTitle)
          val searchResponse = apiService.searchLyrics(
            trackName = searchTitle,
            artistName = searchArtist
          )
          when {
            searchResponse.isSuccessful -> {
              val matched = pickBestSyncedMatch(searchResponse.body(), durationSec)
              if (!matched.isNullOrBlank()) parseLrc(matched) else emptyList()
            }
            searchResponse.code() == 404 -> emptyList()
            else -> {
              Log.w(TAG, "LRCLIB search returned HTTP ${searchResponse.code()} for $searchArtist - $searchTitle")
              null
            }
          }
        } catch (e: Exception) {
          Log.w(TAG, "Failed to fetch synced lyrics from LRCLIB", e)
          null
        }
      }
    }

    if (fetchedResult != null) {
      synchronized(cacheLock) {
        cache[cacheKey] = fetchedResult
      }
      return fetchedResult
    }
    return emptyList()
  }

  fun parseLrc(lrc: String): List<LyricLine> {
    if (lrc.isBlank()) return emptyList()

    var offsetMs = 0L
    val parsed = ArrayList<LyricLine>()
    val lines = lrc.lineSequence()

    for (rawLine in lines) {
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) continue

      val offsetMatch = OFFSET_REGEX.find(trimmed)
      if (offsetMatch != null && !TIMESTAMP_REGEX.containsMatchIn(trimmed)) {
        offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
        continue
      }

      val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
      if (matches.isEmpty()) continue

      val lyricText = trimmed.substring(matches.last().range.last + 1).trim()
      if (lyricText.isEmpty()) continue

      for (match in matches) {
        val minutes = match.groupValues[1].toLongOrNull() ?: continue
        val seconds = match.groupValues[2].toLongOrNull() ?: continue
        val fractionStr = match.groupValues.getOrNull(3).orEmpty()
        val millis = when (fractionStr.length) {
          0 -> 0L
          1 -> (fractionStr.toLongOrNull() ?: 0L) * 100L
          2 -> (fractionStr.toLongOrNull() ?: 0L) * 10L
          else -> fractionStr.take(3).toLongOrNull() ?: 0L
        }
        val totalMs = (minutes * 60_000L + seconds * 1_000L + millis + offsetMs).coerceAtLeast(0L)
        parsed.add(LyricLine(timeMs = totalMs, text = lyricText))
      }
    }

    return parsed.sortedBy { it.timeMs }
  }
}
