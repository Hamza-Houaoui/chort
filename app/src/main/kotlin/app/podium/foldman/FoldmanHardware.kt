package app.podium.foldman

import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Ported from Foldman (https://github.com/deveshrai/Foldman), Copyright 2026 Devesh Rai,
 * under the Apache License, Version 2.0 (see third_party/licenses/NOTICE-Foldman.txt).
 * Adapted to Compose Foundation without Material3 and extended for CHORT's sources & finishes.
 */

enum class TapeTransport { STOPPED, PLAYING, PAUSED, REWINDING, FAST_FORWARDING }

val TapeTransport.isMoving: Boolean
    get() = this == TapeTransport.PLAYING || this == TapeTransport.REWINDING || this == TapeTransport.FAST_FORWARDING

enum class TapeSource(
    val label: String,
    val shellColor: Color,
    val badge: String,
    val formulation: String,
) {
    LOCAL("Local Mixtape", Color(0xFF3A3D44), "CH 90", "TYPE I  NORMAL"),
    MY_MIX("My Mix", Color(0xFF6B3FA0), "MX ∞", "TYPE IV  MIX"),
    PLAYLISTS("Playlists", Color(0xFFDCD5C7), "PL 90", "TYPE II  CrO₂"),
    DOWNLOADS("MP3 Downloads", Color(0xFF8C6F39), "DL 90", "TYPE IV  METAL"),
    YT_MUSIC("YouTube Music", Color(0xFFB8322A), "YT ∞", "TYPE II  HIGH"),
    SPOTIFY("Spotify", Color(0xFF1DB954), "SP ∞", "TYPE II  CrO₂"),
    SOUNDCLOUD("SoundCloud", Color(0xFFD95B26), "SC ∞", "TYPE II  HIGH"),
    RADIO("FM Radio", Color(0xFF236B6E), "FM ∞", "STEREO  TUNER"),
}

enum class WalkmanFinish(
    val id: String,
    val label: String,
    val enamel: Color,
    val lightInk: Boolean,
) {
    BLUE_TPS_L2("BLUE_TPS_L2", "TPS-L2 Blue", Color(0xFF2F6FB5), lightInk = true),
    SPORTS_YELLOW("SPORTS_YELLOW", "Sports Yellow", Color(0xFFD9A118), lightInk = false),
    MATTE_BLACK_DD("MATTE_BLACK_DD", "Matte Black DD", Color(0xFF23252A), lightInk = true),
    ANNIVERSARY_RED("ANNIVERSARY_RED", "Anniversary Red", Color(0xFFA82828), lightInk = true),
    BRUSHED_SILVER("BRUSHED_SILVER", "Brushed Silver", Color(0xFF7D828A), lightInk = true);

    companion object {
        fun fromId(id: String): WalkmanFinish = entries.firstOrNull { it.id == id } ?: BLUE_TPS_L2
    }
}

data class LabelPalette(
    val paper: Color,
    val stripe: Color,
    val stripe2: Color,
    val ink: Color,
) {
    companion object {
        val Default = LabelPalette(
            paper = Color(0xFFF2EBDC),
            stripe = Color(0xFFE8642C),
            stripe2 = Color(0xFFF2B33D),
            ink = Color(0xFF2A2522),
        )

        fun fromBitmap(bmp: Bitmap?): LabelPalette {
            if (bmp == null || bmp.width <= 0 || bmp.height <= 0) return Default
            var bestSat = -1f
            var primary = Color(0xFFE8642C)
            var secondary = Color(0xFFF2B33D)
            val stepX = (bmp.width / 8).coerceAtLeast(1)
            val stepY = (bmp.height / 8).coerceAtLeast(1)
            val hsv = FloatArray(3)
            for (y in 0 until bmp.height step stepY) {
                for (x in 0 until bmp.width step stepX) {
                    val px = bmp.getPixel(x, y)
                    android.graphics.Color.colorToHSV(px, hsv)
                    val score = hsv[1] * (0.4f + 0.6f * hsv[2])
                    if (score > bestSat && hsv[2] in 0.18f..0.95f) {
                        secondary = primary
                        primary = Color(px or -0x1000000)
                        bestSat = score
                    }
                }
            }
            val paper = lerp(Color(0xFFF4EFE4), primary, 0.10f)
            return LabelPalette(paper = paper, stripe = primary, stripe2 = secondary, ink = Color(0xFF26211E))
        }
    }
}

data class CassetteReadout(
    val source: TapeSource,
    val transport: TapeTransport,
    val title: String,
    val artist: String,
    val album: String,
    val artwork: ImageBitmap?,
    val label: LabelPalette,
    val positionMs: Long,
    val durationMs: Long,
    val hasNext: Boolean,
    val volume: Float,
    val keySounds: Boolean,
    val haptics: Boolean,
    val phonesConnected: Boolean = false,
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0.35f
}

internal object DeckColors {
    val Backdrop = Color(0xFF141210)
    val MetalHi = Color(0xFFE4E5E7)
    val Metal = Color(0xFFC3C5C9)
    val MetalLo = Color(0xFF8F9297)
    val Recess = Color(0xFF1C1C1F)
    val Engrave = Color(0xFF3A3C41)
    val EngraveLight = Color(0xFF6B6E74)
    val Accent = Color(0xFFF0722B)
    val AccentDeep = Color(0xFFC4501A)
    val Led = Color(0xFFFF4A26)
    val Paper = Color(0xFFF2EBDC)
    val PaperLine = Color(0xFFB9CFE0)
    val Ink = Color(0xFF2A2522)
    val Tape = Color(0xFF3D2618)
}

internal val EngravedCaps = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold,
    fontSize = 9.sp,
    letterSpacing = 1.6.sp,
    color = DeckColors.Engrave,
)

/**
 * Synthesised mechanism noises — the clack of a key latching, the softer tick of it releasing,
 * and the thunk of the auto-stop — so zero audio files are needed.
 */
internal class MechSounds {
    private val rate = 44100
    private val latch = track(synth(0.055f, thump = 95f, ring = 2300f, click = 0.9f, gain = 0.55f))
    private val release = track(synth(0.03f, thump = 180f, ring = 3400f, click = 0.5f, gain = 0.3f))
    private val thunk = track(synth(0.09f, thump = 70f, ring = 1500f, click = 0.6f, gain = 0.7f))

    fun keyDown() = play(latch)
    fun keyUp() = play(release)
    fun autoStop() = play(thunk)

    private fun play(t: AudioTrack?) {
        t ?: return
        runCatching {
            t.stop()
            t.reloadStaticData()
            t.play()
        }
    }

    private fun synth(seconds: Float, thump: Float, ring: Float, click: Float, gain: Float): ShortArray {
        val n = (rate * seconds).toInt()
        val rnd = Random(3)
        var prevNoise = 0.0
        return ShortArray(n) { i ->
            val t = i.toDouble() / rate
            val white = rnd.nextDouble(-1.0, 1.0)
            val noise = (white - prevNoise) * 0.5
            prevNoise = white
            val s = click * noise * exp(-t / 0.0022) +
                0.9 * sin(2 * PI * thump * t) * exp(-t / 0.014) +
                0.25 * sin(2 * PI * ring * t) * exp(-t / 0.005)
            (s * gain * 32767 * 0.6).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun track(pcm: ShortArray): AudioTrack? = runCatching {
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
            .also { it.write(pcm, 0, pcm.size) }
    }.getOrNull()

    fun release() {
        listOf(latch, release, thunk).forEach { runCatching { it?.release() } }
    }
}

internal val LocalMechSounds = staticCompositionLocalOf<MechSounds?> { null }
internal val LocalFoldmanHaptics = staticCompositionLocalOf { true }

// ---------------------------------------------------------------------------
// Reel Physics & Deck Animations
// ---------------------------------------------------------------------------

@Stable
internal class ReelMotion {
    var leftAngle by mutableFloatStateOf(0f)
        private set
    var rightAngle by mutableFloatStateOf(0f)
        private set
    var leftDelta by mutableFloatStateOf(0f)
        private set
    var rightDelta by mutableFloatStateOf(0f)
        private set
    var shownProgress by mutableFloatStateOf(0f)
        private set
    var counter by mutableDoubleStateOf(0.0)
        private set
    var tapeSpeed by mutableFloatStateOf(0f)
        private set

    val leftRadius: Float get() = packRadius(1f - shownProgress)
    val rightRadius: Float get() = packRadius(shownProgress)

    fun resetCounter() {
        counter = 0.0
    }

    fun step(dt: Float, transport: TapeTransport, progress: Float) {
        val target = when (transport) {
            TapeTransport.PLAYING -> PLAY_SPEED
            TapeTransport.FAST_FORWARDING -> PLAY_SPEED * WIND_VISUAL
            TapeTransport.REWINDING -> -PLAY_SPEED * WIND_VISUAL
            TapeTransport.PAUSED, TapeTransport.STOPPED -> 0f
        }
        val tau = when {
            abs(target) > abs(tapeSpeed) -> if (abs(target) > PLAY_SPEED) 0.45f else 0.09f
            abs(tapeSpeed) > PLAY_SPEED * 1.5f -> 0.28f
            else -> 0.05f
        }
        tapeSpeed += (target - tapeSpeed) * (1f - exp(-dt / tau))
        if (target == 0f && abs(tapeSpeed) < 0.4f) tapeSpeed = 0f

        val gap = progress - shownProgress
        shownProgress = if (abs(gap) < 0.004f) progress else shownProgress + gap * (1f - exp(-dt / 0.35f))

        val dl = -tapeSpeed / leftRadius * RAD_TO_DEG * dt
        val dr = -tapeSpeed / rightRadius * RAD_TO_DEG * dt
        leftAngle = (leftAngle + dl) % 360f
        rightAngle = (rightAngle + dr) % 360f
        leftDelta = dl
        rightDelta = dr
        counter += -dr / 360.0 * COUNTER_RATIO
    }

    val isAtRest: Boolean get() = tapeSpeed == 0f

    companion object {
        const val R_EMPTY = 9.8f
        const val R_FULL = 21.0f
        const val PLAY_SPEED = 47.6f
        const val WIND_VISUAL = 6f
        private const val COUNTER_RATIO = 0.5
        private const val RAD_TO_DEG = 57.29578f

        fun packRadius(fraction: Float): Float =
            sqrt(R_EMPTY * R_EMPTY + fraction.coerceIn(0f, 1f) * (R_FULL * R_FULL - R_EMPTY * R_EMPTY))
    }
}

@Stable
internal class DeckAnimations {
    val reels = ReelMotion()
    val insert = Animatable(1f)
    val pop = Animatable(0f)
}

@Composable
internal fun rememberDeckAnimations(transport: TapeTransport, progress: Float): DeckAnimations {
    val anim = remember { DeckAnimations() }
    val currentTransport by rememberUpdatedState(transport)
    val currentProgress by rememberUpdatedState(progress)
    LaunchedEffect(anim) {
        var last = 0L
        while (true) {
            val reels = anim.reels
            if (reels.isAtRest && !currentTransport.isMoving && abs(reels.shownProgress - currentProgress) < 0.004f) {
                snapshotFlow { currentTransport.isMoving || abs(reels.shownProgress - currentProgress) >= 0.004f }.first { it }
                last = 0L
            }
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                reels.step(dt, currentTransport, currentProgress)
            }
        }
    }
    return anim
}

// ---------------------------------------------------------------------------
// Metal Chassis, Enamel Body, Chrome Wordmark & Hardware Controls
// ---------------------------------------------------------------------------

internal fun Modifier.quarterTurn(enabled: Boolean = true): Modifier = if (!enabled) this else layout { measurable, c ->
    val p = measurable.measure(Constraints(c.minHeight, c.maxHeight, c.minWidth, c.maxWidth))
    layout(p.height, p.width) {
        p.placeWithLayer((p.height - p.width) / 2, (p.width - p.height) / 2) { rotationZ = -90f }
    }
}

internal fun Modifier.chassis(corner: Dp = 30.dp, screws: Boolean = true): Modifier = drawWithCache {
    val r = corner.toPx()
    val rnd = Random(7)
    val hairlines = List(4) { Path() }
    var y = 0f
    while (y < size.height) {
        val x0 = rnd.nextFloat() * size.width * 0.3f
        val x1 = size.width - rnd.nextFloat() * size.width * 0.3f
        val p = hairlines[rnd.nextInt(4)]
        p.moveTo(x0, y)
        p.lineTo(x1, y)
        y += 0.6f + rnd.nextFloat() * 1.4f
    }
    val body = Brush.verticalGradient(
        0f to DeckColors.MetalHi,
        0.18f to DeckColors.Metal,
        0.75f to Color(0xFFB6B8BC),
        1f to DeckColors.MetalLo,
    )
    val sheen = Brush.linearGradient(
        0f to Color.Transparent,
        0.45f to Color.White.copy(alpha = 0.16f),
        0.55f to Color.Transparent,
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    onDrawBehind {
        drawRoundRect(Color.Black.copy(alpha = 0.55f), topLeft = Offset(0f, 6f), cornerRadius = CornerRadius(r))
        drawRoundRect(body, cornerRadius = CornerRadius(r))
        val alphas = floatArrayOf(0.05f, 0.08f, 0.04f, 0.10f)
        hairlines.forEachIndexed { i, p ->
            drawPath(p, if (i % 2 == 0) Color.White.copy(alpha = alphas[i]) else Color.Black.copy(alpha = alphas[i]), style = Stroke(0.8f))
        }
        drawRoundRect(sheen, cornerRadius = CornerRadius(r))
        drawRoundRect(Color.White.copy(alpha = 0.7f), cornerRadius = CornerRadius(r), style = Stroke(2.5f))
        drawRoundRect(
            Color.Black.copy(alpha = 0.25f),
            topLeft = Offset(1.5f, 1.5f),
            size = Size(size.width - 3f, size.height - 3f),
            cornerRadius = CornerRadius((r - 1.5f).coerceAtLeast(0f)),
            style = Stroke(1.5f),
        )
        if (screws) {
            val inset = r * 0.62f
            val sr = 5.dp.toPx()
            listOf(
                Offset(inset, inset),
                Offset(size.width - inset, inset),
                Offset(inset, size.height - inset),
                Offset(size.width - inset, size.height - inset),
            ).forEachIndexed { i, c -> drawScrew(c, sr, 20f + i * 37f) }
        }
    }
}

internal fun DrawScope.drawScrew(center: Offset, radius: Float, slotAngle: Float) {
    drawCircle(Color.Black.copy(alpha = 0.35f), radius * 1.15f, center + Offset(0f, radius * 0.15f))
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFEDEEF0), Color(0xFF9A9DA2), Color(0xFF6E7176)),
            center = center - Offset(radius * 0.3f, radius * 0.3f),
            radius = radius * 1.6f,
        ),
        radius,
        center,
    )
    rotate(slotAngle, center) {
        val w = radius * 0.28f
        drawLine(Color(0xFF45474B), center - Offset(radius * 0.75f, 0f), center + Offset(radius * 0.75f, 0f), w)
        drawLine(Color(0xFF45474B), center - Offset(0f, radius * 0.75f), center + Offset(0f, radius * 0.75f), w)
    }
}

internal fun Modifier.recess(corner: Dp = 14.dp): Modifier = drawWithCache {
    val r = CornerRadius(corner.toPx())
    val inner = Brush.verticalGradient(listOf(Color(0xFF0F0F11), DeckColors.Recess, Color(0xFF29292D)))
    onDrawBehind {
        drawRoundRect(Color.White.copy(alpha = 0.55f), topLeft = Offset(0f, 1.5f), cornerRadius = r)
        drawRoundRect(inner, size = Size(size.width, (size.height - 1.5f).coerceAtLeast(1f)), cornerRadius = r)
        drawRoundRect(Color.Black.copy(alpha = 0.6f), size = Size(size.width, (size.height - 1.5f).coerceAtLeast(1f)), cornerRadius = r, style = Stroke(2f))
    }
}

internal fun Modifier.paintedBody(color: Color, capHeight: Dp = 0.dp, corner: Dp = 34.dp, framed: Boolean = true): Modifier = drawWithCache {
    val r = CornerRadius(corner.toPx())
    val rnd = Random(5)
    val grain = Path()
    repeat(((size.width * size.height / 260f).toInt()).coerceIn(0, 24000)) {
        val x = rnd.nextFloat() * size.width
        val y = rnd.nextFloat() * size.height
        grain.addRect(Rect(x, y, x + 1.2f, y + 1.2f))
    }
    val body = Brush.verticalGradient(listOf(lerp(color, Color.White, 0.16f), color, lerp(color, Color.Black, 0.22f)))
    val cap = capHeight.toPx()
    onDrawBehind {
        if (framed) drawRoundRect(Color.Black.copy(alpha = 0.5f), topLeft = Offset(0f, 8f), cornerRadius = r)
        drawRoundRect(body, cornerRadius = r)
        drawPath(grain, Color.White.copy(alpha = 0.045f))
        if (cap > 0f) {
            drawRoundRect(
                Brush.verticalGradient(listOf(lerp(color, Color.White, 0.3f), lerp(color, Color.White, 0.12f)), 0f, cap),
                size = Size(size.width, cap + r.x),
                cornerRadius = r,
            )
            drawRect(lerp(color, Color.White, 0.12f), Offset(0f, cap), Size(size.width, r.x))
            drawRect(body, Offset(0f, cap), Size(size.width, r.x))
            drawLine(Color.Black.copy(alpha = 0.35f), Offset(0f, cap), Offset(size.width, cap), 2f)
            drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, cap + 2f), Offset(size.width, cap + 2f), 1f)
        }
        drawRoundRect(
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.Black.copy(alpha = 0.12f)), Offset.Zero, Offset(size.width, size.height)),
            cornerRadius = r,
        )
        if (framed) drawRoundRect(Color.White.copy(alpha = 0.35f), cornerRadius = r, style = Stroke(2f))
    }
}

internal fun Modifier.bezel(corner: Dp = 6.dp): Modifier = drawWithCache {
    val r = CornerRadius(corner.toPx())
    onDrawBehind {
        drawRoundRect(Color.White.copy(alpha = 0.7f), topLeft = Offset(0f, 1.5f), cornerRadius = r)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF55585D), Color(0xFF2A2C30))), size = Size(size.width, (size.height - 1.5f).coerceAtLeast(1f)), cornerRadius = r)
        drawRoundRect(Color.Black, topLeft = Offset(3f, 3f), size = Size((size.width - 6f).coerceAtLeast(1f), (size.height - 7.5f).coerceAtLeast(1f)), cornerRadius = CornerRadius(r.x * 0.6f))
    }
}

@Composable
internal fun Wordmark(text: String, size: TextUnit, modifier: Modifier = Modifier, light: Boolean = true) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Black,
            fontSize = size,
            letterSpacing = size * 0.04f,
            brush = if (light) {
                Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFDDE1E6), Color(0xFFA9AFB7), Color(0xFFE9ECEF)))
            } else {
                Brush.verticalGradient(listOf(Color(0xFF3E3524), Color(0xFF1F1A11)))
            },
            shadow = Shadow(Color.Black.copy(alpha = if (light) 0.45f else 0.22f), Offset(0f, 3f), 4f),
        ),
        maxLines = 1,
    )
}

@Composable
internal fun SlideSwitch(
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    caption: String,
    modifier: Modifier = Modifier,
    onLabel: String = "ON",
    offLabel: String = "OFF",
    height: Dp = 54.dp,
) {
    val view = LocalView.current
    val haptics = LocalFoldmanHaptics.current
    val sounds = LocalMechSounds.current
    val toggle by rememberUpdatedState(onToggle)
    val state by rememberUpdatedState(on)
    val pos by animateFloatAsState(if (on) 0f else 1f, spring(dampingRatio = 0.7f, stiffness = 1600f), label = "slide")
    val measurer = rememberTextMeasurer()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(
            caption,
            style = EngravedCaps.copy(fontSize = 6.5.sp, letterSpacing = 0.6.sp, color = Color(0xFF2E3034)),
            maxLines = 1,
            softWrap = false,
        )
        Canvas(
            Modifier
                .size(38.dp, height)
                .semantics {
                    role = Role.Switch
                    contentDescription = caption
                    stateDescription = if (on) onLabel else offLabel
                }
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        sounds?.keyDown()
                        toggle(!state)
                    }
                },
        ) {
            val small = TextStyle(fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E3034))
            val trackW = size.width * 0.42f
            val top = 4f
            val trackH = size.height - 8f
            val onL = measurer.measure(onLabel, small)
            val offL = measurer.measure(offLabel, small)
            val x = (maxOf(onL.size.width, offL.size.width) + 3f).coerceAtMost(size.width - trackW)
            drawText(onL, topLeft = Offset(0f, top + trackH * 0.18f - onL.size.height / 2f))
            drawText(offL, topLeft = Offset(0f, top + trackH * 0.82f - offL.size.height / 2f))
            drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(x, top + 1.5f), Size(trackW, trackH), CornerRadius(4f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF070708), Color(0xFF2A2B2E))), Offset(x, top), Size(trackW, trackH), CornerRadius(4f))
            val nubH = trackH * 0.42f
            val ny = top + 2f + (trackH - nubH - 4f) * pos
            drawRoundRect(
                Brush.horizontalGradient(listOf(Color(0xFFE9EAEC), Color(0xFF9A9DA2), Color(0xFFD5D7DA)), x, x + trackW),
                Offset(x + 2f, ny),
                Size(trackW - 4f, nubH),
                CornerRadius(3f),
            )
            for (i in 1..4) {
                val y = ny + nubH * i / 5f
                drawLine(Color.Black.copy(alpha = 0.35f), Offset(x + 4f, y), Offset(x + trackW - 4f, y), 1f)
            }
        }
    }
}

@Composable
internal fun EjectArrow(onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Color(0xFFE6EAF0), up: Boolean = true) {
    val action by rememberUpdatedState(onClick)
    Canvas(
        modifier
            .semantics { role = Role.Button; contentDescription = "Eject: choose a tape" }
            .pointerInput(Unit) { detectTapGestures { action() } },
    ) {
        val w = size.width
        val h = size.height
        val p = if (up) Path().apply {
            moveTo(w / 2f, 0f); lineTo(w, h * 0.35f); lineTo(w * 0.68f, h * 0.35f); lineTo(w * 0.68f, h)
            lineTo(w * 0.32f, h); lineTo(w * 0.32f, h * 0.35f); lineTo(0f, h * 0.35f); close()
        } else Path().apply {
            moveTo(0f, h / 2f); lineTo(w * 0.3f, 0f); lineTo(w * 0.3f, h * 0.3f); lineTo(w, h * 0.3f)
            lineTo(w, h * 0.7f); lineTo(w * 0.3f, h * 0.7f); lineTo(w * 0.3f, h); close()
        }
        drawPath(p, Color.Black.copy(alpha = 0.25f), style = Stroke(3.5f))
        drawPath(p, color, style = Stroke(2.2f))
    }
}

@Composable
internal fun VolumeSlider(volume: Float, onVolume: (Float) -> Unit, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(volume)
    val set by rememberUpdatedState(onVolume)
    val measurer = rememberTextMeasurer()
    Canvas(
        modifier
            .semantics {
                contentDescription = "Volume"
                progressBarRangeInfo = ProgressBarRangeInfo(current, 0f..1f)
                setProgress { set(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    set((current - drag.y / (size.height * 0.8f).coerceAtLeast(1f)).coerceIn(0f, 1f))
                }
            },
    ) {
        val ink = Color(0xFF34363B)
        val small = TextStyle(fontSize = 7.sp, fontWeight = FontWeight.Bold, color = ink)
        val labelH = 12.dp.toPx()
        val top = 4f
        val bottom = (size.height - labelH - 4f).coerceAtLeast(top + 16f)
        val trackW = size.width * 0.13f
        val xs = listOf(size.width * 0.42f, size.width * 0.66f)
        for (i in 0..10) {
            val y = bottom - (bottom - top) * i / 10f
            drawLine(ink, Offset(size.width * 0.22f, y), Offset(size.width * (if (i % 5 == 0) 0.32f else 0.28f), y), 1.2f)
            if (i % 2 == 0) {
                val l = measurer.measure(i.toString(), small)
                drawText(l, topLeft = Offset((size.width * 0.18f - l.size.width).coerceAtLeast(0f), y - l.size.height / 2f))
            }
        }
        xs.forEach { x ->
            drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(x - trackW / 2f, top + 1.5f), Size(trackW, bottom - top), CornerRadius(3f))
            drawRoundRect(Color(0xFF0A0A0B), Offset(x - trackW / 2f, top), Size(trackW, bottom - top), CornerRadius(3f))
        }
        val nubH = 30.dp.toPx().coerceAtMost((bottom - top) * 0.3f)
        val ny = bottom - nubH - (bottom - top - nubH) * current.coerceIn(0f, 1f)
        val left = xs[0] - trackW * 1.6f
        val right = xs[1] + trackW * 1.6f
        drawRoundRect(Color.Black.copy(alpha = 0.4f), Offset(left, ny + 2f), Size(right - left, nubH), CornerRadius(3f))
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color(0xFFF2F3F5), Color(0xFFA6A9AE), Color(0xFFE2E4E7), Color(0xFF9EA1A6)), left, right),
            Offset(left, ny),
            Size(right - left, nubH),
            CornerRadius(3f),
        )
        for (i in 1..8) {
            val y = ny + nubH * i / 9f
            drawLine(Color.Black.copy(alpha = 0.3f), Offset(left + 3f, y), Offset(right - 3f, y), 1f)
        }
        val l = measurer.measure("LEFT", small)
        val r = measurer.measure("RIGHT", small)
        drawText(l, topLeft = Offset((xs[0] - l.size.width / 2f).coerceAtLeast(0f), size.height - labelH))
        drawText(r, topLeft = Offset((xs[1] - r.size.width / 2f + 4f).coerceAtLeast(0f), size.height - labelH))
    }
}

@Composable
internal fun HorizontalVolumeSlider(volume: Float, onVolume: (Float) -> Unit, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(volume)
    val set by rememberUpdatedState(onVolume)
    Canvas(
        modifier
            .semantics {
                contentDescription = "Volume"
                progressBarRangeInfo = ProgressBarRangeInfo(current, 0f..1f)
                setProgress { set(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    set((current + drag.x / (size.width * 0.85f).coerceAtLeast(1f)).coerceIn(0f, 1f))
                }
            },
    ) {
        val ink = Color(0xFF34363B)
        val left = 6f
        val right = (size.width - 6f).coerceAtLeast(left + 16f)
        val trackH = (size.height * 0.16f).coerceAtLeast(2.5f)
        val ys = listOf(size.height * 0.34f, size.height * 0.64f)
        for (i in 0..10) {
            val x = left + (right - left) * i / 10f
            drawLine(ink, Offset(x, 1f), Offset(x, if (i % 5 == 0) size.height * 0.18f else size.height * 0.11f), 1.1f)
        }
        ys.forEach { cy ->
            drawRoundRect(
                Color(0xFF0B0B0C),
                Offset(left, cy - trackH / 2f),
                Size(right - left, trackH),
                CornerRadius(2f),
            )
        }
        val nubW = (size.width * 0.18f).coerceIn(14f, 24f)
        val nx = (left + (right - left) * current - nubW / 2f).coerceIn(left, right - nubW)
        val top = size.height * 0.18f
        val bottom = size.height * 0.90f
        drawRoundRect(Color.Black.copy(alpha = 0.4f), Offset(nx + 2f, top + 2f), Size(nubW, bottom - top), CornerRadius(3f))
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFFF2F3F5), Color(0xFFA6A9AE), Color(0xFFE2E4E7), Color(0xFF9EA1A6)), top, bottom),
            Offset(nx, top),
            Size(nubW, bottom - top),
            CornerRadius(3f),
        )
        for (i in 1..4) {
            val x = nx + nubW * i / 5f
            drawLine(Color.Black.copy(alpha = 0.28f), Offset(x, top + 2f), Offset(x, bottom - 2f), 1f)
        }
    }
}

@Composable
internal fun HotlineButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val action by rememberUpdatedState(onClick)
    val view = LocalView.current
    val haptics = LocalFoldmanHaptics.current
    val sounds = LocalMechSounds.current
    var down by remember { mutableStateOf(false) }
    val depth by animateFloatAsState(if (down) 1f else 0f, spring(stiffness = 2500f), label = "hotline")
    Canvas(
        modifier
            .semantics { role = Role.Button; contentDescription = "Tapes" }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    down = true
                    if (haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                    sounds?.keyDown()
                    action()
                    tryAwaitRelease()
                    down = false
                })
            },
    ) {
        val lift = size.height * 0.25f * (1f - depth)
        drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(0f, size.height * 0.25f), Size(size.width, size.height * 0.75f), CornerRadius(4f))
        drawRoundRect(Color(0xFFC77A0A), Offset(0f, size.height * 0.25f - lift + size.height * 0.3f), Size(size.width, size.height * 0.45f), CornerRadius(4f))
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFFFFD25A), Color(0xFFF5A915)), 0f, size.height),
            Offset(0f, size.height * 0.25f - lift),
            Size(size.width, size.height * 0.5f),
            CornerRadius(4f),
        )
        drawLine(Color.White.copy(alpha = 0.6f), Offset(4f, size.height * 0.25f - lift + 2f), Offset(size.width - 4f, size.height * 0.25f - lift + 2f), 1.2f)
    }
}

@Composable
internal fun MicGrille(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val step = 5.dp.toPx()
        var y = step / 2
        while (y < size.height) {
            var x = step / 2
            while (x < size.width) {
                drawCircle(Color.White.copy(alpha = 0.5f), 1.2f, Offset(x, y + 0.8f))
                drawCircle(Color(0xFF26272A), 1.2f, Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

@Composable
internal fun PhonesJack(modifier: Modifier = Modifier, connected: Boolean = false) {
    Canvas(modifier) {
        val r = size.minDimension / 2f
        if (connected) {
            drawCircle(
                Brush.radialGradient(listOf(Color(0xAA2BFF6E), Color.Transparent), center, r * 1.45f),
                r * 1.45f,
            )
            drawCircle(Brush.radialGradient(listOf(Color(0xFFB8FFD0), Color(0xFF22B854)), center, r), r)
            drawCircle(Color(0xFF0A2413), r * 0.62f)
            drawCircle(Color(0xFF4DFF88), r * 0.38f)
            drawCircle(Color.White.copy(alpha = 0.75f), r * 0.14f, center - Offset(r * 0.14f, r * 0.14f))
        } else {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFE6E8EB), Color(0xFF8E9196)), center, r), r)
            drawCircle(Color(0xFF050505), r * 0.62f)
            drawCircle(Color(0xFF2A2B2E), r * 0.3f)
        }
    }
}

// ---------------------------------------------------------------------------
// Latching Mechanical Piano Keys & AMS Mini Push-Buttons
// ---------------------------------------------------------------------------

internal enum class KeySymbol { STOP, REW, PLAY, FF, PAUSE, PREV, NEXT, DECK }

@Composable
internal fun TransportKeys(
    transport: TapeTransport,
    onStop: () -> Unit,
    onRewind: () -> Unit,
    onPlay: () -> Unit,
    onFastForward: () -> Unit,
    onPause: () -> Unit,
    modifier: Modifier = Modifier,
    keyHeight: Dp = 86.dp,
    vertical: Boolean = false,
) {
    val cc = if (vertical) DeckColors.Engrave else Color(0xFF9EA1A7)
    val keys: @Composable (Modifier, Modifier) -> Unit = { k, play ->
        DeckKey(KeySymbol.REW, "REW", latched = transport == TapeTransport.REWINDING, onPress = onRewind, modifier = k, height = keyHeight, captionColor = cc)
        DeckKey(
            KeySymbol.PLAY,
            "PLAY",
            latched = transport == TapeTransport.PLAYING || transport == TapeTransport.PAUSED,
            onPress = onPlay,
            modifier = play,
            height = keyHeight,
            captionColor = cc,
            accent = transport == TapeTransport.PLAYING,
        )
        DeckKey(KeySymbol.FF, "FF", latched = transport == TapeTransport.FAST_FORWARDING, onPress = onFastForward, modifier = k, height = keyHeight, captionColor = cc)
        DeckKey(KeySymbol.PAUSE, "PAUSE", latched = transport == TapeTransport.PAUSED, onPress = onPause, modifier = k, height = keyHeight, captionColor = cc)
        DeckKey(KeySymbol.STOP, "STOP·EJECT", latched = false, onPress = onStop, modifier = k, height = keyHeight, captionColor = cc, mark = if (transport == TapeTransport.STOPPED) Color(0xFFC8352B) else null)
    }
    if (vertical) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            keys(Modifier.fillMaxWidth(), Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier.recess(16.dp).padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            keys(Modifier.weight(1f), Modifier.weight(1.35f))
        }
    }
}

@Composable
internal fun DeckKey(
    symbol: KeySymbol?,
    caption: String,
    latched: Boolean,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 86.dp,
    accent: Boolean = false,
    mark: Color? = null,
    captionColor: Color = Color(0xFF9EA1A7),
) {
    var pressed by remember { mutableStateOf(false) }
    val view = LocalView.current
    val sounds = LocalMechSounds.current
    val haptics = LocalFoldmanHaptics.current
    val action by rememberUpdatedState(onPress)
    val depth by animateFloatAsState(
        when {
            pressed -> 1f
            latched -> 0.72f
            else -> 0f
        },
        spring(dampingRatio = 0.5f, stiffness = 2200f),
        label = "key",
    )
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(
            caption,
            style = EngravedCaps.copy(color = captionColor, fontSize = 7.sp, letterSpacing = 0.6.sp, textAlign = TextAlign.Center),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height(4.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .semantics {
                    role = Role.Button
                    contentDescription = caption
                    stateDescription = if (latched) "Down" else "Up"
                }
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        pressed = true
                        if (haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                        sounds?.keyDown()
                        action()
                        tryAwaitRelease()
                        pressed = false
                        if (haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)
                        sounds?.keyUp()
                    })
                },
        ) { drawKey(symbol, depth, accent, latched, mark) }
    }
}

private fun DrawScope.drawKey(symbol: KeySymbol?, depth: Float, accent: Boolean, latched: Boolean, mark: Color?) {
    val w = size.width
    val h = size.height
    val travel = h * 0.16f
    val front = h * 0.17f * (1f - depth * 0.85f)
    val top = travel * depth
    val faceH = (h - travel - h * 0.17f).coerceAtLeast(4f)
    val r = CornerRadius(w * 0.09f)
    drawRoundRect(Color.Black.copy(alpha = 0.7f), topLeft = Offset(-1f, top + 2f), size = Size(w + 2f, faceH + front + 2f), cornerRadius = r)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF8D9095), Color(0xFF55585C)), top + faceH - r.x, top + faceH + front),
        topLeft = Offset(0f, top + faceH - r.x),
        size = Size(w, front + r.x),
        cornerRadius = r,
    )
    val base = if (accent) Color(0xFFD9DBDE) else Color(0xFFCFD1D5)
    val shade = 0.12f * depth
    drawRoundRect(
        Brush.verticalGradient(
            listOf(lerp(Color(0xFFF7F8F9), Color.Black, shade), lerp(base, Color.Black, shade), lerp(Color(0xFFA9ACB1), Color.Black, shade)),
            top,
            top + faceH,
        ),
        topLeft = Offset(0f, top),
        size = Size(w, faceH),
        cornerRadius = r,
    )
    for (i in 1..4) {
        val y = top + faceH * 0.08f * i
        drawLine(Color.Black.copy(alpha = 0.07f), Offset(w * 0.12f, y), Offset(w * 0.88f, y), 1f)
    }
    drawRoundRect(Color.White.copy(alpha = 0.8f), topLeft = Offset(0.8f, top + 0.8f), size = Size((w - 1.6f).coerceAtLeast(1f), (faceH - 1.6f).coerceAtLeast(1f)), cornerRadius = r, style = Stroke(1.2f))
    if (accent || mark != null) {
        drawRoundRect(mark ?: DeckColors.Accent, topLeft = Offset(w * 0.18f, top + faceH - h * 0.1f), size = Size(w * 0.64f, h * 0.035f), cornerRadius = CornerRadius(h))
    }
    val c = Offset(w / 2f, top + faceH * 0.48f)
    val s = minOf(w, faceH) * 0.16f
    val ink = if (accent && latched) DeckColors.AccentDeep else DeckColors.Engrave
    if (symbol != null) {
        drawKeySymbol(symbol, c, s, ink)
    } else {
        drawCircle(ink, s * 0.55f, c, style = Stroke(s * 0.32f))
    }
}

internal fun DrawScope.drawKeySymbol(symbol: KeySymbol, c: Offset, s: Float, ink: Color) {
    fun tri(cx: Float, dir: Float) = Path().apply {
        moveTo(cx - s * 0.8f * dir, c.y - s)
        lineTo(cx + s * 0.8f * dir, c.y)
        lineTo(cx - s * 0.8f * dir, c.y + s)
        close()
    }
    when (symbol) {
        KeySymbol.STOP -> drawRect(ink, Offset(c.x - s * 0.85f, c.y - s * 0.85f), Size(s * 1.7f, s * 1.7f))
        KeySymbol.PLAY -> drawPath(tri(c.x + s * 0.1f, 1f), ink)
        KeySymbol.FF -> {
            drawPath(tri(c.x - s * 0.7f, 1f), ink); drawPath(tri(c.x + s * 0.7f, 1f), ink)
        }
        KeySymbol.REW -> {
            drawPath(tri(c.x - s * 0.7f, -1f), ink); drawPath(tri(c.x + s * 0.7f, -1f), ink)
        }
        KeySymbol.PAUSE -> {
            drawRect(ink, Offset(c.x - s * 0.8f, c.y - s), Size(s * 0.55f, s * 2f))
            drawRect(ink, Offset(c.x + s * 0.25f, c.y - s), Size(s * 0.55f, s * 2f))
        }
        KeySymbol.PREV -> {
            drawRect(ink, Offset(c.x - s * 1.25f, c.y - s), Size(s * 0.3f, s * 2f))
            drawPath(tri(c.x - s * 0.15f, -1f), ink); drawPath(tri(c.x + s * 1.0f, -1f), ink)
        }
        KeySymbol.NEXT -> {
            drawPath(tri(c.x - s * 1.0f, 1f), ink); drawPath(tri(c.x + s * 0.15f, 1f), ink)
            drawRect(ink, Offset(c.x + s * 0.95f, c.y - s), Size(s * 0.3f, s * 2f))
        }
        KeySymbol.DECK -> {
            drawRect(ink, Offset(c.x - s * 1.15f, c.y - s * 0.75f), Size(s * 2.3f, s * 1.5f), style = Stroke(s * 0.32f))
            drawCircle(ink, s * 0.28f, Offset(c.x - s * 0.45f, c.y))
            drawCircle(ink, s * 0.28f, Offset(c.x + s * 0.45f, c.y))
        }
    }
}

@Composable
internal fun MiniButton(
    caption: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    symbol: KeySymbol? = null,
    diameter: Dp = 34.dp,
    enabled: Boolean = true,
) {
    var pressed by remember { mutableStateOf(false) }
    val view = LocalView.current
    val sounds = LocalMechSounds.current
    val haptics = LocalFoldmanHaptics.current
    val action by rememberUpdatedState(onPress)
    val depth by animateFloatAsState(if (pressed) 1f else 0f, spring(stiffness = 3000f), label = "mini")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(diameter)
                .semantics { role = Role.Button; contentDescription = caption }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(onPress = {
                        pressed = true
                        if (haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        sounds?.keyUp()
                        action()
                        tryAwaitRelease()
                        pressed = false
                    })
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val c = center
                val r = size.minDimension / 2f
                drawCircle(Color.Black.copy(alpha = 0.6f), r, c)
                drawCircle(Color.White.copy(alpha = 0.5f), r, c + Offset(0f, 1.2f), style = Stroke(1f))
                val cap = r * (0.84f - depth * 0.05f)
                drawCircle(
                    Brush.radialGradient(
                        listOf(lerp(Color(0xFFF2F3F5), Color.Black, depth * 0.15f), Color(0xFF9B9EA3)),
                        c - Offset(cap * 0.35f, cap * 0.45f),
                        cap * 1.7f,
                    ),
                    cap,
                    c + Offset(0f, depth * 1.5f),
                )
                symbol?.let {
                    drawKeySymbol(it, c + Offset(0f, depth * 1.5f), cap * 0.3f, if (enabled) DeckColors.Engrave else DeckColors.EngraveLight)
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        BasicText(caption, style = EngravedCaps.copy(fontSize = 7.sp, letterSpacing = 1.sp), maxLines = 1)
    }
}

// ---------------------------------------------------------------------------
// Mechanical 3-Drum Odometer Tape Counter, Operate LED & Analog VU Meters
// ---------------------------------------------------------------------------

@Composable
internal fun TapeCounter(reels: ReelMotion, modifier: Modifier = Modifier, digitWidth: Dp = 18.dp) {
    val measurer = rememberTextMeasurer()
    Canvas(modifier.size(digitWidth * 3 + 10.dp, digitWidth * 1.45f)) {
        val v = ((reels.counter % 1000.0) + 1000.0) % 1000.0
        val pad = 3.dp.toPx()
        val dw = (size.width - pad * 2) / 3f
        val dh = size.height - pad * 2
        drawRoundRect(Color(0xFF070707), cornerRadius = CornerRadius(3.dp.toPx()))
        drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = CornerRadius(3.dp.toPx()), style = Stroke(1f))
        val style = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = (dh * 0.62f).toSp(), color = Color(0xFFF3EFE6))
        val units = v % 10.0
        for (place in 0 until 3) {
            val scale = when (place) { 0 -> 100.0; 1 -> 10.0; else -> 1.0 }
            val whole = floor(v / scale) % 10.0
            val roll = when (place) {
                2 -> units - floor(units)
                1 -> (units - 9.0).coerceIn(0.0, 1.0)
                else -> if (floor(v / 10.0) % 10.0 == 9.0) (units - 9.0).coerceIn(0.0, 1.0) else 0.0
            }.toFloat()
            val x = pad + place * dw
            clipRect(x + 1f, pad, x + dw - 1f, pad + dh) {
                drawRect(Color(0xFF151515), Offset(x + 1f, pad), Size(dw - 2f, dh))
                for (k in 0..1) {
                    val digit = ((whole.toInt() + k) % 10).toString()
                    val layout = measurer.measure(digit, style)
                    val y = pad + (dh - layout.size.height) / 2f + (k - roll) * dh
                    drawText(layout, topLeft = Offset(x + (dw - layout.size.width) / 2f, y))
                }
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.85f),
                        0.3f to Color.Transparent,
                        0.7f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.85f),
                        startY = pad,
                        endY = pad + dh,
                    ),
                    Offset(x + 1f, pad),
                    Size(dw - 2f, dh),
                )
            }
        }
    }
}

@Composable
internal fun DurationDrum(
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
    digitWidth: Dp = 10.dp,
) {
    val measurer = rememberTextMeasurer()
    val remSec = if (durationMs > 0L) ((durationMs - positionMs).coerceAtLeast(0L) / 1000.0) else -1.0
    Canvas(modifier.size(digitWidth * 5 + 8.dp, digitWidth * 1.45f + 6.dp)) {
        val pad = 3.dp.toPx()
        val dw = (size.width - pad * 2) / 5f
        val dh = size.height - pad * 2
        drawRoundRect(Color(0xFF0A0A0B), cornerRadius = CornerRadius(4.dp.toPx()))
        val style = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = (dh * 0.62f).toSp(), color = Color(0xFFF3EFE6))

        fun drawStaticCell(index: Int, ch: String) {
            val x = pad + index * dw
            drawRect(Color(0xFF17171A), Offset(x + 1f, pad), Size(dw - 2f, dh))
            val l = measurer.measure(ch, style)
            drawText(l, topLeft = Offset(x + (dw - l.size.width) / 2f, pad + (dh - l.size.height) / 2f))
        }

        fun drawRollingCell(index: Int, digit: Int, roll: Float, base: Int = 10) {
            val x = pad + index * dw
            drawRect(Color(0xFF17171A), Offset(x + 1f, pad), Size(dw - 2f, dh))
            clipRect(x + 1f, pad, x + dw - 1f, pad + dh) {
                for (delta in -1..1) {
                    val d = ((digit + delta) % base + base) % base
                    val l = measurer.measure(d.toString(), style)
                    val y = pad + (dh - l.size.height) / 2f + (delta + roll) * dh
                    drawText(l, topLeft = Offset(x + (dw - l.size.width) / 2f, y))
                }
            }
        }

        if (remSec < 0.0) {
            val fallback = "--:--"
            for (i in 0 until 5) drawStaticCell(i, fallback[i].toString())
        } else {
            val totalInt = floor(remSec).toInt().coerceAtLeast(0)
            val frac = (1.0 - (remSec - totalInt)).toFloat().coerceIn(0f, 1f) // 0 -> 1 as second ticks down
            val mins = (totalInt / 60).coerceAtMost(99)
            val secs = totalInt % 60
            val sOnes = secs % 10
            val sTens = secs / 10
            val mOnes = mins % 10
            val mTens = mins / 10

            // Smooth rolling drum: ones of seconds rolls continuously; higher digits roll in the last 0.25s before carry
            val sOnesRoll = frac
            val sTensRoll = if (sOnes == 0 && frac > 0.75f) (frac - 0.75f) / 0.25f else 0f
            val mOnesRoll = if (secs == 0 && frac > 0.75f) (frac - 0.75f) / 0.25f else 0f
            val mTensRoll = if (secs == 0 && mOnes == 0 && frac > 0.75f) (frac - 0.75f) / 0.25f else 0f

            drawRollingCell(0, mTens, mTensRoll, 10)
            drawRollingCell(1, mOnes, mOnesRoll, 10)
            drawStaticCell(2, ":")
            drawRollingCell(3, sTens, sTensRoll, 6)
            drawRollingCell(4, sOnes, sOnesRoll, 10)
        }

        for (i in 0 until 5) {
            val x = pad + i * dw
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.85f),
                    0.3f to Color.Transparent,
                    0.7f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.85f),
                    startY = pad,
                    endY = pad + dh,
                ),
                Offset(x + 1f, pad),
                Size(dw - 2f, dh),
            )
        }
    }
}

@Composable
internal fun TapeSourceIcon(tape: TapeSource, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.11f).coerceAtLeast(1.4f)
        when (tape) {
            TapeSource.LOCAL -> {
                val p = Path().apply {
                    moveTo(w * 0.10f, h * 0.28f)
                    lineTo(w * 0.42f, h * 0.28f)
                    lineTo(w * 0.52f, h * 0.40f)
                    lineTo(w * 0.90f, h * 0.40f)
                    lineTo(w * 0.90f, h * 0.82f)
                    lineTo(w * 0.10f, h * 0.82f)
                    close()
                }
                drawPath(p, tint, style = Stroke(sw, cap = StrokeCap.Round))
            }
            TapeSource.MY_MIX -> {
                drawLine(tint, Offset(w * 0.22f, h * 0.24f), Offset(w * 0.22f, h * 0.78f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.86f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.78f, h * 0.30f), Offset(w * 0.78f, h * 0.74f), sw, StrokeCap.Round)
                drawCircle(tint, w * 0.10f, Offset(w * 0.22f, h * 0.38f))
                drawCircle(tint, w * 0.10f, Offset(w * 0.50f, h * 0.64f))
                drawCircle(tint, w * 0.10f, Offset(w * 0.78f, h * 0.44f))
            }
            TapeSource.PLAYLISTS -> {
                drawLine(tint, Offset(w * 0.12f, h * 0.26f), Offset(w * 0.88f, h * 0.26f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.12f, h * 0.50f), Offset(w * 0.88f, h * 0.50f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.12f, h * 0.74f), Offset(w * 0.62f, h * 0.74f), sw, StrokeCap.Round)
                drawCircle(tint, w * 0.11f, Offset(w * 0.80f, h * 0.74f))
            }
            TapeSource.DOWNLOADS -> {
                drawLine(tint, Offset(w * 0.50f, h * 0.14f), Offset(w * 0.50f, h * 0.64f), sw, StrokeCap.Round)
                val arrow = Path().apply {
                    moveTo(w * 0.28f, h * 0.46f)
                    lineTo(w * 0.50f, h * 0.68f)
                    lineTo(w * 0.72f, h * 0.46f)
                }
                drawPath(arrow, tint, style = Stroke(sw, cap = StrokeCap.Round))
                drawLine(tint, Offset(w * 0.16f, h * 0.84f), Offset(w * 0.84f, h * 0.84f), sw, StrokeCap.Round)
            }
            TapeSource.YT_MUSIC -> {
                drawCircle(tint, w * 0.42f, Offset(w * 0.5f, h * 0.5f), style = Stroke(sw))
                val tri = Path().apply {
                    moveTo(w * 0.41f, h * 0.32f)
                    lineTo(w * 0.70f, h * 0.50f)
                    lineTo(w * 0.41f, h * 0.68f)
                    close()
                }
                drawPath(tri, tint)
            }
            TapeSource.SPOTIFY -> {
                drawCircle(tint, w * 0.43f, Offset(w * 0.5f, h * 0.5f), style = Stroke(sw))
                for (i in 0..2) {
                    val y = h * (0.37f + i * 0.14f)
                    val span = w * (0.28f - i * 0.04f)
                    val arc = Path().apply {
                        moveTo(w * 0.5f - span, y)
                        quadraticTo(w * 0.5f, y - h * 0.08f, w * 0.5f + span, y + h * 0.02f)
                    }
                    drawPath(arc, tint, style = Stroke(sw * 0.85f, cap = StrokeCap.Round))
                }
            }
            TapeSource.SOUNDCLOUD -> {
                val cloud = Path().apply {
                    moveTo(w * 0.24f, h * 0.74f)
                    lineTo(w * 0.78f, h * 0.74f)
                    cubicTo(w * 0.92f, h * 0.74f, w * 0.92f, h * 0.48f, w * 0.75f, h * 0.48f)
                    cubicTo(w * 0.72f, h * 0.26f, w * 0.42f, h * 0.24f, w * 0.36f, h * 0.44f)
                    cubicTo(w * 0.16f, h * 0.44f, w * 0.10f, h * 0.74f, w * 0.24f, h * 0.74f)
                    close()
                }
                drawPath(cloud, tint)
            }
            TapeSource.RADIO -> {
                drawLine(tint, Offset(w * 0.26f, h * 0.36f), Offset(w * 0.74f, h * 0.14f), sw, StrokeCap.Round)
                drawRoundRect(tint, Offset(w * 0.12f, h * 0.36f), Size(w * 0.76f, h * 0.48f), CornerRadius(w * 0.10f), style = Stroke(sw))
                drawCircle(tint, w * 0.11f, Offset(w * 0.33f, h * 0.60f))
                drawLine(tint, Offset(w * 0.54f, h * 0.54f), Offset(w * 0.76f, h * 0.54f), sw * 0.85f, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.54f, h * 0.68f), Offset(w * 0.76f, h * 0.68f), sw * 0.85f, StrokeCap.Round)
            }
        }
    }
}

@Composable
internal fun StatusLed(
    transport: TapeTransport,
    modifier: Modifier = Modifier,
    caption: String = "OPERATE",
    captionColor: Color = DeckColors.Engrave,
) {
    val blink = rememberInfiniteTransition(label = "led")
    val slow by blink.animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "slow")
    val on = when (transport) {
        TapeTransport.PLAYING -> 1f
        TapeTransport.PAUSED -> if (slow < 0.5f) 1f else 0.08f
        TapeTransport.REWINDING, TapeTransport.FAST_FORWARDING -> if ((slow * 6f).toInt() % 2 == 0) 1f else 0.25f
        TapeTransport.STOPPED -> 0f
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(14.dp)) {
            val r = size.minDimension / 2f
            if (on > 0.05f) drawCircle(Brush.radialGradient(listOf(DeckColors.Led.copy(alpha = 0.55f * on), Color.Transparent), center, r), r)
            drawCircle(Color(0xFF2A0D08), r * 0.5f)
            drawCircle(DeckColors.Led.copy(alpha = on), r * 0.42f)
            drawCircle(Color.White.copy(alpha = 0.25f + 0.5f * on), r * 0.14f, center - Offset(r * 0.14f, r * 0.14f))
        }
        BasicText(
            caption,
            style = EngravedCaps.copy(color = captionColor, fontSize = 5.5.sp, letterSpacing = 0.5.sp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Stable
private class Needles {
    var left by mutableFloatStateOf(0f)
    var right by mutableFloatStateOf(0f)
    var vl = 0f
    var vr = 0f
}

@Composable
internal fun VuMeter(transport: TapeTransport, modifier: Modifier = Modifier, channel: Int? = null) {
    val needles = remember { Needles() }
    val active by rememberUpdatedState(transport == TapeTransport.PLAYING)
    val measurer = rememberTextMeasurer()
    LaunchedEffect(needles) {
        var last = 0L
        var t = 0f
        val rnd = Random(11 + (channel ?: 0))
        var noiseL = 0f
        var noiseR = 0f
        while (true) {
            if (!active && needles.left < 0.002f && needles.right < 0.002f && abs(needles.vl) < 0.01f) {
                snapshotFlow { active }.first { it }
                last = 0L
            }
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                t += dt
                val (tl, tr) = if (!active) {
                    0f to 0f
                } else {
                    noiseL += (rnd.nextFloat() - 0.5f - noiseL) * 0.25f
                    noiseR += (rnd.nextFloat() - 0.5f - noiseR) * 0.25f
                    val beat = exp(-((t * 2.03f) % 1f) * 5f) * 0.20f
                    val base = 0.58f + 0.08f * sin(t * 0.9f) + 0.05f * sin(t * 2.7f + 1f)
                    (base + beat + noiseL * 0.36f) to (base + beat * 0.92f + noiseR * 0.36f + 0.03f * sin(t * 1.7f))
                }
                val k = 140f
                val c = 14f
                needles.vl += (k * (tl - needles.left) - c * needles.vl) * dt
                needles.vr += (k * (tr - needles.right) - c * needles.vr) * dt
                needles.left = (needles.left + needles.vl * dt).coerceIn(0f, 1.08f)
                needles.right = (needles.right + needles.vr * dt).coerceIn(0f, 1.08f)
            }
        }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val r = CornerRadius(5.dp.toPx())
        drawRoundRect(Color(0xFF0A0A0A), cornerRadius = r)
        val inset = 3.dp.toPx()
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFFFFF4D6), Color(0xFFF2E2B8), Color(0xFFE2CC97))),
            topLeft = Offset(inset, inset),
            size = Size((w - inset * 2).coerceAtLeast(1f), (h - inset * 2).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        if (transport.isMoving) {
            drawRoundRect(
                Brush.radialGradient(listOf(Color(0x40FFB040), Color.Transparent), Offset(w / 2, h), w * 0.7f),
                topLeft = Offset(inset, inset),
                size = Size((w - inset * 2).coerceAtLeast(1f), (h - inset * 2).coerceAtLeast(1f)),
            )
        }
        val radius = minOf(h * 0.74f, w * 0.37f).coerceAtLeast(8f)
        val pivot = Offset(w / 2f, h * 0.32f + radius)
        val start = -138f
        val sweep = 96f
        fun angleAt(d: Float) = (start + sweep * d) * (PI / 180.0).toFloat()
        fun point(d: Float, rr: Float) = Offset(pivot.x + rr * cos(angleAt(d)), pivot.y + rr * sin(angleAt(d)))
        val ink = Color(0xFF262019)
        val zero = deflection(dbToRms(0f))
        drawArc(
            ink,
            startAngle = start,
            sweepAngle = sweep * zero,
            useCenter = false,
            topLeft = pivot - Offset(radius, radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(1.2f),
        )
        drawArc(
            Color(0xFFC8261B),
            startAngle = start + sweep * zero,
            sweepAngle = sweep * (1f - zero),
            useCenter = false,
            topLeft = pivot - Offset(radius, radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(3.5f),
        )
        val labelStyle = TextStyle(fontSize = (radius * 0.12f).toSp(), color = ink, fontWeight = FontWeight.Bold)
        for (db in listOf(-20f, -10f, -7f, -5f, -3f, -1f, 0f, 1f, 2f, 3f)) {
            val d = deflection(dbToRms(db))
            val red = db >= 0f
            drawLine(if (red) Color(0xFFC8261B) else ink, point(d, radius), point(d, radius * (if (db % 5f == 0f || db == 3f) 1.11f else 1.067f)), 1.3f)
            if (db in listOf(-20f, -10f, -5f, 0f, 3f)) {
                val text = if (db > 0) "+${db.toInt()}" else db.toInt().toString()
                val layout = measurer.measure(text, labelStyle.copy(color = if (red) Color(0xFFC8261B) else ink))
                val p = point(d, radius * 1.24f)
                drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
            }
        }
        val vu = measurer.measure("VU", TextStyle(fontSize = (radius * 0.2f).toSp(), color = ink, fontWeight = FontWeight.Black, fontFamily = FontFamily.Serif))
        drawText(vu, topLeft = Offset(w / 2f - vu.size.width / 2f, pivot.y - radius * 0.55f))
        val lr = TextStyle(fontSize = (h * 0.09f).toSp(), color = ink.copy(alpha = 0.6f), fontWeight = FontWeight.Bold)
        if (channel != 1) drawText(measurer.measure("L", lr), topLeft = Offset(inset * 3, h * 0.72f))
        if (channel != 0) drawText(measurer.measure("R", lr.copy(color = Color(0xFFC8261B).copy(alpha = 0.7f))), topLeft = Offset((w - inset * 3 - h * 0.08f).coerceAtLeast(0f), h * 0.72f))
        clipRect(inset, inset, w - inset, h - inset) {
            val shown = when (channel) {
                0 -> listOf(needles.left to ink)
                1 -> listOf(needles.right to ink)
                else -> listOf(needles.left to ink, needles.right to Color(0xFFB0281E))
            }
            for ((value, color) in shown) {
                val tip = point(value, radius * 1.1f)
                drawLine(Color.Black.copy(alpha = 0.18f), pivot + Offset(2f, 2f), tip + Offset(2f, 2f), 1.6f, StrokeCap.Round)
                drawLine(color, pivot, tip, 1.6f, StrokeCap.Round)
            }
            drawCircle(Color(0xFF1A1A1A), radius * 0.15f, pivot)
        }
        drawRoundRect(
            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent, Color.Transparent), Offset.Zero, Offset(w * 0.6f, h)),
            topLeft = Offset(inset, inset),
            size = Size((w - inset * 2).coerceAtLeast(1f), (h - inset * 2).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
    }
}

private fun deflection(rms: Float): Float {
    if (rms <= 0.0005f) return 0f
    val vu = 20f * log10(rms * 3.2f)
    return ((vu + 20f) / 23f).coerceIn(0f, 1.08f)
}

private fun dbToRms(db: Float): Float = 10.0.pow((db / 20f).toDouble()).toFloat() / 3.2f

// ---------------------------------------------------------------------------
// Compact Cassette Window (100.4 × 63.8 mm Geometry Behind Smoked Glass)
// ---------------------------------------------------------------------------

private val HUB_L = Offset(28.75f, 32f)
private val HUB_R = Offset(71.25f, 32f)
private val WINDOW = Rect(15f, 21f, 85f, 43f)
private val CROP = Rect(8f, 12.5f, 92f, 48.5f)
internal const val TAPE_WINDOW_ASPECT = 84f / 36f

@Composable
internal fun TapeWindow(
    ui: CassetteReadout,
    anim: DeckAnimations,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val shell by animateColorAsState(ui.source.shellColor, tween(550), label = "shell")
    Canvas(
        modifier
            .quarterTurn(vertical)
            .aspectRatio(TAPE_WINDOW_ASPECT)
            .graphicsLayer(),
    ) {
        val u = size.width / CROP.width
        val r = CornerRadius(3.2f * u)
        val rim = 1.1f * u
        drawRoundRect(Color.Black.copy(alpha = 0.45f), topLeft = Offset(0f, rim * 0.6f), cornerRadius = r)
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFFF4F5F7), Color(0xFF8C9096), Color(0xFFDADCDF))),
            cornerRadius = r,
        )
        val inner = RoundRect(rim, rim, size.width - rim, size.height - rim, CornerRadius((r.x - rim).coerceAtLeast(1f)))
        val innerPath = Path().apply { addRoundRect(inner) }
        drawPath(innerPath, Color(0xFF0C0C0D))
        val slide = anim.insert.value
        val pop = anim.pop.value
        clipPath(innerPath) {
            val dx = if (vertical) slide * size.width * 1.1f + pop * u * 5f else 0f
            val dy = if (vertical) 0f else -slide * size.height * 1.3f - pop * u * 5f
            translate(dx, dy) {
                withTransform({
                    translate(-CROP.left * u, -CROP.top * u)
                    scale(u, u, Offset.Zero)
                }) {
                    drawCassette(ui, anim.reels, shell, measurer, u)
                }
            }
            drawRect(Color(0xFF26303C).copy(alpha = 0.22f))
            drawPath(
                Path().apply {
                    moveTo(size.width * 0.52f, 0f); lineTo(size.width * 0.70f, 0f)
                    lineTo(size.width * 0.46f, size.height); lineTo(size.width * 0.28f, size.height); close()
                },
                Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.04f), Color.Transparent),
                    size.width * 0.28f,
                    size.width * 0.70f,
                ),
            )
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.Transparent), 0f, size.height * 0.3f))
            drawPath(innerPath, Color.Black.copy(alpha = 0.6f), style = Stroke(rim * 1.4f))
        }
        drawPath(innerPath, Color.White.copy(alpha = 0.35f), style = Stroke(0.6f))
    }
}

private fun DrawScope.drawCassette(ui: CassetteReadout, reels: ReelMotion, shell: Color, measurer: TextMeasurer, u: Float) {
    val light = shell.luminance() > 0.5f
    val shellRR = RoundRect(0f, 0f, 100f, 64f, CornerRadius(3.4f))
    val shellPath = Path().apply { addRoundRect(shellRR) }

    translate(0.8f, 1.6f) { drawPath(shellPath, Color.Black.copy(alpha = 0.45f)) }
    drawPath(
        shellPath,
        Brush.verticalGradient(listOf(lerp(shell, Color.White, 0.18f), shell, lerp(shell, Color.Black, 0.22f)), 0f, 64f),
    )
    for (i in 0 until 7) {
        val y = 22f + i * 3f
        drawLine(lerp(shell, Color.Black, 0.25f), Offset(1.4f, y), Offset(3.2f, y), 0.5f)
        drawLine(lerp(shell, Color.Black, 0.25f), Offset(96.8f, y), Offset(98.6f, y), 0.5f)
    }

    val windowRR = RoundRect(WINDOW, CornerRadius(3.2f))
    val windowPath = Path().apply { addRoundRect(windowRR) }
    clipPath(windowPath) {
        drawRect(Color(0xFF1A1714), WINDOW.topLeft, WINDOW.size)
        drawPack(HUB_L, reels.leftRadius, reels.leftAngle)
        drawPack(HUB_R, reels.rightRadius, reels.rightAngle)
        drawLine(DeckColors.Tape, Offset(HUB_L.x - reels.leftRadius, HUB_L.y), Offset(HUB_L.x - reels.leftRadius - 1f, 64f), 0.6f)
        drawLine(DeckColors.Tape, Offset(HUB_R.x + reels.rightRadius, HUB_R.y), Offset(HUB_R.x + reels.rightRadius + 1f, 64f), 0.6f)
        drawRect(Color(0xFF6F7680).copy(alpha = 0.18f), WINDOW.topLeft, WINDOW.size)
    }
    drawHub(HUB_L, reels.leftAngle, reels.leftDelta)
    drawHub(HUB_R, reels.rightAngle, reels.rightDelta)
    clipPath(windowPath) {
        drawPath(
            Path().apply {
                moveTo(WINDOW.left + 18f, WINDOW.top); lineTo(WINDOW.left + 30f, WINDOW.top)
                lineTo(WINDOW.left + 20f, WINDOW.bottom); lineTo(WINDOW.left + 8f, WINDOW.bottom); close()
            },
            Color.White.copy(alpha = 0.07f),
        )
    }
    drawPath(windowPath, Color.Black.copy(alpha = 0.55f), style = Stroke(0.5f))

    drawLabel(ui, ui.label, measurer, windowRR, u)
    drawBottomBridge(shell, light)

    listOf(Offset(4.4f, 4.4f), Offset(95.6f, 4.4f), Offset(4.4f, 59.6f), Offset(95.6f, 59.6f), Offset(50f, 55.5f))
        .forEachIndexed { i, c -> drawScrew(c, 1.5f, 15f + i * 40f) }
    drawPath(shellPath, Color.Black.copy(alpha = 0.5f), style = Stroke(0.35f))
    drawPath(Path().apply { addRoundRect(RoundRect(0.4f, 0.4f, 99.6f, 63.6f, CornerRadius(3.1f))) }, Color.White.copy(alpha = 0.25f), style = Stroke(0.25f))
}

private fun DrawScope.drawPack(center: Offset, radius: Float, angle: Float) {
    drawCircle(
        Brush.radialGradient(
            0f to Color(0xFF241510),
            0.5f to DeckColors.Tape,
            0.9f to Color(0xFF5A3A26),
            1f to Color(0xFF2E1C12),
            center = center,
            radius = radius,
        ),
        radius,
        center,
    )
    var r = ReelMotion.R_EMPTY + 1f
    while (r < radius - 0.4f) {
        drawCircle(Color.Black.copy(alpha = 0.16f), r, center, style = Stroke(0.12f))
        r += 1.35f
    }
    rotate(angle, center) {
        for (k in 0 until 3) {
            drawArc(
                Color(0xFFB08360).copy(alpha = 0.10f + 0.05f * k),
                startAngle = k * 120f,
                sweepAngle = 26f,
                useCenter = true,
                topLeft = center - Offset(radius, radius),
                size = Size(radius * 2, radius * 2),
            )
        }
    }
    drawCircle(Color.Black.copy(alpha = 0.5f), radius, center, style = Stroke(0.25f))
}

private fun DrawScope.drawHub(center: Offset, angle: Float, delta: Float) {
    drawCircle(Color.Black.copy(alpha = 0.35f), 6.6f, center + Offset(0.2f, 0.4f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFAFAF8), Color(0xFFD9D8D3)), center, 6.4f), 6.3f, center)
    drawCircle(Color(0xFF151515), 4.5f, center)
    val sweep = abs(delta)
    val copies = if (sweep > 5f) min(7, (sweep / 3.5f).roundToInt() + 1) else 1
    val alpha = if (copies == 1) 1f else (1.7f / copies).coerceAtMost(1f)
    for (i in 0 until copies) {
        val a = angle - delta * i / copies
        rotate(a, center) {
            for (t in 0 until 6) {
                rotate(t * 60f, center) {
                    drawRect(Color(0xFFEDECE8).copy(alpha = alpha), Offset(center.x - 0.55f, center.y - 4.6f), Size(1.1f, 1.4f))
                }
            }
            for (t in 0 until 3) {
                rotate(t * 120f + 30f, center) {
                    drawRect(Color(0xFF8C8F94).copy(alpha = alpha), Offset(center.x - 0.5f, center.y - 3.3f), Size(1f, 3.3f))
                }
            }
        }
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFCDD0D4), Color(0xFF6D7075)), center - Offset(0.5f, 0.5f), 2.6f), 2.1f, center)
    drawCircle(Color(0xFF2B2C2F), 0.5f, center)
}

private fun DrawScope.drawLabel(ui: CassetteReadout, palette: LabelPalette, measurer: TextMeasurer, window: RoundRect, u: Float) {
    val labelRect = RoundRect(5.5f, 4f, 94.5f, 48.5f, CornerRadius(2f))
    val labelPath = Path().apply {
        fillType = PathFillType.EvenOdd
        addRoundRect(labelRect)
        addRoundRect(RoundRect(window.left - 1f, window.top - 1f, window.right + 1f, window.bottom + 1f, CornerRadius(4f)))
    }
    val art = ui.artwork
    clipPath(labelPath) {
        if (art != null) {
            drawCroppedImage(art, Rect(labelRect.left, labelRect.top, labelRect.right, labelRect.bottom))
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Transparent, Color.Black.copy(alpha = 0.3f)), 4f, 48.5f), Offset(5.5f, 4f), Size(89f, 44.5f))
        } else {
            drawRect(palette.paper, Offset(5.5f, 4f), Size(89f, 44.5f))
            drawRect(palette.stripe, Offset(5.5f, 27f), Size(89f, 3.6f))
            drawRect(palette.stripe2, Offset(5.5f, 31.4f), Size(89f, 2.2f))
            drawRect(palette.stripe.copy(alpha = 0.55f), Offset(5.5f, 34.4f), Size(89f, 1.0f))
        }
    }
    drawPath(labelPath, Color.Black.copy(alpha = 0.18f), style = Stroke(0.2f))

    val strip = RoundRect(10f, 13.4f, 90f, 19.4f, CornerRadius(0.9f))
    drawPath(Path().apply { addRoundRect(strip) }, palette.paper.copy(alpha = if (art != null) 0.94f else 1f))
    drawLine(DeckColors.PaperLine.copy(alpha = 0.7f), Offset(17.5f, 18.4f), Offset(89f, 18.4f), 0.12f)
    drawCircle(palette.ink, 2.4f, Offset(13.6f, 16.4f), style = Stroke(0.3f))
    val ink = palette.ink
    fun text(s: String, x: Float, y: Float, sizeMm: Float, maxWidthMm: Float, style: TextStyle) {
        if (s.isBlank()) return
        val layout = measurer.measure(
            s,
            style.copy(fontSize = (sizeMm * u).toSp()),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = (maxWidthMm * u).toInt().coerceAtLeast(1)),
        )
        withTransform({ translate(x, y); scale(1f / u, 1f / u, Offset.Zero) }) { drawText(layout) }
    }
    val hand = TextStyle(fontFamily = FontFamily.Cursive, color = ink, fontWeight = FontWeight.Bold)
    val print = TextStyle(fontFamily = FontFamily.SansSerif, color = ink, fontWeight = FontWeight.Bold, letterSpacing = (0.3f * u).toSp())
    text("A", 12.75f, 14.4f, 3.6f, 5f, print)
    val title = ui.title.ifBlank { ui.source.label }
    val line = listOf(title, ui.artist).filter { it.isNotBlank() }.joinToString("  —  ")
    text(line, 17.5f, 14.3f, 3.1f, 71f, hand)

    val tag = TextStyle(fontFamily = FontFamily.SansSerif, color = if (art != null) Color.White else ink, fontWeight = FontWeight.Black)
    text(ui.source.badge, 77f, 44.2f, 2.5f, 16f, tag)
    text(ui.source.formulation, 12f, 44.6f, 2.1f, 36f, tag.copy(fontWeight = FontWeight.Bold))
}

private fun DrawScope.drawCroppedImage(image: ImageBitmap, dst: Rect) {
    val dstRatio = dst.width / dst.height
    val srcRatio = image.width.toFloat() / image.height.coerceAtLeast(1)
    val (sw, sh) = if (srcRatio > dstRatio) (image.height * dstRatio) to image.height.toFloat() else image.width.toFloat() to (image.width / dstRatio)
    val sx = ((image.width - sw) / 2f).roundToInt().coerceAtLeast(0)
    val sy = ((image.height - sh) * 0.4f).roundToInt().coerceAtLeast(0)
    drawImage(
        image,
        srcOffset = IntOffset(sx, sy),
        srcSize = IntSize(sw.roundToInt().coerceAtLeast(1), sh.roundToInt().coerceAtLeast(1)),
        dstOffset = IntOffset(dst.left.roundToInt(), dst.top.roundToInt()),
        dstSize = IntSize(dst.width.roundToInt().coerceAtLeast(1), dst.height.roundToInt().coerceAtLeast(1)),
    )
}

private fun DrawScope.drawBottomBridge(shell: Color, light: Boolean) {
    val bridge = Path().apply {
        moveTo(16.5f, 64f); lineTo(21f, 50.5f); lineTo(79f, 50.5f); lineTo(83.5f, 64f); close()
    }
    drawPath(bridge, lerp(shell, if (light) Color.Black else Color.White, 0.08f))
    drawPath(bridge, Color.Black.copy(alpha = 0.35f), style = Stroke(0.3f))
    listOf(31.5f, 68.5f).forEach { x ->
        drawCircle(Color(0xFF0E0E0F), 1.9f, Offset(x, 58.5f))
        drawCircle(Color.White.copy(alpha = 0.2f), 1.9f, Offset(x, 58.5f), style = Stroke(0.2f))
    }
    listOf(24.5f, 45.5f, 72f).forEachIndexed { i, x ->
        val w = if (i == 1) 9f else 3.5f
        drawRect(Color(0xFF0E0E0F), Offset(x, 61.2f), Size(w, 2.8f))
    }
    drawRect(DeckColors.Tape, Offset(18f, 62.6f), Size(64f, 0.9f))
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
