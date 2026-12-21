package app.podium.winphone

import android.content.Context
import android.media.AudioManager
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.AppGraph
import app.podium.R
import app.podium.core.common.Outcome
import app.podium.core.designsystem.artwork.ArtworkImage
import app.podium.core.lyrics.Lyrics
import app.podium.core.lyrics.LyricsRequest
import app.podium.core.lyrics.LyricsResult
import app.podium.core.model.Track
import app.podium.feature.library.LibraryState
import app.podium.player.api.PlayIntent
import app.podium.player.api.PlaybackController
import app.podium.player.api.PlaybackStatus
import app.podium.player.api.RepeatMode
import app.podium.spotify.toPodiumTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val SelawikFamily = FontFamily(
    Font(R.font.selawik_light, FontWeight.Light),
    Font(R.font.selawik_regular, FontWeight.Normal),
    Font(R.font.selawik_semibold, FontWeight.SemiBold),
    Font(R.font.selawik_semibold, FontWeight.Bold),
)

/** 42 Windows Phone 8.1 / Lumia / Zune Metro accent colors. */
private val MetroAccents = listOf(
    "Zune Pink" to 0xFFE5007D.toInt(),
    "Cyan" to 0xFF1BA1E2.toInt(),
    "Magenta" to 0xFFD80073.toInt(),
    "Crimson" to 0xFFA20025.toInt(),
    "Red" to 0xFFE51400.toInt(),
    "Orange" to 0xFFFA6800.toInt(),
    "Amber" to 0xFFF0A30A.toInt(),
    "Yellow" to 0xFFE3C800.toInt(),
    "Lime" to 0xFFA4C400.toInt(),
    "Green" to 0xFF60A917.toInt(),
    "Emerald" to 0xFF008A00.toInt(),
    "Teal" to 0xFF00ABA9.toInt(),
    "Cobalt" to 0xFF0050EF.toInt(),
    "Indigo" to 0xFF6A00FF.toInt(),
    "Violet" to 0xFFAA00FF.toInt(),
    "Pink" to 0xFFF472D0.toInt(),
    "Brown" to 0xFF825A2C.toInt(),
    "Olive" to 0xFF6D8764.toInt(),
    "Steel" to 0xFF647687.toInt(),
    "Mauve" to 0xFF76608A.toInt(),
    "Sienna" to 0xFFA0522D.toInt(),
    // 21+ extra Metro / Lumia / Zune colors
    "Lumia Blue" to 0xFF0078D7.toInt(),
    "Sky Blue" to 0xFF2D89EF.toInt(),
    "Ocean" to 0xFF0063B1.toInt(),
    "Turquoise" to 0xFF00B7C3.toInt(),
    "Mint" to 0xFF00CC6A.toInt(),
    "Jade" to 0xFF038387.toInt(),
    "Forest" to 0xFF107C10.toInt(),
    "Chartreuse" to 0xFF8CBD18.toInt(),
    "Gold" to 0xFFFFB900.toInt(),
    "Tangerine" to 0xFFFF8C00.toInt(),
    "Coral" to 0xFFE74856.toInt(),
    "Scarlet" to 0xFFD13438.toInt(),
    "Burgundy" to 0xFF881798.toInt(),
    "Plum" to 0xFF744DA9.toInt(),
    "Lavender" to 0xFF8764B8.toInt(),
    "Orchid" to 0xFFC239B3.toInt(),
    "Rose" to 0xFFE3008C.toInt(),
    "Rust" to 0xFFCA5010.toInt(),
    "Bronze" to 0xFF8E562E.toInt(),
    "Slate" to 0xFF4C4A48.toInt(),
    "Graphite" to 0xFF515C6B.toInt(),
)

private sealed interface WpScreen {
    data object Panorama : WpScreen
    data object NowPlaying : WpScreen
    data class LibraryList(val section: WpSection) : WpScreen
    data object Visualizer : WpScreen
    data object Lyrics : WpScreen
    data object Queue : WpScreen
    data object Search : WpScreen
    data object Settings : WpScreen
    data object AccentPicker : WpScreen
    data object MyMixColorsPicker : WpScreen
}

private enum class WpSection(val label: String) {
    SONGS("songs"),
    MY_MIX("my mix"),
    YOUTUBE("youtube music"),
    SPOTIFY("spotify"),
    SOUNDCLOUD("soundcloud"),
    DOWNLOADS("downloads"),
    FAVORITES("favorites"),
    RADIO("radio live"),
}

private val VisualizerPresets = listOf(
    "Unchained - Wormhole Pillars",
    "flexi - bouncing balls [neon mix]",
    "Geiss - Plasma Waves",
    "Rovestar - Acid Kaleidoscope",
    "Martin - Angel Flight Tunnel",
)

/**
 * Full-screen Zune HD / Windows Phone Panorama music player mode (NostalgicFlow style).
 * Features:
 * - Soft ambient charcoal/artwork backdrop
 * - 3-pane Panorama Home (`music` menu | `history` | `now playing` preview) with peeking next pane
 * - Exact Zune/NostalgicFlow Now Playing screen (back `<` + queue + lyrics, huge square art with
 *   mini equalizer badge, accent artist + big light title + source badge, thin seek bar, 3 hollow
 *   circle transport buttons, bottom `shuffle songs` / `repeat` / `♥` row)
 * - Full-screen reactive Milkdrop-style Visualizer with selectable presets
 * - All CHORT sources: Local Songs, My Mix, YouTube Music, Spotify, SoundCloud, Downloads, Favorites, Radio Live.
 */
@Composable
fun WinPhoneFullScreenOverlay(
    graph: AppGraph,
    controller: PlaybackController,
) {
    val enabled by graph.deviceSettings.winPhoneMode.collectAsStateWithLifecycle()
    if (!enabled) return

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val accentArgb by graph.deviceSettings.winPhoneAccent.collectAsStateWithLifecycle()
    val isDark by graph.deviceSettings.winPhoneDark.collectAsStateWithLifecycle()
    val volState by graph.volume.state.collectAsStateWithLifecycle()

    fun setSystemVolume(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = (clamped * max).roundToInt().coerceIn(0, max)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
    }

    val accent = Color(accentArgb)
    val bgTop = if (isDark) Color(0xFF181B22) else Color(0xFFF5F5F7)
    val bgBot = if (isDark) Color(0xFF0A0C10) else Color(0xFFE5E7EB)
    val fg = if (isDark) Color(0xFFFFFFFF) else Color(0xFF0F1115)
    val dim = if (isDark) Color(0xFFA0A6B2) else Color(0xFF5A606D)

    val snapshot by controller.snapshot.collectAsStateWithLifecycle()
    val queue by controller.queue.collectAsStateWithLifecycle()
    val favoriteIds by graph.favorites.favorites.collectAsStateWithLifecycle()
    val songsState by graph.library.songs.collectAsStateWithLifecycle()
    val localSongs = (songsState as? LibraryState.Ready)?.tracks.orEmpty()
    val downloadedTracks by graph.downloads.completedTracks.collectAsStateWithLifecycle()
    val favoriteRadios by graph.radioRepository.favorites.collectAsStateWithLifecycle()
    val spLikes by graph.spotifyRepository.likedTracks.collectAsStateWithLifecycle()
    val scLikes by graph.soundcloudRepository.likedTracks.collectAsStateWithLifecycle()
    val scCharts by graph.soundcloudRepository.chartsTracks.collectAsStateWithLifecycle()
    val scStream by graph.soundcloudRepository.streamTracks.collectAsStateWithLifecycle()

    var currentScreen by remember { mutableStateOf<WpScreen>(WpScreen.Panorama) }
    val hpContext = LocalContext.current
    val wpPrefs = remember { hpContext.getSharedPreferences("winphone", Context.MODE_PRIVATE) }
    var myMixColorArgbs by remember {
        val raw = wpPrefs.getString("my_mix_colors", "").orEmpty()
        val parsed = raw.split(',').mapNotNull { it.trim().toIntOrNull() }.take(5)
        mutableStateOf(parsed)
    }
    val hp = rememberWpHeadphones(remember { WpHeadphoneHub.get(hpContext) })
    // music, history, and the headphone tab only while a controllable device is connected
    val homeTabs = if (hp.available) listOf("music", "history", "headphone") else listOf("music", "history")
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { homeTabs.size })
    LaunchedEffect(homeTabs.size) {
        if (pagerState.currentPage >= homeTabs.size) pagerState.scrollToPage(homeTabs.size - 1)
    }

    var ytTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var ytHomeTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var spHomeTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var scHomeTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var ytHomeLoadingMore by remember { mutableStateOf(false) }
    var spHomeLoadingMore by remember { mutableStateOf(false) }
    var scHomeLoadingMore by remember { mutableStateOf(false) }
    var ytHomeQueryIdx by remember { mutableStateOf(0) }
    var spHomeQueryIdx by remember { mutableStateOf(0) }
    var scHomeQueryIdx by remember { mutableStateOf(0) }
    var spSearchTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var myMixTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var recentOnline by remember { mutableStateOf<List<Track>>(emptyList()) }
    var loadingSection by remember { mutableStateOf(false) }
    var loadingMoreMyMix by remember { mutableStateOf(false) }
    var myMixPage by remember { mutableIntStateOf(0) }

    var searchQuery by remember { mutableStateOf("") }
    var searchScope by remember { mutableStateOf("all") }
    var searchType by remember { mutableStateOf("song") }
    var searchResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    var lyricsResult by remember { mutableStateOf<LyricsResult?>(null) }
    var loadingLyrics by remember { mutableStateOf(false) }

    var visualizerPresetIdx by remember { mutableIntStateOf(0) }
    var showVolumeBar by remember { mutableStateOf(false) }

    val isPlaying = snapshot.status is PlaybackStatus.Playing ||
        (snapshot.intent == PlayIntent.PLAY && (snapshot.status is PlaybackStatus.Buffering || snapshot.status is PlaybackStatus.Loading))

    var positionMs by remember { mutableLongStateOf(0L) }
    val durationMs = (snapshot.item?.durationMs ?: 0L).coerceAtLeast(0L)

    LaunchedEffect(snapshot.item?.uid, isPlaying) {
        while (true) {
            positionMs = controller.positionMs().coerceAtLeast(0L)
            delay(if (isPlaying) 140L else 420L)
        }
    }

    // Load history/recent once on enter
    LaunchedEffect(Unit) {
        recentOnline = runCatching { graph.online.recentlyPlayed.firstOrNull().orEmpty() }.getOrDefault(emptyList())
    }

    suspend fun loadSectionData(sec: WpSection, forceRefresh: Boolean) {
        when (sec) {
            WpSection.MY_MIX -> if (forceRefresh || myMixTracks.isEmpty()) {
                loadingSection = true
                myMixTracks = runCatching { app.podium.mymix.loadMyMixCombined(graph) }.getOrDefault(emptyList())
                loadingSection = false
            }
            WpSection.YOUTUBE -> if (forceRefresh || ytTracks.isEmpty() || ytHomeTracks.isEmpty()) {
                loadingSection = true
                kotlinx.coroutines.coroutineScope {
                    val likesDef = async { runCatching { graph.online.likedTracks.firstOrNull().orEmpty() }.getOrDefault(emptyList()) }
                    val recentDef = async { runCatching { graph.online.recentlyPlayed.firstOrNull().orEmpty() }.getOrDefault(emptyList()) }
                    val shelvesDef = async { (runCatching { graph.online.shelves() }.getOrNull() as? Outcome.Success)?.value.orEmpty() }
                    val combined = (likesDef.await() + recentDef.await()).distinctBy { it.id }
                    val shelvesTracks = shelvesDef.await().flatMap { it.tracks }.distinctBy { it.id }
                    if (forceRefresh || ytHomeTracks.isEmpty()) ytHomeTracks = shelvesTracks
                    if (forceRefresh || ytTracks.isEmpty()) ytTracks = if (combined.isNotEmpty()) combined else shelvesTracks
                }
                loadingSection = false
            }
            WpSection.SPOTIFY -> if (forceRefresh || (spLikes.isEmpty() && spSearchTracks.isEmpty()) || spHomeTracks.isEmpty()) {
                loadingSection = true
                kotlinx.coroutines.coroutineScope {
                    val likesDef = async {
                        if (graph.spotifyRepository.isSignedIn.value) runCatching { graph.spotifyRepository.loadLikedSongs() }
                    }
                    val searchDef = async {
                        runCatching { graph.spotifyRepository.search("top hits", types = listOf("track")) }.getOrNull()
                    }
                    likesDef.await()
                    val hits = searchDef.await()?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
                    if (forceRefresh || spSearchTracks.isEmpty()) spSearchTracks = hits
                    if (forceRefresh || spHomeTracks.isEmpty()) spHomeTracks = hits
                }
                loadingSection = false
            }
            WpSection.SOUNDCLOUD -> if (forceRefresh || (scLikes.isEmpty() && scStream.isEmpty() && scCharts.isEmpty()) || scHomeTracks.isEmpty()) {
                loadingSection = true
                kotlinx.coroutines.coroutineScope {
                    val likesDef = async { runCatching { graph.soundcloudRepository.loadLikes() } }
                    val streamDef = async { runCatching { graph.soundcloudRepository.loadStream() } }
                    val chartsDef = async { runCatching { graph.soundcloudRepository.loadCharts() } }
                    likesDef.await(); streamDef.await(); chartsDef.await()
                }
                scHomeTracks = (scStream + scCharts).distinctBy { it.id }.map { it.toPodiumTrack() }
                loadingSection = false
            }
            else -> Unit
        }
    }

    // Lazy-load section tracks when opened
    LaunchedEffect(currentScreen) {
        val sec = (currentScreen as? WpScreen.LibraryList)?.section ?: return@LaunchedEffect
        loadSectionData(sec, forceRefresh = false)
    }

    // Live unified search (Local + YouTube + Spotify + SoundCloud with platform & type filters)
    LaunchedEffect(searchQuery, searchScope, searchType, currentScreen) {
        if (currentScreen !is WpScreen.Search) return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.length < 2) {
            searchResults = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(320L)
        val localMatches = if (searchScope == "all" || searchScope == "local") {
            localSongs.filter {
                when (searchType) {
                    "artist" -> it.artistDisplay.contains(q, ignoreCase = true)
                    "album" -> (it.album?.title ?: "").contains(q, ignoreCase = true)
                    "genre" -> it.title.contains(q, ignoreCase = true) || it.artistDisplay.contains(q, ignoreCase = true)
                    else -> it.title.contains(q, ignoreCase = true) || it.artistDisplay.contains(q, ignoreCase = true)
                }
            }.take(20)
        } else emptyList()
        val effectiveQuery = when (searchType) {
            "album" -> "$q album"
            "genre" -> "$q genre"
            else -> q
        }
        val ytMatches = if (searchScope == "all" || searchScope == "youtube") {
            val ytOutcome = runCatching { graph.online.search(effectiveQuery, 0, 20).firstOrNull() }.getOrNull()
            val tracks = if (ytOutcome is Outcome.Success) ytOutcome.value.tracks else emptyList()
            if (searchType == "artist") tracks.sortedByDescending { it.artistDisplay.contains(q, ignoreCase = true) } else tracks
        } else emptyList()
        val spMatches = if (searchScope == "all" || searchScope == "spotify") {
            val spRes = runCatching { graph.spotifyRepository.search(q, types = listOf("track")) }.getOrNull()
            spRes?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.take(15).map { it.toPodiumTrack() }
        } else emptyList()
        val scMatches = if (searchScope == "all" || searchScope == "soundcloud") {
            runCatching { graph.soundcloudRepository.search(q) }
            graph.soundcloudRepository.searchResults.value.take(15).map { it.toPodiumTrack() }
        } else emptyList()
        searchResults = (localMatches + ytMatches + spMatches + scMatches).distinctBy { it.id }
        searching = false
    }

    // Fetch lyrics when Lyrics screen OR Now Playing pager is open
    LaunchedEffect(currentScreen, snapshot.item?.trackId?.value) {
        if (currentScreen !is WpScreen.Lyrics && currentScreen !is WpScreen.NowPlaying) return@LaunchedEffect
        val item = snapshot.item ?: run {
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

    fun navigateBack() {
        if (showVolumeBar) {
            showVolumeBar = false
            return
        }
        currentScreen = when (currentScreen) {
            WpScreen.AccentPicker, WpScreen.MyMixColorsPicker -> WpScreen.Settings
            WpScreen.Lyrics, WpScreen.Queue -> WpScreen.NowPlaying
            WpScreen.Panorama -> {
                if (pagerState.currentPage != 0) {
                    scope.launch { pagerState.animateScrollToPage(0) }
                }
                WpScreen.Panorama
            }
            else -> WpScreen.Panorama
        }
    }

    // Back never exits Win Phone mode — navigates back inside the Metro hierarchy
    BackHandler { navigateBack() }

    val density = LocalDensity.current
    val sysBars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val rawTopDp = with(density) { sysBars.getTop(density).toDp() }
    val rawBotDp = with(density) { sysBars.getBottom(density).toDp() }
    val safeTopDp = maxOf(rawTopDp, 38.dp)
    val safeBotDp = maxOf(rawBotDp, 12.dp)
    val baseStyle = TextStyle(fontFamily = SelawikFamily, color = fg)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBot))),
    ) {
        // Subtle ambient artwork backdrop (just like NostalgicFlow!)
        val bgArt = snapshot.item?.artworkUri
        if (!bgArt.isNullOrBlank() && currentScreen !is WpScreen.Visualizer) {
            Box(Modifier.fillMaxSize().alpha(if (isDark) 0.16f else 0.08f)) {
                ArtworkImage(
                    uri = bgArt,
                    size = 420.dp,
                    fallbackText = "",
                    modifier = Modifier.fillMaxSize(),
                    corner = 0.dp,
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                bgTop.copy(alpha = 0.72f),
                                bgBot.copy(alpha = 0.88f),
                            ),
                        ),
                    ),
            )
        }

        // Swipe-right anywhere on non-pager sub-screens acts identically to pressing the top-left (<) back button
        // (NowPlaying has its own 3-page HorizontalPager: now playing -> lyrics -> list)
        val swipeBackModifier = if (currentScreen !is WpScreen.Panorama && currentScreen !is WpScreen.NowPlaying) {
            Modifier.pointerInput(currentScreen) {
                var totalDx = 0f
                var triggered = false
                detectHorizontalDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        triggered = false
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        if (!triggered) {
                            totalDx += dragAmount
                            if (totalDx > 110f) {
                                triggered = true
                                navigateBack()
                            }
                        }
                    },
                )
            }
        } else Modifier

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(swipeBackModifier)
                .padding(top = safeTopDp, bottom = safeBotDp),
        ) {
            when (val scr = currentScreen) {
                WpScreen.Panorama -> {
                    // 3-Pane Windows Phone Metro Pivot Home ("music  history  now playing")
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                    ) {
                        // Top Row: Search circle icon on top-right (52.dp matching app buttons; "chortflow" hidden)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                        ) {
                            WpCircleIcon(size = 52.dp, ringColor = fg, borderWidth = 2.dp, onClick = {
                                searchQuery = ""
                                currentScreen = WpScreen.Search
                            }) {
                                WpSearchIcon(fg, Modifier.size(21.dp))
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        // Same giant 52.sp sliding Pivot header + smooth underline as Now Playing
                        WpPivotHeader(
                            tabs = homeTabs,
                            pagerState = pagerState,
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onSelectTab = { idx ->
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        idx,
                                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
                                    )
                                }
                            },
                        )

                        // 3-Page HorizontalPager: music -> history -> now playing
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) { page ->
                            when (page) {
                                0 -> {
                                    // Pane 0: ModernMusic-style Now Playing artwork+timer tile + vertical lowercase Metro menu
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(top = 18.dp, bottom = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        item {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { currentScreen = WpScreen.NowPlaying }
                                                    .padding(bottom = 12.dp),
                                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(116.dp)
                                                        .background(Color(0xFF151820)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    val art = snapshot.item?.artworkUri
                                                    if (!art.isNullOrBlank()) {
                                                        ArtworkImage(art, 140.dp, snapshot.item?.title ?: "", Modifier.fillMaxSize(), corner = 0.dp)
                                                    } else {
                                                        BasicText("♫", style = baseStyle.copy(fontSize = 36.sp, color = accent))
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    BasicText(
                                                        text = formatWpTime(positionMs),
                                                        style = baseStyle.copy(
                                                            fontSize = 34.sp,
                                                            lineHeight = 36.sp,
                                                            fontWeight = FontWeight.Light,
                                                            color = fg,
                                                            letterSpacing = (-0.8).sp,
                                                        ),
                                                        maxLines = 1,
                                                    )
                                                    BasicText(
                                                        text = snapshot.item?.title?.ifBlank { "tap to play" } ?: "tap to play",
                                                        style = baseStyle.copy(
                                                            fontSize = 16.sp,
                                                            fontWeight = FontWeight.Normal,
                                                            color = fg.copy(alpha = 0.88f),
                                                        ),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    val artistLine = snapshot.item?.artistDisplay.orEmpty()
                                                    if (artistLine.isNotBlank()) {
                                                        BasicText(
                                                            text = artistLine,
                                                            style = baseStyle.copy(
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.Light,
                                                                color = dim,
                                                            ),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        item { WpMenuItem("songs", fg, baseStyle) { currentScreen = WpScreen.LibraryList(WpSection.SONGS) } }
                                        item { WpMenuItem("my mix", fg, baseStyle) { currentScreen = WpScreen.LibraryList(WpSection.MY_MIX) } }
                                        item { WpMenuItem("youtube music", fg, baseStyle) { currentScreen = WpScreen.LibraryList(WpSection.YOUTUBE) } }
                                        item { WpMenuItem("spotify", fg, baseStyle) { currentScreen = WpScreen.LibraryList(WpSection.SPOTIFY) } }
                                        item { WpMenuItem("soundcloud", fg, baseStyle) { currentScreen = WpScreen.LibraryList(WpSection.SOUNDCLOUD) } }
                                        item { WpMenuItem("downloads", fg, baseStyle) { currentScreen = WpScreen.LibraryList(WpSection.DOWNLOADS) } }
                                        item { WpMenuItem("visualizer", fg, baseStyle) { currentScreen = WpScreen.Visualizer } }
                                        item { WpMenuItem("favorites", fg, baseStyle) { currentScreen = WpScreen.LibraryList(WpSection.FAVORITES) } }
                                        item { WpMenuItem("radio live", fg, baseStyle) { currentScreen = WpScreen.LibraryList(WpSection.RADIO) } }
                                        item {
                                            WpMenuItem("shuffle songs", fg, baseStyle) {
                                                if (localSongs.isNotEmpty()) {
                                                    val shuffled = localSongs.shuffled()
                                                    graph.catalog.remember(shuffled)
                                                    controller.playContext(shuffled.map { it.id }, 0, "Shuffled Songs")
                                                    currentScreen = WpScreen.NowPlaying
                                                }
                                            }
                                        }
                                        item {
                                            Spacer(Modifier.height(6.dp))
                                            WpMenuItem("settings", dim, baseStyle) { currentScreen = WpScreen.Settings }
                                        }
                                    }
                                }
                                1 -> {
                                    // Pane 1: "history" (recent + favorite radios as Windows Phone Live Tiles)
                                    val historyTracks = remember(recentOnline, localSongs, downloadedTracks) {
                                        (recentOnline + downloadedTracks + localSongs.take(12)).distinctBy { it.id }.take(20)
                                    }
                                    val radioTracks = remember(favoriteRadios) {
                                        favoriteRadios.take(4).map { it.toPodiumTrack() }
                                    }
                                    val allHistoryTracks = remember(historyTracks, radioTracks) {
                                        (historyTracks + radioTracks).distinctBy { it.id }
                                    }
                                    if (allHistoryTracks.isEmpty()) {
                                        Box(Modifier.fillMaxSize().padding(20.dp)) {
                                            BasicText("no history yet", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                                        }
                                    } else {
                                        WinPhoneMyMixTilesView(
                                            tracks = allHistoryTracks,
                                            activeTrackId = snapshot.item?.trackId?.value,
                                            isPlaying = isPlaying,
                                            loadingMore = false,
                                            fg = fg,
                                            dim = dim,
                                            accent = accent,
                                            tileColors = myMixColorArgbs.map { Color(it) },
                                            baseStyle = baseStyle,
                                            onPlayTrack = { idx ->
                                                if (idx < historyTracks.size) {
                                                    graph.catalog.remember(historyTracks)
                                                    controller.playContext(historyTracks.map { it.id }, idx, "History")
                                                } else {
                                                    val stations = favoriteRadios.distinctBy { it.id }
                                                    graph.radioRepository.rememberStations(stations)
                                                    val rTracks = stations.map { it.toPodiumTrack() }
                                                    graph.catalog.remember(rTracks)
                                                    controller.playContext(rTracks.map { it.id }, (idx - historyTracks.size).coerceAtLeast(0), "FM Favorites")
                                                }
                                                currentScreen = WpScreen.NowPlaying
                                            },
                                            onLoadMore = {},
                                        )
                                    }
                                }
                                else -> {
                                    // Pane 2: "headphone" (only exists while a controllable device is connected)
                                    WpHeadphonesPane(hp, fg, dim, accent, isDark, baseStyle)
                                }
                            }
                        }

                        // Bottom 3 Xbox-Music hollow-circle transport buttons: Prev, Play/Pause, Next
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WpCircleIcon(size = 52.dp, ringColor = fg, borderWidth = 2.dp, onClick = { controller.previous() }) {
                                Canvas(Modifier.size(22.dp)) {
                                    val w = size.width; val h = size.height
                                    drawRect(fg, Offset(w * 0.08f, h * 0.22f), Size(w * 0.11f, h * 0.56f))
                                    val p1 = Path().apply {
                                        moveTo(w * 0.53f, h * 0.22f); lineTo(w * 0.21f, h * 0.50f); lineTo(w * 0.53f, h * 0.78f); close()
                                    }
                                    val p2 = Path().apply {
                                        moveTo(w * 0.90f, h * 0.22f); lineTo(w * 0.56f, h * 0.50f); lineTo(w * 0.90f, h * 0.78f); close()
                                    }
                                    drawPath(p1, fg); drawPath(p2, fg)
                                }
                            }
                            WpCircleIcon(size = 58.dp, ringColor = fg, borderWidth = 2.2.dp, onClick = { controller.togglePlayPause() }) {
                                Canvas(Modifier.size(22.dp)) {
                                    val w = size.width; val h = size.height
                                    if (isPlaying) {
                                        drawRect(fg, Offset(w * 0.22f, h * 0.18f), Size(w * 0.18f, h * 0.64f))
                                        drawRect(fg, Offset(w * 0.60f, h * 0.18f), Size(w * 0.18f, h * 0.64f))
                                    } else {
                                        val p = Path().apply {
                                            moveTo(w * 0.26f, h * 0.16f); lineTo(w * 0.86f, h * 0.50f); lineTo(w * 0.26f, h * 0.84f); close()
                                        }
                                        drawPath(p, fg)
                                    }
                                }
                            }
                            WpCircleIcon(size = 52.dp, ringColor = fg, borderWidth = 2.dp, onClick = { controller.next() }) {
                                Canvas(Modifier.size(22.dp)) {
                                    val w = size.width; val h = size.height
                                    val p1 = Path().apply {
                                        moveTo(w * 0.10f, h * 0.22f); lineTo(w * 0.44f, h * 0.50f); lineTo(w * 0.10f, h * 0.78f); close()
                                    }
                                    val p2 = Path().apply {
                                        moveTo(w * 0.47f, h * 0.22f); lineTo(w * 0.79f, h * 0.50f); lineTo(w * 0.47f, h * 0.78f); close()
                                    }
                                    drawPath(p1, fg); drawPath(p2, fg)
                                    drawRect(fg, Offset(w * 0.81f, h * 0.22f), Size(w * 0.11f, h * 0.56f))
                                }
                            }
                        }
                    }
                }

                WpScreen.NowPlaying -> {
                    val currId = snapshot.item?.trackId
                    val isLiked = currId != null && currId in favoriteIds
                    NostalgicNowPlayingScreen(
                        snapshot = snapshot,
                        queue = queue,
                        isPlaying = isPlaying,
                        isLiked = isLiked,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        loadingLyrics = loadingLyrics,
                        lyricsResult = lyricsResult,
                        volFraction = volState.fraction,
                        showVolumeBar = showVolumeBar,
                        hp = hp,
                        isDark = isDark,
                        fg = fg,
                        dim = dim,
                        accent = accent,
                        baseStyle = baseStyle,
                        controller = controller,
                        onBack = { currentScreen = WpScreen.Panorama },
                        onOpenHeadphones = {
                            currentScreen = WpScreen.Panorama
                            scope.launch {
                                val target = (homeTabs.size - 1).coerceAtLeast(0)
                                pagerState.scrollToPage(target)
                            }
                        },
                        onToggleLike = { currId?.let { graph.favorites.toggle(it) } },
                        onToggleVolume = { showVolumeBar = !showVolumeBar },
                        onSetVolume = ::setSystemVolume,
                        onDismissVolume = { showVolumeBar = false },
                    )
                }

                is WpScreen.LibraryList -> {
                    val section = scr.section
                    val tracks = when (section) {
                        WpSection.SONGS -> localSongs
                        WpSection.MY_MIX -> myMixTracks
                        WpSection.YOUTUBE -> ytTracks
                        WpSection.SPOTIFY -> remember(spLikes, spSearchTracks) {
                            (spSearchTracks + spLikes.map { it.toPodiumTrack() }).distinctBy { it.id }
                        }
                        WpSection.SOUNDCLOUD -> remember(scLikes, scStream, scCharts) {
                            (scLikes + scStream + scCharts).distinctBy { it.id }.map { it.toPodiumTrack() }
                        }
                        WpSection.DOWNLOADS -> downloadedTracks
                        WpSection.FAVORITES -> remember(localSongs, downloadedTracks, favoriteIds) {
                            (localSongs + downloadedTracks).distinctBy { it.id }.filter { it.id in favoriteIds }
                        }
                        WpSection.RADIO -> emptyList()
                    }
                    Column(Modifier.fillMaxSize()) {
                        val sectionSourceIcon = when (section) {
                            WpSection.YOUTUBE -> "youtube"
                            WpSection.SPOTIFY -> "spotify"
                            WpSection.SOUNDCLOUD -> "soundcloud"
                            else -> null
                        }
                        WpSubHeader(
                            subtitle = "chortflow",
                            title = section.label,
                            sourceIcon = sectionSourceIcon,
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onBack = { currentScreen = WpScreen.Panorama },
                            onSearch = {
                                searchQuery = ""
                                currentScreen = WpScreen.Search
                            },
                            onNowPlaying = { currentScreen = WpScreen.NowPlaying },
                        )
                        val hasPivotHome = section == WpSection.YOUTUBE || section == WpSection.SPOTIFY || section == WpSection.SOUNDCLOUD
                        if (hasPivotHome) {
                            val pivotPagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
                            val pivotScope = rememberCoroutineScope()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(26.dp),
                            ) {
                                listOf("library", "home").forEachIndexed { idx, label ->
                                    val selected = pivotPagerState.currentPage == idx
                                    BasicText(
                                        text = label,
                                        style = baseStyle.copy(
                                            color = if (selected) fg else dim.copy(alpha = 0.55f),
                                            fontSize = 44.sp,
                                            fontWeight = FontWeight.Light,
                                            letterSpacing = (-1.0).sp,
                                        ),
                                        modifier = Modifier.clickable {
                                            pivotScope.launch { pivotPagerState.animateScrollToPage(idx) }
                                        },
                                    )
                                }
                            }
                            WpPullToRefreshBox(
                                isRefreshing = loadingSection,
                                onRefresh = { pivotScope.launch { loadSectionData(section, forceRefresh = true) } },
                                fg = fg,
                                accent = accent,
                                baseStyle = baseStyle,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                            HorizontalPager(
                                state = pivotPagerState,
                                modifier = Modifier.fillMaxSize(),
                            ) { page ->
                                if (page == 0) {
                                    if (loadingSection && tracks.isEmpty()) {
                                        Box(Modifier.fillMaxSize().padding(20.dp)) {
                                            BasicText("loading ${section.label}...", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                                        }
                                    } else if (tracks.isEmpty()) {
                                        Box(Modifier.fillMaxSize().padding(20.dp)) {
                                            BasicText("no tracks in ${section.label}", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                                        }
                                    } else {
                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(16.dp),
                                        ) {
                                            itemsIndexed(tracks) { idx, t ->
                                                WpHistoryRow(
                                                    title = t.title,
                                                    subtitle = t.artistDisplay,
                                                    badge = sourceBadge(t.id.sourceId.value),
                                                    artUri = t.artwork?.uri,
                                                    active = t.id.value == snapshot.item?.trackId?.value,
                                                    fg = fg,
                                                    dim = dim,
                                                    accent = accent,
                                                    baseStyle = baseStyle,
                                                    onClick = {
                                                        graph.catalog.remember(tracks)
                                                        controller.playContext(tracks.map { it.id }, idx, section.label)
                                                        currentScreen = WpScreen.NowPlaying
                                                    },
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    val scFallbackHome = remember(scStream, scCharts) {
                                        (scStream + scCharts).distinctBy { it.id }.map { it.toPodiumTrack() }
                                    }
                                    val homeTracks = when (section) {
                                        WpSection.YOUTUBE -> ytHomeTracks
                                        WpSection.SPOTIFY -> spHomeTracks
                                        WpSection.SOUNDCLOUD -> if (scHomeTracks.isNotEmpty()) scHomeTracks else scFallbackHome
                                        else -> emptyList()
                                    }
                                    val homeLoadingMore = when (section) {
                                        WpSection.YOUTUBE -> ytHomeLoadingMore
                                        WpSection.SPOTIFY -> spHomeLoadingMore
                                        WpSection.SOUNDCLOUD -> scHomeLoadingMore
                                        else -> false
                                    }
                                    if (loadingSection && homeTracks.isEmpty()) {
                                        Box(Modifier.fillMaxSize().padding(20.dp)) {
                                            BasicText("loading home...", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                                        }
                                    } else if (homeTracks.isEmpty()) {
                                        Box(Modifier.fillMaxSize().padding(20.dp)) {
                                            BasicText("no home tracks", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                                        }
                                    } else {
                                        WinPhoneMyMixTilesView(
                                            tracks = homeTracks,
                                            activeTrackId = snapshot.item?.trackId?.value,
                                            isPlaying = isPlaying,
                                            loadingMore = homeLoadingMore,
                                            fg = fg,
                                            dim = dim,
                                            accent = accent,
                                            tileColors = myMixColorArgbs.map { Color(it) },
                                            baseStyle = baseStyle,
                                            onPlayTrack = { idx ->
                                                graph.catalog.remember(homeTracks)
                                                controller.playContext(homeTracks.map { it.id }, idx, "${section.label} Home")
                                                currentScreen = WpScreen.NowPlaying
                                            },
                                            onLoadMore = {
                                                val queries = listOf("top hits", "trending", "chill", "pop", "hip hop", "electronic", "rock", "latin", "r&b", "acoustic")
                                                when (section) {
                                                    WpSection.YOUTUBE -> if (!ytHomeLoadingMore) {
                                                        ytHomeLoadingMore = true
                                                        val q = queries[ytHomeQueryIdx % queries.size]
                                                        ytHomeQueryIdx++
                                                        pivotScope.launch {
                                                            val res = (runCatching { graph.online.search(q, 0, 25).firstOrNull() }.getOrNull() as? Outcome.Success)?.value
                                                            val more = res?.tracks.orEmpty()
                                                            if (more.isNotEmpty()) {
                                                                ytHomeTracks = (ytHomeTracks + more).distinctBy { it.id }
                                                            }
                                                            ytHomeLoadingMore = false
                                                        }
                                                    }
                                                    WpSection.SPOTIFY -> if (!spHomeLoadingMore) {
                                                        spHomeLoadingMore = true
                                                        val q = queries[spHomeQueryIdx % queries.size]
                                                        spHomeQueryIdx++
                                                        pivotScope.launch {
                                                            val res = runCatching { graph.spotifyRepository.search(q, types = listOf("track")) }.getOrNull()
                                                            val more = res?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
                                                            if (more.isNotEmpty()) {
                                                                spHomeTracks = (spHomeTracks + more).distinctBy { it.id }
                                                            }
                                                            spHomeLoadingMore = false
                                                        }
                                                    }
                                                    WpSection.SOUNDCLOUD -> if (!scHomeLoadingMore) {
                                                        scHomeLoadingMore = true
                                                        val q = queries[scHomeQueryIdx % queries.size]
                                                        scHomeQueryIdx++
                                                        pivotScope.launch {
                                                            val base = if (scHomeTracks.isNotEmpty()) scHomeTracks else scFallbackHome
                                                            val res = runCatching { graph.soundcloudRepository.search(q) }.getOrDefault(emptyList())
                                                            val more = res.map { it.toPodiumTrack() }
                                                            if (more.isNotEmpty()) {
                                                                scHomeTracks = (base + more).distinctBy { it.id }
                                                            }
                                                            scHomeLoadingMore = false
                                                        }
                                                    }
                                                    else -> {}
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                            }
                        } else if (section == WpSection.RADIO) {
                            val stations = remember(favoriteRadios) { favoriteRadios.distinctBy { it.id } }
                            if (stations.isEmpty()) {
                                Box(Modifier.fillMaxSize().padding(20.dp)) {
                                    BasicText("no favorite radio stations yet", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                                }
                            } else {
                                val rTracks = remember(stations) { stations.map { it.toPodiumTrack() } }
                                WinPhoneMyMixTilesView(
                                    tracks = rTracks,
                                    activeTrackId = snapshot.item?.trackId?.value,
                                    isPlaying = isPlaying,
                                    loadingMore = false,
                                    fg = fg,
                                    dim = dim,
                                    accent = accent,
                                    tileColors = myMixColorArgbs.map { Color(it) },
                                    baseStyle = baseStyle,
                                    onPlayTrack = { idx ->
                                        graph.radioRepository.rememberStations(stations)
                                        graph.catalog.remember(rTracks)
                                        controller.playContext(rTracks.map { it.id }, idx, "FM Favorites")
                                        currentScreen = WpScreen.NowPlaying
                                    },
                                    onLoadMore = {},
                                )
                            }
                        } else if (loadingSection && tracks.isEmpty()) {
                            Box(Modifier.fillMaxSize().padding(20.dp)) {
                                BasicText("loading ${section.label}...", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                            }
                        } else if (tracks.isEmpty()) {
                            Box(Modifier.fillMaxSize().padding(20.dp)) {
                                BasicText("no tracks in ${section.label}", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                            }
                        } else if (section == WpSection.MY_MIX) {
                            WinPhoneMyMixTilesView(
                                tracks = tracks,
                                activeTrackId = snapshot.item?.trackId?.value,
                                isPlaying = isPlaying,
                                loadingMore = loadingMoreMyMix,
                                fg = fg,
                                dim = dim,
                                accent = accent,
                                tileColors = myMixColorArgbs.map { Color(it) },
                                baseStyle = baseStyle,
                                onPlayTrack = { idx ->
                                    graph.catalog.remember(tracks)
                                    controller.playContext(tracks.map { it.id }, idx, section.label)
                                    currentScreen = WpScreen.NowPlaying
                                },
                                onLoadMore = {
                                    if (!loadingMoreMyMix) {
                                        loadingMoreMyMix = true
                                        scope.launch {
                                            val queries = listOf(
                                                "top hits", "chill vibes", "new music", "arabic hits",
                                                "lofi beats", "pop mix", "acoustic", "electronic",
                                            )
                                            val q = queries[myMixPage % queries.size]
                                            myMixPage++
                                            val yt = (runCatching { graph.online.search(q, 0, 12).firstOrNull() }.getOrNull() as? Outcome.Success)?.value?.tracks.orEmpty()
                                            val sp = runCatching { graph.spotifyRepository.search(q, types = listOf("track")) }.getOrNull()
                                                ?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.take(10).map { it.toPodiumTrack() }
                                            val sc = runCatching { graph.soundcloudRepository.search(q) }.getOrDefault(emptyList())
                                                .take(10).map { it.toPodiumTrack() }
                                            val existingIds = myMixTracks.mapTo(HashSet()) { it.id.value }
                                            val extra = app.podium.mymix.interleaveTracks(yt, sp, sc).filter { it.id.value !in existingIds }
                                            if (extra.isNotEmpty()) {
                                                myMixTracks = myMixTracks + extra
                                            }
                                            loadingMoreMyMix = false
                                        }
                                    }
                                },
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(tracks, key = { idx, t -> "${t.id.value}_$idx" }) { idx, track ->
                                    WpHistoryRow(
                                        title = track.title,
                                        subtitle = track.artistDisplay.ifBlank { section.label },
                                        badge = sourceBadge(track.id.sourceId.value),
                                        artUri = track.artwork?.uri,
                                        active = track.id.value == snapshot.item?.trackId?.value,
                                        fg = fg,
                                        dim = dim,
                                        accent = accent,
                                        baseStyle = baseStyle,
                                        onClick = {
                                            graph.catalog.remember(tracks)
                                            controller.playContext(tracks.map { it.id }, idx, section.label)
                                            currentScreen = WpScreen.NowPlaying
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                WpScreen.Visualizer -> {
                    WinPhoneVisualizerScreen(
                        isPlaying = isPlaying,
                        presetIdx = visualizerPresetIdx,
                        title = snapshot.item?.title ?: "CHORT",
                        artist = snapshot.item?.artistDisplay ?: "",
                        accent = accent,
                        baseStyle = baseStyle,
                        onPickPreset = { visualizerPresetIdx = it },
                        onBack = { currentScreen = WpScreen.Panorama },
                    )
                }

                WpScreen.Queue -> {
                    Column(Modifier.fillMaxSize()) {
                        WpSubHeader(
                            subtitle = "now playing",
                            title = "up next",
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onBack = { currentScreen = WpScreen.NowPlaying },
                            onSearch = null,
                            onNowPlaying = null,
                        )
                        if (queue.entries.isEmpty()) {
                            Box(Modifier.fillMaxSize().padding(20.dp)) {
                                BasicText("queue is empty", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(queue.entries) { _, entry ->
                                    WpHistoryRow(
                                        title = entry.title,
                                        subtitle = entry.artistDisplay,
                                        badge = sourceBadge(entry.trackId.sourceId.value),
                                        artUri = entry.artworkUri,
                                        active = entry.uid == snapshot.item?.uid,
                                        fg = fg,
                                        dim = dim,
                                        accent = accent,
                                        baseStyle = baseStyle,
                                        onClick = {
                                            controller.skipTo(entry.uid)
                                            currentScreen = WpScreen.NowPlaying
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                WpScreen.Lyrics -> {
                    Column(Modifier.fillMaxSize()) {
                        WpSubHeader(
                            subtitle = "now playing",
                            title = "lyrics",
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onBack = { currentScreen = WpScreen.NowPlaying },
                            onSearch = null,
                            onNowPlaying = null,
                        )
                        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp)) {
                            WinPhoneLyricsView(
                                title = snapshot.item?.title ?: "",
                                loading = loadingLyrics,
                                result = lyricsResult,
                                positionMs = positionMs,
                                fg = fg,
                                dim = dim,
                                accent = accent,
                                baseStyle = baseStyle,
                                onSeek = { controller.seekTo(it) },
                            )
                        }
                    }
                }

                WpScreen.Search -> {
                    Column(Modifier.fillMaxSize()) {
                        WpSubHeader(
                            subtitle = "chortflow",
                            title = "search",
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onBack = { currentScreen = WpScreen.Panorama },
                            onSearch = null,
                            onNowPlaying = { currentScreen = WpScreen.NowPlaying },
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                                .background(if (isDark) Color(0xFFE5E7EB) else Color(0xFF1F232B))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = baseStyle.copy(
                                    fontSize = 16.sp,
                                    color = if (isDark) Color.Black else Color.White,
                                ),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    if (searchQuery.isEmpty()) {
                                        BasicText(
                                            "search local, youtube, spotify, soundcloud...",
                                            style = baseStyle.copy(fontSize = 14.sp, color = Color(0xFF6B7280)),
                                        )
                                    }
                                    inner()
                                },
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            listOf("all", "local", "youtube", "spotify", "soundcloud").forEach { sc ->
                                val sel = sc == searchScope
                                BasicText(
                                    text = sc,
                                    style = baseStyle.copy(
                                        fontSize = 14.sp,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Light,
                                        color = if (sel) accent else dim,
                                    ),
                                    modifier = Modifier.clickable { searchScope = sc },
                                )
                            }
                        }
                        // Search type filter row (song, artist, album, genre)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            listOf("song", "artist", "album", "genre").forEach { tp ->
                                val sel = tp == searchType
                                BasicText(
                                    text = tp,
                                    style = baseStyle.copy(
                                        fontSize = 14.sp,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Light,
                                        color = if (sel) fg else dim,
                                    ),
                                    modifier = Modifier.clickable { searchType = tp },
                                )
                            }
                        }
                        if (searching) {
                            BasicText("searching...", style = baseStyle.copy(color = dim, fontSize = 14.sp), modifier = Modifier.padding(18.dp))
                        } else if (searchType == "artist") {
                            val artistTiles = remember(searchResults, searchQuery) {
                                val q = searchQuery.trim()
                                searchResults
                                    .filter { it.artistDisplay.contains(q, ignoreCase = true) }
                                    .groupBy { it.artistDisplay.trim().lowercase(Locale.ROOT) to it.id.sourceId.value }
                                    .values
                                    .map { list ->
                                        val first = list.first()
                                        WpArtistResult(
                                            name = first.artistDisplay.ifBlank { "Unknown" },
                                            sourceId = first.id.sourceId.value,
                                            artworkUri = list.firstNotNullOfOrNull { it.artwork?.uri },
                                            tracks = list,
                                        )
                                    }
                            }
                            if (artistTiles.isEmpty() && searchQuery.trim().length >= 2) {
                                BasicText("no artists found", style = baseStyle.copy(color = dim, fontSize = 14.sp), modifier = Modifier.padding(18.dp))
                            } else {
                                WinPhoneArtistTilesView(
                                    artists = artistTiles,
                                    fg = fg,
                                    dim = dim,
                                    accent = accent,
                                    baseStyle = baseStyle,
                                    onSelectArtist = { art ->
                                        graph.catalog.remember(art.tracks)
                                        controller.playContext(art.tracks.map { it.id }, 0, art.name)
                                        currentScreen = WpScreen.NowPlaying
                                    },
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(searchResults, key = { idx, t -> "${t.id.value}_$idx" }) { idx, track ->
                                    WpHistoryRow(
                                        title = track.title,
                                        subtitle = track.artistDisplay,
                                        badge = sourceBadge(track.id.sourceId.value),
                                        artUri = track.artwork?.uri,
                                        active = track.id.value == snapshot.item?.trackId?.value,
                                        fg = fg,
                                        dim = dim,
                                        accent = accent,
                                        baseStyle = baseStyle,
                                        onClick = {
                                            graph.catalog.remember(searchResults)
                                            controller.playContext(searchResults.map { it.id }, idx, "Search")
                                            currentScreen = WpScreen.NowPlaying
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                WpScreen.Settings -> {
                    Column(Modifier.fillMaxSize()) {
                        WpSubHeader(
                            subtitle = "chortflow",
                            title = "settings",
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onBack = { currentScreen = WpScreen.Panorama },
                            onSearch = null,
                            onNowPlaying = null,
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            item {
                                WpSettingRow("accent color", "tap to choose from ${MetroAccents.size} metro colors", accent, dim, baseStyle) {
                                    currentScreen = WpScreen.AccentPicker
                                }
                            }
                            item {
                                val count = myMixColorArgbs.size
                                val sub = if (count == 0) "using accent color (tap to pick up to 5)" else "$count / 5 colors selected for my mix tiles"
                                WpSettingRow("my mix colors", sub, accent, dim, baseStyle) {
                                    currentScreen = WpScreen.MyMixColorsPicker
                                }
                            }
                            item {
                                WpSettingRow(
                                    "theme",
                                    if (isDark) "dark (tap to switch to light)" else "light (tap to switch to dark)",
                                    fg,
                                    dim,
                                    baseStyle,
                                ) {
                                    graph.deviceSettings.setWinPhoneDark(!isDark)
                                }
                            }
                            item {
                                WpSettingRow("visualizer", VisualizerPresets[visualizerPresetIdx], fg, dim, baseStyle) {
                                    currentScreen = WpScreen.Visualizer
                                }
                            }
                            item {
                                Spacer(Modifier.height(8.dp))
                                WpSettingRow("exit to chort", "return to classic CHORT mode", accent, dim, baseStyle) {
                                    graph.deviceSettings.setWinPhoneMode(false)
                                }
                            }
                        }
                    }
                }

                WpScreen.AccentPicker -> {
                    Column(Modifier.fillMaxSize()) {
                        WpSubHeader(
                            subtitle = "settings",
                            title = "accent",
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onBack = { currentScreen = WpScreen.Settings },
                            onSearch = null,
                            onNowPlaying = null,
                        )
                        WinPhoneAccentPicker(
                            currentArgb = accentArgb,
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onPick = { argb ->
                                graph.deviceSettings.setWinPhoneAccent(argb)
                                currentScreen = WpScreen.Settings
                            },
                        )
                    }
                }

                WpScreen.MyMixColorsPicker -> {
                    Column(Modifier.fillMaxSize()) {
                        WpSubHeader(
                            subtitle = "settings · ${myMixColorArgbs.size} / 5",
                            title = "my mix colors",
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onBack = { currentScreen = WpScreen.Settings },
                            onSearch = null,
                            onNowPlaying = null,
                        )
                        WinPhoneMultiColorPicker(
                            selectedArgbs = myMixColorArgbs,
                            maxCount = 5,
                            fg = fg,
                            dim = dim,
                            baseStyle = baseStyle,
                            onToggle = { argb ->
                                val next = if (argb in myMixColorArgbs) {
                                    myMixColorArgbs - argb
                                } else if (myMixColorArgbs.size < 5) {
                                    myMixColorArgbs + argb
                                } else {
                                    myMixColorArgbs.drop(1) + argb
                                }
                                myMixColorArgbs = next
                                wpPrefs.edit().putString("my_mix_colors", next.joinToString(",")).apply()
                            },
                        )
                    }
                }
            }
        }

        // Apple AirPods-style animated connection card (device drawing + Case / Left / Right charge)
        WpHeadphonesPopup(
            ui = hp,
            fg = fg,
            dim = dim,
            accent = accent,
            isDark = isDark,
            baseStyle = baseStyle,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = safeBotDp),
        )
    }
}

@Composable
private fun NostalgicNowPlayingScreen(
    snapshot: app.podium.player.api.PlaybackSnapshot,
    queue: app.podium.player.api.QueueView,
    isPlaying: Boolean,
    isLiked: Boolean,
    positionMs: Long,
    durationMs: Long,
    loadingLyrics: Boolean,
    lyricsResult: LyricsResult?,
    volFraction: Float,
    showVolumeBar: Boolean,
    hp: WpHeadphonesUi,
    isDark: Boolean,
    fg: Color,
    dim: Color,
    accent: Color,
    baseStyle: TextStyle,
    controller: PlaybackController,
    onBack: () -> Unit,
    onOpenHeadphones: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleVolume: () -> Unit,
    onSetVolume: (Float) -> Unit,
    onDismissVolume: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val npPagerState = rememberPagerState(initialPage = 0, pageCount = { 3 })
    val npTabs = remember { listOf("now playing", "lyrics", "list") }

    val title = snapshot.item?.title?.ifBlank { "No track playing" } ?: "No track playing"
    val artist = snapshot.item?.artistDisplay?.ifBlank { "chort music" } ?: "chort music"
    val srcLabel = sourceBadge(snapshot.item?.trackId?.sourceId?.value) ?: "local"
    val shuffleOn = snapshot.shuffleEnabled
    val repeatMode = snapshot.repeatMode

    var eqTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            eqTick = (eqTick + 1) % 30
            delay(140L)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                WpCircleIcon(size = 52.dp, ringColor = fg, borderWidth = 2.dp, onClick = onBack) {
                    WpBackChevron(fg, Modifier.size(20.dp))
                }
            }

            Spacer(Modifier.height(4.dp))
            WpPivotHeader(
                tabs = npTabs,
                pagerState = npPagerState,
                fg = fg,
                dim = dim,
                baseStyle = baseStyle,
                onSelectTab = { idx ->
                    scope.launch {
                        npPagerState.animateScrollToPage(
                            idx,
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
                        )
                    }
                },
            )

            HorizontalPager(
                state = npPagerState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                when (page) {
                    0 -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Top,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                BasicText(
                                    text = title,
                                    style = baseStyle.copy(
                                        fontSize = 29.sp,
                                        fontWeight = FontWeight.Light,
                                        color = fg,
                                        lineHeight = 33.sp,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                BasicText(
                                    text = artist,
                                    style = baseStyle.copy(
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Light,
                                        color = fg,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                BasicText(
                                    text = srcLabel.lowercase(Locale.ROOT),
                                    style = baseStyle.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Light,
                                        color = fg,
                                    ),
                                    maxLines = 1,
                                )
                            }

                            val sideBtnSize = if (hp.available) 48.dp else 52.dp
                            val sideBtnGap = if (hp.available) 7.dp else 12.dp
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 28.dp, bottom = 22.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .background(Color(0xFF151820)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val artUri = snapshot.item?.artworkUri
                                        if (!artUri.isNullOrBlank()) {
                                            ArtworkImage(artUri, 300.dp, title, Modifier.fillMaxSize(), corner = 0.dp)
                                        } else {
                                            BasicText("♫", style = baseStyle.copy(fontSize = 60.sp, color = accent))
                                        }
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(8.dp)
                                                .height(14.dp),
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            verticalAlignment = Alignment.Bottom,
                                        ) {
                                            val heights = if (isPlaying) {
                                                listOf(
                                                    0.35f + 0.65f * abs(sin(eqTick * 0.5f)),
                                                    0.35f + 0.65f * abs(sin(eqTick * 0.5f + 1.4f)),
                                                    0.35f + 0.65f * abs(sin(eqTick * 0.5f + 2.7f)),
                                                )
                                            } else listOf(0.25f, 0.25f, 0.25f)
                                            heights.forEach { hf ->
                                                Box(Modifier.width(3.dp).height((14f * hf).dp).background(accent))
                                            }
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.width(54.dp),
                                        verticalArrangement = Arrangement.spacedBy(sideBtnGap),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        WpCircleIcon(
                                            size = sideBtnSize,
                                            ringColor = if (shuffleOn) accent else fg,
                                            borderWidth = 2.dp,
                                            onClick = { controller.setShuffle(!shuffleOn) },
                                        ) {
                                            WpShuffleIcon(if (shuffleOn) accent else fg, Modifier.size(19.dp))
                                        }
                                        WpCircleIcon(
                                            size = sideBtnSize,
                                            ringColor = if (repeatMode != RepeatMode.OFF) accent else fg,
                                            borderWidth = 2.dp,
                                            onClick = {
                                                val next = when (repeatMode) {
                                                    RepeatMode.OFF -> RepeatMode.ALL
                                                    RepeatMode.ALL -> RepeatMode.ONE
                                                    RepeatMode.ONE -> RepeatMode.OFF
                                                }
                                                controller.setRepeat(next)
                                            },
                                        ) {
                                            WpRepeatIcon(if (repeatMode != RepeatMode.OFF) accent else fg, repeatMode == RepeatMode.ONE, Modifier.size(19.dp))
                                        }
                                        WpCircleIcon(
                                            size = sideBtnSize,
                                            ringColor = fg,
                                            borderWidth = 2.dp,
                                            onClick = onToggleLike,
                                        ) {
                                            WpHeartIcon(color = fg, filled = isLiked, modifier = Modifier.size(21.dp))
                                        }
                                        WpCircleIcon(
                                            size = sideBtnSize,
                                            ringColor = if (showVolumeBar) accent else fg,
                                            borderWidth = 2.dp,
                                            onClick = onToggleVolume,
                                        ) {
                                            WpVolumeIcon(if (showVolumeBar) accent else fg, Modifier.size(20.dp))
                                        }
                                        if (hp.available) {
                                            WpCircleIcon(
                                                size = sideBtnSize,
                                                ringColor = accent,
                                                borderWidth = 2.dp,
                                                onClick = onOpenHeadphones,
                                            ) {
                                                WpConnectedHeadphoneBadge(hp, fg, dim, accent, isDark, baseStyle)
                                            }
                                        }
                                    }
                                }

                                if (showVolumeBar) {
                                    val vol30 = (volFraction * 30f).roundToInt().coerceIn(0, 30)
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(bottom = if (hp.available) 110.dp else 58.dp)
                                            .width(54.dp)
                                            .background(if (isDark) Color(0xF5141414) else Color(0xF5EFEFEF))
                                            .border(1.5.dp, fg.copy(alpha = 0.65f))
                                            .padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        BasicText(
                                            text = String.format(Locale.ROOT, "%02d", vol30),
                                            style = baseStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = fg),
                                        )
                                        Canvas(
                                            modifier = Modifier
                                                .width(34.dp)
                                                .height(144.dp)
                                                .pointerInput(Unit) {
                                                    detectTapGestures { offset ->
                                                        val f = 1f - (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                        onSetVolume(f)
                                                    }
                                                }
                                                .pointerInput(Unit) {
                                                    detectVerticalDragGestures { change, _ ->
                                                        change.consume()
                                                        val f = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                        onSetVolume(f)
                                                    }
                                                },
                                        ) {
                                            val cx = size.width / 2f
                                            val f = volFraction.coerceIn(0f, 1f)
                                            val thumbW = 20.dp.toPx()
                                            val thumbH = 7.dp.toPx()
                                            val y = (1f - f) * (size.height - thumbH) + thumbH / 2f
                                            drawLine(fg.copy(alpha = 0.25f), Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 4.dp.toPx())
                                            drawLine(accent, Offset(cx, y), Offset(cx, size.height), strokeWidth = 4.dp.toPx())
                                            drawRect(fg, Offset(cx - thumbW / 2f, y - thumbH / 2f), Size(thumbW, thumbH))
                                        }
                                    }
                                }
                            }

                            val frac = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(26.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(18.dp)
                                            .pointerInput(durationMs) {
                                                detectTapGestures { offset ->
                                                    if (durationMs > 0L) {
                                                        val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                        controller.seekTo((f * durationMs).toLong())
                                                    }
                                                }
                                            }
                                            .pointerInput(durationMs) {
                                                detectHorizontalDragGestures { change, _ ->
                                                    change.consume()
                                                    if (durationMs > 0L) {
                                                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                        controller.seekTo((f * durationMs).toLong())
                                                    }
                                                }
                                            },
                                    ) {
                                        val cy = size.height / 2f
                                        drawLine(fg.copy(alpha = 0.25f), Offset(0f, cy), Offset(size.width, cy), strokeWidth = 2.dp.toPx())
                                        drawLine(fg, Offset(0f, cy), Offset(size.width * frac, cy), strokeWidth = 2.5.dp.toPx())
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        BasicText(formatWpTime(positionMs), style = baseStyle.copy(fontSize = 11.sp, color = dim))
                                        BasicText(
                                            text = if (durationMs > 0L) formatWpTime(durationMs) else "LIVE",
                                            style = baseStyle.copy(fontSize = 11.sp, color = dim),
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    WpCircleIcon(size = 52.dp, ringColor = fg, borderWidth = 2.dp, onClick = { controller.previous() }) {
                                        Canvas(Modifier.size(22.dp)) {
                                            val w = size.width; val h = size.height
                                            drawRect(fg, Offset(w * 0.08f, h * 0.22f), Size(w * 0.11f, h * 0.56f))
                                            val p1 = Path().apply {
                                                moveTo(w * 0.53f, h * 0.22f); lineTo(w * 0.21f, h * 0.50f); lineTo(w * 0.53f, h * 0.78f); close()
                                            }
                                            val p2 = Path().apply {
                                                moveTo(w * 0.90f, h * 0.22f); lineTo(w * 0.56f, h * 0.50f); lineTo(w * 0.90f, h * 0.78f); close()
                                            }
                                            drawPath(p1, fg); drawPath(p2, fg)
                                        }
                                    }
                                    WpCircleIcon(size = 64.dp, ringColor = fg, borderWidth = 2.2.dp, onClick = { controller.togglePlayPause() }) {
                                        Canvas(Modifier.size(22.dp)) {
                                            val w = size.width; val h = size.height
                                            if (isPlaying) {
                                                drawRect(fg, Offset(w * 0.22f, h * 0.18f), Size(w * 0.18f, h * 0.64f))
                                                drawRect(fg, Offset(w * 0.60f, h * 0.18f), Size(w * 0.18f, h * 0.64f))
                                            } else {
                                                val p = Path().apply {
                                                    moveTo(w * 0.28f, h * 0.16f); lineTo(w * 0.84f, h * 0.50f); lineTo(w * 0.28f, h * 0.84f); close()
                                                }
                                                drawPath(p, fg)
                                            }
                                        }
                                    }
                                    WpCircleIcon(size = 52.dp, ringColor = fg, borderWidth = 2.dp, onClick = { controller.next() }) {
                                        Canvas(Modifier.size(22.dp)) {
                                            val w = size.width; val h = size.height
                                            val p1 = Path().apply {
                                                moveTo(w * 0.10f, h * 0.22f); lineTo(w * 0.44f, h * 0.50f); lineTo(w * 0.10f, h * 0.78f); close()
                                            }
                                            val p2 = Path().apply {
                                                moveTo(w * 0.47f, h * 0.22f); lineTo(w * 0.79f, h * 0.50f); lineTo(w * 0.47f, h * 0.78f); close()
                                            }
                                            drawPath(p1, fg); drawPath(p2, fg)
                                            drawRect(fg, Offset(w * 0.81f, h * 0.22f), Size(w * 0.11f, h * 0.56f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        WinPhoneLyricsView(
                            title = title,
                            loading = loadingLyrics,
                            result = lyricsResult,
                            positionMs = positionMs,
                            fg = fg,
                            dim = dim,
                            accent = accent,
                            baseStyle = baseStyle,
                            onSeek = { controller.seekTo(it) },
                        )
                    }
                    else -> {
                        if (queue.entries.isEmpty()) {
                            Box(Modifier.fillMaxSize().padding(top = 20.dp)) {
                                BasicText("queue is empty", style = baseStyle.copy(color = dim, fontSize = 15.sp))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(queue.entries) { _, entry ->
                                    WpHistoryRow(
                                        title = entry.title,
                                        subtitle = entry.artistDisplay,
                                        badge = sourceBadge(entry.trackId.sourceId.value),
                                        artUri = entry.artworkUri,
                                        active = entry.uid == snapshot.item?.uid,
                                        fg = fg,
                                        dim = dim,
                                        accent = accent,
                                        baseStyle = baseStyle,
                                        onClick = {
                                            controller.skipTo(entry.uid)
                                            scope.launch { npPagerState.animateScrollToPage(0) }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WpHeartIcon(color: Color, filled: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val path = Path().apply {
            moveTo(w * 0.50f, h * 0.84f)
            cubicTo(w * 0.15f, h * 0.58f, w * 0.04f, h * 0.34f, w * 0.22f, h * 0.18f)
            cubicTo(w * 0.35f, h * 0.07f, w * 0.48f, h * 0.18f, w * 0.50f, h * 0.28f)
            cubicTo(w * 0.52f, h * 0.18f, w * 0.65f, h * 0.07f, w * 0.78f, h * 0.18f)
            cubicTo(w * 0.96f, h * 0.34f, w * 0.85f, h * 0.58f, w * 0.50f, h * 0.84f)
            close()
        }
        if (filled) drawPath(path, color)
        else drawPath(path, color, style = Stroke(width = 1.9.dp.toPx()))
    }
}

@Composable
private fun WpShuffleIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val sw = 1.9.dp.toPx()
        drawLine(color, Offset(w * 0.12f, h * 0.28f), Offset(w * 0.42f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.42f, h * 0.28f), Offset(w * 0.58f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.58f, h * 0.72f), Offset(w * 0.88f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.12f, h * 0.72f), Offset(w * 0.42f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.42f, h * 0.72f), Offset(w * 0.58f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.58f, h * 0.28f), Offset(w * 0.88f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun WpRepeatIcon(color: Color, isOne: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val sw = 1.9.dp.toPx()
        drawArc(
            color = color,
            startAngle = -35f,
            sweepAngle = 290f,
            useCenter = false,
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        if (isOne) {
            drawCircle(color, radius = size.minDimension * 0.14f, center = Offset(size.width / 2f, size.height / 2f))
        }
    }
}

@Composable
private fun WpVolumeIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val speaker = Path().apply {
            moveTo(w * 0.14f, h * 0.38f)
            lineTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.56f, h * 0.18f)
            lineTo(w * 0.56f, h * 0.82f)
            lineTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.14f, h * 0.62f)
            close()
        }
        drawPath(speaker, color)
        val sw = 1.8.dp.toPx()
        drawArc(color, -45f, 90f, false, topLeft = Offset(w * 0.46f, h * 0.30f), size = Size(w * 0.26f, h * 0.40f), style = Stroke(sw, cap = StrokeCap.Round))
        drawArc(color, -50f, 100f, false, topLeft = Offset(w * 0.54f, h * 0.18f), size = Size(w * 0.38f, h * 0.64f), style = Stroke(sw, cap = StrokeCap.Round))
    }
}

@Composable
private fun WinPhoneVisualizerScreen(
    isPlaying: Boolean,
    presetIdx: Int,
    title: String,
    artist: String,
    accent: Color,
    baseStyle: TextStyle,
    onPickPreset: (Int) -> Unit,
    onBack: () -> Unit,
) {
    var phase by remember { mutableFloatStateOf(0f) }
    var showPresets by remember { mutableStateOf(false) }

    LaunchedEffect(isPlaying) {
        while (true) {
            phase += if (isPlaying) 0.09f else 0.015f
            delay(30L)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            when (presetIdx) {
                0 -> {
                    val bars = 32
                    val bw = w / bars
                    for (i in 0 until bars) {
                        val amp = 0.12f + 0.72f * abs(sin(phase + i * 0.38f) * cos(phase * 0.6f + i * 0.15f))
                        val bh = h * 0.55f * amp
                        drawRect(accent.copy(alpha = 0.88f), Offset(i * bw + 2f, h - bh), Size(bw - 4f, bh))
                    }
                }
                1 -> {
                    for (r in 1..6) {
                        val rad = (r * 38f + (phase * 45f) % 240f)
                        drawCircle(accent.copy(alpha = (1f - rad / (w * 0.7f)).coerceIn(0f, 0.7f)), radius = rad, center = Offset(cx, cy), style = Stroke(3.dp.toPx()))
                    }
                }
                2 -> {
                    val path = Path()
                    val steps = 72
                    for (i in 0..steps) {
                        val x = w * i / steps
                        val y = cy + sin(phase * 1.4f + i * 0.18f) * h * 0.18f * cos(phase * 0.4f + i * 0.06f)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, accent, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))
                }
                3 -> {
                    val cols = 12
                    val rows = 18
                    val cw = w / cols
                    val ch = h / rows
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val v = abs(sin(phase + r * 0.4f + c * 0.3f))
                            if (v > 0.42f) {
                                drawRect(accent.copy(alpha = v * 0.8f), Offset(c * cw + 3f, r * ch + 3f), Size(cw - 6f, ch - 6f))
                            }
                        }
                    }
                }
                else -> {
                    for (i in 0 until 24) {
                        val angle = phase * 0.5f + i * (PI / 12.0)
                        val dist = 40f + 220f * abs(sin(phase * 0.7f + i * 0.5f))
                        val x = cx + (dist * cos(angle)).toFloat()
                        val y = cy + (dist * sin(angle)).toFloat()
                        drawCircle(accent.copy(alpha = 0.78f), radius = 6.dp.toPx(), center = Offset(x, y))
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.clickable(onClick = onBack),
            ) {
                WpCircleIcon(size = 52.dp, ringColor = Color.White, borderWidth = 2.dp, onClick = onBack) {
                    WpBackChevron(Color.White, Modifier.size(20.dp))
                }
                BasicText("visualizer", style = baseStyle.copy(fontSize = 15.sp, color = Color.White))
            }
            BasicText(
                text = "PRESETS",
                style = baseStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accent),
                modifier = Modifier
                    .clickable { showPresets = !showPresets }
                    .padding(6.dp),
            )
        }

        if (showPresets) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.86f))
                    .padding(horizontal = 20.dp, vertical = 60.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                BasicText("presets", style = baseStyle.copy(fontSize = 32.sp, fontWeight = FontWeight.Light, color = Color.White))
                VisualizerPresets.forEachIndexed { idx, name ->
                    BasicText(
                        text = name,
                        style = baseStyle.copy(
                            fontSize = 18.sp,
                            fontWeight = if (idx == presetIdx) FontWeight.SemiBold else FontWeight.Light,
                            color = if (idx == presetIdx) accent else Color.White,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPickPreset(idx)
                                showPresets = false
                            }
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(20.dp),
        ) {
            BasicText(title, style = baseStyle.copy(fontSize = 24.sp, fontWeight = FontWeight.Light, color = Color.White), maxLines = 1)
            if (artist.isNotBlank()) {
                BasicText(artist, style = baseStyle.copy(fontSize = 14.sp, color = accent), maxLines = 1)
            }
        }
    }
}

@Composable
private fun WpPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    fg: Color,
    accent: Color,
    baseStyle: TextStyle,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var pullPx by remember { mutableStateOf(0f) }
    val thresholdPx = 140f
    val nestedConnection = remember(isRefreshing) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (pullPx > 0f && available.y < 0f) {
                    val consumed = available.y.coerceAtLeast(-pullPx)
                    pullPx = (pullPx + consumed).coerceAtLeast(0f)
                    return androidx.compose.ui.geometry.Offset(0f, consumed)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (!isRefreshing && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y > 0f) {
                    pullPx = (pullPx + available.y * 0.5f).coerceAtMost(thresholdPx * 1.4f)
                    return androidx.compose.ui.geometry.Offset(0f, available.y)
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }

            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                if (pullPx >= thresholdPx && !isRefreshing) {
                    onRefresh()
                }
                pullPx = 0f
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }
    Box(
        modifier = modifier.nestedScroll(nestedConnection),
    ) {
        content()
        if (isRefreshing || pullPx > 12f) {
            val label = when {
                isRefreshing -> "refreshing..."
                pullPx >= thresholdPx -> "release to refresh"
                else -> "pull down to refresh"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .background(accent.copy(alpha = 0.92f))
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                BasicText(
                    text = label,
                    style = baseStyle.copy(color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun WpSubHeader(
    subtitle: String,
    title: String,
    fg: Color,
    dim: Color,
    baseStyle: TextStyle,
    onBack: () -> Unit,
    onSearch: (() -> Unit)?,
    onNowPlaying: (() -> Unit)?,
    sourceIcon: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.clickable(onClick = onBack),
            ) {
                WpCircleIcon(size = 52.dp, ringColor = fg, borderWidth = 2.dp, onClick = onBack) {
                    WpBackChevron(fg, Modifier.size(20.dp))
                }
                if (sourceIcon != null) {
                    WpSourceMonoIcon(sourceId = sourceIcon, color = fg, modifier = Modifier.size(28.dp))
                } else if (subtitle.isNotBlank() && subtitle != "chortflow") {
                    BasicText(subtitle, style = baseStyle.copy(fontSize = 14.sp, color = dim))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (onNowPlaying != null) {
                    WpCircleIcon(size = 52.dp, ringColor = fg, borderWidth = 2.dp, onClick = onNowPlaying) {
                        BasicText("♫", style = baseStyle.copy(fontSize = 20.sp, color = fg))
                    }
                }
                if (onSearch != null) {
                    WpCircleIcon(size = 52.dp, ringColor = fg, borderWidth = 2.dp, onClick = onSearch) {
                        WpSearchIcon(fg, Modifier.size(21.dp))
                    }
                }
            }
        }
        if (sourceIcon == null) {
            BasicText(
                text = title,
                style = baseStyle.copy(fontSize = 36.sp, fontWeight = FontWeight.Light, color = fg, letterSpacing = (-0.8).sp),
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun WpMenuItem(
    label: String,
    color: Color,
    baseStyle: TextStyle,
    onClick: () -> Unit,
) {
    BasicText(
        text = label,
        style = baseStyle.copy(
            fontSize = 28.sp,
            fontWeight = FontWeight.Light,
            color = color,
            letterSpacing = (-0.5).sp,
        ),
        maxLines = 1,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
    )
}

@Composable
private fun WpSettingRow(
    title: String,
    subtitle: String,
    titleColor: Color,
    dim: Color,
    baseStyle: TextStyle,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(title, style = baseStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Light, color = titleColor))
        BasicText(subtitle, style = baseStyle.copy(fontSize = 13.sp, color = dim))
    }
}

@Composable
private fun WpHistoryRow(
    title: String,
    subtitle: String,
    badge: String?,
    artUri: String?,
    active: Boolean,
    fg: Color,
    dim: Color,
    accent: Color,
    baseStyle: TextStyle,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .background(if (active) accent else Color(0xFF1F232B)),
            contentAlignment = Alignment.Center,
        ) {
            if (!artUri.isNullOrBlank()) {
                ArtworkImage(artUri, 64.dp, title, Modifier.fillMaxSize(), corner = 0.dp)
            } else {
                BasicText("♫", style = baseStyle.copy(fontSize = 20.sp, color = Color.White))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = title,
                style = baseStyle.copy(
                    fontSize = 17.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) accent else fg,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(subtitle.takeIf { it.isNotBlank() }, badge).joinToString(" · ")
            BasicText(
                text = meta,
                style = baseStyle.copy(fontSize = 12.sp, color = dim),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WpCircleIcon(
    size: Dp,
    ringColor: Color,
    borderWidth: Dp = 1.6.dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .border(borderWidth, ringColor, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun WpBackChevron(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val p = Path().apply {
            moveTo(w * 0.68f, h * 0.14f)
            lineTo(w * 0.24f, h * 0.50f)
            lineTo(w * 0.68f, h * 0.86f)
        }
        drawPath(p, color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun WpSearchIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawCircle(color, radius = w * 0.30f, center = Offset(w * 0.42f, h * 0.42f), style = Stroke(width = 1.9.dp.toPx()))
        drawLine(color, Offset(w * 0.64f, h * 0.64f), Offset(w * 0.88f, h * 0.88f), strokeWidth = 2.0.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
private fun WpQueueIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val sw = 1.8.dp.toPx()
        drawLine(color, Offset(w * 0.16f, h * 0.28f), Offset(w * 0.84f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.16f, h * 0.72f), Offset(w * 0.84f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun WinPhoneAccentPicker(
    currentArgb: Int,
    fg: Color,
    dim: Color,
    baseStyle: TextStyle,
    onPick: (Int) -> Unit,
) {
    val rows = remember { MetroAccents.chunked(3) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(rows) { _, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { (name, argb) ->
                    val selected = argb == currentArgb
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .background(Color(argb))
                            .then(if (selected) Modifier.border(3.dp, fg) else Modifier)
                            .clickable { onPick(argb) }
                            .padding(8.dp),
                        contentAlignment = Alignment.BottomStart,
                    ) {
                        BasicText(
                            text = name.lowercase(Locale.ROOT),
                            style = baseStyle.copy(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun WinPhoneMultiColorPicker(
    selectedArgbs: List<Int>,
    maxCount: Int,
    fg: Color,
    dim: Color,
    baseStyle: TextStyle,
    onToggle: (Int) -> Unit,
) {
    val rows = remember { MetroAccents.chunked(3) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            BasicText(
                text = "pick up to $maxCount colors (${selectedArgbs.size}/$maxCount)",
                style = baseStyle.copy(color = dim, fontSize = 14.sp),
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        itemsIndexed(rows) { _, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { (name, argb) ->
                    val idx = selectedArgbs.indexOf(argb)
                    val selected = idx >= 0
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(64.dp)
                            .background(Color(argb))
                            .then(if (selected) Modifier.border(3.dp, fg) else Modifier)
                            .clickable { onToggle(argb) }
                            .padding(8.dp),
                    ) {
                        if (selected) {
                            BasicText(
                                text = "${idx + 1}",
                                style = baseStyle.copy(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.align(Alignment.TopEnd),
                            )
                        }
                        BasicText(
                            text = name.lowercase(Locale.ROOT),
                            style = baseStyle.copy(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.align(Alignment.BottomStart),
                        )
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun WinPhoneLyricsView(
    title: String,
    loading: Boolean,
    result: LyricsResult?,
    positionMs: Long,
    fg: Color,
    dim: Color,
    accent: Color,
    baseStyle: TextStyle,
    onSeek: (Long) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("winphone", Context.MODE_PRIVATE) }
    var cloudMode by remember { mutableStateOf(prefs.getBoolean("lyrics_cloud", false)) }
    val listState = rememberLazyListState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = title,
                style = baseStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = accent),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(false to "list", true to "cloud").forEach { (isCloud, label) ->
                    val active = cloudMode == isCloud
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable {
                                cloudMode = isCloud
                                prefs.edit().putBoolean("lyrics_cloud", isCloud).apply()
                            }
                            .padding(vertical = 2.dp),
                    ) {
                        BasicText(
                            text = label,
                            style = baseStyle.copy(
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Light,
                                color = if (active) fg else dim,
                            ),
                        )
                        Box(
                            Modifier
                                .padding(top = 2.dp)
                                .width(28.dp)
                                .height(2.dp)
                                .background(if (active) accent else Color.Transparent),
                        )
                    }
                }
            }
        }
        if (loading) {
            BasicText("loading lyrics...", style = baseStyle.copy(color = dim, fontSize = 15.sp))
            return
        }
        when (val res = result) {
            is LyricsResult.Found -> when (val lyr = res.lyrics) {
                Lyrics.Instrumental -> BasicText("instrumental", style = baseStyle.copy(color = dim, fontSize = 16.sp))
                else -> if (cloudMode) {
                    WinPhoneCloudLyricsView(
                        lyrics = lyr,
                        positionMs = positionMs,
                        fg = fg,
                        dim = dim,
                        accent = accent,
                        baseStyle = baseStyle,
                        onSeek = onSeek,
                    )
                } else when (lyr) {
                    Lyrics.Instrumental -> Unit
                    is Lyrics.Plain -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(lyr.lines) { _, line ->
                            BasicText(line, style = baseStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Light, color = fg))
                        }
                    }
                    is Lyrics.Synced -> {
                        val activeIdx = lyr.lines.indexOfLast { it.startMs <= positionMs }
                        LaunchedEffect(activeIdx) {
                            if (activeIdx >= 0) {
                                runCatching { listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0)) }
                            }
                        }
                        LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(lyr.lines) { idx, line ->
                                if (line.text.isBlank()) return@itemsIndexed
                                val isCurr = idx == activeIdx
                                BasicText(
                                    text = line.text,
                                    style = baseStyle.copy(
                                        fontSize = if (isCurr) 22.sp else 17.sp,
                                        fontWeight = if (isCurr) FontWeight.SemiBold else FontWeight.Light,
                                        color = if (isCurr) accent else dim,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSeek(line.startMs) },
                                )
                            }
                        }
                    }
                }
            }
            LyricsResult.NeedsConsent -> BasicText("enable online lyrics in Settings", style = baseStyle.copy(color = dim, fontSize = 15.sp))
            else -> BasicText("no lyrics available", style = baseStyle.copy(color = dim, fontSize = 15.sp))
        }
    }
}

@Composable
private fun WpPivotHeader(
    tabs: List<String>,
    pagerState: PagerState,
    fg: Color,
    dim: Color,
    baseStyle: TextStyle,
    onSelectTab: (Int) -> Unit,
) {
    val tabMetrics = remember(tabs) { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val pagePos = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, (tabs.lastIndex).toFloat())
    val headerScroll = rememberScrollState()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds(),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(headerScroll, enabled = false)
                .graphicsLayer {
                    val pos = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                        .coerceIn(0f, (tabs.lastIndex).toFloat())
                    val lower = pos.toInt().coerceIn(0, tabs.lastIndex)
                    val upper = (lower + 1).coerceIn(0, tabs.lastIndex)
                    val frac = (pos - lower).coerceIn(0f, 1f)
                    val x0 = tabMetrics[lower]?.first ?: 0f
                    val x1 = tabMetrics[upper]?.first ?: x0
                    translationX = -(x0 + (x1 - x0) * frac)
                },
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            tabs.forEachIndexed { idx, tabTitle ->
                val focus = (1f - abs(pagePos - idx)).coerceIn(0f, 1f)
                val tabColor = lerpColor(dim.copy(alpha = 0.38f), fg, focus)
                BasicText(
                    text = tabTitle,
                    style = baseStyle.copy(
                        fontSize = 52.sp,
                        lineHeight = 56.sp,
                        fontWeight = FontWeight.Light,
                        color = tabColor,
                        letterSpacing = (-1.6).sp,
                    ),
                    maxLines = 1,
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            tabMetrics[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                        }
                        .clickable { onSelectTab(idx) },
                )
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Canvas(modifier = Modifier.fillMaxWidth().height(3.dp)) {
        val railH = 1.dp.toPx()
        drawRect(
            color = fg.copy(alpha = 0.20f),
            topLeft = Offset(0f, size.height - railH),
            size = Size(size.width, railH),
        )
        val pos = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
            .coerceIn(0f, (tabs.lastIndex).toFloat())
        val lower = pos.toInt().coerceIn(0, tabs.lastIndex)
        val upper = (lower + 1).coerceIn(0, tabs.lastIndex)
        val frac = (pos - lower).coerceIn(0f, 1f)
        val w0 = tabMetrics[lower]?.second ?: 0f
        val w1 = tabMetrics[upper]?.second ?: w0
        val w = w0 + (w1 - w0) * frac
        if (w > 0f) {
            drawRect(
                color = fg,
                topLeft = Offset(0f, 0f),
                size = Size(w.coerceAtMost(size.width), size.height),
            )
        }
    }
}

private fun sourceBadge(sourceId: String?): String? = when (sourceId) {
    "ytmusic" -> "YOUTUBE"
    "spotify" -> "SPOTIFY"
    "soundcloud" -> "SOUNDCLOUD"
    "radio" -> "RADIO LIVE"
    "local" -> null
    else -> null
}

private fun formatWpTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.ROOT, "%d:%02d", m, s)
}
