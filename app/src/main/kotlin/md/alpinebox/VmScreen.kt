package md.alpinebox

import android.graphics.Paint
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.clip
import md.alpinebox.core.Keys

@Composable
fun VmScreen(open: (Page) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(true) }
    val activity = LocalContext.current as MainActivity
    var keys by remember { mutableStateOf(Settings.keyboardAtStart) }
    var text by remember { mutableStateOf("") }
    val send = { Session.type(text + "\n"); text = "" }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        GuestDisplay()
        if (Session.booting && Settings.bootLog) Column(Modifier.fillMaxSize().padding(8.dp), Arrangement.Bottom) {
            Session.log.takeLast(30).forEach { androidx.compose.foundation.text.BasicText(it,
                style = TextStyle(color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace)) }
        }
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
            Txt(Session.status, Modifier.align(Alignment.TopStart).padding(end = 56.dp), size = 12, maxLines = 2)
            if (Session.booting) LinearProgressIndicator(Modifier.align(Alignment.TopCenter).padding(top = 40.dp).fillMaxWidth(), color = Adw.accent)
            Btn("☰", Modifier.align(Alignment.TopEnd).width(48.dp), on = menu) { menu = !menu }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (menu) Column(Modifier.clip(Adw.shape).background(Color(0xE6242424)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Buttons {
                        Field(text, "Type here", Modifier.weight(1f), onDone = send) { text = it }
                        Btn("Enter", kind = Kind.ACCENT, onClick = send)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                        Btn("Fullscreen", on = full) { full = !full; activity.bars(all = full, statusOnly = false) }
                        Btn("Keys", on = keys) { keys = !keys }
                        Btn("Rotate: ${Settings.vmOrient.label}") {
                            Settings.vmOrient = Orient.entries[(Settings.vmOrient.ordinal + 1) % Orient.entries.size]
                        }
                        Btn("Logs") { open(Page.LOGS) }
                        Btn("Support") { open(Page.SUPPORT) }
                        Btn("Errors") { open(Page.ERRORS) }
                        Btn("Save state") { Session.saveAndExit() }
                        Btn("Restart") { Session.restart() }
                        Btn("Power off", kind = Kind.DANGER) { Session.powerOff() }
                    }
                }
                if (keys) KeyBar()
            }
        }
    }
}

/** The guest screen. Tap = left click, long press = right click, drag = move with button held. */
@Composable
private fun GuestDisplay() {
    val paint = remember { Paint() } // no filtering: sharp pixels
    Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture {
            val first = awaitFirstDown()
            val bitmap = Session.bitmap ?: return@awaitEachGesture
            fun map(x: Float, y: Float): Pair<Int, Int> {
                val scale = minOf(size.width / bitmap.width.toFloat(), size.height / bitmap.height.toFloat())
                return ((x - (size.width - bitmap.width * scale) / 2) / scale).toInt() to
                    ((y - (size.height - bitmap.height * scale) / 2) / scale).toInt()
            }
            var (x, y) = map(first.position.x, first.position.y)
            Session.pointer(x, y, 0)
            var dragging = false
            val start = first.uptimeMillis
            var end = start
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id } ?: break
                end = change.uptimeMillis
                if (!change.pressed) break
                if (!dragging && (change.position - first.position).getDistance() > viewConfiguration.touchSlop) {
                    dragging = true; Session.pointer(x, y, 1)
                }
                if (dragging) { val m = map(change.position.x, change.position.y); x = m.first; y = m.second; Session.pointer(x, y, 1) }
                change.consume()
            }
            if (!dragging) Session.pointer(x, y, if (end - start > Settings.rightClickMs) 4 else 1)
            Session.pointer(x, y, 0)
        }
    }) {
        Session.frame // redraw on every new frame
        val b = Session.bitmap ?: return@Canvas
        val scale = minOf(size.width / b.width, size.height / b.height)
        val left = (size.width - b.width * scale) / 2
        val top = (size.height - b.height * scale) / 2
        drawIntoCanvas {
            it.nativeCanvas.drawBitmap(b, null, android.graphics.RectF(left, top, left + b.width * scale, top + b.height * scale), paint)
        }
    }
}

/** The active layout from Settings: presets or the user's own. Sticky keys stay pressed until tapped again. */
@Composable
private fun KeyBar() {
    val set = Settings.current
    Column(Modifier.fillMaxWidth().clip(Adw.shape).background(Color(0x99000000)).padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        set.rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { k ->
                    Hold(k.label, Modifier.weight(1f).height(44.dp), k.latch) { Session.key(Keys.fromHex(k.hex), it) }
                }
            }
        }
    }
}
