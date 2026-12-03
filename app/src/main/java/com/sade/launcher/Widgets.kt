package com.sade.launcher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

data class WidgetEntry(val id: Int, val height: Int = 180, val above: Boolean = true)

class WidgetController(private val activity: Activity, private val onAdded: () -> Unit) {
    private val manager = AppWidgetManager.getInstance(activity)
    private val host = AppWidgetHost(activity, 1031)
    private val prefs = activity.getSharedPreferences("widgets", Activity.MODE_PRIVATE)
    var entries by mutableStateOf(load())
        private set
    var pendingId by mutableIntStateOf(AppWidgetManager.INVALID_APPWIDGET_ID)
        private set
    private val bindRequest = 5101
    private val configRequest = 5102

    private fun load(): List<WidgetEntry> = runCatching {
        val data = JSONArray(prefs.getString("entries", "[]"))
        List(data.length()) { i ->
            val o = data.getJSONObject(i)
            WidgetEntry(o.getInt("id"), o.optInt("height", 180).coerceIn(64, 600),
                o.optBoolean("above", true))
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    private fun persist() {
        val data = JSONArray()
        entries.forEach { data.put(JSONObject().put("id", it.id)
            .put("height", it.height).put("above", it.above)) }
        prefs.edit().putString("entries", data.toString()).apply()
    }

    fun restore(state: Bundle?) {
        pendingId = state?.getInt("pendingWidget", AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Recover or remove orphan allocations after a process dies during setup.
        val stale = prefs.getInt("pending", AppWidgetManager.INVALID_APPWIDGET_ID)
        if (stale != AppWidgetManager.INVALID_APPWIDGET_ID && stale != pendingId) {
            if (entries.none { it.id == stale }) runCatching { host.deleteAppWidgetId(stale) }
            prefs.edit().remove("pending").apply()
        }
    }

    fun savePending(state: Bundle) { state.putInt("pendingWidget", pendingId) }
    fun startListening() { runCatching { host.startListening() } }
    fun stopListening() { runCatching { host.stopListening() } }

    fun providers(): List<AppWidgetProviderInfo> = runCatching {
        manager.installedProviders.filter {
            it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0
        }.sortedWith(compareBy(alphabetComparator()) { label(it) })
    }.getOrDefault(emptyList())

    fun label(info: AppWidgetProviderInfo): String = runCatching {
        info.loadLabel(activity.packageManager).ifBlank { info.provider.packageName }
    }.getOrDefault(info.provider.packageName)

    fun info(id: Int): AppWidgetProviderInfo? = runCatching { manager.getAppWidgetInfo(id) }.getOrNull()
    fun title(entry: WidgetEntry): String = info(entry.id)?.let(::label) ?: "Widget kullanılamıyor"
    fun createView(id: Int, info: AppWidgetProviderInfo): AppWidgetHostView =
        host.createView(activity, id, info)

    @Suppress("DEPRECATION")
    fun add(provider: AppWidgetProviderInfo) {
        if (pendingId != AppWidgetManager.INVALID_APPWIDGET_ID) return
        try {
            pendingId = host.allocateAppWidgetId()
            prefs.edit().putInt("pending", pendingId).apply()
            if (manager.bindAppWidgetIdIfAllowed(pendingId, provider.provider)) {
                configureOrFinish()
            } else {
                activity.startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingId)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
                }, bindRequest)
            }
        } catch (_: Exception) {
            cancelPending()
            toast("Widget eklenemedi")
        }
    }

    private fun configureOrFinish() {
        val provider = info(pendingId)
        if (provider == null) {
            cancelPending()
            toast("Widget bağlanamadı")
            return
        }
        if (provider.configure != null) {
            try {
                host.startAppWidgetConfigureActivityForResult(activity, pendingId, 0, configRequest, null)
            } catch (_: Exception) {
                cancelPending()
                toast("Widget yapılandırması açılamadı")
            }
        } else finishPending()
    }

    fun handleResult(requestCode: Int, resultCode: Int) {
        if (requestCode != bindRequest && requestCode != configRequest) return
        if (pendingId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        if (resultCode != Activity.RESULT_OK) {
            cancelPending()
            return
        }
        if (requestCode == bindRequest) configureOrFinish() else finishPending()
    }

    private fun finishPending() {
        val provider = info(pendingId)
        if (provider == null) { cancelPending(); return }
        // Provider minHeight returned by AppWidgetManager is in pixels.
        val minDp = (provider.minHeight / activity.resources.displayMetrics.density).roundToInt()
        val entry = WidgetEntry(pendingId, height = minDp.coerceIn(100, 600))
        entries = entries + entry
        persist()
        clearPending()
        onAdded()
    }

    private fun clearPending() {
        pendingId = AppWidgetManager.INVALID_APPWIDGET_ID
        prefs.edit().remove("pending").apply()
    }
    private fun cancelPending() {
        if (pendingId != AppWidgetManager.INVALID_APPWIDGET_ID) runCatching { host.deleteAppWidgetId(pendingId) }
        clearPending()
    }

    fun change(entry: WidgetEntry) {
        entries = entries.map { if (it.id == entry.id) entry.copy(height = entry.height.coerceIn(64, 600)) else it }
        persist()
    }
    fun move(id: Int, delta: Int) {
        val entry = entries.firstOrNull { it.id == id } ?: return
        val group = entries.filter { it.above == entry.above }
        val target = group.indexOf(entry) + delta
        if (target !in group.indices) return
        val copy = entries.toMutableList()
        val from = copy.indexOf(entry)
        val to = copy.indexOf(group[target])
        copy[from] = copy[to]
        copy[to] = entry
        entries = copy
        persist()
    }
    fun remove(id: Int) {
        entries = entries.filterNot { it.id == id }
        persist()
        runCatching { host.deleteAppWidgetId(id) }
    }
    private fun toast(message: String) { Toast.makeText(activity, message, Toast.LENGTH_SHORT).show() }
}

@Composable
fun HostedWidget(controller: WidgetController, entry: WidgetEntry) {
    val info = remember(entry.id) { controller.info(entry.id) }
    if (info == null) {
        Text("Widget kullanılamıyor. Ayarlardan kaldırabilirsin.",
            modifier = Modifier.fillMaxWidth().padding(12.dp), fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(entry.height.dp)) {
        val width = maxWidth.value.roundToInt().coerceAtLeast(1)
        val height = entry.height
        var view by remember(entry.id) { mutableStateOf<AppWidgetHostView?>(null) }
        AndroidView(factory = {
            controller.createView(entry.id, info).also { view = it }
        }, modifier = Modifier.fillMaxSize())
        LaunchedEffect(view, width, height) {
            @Suppress("DEPRECATION")
            runCatching { view?.updateAppWidgetSize(Bundle(), width, height, width, height) }
        }
    }
}

@Composable
fun WidgetSettings(controller: WidgetController, back: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var providers by remember { mutableStateOf(emptyList<AppWidgetProviderInfo>()) }
    var remove by remember { mutableStateOf<WidgetEntry?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (picking) picking = false else back() }) { Text("‹", fontSize = 24.sp) }
            Text(if (picking) "Widget seç" else "Widget'lar", fontSize = 23.sp)
        }
        if (picking) {
            OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Widget ara") }, singleLine = true)
            val visible = providers.filter { matches(controller.label(it), query) ||
                matches(it.provider.packageName, query) }
            if (visible.isEmpty()) Text("Kullanılabilir widget bulunamadı.", modifier = Modifier.padding(16.dp))
            LazyColumn(contentPadding = PaddingValues(vertical = 12.dp)) {
                items(visible, key = { it.provider.flattenToString() }) { provider ->
                    TextButton(onClick = { picking = false; controller.add(provider) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = controller.pendingId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(controller.label(provider), fontSize = 18.sp)
                            Text(provider.provider.packageName, fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider()
                }
            }
        } else {
            Button(onClick = { providers = controller.providers(); query = ""; picking = true },
                modifier = Modifier.fillMaxWidth(),
                enabled = controller.pendingId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                Text("+ Widget ekle")
            }
            Text("Widget'lar favorilerin üstüne veya altına yerleşir. Sistem izin isterse onayla.",
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)) {
                if (controller.entries.isEmpty()) item { Text("Henüz widget eklenmedi.") }
                items(controller.entries, key = { it.id }) { entry ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(controller.title(entry), fontSize = 18.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Favorilerin üstünde", Modifier.weight(1f))
                                Switch(entry.above, { controller.change(entry.copy(above = it)) })
                            }
                            Text("Yükseklik: " + entry.height + " dp")
                            Slider(entry.height.toFloat(), { controller.change(entry.copy(height = it.roundToInt())) },
                                valueRange = 64f..600f)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { controller.move(entry.id, -1) }) { Text("↑") }
                                TextButton(onClick = { controller.move(entry.id, 1) }) { Text("↓") }
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { remove = entry }) { Text("Kaldır") }
                            }
                        }
                    }
                }
            }
        }
    }
    remove?.let { entry ->
        AlertDialog(onDismissRequest = { remove = null }, title = { Text("Widget kaldırılsın mı?") },
            text = { Text(controller.title(entry)) },
            confirmButton = { TextButton(onClick = { controller.remove(entry.id); remove = null }) { Text("Kaldır") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Vazgeç") } })
    }
}
