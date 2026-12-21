package app.podium.spotify

import android.content.Context
import androidx.core.content.edit
import app.podium.core.common.Outcome
import app.podium.core.common.PodiumError
import app.podium.core.model.AlbumId
import app.podium.core.model.AlbumRef
import app.podium.core.model.ArtistCredit
import app.podium.core.model.ArtistId
import app.podium.core.model.ArtworkRef
import app.podium.core.model.PlaybackRoute
import app.podium.core.model.SourceId
import app.podium.core.model.SourceRef
import app.podium.core.model.Track
import app.podium.core.model.TrackId
import app.podium.sources.api.AlbumDetail
import app.podium.sources.api.ArtistDetail
import app.podium.sources.api.ArtworkFacet
import app.podium.sources.api.ArtworkPayload
import app.podium.sources.api.Basis
import app.podium.sources.api.Capability
import app.podium.sources.api.CatalogFacet
import app.podium.sources.api.FacetResolution
import app.podium.sources.api.MissReason
import app.podium.sources.api.MusicEnvironment
import app.podium.sources.api.MusicSource
import app.podium.sources.api.PlaybackFacet
import app.podium.sources.api.PlaybackTarget
import app.podium.sources.api.Purpose
import app.podium.sources.api.QualityRequest
import app.podium.sources.api.SearchQuery
import app.podium.sources.api.SearchResults
import app.podium.sources.api.SourceCapabilities
import app.podium.sources.api.SourceDescriptor
import app.podium.sources.youtubemusic.YouTubeMusicSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.spotify.Spotify
import moe.rukamori.archivetune.spotify.SpotifyAuth
import moe.rukamori.archivetune.spotify.matching.TrackMatcher
import moe.rukamori.archivetune.spotify.models.SpotifyAlbum
import moe.rukamori.archivetune.spotify.models.SpotifyArtist
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeed
import moe.rukamori.archivetune.spotify.models.SpotifyPlaylist
import moe.rukamori.archivetune.spotify.models.SpotifySearchResult
import moe.rukamori.archivetune.spotify.models.SpotifyTrack
import moe.rukamori.archivetune.spotify.models.SpotifyUser
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class SpotifyProfile(
    val id: String,
    val displayName: String,
    val avatarUrl: String?,
)

class SpotifyRepository(context: Context) {
    private val prefs = context.getSharedPreferences("spotify_prefs", Context.MODE_PRIVATE)
    private val tokenMutex = Mutex()
    private val trackCache = ConcurrentHashMap<String, SpotifyTrack>()
    private val artUrlCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var tokenExpiresAtMs: Long = prefs.getLong(KEY_EXPIRES_AT, 0L)

    @Volatile
    private var tokenIsAnonymous: Boolean = prefs.getBoolean(KEY_IS_ANON, true)

    private val _user = MutableStateFlow<SpotifyProfile?>(loadStoredProfile())
    val user: StateFlow<SpotifyProfile?> = _user.asStateFlow()

    private val _isSignedIn = MutableStateFlow(!prefs.getString(KEY_SP_DC, null).isNullOrBlank())
    val isSignedIn: StateFlow<Boolean> = _isSignedIn.asStateFlow()

    private val _homeFeed = MutableStateFlow<SpotifyHomeFeed?>(null)
    val homeFeed: StateFlow<SpotifyHomeFeed?> = _homeFeed.asStateFlow()

    private val _likedTracks = MutableStateFlow<List<SpotifyTrack>>(emptyList())
    val likedTracks: StateFlow<List<SpotifyTrack>> = _likedTracks.asStateFlow()

    private val _playlists = MutableStateFlow<List<SpotifyPlaylist>>(emptyList())
    val playlists: StateFlow<List<SpotifyPlaylist>> = _playlists.asStateFlow()

    private val _artists = MutableStateFlow<List<SpotifyArtist>>(emptyList())
    val artists: StateFlow<List<SpotifyArtist>> = _artists.asStateFlow()

    private val _newReleases = MutableStateFlow<List<SpotifyAlbum>>(emptyList())
    val newReleases: StateFlow<List<SpotifyAlbum>> = _newReleases.asStateFlow()

    private val _recentlyPlayed = MutableStateFlow<List<SpotifyTrack>>(emptyList())
    val recentlyPlayed: StateFlow<List<SpotifyTrack>> = _recentlyPlayed.asStateFlow()

    init {
        val storedToken = prefs.getString(KEY_ACCESS_TOKEN, null)
        if (!storedToken.isNullOrBlank() && System.currentTimeMillis() < tokenExpiresAtMs - 60_000L) {
            Spotify.accessToken = storedToken
        }
    }

    private fun loadStoredProfile(): SpotifyProfile? {
        val id = prefs.getString(KEY_USER_ID, null) ?: return null
        val name = prefs.getString(KEY_USER_NAME, null) ?: "Spotify"
        val avatar = prefs.getString(KEY_USER_AVATAR, null)
        return SpotifyProfile(id = id, displayName = name, avatarUrl = avatar)
    }

    fun spDc(): String? = prefs.getString(KEY_SP_DC, null)?.takeIf { it.isNotBlank() }

    suspend fun ensureToken(forceRefresh: Boolean = false): Boolean = tokenMutex.withLock {
        val spDc = spDc()
        val spKey = prefs.getString(KEY_SP_KEY, "").orEmpty()
        val wantsAuth = spDc != null
        val valid = !forceRefresh &&
            !Spotify.accessToken.isNullOrBlank() &&
            System.currentTimeMillis() < tokenExpiresAtMs - 60_000L &&
            (tokenIsAnonymous != wantsAuth)

        if (valid) return@withLock true

        val res = if (spDc != null) {
            SpotifyAuth.fetchAccessToken(spDc, spKey)
        } else {
            SpotifyAuth.fetchAnonymousAccessToken()
        }

        val token = res.getOrNull()
        if (token != null && token.accessToken.isNotBlank()) {
            Spotify.accessToken = token.accessToken
            tokenExpiresAtMs = token.accessTokenExpirationTimestampMs
            tokenIsAnonymous = token.isAnonymous
            prefs.edit {
                putString(KEY_ACCESS_TOKEN, token.accessToken)
                putLong(KEY_EXPIRES_AT, token.accessTokenExpirationTimestampMs)
                putBoolean(KEY_IS_ANON, token.isAnonymous)
            }
            return@withLock true
        }

        // If sp_dc failed, fall back to anonymous token for public search/browse
        if (spDc != null) {
            val anon = SpotifyAuth.fetchAnonymousAccessToken().getOrNull()
            if (anon != null && anon.accessToken.isNotBlank()) {
                Spotify.accessToken = anon.accessToken
                tokenExpiresAtMs = anon.accessTokenExpirationTimestampMs
                tokenIsAnonymous = true
                return@withLock true
            }
        }
        false
    }

    suspend fun saveLoginCookies(spDc: String, spKey: String = ""): Boolean = withContext(Dispatchers.IO) {
        prefs.edit {
            putString(KEY_SP_DC, spDc)
            putString(KEY_SP_KEY, spKey)
            remove(KEY_ACCESS_TOKEN)
            putLong(KEY_EXPIRES_AT, 0L)
        }
        _isSignedIn.value = true
        val ok = ensureToken(forceRefresh = true)
        if (ok && !tokenIsAnonymous) {
            loadProfile()
        }
        ok
    }

    fun logout() {
        prefs.edit {
            remove(KEY_SP_DC)
            remove(KEY_SP_KEY)
            remove(KEY_ACCESS_TOKEN)
            remove(KEY_EXPIRES_AT)
            remove(KEY_USER_ID)
            remove(KEY_USER_NAME)
            remove(KEY_USER_AVATAR)
        }
        Spotify.accessToken = null
        tokenExpiresAtMs = 0L
        tokenIsAnonymous = true
        _isSignedIn.value = false
        _user.value = null
        _homeFeed.value = null
        _likedTracks.value = emptyList()
        _playlists.value = emptyList()
        _artists.value = emptyList()
        _recentlyPlayed.value = emptyList()
    }

    suspend fun loadProfile(): SpotifyProfile? = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext null
        val me: SpotifyUser = Spotify.me().getOrNull() ?: return@withContext null
        val profile = SpotifyProfile(
            id = me.id,
            displayName = me.displayName ?: me.id,
            avatarUrl = me.images.firstOrNull()?.url,
        )
        _user.value = profile
        prefs.edit {
            putString(KEY_USER_ID, profile.id)
            putString(KEY_USER_NAME, profile.displayName)
            putString(KEY_USER_AVATAR, profile.avatarUrl)
        }
        profile
    }

    suspend fun loadHome(): SpotifyHomeFeed? = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext null
        val feed = Spotify.home(sectionItemsLimit = 12).getOrNull()
        if (feed != null) _homeFeed.value = feed
        feed
    }

    suspend fun loadLikedSongs(limit: Int = 50): List<SpotifyTrack> = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext emptyList()
        val tracks = Spotify.likedSongs(limit = limit, offset = 0).getOrNull()?.items?.map { it.track }.orEmpty()
        cacheTracks(tracks)
        if (tracks.isNotEmpty()) _likedTracks.value = tracks
        tracks
    }

    suspend fun loadRecentlyPlayed(limit: Int = 25): List<SpotifyTrack> = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext emptyList()
        val tracks = Spotify.recentlyPlayed(limit = limit).getOrNull()?.items?.map { it.track }.orEmpty()
        cacheTracks(tracks)
        if (tracks.isNotEmpty()) _recentlyPlayed.value = tracks
        tracks
    }

    suspend fun loadPlaylists(limit: Int = 50): List<SpotifyPlaylist> = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext emptyList()
        val list = Spotify.myPlaylists(limit = limit, offset = 0).getOrNull()?.items.orEmpty()
        if (list.isNotEmpty()) _playlists.value = list
        list
    }

    suspend fun loadArtists(limit: Int = 50): List<SpotifyArtist> = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext emptyList()
        val list = Spotify.myArtists(limit = limit, offset = 0).getOrNull()?.items.orEmpty()
        if (list.isNotEmpty()) _artists.value = list
        list
    }

    suspend fun loadNewReleases(limit: Int = 24): List<SpotifyAlbum> = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext emptyList()
        val list = Spotify.newReleases(limit = limit, offset = 0).getOrNull()?.albums?.items.orEmpty()
        if (list.isNotEmpty()) _newReleases.value = list
        list
    }

    suspend fun loadPlaylistTracks(playlistId: String): List<SpotifyTrack> = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext emptyList()
        val tracks = Spotify.playlistTracks(playlistId, limit = 100, offset = 0).getOrNull()?.items?.mapNotNull { it.track }.orEmpty()
        cacheTracks(tracks)
        tracks
    }

    suspend fun loadAlbum(albumId: String): SpotifyAlbum? = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext null
        val album = Spotify.album(albumId).getOrNull() ?: return@withContext null
        val tracks = album.tracks?.items.orEmpty().map { t ->
            if (t.album == null) t.copy(
                album = moe.rukamori.archivetune.spotify.models.SpotifySimpleAlbum(
                    id = album.id,
                    name = album.name,
                    images = album.images,
                ),
            ) else t
        }
        cacheTracks(tracks)
        album
    }

    suspend fun loadArtistTopTracks(artistId: String): Pair<SpotifyArtist?, List<SpotifyTrack>> = withContext(Dispatchers.IO) {
        if (!ensureToken()) return@withContext (null to emptyList())
        val artist = Spotify.artist(artistId).getOrNull()
        val tracks = Spotify.artistTopTracks(artistId).getOrNull()?.tracks.orEmpty()
        cacheTracks(tracks)
        artist to tracks
    }

    suspend fun search(query: String, types: List<String> = listOf("track", "album", "artist", "playlist")): SpotifySearchResult? =
        withContext(Dispatchers.IO) {
            if (query.isBlank() || !ensureToken()) return@withContext null
            val res = Spotify.search(query = query, types = types, limit = 20).getOrNull()
            res?.tracks?.items?.let(::cacheTracks)
            res
        }

    fun cacheTracks(tracks: List<SpotifyTrack>) {
        tracks.forEach { t ->
            if (t.id.isNotBlank()) {
                trackCache[t.id] = t
                t.album?.images?.firstOrNull()?.url?.let { artUrlCache[t.id] = it }
            }
        }
    }

    fun getCachedTrack(id: String): SpotifyTrack? = trackCache[id]
    fun getArtUrl(id: String): String? = artUrlCache[id]

    fun rememberArtUrl(id: String, url: String?) {
        if (!url.isNullOrBlank()) artUrlCache[id] = url
    }

    private companion object {
        const val KEY_SP_DC = "sp_dc"
        const val KEY_SP_KEY = "sp_key"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_EXPIRES_AT = "expires_at"
        const val KEY_IS_ANON = "is_anon"
        const val KEY_USER_ID = "user_id"
        const val KEY_USER_NAME = "user_name"
        const val KEY_USER_AVATAR = "user_avatar"
    }
}

fun SpotifyTrack.toPodiumTrack(): Track {
    val spId = SpotifyMusicSource.SPOTIFY_SOURCE_ID
    val coverUrl = album?.images?.firstOrNull()?.url
    val artKey = if (coverUrl != null) "$id\u0000$coverUrl" else id
    return Track(
        id = TrackId.of(spId, id),
        source = SourceRef(
            sourceId = spId,
            providerKey = id,
            providerUri = uri ?: "https://open.spotify.com/track/$id",
        ),
        title = name,
        artists = artists.map { ArtistCredit(name = it.name, id = it.id?.let { aid -> ArtistId.of(spId, aid) }) },
        album = album?.let {
            AlbumRef(
                id = AlbumId.of(spId, it.id.ifBlank { id }),
                title = it.name,
            )
        },
        durationMs = durationMs.toLong().takeIf { it > 0L },
        trackNumber = trackNumber,
        artwork = ArtworkRef(sourceId = spId, key = artKey),
        availability = app.podium.core.model.Availability.Playable,
        routes = setOf(PlaybackRoute.DIRECT),
    )
}

/**
 * Spotify MusicSource: browses Spotify's catalog via YumaPlayer's `spotifycore`
 * and resolves playable audio streams through CHORT's YouTube Music source using TrackMatcher.
 */
class SpotifyMusicSource(
    val repository: SpotifyRepository,
    private val youtubeMusic: YouTubeMusicSource,
    private val artCacheDir: File,
) : MusicSource {

    companion object {
        val SPOTIFY_SOURCE_ID = SourceId("spotify")
    }

    private val matcher = TrackMatcher()

    override val descriptor = SourceDescriptor(
        id = SPOTIFY_SOURCE_ID,
        displayName = "Spotify",
        providerName = "Spotify + YT Bridge",
        basis = Basis.UNOFFICIAL_API,
        environment = MusicEnvironment.ONLINE,
    )

    override val capabilities: StateFlow<SourceCapabilities> = MutableStateFlow(
        SourceCapabilities.available(Capability.DIRECT_STREAM, Capability.ARTWORK, Capability.SEARCH),
    )

    override val playback: PlaybackFacet = object : PlaybackFacet {
        override val routes: Set<PlaybackRoute> = setOf(PlaybackRoute.DIRECT)

        override suspend fun resolve(track: Track, quality: QualityRequest, purpose: Purpose): FacetResolution = withContext(Dispatchers.IO) {
            if (purpose == Purpose.DOWNLOAD) {
                return@withContext FacetResolution.Miss(MissReason.NOT_PERMITTED)
            }
            val artistQuery = track.artists.joinToString(" ") { it.name }.trim()
            val queryText = listOf(track.title, artistQuery).filter { it.isNotBlank() }.joinToString(" ")
            if (queryText.isBlank()) return@withContext FacetResolution.Miss(MissReason.NOT_FOUND)

            val searchOutcome = youtubeMusic.catalog.search(SearchQuery(text = queryText, limit = 10))
            val candidates = (searchOutcome as? Outcome.Success)?.value?.tracks.orEmpty()
            if (candidates.isEmpty()) {
                return@withContext FacetResolution.Miss(MissReason.NOT_FOUND)
            }

            val best = pickBestMatch(track, candidates)
            when (val ytRes = youtubeMusic.playback.resolve(best, quality, purpose)) {
                is FacetResolution.Resolved -> {
                    val target = ytRes.target
                    if (target is PlaybackTarget.DirectStream) {
                        FacetResolution.Resolved(
                            PlaybackTarget.DirectStream(
                                trackId = track.id,
                                media = target.media.copy(
                                    cacheKey = "${track.id.value}|spotify-yt",
                                ),
                            ),
                        )
                    } else ytRes
                }
                else -> ytRes
            }
        }
    }

    private fun pickBestMatch(target: Track, candidates: List<Track>): Track {
        val targetTitle = target.title
        val targetArtist = target.artists.joinToString(", ") { it.name }
        val targetDur = target.durationMs ?: 0L

        var bestTrack = candidates.first()
        var bestScore = Double.NEGATIVE_INFINITY

        for (cand in candidates) {
            val candArtist = cand.artists.joinToString(", ") { it.name }
            val exactTitle = matcher.canonicalTitle(targetTitle) == matcher.canonicalTitle(cand.title)
            val titleSim = matcher.jaroWinklerSimilarity(
                matcher.canonicalTitle(targetTitle),
                matcher.canonicalTitle(cand.title),
            )
            val artistSim = if (targetArtist.isBlank() || candArtist.isBlank()) 0.5
            else matcher.jaroWinklerSimilarity(
                matcher.canonicalArtist(targetArtist),
                matcher.canonicalArtist(candArtist),
            )

            val durDiff = if (targetDur > 0L && (cand.durationMs ?: 0L) > 0L) {
                kotlin.math.abs(targetDur - (cand.durationMs ?: 0L))
            } else 0L
            val durPenalty = (durDiff / 1000.0) * 0.02

            val score = (if (exactTitle) 0.4 else 0.0) + titleSim * 1.2 + artistSim * 0.8 - durPenalty
            if (score > bestScore) {
                bestScore = score
                bestTrack = cand
            }
        }
        return bestTrack
    }

    override val artwork: ArtworkFacet = object : ArtworkFacet {
        override suspend fun load(ref: ArtworkRef, sizePx: Int): ArtworkPayload? = withContext(Dispatchers.IO) {
            val parts = ref.key.split('\u0000', limit = 2)
            val trackId = parts[0]
            val cachedFile = File(artCacheDir, "sp_$trackId.jpg")
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                return@withContext ArtworkPayload.LocalFile(cachedFile.absolutePath)
            }

            val urlString = parts.getOrNull(1)
                ?: repository.getArtUrl(trackId)
                ?: repository.getCachedTrack(trackId)?.album?.images?.firstOrNull()?.url
                ?: return@withContext null

            artCacheDir.mkdirs()
            try {
                val conn = URL(urlString).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.inputStream.use { input ->
                    FileOutputStream(cachedFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (cachedFile.exists() && cachedFile.length() > 0L) {
                    ArtworkPayload.LocalFile(cachedFile.absolutePath)
                } else null
            } catch (_: Exception) {
                null
            }
        }
    }

    override val catalog: CatalogFacet = object : CatalogFacet {
        override suspend fun search(query: SearchQuery): Outcome<SearchResults> = withContext(Dispatchers.IO) {
            val res = repository.search(query.text, types = listOf("track"))
            val tracks = res?.tracks?.items.orEmpty().map { it.toPodiumTrack() }
            Outcome.Success(SearchResults(tracks = tracks))
        }

        override suspend fun track(ref: SourceRef): Outcome<Track> = withContext(Dispatchers.IO) {
            val cached = repository.getCachedTrack(ref.providerKey)
            if (cached != null) return@withContext Outcome.Success(cached.toPodiumTrack())
            Outcome.Failure(PodiumError.NotFound(ref.providerKey))
        }

        override suspend fun album(id: AlbumId): Outcome<AlbumDetail> = Outcome.Failure(PodiumError.NotFound(id.value))
        override suspend fun artist(id: ArtistId): Outcome<ArtistDetail> = Outcome.Failure(PodiumError.NotFound(id.value))
    }
}
