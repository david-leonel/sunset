package io.github.davidleonel.sunset.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.davidleonel.sunset.data.PanelNotification
import io.github.davidleonel.sunset.data.SunsetNotifications
import io.github.davidleonel.sunset.data.SystemControls
import io.github.davidleonel.sunset.data.SystemStatus
import io.github.davidleonel.sunset.data.SystemStatusReader
import io.github.davidleonel.sunset.data.WifiState
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Hides Android's status bar while this is on screen, and brings it back when it leaves. A swipe down
 * from the top edge still shows it for a moment (and a second swipe opens the notification shade).
 * It is hidden again each time Sunset comes back to the front, in case another app or Android's own
 * panels left it showing.
 */
@Composable
fun HideStatusBar() {
    val view = LocalView.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, lifecycle) {
        val window = view.context.findActivity()?.window ?: return@DisposableEffect onDispose { }
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The battery, network and so on, read again every second while [often] (the panel is open) and
 * every 15 seconds otherwise (for the battery on the button). A new [refresh] reads it at once
 * (after the panel changed something). Nothing is read while a game covers the launcher.
 */
@Composable
fun rememberSystemStatus(often: Boolean, refresh: Int = 0): SystemStatus {
    val context = LocalContext.current.applicationContext
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val status by produceState(SystemStatus(), often, refresh, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val current = value
                value = withContext(Dispatchers.IO) { runCatching { SystemStatusReader.read(context) }.getOrDefault(current) }
                delay(if (often) 1_000L else 15_000L)
            }
        }
    }
    return status
}

private val BOLT = PixelArt(
    "...##",
    "..##.",
    ".##..",
    "#####",
    "..##.",
    ".##..",
    "##...",
)

/** The battery is low enough to show in red (and it isn't charging). */
private fun SystemStatus.batteryLow(): Boolean = (batteryPercent ?: 100) <= 15 && !charging && !full

/**
 * The button at the right of the bottom info bar: the battery, with a bolt while it charges. Tapping it
 * (or A while the D-pad is on it, [focused]) opens the status panel.
 */
@Composable
fun StatusButton(status: SystemStatus, focused: Boolean, accent: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    if (retro) {
        RetroButton(onClick = onClick, modifier = modifier, focused = focused, height = 32.dp) { color ->
            if (status.charging) PixelIcon(BOLT, color, Modifier.padding(end = 6.dp).size(width = 10.dp, height = 14.dp))
            BatteryGlyph(
                percent = status.batteryPercent,
                color = color,
                fill = if (status.batteryLow()) RetroTheme.Tomato else color,
                modifier = Modifier.size(width = 30.dp, height = 18.dp),
            )
        }
    } else {
        val color = MaterialTheme.colorScheme.onSurface
        Row(
            modifier
                .height(40.dp)
                .clip(CircleShape)
                .border(3.dp, if (focused) accent else Color.Transparent, CircleShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (status.charging) BoltGlyph(color, Modifier.padding(end = 4.dp).size(width = 10.dp, height = 16.dp))
            BatteryGlyph(
                percent = status.batteryPercent,
                color = color,
                fill = if (status.batteryLow()) MaterialTheme.colorScheme.error else color,
                modifier = Modifier.size(width = 28.dp, height = 16.dp),
            )
        }
    }
}

/** The kinds of line in the status panel, in the order they are shown. */
internal enum class Line { BATTERY, VOLUME, BRIGHTNESS, WIFI, MOBILE, BLUETOOTH, AIRPLANE, DND, VPN, SETTINGS, NOTIFICATION_ACCESS, NOTIFICATION }

internal data class PanelLine(val kind: Line, val notification: PanelNotification? = null) {
    val key: String get() = notification?.key ?: kind.name
    val adjustable: Boolean get() = kind == Line.VOLUME || kind == Line.BRIGHTNESS
}

private fun panelLines(status: SystemStatus, notifications: List<PanelNotification>): List<PanelLine> = buildList {
    if (status.batteryPercent != null) add(PanelLine(Line.BATTERY))
    if (status.maxVolume > 0) add(PanelLine(Line.VOLUME))
    add(PanelLine(Line.BRIGHTNESS))
    add(PanelLine(Line.WIFI))
    if (status.mobile != null) add(PanelLine(Line.MOBILE))
    if (status.bluetoothOn != null) add(PanelLine(Line.BLUETOOTH))
    add(PanelLine(Line.AIRPLANE))
    add(PanelLine(Line.DND))
    if (status.vpn) add(PanelLine(Line.VPN))
    add(PanelLine(Line.SETTINGS))
    if (status.canReadNotifications) notifications.forEach { add(PanelLine(Line.NOTIFICATION, it)) }
    else add(PanelLine(Line.NOTIFICATION_ACCESS))
}

/** Brightness moves in sixteenths, volume in the device's own steps. */
private const val BRIGHTNESS_STEP = 16

/**
 * The status panel's D-pad: which line is selected and what the buttons do there. The screen holds
 * it and hands it the keys while the panel is open ([onKey]): up / down move, left / right set the
 * volume and brightness, A opens or switches what is selected, X clears a notification.
 */
@Stable
class StatusPanelState internal constructor(private val context: Context) {
    var selected by mutableIntStateOf(0)
        private set

    /** Goes up after every change, so the status is read again at once (see [rememberSystemStatus]). */
    var changes by mutableIntStateOf(0)
        private set

    internal var lines: List<PanelLine> = emptyList()
    internal var status: SystemStatus = SystemStatus()

    /** Back to the top, for the next time the panel opens. */
    fun reset() {
        selected = 0
    }

    /** A key press while the panel is open. [confirm]: it is the confirm button. */
    fun onKey(key: Key, confirm: Boolean): Boolean {
        val line = lines.getOrNull(selected.coerceIn(0, (lines.size - 1).coerceAtLeast(0)))
        when {
            key == Key.DirectionUp -> move(-1)
            key == Key.DirectionDown -> move(1)
            key == Key.DirectionLeft -> if (line != null && line.adjustable) adjust(line, -1) else Feedback.silent()
            key == Key.DirectionRight -> if (line != null && line.adjustable) adjust(line, 1) else Feedback.silent()
            key == Key.ButtonX -> line?.notification?.let { dismiss(it) } ?: Feedback.silent()
            confirm -> line?.let { activate(it) } ?: Feedback.silent()
            else -> Feedback.silent()
        }
        return true
    }

    private fun move(delta: Int) {
        val target = (selected + delta).coerceIn(0, (lines.size - 1).coerceAtLeast(0))
        if (target == selected) Feedback.play(Cue.BUMP) else selected = target
    }

    internal fun select(line: PanelLine) {
        selected = lines.indexOfFirst { it.key == line.key }.coerceAtLeast(0)
    }

    /** One step of volume or brightness. The current value is read from the system, so quick presses add up. */
    private fun adjust(line: PanelLine, direction: Int) {
        when (line.kind) {
            Line.VOLUME -> {
                val now = SystemControls.volume(context)
                val max = SystemControls.maxVolume(context)
                val next = (now + direction).coerceIn(0, max)
                if (next == now) { Feedback.play(Cue.BUMP); return }
                SystemControls.setVolume(context, next)
            }
            Line.BRIGHTNESS -> {
                if (!SystemControls.canSetBrightness(context)) { Feedback.silent(); return }
                val now = SystemControls.brightness(context)
                val next = ((now + direction * BRIGHTNESS_STEP) / BRIGHTNESS_STEP * BRIGHTNESS_STEP).coerceIn(1, 255)
                if (next == now) { Feedback.play(Cue.BUMP); return }
                SystemControls.setBrightness(context, next)
            }
            else -> return
        }
        changes++
    }

    /** A tap or drag on a level bar: [fraction] of the way along. */
    internal fun setLevel(line: PanelLine, fraction: Float) {
        val f = fraction.coerceIn(0f, 1f)
        when (line.kind) {
            Line.VOLUME -> SystemControls.setVolume(context, (f * SystemControls.maxVolume(context)).roundToInt())
            Line.BRIGHTNESS -> if (SystemControls.canSetBrightness(context)) {
                SystemControls.setBrightness(context, (f * 255).roundToInt())
            } else {
                SystemControls.open(context, SystemControls.writeSettingsAccess(context))
            }
            else -> return
        }
        changes++
    }

    internal fun activate(line: PanelLine) {
        val intent = when (line.kind) {
            Line.BATTERY -> SystemControls.battery()
            Line.VOLUME -> null
            Line.BRIGHTNESS -> if (status.canSetBrightness) null else SystemControls.writeSettingsAccess(context)
            Line.WIFI -> SystemControls.wifi()
            Line.MOBILE -> SystemControls.internet()
            Line.BLUETOOTH -> SystemControls.bluetooth()
            Line.AIRPLANE -> SystemControls.airplaneMode()
            Line.DND -> if (status.canSetDoNotDisturb) {
                val on = !status.doNotDisturb
                SystemControls.setDoNotDisturb(context, on)
                Feedback.play(if (on) Cue.TOGGLE_ON else Cue.TOGGLE_OFF)
                changes++
                return
            } else {
                SystemControls.dndAccess()
            }
            Line.VPN -> Intent(Settings.ACTION_VPN_SETTINGS)
            Line.SETTINGS -> SystemControls.androidSettings()
            Line.NOTIFICATION_ACCESS -> SystemControls.notificationAccess(context)
            Line.NOTIFICATION -> {
                val notification = line.notification ?: return
                if (!SunsetNotifications.open(context, notification)) Feedback.play(Cue.ERROR)
                return
            }
        }
        if (intent == null) {
            Feedback.silent()
            return
        }
        Feedback.play(Cue.OPEN)
        if (!SystemControls.open(context, intent)) Feedback.play(Cue.ERROR)
    }

    internal fun dismiss(notification: PanelNotification) {
        if (!notification.clearable) {
            Feedback.play(Cue.BUMP)
            return
        }
        Feedback.play(Cue.CLOSE)
        SunsetNotifications.dismiss(notification)
    }
}

@Composable
fun rememberStatusPanelState(): StatusPanelState {
    val context = LocalContext.current.applicationContext
    return remember(context) { StatusPanelState(context) }
}

/**
 * Everything the status bar showed, and what its quick settings change: the time and date, battery,
 * volume and brightness, Wi-Fi, mobile network, Bluetooth, airplane mode, Do not disturb, VPN while
 * it is on, Android's settings, and the notifications (once the user allows Sunset to read them).
 *
 * The D-pad goes through [state]. Lines that Android doesn't let an app switch (Wi-Fi, Bluetooth,
 * airplane mode) open Android's own panel or page for them.
 */
@Composable
fun StatusPanel(state: StatusPanelState, status: SystemStatus, swapAB: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    val notifications by SunsetNotifications.notifications.collectAsStateWithLifecycle()
    val lines = remember(status, notifications) { panelLines(status, notifications) }
    SideEffect {
        state.lines = lines
        state.status = status
    }
    val selected = state.selected.coerceIn(0, lines.lastIndex)
    val selectedLine = lines.getOrNull(selected)
    // The notifications have a heading of their own, one place before the first of them in the list.
    val firstNotification = lines.indexOfFirst { it.kind == Line.NOTIFICATION || it.kind == Line.NOTIFICATION_ACCESS }
    fun listIndex(lineIndex: Int) = if (firstNotification in 0..lineIndex) lineIndex + 1 else lineIndex
    val listState = rememberLazyListState()
    // The lines come in as a wave when the panel opens.
    val entrance = rememberEntrance()
    // Keep the selected line in view.
    LaunchedEffect(selected, lines.size) {
        val info = listState.layoutInfo
        val target = listIndex(selected)
        val item = info.visibleItemsInfo.firstOrNull { it.index == target }
        when {
            item == null || item.offset < info.viewportStartOffset -> listState.animateScrollToItem(target)
            item.offset + item.size > info.viewportEndOffset ->
                listState.animateScrollBy((item.offset + item.size - info.viewportEndOffset).toFloat())
        }
    }

    val body: @Composable () -> Unit = {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Column(Modifier.padding(horizontal = 8.dp)) { Clock() }
            LazyColumn(
                state = listState,
                modifier = Modifier.padding(top = 10.dp).weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) { rising(entrance) {
                lines.forEachIndexed { index, line ->
                    if (index == firstNotification) {
                        item(key = "heading") { PanelHeading(if (line.kind == Line.NOTIFICATION) "Notifications (${notifications.size})" else "Notifications") }
                    }
                    item(key = line.key) {
                        PanelLineRow(
                            line = line,
                            status = status,
                            selected = index == selected,
                            onClick = {
                                state.select(line)
                                state.activate(line)
                            },
                            onLevel = { state.select(line); state.setLevel(line, it) },
                            onDismiss = { line.notification?.let { state.select(line); state.dismiss(it) } },
                        )
                    }
                }
                if (status.canReadNotifications && notifications.isEmpty()) {
                    item(key = "none") {
                        Text(
                            "None right now",
                            style = MaterialTheme.typography.bodyMedium,
                            color = softColor(),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            } }
            // What the buttons do on the selected line; the Close one can be tapped too.
            Row(
                Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val confirmKey = if (swapAB) "B" else "A"
                when {
                    selectedLine == null -> {}
                    selectedLine.kind == Line.VOLUME || (selectedLine.kind == Line.BRIGHTNESS && status.canSetBrightness) ->
                        Hint(listOf("Left", "Right"), "Adjust")
                    selectedLine.kind == Line.DND && status.canSetDoNotDisturb ->
                        Hint(listOf(confirmKey), if (status.doNotDisturb) "Turn off" else "Turn on")
                    selectedLine.kind == Line.NOTIFICATION -> {
                        Hint(listOf(confirmKey), "Open")
                        if (selectedLine.notification?.clearable == true) Hint(listOf("X"), "Clear")
                    }
                    selectedLine.kind == Line.BRIGHTNESS || selectedLine.kind == Line.DND || selectedLine.kind == Line.NOTIFICATION_ACCESS ->
                        Hint(listOf(confirmKey), "Allow")
                    else -> Hint(listOf(confirmKey), "Open")
                }
                Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClose).padding(vertical = 4.dp, horizontal = 2.dp)) {
                    Hint(listOf(if (swapAB) "A" else "B"), "Close")
                }
            }
        }
    }
    if (retro) {
        RetroWindow(title = "Status", onClose = onClose, modifier = modifier.width(PANEL_WIDTH)) { body() }
    } else {
        Surface(
            modifier = modifier.width(PANEL_WIDTH),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
        ) { body() }
    }
}

private val PANEL_WIDTH = 480.dp

@Composable
private fun lowColor(): Color = if (LocalRetro.current) RetroTheme.Tomato else MaterialTheme.colorScheme.error

@Composable
private fun strongColor(): Color = if (LocalRetro.current) RetroTheme.Deep else MaterialTheme.colorScheme.onSurface

@Composable
private fun softColor(): Color = if (LocalRetro.current) RetroTheme.DeepSoft else MaterialTheme.colorScheme.onSurfaceVariant

@Composable
private fun PanelHeading(text: String) {
    Text(
        text,
        style = if (LocalRetro.current) RetroTheme.label(9) else MaterialTheme.typography.labelLarge,
        color = softColor(),
        maxLines = 1,
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
    )
}

/**
 * One line of the panel, highlighted while [selected] (Retro: a marigold bar with a blinking arrow,
 * like the menus). Tapping it does what A does.
 */
@Composable
private fun PanelLineRow(
    line: PanelLine,
    status: SystemStatus,
    selected: Boolean,
    onClick: () -> Unit,
    onLevel: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val retro = LocalRetro.current
    val blink = rememberBlink()
    val shape = if (retro) RectangleShape else RoundedCornerShape(12.dp)
    val highlight = if (retro) RetroTheme.Marigold else MaterialTheme.colorScheme.secondaryContainer
    val strong = if (selected && retro) RetroTheme.Ink else strongColor()
    val soft = if (selected && retro) RetroTheme.Ink else softColor()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) highlight else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 4.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Room for the arrow on every line, so the labels line up.
        Box(Modifier.size(width = 14.dp, height = 18.dp), contentAlignment = Alignment.Center) {
            if (retro && selected && blink) PixelIcon(PixelIcons.ArrowRight, RetroTheme.Ink, Modifier.size(width = 7.dp, height = 12.dp))
        }
        val notification = line.notification
        if (notification != null) {
            NotificationLine(notification, strong, soft, onDismiss, Modifier.padding(start = 6.dp).weight(1f))
            return@Row
        }
        Text(label(line.kind), style = MaterialTheme.typography.titleSmall, color = soft, maxLines = 1, modifier = Modifier.padding(start = 6.dp).width(132.dp))
        Box(Modifier.width(34.dp), contentAlignment = Alignment.CenterStart) { LineGlyph(line.kind, status, strong) }
        when {
            line.kind == Line.VOLUME -> LevelLine(status.volume.toFloat() / status.maxVolume.coerceAtLeast(1), strong, onLevel, Modifier.weight(1f))
            line.kind == Line.BRIGHTNESS && status.canSetBrightness ->
                LevelLine(status.brightness / 255f, strong, onLevel, Modifier.weight(1f))
            else -> Text(value(line.kind, status), style = MaterialTheme.typography.titleSmall, color = strong, maxLines = 1, modifier = Modifier.weight(1f))
        }
    }
}

private fun label(kind: Line): String = when (kind) {
    Line.BATTERY -> "Battery"
    Line.VOLUME -> "Volume"
    Line.BRIGHTNESS -> "Brightness"
    Line.WIFI -> "Wi-Fi"
    Line.MOBILE -> "Mobile"
    Line.BLUETOOTH -> "Bluetooth"
    Line.AIRPLANE -> "Airplane mode"
    Line.DND -> "Do not disturb"
    Line.VPN -> "VPN"
    Line.SETTINGS -> "Android"
    Line.NOTIFICATION_ACCESS -> "Show them here"
    Line.NOTIFICATION -> ""
}

private fun value(kind: Line, status: SystemStatus): String = when (kind) {
    Line.BATTERY -> buildString {
        append("${status.batteryPercent ?: 0}%")
        when {
            status.full -> append(", full")
            status.charging -> append(", charging")
        }
        if (status.batterySaver) append(", saver on")
    }
    Line.VOLUME -> ""
    Line.BRIGHTNESS -> "Allow Sunset to change it"
    Line.WIFI -> when (status.wifi) {
        WifiState.OFF -> "Off"
        WifiState.DISCONNECTED -> "On, not connected"
        WifiState.CONNECTED -> if (status.internet) "Connected" else "Connected, no internet"
    }
    Line.MOBILE -> {
        val mobile = status.mobile
        when {
            mobile == null -> ""
            status.airplaneMode -> "Off"
            !mobile.simReady -> "No SIM"
            mobile.operator == null -> "No service"
            mobile.inUse && !status.internet -> "${mobile.operator}, no internet"
            mobile.inUse -> "${mobile.operator}, data in use"
            else -> mobile.operator
        }
    }
    Line.BLUETOOTH -> if (status.bluetoothOn == true) "On" else "Off"
    Line.AIRPLANE -> if (status.airplaneMode) "On" else "Off"
    Line.DND -> when {
        status.doNotDisturb -> "On"
        status.canSetDoNotDisturb -> "Off"
        else -> "Off. Allow Sunset to switch it"
    }
    Line.VPN -> "Connected"
    Line.SETTINGS -> "All settings"
    Line.NOTIFICATION_ACCESS -> "Allow Sunset to read them"
    Line.NOTIFICATION -> ""
}

/** The small picture in front of a line's value. */
@Composable
private fun LineGlyph(kind: Line, status: SystemStatus, color: Color) {
    when (kind) {
        Line.BATTERY -> BatteryGlyph(
            percent = status.batteryPercent,
            color = color,
            fill = if (status.batteryLow()) lowColor() else color,
            modifier = Modifier.size(width = 26.dp, height = 15.dp),
        )
        Line.WIFI -> SignalBars(if (status.wifi == WifiState.CONNECTED) status.wifiLevel else 0, color, Modifier.size(width = 22.dp, height = 16.dp))
        Line.MOBILE -> SignalBars(status.mobile?.level ?: 0, color, Modifier.size(width = 22.dp, height = 16.dp))
        Line.VOLUME -> PixelIcon(SPEAKER, color, Modifier.size(width = 20.dp, height = 14.dp))
        Line.BRIGHTNESS -> PixelIcon(SUN, color, Modifier.size(18.dp))
        else -> {}
    }
}

private val SPEAKER = PixelArt(
    "...#......",
    "..##...#..",
    "####.#..#.",
    "####..#.#.",
    "####.#..#.",
    "..##...#..",
    "...#......",
)

private val SUN = PixelArt(
    "....#....",
    ".#.....#.",
    "...###...",
    "..#####..",
    "#.#####.#",
    "..#####..",
    "...###...",
    ".#.....#.",
    "....#....",
)

/** A level (volume, brightness) as a bar, with its percentage. Tap or drag along the bar to set it. */
@Composable
private fun LevelLine(fraction: Float, color: Color, onSet: (Float) -> Unit, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    val f = fraction.coerceIn(0f, 1f)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(
            Modifier
                .weight(1f)
                .height(16.dp)
                .pointerInput(Unit) { detectTapGestures { onSet(it.x / size.width) } }
                .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onSet(change.position.x / size.width) } },
        ) {
            if (retro) {
                // Sixteen pixel segments, like an old stereo's level meter.
                val segments = 16
                val gap = 2.dp.toPx().roundToInt().toFloat()
                val w = floor((size.width - gap * (segments - 1)) / segments)
                val lit = ceil(f * segments - 0.001f).toInt()
                for (i in 0 until segments) {
                    drawRect(
                        if (i < lit) color else color.copy(alpha = 0.2f),
                        Offset(i * (w + gap), 0f),
                        Size(w, size.height),
                    )
                }
            } else {
                val h = size.height * 0.4f
                val top = (size.height - h) / 2f
                drawRoundRect(color.copy(alpha = 0.2f), Offset(0f, top), Size(size.width, h), CornerRadius(h / 2f))
                drawRoundRect(color, Offset(0f, top), Size(size.width * f, h), CornerRadius(h / 2f))
                drawCircle(color, radius = size.height / 2.2f, center = Offset((size.width * f).coerceIn(size.height / 2f, size.width - size.height / 2f), size.height / 2f))
            }
        }
        Text(
            "${(f * 100).roundToInt()}%",
            style = MaterialTheme.typography.titleSmall,
            color = color,
            maxLines = 1,
            textAlign = TextAlign.End,
            modifier = Modifier.width(52.dp),
        )
    }
}

/** A notification: its app and when, the title, one line of its text, and a cross to clear it. */
@Composable
private fun NotificationLine(notification: PanelNotification, strong: Color, soft: Color, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val ago = DateUtils.getRelativeTimeSpanString(notification.postedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            Text("${notification.app} · $ago", style = MaterialTheme.typography.labelMedium, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(notification.title, style = MaterialTheme.typography.titleSmall, color = strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (notification.text.isNotEmpty()) {
                Text(notification.text, style = MaterialTheme.typography.bodyMedium, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (notification.clearable) {
            Box(
                Modifier.padding(start = 8.dp).size(32.dp).clip(CircleShape).clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                PixelIcon(PixelIcons.Cross, soft, Modifier.size(10.dp))
            }
        }
    }
}

/** The time (12 or 24 hours, as set in Android) and the date, ticking every second. */
@Composable
private fun Clock() {
    val context = LocalContext.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000L - value % 1_000L)
        }
    }
    val locale = Locale.getDefault()
    val hours24 = DateFormat.is24HourFormat(context)
    val time = DateFormat.format(DateFormat.getBestDateTimePattern(locale, if (hours24) "Hm" else "hm"), now).toString()
    val date = DateFormat.format(DateFormat.getBestDateTimePattern(locale, "EEEEMMMMd"), now).toString()
    val retro = LocalRetro.current
    Text(
        time,
        style = MaterialTheme.typography.displaySmall,
        color = if (retro) RetroTheme.Deep else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
    )
    Text(
        date,
        style = MaterialTheme.typography.titleMedium,
        color = if (retro) RetroTheme.DeepSoft else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.padding(top = 2.dp),
    )
}

/**
 * A battery: an outline with a nub, filled from the left as far as [percent] (outline only when it
 * is unknown). Retro draws it in whole pixels.
 */
@Composable
private fun BatteryGlyph(percent: Int?, color: Color, fill: Color, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    Canvas(modifier) {
        if (retro) {
            // 15 x 9 cells: the body is 14 wide with a one-cell edge, the nub three cells tall.
            val cell = floor(min(size.width / 15f, size.height / 9f)).coerceAtLeast(1f)
            val left = ((size.width - cell * 15f) / 2f).toInt().toFloat()
            val top = ((size.height - cell * 9f) / 2f).toInt().toFloat()
            fun cells(x: Int, y: Int, w: Int, h: Int, c: Color) =
                drawRect(c, Offset(left + x * cell, top + y * cell), Size(w * cell, h * cell))
            cells(0, 0, 14, 1, color)
            cells(0, 8, 14, 1, color)
            cells(0, 1, 1, 7, color)
            cells(13, 1, 1, 7, color)
            cells(14, 3, 1, 3, color)
            if (percent != null && percent > 0) cells(2, 2, ceil(percent / 10f).toInt().coerceIn(1, 10), 5, fill)
        } else {
            val stroke = size.height * 0.11f
            val nub = size.width * 0.08f
            val body = Size(size.width - nub - stroke / 2f, size.height - stroke)
            drawRoundRect(color, Offset(stroke / 2f, stroke / 2f), body, CornerRadius(stroke * 1.6f), style = Stroke(stroke))
            drawRoundRect(
                color,
                Offset(size.width - nub, size.height * 0.32f),
                Size(nub, size.height * 0.36f),
                CornerRadius(nub / 2f),
            )
            if (percent != null && percent > 0) {
                val inset = stroke * 2f
                val inner = Size(body.width - inset * 2f + stroke, body.height - inset * 2f + stroke)
                drawRoundRect(fill, Offset(inset, inset), Size(inner.width * percent / 100f, inner.height), CornerRadius(stroke * 0.6f))
            }
        }
    }
}

/** Four bars, the first [level] of them (0-4) solid and the rest faint. */
@Composable
private fun SignalBars(level: Int, color: Color, modifier: Modifier = Modifier) {
    val retro = LocalRetro.current
    Canvas(modifier) {
        val faint = color.copy(alpha = 0.25f)
        if (retro) {
            // 11 x 8 cells: bars two cells wide with one between, 2, 4, 6 and 8 tall.
            val cell = floor(min(size.width / 11f, size.height / 8f)).coerceAtLeast(1f)
            val left = ((size.width - cell * 11f) / 2f).toInt().toFloat()
            val top = ((size.height - cell * 8f) / 2f).toInt().toFloat()
            for (i in 0 until 4) {
                val h = (i + 1) * 2
                drawRect(
                    if (i < level) color else faint,
                    Offset(left + i * 3 * cell, top + (8 - h) * cell),
                    Size(2 * cell, h * cell),
                )
            }
        } else {
            drawBars(level, color, faint)
        }
    }
}

private fun DrawScope.drawBars(level: Int, color: Color, faint: Color) {
    val gap = size.width * 0.1f
    val w = (size.width - gap * 3f) / 4f
    for (i in 0 until 4) {
        val h = size.height * (i + 1) / 4f
        drawRoundRect(
            if (i < level) color else faint,
            Offset(i * (w + gap), size.height - h),
            Size(w, h),
            CornerRadius(w * 0.3f),
        )
    }
}

/** A lightning bolt, for the Modern theme's charging battery. */
@Composable
private fun BoltGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bolt = Path().apply {
            moveTo(w * 0.62f, 0f)
            lineTo(w * 0.08f, h * 0.58f)
            lineTo(w * 0.46f, h * 0.58f)
            lineTo(w * 0.34f, h)
            lineTo(w * 0.92f, h * 0.40f)
            lineTo(w * 0.54f, h * 0.40f)
            close()
        }
        drawPath(bolt, color)
    }
}
