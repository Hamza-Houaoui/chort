package app.podium.winphone

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podium.core.designsystem.artwork.ArtworkImage
import app.podium.core.model.Track
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin

private enum class TileSize { SMALL, MEDIUM, WIDE }

private sealed interface TileRowSpec {
    data class WideRow(val index: Int) : TileRowSpec
    data class TwoMediumRow(val leftIdx: Int, val rightIdx: Int?) : TileRowSpec
    data class MediumAndFourSmallRow(val mediumIdx: Int, val smalls: List<Int>, val mediumOnLeft: Boolean) : TileRowSpec
}

private fun buildTileRows(count: Int): List<TileRowSpec> {
    val rows = ArrayList<TileRowSpec>()
    var i = 0
    var pattern = 0
    while (i < count) {
        when (pattern % 4) {
            0 -> {
                rows += TileRowSpec.WideRow(i)
                i += 1
            }
            1 -> {
                val rem = count - i
                if (rem >= 5) {
                    rows += TileRowSpec.MediumAndFourSmallRow(i, listOf(i + 1, i + 2, i + 3, i + 4), mediumOnLeft = true)
                    i += 5
                } else {
                    rows += TileRowSpec.TwoMediumRow(i, if (i + 1 < count) i + 1 else null)
                    i += 2
                }
            }
            2 -> {
                rows += TileRowSpec.TwoMediumRow(i, if (i + 1 < count) i + 1 else null)
                i += 2
            }
            else -> {
                val rem = count - i
                if (rem >= 5) {
                    rows += TileRowSpec.MediumAndFourSmallRow(i + 4, listOf(i, i + 1, i + 2, i + 3), mediumOnLeft = false)
                    i += 5
                } else {
                    rows += TileRowSpec.WideRow(i)
                    i += 1
                }
            }
        }
        pattern++
    }
    return rows
}

internal data class WpArtistResult(
    val name: String,
    val sourceId: String,
    val artworkUri: String?,
    val tracks: List<Track>,
)

@Composable
internal fun WinPhoneArtistTilesView(
    artists: List<WpArtistResult>,
    fg: Color,
    dim: Color,
    accent: Color,
    baseStyle: TextStyle,
    onSelectArtist: (WpArtistResult) -> Unit,
) {
    val rows = remember(artists.size) { buildTileRows(artists.size) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        val gap = 7.dp
        val unit = (maxWidth - gap * 3) / 4f
        val medSize = unit * 2 + gap

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            itemsIndexed(rows) { _, spec ->
                when (spec) {
                    is TileRowSpec.WideRow -> {
                        ArtistTile(artists[spec.index], TileSize.WIDE, maxWidth, medSize, accent, baseStyle) {
                            onSelectArtist(artists[spec.index])
                        }
                    }
                    is TileRowSpec.TwoMediumRow -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            ArtistTile(artists[spec.leftIdx], TileSize.MEDIUM, medSize, medSize, accent, baseStyle) {
                                onSelectArtist(artists[spec.leftIdx])
                            }
                            spec.rightIdx?.let { rIdx ->
                                ArtistTile(artists[rIdx], TileSize.MEDIUM, medSize, medSize, accent, baseStyle) {
                                    onSelectArtist(artists[rIdx])
                                }
                            }
                        }
                    }
                    is TileRowSpec.MediumAndFourSmallRow -> {
                        @Composable
                        fun med() {
                            ArtistTile(artists[spec.mediumIdx], TileSize.MEDIUM, medSize, medSize, accent, baseStyle) {
                                onSelectArtist(artists[spec.mediumIdx])
                            }
                        }

                        @Composable
                        fun smalls() {
                            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    for (sIdx in spec.smalls.take(2)) {
                                        ArtistTile(artists[sIdx], TileSize.SMALL, unit, unit, accent, baseStyle) {
                                            onSelectArtist(artists[sIdx])
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    for (sIdx in spec.smalls.drop(2)) {
                                        ArtistTile(artists[sIdx], TileSize.SMALL, unit, unit, accent, baseStyle) {
                                            onSelectArtist(artists[sIdx])
                                        }
                                    }
                                }
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            if (spec.mediumOnLeft) {
                                med(); smalls()
                            } else {
                                smalls(); med()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistTile(
    artist: WpArtistResult,
    tileSize: TileSize,
    width: Dp,
    height: Dp,
    accent: Color,
    baseStyle: TextStyle,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .background(Color(0xFF1A1E26))
            .clickable(onClick = onClick),
    ) {
        if (!artist.artworkUri.isNullOrBlank()) {
            ArtworkImage(
                uri = artist.artworkUri,
                size = if (tileSize == TileSize.SMALL) 120.dp else 260.dp,
                fallbackText = artist.name,
                modifier = Modifier.fillMaxSize(),
                corner = 0.dp,
            )
        } else {
            BasicText(
                text = artist.name.take(2).uppercase(),
                style = baseStyle.copy(fontSize = if (tileSize == TileSize.SMALL) 20.sp else 36.sp, color = accent),
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (tileSize == TileSize.SMALL) 32.dp else 56.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f)))),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(if (tileSize == TileSize.SMALL) 5.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WpSourceMonoIcon(
                sourceId = artist.sourceId,
                color = Color.White,
                modifier = Modifier.size(if (tileSize == TileSize.SMALL) 12.dp else 15.dp),
            )
            BasicText(
                text = artist.name,
                style = baseStyle.copy(
                    fontSize = when (tileSize) {
                        TileSize.SMALL -> 10.sp
                        TileSize.MEDIUM -> 14.sp
                        TileSize.WIDE -> 17.sp
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun WinPhoneMyMixTilesView(
    tracks: List<Track>,
    activeTrackId: String?,
    isPlaying: Boolean,
    loadingMore: Boolean,
    fg: Color,
    dim: Color,
    accent: Color,
    tileColors: List<Color>,
    baseStyle: TextStyle,
    onPlayTrack: (Int) -> Unit,
    onLoadMore: () -> Unit,
) {
    val listState = rememberLazyListState()
    val rows = remember(tracks.size) { buildTileRows(tracks.size) }

    // Staggered live-tile flip clock: flips a few tiles at a time every ~1.2s
    var flipTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1250L)
            flipTick++
        }
    }

    var eqTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(isPlaying, activeTrackId) {
        while (isPlaying && activeTrackId != null) {
            eqTick = (eqTick + 1) % 30
            delay(140L)
        }
    }

    // Infinite scroll trigger when approaching the end of the tile list
    LaunchedEffect(listState.firstVisibleItemIndex, rows.size) {
        val visible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (rows.isNotEmpty() && visible >= rows.lastIndex - 2) {
            onLoadMore()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        val gap = 7.dp
        val unit = (maxWidth - gap * 3) / 4f
        val medSize = unit * 2 + gap

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            itemsIndexed(rows) { _, spec ->
                when (spec) {
                    is TileRowSpec.WideRow -> {
                        val t = tracks[spec.index]
                        LiveMixTile(
                            track = t,
                            tileIndex = spec.index,
                            tileSize = TileSize.WIDE,
                            width = maxWidth,
                            height = medSize,
                            flipTick = flipTick,
                            isActive = t.id.value == activeTrackId,
                            isPlaying = isPlaying,
                            eqTick = eqTick,
                            accent = if (tileColors.isNotEmpty()) tileColors[spec.index % tileColors.size] else accent,
                            baseStyle = baseStyle,
                            onClick = { onPlayTrack(spec.index) },
                        )
                    }
                    is TileRowSpec.TwoMediumRow -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            val left = tracks[spec.leftIdx]
                            LiveMixTile(
                                track = left,
                                tileIndex = spec.leftIdx,
                                tileSize = TileSize.MEDIUM,
                                width = medSize,
                                height = medSize,
                                flipTick = flipTick,
                                isActive = left.id.value == activeTrackId,
                                isPlaying = isPlaying,
                                eqTick = eqTick,
                                accent = if (tileColors.isNotEmpty()) tileColors[spec.leftIdx % tileColors.size] else accent,
                                baseStyle = baseStyle,
                                onClick = { onPlayTrack(spec.leftIdx) },
                            )
                            val rIdx = spec.rightIdx
                            if (rIdx != null) {
                                val right = tracks[rIdx]
                                LiveMixTile(
                                    track = right,
                                    tileIndex = rIdx,
                                    tileSize = TileSize.MEDIUM,
                                    width = medSize,
                                    height = medSize,
                                    flipTick = flipTick,
                                    isActive = right.id.value == activeTrackId,
                                    isPlaying = isPlaying,
                                    eqTick = eqTick,
                                    accent = if (tileColors.isNotEmpty()) tileColors[rIdx % tileColors.size] else accent,
                                    baseStyle = baseStyle,
                                    onClick = { onPlayTrack(rIdx) },
                                )
                            }
                        }
                    }
                    is TileRowSpec.MediumAndFourSmallRow -> {
                        @Composable
                        fun mediumTile() {
                            val mTrack = tracks[spec.mediumIdx]
                            LiveMixTile(
                                track = mTrack,
                                tileIndex = spec.mediumIdx,
                                tileSize = TileSize.MEDIUM,
                                width = medSize,
                                height = medSize,
                                flipTick = flipTick,
                                isActive = mTrack.id.value == activeTrackId,
                                isPlaying = isPlaying,
                                eqTick = eqTick,
                                accent = if (tileColors.isNotEmpty()) tileColors[spec.mediumIdx % tileColors.size] else accent,
                                baseStyle = baseStyle,
                                onClick = { onPlayTrack(spec.mediumIdx) },
                            )
                        }

                        @Composable
                        fun smallGrid() {
                            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    for (sIdx in spec.smalls.take(2)) {
                                        val st = tracks[sIdx]
                                        LiveMixTile(
                                            track = st,
                                            tileIndex = sIdx,
                                            tileSize = TileSize.SMALL,
                                            width = unit,
                                            height = unit,
                                            flipTick = flipTick,
                                            isActive = st.id.value == activeTrackId,
                                            isPlaying = isPlaying,
                                            eqTick = eqTick,
                                            accent = if (tileColors.isNotEmpty()) tileColors[sIdx % tileColors.size] else accent,
                                            baseStyle = baseStyle,
                                            onClick = { onPlayTrack(sIdx) },
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                    for (sIdx in spec.smalls.drop(2)) {
                                        val st = tracks[sIdx]
                                        LiveMixTile(
                                            track = st,
                                            tileIndex = sIdx,
                                            tileSize = TileSize.SMALL,
                                            width = unit,
                                            height = unit,
                                            flipTick = flipTick,
                                            isActive = st.id.value == activeTrackId,
                                            isPlaying = isPlaying,
                                            eqTick = eqTick,
                                            accent = if (tileColors.isNotEmpty()) tileColors[sIdx % tileColors.size] else accent,
                                            baseStyle = baseStyle,
                                            onClick = { onPlayTrack(sIdx) },
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            if (spec.mediumOnLeft) {
                                mediumTile()
                                smallGrid()
                            } else {
                                smallGrid()
                                mediumTile()
                            }
                        }
                    }
                }
            }

            if (loadingMore) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText("loading more...", style = baseStyle.copy(fontSize = 13.sp, color = dim))
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMixTile(
    track: Track,
    tileIndex: Int,
    tileSize: TileSize,
    width: Dp,
    height: Dp,
    flipTick: Int,
    isActive: Boolean,
    isPlaying: Boolean,
    eqTick: Int,
    accent: Color,
    baseStyle: TextStyle,
    onClick: () -> Unit,
) {
    // Staggered flip: each tile flips on its own cadence every ~4-6s
    var flipped by remember(track.id.value) { mutableStateOf(false) }
    LaunchedEffect(flipTick) {
        if (flipTick > 0 && (flipTick + tileIndex * 3) % 7 == 0) {
            flipped = !flipped
        }
    }

    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(durationMillis = 640, easing = FastOutSlowInEasing),
        label = "tileFlip",
    )
    val density = LocalDensity.current.density
    val showBack = rotation > 90f

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .graphicsLayer {
                rotationX = rotation
                cameraDistance = 12f * density
            }
            .then(
                if (isActive) Modifier.border(2.5.dp, if (showBack) Color.White else accent)
                else Modifier,
            )
            .clickable(onClick = onClick),
    ) {
        if (!showBack) {
            // FRONT FACE: Album artwork + monochrome source icon at bottom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF1A1E26)),
                contentAlignment = Alignment.Center,
            ) {
                val artUri = track.artwork?.uri
                if (!artUri.isNullOrBlank()) {
                    ArtworkImage(
                        uri = artUri,
                        size = if (tileSize == TileSize.SMALL) 120.dp else 260.dp,
                        fallbackText = track.title,
                        modifier = Modifier.fillMaxSize(),
                        corner = 0.dp,
                    )
                } else {
                    BasicText("♫", style = baseStyle.copy(fontSize = if (tileSize == TileSize.SMALL) 22.sp else 40.sp, color = accent))
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(if (tileSize == TileSize.SMALL) 26.dp else 44.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)),
                            ),
                        ),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(if (tileSize == TileSize.SMALL) 5.dp else 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WpSourceMonoIcon(
                        sourceId = track.id.sourceId.value,
                        color = Color.White,
                        modifier = Modifier.size(if (tileSize == TileSize.SMALL) 13.dp else 16.dp),
                    )
                }
                if (isActive) {
                    ActiveEqBars(
                        isPlaying = isPlaying,
                        eqTick = eqTick,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(if (tileSize == TileSize.SMALL) 5.dp else 8.dp),
                    )
                }
            }
        } else {
            // BACK FACE: Accent tile with song title + artist + monochrome source icon at bottom
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationX = 180f }
                    .background(accent)
                    .padding(if (tileSize == TileSize.SMALL) 6.dp else 12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    BasicText(
                        text = track.title,
                        style = baseStyle.copy(
                            fontSize = when (tileSize) {
                                TileSize.SMALL -> 11.sp
                                TileSize.MEDIUM -> 16.sp
                                TileSize.WIDE -> 20.sp
                            },
                            lineHeight = when (tileSize) {
                                TileSize.SMALL -> 12.sp
                                TileSize.MEDIUM -> 18.sp
                                TileSize.WIDE -> 22.sp
                            },
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        ),
                        maxLines = if (tileSize == TileSize.SMALL) 2 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (tileSize != TileSize.SMALL) {
                        BasicText(
                            text = track.artistDisplay,
                            style = baseStyle.copy(
                                fontSize = if (tileSize == TileSize.WIDE) 14.sp else 12.sp,
                                fontWeight = FontWeight.Light,
                                color = Color.White.copy(alpha = 0.88f),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                WpSourceMonoIcon(
                    sourceId = track.id.sourceId.value,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(if (tileSize == TileSize.SMALL) 13.dp else 16.dp),
                )
                if (isActive) {
                    ActiveEqBars(
                        isPlaying = isPlaying,
                        eqTick = eqTick,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveEqBars(
    isPlaying: Boolean,
    eqTick: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.height(12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val heights = if (isPlaying) {
            listOf(
                0.35f + 0.65f * abs(sin(eqTick * 0.5f)),
                0.35f + 0.65f * abs(sin(eqTick * 0.5f + 1.4f)),
                0.35f + 0.65f * abs(sin(eqTick * 0.5f + 2.7f)),
            )
        } else listOf(0.3f, 0.3f, 0.3f)
        heights.forEach { hf ->
            Box(Modifier.width(2.5.dp).height((12f * hf).dp).background(color))
        }
    }
}

@Composable
internal fun WpSourceMonoIcon(
    sourceId: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        when (sourceId) {
            "ytmusic" -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.06f, h * 0.18f),
                    size = Size(w * 0.88f, h * 0.64f),
                    cornerRadius = CornerRadius(w * 0.16f, h * 0.16f),
                    style = Stroke(width = 1.6.dp.toPx()),
                )
                val p = Path().apply {
                    moveTo(w * 0.40f, h * 0.34f)
                    lineTo(w * 0.68f, h * 0.50f)
                    lineTo(w * 0.40f, h * 0.66f)
                    close()
                }
                drawPath(p, color)
            }
            "spotify" -> {
                drawCircle(color, radius = w * 0.45f, style = Stroke(width = 1.5.dp.toPx()))
                for ((yFrac, xPad) in listOf(0.38f to 0.25f, 0.52f to 0.29f, 0.66f to 0.34f)) {
                    drawLine(
                        color = color,
                        start = Offset(w * xPad, h * yFrac),
                        end = Offset(w * (1f - xPad), h * (yFrac + 0.03f)),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            "soundcloud" -> {
                // Monochrome bars + cloud wave
                val bars = listOf(0.36f, 0.56f, 0.72f, 0.62f, 0.44f)
                bars.forEachIndexed { idx, frac ->
                    val x = w * (0.14f + idx * 0.17f)
                    drawLine(
                        color = color,
                        start = Offset(x, h * 0.76f),
                        end = Offset(x, h * (0.76f - frac * 0.52f)),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            "radio" -> {
                // Monochrome FM broadcast tower + waves
                drawCircle(color, radius = w * 0.12f, center = Offset(w * 0.50f, h * 0.44f))
                drawLine(color, Offset(w * 0.50f, h * 0.54f), Offset(w * 0.50f, h * 0.86f), strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
                drawArc(color, -45f, 90f, false, topLeft = Offset(w * 0.24f, h * 0.20f), size = Size(w * 0.52f, h * 0.48f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
                drawArc(color, 135f, 90f, false, topLeft = Offset(w * 0.24f, h * 0.20f), size = Size(w * 0.52f, h * 0.48f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
            }
            else -> {
                // Local music note
                drawCircle(color, radius = w * 0.15f, center = Offset(w * 0.35f, h * 0.72f))
                drawLine(color, Offset(w * 0.48f, h * 0.72f), Offset(w * 0.48f, h * 0.22f), strokeWidth = 1.7.dp.toPx())
                drawLine(color, Offset(w * 0.48f, h * 0.22f), Offset(w * 0.74f, h * 0.30f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}
