package app.podium.core.designsystem.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.LayoutDirection
import app.podium.core.designsystem.l10n.LocalAppStrings
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podium.core.designsystem.artwork.ArtworkLayers
import app.podium.core.designsystem.artwork.rememberArtworkState
import app.podium.core.designsystem.component.pressFeedback
import app.podium.core.designsystem.glass.GlassMaterial
import app.podium.core.designsystem.glass.glass
import app.podium.core.designsystem.symbol.PodiumSymbol
import app.podium.core.designsystem.symbol.Symbol
import app.podium.core.designsystem.theme.DisplayStyle
import app.podium.core.designsystem.theme.DisplaySurface
import app.podium.core.designsystem.theme.LocalDisplaySurface
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.designsystem.theme.Spacing
import app.podium.core.designsystem.tonal.ContinuousShape
import app.podium.core.designsystem.tonal.SurfaceLevel
import app.podium.core.designsystem.tonal.continuousRect
import app.podium.core.designsystem.tonal.tonalSurface
import app.podium.core.designsystem.type.PodiumText
import app.podium.core.interaction.rememberPodiumHaptics
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The lit displays' corner (D-103): continuous, so a little larger than a circular one to read the same. */
val ScreenCorner: Dp = 26.dp

/** A surface set the edge margin in from the display's edges: concentric with its corner (D-103). */
val EdgeCorner: Dp = ScreenCorner - Spacing.edge
private val IndustrialScreenCorner: Dp = 10.dp

/** Marks the display panel, so tests can check that nothing on screen escapes it. */
const val DisplayTestTag = "podium-display"

/** Marks the title bar's status housings, so tests can check where they sit (D-103). */
const val StatusTestTag = "podium-status"
/** The title bar's height: its housings with the edge margin above and below (D-103). */
val ScreenHeaderHeight: Dp = Spacing.titleBar
private val BezelWidth = 3.dp

/**
 * The display set into the device (D-26): a black bezel window, the panel inside it with its own
 * canvas, and a glass cover — a recess shadow, a hairline panel edge and one faint reflection drawn
 * over the content. A hard boundary: everything inside is clipped to the panel, so no artwork,
 * glow, scroll, transition or glass can reach the body. The screen is a text container, so it is
 * never glass itself.
 */
@Composable
fun VirtualScreen(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val colors = PodiumTheme.colors
    val continuous = !colors.isIndustrial
    val corner = if (colors.isIndustrial) IndustrialScreenCorner else ScreenCorner
    // Apple-style continuous corners on the lit displays (D-103); the instrument keeps its own.
    val outer = if (continuous) ContinuousShape(corner + BezelWidth) else RoundedCornerShape(corner + BezelWidth)
    val inner = if (continuous) ContinuousShape(corner) else RoundedCornerShape(corner)
    Box(
        modifier
            // Carbon (D-101): the display is set into the steel — a recessed seam around the bezel,
            // its lower lip catching the light.
            .then(if (colors.isTonal) Modifier.drawBehind { drawDisplaySeam(corner + BezelWidth) } else Modifier)
            .clip(outer)
            .background(Color(0xFF050608))
            .border(1.dp, Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.White.copy(alpha = 0.16f))), outer)
            .padding(BezelWidth),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .testTag(DisplayTestTag)
                .clip(inner)
                .background(colors.canvas)
                .displaySurface(LocalDisplaySurface.current, colors.canvas)
                .drawWithContent {
                    drawContent()
                    // Recess: the bezel's shadow falls a few dp onto the top of the display.
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.32f),
                            1f to Color.Transparent,
                            endY = 10.dp.toPx(),
                        ),
                    )
                    // The display's own edge: a hairline where the panel meets the bezel.
                    val edge = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.White.copy(alpha = 0.07f)))
                    if (continuous) {
                        val r = corner.toPx()
                        drawPath(continuousRect(Rect(Offset.Zero, size), r, r, r, r), edge, style = Stroke(width = 1.dp.toPx()))
                    } else {
                        drawRoundRect(edge, cornerRadius = CornerRadius(corner.toPx()), style = Stroke(width = 1.dp.toPx()))
                    }
                    // Cover glass: one faint reflection, strongest at the top-left corner. Industrial
                    // displays and Carbon are matte: no reflection at all (whatever the display shows,
                    // the lyrics' black sheet included, stays exactly as drawn).
                    if (colors.style == DisplayStyle.GLASS) drawRect(
                        Brush.linearGradient(
                            0f to Color.White.copy(alpha = if (colors.isDark) 0.06f else 0.10f),
                            0.38f to Color.Transparent,
                            start = Offset.Zero,
                            end = Offset(size.width, size.height * 0.7f),
                        ),
                    )
                },
        ) {
            val physicalRotation = LocalPhysicalRotation.current
            val sideways = kotlin.math.abs(physicalRotation) == 90f
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (sideways) {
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
                                        val x = (constraints.maxWidth - placeable.width) / 2
                                        val y = (constraints.maxHeight - placeable.height) / 2
                                        placeable.place(x, y)
                                    }
                                }
                                .graphicsLayer { rotationZ = physicalRotation }
                        } else {
                            Modifier
                        }
                    ),
                content = content,
            )
        }
    }
}

/** The groove the display sits in, just outside the bezel, and the lit lip below it. */
private fun DrawScope.drawDisplaySeam(corner: Dp) {
    val r = corner.toPx()
    fun outline(grow: Float, radius: Float) =
        continuousRect(Rect(-grow, -grow, size.width + grow, size.height + grow), radius, radius, radius, radius)
    val gap = 1.dp.toPx()
    drawPath(outline(gap, r + gap), Color.Black.copy(alpha = 0.6f), style = Stroke(width = 2.dp.toPx()))
    val lip = 2.5.dp.toPx()
    drawPath(
        outline(lip, r + lip),
        Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.10f)), startY = 0f, endY = size.height + lip),
        style = Stroke(width = 1.dp.toPx()),
    )
}

/**
 * The screen's header (iPod heritage, D-103): on the left the back key in its housing and the title
 * beside it; on the right the status, every thing in its own housing ([StatusPills]): the time
 * (full screen, D-85) in one, and where the music is heard (D-52), the play state and the battery
 * (full screen) sharing another, a hairline between them. No background — content fades out beneath it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScreenHeader(
    title: String,
    canGoBack: Boolean,
    onBack: () -> Unit,
    /** True = playing, false = paused, null = nothing loaded. */
    playing: Boolean?,
    modifier: Modifier = Modifier,
    /** How deep in the hierarchy this title is: deeper titles arrive from the right, like the content. */
    depth: Int = 0,
    /** Where the music is heard, or muted (D-52); null shows nothing. */
    output: OutputIndicator? = null,
    /** Full screen (D-85): the time, in its own housing, in place of the phone's hidden status bar. */
    clock: Boolean = false,
    /** Full screen (D-85): the phone's battery, beside the play state; null shows nothing. */
    battery: BatteryLevel? = null,
    /** Active song's title shown under the battery pill when outside Now Playing. */
    nowPlayingTitle: String? = null,
    /** Active song's artwork shown beside the clock pill, same size as the clock housing. */
    nowPlayingArtworkUri: String? = null,
    /** Opens Now Playing when the header's song artwork or title pill is tapped. */
    onOpenNowPlaying: (() -> Unit)? = null,
    /** Optional action button placed at the far left of the header before the title. */
    leftAction: (@Composable () -> Unit)? = null,
    /** Optional custom composable shown in place of the text title (e.g. dynamic menu icon on Home). */
    titleContent: (@Composable () -> Unit)? = null,
    showStatusPill: Boolean = true,
    /** Live MP3 download progress (0..100) shown beside the clock in the same pill housing; null when idle. */
    downloadProgressPercent: Int? = null,
) {
    val haptics = rememberPodiumHaptics()
    val colors = PodiumTheme.colors
    val type = PodiumTheme.type
    val motion = PodiumTheme.motion
    val ink = colors.labelPrimary
    val status = buildList {
        if (nowPlayingTitle != null) {
            add(
                StatusItem("pic", housing = -1, fullBleed = true) {
                    val art = rememberArtworkState(nowPlayingArtworkUri, 50.dp)
                    val shape = if (colors.style == DisplayStyle.INDUSTRIAL) RoundedCornerShape(4.dp) else RoundedCornerShape(percent = 50)
                    Box(
                        Modifier
                            .size(width = 50.dp, height = Spacing.housing)
                            .clip(shape)
                            .drawWithContent {
                                drawContent()
                                val r = if (colors.style == DisplayStyle.INDUSTRIAL) 4.dp.toPx() else size.height / 2f
                                val rim = when (colors.style) {
                                    DisplayStyle.TONAL -> Brush.verticalGradient(
                                        0f to Color.White.copy(alpha = 0.22f),
                                        0.45f to Color.White.copy(alpha = 0.04f),
                                        1f to Color.Black.copy(alpha = 0.35f),
                                    )
                                    DisplayStyle.GLASS -> Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = if (colors.isDark) 0.5f else 0.9f),
                                            Color.Transparent,
                                            Color.White.copy(alpha = 0.16f),
                                        ),
                                        start = Offset.Zero,
                                        end = Offset(size.width, size.height),
                                    )
                                    DisplayStyle.INDUSTRIAL -> Brush.verticalGradient(listOf(colors.separator, colors.separator))
                                }
                                drawRoundRect(rim, cornerRadius = CornerRadius(r, r), style = Stroke(1.5.dp.toPx()))
                            }
                            .then(
                                if (onOpenNowPlaying == null) Modifier else Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    haptics.navigate(forward = true)
                                    onOpenNowPlaying()
                                },
                            )
                            .semantics {
                                role = Role.Button
                                contentDescription = "Now playing $nowPlayingTitle"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        ArtworkLayers(art, nowPlayingTitle)
                    }
                },
            )
        }
        if (downloadProgressPercent != null) {
            add(
                StatusItem("mp3dl", housing = -2) {
                    PodiumText(
                        "↓ ${downloadProgressPercent.coerceIn(0, 100)}%",
                        type.caption.copy(fontSize = 11.sp, lineHeight = 14.sp),
                        ink,
                        Modifier.padding(horizontal = 2.dp),
                        maxLines = 1,
                    )
                },
            )
        }
        if (clock) add(StatusItem("time", housing = 0) { TitleBarClock(ink, Modifier.padding(horizontal = 2.dp)) })
        if (output != null) {
            add(
                StatusItem("output", housing = 1) {
                    AnimatedContent(output, transitionSpec = { statusSwap(motion.reduced) }, label = "headerOutput") { OutputIcon(it, ink, size = 15.dp) }
                },
            )
        }
        if (playing != null) {
            add(
                StatusItem("play", housing = 1) {
                    AnimatedContent(playing, transitionSpec = { statusSwap(motion.reduced) }, label = "headerPlay") { now ->
                        // Paused, the light blinks, as a deck's pause light does (D-107): Now Playing's
                        // orb has no play or pause glyph, so the title bar says it. Steady with reduced
                        // motion. Frames run only during the fades.
                        val light = remember { Animatable(1f) }
                        LaunchedEffect(now, motion.reduced) {
                            light.snapTo(1f)
                            if (!now && !motion.reduced) {
                                while (true) {
                                    delay(PauseLitMillis)
                                    light.animateTo(PauseDim, tween(PauseFadeMillis))
                                    delay(PauseDarkMillis)
                                    light.animateTo(1f, tween(PauseFadeMillis))
                                }
                            }
                        }
                        Symbol(
                            if (now) PodiumSymbol.Play else PodiumSymbol.Pause,
                            ink,
                            Modifier
                                .graphicsLayer { alpha = light.value }
                                .semantics { contentDescription = if (now) "Playing" else "Paused" },
                            size = 14.dp,
                            weight = 700,
                            filled = true,
                        )
                    }
                },
            )
        }
        if (battery != null) add(StatusItem("battery", housing = 1) { TitleBarBattery(battery, ink) })
    }
    val songNameItems = buildList {
        if (nowPlayingTitle != null) {
            add(
                StatusItem("songName", housing = 0) {
                    PodiumText(
                        nowPlayingTitle,
                        type.caption.copy(fontSize = 11.sp, lineHeight = 14.sp),
                        ink,
                        Modifier
                            .widthIn(max = 124.dp)
                            .then(if (motion.reduced) Modifier else Modifier.basicMarquee(initialDelayMillis = 1_500, repeatDelayMillis = 2_000))
                            .then(
                                if (onOpenNowPlaying == null) Modifier else Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    haptics.navigate(forward = true)
                                    onOpenNowPlaying()
                                },
                            ),
                        maxLines = 1,
                    )
                },
            )
        }
    }
    Column(modifier.fillMaxWidth()) {
        Row(
            // Every housing sits the edge margin from the display's top and sides (D-103).
            Modifier.fillMaxWidth().height(ScreenHeaderHeight).padding(start = Spacing.edge - BackKeyOverhang, end = Spacing.edge),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leftAction != null) {
                Box(
                    Modifier.size(BackKeyTouch),
                    contentAlignment = Alignment.Center,
                ) {
                    leftAction()
                }
                Spacer(Modifier.width(Spacing.edge - BackKeyOverhang))
            } else if (canGoBack) {
                val backLabel = LocalAppStrings.current.back
                Box(
                    Modifier
                        .size(BackKeyTouch)
                        .pressFeedback(0.86f)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            haptics.navigate(forward = false)
                            onBack()
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = backLabel
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(Spacing.housing).backKeyHousing(), contentAlignment = Alignment.Center) {
                        Symbol(PodiumSymbol.ChevronLeft, ink, size = 21.dp, weight = 700)
                    }
                }
                // The title keeps the edge margin from the back key, as the key keeps it from the edge.
                Spacer(Modifier.width(Spacing.edge - BackKeyOverhang))
            } else {
                Spacer(Modifier.width(BackKeyOverhang))
            }
            if (titleContent != null) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    titleContent()
                }
            } else {
                // The title travels with the paper (D-29): forward slides it in from the right, back from the left.
                AnimatedContent(
                    targetState = title to depth,
                    transitionSpec = {
                        if (motion.reduced) {
                            fadeIn(motion.fadeFast()) togetherWith fadeOut(motion.fadeFast())
                        } else {
                            // SPATIAL (D-65): the title travels on its column's own curve, so the two never drift apart.
                            val dir = if (targetState.second >= initialState.second) 1 else -1
                            (slideInHorizontally(motion.spatial()) { dir * it / 2 } + fadeIn(motion.fadeStandard())) togetherWith
                                (slideOutHorizontally(motion.spatial()) { -dir * it / 2 } + fadeOut(motion.fadeFast()))
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                    label = "headerTitle",
                ) { (shown, _) ->
                    PodiumText(shown, type.title, colors.labelPrimary, Modifier.semantics { heading() }, maxLines = 1)
                }
            }
            Spacer(Modifier.width(Spacing.edge))
            val visibleStatus = if (showStatusPill) status else status.filter { it.key != "output" && it.key != "play" }
            if (visibleStatus.isNotEmpty()) {
                StatusPills(visibleStatus, Modifier.testTag(StatusTestTag))
            }
        }
        if (songNameItems.isNotEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .offset(y = (-7).dp)
                    .padding(end = Spacing.edge),
                contentAlignment = Alignment.CenterEnd,
            ) {
                StatusPills(songNameItems, height = 20.dp)
            }
        }
    }
}

/** A status icon changing in place: the old one shrinks away as the new one swells in. */
private fun <S> AnimatedContentTransitionScope<S>.statusSwap(reduced: Boolean): ContentTransform =
    if (reduced) {
        fadeIn(tween(100)) togetherWith fadeOut(tween(100))
    } else {
        (fadeIn(tween(140)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 700f), initialScale = 0.4f)) togetherWith
            (fadeOut(tween(90)) + scaleOut(tween(120), targetScale = 0.4f))
    }

/** The back key's housing, in the display's material: Carbon's solid key, Glass's glass, the instrument's hairline ring. */
@Composable
private fun Modifier.backKeyHousing(): Modifier {
    val colors = PodiumTheme.colors
    return when (colors.style) {
        DisplayStyle.TONAL -> tonalSurface(CircleShape, SurfaceLevel.Low)
        DisplayStyle.GLASS -> glass(GlassMaterial.Control, CircleShape)
        DisplayStyle.INDUSTRIAL -> border(1.dp, colors.separator, CircleShape).background(colors.labelPrimary.copy(alpha = 0.04f), CircleShape)
    }
}

/** The back key's touch target, a little larger than its housing. */
private val BackKeyTouch = 40.dp

/** How far the back key's touch target reaches past its housing on each side. */
private val BackKeyOverhang = (BackKeyTouch - Spacing.housing) / 2

/**
 * The listener's background picture (D-41), behind everything on the display: cropped to fill it,
 * centred, at the chosen opacity over its solid colour (the canvas already painted). Decoded once
 * by the app at about the display's size, so drawing is one bitmap blit.
 */
private fun Modifier.displaySurface(surface: DisplaySurface?, canvas: Color): Modifier {
    val image = surface?.image ?: return this
    if (surface.imageAlpha <= 0f) return this
    return drawWithCache {
        val scale = maxOf(size.width / image.width, size.height / image.height)
        val srcW = (size.width / scale).roundToInt().coerceIn(1, image.width)
        val srcH = (size.height / scale).roundToInt().coerceIn(1, image.height)
        val srcOffset = IntOffset((image.width - srcW) / 2, (image.height - srcH) / 2)
        val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
        onDrawBehind {
            drawImage(image, srcOffset, IntSize(srcW, srcH), dstSize = dstSize, alpha = surface.imageAlpha, filterQuality = FilterQuality.Medium)
            // A veil of the display's own colour, so text reads on a busy picture.
            if (surface.veil > 0f) drawRect(canvas, alpha = surface.veil)
        }
    }
}

/** The paused light's beat: lit, a fade down, dark, a fade back (D-107). */
private const val PauseLitMillis = 800L
private const val PauseDarkMillis = 380L
private const val PauseFadeMillis = 160
private const val PauseDim = 0.12f

enum class HomeMenuIconKind {
    Music,
    MyMix,
    YtMusic,
    Radio,
    Podcasts,
    Quran,
    SoundCloud,
    Spotify,
    YouTube,
    Gallery,
    Books,
    Clock,
    ListenTogether,
    VoiceMemos,
    Shuffle,
    NowPlaying,
    Settings,
    Lock,
    CoverFlow,
    Albums,
    Artists,
    Favorites,
    Playlists,
    Downloads,
    Search,
    Explore,
    History,
    Library,
    Language,
    Appearance,
    Font,
    Lyrics,
    Sparkle,
    Contrast,
    Folder,
    Speaker,
    Power,
    Insights,
}

@Composable
fun HeaderDynamicMenuIcon(
    kind: HomeMenuIconKind,
    modifier: Modifier = Modifier,
) {
    val colors = PodiumTheme.colors
    val motion = PodiumTheme.motion
    val ink = colors.labelPrimary
    Box(
        modifier = modifier
            .size(32.dp)
            .backKeyHousing(),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = kind,
            transitionSpec = { statusSwap(motion.reduced) },
            label = "homeDynamicIcon",
        ) { target ->
            when (target) {
                HomeMenuIconKind.Music -> Symbol(PodiumSymbol.Note, ink, size = 18.dp, weight = 700, filled = true)
                HomeMenuIconKind.Shuffle -> Symbol(PodiumSymbol.Shuffle, ink, size = 18.dp, weight = 700)
                HomeMenuIconKind.NowPlaying -> Symbol(PodiumSymbol.Equalizer, ink, size = 18.dp, weight = 700)
                HomeMenuIconKind.Settings -> Symbol(PodiumSymbol.Settings, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Insights -> androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                    val w = size.width
                    val h = size.height
                    val barW = w * 0.2f
                    val r = CornerRadius(2.dp.toPx())
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(w * 0.1f, h * 0.55f),
                        size = androidx.compose.ui.geometry.Size(barW, h * 0.35f),
                        cornerRadius = r,
                    )
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(w * 0.4f, h * 0.2f),
                        size = androidx.compose.ui.geometry.Size(barW, h * 0.7f),
                        cornerRadius = r,
                    )
                    drawRoundRect(
                        color = ink,
                        topLeft = Offset(w * 0.7f, h * 0.38f),
                        size = androidx.compose.ui.geometry.Size(barW, h * 0.52f),
                        cornerRadius = r,
                    )
                }
                HomeMenuIconKind.Lock -> Symbol(PodiumSymbol.Lock, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.ListenTogether -> Symbol(PodiumSymbol.Headphones, ink, size = 18.dp, weight = 600, filled = true)
                HomeMenuIconKind.Gallery -> Symbol(PodiumSymbol.Image, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Albums -> Symbol(PodiumSymbol.Album, ink, size = 18.dp, weight = 600, filled = true)
                HomeMenuIconKind.Artists -> Symbol(PodiumSymbol.Person, ink, size = 18.dp, weight = 600, filled = true)
                HomeMenuIconKind.Favorites -> Symbol(PodiumSymbol.Favorite, ink, size = 18.dp, weight = 600, filled = true)
                HomeMenuIconKind.Playlists -> Symbol(PodiumSymbol.PlaylistPlay, ink, size = 19.dp, weight = 600)
                HomeMenuIconKind.Downloads -> Symbol(PodiumSymbol.Offline, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Search -> Symbol(PodiumSymbol.Search, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Explore -> Symbol(PodiumSymbol.Sparkle, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Library -> Symbol(PodiumSymbol.Library, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Appearance -> Symbol(PodiumSymbol.Palette, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Font -> Symbol(PodiumSymbol.TextFields, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Lyrics -> Symbol(PodiumSymbol.Lyrics, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Sparkle -> Symbol(PodiumSymbol.Sparkle, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Contrast -> Symbol(PodiumSymbol.Contrast, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Speaker -> Symbol(PodiumSymbol.Speaker, ink, size = 18.dp, weight = 600)
                HomeMenuIconKind.Power -> Symbol(PodiumSymbol.Power, ink, size = 18.dp, weight = 600)
                else -> androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                    val w = size.width
                    val h = size.height
                    val stroke = Stroke(width = 1.7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                    when (target) {
                        HomeMenuIconKind.CoverFlow -> {
                            // 3D Cover Flow stack: center square + angled side cards
                            drawRoundRect(
                                color = ink,
                                topLeft = Offset(w * 0.26f, h * 0.22f),
                                size = androidx.compose.ui.geometry.Size(w * 0.48f, h * 0.56f),
                                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                                style = stroke,
                            )
                            drawLine(ink, Offset(w * 0.12f, h * 0.28f), Offset(w * 0.12f, h * 0.72f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            drawLine(ink, Offset(w * 0.88f, h * 0.28f), Offset(w * 0.88f, h * 0.72f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                        HomeMenuIconKind.History -> {
                            // History arc + clock hands
                            drawArc(
                                color = ink,
                                startAngle = -60f,
                                sweepAngle = 300f,
                                useCenter = false,
                                topLeft = Offset(w * 0.10f, h * 0.10f),
                                size = androidx.compose.ui.geometry.Size(w * 0.80f, h * 0.80f),
                                style = stroke,
                            )
                            drawLine(ink, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.50f, h * 0.28f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            drawLine(ink, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.66f, h * 0.58f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                        HomeMenuIconKind.Language -> {
                            // Globe with meridian + equator
                            drawCircle(ink, radius = w * 0.44f, style = stroke)
                            drawOval(
                                color = ink,
                                topLeft = Offset(w * 0.28f, h * 0.06f),
                                size = androidx.compose.ui.geometry.Size(w * 0.44f, h * 0.88f),
                                style = stroke,
                            )
                            drawLine(ink, Offset(w * 0.08f, h * 0.50f), Offset(w * 0.92f, h * 0.50f), strokeWidth = stroke.width)
                        }
                        HomeMenuIconKind.Folder -> {
                            // Folder outline
                            val folder = androidx.compose.ui.graphics.Path().apply {
                                moveTo(w * 0.10f, h * 0.26f)
                                lineTo(w * 0.40f, h * 0.26f)
                                lineTo(w * 0.48f, h * 0.36f)
                                lineTo(w * 0.90f, h * 0.36f)
                                lineTo(w * 0.90f, h * 0.78f)
                                lineTo(w * 0.10f, h * 0.78f)
                                close()
                            }
                            drawPath(folder, ink, style = stroke)
                        }
                        HomeMenuIconKind.YtMusic -> {
                            // YT Music disc: outer circle, inner ring, centered play triangle
                            drawCircle(ink, radius = w * 0.46f, style = stroke)
                            val tri = androidx.compose.ui.graphics.Path().apply {
                                moveTo(w * 0.40f, h * 0.33f)
                                lineTo(w * 0.68f, h * 0.50f)
                                lineTo(w * 0.40f, h * 0.67f)
                                close()
                            }
                            drawPath(tri, ink)
                        }
                        HomeMenuIconKind.Radio -> {
                            // FM Radio body + antenna + dial
                            drawLine(ink, Offset(w * 0.25f, h * 0.36f), Offset(w * 0.72f, h * 0.12f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            drawRoundRect(
                                color = ink,
                                topLeft = Offset(w * 0.12f, h * 0.36f),
                                size = androidx.compose.ui.geometry.Size(w * 0.76f, h * 0.50f),
                                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                                style = stroke,
                            )
                            drawCircle(ink, radius = w * 0.10f, center = Offset(w * 0.64f, h * 0.61f))
                            drawLine(ink, Offset(w * 0.24f, h * 0.55f), Offset(w * 0.44f, h * 0.55f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            drawLine(ink, Offset(w * 0.24f, h * 0.68f), Offset(w * 0.40f, h * 0.68f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                        HomeMenuIconKind.Podcasts -> {
                            // Studio microphone + broadcast arcs
                            drawRoundRect(
                                color = ink,
                                topLeft = Offset(w * 0.38f, h * 0.16f),
                                size = androidx.compose.ui.geometry.Size(w * 0.24f, h * 0.40f),
                                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                            )
                            drawArc(
                                color = ink,
                                startAngle = 0f,
                                sweepAngle = 180f,
                                useCenter = false,
                                topLeft = Offset(w * 0.24f, h * 0.24f),
                                size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.46f),
                                style = stroke,
                            )
                            drawLine(ink, Offset(w * 0.50f, h * 0.70f), Offset(w * 0.50f, h * 0.88f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            drawLine(ink, Offset(w * 0.34f, h * 0.88f), Offset(w * 0.66f, h * 0.88f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                        HomeMenuIconKind.Quran -> {
                            // Rub el Hizb octagram (two overlapping squares at 45°) with center dot
                            val s = w * 0.54f
                            val left = (w - s) / 2f
                            val top = (h - s) / 2f
                            drawRect(ink, topLeft = Offset(left, top), size = androidx.compose.ui.geometry.Size(s, s), style = stroke)
                            val diamond = androidx.compose.ui.graphics.Path().apply {
                                val r = w * 0.42f
                                moveTo(w * 0.5f, h * 0.5f - r)
                                lineTo(w * 0.5f + r, h * 0.5f)
                                lineTo(w * 0.5f, h * 0.5f + r)
                                lineTo(w * 0.5f - r, h * 0.5f)
                                close()
                            }
                            drawPath(diamond, ink, style = stroke)
                            drawCircle(ink, radius = w * 0.08f, center = Offset(w * 0.5f, h * 0.5f))
                        }
                        HomeMenuIconKind.SoundCloud -> {
                            // Waveform bars + cloud silhouette
                            val barX = floatArrayOf(0.10f, 0.22f, 0.34f)
                            val barTop = floatArrayOf(0.48f, 0.34f, 0.26f)
                            for (i in barX.indices) {
                                drawLine(
                                    ink,
                                    Offset(w * barX[i], h * barTop[i]),
                                    Offset(w * barX[i], h * 0.72f),
                                    strokeWidth = 1.5.dp.toPx(),
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                )
                            }
                            val cloud = androidx.compose.ui.graphics.Path().apply {
                                moveTo(w * 0.46f, h * 0.72f)
                                lineTo(w * 0.84f, h * 0.72f)
                                cubicTo(w * 0.96f, h * 0.72f, w * 0.96f, h * 0.48f, w * 0.82f, h * 0.48f)
                                cubicTo(w * 0.80f, h * 0.26f, w * 0.48f, h * 0.26f, w * 0.46f, h * 0.50f)
                                close()
                            }
                            drawPath(cloud, ink)
                        }
                        HomeMenuIconKind.MyMix -> {
                            // 3 vertical equalizer/mix bars with dots
                            val sw1 = 1.8.dp.toPx()
                            val cap = androidx.compose.ui.graphics.StrokeCap.Round
                            drawLine(ink, Offset(w * 0.22f, h * 0.24f), Offset(w * 0.22f, h * 0.78f), sw1, cap)
                            drawLine(ink, Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.86f), sw1, cap)
                            drawLine(ink, Offset(w * 0.78f, h * 0.30f), Offset(w * 0.78f, h * 0.74f), sw1, cap)
                            drawCircle(ink, w * 0.08f, Offset(w * 0.22f, h * 0.38f))
                            drawCircle(ink, w * 0.08f, Offset(w * 0.50f, h * 0.64f))
                            drawCircle(ink, w * 0.08f, Offset(w * 0.78f, h * 0.44f))
                        }
                        HomeMenuIconKind.Spotify -> {
                            // Circle + 3 curved sound-wave arcs
                            drawCircle(ink, radius = w * 0.44f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                            val sw1 = 1.6.dp.toPx()
                            val wave1 = androidx.compose.ui.graphics.Path().apply {
                                moveTo(w * 0.25f, h * 0.37f)
                                quadraticTo(w * 0.52f, h * 0.29f, w * 0.76f, h * 0.40f)
                            }
                            val wave2 = androidx.compose.ui.graphics.Path().apply {
                                moveTo(w * 0.29f, h * 0.52f)
                                quadraticTo(w * 0.51f, h * 0.45f, w * 0.71f, h * 0.54f)
                            }
                            val wave3 = androidx.compose.ui.graphics.Path().apply {
                                moveTo(w * 0.33f, h * 0.66f)
                                quadraticTo(w * 0.50f, h * 0.61f, w * 0.66f, h * 0.68f)
                            }
                            drawPath(wave1, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = sw1, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                            drawPath(wave2, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = sw1 * 0.9f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                            drawPath(wave3, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = sw1 * 0.8f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        }
                        HomeMenuIconKind.YouTube -> {
                            // Rounded TV screen + play triangle
                            drawRoundRect(
                                color = ink,
                                topLeft = Offset(w * 0.08f, h * 0.20f),
                                size = androidx.compose.ui.geometry.Size(w * 0.84f, h * 0.60f),
                                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                                style = stroke,
                            )
                            val tri = androidx.compose.ui.graphics.Path().apply {
                                moveTo(w * 0.41f, h * 0.35f)
                                lineTo(w * 0.66f, h * 0.50f)
                                lineTo(w * 0.41f, h * 0.65f)
                                close()
                            }
                            drawPath(tri, ink)
                        }
                        HomeMenuIconKind.Books -> {
                            // Open book pages
                            val book = androidx.compose.ui.graphics.Path().apply {
                                moveTo(w * 0.50f, h * 0.26f)
                                cubicTo(w * 0.36f, h * 0.18f, w * 0.18f, h * 0.20f, w * 0.10f, h * 0.26f)
                                lineTo(w * 0.10f, h * 0.76f)
                                cubicTo(w * 0.18f, h * 0.70f, w * 0.36f, h * 0.68f, w * 0.50f, h * 0.78f)
                                cubicTo(w * 0.64f, h * 0.68f, w * 0.82f, h * 0.70f, w * 0.90f, h * 0.76f)
                                lineTo(w * 0.90f, h * 0.26f)
                                cubicTo(w * 0.82f, h * 0.20f, w * 0.64f, h * 0.18f, w * 0.50f, h * 0.26f)
                            }
                            drawPath(book, ink, style = stroke)
                            drawLine(ink, Offset(w * 0.50f, h * 0.26f), Offset(w * 0.50f, h * 0.78f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                        HomeMenuIconKind.Clock -> {
                            // Clock circle + hands
                            drawCircle(ink, radius = w * 0.44f, style = stroke)
                            drawLine(ink, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.50f, h * 0.26f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            drawLine(ink, Offset(w * 0.50f, h * 0.50f), Offset(w * 0.68f, h * 0.58f), strokeWidth = stroke.width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        }
                        HomeMenuIconKind.VoiceMemos -> {
                            // 5 waveform bars
                            val xs = floatArrayOf(0.18f, 0.34f, 0.50f, 0.66f, 0.82f)
                            val halfH = floatArrayOf(0.14f, 0.30f, 0.40f, 0.24f, 0.14f)
                            for (i in xs.indices) {
                                drawLine(
                                    ink,
                                    Offset(w * xs[i], h * (0.50f - halfH[i])),
                                    Offset(w * xs[i], h * (0.50f + halfH[i])),
                                    strokeWidth = 1.8.dp.toPx(),
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}
