package com.example.media

import android.content.Context
import android.util.Log
import com.example.data.lyrics.CachedLyricsDao
import com.example.data.lyrics.CachedLyricsEntity
import com.example.data.lyrics.LyricsDatabase
import com.example.data.lyrics.TrackLyricsOffsetDao
import com.example.data.lyrics.TrackLyricsOffsetEntity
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
  @param:Json(name = "albumName") val albumName: String? = null,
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
    @Query("album_name") albumName: String? = null,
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
  private const val CACHE_SCHEMA_VERSION = "v2:"
  private const val NEGATIVE_CACHE_TTL_MS = 5 * 60_000L
  private const val POSITIVE_DISK_TTL_MS = 30L * 24 * 60 * 60_000L
  private const val DURATION_TOLERANCE_SEC = 2.0
  private const val MAX_DURATION_DIFF_SEC = 15.0
  private const val USER_AGENT = "DynamicCapsule/2.2 (Android)"
  private const val LANGUAGE_SAMPLE_LINES = 20

  private val TIMESTAMP_REGEX = Regex("""\[\s*(\d{1,3}):(\d{2})(?:[.,:](\d{1,3}))?\s*]""")
  private val HOUR_TIMESTAMP_REGEX = Regex("""\[\s*(\d{1,2}):(\d{2}):(\d{2})(?:[.,:](\d{1,3}))?\s*]""")
  private val INLINE_WORD_TIMESTAMP_REGEX = Regex("""<\s*\d{1,3}:\d{2}(?:[.,:]\d{1,3})?\s*>""")
  private val LRC_TAG_LINE_REGEX = Regex("""^\s*\[[a-zA-Z]{2,10}:.*]\s*$""")
  private val INVISIBLE_EDGE_CHARS_REGEX = Regex("""^[\uFEFF\u200E\u200F\u202A-\u202E\u2066-\u2069\s]+|[\uFEFF\u200E\u200F\u202A-\u202E\u2066-\u2069\s]+$""")
  private val OFFSET_REGEX = Regex("""\[\s*offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
  private val WHITESPACE_REGEX = Regex("""\s+""")
  private val APOSTROPHE_REGEX = Regex("""['’`ʼ]""")
  private val LEADING_ARTICLE_REGEX = Regex("""^(?:the|dj)\s+""", RegexOption.IGNORE_CASE)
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
  // Require whitespace around Arabic conjunction 'و' and Latin word separators so names like 'عمرو دياب', 'فيروز', 'أم كلثوم', 'وائل' are never split.
  private val ARTIST_MULTI_REGEX = Regex("""(?:\s*(?:,|&|;)\s*|\s+(?:feat\.?|ft\.?|x|and|with|و)\s+)""", RegexOption.IGNORE_CASE)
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
  private val ARABIZI_TOKEN_REGEX = Regex("""\b(?=[a-z0-9]*[a-z])[a-z]*[235789][a-z235789]*\b""", RegexOption.IGNORE_CASE)

  private val TRANSLATION_NOISE_REGEX = Regex(
    """(?:\b(?:english\s*(?:version|ver\.?|cover|lyrics|translation|sub(?:titles?)?|dub)|eng\.?\s*(?:ver\.?|version|sub|lyrics)|en\.?\s*(?:ver\.?|version|sub|translation)|translated(?:\s+lyrics)?|translation|traduction|traduccion|traducción|romanized|romaji|transliteration|arabizi|franco(?:\s*arab)?|sub\.?\s*en)\b|[\(\[]\s*(?:en|eng|english)\s*[\)\]]|ترجم[ةه]|مترجم[ةه]?|بالانجليزي[ةه]?|بالإنجليزي[ةه]?|انجليزي[ةه]?|إنجليزي[ةه]?|مع\s*الترجم[ةه]|رومنة|رومانجي|كاريوكي)""",
    RegexOption.IGNORE_CASE
  )
  private val GENERIC_ARTIST_TOKENS = setOf(
    "unknown", "unknown artist", "various artists", "va", "music", "audio", "song",
    "official", "channel", "غير معروف", "فنان غير معروف", "متنوع"
  )
  private val GENERIC_ALBUM_TOKENS = setOf(
    "unknown", "unknown album", "single", "ep", "album", "ost", "soundtrack",
    "غير معروف", "البوم غير معروف", "منفرد", "اغنيه منفرده"
  )
  private val LIKELY_ARABIC_ARTISTS = setOf(
    "amr diab", "mohamed ramadan", "mohammed ramadan", "tamer hosny", "tamer ashour", "tamer ashoor",
    "elissa", "nancy ajram", "sherine", "shereen", "sherine abdel wahab", "wegz", "marwan pablo",
    "marwan moussa", "afroto", "lege cy", "cairokee", "fairuz", "fairouz", "fayrouz",
    "umm kulthum", "om kalthoum", "oum kalthoum", "abdel halim", "abdel halim hafez", "warda",
    "george wassouf", "wael kfoury", "ragheb alama", "kadim al sahir", "kazem el saher",
    "saad lamjarred", "hussein al jassmi", "hussain al jassmi", "myriam fares", "carole samaha",
    "nawal al zoghbi", "yara", "majida el roumi", "saber rebai", "hamaki", "mohamed hamaki",
    "ramy sabry", "ramy gamal", "bahaa sultan", "ahmed saad", "assala", "asala", "angham",
    "hassan shakosh", "hamo beka", "omar kamal", "mohamed mounir", "hani shaker", "hisham abbas",
    "mostafa amar", "ehab tawfik", "cheb khaled", "cheb mami", "balti", "soolking", "dystinct",
    "saint levant", "elyanna", "nassif zeytoun", "ziad bourji", "melhem zein", "assi el hallani",
    "fadel shaker", "fadl shaker", "majid al mohandis", "rashed al majed", "abdul majeed abdullah",
    "mohammed abdu", "ahlam", "balqees", "maher zain", "sami yusuf", "humood alkhudher",
    "elgrandetoto", "didine canon", "zouhair bahaoui", "dounia batma", "latifa", "tul8te",
    "shabjdeed", "massar egbari", "sharmoofers", "mohammed assaf", "joseph attieh", "samira said",
    "najwa karam", "haifa wehbe", "maya diab", "rouby", "hakim", "ahmed sheba", "reda el bahrawy",
    "mahmoud el esseily", "aziz maraka", "adonis", "jadal", "autostrad", "hamza namira",
    "muslim", "essam sasa", "disco misr", "siilawy", "big sam", "al shami", "shami",
    "bissan ismail", "walid toufic", "najat", "fayza ahmed", "farid al atrash", "asmahan",
    "dalida", "souad massi", "amr mostafa", "mohamed fouad", "medhat saleh", "ali el haggar",
    "ahmed kamel", "zap tharwat", "amir eid", "ramy ayach", "joseph attiyeh",
    "nawal", "moustafa hagag", "mustafa hajaj", "mahmoud ellithy", "saad el soghayar",
    "ahmed ezzat", "karim mahmoud", "hatem ammor", "douzi", "aminux", "manal", "tagne", "lartiste"
  )
  private val TRANSLITERATED_ARABIC_TITLE_TOKENS = setOf(
    "habibi", "habiby", "habibti", "tamally", "maak", "omri", "omry", "enta", "enti",
    "albi", "alby", "qalbi", "galbi", "galby", "rouhi", "rohi", "hayati", "hayaty",
    "gharam", "leila", "laila", "layla", "layali", "boshret", "kheir", "sawah", "tabtab",
    "bahebak", "bahibak", "bhebak", "behebak", "ahebak", "baddi", "doub", "kalam", "eneih",
    "bakht", "mafeesh", "mish", "mesh", "aarefa", "qamar", "amar", "dounia", "donia", "dunya",
    "salama", "wallah", "yalla", "daqaat", "daqat", "shokran", "sabah", "helwa", "eyoun",
    "oyoun", "ayoun", "nour", "noor", "zay", "assal", "maktoub", "fakerni", "nasini",
    "baeed", "anny", "waheshni", "ghali", "ghaly", "keda", "ezzay", "ezay", "emta", "leih",
    "fein", "wenta", "wenti", "bta3", "ashan", "haga", "saheb", "khalas", "khlas", "bint",
    "welad", "wlad", "elhob", "el7ob", "hobb", "hawak", "waqt", "ya", "masr", "beirut",
    "baghdad", "mahragan", "tarab", "salam", "amira", "ammar", "ghazal", "ahla", "shoq", "shouq"
  )
  private val ROMANIZED_ARABIC_LYRIC_TOKENS = setOf(
    "habibi", "habiby", "habibti", "ana", "enta", "enti", "entom", "ehna", "albi", "alby",
    "qalbi", "galbi", "galby", "rouhi", "rohi", "hayati", "hayaty", "omri", "omry", "ya",
    "maak", "maaya", "wayak", "bahebak", "bahibak", "bhebak", "baddi", "badi", "mesh",
    "mish", "keda", "kda", "wallah", "walah", "yalla", "law", "hatta", "baeed", "anny",
    "dounia", "donia", "dunya", "leila", "layla", "layali", "gharam", "kalam", "haga",
    "ashan", "ezzay", "ezay", "emta", "leih", "fein", "wenta", "wenti", "kol", "koll",
    "khalas", "saheb", "hobb", "el", "ely", "elli", "bta3", "hawak", "eyoun", "oyoun",
    "nour", "noor", "sawt", "ghali", "waheshni", "tamally", "helwa", "shoft", "shuft"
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

  @Volatile
  private var trackOffsetDao: TrackLyricsOffsetDao? = null

  private val trackOffsets = mutableMapOf<String, Int>()
  private val loadedOffsetMissingKeys = mutableSetOf<String>()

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
    if (lyricsDao != null && trackOffsetDao != null) return
    synchronized(cacheLock) {
      if (lyricsDao != null && trackOffsetDao != null) return
      runCatching {
        val db = LyricsDatabase.getInstance(context.applicationContext)
        val needPrune = lyricsDao == null
        if (lyricsDao == null) {
          lyricsDao = db.cachedLyricsDao()
        }
        if (trackOffsetDao == null) {
          trackOffsetDao = db.trackLyricsOffsetDao()
        }
        if (needPrune) {
          val dao = lyricsDao!!
          ioScope.launch {
            runCatching {
              val now = clockMsProvider()
              dao.pruneExpiredNegative(now - NEGATIVE_CACHE_TTL_MS)
              dao.pruneOlderThan(now - POSITIVE_DISK_TTL_MS)
            }.onFailure { err ->
              Log.w(TAG, "Failed to prune local lyrics cache", err)
            }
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

  fun buildDiskCacheKey(artist: String, title: String, durationMs: Long, album: String = ""): String {
    val base = buildCacheKey(artist, title)
    val durBucket = durationBucketSec(durationMs)
    val cleanAlbum = normalizeAlbumForKey(album)
    return buildString {
      append(CACHE_SCHEMA_VERSION).append(base)
      if (durBucket > 0L) {
        append('|').append(durBucket)
      }
      if (cleanAlbum.isNotEmpty()) {
        append("|a:").append(cleanAlbum)
      }
    }
  }

  private fun normalizeAlbumForKey(album: String): String {
    val cleaned = cleanTitleForSearch(album)
    if (cleaned.isBlank()) return ""
    val norm = normalizeArabicAndText(cleaned)
    return if (norm.isEmpty() || norm in GENERIC_ALBUM_TOKENS) "" else norm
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
    s = s.replace("\"", "").replace("’", "'").replace("`", "'")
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

  private fun stripArtistSuffixesOnly(raw: String): String {
    val trimmed = raw.trim()
    if (isGenericArtist(trimmed)) return ""
    val withoutTopic = trimmed.replace(ARTIST_TOPIC_REGEX, "").trim()
    return if (isGenericArtist(withoutTopic)) "" else withoutTopic.replace(WHITESPACE_REGEX, " ").trim()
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

  private fun isGenericAlbum(raw: String): Boolean {
    val norm = normalizeArabicAndText(raw)
    return norm.isEmpty() || norm in GENERIC_ALBUM_TOKENS
  }

  private fun normalizeArabicAndText(raw: String): String {
    return raw.trim()
      .lowercase()
      .replace(ARABIC_DIACRITICS_REGEX, "")
      .replace('أ', 'ا')
      .replace('إ', 'ا')
      .replace('آ', 'ا')
      .replace('ٱ', 'ا')
      .replace('ؤ', 'و')
      .replace('ئ', 'ي')
      .replace('ة', 'ه')
      .replace('ى', 'ي')
      .replace(APOSTROPHE_REGEX, "")
      .replace(NON_ALNUM_REGEX, " ")
      .replace(WHITESPACE_REGEX, " ")
      .trim()
  }

  private fun stripLeadingArticle(norm: String): String {
    val stripped = norm.replace(LEADING_ARTICLE_REGEX, "").trim()
    return if (stripped.isNotEmpty()) stripped else norm
  }

  private fun toPhoneticSkeletonToken(rawToken: String): String {
    if (rawToken.isEmpty()) return ""
    val sb = StringBuilder()
    var i = 0
    val s = rawToken.lowercase()
    while (i < s.length) {
      val ch = s[i]
      val next = s.getOrNull(i + 1)
      when {
        // Multi-char Latin digraphs
        ch == 's' && next == 'h' -> { sb.append('S'); i += 2; continue }
        ch == 'c' && next == 'h' -> { sb.append('S'); i += 2; continue }
        ch == 'k' && next == 'h' -> { sb.append('X'); i += 2; continue }
        ch == 'g' && next == 'h' -> { sb.append('G'); i += 2; continue }
        ch == 'p' && next == 'h' -> { sb.append('f'); i += 2; continue }
        ch == 't' && next == 'h' -> { sb.append('t'); i += 2; continue }
        ch == 'd' && next == 'h' -> { sb.append('d'); i += 2; continue }
        // Arabic consonants
        ch == 'ب' -> sb.append('b')
        ch == 'ت' || ch == 'ط' || ch == 'ث' -> sb.append('t')
        ch == 'ج' -> sb.append('j')
        ch == 'ح' || ch == 'ه' || ch == 'ة' -> sb.append('h')
        ch == 'خ' -> sb.append('X')
        ch == 'د' || ch == 'ذ' || ch == 'ض' -> sb.append('d')
        ch == 'ر' -> sb.append('r')
        ch == 'ز' || ch == 'ظ' -> sb.append('z')
        ch == 'س' || ch == 'ص' -> sb.append('s')
        ch == 'ش' -> sb.append('S')
        ch == 'غ' -> sb.append('G')
        ch == 'ف' -> sb.append('f')
        ch == 'ق' || ch == 'ك' -> sb.append('k')
        ch == 'ل' -> sb.append('l')
        ch == 'م' -> sb.append('m')
        ch == 'ن' -> sb.append('n')
        ch == 'و' -> {
          // Keep initial 'و' (e.g. وائل / وسوف / ويجز), drop medial/final long vowel 'و'
          if (sb.isEmpty()) sb.append('w')
        }
        ch == 'ي' || ch == 'ى' -> {
          if (sb.isEmpty()) sb.append('y')
        }
        // Vowels & weak glottals dropped across Arabic/Latin
        ch == 'ا' || ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ع' || ch == 'ء' || ch == 'ؤ' || ch == 'ئ' -> Unit
        ch == 'a' || ch == 'e' || ch == 'i' || ch == 'o' || ch == 'u' -> Unit
        ch == 'y' -> if (sb.isEmpty()) sb.append('y')
        ch == 'w' -> if (sb.isEmpty()) sb.append('w')
        ch == 'c' -> sb.append(if (next == 'e' || next == 'i' || next == 'y') 's' else 'k')
        ch == 'g' -> sb.append('j')
        ch == 'q' -> sb.append('k')
        ch == 'p' -> sb.append('b')
        ch == 'v' -> sb.append('f')
        ch in 'b'..'z' -> sb.append(ch)
        ch == '7' -> sb.append('h')
        ch == '5' -> sb.append('X')
      }
      i++
    }
    // Collapse consecutive duplicate consonants (e.g. tamally -> tml, habibi -> hbb stays distinct from hb)
    val collapsed = StringBuilder()
    for (c in sb) {
      if (collapsed.isEmpty() || collapsed.last() != c) {
        collapsed.append(c)
      }
    }
    return collapsed.toString()
  }

  private fun crossScriptSkeletonScore(target: String, candidate: String): Double {
    if (hasArabicScript(target) == hasArabicScript(candidate)) return 0.0
    val tTokens = normalizeArabicAndText(target).split(' ').filter { it.isNotEmpty() }
      .map { toPhoneticSkeletonToken(it) }.filter { it.isNotEmpty() }
    val cTokens = normalizeArabicAndText(candidate).split(' ').filter { it.isNotEmpty() }
      .map { toPhoneticSkeletonToken(it) }.filter { it.isNotEmpty() }
    if (tTokens.isEmpty() || cTokens.isEmpty()) return 0.0
    if (tTokens == cTokens) {
      val totalLen = tTokens.sumOf { it.length }
      return if (totalLen >= 3) 0.94 else 0.0
    }
    val tSet = tTokens.toSet()
    val cSet = cTokens.toSet()
    val inter = tSet.intersect(cSet).size.toDouble()
    val union = tSet.union(cSet).size.toDouble()
    if (inter == 0.0 || union == 0.0) return 0.0
    val jaccard = inter / union
    return if (jaccard >= 0.75) jaccard * 0.92 else 0.0
  }

  private fun symmetricTokenScore(targetNorm: String, candidateNorm: String): Double {
    if (targetNorm.isEmpty() || candidateNorm.isEmpty()) return 0.0
    if (targetNorm == candidateNorm) return 1.0
    val tTokens = targetNorm.split(' ').filter { it.isNotEmpty() }.toSet()
    val cTokens = candidateNorm.split(' ').filter { it.isNotEmpty() }.toSet()
    if (tTokens.isEmpty() || cTokens.isEmpty()) return 0.0
    val inter = tTokens.intersect(cTokens).size.toDouble()
    if (inter == 0.0) return 0.0
    val union = tTokens.union(cTokens).size.toDouble()
    // Symmetric Jaccard prevents 'Ahmed' matching 'Ahmed Saad' or 'Love' matching 'Love Story' with 1.0
    return inter / union
  }

  private fun splitArtistEntities(rawArtist: String): List<String> {
    return rawArtist.replace(ARTIST_TOPIC_REGEX, "")
      .split(ARTIST_MULTI_REGEX)
      .map { stripLeadingArticle(normalizeArabicAndText(it)) }
      .filter { it.isNotEmpty() && it !in GENERIC_ARTIST_TOKENS }
      .distinct()
  }

  internal fun titleSimilarityScore(target: String, candidate: String): Double {
    val tNorm = normalizeArabicAndText(cleanTitleForSearch(target))
    val cNorm = normalizeArabicAndText(cleanTitleForSearch(candidate))
    if (tNorm.isEmpty() || cNorm.isEmpty()) return 0.0
    if (tNorm == cNorm) return 1.0
    val direct = symmetricTokenScore(tNorm, cNorm)
    val articleFree = symmetricTokenScore(stripLeadingArticle(tNorm), stripLeadingArticle(cNorm))
    val crossScript = crossScriptSkeletonScore(cleanTitleForSearch(target), cleanTitleForSearch(candidate))
    return maxOf(direct, articleFree * 0.98, crossScript)
  }

  internal fun artistSimilarityScore(target: String, candidate: String): Double {
    val tNorm = stripLeadingArticle(normalizeArabicAndText(target.replace(ARTIST_TOPIC_REGEX, "")))
    val cNorm = stripLeadingArticle(normalizeArabicAndText(candidate.replace(ARTIST_TOPIC_REGEX, "")))
    if (tNorm.isEmpty() || cNorm.isEmpty()) return 0.0
    if (tNorm == cNorm) return 1.0

    val tEntities = splitArtistEntities(target)
    val cEntities = splitArtistEntities(candidate)
    if (tEntities.isNotEmpty() && cEntities.isNotEmpty()) {
      // Exact collaborator entity match (e.g., "Drake, Future" vs "Drake" or "Drake feat. Rihanna")
      val tSet = tEntities.toSet()
      val cSet = cEntities.toSet()
      if (tSet == cSet) return 1.0
      val sharedEntities = tSet.intersect(cSet)
      if (sharedEntities.isNotEmpty()) {
        val primaryMatches = tEntities.first() in cSet || cEntities.first() in tSet
        if (primaryMatches && (tSet.size > 1 || cSet.size > 1)) {
          return 0.90
        }
      }
      // Best pairwise score across multi-artist lists (never matches "Ahmed" with "Ahmed Saad" because neither contains a separator)
      var bestPair = 0.0
      for (t in tEntities) {
        for (c in cEntities) {
          val pairScore = maxOf(
            symmetricTokenScore(t, c),
            crossScriptSkeletonScore(t, c)
          )
          if (pairScore > bestPair) bestPair = pairScore
        }
      }
      if (bestPair >= 0.90 && (tEntities.size > 1 || cEntities.size > 1)) {
        return bestPair * 0.94
      }
      if (tEntities.size == 1 && cEntities.size == 1) {
        return bestPair
      }
    }

    return maxOf(
      symmetricTokenScore(tNorm, cNorm),
      crossScriptSkeletonScore(target, candidate)
    )
  }

  internal fun albumSimilarityScore(targetAlbum: String, candidateAlbum: String): Double {
    if (isGenericAlbum(targetAlbum) || isGenericAlbum(candidateAlbum)) return -1.0
    val tNorm = normalizeArabicAndText(cleanTitleForSearch(targetAlbum))
    val cNorm = normalizeArabicAndText(cleanTitleForSearch(candidateAlbum))
    if (tNorm.isEmpty() || cNorm.isEmpty()) return -1.0
    if (tNorm == cNorm) return 1.0
    return maxOf(
      symmetricTokenScore(tNorm, cNorm),
      crossScriptSkeletonScore(cleanTitleForSearch(targetAlbum), cleanTitleForSearch(candidateAlbum))
    )
  }

  internal fun hasArabicScript(text: String): Boolean = ARABIC_SCRIPT_REGEX.containsMatchIn(text)

  internal fun isLikelyArabicArtist(rawArtist: String): Boolean {
    if (rawArtist.isBlank()) return false
    if (hasArabicScript(rawArtist)) return true
    return splitArtistEntities(rawArtist).any { it in LIKELY_ARABIC_ARTISTS }
  }

  internal fun isLikelyArabicTitle(rawTitle: String): Boolean {
    if (rawTitle.isBlank()) return false
    if (hasArabicScript(rawTitle)) return true
    val clean = cleanTitleForSearch(rawTitle)
    if (ARABIZI_TOKEN_REGEX.containsMatchIn(clean)) return true
    val tokens = normalizeArabicAndText(clean).split(' ').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return false
    val hits = tokens.count { it in TRANSLITERATED_ARABIC_TITLE_TOKENS }
    return hits >= 1 && (hits.toDouble() / tokens.size >= 0.40 || hits >= 2)
  }

  internal fun isLikelyArabicMetadata(rawArtist: String, rawTitle: String, rawAlbum: String = ""): Boolean {
    return hasArabicScript(rawArtist) ||
      hasArabicScript(rawTitle) ||
      hasArabicScript(rawAlbum) ||
      isLikelyArabicArtist(rawArtist) ||
      isLikelyArabicTitle(rawTitle)
  }

  internal fun isUnwantedTranslation(candidate: LrclibTrackResponse, rawTitle: String): Boolean {
    val combined = "${candidate.trackName.orEmpty()} ${candidate.artistName.orEmpty()} ${candidate.albumName.orEmpty()}"
    return TRANSLATION_NOISE_REGEX.containsMatchIn(combined) &&
      !TRANSLATION_NOISE_REGEX.containsMatchIn(rawTitle)
  }

  internal fun hasLrcTimestamps(text: String): Boolean {
    return TIMESTAMP_REGEX.findAll(text).take(2).count() >= 2 ||
      HOUR_TIMESTAMP_REGEX.findAll(text).take(2).count() >= 2
  }

  private fun isRomanizedArabicText(clean: String): Boolean {
    if (ARABIC_SCRIPT_REGEX.containsMatchIn(clean)) return false
    val tokens = WORD_TOKEN_REGEX.findAll(clean.lowercase()).map { it.value }.toList()
    if (tokens.size < 4) return false
    val arabiziMatches = ARABIZI_TOKEN_REGEX.findAll(clean).count()
    if (arabiziMatches >= 2) return true
    val romanHits = tokens.count { it in ROMANIZED_ARABIC_LYRIC_TOKENS }
    val englishHits = tokens.count { it in ENGLISH_MARKERS }
    val frenchHits = tokens.count { it in FRENCH_MARKERS }
    return romanHits >= 3 && romanHits >= englishHits && romanHits >= frenchHits &&
      romanHits.toFloat() / tokens.size.toFloat() >= 0.14f
  }

  private fun sampleRepresentativeLines(lines: List<String>, maxLines: Int = LANGUAGE_SAMPLE_LINES): List<String> {
    val nonEmpty = lines.map { it.trim() }.filter { it.isNotEmpty() }
    if (nonEmpty.size <= maxLines) return nonEmpty
    val result = ArrayList<String>(maxLines)
    val step = (nonEmpty.size - 1).toDouble() / (maxLines - 1).coerceAtLeast(1)
    var lastIdx = -1
    for (i in 0 until maxLines) {
      val idx = (i * step).toInt().coerceIn(0, nonEmpty.lastIndex)
      if (idx != lastIdx) {
        result.add(nonEmpty[idx])
        lastIdx = idx
      }
    }
    return result
  }

  /**
   * Lightweight language detector sampling evenly distributed lines across a lyric block.
   * Returns ISO-like code: "ar", "ar-Latn", "fr", "es", "de", "it", "pt", "en", "ja", "ko", "zh", "ru", or "und".
   */
  internal fun detectLanguageFromLines(lines: List<String>): String {
    val sample = sampleRepresentativeLines(lines)
    if (sample.isEmpty()) return "und"
    val joined = sample.joinToString(" ")
    return detectLanguageFromText(joined)
  }

  internal fun detectLanguageFromText(text: String): String {
    val clean = text.trim()
    if (clean.isEmpty()) return "und"

    val totalLetters = clean.count { it.isLetter() }.coerceAtLeast(1)
    val arabicCount = ARABIC_SCRIPT_REGEX.findAll(clean).count()
    val arabicRatio = arabicCount.toFloat() / totalLetters
    // Recognize Arabic even in bilingual tracks with an English intro/chorus
    if ((arabicCount >= 3 && arabicRatio >= 0.30f) || (arabicCount >= 6 && arabicRatio >= 0.20f)) return "ar"

    val kanaCount = JAPANESE_KANA_REGEX.findAll(clean).count()
    if (kanaCount >= 2) return "ja"

    val hangulCount = HANGUL_REGEX.findAll(clean).count()
    if (hangulCount >= 2) return "ko"

    val cjkCount = CJK_REGEX.findAll(clean).count()
    if (cjkCount >= 3 && kanaCount == 0) return "zh"

    val cyrillicCount = CYRILLIC_SCRIPT_REGEX.findAll(clean).count()
    if (cyrillicCount >= 3 && cyrillicCount.toFloat() / totalLetters >= 0.30f) return "ru"

    if (!LATIN_SCRIPT_REGEX.containsMatchIn(clean)) return "und"

    if (isRomanizedArabicText(clean)) return "ar-Latn"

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
    rawTitle: String,
    rawAlbum: String = ""
  ): String {
    val combined = "$rawTitle $rawArtist $rawAlbum".trim()
    if (combined.isEmpty()) return "und"
    if (hasArabicScript(rawTitle) || hasArabicScript(rawArtist) || hasArabicScript(rawAlbum)) return "ar"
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
    return if (titleLang != "en" && titleLang != "ar-Latn") titleLang else "und"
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

  private fun extractLyricsForMode(item: LrclibTrackResponse, requireSynced: Boolean): Pair<String, Boolean>? {
    if (requireSynced) {
      val synced = item.syncedLyrics?.takeIf { it.isNotBlank() && parseLrc(it).isNotEmpty() }
      if (synced != null) return synced to true
      // Some LRCLIB uploads accidentally store LRC-timestamped lyrics in plainLyrics
      val embedded = item.plainLyrics?.takeIf { it.isNotBlank() && hasLrcTimestamps(it) && parseLrc(it).size >= 2 }
      if (embedded != null) return embedded to true
      return null
    }
    val plain = item.plainLyrics?.takeIf { it.isNotBlank() } ?: return null
    return plain to hasLrcTimestamps(plain)
  }

  private fun stripLrcMarkupForLanguage(raw: String): List<String> {
    return raw.lineSequence()
      .map { it.replace(INVISIBLE_EDGE_CHARS_REGEX, "") }
      .filter { it.isNotEmpty() && !LRC_TAG_LINE_REGEX.matches(it) }
      .map { line ->
        line.replace(HOUR_TIMESTAMP_REGEX, " ")
          .replace(TIMESTAMP_REGEX, " ")
          .replace(INLINE_WORD_TIMESTAMP_REGEX, "")
          .trim()
      }
      .filter { it.isNotEmpty() }
      .toList()
  }

  internal fun scoreCandidate(
    item: LrclibTrackResponse,
    targetTitle: String,
    targetArtist: String,
    targetDurationSec: Long?,
    requireSynced: Boolean,
    rawInputTitle: String = targetTitle,
    rawInputArtist: String = targetArtist,
    targetAlbum: String = "",
    rawInputAlbum: String = targetAlbum
  ): Double {
    val lyricsPayload = extractLyricsForMode(item, requireSynced) ?: return -1.0
    val rawLyricsText = lyricsPayload.first

    // Hard-exclude unwanted translation/English version tags when metadata does not request them
    if (isUnwantedTranslation(item, rawInputTitle)) {
      Log.d(TAG, "Excluded translation-tagged candidate: ${item.artistName} - ${item.trackName}")
      return -1.0
    }

    val titleScore = titleSimilarityScore(targetTitle, item.trackName.orEmpty())
    if (titleScore < 0.55) return -1.0

    val cleanTargetArtist = stripArtistSuffixesOnly(targetArtist)
    val hasTargetArtist = cleanTargetArtist.isNotBlank()
    val artistScore = if (hasTargetArtist) {
      artistSimilarityScore(cleanTargetArtist, item.artistName.orEmpty())
    } else {
      0.50
    }

    val durationDiff = if (targetDurationSec != null && targetDurationSec > 0L && item.duration != null && item.duration > 0.0) {
      abs(item.duration - targetDurationSec.toDouble())
    } else {
      null
    }

    // Strict artist guard: never return another artist's song just because title & duration coincide
    if (hasTargetArtist && artistScore < 0.60) {
      return -1.0
    }
    if (!hasTargetArtist && !(titleScore >= 0.90 && durationDiff != null && durationDiff <= 3.0)) {
      return -1.0
    }

    // Strict duration guard: reject different tracks sharing the same artist and title
    if (durationDiff != null && durationDiff > MAX_DURATION_DIFF_SEC) {
      return -1.0
    }

    val albumScore = albumSimilarityScore(targetAlbum, item.albumName.orEmpty())
    if (albumScore == 0.0 && durationDiff != null && durationDiff > 8.0) {
      return -1.0
    }

    val durationScore = if (durationDiff != null) {
      when {
        durationDiff <= DURATION_TOLERANCE_SEC -> 1.0
        durationDiff <= 4.0 -> 0.90
        durationDiff <= 8.0 -> 0.62
        durationDiff <= 12.0 -> 0.30
        else -> 0.10
      }
    } else {
      0.38
    }

    var total = titleScore * 0.35 + artistScore * 0.40 + durationScore * 0.25

    // Reward exact album matches and gently penalize conflicting albums
    if (albumScore >= 0.75) {
      total += 0.18
    } else if (albumScore in 0.0..0.20) {
      total -= if (durationDiff != null && durationDiff > 5.0) 0.18 else 0.10
    }

    val cleanLines = stripLrcMarkupForLanguage(rawLyricsText)
    val detectedLang = detectLanguageFromLines(cleanLines)
    val explicitArabicMeta = hasArabicScript(rawInputArtist) || hasArabicScript(rawInputTitle) || hasArabicScript(rawInputAlbum)
    val likelyArabicMeta = explicitArabicMeta || isLikelyArabicMetadata(rawInputArtist, rawInputTitle, rawInputAlbum)

    when {
      explicitArabicMeta -> {
        total += when (detectedLang) {
          "ar" -> 0.35
          "ar-Latn" -> -0.15
          else -> -0.45
        }
      }
      likelyArabicMeta -> {
        total += when (detectedLang) {
          "ar" -> 0.35
          "ar-Latn" -> -0.12
          "en" -> -0.25
          else -> 0.0
        }
      }
      detectedLang == "ar-Latn" -> {
        // Slightly prefer real Arabic script over Arabizi even for unknown artists
        total -= 0.10
      }
    }

    return total
  }

  private fun deduplicateCandidates(candidates: List<LrclibTrackResponse>): List<LrclibTrackResponse> {
    val seen = HashSet<String>()
    val result = ArrayList<LrclibTrackResponse>(candidates.size)
    for (c in candidates) {
      val key = if (c.id != null) {
        "id:${c.id}"
      } else {
        "${c.artistName.orEmpty().lowercase()}|${c.trackName.orEmpty().lowercase()}|${c.albumName.orEmpty().lowercase()}|${c.duration?.toLong() ?: -1L}|${c.syncedLyrics?.take(48).orEmpty()}|${c.plainLyrics?.take(48).orEmpty()}"
      }
      if (seen.add(key)) {
        result.add(c)
      }
    }
    return result
  }

  internal fun pickBestScoredResult(
    candidates: List<LrclibTrackResponse>?,
    targetTitle: String,
    targetArtist: String,
    targetDurationSec: Long?,
    rawInputTitle: String,
    rawInputArtist: String,
    targetAlbum: String = "",
    rawInputAlbum: String = targetAlbum
  ): Pair<LyricsResult, Double>? {
    val list = deduplicateCandidates(candidates.orEmpty())
    if (list.isEmpty()) return null

    val expectedLang = inferExpectedLanguageFromMetadata(rawInputArtist, rawInputTitle, rawInputAlbum)
    val likelyArabicMeta = isLikelyArabicMetadata(rawInputArtist, rawInputTitle, rawInputAlbum)

    fun evaluateCandidates(requireSynced: Boolean, minScore: Double): List<Triple<LyricsResult, Double, LrclibTrackResponse>> {
      val scored = list
        .map {
          it to scoreCandidate(
            item = it,
            targetTitle = targetTitle,
            targetArtist = targetArtist,
            targetDurationSec = targetDurationSec,
            requireSynced = requireSynced,
            rawInputTitle = rawInputTitle,
            rawInputArtist = rawInputArtist,
            targetAlbum = targetAlbum,
            rawInputAlbum = rawInputAlbum
          )
        }
        .filter { it.second >= minScore }
        .sortedByDescending { it.second }

      val valid = ArrayList<Triple<LyricsResult, Double, LrclibTrackResponse>>()
      for ((candidate, score) in scored) {
        val payload = extractLyricsForMode(candidate, requireSynced) ?: continue
        val rawText = payload.first
        val isActuallySynced = payload.second
        val parsed = if (isActuallySynced) parseLrc(rawText) else parsePlainLyrics(rawText)
        if (parsed.isEmpty()) continue

        val (compatible, detectedLang) = isLanguageCompatible(expectedLang, parsed, rawInputTitle)
        if (!compatible) {
          Log.i(TAG, "Rejected candidate due to language mismatch: expected=$expectedLang detected=$detectedLang track=${candidate.trackName}")
          continue
        }
        valid.add(
          Triple(
            LyricsResult(
              lines = parsed,
              isSynced = isActuallySynced,
              source = "LRCLIB",
              languageCode = detectedLang,
              rawLrc = if (isActuallySynced) rawText else "",
              rawPlain = candidate.plainLyrics.orEmpty()
            ),
            score,
            candidate
          )
        )
      }
      if (valid.isEmpty()) return emptyList()

      // For Arabic/likely-Arabic metadata, Arabic script beats romanized Arabic and English translations
      // For neutral metadata, consensus among matching entries prevents stray fan-translations from winning
      val langCounts = valid.groupingBy { it.first.languageCode }.eachCount()
      val adjusted = valid.map { (res, score, cand) ->
        var adjScore = score
        if (!likelyArabicMeta && expectedLang == "und" && res.languageCode != "und") {
          val count = langCounts[res.languageCode] ?: 0
          val dominantCount = langCounts.values.maxOrNull() ?: 0
          if (count >= 2 && count == dominantCount && langCounts.size > 1) {
            adjScore += 0.08
          }
        }
        Triple(res, adjScore, cand)
      }
      return adjusted.sortedWith(
        compareByDescending<Triple<LyricsResult, Double, LrclibTrackResponse>> {
          if (likelyArabicMeta && it.first.languageCode == "ar") 1 else 0
        }.thenByDescending { it.second }
      )
    }

    val validSynced = evaluateCandidates(requireSynced = true, minScore = 0.65)
    val bestSynced = validSynced.firstOrNull()

    // If a song is likely Arabic and we only found an unlabeled English synced version,
    // check whether a genuine Arabic plain version exists before accepting English.
    if (bestSynced != null && (!likelyArabicMeta || bestSynced.first.languageCode == "ar")) {
      return bestSynced.first to bestSynced.second
    }

    val validPlain = evaluateCandidates(requireSynced = false, minScore = 0.70)
    val bestArabicPlain = validPlain.firstOrNull { it.first.languageCode == "ar" }
    if (likelyArabicMeta && bestArabicPlain != null && bestSynced?.first?.languageCode != "ar") {
      return bestArabicPlain.first to bestArabicPlain.second
    }

    if (bestSynced != null) {
      return bestSynced.first to bestSynced.second
    }

    val bestPlain = validPlain.firstOrNull() ?: return null
    return bestPlain.first to bestPlain.second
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

  fun getCachedResult(artist: String, title: String, durationMs: Long = 0L, album: String = ""): LyricsResult? {
    val durationSec = (durationMs / 1000L).coerceAtLeast(0L)
    val diskKey = buildDiskCacheKey(artist, title, durationMs, album)
    getValidCachedEntry(diskKey, durationSec)?.let { return it.result }
    if (album.isNotBlank()) {
      val noAlbumKey = buildDiskCacheKey(artist, title, durationMs)
      getValidCachedEntry(noAlbumKey, durationSec)?.let { return it.result }
    }
    if (durationSec == 0L && album.isBlank()) {
      return getValidCachedEntry(buildCacheKey(artist, title), durationSec)?.result
    }
    return null
  }

  fun getCachedLyrics(artist: String, title: String): List<LyricLine>? {
    return getCachedResult(artist, title)?.lines
  }

  fun removeFromCache(artist: String, title: String, durationMs: Long = 0L, album: String = "") {
    val baseKey = buildCacheKey(artist, title)
    val noAlbumKey = buildDiskCacheKey(artist, title, durationMs)
    val diskKey = buildDiskCacheKey(artist, title, durationMs, album)
    synchronized(cacheLock) {
      cache.remove(baseKey)
      cache.remove(noAlbumKey)
      cache.remove(diskKey)
    }
    val dao = lyricsDao
    if (dao != null) {
      ioScope.launch {
        runCatching {
          dao.deleteByKey(diskKey)
          if (noAlbumKey != diskKey) dao.deleteByKey(noAlbumKey)
          if (baseKey != diskKey && baseKey != noAlbumKey) dao.deleteByKey(baseKey)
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

  /**
   * Builds a stable cross-app key for per-track lyrics offset persistence.
   * Excludes mediaId and lyrics cache schema version so offsets survive app switches and cache updates.
   */
  fun buildOffsetKey(artist: String, title: String, durationMs: Long = 0L): String {
    val base = buildCacheKey(artist, title)
    val durBucket = durationBucketSec(durationMs)
    return if (durBucket > 0L) "$base|$durBucket" else base
  }

  fun getTrackOffsetMs(artist: String, title: String, durationMs: Long = 0L): Int? {
    val key = buildOffsetKey(artist, title, durationMs)
    return synchronized(cacheLock) { trackOffsets[key] }
  }

  suspend fun loadTrackOffsetMs(artist: String, title: String, durationMs: Long = 0L): Int? {
    val key = buildOffsetKey(artist, title, durationMs)
    synchronized(cacheLock) {
      trackOffsets[key]?.let { return it }
      if (key in loadedOffsetMissingKeys) return null
    }
    val dao = trackOffsetDao ?: return null
    val entity = withContext(Dispatchers.IO) {
      runCatching { dao.getByKey(key) }
        .onFailure { err ->
          if (err is CancellationException) throw err
          Log.w(TAG, "Room track offset read failed for $key", err)
        }
        .getOrNull()
    }
    val clamped = entity?.offsetMs?.coerceIn(SyncedLyricsManager.MIN_OFFSET_MS, SyncedLyricsManager.MAX_OFFSET_MS)
    synchronized(cacheLock) {
      // Do not clobber a newer in-memory save or clear that happened while Room was reading
      trackOffsets[key]?.let { return it }
      if (key in loadedOffsetMissingKeys) return null
      if (clamped != null) {
        trackOffsets[key] = clamped
      } else {
        loadedOffsetMissingKeys.add(key)
      }
    }
    return clamped
  }

  fun saveTrackOffsetMs(artist: String, title: String, durationMs: Long = 0L, offsetMs: Int) {
    val key = buildOffsetKey(artist, title, durationMs)
    val clamped = offsetMs.coerceIn(SyncedLyricsManager.MIN_OFFSET_MS, SyncedLyricsManager.MAX_OFFSET_MS)
    val now = clockMsProvider()
    synchronized(cacheLock) {
      trackOffsets[key] = clamped
      loadedOffsetMissingKeys.remove(key)
    }
    val dao = trackOffsetDao
    if (dao != null) {
      ioScope.launch {
        runCatching {
          dao.upsert(TrackLyricsOffsetEntity(trackKey = key, offsetMs = clamped, updatedAtMs = now))
        }.onFailure { err ->
          Log.w(TAG, "Room track offset upsert failed for $key", err)
        }
      }
    }
  }

  fun clearTrackOffsetMs(artist: String, title: String, durationMs: Long = 0L) {
    val key = buildOffsetKey(artist, title, durationMs)
    synchronized(cacheLock) {
      trackOffsets.remove(key)
      loadedOffsetMissingKeys.add(key)
    }
    val dao = trackOffsetDao
    if (dao != null) {
      ioScope.launch {
        runCatching { dao.deleteByKey(key) }
          .onFailure { err -> Log.w(TAG, "Room track offset delete failed for $key", err) }
      }
    }
  }

  internal fun clearTrackOffsetsForTesting() {
    synchronized(cacheLock) {
      trackOffsets.clear()
      loadedOffsetMissingKeys.clear()
    }
    val dao = trackOffsetDao
    if (dao != null) {
      ioScope.launch {
        runCatching { dao.clearAll() }
          .onFailure { err -> Log.w(TAG, "Failed to clear Room track offsets", err) }
      }
    }
  }

  private suspend fun readFromRoomCache(
    diskKey: String,
    noAlbumKey: String,
    baseKey: String,
    durationSec: Long,
    album: String
  ): LyricsResult? {
    val dao = lyricsDao ?: return null
    val now = clockMsProvider()
    val entity = runCatching {
      dao.getByKey(diskKey)
        ?: if (noAlbumKey != diskKey) dao.getByKey(noAlbumKey) else null
        ?: if (durationSec == 0L && album.isBlank() && baseKey != noAlbumKey) dao.getByKey(baseKey) else null
    }.onFailure { err ->
      if (err is CancellationException) throw err
      Log.w(TAG, "Room lyrics read failed for $diskKey", err)
    }.getOrNull() ?: return null

    if (durationSec > 0L && entity.durationSec > 0L && abs(entity.durationSec - durationSec) > 3L) {
      return null
    }

    if (entity.isNegative) {
      return if (now - entity.cachedAtMs <= NEGATIVE_CACHE_TTL_MS) {
        LyricsResult.EMPTY.copy(fromCache = true, source = "Room")
      } else {
        null
      }
    }

    val embeddedSynced = !entity.isSynced && entity.plainContent.isNotBlank() && hasLrcTimestamps(entity.plainContent)
    val lines = when {
      entity.isSynced && entity.lrcContent.isNotBlank() -> parseLrc(entity.lrcContent)
      embeddedSynced -> parseLrc(entity.plainContent)
      else -> parsePlainLyrics(entity.plainContent)
    }
    if (lines.isEmpty()) return null
    val effectiveSynced = (entity.isSynced && entity.lrcContent.isNotBlank()) || (embeddedSynced && lines.size >= 2)
    Log.d(TAG, "Room offline cache HIT key=$diskKey synced=$effectiveSynced lang=${entity.detectedLanguage}")
    return LyricsResult(
      lines = lines,
      isSynced = effectiveSynced,
      source = entity.sourceName.ifBlank { "Room" },
      languageCode = entity.detectedLanguage.ifBlank { "und" },
      fromCache = true,
      rawLrc = if (entity.lrcContent.isNotBlank()) entity.lrcContent else if (effectiveSynced) entity.plainContent else "",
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
    durationMs: Long,
    album: String = ""
  ): List<LyricLine> {
    return fetchLyricsResult(artist, title, durationMs, bypassCache = false, album = album).lines
  }

  suspend fun fetchLyricsResult(
    artist: String,
    title: String,
    durationMs: Long,
    bypassCache: Boolean = false,
    album: String = ""
  ): LyricsResult {
    val rawArtist = artist.trim()
    val rawTitle = title.trim()
    val rawAlbum = album.trim()
    if (!isQueryableTitle(rawTitle)) {
      return LyricsResult.EMPTY
    }

    val durationSec = (durationMs / 1000L).coerceAtLeast(0L)
    val baseKey = buildCacheKey(rawArtist, rawTitle)
    val noAlbumKey = buildDiskCacheKey(rawArtist, rawTitle, durationMs)
    val diskKey = buildDiskCacheKey(rawArtist, rawTitle, durationMs, rawAlbum)

    if (!bypassCache) {
      getValidCachedEntry(diskKey, durationSec)?.let {
        Log.d(TAG, "Memory cache HIT key=$diskKey")
        return it.result.copy(fromCache = it.result.isNotEmpty)
      }
      if (noAlbumKey != diskKey) {
        getValidCachedEntry(noAlbumKey, durationSec)?.let {
          Log.d(TAG, "Memory duration cache HIT key=$noAlbumKey")
          return it.result.copy(fromCache = it.result.isNotEmpty)
        }
      }
      if (durationSec == 0L && rawAlbum.isBlank()) {
        getValidCachedEntry(baseKey, durationSec)?.let {
          Log.d(TAG, "Memory base cache HIT key=$baseKey")
          return it.result.copy(fromCache = it.result.isNotEmpty)
        }
      }
      readFromRoomCache(diskKey, noAlbumKey, baseKey, durationSec, rawAlbum)?.let { diskHit ->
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
        fetchFromCascade(rawArtist, rawTitle, durationMs, rawAlbum)
      }
    }

    if (fetchedResult != null) {
      val shouldCache = fetchedResult.isNotEmpty || isQueryableValue(rawArtist)
      if (shouldCache) {
        val now = clockMsProvider()
        synchronized(cacheLock) {
          cache[diskKey] = CacheEntry(result = fetchedResult, cachedAtMs = now, durationSec = durationSec)
          if (durationSec == 0L && rawAlbum.isBlank()) {
            cache[baseKey] = CacheEntry(result = fetchedResult, cachedAtMs = now, durationSec = durationSec)
          }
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
    durationMs: Long,
    rawAlbum: String = ""
  ): LyricsResult? = withContext(Dispatchers.IO) {
    val durationSec = (durationMs / 1000L).takeIf { it > 0L }
    val cleanTitle = cleanTitleForSearch(rawTitle)
    val cleanArtist = cleanArtistForSearch(rawArtist)
    val scoringArtist = stripArtistSuffixesOnly(rawArtist)
    val cleanAlbum = rawAlbum.takeIf { it.isNotBlank() && !isGenericAlbum(it) }?.let { cleanTitleForSearch(it) }.orEmpty()
    val expectedLang = inferExpectedLanguageFromMetadata(rawArtist, rawTitle, rawAlbum)
    val likelyArabicMeta = isLikelyArabicMetadata(rawArtist, rawTitle, rawAlbum)
    val splitPair = splitArtistAndTitleIfCombined(rawTitle, rawArtist)
    val attemptedQueries = mutableSetOf<String>()
    val pooledCandidates = ArrayList<LrclibTrackResponse>()
    var sawTransientError = false
    var swappedBestSynced: Pair<LyricsResult, Double>? = null

    fun canFastReturn(res: Pair<LyricsResult, Double>?): Boolean {
      if (res == null || !res.first.isSynced || res.first.isEmpty || res.second < 0.90) return false
      val lang = res.first.languageCode
      if (likelyArabicMeta) {
        return lang == "ar"
      }
      // For neutral Latin titles, avoid returning immediately on an Arabizi/ambiguous single GET entry
      return expectedLang == "und" && lang == "en"
    }

    suspend fun tryDirectGet(a: String, t: String, albumParam: String? = cleanAlbum.ifBlank { null }): Pair<LyricsResult, Double>? {
      if (a.isBlank() || t.isBlank()) return null
      val key = "GET|$a|$t|${albumParam.orEmpty()}"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = lrclibService.getLyrics(
          artistName = a,
          trackName = t,
          albumName = albumParam,
          durationSec = durationSec
        )
        when {
          resp.isSuccessful -> {
            val body = resp.body() ?: return null
            pooledCandidates.add(body)
            pickBestScoredResult(
              candidates = listOf(body),
              targetTitle = t,
              targetArtist = if (scoringArtist.isNotBlank()) scoringArtist else a,
              targetDurationSec = durationSec,
              rawInputTitle = rawTitle,
              rawInputArtist = rawArtist,
              targetAlbum = cleanAlbum,
              rawInputAlbum = rawAlbum
            )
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

    suspend fun tryPairSearch(a: String, t: String, isSwapped: Boolean = false): Pair<LyricsResult, Double>? {
      if (a.isBlank() || t.isBlank()) return null
      val key = "PAIR|$a|$t|$isSwapped"
      if (!attemptedQueries.add(key)) return null
      return try {
        val resp = lrclibService.searchLyrics(trackName = t, artistName = a)
        when {
          resp.isSuccessful -> {
            val body = resp.body().orEmpty()
            if (isSwapped) {
              // Strictly verify swapped results so ambiguous title/artist words never match the wrong song
              val strictPool = body.filter { cand ->
                val titleSim = titleSimilarityScore(t, cand.trackName.orEmpty())
                val artistSim = artistSimilarityScore(a, cand.artistName.orEmpty())
                val durDiff = if (durationSec != null && cand.duration != null && cand.duration > 0.0) {
                  abs(cand.duration - durationSec.toDouble())
                } else null
                titleSim >= 0.85 && artistSim >= 0.85 && (durDiff == null || durDiff <= 4.0)
              }
              val picked = pickBestScoredResult(
                candidates = strictPool,
                targetTitle = t,
                targetArtist = a,
                targetDurationSec = durationSec,
                rawInputTitle = t,
                rawInputArtist = a,
                targetAlbum = cleanAlbum,
                rawInputAlbum = rawAlbum
              )
              if (picked != null && picked.first.isSynced && (swappedBestSynced == null || picked.second > swappedBestSynced!!.second)) {
                swappedBestSynced = picked
              }
              picked
            } else {
              pooledCandidates.addAll(body)
              pickBestScoredResult(
                candidates = pooledCandidates,
                targetTitle = cleanTitle,
                targetArtist = if (scoringArtist.isNotBlank()) scoringArtist else a,
                targetDurationSec = durationSec,
                rawInputTitle = rawTitle,
                rawInputArtist = rawArtist,
                targetAlbum = cleanAlbum,
                rawInputAlbum = rawAlbum
              )
            }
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
            val body = resp.body().orEmpty()
            pooledCandidates.addAll(body)
            pickBestScoredResult(
              candidates = pooledCandidates,
              targetTitle = targetTitle,
              targetArtist = targetArtist,
              targetDurationSec = durationSec,
              rawInputTitle = rawTitle,
              rawInputArtist = rawArtist,
              targetAlbum = cleanAlbum,
              rawInputAlbum = rawAlbum
            )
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
            val hasEmbedded = hasLrcTimestamps(rawPlain)
            val parsed = if (hasEmbedded) parseLrc(rawPlain) else parsePlainLyrics(rawPlain)
            if (parsed.isEmpty()) return null
            val effectiveSynced = hasEmbedded && parsed.size >= 2
            val (ok, lang) = isLanguageCompatible(expectedLang, parsed, rawTitle)
            if (!ok) {
              Log.i(TAG, "lyrics.ovh rejected due to language mismatch: expected=$expectedLang detected=$lang for $a - $t")
              return null
            }
            Log.d(TAG, "lyrics.ovh fallback HIT for $a - $t (lang=$lang synced=$effectiveSynced)")
            LyricsResult(
              lines = parsed,
              isSynced = effectiveSynced,
              source = "lyrics.ovh",
              languageCode = lang,
              rawLrc = if (effectiveSynced) rawPlain else "",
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

    val effectiveTargetArtist = if (scoringArtist.isNotBlank()) scoringArtist else cleanArtist

    // Primary Source: LRCLIB multi-strategy (pool candidates so Arabic synced always beats English/romanized duplicates)
    if (isQueryableValue(rawArtist)) {
      val hit1 = tryDirectGet(rawArtist, rawTitle)
      if (canFastReturn(hit1)) return@withContext hit1!!.first
      if (cleanArtist != rawArtist || cleanTitle != rawTitle) {
        val hit2 = tryDirectGet(cleanArtist, cleanTitle, albumParam = null)
        if (canFastReturn(hit2)) return@withContext hit2!!.first
      }
    }

    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      val hit = tryPairSearch(cleanArtist, cleanTitle)
      if (canFastReturn(hit)) return@withContext hit!!.first
    }

    // Retry with normalized Arabic (no diacritics, unified alef/ya/ha) when metadata uses Arabic script
    if (hasArabicScript(cleanArtist) || hasArabicScript(cleanTitle)) {
      val normArtist = normalizeArabicAndText(cleanArtist)
      val normTitle = normalizeArabicAndText(cleanTitle)
      if (normArtist.isNotBlank() && normTitle.isNotBlank() && (normArtist != cleanArtist || normTitle != cleanTitle)) {
        val hitNorm = tryPairSearch(normArtist, normTitle)
        if (canFastReturn(hitNorm)) return@withContext hitNorm!!.first
      }
    }

    if (splitPair != null) {
      val (splitArtist, splitTitle) = splitPair
      val hitGet = tryDirectGet(splitArtist, splitTitle, albumParam = null)
      if (canFastReturn(hitGet)) return@withContext hitGet!!.first
      val hitPair = tryPairSearch(splitArtist, splitTitle)
      if (canFastReturn(hitPair)) return@withContext hitPair!!.first
      val hitQ = tryQuerySearch("$splitArtist $splitTitle", splitTitle, splitArtist)
      if (canFastReturn(hitQ)) return@withContext hitQ!!.first
      tryPairSearch(splitTitle, splitArtist, isSwapped = true)
    }

    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      val hit = tryQuerySearch("$cleanArtist $cleanTitle", cleanTitle, effectiveTargetArtist)
      if (canFastReturn(hit)) return@withContext hit!!.first
    }

    // Search by title alone to catch cross-script Arabic/Latin entries; strict artist+duration check guards against wrong songs
    if (cleanTitle.isNotBlank()) {
      val hit = tryQuerySearch(cleanTitle, cleanTitle, effectiveTargetArtist)
      if (canFastReturn(hit)) return@withContext hit!!.first
    }

    if (cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      tryPairSearch(cleanTitle, cleanArtist, isSwapped = true)
    }

    val finalPooled = pickBestScoredResult(
      candidates = pooledCandidates,
      targetTitle = cleanTitle,
      targetArtist = effectiveTargetArtist,
      targetDurationSec = durationSec,
      rawInputTitle = rawTitle,
      rawInputArtist = rawArtist,
      targetAlbum = cleanAlbum,
      rawInputAlbum = rawAlbum
    )

    if (finalPooled != null && finalPooled.first.isSynced && (!likelyArabicMeta || finalPooled.first.languageCode == "ar")) {
      return@withContext finalPooled.first
    }
    swappedBestSynced?.let { (res, _) ->
      if (!likelyArabicMeta || res.languageCode == "ar") {
        return@withContext res
      }
    }

    // Keep genuine Arabic plain lyrics from LRCLIB over an unlabeled non-Arabic synced candidate
    if (finalPooled != null && !finalPooled.first.isSynced && likelyArabicMeta && finalPooled.first.languageCode == "ar") {
      return@withContext finalPooled.first
    }
    if (finalPooled != null && finalPooled.first.isSynced) {
      return@withContext finalPooled.first
    }
    swappedBestSynced?.let { return@withContext it.first }

    // Secondary Fallback Source: lyrics.ovh (plain text) before giving up
    if (finalPooled == null && cleanArtist.isNotBlank() && cleanTitle.isNotBlank()) {
      tryLyricsOvhFallback(cleanArtist, cleanTitle)?.let { return@withContext it }
      if (splitPair != null) {
        tryLyricsOvhFallback(splitPair.first, splitPair.second)?.let { return@withContext it }
      }
    }

    finalPooled?.let { return@withContext it.first }

    // Do not negative-cache transient network / 5xx / 429 failures
    if (sawTransientError) null else LyricsResult.EMPTY
  }

  fun parsePlainLyrics(plain: String): List<LyricLine> {
    if (plain.isBlank()) return emptyList()
    return plain.lineSequence()
      .map { it.replace(INVISIBLE_EDGE_CHARS_REGEX, "") }
      .filter { it.isNotEmpty() && !LRC_TAG_LINE_REGEX.matches(it) }
      .mapIndexed { idx, line -> LyricLine(timeMs = -(idx + 1L), text = line) }
      .toList()
  }

  fun parseLrc(lrc: String): List<LyricLine> {
    if (lrc.isBlank()) return emptyList()

    var offsetMs = 0L
    val parsed = ArrayList<LyricLine>()
    val lines = lrc.lineSequence()

    for (rawLine in lines) {
      val trimmed = rawLine.replace(INVISIBLE_EDGE_CHARS_REGEX, "")
      if (trimmed.isEmpty()) continue

      val offsetMatch = OFFSET_REGEX.find(trimmed)
      if (offsetMatch != null && !TIMESTAMP_REGEX.containsMatchIn(trimmed) && !HOUR_TIMESTAMP_REGEX.containsMatchIn(trimmed)) {
        offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
        continue
      }

      val hourMatches = HOUR_TIMESTAMP_REGEX.findAll(trimmed).toList()
      val minMatches = TIMESTAMP_REGEX.findAll(trimmed).toList()
      val isHourFormat = hourMatches.isNotEmpty()
      val matches = if (isHourFormat) hourMatches else minMatches
      if (matches.isEmpty()) continue

      val rawTextAfterTag = trimmed.substring(matches.last().range.last + 1)
      val lyricText = rawTextAfterTag
        .replace(INLINE_WORD_TIMESTAMP_REGEX, "")
        .replace(INVISIBLE_EDGE_CHARS_REGEX, "")
        .trim()
      if (lyricText.isEmpty()) continue

      for (match in matches) {
        val totalMs = if (isHourFormat) {
          val hours = match.groupValues[1].toLongOrNull() ?: continue
          val minutes = match.groupValues[2].toLongOrNull() ?: continue
          val seconds = match.groupValues[3].toLongOrNull() ?: continue
          val fractionStr = match.groupValues.getOrNull(4).orEmpty()
          val millis = parseFractionMillis(fractionStr)
          (hours * 3_600_000L + minutes * 60_000L + seconds * 1_000L + millis + offsetMs).coerceAtLeast(0L)
        } else {
          val minutes = match.groupValues[1].toLongOrNull() ?: continue
          val seconds = match.groupValues[2].toLongOrNull() ?: continue
          val fractionStr = match.groupValues.getOrNull(3).orEmpty()
          val millis = parseFractionMillis(fractionStr)
          (minutes * 60_000L + seconds * 1_000L + millis + offsetMs).coerceAtLeast(0L)
        }
        parsed.add(LyricLine(timeMs = totalMs, text = lyricText))
      }
    }

    return parsed.sortedBy { it.timeMs }
  }

  private fun parseFractionMillis(fractionStr: String): Long = when (fractionStr.length) {
    0 -> 0L
    1 -> (fractionStr.toLongOrNull() ?: 0L) * 100L
    2 -> (fractionStr.toLongOrNull() ?: 0L) * 10L
    else -> fractionStr.take(3).toLongOrNull() ?: 0L
  }
}
