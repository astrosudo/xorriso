package md.alpinebox

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import md.alpinebox.core.Arch
import kotlin.concurrent.thread

// ------------------------------------------------------------------ projects

@Composable
fun Projects(onBack: () -> Unit, onOpen: (Project) -> Unit) {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf<Float?>(null) }
    var note by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Project?>(null) }
    val list = remember(version) { Store.list(context) }
    AdwPage("My projects", { if (busy == null) onBack() }) {
        if (list.isEmpty()) Txt("No projects yet.", color = Adw.Dim)
        list.forEach { p ->
            Group {
                ActionRow(p.config.name, "${p.config.arch.label}, ${if (p.config.ramMb == 0) "Auto" else "${p.config.ramMb} MB"}, " +
                    "${p.size() / 1048576} MB stored${if (p.saved.exists()) ", saved state" else ""}")
                Box(Modifier.fillMaxWidth().background(Adw.Card).padding(10.dp)) {
                    Buttons {
                        Btn("Open", Modifier.weight(1f), Kind.ACCENT) { if (busy == null) onOpen(p) }
                        Btn("Clone", Modifier.weight(1f)) {
                            if (busy != null) return@Btn
                            busy = 0f; note = "Cloning..."
                            thread {
                                note = runCatching { Store.clone(context, p) { busy = it } }.fold({ "Cloned." }, { "Clone failed: ${it.message}" })
                                busy = null; version++
                            }
                        }
                        Btn(if (confirm == p) "Sure?" else "Delete", Modifier.weight(1f), Kind.DANGER) {
                            if (busy != null) return@Btn
                            if (confirm == p) { Store.delete(p); confirm = null; version++ } else confirm = p
                        }
                    }
                }
            }
        }
        busy?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth(), color = Adw.accent) }
        if (note.isNotEmpty()) Txt(note, color = Adw.Dim)
    }
}

@Composable
fun NewProject(f: Form, onBack: () -> Unit) {
    val context = LocalContext.current
    var busy by remember { mutableStateOf<Float?>(null) }
    val pickIso = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) { f.iso = it; f.isoName = Store.displayName(context, it) }
    }
    val pickUsb = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) { f.usbFile = it; f.usbName = Store.displayName(context, it) }
    }

    fun start(run: Boolean) {
        if (busy != null) return
        val cfg = f.config()
        val old = f.id
        if (cfg.name.isEmpty()) { Session.message = "Please enter a project name first. It is required."; return }
        if (Store.list(context).any { it.config.name == cfg.name && it.dir != old?.dir }) {
            Session.message = "A project with this name already exists."; return
        }
        if (f.iso == null && old?.iso?.exists() != true && old?.disk?.exists() != true) {
            Session.message = "Choose an ISO file first."; return
        }
        if (cfg.arch == Arch.X86 && Regex("x86_64|amd64|x64|arm64|aarch64", RegexOption.IGNORE_CASE).containsMatchIn(cfg.isoName)) {
            Session.message = "This looks like a 64-bit image. Press 64-bit or ARM64."; return
        }
        val p = if (old == null) Store.newProject(context, cfg) else old.copy(config = cfg)
        busy = 0f
        thread {
            try {
                // A changed machine cannot continue from a state saved on other hardware.
                if (old != null && (old.config.copy(name = cfg.name) != cfg || f.iso != null || f.usbFile != null)) p.saved.delete()
                if (old != null && old.config.arch != cfg.arch) p.vars.delete()
                p.dir.mkdirs()
                f.iso?.let { Session.message = "Copying the ISO..."; Store.import(context, it, p.iso) { v -> busy = v } }
                f.usbFile?.let { uri ->
                    Session.message = "Preparing the USB drive..."
                    val raw = java.io.File(p.dir, "usb.raw")
                    Store.import(context, uri, raw) { v -> busy = v }
                    val engine = Engine(context).apply { prepare() }
                    engine.img("convert", "-O", "qcow2", raw.path, p.usb.path)
                    raw.delete()
                }
                Store.write(p)
                f.id = p; f.iso = null; f.usbFile = null
                Session.message = "Project \"${cfg.name}\" saved."
                LogFile.add(Session.message)
                if (run) android.os.Handler(context.mainLooper).post { Session.start(context, p) }
            } catch (e: Exception) {
                if (old == null) p.dir.deleteRecursively()
                Session.message = "Could not save: ${e.message}"
                LogFile.add(Session.message)
            }
            busy = null
        }
    }

    AdwPage(if (f.id == null) "New machine" else f.name.ifEmpty { "Machine" }, { if (busy == null) onBack() }) {
        Group("Machine") {
            Box(Modifier.fillMaxWidth().background(Adw.Card).padding(10.dp)) { Field(f.name, "Project name (required)", Modifier.fillMaxWidth()) { f.name = it } }
            ActionRow(if (f.isoName.isEmpty()) "Choose ISO file" else "ISO", f.isoName.ifEmpty { "Tap to pick an image" }, onClick = { pickIso.launch(arrayOf("*/*")) })
            Box(Modifier.fillMaxWidth().background(Adw.Card).padding(10.dp)) {
                Buttons { Arch.entries.forEach { a -> Btn(a.label, Modifier.weight(1f), on = f.arch == a) { f.arch = a; if (a == Arch.ARM64) f.uefi = true } } }
            }
            val phone = remember { Session.phoneRamMb(context) }
            val sizes = listOf(0 to "Auto", 512 to "512 MB") + listOf(1, 2, 3, 4, 6, 8, 12, 16, 24, 32, 48, 60).map { it * 1024 to "$it GB" }
            ChoiceRow("Memory", sizes, f.ram, if (f.ram > phone * 6 / 10) "This phone has $phone MB; the machine gets at most ${phone * 6 / 10} MB." else null) { f.ram = it }
        }
        Group("Hardware") {
            val cores = Runtime.getRuntime().availableProcessors()
            ChoiceRow("CPU cores", (1..cores).map { it to "$it" }, f.cpus) { f.cpus = it }
            ChoiceRow("Hard disk", listOf(0 to "None") + listOf(2, 8, 16, 32, 64, 128).map { it to "$it GB" }, f.disk,
                if (f.id?.disk?.exists() == true) "The disk already exists and keeps its size." else null) { f.disk = it }
            ChoiceRow("Disk type", listOf(true to "SSD", false to "HDD"), f.ssd) { f.ssd = it }
            if (f.arch != Arch.ARM64) {
                ChoiceRow("Firmware", listOf(false to "BIOS", true to "UEFI"), f.uefi) { f.uefi = it }
                ChoiceRow("Video memory", listOf(8, 16, 32, 64).map { it to "$it MB" }, f.vga) { f.vga = it }
                SwitchRow("Old system (IDE)", "Old Windows, TempleOS", f.legacy) { f.legacy = it }
            } else ActionRow("Firmware", "UEFI (ARM64 supports only UEFI)")
            SwitchRow("ACPI", null, f.acpi) { f.acpi = it }
            SwitchRow("Sound", null, f.sound) { f.sound = it }
            SwitchRow("Network", null, f.network) { f.network = it }
            SwitchRow("USB", null, f.usb) { f.usb = it }
            if (f.usb) ActionRow("USB drive image", f.usbName.ifEmpty { "Optional" }, onClick = { pickUsb.launch(arrayOf("*/*")) })
        }
        busy?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth(), color = Adw.accent) }
        Buttons {
            Btn("Start", Modifier.weight(1f), Kind.ACCENT) { start(true) }
            Btn("Save", Modifier.weight(1f)) { start(false) }
        }
        Txt(Session.message, color = Adw.Dim, size = 14)
    }
}

// ------------------------------------------------------------------ settings

@Composable
fun SettingsPage(onBack: () -> Unit, go: (Page) -> Unit) {
    val context = LocalContext.current
    var confirmReset by remember { mutableStateOf(false) }
    val pickWall = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        thread {
            runCatching {
                context.contentResolver.openInputStream(uri)!!.use { i -> java.io.File(context.filesDir, "wallpaper.img").outputStream().use { i.copyTo(it) } }
            }.onSuccess { Settings.wallVersion = Settings.wallVersion + 1; Settings.wallpaper = "custom"; LogFile.add("Wallpaper changed") }
                .onFailure { LogFile.add("Wallpaper failed: ${it.message}") }
        }
    }
    AdwPage("Settings", onBack) {
        Group("Appearance") {
            Column(Modifier.fillMaxWidth().background(Adw.Card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt("Accent colour")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Settings.accents.forEach { (hex, _) ->
                        val c = Color(0xFF000000.toInt() or hex.toInt(16))
                        Box(Modifier.size(36.dp).clip(CircleShape).background(c)
                            .border(if (Settings.accent == hex) 3.dp else 0.dp, Color.White, CircleShape).clickable { Settings.accent = hex })
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(Adw.Card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt("Wallpaper")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Settings.walls.forEach { w -> Btn(w.label, on = Settings.wallpaper == w.id) { Settings.wallpaper = w.id } }
                    Btn("Classic", on = Settings.wallpaper == "classic") { Settings.wallpaper = "classic" }
                    Btn("Own picture", on = Settings.wallpaper == "custom") { pickWall.launch(arrayOf("image/*")) }
                }
            }
            SliderRow("Corners", Settings.radius, 0f..32f, "${Settings.radius.toInt()} dp") { Settings.radius = it }
            SwitchRow("Desktop panel", "Top bar with Activities menu, clock, network and battery", Settings.panel) { Settings.panel = it }
        }
        Group("Orientation") {
            ChoiceRow("Application", Orient.entries.map { it to it.label }, Settings.appOrient, "Menus and desktop") { Settings.appOrient = it }
            ChoiceRow("Virtual machine", Orient.entries.map { it to it.label }, Settings.vmOrient, "Applied when a machine starts") { Settings.vmOrient = it }
        }
        Group("Machine") {
            SwitchRow("Keyboard bar at start", "Show the on-screen keys as soon as a machine starts", Settings.keyboardAtStart) { Settings.keyboardAtStart = it }
            SwitchRow("Boot log over the screen", null, Settings.bootLog) { Settings.bootLog = it }
            SwitchRow("Keep screen on", "While a machine runs", Settings.keepScreenOn) { Settings.keepScreenOn = it }
            SliderRow("Right click", Settings.rightClickMs.toFloat(), 200f..1500f, "${Settings.rightClickMs} ms") { Settings.rightClickMs = (it / 50).toInt() * 50 }
        }
        Group("Controls") {
            ActionRow("Keyboard layouts", "Active: ${Settings.current.name}. Presets and your own.", onClick = { go(Page.KEYS) }) { Txt("›", size = 22, color = Adw.Dim) }
        }
        Group("Information") {
            ActionRow("Logs", "Everything the app and the emulator wrote", onClick = { go(Page.LOGS) }) { Txt("›", size = 22, color = Adw.Dim) }
            ActionRow("Known errors", null, onClick = { go(Page.ERRORS) }) { Txt("›", size = 22, color = Adw.Dim) }
            ActionRow("Support", null, onClick = { go(Page.SUPPORT) }) { Txt("›", size = 22, color = Adw.Dim) }
            ActionRow("About xorriso", null, onClick = { go(Page.ABOUT) }) { Txt("›", size = 22, color = Adw.Dim) }
        }
        Btn(if (confirmReset) "Really reset all settings?" else "Reset settings", Modifier.fillMaxWidth(), Kind.DANGER) {
            if (confirmReset) { Settings.reset(); confirmReset = false } else confirmReset = true
        }
    }
}

// ------------------------------------------------------------------ keyboard layouts

@Composable
fun KeysPage(onBack: () -> Unit) {
    var editing by remember { mutableStateOf<String?>(null) }
    val all = Settings.allSets
    val custom = Settings.customSets

    fun save(set: md.alpinebox.core.ControlSet) { Settings.customSets = custom.map { if (it.name == set.name) set else it } }

    AdwPage("Keyboard layouts", { if (editing != null) editing = null else onBack() }) {
        val edit = custom.firstOrNull { it.name == editing }
        if (edit == null) {
            Txt("Pick the keys shown under the machine. Presets cannot be changed, but you can copy one and edit the copy.", size = 14, color = Adw.Dim)
            Group("Layouts") {
                all.forEach { s ->
                    ActionRow(s.name, (if (s.preset) "Preset, " else "Yours, ") + s.rows.sumOf { it.size } + " keys", onClick = { Settings.activeSet = s.name }) {
                        Txt(if (Settings.activeSet == s.name) "●" else "○", color = Adw.accent, size = 20)
                    }
                    Box(Modifier.fillMaxWidth().background(Adw.Card).padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Buttons {
                            Btn("Copy", Modifier.weight(1f)) {
                                val name = md.alpinebox.core.Controls.uniqueName(s.name + " copy", all.map { it.name })
                                Settings.customSets = custom + s.copy(name = name, preset = false)
                                editing = name
                            }
                            if (!s.preset) {
                                Btn("Edit", Modifier.weight(1f), Kind.ACCENT) { editing = s.name }
                                Btn("Delete", Modifier.weight(1f), Kind.DANGER) {
                                    Settings.customSets = custom.filter { it.name != s.name }
                                    if (Settings.activeSet == s.name) Settings.activeSet = "Minimal"
                                }
                            }
                        }
                    }
                }
            }
            Btn("New empty layout", Modifier.fillMaxWidth()) {
                val name = md.alpinebox.core.Controls.uniqueName("My keys", all.map { it.name })
                Settings.customSets = custom + md.alpinebox.core.ControlSet(name, listOf(emptyList()))
                editing = name
            }
        } else LayoutEditor(edit, all.map { it.name }.filter { it != edit.name }, ::save) { newName ->
            Settings.customSets = custom.map { if (it.name == edit.name) it.copy(name = newName) else it }
            if (Settings.activeSet == edit.name) Settings.activeSet = newName
            editing = newName
        }
    }
}

@Composable
private fun LayoutEditor(set: md.alpinebox.core.ControlSet, others: List<String>, save: (md.alpinebox.core.ControlSet) -> Unit, rename: (String) -> Unit) {
    var name by remember(set.name) { mutableStateOf(set.name) }
    var row by remember { mutableIntStateOf(0) }
    var pick by remember { mutableStateOf(md.alpinebox.core.Controls.catalog.first { it.label == "Esc" }) }
    var label by remember { mutableStateOf("") }
    var latch by remember { mutableStateOf(false) }
    val rows = set.rows.ifEmpty { listOf(emptyList()) }
    if (row > rows.lastIndex) row = rows.lastIndex

    Group("Name") {
        Box(Modifier.fillMaxWidth().background(Adw.Card).padding(10.dp)) {
            Buttons {
                Field(name, "Layout name", Modifier.weight(1f)) { name = it }
                Btn("Rename") {
                    val n = md.alpinebox.core.Controls.cleanName(name)
                    if (n !in others) rename(n)
                }
            }
        }
    }
    Group("Rows (tap a key to remove it)") {
        rows.forEachIndexed { i, keys ->
            Column(Modifier.fillMaxWidth().background(Adw.Card).clickable { row = i }.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Row ${i + 1}${if (i == row) "  (adding here)" else ""}", size = 13, color = if (i == row) Adw.accent else Adw.Dim)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    keys.forEachIndexed { j, k ->
                        Btn(k.label + if (k.latch) " •" else "") { save(set.copy(rows = rows.mapIndexed { r, l -> if (r == i) l.filterIndexed { x, _ -> x != j } else l })) }
                    }
                    if (keys.isEmpty()) Txt("empty", color = Adw.Dim)
                }
            }
        }
    }
    Group("Add a key to row ${row + 1}") {
        Column(Modifier.fillMaxWidth().background(Adw.Card).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceRow("Key", md.alpinebox.core.Controls.catalog.map { it to it.label + "  (" + it.hex + ")" }, pick) { pick = it }
            Field(label, "Label on the button (optional)", Modifier.fillMaxWidth()) { label = it }
            SwitchRow("Sticky", "Stays pressed until tapped again (Ctrl, Alt, Shift)", latch) { latch = it }
            Buttons {
                Btn("Add key", Modifier.weight(1f), Kind.ACCENT) {
                    val k = pick.copy(label = md.alpinebox.core.Controls.cleanLabel(label.ifBlank { pick.label }), latch = latch)
                    save(set.copy(rows = rows.mapIndexed { r, l -> if (r == row) l + k else l }))
                    label = ""
                }
                Btn("Add row", Modifier.weight(1f)) { save(set.copy(rows = rows + listOf(emptyList()))); row = rows.size }
            }
            if (rows.size > 1) Btn("Delete row ${row + 1}", Modifier.fillMaxWidth(), Kind.DANGER) {
                save(set.copy(rows = rows.filterIndexed { r, _ -> r != row })); row = 0
            }
        }
    }
    Btn("Use this layout", Modifier.fillMaxWidth(), Kind.ACCENT) { Settings.activeSet = set.name }
}

// ------------------------------------------------------------------ logs, about, support, errors

@Composable
fun LogsContent() {
    val context = LocalContext.current
    var text by remember { mutableStateOf(LogFile.tail()) }
    var onlyProblems by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val lines = text.lines().filter { it.isNotBlank() }
        .filter { !onlyProblems || LogFile.isProblem(it) }.filter { query.isBlank() || it.contains(query, ignoreCase = true) }
    Buttons {
        Btn("All", Modifier.weight(1f), on = !onlyProblems) { onlyProblems = false }
        Btn("Problems", Modifier.weight(1f), on = onlyProblems) { onlyProblems = true }
        Btn("Refresh", Modifier.weight(1f)) { text = LogFile.tail() }
    }
    Field(query, "Search in the log", Modifier.fillMaxWidth()) { query = it }
    Column(Modifier.fillMaxWidth().clip(Adw.small).background(Color.Black).padding(10.dp)) {
        if (lines.isEmpty()) Txt("Nothing here.", color = Adw.Dim, mono = true, size = 12)
        lines.takeLast(400).forEach { Txt(it, size = 11, mono = true, color = if (LogFile.isProblem(it)) Adw.Red else Color(0xFFD0D0D0)) }
    }
    Buttons {
        Btn("Copy", Modifier.weight(1f)) {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("log", lines.joinToString("\n")))
            note = "Copied ${lines.size} lines."
        }
        Btn("Share", Modifier.weight(1f)) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, lines.joinToString("\n").takeLast(150_000))
            context.startActivity(Intent.createChooser(send, "Share log").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        Btn("Clear", Modifier.weight(1f), Kind.DANGER) { LogFile.clear(); Session.log.clear(); text = ""; note = "Cleared." }
    }
    if (note.isNotEmpty()) Txt(note, color = Adw.Dim, size = 13)
}

@Composable
fun AboutPage(onBack: () -> Unit) = AdwPage("About", onBack) {
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.foundation.Image(painterResource(R.drawable.logo), null, Modifier.size(112.dp).clip(Adw.shape))
        Txt("xorriso", size = 28, bold = true)
        Txt("Virtual machines on your phone", color = Adw.Dim)
    }
    Group {
        ActionRow("Version", "2.0")
        ActionRow("Emulator", "QEMU (GPL-2.0), software emulation, no KVM")
        ActionRow("Phone", "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
    }
}

@Composable
fun SupportContent(f: Form) {
    val context = LocalContext.current
    var bug by remember { mutableStateOf("") }
    var done by remember { mutableStateOf("Copy the report and send it to whoever helps you.") }
    Field(bug, "Describe what is not working", Modifier.fillMaxWidth(), lines = 5) { bug = it }
    Buttons {
        Btn("Copy report", Modifier.weight(1f), Kind.ACCENT) {
            val report = (listOf("xorriso: problem", bug, "Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
                "RAM: ${Session.phoneRamMb(context)} MB", "Machine: ${f.config()}", "Log:") + LogFile.tail(30_000).lines().takeLast(120)).joinToString("\n")
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("report", report))
            done = "Copied, with the last lines of the log."
        }
    }
    Txt(done, color = Adw.Dim, size = 14)
}

private val knownErrors = listOf(
    "This APK was built without QEMU" to "The build skipped the QEMU download. Build again with GitHub Actions and check the step \"Download QEMU\".",
    "The emulator stopped" to "Open Logs, filter Problems. The last lines name the reason.",
    "Cannot allocate memory" to "Choose less memory or Auto, and close other apps.",
    "Everything is very slow" to "Phones run the system by software emulation (no KVM). Use a light system such as Alpine, Lubuntu or an old Windows, and wait several minutes for the first boot.",
    "The machine closes in the background" to "Android stops heavy background programs. Keep the app open, and turn off battery saving for xorriso.",
    "This kernel requires an x86-64 CPU" to "A 64-bit system was started in 32-bit mode. Press 64-bit.",
    "No bootable device" to "The file is not a bootable ISO, or it is for another processor. ARM64 needs an arm64 image; 32-bit and 64-bit need x86 images.",
    "UEFI shell instead of the system" to "The ISO does not support UEFI for this processor. Try BIOS, or another image.",
    "Windows 11 does not start" to "It needs TPM and much more speed. It is not supported.",
    "No internet inside the system" to "Turn Network on. Inside the system use DHCP. Ping does not work in this network mode; test with a web page.",
    "A USB flash drive is not visible" to "Android does not give QEMU direct access to physical USB devices without root. Copy an image of the drive and choose it as the USB drive.",
    "Some letters are not typed" to "The keyboard field sends a US layout. Switch the layout inside the system for other languages.",
)

@Composable
fun ErrorsContent() {
    var open by remember { mutableIntStateOf(-1) }
    Group {
        knownErrors.forEachIndexed { i, (name, fix) ->
            ActionRow(name, if (open == i) fix else null, onClick = { open = if (open == i) -1 else i })
        }
    }
}
