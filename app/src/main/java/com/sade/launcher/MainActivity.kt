package com.sade.launcher

import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

data class AppEntry(val component: ComponentName, val name: String) {
    val id: String get() = component.flattenToString()
}

enum class Screen { HOME, DRAWER, SETTINGS, WIDGETS }

class MainActivity : ComponentActivity() {
    private lateinit var store: ConfigStore
    private lateinit var widgets: WidgetController
    private var config by mutableStateOf(Config())
    private var apps by mutableStateOf(emptyList<AppEntry>())
    private var screen by mutableStateOf(Screen.HOME)
    private val launcher by lazy { requireNotNull(getSystemService(LauncherApps::class.java)) }
    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refreshApps() }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = refreshApps()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ConfigStore(getSharedPreferences("launcher", MODE_PRIVATE))
        config = store.read()
        widgets = WidgetController(this) { screen = Screen.HOME }
        widgets.restore(savedInstanceState)
        screen = savedInstanceState?.getString("screen")?.let { runCatching { Screen.valueOf(it) }.getOrNull() } ?: Screen.HOME
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        updateBars()
        refreshApps()
        ContextCompat.registerReceiver(this, receiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            BackHandler(enabled = screen != Screen.HOME) {
                screen = if (screen == Screen.WIDGETS) Screen.SETTINGS else Screen.HOME
            }
            LauncherUi(
                config = config, apps = apps, screen = screen,
                navigate = { screen = it },
                update = ::save,
                launch = ::openApp,
                appInfo = ::openInfo,
                chooseHome = ::chooseHome,
                widgets = widgets
            )
        }
    }

    override fun onStart() {
        super.onStart()
        widgets.startListening()
    }

    override fun onStop() {
        widgets.stopListening()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("screen", screen.name)
        widgets.savePending(outState)
    }

    @Deprecated("Widget host uses Android's configuration result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        widgets.handleResult(requestCode, resultCode, data)
    }

    override fun onResume() {
        super.onResume()
        if (::store.isInitialized) { refreshApps(); updateBars() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        screen = Screen.HOME
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        super.onDestroy()
    }

    private fun refreshApps() {
        apps = runCatching {
            launcher.getActivityList(null, Process.myUserHandle())
                .filter { it.componentName.packageName != packageName }
                .map { AppEntry(it.componentName, it.label.toString()) }
                .distinctBy { it.id }
                .sortedWith(compareBy(alphabetComparator()) { it.name })
        }.getOrDefault(emptyList())
        if (!store.hasFavorites && apps.isNotEmpty()) {
            val preferred = listOf("com.android.dialer", "com.google.android.dialer",
                "com.samsung.android.dialer", "com.android.contacts", "com.android.messaging",
                "com.google.android.apps.messaging", "com.android.chrome")
            val defaults = preferred.mapNotNull { pkg -> apps.firstOrNull { it.component.packageName == pkg }?.id }
            save(config.copy(favorites = defaults.ifEmpty { apps.take(5).map { it.id } }))
        }
    }

    private fun save(next: Config) {
        config = next
        store.write(next)
        updateBars()
    }

    private fun updateBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val lightBackground = parseColor(config.background, Color.Black).luminance() > 0.179f
        controller.isAppearanceLightStatusBars = lightBackground
        controller.isAppearanceLightNavigationBars = lightBackground
        if (config.showStatus) controller.show(WindowInsetsCompat.Type.statusBars())
        else controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    private fun openApp(app: AppEntry) {
        try {
            launcher.startMainActivity(app.component, Process.myUserHandle(), null, null)
            screen = Screen.HOME
        } catch (_: Exception) {
            Toast.makeText(this, "Uygulama açılamadı", Toast.LENGTH_SHORT).show()
            refreshApps()
        }
    }

    private fun openInfo(app: AppEntry) {
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + app.component.packageName)))
        }.onFailure { Toast.makeText(this, "Uygulama bilgisi açılamadı", Toast.LENGTH_SHORT).show() }
    }

    private fun chooseHome() {
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val manager = requireNotNull(getSystemService(RoleManager::class.java))
                if (manager.isRoleAvailable(RoleManager.ROLE_HOME) && !manager.isRoleHeld(RoleManager.ROLE_HOME)) {
                    roleRequest.launch(manager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                } else startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            } else startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }.onFailure { Toast.makeText(this, "Ayarlar > Varsayılan uygulamalar > Ana ekran", Toast.LENGTH_LONG).show() }
    }
}
