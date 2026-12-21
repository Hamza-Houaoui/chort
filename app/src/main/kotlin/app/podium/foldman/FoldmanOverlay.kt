package app.podium.foldman

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.AppGraph
import app.podium.core.common.Outcome
import app.podium.core.designsystem.shell.rememberPhysicalRotation
import app.podium.core.model.Track
import app.podium.feature.library.LibraryState
import app.podium.player.api.PlayIntent
import app.podium.player.api.PlaybackController
import app.podium.player.api.PlaybackStatus
import app.podium.radio.RadioCategory
import app.podium.spotify.toPodiumTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full-screen Cassette Walkman & Studio Deck mode (ported & adapted from Foldman, Apache 2.0):
 * - Portrait: Upright portable Walkman (`CoverWalkman`) edge-to-edge with silver side strip & latching piano keys.
 * - Landscape (±90° physical rotation), wide/unfolded foldable screens, or `DECK` toggle:
 *   Horizontal Hi-Fi Studio Deck (`DeckBand`) with twin analog VU needle meters & 3-drum `000` tape counter.
 * - Tape Shelf (`TAPES` / Eject): 6 coloured cassette spines mapped to CHORT's music sources + 5 body finishes.
 */
@Composable
fun FoldmanFullScreenOverlay(
    graph: AppGraph,
    controller: PlaybackController,
) {
    val enabled by graph.deviceSettings.foldmanMode.collectAsStateWithLifecycle()
    if (!enabled) return

    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val finishId by graph.deviceSettings.foldmanFinish.collectAsStateWithLifecycle()
    val finish = remember(finishId) { WalkmanFinish.fromId(finishId) }
    val keySounds by graph.deviceSettings.foldmanClicks.collectAsStateWithLifecycle()
    val haptics by graph.deviceSettings.foldmanHaptics.collectAsStateWithLifecycle()
    val immersive by graph.deviceSettings.immersive.collectAsStateWithLifecycle()

    val snapshot by controller.snapshot.collectAsStateWithLifecycle()
    val queue by controller.queue.collectAsStateWithLifecycle()
    val volState by graph.volume.state.collectAsStateWithLifecycle()

    val sounds = remember { MechSounds() }
    DisposableEffect(sounds) { onDispose { sounds.release() } }

    var activeTape by remember { mutableStateOf(inferTapeSource(snapshot.item?.trackId?.sourceId?.value)) }
    var shelfOpen by remember { mutableStateOf(false) }
    var manualDeckMode by remember { mutableStateOf(false) }

    // Mechanical STOP vs PAUSE latch + 12x FF/REW winding state
    var stoppedLatch by remember { mutableStateOf(snapshot.item == null) }
    var windingDir by remember { mutableIntStateOf(0) } // -1 = REW, +1 = FF, 0 = normal
    var positionMs by remember { mutableLongStateOf(0L) }

    // Sync tape shell colour when a new track starts from another source
    LaunchedEffect(snapshot.item?.trackId) {
        val item = snapshot.item
        if (item != null) {
            activeTape = inferTapeSource(item.trackId.sourceId.value, activeTape)
        }
    }

    val isEnginePlaying = snapshot.status is PlaybackStatus.Playing || snapshot.intent == PlayIntent.PLAY
    LaunchedEffect(isEnginePlaying) {
        if (isEnginePlaying) {
            stoppedLatch = false
        }
    }

    // Artwork & dynamic cassette paper/stripe palette
    var artworkBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var labelPalette by remember { mutableStateOf(LabelPalette.Default) }
    val artUri = snapshot.item?.artworkUri

    LaunchedEffect(artUri) {
        if (artUri.isNullOrBlank()) {
            artworkBitmap = null
            labelPalette = LabelPalette.Default
        } else {
            val loaded = graph.artworkLoader.peek(artUri, 512) ?: graph.artworkLoader.load(artUri, 512)
            artworkBitmap = loaded
            labelPalette = runCatching { LabelPalette.fromBitmap(loaded?.asAndroidBitmap()) }.getOrDefault(LabelPalette.Default)
        }
    }

    val durationMs = (snapshot.item?.durationMs ?: 0L).coerceAtLeast(0L)

    // Position ticker + 12x mechanical FF/REW tape winding
    LaunchedEffect(windingDir, snapshot.item?.uid, durationMs) {
        if (windingDir == 0) {
            while (true) {
                positionMs = controller.positionMs().coerceAtLeast(0L)
                delay(120L)
            }
        } else {
            var virtualPos = controller.positionMs().coerceAtLeast(0L)
            var lastSeekAt = 0L
            while (windingDir != 0) {
                delay(40L)
                if (durationMs <= 0L) {
                    windingDir = 0
                    break
                }
                virtualPos = (virtualPos + windingDir * 480L).coerceIn(0L, durationMs)
                positionMs = virtualPos
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastSeekAt >= 220L) {
                    controller.seekTo(virtualPos)
                    lastSeekAt = now
                }
                if (windingDir < 0 && virtualPos <= 0L) {
                    controller.seekTo(0L)
                    windingDir = 0
                    if (keySounds) sounds.autoStop()
                    if (haptics) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                } else if (windingDir > 0 && virtualPos >= durationMs - 250L) {
                    windingDir = 0
                    if (keySounds) sounds.autoStop()
                    if (haptics) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    if (queue.currentIndex + 1 < queue.entries.size) {
                        controller.next()
                    } else {
                        controller.pause()
                        stoppedLatch = true
                    }
                }
            }
        }
    }

    val transport = when {
        windingDir < 0 -> TapeTransport.REWINDING
        windingDir > 0 -> TapeTransport.FAST_FORWARDING
        stoppedLatch || snapshot.item == null -> TapeTransport.STOPPED
        snapshot.status is PlaybackStatus.Playing -> TapeTransport.PLAYING
        snapshot.intent == PlayIntent.PLAY && snapshot.status is PlaybackStatus.Buffering -> TapeTransport.PLAYING
        snapshot.intent == PlayIntent.PLAY && snapshot.status is PlaybackStatus.Loading -> TapeTransport.PLAYING
        else -> TapeTransport.PAUSED
    }

    val phonesConnected = rememberHeadphonesConnected(context)

    val readout = CassetteReadout(
        source = activeTape,
        transport = transport,
        title = snapshot.item?.title.orEmpty(),
        artist = snapshot.item?.artistDisplay.orEmpty(),
        album = snapshot.item?.albumTitle.orEmpty(),
        artwork = artworkBitmap,
        label = labelPalette,
        positionMs = positionMs,
        durationMs = durationMs,
        hasNext = queue.entries.size > 1,
        volume = volState.fraction,
        keySounds = keySounds,
        haptics = haptics,
        phonesConnected = phonesConnected,
    )

    val anim = rememberDeckAnimations(readout.transport, readout.progress)

    // Drop the cassette into the bay when opening Walkman mode or switching tapes
    LaunchedEffect(activeTape) {
        anim.insert.snapTo(1f)
        anim.insert.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 220f))
        if (keySounds) sounds.autoStop()
    }

    BackHandler {
        when {
            shelfOpen -> shelfOpen = false
            manualDeckMode -> manualDeckMode = false
            else -> Unit // Exit K7 mode only via the CHORT button
        }
    }

    val setSystemVolume: (Float) -> Unit = { frac ->
        val clamped = frac.coerceIn(0f, 1f)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (am != null) {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = (clamped * max).roundToInt().coerceIn(0, max)
            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
        }
    }

    val onPlayKey: () -> Unit = {
        windingDir = 0
        stoppedLatch = false
        if (snapshot.item != null) {
            controller.play()
        } else {
            val songs = (graph.library.songs.value as? LibraryState.Ready)?.tracks.orEmpty()
            if (songs.isNotEmpty()) {
                graph.catalog.remember(songs)
                controller.playContext(songs.map { it.id }, 0, "Local Mixtape")
            } else {
                shelfOpen = true
            }
        }
    }

    val onPauseKey: () -> Unit = {
        windingDir = 0
        if (snapshot.item != null) {
            stoppedLatch = false
            controller.togglePlayPause()
        }
    }

    val onStopEjectKey: () -> Unit = {
        if (windingDir != 0) {
            windingDir = 0
        } else if (transport != TapeTransport.STOPPED) {
            stoppedLatch = true
            controller.pause()
        } else {
            // Already stopped: pop the cassette door and open the tape shelf!
            if (keySounds) sounds.autoStop()
            if (haptics) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            scope.launch {
                anim.pop.animateTo(1f, tween(90))
                anim.pop.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 500f))
            }
            shelfOpen = true
        }
    }

    val onRewindKey: () -> Unit = {
        if (snapshot.item != null) {
            stoppedLatch = false
            windingDir = if (windingDir == -1) 0 else -1
        }
    }

    val onFastForwardKey: () -> Unit = {
        if (snapshot.item != null) {
            stoppedLatch = false
            windingDir = if (windingDir == 1) 0 else 1
        }
    }

    val physicalRotation = rememberPhysicalRotation()
    val sideways = abs(physicalRotation) == 90f
    val sysInsets = if (immersive) WindowInsets.displayCutout else WindowInsets.systemBars.union(WindowInsets.displayCutout)

    CompositionLocalProvider(
        LocalMechSounds provides sounds.takeIf { keySounds },
        LocalFoldmanHaptics provides haptics,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color(0xFF2A2420), DeckColors.Backdrop), radius = 1800f)),
        ) {
            val rotMod = if (sideways) {
                Modifier
                    .layout { measurable, constraints ->
                        val swapped = constraints.copy(
                            minWidth = constraints.minHeight,
                            maxWidth = constraints.maxHeight,
                            minHeight = constraints.minWidth,
                            maxHeight = constraints.maxWidth,
                        )
                        val placeable = measurable.measure(swapped)
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(
                                (constraints.maxWidth - placeable.width) / 2,
                                (constraints.maxHeight - placeable.height) / 2,
                            )
                        }
                    }
                    .graphicsLayer { rotationZ = physicalRotation }
            } else {
                Modifier
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .then(rotMod),
            ) {
                val isUnfoldedTablet = maxWidth >= 600.dp && maxWidth > maxHeight * 0.7f
                val showStudioDeck = sideways || isUnfoldedTablet || manualDeckMode

                if (!showStudioDeck) {
                    // 1. Upright Portable Walkman (Portrait phone / Folded cover screen)
                    CoverWalkmanView(
                        ui = readout,
                        finish = finish,
                        anim = anim,
                        onOpenShelf = { shelfOpen = true },
                        onSwitchToDeck = { manualDeckMode = true },
                        onPlay = onPlayKey,
                        onPause = onPauseKey,
                        onStop = onStopEjectKey,
                        onRewind = onRewindKey,
                        onFastForward = onFastForwardKey,
                        onPrev = { windingDir = 0; controller.previous() },
                        onNext = { windingDir = 0; controller.next() },
                        onVolume = setSystemVolume,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (sideways || (isUnfoldedTablet && maxWidth > maxHeight)) {
                    // 2. Landscape / Unfolded Studio Hi-Fi Deck (full horizontal deck with VU Meters & 000 Counter)
                    val compactDeck = maxHeight < 430.dp
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(sysInsets)
                            .padding(10.dp),
                    ) {
                        StudioDeckBand(
                            ui = readout,
                            finish = finish,
                            anim = anim,
                            compact = compactDeck,
                            showPortableSwitch = !sideways && !isUnfoldedTablet,
                            onSwitchToPortable = { manualDeckMode = false },
                            onOpenShelf = { shelfOpen = true },
                            onSetClicks = graph.deviceSettings::setFoldmanClicks,
                            onSetHaptics = graph.deviceSettings::setFoldmanHaptics,
                            onPlay = onPlayKey,
                            onPause = onPauseKey,
                            onStop = onStopEjectKey,
                            onRewind = onRewindKey,
                            onFastForward = onFastForwardKey,
                            onPrev = { windingDir = 0; controller.previous() },
                            onNext = { windingDir = 0; controller.next() },
                            onVolume = setSystemVolume,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    // 3. Portrait Tabletop / Unfolded Tall Deck: Studio Deck with VU Meters on top + Tape Shelf & J-Card below!
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(sysInsets)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StudioDeckBand(
                            ui = readout,
                            finish = finish,
                            anim = anim,
                            compact = true,
                            showPortableSwitch = !isUnfoldedTablet,
                            onSwitchToPortable = { manualDeckMode = false },
                            onOpenShelf = { shelfOpen = true },
                            onSetClicks = graph.deviceSettings::setFoldmanClicks,
                            onSetHaptics = graph.deviceSettings::setFoldmanHaptics,
                            onPlay = onPlayKey,
                            onPause = onPauseKey,
                            onStop = onStopEjectKey,
                            onRewind = onRewindKey,
                            onFastForward = onFastForwardKey,
                            onPrev = { windingDir = 0; controller.previous() },
                            onNext = { windingDir = 0; controller.next() },
                            onVolume = setSystemVolume,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.48f),
                        )
                        ChortTapeShelf(
                            graph = graph,
                            controller = controller,
                            ui = readout,
                            activeTape = activeTape,
                            activeFinish = finish,
                            isBottomDrawer = false,
                            onSelectTape = { activeTape = it },
                            onSelectFinish = { graph.deviceSettings.setFoldmanFinish(it.id) },
                            onStartedPlaying = {
                                windingDir = 0
                                stoppedLatch = false
                            },
                            onExitFoldman = { graph.deviceSettings.setFoldmanMode(false) },
                            onCloseDrawer = { manualDeckMode = false },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.52f)
                                .clip(RoundedCornerShape(18.dp)),
                        )
                    }
                }

                // Sliding Wooden Tape Shelf & J-Card Drawer
                if (shelfOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.58f))
                            .clickable { shelfOpen = false },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        ChortTapeShelf(
                            graph = graph,
                            controller = controller,
                            ui = readout,
                            activeTape = activeTape,
                            activeFinish = finish,
                            isBottomDrawer = true,
                            onSelectTape = { activeTape = it },
                            onSelectFinish = { graph.deviceSettings.setFoldmanFinish(it.id) },
                            onStartedPlaying = {
                                windingDir = 0
                                stoppedLatch = false
                                shelfOpen = false
                            },
                            onExitFoldman = {
                                shelfOpen = false
                                graph.deviceSettings.setFoldmanMode(false)
                            },
                            onCloseDrawer = { shelfOpen = false },
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(if (sideways) 0.92f else 0.84f)
                                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                                .clickable(enabled = false) {},
                        )
                    }
                }
            }
        }
    }
}

private fun inferTapeSource(sourceId: String?, fallback: TapeSource = TapeSource.LOCAL): TapeSource = when (sourceId) {
    "ytmusic" -> TapeSource.YT_MUSIC
    "spotify" -> TapeSource.SPOTIFY
    "soundcloud" -> TapeSource.SOUNDCLOUD
    "radio" -> TapeSource.RADIO
    "local" -> if (fallback == TapeSource.PLAYLISTS || fallback == TapeSource.DOWNLOADS) fallback else TapeSource.LOCAL
    null -> fallback
    else -> fallback
}

@Composable
private fun rememberHeadphonesConnected(context: Context): Boolean {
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

// ---------------------------------------------------------------------------
// 1. Upright Portable Walkman (`CoverWalkmanView`)
// ---------------------------------------------------------------------------

@Composable
private fun CoverWalkmanView(
    ui: CassetteReadout,
    finish: WalkmanFinish,
    anim: DeckAnimations,
    onOpenShelf: () -> Unit,
    onSwitchToDeck: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onRewind: () -> Unit,
    onFastForward: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onVolume: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bodyInk = if (finish.lightInk) Color(0xFFF1F3F6) else Color(0xFF231E15)
    val subInk = if (finish.lightInk) Color(0xFFDCE6F2) else Color(0xFF3A3122)
    val serif = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, color = bodyInk, letterSpacing = 2.sp)
    val onEnamel = EngravedCaps.copy(color = subInk)

    BoxWithConstraints(modifier) {
        val capH = maxHeight * 0.12f
        Row(
            Modifier
                .fillMaxSize()
                .paintedBody(finish.enamel, capHeight = capH, corner = 0.dp, framed = false),
        ) {
            Column(
                Modifier
                    .weight(0.73f)
                    .fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
                    .padding(start = 18.dp, end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.fillMaxWidth().height(capH)) {
                    BasicText(
                        text = "STEREO",
                        style = serif.copy(fontSize = 26.sp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = 24.dp, start = 4.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                BasicText(
                    text = listOf(ui.title, ui.artist)
                        .filter { it.isNotBlank() }
                        .joinToString("  —  ")
                        .ifBlank { "NO TAPE  ·  TAP TAPES" }
                        .uppercase(Locale.ROOT),
                    style = onEnamel.copy(fontSize = 9.sp, letterSpacing = 1.4.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        TapeWindow(ui, anim, vertical = true)
                    }
                    Spacer(Modifier.width(10.dp))
                    EjectArrow(onOpenShelf, Modifier.size(28.dp, 54.dp), color = subInk)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Wordmark("CHORT", 36.sp, light = finish.lightInk)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        HotlineButton(
                            onClick = onOpenShelf,
                            modifier = Modifier.size(44.dp, 20.dp),
                        )
                        Spacer(Modifier.height(3.dp))
                        BasicText(
                            text = "TAPES",
                            style = onEnamel.copy(fontSize = 7.sp),
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
            }

            // Brushed aluminium side strip
            BoxWithConstraints(
                Modifier
                    .weight(0.27f)
                    .fillMaxHeight(),
            ) {
                val keyH = ((maxHeight - 360.dp) / 8 - 10.dp).coerceIn(26.dp, 46.dp)
                Column(
                    Modifier
                        .fillMaxSize()
                        .chassis(corner = 0.dp, screws = false)
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.End))
                        .padding(start = 8.dp, end = 10.dp, top = 22.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusLed(ui.transport)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PhonesJack(Modifier.size(14.dp), connected = ui.phonesConnected)
                            BasicText(
                                "PHONES",
                                style = EngravedCaps.copy(fontSize = 5.5.sp, letterSpacing = 0.5.sp),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    MicGrille(Modifier.fillMaxWidth().height(18.dp))
                    BasicText("MIC", style = EngravedCaps.copy(fontSize = 6.5.sp))
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val cc = DeckColors.Engrave
                        DeckKey(KeySymbol.DECK, "DECK", latched = false, onPress = onSwitchToDeck, modifier = Modifier.fillMaxWidth(), height = keyH, captionColor = cc)
                        DeckKey(KeySymbol.PREV, "PREV", latched = false, onPress = onPrev, modifier = Modifier.fillMaxWidth(), height = keyH, captionColor = cc)
                        DeckKey(KeySymbol.REW, "REW", latched = ui.transport == TapeTransport.REWINDING, onPress = onRewind, modifier = Modifier.fillMaxWidth(), height = keyH, captionColor = cc)
                        DeckKey(KeySymbol.PLAY, "PLAY", latched = ui.transport == TapeTransport.PLAYING, onPress = onPlay, modifier = Modifier.fillMaxWidth(), height = keyH, captionColor = cc, accent = ui.transport == TapeTransport.PLAYING)
                        DeckKey(KeySymbol.FF, "FF", latched = ui.transport == TapeTransport.FAST_FORWARDING, onPress = onFastForward, modifier = Modifier.fillMaxWidth(), height = keyH, captionColor = cc)
                        DeckKey(KeySymbol.NEXT, "NEXT", latched = false, onPress = onNext, modifier = Modifier.fillMaxWidth(), height = keyH, captionColor = cc)
                        DeckKey(KeySymbol.PAUSE, "PAUSE", latched = ui.transport == TapeTransport.PAUSED, onPress = onPause, modifier = Modifier.fillMaxWidth(), height = keyH, captionColor = cc)
                        DeckKey(KeySymbol.STOP, "STOP·EJECT", latched = false, onPress = onStop, modifier = Modifier.fillMaxWidth(), height = keyH, captionColor = cc, mark = if (ui.transport == TapeTransport.STOPPED) Color(0xFFC8352B) else null)
                    }
                    Spacer(Modifier.height(8.dp))
                    BasicText("VOLUME", style = EngravedCaps.copy(fontSize = 7.sp))
                    VolumeSlider(ui.volume, onVolume, Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Horizontal Hi-Fi Studio Deck (`StudioDeckBand`) with VU Meters & 000 Counter
// ---------------------------------------------------------------------------

@Composable
private fun StudioDeckBand(
    ui: CassetteReadout,
    finish: WalkmanFinish,
    anim: DeckAnimations,
    compact: Boolean,
    showPortableSwitch: Boolean,
    onSwitchToPortable: () -> Unit,
    onOpenShelf: () -> Unit,
    onSetClicks: (Boolean) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onRewind: () -> Unit,
    onFastForward: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onVolume: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bodyInk = if (finish.lightInk) Color(0xFFF1F3F6) else Color(0xFF231E15)
    val subInk = if (finish.lightInk) Color(0xFFDCE6F2) else Color(0xFF3A3122)
    val serif = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, color = bodyInk, letterSpacing = 2.sp)
    val onEnamel = EngravedCaps.copy(color = subInk)

    if (compact) {
        Column(
            modifier
                .paintedBody(finish.enamel, corner = 22.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusLed(ui.transport, captionColor = subInk)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PhonesJack(Modifier.size(14.dp), connected = ui.phonesConnected)
                        BasicText(
                            "PHONES",
                            style = EngravedCaps.copy(color = subInk, fontSize = 5.5.sp, letterSpacing = 0.5.sp),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    BasicText("STEREO", style = serif.copy(fontSize = 15.sp))
                    Wordmark("CHORT", 19.sp, light = finish.lightInk)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    TapeWindow(ui, anim, vertical = false)
                }
                Spacer(Modifier.width(6.dp))
                EjectArrow(onOpenShelf, Modifier.size(18.dp, 36.dp), color = subInk)
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.bezel().padding(3.dp)) {
                    TapeCounter(anim.reels, digitWidth = 10.dp)
                }
                Box(Modifier.bezel().padding(3.dp)) {
                    DurationDrum(ui.positionMs, ui.durationMs, digitWidth = 10.dp)
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .chassis(corner = 12.dp, screws = false)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier
                        .width(92.dp)
                        .height(42.dp)
                        .bezel()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    VuMeter(ui.transport, Modifier.weight(1f).fillMaxHeight(), channel = 0)
                    VuMeter(ui.transport, Modifier.weight(1f).fillMaxHeight(), channel = 1)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicText("VOLUME", style = EngravedCaps.copy(fontSize = 5.5.sp, letterSpacing = 0.5.sp), maxLines = 1, softWrap = false)
                    HorizontalVolumeSlider(ui.volume, onVolume, Modifier.fillMaxWidth().height(24.dp))
                }
                DeckKey(
                    symbol = null,
                    caption = "RESET",
                    latched = false,
                    onPress = { anim.reels.resetCounter() },
                    modifier = Modifier.width(42.dp),
                    height = 30.dp,
                    captionColor = DeckColors.Engrave,
                )
                if (showPortableSwitch) {
                    DeckKey(
                        symbol = KeySymbol.DECK,
                        caption = "WALK",
                        latched = false,
                        onPress = onSwitchToPortable,
                        modifier = Modifier.width(42.dp),
                        height = 30.dp,
                        captionColor = DeckColors.Engrave,
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .chassis(corner = 14.dp, screws = false)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val keyH = 44.dp
                val cc = DeckColors.Engrave
                DeckKey(KeySymbol.PREV, "PREV", latched = false, onPress = onPrev, modifier = Modifier.weight(1.18f), height = keyH, captionColor = cc)
                DeckKey(KeySymbol.REW, "REW", latched = ui.transport == TapeTransport.REWINDING, onPress = onRewind, modifier = Modifier.weight(0.82f), height = keyH, captionColor = cc)
                DeckKey(KeySymbol.PLAY, "PLAY", latched = ui.transport == TapeTransport.PLAYING, onPress = onPlay, modifier = Modifier.weight(1.25f), height = keyH, captionColor = cc, accent = ui.transport == TapeTransport.PLAYING)
                DeckKey(KeySymbol.FF, "FF", latched = ui.transport == TapeTransport.FAST_FORWARDING, onPress = onFastForward, modifier = Modifier.weight(0.82f), height = keyH, captionColor = cc)
                DeckKey(KeySymbol.PAUSE, "PAUSE", latched = ui.transport == TapeTransport.PAUSED, onPress = onPause, modifier = Modifier.weight(1f), height = keyH, captionColor = cc)
                DeckKey(KeySymbol.STOP, "STOP", latched = false, onPress = onStop, modifier = Modifier.weight(1f), height = keyH, captionColor = cc, mark = if (ui.transport == TapeTransport.STOPPED) Color(0xFFC8352B) else null)
                DeckKey(KeySymbol.NEXT, "NEXT", latched = false, onPress = onNext, modifier = Modifier.weight(1.18f), height = keyH, captionColor = cc)
            }
        }
        return
    }

    Row(modifier.paintedBody(finish.enamel, corner = 22.dp)) {
        Column(
            Modifier
                .weight(0.75f)
                .fillMaxHeight()
                .padding(horizontal = if (compact) 12.dp else 18.dp, vertical = if (compact) 10.dp else 14.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                BasicText("STEREO", style = serif.copy(fontSize = if (compact) 18.sp else 23.sp))
                Spacer(Modifier.width(8.dp))
                HotlineButton(onOpenShelf, Modifier.size(34.dp, 16.dp))
                Spacer(Modifier.width(4.dp))
                BasicText("TAPES", style = onEnamel.copy(fontSize = 7.sp))
                Spacer(Modifier.weight(1f))
                if (!compact) {
                    BasicText("CM-F8 · STEREO CASSETTE DECK", style = onEnamel.copy(fontSize = 8.sp))
                    Spacer(Modifier.width(12.dp))
                }
                Wordmark("CHORT", if (compact) 20.sp else 26.sp, light = finish.lightInk)
            }
            Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    TapeWindow(ui, anim, vertical = false)
                }
                Spacer(Modifier.width(6.dp))
                EjectArrow(onOpenShelf, Modifier.size(20.dp, 40.dp), color = subInk)
            }
            Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.bezel().padding(4.dp)) {
                    TapeCounter(anim.reels, digitWidth = if (compact) 14.dp else 16.dp)
                }
                Row(
                    Modifier
                        .width(if (compact) 116.dp else 144.dp)
                        .height(if (compact) 58.dp else 72.dp)
                        .bezel()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    VuMeter(ui.transport, Modifier.weight(1f).fillMaxHeight(), channel = 0)
                    VuMeter(ui.transport, Modifier.weight(1f).fillMaxHeight(), channel = 1)
                }
            }
            Spacer(Modifier.height(if (compact) 6.dp else 8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .recess(14.dp)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val keyH = if (compact) 40.dp else 54.dp
                val cc = Color(0xFF9EA1A7)
                DeckKey(KeySymbol.PREV, "PREV", latched = false, onPress = onPrev, modifier = Modifier.weight(1f), height = keyH, captionColor = cc)
                DeckKey(KeySymbol.REW, "REW", latched = ui.transport == TapeTransport.REWINDING, onPress = onRewind, modifier = Modifier.weight(1f), height = keyH, captionColor = cc)
                DeckKey(KeySymbol.PLAY, "PLAY", latched = ui.transport == TapeTransport.PLAYING, onPress = onPlay, modifier = Modifier.weight(1.25f), height = keyH, captionColor = cc, accent = ui.transport == TapeTransport.PLAYING)
                DeckKey(KeySymbol.FF, "FF", latched = ui.transport == TapeTransport.FAST_FORWARDING, onPress = onFastForward, modifier = Modifier.weight(1f), height = keyH, captionColor = cc)
                DeckKey(KeySymbol.PAUSE, "PAUSE", latched = ui.transport == TapeTransport.PAUSED, onPress = onPause, modifier = Modifier.weight(1f), height = keyH, captionColor = cc)
                DeckKey(KeySymbol.STOP, "STOP", latched = false, onPress = onStop, modifier = Modifier.weight(1f), height = keyH, captionColor = cc, mark = if (ui.transport == TapeTransport.STOPPED) Color(0xFFC8352B) else null)
                DeckKey(KeySymbol.NEXT, "NEXT", latched = false, onPress = onNext, modifier = Modifier.weight(1f), height = keyH, captionColor = cc)
            }
        }

        // Brushed silver end strip: CLICK/HAPTIC, RESET, OPERATE, PHONES, VOLUME & WALKMAN
        Row(
            Modifier
                .weight(0.25f)
                .fillMaxHeight()
                .padding(5.dp)
                .chassis(corner = 18.dp, screws = false)
                .padding(horizontal = if (compact) 6.dp else 10.dp, vertical = if (compact) 8.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SlideSwitch(ui.keySounds, onSetClicks, "CLICK", height = if (compact) 38.dp else 48.dp)
                Spacer(Modifier.height(4.dp))
                SlideSwitch(ui.haptics, onSetHaptics, "HAPTIC", height = if (compact) 38.dp else 48.dp)
                Spacer(Modifier.height(6.dp))
                MiniButton("RESET", { anim.reels.resetCounter() }, diameter = if (compact) 18.dp else 20.dp)
                Spacer(Modifier.weight(1f))
                StatusLed(ui.transport)
                Spacer(Modifier.height(4.dp))
                PhonesJack(Modifier.size(16.dp), connected = ui.phonesConnected)
                BasicText("PHONES", style = EngravedCaps.copy(fontSize = 5.5.sp, letterSpacing = 0.5.sp), maxLines = 1, softWrap = false)
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText("VOLUME", style = EngravedCaps.copy(fontSize = 6.sp, letterSpacing = 0.6.sp), maxLines = 1, softWrap = false)
                VolumeSlider(ui.volume, onVolume, Modifier.fillMaxWidth().weight(1f))
                if (showPortableSwitch) {
                    Spacer(Modifier.height(4.dp))
                    MiniButton("WALK", onSwitchToPortable, symbol = KeySymbol.DECK, diameter = 22.dp)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 3. Wooden Tape Shelf, 6 Coloured Cassette Spines, Body Finish Swatches & J-Card
// ---------------------------------------------------------------------------

private val HandStyle = TextStyle(fontFamily = FontFamily.Cursive, color = DeckColors.Ink, fontSize = 20.sp)
private val TypedStyle = TextStyle(fontFamily = FontFamily.Monospace, color = DeckColors.Ink, fontSize = 12.sp)

@Composable
private fun ChortTapeShelf(
    graph: AppGraph,
    controller: PlaybackController,
    ui: CassetteReadout,
    activeTape: TapeSource,
    activeFinish: WalkmanFinish,
    isBottomDrawer: Boolean,
    onSelectTape: (TapeSource) -> Unit,
    onSelectFinish: (WalkmanFinish) -> Unit,
    onStartedPlaying: () -> Unit,
    onExitFoldman: () -> Unit,
    onCloseDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val songsState by graph.library.songs.collectAsStateWithLifecycle()
    val localSongs = (songsState as? LibraryState.Ready)?.tracks.orEmpty()
    val localPlaylists by graph.playlists.playlists.collectAsStateWithLifecycle()
    val downloads by graph.downloads.completedTracks.collectAsStateWithLifecycle()

    var openPlaylistId by remember(activeTape) { mutableStateOf<String?>(null) }
    var openPlaylistName by remember(activeTape) { mutableStateOf("") }
    var openPlaylistTracks by remember(activeTape) { mutableStateOf<List<Track>>(emptyList()) }

    var ytTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var ytLoading by remember { mutableStateOf(false) }

    var myMixTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var myMixLoading by remember { mutableStateOf(false) }

    val spLikes by graph.spotifyRepository.likedTracks.collectAsStateWithLifecycle()
    val spRecent by graph.spotifyRepository.recentlyPlayed.collectAsStateWithLifecycle()
    var spSearchTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var spLoading by remember { mutableStateOf(false) }
    var spQuery by remember { mutableStateOf("") }

    val scLikes by graph.soundcloudRepository.likedTracks.collectAsStateWithLifecycle()
    val scCharts by graph.soundcloudRepository.chartsTracks.collectAsStateWithLifecycle()
    var scLoading by remember { mutableStateOf(false) }

    val favoriteRadios by graph.radioRepository.favorites.collectAsStateWithLifecycle()

    LaunchedEffect(activeTape) {
        when (activeTape) {
            TapeSource.MY_MIX -> if (myMixTracks.isEmpty()) {
                myMixLoading = true
                myMixTracks = runCatching { app.podium.mymix.loadMyMixCombined(graph) }.getOrDefault(emptyList())
                myMixLoading = false
            }
            TapeSource.YT_MUSIC -> if (ytTracks.isEmpty()) {
                ytLoading = true
                val likes = runCatching { graph.online.likedTracks.firstOrNull().orEmpty() }.getOrDefault(emptyList())
                val recent = runCatching { graph.online.recentlyPlayed.firstOrNull().orEmpty() }.getOrDefault(emptyList())
                val combined = (likes + recent).distinctBy { it.id }
                ytTracks = if (combined.isNotEmpty()) {
                    combined
                } else {
                    val shelves = (runCatching { graph.online.shelves() }.getOrNull() as? Outcome.Success)?.value.orEmpty()
                    shelves.flatMap { it.tracks }.distinctBy { it.id }
                }
                ytLoading = false
            }
            TapeSource.SPOTIFY -> if (spLikes.isEmpty() && spRecent.isEmpty() && spSearchTracks.isEmpty()) {
                spLoading = true
                if (graph.spotifyRepository.isSignedIn.value) {
                    runCatching { graph.spotifyRepository.loadLikedSongs() }
                    runCatching { graph.spotifyRepository.loadRecentlyPlayed() }
                }
                if (graph.spotifyRepository.likedTracks.value.isEmpty() && graph.spotifyRepository.recentlyPlayed.value.isEmpty()) {
                    val res = runCatching { graph.spotifyRepository.search("top hits", types = listOf("track")) }.getOrNull()
                    spSearchTracks = res?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
                }
                spLoading = false
            }
            TapeSource.SOUNDCLOUD -> if (scLikes.isEmpty() && scCharts.isEmpty()) {
                scLoading = true
                runCatching { graph.soundcloudRepository.loadLikes() }
                runCatching { graph.soundcloudRepository.loadCharts() }
                scLoading = false
            }
            else -> Unit
        }
    }

    Column(
        modifier = modifier
            .background(Brush.verticalGradient(listOf(Color(0xFF2A1F17), Color(0xFF1C1510))))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        // Header: TAPES + Walkman Body Finish Swatches + Return to CHORT + Close
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "TAPES",
                style = EngravedCaps.copy(color = Color(0xFFB59B80), fontSize = 10.sp, letterSpacing = 3.sp),
            )
            Spacer(Modifier.width(10.dp))
            // 5 Walkman Body Color Swatches
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WalkmanFinish.entries.forEach { preset ->
                    val selected = preset.id == activeFinish.id
                    Box(
                        modifier = Modifier
                            .size(if (selected) 20.dp else 16.dp)
                            .clip(CircleShape)
                            .background(preset.enamel)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) Color(0xFFFFD25A) else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape,
                            )
                            .clickable { onSelectFinish(preset) },
                    )
                }
            }
            if (!isBottomDrawer) {
                Spacer(Modifier.width(8.dp))
                HotlineButton(
                    onClick = {
                        val nextIdx = (TapeSource.entries.indexOf(activeTape) + 1) % TapeSource.entries.size
                        onSelectTape(TapeSource.entries[nextIdx])
                    },
                    modifier = Modifier.size(30.dp, 14.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF3A2B20))
                    .border(1.dp, Color(0xFF7D624C), RoundedCornerShape(6.dp))
                    .clickable { onExitFoldman() }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                BasicText(
                    text = "CHORT ↩",
                    style = EngravedCaps.copy(color = Color(0xFFF2EBDC), fontSize = 8.sp, letterSpacing = 1.sp),
                )
            }
            if (isBottomDrawer) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF3A2B20))
                        .clickable { onCloseDrawer() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    BasicText(
                        text = "✕",
                        style = EngravedCaps.copy(color = Color(0xFFF2EBDC), fontSize = 9.sp),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 6 Coloured Cassette Spines (2-column compact shelf or horizontal scroll if short)
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(TapeSource.entries) { _, tape ->
                TapeSpineChip(
                    tape = tape,
                    inDeck = tape == activeTape,
                    onClick = { onSelectTape(tape) },
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Cream Cardstock Paper J-Card for the loaded Cassette
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(4.dp))
                .clip(RoundedCornerShape(4.dp))
                .background(DeckColors.Paper)
                .padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                CoverArtBox(ui, Modifier.size(74.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(
                        text = ui.title.ifBlank { activeTape.label },
                        style = HandStyle.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (ui.artist.isNotBlank()) {
                        BasicText(
                            text = ui.artist,
                            style = HandStyle.copy(fontSize = 16.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    BasicText(
                        text = "${activeTape.label}  ·  ${formatTapeTime(ui.positionMs)} / ${formatTapeTime(ui.durationMs)}",
                        style = TypedStyle.copy(fontSize = 10.sp, color = DeckColors.Ink.copy(alpha = 0.65f)),
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(2.dp).background(DeckColors.Accent))
            Spacer(Modifier.height(2.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFF2B33D)))
            Spacer(Modifier.height(8.dp))

            // J-Card Track List per TapeSource
            when (activeTape) {
                TapeSource.LOCAL -> JCardTrackList(
                    tracks = localSongs,
                    currentTrackId = graph.playbackController.snapshot.value.item?.trackId?.value,
                    emptyText = "No local music files found on device.",
                    contextLabel = "Local Mixtape",
                    graph = graph,
                    controller = controller,
                    onStarted = onStartedPlaying,
                )
                TapeSource.MY_MIX -> JCardTrackList(
                    tracks = myMixTracks,
                    currentTrackId = graph.playbackController.snapshot.value.item?.trackId?.value,
                    emptyText = if (myMixLoading) "Blending My Mix (YT · SP · SC)…" else "No tracks in My Mix yet.",
                    contextLabel = "My Mix",
                    graph = graph,
                    controller = controller,
                    onStarted = onStartedPlaying,
                )
                TapeSource.DOWNLOADS -> JCardTrackList(
                    tracks = downloads,
                    currentTrackId = graph.playbackController.snapshot.value.item?.trackId?.value,
                    emptyText = "No MP3 downloads yet.",
                    contextLabel = "MP3 Downloads",
                    graph = graph,
                    controller = controller,
                    onStarted = onStartedPlaying,
                )
                TapeSource.YT_MUSIC -> JCardTrackList(
                    tracks = ytTracks,
                    currentTrackId = graph.playbackController.snapshot.value.item?.trackId?.value,
                    emptyText = if (ytLoading) "Loading YouTube Music tape…" else "No YouTube Music tracks found right now.",
                    contextLabel = "YouTube Music",
                    graph = graph,
                    controller = controller,
                    onStarted = onStartedPlaying,
                )
                TapeSource.SPOTIFY -> {
                    val spBase = remember(spLikes, spRecent, spSearchTracks) {
                        val accountTracks = (spLikes + spRecent).distinctBy { it.id }.map { it.toPodiumTrack() }
                        accountTracks.ifEmpty { spSearchTracks }
                    }
                    LaunchedEffect(spQuery) {
                        val q = spQuery.trim()
                        if (q.length >= 2) {
                            delay(320)
                            spLoading = true
                            val res = runCatching { graph.spotifyRepository.search(q, types = listOf("track")) }.getOrNull()
                            spSearchTracks = res?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
                            spLoading = false
                        }
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = spQuery,
                            onValueChange = { spQuery = it },
                            singleLine = true,
                            textStyle = TypedStyle.copy(fontSize = 11.sp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DeckColors.Ink.copy(alpha = 0.08f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            decorationBox = { inner ->
                                if (spQuery.isEmpty()) {
                                    BasicText("Search Spotify…", style = TypedStyle.copy(fontSize = 11.sp, color = DeckColors.Ink.copy(alpha = 0.45f)))
                                }
                                inner()
                            },
                        )
                        Spacer(Modifier.height(6.dp))
                        JCardTrackList(
                            tracks = if (spQuery.trim().length >= 2) spSearchTracks else spBase,
                            currentTrackId = graph.playbackController.snapshot.value.item?.trackId?.value,
                            emptyText = if (spLoading) "Loading Spotify tape…" else "Type above to search Spotify tracks.",
                            contextLabel = "Spotify",
                            graph = graph,
                            controller = controller,
                            onStarted = onStartedPlaying,
                        )
                    }
                }
                TapeSource.SOUNDCLOUD -> {
                    val scTracks = remember(scLikes, scCharts) {
                        (scLikes + scCharts).distinctBy { it.id }.map { it.toPodiumTrack() }
                    }
                    JCardTrackList(
                        tracks = scTracks,
                        currentTrackId = graph.playbackController.snapshot.value.item?.trackId?.value,
                        emptyText = if (scLoading) "Loading SoundCloud tape…" else "No SoundCloud tracks available right now.",
                        contextLabel = "SoundCloud",
                        graph = graph,
                        controller = controller,
                        onStarted = onStartedPlaying,
                    )
                }
                TapeSource.PLAYLISTS -> {
                    if (openPlaylistId != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openPlaylistId = null }
                                .padding(bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                text = "← ALL PLAYLISTS  /  ${openPlaylistName.uppercase(Locale.ROOT)}",
                                style = TypedStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DeckColors.AccentDeep),
                            )
                        }
                        JCardTrackList(
                            tracks = openPlaylistTracks,
                            currentTrackId = graph.playbackController.snapshot.value.item?.trackId?.value,
                            emptyText = "This playlist is empty.",
                            contextLabel = openPlaylistName,
                            graph = graph,
                            controller = controller,
                            onStarted = onStartedPlaying,
                        )
                    } else {
                        val lists = localPlaylists.orEmpty()
                        if (lists.isEmpty()) {
                            BasicText("No saved local playlists yet.", style = TypedStyle.copy(color = DeckColors.Ink.copy(alpha = 0.65f)))
                        } else {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                itemsIndexed(lists, key = { _, p -> p.id }) { idx, pl ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                scope.launch {
                                                    val detail = graph.playlists.playlist(pl.id).firstOrNull()
                                                    val tracks = detail?.entries?.map { it.track }.orEmpty()
                                                    openPlaylistName = pl.name
                                                    openPlaylistTracks = tracks
                                                    openPlaylistId = pl.id
                                                }
                                            }
                                            .padding(vertical = 7.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        BasicText(
                                            text = "${idx + 1}. ${pl.name}",
                                            style = TypedStyle.copy(fontWeight = FontWeight.Bold),
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        BasicText(
                                            text = "${pl.trackCount} songs →",
                                            style = TypedStyle.copy(fontSize = 11.sp, color = DeckColors.AccentDeep),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                TapeSource.RADIO -> {
                    val uniqueStations = remember(favoriteRadios) { favoriteRadios.distinctBy { it.id } }
                    if (uniqueStations.isEmpty()) {
                        BasicText(
                            text = "No favorite FM stations yet. Favorite stations in Radio first.",
                            style = TypedStyle.copy(color = DeckColors.Ink.copy(alpha = 0.65f)),
                        )
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(uniqueStations, key = { _, st -> st.id }) { idx, st ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            graph.radioRepository.rememberStations(uniqueStations)
                                            val tracks = uniqueStations.map { it.toPodiumTrack() }
                                            graph.catalog.remember(tracks)
                                            controller.playContext(tracks.map { it.id }, idx, "FM Favorites")
                                            onStartedPlaying()
                                        }
                                        .padding(vertical = 7.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BasicText(
                                        text = String.format(Locale.ROOT, "%02d. %s", idx + 1, st.name),
                                        style = TypedStyle.copy(fontWeight = FontWeight.Medium),
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    BasicText(
                                        text = "FM FAV",
                                        style = TypedStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = DeckColors.AccentDeep),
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
private fun TapeSpineChip(
    tape: TapeSource,
    inDeck: Boolean,
    onClick: () -> Unit,
) {
    val shell = tape.shellColor
    Row(
        modifier = Modifier
            .offset(y = if (inDeck) (-2).dp else 0.dp)
            .shadow(if (inDeck) 8.dp else 3.dp, RoundedCornerShape(5.dp))
            .clip(RoundedCornerShape(5.dp))
            .background(Brush.verticalGradient(listOf(lerp(shell, Color.White, 0.16f), shell, lerp(shell, Color.Black, 0.25f))))
            .border(
                width = if (inDeck) 1.5.dp else 0.5.dp,
                color = if (inDeck) DeckColors.Accent else Color.White.copy(alpha = 0.2f),
                shape = RoundedCornerShape(5.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(2.dp))
                .background(DeckColors.Paper)
                .drawBehind {
                    drawRect(
                        DeckColors.Accent,
                        topLeft = Offset(0f, size.height - 3.dp.toPx()),
                        size = Size(size.width, 2.dp.toPx()),
                    )
                }
                .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            BasicText(
                text = tape.label,
                style = HandStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(6.dp))
        TapeSourceIcon(
            tape = tape,
            tint = if (inDeck) Color(0xFFFFD25A) else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun JCardTrackList(
    tracks: List<Track>,
    currentTrackId: String?,
    emptyText: String,
    contextLabel: String,
    graph: AppGraph,
    controller: PlaybackController,
    onStarted: () -> Unit,
) {
    if (tracks.isEmpty()) {
        BasicText(emptyText, style = TypedStyle.copy(color = DeckColors.Ink.copy(alpha = 0.65f)))
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(DeckColors.Accent)
                    .clickable {
                        graph.catalog.remember(tracks)
                        controller.playContext(tracks.map { it.id }, 0, contextLabel)
                        onStarted()
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                BasicText(
                    text = "► PLAY SIDE A (${tracks.size})",
                    style = EngravedCaps.copy(color = Color.White, fontSize = 8.sp),
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(DeckColors.Ink.copy(alpha = 0.10f))
                    .clickable {
                        graph.catalog.remember(tracks)
                        controller.playContext(tracks.map { it.id }, 0, contextLabel, shuffle = true)
                        onStarted()
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                BasicText(
                    text = "⇄ SHUFFLE TAPE",
                    style = EngravedCaps.copy(color = DeckColors.Ink, fontSize = 8.sp),
                )
            }
        }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(tracks, key = { _, t -> t.id.value }) { idx, track ->
                val isPlaying = track.id.value == currentTrackId
                val artist = track.artists.joinToString(", ") { it.name }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isPlaying) DeckColors.Accent.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable {
                            graph.catalog.remember(tracks)
                            controller.playContext(tracks.map { it.id }, idx, contextLabel)
                            onStarted()
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = String.format(Locale.ROOT, "%02d.", idx + 1),
                        style = TypedStyle.copy(
                            fontSize = 11.sp,
                            color = if (isPlaying) DeckColors.AccentDeep else DeckColors.Ink.copy(alpha = 0.55f),
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            text = track.title,
                            style = TypedStyle.copy(
                                fontSize = 12.sp,
                                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                                color = if (isPlaying) DeckColors.AccentDeep else DeckColors.Ink,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (artist.isNotBlank()) {
                            BasicText(
                                text = artist,
                                style = TypedStyle.copy(fontSize = 10.sp, color = DeckColors.Ink.copy(alpha = 0.6f)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverArtBox(ui: CassetteReadout, modifier: Modifier) {
    val art = ui.artwork
    Box(modifier.shadow(4.dp).background(ui.label.stripe), contentAlignment = Alignment.Center) {
        if (art != null) {
            Image(art, contentDescription = "Album art", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val step = size.height / 7f
                for (i in 0 until 7) {
                    drawRect(
                        if (i % 2 == 0) ui.label.stripe else ui.label.stripe2,
                        Offset(0f, i * step),
                        Size(size.width, step),
                    )
                }
            }
            BasicText("A", style = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.Black, color = DeckColors.Paper))
        }
    }
}

private fun formatTapeTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    return String.format(Locale.ROOT, "%d:%02d", totalSec / 60, totalSec % 60)
}
