package app.podium.winphone

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.omegadestroyer.pairfree.HeadphonesHub
import io.github.omegadestroyer.pairfree.actionStartText
import io.github.omegadestroyer.pairfree.actionStopText
import io.github.omegadestroyer.pairfree.bluetooth.LinkStatus
import io.github.omegadestroyer.pairfree.bluetooth.Paired
import io.github.omegadestroyer.pairfree.brands.modelOf
import io.github.omegadestroyer.pairfree.groupTitle
import io.github.omegadestroyer.pairfree.levelLabel
import io.github.omegadestroyer.pairfree.optionLabel
import io.github.omegadestroyer.pairfree.sceneLabel
import io.github.omegadestroyer.pairfree.settingTitle
import io.github.omegadestroyer.pairfree.transparencyLabel
import io.github.omegadestroyer.pairfree.protocol.BatteryLevel
import io.github.omegadestroyer.pairfree.protocol.Command
import io.github.omegadestroyer.pairfree.protocol.EarbudState
import io.github.omegadestroyer.pairfree.protocol.Form
import io.github.omegadestroyer.pairfree.protocol.Setting
import io.github.omegadestroyer.pairfree.protocol.SettingChange
import io.github.omegadestroyer.pairfree.protocol.SettingGroup
import io.github.omegadestroyer.pairfree.ui.deviceArt
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** One process-wide [HeadphonesHub]: the connection to the earbuds outlives the overlay's recompositions. */
internal object WpHeadphoneHub {
    @Volatile private var hub: HeadphonesHub? = null
    fun get(context: Context): HeadphonesHub =
        hub ?: synchronized(this) { hub ?: HeadphonesHub(context.applicationContext).also { hub = it } }
}

/** What the Win Phone overlay shows of the headphones: the connected controllable devices, the link, and the connect popup. */
internal data class WpHeadphonesUi(
    val hub: HeadphonesHub,
    val devices: List<Paired>,
    val status: LinkStatus,
    val state: EarbudState,
    val settings: List<SettingGroup>,
    val popup: Boolean,
    val dismissPopup: () -> Unit,
) {
    /** The "headphones" tab exists only while a paired device PairFree controls is connected to the phone. */
    val available: Boolean get() = devices.isNotEmpty()
    val active: Paired? get() = (status as? LinkStatus.Connected)?.device
}

@Composable
internal fun rememberWpHeadphones(hub: HeadphonesHub): WpHeadphonesUi {
    val context = LocalContext.current
    var permission by remember { mutableStateOf(hub.hasPermission()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permission = hub.hasPermission()
        hub.refreshConnected()
    }
    // Asked once, the first time Win Phone mode opens; afterwards the system's own settings are the way.
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("winphone", Context.MODE_PRIVATE)
        if (!permission && Build.VERSION.SDK_INT >= 31 && !prefs.getBoolean("bt_asked", false)) {
            prefs.edit().putBoolean("bt_asked", true).apply()
            launcher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
        }
    }
    LaunchedEffect(permission) {
        while (true) {
            hub.refreshConnected()
            delay(6_000)
        }
    }

    val connected by hub.connected.collectAsStateWithLifecycle()
    val status by hub.connection.status.collectAsStateWithLifecycle()
    val state by hub.connection.state.collectAsStateWithLifecycle()
    val settings by hub.connection.settings.collectAsStateWithLifecycle()
    val devices = remember(connected, permission) { hub.pairedEarbuds().filter { it.address in connected } }

    val first = devices.firstOrNull()
    var attempts by remember { mutableIntStateOf(0) }
    LaunchedEffect(first?.address) {
        attempts = 0
        if (first == null) hub.connection.disconnect() else hub.connection.connect(first)
    }
    // The channel is not always ready the moment the phone connects: try again a few times.
    LaunchedEffect(first?.address, status) {
        if (first != null && status is LinkStatus.Failed && attempts < 3) {
            delay(5_000)
            attempts++
            hub.connection.connect(first)
        }
    }

    var popup by remember { mutableStateOf(false) }
    var shownFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(status) {
        val s = status
        if (s is LinkStatus.Connected && shownFor != s.device.address) {
            shownFor = s.device.address
            popup = true
        }
    }
    LaunchedEffect(first?.address) { if (first == null) shownFor = null }
    LaunchedEffect(popup) {
        if (popup) {
            delay(7_000)
            popup = false
        }
    }
    return WpHeadphonesUi(hub, devices, status, state, settings, popup) { popup = false }
}

// ---------------------------------------------------------------------------------------------------------------------
// Device drawings in the Win Phone colours
// ---------------------------------------------------------------------------------------------------------------------

private val ART_BACKGROUND = Color(0xFF101214)
private val ART_PANEL = Color(0xFF181B1F)
private val ART_RAISED = Color(0xFF1F2328)
private val ART_HAIRLINE = Color(0xFF2B3037)
private val ART_INK = Color(0xFFE8E6E1)
private val ART_GUIDE = Color(0xFF8A9099)
private val ART_ACCENT = Color(0xFFE6A23C)

@Composable
private fun wpArtPainter(
    drawing: Int,
    fg: Color,
    dim: Color,
    accent: Color,
    isDark: Boolean,
    showGuides: Boolean = true,
    strokeScale: Float = 1f,
): Painter {
    val source = ImageVector.vectorResource(drawing)
    val image = remember(source, fg, dim, accent, isDark, showGuides, strokeScale) {
        val roles = mapOf(
            ART_BACKGROUND to (if (isDark) Color(0xFF0A0C10) else Color(0xFFF5F5F7)),
            ART_PANEL to (if (isDark) Color(0xFF1B1F27) else Color(0xFFE8EAEE)),
            ART_RAISED to (if (isDark) Color(0xFF262B35) else Color(0xFFDADDE3)),
            ART_HAIRLINE to dim,
            ART_INK to fg,
            ART_GUIDE to dim,
            ART_ACCENT to accent,
        )
        source.recolored(roles, showGuides = showGuides, strokeScale = strokeScale)
    }
    return rememberVectorPainter(image)
}

private fun ImageVector.recolored(
    roles: Map<Color, Color>,
    showGuides: Boolean = true,
    strokeScale: Float = 1f,
): ImageVector {
    fun androidx.compose.ui.graphics.Brush?.mapped(): androidx.compose.ui.graphics.Brush? =
        if (this is SolidColor) SolidColor(roles[value] ?: value) else this
    val out = ImageVector.Builder(name, defaultWidth, defaultHeight, viewportWidth, viewportHeight, tintColor, tintBlendMode, autoMirror)
    fun add(group: VectorGroup) {
        for (node in group) when (node) {
            is VectorPath -> {
                if (!showGuides && node.fill == null && (node.stroke as? SolidColor)?.value == ART_GUIDE) continue
                out.addPath(
                    pathData = node.pathData,
                    pathFillType = node.pathFillType,
                    name = node.name,
                    fill = node.fill.mapped(),
                    fillAlpha = node.fillAlpha,
                    stroke = node.stroke.mapped(),
                    strokeAlpha = node.strokeAlpha,
                    strokeLineWidth = node.strokeLineWidth * strokeScale,
                    strokeLineCap = node.strokeLineCap,
                    strokeLineJoin = node.strokeLineJoin,
                    strokeLineMiter = node.strokeLineMiter,
                    trimPathStart = node.trimPathStart,
                    trimPathEnd = node.trimPathEnd,
                    trimPathOffset = node.trimPathOffset,
                )
            }
            is VectorGroup -> {
                out.addGroup(node.name, node.rotation, node.pivotX, node.pivotY, node.scaleX, node.scaleY, node.translationX, node.translationY, node.clipPathData)
                add(node)
                out.clearGroup()
            }
        }
    }
    add(root)
    return out.build()
}

private fun resolveArt(device: Paired, state: EarbudState) =
    modelOf(device, state).let { model ->
        val form = model?.form ?: Form.EARBUDS
        deviceArt(state.firmware?.code ?: model?.code ?: device.model, device.name, form) to form
    }

private class BatteryPart(val label: String, val level: BatteryLevel?, val drawing: Int?, val mirrored: Boolean)

private fun batteryParts(device: Paired, state: EarbudState): List<BatteryPart> {
    val (art, form) = resolveArt(device, state)
    fun part(label: String, command: Command, drawing: Int?, mirrored: Boolean) =
        BatteryPart(label, state.battery(command), drawing, mirrored).takeIf { state.supports(command) }
    return when (form) {
        Form.EARBUDS -> listOfNotNull(
            part("left", Command.BATTERY_LEFT, art.bud, false),
            part("case", Command.BATTERY_CASE, art.case, false),
            part("right", Command.BATTERY_RIGHT, art.bud, true),
        )
        Form.HEADPHONES, Form.SPEAKER -> listOfNotNull(
            part(if (form == Form.SPEAKER) "speaker" else "headphones", Command.BATTERY_LEFT, art.bud, false),
            part("case", Command.BATTERY_CASE, art.case, false),
        )
    }
}

@Composable
internal fun WpConnectedHeadphoneBadge(
    ui: WpHeadphonesUi,
    fg: Color,
    dim: Color,
    accent: Color,
    isDark: Boolean,
    baseStyle: TextStyle,
) {
    val device = ui.active ?: ui.devices.firstOrNull() ?: return
    val (art, _) = resolveArt(device, ui.state)
    val pct = listOfNotNull(ui.state.batteryLeft, ui.state.batteryRight).minOrNull()
        ?: ui.state.batteryCase
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = wpArtPainter(art.bud, fg, dim, accent, isDark, showGuides = false, strokeScale = 2.0f),
            contentDescription = device.shownName,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(21.dp),
        )
        BasicText(
            text = pct?.let { "$it%" } ?: "--",
            style = baseStyle.copy(
                fontSize = 9.5.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (pct != null && pct <= 20) accent else fg,
                letterSpacing = (-0.3).sp,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun BatteryColumn(
    part: BatteryPart,
    fg: Color,
    dim: Color,
    accent: Color,
    isDark: Boolean,
    baseStyle: TextStyle,
    artSize: Int,
    percentSize: Int,
    modifier: Modifier = Modifier,
) {
    val percent = part.level?.percent
    val animated by animateFloatAsState(
        targetValue = (percent ?: 0) / 100f,
        animationSpec = tween(900),
        label = "battery",
    )
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (part.drawing != null) {
            Image(
                painter = wpArtPainter(part.drawing, fg, dim, accent, isDark),
                contentDescription = part.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(artSize.dp)
                    .graphicsLayer(scaleX = if (part.mirrored) -1f else 1f),
            )
        }
        BasicText(
            text = percent?.let { "$it%" } ?: "--",
            style = baseStyle.copy(fontSize = percentSize.sp, fontWeight = FontWeight.Light, color = fg, letterSpacing = (-0.6).sp),
            maxLines = 1,
        )
        Canvas(Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(4.dp)) {
            drawRect(fg.copy(alpha = 0.2f))
            drawRect(accent, size = Size(size.width * animated, size.height))
        }
        BasicText(part.label, style = baseStyle.copy(fontSize = 13.sp, color = dim), maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// The "headphones" tab
// ---------------------------------------------------------------------------------------------------------------------

@Composable
internal fun WpHeadphonesPane(
    ui: WpHeadphonesUi,
    fg: Color,
    dim: Color,
    accent: Color,
    isDark: Boolean,
    baseStyle: TextStyle,
) {
    val context = LocalContext.current
    val device = ui.active
    val connection = ui.hub.connection
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        if (device == null) {
            item {
                val failed = ui.status as? LinkStatus.Failed
                val name = ui.devices.firstOrNull()?.shownName.orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BasicText(name, style = baseStyle.copy(fontSize = 26.sp, fontWeight = FontWeight.Light, color = fg))
                    BasicText(
                        text = when {
                            failed != null -> "can't control this device (${failed.reason.name.lowercase().replace('_', ' ')})"
                            else -> "connecting..."
                        },
                        style = baseStyle.copy(fontSize = 15.sp, color = dim),
                    )
                }
            }
            return@LazyColumn
        }
        val state = ui.state
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BasicText(
                    device.shownName,
                    style = baseStyle.copy(fontSize = 28.sp, fontWeight = FontWeight.Light, color = fg, letterSpacing = (-0.6).sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                BasicText(
                    listOfNotNull("connected", state.firmware?.let { "firmware ${it.version}" }).joinToString("   "),
                    style = baseStyle.copy(fontSize = 14.sp, color = accent),
                )
            }
        }
        item {
            val parts = batteryParts(device, state)
            if (parts.isEmpty()) {
                BasicText("reading battery...", style = baseStyle.copy(fontSize = 15.sp, color = dim))
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (p in parts) BatteryColumn(p, fg, dim, accent, isDark, baseStyle, 64, 26, Modifier.weight(1f))
                }
            }
        }
        if (state.supports(Command.ANC_MODE)) {
            item { WpNoiseControl(state, fg, dim, accent, baseStyle, context) { cmd, v -> connection.set(cmd, v) } }
        }
        val quickSwitches = listOf(
            Command.GAME_MODE to "game mode",
            Command.MULTIPOINT to "two devices",
            Command.IN_EAR_DETECTION to "in-ear detection",
            Command.LDAC to "ldac",
        ).filter { state.supports(it.first) }
        if (quickSwitches.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    BasicText("quick switches", style = baseStyle.copy(fontSize = 15.sp, color = dim))
                    for ((cmd, label) in quickSwitches) {
                        val on = state.switch(cmd) == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { connection.set(cmd, if (on) 0 else 1) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicText(label, style = baseStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Light, color = fg), modifier = Modifier.weight(1f))
                            WpMetroSwitch(on, fg, accent)
                        }
                    }
                }
            }
        }
        ui.settings.forEachIndexed { idx, group ->
            item(key = "group_${idx}_${group.tab.name}_${group.key}") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    BasicText(
                        context.groupTitle(group.key).lowercase(),
                        style = baseStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Normal, color = dim),
                    )
                    for (setting in group.settings) {
                        WpSettingRowView(setting, fg, dim, accent, baseStyle, context) { connection.changeSetting(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WpNoiseControl(
    state: EarbudState,
    fg: Color,
    dim: Color,
    accent: Color,
    baseStyle: TextStyle,
    context: Context,
    set: (Command, Int) -> Unit,
) {
    val modes = listOf("off" to "off", "anc" to "noise cancelling", "transparency" to "transparency").mapNotNull { (key, title) ->
        val value = Command.ANC_MODE.labels.entries.firstOrNull { it.value == key }?.key ?: return@mapNotNull null
        if (state.noiseModeValues?.contains(value) == false) null else Triple(key, title, value)
    }
    val current = modes.firstOrNull { it.third == state.number(Command.ANC_MODE) }
    val levelCommand = when (current?.first) {
        "anc" -> Command.ANC_LEVEL
        "transparency" -> Command.TRANSPARENCY_LEVEL
        else -> null
    }
    val levels = levelCommand?.let(state::levels).orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText("noise control", style = baseStyle.copy(fontSize = 15.sp, color = dim))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            for ((key, title, value) in modes) {
                val selected = current?.first == key
                BasicText(
                    title,
                    style = baseStyle.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Light,
                        color = if (selected) fg else dim.copy(alpha = 0.7f),
                    ),
                    modifier = Modifier
                        .clickable { set(Command.ANC_MODE, value) }
                        .padding(vertical = 4.dp),
                )
            }
        }
        if (levelCommand != null && levels.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                for (level in levels) {
                    BasicText(
                        text = if (levelCommand == Command.ANC_LEVEL) context.sceneLabel(level.code) else context.transparencyLabel(level.code),
                        style = baseStyle.copy(
                            fontSize = 15.sp,
                            fontWeight = if (level.active) FontWeight.SemiBold else FontWeight.Light,
                            color = if (level.active) accent else dim,
                        ),
                        modifier = Modifier.clickable { set(levelCommand, level.code) },
                    )
                }
            }
        }
    }
}

@Composable
private fun WpSettingRowView(
    setting: Setting,
    fg: Color,
    dim: Color,
    accent: Color,
    baseStyle: TextStyle,
    context: Context,
    onChange: (SettingChange) -> Unit,
) {
    val title = context.settingTitle(setting.key)
    when (setting) {
        is Setting.Toggle -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (setting.enabled) 1f else 0.4f)
                .clickable(enabled = setting.enabled) { onChange(SettingChange.Toggle(setting.key, !setting.on)) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(title, style = baseStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Light, color = fg), modifier = Modifier.weight(1f))
            WpMetroSwitch(setting.on, fg, accent)
        }
        is Setting.Choice -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(title, style = baseStyle.copy(fontSize = 14.sp, color = dim))
            if (setting.options.size <= 4) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    for (option in setting.options) {
                        val selected = option == setting.value
                        BasicText(
                            context.optionLabel(setting.key, option),
                            style = baseStyle.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Light,
                                color = if (selected) fg else dim.copy(alpha = 0.7f),
                            ),
                            modifier = Modifier.clickable { onChange(SettingChange.Choice(setting.key, option)) },
                        )
                    }
                }
            } else {
                BasicText(
                    setting.value?.let { context.optionLabel(setting.key, it) } ?: "-",
                    style = baseStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Light, color = fg),
                    modifier = Modifier.clickable {
                        if (setting.options.isNotEmpty()) {
                            val next = setting.options.getOrNull((setting.options.indexOf(setting.value) + 1) % setting.options.size)
                            if (next != null) onChange(SettingChange.Choice(setting.key, next))
                        }
                    },
                )
            }
        }
        is Setting.Level -> {
            var shown by remember(setting.key, setting.value) { mutableIntStateOf(setting.value) }
            Column(Modifier.alpha(if (setting.enabled) 1f else 0.4f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BasicText(title, style = baseStyle.copy(fontSize = 14.sp, color = dim))
                    BasicText(context.levelLabel(setting.key, shown, setting.max), style = baseStyle.copy(fontSize = 14.sp, color = fg))
                }
                WpLevelBar(shown, setting.min, setting.max, fg, accent, setting.enabled) { v ->
                    shown = v
                }
                LaunchedEffectOnSettle(shown, setting.value, setting.key, onChange)
            }
        }
        is Setting.Action -> Row(
            modifier = Modifier
                .clickable { onChange(SettingChange.Press(setting.key)) }
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(title, style = baseStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Light, color = fg))
            BasicText(
                if (setting.active) context.actionStopText(setting.key) else context.actionStartText(setting.key),
                style = baseStyle.copy(fontSize = 15.sp, color = accent),
            )
        }
        is Setting.Information -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText(title, style = baseStyle.copy(fontSize = 16.sp, color = dim))
            BasicText(setting.value, style = baseStyle.copy(fontSize = 16.sp, color = fg))
        }
        is Setting.Text -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BasicText(title, style = baseStyle.copy(fontSize = 16.sp, color = dim))
            BasicText(setting.value, style = baseStyle.copy(fontSize = 16.sp, color = fg))
        }
    }
}

/** Sends a level once the finger has been still for a moment, as PairFree's own slider does. */
@Composable
private fun LaunchedEffectOnSettle(shown: Int, current: Int, key: String, onChange: (SettingChange) -> Unit) {
    LaunchedEffect(shown) {
        if (shown != current) {
            delay(350)
            onChange(SettingChange.Level(key, shown))
        }
    }
}

@Composable
private fun WpMetroSwitch(on: Boolean, fg: Color, accent: Color) {
    val progress by animateFloatAsState(if (on) 1f else 0f, spring(stiffness = Spring.StiffnessMedium), label = "switch")
    Canvas(Modifier.width(48.dp).height(22.dp)) {
        val border = 2.dp.toPx()
        drawRect(if (on) accent else fg.copy(alpha = 0.8f), style = androidx.compose.ui.graphics.drawscope.Stroke(border))
        if (on) drawRect(accent.copy(alpha = 0.9f), Offset(border * 1.6f, border * 1.6f), Size(size.width - border * 3.2f, size.height - border * 3.2f))
        val thumbW = 8.dp.toPx()
        val x = border * 2f + (size.width - thumbW - border * 4f) * progress
        drawRect(fg, Offset(x, border * 2f), Size(thumbW, size.height - border * 4f))
    }
}

@Composable
private fun WpLevelBar(value: Int, min: Int, max: Int, fg: Color, accent: Color, enabled: Boolean, onValue: (Int) -> Unit) {
    val span = (max - min).coerceAtLeast(1)
    fun at(x: Float, width: Int): Int = (min + (x / width.coerceAtLeast(1)).coerceIn(0f, 1f) * span).roundToInt().coerceIn(min, max)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(enabled, min, max) {
                if (enabled) detectTapGestures { onValue(at(it.x, size.width)) }
            }
            .pointerInput(enabled, min, max) {
                if (enabled) detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onValue(at(change.position.x, size.width))
                }
            },
    ) {
        val cy = size.height / 2f
        val f = (value - min).toFloat() / span
        drawLine(fg.copy(alpha = 0.25f), Offset(0f, cy), Offset(size.width, cy), strokeWidth = 3.dp.toPx())
        drawLine(accent, Offset(0f, cy), Offset(size.width * f, cy), strokeWidth = 3.dp.toPx())
        val tw = 10.dp.toPx()
        drawRect(fg, Offset((size.width - tw) * f, cy - 10.dp.toPx()), Size(tw, 20.dp.toPx()))
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// The "connected" popup: slides up like the AirPods card, with each part's charge
// ---------------------------------------------------------------------------------------------------------------------

@Composable
internal fun WpHeadphonesPopup(
    ui: WpHeadphonesUi,
    fg: Color,
    dim: Color,
    accent: Color,
    isDark: Boolean,
    baseStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val device = ui.active
    AnimatedVisibility(
        visible = ui.popup && device != null,
        modifier = modifier,
        enter = slideInVertically(spring(dampingRatio = 0.72f, stiffness = 260f)) { it } + fadeIn(tween(220)),
        exit = slideOutVertically(tween(260)) { it } + fadeOut(tween(220)),
    ) {
        if (device == null) return@AnimatedVisibility
        val parts = batteryParts(device, ui.state)
        val card = if (isDark) Color(0xFF1B1E26) else Color(0xFFFFFFFF)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(card)
                .pointerInput(Unit) { detectTapGestures { ui.dismissPopup() } }
                .pointerInput(Unit) {
                    var dy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dy = 0f },
                        onVerticalDrag = { _, d -> dy += d; if (dy > 60f) ui.dismissPopup() },
                    )
                },
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp).background(accent))
            Column(
                Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BasicText("connected", style = baseStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = accent))
                BasicText(
                    device.shownName,
                    style = baseStyle.copy(fontSize = 30.sp, fontWeight = FontWeight.Light, color = fg, letterSpacing = (-0.6).sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (parts.isEmpty()) {
                    BasicText("reading battery...", style = baseStyle.copy(fontSize = 15.sp, color = dim))
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        parts.forEachIndexed { index, p ->
                            // Each part pops in one after the other, as the AirPods' card does.
                            var shown by remember(device.address, index) { mutableStateOf(false) }
                            LaunchedEffect(device.address, index) {
                                delay(160L * index + 120L)
                                shown = true
                            }
                            val pop by animateFloatAsState(
                                if (shown) 1f else 0.4f,
                                spring(dampingRatio = 0.55f, stiffness = 380f),
                                label = "pop",
                            )
                            BatteryColumn(
                                part = p,
                                fg = fg, dim = dim, accent = accent, isDark = isDark, baseStyle = baseStyle,
                                artSize = 78, percentSize = 30,
                                modifier = Modifier
                                    .weight(1f)
                                    .scale(pop)
                                    .alpha(if (shown) 1f else 0f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
