package app.podium.terminal

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.AppGraph
import app.podium.core.common.Outcome
import app.podium.core.lyrics.Lyrics
import app.podium.core.lyrics.LyricsRequest
import app.podium.core.lyrics.LyricsResult
import app.podium.core.model.Track
import app.podium.feature.library.LibraryState
import app.podium.player.api.PlayIntent
import app.podium.player.api.PlaybackController
import app.podium.player.api.PlaybackStatus
import app.podium.spotify.toPodiumTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class TerminalTheme(
    val id: String,
    val label: String,
    val bg: Color,
    val surface: Color,
    val fg: Color,
    val dim: Color,
    val accent: Color,
    val accent2: Color,
    val border: Color,
    val danger: Color,
) {
    MATRIX(
        id = "MATRIX",
        label = "MATRIX",
        bg = Color(0xFF060A06),
        surface = Color(0xFF0B120B),
        fg = Color(0xFF33FF77),
        dim = Color(0xFF1F8F46),
        accent = Color(0xFF88FFAA),
        accent2 = Color(0xFF00CC55),
        border = Color(0xFF1A5E30),
        danger = Color(0xFFFF5555),
    ),
    AMBER(
        id = "AMBER",
        label = "AMBER",
        bg = Color(0xFF0E0903),
        surface = Color(0xFF171006),
        fg = Color(0xFFFFB000),
        dim = Color(0xFF996800),
        accent = Color(0xFFFFD466),
        accent2 = Color(0xFFFF8800),
        border = Color(0xFF6B4800),
        danger = Color(0xFFFF5533),
    ),
    TOKYO(
        id = "TOKYO",
        label = "TOKYO",
        bg = Color(0xFF1A1B26),
        surface = Color(0xFF24283B),
        fg = Color(0xFFC0CAF5),
        dim = Color(0xFF565F89),
        accent = Color(0xFFBB9AF7),
        accent2 = Color(0xFF7DCFFF),
        border = Color(0xFF414868),
        danger = Color(0xFFF7768E),
    ),
    GRUVBOX(
        id = "GRUVBOX",
        label = "GRUVBOX",
        bg = Color(0xFF1D2021),
        surface = Color(0xFF282828),
        fg = Color(0xFFEBDBB2),
        dim = Color(0xFF928374),
        accent = Color(0xFFFABD2F),
        accent2 = Color(0xFFB8BB26),
        border = Color(0xFF504945),
        danger = Color(0xFFFB4934),
    ),
    HACKER(
        id = "HACKER",
        label = "HACKER",
        bg = Color(0xFF050507),
        surface = Color(0xFF0E0A0C),
        fg = Color(0xFFFF2E4C),
        dim = Color(0xFF8C2434),
        accent = Color(0xFFFF6B81),
        accent2 = Color(0xFF00FF9C),
        border = Color(0xFF5E1724),
        danger = Color(0xFFFF2E4C),
    ),
    CYBER(
        id = "CYBER",
        label = "CYBER",
        bg = Color(0xFF090614),
        surface = Color(0xFF120D24),
        fg = Color(0xFF00F0FF),
        dim = Color(0xFF5C6C96),
        accent = Color(0xFFFF2A85),
        accent2 = Color(0xFFFFE600),
        border = Color(0xFF2E2356),
        danger = Color(0xFFFF2A85),
    ),
    CATPPUCCIN(
        id = "CATPPUCCIN",
        label = "CATPPUCCIN",
        bg = Color(0xFF1E1E2E),
        surface = Color(0xFF26263A),
        fg = Color(0xFFCDD6F4),
        dim = Color(0xFF7F849C),
        accent = Color(0xFFCBA6F7),
        accent2 = Color(0xFF89DCEB),
        border = Color(0xFF45475A),
        danger = Color(0xFFF38BA8),
    ),
    DRACULA(
        id = "DRACULA",
        label = "DRACULA",
        bg = Color(0xFF282A36),
        surface = Color(0xFF303341),
        fg = Color(0xFFF8F8F2),
        dim = Color(0xFF6272A4),
        accent = Color(0xFFBD93F9),
        accent2 = Color(0xFF50FA7B),
        border = Color(0xFF44475A),
        danger = Color(0xFFFF5555),
    ),
    NORD(
        id = "NORD",
        label = "NORD",
        bg = Color(0xFF2E3440),
        surface = Color(0xFF3B4252),
        fg = Color(0xFFECEFF4),
        dim = Color(0xFF81A1C1),
        accent = Color(0xFF88C0D0),
        accent2 = Color(0xFFA3BE8C),
        border = Color(0xFF4C566A),
        danger = Color(0xFFBF616A),
    );

    fun next(): TerminalTheme = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromId(id: String): TerminalTheme =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MATRIX
    }
}

private enum class TerminalTab(val code: String, val title: String) {
    QUEUE("1", "Q"),
    MY_MIX("2", "MIX"),
    LOCAL("3", "LOC"),
    YT("4", "YT"),
    SPOTIFY("5", "SP"),
    SOUNDCLOUD("6", "SC"),
    RADIO("7", "FM"),
}

private enum class TerminalFocusZone { TOP_BAR, SEEK, TABS, LIST, TRANSPORT }

private val CavaBlocks = charArrayOf('▁', '▂', '▃', '▄', '▅', '▆', '▇', '█')

/**
 * Full-screen Linux Terminal TUI music player mode (`ncmpcpp` + `cava` + `tmux` style).
 * Wired directly to CHORT's [AppGraph] and [PlaybackController]. Exits only via `[X]` or `exit`.
 */
@Composable
fun TerminalFullScreenOverlay(
    graph: AppGraph,
    controller: PlaybackController,
) {
    val enabled by graph.deviceSettings.terminalMode.collectAsStateWithLifecycle()
    if (!enabled) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val themeId by graph.deviceSettings.terminalTheme.collectAsStateWithLifecycle()
    val theme = remember(themeId) { TerminalTheme.fromId(themeId) }
    val immersive by graph.deviceSettings.immersive.collectAsStateWithLifecycle()

    val snapshot by controller.snapshot.collectAsStateWithLifecycle()
    val queue by controller.queue.collectAsStateWithLifecycle()
    val volState by graph.volume.state.collectAsStateWithLifecycle()
    val songsState by graph.library.songs.collectAsStateWithLifecycle()
    val localSongs = (songsState as? LibraryState.Ready)?.tracks.orEmpty()
    val favoriteRadios by graph.radioRepository.favorites.collectAsStateWithLifecycle()
    val spLikes by graph.spotifyRepository.likedTracks.collectAsStateWithLifecycle()
    val scLikes by graph.soundcloudRepository.likedTracks.collectAsStateWithLifecycle()
    val scCharts by graph.soundcloudRepository.chartsTracks.collectAsStateWithLifecycle()

    val phonesConnected = rememberTerminalHeadphonesConnected(context)

    var activeTab by remember { mutableStateOf(TerminalTab.QUEUE) }
    var filterQuery by remember { mutableStateOf("") }
    var cmdInput by remember { mutableStateOf("") }
    var showKeyboard by remember { mutableStateOf(false) }
    var cursorVisible by remember { mutableStateOf(true) }
    var statusLine by remember { mutableStateOf("ready — use D-pad or press CMD") }

    var focusZone by remember { mutableStateOf(TerminalFocusZone.TABS) }
    var focusedTopIndex by remember { mutableIntStateOf(0) }
    var focusedTabIndex by remember { mutableIntStateOf(0) }
    var focusedListIndex by remember { mutableIntStateOf(0) }
    var focusedTransportIndex by remember { mutableIntStateOf(1) }
    val listState = rememberLazyListState()

    var showLyrics by remember { mutableStateOf(false) }
    var lyricsResult by remember { mutableStateOf<LyricsResult?>(null) }
    var loadingLyrics by remember { mutableStateOf(false) }
    val lyricsListState = rememberLazyListState()

    var ytTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var spSearchTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var myMixTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loadingTab by remember { mutableStateOf(false) }

    val isPlaying = snapshot.status is PlaybackStatus.Playing ||
        (snapshot.intent == PlayIntent.PLAY && (snapshot.status is PlaybackStatus.Buffering || snapshot.status is PlaybackStatus.Loading))

    var positionMs by remember { mutableLongStateOf(0L) }
    val durationMs = (snapshot.item?.durationMs ?: 0L).coerceAtLeast(0L)

    LaunchedEffect(snapshot.item?.uid, isPlaying) {
        while (true) {
            positionMs = controller.positionMs().coerceAtLeast(0L)
            delay(if (isPlaying) 120L else 400L)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(520L)
            cursorVisible = !cursorVisible
        }
    }

    // Spinning pixel-dot CD angle + animated cava Unicode bars
    var discAngle by remember { mutableFloatStateOf(0f) }
    val barCount = 14
    val bars = remember { mutableStateListOf<Float>().apply { repeat(barCount) { add(0.05f) } } }
    LaunchedEffect(isPlaying) {
        var tick = 0
        while (true) {
            tick++
            if (isPlaying) {
                discAngle = (discAngle + 0.14f) % (2f * PI.toFloat())
            }
            for (i in 0 until barCount) {
                val target = if (isPlaying) {
                    val wave1 = sin(tick * 0.27 + i * 0.55)
                    val wave2 = sin(tick * 0.14 - i * 0.32)
                    val wave3 = sin(tick * 0.43 + i * 1.15)
                    (0.14f + 0.84f * abs((wave1 * 0.5 + wave2 * 0.3 + wave3 * 0.2).toFloat())).coerceIn(0.05f, 1f)
                } else {
                    0.04f
                }
                bars[i] = bars[i] + (target - bars[i]) * if (isPlaying) 0.45f else 0.22f
            }
            delay(if (isPlaying) 55L else 130L)
        }
    }

    // Lazy-load online tabs
    LaunchedEffect(activeTab) {
        when (activeTab) {
            TerminalTab.MY_MIX -> if (myMixTracks.isEmpty()) {
                loadingTab = true
                myMixTracks = runCatching { app.podium.mymix.loadMyMixCombined(graph) }.getOrDefault(emptyList())
                loadingTab = false
            }
            TerminalTab.YT -> if (ytTracks.isEmpty()) {
                loadingTab = true
                val likes = runCatching { graph.online.likedTracks.firstOrNull().orEmpty() }.getOrDefault(emptyList())
                val recent = runCatching { graph.online.recentlyPlayed.firstOrNull().orEmpty() }.getOrDefault(emptyList())
                val combined = (likes + recent).distinctBy { it.id }
                ytTracks = if (combined.isNotEmpty()) {
                    combined
                } else {
                    val shelves = (runCatching { graph.online.shelves() }.getOrNull() as? Outcome.Success)?.value.orEmpty()
                    shelves.flatMap { it.tracks }.distinctBy { it.id }
                }
                loadingTab = false
            }
            TerminalTab.SPOTIFY -> if (spLikes.isEmpty() && spSearchTracks.isEmpty()) {
                loadingTab = true
                if (graph.spotifyRepository.isSignedIn.value) {
                    runCatching { graph.spotifyRepository.loadLikedSongs() }
                }
                if (graph.spotifyRepository.likedTracks.value.isEmpty()) {
                    val res = runCatching { graph.spotifyRepository.search("top hits", types = listOf("track")) }.getOrNull()
                    spSearchTracks = res?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
                }
                loadingTab = false
            }
            TerminalTab.SOUNDCLOUD -> if (scLikes.isEmpty() && scCharts.isEmpty()) {
                loadingTab = true
                runCatching { graph.soundcloudRepository.loadLikes() }
                runCatching { graph.soundcloudRepository.loadCharts() }
                loadingTab = false
            }
            else -> Unit
        }
    }

    // Fetch lyrics when Lyrics view is open or track changes
    LaunchedEffect(showLyrics, snapshot.item?.trackId?.value) {
        if (!showLyrics) return@LaunchedEffect
        val item = snapshot.item
        if (item == null) {
            lyricsResult = null
            loadingLyrics = false
            return@LaunchedEffect
        }
        loadingLyrics = true
        lyricsResult = null
        val req = LyricsRequest(
            key = item.trackId.value,
            title = item.title,
            artist = item.artistDisplay,
            album = null,
            durationMs = item.durationMs,
        )
        lyricsResult = runCatching { graph.lyricsGateway.lyrics(req) }.getOrDefault(LyricsResult.Failed)
        loadingLyrics = false
    }

    // Back never exits Terminal mode — only clears filter or consumes press
    BackHandler {
        if (filterQuery.isNotBlank()) {
            filterQuery = ""
            statusLine = "filter cleared"
        }
    }

    fun setSystemVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (clamped * max).roundToInt().coerceIn(0, max)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
    }

    fun runCommand(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val parts = trimmed.split(Regex("\\s+"), limit = 2)
        val cmd = parts[0].lowercase(Locale.ROOT)
        val arg = parts.getOrNull(1)?.trim().orEmpty()
        when (cmd) {
            "play", "p" -> {
                controller.play()
                statusLine = "> play"
            }
            "pause" -> {
                controller.pause()
                statusLine = "> pause"
            }
            "toggle", "pp" -> {
                controller.togglePlayPause()
                statusLine = "> toggle play/pause"
            }
            "stop" -> {
                controller.pause()
                controller.seekTo(0L)
                statusLine = "> stopped"
            }
            "next", "n" -> {
                controller.next()
                statusLine = "> next track"
            }
            "prev", "b" -> {
                controller.previous()
                statusLine = "> previous track"
            }
            "vol", "v" -> {
                val pct = arg.removeSuffix("%").toIntOrNull()
                if (pct != null) {
                    setSystemVolume(pct.coerceIn(0, 100) / 100f)
                    statusLine = "> volume set to ${pct.coerceIn(0, 100)}%"
                } else {
                    statusLine = "usage: vol <0-100>"
                }
            }
            "theme", "t" -> {
                val nextTheme = if (arg.isBlank()) theme.next() else TerminalTheme.fromId(arg)
                graph.deviceSettings.setTerminalTheme(nextTheme.id)
                statusLine = "> theme: ${nextTheme.label}"
            }
            "tab" -> {
                val target = when (arg.lowercase(Locale.ROOT)) {
                    "1", "queue", "q" -> TerminalTab.QUEUE
                    "2", "mix", "mymix" -> TerminalTab.MY_MIX
                    "3", "local", "l" -> TerminalTab.LOCAL
                    "4", "yt", "youtube" -> TerminalTab.YT
                    "5", "sp", "spotify" -> TerminalTab.SPOTIFY
                    "6", "sc", "soundcloud" -> TerminalTab.SOUNDCLOUD
                    "7", "fm", "radio" -> TerminalTab.RADIO
                    else -> null
                }
                if (target != null) {
                    activeTab = target
                    statusLine = "> tab: ${target.title}"
                } else {
                    statusLine = "tabs: queue | mix | local | yt | sp | sc | fm"
                }
            }
            "search", "s", "/" -> {
                filterQuery = arg
                if (activeTab == TerminalTab.SPOTIFY && arg.length >= 2) {
                    scope.launch {
                        loadingTab = true
                        val res = runCatching { graph.spotifyRepository.search(arg, types = listOf("track")) }.getOrNull()
                        spSearchTracks = res?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
                        loadingTab = false
                        statusLine = "> spotify search: '$arg' (${spSearchTracks.size})"
                    }
                } else {
                    statusLine = if (arg.isBlank()) "> filter cleared" else "> filter: '$arg'"
                }
            }
            "lyrics", "lyr" -> {
                showLyrics = !showLyrics
                statusLine = if (showLyrics) "> lyrics: ON" else "> lyrics: OFF"
            }
            "clear", "cls" -> {
                filterQuery = ""
                statusLine = "ready"
            }
            "help", "?" -> {
                statusLine = "cmds: play|pause|stop|next|prev|vol <0-100>|theme|tab|search <q>|clear|exit"
            }
            "exit", "quit", "q" -> {
                graph.deviceSettings.setTerminalMode(false)
            }
            else -> {
                statusLine = "chort: command not found: $cmd (try 'help')"
            }
        }
    }

    val mono = TextStyle(fontFamily = FontFamily.Monospace, color = theme.fg, fontSize = 12.sp)
    val sysInsets = if (immersive) WindowInsets.displayCutout else WindowInsets.systemBars.union(WindowInsets.displayCutout)

    val filteredQueueEntries = remember(queue.entries, filterQuery) {
        queue.entries.filter {
            filterQuery.isBlank() || it.title.contains(filterQuery, ignoreCase = true) ||
                it.artistDisplay.contains(filterQuery, ignoreCase = true)
        }
    }
    val combinedSpotifyTracks = remember(spLikes, spSearchTracks) {
        (spSearchTracks + spLikes.map { it.toPodiumTrack() }).distinctBy { it.id }
    }
    val combinedSoundCloudTracks = remember(scLikes, scCharts) {
        (scLikes + scCharts).distinctBy { it.id }.map { it.toPodiumTrack() }
    }
    val uniqueRadioStations = remember(favoriteRadios) { favoriteRadios.distinctBy { it.id } }
    val filteredRadioStations = remember(uniqueRadioStations, filterQuery) {
        uniqueRadioStations.filter { filterQuery.isBlank() || it.name.contains(filterQuery, ignoreCase = true) }
    }
    fun filterTracks(tracks: List<Track>): List<Track> =
        if (filterQuery.isBlank()) tracks
        else tracks.filter {
            it.title.contains(filterQuery, ignoreCase = true) ||
                it.artistDisplay.contains(filterQuery, ignoreCase = true)
        }

    val filteredMyMix = remember(myMixTracks, filterQuery) { filterTracks(myMixTracks) }
    val filteredLocal = remember(localSongs, filterQuery) { filterTracks(localSongs) }
    val filteredYt = remember(ytTracks, filterQuery) { filterTracks(ytTracks) }
    val filteredSpotify = remember(combinedSpotifyTracks, filterQuery) { filterTracks(combinedSpotifyTracks) }
    val filteredSoundCloud = remember(combinedSoundCloudTracks, filterQuery) { filterTracks(combinedSoundCloudTracks) }

    val currentListSize = when (activeTab) {
        TerminalTab.QUEUE -> filteredQueueEntries.size
        TerminalTab.MY_MIX -> filteredMyMix.size
        TerminalTab.LOCAL -> filteredLocal.size
        TerminalTab.YT -> filteredYt.size
        TerminalTab.SPOTIFY -> filteredSpotify.size
        TerminalTab.SOUNDCLOUD -> filteredSoundCloud.size
        TerminalTab.RADIO -> filteredRadioStations.size
    }

    LaunchedEffect(focusedListIndex, activeTab, focusZone, currentListSize) {
        if (currentListSize > 0) {
            val clamped = focusedListIndex.coerceIn(0, currentListSize - 1)
            if (clamped != focusedListIndex) focusedListIndex = clamped
            if (focusZone == TerminalFocusZone.LIST) {
                runCatching { listState.animateScrollToItem(clamped) }
            }
        } else {
            focusedListIndex = 0
        }
    }

    fun playListIndex(idx: Int) {
        when (activeTab) {
            TerminalTab.QUEUE -> {
                val entry = filteredQueueEntries.getOrNull(idx) ?: return
                controller.skipTo(entry.uid)
            }
            TerminalTab.MY_MIX -> {
                if (idx in filteredMyMix.indices) {
                    graph.catalog.remember(filteredMyMix)
                    controller.playContext(filteredMyMix.map { it.id }, idx, "My Mix")
                }
            }
            TerminalTab.LOCAL -> {
                if (idx in filteredLocal.indices) {
                    graph.catalog.remember(filteredLocal)
                    controller.playContext(filteredLocal.map { it.id }, idx, "Local Library")
                }
            }
            TerminalTab.YT -> {
                if (idx in filteredYt.indices) {
                    graph.catalog.remember(filteredYt)
                    controller.playContext(filteredYt.map { it.id }, idx, "YouTube Music")
                }
            }
            TerminalTab.SPOTIFY -> {
                if (idx in filteredSpotify.indices) {
                    graph.catalog.remember(filteredSpotify)
                    controller.playContext(filteredSpotify.map { it.id }, idx, "Spotify")
                }
            }
            TerminalTab.SOUNDCLOUD -> {
                if (idx in filteredSoundCloud.indices) {
                    graph.catalog.remember(filteredSoundCloud)
                    controller.playContext(filteredSoundCloud.map { it.id }, idx, "SoundCloud")
                }
            }
            TerminalTab.RADIO -> {
                val st = filteredRadioStations.getOrNull(idx) ?: return
                val startIdx = uniqueRadioStations.indexOfFirst { it.id == st.id }.coerceAtLeast(0)
                graph.radioRepository.rememberStations(uniqueRadioStations)
                val tracks = uniqueRadioStations.map { it.toPodiumTrack() }
                graph.catalog.remember(tracks)
                controller.playContext(tracks.map { it.id }, startIdx, "FM Favorites")
                statusLine = "> tuned: ${st.name}"
            }
        }
    }

    fun onPadUp() {
        when (focusZone) {
            TerminalFocusZone.TOP_BAR -> Unit
            TerminalFocusZone.SEEK -> focusZone = TerminalFocusZone.TOP_BAR
            TerminalFocusZone.TABS -> focusZone = TerminalFocusZone.SEEK
            TerminalFocusZone.LIST -> {
                if (focusedListIndex > 0) {
                    focusedListIndex--
                } else {
                    focusZone = TerminalFocusZone.TABS
                    focusedTabIndex = activeTab.ordinal
                }
            }
            TerminalFocusZone.TRANSPORT -> {
                if (currentListSize > 0) {
                    focusZone = TerminalFocusZone.LIST
                    focusedListIndex = (currentListSize - 1).coerceAtLeast(0)
                } else {
                    focusZone = TerminalFocusZone.TABS
                    focusedTabIndex = activeTab.ordinal
                }
            }
        }
    }

    fun onPadDown() {
        when (focusZone) {
            TerminalFocusZone.TOP_BAR -> focusZone = TerminalFocusZone.SEEK
            TerminalFocusZone.SEEK -> {
                focusZone = TerminalFocusZone.TABS
                focusedTabIndex = activeTab.ordinal
            }
            TerminalFocusZone.TABS -> {
                if (currentListSize > 0) {
                    focusZone = TerminalFocusZone.LIST
                    focusedListIndex = 0
                } else {
                    focusZone = TerminalFocusZone.TRANSPORT
                }
            }
            TerminalFocusZone.LIST -> {
                if (focusedListIndex < currentListSize - 1) {
                    focusedListIndex++
                } else {
                    focusZone = TerminalFocusZone.TRANSPORT
                }
            }
            TerminalFocusZone.TRANSPORT -> Unit
        }
    }

    fun onPadLeft() {
        when (focusZone) {
            TerminalFocusZone.TOP_BAR -> focusedTopIndex = (focusedTopIndex - 1).coerceAtLeast(0)
            TerminalFocusZone.SEEK -> {
                if (durationMs > 0L) {
                    val target = (positionMs - 10_000L).coerceAtLeast(0L)
                    controller.seekTo(target)
                    statusLine = "> seek ${formatTerminalTime(target)}"
                }
            }
            TerminalFocusZone.TABS -> focusedTabIndex = (focusedTabIndex - 1).coerceAtLeast(0)
            TerminalFocusZone.LIST -> focusedListIndex = (focusedListIndex - 5).coerceAtLeast(0)
            TerminalFocusZone.TRANSPORT -> focusedTransportIndex = (focusedTransportIndex - 1).coerceAtLeast(0)
        }
    }

    fun onPadRight() {
        when (focusZone) {
            TerminalFocusZone.TOP_BAR -> focusedTopIndex = (focusedTopIndex + 1).coerceAtMost(1)
            TerminalFocusZone.SEEK -> {
                if (durationMs > 0L) {
                    val target = (positionMs + 10_000L).coerceAtMost(durationMs)
                    controller.seekTo(target)
                    statusLine = "> seek ${formatTerminalTime(target)}"
                }
            }
            TerminalFocusZone.TABS -> focusedTabIndex = (focusedTabIndex + 1).coerceAtMost(TerminalTab.entries.lastIndex)
            TerminalFocusZone.LIST -> focusedListIndex = (focusedListIndex + 5).coerceAtMost((currentListSize - 1).coerceAtLeast(0))
            TerminalFocusZone.TRANSPORT -> focusedTransportIndex = (focusedTransportIndex + 1).coerceAtMost(5)
        }
    }

    fun onPadOk() {
        when (focusZone) {
            TerminalFocusZone.TOP_BAR -> {
                if (focusedTopIndex == 0) {
                    val next = theme.next()
                    graph.deviceSettings.setTerminalTheme(next.id)
                    statusLine = "> theme: ${next.label}"
                } else {
                    graph.deviceSettings.setTerminalMode(false)
                }
            }
            TerminalFocusZone.SEEK -> controller.togglePlayPause()
            TerminalFocusZone.TABS -> {
                val target = TerminalTab.entries[focusedTabIndex.coerceIn(0, TerminalTab.entries.lastIndex)]
                activeTab = target
                focusedListIndex = 0
                focusZone = TerminalFocusZone.LIST
                statusLine = "> tab: ${target.title}"
            }
            TerminalFocusZone.LIST -> {
                if (currentListSize > 0) {
                    playListIndex(focusedListIndex.coerceIn(0, currentListSize - 1))
                }
            }
            TerminalFocusZone.TRANSPORT -> {
                when (focusedTransportIndex) {
                    0 -> { controller.previous(); statusLine = "> prev" }
                    1 -> controller.togglePlayPause()
                    2 -> { controller.pause(); controller.seekTo(0L); statusLine = "> stop" }
                    3 -> { controller.next(); statusLine = "> next" }
                    4 -> setSystemVolume(volState.fraction - 0.1f)
                    5 -> setSystemVolume(volState.fraction + 0.1f)
                }
            }
        }
    }

    fun onPadBack() {
        when {
            showKeyboard -> showKeyboard = false
            showLyrics -> {
                showLyrics = false
                statusLine = "> lyrics: OFF"
            }
            filterQuery.isNotBlank() -> {
                filterQuery = ""
                statusLine = "filter cleared"
            }
            focusZone == TerminalFocusZone.LIST -> {
                focusZone = TerminalFocusZone.TABS
                focusedTabIndex = activeTab.ordinal
            }
            focusZone == TerminalFocusZone.TRANSPORT -> {
                focusZone = if (currentListSize > 0) TerminalFocusZone.LIST else TerminalFocusZone.TABS
            }
            activeTab != TerminalTab.QUEUE -> {
                activeTab = TerminalTab.QUEUE
                focusedTabIndex = 0
                focusedListIndex = 0
                statusLine = "> tab: Q"
            }
        }
    }

    fun onPadTab() {
        focusZone = when (focusZone) {
            TerminalFocusZone.TOP_BAR -> TerminalFocusZone.SEEK
            TerminalFocusZone.SEEK -> {
                focusedTabIndex = activeTab.ordinal
                TerminalFocusZone.TABS
            }
            TerminalFocusZone.TABS -> if (currentListSize > 0) TerminalFocusZone.LIST else TerminalFocusZone.TRANSPORT
            TerminalFocusZone.LIST -> TerminalFocusZone.TRANSPORT
            TerminalFocusZone.TRANSPORT -> TerminalFocusZone.TOP_BAR
        }
        statusLine = "> focus: ${focusZone.name.lowercase(Locale.ROOT)}"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.bg)
            .windowInsetsPadding(sysInsets),
    ) {
        // Subtle CRT scanlines for Matrix, Amber, Hacker & Cyber themes
        if (theme == TerminalTheme.MATRIX || theme == TerminalTheme.AMBER ||
            theme == TerminalTheme.HACKER || theme == TerminalTheme.CYBER
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val step = 6f
                var y = 0f
                while (y < size.height) {
                    drawLine(Color.Black.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), 1.5f)
                    y += step
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // 1. Top tmux status bar (VOL & HP compact on the right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.surface)
                    .border(1.dp, theme.border)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    text = "CHORT-TUI",
                    style = mono.copy(fontWeight = FontWeight.Bold, color = theme.accent, fontSize = 12.sp),
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = if (phonesConnected) "HP:●" else "HP:○",
                    style = mono.copy(
                        color = if (phonesConnected) theme.accent2 else theme.dim,
                        fontWeight = if (phonesConnected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 9.sp,
                    ),
                )
                val themeFocused = focusZone == TerminalFocusZone.TOP_BAR && focusedTopIndex == 0
                BasicText(
                    text = "[${theme.label}]",
                    style = mono.copy(color = theme.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .then(
                            if (themeFocused) {
                                Modifier
                                    .background(theme.accent.copy(alpha = 0.2f))
                                    .border(1.5.dp, theme.accent)
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                            } else Modifier,
                        )
                        .clickable {
                            focusZone = TerminalFocusZone.TOP_BAR
                            focusedTopIndex = 0
                            val next = theme.next()
                            graph.deviceSettings.setTerminalTheme(next.id)
                            statusLine = "> theme: ${next.label}"
                        },
                )
                val exitFocused = focusZone == TerminalFocusZone.TOP_BAR && focusedTopIndex == 1
                BasicText(
                    text = "[X]",
                    style = mono.copy(color = theme.fg, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .then(
                            if (exitFocused) {
                                Modifier
                                    .background(theme.accent.copy(alpha = 0.2f))
                                    .border(1.5.dp, theme.accent)
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                            } else Modifier,
                        )
                        .clickable {
                            graph.deviceSettings.setTerminalMode(false)
                        },
                )
            }

            // 2. NOW PLAYING + Spinning Pixel-Dot Disc + Unicode CAVA + Unicode Progress Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(theme.surface)
                    .border(1.dp, theme.border)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Spinning pixel-dot CD/Disc matching reference photo
                    TerminalSpinningDisc(
                        angleRad = discAngle,
                        theme = theme,
                        modifier = Modifier.size(66.dp),
                    )
                    // Vertical dotted divider
                    Canvas(Modifier.width(4.dp).height(62.dp)) {
                        var dy = 2f
                        while (dy < size.height) {
                            drawCircle(theme.border, 1.3f, Offset(size.width / 2f, dy))
                            dy += 7f
                        }
                    }
                    // Track metadata + Unicode block CAVA visualizer
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        val srcLabel = when (snapshot.item?.trackId?.sourceId?.value) {
                            "ytmusic" -> "YT-MUSIC"
                            "spotify" -> "SPOTIFY"
                            "soundcloud" -> "SOUNDCLOUD"
                            "radio" -> "FM-RADIO"
                            "local" -> "LOCAL"
                            else -> "IDLE"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                text = if (isPlaying) "▶ PLAYING" else "■ STOPPED",
                                style = mono.copy(
                                    color = if (isPlaying) theme.accent2 else theme.dim,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                ),
                            )
                            Spacer(Modifier.weight(1f))
                            BasicText(
                                text = "[$srcLabel]",
                                style = mono.copy(color = theme.accent, fontSize = 10.sp),
                            )
                        }
                        BasicText(
                            text = snapshot.item?.title?.ifBlank { "No track loaded" } ?: "No track loaded",
                            style = mono.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = theme.fg),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        BasicText(
                            text = snapshot.item?.artistDisplay?.ifBlank { "—" } ?: "—",
                            style = mono.copy(fontSize = 10.sp, color = theme.dim),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // Authentic Unicode CAVA block visualizer + Volume bar beside it (directly above timer)
                        val cavaText = buildString(barCount) {
                            for (i in 0 until barCount) {
                                val idx = (bars[i] * (CavaBlocks.size - 1)).roundToInt().coerceIn(0, CavaBlocks.lastIndex)
                                append(CavaBlocks[idx])
                            }
                        }
                        val volSteps = (volState.fraction * CavaBlocks.size).roundToInt().coerceIn(0, CavaBlocks.size)
                        val volBars = buildAnnotatedString {
                            withStyle(SpanStyle(color = theme.accent)) {
                                append(String(CavaBlocks, 0, volSteps))
                            }
                            if (volSteps < CavaBlocks.size) {
                                withStyle(SpanStyle(color = theme.dim.copy(alpha = 0.35f))) {
                                    append(String(CavaBlocks, volSteps, CavaBlocks.size - volSteps))
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            BasicText(
                                text = cavaText,
                                style = mono.copy(
                                    fontSize = 13.sp,
                                    color = if (isPlaying) theme.accent else theme.dim,
                                    letterSpacing = 0.5.sp,
                                ),
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                            BasicText(
                                text = volBars,
                                style = mono.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                maxLines = 1,
                            )
                        }
                    }
                }

                // Unicode block progress bar: [████████░░░░] 01:24 / 03:40 (tappable/draggable to seek)
                val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                val slots = 34
                val filled = (progress * slots).roundToInt().coerceIn(0, slots)
                val barStr = "[" + "█".repeat(filled) + "░".repeat(slots - filled) + "]"
                val timeStr = "${formatTerminalTime(positionMs)} / ${if (durationMs > 0L) formatTerminalTime(durationMs) else "LIVE"}"
                val seekFocused = focusZone == TerminalFocusZone.SEEK
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (seekFocused) {
                                Modifier
                                    .background(theme.accent.copy(alpha = 0.16f))
                                    .border(1.5.dp, theme.accent)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            } else Modifier,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BasicText(
                        text = barStr,
                        style = mono.copy(fontSize = 11.sp, color = theme.accent, letterSpacing = 0.sp),
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(durationMs) {
                                detectTapGestures { offset ->
                                    if (durationMs > 0L) {
                                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        controller.seekTo((frac * durationMs).toLong())
                                    }
                                }
                            }
                            .pointerInput(durationMs) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    if (durationMs > 0L) {
                                        val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        controller.seekTo((frac * durationMs).toLong())
                                    }
                                }
                            },
                    )
                    BasicText(
                        text = timeStr,
                        style = mono.copy(fontSize = 10.sp, color = theme.dim),
                        maxLines = 1,
                    )
                }
            }

            // 3. Tabs row (equal-width edge-to-edge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                TerminalTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val focused = focusZone == TerminalFocusZone.TABS && focusedTabIndex == tab.ordinal
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                when {
                                    selected -> theme.fg
                                    focused -> theme.accent.copy(alpha = 0.24f)
                                    else -> theme.surface
                                },
                            )
                            .border(
                                width = if (focused) 2.dp else 1.dp,
                                color = when {
                                    focused -> theme.accent
                                    selected -> theme.fg
                                    else -> theme.border
                                },
                            )
                            .clickable {
                                activeTab = tab
                                focusedTabIndex = tab.ordinal
                                focusedListIndex = 0
                                focusZone = TerminalFocusZone.TABS
                            }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = "${tab.code}:${tab.title}",
                            style = mono.copy(
                                color = when {
                                    selected -> theme.bg
                                    focused -> theme.accent
                                    else -> theme.fg
                                },
                                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 10.sp,
                            ),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // 4. Main scrollable pane (Queue / My Mix / Local / YT / Spotify / SoundCloud / FM Favorites)
            val listFocusedIdx = if (focusZone == TerminalFocusZone.LIST) focusedListIndex else -1
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(theme.surface)
                    .border(
                        width = if (focusZone == TerminalFocusZone.LIST) 1.5.dp else 1.dp,
                        color = if (focusZone == TerminalFocusZone.LIST) theme.accent else theme.border,
                    )
                    .padding(6.dp),
            ) {
                if (showLyrics) {
                    TerminalLyricsPane(
                        trackTitle = snapshot.item?.title ?: "none",
                        loading = loadingLyrics,
                        result = lyricsResult,
                        positionMs = positionMs,
                        isPlaying = isPlaying,
                        cursorVisible = cursorVisible,
                        listState = lyricsListState,
                        theme = theme,
                        mono = mono,
                        onSeek = { ms -> controller.seekTo(ms) },
                    )
                } else when (activeTab) {
                    TerminalTab.QUEUE -> {
                        if (filteredQueueEntries.isEmpty()) {
                            BasicText("queue is empty — open LOCAL, YT, SP, SC or FM tab", style = mono.copy(color = theme.dim))
                        } else {
                            LazyColumn(Modifier.fillMaxSize(), state = listState) {
                                itemsIndexed(filteredQueueEntries) { idx, entry ->
                                    val isCurrent = entry.uid == snapshot.item?.uid
                                    TerminalTrackRow(
                                        index = idx + 1,
                                        title = entry.title,
                                        subtitle = entry.artistDisplay,
                                        active = isCurrent,
                                        focused = idx == listFocusedIdx,
                                        theme = theme,
                                        mono = mono,
                                        onClick = {
                                            focusZone = TerminalFocusZone.LIST
                                            focusedListIndex = idx
                                            controller.skipTo(entry.uid)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    TerminalTab.MY_MIX -> {
                        TerminalTrackListPane(
                            tracks = filteredMyMix,
                            currentTrackId = snapshot.item?.trackId?.value,
                            focusedIndex = listFocusedIdx,
                            listState = listState,
                            emptyText = "no tracks in My Mix yet",
                            loading = loadingTab,
                            contextLabel = "My Mix",
                            theme = theme,
                            mono = mono,
                            onSelect = { idx ->
                                focusZone = TerminalFocusZone.LIST
                                focusedListIndex = idx
                                playListIndex(idx)
                            },
                        )
                    }
                    TerminalTab.LOCAL -> {
                        TerminalTrackListPane(
                            tracks = filteredLocal,
                            currentTrackId = snapshot.item?.trackId?.value,
                            focusedIndex = listFocusedIdx,
                            listState = listState,
                            emptyText = "no local tracks found",
                            loading = false,
                            contextLabel = "Local Library",
                            theme = theme,
                            mono = mono,
                            onSelect = { idx ->
                                focusZone = TerminalFocusZone.LIST
                                focusedListIndex = idx
                                playListIndex(idx)
                            },
                        )
                    }
                    TerminalTab.YT -> {
                        TerminalTrackListPane(
                            tracks = filteredYt,
                            currentTrackId = snapshot.item?.trackId?.value,
                            focusedIndex = listFocusedIdx,
                            listState = listState,
                            emptyText = "no youtube music tracks loaded",
                            loading = loadingTab,
                            contextLabel = "YouTube Music",
                            theme = theme,
                            mono = mono,
                            onSelect = { idx ->
                                focusZone = TerminalFocusZone.LIST
                                focusedListIndex = idx
                                playListIndex(idx)
                            },
                        )
                    }
                    TerminalTab.SPOTIFY -> {
                        TerminalTrackListPane(
                            tracks = filteredSpotify,
                            currentTrackId = snapshot.item?.trackId?.value,
                            focusedIndex = listFocusedIdx,
                            listState = listState,
                            emptyText = "type 'search <song>' or sign in to Spotify",
                            loading = loadingTab,
                            contextLabel = "Spotify",
                            theme = theme,
                            mono = mono,
                            onSelect = { idx ->
                                focusZone = TerminalFocusZone.LIST
                                focusedListIndex = idx
                                playListIndex(idx)
                            },
                        )
                    }
                    TerminalTab.SOUNDCLOUD -> {
                        TerminalTrackListPane(
                            tracks = filteredSoundCloud,
                            currentTrackId = snapshot.item?.trackId?.value,
                            focusedIndex = listFocusedIdx,
                            listState = listState,
                            emptyText = "no soundcloud tracks loaded",
                            loading = loadingTab,
                            contextLabel = "SoundCloud",
                            theme = theme,
                            mono = mono,
                            onSelect = { idx ->
                                focusZone = TerminalFocusZone.LIST
                                focusedListIndex = idx
                                playListIndex(idx)
                            },
                        )
                    }
                    TerminalTab.RADIO -> {
                        if (filteredRadioStations.isEmpty()) {
                            BasicText("no favorite FM stations yet — favorite stations in Radio first", style = mono.copy(color = theme.dim))
                        } else {
                            LazyColumn(Modifier.fillMaxSize(), state = listState) {
                                itemsIndexed(filteredRadioStations, key = { _, st -> st.id }) { idx, st ->
                                    val isCurrent = snapshot.item?.title == st.name
                                    TerminalTrackRow(
                                        index = idx + 1,
                                        title = st.name,
                                        subtitle = "FM FAV",
                                        active = isCurrent,
                                        focused = idx == listFocusedIdx,
                                        theme = theme,
                                        mono = mono,
                                        onClick = {
                                            focusZone = TerminalFocusZone.LIST
                                            focusedListIndex = idx
                                            playListIndex(idx)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Quick-tap transport & volume buttons (above command prompt & control pad / keyboard)
            val trFocus = if (focusZone == TerminalFocusZone.TRANSPORT) focusedTransportIndex else -1
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TerminalKey("[<<]", theme, mono, Modifier.weight(1f), focused = trFocus == 0) {
                    focusZone = TerminalFocusZone.TRANSPORT; focusedTransportIndex = 0
                    controller.previous(); statusLine = "> prev"
                }
                TerminalKey(if (isPlaying) "[PAUSE]" else "[PLAY]", theme, mono, Modifier.weight(1f), highlight = isPlaying, focused = trFocus == 1) {
                    focusZone = TerminalFocusZone.TRANSPORT; focusedTransportIndex = 1
                    controller.togglePlayPause()
                }
                TerminalKey("[STOP]", theme, mono, Modifier.weight(1f), focused = trFocus == 2) {
                    focusZone = TerminalFocusZone.TRANSPORT; focusedTransportIndex = 2
                    controller.pause(); controller.seekTo(0L); statusLine = "> stop"
                }
                TerminalKey("[>>]", theme, mono, Modifier.weight(1f), focused = trFocus == 3) {
                    focusZone = TerminalFocusZone.TRANSPORT; focusedTransportIndex = 3
                    controller.next(); statusLine = "> next"
                }
                TerminalKey("[V-]", theme, mono, Modifier.weight(1f), focused = trFocus == 4) {
                    focusZone = TerminalFocusZone.TRANSPORT; focusedTransportIndex = 4
                    setSystemVolume(volState.fraction - 0.1f)
                }
                TerminalKey("[V+]", theme, mono, Modifier.weight(1f), focused = trFocus == 5) {
                    focusZone = TerminalFocusZone.TRANSPORT; focusedTransportIndex = 5
                    setSystemVolume(volState.fraction + 0.1f)
                }
            }

            // 6. Status line + Command Prompt (above D-pad / built-in terminal keyboard)
            BasicText(
                text = statusLine,
                style = mono.copy(color = theme.dim, fontSize = 10.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .background(theme.surface)
                    .border(1.dp, if (showKeyboard) theme.accent else theme.border)
                    .clickable { showKeyboard = !showKeyboard }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "chort@podium:~$ ",
                    style = mono.copy(color = theme.accent2, fontWeight = FontWeight.Bold, fontSize = 11.sp),
                    maxLines = 1,
                )
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (cmdInput.isNotEmpty()) {
                        BasicText(
                            text = cmdInput,
                            style = mono.copy(fontSize = 12.sp, color = theme.fg),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(7.dp)
                            .height(13.dp)
                            .background(if (cursorVisible) theme.fg else Color.Transparent),
                    )
                }
                Spacer(Modifier.width(6.dp))
                BasicText(
                    text = if (showKeyboard) "[PAD]" else "[CMD]",
                    style = mono.copy(color = theme.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.clickable { showKeyboard = !showKeyboard },
                )
            }

            // 7. Bottom Control Deck: D-Pad Navigation Board (default) or QWERTY Command Keyboard
            if (showKeyboard) {
                TerminalKeyboard(
                    theme = theme,
                    mono = mono,
                    onChar = { ch -> cmdInput += ch },
                    onBackspace = { if (cmdInput.isNotEmpty()) cmdInput = cmdInput.dropLast(1) },
                    onClear = { cmdInput = "" },
                    onHelp = {
                        runCommand("help")
                    },
                    onEnter = {
                        runCommand(cmdInput)
                        cmdInput = ""
                        showKeyboard = false
                    },
                )
            } else {
                TerminalControlPad(
                    theme = theme,
                    mono = mono,
                    showLyrics = showLyrics,
                    onUp = ::onPadUp,
                    onDown = ::onPadDown,
                    onLeft = ::onPadLeft,
                    onRight = ::onPadRight,
                    onOk = ::onPadOk,
                    onBack = ::onPadBack,
                    onTab = ::onPadTab,
                    onOpenCommand = { showKeyboard = true },
                    onToggleLyrics = {
                        showLyrics = !showLyrics
                        statusLine = if (showLyrics) "> lyrics: ON" else "> lyrics: OFF"
                    },
                )
            }
        }
    }
}

/**
 * Pixel-dot spinning CD/disc rendered on a 21x21 matrix with a center spindle hole
 * and two rotating specular light-gap wedges, tinted with a vertical theme gradient.
 */
@Composable
private fun TerminalSpinningDisc(
    angleRad: Float,
    theme: TerminalTheme,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val grid = 21
        val cell = minOf(size.width, size.height) / grid
        val cx = (grid - 1) / 2f
        val cy = (grid - 1) / 2f
        val outerR = grid * 0.48f
        val innerR = grid * 0.14f
        val ringR = grid * 0.24f
        val dotSize = (cell * 0.62f).coerceAtLeast(1.5f)
        val twoPi = (2.0 * PI).toFloat()

        for (row in 0 until grid) {
            val rowFrac = row.toFloat() / (grid - 1)
            val rowColor = lerp(theme.accent, theme.accent2, rowFrac)
            for (col in 0 until grid) {
                val dx = col - cx
                val dy = row - cy
                val dist = hypot(dx, dy)
                if (dist > outerR || dist < innerR) continue

                val theta = (atan2(dy, dx) - angleRad + twoPi * 4f) % twoPi
                // Two subtle rotating cutout wedges on the outer disc (just like the reference pixel CD)
                val inOuterArea = dist > ringR
                val inWedge1 = inOuterArea && theta in 0.05f..0.28f
                val inWedge2 = inOuterArea && theta in (PI.toFloat() + 0.35f)..(PI.toFloat() + 0.52f)
                val inInnerGap = abs(dist - ringR) < 0.65f
                if (inWedge1 || inWedge2 || inInnerGap) continue

                val x = col * cell + (cell - dotSize) / 2f
                val y = row * cell + (cell - dotSize) / 2f
                drawRect(rowColor, Offset(x, y), Size(dotSize, dotSize))
            }
        }
    }
}

@Composable
private fun TerminalKeyboard(
    theme: TerminalTheme,
    mono: TextStyle,
    onChar: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onHelp: () -> Unit,
    onEnter: () -> Unit,
) {
    val rows = remember {
        listOf(
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
            listOf("z", "x", "c", "v", "b", "n", "m", "⌫"),
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.bg)
            .border(1.dp, theme.border)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        rows.forEachIndexed { rIdx, keys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                keys.forEach { key ->
                    val isDel = key == "⌫"
                    Box(
                        modifier = Modifier
                            .weight(if (isDel) 1.5f else 1f)
                            .background(theme.surface)
                            .border(1.dp, theme.border)
                            .clickable {
                                if (isDel) onBackspace() else onChar(key)
                            }
                            .padding(vertical = if (rIdx == 0) 8.dp else 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = key,
                            style = mono.copy(
                                color = theme.fg,
                                fontSize = if (rIdx == 0) 11.sp else 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        // Bottom action row: [HELP] [SPACE] [CLR] [ENTER]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            TerminalKey("HELP", theme, mono, Modifier.weight(1.1f), verticalPad = 10.dp) { onHelp() }
            TerminalKey("SPACE", theme, mono, Modifier.weight(2.6f), verticalPad = 10.dp) { onChar(" ") }
            TerminalKey("CLR", theme, mono, Modifier.weight(1f), verticalPad = 10.dp) { onClear() }
            TerminalKey("ENTER", theme, mono, Modifier.weight(1.4f), highlight = true, verticalPad = 10.dp) { onEnter() }
        }
    }
}

@Composable
private fun TerminalControlPad(
    theme: TerminalTheme,
    mono: TextStyle,
    showLyrics: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onOk: () -> Unit,
    onBack: () -> Unit,
    onTab: () -> Unit,
    onOpenCommand: () -> Unit,
    onToggleLyrics: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.bg)
            .border(1.dp, theme.border)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Row 1: [↩ BACK] [▲] [⇥ TAB]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            TerminalPadButton("↩ BACK", theme, mono, Modifier.weight(1f).height(64.dp), fontSize = 14.sp, onClick = onBack)
            TerminalPadButton("▲", theme, mono, Modifier.weight(1f).height(64.dp), fontSize = 22.sp, onClick = onUp)
            TerminalPadButton("⇥ TAB", theme, mono, Modifier.weight(1f).height(64.dp), fontSize = 14.sp, onClick = onTab)
        }
        // Row 2: [◄] [OK] [►]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            TerminalPadButton("◄", theme, mono, Modifier.weight(1f).height(64.dp), fontSize = 22.sp, onClick = onLeft)
            TerminalPadButton("OK", theme, mono, Modifier.weight(1f).height(64.dp), fontSize = 16.sp, onClick = onOk)
            TerminalPadButton("►", theme, mono, Modifier.weight(1f).height(64.dp), fontSize = 22.sp, onClick = onRight)
        }
        // Row 3: [>_ CMD] [▼] [♪ LYR]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            TerminalPadButton(">_ CMD", theme, mono, Modifier.weight(1f).height(64.dp), fontSize = 14.sp, onClick = onOpenCommand)
            TerminalPadButton("▼", theme, mono, Modifier.weight(1f).height(64.dp), fontSize = 22.sp, onClick = onDown)
            TerminalPadButton(
                label = if (showLyrics) "♪ LYR ●" else "♪ LYR",
                theme = theme,
                mono = mono,
                modifier = Modifier.weight(1f).height(64.dp),
                fontSize = 14.sp,
                onClick = onToggleLyrics,
            )
        }
    }
}

private fun buildPacmanBar(fraction: Float, slots: Int = 16, mouthOpen: Boolean = true): String {
    val clamped = fraction.coerceIn(0f, 1f)
    val pos = (clamped * slots).roundToInt().coerceIn(0, slots)
    val sb = StringBuilder(slots + 10)
    sb.append('[')
    for (i in 0 until slots) {
        when {
            i < pos -> sb.append('#')
            i == pos && pos < slots -> sb.append(if (mouthOpen) 'C' else 'c')
            else -> sb.append(if (i % 2 == 0) 'o' else ' ')
        }
    }
    sb.append("] ")
    sb.append(String.format(Locale.ROOT, "%3d%%", (clamped * 100f).roundToInt()))
    return sb.toString()
}

@Composable
private fun TerminalLyricsPane(
    trackTitle: String,
    loading: Boolean,
    result: LyricsResult?,
    positionMs: Long,
    isPlaying: Boolean,
    cursorVisible: Boolean,
    listState: LazyListState,
    theme: TerminalTheme,
    mono: TextStyle,
    onSeek: (Long) -> Unit,
) {
    var pacmanTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(loading, isPlaying) {
        while (true) {
            pacmanTick = (pacmanTick + 1) % 100
            delay(180L)
        }
    }
    val mouthOpen = pacmanTick % 2 == 0
    val animFrac = ((pacmanTick % 25) / 24f)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = "$ pacman -S lyrics::${trackTitle.take(28)}",
            style = mono.copy(color = theme.accent2, fontSize = 10.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (loading) {
            BasicText(":: Synchronizing lyrics databases...", style = mono.copy(color = theme.fg, fontSize = 11.sp))
            BasicText(
                text = " lrclib.db  ${buildPacmanBar(animFrac, 14, mouthOpen)}",
                style = mono.copy(color = theme.accent, fontSize = 11.sp),
                maxLines = 1,
            )
            return
        }

        when (val res = result) {
            null -> BasicText(":: waiting for active track...", style = mono.copy(color = theme.dim, fontSize = 11.sp))
            LyricsResult.NotFound -> BasicText("error: target not found: lyrics", style = mono.copy(color = theme.dim, fontSize = 11.sp))
            LyricsResult.NeedsConsent -> BasicText("error: online lyrics disabled in Settings", style = mono.copy(color = theme.dim, fontSize = 11.sp))
            LyricsResult.Offline -> BasicText("error: failed retrieving lyrics (offline)", style = mono.copy(color = theme.dim, fontSize = 11.sp))
            LyricsResult.Failed, is LyricsResult.RateLimited ->
                BasicText("error: lyrics service unavailable", style = mono.copy(color = theme.dim, fontSize = 11.sp))
            is LyricsResult.Found -> when (val lyr = res.lyrics) {
                Lyrics.Instrumental -> {
                    BasicText(":: [instrumental] installing beat...", style = mono.copy(color = theme.fg, fontSize = 11.sp))
                    BasicText(
                        text = " audio-pkg  ${buildPacmanBar(animFrac, 14, mouthOpen)}",
                        style = mono.copy(color = theme.accent, fontSize = 11.sp),
                        maxLines = 1,
                    )
                }
                is Lyrics.Plain -> {
                    LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        itemsIndexed(lyr.lines) { idx, line ->
                            BasicText(
                                text = String.format(Locale.ROOT, "%02d  %s", idx + 1, line),
                                style = mono.copy(color = theme.fg, fontSize = 11.sp),
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                    }
                }
                is Lyrics.Synced -> {
                    val lines = lyr.lines
                    val activeIdx = lines.indexOfLast { it.startMs <= positionMs }
                    LaunchedEffect(activeIdx) {
                        if (activeIdx >= 0) {
                            runCatching { listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0)) }
                        }
                    }

                    val inInstrumental = activeIdx < 0 || lines[activeIdx].text.isBlank()
                    if (inInstrumental) {
                        val gapStart = if (activeIdx < 0) 0L else lines[activeIdx].startMs
                        val nextNonBlank = lines.drop((activeIdx + 1).coerceAtLeast(0)).firstOrNull { it.text.isNotBlank() }
                        val gapEnd = nextNonBlank?.startMs ?: (gapStart + 10_000L)
                        val gapFrac = if (gapEnd > gapStart) {
                            ((positionMs - gapStart).toFloat() / (gapEnd - gapStart)).coerceIn(0f, 1f)
                        } else animFrac
                        BasicText(
                            text = ":: [music] pacman -S next-verse...",
                            style = mono.copy(color = theme.dim, fontSize = 10.sp),
                            maxLines = 1,
                        )
                        BasicText(
                            text = " rhythm.pkg ${buildPacmanBar(gapFrac, 14, mouthOpen)}",
                            style = mono.copy(color = theme.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }

                    LazyColumn(Modifier.fillMaxSize(), state = listState) {
                        itemsIndexed(lines) { idx, line ->
                            if (line.text.isBlank()) return@itemsIndexed
                            val isPast = idx < activeIdx
                            val isCurrent = idx == activeIdx
                            val ts = formatTerminalTime(line.startMs)
                            if (isCurrent) {
                                val nextStart = lines.getOrNull(idx + 1)?.startMs ?: (line.startMs + 4_000L)
                                val endMs = (line.endMs ?: nextStart).coerceAtLeast(line.startMs + 600L)
                                val revealed = if (line.words.isNotEmpty()) {
                                    val spoken = line.words.takeWhile { it.startMs <= positionMs }.joinToString(" ") { it.text }
                                    spoken.ifEmpty { line.text.take(1) }
                                } else {
                                    val frac = ((positionMs - line.startMs).toFloat() / (endMs - line.startMs)).coerceIn(0f, 1f)
                                    val count = (frac * line.text.length).roundToInt().coerceIn(1, line.text.length)
                                    line.text.take(count)
                                }
                                val cursor = if (cursorVisible) "█" else " "
                                BasicText(
                                    text = "$ $revealed$cursor",
                                    style = mono.copy(
                                        color = theme.accent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(theme.accent.copy(alpha = 0.14f))
                                        .clickable { onSeek(line.startMs) }
                                        .padding(horizontal = 4.dp, vertical = 3.dp),
                                )
                            } else {
                                BasicText(
                                    text = "[$ts] ${line.text}",
                                    style = mono.copy(
                                        color = if (isPast) theme.dim else theme.dim.copy(alpha = 0.42f),
                                        fontSize = 11.sp,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSeek(line.startMs) }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalPadButton(
    label: String,
    theme: TerminalTheme,
    mono: TextStyle,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    borderColor: Color = if (highlight) theme.fg else theme.border,
    textColor: Color = if (highlight) theme.bg else theme.fg,
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .background(if (highlight) theme.fg else theme.surface)
            .border(1.5.dp, borderColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = mono.copy(
                color = textColor,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun TerminalTrackListPane(
    tracks: List<Track>,
    currentTrackId: String?,
    focusedIndex: Int,
    listState: LazyListState,
    emptyText: String,
    loading: Boolean,
    contextLabel: String,
    theme: TerminalTheme,
    mono: TextStyle,
    onSelect: (Int) -> Unit,
) {
    if (loading && tracks.isEmpty()) {
        BasicText("loading $contextLabel...", style = mono.copy(color = theme.dim))
        return
    }
    if (tracks.isEmpty()) {
        BasicText(emptyText, style = mono.copy(color = theme.dim))
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        itemsIndexed(tracks, key = { idx, t -> "${t.id.value}_$idx" }) { idx, track ->
            TerminalTrackRow(
                index = idx + 1,
                title = track.title,
                subtitle = track.artistDisplay,
                active = track.id.value == currentTrackId,
                focused = idx == focusedIndex,
                theme = theme,
                mono = mono,
                onClick = { onSelect(idx) },
            )
        }
    }
}

@Composable
private fun TerminalTrackRow(
    index: Int,
    title: String,
    subtitle: String,
    active: Boolean,
    focused: Boolean = false,
    theme: TerminalTheme,
    mono: TextStyle,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                when {
                    focused -> theme.accent.copy(alpha = 0.22f)
                    active -> theme.fg.copy(alpha = 0.14f)
                    else -> Color.Transparent
                },
            )
            .then(if (focused) Modifier.border(1.5.dp, theme.accent) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = when {
                focused -> "▸ "
                active -> "▶ "
                else -> String.format(Locale.ROOT, "%02d ", index)
            },
            style = mono.copy(
                color = if (focused || active) theme.accent else theme.dim,
                fontWeight = if (focused || active) FontWeight.Bold else FontWeight.Normal,
                fontSize = 11.sp,
            ),
        )
        BasicText(
            text = title,
            style = mono.copy(
                color = if (focused || active) theme.accent else theme.fg,
                fontWeight = if (focused || active) FontWeight.Bold else FontWeight.Normal,
                fontSize = 12.sp,
            ),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = subtitle,
                style = mono.copy(color = if (focused) theme.fg else theme.dim, fontSize = 10.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(88.dp),
            )
        }
    }
}

@Composable
private fun TerminalKey(
    label: String,
    theme: TerminalTheme,
    mono: TextStyle,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    focused: Boolean = false,
    verticalPad: androidx.compose.ui.unit.Dp = 6.dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .background(
                when {
                    highlight -> theme.fg
                    focused -> theme.accent.copy(alpha = 0.25f)
                    else -> theme.surface
                },
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> theme.accent
                    highlight -> theme.fg
                    else -> theme.border
                },
            )
            .clickable(onClick = onClick)
            .padding(vertical = verticalPad),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = mono.copy(
                color = when {
                    highlight -> theme.bg
                    focused -> theme.accent
                    else -> theme.fg
                },
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
            ),
            maxLines = 1,
        )
    }
}

private fun formatTerminalTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.ROOT, "%02d:%02d", m, s)
}

@Composable
private fun rememberTerminalHeadphonesConnected(context: Context): Boolean {
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    fun checkConnected(): Boolean {
        val am = audioManager ?: return false
        return runCatching {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { info ->
                when (info.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_HEARING_AID -> true
                    else -> Build.VERSION.SDK_INT >= 31 && info.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
            }
        }.getOrDefault(false)
    }
    var connected by remember { mutableStateOf(checkConnected()) }
    DisposableEffect(audioManager) {
        val am = audioManager ?: return@DisposableEffect onDispose {}
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                connected = checkConnected()
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                connected = checkConnected()
            }
        }
        runCatching { am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper())) }
        connected = checkConnected()
        onDispose {
            runCatching { am.unregisterAudioDeviceCallback(callback) }
        }
    }
    return connected
}
