package app.podium.mymix

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.AppGraph
import app.podium.core.common.Outcome
import app.podium.core.designsystem.component.FocusList
import app.podium.core.designsystem.component.ListInputEffect
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuPreview
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.TrackRow
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.interaction.rememberFocusListState
import app.podium.core.interaction.rememberPodiumHaptics
import app.podium.core.model.Track
import app.podium.feature.library.LibraryState
import app.podium.player.api.PlaybackController
import app.podium.spotify.toPodiumTrack
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

sealed interface MyMixPlace {
    data object Menu : MyMixPlace
    data object Library : MyMixPlace
    data object HomeMix : MyMixPlace
    data object Downloads : MyMixPlace

    companion object {
        fun encode(place: MyMixPlace): String = when (place) {
            Menu -> "menu"
            Library -> "library"
            HomeMix -> "homemix"
            Downloads -> "downloads"
        }

        fun decode(raw: String): MyMixPlace = when (raw) {
            "library" -> Library
            "homemix" -> HomeMix
            "downloads" -> Downloads
            else -> Menu
        }
    }
}

enum class MyMixFilter(val label: String) {
    ALL("All"),
    YT("YT"),
    SP("SP"),
    SC("SC"),
    LOCAL("Local"),
}

fun myMixSourceTag(track: Track): String = when (track.source.sourceId.value) {
    "ytmusic" -> "YT"
    "spotify" -> "SP"
    "soundcloud" -> "SC"
    "local" -> "LOCAL"
    else -> track.source.sourceId.value.uppercase().take(5)
}

fun myMixMatchesFilter(track: Track, filter: MyMixFilter): Boolean = when (filter) {
    MyMixFilter.ALL -> true
    MyMixFilter.YT -> track.source.sourceId.value == "ytmusic"
    MyMixFilter.SP -> track.source.sourceId.value == "spotify"
    MyMixFilter.SC -> track.source.sourceId.value == "soundcloud"
    MyMixFilter.LOCAL -> track.source.sourceId.value == "local"
}

/** Round-robin interleaving across multiple source lists, deduplicated by track id. */
fun interleaveTracks(vararg lists: List<Track>): List<Track> {
    val maxLen = lists.maxOfOrNull { it.size } ?: 0
    val seen = HashSet<String>()
    val out = ArrayList<Track>()
    for (i in 0 until maxLen) {
        for (list in lists) {
            if (i < list.size) {
                val t = list[i]
                if (seen.add(t.id.value)) out.add(t)
            }
        }
    }
    return out
}

/** Shared loader used by K7, Winamp XP, and Terminal TUI to fetch a blended My Mix list. */
suspend fun loadMyMixCombined(graph: AppGraph): List<Track> {
    val ytLikes = runCatching { graph.online.likedTracks.firstOrNull().orEmpty() }.getOrDefault(emptyList())
    val ytShelves = if (ytLikes.size < 10) {
        (runCatching { graph.online.shelves() }.getOrNull() as? Outcome.Success)?.value
            .orEmpty().flatMap { it.tracks }
    } else emptyList()
    val ytAll = (ytLikes + ytShelves).distinctBy { it.id }

    if (graph.spotifyRepository.isSignedIn.value && graph.spotifyRepository.likedTracks.value.isEmpty()) {
        runCatching { graph.spotifyRepository.loadLikedSongs(50) }
    }
    val spLikes = graph.spotifyRepository.likedTracks.value.map { it.toPodiumTrack() }
    val spFallback = if (spLikes.isEmpty()) {
        runCatching { graph.spotifyRepository.search("trending hits", types = listOf("track")) }
            .getOrNull()?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
    } else emptyList()
    val spAll = (spLikes + spFallback).distinctBy { it.id }

    if (graph.soundcloudRepository.likedTracks.value.isEmpty() && graph.soundcloudRepository.chartsTracks.value.isEmpty()) {
        runCatching { graph.soundcloudRepository.loadLikes() }
        runCatching { graph.soundcloudRepository.loadCharts() }
    }
    val scAll = (graph.soundcloudRepository.likedTracks.value + graph.soundcloudRepository.streamTracks.value + graph.soundcloudRepository.chartsTracks.value)
        .distinctBy { it.id }
        .map { it.toPodiumTrack() }

    return interleaveTracks(ytAll, spAll, scAll)
}

@Composable
fun MyMixScreen(
    place: MyMixPlace,
    graph: AppGraph,
    controller: PlaybackController,
    navigate: (MyMixPlace) -> Unit,
    openNowPlaying: () -> Unit,
) {
    when (place) {
        MyMixPlace.Menu -> MyMixMenuScreen(graph, navigate)
        MyMixPlace.Library -> MyMixLibraryScreen(graph, controller, openNowPlaying)
        MyMixPlace.HomeMix -> MyMixHomeMixScreen(graph, controller, openNowPlaying)
        MyMixPlace.Downloads -> MyMixDownloadsScreen(graph, controller, openNowPlaying)
    }
}

private enum class MyMixMenuRow(val title: String, val subtitle: String, val place: MyMixPlace) {
    Library("Library", "YT · Spotify · SoundCloud Likes", MyMixPlace.Library),
    HomeMix("Home Mix", "Trending · Feed · Stream", MyMixPlace.HomeMix),
    Downloads("Downloads", "Offline + Local Music", MyMixPlace.Downloads),
}

@Composable
private fun MyMixMenuScreen(
    graph: AppGraph,
    navigate: (MyMixPlace) -> Unit,
) {
    val haptics = rememberPodiumHaptics()
    val rows = MyMixMenuRow.entries
    val focus = rememberFocusListState("mymix-menu")

    val activate: (Int) -> Unit = { idx ->
        haptics.confirm()
        navigate(rows[idx].place)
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
        MenuRow(
            label = row.title,
            focused = focused,
            value = row.subtitle,
        )
    }
}

@Composable
private fun MyMixLibraryScreen(
    graph: AppGraph,
    controller: PlaybackController,
    openNowPlaying: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberPodiumHaptics()
    val spLikes by graph.spotifyRepository.likedTracks.collectAsStateWithLifecycle()
    val scLikes by graph.soundcloudRepository.likedTracks.collectAsStateWithLifecycle()
    var ytLikes by remember { mutableStateOf<List<Track>>(emptyList()) }
    var filter by remember { mutableStateOf(MyMixFilter.ALL) }
    var spLimit by remember { mutableIntStateOf(50) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        ytLikes = runCatching { graph.online.likedTracks.firstOrNull().orEmpty() }.getOrDefault(emptyList())
        if (graph.spotifyRepository.isSignedIn.value && spLikes.isEmpty()) {
            runCatching { graph.spotifyRepository.loadLikedSongs(spLimit) }
        }
        if (scLikes.isEmpty()) {
            runCatching { graph.soundcloudRepository.loadLikes() }
        }
        loading = false
    }

    val blended = remember(ytLikes, spLikes, scLikes) {
        interleaveTracks(
            ytLikes,
            spLikes.map { it.toPodiumTrack() },
            scLikes.map { it.toPodiumTrack() },
        )
    }
    val visible = remember(blended, filter) { blended.filter { myMixMatchesFilter(it, filter) } }

    fun loadMoreLikes() {
        if (loadingMore) return
        scope.launch {
            loadingMore = true
            val nextLimit = (spLimit + 50).coerceAtMost(250)
            if (graph.spotifyRepository.isSignedIn.value && nextLimit > spLimit) {
                spLimit = nextLimit
                runCatching { graph.spotifyRepository.loadLikedSongs(spLimit) }
            }
            runCatching { graph.soundcloudRepository.loadLikes() }
            ytLikes = runCatching { graph.online.likedTracks.firstOrNull().orEmpty() }.getOrDefault(ytLikes)
            loadingMore = false
        }
    }

    MyMixTrackListScaffold(
        filters = listOf(MyMixFilter.ALL, MyMixFilter.YT, MyMixFilter.SP, MyMixFilter.SC),
        activeFilter = filter,
        onSelectFilter = { filter = it },
        tracks = visible,
        loading = loading,
        loadingMore = loadingMore,
        emptyText = "No liked songs yet across YT Music, Spotify, or SoundCloud.",
        statusBanner = statusBanner,
        allowDownload = true,
        listKey = "mymix-library",
        onPlay = { idx ->
            haptics.confirm()
            graph.catalog.remember(visible)
            controller.playContext(visible.map { it.id }, idx, "My Mix · Library")
            openNowPlaying()
        },
        onDownload = { track ->
            haptics.confirm()
            graph.catalog.remember(listOf(track))
            graph.downloads.download(track)
            statusBanner = "Downloading: ${track.title}"
        },
        onLoadMore = { loadMoreLikes() },
    )
}

private val HomeMixDiscoveryQueries = listOf(
    "top hits 2025",
    "chill vibes mix",
    "arabic rap hits",
    "indie electronic",
    "late night lofi",
    "classic hip hop",
    "global viral 50",
)

@Composable
private fun MyMixHomeMixScreen(
    graph: AppGraph,
    controller: PlaybackController,
    openNowPlaying: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberPodiumHaptics()
    val scStream by graph.soundcloudRepository.streamTracks.collectAsStateWithLifecycle()
    val scCharts by graph.soundcloudRepository.chartsTracks.collectAsStateWithLifecycle()

    var ytTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var spTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var extraTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var filter by remember { mutableStateOf(MyMixFilter.ALL) }
    var page by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    suspend fun loadInitialMix() {
        loading = true
        val shelves = (runCatching { graph.online.shelves() }.getOrNull() as? Outcome.Success)?.value.orEmpty()
        ytTracks = shelves.flatMap { it.tracks }.distinctBy { it.id }

        if (graph.spotifyRepository.isSignedIn.value) {
            runCatching { graph.spotifyRepository.loadHome() }
            runCatching { graph.spotifyRepository.loadRecentlyPlayed(25) }
        }
        val spRecent = graph.spotifyRepository.recentlyPlayed.value.map { it.toPodiumTrack() }
        val spDiscover = runCatching {
            graph.spotifyRepository.search(HomeMixDiscoveryQueries[0], types = listOf("track"))
        }.getOrNull()?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
        spTracks = (spRecent + spDiscover).distinctBy { it.id }

        runCatching { graph.soundcloudRepository.loadStream() }
        runCatching { graph.soundcloudRepository.loadCharts() }
        page = 1
        extraTracks = emptyList()
        loading = false
    }

    LaunchedEffect(Unit) { loadInitialMix() }

    fun loadMoreMix() {
        if (loadingMore) return
        scope.launch {
            loadingMore = true
            val q = HomeMixDiscoveryQueries[page % HomeMixDiscoveryQueries.size]
            val spBatch = runCatching {
                graph.spotifyRepository.search(q, types = listOf("track"))
            }.getOrNull()?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
            val scBatch = runCatching {
                graph.soundcloudRepository.search(q)
            }.getOrDefault(emptyList()).map { it.toPodiumTrack() }
            val ytBatch = (runCatching {
                graph.online.search(q, 0, 20).firstOrNull()
            }.getOrNull() as? Outcome.Success)?.value?.tracks.orEmpty()
            val batch = interleaveTracks(ytBatch, spBatch, scBatch)
            extraTracks = (extraTracks + batch).distinctBy { it.id }
            page++
            loadingMore = false
        }
    }

    val blended = remember(ytTracks, spTracks, scStream, scCharts, extraTracks) {
        val scAll = (scStream + scCharts).distinctBy { it.id }.map { it.toPodiumTrack() }
        (interleaveTracks(ytTracks, spTracks, scAll) + extraTracks).distinctBy { it.id }
    }
    val visible = remember(blended, filter) { blended.filter { myMixMatchesFilter(it, filter) } }

    MyMixTrackListScaffold(
        filters = listOf(MyMixFilter.ALL, MyMixFilter.YT, MyMixFilter.SP, MyMixFilter.SC),
        activeFilter = filter,
        onSelectFilter = { filter = it },
        tracks = visible,
        loading = loading,
        loadingMore = loadingMore,
        emptyText = "Loading Home Mix from YT Music, Spotify & SoundCloud…",
        statusBanner = statusBanner,
        allowDownload = true,
        listKey = "mymix-home",
        onPlay = { idx ->
            haptics.confirm()
            graph.catalog.remember(visible)
            controller.playContext(visible.map { it.id }, idx, "My Mix · Home Mix")
            openNowPlaying()
        },
        onDownload = { track ->
            haptics.confirm()
            graph.catalog.remember(listOf(track))
            graph.downloads.download(track)
            statusBanner = "Downloading: ${track.title}"
        },
        onLoadMore = { loadMoreMix() },
        onRefresh = {
            scope.launch {
                statusBanner = "Refreshing Home Mix…"
                loadInitialMix()
                statusBanner = null
            }
        },
    )
}

@Composable
private fun MyMixDownloadsScreen(
    graph: AppGraph,
    controller: PlaybackController,
    openNowPlaying: () -> Unit,
) {
    val haptics = rememberPodiumHaptics()
    val downloads by graph.downloads.completedTracks.collectAsStateWithLifecycle()
    val songsState by graph.library.songs.collectAsStateWithLifecycle()
    val localSongs = (songsState as? LibraryState.Ready)?.tracks.orEmpty()
    var filter by remember { mutableStateOf(MyMixFilter.ALL) }

    val combined = remember(downloads, localSongs) {
        (downloads + localSongs).distinctBy { it.id }
    }
    val visible = remember(combined, filter) { combined.filter { myMixMatchesFilter(it, filter) } }

    MyMixTrackListScaffold(
        filters = listOf(MyMixFilter.ALL, MyMixFilter.LOCAL, MyMixFilter.YT, MyMixFilter.SP, MyMixFilter.SC),
        activeFilter = filter,
        onSelectFilter = { filter = it },
        tracks = visible,
        loading = false,
        loadingMore = false,
        emptyText = "No offline downloads or local songs yet.",
        statusBanner = null,
        allowDownload = false,
        listKey = "mymix-downloads",
        onPlay = { idx ->
            haptics.confirm()
            graph.catalog.remember(visible)
            controller.playContext(visible.map { it.id }, idx, "My Mix · Offline")
            openNowPlaying()
        },
        onDownload = {},
        onLoadMore = null,
    )
}

private sealed interface MixListRow {
    data class Song(val track: Track, val songIndex: Int) : MixListRow
    data object LoadMore : MixListRow
}

@Composable
private fun MyMixTrackListScaffold(
    filters: List<MyMixFilter>,
    activeFilter: MyMixFilter,
    onSelectFilter: (MyMixFilter) -> Unit,
    tracks: List<Track>,
    loading: Boolean,
    loadingMore: Boolean,
    emptyText: String,
    statusBanner: String?,
    allowDownload: Boolean,
    listKey: String,
    onPlay: (Int) -> Unit,
    onDownload: (Track) -> Unit,
    onLoadMore: (() -> Unit)?,
    onRefresh: (() -> Unit)? = null,
) {
    val colors = PodiumTheme.colors
    val focus = rememberFocusListState(listKey)

    val rows: List<MixListRow> = remember(tracks, onLoadMore) {
        buildList {
            tracks.forEachIndexed { idx, t -> add(MixListRow.Song(t, idx)) }
            if (onLoadMore != null && tracks.isNotEmpty()) add(MixListRow.LoadMore)
        }
    }

    // Auto-trigger infinite scroll on both click-wheel focus AND touch scrolling
    LaunchedEffect(focus.focusedIndex, rows.size) {
        if (onLoadMore != null && rows.size >= 4 && focus.focusedIndex >= rows.size - 3 && !loadingMore) {
            onLoadMore()
        }
    }
    LaunchedEffect(focus.listState, rows.size, onLoadMore) {
        if (onLoadMore == null) return@LaunchedEffect
        snapshotFlow { focus.listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (rows.size >= 4 && lastVisible >= rows.size - 4 && !loadingMore) {
                    onLoadMore()
                }
            }
    }

    val activate: (Int) -> Unit = { idx ->
        when (val row = rows.getOrNull(idx)) {
            is MixListRow.Song -> onPlay(row.songIndex)
            MixListRow.LoadMore -> onLoadMore?.invoke()
            null -> Unit
        }
    }
    ListInputEffect(focus, onActivate = activate)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = LocalScreenInsets.current.top),
    ) {
        // Quick source filter chips + optional Refresh
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(filters) { f ->
                val selected = f == activeFilter
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) colors.labelPrimary else colors.labelPrimary.copy(alpha = 0.08f))
                        .border(1.dp, colors.labelPrimary.copy(alpha = if (selected) 0.8f else 0.18f), RoundedCornerShape(8.dp))
                        .clickable { onSelectFilter(f) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    BasicText(
                        text = f.label,
                        style = TextStyle(
                            color = if (selected) colors.canvas else colors.labelPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
            if (onRefresh != null) {
                item {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, colors.labelPrimary.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onRefresh)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        BasicText(
                            text = "↻ Mix",
                            style = TextStyle(color = colors.labelPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }

        if (statusBanner != null) {
            BasicText(
                text = statusBanner,
                style = TextStyle(color = colors.labelPrimary.copy(alpha = 0.72f), fontSize = 11.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            )
        }

        if (loading && tracks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText("Loading My Mix…", style = TextStyle(color = colors.labelPrimary.copy(alpha = 0.7f), fontSize = 13.sp))
            }
        } else if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                BasicText(emptyText, style = TextStyle(color = colors.labelPrimary.copy(alpha = 0.7f), fontSize = 13.sp))
            }
        } else {
            FocusList(
                items = rows,
                state = focus,
                key = { row ->
                    when (row) {
                        is MixListRow.Song -> "${row.track.id.value}_${row.songIndex}"
                        MixListRow.LoadMore -> "load-more"
                    }
                },
                contentPadding = LocalScreenInsets.current.listPadding().let {
                    androidx.compose.foundation.layout.PaddingValues(
                        start = 0.dp,
                        top = 2.dp,
                        end = 0.dp,
                        bottom = it.calculateBottomPadding(),
                    )
                },
                onActivate = activate,
                preview = { MenuPreview.Instrument },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { row, _, focused ->
                when (row) {
                    is MixListRow.Song -> {
                        val tag = myMixSourceTag(row.track)
                        val canDl = allowDownload && (tag == "SP" || tag == "SC")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f)) {
                                TrackRow(
                                    title = row.track.title,
                                    subtitle = "[$tag] ${row.track.artistDisplay}",
                                    focused = focused,
                                    artworkUri = row.track.artwork?.uri,
                                )
                            }
                            if (canDl) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .border(1.dp, colors.labelPrimary.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                                        .clickable { onDownload(row.track) }
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                ) {
                                    BasicText(
                                        text = "↓",
                                        style = TextStyle(color = colors.labelPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }
                    }
                    MixListRow.LoadMore -> {
                        MenuRow(
                            label = if (loadingMore) "Loading more songs…" else "Load more songs",
                            focused = focused,
                            showChevron = false,
                        )
                    }
                }
            }
        }
    }
}
