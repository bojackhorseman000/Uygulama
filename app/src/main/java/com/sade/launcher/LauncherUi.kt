@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.sade.launcher

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
                        { navigate(Screen.SETTINGS) }, launch, { selected = it }, widgets)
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

@Composable
private fun Home(c: Config, apps: List<AppEntry>, drawer: () -> Unit,
                 settings: () -> Unit, launch: (AppEntry) -> Unit, options: (AppEntry) -> Unit,
                 widgets: WidgetController) {
    val byId = remember(apps) { apps.associateBy { it.id } }
    val favorites = c.favorites.filterNot { it in c.hidden }.mapNotNull(byId::get)
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) { now = ZonedDateTime.now(); delay(1000) }
    }
    val gesture = Modifier.pointerInput(Unit) {
        var distance = 0f
        detectVerticalDragGestures(onDragStart = { distance = 0f },
            onVerticalDrag = { change, amount -> change.consume(); distance += amount },
            onDragEnd = { if (distance < -70.dp.toPx()) drawer() })
    }
    Column(Modifier.fillMaxSize().then(gesture).padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.fillMaxWidth().height(38.dp).combinedClickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClick = {}, onLongClick = settings))
        if (c.showDate) Text(now.format(DateTimeFormatter.ofPattern("d MMMM yyyy", TR)),
            fontFamily = c.family, color = c.fg.copy(alpha = 0.76f), fontSize = 19.sp)
        if (c.showClock) Text(now.format(DateTimeFormatter.ofPattern(
            if (c.clock24) "HH:mm" else "h:mm a", TR)), color = c.fg,
            fontFamily = c.family, fontWeight = FontWeight.Medium,
            fontSize = c.clockSize.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (widgets.entries.isNotEmpty()) {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = maxHeight),
                    verticalArrangement = Arrangement.spacedBy(c.spacing.dp)) {
                    items(widgets.entries.filter { it.above }, key = { "widget:" + it.id }) { widget ->
                        HostedWidget(widgets, widget)
                    }
                    items(favorites, key = { it.id }) { app ->
                        AppRow(c, app, c.horizontal, { launch(app) }, { options(app) })
                    }
                    items(widgets.entries.filterNot { it.above }, key = { "widget:" + it.id }) { widget ->
                        HostedWidget(widgets, widget)
                    }
                }
            } else if (favorites.isEmpty()) {
                Text("Favori eklemek için uygulamaya uzun bas", color = c.fg.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center, modifier = Modifier.clickable(onClick = drawer).padding(16.dp))
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = maxHeight),
                    verticalArrangement = Arrangement.spacedBy(c.spacing.dp)) {
                    items(favorites, key = { it.id }) { app ->
                        AppRow(c, app, c.horizontal, { launch(app) }, { options(app) })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = drawer) { Text("Ara", color = c.fg) }
            TextButton(onClick = settings) { Text("Ayarlar", color = c.fg.copy(alpha = 0.68f)) }
        }
        Spacer(Modifier.fillMaxWidth().height(12.dp).combinedClickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClick = {}, onLongClick = settings))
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
            item { Heading("Görünüm") }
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
    if (reset) AlertDialog(onDismissRequest = { reset = false }, title = { Text("Görünüm sıfırlansın mı?") },
        text = { Text("Favoriler, gizlenen uygulamalar ve özel isimler korunur.") },
        confirmButton = { TextButton(onClick = {
            update(Config(favorites = c.favorites, hidden = c.hidden, aliases = c.aliases)); reset = false
        }) { Text("Sıfırla") } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text("Vazgeç") } })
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
