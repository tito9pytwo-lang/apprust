package com.example.media

import android.content.Context
import android.util.Log
import com.example.data.lyrics.CachedLyricsDao
import com.example.data.lyrics.CachedLyricsEntity
import com.example.data.lyrics.LyricsDatabase
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class LyricLine(
  val timeMs: Long,
  val text: String
)

sealed interface LyricsUiState {
  data object Idle : LyricsUiState
  data class Loading(val trackKey: String) : LyricsUiState
  data class SyncedFound(
    val lines: List<LyricLine>,
    val source: String = "LRCLIB",
    val languageCode: String = "und"
  ) : LyricsUiState
  data class PlainOnly(
    val lines: List<LyricLine>,
    val source: String = "LRCLIB",
    val languageCode: String = "und"
  ) : LyricsUiState
  data class OfflineCached(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val source: String = "Room",
    val languageCode: String = "und"
  ) : LyricsUiState
  data class NotFound(val reason: String = "لا توجد كلمات متاحة") : LyricsUiState
}

data class LyricsResult(
  val lines: List<LyricLine>,
  val isSynced: Boolean,
  val source: String = "LRCLIB",
  val languageCode: String = "und",
  val fromCache: Boolean = false,
  val rawLrc: String = "",
  val rawPlain: String = ""
) {
  val isEmpty: Boolean get() = lines.isEmpty()
  val isNotEmpty: Boolean get() = lines.isNotEmpty()

  fun toUiState(): LyricsUiState = when {
    isEmpty -> LyricsUiState.NotFound()
    fromCache -> LyricsUiState.OfflineCached(lines = lines, isSynced = isSynced, source = source, languageCode = languageCode)
    isSynced -> LyricsUiState.SyncedFound(lines = lines, source = source, languageCode = languageCode)
    else -> LyricsUiState.PlainOnly(lines = lines, source = source, languageCode = languageCode)
  }

  companion object {
    val EMPTY = LyricsResult(lines = emptyList(), isSynced = false, source = "NONE")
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

data class LyricsOvhResponse(
  @param:Json(name = "lyrics") val lyrics: String? = null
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

interface LyricsOvhApiService {
  @GET("v1/{artist}/{title}")
  suspend fun getPlainLyrics(
    @Path("artist") artist: String,
    @Path("title") title: String
  ): Response<LyricsOvhResponse>
}

object LyricsRepository {
  private const val TAG = "LyricsRepository"
  private const val LRCLIB_BASE_URL = "https://lrclib.net/"
  private const val LYRICS_OVH_BASE_URL = "https://api.lyrics.ovh/"
  private const val MAX_CACHE_ENTRIES = 120
  private const val NEGATIVE_CACHE_TTL_MS = 5 * 60_000L
  private const val POSITIVE_DISK_TTL_MS = 30L * 24 * 60 * 60_000L
  private const val DURATION_TOLERANCE_SEC = 2.0
  private const val USER_AGENT = "DynamicCapsule/2.1 (Android)"
  private const val LANGUAGE_SAMPLE_LINES = 5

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
  private val WORD_TOKEN_REGEX = Regex("""[\p{L}']+""")
  private val ARABIC_DIACRITICS_REGEX = Regex("""[\u064B-\u065F\u0670\u0640]""")
  private val ARABIC_SCRIPT_REGEX = Regex("""[\u0600-\u06FF]""")
  private val CYRILLIC_SCRIPT_REGEX = Regex("""[\u0400-\u04FF]""")
  private val JAPANESE_KANA_REGEX = Regex("""[\u3040-\u30FF]""")
  private val HANGUL_REGEX = Regex("""[\uAC00-\uD7AF]""")
  private val CJK_REGEX = Regex("""[\u4E00-\u9FFF]""")
  private val LATIN_SCRIPT_REGEX = Regex("""[A-Za-zÀ-ÿ]""")

  private val TRANSLATION_NOISE_REGEX = Regex(
    """(?:\b(?:english\s*(?:version|ver\.?|cover|lyrics|translation|sub(?:titles?)?|dub)|eng\.?\s*(?:ver\.?|version|sub|lyrics)|translated(?:\s+lyrics)?|translation|traduction|traduccion|traducción|romanized|romaji|transliteration|sub\.?\s*en)\b|ترجم[ةه]|مترجم[ةه]?)""",
    RegexOption.IGNORE_CASE
  )
  private val GENERIC_ARTIST_TOKENS = setOf(
    "unknown", "unknown artist", "various artists", "va", "music", "audio", "song",
    "official", "channel", "غير معروف", "فنان غير معروف", "متنوع"
  )

  private val FRENCH_MARKERS = setOf(
    "le", "la", "les", "des", "une", "est", "que", "qui", "dans", "pour", "pas", "plus",
    "je", "tu", "nous", "vous", "mon", "ton", "son", "ma", "ta", "sa", "mes", "tes", "ses",
    "avec", "sur", "tout", "tous", "mais", "sans", "comme", "bien", "rien", "quand", "où",
    "c'est", "j'ai", "n'est", "d'amour", "t'aime", "suis", "fait", "être", "avoir", "vie",
    "coeur", "cœur", "nuit", "jour", "femme", "jamais", "toujours", "dernier", "derniere",
    "dernière", "danse", "chanson", "monde", "veux", "peux", "autre", "encore", "elle", "lui"
  )
  private val SPANISH_MARKERS = setOf(
    "el", "la", "los", "las", "que", "de", "en", "un", "una", "por", "con", "para", "como",
    "pero", "más", "mas", "soy", "eres", "estás", "estas", "quiero", "tengo", "amor", "vida",
    "noche", "corazón", "corazon", "sin", "todo", "cuando", "donde", "dónde", "siempre",
    "nunca", "beso", "alma", "mío", "mio", "tuyo", "solo", "sólo", "este", "esta", "eso",
    "muy", "porque", "también", "tambien", "te", "me", "mi", "tu", "tú", "ya"
  )
  private val GERMAN_MARKERS = setOf(
    "ich", "du", "er", "sie", "wir", "ihr", "der", "die", "das", "und", "ist", "nicht",
    "ein", "eine", "mit", "auf", "für", "von", "zu", "auch", "noch", "nur", "schon",
    "liebe", "herz", "nacht", "leben", "mein", "dein", "kann", "will", "aber", "wenn",
    "was", "wie", "bei", "nach", "über", "aus", "dich", "mich", "sich"
  )
  private val ITALIAN_MARKERS = setOf(
    "che", "non", "per", "con", "una", "sono", "della", "delle", "degli", "amore", "vita",
    "cuore", "notte", "giorno", "sempre", "mai", "tutto", "tutti", "come", "dove", "quando",
    "senza", "mio", "mia", "tuo", "tua", "vorrei", "voglio", "sei", "più", "piu", "ancora",
    "ciao", "occhi", "sole"
  )
  private val PORTUGUESE_MARKERS = setOf(
    "não", "nao", "você", "voce", "para", "com", "uma", "mais", "meu", "minha", "seu", "sua",
    "amor", "vida", "noite", "coração", "coracao", "sem", "tudo", "quando", "onde", "sempre",
    "nunca", "como", "mas", "porque", "também", "tambem", "estou", "quero", "isso", "ele", "ela"
  )
  private val ENGLISH_MARKERS = setOf(
    "the", "and", "you", "your", "that", "this", "with", "for", "from", "have", "has", "not",
    "but", "what", "when", "where", "who", "will", "would", "could", "should", "just", "like",
    "know", "love", "baby", "tonight", "yeah", "oh", "never", "always", "all", "are", "was",
    "were", "been", "they", "them", "their", "she", "her", "his", "him", "i'm", "don't", "can't",
    "it's", "we're", "you're", "ain't", "wanna", "gonna", "feel", "heart", "night", "down",
    "back", "away", "time", "out", "into", "over", "about", "there", "here"
  )

  private val FRENCH_DIACRITICS = Regex("""[éèêëàâçœùûîï]""", RegexOption.IGNORE_CASE)
  private val SPANISH_DIACRITICS = Regex("""[ñ¿¡áíóú]""", RegexOption.IGNORE_CASE)
  private val GERMAN_DIACRITICS = Regex("""[ßäöü]""", RegexOption.IGNORE_CASE)
  private val PORTUGUESE_DIACRITICS = Regex("""[ãõçêô]""", RegexOption.IGNORE_CASE)

  private data class CacheEntry(
    val result: LyricsResult,
    val cachedAtMs: Long,
    val durationSec: Long = 0L
  )

  private val cacheLock = Any()
  private val cache = object : LinkedHashMap<String, CacheEntry>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean {
      return size > MAX_CACHE_ENTRIES
    }
  }

  private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  @Volatile
  private var lyricsDao: CachedLyricsDao? = null

  private val sharedOkHttpClient: OkHttpClient by lazy {
    val userAgentInterceptor = Interceptor { chain ->
      val request = chain.request().newBuilder()
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json")
        .build()
      chain.proceed(request)
    }

    OkHttpClient.Builder()
      .addInterceptor(userAgentInterceptor)
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(9, TimeUnit.SECONDS)
      .callTimeout(14, TimeUnit.SECONDS)
      .build()
  }

  private val sharedMoshi: Moshi by lazy {
    Moshi.Builder()
      .addLast(KotlinJsonAdapterFactory())
      .build()
  }

  private val lrclibService: LrclibApiService by lazy {
    Retrofit.Builder()
      .baseUrl(LRCLIB_BASE_URL)
      .client(sharedOkHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(sharedMoshi))
      .build()
      .create(LrclibApiService::class.java)
  }

  private val lyricsOvhService: LyricsOvhApiService by lazy {
    Retrofit.Builder()
      .baseUrl(LYRICS_OVH_BASE_URL)
      .client(sharedOkHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(sharedMoshi))
      .build()
      .create(LyricsOvhApiService::class.java)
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

  fun initialize(context: Context) {
    if (lyricsDao != null) return
    synchronized(cacheLock) {
      if (lyricsDao != null) return
      runCatching {
        val dao = LyricsDatabase.getInstance(context.applicationContext).cachedLyricsDao()
        lyricsDao = dao
        ioScope.launch {
          runCatching {
            val now = clockMsProvider()
            dao.pruneExpiredNegative(now - NEGATIVE_CACHE_TTL_MS)
            dao.pruneOlderThan(now - POSITIVE_DISK_TTL_MS)
          }.onFailure { err ->
            Log.w(TAG, "Failed to prune local lyrics cache", err)
          }
        }
      }.onFailure { err ->
        Log.e(TAG, "Failed to initialize Room lyrics cache", err)
      }
    }
  }

  fun buildCacheKey(artist: String, title: String): String {
    val normArtist = normalizeForKey(artist)
    val normTitle = normalizeForKey(title)
    return "$normArtist|$normTitle"
  }

  fun buildTrackKey(
    mediaId: String,
    artist: String,
    title: String,
    durationMs: Long
  ): String {
    val base = buildCacheKey(artist, title)
    val durBucket = durationBucketSec(durationMs)
    val cleanMediaId = mediaId.trim()
    return buildString {
      if (cleanMediaId.isNotEmpty()) {
        append("id:").append(cleanMediaId).append('|')
      }
      append(base)
      if (durBucket > 0L) {
        append('|').append(durBucket)
      }
    }
  }

  fun buildDiskCacheKey(artist: String, title: String, durationMs: Long): String {
    val base = buildCacheKey(artist, title)
    val durBucket = durationBucketSec(durationMs)
    return if (durBucket > 0L) "$base|$durBucket" else base
  }

  private fun durationBucketSec(durationMs: Long): Long {
    val sec = durationMs / 1000L
    if (sec <= 0L) return 0L
    return ((sec + 1L) / 2L) * 2L
  }

  internal fun cleanTitleForSearch(raw: String): String {
    var s = raw.trim()
    val pipeParts = s.split(TITLE_PIPE_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
    if (pipeParts.isNotEmpty()) {
      s = pipeParts.first()
    }
    s = s.replace(BRACKET_NOISE_REGEX, "")
    s = s.replace(TITLE_DASH_SUFFIX_REGEX, "")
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
    return left to right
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

  internal fun isUnwantedTranslation(candidate: LrclibTrackResponse, rawTitle: String): Boolean {
    val combined = "${candidate.trackName.orEmpty()} ${candidate.artistName.orEmpty()}"
    return TRANSLATION_NOISE_REGEX.containsMatchIn(combined) &&
      !TRANSLATION_NOISE_REGEX.containsMatchIn(rawTitle)
  }

  /**
   * Lightweight language detector inspecting the first 3–5 non-empty lines of a lyric block.
   * Returns ISO-like code: "ar", "fr", "es", "de", "it", "pt", "en", "ja", "ko", "zh", "ru", or "und".
   */
  internal fun detectLanguageFromLines(lines: List<String>): String {
    val sample = lines.map { it.trim() }.filter { it.isNotEmpty() }.take(LANGUAGE_SAMPLE_LINES)
    if (sample.isEmpty()) return "und"
    val joined = sample.joinToString(" ")
    return detectLanguageFromText(joined)
  }

  internal fun detectLanguageFromText(text: String): String {
    val clean = text.trim()
    if (clean.isEmpty()) return "und"

    val totalLetters = clean.count { it.isLetter() }.coerceAtLeast(1)
    val arabicCount = ARABIC_SCRIPT_REGEX.findAll(clean).count()
    if (arabicCount >= 3 && arabicCount.toFloat() / totalLetters >= 0.30f) return "ar"

    val kanaCount = JAPANESE_KANA_REGEX.findAll(clean).count()
    if (kanaCount >= 2) return "ja"

    val hangulCount = HANGUL_REGEX.findAll(clean).count()
    if (hangulCount >= 2) return "ko"

    val cjkCount = CJK_REGEX.findAll(clean).count()
    if (cjkCount >= 3 && kanaCount == 0) return "zh"

    val cyrillicCount = CYRILLIC_SCRIPT_REGEX.findAll(clean).count()
    if (cyrillicCount >= 3 && cyrillicCount.toFloat() / totalLetters >= 0.30f) return "ru"

    if (!LATIN_SCRIPT_REGEX.containsMatchIn(clean)) return "und"

    val tokens = WORD_TOKEN_REGEX.findAll(clean.lowercase())
      .map { it.value }
      .toList()
    if (tokens.isEmpty()) return "und"

    fun score(markers: Set<String>, diacritics: Regex? = null, diacriticBonus: Int = 2): Int {
      var pts = tokens.count { it in markers }
      if (diacritics != null) {
        val dCount = diacritics.findAll(clean).count()
        pts += (dCount.coerceAtMost(4)) * diacriticBonus
      }
      return pts
    }

    val scores = mapOf(
      "fr" to score(FRENCH_MARKERS, FRENCH_DIACRITICS, 2),
      "es" to score(SPANISH_MARKERS, SPANISH_DIACRITICS, 2),
      "de" to score(GERMAN_MARKERS, GERMAN_DIACRITICS, 2),
      "it" to score(ITALIAN_MARKERS),
      "pt" to score(PORTUGUESE_MARKERS, PORTUGUESE_DIACRITICS, 2),
      "en" to score(ENGLISH_MARKERS)
    )

    val sorted = scores.entries.sortedByDescending { it.value }
    val best = sorted.first()
    val second = sorted.getOrNull(1)?.value ?: 0
    if (best.value == 0) return "und"
    // Require slight confidence margin so short ambiguous lines return "und"
    return if (best.value >= 2 && best.value > second) best.key else "und"
  }

  internal fun inferExpectedLanguageFromMetadata(
    rawArtist: String,
    rawTitle: String
  ): String {
    val combined = "$rawTitle $rawArtist".trim()
    if (combined.isEmpty()) return "und"
    if (hasArabicScript(rawTitle) || hasArabicScript(rawArtist)) return "ar"
    if (JAPANESE_KANA_REGEX.containsMatchIn(rawTitle)) return "ja"
    if (HANGUL_REGEX.containsMatchIn(rawTitle)) return "ko"
    if (CJK_REGEX.containsMatchIn(rawTitle)) return "zh"
    if (CYRILLIC_SCRIPT_REGEX.containsMatchIn(rawTitle)) return "ru"
    if (FRENCH_DIACRITICS.containsMatchIn(rawTitle)) return "fr"
    if (SPANISH_DIACRITICS.containsMatchIn(rawTitle)) return "es"
    if (GERMAN_DIACRITICS.containsMatchIn(rawTitle)) return "de"
    if (PORTUGUESE_DIACRITICS.containsMatchIn(rawTitle)) return "pt"
    // Check strong lexical cues in the title itself
    val titleLang = detectLanguageFromText(rawTitle)
    return if (titleLang != "en") titleLang else "und"
  }

  internal fun isLanguageCompatible(
    expectedLang: String,
    candidateLines: List<LyricLine>,
    rawTitle: String
  ): Pair<Boolean, String> {
    val detected = detectLanguageFromLines(candidateLines.map { it.text })
    if (expectedLang == "und") return true to detected
    if (TRANSLATION_NOISE_REGEX.containsMatchIn(rawTitle)) return true to detected
    if (detected == "und") return true to detected
    if (expectedLang == detected) return true to detected

    // Block cross-script and English translation substitutions for non-English songs
    if (expectedLang == "ar" && detected != "ar") return false to detected
    if (expectedLang in setOf("fr", "es", "de", "it", "pt", "ja", "ko", "zh", "ru") && detected == "en") {
      return false to detected
    }
    if (expectedLang in setOf("ja", "ko", "zh", "ru") && detected != expectedLang) {
      return false to detected
    }
    return true to detected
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

    // Hard-exclude unwanted translation/English version tags when metadata does not request them
    if (isUnwantedTranslation(item, rawInputTitle)) {
      Log.d(TAG, "Excluded translation-tagged candidate: ${item.artistName} - ${item.trackName}")
      return -1.0
    }

    val titleScore = tokenOverlapScore(targetTitle, item.trackName.orEmpty())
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

    if (targetArtist.isNotBlank() && artistScore < 0.35 && !(titleScore >= 0.90 && durationDiff != null && durationDiff <= 3.0)) {
      return -1.0
    }
    if (durationDiff != null && durationDiff > 20.0 && artistScore < 0.75) {
      return -1.0
    }

    val durationScore = if (durationDiff != null) {
      when {
        durationDiff <= DURATION_TOLERANCE_SEC -> 1.0
        durationDiff <= 5.0 -> 0.86
        durationDiff <= 10.0 -> 0.60
        durationDiff <= 20.0 -> 0.28
        else -> 0.0
      }
    } else {
      0.35
    }

    var total = titleScore * 0.35 + artistScore * 0.40 + durationScore * 0.25

    val metadataHasArabic = hasArabicScript(rawInputArtist) || hasArabicScript(rawInputTitle)
    val lyricsHasArabic = hasArabicScript(lyricsField)
    if (metadataHasArabic) {
      total += if (lyricsHasArabic) 0.30 else -0.35
    } else if (lyricsHasArabic && !LATIN_SCRIPT_REGEX.containsMatchIn(lyricsField.take(120))) {
      if (artistScore >= 0.65 && (durationDiff == null || durationDiff <= 8.0)) {
        total += 0.12
      }
    }

    return total
  }

  internal fun pickBestScoredResult(
    candidates: List<LrclibTrackResponse>?,
    targetTitle: String,
    targetArtist: String,
    targetDurationSec: Long?,
    rawInputTitle: String,
    rawInputArtist: String
  ): Pair<LyricsResult, Double>? {
    val list = candidates.orEmpty()
    if (list.isEmpty()) return null

    val expectedLang = inferExpectedLanguageFromMetadata(rawInputArtist, rawInputTitle)

    // Rank synced candidates descending and validate language on first 3–5 non-empty lines
    val rankedSynced = list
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
      .sortedByDescending { it.second }

    for ((candidate, score) in rankedSynced) {
      val rawLrc = candidate.syncedLyrics ?: continue
      val parsed = parseLrc(rawLrc)
      if (parsed.isEmpty()) continue
      val (compatible, detectedLang) = isLanguageCompatible(expectedLang, parsed, rawInputTitle)
      if (!compatible) {
        Log.i(TAG, "Rejected synced candidate due to language mismatch: expected=$expectedLang detected=$detectedLang track=${candidate.trackName}")
        continue
      }
      return LyricsResult(
        lines = parsed,
        isSynced = true,
        source = "LRCLIB",
        languageCode = detectedLang,
        rawLrc = rawLrc,
        rawPlain = candidate.plainLyrics.orEmpty()
      ) to score
    }

    // Fallback to plain lyrics candidates passing the same language check
    val rankedPlain = list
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
      .sortedByDescending { it.second }

    for ((candidate, score) in rankedPlain) {
      val rawPlain = candidate.plainLyrics ?: continue
      val parsedPlain = parsePlainLyrics(rawPlain)
      if (parsedPlain.isEmpty()) continue
      val (compatible, detectedLang) = isLanguageCompatible(expectedLang, parsedPlain, rawInputTitle)
      if (!compatible) {
        Log.i(TAG, "Rejected plain candidate due to language mismatch: expected=$expectedLang detected=$detectedLang track=${candidate.trackName}")
        continue
      }
      return LyricsResult(
        lines = parsedPlain,
        isSynced = false,
        source = "LRCLIB",
        languageCode = detectedLang,
        rawPlain = rawPlain
      ) to score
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

  private fun getValidCachedEntry(key: String, durationSec: Long = 0L): CacheEntry? {
    val now = clockMsProvider()
    return synchronized(cacheLock) {
      val entry = cache[key] ?: return@synchronized null
      if (entry.result.isEmpty && (now - entry.cachedAtMs) > NEGATIVE_CACHE_TTL_MS) {
        cache.remove(key)
        return@synchronized null
      }
      if (durationSec > 0L && entry.durationSec > 0L && abs(entry.durationSec - durationSec) > 3L) {
        return@synchronized null
      }
      entry
    }
  }

  fun getCachedResult(artist: String, title: String, durationMs: Long = 0L): LyricsResult? {
    val durationSec = (durationMs / 1000L).coerceAtLeast(0L)
    val diskKey = buildDiskCacheKey(artist, title, durationMs)
    getValidCachedEntry(diskKey, durationSec)?.let { return it.result }
    return getValidCachedEntry(buildCacheKey(artist, title), durationSec)?.result
  }

  fun getCachedLyrics(artist: String, title: String): List<LyricLine>? {
    return getCachedResult(artist, title)?.lines
  }

  fun removeFromCache(artist: String, title: String, durationMs: Long = 0L) {
    val baseKey = buildCacheKey(artist, title)
    val diskKey = buildDiskCacheKey(artist, title, durationMs)
    synchronized(cacheLock) {
      cache.remove(baseKey)
      cache.remove(diskKey)
    }
    val dao = lyricsDao
    if (dao != null) {
      ioScope.launch {
        runCatching {
          dao.deleteByKey(diskKey)
          if (diskKey != baseKey) dao.deleteByKey(baseKey)
        }.onFailure { err ->
          Log.w(TAG, "Failed to delete lyrics cache entry from Room", err)
        }
      }
    }
  }

  fun clearCache() {
    synchronized(cacheLock) { cache.clear() }
    val dao = lyricsDao
    if (dao != null) {
      ioScope.launch {
        runCatching { dao.clearAll() }
          .onFailure { err -> Log.w(TAG, "Failed to clear Room lyrics cache", err) }
      }
    }
  }

  private suspend fun readFromRoomCache(diskKey: String, baseKey: String): LyricsResult? {
    val dao = lyricsDao ?: return null
    val now = clockMsProvider()
    val entity = runCatching {
      dao.getByKey(diskKey) ?: if (diskKey != baseKey) dao.getByKey(baseKey) else null
    }.onFailure { err ->
      if (err is CancellationException) throw err
      Log.w(TAG, "Room lyrics read failed for $diskKey", err)
    }.getOrNull() ?: return null

    if (entity.isNegative) {
      return if (now - entity.cachedAtMs <= NEGATIVE_CACHE_TTL_MS) {
        LyricsResult.EMPTY.copy(fromCache = true, source = "Room")
      } else {
        null
      }
    }

    val lines = if (entity.isSynced && entity.lrcContent.isNotBlank()) {
      parseLrc(entity.lrcContent)
    } else {
      parsePlainLyrics(entity.plainContent)
    }
    if (lines.isEmpty()) return null
    Log.d(TAG, "Room offline cache HIT key=$diskKey synced=${entity.isSynced} lang=${entity.detectedLanguage}")
    return LyricsResult(
      lines = lines,
      isSynced = entity.isSynced && entity.lrcContent.isNotBlank(),
      source = entity.sourceName.ifBlank { "Room" },
      languageCode = entity.detectedLanguage.ifBlank { "und" },
      fromCache = true,
      rawLrc = entity.lrcContent,
      rawPlain = entity.plainContent
    )
  }

  private suspend fun writeToRoomCache(
    diskKey: String,
    artist: String,
    title: String,
    durationMs: Long,
    result: LyricsResult
  ) {
    val dao = lyricsDao ?: return
    val entity = CachedLyricsEntity(
      trackKey = diskKey,
      artist = artist,
      title = title,
      durationSec = (durationMs / 1000L).coerceAtLeast(0L),
      lrcContent = result.rawLrc.ifBlank {
        if (result.isSynced) result.lines.joinToString("\n") { "[${formatTimestampForLrc(it.timeMs)}]${it.text}" } else ""
      },
      plainContent = result.rawPlain.ifBlank {
        if (!result.isSynced && result.isNotEmpty) result.lines.joinToString("\n") { it.text } else ""
      },
      isSynced = result.isSynced && result.isNotEmpty,
      detectedLanguage = result.languageCode.ifBlank { "und" },
      sourceName = result.source.ifBlank { "LRCLIB" },
      cachedAtMs = clockMsProvider(),
      isNegative = result.isEmpty
    )
    runCatching { dao.upsert(entity) }
      .onFailure { err ->
        if (err is CancellationException) throw err
        Log.w(TAG, "Room lyrics upsert failed for $diskKey", err)
      }
  }

  private fun formatTimestampForLrc(timeMs: Long): String {
    val safe = timeMs.coerceAtLeast(0L)
    val min = safe / 60_000L
    val sec = (safe % 60_000L) / 1000L
    val cs = (safe % 1000L) / 10L
    return "%02d:%02d.%02d".format(min, sec, cs)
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

    val durationSec = (durationMs / 1000L).coerceAtLeast(0L)
    val baseKey = buildCacheKey(rawArtist, rawTitle)
    val diskKey = buildDiskCacheKey(rawArtist, rawTitle, durationMs)

    if (!bypassCache) {
      getValidCachedEntry(diskKey, durationSec)?.let {
        Log.d(TAG, "Memory cache HIT key=$diskKey")
        return it.result.copy(fromCache = it.result.isNotEmpty)
      }
      getValidCachedEntry(baseKey, durationSec)?.let {
        Log.d(TAG, "Memory base cache HIT key=$baseKey")
        return it.result.copy(fromCache = it.result.isNotEmpty)
      }
      readFromRoomCache(diskKey, baseKey)?.let { diskHit ->
        synchronized(cacheLock) {
          cache[diskKey] = CacheEntry(diskHit, clockMsProvider(), durationSec)
        }
        return diskHit
      }
    }

    val resultOverride = customResultFetcher
    val listOverride = customFetcher
    val fetchedResult: LyricsResult? = when {
      resultOverride != null -> {
        try {
          resultOverride(rawArtist, rawTitle, durationMs)
        } catch (ce: CancellationException) {
          throw ce
        } catch (e: Exception) {
          Log.w(TAG, "Custom lyrics result fetcher failed", e)
          null
        }
      }
      listOverride != null -> {
        try {
          val lines = listOverride(rawArtist, rawTitle, durationMs)
          lines?.let {
            val lang = detectLanguageFromLines(it.map { line -> line.text })
            LyricsResult(lines = it, isSynced = it.isNotEmpty(), source = "CUSTOM", languageCode = lang)
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (e: Exception) {
          Log.w(TAG, "Custom lyrics fetcher failed", e)
          null
        }
      }
      else -> {
        fetchFromCascade(rawArtist, rawTitle, durationMs)
      }
    }

    if (fetchedResult != null) {
      val shouldCache = fetchedResult.isNotEmpty || isQueryableValue(rawArtist)
      if (shouldCache) {
        val now = clockMsProvider()
        synchronized(cacheLock) {
          cache[diskKey] = CacheEntry(result = fetchedResult, cachedAtMs = now, durationSec = durationSec)
          cache[baseKey] = CacheEntry(result = fetchedResult, cachedAtMs = now, durationSec = durationSec)
        }
        if (resultOverride == null && listOverride == null) {
          writeToRoomCache(diskKey, rawArtist, rawTitle, durationMs, fetchedResult)
        }
      }
      return fetchedResult
    }
    return LyricsResult.EMPTY
  }

  private suspend fun fetchFromCascade(
    rawArtist: String,
    rawTitle: String,
    durationMs: Long
  ): LyricsResult? = withContext(Dispatchers.IO) {
    val durationSec = (durationMs / 1000L).takeIf { it > 0L }
    val cleanTitle = cleanTitleForSearch(rawTitle)
    val cleanArtist = cleanArtistForSearch(rawArtist)
    val expectedLang = inferExpectedLanguageFromMetadata(rawArtist, rawTitle)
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
        val resp = lrclibService.getLyrics(artistName = a, trackName = t, durationSec = durationSec)
        when {
          resp.isSuccessful -> {
            val body = resp.body() ?: return null
            val syncedScore = scoreCandidate(body, t, a, durationSec, requireSynced = true, rawTitle, rawArtist)
            val synced = if (syncedScore >= 0.50) {
              body.syncedLyrics?.takeIf { it.isNotBlank() }?.let { parseLrc(it) }
            } else null
            if (!synced.isNullOrEmpty()) {
              val (ok, lang) = isLanguageCompatible(expectedLang, synced, rawTitle)
              if (ok) {
                LyricsResult(
                  lines = synced,
                  isSynced = true,
                  source = "LRCLIB",
                  languageCode = lang,
                  rawLrc = body.syncedLyrics.orEmpty(),
                  rawPlain = body.plainLyrics.orEmpty()
                ) to syncedScore
              } else {
                Log.i(TAG, "LRCLIB GET rejected due to language mismatch: expected=$expectedLang detected=$lang for $a - $t")
                null
              }
            } else {
              val plainScore = scoreCandidate(body, t, a, durationSec, requireSynced = false, rawTitle, rawArtist)
              val plain = if (plainScore >= 0.55) {
                body.plainLyrics?.takeIf { it.isNotBlank() }?.let { parsePlainLyrics(it) }
              } else null
              if (!plain.isNullOrEmpty()) {
                val (ok, lang) = isLanguageCompatible(expectedLang, plain, rawTitle)
                if (ok) {
                  consider(
                    LyricsResult(
                      lines = plain,
                      isSynced = false,
                      source = "LRCLIB",
                      languageCode = lang,
                      rawPlain = body.plainLyrics.orEmpty()
                    ) to plainScore
                  )
                }
              }
              null
            }
          }
          resp.code() == 404 -> {
            Log.d(TAG, "LRCLIB GET 404 for $a - $t (duration=${durationSec}s)")
            null
          }
          else -> {
            sawTransientError = true
            Log.w(TAG, "LRCLIB GET HTTP ${resp.code()} for $a - $t")
            null
          }
        }
      } catch (ce: CancellationException) {
        Log.d(TAG, "LRCLIB GET cancelled for $a - $t")
        throw ce
      } catch (e: Exception) {
        sawTransientError = true
        Log.w(TAG, "LRCLIB GET network error for $a - $t", e)
        null
      }
    }

    suspend fun tryPairSearch(a: String, t: String): Pair<LyricsResult, Double>? {
      if (a.isBlank() || t.isBlank()) return null
      val key = "PAIR|$a|$t"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = lrclibService.searchLyrics(trackName = t, artistName = a)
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
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        sawTransientError = true
        Log.w(TAG, "LRCLIB search network error for $a - $t", e)
        null
      }
    }

    suspend fun tryQuerySearch(q: String, targetTitle: String, targetArtist: String): Pair<LyricsResult, Double>? {
      val trimmed = q.replace(WHITESPACE_REGEX, " ").trim()
      if (trimmed.length < 2) return null
      val key = "Q|$trimmed"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = lrclibService.searchLyricsQuery(query = trimmed)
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
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        sawTransientError = true
        Log.w(TAG, "LRCLIB q search network error for $trimmed", e)
        null
      }
    }

    suspend fun tryLyricsOvhFallback(a: String, t: String): LyricsResult? {
      if (a.isBlank() || t.isBlank()) return null
      return try {
        val resp = lyricsOvhService.getPlainLyrics(artist = a, title = t)
        when {
          resp.isSuccessful -> {
            val rawPlain = resp.body()?.lyrics?.trim().orEmpty()
            val parsed = parsePlainLyrics(rawPlain)
            if (parsed.isEmpty()) return null
            val (ok, lang) = isLanguageCompatible(expectedLang, parsed, rawTitle)
            if (!ok) {
              Log.i(TAG, "lyrics.ovh rejected due to language mismatch: expected=$expectedLang detected=$lang for $a - $t")
              return null
            }
            Log.d(TAG, "lyrics.ovh fallback HIT for $a - $t (lang=$lang)")
            LyricsResult(
              lines = parsed,
              isSynced = false,
              source = "lyrics.ovh",
              languageCode = lang,
              rawPlain = rawPlain
            )
          }
          resp.code() == 404 -> {
            Log.d(TAG, "lyrics.ovh 404 for $a - $t")
            null
          }
          else -> {
            sawTransientError = true
            Log.w(TAG, "lyrics.ovh HTTP ${resp.code()} for $a - $t")
            null
          }
        }
      } catch (ce: CancellationException) {
        throw ce
      } catch (e: Exception) {
        sawTransientError = true
        Log.w(TAG, "lyrics.ovh network error for $a - $t", e)
        null
      }
    }

    fun isStrongHit(pair: Pair<LyricsResult, Double>?): Boolean =
      pair != null && pair.first.isSynced && pair.second >= 0.80

    // Primary Source: LRCLIB multi-strategy (synced preferred)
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

    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      val hit = tryPairSearch(cleanArtist, cleanTitle)
      if (isStrongHit(hit)) return@withContext hit!!.first
    }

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

    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      val hit = tryQuerySearch("$cleanArtist $cleanTitle", cleanTitle, cleanArtist)
      if (isStrongHit(hit)) return@withContext hit!!.first
    }

    if (cleanTitle.isNotBlank()) {
      val hit = tryQuerySearch(cleanTitle, cleanTitle, cleanArtist)
      if (isStrongHit(hit)) return@withContext hit!!.first
    }

    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      val hit = tryPairSearch(cleanTitle, cleanArtist)
      if (isStrongHit(hit)) return@withContext hit!!.first
    }

    bestSyncedResult?.let { return@withContext it }

    // Secondary Fallback Source: lyrics.ovh (plain text) before using weaker plain match
    if (fallbackPlain == null && cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      tryLyricsOvhFallback(cleanArtist, cleanTitle)?.let { return@withContext it }
      if (splitPair != null) {
        tryLyricsOvhFallback(splitPair.first, splitPair.second)?.let { return@withContext it }
      }
    }

    // Last resort: plain lyrics from LRCLIB
    fallbackPlain?.let { return@withContext it }

    // Do not negative-cache transient network / 5xx / 429 failures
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
