package app.podium.winamp

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podium.AppGraph
import app.podium.core.designsystem.shell.rememberPhysicalRotation
import app.podium.core.interaction.rememberPodiumHaptics
import app.podium.core.model.QueueUid
import app.podium.core.model.Track
import app.podium.feature.library.LibraryState
import app.podium.player.api.EqualizerPreset
import app.podium.player.api.EqualizerSettings
import app.podium.player.api.PlayIntent
import app.podium.player.api.PlaybackController
import app.podium.player.api.PlaybackSnapshot
import app.podium.player.api.PlaybackStatus
import app.podium.player.api.QueueEntry
import app.podium.player.api.QueueView
import app.podium.player.api.RepeatMode
import app.podium.radio.RadioCategory
import app.podium.spotify.toPodiumTrack
import app.podium.winamp.WinampTextFont.drawWinampText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val WINAMP_W = 275f
private const val MAIN_H = 116f
private const val EQ_H = 116f
private const val SHADE_H = 14f

private enum class VisualizerMode { SPECTRUM, OSCILLOSCOPE, OFF }

private enum class WinampDialog { NONE, ADD_MUSIC, PRESETS, SKINS_AND_MENU, REMOVE_MENU }

private enum class MainHit {
    MENU, MINIMIZE, SHADE, CLOSE,
    CLUTTER_O, CLUTTER_D, CLUTTER_V,
    TIME, VISUALIZER,
    VOLUME, BALANCE, EQ_TOGGLE, PL_TOGGLE,
    POSITION,
    PREV, PLAY, PAUSE, STOP, NEXT, EJECT,
    SHUFFLE, REPEAT, ABOUT_BOLT,
}

private enum class EqHit {
    SHADE, CLOSE, ON, AUTO, PRESETS, RESET_PLUS12, RESET_ZERO, RESET_MINUS12, PREAMP,
    BAND_0, BAND_1, BAND_2, BAND_3, BAND_4, BAND_5, BAND_6, BAND_7, BAND_8, BAND_9,
}

private enum class PlBarHit {
    SHADE, CLOSE,
    ADD, REM, SEL, MISC, LIST_OPTS,
    MINI_PREV, MINI_PLAY, MINI_PAUSE, MINI_STOP, MINI_NEXT, MINI_EJECT,
}

/**
 * Full-screen Windows XP Winamp 2.91 Classic mode overlay:
 * stacks the authentic 275px-grid Main Window, 10-band Equalizer Window, and resizable Playlist Window
 * rendered pixel-for-pixel from real `.wsz` sprite sheets using nearest-neighbour scaling.
 */
@Composable
fun WinampFullScreenOverlay(
    graph: AppGraph,
    controller: PlaybackController,
) {
    val enabled by graph.deviceSettings.winampMode.collectAsStateWithLifecycle()
    if (!enabled) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberPodiumHaptics()

    val skinId by graph.deviceSettings.winampSkin.collectAsStateWithLifecycle()
    val immersive by graph.deviceSettings.immersive.collectAsStateWithLifecycle()
    val snapshot by controller.snapshot.collectAsStateWithLifecycle()
    val queue by controller.queue.collectAsStateWithLifecycle()
    val effects by graph.deviceSettings.effects.collectAsStateWithLifecycle()
    val volState by graph.volume.state.collectAsStateWithLifecycle()

    var skin by remember { mutableStateOf<WinampSkin?>(null) }
    var availableSkins by remember { mutableStateOf(WinampSkinManager.builtInSkins) }

    LaunchedEffect(skinId) {
        skin = WinampSkinManager.loadSkin(context, skinId)
        availableSkins = WinampSkinManager.listAvailableSkins(context)
    }

    var dialog by remember { mutableStateOf(WinampDialog.NONE) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var bannerUntilMs by remember { mutableLongStateOf(0L) }

    fun flashBanner(msg: String, durationMs: Long = 1400L) {
        statusBanner = msg.uppercase(Locale.ROOT)
        bannerUntilMs = android.os.SystemClock.uptimeMillis() + durationMs
    }

    val skinPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val importedId = WinampSkinManager.importSkinFromUri(context, uri)
                if (importedId != null) {
                    availableSkins = WinampSkinManager.listAvailableSkins(context)
                    graph.deviceSettings.setWinampSkin(importedId)
                    dialog = WinampDialog.NONE
                    flashBanner("SKIN LOADED")
                } else {
                    flashBanner("INVALID .WSZ SKIN FILE")
                }
            }
        }
    }

    var showEq by remember { mutableStateOf(true) }
    var showPl by remember { mutableStateOf(true) }
    var mainShaded by remember { mutableStateOf(false) }
    var eqShaded by remember { mutableStateOf(false) }
    var plShaded by remember { mutableStateOf(false) }
    var eqAuto by remember { mutableStateOf(false) }
    var preampDb by remember { mutableFloatStateOf(0f) }
    var balance by remember { mutableFloatStateOf(0f) } // -1f..+1f
    var showRemainingTime by remember { mutableStateOf(false) }
    var visMode by remember { mutableStateOf(VisualizerMode.SPECTRUM) }
    var selectedUid by remember { mutableStateOf<QueueUid?>(null) }

    // Live clock + marquee + 60fps spectrum analyzer physics
    var positionMs by remember { mutableLongStateOf(0L) }
    var marqueeTick by remember { mutableIntStateOf(0) }
    var blinkVisible by remember { mutableStateOf(true) }
    val specBars = remember { mutableStateListOf<Float>().apply { repeat(19) { add(0f) } } }
    val specPeaks = remember { mutableStateListOf<Float>().apply { repeat(19) { add(0f) } } }
    val peakHoldFrames = remember { IntArray(19) }
    val oscWave = remember { mutableStateListOf<Float>().apply { repeat(75) { add(0f) } } }
    var visPhase by remember { mutableFloatStateOf(0f) }

    val isPlaying = snapshot.status is PlaybackStatus.Playing
    val isPaused = snapshot.status is PlaybackStatus.Paused ||
        (snapshot.item != null && snapshot.intent == PlayIntent.PAUSE && snapshot.status !is PlaybackStatus.Idle)

    LaunchedEffect(isPlaying, isPaused, snapshot.item?.trackId, visMode) {
        var lastFrameNs = 0L
        var marqueeAccMs = 0L
        var blinkAccMs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                val dtMs = if (lastFrameNs == 0L) 16L else ((nowNs - lastFrameNs) / 1_000_000L).coerceIn(1L, 100L)
                lastFrameNs = nowNs
                positionMs = controller.positionMs().coerceAtLeast(0L)

                if (statusBanner != null && android.os.SystemClock.uptimeMillis() > bannerUntilMs) {
                    statusBanner = null
                }

                marqueeAccMs += dtMs
                if (marqueeAccMs >= 150L) {
                    marqueeAccMs = 0L
                    marqueeTick = (marqueeTick + 1) % 10_000
                }

                blinkAccMs += dtMs
                if (blinkAccMs >= 550L) {
                    blinkAccMs = 0L
                    blinkVisible = !blinkVisible
                }

                // Step Winamp 19-band spectrum analyzer & 75-point oscilloscope
                val eq = effects.equalizer
                val preFactor = 1f + (preampDb / 24f)
                if (isPlaying && visMode != VisualizerMode.OFF) {
                    visPhase += dtMs * 0.0085f
                    val trackSeed = (snapshot.item?.trackId?.value?.hashCode() ?: 7) and 0x7FFF
                    val beatKick = ((sin(visPhase * 1.45f) + 1f) * 0.5f).let { it * it }
                    val snareHit = ((sin(visPhase * 2.9f + 1.3f) + 1f) * 0.5f).let { it * it * it }

                    for (b in 0 until 19) {
                        val eqIdx = ((b / 18f) * 9f).roundToInt().coerceIn(0, 9)
                        val eqBoost = if (eq.enabled) 1f + (eq.gainsDb[eqIdx] / 18f) else 1f
                        val bandEnergy = when {
                            b < 4 -> 0.52f + 0.46f * beatKick + 0.12f * sin(visPhase * 3.1f + b)
                            b < 11 -> 0.36f + 0.38f * snareHit + 0.24f * abs(sin(visPhase * (2.2f + b * 0.31f) + trackSeed))
                            else -> 0.24f + 0.42f * abs(cos(visPhase * (4.3f + b * 0.47f) + b))
                        }
                        val target = (bandEnergy * eqBoost * preFactor * 16f).coerceIn(1f, 16f)
                        val cur = specBars[b]
                        val next = if (target >= cur) cur + (target - cur) * 0.62f else (cur - 0.65f).coerceAtLeast(0f)
                        specBars[b] = next
                        if (next >= specPeaks[b]) {
                            specPeaks[b] = next
                            peakHoldFrames[b] = 16
                        } else if (peakHoldFrames[b] > 0) {
                            peakHoldFrames[b]--
                        } else {
                            specPeaks[b] = (specPeaks[b] - 0.28f).coerceAtLeast(0f)
                        }
                    }

                    for (x in 0 until 75) {
                        val t = x * 0.19f
                        val w1 = sin(visPhase * 3.4f + t) * (0.45f + 0.45f * beatKick)
                        val w2 = sin(visPhase * 7.8f - t * 1.7f) * 0.28f
                        val w3 = cos(visPhase * 13.1f + t * 2.9f) * 0.16f
                        oscWave[x] = ((w1 + w2 + w3) * preFactor).coerceIn(-1f, 1f)
                    }
                } else {
                    for (b in 0 until 19) {
                        if (specBars[b] > 0f) specBars[b] = (specBars[b] - 0.85f).coerceAtLeast(0f)
                        if (specPeaks[b] > 0f) specPeaks[b] = (specPeaks[b] - 0.32f).coerceAtLeast(0f)
                    }
                    for (x in 0 until 75) {
                        if (oscWave[x] != 0f) oscWave[x] = oscWave[x] * 0.78f
                    }
                }
            }
            if (!isPlaying && specBars.all { it <= 0.01f } && specPeaks.all { it <= 0.01f }) {
                delay(120L)
            }
        }
    }

    BackHandler {
        if (dialog != WinampDialog.NONE) {
            dialog = WinampDialog.NONE
        }
    }

    val physicalRotation = rememberPhysicalRotation()
    val sideways = abs(physicalRotation) == 90f
    val insets = if (immersive) WindowInsets.displayCutout else WindowInsets.systemBars.union(WindowInsets.displayCutout)

    val activeSkin = skin
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A12))
            .windowInsetsPadding(insets),
    ) {
        if (activeSkin == null) return@Box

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

        val onPlayDefaultOrResume: () -> Unit = {
            if (snapshot.item != null) {
                controller.play()
            } else {
                val songs = (graph.library.songs.value as? LibraryState.Ready)?.tracks.orEmpty()
                if (songs.isNotEmpty()) {
                    graph.catalog.remember(songs)
                    controller.playContext(songs.map { it.id }, 0, "Winamp Library")
                } else {
                    dialog = WinampDialog.ADD_MUSIC
                }
            }
        }

        val onSetSystemVolume: (Float) -> Unit = { frac ->
            val clamped = frac.coerceIn(0f, 1f)
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val target = (clamped * max).roundToInt().coerceIn(0, max)
                runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
            }
            flashBanner("VOLUME: ${(clamped * 100).roundToInt()}%", 900L)
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(rotMod),
        ) {
            if (sideways) {
                // Classic Windows XP 2-column desktop arrangement: Main + EQ on left, Playlist on right
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Top,
                    ) {
                        WinampMainWindow(
                            skin = activeSkin,
                            snapshot = snapshot,
                            positionMs = positionMs,
                            volumeFraction = volState.fraction,
                            balance = balance,
                            shaded = mainShaded,
                            showEq = showEq,
                            showPl = showPl,
                            showRemainingTime = showRemainingTime,
                            blinkVisible = blinkVisible,
                            marqueeTick = marqueeTick,
                            statusBanner = statusBanner,
                            visMode = visMode,
                            specBars = specBars,
                            specPeaks = specPeaks,
                            oscWave = oscWave,
                            onVolumeChange = onSetSystemVolume,
                            onBalanceChange = { b ->
                                balance = b
                                val pct = (abs(b) * 100).roundToInt()
                                val label = when {
                                    pct < 6 -> "BALANCE: CENTER"
                                    b < 0f -> "BALANCE: $pct% LEFT"
                                    else -> "BALANCE: $pct% RIGHT"
                                }
                                flashBanner(label, 900L)
                            },
                            onSeekPreview = { targetMs, durMs ->
                                val pct = if (durMs > 0) ((targetMs * 100L) / durMs).coerceIn(0L, 100L) else 0L
                                flashBanner("SEEK TO: ${formatMmSs(targetMs)}/${formatMmSs(durMs)} ($pct%)", 900L)
                            },
                            onSeekCommit = { controller.seekTo(it) },
                            onToggleTimeMode = { showRemainingTime = !showRemainingTime },
                            onCycleVisMode = {
                                visMode = when (visMode) {
                                    VisualizerMode.SPECTRUM -> VisualizerMode.OSCILLOSCOPE
                                    VisualizerMode.OSCILLOSCOPE -> VisualizerMode.OFF
                                    VisualizerMode.OFF -> VisualizerMode.SPECTRUM
                                }
                                flashBanner("VIS: ${visMode.name}")
                            },
                            onToggleShade = { mainShaded = !mainShaded; haptics.press() },
                            onToggleEq = { showEq = !showEq; haptics.press() },
                            onTogglePl = { showPl = !showPl; haptics.press() },
                            onPrev = { haptics.press(); controller.previous() },
                            onPlay = { haptics.press(); onPlayDefaultOrResume() },
                            onPause = { haptics.press(); controller.togglePlayPause() },
                            onStop = { haptics.press(); controller.pause(); controller.seekTo(0L) },
                            onNext = { haptics.press(); controller.next() },
                            onEject = { haptics.press(); dialog = WinampDialog.ADD_MUSIC },
                            onToggleShuffle = {
                                haptics.press()
                                val next = !snapshot.shuffleEnabled
                                controller.setShuffle(next)
                                flashBanner(if (next) "SHUFFLE: ON" else "SHUFFLE: OFF")
                            },
                            onCycleRepeat = {
                                haptics.press()
                                val next = when (snapshot.repeatMode) {
                                    RepeatMode.OFF -> RepeatMode.ALL
                                    RepeatMode.ALL -> RepeatMode.ONE
                                    RepeatMode.ONE -> RepeatMode.OFF
                                }
                                controller.setRepeat(next)
                                flashBanner("REPEAT: ${next.name}")
                            },
                            onOpenMenu = { haptics.press(); dialog = WinampDialog.SKINS_AND_MENU },
                            onExitWinamp = { haptics.confirm(); graph.deviceSettings.setWinampMode(false) },
                        )
                        if (showEq) {
                            WinampEqualizerWindow(
                                skin = activeSkin,
                                equalizer = effects.equalizer,
                                preampDb = preampDb,
                                eqAuto = eqAuto,
                                shaded = eqShaded,
                                volumeFraction = volState.fraction,
                                balance = balance,
                                onToggleOn = {
                                    haptics.press()
                                    val next = effects.equalizer.copy(enabled = !effects.equalizer.enabled)
                                    graph.deviceSettings.setEqualizer(next)
                                    flashBanner(if (next.enabled) "EQUALIZER: ON" else "EQUALIZER: OFF")
                                },
                                onToggleAuto = {
                                    haptics.press()
                                    eqAuto = !eqAuto
                                    flashBanner(if (eqAuto) "EQ AUTO: ON" else "EQ AUTO: OFF")
                                },
                                onOpenPresets = { haptics.press(); dialog = WinampDialog.PRESETS },
                                onPreampChange = { db ->
                                    preampDb = db
                                    flashBanner("PREAMP: ${formatSignedDb(db)}", 800L)
                                },
                                onBandChange = { band, db ->
                                    val updated = effects.equalizer.withGain(band, db).copy(enabled = true)
                                    graph.deviceSettings.setEqualizer(updated)
                                    flashBanner("EQ ${WINAMP_BAND_LABELS[band]}: ${formatSignedDb(db)}", 800L)
                                },
                                onSnapAllBands = { db ->
                                    haptics.press()
                                    val next = if (db == 0f) {
                                        effects.equalizer.withPreset(EqualizerPreset.FLAT)
                                    } else {
                                        effects.equalizer.copy(
                                            enabled = true,
                                            preset = EqualizerPreset.CUSTOM,
                                            gainsDb = List(10) { db },
                                        )
                                    }
                                    graph.deviceSettings.setEqualizer(next)
                                    flashBanner("EQ ALL: ${formatSignedDb(db)}")
                                },
                                onToggleShade = { eqShaded = !eqShaded; haptics.press() },
                                onClose = { showEq = false; haptics.press() },
                            )
                        }
                    }
                    if (showPl) {
                        WinampPlaylistWindow(
                            skin = activeSkin,
                            queue = queue,
                            snapshot = snapshot,
                            positionMs = positionMs,
                            shaded = plShaded,
                            selectedUid = selectedUid,
                            onSelectAndPlay = { entry ->
                                haptics.press()
                                selectedUid = entry.uid
                                controller.skipTo(entry.uid)
                            },
                            onToggleShade = { plShaded = !plShaded; haptics.press() },
                            onClose = { showPl = false; haptics.press() },
                            onAdd = { haptics.press(); dialog = WinampDialog.ADD_MUSIC },
                            onRem = { haptics.press(); dialog = WinampDialog.REMOVE_MENU },
                            onSel = {
                                haptics.press()
                                selectedUid = snapshot.item?.uid ?: queue.entries.firstOrNull()?.uid
                            },
                            onMisc = { haptics.press(); dialog = WinampDialog.SKINS_AND_MENU },
                            onListOpts = { haptics.press(); dialog = WinampDialog.ADD_MUSIC },
                            onPrev = { haptics.press(); controller.previous() },
                            onPlay = { haptics.press(); onPlayDefaultOrResume() },
                            onPause = { haptics.press(); controller.togglePlayPause() },
                            onStop = { haptics.press(); controller.pause(); controller.seekTo(0L) },
                            onNext = { haptics.press(); controller.next() },
                            onEject = { haptics.press(); dialog = WinampDialog.ADD_MUSIC },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            } else {
                // Classic Portrait Stacked Windows: MAIN + EQUALIZER + PLAYLIST filling the entire phone screen
                Column(modifier = Modifier.fillMaxSize()) {
                    WinampMainWindow(
                        skin = activeSkin,
                        snapshot = snapshot,
                        positionMs = positionMs,
                        volumeFraction = volState.fraction,
                        balance = balance,
                        shaded = mainShaded,
                        showEq = showEq,
                        showPl = showPl,
                        showRemainingTime = showRemainingTime,
                        blinkVisible = blinkVisible,
                        marqueeTick = marqueeTick,
                        statusBanner = statusBanner,
                        visMode = visMode,
                        specBars = specBars,
                        specPeaks = specPeaks,
                        oscWave = oscWave,
                        onVolumeChange = onSetSystemVolume,
                        onBalanceChange = { b ->
                            balance = b
                            val pct = (abs(b) * 100).roundToInt()
                            val label = when {
                                pct < 6 -> "BALANCE: CENTER"
                                b < 0f -> "BALANCE: $pct% LEFT"
                                else -> "BALANCE: $pct% RIGHT"
                            }
                            flashBanner(label, 900L)
                        },
                        onSeekPreview = { targetMs, durMs ->
                            val pct = if (durMs > 0) ((targetMs * 100L) / durMs).coerceIn(0L, 100L) else 0L
                            flashBanner("SEEK TO: ${formatMmSs(targetMs)}/${formatMmSs(durMs)} ($pct%)", 900L)
                        },
                        onSeekCommit = { controller.seekTo(it) },
                        onToggleTimeMode = { showRemainingTime = !showRemainingTime },
                        onCycleVisMode = {
                            visMode = when (visMode) {
                                VisualizerMode.SPECTRUM -> VisualizerMode.OSCILLOSCOPE
                                VisualizerMode.OSCILLOSCOPE -> VisualizerMode.OFF
                                VisualizerMode.OFF -> VisualizerMode.SPECTRUM
                            }
                            flashBanner("VIS: ${visMode.name}")
                        },
                        onToggleShade = { mainShaded = !mainShaded; haptics.press() },
                        onToggleEq = { showEq = !showEq; haptics.press() },
                        onTogglePl = { showPl = !showPl; haptics.press() },
                        onPrev = { haptics.press(); controller.previous() },
                        onPlay = { haptics.press(); onPlayDefaultOrResume() },
                        onPause = { haptics.press(); controller.togglePlayPause() },
                        onStop = { haptics.press(); controller.pause(); controller.seekTo(0L) },
                        onNext = { haptics.press(); controller.next() },
                        onEject = { haptics.press(); dialog = WinampDialog.ADD_MUSIC },
                        onToggleShuffle = {
                            haptics.press()
                            val next = !snapshot.shuffleEnabled
                            controller.setShuffle(next)
                            flashBanner(if (next) "SHUFFLE: ON" else "SHUFFLE: OFF")
                        },
                        onCycleRepeat = {
                            haptics.press()
                            val next = when (snapshot.repeatMode) {
                                RepeatMode.OFF -> RepeatMode.ALL
                                RepeatMode.ALL -> RepeatMode.ONE
                                RepeatMode.ONE -> RepeatMode.OFF
                            }
                            controller.setRepeat(next)
                            flashBanner("REPEAT: ${next.name}")
                        },
                        onOpenMenu = { haptics.press(); dialog = WinampDialog.SKINS_AND_MENU },
                        onExitWinamp = { haptics.confirm(); graph.deviceSettings.setWinampMode(false) },
                    )

                    if (showEq) {
                        WinampEqualizerWindow(
                            skin = activeSkin,
                            equalizer = effects.equalizer,
                            preampDb = preampDb,
                            eqAuto = eqAuto,
                            shaded = eqShaded,
                            volumeFraction = volState.fraction,
                            balance = balance,
                            onToggleOn = {
                                haptics.press()
                                val next = effects.equalizer.copy(enabled = !effects.equalizer.enabled)
                                graph.deviceSettings.setEqualizer(next)
                                flashBanner(if (next.enabled) "EQUALIZER: ON" else "EQUALIZER: OFF")
                            },
                            onToggleAuto = {
                                haptics.press()
                                eqAuto = !eqAuto
                                flashBanner(if (eqAuto) "EQ AUTO: ON" else "EQ AUTO: OFF")
                            },
                            onOpenPresets = { haptics.press(); dialog = WinampDialog.PRESETS },
                            onPreampChange = { db ->
                                preampDb = db
                                flashBanner("PREAMP: ${formatSignedDb(db)}", 800L)
                            },
                            onBandChange = { band, db ->
                                val updated = effects.equalizer.withGain(band, db).copy(enabled = true)
                                graph.deviceSettings.setEqualizer(updated)
                                flashBanner("EQ ${WINAMP_BAND_LABELS[band]}: ${formatSignedDb(db)}", 800L)
                            },
                            onSnapAllBands = { db ->
                                haptics.press()
                                val next = if (db == 0f) {
                                    effects.equalizer.withPreset(EqualizerPreset.FLAT)
                                } else {
                                    effects.equalizer.copy(
                                        enabled = true,
                                        preset = EqualizerPreset.CUSTOM,
                                        gainsDb = List(10) { db },
                                    )
                                }
                                graph.deviceSettings.setEqualizer(next)
                                flashBanner("EQ ALL: ${formatSignedDb(db)}")
                            },
                            onToggleShade = { eqShaded = !eqShaded; haptics.press() },
                            onClose = { showEq = false; haptics.press() },
                        )
                    }

                    if (showPl) {
                        WinampPlaylistWindow(
                            skin = activeSkin,
                            queue = queue,
                            snapshot = snapshot,
                            positionMs = positionMs,
                            shaded = plShaded,
                            selectedUid = selectedUid,
                            onSelectAndPlay = { entry ->
                                haptics.press()
                                selectedUid = entry.uid
                                controller.skipTo(entry.uid)
                            },
                            onToggleShade = { plShaded = !plShaded; haptics.press() },
                            onClose = { showPl = false; haptics.press() },
                            onAdd = { haptics.press(); dialog = WinampDialog.ADD_MUSIC },
                            onRem = { haptics.press(); dialog = WinampDialog.REMOVE_MENU },
                            onSel = {
                                haptics.press()
                                selectedUid = snapshot.item?.uid ?: queue.entries.firstOrNull()?.uid
                            },
                            onMisc = { haptics.press(); dialog = WinampDialog.SKINS_AND_MENU },
                            onListOpts = { haptics.press(); dialog = WinampDialog.ADD_MUSIC },
                            onPrev = { haptics.press(); controller.previous() },
                            onPlay = { haptics.press(); onPlayDefaultOrResume() },
                            onPause = { haptics.press(); controller.togglePlayPause() },
                            onStop = { haptics.press(); controller.pause(); controller.seekTo(0L) },
                            onNext = { haptics.press(); controller.next() },
                            onEject = { haptics.press(); dialog = WinampDialog.ADD_MUSIC },
                            modifier = if (plShaded) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth(),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            // Winamp Classic Retro Modal Popups
            when (dialog) {
                WinampDialog.NONE -> Unit
                WinampDialog.PRESETS -> WinampPresetsModal(
                    current = effects.equalizer.preset,
                    onPick = { preset ->
                        haptics.confirm()
                        graph.deviceSettings.setEqualizer(
                            effects.equalizer.withPreset(preset).copy(enabled = preset != EqualizerPreset.FLAT || effects.equalizer.enabled),
                        )
                        flashBanner("PRESET: ${preset.label}")
                        dialog = WinampDialog.NONE
                    },
                    onDismiss = { dialog = WinampDialog.NONE },
                )
                WinampDialog.SKINS_AND_MENU -> WinampSkinsAndOptionsModal(
                    skins = availableSkins,
                    activeSkinId = skinId,
                    onPickSkin = { chosen ->
                        haptics.confirm()
                        graph.deviceSettings.setWinampSkin(chosen.id)
                        flashBanner("SKIN: ${chosen.label}")
                        dialog = WinampDialog.NONE
                    },
                    onImportSkin = {
                        haptics.press()
                        skinPickerLauncher.launch(arrayOf("*/*"))
                    },
                    onSaveQueueAsPlaylist = {
                        if (queue.entries.isNotEmpty()) {
                            scope.launch {
                                val name = "Winamp Mix ${java.text.SimpleDateFormat("HH:mm", Locale.ROOT).format(java.util.Date())}"
                                graph.playlists.create(name, queue.entries.map { it.trackId })
                                flashBanner("SAVED: $name")
                            }
                        }
                        dialog = WinampDialog.NONE
                    },
                    onExitWinamp = {
                        haptics.confirm()
                        dialog = WinampDialog.NONE
                        graph.deviceSettings.setWinampMode(false)
                    },
                    onDismiss = { dialog = WinampDialog.NONE },
                )
                WinampDialog.REMOVE_MENU -> WinampRemoveModal(
                    hasSelection = selectedUid != null,
                    hasEntries = queue.entries.isNotEmpty(),
                    onRemoveSelected = {
                        selectedUid?.let { uid ->
                            controller.remove(setOf(uid))
                            selectedUid = null
                            flashBanner("REMOVED TRACK")
                        }
                        dialog = WinampDialog.NONE
                    },
                    onCropToCurrent = {
                        val curUid = snapshot.item?.uid
                        if (curUid != null) {
                            val others = queue.entries.map { it.uid }.filter { it != curUid }.toSet()
                            if (others.isNotEmpty()) controller.remove(others)
                            flashBanner("CROPPED PLAYLIST")
                        }
                        dialog = WinampDialog.NONE
                    },
                    onClearUpcoming = {
                        controller.clearUpcoming()
                        flashBanner("CLEARED UPCOMING")
                        dialog = WinampDialog.NONE
                    },
                    onDismiss = { dialog = WinampDialog.NONE },
                )
                WinampDialog.ADD_MUSIC -> WinampAddMusicModal(
                    graph = graph,
                    controller = controller,
                    onFlash = ::flashBanner,
                    onDismiss = { dialog = WinampDialog.NONE },
                )
            }
        }
    }
}

@Composable
private fun WinampMainWindow(
    skin: WinampSkin,
    snapshot: PlaybackSnapshot,
    positionMs: Long,
    volumeFraction: Float,
    balance: Float,
    shaded: Boolean,
    showEq: Boolean,
    showPl: Boolean,
    showRemainingTime: Boolean,
    blinkVisible: Boolean,
    marqueeTick: Int,
    statusBanner: String?,
    visMode: VisualizerMode,
    specBars: List<Float>,
    specPeaks: List<Float>,
    oscWave: List<Float>,
    onVolumeChange: (Float) -> Unit,
    onBalanceChange: (Float) -> Unit,
    onSeekPreview: (Long, Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onToggleTimeMode: () -> Unit,
    onCycleVisMode: () -> Unit,
    onToggleShade: () -> Unit,
    onToggleEq: () -> Unit,
    onTogglePl: () -> Unit,
    onPrev: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onEject: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenMenu: () -> Unit,
    onExitWinamp: () -> Unit,
) {
    val logicalH = if (shaded) SHADE_H else MAIN_H
    var pressedHit by remember { mutableStateOf<MainHit?>(null) }
    var draggingSeekFrac by remember { mutableStateOf<Float?>(null) }

    val durationMs = (snapshot.item?.durationMs ?: 0L).coerceAtLeast(0L)
    val liveSeekFrac = draggingSeekFrac ?: if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    val unicodePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val winHeightDp: Dp = maxWidth * (logicalH / WINAMP_W)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(winHeightDp)
                .pointerInput(shaded, durationMs) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val scale = size.width / WINAMP_W
                        val lx = down.position.x / scale
                        val ly = down.position.y / scale
                        val hit = hitTestMain(lx, ly, shaded)
                        pressedHit = hit

                        if (hit == MainHit.VOLUME) {
                            onVolumeChange(((lx - 107f) / 65f).coerceIn(0f, 1f))
                        } else if (hit == MainHit.BALANCE) {
                            val raw = (((lx - 177f) / 38f) * 2f - 1f).coerceIn(-1f, 1f)
                            onBalanceChange(if (abs(raw) < 0.08f) 0f else raw)
                        } else if (hit == MainHit.POSITION && snapshot.item != null && durationMs > 0L) {
                            val f = if (shaded) ((lx - 226f) / 17f).coerceIn(0f, 1f) else ((lx - 16f) / 248f).coerceIn(0f, 1f)
                            draggingSeekFrac = f
                            onSeekPreview((f * durationMs).toLong(), durationMs)
                        }

                        var upPos = down.position
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            upPos = ch.position
                            if (!ch.pressed) {
                                ch.consume()
                                break
                            }
                            val mx = ch.position.x / scale
                            when (hit) {
                                MainHit.VOLUME -> {
                                    ch.consume()
                                    onVolumeChange(((mx - 107f) / 65f).coerceIn(0f, 1f))
                                }
                                MainHit.BALANCE -> {
                                    ch.consume()
                                    val raw = (((mx - 177f) / 38f) * 2f - 1f).coerceIn(-1f, 1f)
                                    onBalanceChange(if (abs(raw) < 0.08f) 0f else raw)
                                }
                                MainHit.POSITION -> if (snapshot.item != null && durationMs > 0L) {
                                    ch.consume()
                                    val f = if (shaded) ((mx - 226f) / 17f).coerceIn(0f, 1f) else ((mx - 16f) / 248f).coerceIn(0f, 1f)
                                    draggingSeekFrac = f
                                    onSeekPreview((f * durationMs).toLong(), durationMs)
                                }
                                else -> Unit
                            }
                        }

                        val finalSeek = draggingSeekFrac
                        draggingSeekFrac = null
                        pressedHit = null

                        if (hit == MainHit.POSITION && finalSeek != null && durationMs > 0L) {
                            onSeekCommit((finalSeek * durationMs).toLong())
                        } else if (hit != null && hit != MainHit.VOLUME && hit != MainHit.BALANCE) {
                            val ux = upPos.x / scale
                            val uy = upPos.y / scale
                            if (hitTestMain(ux, uy, shaded) == hit) {
                                when (hit) {
                                    MainHit.MENU, MainHit.CLUTTER_O, MainHit.ABOUT_BOLT -> onOpenMenu()
                                    MainHit.MINIMIZE, MainHit.CLOSE -> onExitWinamp()
                                    MainHit.SHADE, MainHit.CLUTTER_D -> onToggleShade()
                                    MainHit.CLUTTER_V, MainHit.VISUALIZER -> onCycleVisMode()
                                    MainHit.TIME -> onToggleTimeMode()
                                    MainHit.EQ_TOGGLE -> onToggleEq()
                                    MainHit.PL_TOGGLE -> onTogglePl()
                                    MainHit.PREV -> onPrev()
                                    MainHit.PLAY -> onPlay()
                                    MainHit.PAUSE -> onPause()
                                    MainHit.STOP -> onStop()
                                    MainHit.NEXT -> onNext()
                                    MainHit.EJECT -> onEject()
                                    MainHit.SHUFFLE -> onToggleShuffle()
                                    MainHit.REPEAT -> onCycleRepeat()
                                    else -> Unit
                                }
                            }
                        }
                    }
                },
        ) {
            val s = size.width / WINAMP_W

            if (shaded) {
                // Windowshade 275×14 compact mode
                drawWinampSprite(skin.titlebar, 27, 29, 275, 14, 0f, 0f, scale = s)
                drawTitlebarButtons(skin, pressedHit, shaded = true, scale = s)

                val item = snapshot.item
                if (item != null) {
                    val dispMs = if (showRemainingTime && durationMs > 0L) -(durationMs - positionMs).coerceAtLeast(0L) else positionMs
                    val timeStr = formatShadeTime(dispMs)
                    drawWinampText(skin.text, timeStr, 127f, 4f, maxChars = 6, scale = s)

                    drawWinampSprite(skin.titlebar, 0, 36, 17, 7, 226f, 4f, scale = s)
                    val thumbX = 226f + (liveSeekFrac * 14f)
                    val thumbSrcX = when {
                        liveSeekFrac < 0.33f -> 17
                        liveSeekFrac < 0.66f -> 20
                        else -> 23
                    }
                    drawWinampSprite(skin.titlebar, thumbSrcX, 36, 3, 7, thumbX, 4f, scale = s)
                }
                return@Canvas
            }

            // 1. Main background + Active Titlebar + Clutter bar
            drawWinampSprite(skin.main, 0, 0, 275, 116, 0f, 0f, scale = s)
            drawWinampSprite(skin.titlebar, 27, 0, 275, 14, 0f, 0f, scale = s)
            drawTitlebarButtons(skin, pressedHit, shaded = false, scale = s)
            drawWinampSprite(skin.titlebar, 304, 0, 8, 43, 10f, 22f, scale = s)

            // 2. Play/Pause/Stop indicator LED & 7-segment LCD Time
            val item = snapshot.item
            val isPlaying = snapshot.status is PlaybackStatus.Playing
            val isPaused = snapshot.status is PlaybackStatus.Paused ||
                (item != null && snapshot.intent == PlayIntent.PAUSE && snapshot.status !is PlaybackStatus.Idle)

            when {
                isPlaying -> {
                    drawWinampSprite(skin.playpaus, 0, 0, 9, 9, 26f, 28f, scale = s)
                    drawWinampSprite(skin.playpaus, 39, 0, 3, 9, 24f, 28f, scale = s)
                }
                isPaused -> drawWinampSprite(skin.playpaus, 9, 0, 9, 9, 26f, 28f, scale = s)
                else -> drawWinampSprite(skin.playpaus, 18, 0, 9, 9, 26f, 28f, scale = s)
            }

            if (item != null && (!isPaused || blinkVisible)) {
                val rawSec = if (showRemainingTime && durationMs > 0L) {
                    ((durationMs - positionMs).coerceAtLeast(0L) / 1000L).toInt()
                } else {
                    (positionMs / 1000L).toInt()
                }
                val mins = (rawSec / 60).coerceIn(0, 99)
                val secs = (rawSec % 60).coerceIn(0, 59)

                val numSheet = skin.numsEx ?: skin.numbers
                if (skin.numsEx != null) {
                    val minusSrcX = if (showRemainingTime && durationMs > 0L) 99 else 90
                    drawWinampSprite(numSheet, minusSrcX, 0, 9, 13, 36f, 26f, scale = s)
                } else {
                    val minusSrcX = if (showRemainingTime && durationMs > 0L) 20 else 9
                    drawWinampSprite(skin.numbers, minusSrcX, 6, 5, 1, 38f, 32f, scale = s)
                }

                drawWinampSprite(numSheet, (mins / 10) * 9, 0, 9, 13, 48f, 26f, scale = s)
                drawWinampSprite(numSheet, (mins % 10) * 9, 0, 9, 13, 60f, 26f, scale = s)
                drawWinampSprite(numSheet, (secs / 10) * 9, 0, 9, 13, 78f, 26f, scale = s)
                drawWinampSprite(numSheet, (secs % 10) * 9, 0, 9, 13, 90f, 26f, scale = s)
            }

            // 3. 76×16 Spectrum Analyzer / Oscilloscope LCD box at (24, 43)
            drawVisualizer(skin, visMode, specBars, specPeaks, oscWave, scale = s)

            // 4. Scrolling Song Title Marquee at (111, 24, 154×6)
            val displayTitle = statusBanner ?: if (item != null) {
                val durPart = if (durationMs > 0L) " (${formatMmSs(durationMs)})" else ""
                val artistPart = item.artistDisplay.takeIf { it.isNotBlank() }?.let { "$it - " }.orEmpty()
                "${item.indexInQueue + 1}. $artistPart${item.title}$durPart  ***  "
            } else {
                "WINAMP 2.91 - CHORT EDITION  ***  TAP EJECT OR ADD TO LOAD MUSIC  ***  "
            }

            if (statusBanner != null) {
                drawWinampText(skin.text, displayTitle, 111f, 24f, maxChars = 30, scale = s)
            } else if (WinampTextFont.canRenderAll(displayTitle)) {
                val loop = if (displayTitle.length > 30) {
                    val doubled = displayTitle + displayTitle
                    val off = marqueeTick % displayTitle.length
                    doubled.substring(off, off + 30)
                } else displayTitle
                drawWinampText(skin.text, loop, 111f, 24f, maxChars = 30, scale = s)
            } else {
                // Crisp pixel-styled Unicode fallback for Arabic / Cyrillic / non-ASCII titles
                clipRect(
                    left = 111f * s,
                    top = 22f * s,
                    right = 265f * s,
                    bottom = 32f * s,
                ) {
                    unicodePaint.color = skin.playlistNormal.toArgb()
                    unicodePaint.textSize = 6.2f * s
                    val loop = displayTitle + "   " + displayTitle
                    val textW = unicodePaint.measureText(displayTitle + "   ").coerceAtLeast(1f)
                    val pxOff = ((marqueeTick * 4f * s) % textW)
                    drawContext.canvas.nativeCanvas.drawText(loop, 111f * s - pxOff, 29.5f * s, unicodePaint)
                }
            }

            // 5. Bitrate (kbps), Sample rate (kHz), and Mono/Stereo LEDs
            if (item != null) {
                val q = snapshot.quality.actualMedia ?: snapshot.quality.sourceClaimed
                val kbpsStr = ((q?.bitrateKbps ?: 320).coerceIn(1, 999)).toString()
                val khzStr = (((q?.sampleRateHz ?: 44_100) / 1000).coerceIn(8, 99)).toString()
                drawWinampText(skin.text, kbpsStr, 111f, 43f, maxChars = 3, scale = s, rightAlignWidthChars = 3)
                drawWinampText(skin.text, khzStr, 156f, 43f, maxChars = 2, scale = s, rightAlignWidthChars = 2)

                val isMono = q?.channels == 1
                drawWinampSprite(skin.monoster, 29, if (isMono) 0 else 12, 27, 12, 212f, 41f, scale = s)
                drawWinampSprite(skin.monoster, 0, if (!isMono) 0 else 12, 29, 12, 239f, 41f, scale = s)
            } else {
                drawWinampSprite(skin.monoster, 29, 12, 27, 12, 212f, 41f, scale = s)
                drawWinampSprite(skin.monoster, 0, 12, 29, 12, 239f, 41f, scale = s)
            }

            // 6. Volume Slider (107, 57, 68×13) & Balance Slider (177, 57, 38×13)
            val volFrame = (volumeFraction.coerceIn(0f, 1f) * 27f).roundToInt().coerceIn(0, 27)
            drawWinampSprite(skin.volume, 0, volFrame * 15, 68, 13, 107f, 57f, scale = s)
            val volThumbX = 107f + volumeFraction.coerceIn(0f, 1f) * 51f
            val volThumbSrcX = if (pressedHit == MainHit.VOLUME) 0 else 15
            if (skin.volume.height >= 433) {
                drawWinampSprite(skin.volume, volThumbSrcX, 422, 14, 11, volThumbX, 58f, scale = s)
            }

            val balFrame = (abs(balance).coerceIn(0f, 1f) * 27f).roundToInt().coerceIn(0, 27)
            drawWinampSprite(skin.balance, 9, balFrame * 15, 38, 13, 177f, 57f, scale = s)
            val balThumbX = 177f + ((balance.coerceIn(-1f, 1f) + 1f) * 0.5f) * 24f
            val balThumbSrcX = if (pressedHit == MainHit.BALANCE) 0 else 15
            if (skin.balance.height >= 433) {
                drawWinampSprite(skin.balance, balThumbSrcX, 422, 14, 11, balThumbX, 58f, scale = s)
            }

            // 7. EQ (219, 58, 23×12) & PL (242, 58, 23×12) toggle buttons
            val eqSrcX = if (pressedHit == MainHit.EQ_TOGGLE) 46 else 0
            val eqSrcY = if (showEq) 73 else 61
            drawWinampSprite(skin.shufrep, eqSrcX, eqSrcY, 23, 12, 219f, 58f, scale = s)

            val plSrcX = if (pressedHit == MainHit.PL_TOGGLE) 69 else 23
            val plSrcY = if (showPl) 73 else 61
            drawWinampSprite(skin.shufrep, plSrcX, plSrcY, 23, 12, 242f, 58f, scale = s)

            // 8. Position Seek Bar (16, 72, 248×10)
            drawWinampSprite(skin.posbar, 0, 0, 248, 10, 16f, 72f, scale = s)
            if (item != null) {
                val posThumbX = 16f + liveSeekFrac * 219f
                val posThumbSrcX = if (pressedHit == MainHit.POSITION) 278 else 248
                drawWinampSprite(skin.posbar, posThumbSrcX, 0, 29, 10, posThumbX, 72f, scale = s)
            }

            // 9. Transport Control Buttons (CBUTTONS.BMP)
            drawWinampSprite(skin.cbuttons, 0, if (pressedHit == MainHit.PREV) 18 else 0, 23, 18, 16f, 88f, scale = s)
            drawWinampSprite(skin.cbuttons, 23, if (pressedHit == MainHit.PLAY) 18 else 0, 23, 18, 39f, 88f, scale = s)
            drawWinampSprite(skin.cbuttons, 46, if (pressedHit == MainHit.PAUSE) 18 else 0, 23, 18, 62f, 88f, scale = s)
            drawWinampSprite(skin.cbuttons, 69, if (pressedHit == MainHit.STOP) 18 else 0, 23, 18, 85f, 88f, scale = s)
            drawWinampSprite(skin.cbuttons, 92, if (pressedHit == MainHit.NEXT) 18 else 0, 22, 18, 108f, 88f, scale = s)
            drawWinampSprite(skin.cbuttons, 114, if (pressedHit == MainHit.EJECT) 16 else 0, 22, 16, 136f, 89f, scale = s)

            // 10. SHUFFLE (164, 89, 47×15) & REPEAT (210, 89, 28×15)
            val shufY = when {
                snapshot.shuffleEnabled && pressedHit == MainHit.SHUFFLE -> 45
                snapshot.shuffleEnabled -> 30
                pressedHit == MainHit.SHUFFLE -> 15
                else -> 0
            }
            drawWinampSprite(skin.shufrep, 28, shufY, 47, 15, 164f, 89f, scale = s)

            val repOn = snapshot.repeatMode != RepeatMode.OFF
            val repY = when {
                repOn && pressedHit == MainHit.REPEAT -> 45
                repOn -> 30
                pressedHit == MainHit.REPEAT -> 15
                else -> 0
            }
            drawWinampSprite(skin.shufrep, 0, repY, 28, 15, 210f, 89f, scale = s)
        }
    }
}

private fun DrawScope.drawTitlebarButtons(
    skin: WinampSkin,
    pressedHit: MainHit?,
    shaded: Boolean,
    scale: Float,
) {
    drawWinampSprite(skin.titlebar, 0, if (pressedHit == MainHit.MENU) 9 else 0, 9, 9, 6f, 3f, scale = scale)
    drawWinampSprite(skin.titlebar, 9, if (pressedHit == MainHit.MINIMIZE) 9 else 0, 9, 9, 244f, 3f, scale = scale)
    val shadeSrcX = if (pressedHit == MainHit.SHADE) 9 else 0
    val shadeSrcY = if (shaded) 27 else 18
    drawWinampSprite(skin.titlebar, shadeSrcX, shadeSrcY, 9, 9, 254f, 3f, scale = scale)
    drawWinampSprite(skin.titlebar, 18, if (pressedHit == MainHit.CLOSE) 9 else 0, 9, 9, 264f, 3f, scale = scale)
}

private fun DrawScope.drawVisualizer(
    skin: WinampSkin,
    mode: VisualizerMode,
    bars: List<Float>,
    peaks: List<Float>,
    wave: List<Float>,
    scale: Float,
) {
    val vx = 24f
    val vy = 43f
    val vw = 76f
    val vh = 16f
    val colors = skin.visColors
    drawRect(
        color = colors[0],
        topLeft = Offset(vx * scale, vy * scale),
        size = Size(vw * scale, vh * scale),
    )
    if (mode == VisualizerMode.OFF) return

    // Classic 2px grey dot-matrix background
    val dotColor = colors[1]
    val dotPx = scale.coerceAtLeast(1f)
    var gx = 0
    while (gx < 76) {
        var gy = 0
        while (gy < 16) {
            drawRect(
                color = dotColor,
                topLeft = Offset((vx + gx) * scale, (vy + gy) * scale),
                size = Size(dotPx, dotPx),
            )
            gy += 2
        }
        gx += 2
    }

    if (mode == VisualizerMode.SPECTRUM) {
        for (i in 0 until 19) {
            val bx = vx + i * 4f
            val hRows = bars.getOrElse(i) { 0f }.roundToInt().coerceIn(0, 16)
            for (rowFromBottom in 0 until hRows) {
                val yRow = 15 - rowFromBottom
                val colorIdx = (2 + yRow).coerceIn(2, 17)
                drawRect(
                    color = colors[colorIdx],
                    topLeft = Offset(bx * scale, (vy + yRow) * scale),
                    size = Size(3f * scale, (1f * scale).coerceAtLeast(1f)),
                )
            }
            val peakRowFromBottom = peaks.getOrElse(i) { 0f }.roundToInt().coerceIn(0, 16)
            if (peakRowFromBottom > 0) {
                val py = (16 - peakRowFromBottom).coerceIn(0, 15)
                drawRect(
                    color = colors[23],
                    topLeft = Offset(bx * scale, (vy + py) * scale),
                    size = Size(3f * scale, (1f * scale).coerceAtLeast(1f)),
                )
            }
        }
    } else if (mode == VisualizerMode.OSCILLOSCOPE) {
        for (x in 0 until 75) {
            val v = wave.getOrElse(x) { 0f }
            val yRow = ((1f - (v + 1f) * 0.5f) * 15f).roundToInt().coerceIn(0, 15)
            val dist = abs(yRow - 7).coerceIn(0, 4)
            val oscColor = colors[(18 + dist).coerceIn(18, 22)]
            drawRect(
                color = oscColor,
                topLeft = Offset((vx + x) * scale, (vy + yRow) * scale),
                size = Size((1.2f * scale).coerceAtLeast(1f), (1.4f * scale).coerceAtLeast(1f)),
            )
        }
    }
}

private fun hitTestMain(x: Float, y: Float, shaded: Boolean): MainHit? {
    if (y in 0f..14f) {
        return when {
            x in 3f..18f -> MainHit.MENU
            x in 241f..251f -> MainHit.MINIMIZE
            x in 251f..261f -> MainHit.SHADE
            x in 261f..274f -> MainHit.CLOSE
            shaded && x in 168f..176f -> MainHit.PREV
            shaded && x in 176f..186f -> MainHit.PLAY
            shaded && x in 186f..195f -> MainHit.PAUSE
            shaded && x in 195f..204f -> MainHit.STOP
            shaded && x in 204f..215f -> MainHit.NEXT
            shaded && x in 215f..225f -> MainHit.EJECT
            shaded && x in 225f..242f -> MainHit.POSITION
            shaded && x in 125f..167f -> MainHit.TIME
            else -> null
        }
    }
    if (shaded) return null

    return when {
        x in 8f..20f && y in 22f..33f -> MainHit.CLUTTER_O
        x in 8f..20f && y in 45f..55f -> MainHit.CLUTTER_D
        x in 8f..20f && y in 55f..66f -> MainHit.CLUTTER_V
        x in 35f..102f && y in 22f..40f -> MainHit.TIME
        x in 22f..102f && y in 41f..61f -> MainHit.VISUALIZER
        x in 105f..176f && y in 54f..71f -> MainHit.VOLUME
        x in 176f..217f && y in 54f..71f -> MainHit.BALANCE
        x in 218f..241f && y in 55f..71f -> MainHit.EQ_TOGGLE
        x in 241f..268f && y in 55f..71f -> MainHit.PL_TOGGLE
        x in 14f..266f && y in 70f..84f -> MainHit.POSITION
        x in 14f..39f && y in 86f..109f -> MainHit.PREV
        x in 39f..62f && y in 86f..109f -> MainHit.PLAY
        x in 62f..85f && y in 86f..109f -> MainHit.PAUSE
        x in 85f..108f && y in 86f..109f -> MainHit.STOP
        x in 108f..132f && y in 86f..109f -> MainHit.NEXT
        x in 134f..160f && y in 86f..109f -> MainHit.EJECT
        x in 162f..210f && y in 86f..109f -> MainHit.SHUFFLE
        x in 210f..242f && y in 86f..109f -> MainHit.REPEAT
        x in 248f..272f && y in 86f..112f -> MainHit.ABOUT_BOLT
        else -> null
    }
}

private val WINAMP_BAND_LABELS = listOf("70Hz", "180Hz", "320Hz", "600Hz", "1K", "3K", "6K", "12K", "14K", "16K")

@Composable
private fun WinampEqualizerWindow(
    skin: WinampSkin,
    equalizer: EqualizerSettings,
    preampDb: Float,
    eqAuto: Boolean,
    shaded: Boolean,
    volumeFraction: Float,
    balance: Float,
    onToggleOn: () -> Unit,
    onToggleAuto: () -> Unit,
    onOpenPresets: () -> Unit,
    onPreampChange: (Float) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onSnapAllBands: (Float) -> Unit,
    onToggleShade: () -> Unit,
    onClose: () -> Unit,
) {
    val logicalH = if (shaded) SHADE_H else EQ_H
    var pressedHit by remember { mutableStateOf<EqHit?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val winHeightDp: Dp = maxWidth * (logicalH / WINAMP_W)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(winHeightDp)
                .pointerInput(shaded, equalizer) {
                    fun yToDb(ly: Float): Float {
                        val norm = ((ly - 39f) / 51f).coerceIn(0f, 1f)
                        return ((1f - norm * 2f) * EqualizerSettings.MAX_GAIN_DB)
                            .coerceIn(-EqualizerSettings.MAX_GAIN_DB, EqualizerSettings.MAX_GAIN_DB)
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val scale = size.width / WINAMP_W
                        val lx = down.position.x / scale
                        val ly = down.position.y / scale
                        val hit = hitTestEq(lx, ly, shaded)
                        pressedHit = hit

                        fun applySliderAt(px: Float, py: Float, activeHit: EqHit?) {
                            if (activeHit == EqHit.PREAMP) {
                                onPreampChange(yToDb(py))
                            } else if (activeHit != null && activeHit.ordinal >= EqHit.BAND_0.ordinal) {
                                // Allow smooth horizontal sweeping across all 10 EQ bands in one gesture!
                                val sweptBand = ((px - 75f) / 18f).toInt().coerceIn(0, 9)
                                onBandChange(sweptBand, yToDb(py))
                            }
                        }

                        applySliderAt(lx, ly, hit)

                        var upPos = down.position
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            upPos = ch.position
                            if (!ch.pressed) {
                                ch.consume()
                                break
                            }
                            if (hit == EqHit.PREAMP || (hit != null && hit.ordinal >= EqHit.BAND_0.ordinal)) {
                                ch.consume()
                                applySliderAt(ch.position.x / scale, ch.position.y / scale, hit)
                            }
                        }

                        pressedHit = null
                        val ux = upPos.x / scale
                        val uy = upPos.y / scale
                        if (hit != null && hitTestEq(ux, uy, shaded) == hit) {
                            when (hit) {
                                EqHit.SHADE -> onToggleShade()
                                EqHit.CLOSE -> onClose()
                                EqHit.ON -> onToggleOn()
                                EqHit.AUTO -> onToggleAuto()
                                EqHit.PRESETS -> onOpenPresets()
                                EqHit.RESET_PLUS12 -> onSnapAllBands(12f)
                                EqHit.RESET_ZERO -> onSnapAllBands(0f)
                                EqHit.RESET_MINUS12 -> onSnapAllBands(-12f)
                                else -> Unit
                            }
                        }
                    }
                },
        ) {
            val s = size.width / WINAMP_W
            if (shaded) {
                val eqEx = skin.eqEx
                if (eqEx != null) {
                    drawWinampSprite(eqEx, 0, 0, 275, 14, 0f, 0f, scale = s)
                    val volX = 61f + volumeFraction.coerceIn(0f, 1f) * 94f
                    drawWinampSprite(eqEx, 4, 30, 3, 7, volX, 4f, scale = s)
                    val balX = 164f + ((balance.coerceIn(-1f, 1f) + 1f) * 0.5f) * 40f
                    drawWinampSprite(eqEx, 14, 30, 3, 7, balX, 4f, scale = s)
                    if (pressedHit == EqHit.SHADE) drawWinampSprite(eqEx, 1, 38, 9, 9, 254f, 3f, scale = s)
                    if (pressedHit == EqHit.CLOSE) drawWinampSprite(eqEx, 11, 47, 9, 9, 264f, 3f, scale = s)
                } else {
                    drawWinampSprite(skin.eqmain, 0, 134, 275, 14, 0f, 0f, scale = s)
                }
                return@Canvas
            }

            // 1. Equalizer frame + Active Titlebar
            drawWinampSprite(skin.eqmain, 0, 0, 275, 116, 0f, 0f, scale = s)
            drawWinampSprite(skin.eqmain, 0, 134, 275, 14, 0f, 0f, scale = s)
            if (pressedHit == EqHit.SHADE) {
                val eqEx = skin.eqEx
                if (eqEx != null) drawWinampSprite(eqEx, 1, 47, 9, 9, 254f, 3f, scale = s)
            }
            if (pressedHit == EqHit.CLOSE) {
                drawWinampSprite(skin.eqmain, 0, 125, 9, 9, 264f, 3f, scale = s)
            }

            // 2. ON (14, 18, 26×12), AUTO (40, 18, 32×12), PRESETS (217, 18, 44×12)
            val onSrcX = when {
                equalizer.enabled && pressedHit == EqHit.ON -> 187
                equalizer.enabled -> 69
                pressedHit == EqHit.ON -> 128
                else -> 10
            }
            drawWinampSprite(skin.eqmain, onSrcX, 119, 26, 12, 14f, 18f, scale = s)

            val autoSrcX = when {
                eqAuto && pressedHit == EqHit.AUTO -> 213
                eqAuto -> 95
                pressedHit == EqHit.AUTO -> 154
                else -> 36
            }
            drawWinampSprite(skin.eqmain, autoSrcX, 119, 32, 12, 40f, 18f, scale = s)

            val presetsSrcY = if (pressedHit == EqHit.PRESETS) 176 else 164
            drawWinampSprite(skin.eqmain, 224, presetsSrcY, 44, 12, 217f, 18f, scale = s)

            // 3. EQ Spline Graph at (86, 17, 113×19)
            if (skin.eqmain.height >= 313) {
                drawWinampSprite(skin.eqmain, 0, 294, 113, 19, 86f, 17f, scale = s)
            } else {
                drawRect(Color(0xFF10141C), Offset(86f * s, 17f * s), Size(113f * s, 19f * s))
            }
            val preampY = (17f + 9f - (preampDb / 12f) * 9f).coerceIn(17f, 35f)
            if (skin.eqmain.height >= 315) {
                drawWinampSprite(skin.eqmain, 0, 314, 113, 1, 86f, preampY, scale = s)
            }
            drawEqSplineCurve(skin, equalizer.gainsDb, scale = s)

            // 4. Preamp Slider (21, 38) + 10 Band Sliders (78 + i*18, 38)
            fun drawEqSlider(db: Float, dstX: Float, isPressed: Boolean) {
                val norm = ((db + 12f) / 24f).coerceIn(0f, 1f) // 0 = -12dB, 1 = +12dB
                val frame = (norm * 27f).roundToInt().coerceIn(0, 27)
                val col = frame % 14
                val row = frame / 14
                drawWinampSprite(skin.eqmain, 13 + col * 15, 164 + row * 65, 14, 63, dstX, 38f, scale = s)
                val thumbY = 38f + (1f - norm) * 50f
                val thumbSrcY = if (isPressed) 176 else 164
                drawWinampSprite(skin.eqmain, 0, thumbSrcY, 11, 11, dstX + 1f, thumbY, scale = s)
            }

            drawEqSlider(preampDb, 21f, pressedHit == EqHit.PREAMP)
            for (i in 0 until 10) {
                val bandHit = EqHit.entries[EqHit.BAND_0.ordinal + i]
                drawEqSlider(equalizer.gainsDb.getOrElse(i) { 0f }, 78f + i * 18f, pressedHit == bandHit)
            }
        }
    }
}

private fun DrawScope.drawEqSplineCurve(skin: WinampSkin, gainsDb: List<Float>, scale: Float) {
    // 113 logical X columns across 10 bands (anchor X positions 2, 14, 26, 38, 50, 62, 74, 86, 98, 110)
    val anchorsX = FloatArray(10) { 2f + it * 12f }
    val anchorsY = FloatArray(10) { idx ->
        val db = gainsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
        (9f - (db / 12f) * 9f).coerceIn(0f, 18f)
    }

    fun catmullRom(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5f * (
            (2f * p1) +
                (-p0 + p2) * t +
                (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
                (-p0 + 3f * p1 - 3f * p2 + p3) * t3
            )
    }

    var prevY: Int? = null
    for (gx in 0 until 113) {
        val fx = gx.toFloat()
        val seg = ((fx - 2f) / 12f).toInt().coerceIn(0, 8)
        val localT = ((fx - anchorsX[seg]) / 12f).coerceIn(0f, 1f)
        val y0 = anchorsY[(seg - 1).coerceAtLeast(0)]
        val y1 = anchorsY[seg]
        val y2 = anchorsY[(seg + 1).coerceAtMost(9)]
        val y3 = anchorsY[(seg + 2).coerceAtMost(9)]
        val yRow = catmullRom(y0, y1, y2, y3, localT).roundToInt().coerceIn(0, 18)

        val minR = prevY?.let { minOf(it, yRow) } ?: yRow
        val maxR = prevY?.let { maxOf(it, yRow) } ?: yRow
        for (ry in minR..maxR) {
            if (skin.eqmain.height >= 313 && skin.eqmain.width > 115) {
                drawWinampSprite(skin.eqmain, 115, 294 + ry, 1, 1, 86f + gx, 17f + ry, scale = scale)
            } else {
                val c = when {
                    ry < 5 -> Color(0xFFEF3910)
                    ry < 12 -> Color(0xFFE6C619)
                    else -> Color(0xFF29CE10)
                }
                drawRect(c, Offset((86f + gx) * scale, (17f + ry) * scale), Size(scale.coerceAtLeast(1f), scale.coerceAtLeast(1f)))
            }
        }
        prevY = yRow
    }
}

private fun hitTestEq(x: Float, y: Float, shaded: Boolean): EqHit? {
    if (y in 0f..14f) {
        return when {
            x in 251f..262f -> EqHit.SHADE
            x in 262f..274f -> EqHit.CLOSE
            else -> null
        }
    }
    if (shaded) return null
    return when {
        y in 15f..33f && x in 12f..40f -> EqHit.ON
        y in 15f..33f && x in 40f..75f -> EqHit.AUTO
        y in 15f..33f && x in 214f..265f -> EqHit.PRESETS
        x in 15f..39f && y in 36f..105f -> EqHit.PREAMP
        x in 42f..70f && y in 34f..48f -> EqHit.RESET_PLUS12
        x in 42f..70f && y in 60f..75f -> EqHit.RESET_ZERO
        x in 42f..70f && y in 90f..106f -> EqHit.RESET_MINUS12
        x in 74f..258f && y in 36f..105f -> {
            val band = ((x - 75f) / 18f).toInt().coerceIn(0, 9)
            EqHit.entries[EqHit.BAND_0.ordinal + band]
        }
        else -> null
    }
}

@Composable
private fun WinampPlaylistWindow(
    skin: WinampSkin,
    queue: QueueView,
    snapshot: PlaybackSnapshot,
    positionMs: Long,
    shaded: Boolean,
    selectedUid: QueueUid?,
    onSelectAndPlay: (QueueEntry) -> Unit,
    onToggleShade: () -> Unit,
    onClose: () -> Unit,
    onAdd: () -> Unit,
    onRem: () -> Unit,
    onSel: () -> Unit,
    onMisc: () -> Unit,
    onListOpts: () -> Unit,
    onPrev: () -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onEject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var pressedBarHit by remember { mutableStateOf<PlBarHit?>(null) }

    LaunchedEffect(snapshot.item?.uid) {
        val idx = queue.currentIndex
        if (idx >= 0 && idx < queue.entries.size) {
            runCatching { listState.animateScrollToItem((idx - 2).coerceAtLeast(0)) }
        }
    }

    BoxWithConstraints(modifier = modifier.clipToBounds()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val scale = widthPx / WINAMP_W
        val shadeHeightDp = maxWidth * (SHADE_H / WINAMP_W)

        if (shaded) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(shadeHeightDp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val lx = down.position.x / (size.width / WINAMP_W)
                            val hit = when {
                                lx in 251f..263f -> PlBarHit.SHADE
                                lx in 263f..275f -> PlBarHit.CLOSE
                                else -> PlBarHit.SHADE
                            }
                            val ev = awaitPointerEvent()
                            ev.changes.forEach { it.consume() }
                            if (hit == PlBarHit.CLOSE) onClose() else onToggleShade()
                        }
                    },
            ) {
                val s = size.width / WINAMP_W
                drawWinampSprite(skin.pledit, 72, 42, 25, 14, 0f, 0f, scale = s)
                var tx = 25f
                while (tx < 225f) {
                    val w = (225f - tx).coerceAtMost(25f)
                    drawWinampSprite(skin.pledit, 72, 57, w.roundToInt(), 14, tx, 0f, w, 14f, scale = s)
                    tx += 25f
                }
                drawWinampSprite(skin.pledit, 99, 42, 50, 14, 225f, 0f, scale = s)
                val title = snapshot.item?.let { "${it.indexInQueue + 1}. ${it.artistDisplay} - ${it.title}" } ?: "WINAMP PLAYLIST"
                drawWinampText(skin.text, title, 5f, 4f, maxChars = 36, scale = s)
            }
            return@BoxWithConstraints
        }

        val totalLogicalH = (with(density) { maxHeight.toPx() } / scale).coerceAtLeast(90f)
        val topPaddingDp = with(density) { (20f * scale).toDp() }
        val bottomPaddingDp = with(density) { (38f * scale).toDp() }
        val leftPaddingDp = with(density) { (13f * scale).toDp() }
        val rightPaddingDp = with(density) { (21f * scale).toDp() }

        val totalMs = remember(queue.entries) {
            queue.entries.sumOf { (it.durationMs ?: 0L).coerceAtLeast(0L) }
        }
        val scrollFraction = remember(
            listState.firstVisibleItemIndex,
            queue.entries.size,
        ) {
            val total = queue.entries.size
            if (total <= 1) 0f
            else (listState.firstVisibleItemIndex.toFloat() / (total - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
        }

        // 1. 9-Slice PLEDIT.BMP Frame + Bottom Controls + Scrollbar Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(totalLogicalH, queue.entries.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val s = size.width / WINAMP_W
                        val hLog = size.height / s
                        val lx = down.position.x / s
                        val ly = down.position.y / s

                        // Scrollbar drag track on right border (x in 255..275, y in 20..(hLog - 38))
                        val inScrollbar = lx >= 255f && ly in 20f..(hLog - 38f)
                        if (inScrollbar && queue.entries.isNotEmpty()) {
                            fun scrollByY(py: Float) {
                                val trackH = (hLog - 58f - 18f).coerceAtLeast(1f)
                                val frac = ((py - 20f - 9f) / trackH).coerceIn(0f, 1f)
                                val targetIdx = (frac * (queue.entries.size - 1)).roundToInt().coerceIn(0, queue.entries.lastIndex)
                                scope.launch { listState.scrollToItem(targetIdx) }
                            }
                            scrollByY(ly)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) {
                                    ch.consume()
                                    break
                                }
                                ch.consume()
                                scrollByY(ch.position.y / s)
                            }
                            return@awaitEachGesture
                        }

                        val hit = hitTestPlaylistFrame(lx, ly, hLog) ?: return@awaitEachGesture
                        pressedBarHit = hit
                        var upPos = down.position
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            upPos = ch.position
                            if (!ch.pressed) {
                                ch.consume()
                                break
                            }
                        }
                        pressedBarHit = null
                        if (hitTestPlaylistFrame(upPos.x / s, upPos.y / s, hLog) == hit) {
                            when (hit) {
                                PlBarHit.SHADE -> onToggleShade()
                                PlBarHit.CLOSE -> onClose()
                                PlBarHit.ADD -> onAdd()
                                PlBarHit.REM -> onRem()
                                PlBarHit.SEL -> onSel()
                                PlBarHit.MISC -> onMisc()
                                PlBarHit.LIST_OPTS -> onListOpts()
                                PlBarHit.MINI_PREV -> onPrev()
                                PlBarHit.MINI_PLAY -> onPlay()
                                PlBarHit.MINI_PAUSE -> onPause()
                                PlBarHit.MINI_STOP -> onStop()
                                PlBarHit.MINI_NEXT -> onNext()
                                PlBarHit.MINI_EJECT -> onEject()
                            }
                        }
                    }
                },
        ) {
            val s = size.width / WINAMP_W
            val winH = size.height / s
            val midBottom = (winH - 38f).coerceAtLeast(20f)

            // Center black background
            drawRect(
                color = skin.playlistNormalBg,
                topLeft = Offset(12f * s, 20f * s),
                size = Size(243f * s, (midBottom - 20f) * s),
            )

            // Top bar (height 20): Left(25) + Tiles + Title(100 at x=87.5) + Tiles + Right(25 at x=250)
            drawWinampSprite(skin.pledit, 0, 0, 25, 20, 0f, 0f, scale = s)
            var tx = 25f
            while (tx < 87f) {
                val seg = (87f - tx).coerceAtMost(25f)
                drawWinampSprite(skin.pledit, 127, 0, seg.roundToInt(), 20, tx, 0f, seg, 20f, scale = s)
                tx += 25f
            }
            drawWinampSprite(skin.pledit, 26, 0, 100, 20, 87f, 0f, scale = s)
            tx = 187f
            while (tx < 250f) {
                val seg = (250f - tx).coerceAtMost(25f)
                drawWinampSprite(skin.pledit, 127, 0, seg.roundToInt(), 20, tx, 0f, seg, 20f, scale = s)
                tx += 25f
            }
            drawWinampSprite(skin.pledit, 153, 0, 25, 20, 250f, 0f, scale = s)
            if (pressedBarHit == PlBarHit.SHADE) drawWinampSprite(skin.pledit, 62, 42, 9, 9, 254f, 3f, scale = s)
            if (pressedBarHit == PlBarHit.CLOSE) drawWinampSprite(skin.pledit, 52, 42, 9, 9, 264f, 3f, scale = s)

            // Left & Right tiled borders
            var ty = 20f
            while (ty < midBottom) {
                val segH = (midBottom - ty).coerceAtMost(29f)
                drawWinampSprite(skin.pledit, 0, 42, 12, segH.roundToInt(), 0f, ty, 12f, segH, scale = s)
                drawWinampSprite(skin.pledit, 31, 42, 20, segH.roundToInt(), 255f, ty, 20f, segH, scale = s)
                ty += 29f
            }

            // Gold Scrollbar Thumb inside right rail (x = 260, width = 8, height = 18)
            val railTravel = (midBottom - 20f - 18f).coerceAtLeast(0f)
            val thumbY = 20f + scrollFraction * railTravel
            drawWinampSprite(skin.pledit, 52, 53, 8, 18, 260f, thumbY, scale = s)

            // Bottom bar (275 = 125 left + 150 right, height 38)
            drawWinampSprite(skin.pledit, 0, 72, 125, 38, 0f, midBottom, scale = s)
            drawWinampSprite(skin.pledit, 126, 72, 150, 38, 125f, midBottom, scale = s)

            // Running time readout ("01:51/27:45") + mini clock ("01:51") on bottom-right LCDs
            val curStr = formatPlainMinutesSeconds(positionMs)
            val totStr = formatPlainMinutesSeconds(totalMs)
            drawWinampText(skin.text, "$curStr/$totStr", 133f, midBottom + 10f, maxChars = 15, scale = s)
            if (snapshot.item != null) {
                drawWinampText(skin.text, formatMmSs(positionMs), 193f, midBottom + 24f, maxChars = 5, scale = s)
            }
        }

        // 2. Smooth Scrollable Track List Viewport inside the black center window
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = leftPaddingDp,
                    end = rightPaddingDp,
                    top = topPaddingDp,
                    bottom = bottomPaddingDp,
                ),
        ) {
            if (queue.entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { onAdd() }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    BasicText(
                        text = "1. [Playlist empty — Tap here, ADD, or EJECT to load songs]",
                        style = TextStyle(
                            color = skin.playlistNormal,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(queue.entries, key = { _, e -> e.uid.value }) { idx, entry ->
                        val isCurrent = entry.isCurrent || entry.uid == snapshot.item?.uid
                        val isSelected = entry.uid == selectedUid
                        val textColor = if (isCurrent) skin.playlistCurrent else skin.playlistNormal
                        val artistPrefix = entry.artistDisplay.takeIf { it.isNotBlank() }?.let { "$it - " }.orEmpty()
                        val durText = entry.durationMs?.takeIf { it > 0L }?.let(::formatPlainMinutesSeconds).orEmpty()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) skin.playlistSelectedBg else Color.Transparent)
                                .clickable { onSelectAndPlay(entry) }
                                .padding(horizontal = 4.dp, vertical = 2.5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                text = "${idx + 1}. $artistPrefix${entry.title}",
                                style = TextStyle(
                                    color = textColor,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (durText.isNotEmpty()) {
                                Spacer(Modifier.width(6.dp))
                                BasicText(
                                    text = durText,
                                    style = TextStyle(
                                        color = textColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 12.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun hitTestPlaylistFrame(x: Float, y: Float, winH: Float): PlBarHit? {
    if (y in 0f..18f) {
        return when {
            x in 251f..263f -> PlBarHit.SHADE
            x in 263f..275f -> PlBarHit.CLOSE
            else -> null
        }
    }
    val bottomTop = winH - 38f
    if (y < bottomTop) return null
    val by = y - bottomTop
    return when {
        by in 6f..30f && x in 11f..39f -> PlBarHit.ADD
        by in 6f..30f && x in 40f..68f -> PlBarHit.REM
        by in 6f..30f && x in 69f..97f -> PlBarHit.SEL
        by in 6f..30f && x in 98f..125f -> PlBarHit.MISC
        by in 6f..30f && x in 228f..258f -> PlBarHit.LIST_OPTS
        by in 20f..35f && x in 127f..137f -> PlBarHit.MINI_PREV
        by in 20f..35f && x in 137f..147f -> PlBarHit.MINI_PLAY
        by in 20f..35f && x in 147f..157f -> PlBarHit.MINI_PAUSE
        by in 20f..35f && x in 157f..167f -> PlBarHit.MINI_STOP
        by in 20f..35f && x in 167f..177f -> PlBarHit.MINI_NEXT
        by in 20f..35f && x in 177f..190f -> PlBarHit.MINI_EJECT
        else -> null
    }
}

// ---------------------------------------------------------------------------
// Classic Winamp 2 Bevelled Modals (Skins, EQ Presets, Remove, Music Browser)
// ---------------------------------------------------------------------------

private val WinampPanelBg = Color(0xFF1F1F30)
private val WinampTitleBg = Color(0xFF33334D)
private val WinampLcdBg = Color(0xFF000000)
private val WinampGreen = Color(0xFF00FF00)
private val WinampGold = Color(0xFFD9B650)
private val WinampBevelLight = Color(0xFF5A5A7A)

@Composable
private fun WinampModalShell(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable { onDismiss() }
            .padding(horizontal = 16.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(WinampPanelBg)
                .border(2.dp, WinampBevelLight)
                .clickable(enabled = false) {},
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WinampTitleBg)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = title,
                    style = TextStyle(
                        color = WinampGold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .border(1.dp, WinampBevelLight)
                        .background(WinampPanelBg)
                        .clickable { onDismiss() }
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    BasicText(
                        text = "X",
                        style = TextStyle(
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun WinampPresetsModal(
    current: EqualizerPreset,
    onPick: (EqualizerPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    val presets = remember { EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM } }
    WinampModalShell(title = "WINAMP EQ PRESETS", onDismiss = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(WinampLcdBg)
                .padding(6.dp),
        ) {
            itemsIndexed(presets) { _, preset ->
                val active = preset == current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (active) Color(0xFF0000C6) else Color.Transparent)
                        .clickable { onPick(preset) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = (if (active) "► " else "  ") + preset.label.uppercase(Locale.ROOT),
                        style = TextStyle(
                            color = if (active) Color.White else WinampGreen,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun WinampSkinsAndOptionsModal(
    skins: List<WinampSkinOption>,
    activeSkinId: String,
    onPickSkin: (WinampSkinOption) -> Unit,
    onImportSkin: () -> Unit,
    onSaveQueueAsPlaylist: () -> Unit,
    onExitWinamp: () -> Unit,
    onDismiss: () -> Unit,
) {
    WinampModalShell(title = "WINAMP SKINS & OPTIONS", onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
            BasicText(
                text = "SELECT SKIN (.WSZ):",
                style = TextStyle(color = WinampGold, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(6.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .background(WinampLcdBg)
                    .border(1.dp, WinampBevelLight)
                    .padding(4.dp),
            ) {
                itemsIndexed(skins, key = { _, s -> s.id }) { _, opt ->
                    val active = opt.id == activeSkinId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (active) Color(0xFF0000C6) else Color.Transparent)
                            .clickable { onPickSkin(opt) }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                    ) {
                        BasicText(
                            text = (if (active) "● " else "  ") + opt.label + (if (!opt.isBuiltIn) " [.wsz]" else ""),
                            style = TextStyle(
                                color = if (active) Color.White else WinampGreen,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            WinampBevelButton("+ IMPORT .WSZ / .ZIP SKIN FROM PHONE", WinampGreen, onImportSkin)
            Spacer(Modifier.height(6.dp))
            WinampBevelButton("SAVE CURRENT QUEUE AS PLAYLIST", Color.White, onSaveQueueAsPlaylist)
            Spacer(Modifier.height(6.dp))
            WinampBevelButton("EXIT WINAMP MODE → RETURN TO CHORT", WinampGold, onExitWinamp)
        }
    }
}

@Composable
private fun WinampRemoveModal(
    hasSelection: Boolean,
    hasEntries: Boolean,
    onRemoveSelected: () -> Unit,
    onCropToCurrent: () -> Unit,
    onClearUpcoming: () -> Unit,
    onDismiss: () -> Unit,
) {
    WinampModalShell(title = "REMOVE TRACKS", onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hasSelection) {
                WinampBevelButton("REM SEL — REMOVE SELECTED TRACK", WinampGreen, onRemoveSelected)
            }
            if (hasEntries) {
                WinampBevelButton("CROP — KEEP ONLY PLAYING TRACK", Color.White, onCropToCurrent)
                WinampBevelButton("REM ALL — CLEAR UPCOMING QUEUE", WinampGold, onClearUpcoming)
            } else {
                BasicText(
                    text = "PLAYLIST IS EMPTY.",
                    style = TextStyle(color = WinampGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                )
            }
        }
    }
}

private enum class AddTab(val label: String) { SONGS("SONGS"), MY_MIX("MY MIX"), PLAYLISTS("LISTS"), DOWNLOADS("MP3 DL"), YT_LIKES("YT"), SPOTIFY("SPOTIFY"), RADIO("RADIO") }

@Composable
private fun WinampAddMusicModal(
    graph: AppGraph,
    controller: PlaybackController,
    onFlash: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableStateOf(AddTab.SONGS) }
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val songsState by graph.library.songs.collectAsStateWithLifecycle()
    val localSongs = (songsState as? LibraryState.Ready)?.tracks.orEmpty()
    val localPlaylists by graph.playlists.playlists.collectAsStateWithLifecycle()
    val downloads by graph.downloads.completedTracks.collectAsStateWithLifecycle()

    var ytLikes by remember { mutableStateOf<List<Track>>(emptyList()) }
    var spTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var myMixTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    val favoriteRadios by graph.radioRepository.favorites.collectAsStateWithLifecycle()

    LaunchedEffect(tab) {
        if (tab == AddTab.MY_MIX && myMixTracks.isEmpty()) {
            myMixTracks = runCatching { app.podium.mymix.loadMyMixCombined(graph) }.getOrDefault(emptyList())
        } else if (tab == AddTab.YT_LIKES && ytLikes.isEmpty()) {
            ytLikes = runCatching { graph.online.likedTracks.firstOrNull().orEmpty() }.getOrDefault(emptyList())
        } else if (tab == AddTab.SPOTIFY && spTracks.isEmpty()) {
            if (graph.spotifyRepository.isSignedIn.value) {
                runCatching { graph.spotifyRepository.loadLikedSongs() }
            }
            val likes = graph.spotifyRepository.likedTracks.value.map { it.toPodiumTrack() }
            spTracks = if (likes.isNotEmpty()) likes else {
                val res = runCatching { graph.spotifyRepository.search("top hits", types = listOf("track")) }.getOrNull()
                res?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
            }
        }
    }

    LaunchedEffect(tab, query) {
        if (tab == AddTab.SPOTIFY && query.trim().length >= 2) {
            delay(320)
            val res = runCatching { graph.spotifyRepository.search(query.trim(), types = listOf("track")) }.getOrNull()
            spTracks = res?.tracks?.items.orEmpty().filter { it.id.isNotBlank() }.map { it.toPodiumTrack() }
        }
    }

    WinampModalShell(title = "WINAMP — LOAD / ADD MEDIA", onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
            // Source tabs
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                AddTab.entries.forEach { t ->
                    val sel = t == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (sel) Color(0xFF0000C6) else WinampTitleBg)
                            .border(1.dp, WinampBevelLight)
                            .clickable { tab = t }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = t.label,
                            style = TextStyle(
                                color = if (sel) Color.White else WinampGold,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Filter box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WinampLcdBg)
                    .border(1.dp, WinampBevelLight)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                if (query.isEmpty()) {
                    BasicText(
                        text = "FILTER TRACKS...",
                        style = TextStyle(color = WinampGreen.copy(alpha = 0.45f), fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = WinampGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                    cursorBrush = SolidColor(WinampGreen),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(6.dp))

            val activeTracks: List<Track> = remember(tab, localSongs, myMixTracks, downloads, ytLikes, spTracks, query) {
                val raw = when (tab) {
                    AddTab.SONGS -> localSongs
                    AddTab.MY_MIX -> myMixTracks
                    AddTab.DOWNLOADS -> downloads
                    AddTab.YT_LIKES -> ytLikes
                    AddTab.SPOTIFY -> spTracks
                    else -> emptyList()
                }
                if (query.isBlank() || tab == AddTab.SPOTIFY) raw else raw.filter {
                    it.title.contains(query, ignoreCase = true) ||
                        it.artists.any { a -> a.name.contains(query, ignoreCase = true) }
                }
            }

            if (tab == AddTab.SONGS || tab == AddTab.MY_MIX || tab == AddTab.DOWNLOADS || tab == AddTab.YT_LIKES || tab == AddTab.SPOTIFY) {
                if (activeTracks.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            WinampBevelButton("► PLAY ALL (${activeTracks.size})", WinampGreen) {
                                graph.catalog.remember(activeTracks)
                                controller.playContext(activeTracks.map { it.id }, 0, tab.label)
                                onFlash("LOADED ${activeTracks.size} TRACKS")
                                onDismiss()
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            WinampBevelButton("+ ENQUEUE ALL", WinampGold) {
                                graph.catalog.remember(activeTracks)
                                controller.addToQueue(activeTracks.map { it.id })
                                onFlash("ADDED ${activeTracks.size} TRACKS")
                                onDismiss()
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .background(WinampLcdBg)
                        .border(1.dp, WinampBevelLight)
                        .padding(4.dp),
                ) {
                    itemsIndexed(activeTracks, key = { _, t -> t.id.value }) { idx, track ->
                        val artist = track.artists.joinToString(", ") { it.name }.takeIf { it.isNotBlank() }?.let { "$it - " }.orEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    graph.catalog.remember(activeTracks)
                                    controller.playContext(activeTracks.map { it.id }, idx, tab.label)
                                    onFlash("PLAYING: ${track.title}")
                                    onDismiss()
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(
                                text = "${idx + 1}. $artist${track.title}",
                                style = TextStyle(color = WinampGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .border(1.dp, WinampBevelLight)
                                    .background(WinampPanelBg)
                                    .clickable {
                                        graph.catalog.remember(listOf(track))
                                        controller.addToQueue(listOf(track.id))
                                        onFlash("+ QUEUED: ${track.title}")
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                BasicText(
                                    text = "+Q",
                                    style = TextStyle(color = WinampGold, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }
            } else if (tab == AddTab.PLAYLISTS) {
                val lists = localPlaylists.orEmpty().filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                        .background(WinampLcdBg)
                        .border(1.dp, WinampBevelLight)
                        .padding(4.dp),
                ) {
                    itemsIndexed(lists, key = { _, p -> p.id }) { idx, pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        val detail = graph.playlists.playlist(pl.id).firstOrNull()
                                        val tracks = detail?.entries?.map { it.track }.orEmpty()
                                        if (tracks.isNotEmpty()) {
                                            graph.catalog.remember(tracks)
                                            controller.playContext(tracks.map { it.id }, 0, pl.name)
                                            onFlash("PLAYLIST: ${pl.name}")
                                            onDismiss()
                                        }
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                        ) {
                            BasicText(
                                text = "${idx + 1}. ${pl.name} (${pl.trackCount} tracks)",
                                style = TextStyle(color = WinampGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                            )
                        }
                    }
                }
            } else if (tab == AddTab.RADIO) {
                val queueStations = favoriteRadios.distinctBy { it.id }
                val filteredStations = queueStations.filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                        .background(WinampLcdBg)
                        .border(1.dp, WinampBevelLight)
                        .padding(4.dp),
                ) {
                    if (filteredStations.isEmpty()) {
                        item {
                            BasicText(
                                text = "No favorite FM stations yet.",
                                style = TextStyle(color = WinampGreen.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }
                    itemsIndexed(filteredStations, key = { _, st -> st.id }) { idx, st ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val startIndex = queueStations.indexOfFirst { it.id == st.id }.coerceAtLeast(0)
                                    graph.radioRepository.rememberStations(queueStations)
                                    val tracks = queueStations.map { it.toPodiumTrack() }
                                    graph.catalog.remember(tracks)
                                    controller.playContext(tracks.map { it.id }, startIndex, "FM Favorites")
                                    onFlash("RADIO: ${st.name}")
                                    onDismiss()
                                }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                        ) {
                            BasicText(
                                text = "${idx + 1}. [FM] ${st.name}",
                                style = TextStyle(color = WinampGreen, fontFamily = FontFamily.Monospace, fontSize = 12.sp),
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
private fun WinampBevelButton(
    label: String,
    textColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(WinampTitleBg)
            .border(1.dp, WinampBevelLight)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = textColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatMmSs(ms: Long): String {
    val totalSec = (abs(ms) / 1000L).toInt()
    val m = (totalSec / 60).coerceAtMost(99)
    val s = totalSec % 60
    return String.format(Locale.ROOT, "%02d:%02d", m, s)
}

private fun formatPlainMinutesSeconds(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format(Locale.ROOT, "%d:%02d", m, s)
}

private fun formatShadeTime(signedMs: Long): String {
    val prefix = if (signedMs < 0L) "-" else " "
    return prefix + formatMmSs(abs(signedMs))
}

private fun formatSignedDb(db: Float): String {
    val rounded = (db * 10f).roundToInt() / 10f
    return if (rounded >= 0f) "+$rounded DB" else "$rounded DB"
}
