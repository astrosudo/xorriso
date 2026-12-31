package md.alpinebox

import android.content.Context
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The desktop: wallpaper, a GNOME-like top panel with an Activities menu, project icons and a dock. */
@Composable
fun Home(go: (Page) -> Unit, onNew: () -> Unit, onOpen: (Project) -> Unit, onExit: () -> Unit) {
    val context = LocalContext.current
    val projects = remember { Store.list(context) }
    Box(Modifier.fillMaxSize()) {
        Wallpaper()
        Column(Modifier.fillMaxSize()) {
            if (Settings.panel) TopPanel(go, onNew, onExit)
            else Spacer(Modifier.windowInsetsTopHeight(WindowInsets.safeDrawing))
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) {
                if (projects.isEmpty()) Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    androidx.compose.foundation.Image(painterResource(R.drawable.logo), null, Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)))
                    Txt("xorriso", size = 28, bold = true)
                    Txt("No machines yet", color = Color(0xCCFFFFFF))
                    Btn("Create a machine", kind = Kind.ACCENT, onClick = onNew)
                } else LazyVerticalGrid(GridCells.Adaptive(92.dp), Modifier.widthIn(max = 720.dp).fillMaxHeight()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)), contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(projects) { p -> Tile(p.config.name, p.config.arch.label) { onOpen(p) } }
                    item { Tile("New", "machine", plus = true, onClick = onNew) }
                }
            }
            Dock(go, onNew)
        }
    }
}

@Composable
private fun Tile(name: String, sub: String, plus: Boolean = false, onClick: () -> Unit) =
    Column(Modifier.clip(Adw.shape).clickable(onClick = onClick).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val hue = (name.hashCode().and(0x7fffffff) % 360).toFloat()
        Box(Modifier.size(64.dp).clip(RoundedCornerShape((Settings.radius * 1.5f).dp))
            .background(if (plus) Color(0x55FFFFFF) else Color.hsv(hue, 0.55f, 0.75f)), Alignment.Center) {
            Txt(if (plus) "+" else name.take(1).uppercase(), size = 30, bold = true)
        }
        Txt(name, size = 13, center = true, maxLines = 2)
        Txt(sub, size = 11, center = true, color = Color(0xAAFFFFFF), maxLines = 1)
    }

@Composable
private fun Dock(go: (Page) -> Unit, onNew: () -> Unit) =
    Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(10.dp),
        Alignment.Center) {
        Row(Modifier.clip(RoundedCornerShape((Settings.radius * 1.6f).dp)).background(Color(0xB3000000)).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn("New", onClick = onNew)
            Btn("Projects") { go(Page.PROJECTS) }
            Btn("Keys") { go(Page.KEYS) }
            Btn("Logs") { go(Page.LOGS) }
            Btn("Settings", kind = Kind.ACCENT) { go(Page.SETTINGS) }
        }
    }

@Composable
private fun TopPanel(go: (Page) -> Unit, onNew: () -> Unit, onExit: () -> Unit) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    var battery by remember { mutableIntStateOf(-1) }
    var net by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date(); battery = batteryPercent(context); net = networkName(context)
            delay(15_000)
        }
    }
    Box(Modifier.fillMaxWidth().background(Color.Black)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Box(Modifier.clip(RoundedCornerShape(50)).clickable { menu = true }.padding(horizontal = 12.dp, vertical = 4.dp)) { Txt("Activities", size = 13, bold = true) }
                DropdownMenu(menu, { menu = false }) {
                    listOf("New machine" to { onNew() }, "My projects" to { go(Page.PROJECTS) }, "Keyboard layouts" to { go(Page.KEYS) },
                        "Logs" to { go(Page.LOGS) }, "Settings" to { go(Page.SETTINGS) }, "Support" to { go(Page.SUPPORT) },
                        "Known errors" to { go(Page.ERRORS) }, "About xorriso" to { go(Page.ABOUT) }, "Exit" to { onExit() }).forEach { (t, a) ->
                        DropdownMenuItem({ Text(t) }, { menu = false; a() })
                    }
                }
            }
            Txt(SimpleDateFormat("EEE d MMM  HH:mm", Locale.getDefault()).format(now), size = 13, bold = true)
            Box(Modifier.weight(1f), Alignment.CenterEnd) {
                Txt(listOf(net, if (battery >= 0) "$battery%" else "").filter { it.isNotEmpty() }.joinToString("   "),
                    size = 12, color = Color(0xDDFFFFFF), modifier = Modifier.padding(end = 8.dp))
            }
        }
    }
}

private fun batteryPercent(c: Context): Int =
    runCatching { c.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }.getOrDefault(-1)

private fun networkName(c: Context): String = runCatching {
    val m = c.getSystemService(ConnectivityManager::class.java)
    val caps = m.getNetworkCapabilities(m.activeNetwork)
    when {
        caps == null -> "Offline"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Online"
    }
}.getOrDefault("")

@Composable
fun Wallpaper() {
    val context = LocalContext.current
    val id = Settings.wallpaper
    val custom = remember(Settings.wallVersion, id) {
        if (id != "custom") null else File(context.filesDir, "wallpaper.img").takeIf { it.exists() }?.let { decodeSampled(it.path, 1600) }
    }
    when {
        id == "classic" -> Image(painterResource(R.drawable.bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        id == "custom" && custom != null -> Image(custom.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else -> {
            val w = Settings.walls.firstOrNull { it.id == id } ?: Settings.walls.first()
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(w.colors)))
        }
    }
}

private fun decodeSampled(path: String, max: Int): android.graphics.Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, o)
    var s = 1
    while (o.outWidth / s > max || o.outHeight / s > max) s *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
}
