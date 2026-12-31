package com.jewelreels.app.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jewelreels.app.R
import java.util.Locale

/** Interface language. Arabic unless the owner picks English in Settings. */
object Lang {
    var ar by mutableStateOf(true); private set
    fun load(c: Context) { ar = c.getSharedPreferences("ui", 0).getString("lang", "ar") == "ar" }
    fun set(c: Context, arabic: Boolean) { c.getSharedPreferences("ui", 0).edit().putString("lang", if (arabic) "ar" else "en").commit(); ar = arabic }
    fun wrap(c: Context): Context { load(c); val l = Locale(if (ar) "ar" else "en"); return c.createConfigurationContext(android.content.res.Configuration(c.resources.configuration).apply { setLocale(l); setLayoutDirection(l) }) }
}
fun tr(ar: String, en: String) = if (Lang.ar) ar else en

val Display = FontFamily(Font(R.font.el_messiri))
val Body = FontFamily(Font(R.font.tajawal_regular), Font(R.font.tajawal_medium, FontWeight.Medium), Font(R.font.tajawal_bold, FontWeight.Bold))

fun hex(s: String) = runCatching { Color(android.graphics.Color.parseColor(s)) }.getOrDefault(Color(0xFFD9B777))

@Composable
fun JewelTheme(dark: Boolean, accentHex: String, content: @Composable () -> Unit) {
    val a = hex(accentHex)
    val c = if (dark) darkColorScheme(
        primary = a, onPrimary = Color(0xFF1A1307), primaryContainer = Color(0xFF2B2417), onPrimaryContainer = Color(0xFFF3E3BF), secondary = Color(0xFF4FA583), onSecondary = Color(0xFF04150E),
        secondaryContainer = Color(0xFF332A1A), onSecondaryContainer = Color(0xFFF3E3BF), background = Color(0xFF0C0B0A), onBackground = Color(0xFFF4EFE7), surface = Color(0xFF0C0B0A), onSurface = Color(0xFFF4EFE7),
        surfaceVariant = Color(0xFF1D1B18), onSurfaceVariant = Color(0xFFB9B0A3), outline = Color(0xFF4A443B), outlineVariant = Color(0xFF2B2824), surfaceContainer = Color(0xFF161412), surfaceContainerLow = Color(0xFF141210),
        surfaceContainerHigh = Color(0xFF1F1C19), surfaceContainerHighest = Color(0xFF282420), error = Color(0xFFE58A78), onError = Color(0xFF2A0A05),
    ) else lightColorScheme(
        primary = Color(0xFF7D5A1C), onPrimary = Color.White, primaryContainer = Color(0xFFF3E4C4), onPrimaryContainer = Color(0xFF3A2805), secondary = Color(0xFF1F6B4D), secondaryContainer = Color(0xFFF0E2C6), onSecondaryContainer = Color(0xFF3A2805),
        background = Color(0xFFFAF7F2), onBackground = Color(0xFF1D1A16), surface = Color(0xFFFAF7F2), onSurface = Color(0xFF1D1A16), surfaceVariant = Color(0xFFEFE9DF), onSurfaceVariant = Color(0xFF5E564A), outline = Color(0xFFB6AB9A), outlineVariant = Color(0xFFDDD4C6),
        surfaceContainer = Color(0xFFF3EEE5), surfaceContainerLow = Color(0xFFF6F2EA), surfaceContainerHigh = Color(0xFFEDE6DA), surfaceContainerHighest = Color(0xFFE7DFD1),
    )
    fun s(f: FontFamily, size: Int, line: Int, w: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = f, fontSize = size.sp, lineHeight = line.sp, fontWeight = w)
    val t = Typography(
        headlineLarge = s(Display, 32, 44), headlineMedium = s(Display, 26, 38), headlineSmall = s(Display, 22, 32), titleLarge = s(Display, 20, 30), titleMedium = s(Body, 17, 25, FontWeight.Bold), titleSmall = s(Body, 15, 22, FontWeight.Medium),
        bodyLarge = s(Body, 17, 27), bodyMedium = s(Body, 15, 24), bodySmall = s(Body, 13, 20), labelLarge = s(Body, 15, 22, FontWeight.Medium), labelMedium = s(Body, 13, 19, FontWeight.Medium), labelSmall = s(Body, 12, 17, FontWeight.Medium),
    )
    MaterialTheme(colorScheme = c, typography = t, shapes = Shapes(extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(8.dp), medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp)), content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, back: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, bottom: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) = Scaffold(
    topBar = {
        TopAppBar(title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("رجوع", "Back")) } }, actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background))
    }, bottomBar = bottom, content = content,
)

@Composable
fun GoldButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    val a = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)
    val brush = if (enabled) Brush.linearGradient(listOf(lerpWhite(a, .42f), a, lerpBlack(a, .16f))) else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.surfaceContainerHighest))
    val on = if (enabled) (if (a.red * .3f + a.green * .59f + a.blue * .11f > .5f) Color(0xFF1A1307) else Color.White) else MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.heightIn(min = 54.dp).clip(shape).background(brush).clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = on, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, color = on, style = MaterialTheme.typography.titleMedium)
    }
}
private fun lerpWhite(c: Color, k: Float) = androidx.compose.ui.graphics.lerp(c, Color.White, k)
private fun lerpBlack(c: Color, k: Float) = androidx.compose.ui.graphics.lerp(c, Color.Black, k)

@Composable
fun <T> Chips(list: List<T>, selected: T?, label: (T) -> String, modifier: Modifier = Modifier, edge: Int = 16, onPick: (T) -> Unit) =
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = edge.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list) { x -> FilterChip(x == selected, { onPick(x) }, { Text(label(x)) }, border = BorderStroke(1.dp, if (x == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) }
    }

@Composable
fun Label(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Knob(label: String, value: Float, range: ClosedFloatingPointRange<Float>, show: (Float) -> String = { "${(it * 100).toInt()}%" }, onChange: (Float) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(104.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
        Slider(value.coerceIn(range), onChange, Modifier.weight(1f), valueRange = range)
        Text(show(value), Modifier.width(56.dp).padding(start = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }

@Composable
fun Toggle(label: String, on: Boolean, note: String? = null, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!on) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label, style = MaterialTheme.typography.bodyLarge); if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.width(12.dp)); Switch(on, onChange)
    }

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, lines: Int = 1, onChange: (String) -> Unit) {
    // Local copy: persisted values come back asynchronously and would otherwise move the cursor.
    var v by remember { mutableStateOf(value) }
    LaunchedEffect(value) { if (value != v && v.isEmpty()) v = value }
    OutlinedTextField(v, { v = it; onChange(it) }, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = lines == 1, minLines = lines, shape = RoundedCornerShape(12.dp))
}

@Composable
fun Swatches(list: List<String>, selected: String, onPick: (String) -> Unit) = LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    items(list) { c -> Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(hex(c)).border(if (c.equals(selected, true)) 3.dp else 1.dp, if (c.equals(selected, true)) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline, RoundedCornerShape(50)).clickable(onClickLabel = c) { onPick(c) }) }
}

fun time(ms: Float) = String.format(Locale.US, "%d:%04.1f", (ms / 60000).toInt(), ms % 60000 / 1000)
