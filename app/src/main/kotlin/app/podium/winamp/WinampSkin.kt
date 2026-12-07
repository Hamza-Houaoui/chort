package app.podium.winamp

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

data class WinampSkinOption(
    val id: String,
    val label: String,
    val isBuiltIn: Boolean,
)

/**
 * Decoded Winamp 2.x Classic (.wsz) skin sheets and colour tables.
 * Every missing BMP or TXT in a custom skin automatically falls back to [base-2.91.wsz],
 * matching original Winamp 2 behaviour on Windows XP.
 */
data class WinampSkin(
    val id: String,
    val name: String,
    val main: ImageBitmap,
    val titlebar: ImageBitmap,
    val cbuttons: ImageBitmap,
    val shufrep: ImageBitmap,
    val volume: ImageBitmap,
    val balance: ImageBitmap,
    val posbar: ImageBitmap,
    val numbers: ImageBitmap,
    val numsEx: ImageBitmap?,
    val text: ImageBitmap,
    val monoster: ImageBitmap,
    val playpaus: ImageBitmap,
    val eqmain: ImageBitmap,
    val eqEx: ImageBitmap?,
    val pledit: ImageBitmap,
    val visColors: List<Color>,
    val playlistNormal: Color,
    val playlistCurrent: Color,
    val playlistNormalBg: Color,
    val playlistSelectedBg: Color,
)

object WinampSkinManager {
    const val DEFAULT_SKIN_ID = "asset:base-2.91.wsz"

    val builtInSkins = listOf(
        WinampSkinOption("asset:base-2.91.wsz", "Winamp 2.91 Classic (XP)", isBuiltIn = true),
        WinampSkinOption("asset:TopazAmp1-2.wsz", "TopazAmp 1.2", isBuiltIn = true),
        WinampSkinOption("asset:Green-Dimension-V2.wsz", "Green Dimension V2", isBuiltIn = true),
        WinampSkinOption("asset:ZaxonRemake1-0.wsz", "Zaxon Remake", isBuiltIn = true),
    )

    @Volatile
    private var cachedBase: RawSkinArchive? = null

    @Volatile
    private var cachedSkin: WinampSkin? = null

    private fun skinsDir(context: Context): File =
        File(context.filesDir, "winamp_skins").apply { mkdirs() }

    fun listAvailableSkins(context: Context): List<WinampSkinOption> {
        val imported = skinsDir(context)
            .listFiles { f -> f.isFile && (f.name.endsWith(".wsz", true) || f.name.endsWith(".zip", true)) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?.map { file ->
                val cleanName = file.nameWithoutExtension.replace('_', ' ').replace('-', ' ')
                WinampSkinOption(
                    id = "file:${file.name}",
                    label = cleanName,
                    isBuiltIn = false,
                )
            }
            .orEmpty()
        return builtInSkins + imported
    }

    suspend fun importSkinFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayName(context, uri) ?: "custom_${System.currentTimeMillis()}.wsz"
            val baseName = rawName
                .substringBeforeLast('.')
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .take(48)
                .ifBlank { "skin_${System.currentTimeMillis()}" }
            val fileName = "$baseName.wsz"
            val dest = File(skinsDir(context), fileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching null

            // Verify the archive actually contains at least one Winamp BMP sprite sheet.
            val parsed = dest.inputStream().use { readZipEntries(it) }
            val hasBmp = parsed.keys.any { it.endsWith(".BMP") }
            if (!hasBmp) {
                dest.delete()
                return@runCatching null
            }
            cachedSkin = null
            "file:$fileName"
        }.getOrNull()
    }

    suspend fun loadSkin(context: Context, skinId: String): WinampSkin = withContext(Dispatchers.IO) {
        cachedSkin?.takeIf { it.id == skinId }?.let { return@withContext it }

        val base = cachedBase ?: context.assets.open("winamp/base-2.91.wsz").use { readZipEntries(it) }
            .also { cachedBase = it }

        val overlay: RawSkinArchive = if (skinId == DEFAULT_SKIN_ID) {
            base
        } else {
            runCatching {
                when {
                    skinId.startsWith("asset:") -> {
                        val assetName = skinId.removePrefix("asset:")
                        context.assets.open("winamp/$assetName").use { readZipEntries(it) }
                    }
                    skinId.startsWith("file:") -> {
                        val file = File(skinsDir(context), skinId.removePrefix("file:"))
                        if (file.isFile) file.inputStream().use { readZipEntries(it) } else base
                    }
                    else -> base
                }
            }.getOrDefault(base)
        }

        fun bmp(name: String): ImageBitmap =
            overlay.decodeBmp(name) ?: base.decodeBmp(name)
                ?: error("Missing required base Winamp sprite: $name")

        val visText = overlay.readText("VISCOLOR.TXT") ?: base.readText("VISCOLOR.TXT").orEmpty()
        val plText = overlay.readText("PLEDIT.TXT") ?: base.readText("PLEDIT.TXT").orEmpty()
        val plColors = parsePleditColors(plText)

        val label = listAvailableSkins(context).firstOrNull { it.id == skinId }?.label ?: "Winamp Classic"

        WinampSkin(
            id = skinId,
            name = label,
            main = bmp("MAIN.BMP"),
            titlebar = bmp("TITLEBAR.BMP"),
            cbuttons = bmp("CBUTTONS.BMP"),
            shufrep = bmp("SHUFREP.BMP"),
            volume = bmp("VOLUME.BMP"),
            balance = bmp("BALANCE.BMP"),
            posbar = bmp("POSBAR.BMP"),
            numbers = bmp("NUMBERS.BMP"),
            numsEx = overlay.decodeBmp("NUMS_EX.BMP") ?: if (skinId == DEFAULT_SKIN_ID) base.decodeBmp("NUMS_EX.BMP") else null,
            text = bmp("TEXT.BMP"),
            monoster = bmp("MONOSTER.BMP"),
            playpaus = bmp("PLAYPAUS.BMP"),
            eqmain = bmp("EQMAIN.BMP"),
            eqEx = overlay.decodeBmp("EQ_EX.BMP") ?: base.decodeBmp("EQ_EX.BMP"),
            pledit = bmp("PLEDIT.BMP"),
            visColors = parseVisColors(visText),
            playlistNormal = plColors["NORMAL"] ?: Color(0xFF00FF00),
            playlistCurrent = plColors["CURRENT"] ?: Color(0xFFFFFFFF),
            playlistNormalBg = plColors["NORMALBG"] ?: Color(0xFF000000),
            playlistSelectedBg = plColors["SELECTEDBG"] ?: Color(0xFF0000C6),
        ).also { cachedSkin = it }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private class RawSkinArchive(private val entries: Map<String, ByteArray>) {
        val keys: Set<String> get() = entries.keys

        fun decodeBmp(name: String): ImageBitmap? {
            val bytes = entries[name.uppercase(Locale.ROOT)] ?: return null
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
            }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                ?: BitmapFactory.decodeStream(ByteArrayInputStream(bytes), null, opts)?.asImageBitmap()
        }

        fun readText(name: String): String? =
            entries[name.uppercase(Locale.ROOT)]?.toString(Charsets.ISO_8859_1)
    }

    private fun readZipEntries(stream: InputStream): RawSkinArchive {
        val map = HashMap<String, ByteArray>()
        ZipInputStream(stream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (!entry.isDirectory) {
                    val baseName = entry.name
                        .substringAfterLast('/')
                        .substringAfterLast('\\')
                        .uppercase(Locale.ROOT)
                    if (baseName.isNotBlank()) {
                        map[baseName] = zis.readBytes()
                    }
                }
                zis.closeEntry()
            }
        }
        return RawSkinArchive(map)
    }

    internal fun parseVisColors(raw: String): List<Color> {
        val parsed = raw.lineSequence()
            .map { it.substringBefore("//").substringBefore(";").trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val nums = line.split(Regex("[,\\s]+")).filter { it.isNotBlank() }.mapNotNull { it.toIntOrNull() }
                if (nums.size >= 3) {
                    Color(
                        red = nums[0].coerceIn(0, 255),
                        green = nums[1].coerceIn(0, 255),
                        blue = nums[2].coerceIn(0, 255),
                    )
                } else null
            }
            .toList()
        return if (parsed.size >= 24) parsed.take(24) else DefaultVisColors
    }

    internal fun parsePleditColors(raw: String): Map<String, Color> {
        val out = HashMap<String, Color>()
        raw.lineSequence().forEach { line ->
            val clean = line.substringBefore(";").trim()
            val eq = clean.indexOf('=')
            if (eq > 0) {
                val key = clean.substring(0, eq).trim().uppercase(Locale.ROOT)
                val hex = clean.substring(eq + 1).trim().removePrefix("#")
                if (hex.length == 6) {
                    hex.toIntOrNull(16)?.let { rgb ->
                        out[key] = Color((0xFF000000L or rgb.toLong()).toInt())
                    }
                }
            }
        }
        return out
    }

    private val DefaultVisColors = listOf(
        Color(0, 0, 0),
        Color(24, 33, 41),
        Color(239, 49, 16),
        Color(206, 41, 16),
        Color(214, 90, 0),
        Color(214, 102, 0),
        Color(214, 115, 0),
        Color(198, 123, 8),
        Color(222, 165, 24),
        Color(214, 181, 33),
        Color(189, 222, 41),
        Color(148, 222, 33),
        Color(41, 206, 16),
        Color(50, 190, 16),
        Color(57, 181, 16),
        Color(49, 156, 8),
        Color(41, 148, 0),
        Color(24, 132, 8),
        Color(255, 255, 255),
        Color(214, 214, 222),
        Color(181, 189, 189),
        Color(160, 170, 175),
        Color(148, 156, 165),
        Color(150, 150, 150),
    )
}

/**
 * Nearest-neighbour pixel-exact sprite blitter from logical Winamp coordinates (275px base width)
 * to device canvas pixels. Rounds edge endpoints together so adjacent 9-slice tiles never leave gaps.
 */
internal fun DrawScope.drawWinampSprite(
    sheet: ImageBitmap,
    srcX: Int,
    srcY: Int,
    srcW: Int,
    srcH: Int,
    dstX: Float,
    dstY: Float,
    dstW: Float = srcW.toFloat(),
    dstH: Float = srcH.toFloat(),
    scale: Float,
) {
    if (srcW <= 0 || srcH <= 0 || dstW <= 0f || dstH <= 0f) return
    val clampedX = srcX.coerceIn(0, (sheet.width - 1).coerceAtLeast(0))
    val clampedY = srcY.coerceIn(0, (sheet.height - 1).coerceAtLeast(0))
    val clampedW = srcW.coerceAtMost(sheet.width - clampedX)
    val clampedH = srcH.coerceAtMost(sheet.height - clampedY)
    if (clampedW <= 0 || clampedH <= 0) return

    val leftPx = (dstX * scale).roundToInt()
    val topPx = (dstY * scale).roundToInt()
    val rightPx = ((dstX + dstW) * scale).roundToInt()
    val bottomPx = ((dstY + dstH) * scale).roundToInt()
    val wPx = (rightPx - leftPx).coerceAtLeast(1)
    val hPx = (bottomPx - topPx).coerceAtLeast(1)

    drawImage(
        image = sheet,
        srcOffset = IntOffset(clampedX, clampedY),
        srcSize = IntSize(clampedW, clampedH),
        dstOffset = IntOffset(leftPx, topPx),
        dstSize = IntSize(wPx, hPx),
        filterQuality = FilterQuality.None,
    )
}

/**
 * Winamp TEXT.BMP 5×6 character coordinate table (matches Webamp skinSprites.ts FONT_LOOKUP).
 */
internal object WinampTextFont {
    const val CHAR_W = 5
    const val CHAR_H = 6

    private val lookup: Map<Char, Pair<Int, Int>> = buildMap {
        "abcdefghijklmnopqrstuvwxyz".forEachIndexed { idx, c ->
            put(c, 0 to idx)
            put(c.uppercaseChar(), 0 to idx)
        }
        put('"', 0 to 26)
        put('@', 0 to 27)
        put(' ', 0 to 30)
        "0123456789".forEachIndexed { idx, c -> put(c, 1 to idx) }
        put('…', 1 to 10)
        put('.', 1 to 11)
        put(':', 1 to 12)
        put('(', 1 to 13)
        put(')', 1 to 14)
        put('-', 1 to 15)
        put('\'', 1 to 16)
        put('!', 1 to 17)
        put('_', 1 to 18)
        put('+', 1 to 19)
        put('\\', 1 to 20)
        put('/', 1 to 21)
        put('[', 1 to 22)
        put(']', 1 to 23)
        put('^', 1 to 24)
        put('&', 1 to 25)
        put('%', 1 to 26)
        put(',', 1 to 27)
        put('=', 1 to 28)
        put('$', 1 to 29)
        put('#', 1 to 30)
        put('Å', 2 to 0)
        put('å', 2 to 0)
        put('Ö', 2 to 1)
        put('ö', 2 to 1)
        put('Ä', 2 to 2)
        put('ä', 2 to 2)
        put('?', 2 to 3)
        put('*', 2 to 4)
        put('<', 1 to 22)
        put('>', 1 to 23)
        put('{', 1 to 22)
        put('}', 1 to 23)
    }

    fun canRenderAll(text: String): Boolean = text.all { it in lookup }

    fun DrawScope.drawWinampText(
        textSheet: ImageBitmap,
        text: String,
        dstX: Float,
        dstY: Float,
        maxChars: Int,
        scale: Float,
        rightAlignWidthChars: Int? = null,
    ) {
        val clipped = if (text.length > maxChars) text.take(maxChars) else text
        val startOffsetChars = if (rightAlignWidthChars != null) {
            (rightAlignWidthChars - clipped.length).coerceAtLeast(0)
        } else 0
        clipped.forEachIndexed { index, ch ->
            val (row, col) = lookup[ch] ?: lookup[' ']!!
            drawWinampSprite(
                sheet = textSheet,
                srcX = col * CHAR_W,
                srcY = row * CHAR_H,
                srcW = CHAR_W,
                srcH = CHAR_H,
                dstX = dstX + (startOffsetChars + index) * CHAR_W,
                dstY = dstY,
                scale = scale,
            )
        }
    }
}
