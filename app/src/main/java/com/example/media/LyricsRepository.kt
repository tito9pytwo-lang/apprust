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
import kotlin.math.abs

data class LyricLine(
  val timeMs: Long,
  val text: String
)

data class LyricsResult(
  val lines: List<LyricLine>,
  val isSynced: Boolean
) {
  val isEmpty: Boolean get() = lines.isEmpty()
  val isNotEmpty: Boolean get() = lines.isNotEmpty()

  companion object {
    val EMPTY = LyricsResult(lines = emptyList(), isSynced = false)
  }
}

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

  @GET("api/search")
  suspend fun searchLyricsQuery(
    @Query("q") query: String
  ): Response<List<LrclibTrackResponse>>
}

object LyricsRepository {
  private const val TAG = "LyricsRepository"
  private const val BASE_URL = "https://lrclib.net/"
  private const val MAX_CACHE_ENTRIES = 120
  private const val NEGATIVE_CACHE_TTL_MS = 5 * 60_000L
  private const val USER_AGENT = "DynamicCapsule/2.0 (Android)"

  private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
  private val OFFSET_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
  private val WHITESPACE_REGEX = Regex("""\s+""")
  private val BRACKET_NOISE_REGEX = Regex(
    """\s*[\(\[](?:[^)\]]*(?:official|music\s*video|lyric|audio|visualizer|mv|m/v|hd|4k|8k|hq|uhd|remaster|live|acoustic|karaoke|instrumental|version|edit|mix|remix|slowed|reverb|sped\s*up|nightcore|feat\.?|ft\.?|prod\.?|with|explicit|clean|bonus|deluxe|extended|clip|video|كلمات|فيديو|كليب|حصري|مترجم|أغنية|اغنية|الاصلية|الأصلية|نسخة|النسخة|لايف|مباشر|\b(?:19|20)\d{2}\b)[^)\]]*)[\)\]]""",
    RegexOption.IGNORE_CASE
  )
  private val TITLE_DASH_SUFFIX_REGEX = Regex(
    """\s+[-–—]\s+(?:remaster(?:ed)?(?:\s*\d{4})?|radio\s*edit|single\s*version|album\s*version|official\s*(?:audio|video|music\s*video|lyric(?:s)?\s*video)?|lyric(?:s)?\s*(?:video)?|visualizer|audio|video|explicit|clean|live.*|slowed.*|sped\s*up.*|كلمات.*|فيديو\s*كليب.*|حصري.*|مترجم.*|\d{4}).*$""",
    RegexOption.IGNORE_CASE
  )
  private val TITLE_PIPE_SPLIT_REGEX = Regex("""\s*[\|•·/\\]{1,2}\s*""")
  private val ARTIST_TOPIC_REGEX = Regex("""\s*[-–—]?\s*(?:topic|vevo|official(?:\s*channel)?|music(?:\s*channel)?)$""", RegexOption.IGNORE_CASE)
  private val ARTIST_MULTI_REGEX = Regex("""\s*(?:,|&|;|\bfeat\.?\b|\bft\.?\b|\bx\b|\band\b|\bwith\b|و)\s*""", RegexOption.IGNORE_CASE)
  private val ARTIST_DASH_TITLE_REGEX = Regex("""^(.{2,45}?)\s*[-–—]\s+(.{2,80})$""")
  private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}\s]""")
  private val ARABIC_DIACRITICS_REGEX = Regex("""[\u064B-\u065F\u0670\u0640]""")
  private val GENERIC_ARTIST_TOKENS = setOf(
    "unknown", "unknown artist", "various artists", "va", "music", "audio", "song",
    "official", "channel", "غير معروف", "فنان غير معروف", "متنوع"
  )

  private data class CacheEntry(
    val result: LyricsResult,
    val cachedAtMs: Long
  )

  private val cacheLock = Any()
  private val cache = object : LinkedHashMap<String, CacheEntry>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean {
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
      .readTimeout(9, TimeUnit.SECONDS)
      .callTimeout(14, TimeUnit.SECONDS)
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
   * or a list (including emptyList for 404/no lyrics, which is cached briefly).
   */
  @Volatile
  internal var customFetcher: (suspend (artist: String, title: String, durationMs: Long) -> List<LyricLine>?)? = null

  /**
   * Optional test override returning a full [LyricsResult] (supports synced vs plain lyrics).
   */
  @Volatile
  internal var customResultFetcher: (suspend (artist: String, title: String, durationMs: Long) -> LyricsResult?)? = null

  @Volatile
  internal var clockMsProvider: () -> Long = { System.currentTimeMillis() }

  fun buildCacheKey(artist: String, title: String): String {
    val normArtist = normalizeForKey(artist)
    val normTitle = normalizeForKey(title)
    return "$normArtist|$normTitle"
  }

  internal fun cleanTitleForSearch(raw: String): String {
    var s = raw.trim()
    // Strip trailing "| Official Video", "| كلمات", "• Album", etc.
    val pipeParts = s.split(TITLE_PIPE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
    if (pipeParts.isNotEmpty()) {
      s = pipeParts.first()
    }
    // Strip bracketed noise like (Official Video), [Lyrics], (feat. ...), (كلمات)
    s = s.replace(BRACKET_NOISE_REGEX, "")
    // Strip trailing "- Remastered 2020", "- Official Audio", etc.
    s = s.replace(TITLE_DASH_SUFFIX_REGEX, "")
    // Strip remaining quotes/extra whitespace
    s = s.replace("\"", "").replace("'", "'")
      .replace(WHITESPACE_REGEX, " ")
      .trim()
    return s.ifBlank { raw.trim() }
  }

  internal fun cleanArtistForSearch(raw: String): String {
    val trimmed = raw.trim()
    if (isGenericArtist(trimmed)) return ""
    val withoutTopic = trimmed.replace(ARTIST_TOPIC_REGEX, "").trim()
    val primary = withoutTopic.split(ARTIST_MULTI_REGEX).firstOrNull()?.trim().orEmpty()
    val cleaned = primary.ifBlank { withoutTopic }.replace(WHITESPACE_REGEX, " ").trim()
    return if (isGenericArtist(cleaned)) "" else cleaned
  }

  internal fun splitArtistAndTitleIfCombined(rawTitle: String, rawArtist: String): Pair<String, String>? {
    val match = ARTIST_DASH_TITLE_REGEX.find(rawTitle.trim()) ?: return null
    val left = cleanArtistForSearch(match.groupValues[1])
    val right = cleanTitleForSearch(match.groupValues[2])
    if (left.isBlank() || right.isBlank()) return null
    // Prefer splitting when artist is missing/generic or matches one side
    val artistClean = cleanArtistForSearch(rawArtist)
    return if (artistClean.isBlank() || artistClean.contains(left, ignoreCase = true) || artistClean.contains(right, ignoreCase = true)) {
      left to right
    } else {
      left to right
    }
  }

  private fun isGenericArtist(raw: String): Boolean {
    val norm = normalizeForKey(raw)
    return norm.isEmpty() || norm in GENERIC_ARTIST_TOKENS
  }

  private fun normalizeArabicAndText(raw: String): String {
    return raw.trim()
      .lowercase()
      .replace(ARABIC_DIACRITICS_REGEX, "")
      .replace('أ', 'ا')
      .replace('إ', 'ا')
      .replace('آ', 'ا')
      .replace('ة', 'ه')
      .replace('ى', 'ي')
      .replace(NON_ALNUM_REGEX, " ")
      .replace(WHITESPACE_REGEX, " ")
      .trim()
  }

  private fun tokenOverlapScore(target: String, candidate: String): Double {
    val tNorm = normalizeArabicAndText(target)
    val cNorm = normalizeArabicAndText(candidate)
    if (tNorm.isEmpty() || cNorm.isEmpty()) return 0.0
    if (tNorm == cNorm) return 1.0
    if (cNorm.contains(tNorm) || tNorm.contains(cNorm)) return 0.85
    val tTokens = tNorm.split(' ').filter { it.isNotEmpty() }.toSet()
    val cTokens = cNorm.split(' ').filter { it.isNotEmpty() }.toSet()
    if (tTokens.isEmpty() || cTokens.isEmpty()) return 0.0
    val inter = tTokens.intersect(cTokens).size.toDouble()
    return inter / tTokens.size.coerceAtLeast(1).toDouble()
  }

  internal fun scoreCandidate(
    item: LrclibTrackResponse,
    targetTitle: String,
    targetArtist: String,
    targetDurationSec: Long?,
    requireSynced: Boolean
  ): Double {
    val lyricsField = if (requireSynced) item.syncedLyrics else item.plainLyrics
    if (lyricsField.isNullOrBlank()) return -1.0

    val titleScore = tokenOverlapScore(targetTitle, item.trackName.orEmpty())
    // Reject completely unrelated tracks when searching by broad q=...
    if (titleScore < 0.34) return -1.0

    val artistScore = if (targetArtist.isNotBlank()) {
      tokenOverlapScore(targetArtist, item.artistName.orEmpty())
    } else {
      0.5
    }

    val durationScore = if (targetDurationSec != null && targetDurationSec > 0L && item.duration != null) {
      val diff = abs(item.duration - targetDurationSec.toDouble())
      when {
        diff <= 2.5 -> 1.0
        diff <= 6.0 -> 0.85
        diff <= 15.0 -> 0.55
        diff <= 30.0 -> 0.25
        else -> 0.0
      }
    } else {
      0.4
    }

    val total = titleScore * 0.55 + artistScore * 0.30 + durationScore * 0.15
    // Require stronger confidence when artist doesn't match at all
    if (targetArtist.isNotBlank() && artistScore < 0.2 && titleScore < 0.8) {
      return -1.0
    }
    return total
  }

  private fun pickBestResult(
    candidates: List<LrclibTrackResponse>?,
    targetTitle: String,
    targetArtist: String,
    targetDurationSec: Long?
  ): LyricsResult? {
    val list = candidates.orEmpty()
    if (list.isEmpty()) return null

    // Always prefer real synced lyrics first
    val bestSynced = list
      .map { it to scoreCandidate(it, targetTitle, targetArtist, targetDurationSec, requireSynced = true) }
      .filter { it.second >= 0.42 }
      .maxByOrNull { it.second }
      ?.first
    if (bestSynced?.syncedLyrics != null) {
      val parsed = parseLrc(bestSynced.syncedLyrics)
      if (parsed.isNotEmpty()) {
        return LyricsResult(lines = parsed, isSynced = true)
      }
    }

    // Store best plain lyrics candidate as fallback
    val bestPlain = list
      .map { it to scoreCandidate(it, targetTitle, targetArtist, targetDurationSec, requireSynced = false) }
      .filter { it.second >= 0.50 }
      .maxByOrNull { it.second }
      ?.first
    if (bestPlain?.plainLyrics != null) {
      val parsedPlain = parsePlainLyrics(bestPlain.plainLyrics)
      if (parsedPlain.isNotEmpty()) {
        return LyricsResult(lines = parsedPlain, isSynced = false)
      }
    }
    return null
  }

  private fun normalizeForKey(raw: String): String {
    return normalizeArabicAndText(raw).ifEmpty {
      raw.trim().replace(WHITESPACE_REGEX, " ").lowercase()
    }
  }

  private fun isQueryableTitle(raw: String): Boolean {
    val clean = raw.trim()
    if (clean.length < 2) return false
    return !clean.equals("Unknown Track", ignoreCase = true) &&
      !clean.equals("Unknown", ignoreCase = true) &&
      !clean.equals("Untitled", ignoreCase = true)
  }

  private fun isQueryableValue(raw: String): Boolean {
    val clean = raw.trim()
    if (clean.isEmpty()) return false
    return !clean.equals("Unknown Track", ignoreCase = true) &&
      !clean.equals("Unknown Artist", ignoreCase = true)
  }

  private fun getValidCachedEntry(key: String): CacheEntry? {
    val now = clockMsProvider()
    return synchronized(cacheLock) {
      val entry = cache[key] ?: return@synchronized null
      if (entry.result.isEmpty && (now - entry.cachedAtMs) > NEGATIVE_CACHE_TTL_MS) {
        cache.remove(key)
        return@synchronized null
      }
      entry
    }
  }

  fun getCachedResult(artist: String, title: String): LyricsResult? {
    return getValidCachedEntry(buildCacheKey(artist, title))?.result
  }

  fun getCachedLyrics(artist: String, title: String): List<LyricLine>? {
    return getCachedResult(artist, title)?.lines
  }

  fun removeFromCache(artist: String, title: String) {
    val key = buildCacheKey(artist, title)
    synchronized(cacheLock) { cache.remove(key) }
  }

  fun clearCache() {
    synchronized(cacheLock) { cache.clear() }
  }

  suspend fun fetchSyncedLyrics(
    artist: String,
    title: String,
    durationMs: Long
  ): List<LyricLine> {
    return fetchLyricsResult(artist, title, durationMs).lines
  }

  suspend fun fetchLyricsResult(
    artist: String,
    title: String,
    durationMs: Long,
    bypassCache: Boolean = false
  ): LyricsResult {
    val rawArtist = artist.trim()
    val rawTitle = title.trim()
    if (!isQueryableTitle(rawTitle)) {
      return LyricsResult.EMPTY
    }

    val cacheKey = buildCacheKey(rawArtist, rawTitle)
    if (!bypassCache) {
      getValidCachedEntry(cacheKey)?.let { return it.result }
    }

    val resultOverride = customResultFetcher
    val listOverride = customFetcher
    val fetchedResult: LyricsResult? = when {
      resultOverride != null -> {
        try {
          resultOverride(rawArtist, rawTitle, durationMs)
        } catch (e: Exception) {
          Log.w(TAG, "Custom lyrics result fetcher failed", e)
          null
        }
      }
      listOverride != null -> {
        try {
          val lines = listOverride(rawArtist, rawTitle, durationMs)
          lines?.let { LyricsResult(lines = it, isSynced = it.isNotEmpty()) }
        } catch (e: Exception) {
          Log.w(TAG, "Custom lyrics fetcher failed", e)
          null
        }
      }
      else -> {
        fetchFromLrclibMultiStrategy(rawArtist, rawTitle, durationMs)
      }
    }

    if (fetchedResult != null) {
      val shouldCache = fetchedResult.isNotEmpty || isQueryableValue(rawArtist)
      if (shouldCache) {
        synchronized(cacheLock) {
          cache[cacheKey] = CacheEntry(result = fetchedResult, cachedAtMs = clockMsProvider())
        }
      }
      return fetchedResult
    }
    return LyricsResult.EMPTY
  }

  private suspend fun fetchFromLrclibMultiStrategy(
    rawArtist: String,
    rawTitle: String,
    durationMs: Long
  ): LyricsResult? = withContext(Dispatchers.IO) {
    val durationSec = (durationMs / 1000L).takeIf { it > 0L }
    val cleanTitle = cleanTitleForSearch(rawTitle)
    val cleanArtist = cleanArtistForSearch(rawArtist)
    val splitPair = splitArtistAndTitleIfCombined(rawTitle, rawArtist)
    val attemptedQueries = mutableSetOf<String>()
    var sawTransientError = false
    var fallbackPlain: LyricsResult? = null

    fun considerPlain(candidate: LyricsResult?) {
      if (candidate != null && !candidate.isSynced && candidate.isNotEmpty && fallbackPlain == null) {
        fallbackPlain = candidate
      }
    }

    suspend fun tryDirectGet(a: String, t: String): LyricsResult? {
      if (a.isBlank() || t.isBlank()) return null
      val key = "GET|$a|$t"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = apiService.getLyrics(artistName = a, trackName = t, durationSec = durationSec)
        when {
          resp.isSuccessful -> {
            val body = resp.body()
            val synced = body?.syncedLyrics?.takeIf { it.isNotBlank() }?.let { parseLrc(it) }
            if (!synced.isNullOrEmpty()) {
              LyricsResult(synced, isSynced = true)
            } else {
              val plain = body?.plainLyrics?.takeIf { it.isNotBlank() }?.let { parsePlainLyrics(it) }
              if (!plain.isNullOrEmpty()) considerPlain(LyricsResult(plain, isSynced = false))
              null
            }
          }
          resp.code() == 404 -> null
          else -> {
            sawTransientError = true
            Log.w(TAG, "LRCLIB GET HTTP ${resp.code()} for $a - $t")
            null
          }
        }
      } catch (e: Exception) {
        sawTransientError = true
        Log.w(TAG, "LRCLIB GET failed for $a - $t", e)
        null
      }
    }

    suspend fun tryPairSearch(a: String, t: String): LyricsResult? {
      if (a.isBlank() || t.isBlank()) return null
      val key = "PAIR|$a|$t"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = apiService.searchLyrics(trackName = t, artistName = a)
        when {
          resp.isSuccessful -> {
            val picked = pickBestResult(resp.body(), t, a, durationSec)
            if (picked?.isSynced == true) picked else {
              considerPlain(picked)
              null
            }
          }
          resp.code() == 404 -> null
          else -> {
            sawTransientError = true
            Log.w(TAG, "LRCLIB search HTTP ${resp.code()} for $a - $t")
            null
          }
        }
      } catch (e: Exception) {
        sawTransientError = true
        Log.w(TAG, "LRCLIB search failed for $a - $t", e)
        null
      }
    }

    suspend fun tryQuerySearch(q: String, targetTitle: String, targetArtist: String): LyricsResult? {
      val trimmed = q.replace(WHITESPACE_REGEX, " ").trim()
      if (trimmed.length < 2) return null
      val key = "Q|$trimmed"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = apiService.searchLyricsQuery(query = trimmed)
        when {
          resp.isSuccessful -> {
            val picked = pickBestResult(resp.body(), targetTitle, targetArtist, durationSec)
            if (picked?.isSynced == true) picked else {
              considerPlain(picked)
              null
            }
          }
          resp.code() == 404 -> null
          else -> {
            sawTransientError = true
            Log.w(TAG, "LRCLIB q search HTTP ${resp.code()} for $trimmed")
            null
          }
        }
      } catch (e: Exception) {
        sawTransientError = true
        Log.w(TAG, "LRCLIB q search failed for $trimmed", e)
        null
      }
    }

    // Strategy 1: exact GET with raw metadata, then cleaned metadata
    if (isQueryableValue(rawArtist)) {
      tryDirectGet(rawArtist, rawTitle)?.let { return@withContext it }
      if (cleanArtist != rawArtist || cleanTitle != rawTitle) {
        tryDirectGet(cleanArtist, cleanTitle)?.let { return@withContext it }
      }
    }

    // Strategy 2: structured search by track_name + artist_name
    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      tryPairSearch(cleanArtist, cleanTitle)?.let { return@withContext it }
    }

    // Strategy 3: if title actually contains "Artist - Title", try that pair too
    if (splitPair != null) {
      val (splitArtist, splitTitle) = splitPair
      tryDirectGet(splitArtist, splitTitle)?.let { return@withContext it }
      tryPairSearch(splitArtist, splitTitle)?.let { return@withContext it }
      tryQuerySearch("$splitArtist $splitTitle", splitTitle, splitArtist)?.let { return@withContext it }
      // Also try swapped in case title was "Song - Artist"
      tryPairSearch(splitTitle, splitArtist)?.let { return@withContext it }
    }

    // Strategy 4: broad combined query q="artist title"
    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      tryQuerySearch("$cleanArtist $cleanTitle", cleanTitle, cleanArtist)?.let { return@withContext it }
    }

    // Strategy 5: title-only broad query (handles YouTube channel names, wrong artist tag, Arabic/English mismatch)
    if (cleanTitle.isNotBlank()) {
      tryQuerySearch(cleanTitle, cleanTitle, cleanArtist)?.let { return@withContext it }
    }

    // Strategy 6: swapped artist/title (common in Square / local MP3 files)
    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      tryPairSearch(cleanTitle, cleanArtist)?.let { return@withContext it }
    }

    // Return plain lyrics fallback if we found real words even without timestamps
    if (fallbackPlain != null) {
      return@withContext fallbackPlain
    }

    // Do not permanently negative-cache transient HTTP 5xx / 429 / network errors
    if (sawTransientError) null else LyricsResult.EMPTY
  }

  fun parsePlainLyrics(plain: String): List<LyricLine> {
    if (plain.isBlank()) return emptyList()
    return plain.lineSequence()
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .mapIndexed { idx, line -> LyricLine(timeMs = -(idx + 1L), text = line) }
      .toList()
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
