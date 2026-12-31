package md.alpinebox

import android.Manifest
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import md.alpinebox.core.Arch
import md.alpinebox.core.VmConfig

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Settings.init(this)
        LogFile.init(this)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Settings.accentColor, background = Adw.Window, surface = Adw.Card)) { App() }
        }
    }

    /** Hides the system bars: [all] for a machine in full screen, [statusOnly] when the desktop panel replaces the status bar. */
    fun bars(all: Boolean, statusOnly: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.show(WindowInsetsCompat.Type.systemBars())
        when {
            all -> c.hide(WindowInsetsCompat.Type.systemBars())
            statusOnly -> c.hide(WindowInsetsCompat.Type.statusBars())
        }
    }

    fun applyOrientation(running: Boolean) {
        requestedOrientation = when (if (running) Settings.vmOrient else Settings.appOrient) {
            Orient.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            Orient.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            Orient.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }
}

enum class Page { HOME, PROJECTS, MENU, SETTINGS, KEYS, LOGS, ABOUT, SUPPORT, ERRORS }

/** The values of the "New project" form. */
class Form {
    var id by mutableStateOf<Project?>(null) // set when an existing project is open
    var name by mutableStateOf("")
    var arch by mutableStateOf(Arch.X86)
    var ram by mutableIntStateOf(0)
    var cpus by mutableIntStateOf(2)
    var disk by mutableIntStateOf(8)
    var ssd by mutableStateOf(true)
    var uefi by mutableStateOf(false)
    var vga by mutableIntStateOf(16)
    var acpi by mutableStateOf(true)
    var sound by mutableStateOf(true)
    var network by mutableStateOf(true)
    var usb by mutableStateOf(true)
    var legacy by mutableStateOf(false)
    var iso by mutableStateOf<Uri?>(null)
    var usbFile by mutableStateOf<Uri?>(null)
    var isoName by mutableStateOf("")
    var usbName by mutableStateOf("")

    fun load(p: Project) {
        val c = p.config
        id = p; name = c.name; arch = c.arch; ram = c.ramMb; cpus = c.cpus; disk = c.diskGb; ssd = c.ssd
        uefi = c.uefi; vga = c.vgaMb; acpi = c.acpi; sound = c.sound; network = c.network; usb = c.usb; legacy = c.legacy
        iso = null; usbFile = null; isoName = c.isoName; usbName = if (p.usb.exists()) "stored" else ""
    }

    fun config() = VmConfig(name.trim(), arch, ram, cpus, disk, ssd, uefi || arch == Arch.ARM64, vga, acpi, sound, network, usb, isoName, legacy)
}

@Composable
private fun App() {
    val activity = androidx.compose.ui.platform.LocalContext.current as MainActivity
    var page by remember { mutableStateOf(Page.HOME) }
    var form by remember { mutableStateOf(Form()) }
    var sheet by remember { mutableStateOf<Page?>(null) } // Support / Errors / Logs over a running machine

    LaunchedEffect(Session.running, Settings.appOrient, Settings.vmOrient) { activity.applyOrientation(Session.running) }
    LaunchedEffect(Session.running, Settings.panel, page) {
        activity.bars(all = Session.running, statusOnly = !Session.running && Settings.panel && page == Page.HOME)
    }
    DisposableEffect(Session.running, Settings.keepScreenOn) {
        if (Session.running && Settings.keepScreenOn) activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    BackHandler(sheet != null || (!Session.running && page != Page.HOME)) {
        if (sheet != null) sheet = null else page = if (page == Page.KEYS) Page.SETTINGS else Page.HOME
    }

    fun newProject() { form = Form(); Session.message = "Choose an ISO file and press Start."; page = Page.MENU }
    fun openProject(p: Project) {
        form = Form().also { it.load(p) }
        Session.message = if (p.saved.exists()) "A saved state exists. Press Start to continue." else "Project opened. Press Start."
        page = Page.MENU
    }

    Box(Modifier.fillMaxSize().background(Adw.Window)) {
        if (Session.running) VmScreen { sheet = it }
        else when (page) {
            Page.HOME -> Home(go = { page = it }, onNew = ::newProject, onOpen = ::openProject, onExit = { activity.finishAndRemoveTask() })
            Page.PROJECTS -> Projects(onBack = { page = Page.HOME }, onOpen = ::openProject)
            Page.MENU -> NewProject(form, onBack = { page = Page.HOME })
            Page.SETTINGS -> SettingsPage(onBack = { page = Page.HOME }, go = { page = it })
            Page.KEYS -> KeysPage(onBack = { page = Page.SETTINGS })
            Page.LOGS -> AdwPage("Logs", { page = Page.HOME }) { LogsContent() }
            Page.ABOUT -> AboutPage { page = Page.HOME }
            Page.SUPPORT -> AdwPage("Support", { page = Page.HOME }) { SupportContent(form) }
            Page.ERRORS -> AdwPage("Known errors", { page = Page.HOME }) { ErrorsContent() }
        }
        sheet?.let { s ->
            Sheet(when (s) { Page.LOGS -> "Logs"; Page.ERRORS -> "Known errors"; else -> "Support" }, { sheet = null }) {
                when (s) { Page.LOGS -> LogsContent(); Page.ERRORS -> ErrorsContent(); else -> SupportContent(form) }
            }
        }
    }
}
