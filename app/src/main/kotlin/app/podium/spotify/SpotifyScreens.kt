package app.podium.spotify

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.artwork.ArtworkImage
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.KeyboardAction
import app.podium.core.designsystem.component.KeyboardAwayOnLeave
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LocalMiniature
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuPreview
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.MessageState
import app.podium.core.designsystem.component.PaperTextField
import app.podium.core.designsystem.component.TrackRow
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.designsystem.tonal.ContinuousShape
import app.podium.core.designsystem.type.PodiumText
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.interaction.rememberPodiumHaptics
import app.podium.core.model.Track
import app.podium.player.api.PlaybackController
import app.podium.player.api.TrackCatalog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.spotify.SpotifyAuth
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeedItem
import moe.rukamori.archivetune.spotify.models.SpotifyHomeFeedSection
import moe.rukamori.archivetune.spotify.models.SpotifyTrack

sealed interface SpotifyPlace {
    data object Menu : SpotifyPlace
    data object HomeFeed : SpotifyPlace
    data class SectionItems(val sectionUri: String, val title: String) : SpotifyPlace
    data object LikedSongs : SpotifyPlace
    data object Playlists : SpotifyPlace
    data class PlaylistDetail(val id: String, val name: String) : SpotifyPlace
    data object ArtistsAndReleases : SpotifyPlace
    data class AlbumDetail(val id: String, val name: String) : SpotifyPlace
    data class ArtistDetail(val id: String, val name: String) : SpotifyPlace
    data object Search : SpotifyPlace
    data object WebLogin : SpotifyPlace
    data object Account : SpotifyPlace

    companion object {
        fun encode(place: SpotifyPlace): String = when (place) {
            Menu -> "Menu"
            HomeFeed -> "HomeFeed"
            is SectionItems -> "SectionItems:${place.sectionUri}\u0000${place.title}"
            LikedSongs -> "LikedSongs"
            Playlists -> "Playlists"
            is PlaylistDetail -> "PlaylistDetail:${place.id}\u0000${place.name}"
            ArtistsAndReleases -> "ArtistsAndReleases"
            is AlbumDetail -> "AlbumDetail:${place.id}\u0000${place.name}"
            is ArtistDetail -> "ArtistDetail:${place.id}\u0000${place.name}"
            Search -> "Search"
            WebLogin -> "WebLogin"
            Account -> "Account"
        }

        fun decode(raw: String): SpotifyPlace = when {
            raw == "HomeFeed" -> HomeFeed
            raw.startsWith("SectionItems:") -> raw.removePrefix("SectionItems:").split('\u0000', limit = 2)
                .takeIf { it.size == 2 }?.let { (u, t) -> SectionItems(u, t) } ?: HomeFeed
            raw == "LikedSongs" -> LikedSongs
            raw == "Playlists" -> Playlists
            raw.startsWith("PlaylistDetail:") -> raw.removePrefix("PlaylistDetail:").split('\u0000', limit = 2)
                .takeIf { it.size == 2 }?.let { (id, n) -> PlaylistDetail(id, n) } ?: Playlists
            raw == "ArtistsAndReleases" -> ArtistsAndReleases
            raw.startsWith("AlbumDetail:") -> raw.removePrefix("AlbumDetail:").split('\u0000', limit = 2)
                .takeIf { it.size == 2 }?.let { (id, n) -> AlbumDetail(id, n) } ?: ArtistsAndReleases
            raw.startsWith("ArtistDetail:") -> raw.removePrefix("ArtistDetail:").split('\u0000', limit = 2)
                .takeIf { it.size == 2 }?.let { (id, n) -> ArtistDetail(id, n) } ?: ArtistsAndReleases
            raw == "Search" -> Search
            raw == "WebLogin" -> WebLogin
            raw == "Account" -> Account
            else -> Menu
        }
    }
}

@Composable
fun SpotifyScreen(
    place: SpotifyPlace,
    repository: SpotifyRepository,
    catalog: TrackCatalog,
    controller: PlaybackController,
    navigate: (SpotifyPlace) -> Unit,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    when (place) {
        SpotifyPlace.Menu -> SpotifyMenuScreen(repository, navigate)
        SpotifyPlace.HomeFeed -> SpotifyHomeFeedScreen(repository, navigate)
        is SpotifyPlace.SectionItems -> SpotifySectionItemsScreen(place.sectionUri, repository, navigate)
        SpotifyPlace.LikedSongs -> SpotifyTracksScreen(
            title = "Liked Songs",
            emptyHint = "Sign in to Spotify or like songs in your Spotify account.",
            load = { repository.loadLikedSongs() },
            repository = repository,
            catalog = catalog,
            controller = controller,
            onOpenNowPlaying = onOpenNowPlaying,
        )
        SpotifyPlace.Playlists -> SpotifyPlaylistsScreen(repository, navigate)
        is SpotifyPlace.PlaylistDetail -> SpotifyTracksScreen(
            title = place.name,
            emptyHint = "This playlist is empty or unavailable.",
            load = { repository.loadPlaylistTracks(place.id) },
            repository = repository,
            catalog = catalog,
            controller = controller,
            onOpenNowPlaying = onOpenNowPlaying,
        )
        SpotifyPlace.ArtistsAndReleases -> SpotifyArtistsAndReleasesScreen(repository, navigate)
        is SpotifyPlace.AlbumDetail -> SpotifyTracksScreen(
            title = place.name,
            emptyHint = "No tracks found for this album.",
            load = {
                val alb = repository.loadAlbum(place.id)
                alb?.tracks?.items.orEmpty().map { t ->
                    if (t.album == null) t.copy(
                        album = moe.rukamori.archivetune.spotify.models.SpotifySimpleAlbum(
                            id = alb!!.id,
                            name = alb.name,
                            images = alb.images,
                        ),
                    ) else t
                }
            },
            repository = repository,
            catalog = catalog,
            controller = controller,
            onOpenNowPlaying = onOpenNowPlaying,
        )
        is SpotifyPlace.ArtistDetail -> SpotifyTracksScreen(
            title = place.name,
            emptyHint = "No top tracks found for this artist.",
            load = { repository.loadArtistTopTracks(place.id).second },
            repository = repository,
            catalog = catalog,
            controller = controller,
            onOpenNowPlaying = onOpenNowPlaying,
        )
        SpotifyPlace.Search -> SpotifySearchScreen(repository, catalog, controller, navigate, onOpenNowPlaying)
        SpotifyPlace.WebLogin -> SpotifyWebLoginScreen(
            repository = repository,
            onSuccess = { navigate(SpotifyPlace.Menu) },
            onBack = onBack,
        )
        SpotifyPlace.Account -> SpotifyAccountScreen(repository, navigate, onBack)
    }
}

private enum class SpotifyMenuRow { HomeFeed, LikedSongs, Playlists, ArtistsAndReleases, Search, Account }

@Composable
private fun SpotifyMenuScreen(
    repository: SpotifyRepository,
    navigate: (SpotifyPlace) -> Unit,
) {
    val isSignedIn by repository.isSignedIn.collectAsStateWithLifecycle()
    val user by repository.user.collectAsStateWithLifecycle()
    val haptics = rememberPodiumHaptics()

    LaunchedEffect(isSignedIn) {
        if (isSignedIn && user == null) {
            repository.loadProfile()
        }
    }

    val rows = remember(isSignedIn) {
        if (isSignedIn) {
            listOf(
                SpotifyMenuRow.HomeFeed,
                SpotifyMenuRow.LikedSongs,
                SpotifyMenuRow.Playlists,
                SpotifyMenuRow.ArtistsAndReleases,
                SpotifyMenuRow.Search,
                SpotifyMenuRow.Account,
            )
        } else {
            listOf(
                SpotifyMenuRow.Search,
                SpotifyMenuRow.ArtistsAndReleases,
                SpotifyMenuRow.Account,
            )
        }
    }

    val focus = rememberFocusListState("spotify-menu")
    val activate: (Int) -> Unit = { idx ->
        haptics.confirm()
        when (rows[idx]) {
            SpotifyMenuRow.HomeFeed -> navigate(SpotifyPlace.HomeFeed)
            SpotifyMenuRow.LikedSongs -> navigate(SpotifyPlace.LikedSongs)
            SpotifyMenuRow.Playlists -> navigate(SpotifyPlace.Playlists)
            SpotifyMenuRow.ArtistsAndReleases -> navigate(SpotifyPlace.ArtistsAndReleases)
            SpotifyMenuRow.Search -> navigate(SpotifyPlace.Search)
            SpotifyMenuRow.Account -> if (isSignedIn) navigate(SpotifyPlace.Account) else navigate(SpotifyPlace.WebLogin)
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = rows,
        state = focus,
        key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { MenuPreview.Instrument },
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            SpotifyMenuRow.HomeFeed -> MenuRow("Home Feed", focused, value = "Daily Mixes")
            SpotifyMenuRow.LikedSongs -> MenuRow("Liked Songs", focused)
            SpotifyMenuRow.Playlists -> MenuRow("Playlists", focused)
            SpotifyMenuRow.ArtistsAndReleases -> MenuRow(if (isSignedIn) "Artists & Releases" else "New Releases", focused)
            SpotifyMenuRow.Search -> MenuRow("Search Spotify", focused)
            SpotifyMenuRow.Account -> MenuRow(
                if (isSignedIn) (user?.displayName ?: "Spotify Account") else "Sign in to Spotify",
                focused,
                value = if (isSignedIn) "Connected" else "Guest",
            )
        }
    }
}

@Composable
private fun SpotifyHomeFeedScreen(
    repository: SpotifyRepository,
    navigate: (SpotifyPlace) -> Unit,
) {
    val feed by repository.homeFeed.collectAsStateWithLifecycle()
    var loading by remember { mutableStateOf(feed == null) }
    val haptics = rememberPodiumHaptics()

    LaunchedEffect(Unit) {
        if (feed == null) {
            loading = true
            repository.loadHome()
            loading = false
        }
    }

    val sections: List<SpotifyHomeFeedSection> = remember(feed) {
        feed?.sections?.filter { it.items.isNotEmpty() }.orEmpty()
    }

    if (loading && sections.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "Loading Spotify Feed", "Fetching Daily Mixes & Recommendations…")
        }
        return
    }
    if (sections.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "No Feed Sections", "Sign in to Spotify to load your personalized mixes.")
        }
        return
    }

    val focus = rememberFocusListState("spotify-home-feed")
    val activate: (Int) -> Unit = { idx ->
        haptics.confirm()
        val sec = sections[idx]
        navigate(SpotifyPlace.SectionItems(sec.sectionUri, sec.title ?: "Spotify Mixes"))
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = sections,
        state = focus,
        key = { it.sectionUri },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { MenuPreview.Instrument },
        modifier = Modifier.fillMaxSize(),
    ) { sec, _, focused ->
        MenuRow(
            label = sec.title?.takeIf { it.isNotBlank() } ?: "Made For You",
            focused = focused,
            value = "${sec.items.size}",
        )
    }
}

@Composable
private fun SpotifySectionItemsScreen(
    sectionUri: String,
    repository: SpotifyRepository,
    navigate: (SpotifyPlace) -> Unit,
) {
    val feed by repository.homeFeed.collectAsStateWithLifecycle()
    val items = remember(feed, sectionUri) {
        feed?.sections?.firstOrNull { it.sectionUri == sectionUri }?.items.orEmpty()
    }
    val haptics = rememberPodiumHaptics()

    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "Empty Section", "No items in this Spotify shelf.")
        }
        return
    }

    val focus = rememberFocusListState("spotify-sec-$sectionUri")
    val activate: (Int) -> Unit = { idx ->
        haptics.confirm()
        when (val item = items[idx]) {
            is SpotifyHomeFeedItem.Playlist -> navigate(SpotifyPlace.PlaylistDetail(item.id, item.name))
            is SpotifyHomeFeedItem.Album -> navigate(SpotifyPlace.AlbumDetail(item.id, item.name))
            is SpotifyHomeFeedItem.Artist -> navigate(SpotifyPlace.ArtistDetail(item.id, item.name))
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = items,
        state = focus,
        key = { it.uri },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { item ->
            item.imageUrl?.let { MenuPreview.Artwork(listOf(it)) } ?: MenuPreview.Instrument
        },
        modifier = Modifier.fillMaxSize(),
    ) { item, _, focused ->
        when (item) {
            is SpotifyHomeFeedItem.Playlist -> MenuRow(item.name, focused, value = "Playlist")
            is SpotifyHomeFeedItem.Album -> MenuRow(item.name, focused, value = item.artists.firstOrNull()?.name ?: "Album")
            is SpotifyHomeFeedItem.Artist -> MenuRow(item.name, focused, value = "Artist")
        }
    }
}

@Composable
private fun SpotifyPlaylistsScreen(
    repository: SpotifyRepository,
    navigate: (SpotifyPlace) -> Unit,
) {
    val cached by repository.playlists.collectAsStateWithLifecycle()
    var loading by remember { mutableStateOf(cached.isEmpty()) }
    val haptics = rememberPodiumHaptics()

    LaunchedEffect(Unit) {
        loading = true
        repository.loadPlaylists()
        loading = false
    }

    if (loading && cached.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "Loading Playlists", "Fetching your Spotify library…")
        }
        return
    }
    if (cached.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "No Playlists", "Sign in to Spotify to view your playlists.")
        }
        return
    }

    val focus = rememberFocusListState("spotify-playlists")
    val activate: (Int) -> Unit = { idx ->
        haptics.confirm()
        val pl = cached[idx]
        navigate(SpotifyPlace.PlaylistDetail(pl.id, pl.name))
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = cached,
        state = focus,
        key = { it.id },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { pl ->
            pl.images.firstOrNull()?.url?.let { MenuPreview.Artwork(listOf(it)) } ?: MenuPreview.Instrument
        },
        modifier = Modifier.fillMaxSize(),
    ) { pl, _, focused ->
        MenuRow(
            label = pl.name,
            focused = focused,
            value = pl.tracks?.total?.takeIf { it > 0 }?.toString(),
        )
    }
}

private sealed interface ArtistOrAlbumRow {
    data class ArtistItem(val id: String, val name: String, val artUrl: String?) : ArtistOrAlbumRow
    data class AlbumItem(val id: String, val name: String, val artist: String, val artUrl: String?) : ArtistOrAlbumRow
}

@Composable
private fun SpotifyArtistsAndReleasesScreen(
    repository: SpotifyRepository,
    navigate: (SpotifyPlace) -> Unit,
) {
    val artists by repository.artists.collectAsStateWithLifecycle()
    val releases by repository.newReleases.collectAsStateWithLifecycle()
    val isSignedIn by repository.isSignedIn.collectAsStateWithLifecycle()
    var loading by remember { mutableStateOf(artists.isEmpty() && releases.isEmpty()) }
    val haptics = rememberPodiumHaptics()

    LaunchedEffect(isSignedIn) {
        loading = true
        if (isSignedIn) repository.loadArtists()
        repository.loadNewReleases()
        loading = false
    }

    val rows = remember(artists, releases) {
        buildList {
            artists.forEach { a -> add(ArtistOrAlbumRow.ArtistItem(a.id, a.name, a.images.firstOrNull()?.url)) }
            releases.forEach { al ->
                add(
                    ArtistOrAlbumRow.AlbumItem(
                        id = al.id,
                        name = al.name,
                        artist = al.artists.joinToString(", ") { it.name },
                        artUrl = al.images.firstOrNull()?.url,
                    ),
                )
            }
        }
    }

    if (loading && rows.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "Loading", "Fetching artists & new releases…")
        }
        return
    }
    if (rows.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "Nothing Loaded", "Try searching or signing in to Spotify.")
        }
        return
    }

    val focus = rememberFocusListState("spotify-artists-releases")
    val activate: (Int) -> Unit = { idx ->
        haptics.confirm()
        when (val r = rows[idx]) {
            is ArtistOrAlbumRow.ArtistItem -> navigate(SpotifyPlace.ArtistDetail(r.id, r.name))
            is ArtistOrAlbumRow.AlbumItem -> navigate(SpotifyPlace.AlbumDetail(r.id, r.name))
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = rows,
        state = focus,
        key = {
            when (it) {
                is ArtistOrAlbumRow.ArtistItem -> "a:${it.id}"
                is ArtistOrAlbumRow.AlbumItem -> "al:${it.id}"
            }
        },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { r ->
            val u = when (r) {
                is ArtistOrAlbumRow.ArtistItem -> r.artUrl
                is ArtistOrAlbumRow.AlbumItem -> r.artUrl
            }
            u?.let { MenuPreview.Artwork(listOf(it)) } ?: MenuPreview.Instrument
        },
        modifier = Modifier.fillMaxSize(),
    ) { r, _, focused ->
        when (r) {
            is ArtistOrAlbumRow.ArtistItem -> MenuRow(r.name, focused, value = "Artist")
            is ArtistOrAlbumRow.AlbumItem -> MenuRow(r.name, focused, value = r.artist.ifBlank { "Album" })
        }
    }
}

@Composable
private fun SpotifyTracksScreen(
    title: String,
    emptyHint: String,
    load: suspend () -> List<SpotifyTrack>,
    repository: SpotifyRepository,
    catalog: TrackCatalog,
    controller: PlaybackController,
    onOpenNowPlaying: () -> Unit,
) {
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val snapshot by controller.snapshot.collectAsStateWithLifecycle()
    val haptics = rememberPodiumHaptics()

    LaunchedEffect(title) {
        loading = true
        val raw = load()
        repository.cacheTracks(raw)
        val mapped = raw.filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
        catalog.remember(mapped)
        tracks = mapped
        loading = false
    }

    if (loading && tracks.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "Loading $title", "Fetching tracks from Spotify…")
        }
        return
    }
    if (tracks.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(LocalScreenInsets.current.listPadding()), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "No Tracks", emptyHint)
        }
        return
    }

    val focus = rememberFocusListState("spotify-tracks-$title")
    val activate: (Int) -> Unit = { idx ->
        haptics.confirm()
        catalog.remember(tracks)
        controller.playContext(tracks.map { it.id }, idx, title)
        onOpenNowPlaying()
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = tracks,
        state = focus,
        key = { it.id.value },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        preview = { t -> t.artwork?.uri?.let { MenuPreview.Artwork(listOf(it)) } ?: MenuPreview.Instrument },
        modifier = Modifier.fillMaxSize(),
    ) { track, _, focused ->
        TrackRow(
            title = track.title,
            subtitle = track.artists.joinToString(", ") { it.name },
            focused = focused,
            artworkUri = track.artwork?.uri,
            active = snapshot.item?.trackId == track.id,
        )
    }
}

private sealed interface SpotifySearchHit {
    data class TrackHit(val track: Track) : SpotifySearchHit
    data class AlbumHit(val id: String, val name: String, val artist: String, val artUrl: String?) : SpotifySearchHit
    data class PlaylistHit(val id: String, val name: String, val artUrl: String?) : SpotifySearchHit
    data class ArtistHit(val id: String, val name: String, val artUrl: String?) : SpotifySearchHit
}

@Composable
private fun SpotifySearchScreen(
    repository: SpotifyRepository,
    catalog: TrackCatalog,
    controller: PlaybackController,
    navigate: (SpotifyPlace) -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val insets = LocalScreenInsets.current
    val haptics = rememberPodiumHaptics()
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf<List<SpotifySearchHit>>(emptyList()) }
    var playTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    val snapshot by controller.snapshot.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        delay(200)
        requester.requestFocus()
        keyboard?.show()
    }
    KeyboardAwayOnLeave()

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            hits = emptyList()
            playTracks = emptyList()
            return@LaunchedEffect
        }
        delay(320)
        searching = true
        val res = repository.search(q)
        val rawTracks = res?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }
        repository.cacheTracks(rawTracks)
        val podiumTracks = rawTracks.map { it.toPodiumTrack() }
        catalog.remember(podiumTracks)
        playTracks = podiumTracks
        hits = buildList {
            podiumTracks.forEach { add(SpotifySearchHit.TrackHit(it)) }
            res?.albums?.items.orEmpty().take(5).forEach { al ->
                add(SpotifySearchHit.AlbumHit(al.id, al.name, al.artists.joinToString(", ") { it.name }, al.images.firstOrNull()?.url))
            }
            res?.playlists?.items.orEmpty().take(5).forEach { pl ->
                add(SpotifySearchHit.PlaylistHit(pl.id, pl.name, pl.images.firstOrNull()?.url))
            }
            res?.artists?.items.orEmpty().take(4).forEach { ar ->
                add(SpotifySearchHit.ArtistHit(ar.id, ar.name, ar.images.firstOrNull()?.url))
            }
        }
        searching = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(top = insets.top + Spacing.m),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m, vertical = Spacing.xs),
        ) {
            PaperTextField(
                value = query,
                onChange = { query = it },
                focus = requester,
                onDone = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                },
                placeholder = "Search Spotify…",
                description = "Search Spotify",
                action = KeyboardAction.SEARCH,
            )
        }

        if (searching && hits.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                MessageState(PodiumSymbol.Search, "Searching Spotify", "Looking up tracks, albums & playlists…")
            }
        } else if (hits.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                MessageState(
                    PodiumSymbol.Search,
                    if (query.trim().length < 2) "Search Spotify" else "No Results",
                    if (query.trim().length < 2) "Type an artist, song, or album." else "Try another query.",
                )
            }
        } else {
            val focus = rememberFocusListState("spotify-search")
            val activate: (Int) -> Unit = { idx ->
                haptics.confirm()
                when (val h = hits[idx]) {
                    is SpotifySearchHit.TrackHit -> {
                        val tIdx = playTracks.indexOfFirst { it.id == h.track.id }.coerceAtLeast(0)
                        catalog.remember(playTracks)
                        controller.playContext(playTracks.map { it.id }, tIdx, "Spotify Search")
                        onOpenNowPlaying()
                    }
                    is SpotifySearchHit.AlbumHit -> navigate(SpotifyPlace.AlbumDetail(h.id, h.name))
                    is SpotifySearchHit.PlaylistHit -> navigate(SpotifyPlace.PlaylistDetail(h.id, h.name))
                    is SpotifySearchHit.ArtistHit -> navigate(SpotifyPlace.ArtistDetail(h.id, h.name))
                }
            }
            ListInputEffect(focus, onActivate = activate)
            FocusList(
                items = hits,
                state = focus,
                key = {
                    when (it) {
                        is SpotifySearchHit.TrackHit -> "t:${it.track.id.value}"
                        is SpotifySearchHit.AlbumHit -> "al:${it.id}"
                        is SpotifySearchHit.PlaylistHit -> "pl:${it.id}"
                        is SpotifySearchHit.ArtistHit -> "ar:${it.id}"
                    }
                },
                contentPadding = insets.listPadding(),
                onActivate = activate,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { hit, _, focused ->
                when (hit) {
                    is SpotifySearchHit.TrackHit -> TrackRow(
                        title = hit.track.title,
                        subtitle = hit.track.artists.joinToString(", ") { it.name },
                        focused = focused,
                        artworkUri = hit.track.artwork?.uri,
                        active = snapshot.item?.trackId == hit.track.id,
                    )
                    is SpotifySearchHit.AlbumHit -> MenuRow(hit.name, focused, value = "Album · ${hit.artist}")
                    is SpotifySearchHit.PlaylistHit -> MenuRow(hit.name, focused, value = "Playlist")
                    is SpotifySearchHit.ArtistHit -> MenuRow(hit.name, focused, value = "Artist")
                }
            }
        }
    }
}

private enum class AccountRow { Profile, Refresh, SignOut }

@Composable
private fun SpotifyAccountScreen(
    repository: SpotifyRepository,
    navigate: (SpotifyPlace) -> Unit,
    onBack: () -> Unit,
) {
    val user by repository.user.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val haptics = rememberPodiumHaptics()
    val rows = AccountRow.entries
    val focus = rememberFocusListState("spotify-account")

    LaunchedEffect(Unit) {
        if (user == null) repository.loadProfile()
    }

    val activate: (Int) -> Unit = { idx ->
        when (rows[idx]) {
            AccountRow.Profile -> {
                haptics.confirm()
                navigate(SpotifyPlace.WebLogin)
            }
            AccountRow.Refresh -> {
                haptics.confirm()
                scope.launch {
                    repository.ensureToken(forceRefresh = true)
                    repository.loadProfile()
                }
            }
            AccountRow.SignOut -> {
                haptics.confirm()
                repository.logout()
                onBack()
            }
        }
    }
    ListInputEffect(focus, onActivate = activate)
    FocusList(
        items = rows,
        state = focus,
        key = { it },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = activate,
        modifier = Modifier.fillMaxSize(),
    ) { row, _, focused ->
        when (row) {
            AccountRow.Profile -> MenuRow(
                user?.displayName ?: "Spotify Account",
                focused,
                value = "Re-authenticate",
            )
            AccountRow.Refresh -> MenuRow("Refresh Session", focused, showChevron = false)
            AccountRow.SignOut -> MenuRow("Sign Out", focused, showChevron = false)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SpotifyWebLoginScreen(
    repository: SpotifyRepository,
    onSuccess: () -> Unit,
    onBack: () -> Unit,
) {
    if (LocalMiniature.current) {
        Box(Modifier.fillMaxSize())
        return
    }
    val colors = PodiumTheme.colors
    val type = PodiumTheme.type
    val scope = rememberCoroutineScope()
    var statusText by remember { mutableStateOf("Sign in to Spotify") }
    var captured by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun checkCookiesForLogin() {
        if (captured) return
        val cm = CookieManager.getInstance()
        val openCookies = cm.getCookie("https://open.spotify.com").orEmpty()
        val accCookies = cm.getCookie("https://accounts.spotify.com").orEmpty()
        val dotCookies = cm.getCookie("https://.spotify.com").orEmpty()
        val combined = "$openCookies; $accCookies; $dotCookies"
        val spDc = extractCookieValue(combined, "sp_dc")
        if (!spDc.isNullOrBlank()) {
            captured = true
            val spKey = extractCookieValue(combined, "sp_key").orEmpty()
            statusText = "Signing in…"
            scope.launch {
                val ok = repository.saveLoginCookies(spDc, spKey)
                if (ok) {
                    onSuccess()
                } else {
                    captured = false
                    statusText = "Could not verify Spotify token — try again"
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                clearHistory()
                removeAllViews()
                destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .safeDrawingPadding(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(colors.canvas)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                PodiumText(statusText, type.rowFocused, colors.labelPrimary, maxLines = 1, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(Spacing.s))
                Box(
                    Modifier
                        .clip(ContinuousShape(Spacing.s))
                        .background(colors.highlight.copy(alpha = 0.25f))
                        .clickable { checkCookiesForLogin() }
                        .padding(horizontal = Spacing.s, vertical = 4.dp),
                ) {
                    PodiumText("Done", type.caption, colors.labelPrimary)
                }
                Spacer(Modifier.width(Spacing.xs))
                Box(
                    Modifier
                        .clip(ContinuousShape(Spacing.s))
                        .background(colors.highlight.copy(alpha = 0.15f))
                        .clickable { onBack() }
                        .padding(horizontal = Spacing.s, vertical = 4.dp),
                ) {
                    PodiumText("Close", type.caption, colors.labelSecondary)
                }
            }

            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = false
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                checkCookiesForLogin()
                            }
                        }
                        webViewRef = this
                        loadUrl(SpotifyAuth.LOGIN_URL)
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

private fun extractCookieValue(cookieHeader: String, name: String): String? {
    return cookieHeader.split(';')
        .map { it.trim() }
        .firstOrNull { it.startsWith("$name=") }
        ?.substringAfter("$name=")
        ?.trim()
        ?.takeIf { it.isNotBlank() }
}
