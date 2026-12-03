@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.sade.launcher

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

fun parseColor(hex: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

private val Config.bg get() = parseColor(background, Color.Black)
private val Config.fg get() = parseColor(foreground, Color.White)
private val Config.family get() = when (font) {
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}
private val Config.fontWeight get() = when (weight) {
    "light" -> FontWeight.Light
    "bold" -> FontWeight.Bold
    else -> FontWeight.Normal
}
private val Config.horizontal get() = when (alignment) {
    "left" -> Arrangement.Start
    "right" -> Arrangement.End
    else -> Arrangement.Center
}
private val Config.align get() = when (alignment) {
    "left" -> TextAlign.Start
    "right" -> TextAlign.End
    else -> TextAlign.Center
}

@Composable
fun LauncherUi(
    config: Config, apps: List<AppEntry>, screen: Screen,
    navigate: (Screen) -> Unit, update: (Config) -> Unit,
    launch: (AppEntry) -> Unit, appInfo: (AppEntry) -> Unit, chooseHome: () -> Unit,
    widgets: WidgetController
) {
    var selected by remember { mutableStateOf<AppEntry?>(null) }
    // Settings use their own readable foreground, independent of home text color.
    val ink = if (config.bg.luminance() > 0.179f) Color.Black else Color.White
    val muted = androidx.compose.ui.graphics.lerp(config.bg, ink, 0.72f)
    val panel = androidx.compose.ui.graphics.lerp(config.bg, ink, 0.12f)
    val outline = androidx.compose.ui.graphics.lerp(config.bg, ink, 0.48f)
    val scheme = if (ink == Color.Black) lightColorScheme(
        primary = ink, onPrimary = config.bg, background = config.bg,
        surface = config.bg, onSurface = ink, onBackground = ink,
        secondary = ink, onSecondary = config.bg, secondaryContainer = panel,
        onSecondaryContainer = ink, surfaceVariant = panel, onSurfaceVariant = muted,
        outline = outline, outlineVariant = outline, surfaceContainer = panel,
        surfaceContainerHigh = panel, surfaceContainerHighest = panel
    ) else darkColorScheme(
        primary = ink, onPrimary = config.bg, background = config.bg,
        surface = config.bg, onSurface = ink, onBackground = ink,
        secondary = ink, onSecondary = config.bg, secondaryContainer = panel,
        onSecondaryContainer = ink, surfaceVariant = panel, onSurfaceVariant = muted,
        outline = outline, outlineVariant = outline, surfaceContainer = panel,
        surfaceContainerHigh = panel, surfaceContainerHighest = panel
    )
    MaterialTheme(colorScheme = scheme) {
        Surface(Modifier.fillMaxSize(), color = config.bg, contentColor = ink) {
            Box(Modifier.fillMaxSize().systemBarsPadding()) {
                when (screen) {
                    Screen.HOME -> Home(config, apps, { navigate(Screen.DRAWER) },
                        { navigate(Screen.SETTINGS) }, launch, { selected = it }, widgets,
                        { navigate(Screen.WIDGETS) })
                    Screen.DRAWER -> Drawer(config, apps, { navigate(Screen.HOME) },
                        { navigate(Screen.SETTINGS) }, launch, { selected = it })
                    Screen.SETTINGS -> SettingsPage(config, apps, update, chooseHome,
                        { navigate(Screen.HOME) }, { selected = it }, { navigate(Screen.WIDGETS) })
                    Screen.WIDGETS -> WidgetSettings(widgets, { navigate(Screen.SETTINGS) })
                }
            }
        }
        selected?.let { app ->
            AppOptions(config, app, update, { selected = null }, appInfo)
        }
    }
}

private fun shortcutLabel(value: String, c: Config, apps: List<AppEntry>): String = when (value) {
    "none" -> "Kapalı"
    "drawer" -> "Uygulamalar"
    "settings" -> "Ayarlar"
    "widgets" -> "Widget'lar"
    else -> apps.firstOrNull { "app:" + it.id == value }?.let { c.label(it.id, it.name) }
        ?: "Uygulama bulunamadı"
}

@Composable
private fun Home(c: Config, apps: List<AppEntry>, drawer: () -> Unit,
                 settings: () -> Unit, launch: (AppEntry) -> Unit, options: (AppEntry) -> Unit,
                 widgets: WidgetController, widgetSettings: () -> Unit) {
    val byId = remember(apps) { apps.associateBy { it.id } }
    val favorites = c.favorites.filterNot { it in c.hidden }.mapNotNull(byId::get)
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) { now = ZonedDateTime.now(); delay(1000) }
    }
    val context = LocalContext.current
    val perform by rememberUpdatedState<(String) -> Unit>({ action ->
        when (action) {
            "drawer" -> drawer()
            "settings" -> settings()
            "widgets" -> widgetSettings()
            "none" -> Unit
            else -> {
                val app = byId[action.removePrefix("app:")]
                if (app != null) launch(app)
                else android.widget.Toast.makeText(context, "Kısayol uygulaması bulunamadı",
                    android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    })
    // Orientation-aware recognizers let vertically scrollable content consume its own drags.
    // Use the newest settings even when pointer input is already running.
    val left by rememberUpdatedState(c.swipeLeft)
    val right by rememberUpdatedState(c.swipeRight)
    val openDrawer by rememberUpdatedState(drawer)
    val gesture = Modifier.pointerInput(Unit) {
        var distance = 0f
        detectHorizontalDragGestures(
            onDragStart = { distance = 0f },
            onHorizontalDrag = { change, amount -> change.consume(); distance += amount },
            onDragEnd = {
                if (distance < -70.dp.toPx()) perform(left)
                else if (distance > 70.dp.toPx()) perform(right)
            }
        )
    }.pointerInput(Unit) {
        var distance = 0f
        detectVerticalDragGestures(onDragStart = { distance = 0f },
            onVerticalDrag = { change, amount -> change.consume(); distance += amount },
            onDragEnd = { if (distance < -70.dp.toPx()) openDrawer() })
    }
    val clockAlign = when (c.clockAlignment) {
        "left" -> Alignment.Start
        "right" -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val clockTextAlign = when (c.clockAlignment) {
        "left" -> TextAlign.Start
        "right" -> TextAlign.End
        else -> TextAlign.Center
    }
    val top = widgets.entries.filter { it.above }
    val bottom = widgets.entries.filterNot { it.above }
    Column(Modifier.fillMaxSize().then(gesture).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        // Clock and date form a single quiet header, rather than competing with the widgets.
        Column(Modifier.fillMaxWidth().combinedClickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClick = {}, onLongClick = settings).padding(top = 30.dp, bottom = 20.dp),
            horizontalAlignment = clockAlign) {
            if (c.showDate) Text(now.format(DateTimeFormatter.ofPattern("d MMMM yyyy", TR)),
                fontFamily = c.family, color = c.fg.copy(alpha = 0.64f),
                fontSize = 15.sp, letterSpacing = 0.5.sp, textAlign = clockTextAlign)
            if (c.showClock) {
                Text(now.format(DateTimeFormatter.ofPattern(
                    if (c.clock24) "HH:mm" else "h:mm a", TR)),
                    color = c.fg, fontFamily = c.family, fontWeight = FontWeight.Light,
                    fontSize = c.clockSize.sp, lineHeight = (c.clockSize + 6).sp,
                    letterSpacing = (-1.5).sp, textAlign = clockTextAlign)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Keep widgets near the header/footer, and preserve a dedicated central favorites area.
            val widgetLimit = if (top.isNotEmpty() && bottom.isNotEmpty()) maxHeight * 0.32f
                else maxHeight * 0.55f
            Column(Modifier.fillMaxSize()) {
                if (top.isNotEmpty()) {
                    WidgetStack(widgets, top, c.roundWidgets, widgetLimit)
                    Spacer(Modifier.height(8.dp))
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (favorites.isEmpty()) {
                        Text("Favori eklemek için uygulamalara uzun bas",
                            color = c.fg.copy(alpha = 0.55f), textAlign = TextAlign.Center,
                            fontSize = 13.sp, modifier = Modifier.clickable(onClick = drawer).padding(12.dp))
                    } else {
                        LazyColumn(Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(c.spacing.dp)) {
                            items(favorites, key = { it.id }) { app ->
                                AppRow(c, app, c.horizontal, { launch(app) }, { options(app) })
                            }
                        }
                    }
                }
                if (bottom.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    WidgetStack(widgets, bottom, c.roundWidgets, widgetLimit)
                }
            }
        }
        if (c.showGestureHints) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("‹ " + shortcutLabel(c.swipeLeft, c, apps),
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = 10.sp, color = c.fg.copy(alpha = 0.48f))
                Text(shortcutLabel(c.swipeRight, c, apps) + " ›",
                    modifier = Modifier.weight(1f), textAlign = TextAlign.End,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontSize = 10.sp, color = c.fg.copy(alpha = 0.48f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = drawer,
                modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(c.fg.copy(alpha = 0.08f))) {
                Text("⌕   Ara", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Normal)
            }
            Spacer(Modifier.width(10.dp))
            TextButton(onClick = settings, modifier = Modifier.size(48.dp)) {
                Text("⚙", color = c.fg.copy(alpha = 0.7f), fontSize = 21.sp)
            }
        }
    }
}

@Composable
private fun WidgetStack(controller: WidgetController, entries: List<WidgetEntry>,
                        rounded: Boolean, limit: androidx.compose.ui.unit.Dp) {
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = limit),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(entries, key = { it.id }) { entry ->
            Box(Modifier.fillMaxWidth().then(
                if (rounded) Modifier.clip(RoundedCornerShape(18.dp)) else Modifier)) {
                HostedWidget(controller, entry)
            }
        }
    }
}

@Composable
private fun AppRow(c: Config, app: AppEntry, arrangement: Arrangement.Horizontal,
                   click: () -> Unit, longClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = click, onLongClick = longClick)
        .heightIn(min = 44.dp).padding(vertical = 5.dp, horizontal = 3.dp),
        horizontalArrangement = arrangement, verticalAlignment = Alignment.CenterVertically) {
        if (c.showIcons) {
            val context = LocalContext.current
            val icon = remember(app.component) {
                runCatching { context.packageManager.getActivityIcon(app.component)
                    .toBitmap(64, 64).asImageBitmap() }.getOrNull()
            }
            if (icon != null) {
                Image(icon, contentDescription = null, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
            }
        }
        Text(c.label(app.id, app.name), color = c.fg, fontSize = c.size.sp,
            fontWeight = c.fontWeight, fontFamily = c.family,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private data class DrawerLine(val title: String, val app: AppEntry? = null)

@Composable
private fun Drawer(c: Config, apps: List<AppEntry>, back: () -> Unit, settings: () -> Unit,
                   launch: (AppEntry) -> Unit, options: (AppEntry) -> Unit) {
    var query by remember { mutableStateOf("") }
    val lines = remember(apps, c.aliases, c.hidden, query) {
        val sorted = apps.filter { it.id !in c.hidden &&
            (matches(c.label(it.id, it.name), query) || matches(it.name, query)) }
            .sortedWith(compareBy(alphabetComparator()) { c.label(it.id, it.name) })
        sorted.groupBy { groupOf(c.label(it.id, it.name)) }.flatMap { (letter, entries) ->
            listOf(DrawerLine(letter)) + entries.map { DrawerLine(letter, it) }
        }
    }
    val index = remember(lines) { lines.mapIndexedNotNull { i, line ->
        if (line.app == null) line.title to i else null
    } }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(query) { if (lines.isNotEmpty()) state.scrollToItem(0) }
    Column(Modifier.fillMaxSize().imePadding().padding(top = 12.dp, start = 24.dp, end = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text("‹", fontSize = 24.sp) }
            OutlinedTextField(value = query, onValueChange = { query = it },
                modifier = Modifier.weight(1f), singleLine = true,
                shape = RoundedCornerShape(40.dp), placeholder = { Text("Ara") },
                trailingIcon = if (query.isNotEmpty()) {
                    { TextButton(onClick = { query = "" }) { Text("×") } }
                } else null)
            TextButton(onClick = settings) { Text("⚙", fontSize = 20.sp) }
        }
        Spacer(Modifier.height(20.dp))
        if (lines.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Uygulama bulunamadı", color = c.fg.copy(alpha = 0.7f))
        } else Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), state = state,
                contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(lines, key = { _, line -> line.app?.id ?: "header:" + line.title }) { _, line ->
                    if (line.app == null) Text(line.title, color = c.fg.copy(alpha = 0.44f),
                        fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 22.dp, bottom = 8.dp, start = 3.dp))
                    else AppRow(c, line.app, Arrangement.Start,
                        { launch(line.app) }, { options(line.app) })
                }
            }
            Column(Modifier.width(30.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                index.forEach { (letter, position) ->
                    Text(letter, fontSize = 11.sp, color = c.fg.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                            .clickable { scope.launch { state.scrollToItem(position) } }
                            .padding(vertical = 3.dp))
                }
            }
        }
    }
}

@Composable
private fun AppOptions(c: Config, app: AppEntry, update: (Config) -> Unit,
                       close: () -> Unit, info: (AppEntry) -> Unit) {
    var name by remember(app.id) { mutableStateOf(c.aliases[app.id] ?: app.name) }
    val favorite = app.id in c.favorites
    AlertDialog(onDismissRequest = close, title = { Text(app.name) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(80) },
                    label = { Text("Görünen isim") }, singleLine = true)
                TextButton(onClick = { name = app.name }) { Text("Orijinal isme dön") }
                if (app.id !in c.hidden) {
                    OutlinedButton(onClick = { update(c.toggleFavorite(app.id)); close() },
                        modifier = Modifier.fillMaxWidth()) {
                        Text(if (favorite) "Favoriden çıkar" else "Favoriye ekle")
                    }
                }
                if (favorite) {
                    val pos = c.favorites.indexOf(app.id)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { update(c.move(app.id, -1)) },
                            enabled = pos > 0, modifier = Modifier.weight(1f)) { Text("↑ Yukarı") }
                        OutlinedButton(onClick = { update(c.move(app.id, 1)) },
                            enabled = pos < c.favorites.lastIndex, modifier = Modifier.weight(1f)) { Text("↓ Aşağı") }
                    }
                }
                OutlinedButton(onClick = { update(c.toggleHidden(app.id)); close() },
                    modifier = Modifier.fillMaxWidth()) {
                    Text(if (app.id in c.hidden) "Gizlemeyi kaldır" else "Uygulamayı gizle")
                }
                TextButton(onClick = { close(); info(app) }) { Text("Sistem uygulama bilgisi") }
            }
        },
        confirmButton = { TextButton(onClick = {
            val value = name.trim()
            update(c.copy(aliases = if (value.isBlank() || value == app.name) c.aliases - app.id
                else c.aliases + (app.id to value)))
            close()
        }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = close) { Text("Kapat") } })
}

@Composable
private fun SettingsPage(c: Config, apps: List<AppEntry>, update: (Config) -> Unit,
                         chooseHome: () -> Unit, back: () -> Unit, options: (AppEntry) -> Unit,
                         openWidgets: () -> Unit) {
    var reset by remember { mutableStateOf(false) }
    var gesturePicker by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text("‹", fontSize = 24.sp) }
            Text("Özelleştir", fontSize = 24.sp, fontWeight = FontWeight.Medium)
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp)) {
            item {
                Button(onClick = chooseHome, modifier = Modifier.fillMaxWidth()) {
                    Text("Varsayılan ana ekran olarak seç")
                }
            }
            item {
                OutlinedButton(onClick = openWidgets, modifier = Modifier.fillMaxWidth()) {
                    Text("Widget ekle ve düzenle")
                }
            }
            item { Heading("Kaydırma kısayolları") }
            item {
                ShortcutRow("Sola kaydır", shortcutLabel(c.swipeLeft, c, apps)) { gesturePicker = "left" }
                HorizontalDivider()
                ShortcutRow("Sağa kaydır", shortcutLabel(c.swipeRight, c, apps)) { gesturePicker = "right" }
            }
            item { Toggle("Kısayol ipuçlarını göster", c.showGestureHints) { update(c.copy(showGestureHints = it)) } }
            item { HorizontalDivider(); Heading("Görünüm") }
            item { Toggle("Widget köşelerini yuvarlat", c.roundWidgets) { update(c.copy(roundWidgets = it)) } }
            item {
                ColorSetting("Arka plan", c.background,
                    listOf("#000000", "#181818", "#192C26", "#142237", "#F2EEE5")) { color ->
                    update(c.copy(background = color, foreground =
                        if (parseColor(color, Color.Black).luminance() > 0.5f) "#111111" else "#FFFFFF"))
                }
            }
            item {
                ColorSetting("Yazı rengi", c.foreground,
                    listOf("#FFFFFF", "#999999", "#94B9A4", "#E6C58B", "#111111")) {
                    update(c.copy(foreground = it))
                }
            }
            item { Choice("Yazı tipi", c.font, listOf("sans" to "Sade", "serif" to "Serif", "mono" to "Mono")) { update(c.copy(font = it)) } }
            item { Choice("Kalınlık", c.weight, listOf("light" to "İnce", "normal" to "Normal", "bold" to "Kalın")) { update(c.copy(weight = it)) } }
            item { Choice("Hizalama", c.alignment, listOf("left" to "Sol", "center" to "Orta", "right" to "Sağ")) { update(c.copy(alignment = it)) } }
            item { NumberSetting("Yazı boyutu", c.size, 12..34, "sp") { update(c.copy(size = it)) } }
            item { NumberSetting("Uygulama aralığı", c.spacing, 2..36, "dp") { update(c.copy(spacing = it)) } }
            item { Toggle("Uygulama simgeleri", c.showIcons) { update(c.copy(showIcons = it)) } }
            item { Toggle("Durum çubuğu", c.showStatus) { update(c.copy(showStatus = it)) } }
            item { HorizontalDivider(); Heading("Saat ve tarih") }
            item { Choice("Saat hizalaması", c.clockAlignment, listOf("left" to "Sol", "center" to "Orta", "right" to "Sağ")) { update(c.copy(clockAlignment = it)) } }
            item { Toggle("Saati göster", c.showClock) { update(c.copy(showClock = it)) } }
            item { Toggle("Tarihi göster", c.showDate) { update(c.copy(showDate = it)) } }
            item { Toggle("24 saat biçimi", c.clock24) { update(c.copy(clock24 = it)) } }
            item { NumberSetting("Saat boyutu", c.clockSize, 24..76, "sp") { update(c.copy(clockSize = it)) } }
            item { HorizontalDivider(); Heading("Favoriler") }
            item { Text("Sıralama ve isim için dokun. Yeni favoriler uygulama menüsünden eklenir.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp) }
            items(c.favorites.mapNotNull { id -> apps.firstOrNull { it.id == id } }, key = { "fav:" + it.id }) { app ->
                TextButton(onClick = { options(app) }, modifier = Modifier.fillMaxWidth()) {
                    Text(c.label(app.id, app.name))
                }
            }
            item { HorizontalDivider(); Heading("Gizli uygulamalar") }
            if (c.hidden.isEmpty()) item { Text("Gizli uygulama yok", fontSize = 13.sp) }
            items(apps.filter { it.id in c.hidden }, key = { "hidden:" + it.id }) { app ->
                TextButton(onClick = { update(c.toggleHidden(app.id)) }) {
                    Text("Göster: " + c.label(app.id, app.name))
                }
            }
            item {
                HorizontalDivider()
                OutlinedButton(onClick = { reset = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Görünümü sıfırla")
                }
            }
        }
    }
    gesturePicker?.let { direction ->
        ShortcutPicker(c, apps, direction, { gesturePicker = null }) { value ->
            update(if (direction == "left") c.copy(swipeLeft = value) else c.copy(swipeRight = value))
            gesturePicker = null
        }
    }
    if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text("Görünüm sıfırlansın mı?") },
        text = { Text("Favoriler, gizlenen uygulamalar ve özel isimler korunur.") },
        confirmButton = { TextButton(onClick = {
            update(Config(favorites = c.favorites, hidden = c.hidden, aliases = c.aliases,
                swipeLeft = c.swipeLeft, swipeRight = c.swipeRight, showGestureHints = c.showGestureHints)); reset = false
        }) { Text("Sıfırla") } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text("Vazgeç") } })
}

@Composable
private fun ShortcutRow(label: String, current: String, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click).padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 16.sp)
            Text(current, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›", fontSize = 23.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ShortcutPicker(c: Config, apps: List<AppEntry>, direction: String,
                           dismiss: () -> Unit, choose: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val selected = if (direction == "left") c.swipeLeft else c.swipeRight
    val actions = listOf("none", "drawer", "settings", "widgets")
    val entries = apps.filter { it.id !in c.hidden &&
        (matches(c.label(it.id, it.name), query) || matches(it.name, query)) }
        .sortedWith(compareBy(alphabetComparator()) { c.label(it.id, it.name) })
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(if (direction == "left") "Sola kaydır" else "Sağa kaydır") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Uygulama veya işlem ara") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(actions.filter { matches(shortcutLabel(it, c, apps), query) }, key = { it }) { action ->
                        ShortcutChoice(shortcutLabel(action, c, apps), selected == action) { choose(action) }
                    }
                    items(entries, key = { "app:" + it.id }) { app ->
                        ShortcutChoice(c.label(app.id, app.name), selected == "app:" + app.id) {
                            choose("app:" + app.id)
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = dismiss) { Text("Kapat") } })
}

@Composable
private fun ShortcutChoice(label: String, selected: Boolean, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = choose).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Heading(text: String) { Text(text, fontSize = 20.sp, fontWeight = FontWeight.Medium) }

@Composable
private fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = change)
    }
}

@Composable
private fun NumberSetting(label: String, value: Int, range: IntRange, unit: String, change: (Int) -> Unit) {
    Column {
        Row { Text(label, modifier = Modifier.weight(1f)); Text(value.toString() + " " + unit) }
        Slider(value = value.toFloat(), onValueChange = { change(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat())
    }
}

@Composable
private fun Choice(label: String, selected: String, values: List<Pair<String, String>>, change: (String) -> Unit) {
    Column {
        Text(label)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEach { (key, title) ->
                FilterChip(selected = selected == key, onClick = { change(key) }, label = { Text(title) })
            }
        }
    }
}

@Composable
private fun ColorSetting(label: String, value: String, colors: List<String>, change: (String) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    var hex by remember(value) { mutableStateOf(value) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f))
            TextButton(onClick = { hex = value; custom = true }) { Text(value) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            colors.forEach { color ->
                Box(Modifier.size(34.dp).background(parseColor(color, Color.Black), CircleShape)
                    .border(if (color.equals(value, true)) 3.dp else 1.dp,
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), CircleShape)
                    .clickable { change(color) })
            }
        }
    }
    if (custom) {
        val valid = Regex("^#[0-9a-fA-F]{6}$").matches(hex)
        AlertDialog(onDismissRequest = { custom = false }, title = { Text(label) },
            text = { OutlinedTextField(hex, { hex = it.take(7) }, singleLine = true,
                label = { Text("#RRGGBB") }, isError = !valid) },
            confirmButton = { TextButton(enabled = valid, onClick = {
                change(hex.uppercase()); custom = false
            }) { Text("Uygula") } },
            dismissButton = { TextButton(onClick = { custom = false }) { Text("İptal") } })
    }
}
