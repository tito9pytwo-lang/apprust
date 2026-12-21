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
  private val ARABIC_SCRIPT_REGEX = Regex("""[\u0600-\u06FF]""")
  private val LATIN_SCRIPT_REGEX = Regex("""[A-Za-z]""")
  private val TRANSLATION_NOISE_REGEX = Regex(
    """\b(?:english\s*(?:version|ver\.?|cover|lyrics|translation|sub)|translated|translation|romanized|transliteration|eng\s*ver\.?)\b""",
    RegexOption.IGNORE_CASE
  )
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

  internal fun hasArabicScript(text: String): Boolean = ARABIC_SCRIPT_REGEX.containsMatchIn(text)

  private fun isUnwantedTranslation(candidate: LrclibTrackResponse, rawTitle: String): Boolean {
    val combined = "${candidate.trackName.orEmpty()} ${candidate.artistName.orEmpty()}"
    return TRANSLATION_NOISE_REGEX.containsMatchIn(combined) &&
      !TRANSLATION_NOISE_REGEX.containsMatchIn(rawTitle)
  }

  internal fun scoreCandidate(
    item: LrclibTrackResponse,
    targetTitle: String,
    targetArtist: String,
    targetDurationSec: Long?,
    requireSynced: Boolean,
    rawInputTitle: String = targetTitle,
    rawInputArtist: String = targetArtist
  ): Double {
    val lyricsField = if (requireSynced) item.syncedLyrics else item.plainLyrics
    if (lyricsField.isNullOrBlank()) return -1.0

    val titleScore = tokenOverlapScore(targetTitle, item.trackName.orEmpty())
    // Reject completely unrelated tracks when searching by broad q=...
    if (titleScore < 0.34) return -1.0

    val artistScore = if (targetArtist.isNotBlank()) {
      tokenOverlapScore(targetArtist, item.artistName.orEmpty())
    } else {
      0.45
    }

    val durationDiff = if (targetDurationSec != null && targetDurationSec > 0L && item.duration != null) {
      abs(item.duration - targetDurationSec.toDouble())
    } else {
      null
    }

    // Never accept an unrelated singer's song just because an English title matches
    if (targetArtist.isNotBlank() && artistScore < 0.35 && !(titleScore >= 0.90 && durationDiff != null && durationDiff <= 3.0)) {
      return -1.0
    }
    if (durationDiff != null && durationDiff > 20.0 && artistScore < 0.75) {
      return -1.0
    }

    val durationScore = if (durationDiff != null) {
      when {
        durationDiff <= 2.5 -> 1.0
        durationDiff <= 6.0 -> 0.85
        durationDiff <= 12.0 -> 0.55
        durationDiff <= 20.0 -> 0.25
        else -> 0.0
      }
    } else {
      0.35
    }

    var total = titleScore * 0.35 + artistScore * 0.40 + durationScore * 0.25

    // Penalize unwanted English versions/translations/romanized covers
    if (isUnwantedTranslation(item, rawInputTitle)) {
      total -= 0.45
    }

    // Strongly prefer Arabic lyrics when metadata contains Arabic script
    val metadataHasArabic = hasArabicScript(rawInputArtist) || hasArabicScript(rawInputTitle)
    val lyricsHasArabic = hasArabicScript(lyricsField)
    if (metadataHasArabic) {
      total += if (lyricsHasArabic) 0.30 else -0.35
    } else if (lyricsHasArabic && !LATIN_SCRIPT_REGEX.containsMatchIn(lyricsField.take(120))) {
      // If artist & duration closely match an Arabic-script song whose title is romanized/English, keep it strong
      if (artistScore >= 0.65 && (durationDiff == null || durationDiff <= 8.0)) {
        total += 0.12
      }
    }

    return total
  }

  private fun pickBestScoredResult(
    candidates: List<LrclibTrackResponse>?,
    targetTitle: String,
    targetArtist: String,
    targetDurationSec: Long?,
    rawInputTitle: String,
    rawInputArtist: String
  ): Pair<LyricsResult, Double>? {
    val list = candidates.orEmpty()
    if (list.isEmpty()) return null

    // Always prefer real synced lyrics first
    val bestSyncedPair = list
      .map {
        it to scoreCandidate(
          item = it,
          targetTitle = targetTitle,
          targetArtist = targetArtist,
          targetDurationSec = targetDurationSec,
          requireSynced = true,
          rawInputTitle = rawInputTitle,
          rawInputArtist = rawInputArtist
        )
      }
      .filter { it.second >= 0.52 }
      .maxByOrNull { it.second }
    if (bestSyncedPair?.first?.syncedLyrics != null) {
      val parsed = parseLrc(bestSyncedPair.first.syncedLyrics!!)
      if (parsed.isNotEmpty()) {
        return LyricsResult(lines = parsed, isSynced = true) to bestSyncedPair.second
      }
    }

    // Store best plain lyrics candidate as fallback
    val bestPlainPair = list
      .map {
        it to scoreCandidate(
          item = it,
          targetTitle = targetTitle,
          targetArtist = targetArtist,
          targetDurationSec = targetDurationSec,
          requireSynced = false,
          rawInputTitle = rawInputTitle,
          rawInputArtist = rawInputArtist
        )
      }
      .filter { it.second >= 0.58 }
      .maxByOrNull { it.second }
    if (bestPlainPair?.first?.plainLyrics != null) {
      val parsedPlain = parsePlainLyrics(bestPlainPair.first.plainLyrics!!)
      if (parsedPlain.isNotEmpty()) {
        return LyricsResult(lines = parsedPlain, isSynced = false) to bestPlainPair.second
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
    var bestSyncedResult: LyricsResult? = null
    var bestSyncedScore = -1.0
    var fallbackPlain: LyricsResult? = null
    var fallbackPlainScore = -1.0

    fun consider(candidate: Pair<LyricsResult, Double>?) {
      if (candidate == null) return
      val (res, score) = candidate
      if (res.isSynced && res.isNotEmpty) {
        if (score > bestSyncedScore) {
          bestSyncedScore = score
          bestSyncedResult = res
        }
      } else if (res.isNotEmpty) {
        if (score > fallbackPlainScore) {
          fallbackPlainScore = score
          fallbackPlain = res
        }
      }
    }

    suspend fun tryDirectGet(a: String, t: String): Pair<LyricsResult, Double>? {
      if (a.isBlank() || t.isBlank()) return null
      val key = "GET|$a|$t"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = apiService.getLyrics(artistName = a, trackName = t, durationSec = durationSec)
        when {
          resp.isSuccessful -> {
            val body = resp.body() ?: return null
            val syncedScore = scoreCandidate(body, t, a, durationSec, requireSynced = true, rawTitle, rawArtist)
            val synced = if (syncedScore >= 0.50) {
              body.syncedLyrics?.takeIf { it.isNotBlank() }?.let { parseLrc(it) }
            } else null
            if (!synced.isNullOrEmpty()) {
              LyricsResult(synced, isSynced = true) to syncedScore
            } else {
              val plainScore = scoreCandidate(body, t, a, durationSec, requireSynced = false, rawTitle, rawArtist)
              val plain = if (plainScore >= 0.55) {
                body.plainLyrics?.takeIf { it.isNotBlank() }?.let { parsePlainLyrics(it) }
              } else null
              if (!plain.isNullOrEmpty()) consider(LyricsResult(plain, isSynced = false) to plainScore)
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

    suspend fun tryPairSearch(a: String, t: String): Pair<LyricsResult, Double>? {
      if (a.isBlank() || t.isBlank()) return null
      val key = "PAIR|$a|$t"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = apiService.searchLyrics(trackName = t, artistName = a)
        when {
          resp.isSuccessful -> {
            val picked = pickBestScoredResult(resp.body(), t, a, durationSec, rawTitle, rawArtist)
            consider(picked)
            if (picked?.first?.isSynced == true) picked else null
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

    suspend fun tryQuerySearch(q: String, targetTitle: String, targetArtist: String): Pair<LyricsResult, Double>? {
      val trimmed = q.replace(WHITESPACE_REGEX, " ").trim()
      if (trimmed.length < 2) return null
      val key = "Q|$trimmed"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = apiService.searchLyricsQuery(query = trimmed)
        when {
          resp.isSuccessful -> {
            val picked = pickBestScoredResult(resp.body(), targetTitle, targetArtist, durationSec, rawTitle, rawArtist)
            consider(picked)
            if (picked?.first?.isSynced == true) picked else null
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

    // Only short-circuit early on a strong confident synced match (>= 0.80)
    fun isStrongHit(pair: Pair<LyricsResult, Double>?): Boolean =
      pair != null && pair.first.isSynced && pair.second >= 0.80

    // Strategy 1: exact GET with raw metadata, then cleaned metadata
    if (isQueryableValue(rawArtist)) {
      val hit1 = tryDirectGet(rawArtist, rawTitle)
      consider(hit1)
      if (isStrongHit(hit1)) return@withContext hit1!!.first
      if (cleanArtist != rawArtist || cleanTitle != rawTitle) {
        val hit2 = tryDirectGet(cleanArtist, cleanTitle)
        consider(hit2)
        if (isStrongHit(hit2)) return@withContext hit2!!.first
      }
    }

    // Strategy 2: structured search by track_name + artist_name
    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      val hit = tryPairSearch(cleanArtist, cleanTitle)
      if (isStrongHit(hit)) return@withContext hit!!.first
    }

    // Strategy 3: if title actually contains "Artist - Title", try that pair too
    if (splitPair != null) {
      val (splitArtist, splitTitle) = splitPair
      val hitGet = tryDirectGet(splitArtist, splitTitle)
      consider(hitGet)
      if (isStrongHit(hitGet)) return@withContext hitGet!!.first
      val hitPair = tryPairSearch(splitArtist, splitTitle)
      if (isStrongHit(hitPair)) return@withContext hitPair!!.first
      val hitQ = tryQuerySearch("$splitArtist $splitTitle", splitTitle, splitArtist)
      if (isStrongHit(hitQ)) return@withContext hitQ!!.first
      val hitSwap = tryPairSearch(splitTitle, splitArtist)
      if (isStrongHit(hitSwap)) return@withContext hitSwap!!.first
    }

    // Strategy 4: broad combined query q="artist title"
    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      val hit = tryQuerySearch("$cleanArtist $cleanTitle", cleanTitle, cleanArtist)
      if (isStrongHit(hit)) return@withContext hit!!.first
    }

    // Strategy 5: title-only broad query (strictly filtered by artist/duration to prevent wrong English songs)
    if (cleanTitle.isNotBlank()) {
      val hit = tryQuerySearch(cleanTitle, cleanTitle, cleanArtist)
      if (isStrongHit(hit)) return@withContext hit!!.first
    }

    // Strategy 6: swapped artist/title (common in Square / local MP3 files)
    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      val hit = tryPairSearch(cleanTitle, cleanArtist)
      if (isStrongHit(hit)) return@withContext hit!!.first
    }

    // Return best synced match across all strategies before falling back to plain lyrics
    bestSyncedResult?.let { return@withContext it }
    fallbackPlain?.let { return@withContext it }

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
