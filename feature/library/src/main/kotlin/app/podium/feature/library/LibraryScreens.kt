package app.podium.feature.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LoadingScreen
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuPreview
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.MessageState
import app.podium.core.designsystem.component.TrackRow
import app.podium.core.designsystem.component.formatDuration
import app.podium.core.designsystem.l10n.LocalAppStrings
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.model.Track
import app.podium.player.api.FavoritesRepository
import app.podium.sources.api.CapabilityAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A menu entry: its label, what its next column looks like, and what choosing it does. */
private data class MenuEntry(
    val label: String,
    val preview: MenuPreview,
    val action: () -> Unit,
    val leading: PodiumSymbol? = null,
    val chevron: Boolean = true,
    val value: String? = null,
)

@Composable
private fun PaperMenu(entries: List<MenuEntry>, stateKey: String) {
    val focus = rememberFocusListState(stateKey)
    ListInputEffect(focus, onActivate = { entries[it].action() })
    FocusList(
        items = entries,
        state = focus,
        key = { it.label },
        contentPadding = LocalScreenInsets.current.listPadding(),
        onActivate = { entries[it].action() },
        preview = { it.preview },
        modifier = Modifier.fillMaxSize(),
    ) { entry, _, focused ->
        MenuRow(entry.label, focused, value = entry.value, leading = entry.leading, showChevron = entry.chevron)
    }
}

/**
 * The main menu (navigation-map.md §1, D-29), on the paper like every list: the focused item's
 * next column is previewed beyond the arc. Only implemented destinations appear — nothing faked.
 */
@Composable
fun HomeScreen(
    repository: LibraryRepository,
    nowPlayingArtwork: String?,
    nowPlayingActive: Boolean,
    onMusic: () -> Unit,
    onShuffleSongs: () -> Unit,
    onNowPlaying: () -> Unit,
    onSettings: () -> Unit,
    /** ONLINE (D-34), when an online source is connected; [onlineArtwork] previews it. */
    onOnline: (() -> Unit)? = null,
    onlineArtwork: List<String> = emptyList(),
    /** Online Radio (Tunisian FM + worldwide directory). */
    onRadio: (() -> Unit)? = null,
    /** Lifestyle hub: Podcasts, Holy Quran, Books. */
    onLifestyle: (() -> Unit)? = null,
    /** Tools hub: Gallery, Clock, Voice Memos, Listen Together. */
    onTools: (() -> Unit)? = null,
    /** Podcasts: Apple Podcasts / iTunes & Podcast Index. */
    onPodcasts: (() -> Unit)? = null,
    /** Holy Quran: Quran.com API with synchronized Mosshaf & reciters. */
    onQuran: (() -> Unit)? = null,
    /** SoundCloud: direct streaming, likes, playlists, stream & charts. */
    onSoundCloud: (() -> Unit)? = null,
    /** Spotify: YumaPlayer catalog, Home Feed, Liked Songs, Playlists & Search. */
    onSpotify: (() -> Unit)? = null,
    /** My Mix: unified Library, Home Mix, and Offline Downloads across YT, Spotify, SoundCloud & Local. */
    onMyMix: (() -> Unit)? = null,
    /** YouTube: ad-blocked browser with background playback. */
    onYouTube: (() -> Unit)? = null,
    /** Gallery: Iris Gallery & TeleDrop Cover Flow photo/video browser and editor. */
    onGallery: (() -> Unit)? = null,
    /** Books: Librera-style Cover Flow book reader (PDF, EPUB, TXT, FB2, CBZ & Online Library). */
    onBooks: (() -> Unit)? = null,
    /** Clock: World Clock & WakeIQ smart music alarms. */
    onClock: (() -> Unit)? = null,
    /** Listen Together: local-network synchronized listening with friends. */
    onListenTogether: (() -> Unit)? = null,
    listenTogetherValue: String? = null,
    /** Voice Memos: record and play back voice notes, like the iPod's. */
    onVoiceMemos: (() -> Unit)? = null,
    /** Insights: comprehensive activity report across Music, YT Music, YouTube, SoundCloud, Radio, Podcasts, Quran, Books, and Gallery. */
    onInsights: (() -> Unit)? = null,
    /** Unified Retro Modes hub: Winamp XP 2.91 & Cassette Walkman / Studio Deck. */
    onRetroModes: (() -> Unit)? = null,
    /** A source that needs the listener (music access) offers its action first, as in Music. */
    onSourceAction: (CapabilityAction) -> Unit = {},
) {
    val songs by repository.songs.collectAsStateWithLifecycle()
    val actions by repository.pendingActions.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val tracks = (songs as? LibraryState.Ready)?.tracks.orEmpty()
    val art = remember(tracks) { LibraryIndex.artwork(tracks) }
    val shuffled = remember(art) { art.shuffled() }
    val entries = buildList {
        actions.forEach { add(MenuEntry(it.note, MenuPreview.None, { onSourceAction(it.action) }, leading = PodiumSymbol.Lock, chevron = false)) }
        if (nowPlayingActive) add(MenuEntry(strings.nowPlaying, MenuPreview.Artwork(listOfNotNull(nowPlayingArtwork)), onNowPlaying))
        add(MenuEntry(strings.music, MenuPreview.Artwork(art), onMusic))
        if (onMyMix != null) add(MenuEntry("My Mix", MenuPreview.Instrument, onMyMix))
        if (onOnline != null) add(MenuEntry(strings.online, if (onlineArtwork.isEmpty()) MenuPreview.None else MenuPreview.Carousel(onlineArtwork), onOnline))
        if (onYouTube != null) add(MenuEntry(strings.youTube, MenuPreview.YouTubeLogo, onYouTube))
        if (onSoundCloud != null) add(MenuEntry(strings.soundCloud, MenuPreview.Instrument, onSoundCloud))
        if (onSpotify != null) add(MenuEntry("Spotify", MenuPreview.Instrument, onSpotify))
        if (onRadio != null) add(MenuEntry(strings.radio, MenuPreview.Instrument, onRadio))
        if (onLifestyle != null) {
            add(MenuEntry(strings.lifestyle, MenuPreview.Instrument, onLifestyle))
        } else {
            if (onPodcasts != null) add(MenuEntry(strings.podcasts, MenuPreview.Instrument, onPodcasts))
            if (onQuran != null) add(MenuEntry(strings.quran, MenuPreview.Instrument, onQuran))
            if (onBooks != null) add(MenuEntry(strings.books, MenuPreview.Instrument, onBooks))
        }
        if (onTools != null) {
            add(MenuEntry(strings.tools, MenuPreview.Instrument, onTools))
        } else {
            if (onGallery != null) add(MenuEntry(strings.gallery, MenuPreview.Instrument, onGallery))
            if (onClock != null) add(MenuEntry(strings.clock, MenuPreview.Instrument, onClock))
            if (onVoiceMemos != null) add(MenuEntry(strings.voiceMemos, MenuPreview.VoiceMemoLogo, onVoiceMemos))
            if (onListenTogether != null) add(MenuEntry(strings.listenTogether, MenuPreview.Instrument, onListenTogether, value = listenTogetherValue))
        }
        add(MenuEntry(strings.shuffleSongs, MenuPreview.Carousel(shuffled), onShuffleSongs, chevron = false))
        if (onRetroModes != null) add(MenuEntry("Retro Modes", MenuPreview.Instrument, onRetroModes))
        if (onInsights != null) add(MenuEntry(strings.insights, MenuPreview.Instrument, onInsights))
        add(MenuEntry(strings.settings, MenuPreview.Instrument, onSettings))
    }
    PaperMenu(entries, "home")
}

/** Lifestyle hub menu: Podcasts, Quran, and Books. */
@Composable
fun LifestyleScreen(
    onPodcasts: () -> Unit,
    onQuran: () -> Unit,
    onBooks: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val entries = listOf(
        MenuEntry(strings.podcasts, MenuPreview.Instrument, onPodcasts),
        MenuEntry(strings.quran, MenuPreview.Instrument, onQuran),
        MenuEntry(strings.books, MenuPreview.Instrument, onBooks),
    )
    PaperMenu(entries, "lifestyle")
}

/** Tools hub menu: Gallery, Clock, Voice Memos (with classic iPod mic logo), and Listen Together. */
@Composable
fun ToolsScreen(
    onGallery: () -> Unit,
    onClock: () -> Unit,
    onVoiceMemos: () -> Unit,
    onListenTogether: () -> Unit,
    listenTogetherValue: String? = null,
    onEcosystemSync: (() -> Unit)? = null,
    ecosystemSyncValue: String? = null,
) {
    val strings = LocalAppStrings.current
    val entries = buildList {
        add(MenuEntry(strings.gallery, MenuPreview.Instrument, onGallery))
        add(MenuEntry(strings.clock, MenuPreview.Instrument, onClock))
        add(MenuEntry(strings.voiceMemos, MenuPreview.VoiceMemoLogo, onVoiceMemos))
        add(MenuEntry(strings.listenTogether, MenuPreview.Instrument, onListenTogether, value = listenTogetherValue))
        if (onEcosystemSync != null) {
            add(MenuEntry("Ecosystem Sync", MenuPreview.Instrument, onEcosystemSync, value = ecosystemSyncValue))
        }
    }
    PaperMenu(entries, "tools")
}

/** The Music menu. Sources that need the user (e.g. permission) offer their action first. */
@Composable
fun MusicScreen(
    repository: LibraryRepository,
    favorites: FavoritesRepository,
    onCoverFlow: () -> Unit,
    onAlbums: () -> Unit,
    onArtists: () -> Unit,
    onSongs: () -> Unit,
    onFavorites: () -> Unit,
    onSourceAction: (CapabilityAction) -> Unit,
    /** The listener's playlists (D-106); null leaves Playlists out. */
    playlists: PlaylistRepository? = null,
    onPlaylists: () -> Unit = {},
    /** Offline downloaded songs; shown in Music for offline access. */
    onDownloads: (() -> Unit)? = null,
    downloadsValue: String? = null,
    downloadsArtwork: List<String> = emptyList(),
) {
    val songs by repository.songs.collectAsStateWithLifecycle()
    val actions by repository.pendingActions.collectAsStateWithLifecycle()
    val favoriteIds by favorites.favorites.collectAsStateWithLifecycle()
    val tracks = (songs as? LibraryState.Ready)?.tracks.orEmpty()
    val albums by remember(repository) { repository.albums() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val artists by remember(repository) { repository.artists() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val albumArt = remember(albums) { albums.mapNotNull { it.artworkUri }.take(10) }
    val artistArt = remember(artists) { artists.mapNotNull { it.artworkUri }.take(8) }
    val songArt = remember(tracks) { LibraryIndex.artwork(tracks) }
    val favoriteArt = remember(tracks, favoriteIds) { tracks.filter { it.id in favoriteIds }.mapNotNull { it.artwork?.uri }.distinct().take(8) }
    val playlistList by (playlists?.playlists ?: NoPlaylists).collectAsStateWithLifecycle()
    val playlistArt = remember(playlistList) { playlistList.orEmpty().flatMap { it.covers.take(2) }.distinct().take(8) }
    val strings = LocalAppStrings.current
    val entries = buildList {
        actions.forEach { add(MenuEntry(it.note, MenuPreview.None, { onSourceAction(it.action) }, leading = PodiumSymbol.Lock, chevron = false)) }
        if (onDownloads != null) add(MenuEntry(strings.downloads, if (downloadsArtwork.isEmpty()) MenuPreview.None else MenuPreview.Artwork(downloadsArtwork), onDownloads, value = downloadsValue))
        add(MenuEntry(strings.coverFlow, MenuPreview.Carousel(albumArt), onCoverFlow))
        add(MenuEntry(strings.albums, MenuPreview.Artwork(albumArt), onAlbums))
        add(MenuEntry(strings.artists, if (artistArt.isEmpty()) MenuPreview.None else MenuPreview.Artwork(artistArt, round = true), onArtists))
        add(MenuEntry(strings.songs, MenuPreview.Artwork(songArt), onSongs))
        add(MenuEntry(strings.favorites, if (favoriteArt.isEmpty()) MenuPreview.None else MenuPreview.Artwork(favoriteArt), onFavorites))
        if (playlists != null) add(MenuEntry(strings.playlists, if (playlistArt.isEmpty()) MenuPreview.None else MenuPreview.Artwork(playlistArt), onPlaylists))
    }
    PaperMenu(entries, "music")
}

/**
 * Every song from every library source, A to Z. Center plays the list from the focused song;
 * long-press Center offers Play next / Add to Up Next.
 */
@Composable
fun SongsScreen(
    repository: LibraryRepository,
    onPlay: (tracks: List<Track>, index: Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
) {
    val state by repository.songs.collectAsStateWithLifecycle()
    val actions by repository.pendingActions.collectAsStateWithLifecycle()
    val insets = LocalScreenInsets.current
    val tracks = (state as? LibraryState.Ready)?.tracks.orEmpty()
    val focus = rememberFocusListState("songs")
    val menu = songMenu(onPlayNext, onAddToQueue)
    val showMenu: (Int) -> Unit = { index -> tracks.getOrNull(index)?.let(menu) }
    ListInputEffect(focus, onActivate = { onPlay(tracks, it) }, onLongPress = showMenu)

    when {
        state is LibraryState.Loading -> LoadingScreen("Reading your music")
        tracks.isEmpty() -> Box(Modifier.fillMaxSize().padding(top = insets.top, bottom = insets.bottom), contentAlignment = Alignment.Center) {
            MessageState(PodiumSymbol.Note, "No songs yet", noMusicMessage(actions.isNotEmpty()))
        }
        else -> FocusList(
            items = tracks,
            state = focus,
            key = { it.id.value },
            contentPadding = insets.listPadding(),
            onActivate = { onPlay(tracks, it) },
            onLongPress = showMenu,
            preview = { track -> MenuPreview.Artwork(listOfNotNull(track.artwork?.uri)) },
            modifier = Modifier.fillMaxSize(),
        ) { track, _, focused ->
            TrackRow(
                title = track.title,
                subtitle = track.artistDisplay,
                focused = focused,
                artworkUri = track.artwork?.uri,
                trailing = formatDuration(track.durationMs),
            )
        }
    }
}

private val NoPlaylists: StateFlow<List<LibraryPlaylist>?> = MutableStateFlow(null)
