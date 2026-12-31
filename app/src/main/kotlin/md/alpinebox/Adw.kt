package md.alpinebox

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Libadwaita (dark) look: flat header bar, boxed lists, rounded cards, one accent colour. */
object Adw {
    val Window = Color(0xFF242424)
    val Header = Color(0xFF303030)
    val View = Color(0xFF1E1E1E)
    val Card = Color(0xFF303030)
    val Field = Color(0xFF3D3D3D)
    val Fg = Color.White
    val Dim = Color(0xFF9A9996)
    val Red = Color(0xFFFF7B63)
    val Green = Color(0xFF8FF0A4)
    val Yellow = Color(0xFFF8E45C)
    val Line = Color(0xFF1A1A1A)
    val accent: Color get() = Settings.accentColor
    val shape: RoundedCornerShape get() = RoundedCornerShape(Settings.radius.dp)
    val small: RoundedCornerShape get() = RoundedCornerShape((Settings.radius * 0.7f).dp)
}

@Composable
fun Txt(text: String, modifier: Modifier = Modifier, size: Int = 15, bold: Boolean = false, center: Boolean = false,
        color: Color = Adw.Fg, mono: Boolean = false, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = TextStyle(color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default))

enum class Kind { NORMAL, ACCENT, DANGER }

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, kind: Kind = Kind.NORMAL, on: Boolean = false, enabled: Boolean = true,
        onClick: () -> Unit) {
    val bg = when {
        kind == Kind.ACCENT || on -> Adw.accent
        kind == Kind.DANGER -> Color(0x33E01B24)
        else -> Adw.Field
    }
    val fg = if (kind == Kind.DANGER) Adw.Red else Adw.Fg
    Box(modifier.heightIn(min = 40.dp).clip(Adw.small).background(bg).clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 8.dp), Alignment.Center) {
        Txt(text, bold = true, center = true, color = if (enabled) fg else Adw.Dim, size = 14)
    }
}

@Composable
fun Buttons(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content)

/** A key that stays pressed while the finger is down (or, with [latch], until it is tapped again). */
@Composable
fun Hold(text: String, modifier: Modifier, latch: Boolean = false, onPress: (Boolean) -> Unit) {
    var down by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(onPress)
    Box(modifier.clip(Adw.small).background(if (down) Adw.accent else Color(0xCC303030))
        .pointerInput(latch) {
            awaitEachGesture {
                awaitFirstDown()
                if (latch) {
                    waitForUpOrCancellation()
                    down = !down; latest(down)
                } else {
                    down = true; latest(true)
                    try { waitForUpOrCancellation() } finally { down = false; latest(false) }
                }
            }
        }, Alignment.Center) { Txt(text, bold = true, size = 14) }
}

@Composable
fun Field(value: String, hint: String, modifier: Modifier = Modifier, lines: Int = 1, mono: Boolean = false,
          onDone: () -> Unit = {}, onChange: (String) -> Unit) =
    BasicTextField(value, onChange, modifier.heightIn(min = 44.dp).clip(Adw.small).background(Adw.Field).padding(12.dp),
        textStyle = TextStyle(color = Adw.Fg, fontSize = 15.sp, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default),
        singleLine = lines == 1, minLines = lines, cursorBrush = SolidColor(Adw.Fg),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = if (lines == 1) ImeAction.Done else ImeAction.Default),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Txt(hint, color = Adw.Dim); inner()
        } })

// ------------------------------------------------------------------ page, header, lists

@Composable
fun HeaderBar(title: String, onBack: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Box(Modifier.fillMaxWidth().background(Adw.Header)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) Box(Modifier.size(40.dp).clip(Adw.small).clickable(onClick = onBack), Alignment.Center) { Txt("‹", size = 26, bold = true) }
            else Spacer(Modifier.width(40.dp))
            Txt(title, Modifier.weight(1f), size = 16, bold = true, center = true, maxLines = 1)
            Row(Modifier.widthIn(min = 40.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
    }
}

@Composable
fun AdwPage(title: String, onBack: (() -> Unit)?, trailing: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().background(Adw.Window)) {
        HeaderBar(title, onBack, trailing)
        Box(Modifier.fillMaxWidth().weight(1f), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxHeight().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        }
    }

/** A boxed list: rows on cards with a thin dark line between them. */
@Composable
fun Group(title: String? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) Txt(title, Modifier.padding(start = 6.dp), size = 13, bold = true, color = Adw.Dim)
        Column(Modifier.fillMaxWidth().clip(Adw.shape).background(Adw.Line), verticalArrangement = Arrangement.spacedBy(1.dp), content = content)
    }

@Composable
fun ActionRow(title: String, subtitle: String? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) =
    Row(
        Modifier.fillMaxWidth().background(Adw.Card).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(title)
            if (!subtitle.isNullOrEmpty()) Txt(subtitle, size = 13, color = Adw.Dim)
        }
        trailing?.invoke()
    }

@Composable
fun SwitchRow(title: String, subtitle: String? = null, value: Boolean, onChange: (Boolean) -> Unit) =
    ActionRow(title, subtitle, onClick = { onChange(!value) }) {
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Adw.accent, checkedThumbColor = Color.White,
            uncheckedTrackColor = Adw.Field, uncheckedThumbColor = Adw.Dim, uncheckedBorderColor = Adw.Field))
    }

@Composable
fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, value: T, subtitle: String? = null, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ActionRow(title, subtitle, onClick = { open = true }) {
        Box {
            Txt((options.firstOrNull { it.first == value }?.second ?: "$value") + "  ▾", color = Adw.Dim)
            DropdownMenu(open, { open = false }) {
                options.forEach { (v, t) -> DropdownMenuItem({ Text(t) }, { onPick(v); open = false }) }
            }
        }
    }
}

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, onChange: (Float) -> Unit) =
    Row(Modifier.fillMaxWidth().background(Adw.Card).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Txt(title, Modifier.width(110.dp))
        Slider(value, onChange, Modifier.weight(1f), valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Adw.accent, activeTrackColor = Adw.accent, inactiveTrackColor = Adw.Field))
        Txt(shown, color = Adw.Dim, size = 13)
    }

/** A sheet over the current screen (Support, Errors, Logs while a machine runs). */
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(indication = null, interactionSource = null, onClick = onClose),
        Alignment.Center) {
        Column(Modifier.widthIn(max = 640.dp).safeDrawingPadding().padding(10.dp).clip(Adw.shape).background(Adw.Window)
            .clickable(indication = null, interactionSource = null) {}) {
            HeaderBar(title, null) { Box(Modifier.size(40.dp).clip(Adw.small).clickable(onClick = onClose), Alignment.Center) { Txt("✕", size = 18) } }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
