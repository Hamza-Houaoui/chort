package app.podium.winphone

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podium.core.lyrics.Lyrics
import app.podium.core.lyrics.WordTiming
import java.util.Locale
import kotlin.math.abs

private val STOP_WORDS = setOf(
    "the", "a", "an", "and", "or", "but", "in", "on", "at", "to", "for", "of", "with",
    "is", "are", "was", "were", "be", "been", "am", "it", "its", "this", "that",
    "i", "me", "my", "you", "your", "we", "our", "he", "she", "they", "them",
    "so", "if", "as", "by", "from", "up", "out", "no", "not", "all", "just",
    "de", "la", "le", "les", "et", "en", "du", "un", "une", "je", "tu", "il", "elle",
    "ve", "bir", "bu", "da", "de", "ne", "mi", "o", "sen", "ben",
)

private data class CloudWord(
    val text: String,
    val startMs: Long?,
    val lineIndex: Int,
    val sizeSp: Float,
    val weight: FontWeight,
    val shadeSlot: Int,
)

private sealed interface CloudRowItem {
    val lineRange: IntRange

    /** Full-width horizontal packed row of mixed big, medium, and small words. */
    data class Flow(val words: List<CloudWord>, override val lineRange: IntRange) : CloudRowItem

    /** One giant hero word beside a tight vertical stack of 2-3 smaller words (word-cloud mosaic). */
    data class HeroBesideStack(
        val hero: CloudWord,
        val stack: List<CloudWord>,
        val heroOnLeft: Boolean,
        override val lineRange: IntRange,
    ) : CloudRowItem
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WinPhoneCloudLyricsView(
    lyrics: Lyrics,
    positionMs: Long,
    fg: Color,
    dim: Color,
    accent: Color,
    baseStyle: TextStyle,
    onSeek: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    val rows = remember(lyrics) { buildCloudRows(lyrics) }
    val activeLineIdx = when (lyrics) {
        is Lyrics.Synced -> lyrics.lines.indexOfLast { it.startMs <= positionMs }
        else -> -1
    }
    val activeRowIdx = remember(rows, activeLineIdx) {
        if (activeLineIdx < 0) -1 else rows.indexOfFirst { activeLineIdx in it.lineRange }
    }

    LaunchedEffect(activeRowIdx) {
        if (activeRowIdx >= 0) {
            runCatching { listState.animateScrollToItem((activeRowIdx - 1).coerceAtLeast(0)) }
        }
    }

    // Remove extra Android font padding so words stack tightly like a real typographic poster
    val tightStyle = remember(baseStyle) {
        baseStyle.copy(
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both,
            ),
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(rows) { _, row ->
            when (row) {
                is CloudRowItem.Flow -> {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
                    ) {
                        row.words.forEachIndexed { idx, cw ->
                            val nextStart = row.words.getOrNull(idx + 1)?.startMs
                            CloudWordText(
                                cw = cw,
                                nextWordStartMs = nextStart,
                                activeLineIdx = activeLineIdx,
                                positionMs = positionMs,
                                fg = fg,
                                dim = dim,
                                accent = accent,
                                tightStyle = tightStyle,
                                onSeek = onSeek,
                            )
                        }
                    }
                }
                is CloudRowItem.HeroBesideStack -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 1.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        @Composable
                        fun heroBlock() {
                            CloudWordText(
                                cw = row.hero,
                                nextWordStartMs = row.stack.firstOrNull()?.startMs,
                                activeLineIdx = activeLineIdx,
                                positionMs = positionMs,
                                fg = fg,
                                dim = dim,
                                accent = accent,
                                tightStyle = tightStyle,
                                onSeek = onSeek,
                            )
                        }

                        @Composable
                        fun stackBlock() {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(0.dp),
                                horizontalAlignment = if (row.heroOnLeft) Alignment.Start else Alignment.End,
                            ) {
                                row.stack.forEachIndexed { i, sw ->
                                    CloudWordText(
                                        cw = sw,
                                        nextWordStartMs = row.stack.getOrNull(i + 1)?.startMs,
                                        activeLineIdx = activeLineIdx,
                                        positionMs = positionMs,
                                        fg = fg,
                                        dim = dim,
                                        accent = accent,
                                        tightStyle = tightStyle,
                                        onSeek = onSeek,
                                    )
                                }
                            }
                        }

                        if (row.heroOnLeft) {
                            heroBlock()
                            stackBlock()
                        } else {
                            stackBlock()
                            heroBlock()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudWordText(
    cw: CloudWord,
    nextWordStartMs: Long?,
    activeLineIdx: Int,
    positionMs: Long,
    fg: Color,
    dim: Color,
    accent: Color,
    tightStyle: TextStyle,
    onSeek: (Long) -> Unit,
) {
    val isCurrentLine = activeLineIdx >= 0 && cw.lineIndex == activeLineIdx
    val isCurrentWord = isCurrentLine && cw.startMs != null &&
        cw.startMs <= positionMs &&
        (nextWordStartMs == null || positionMs < nextWordStartMs)
    val isPast = activeLineIdx >= 0 && cw.lineIndex < activeLineIdx

    val baseTone = when (cw.shadeSlot) {
        0 -> fg
        1 -> accent
        2 -> lerpColor(fg, accent, 0.55f)
        else -> dim
    }
    val color = when {
        activeLineIdx < 0 -> baseTone // Plain (unsynced) lyrics: full typographic cloud palette
        isCurrentWord -> accent
        isCurrentLine -> fg
        isPast -> baseTone.copy(alpha = 0.62f)
        else -> baseTone.copy(alpha = 0.36f)
    }

    val sp = cw.sizeSp
    val isArabic = remember(cw.text) { containsArabic(cw.text) }
    BasicText(
        text = cw.text,
        style = tightStyle.copy(
            fontSize = sp.sp,
            lineHeight = (sp * if (isArabic) 1.32f else 0.96f).sp,
            fontWeight = if (isCurrentWord) FontWeight.SemiBold else cw.weight,
            color = color,
            letterSpacing = if (isArabic) 0.sp else if (sp >= 28f) (-1.1).sp else (-0.3).sp,
            platformStyle = if (isArabic) PlatformTextStyle(includeFontPadding = true) else tightStyle.platformStyle,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (cw.startMs != null) {
            Modifier.clickable { onSeek(cw.startMs) }
        } else {
            Modifier
        },
    )
}

private fun buildCloudRows(lyrics: Lyrics): List<CloudRowItem> {
    val rawWords = mutableListOf<Triple<String, Long?, Int>>()
    when (lyrics) {
        Lyrics.Instrumental -> return emptyList()
        is Lyrics.Plain -> {
            lyrics.lines.forEachIndexed { lineIdx, line ->
                line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.forEach { w ->
                    rawWords += Triple(w, null, lineIdx)
                }
            }
        }
        is Lyrics.Synced -> {
            lyrics.lines.forEachIndexed { lineIdx, line ->
                val lineWords = WordTiming.words(line)
                if (lineWords.isEmpty()) return@forEachIndexed
                val nextStart = lyrics.lines.drop(lineIdx + 1).firstOrNull { it.startMs > line.startMs }?.startMs
                val starts = WordTiming.starts(line, nextStart)
                lineWords.forEachIndexed { wi, w ->
                    rawWords += Triple(w, starts.getOrElse(wi) { line.startMs }, lineIdx)
                }
            }
        }
    }
    if (rawWords.isEmpty()) return emptyList()

    // Word frequency boosts recurring chorus keywords into big hero typography
    val freq = HashMap<String, Int>()
    for ((w, _, _) in rawWords) {
        val norm = w.lowercase(Locale.ROOT).trim { !it.isLetterOrDigit() }
        if (norm.isNotEmpty()) freq[norm] = (freq[norm] ?: 0) + 1
    }

    val styled = rawWords.mapIndexed { idx, (raw, startMs, lineIdx) ->
        val norm = raw.lowercase(Locale.ROOT).trim { !it.isLetterOrDigit() }
        val f = freq[norm] ?: 1
        val isStop = norm in STOP_WORDS || norm.length <= 2
        val score = when {
            isStop -> 0.5f + ((idx % 3) * 0.15f)
            else -> norm.length * 0.85f + minOf(f, 5) * 1.3f + ((abs(norm.hashCode()) + idx) % 4) * 0.6f
        }
        val (sizeSp, weight) = when {
            score >= 9.0f && raw.length <= 13 -> 38f to FontWeight.SemiBold
            score >= 6.8f && raw.length <= 15 -> 27f to FontWeight.SemiBold
            score >= 4.8f -> 20f to FontWeight.Normal
            score >= 2.8f -> 15f to FontWeight.Normal
            else -> 11.5f to FontWeight.Light
        }
        val shadeSlot = abs(norm.hashCode() + idx) % 4
        CloudWord(
            text = raw,
            startMs = startMs,
            lineIndex = lineIdx,
            sizeSp = sizeSp,
            weight = weight,
            shadeSlot = shadeSlot,
        )
    }

    // Pack into alternating Flow rows and Hero+Stack mosaic rows (just like the word cloud poster)
    val rows = ArrayList<CloudRowItem>()
    var i = 0
    var blockIndex = 0
    while (i < styled.size) {
        val heroIdx = (i until minOf(i + 4, styled.size)).firstOrNull { styled[it].sizeSp >= 27f && styled[it].text.length <= 11 }
        val takeEnd = minOf(i + 4, styled.size)
        val candidateStack = if (heroIdx != null) (i until takeEnd).filter { it != heroIdx }.map { styled[it] } else emptyList()
        val maxStackLen = candidateStack.maxOfOrNull { it.text.length } ?: 0
        if (heroIdx != null && takeEnd - i >= 3 && blockIndex % 2 == 1 && styled[heroIdx].text.length + maxStackLen <= 19) {
            val hero = styled[heroIdx].let {
                if (it.sizeSp < 32f && it.text.length <= 9) it.copy(sizeSp = 36f, weight = FontWeight.SemiBold) else it
            }
            val stack = candidateStack.map { w ->
                if (w.sizeSp > 17f) w.copy(sizeSp = 15f, weight = FontWeight.Normal) else w
            }
            val minLine = (i until takeEnd).minOf { styled[it].lineIndex }
            val maxLine = (i until takeEnd).maxOf { styled[it].lineIndex }
            rows += CloudRowItem.HeroBesideStack(
                hero = hero,
                stack = stack,
                heroOnLeft = (blockIndex % 4 == 1),
                lineRange = minLine..maxLine,
            )
            i = takeEnd
        } else {
            val takeCount = minOf(4 + (blockIndex % 2), styled.size - i)
            val chunk = styled.subList(i, i + takeCount)
            val minLine = chunk.minOf { it.lineIndex }
            val maxLine = chunk.maxOf { it.lineIndex }
            rows += CloudRowItem.Flow(chunk, minLine..maxLine)
            i += takeCount
        }
        blockIndex++
    }
    return rows
}

private fun containsArabic(text: String): Boolean =
    text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' }
