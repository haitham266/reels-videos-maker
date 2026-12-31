package com.jewelreels.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.jewelreels.app.engine.ExportOptions
import com.jewelreels.app.engine.Exporter
import com.jewelreels.app.engine.PreviewPlayer
import com.jewelreels.app.export.ExportQueue
import com.jewelreels.app.export.Failure
import com.jewelreels.app.export.JobState
import com.jewelreels.core.*

private enum class Tab { SCENE, TEXT, LOGO, SOUND, LOOK, FX }
private fun Tab.label() = when (this) { Tab.SCENE -> tr("المشهد", "Scene"); Tab.TEXT -> tr("النص", "Text"); Tab.LOGO -> tr("الشعار", "Logo"); Tab.SOUND -> tr("الصوت", "Sound"); Tab.LOOK -> tr("اللون", "Colour"); Tab.FX -> tr("المؤثرات", "Effects") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(m: AppModel, back: () -> Unit, openOther: (String) -> Unit) {
    val e: EditorModel = hiltViewModel()
    val pr by e.project.collectAsState(); val sel by e.selected.collectAsState(); val note by e.note.collectAsState(); val working by e.working.collectAsState()
    val s by m.settings.collectAsState(); val u by e.canUndo.collectAsState(); val r by e.canRedo.collectAsState()
    val p = pr
    if (p == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { note?.let { Text(it) } ?: CircularProgressIndicator() }; return }
    val player = rememberPlayer(); val missing by player.missing.collectAsState()
    var tab by remember { mutableStateOf(Tab.SCENE) }; var menu by remember { mutableStateOf(false) }; var export by remember { mutableStateOf(false) }; var full by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf<String?>(null) }; var rename by remember { mutableStateOf<String?>(null) }; var aspect by remember { mutableStateOf(false) }
    val add = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { if (it.isNotEmpty()) e.addMedia(it, false) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(note) { note?.let { snack.showSnackbar(it); e.note.value = null } }
    if (full) {
        BackHandler { full = false }
        Box(Modifier.fillMaxSize().background(Color.Black)) { ReelView(player, p, Modifier.fillMaxSize()); Transport(player, p.durationMs, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().background(Color(0x99000000))); IconButton({ full = false }, Modifier.align(Alignment.TopStart).statusBarsPadding()) { Icon(Icons.Rounded.CloseFullscreen, tr("تصغير", "Exit full screen"), tint = Color.White) } }
        return
    }
    Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("رجوع", "Back")) }
            IconButton(e::undo, enabled = u) { Icon(Icons.AutoMirrored.Rounded.Undo, tr("تراجع", "Undo")) }
            IconButton(e::redo, enabled = r) { Icon(Icons.AutoMirrored.Rounded.Redo, tr("إعادة", "Redo")) }
            Spacer(Modifier.weight(1f)); if (working) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            IconButton({ full = true }) { Icon(Icons.Rounded.OpenInFull, tr("ملء الشاشة", "Full screen")) }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, tr("المزيد", "More")) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(tr("نسخة مختلفة من المشروع", "Make a different version")) }, { menu = false; player.pause(); e.variation(openOther) }, leadingIcon = { Icon(Icons.Rounded.Casino, null) })
                    DropdownMenuItem({ Text(tr("مقاس الفيديو والمدة", "Frame size and length")) }, { menu = false; aspect = true }, leadingIcon = { Icon(Icons.Rounded.AspectRatio, null) })
                    DropdownMenuItem({ Text(tr("احفظ الإطار الحالي كغلاف", "Save this frame as a cover")) }, { menu = false; e.saveCoverImage(player.position.value) }, leadingIcon = { Icon(Icons.Rounded.Image, null) })
                    DropdownMenuItem({ Text(tr("احفظه كقالب", "Save as template")) }, { menu = false; name = p.name }, leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, null) })
                    DropdownMenuItem({ Text(tr("إعادة التسمية", "Rename")) }, { menu = false; rename = p.name }, leadingIcon = { Icon(Icons.Rounded.Edit, null) })
                }
            }
            Button({ player.pause(); export = true }, Modifier.padding(end = 8.dp).testTag("export"), shape = RoundedCornerShape(12.dp)) { Text(tr("تصدير", "Export")) }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            ReelView(player, p, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), safe = s?.safeZones == true)
            Transport(player, p.durationMs)
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(p.scenes, { _, x -> x.id }) { i, x ->
                    Box(Modifier.width((34 + x.durationMs / 70).coerceIn(52, 120).dp).height(62.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).border(if (i == sel) 2.dp else 0.dp, if (i == sel) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp)).clickable { e.selected.value = i; player.pause(); player.seek(p.startOf(i) + Timeline.halfOf(p, i) + 1f); tab = Tab.SCENE }.testTag("scene$i")) {
                        if (x.media != null) AsyncImage(Uri.parse(x.media!!.uri), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(if (x.isEnd) Icons.Rounded.Diamond else Icons.Rounded.Contrast, null, Modifier.align(Alignment.Center), tint = MaterialTheme.colorScheme.primary)
                        if (x.media?.uri in missing) Icon(Icons.Rounded.BrokenImage, tr("ملف مفقود", "Missing file"), Modifier.align(Alignment.Center), tint = MaterialTheme.colorScheme.error)
                        Text(String.format(java.util.Locale.US, "%.1f", x.durationMs / 1000f), Modifier.align(Alignment.BottomEnd).background(Color(0x99000000)).padding(horizontal = 4.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
                item { Box(Modifier.size(62.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable { add.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }, Alignment.Center) { Icon(Icons.Rounded.Add, tr("إضافة مشهد", "Add scene"), tint = MaterialTheme.colorScheme.primary) } }
            }
            PrimaryScrollableTabRow(tab.ordinal, edgePadding = 8.dp, containerColor = MaterialTheme.colorScheme.background, divider = {}) { Tab.entries.forEach { t -> Tab(t == tab, { tab = t }, Modifier.testTag("tab-${t.name}"), text = { Text(t.label()) }) } }
            Column(Modifier.fillMaxWidth().height(264.dp).background(MaterialTheme.colorScheme.surfaceContainerLow).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
                when (tab) {
                    Tab.SCENE -> p.scenes.getOrNull(sel)?.let { ScenePanel(e, p, it, sel, it.media?.uri in missing) { player.position.value } }
                    Tab.TEXT -> TextPanel(e, p, player); Tab.LOGO -> LogoPanel(e, p); Tab.SOUND -> SoundPanel(e, p, player); Tab.LOOK -> LookPanel(e, p); Tab.FX -> FxPanel(e, p, sel)
                }
            }
        }
    }
    name?.let { n -> Ask(tr("اسم القالب", "Template name"), n, { name = null }) { e.saveTemplate(it); name = null } }
    rename?.let { n -> Ask(tr("اسم المشروع", "Project name"), n, { rename = null }) { v -> e.edit { it.copy(name = v) }; rename = null } }
    if (aspect) FrameDialog(e, p) { aspect = false }
    if (export) ExportSheet(m, e, p) { export = false }
}

@Composable
private fun Ask(title: String, start: String, close: () -> Unit, ok: (String) -> Unit) { var v by remember { mutableStateOf(start) }; AlertDialog(close, { TextButton({ ok(v) }, enabled = v.isNotBlank()) { Text(tr("حفظ", "Save")) } }, dismissButton = { TextButton(close) { Text(tr("إلغاء", "Cancel")) } }, title = { Text(title) }, text = { OutlinedTextField(v, { v = it }, singleLine = true) }) }

@Composable
private fun FrameDialog(e: EditorModel, p: Project, close: () -> Unit) {
    val sizes = listOf("9:16" to (1080 to 1920), "4:5" to (1080 to 1350), "3:4" to (1080 to 1440), "1:1" to (1080 to 1080), "4:3" to (1440 to 1080), "16:9" to (1920 to 1080), "21:9" to (2520 to 1080))
    AlertDialog(close, { TextButton(close) { Text(tr("تم", "Done")) } }, title = { Text(tr("المقاس والمدة", "Frame and length")) }, text = {
        Column {
            Chips(sizes, sizes.find { it.second == p.width to p.height }, { it.first }, edge = 0) { x -> e.edit { it.copy(width = x.second.first, height = x.second.second) } }
            Spacer(Modifier.height(12.dp)); Text(tr("المدة الكلية", "Total length"), style = MaterialTheme.typography.titleSmall)
            Chips(listOf(8, 10, 15, 20, 30, 45, 60), (p.durationMs / 1000f).let { d -> listOf(8, 10, 15, 20, 30, 45, 60).find { kotlin.math.abs(it - d) < .05f } }, { tr("$it ث", "$it s") }, edge = 0) { d -> e.edit { Timeline.withDuration(it, d * 1000) } }
        }
    })
}

@Composable
private fun RowScope.Act(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tag: String = "", enabled: Boolean = true, onClick: () -> Unit) =
    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(enabled, onClick = onClick).testTag(tag).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val c = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
        Icon(icon, null, tint = c); Text(label, style = MaterialTheme.typography.labelSmall, color = c, maxLines = 1)
    }

@Composable
private fun ScenePanel(e: EditorModel, p: Project, s: Scene, i: Int, lost: Boolean, now: () -> Float) {
    val swap = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) e.addMedia(listOf(it), true) }
    var point by remember { mutableStateOf(false) }
    val replace = { swap.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
    if (lost) Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.error.copy(.16f)).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text(tr("لم يعد هذا الملف متاحاً في المعرض", "This file is no longer in the gallery"), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall); TextButton(replace) { Text(tr("اختر بديلاً", "Choose another")) } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        val rtl = Lang.ar
        Act(if (rtl) Icons.Rounded.KeyboardArrowRight else Icons.Rounded.KeyboardArrowLeft, tr("قدّم", "Earlier"), "earlier", i > 0 && !s.isEnd) { e.move(-1) }
        Act(if (rtl) Icons.Rounded.KeyboardArrowLeft else Icons.Rounded.KeyboardArrowRight, tr("أخّر", "Later"), "later", !s.isEnd && p.scenes.getOrNull(i + 1)?.isEnd == false) { e.move(1) }
        Act(Icons.Rounded.SwapHoriz, tr("استبدال", "Replace"), enabled = !s.isEnd, onClick = replace)
        Act(Icons.Rounded.ContentCut, tr("تقسيم", "Split")) { e.splitScene(now()) }
        Act(Icons.Rounded.ContentCopy, tr("نسخ", "Copy")) { e.duplicateScene() }
        Act(Icons.Rounded.Delete, tr("حذف", "Delete"), enabled = p.scenes.size > 1) { e.removeScene() }
    }
    Knob(tr("المدة", "Length"), s.durationMs / 1000f, .3f..12f, { String.format(java.util.Locale.US, "%.1f", it) }) { v -> e.scene("dur") { it.copy(durationMs = (v * 1000).toInt()) } }
    if (s.media != null) {
        Label(tr("حركة الكاميرا", "Camera move"))
        Chips(MotionType.entries.toList(), s.motion.type, { it.label() }, Modifier.testTag("motions")) { t -> e.scene { it.copy(motion = it.motion.copy(type = t, keys = if (t == MotionType.CUSTOM && it.motion.keys.isEmpty()) listOf(CamKey(0f, 1.05f), CamKey(1f, 1.6f, (it.focus ?: it.media!!.focus).x, (it.focus ?: it.media!!.focus).y)) else it.motion.keys)) } }
        if (s.motion.type == MotionType.CUSTOM) s.motion.keys.sortedBy { it.t }.forEachIndexed { n, k ->
            fun set(key: String, f: (CamKey) -> CamKey) = e.scene("k$n$key") { it.copy(motion = it.motion.copy(keys = it.motion.keys.sortedBy { q -> q.t }.mapIndexed { a, b -> if (a == n) f(b) else b })) }
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text(tr("نقطة ${n + 1}", "Key ${n + 1}"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall); if (s.motion.keys.size > 2) IconButton({ e.scene { it.copy(motion = it.motion.copy(keys = it.motion.keys - k)) } }) { Icon(Icons.Rounded.Close, tr("حذف", "Delete")) } }
            Knob(tr("الموضع الزمني", "Time"), k.t, 0f..1f) { v -> set("t") { it.copy(t = v) } }; Knob(tr("التكبير", "Zoom"), k.zoom, 1f..4f, { String.format(java.util.Locale.US, "%.1f×", it) }) { v -> set("z") { it.copy(zoom = v) } }
            Knob(tr("أفقي", "Across"), k.x, 0f..1f) { v -> set("x") { it.copy(x = v) } }; Knob(tr("عمودي", "Down"), k.y, 0f..1f) { v -> set("y") { it.copy(y = v) } }; Knob(tr("الدوران", "Rotation"), k.rot, -30f..30f, { "${it.toInt()}°" }) { v -> set("r") { it.copy(rot = v) } }
        } else { Knob(tr("شدة الحركة", "Strength"), s.motion.intensity, .1f..1.5f) { v -> e.scene("int") { it.copy(motion = it.motion.copy(intensity = v)) } } }
        if (s.motion.type == MotionType.CUSTOM) TextButton({ e.scene { it.copy(motion = it.motion.copy(keys = it.motion.keys + CamKey(.5f, 1.4f))) } }, Modifier.padding(horizontal = 8.dp)) { Text(tr("إضافة نقطة حركة", "Add keyframe")) }
        Label(tr("منحنى السرعة", "Speed curve")); Chips(Easing.entries.toList(), s.motion.easing, { it.label() }) { v -> e.scene { it.copy(motion = it.motion.copy(easing = v)) } }
        Toggle(tr("عكس الاتجاه", "Reverse direction"), s.motion.reverse) { v -> e.scene { it.copy(motion = it.motion.copy(reverse = v)) } }
        TextButton({ point = true }, Modifier.padding(horizontal = 8.dp)) { Icon(Icons.Rounded.CenterFocusStrong, null); Spacer(Modifier.width(8.dp)); Text(tr("حدد القطعة يدوياً", "Mark the piece by hand")) }
        Toggle(tr("إظهار الصورة كاملة فوق خلفية", "Show the whole picture on a background"), s.fit == Fit.CARD) { v -> e.scene { it.copy(fit = if (v) Fit.CARD else Fit.COVER) } }
        if (s.media!!.kind == MediaKind.VIDEO) {
            Knob(tr("بداية المقطع", "Clip start"), s.trimStartMs / 1000f, 0f..(s.media!!.durationMs / 1000f - .3f).coerceAtLeast(.4f), { String.format(java.util.Locale.US, "%.1f", it) }) { v -> e.scene("trim") { it.copy(trimStartMs = (v * 1000).toLong()) } }
            Label(tr("السرعة", "Speed")); Chips(listOf(.25f, .5f, .75f, 1f, 1.5f, 2f), s.speed, { "${it}×" }) { v -> e.scene { it.copy(speed = v) } }
            Toggle(tr("إبقاء صوت المقطع", "Keep the clip's sound"), s.keepAudio, if (s.speed != 1f) tr("يعمل عند السرعة العادية فقط", "Only at normal speed") else null) { v -> e.scene { it.copy(keepAudio = v) } }
        }
    }
    if (i > 0) {
        Label(tr("الانتقال إلى هذا المشهد", "Transition into this scene"))
        Chips(TransitionType.entries.toList(), s.transition.type, { it.label() }) { t -> e.scene { it.copy(transition = it.transition.copy(type = t, ms = if (it.transition.ms < 100) 500 else it.transition.ms)) } }
        if (s.transition.type != TransitionType.CUT) { Knob(tr("مدة الانتقال", "Transition length"), s.transition.ms / 1000f, .1f..2f, { String.format(java.util.Locale.US, "%.1f", it) }) { v -> e.scene("tr") { it.copy(transition = it.transition.copy(ms = (v * 1000).toInt())) } }
            TextButton({ e.edit { q -> q.copy(scenes = q.scenes.mapIndexed { n, x -> if (n == 0) x else x.copy(transition = s.transition) }) } }, Modifier.padding(horizontal = 8.dp)) { Text(tr("طبّقه على كل المشاهد", "Apply to all scenes")) } }
    }
    Label(tr("خلفية المشهد", "Scene background")); Chips(listOf<Background?>(null) + backgrounds.map { it.first }, s.bg, { b -> if (b == null) tr("خلفية المشروع", "Project background") else backgrounds.first { it.first == b }.second() }) { b -> e.scene { it.copy(bg = b) } }
    if (point && s.media != null) FocusDialog(s, { point = false }) { pt -> e.scene { it.copy(focus = pt) } }
}

/** Manual correction of the detected piece: tap it. */
@Composable
private fun FocusDialog(s: Scene, close: () -> Unit, set: (Pt?) -> Unit) = Dialog(close) {
    val md = s.media!!; var f by remember { mutableStateOf(s.focus ?: md.focus) }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(16.dp)) {
            Text(tr("اضغط على أهم نقطة في القطعة", "Tap the most important point of the piece"), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(12.dp))
            val ratio = if (md.width > 0 && md.height > 0) md.width.toFloat() / md.height else .75f
            CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
                BoxWithConstraints(Modifier.heightIn(max = 420.dp).aspectRatio(ratio, ratio < .8f).clip(RoundedCornerShape(10.dp)).pointerInput(Unit) { detectTapGestures { o -> f = Pt((o.x / size.width).coerceIn(0f, 1f), (o.y / size.height).coerceIn(0f, 1f)); set(f) } }) {
                    AsyncImage(Uri.parse(md.uri), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    Icon(Icons.Rounded.CenterFocusStrong, null, Modifier.offset(maxWidth * f.x - 18.dp, maxHeight * f.y - 18.dp).size(36.dp), tint = Color(0xFFFFD98A))
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.End) { TextButton({ set(null); f = md.focus }) { Text(tr("التحديد التلقائي", "Use automatic")) }; TextButton(close) { Text(tr("تم", "Done")) } }
        }
    }
}

@Composable
private fun TextPanel(e: EditorModel, p: Project, player: PreviewPlayer) {
    var id by remember { mutableStateOf(p.texts.firstOrNull()?.id) }; val t = p.texts.find { it.id == id }
    LazyRow(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { AssistChip({ val at = player.position.value.toInt().coerceAtMost((p.durationMs - 1500).coerceAtLeast(0)); val n = TextLayer("x${System.nanoTime()}", tr("نص جديد", "New text"), at, (at + 3000).coerceAtMost(p.durationMs), font = e.brand.value.font); e.edit { it.copy(texts = it.texts + n) }; id = n.id; player.pause(); player.seek(at + 1200f) }, { Text(tr("إضافة نص", "Add text")) }, Modifier.testTag("addText"), leadingIcon = { Icon(Icons.Rounded.Add, null) }) }
        itemsIndexed(p.texts, { _, x -> x.id }) { _, x -> FilterChip(x.id == id, { id = x.id; player.pause(); player.seek(minOf(x.startMs + 1200f, x.endMs - 50f)) }, { Text(x.text.take(22)) }) }
    }
    if (t == null) return
    fun set(k: String? = null, f: (TextLayer) -> TextLayer) = e.edit(k?.let { it + t.id }) { q -> q.copy(texts = q.texts.map { if (it.id == t.id) f(it) else it }) }
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { key(t.id) { Field(tr("النص", "Text"), t.text, Modifier.weight(1f).testTag("textField"), 2) { v -> set("txt") { it.copy(text = v) } } }; IconButton({ e.edit { q -> q.copy(texts = q.texts.filter { it.id != t.id }) }; id = null }) { Icon(Icons.Rounded.Delete, tr("حذف النص", "Delete text")) } }
    Label(tr("اللون", "Style")); Chips(TextStyle.entries.toList(), t.style, { it.label() }) { v -> set { it.copy(style = v) } }
    Label(tr("الخط", "Font")); Chips(FontKey.entries.toList(), t.font, { it.label() }) { v -> set { it.copy(font = v) } }
    Label(tr("طريقة الظهور", "Entrance")); Chips(TextAnim.entries.toList(), t.anim, { it.label() }) { v -> set { it.copy(anim = v) } }
    Knob(tr("الحجم", "Size"), t.size, .02f..0.2f, { "${(it * 1000).toInt()}" }) { v -> set("size") { it.copy(size = v) } }
    Knob(tr("عمودي", "Down"), t.y, .05f.. .95f) { v -> set("y") { it.copy(y = v) } }; Knob(tr("أفقي", "Across"), t.x, .05f.. .95f) { v -> set("x") { it.copy(x = v) } }
    Knob(tr("يظهر عند", "Appears at"), t.startMs / 1000f, 0f..(p.durationMs / 1000f), { time(it * 1000) }) { v -> set("a") { it.copy(startMs = (v * 1000).toInt().coerceAtMost(it.endMs - 300)) } }
    Knob(tr("يختفي عند", "Ends at"), t.endMs / 1000f, 0f..(p.durationMs / 1000f), { time(it * 1000) }) { v -> set("b") { it.copy(endMs = (v * 1000).toInt().coerceAtLeast(it.startMs + 300)) } }
    Toggle(tr("لمعة تمر على النص", "Shine across the text"), t.shine) { v -> set { it.copy(shine = v) } }; Toggle(tr("ظل", "Shadow"), t.shadow) { v -> set { it.copy(shadow = v) } }; Toggle(tr("حدود", "Outline"), t.outline) { v -> set { it.copy(outline = v) } }
}

@Composable
private fun LogoPanel(e: EditorModel, p: Project) {
    val l = p.logo
    Toggle(tr("إظهار الشعار", "Show logo"), l != null) { if (it) e.useBrandLogo() else e.edit { q -> q.copy(logo = null) } }
    if (l == null) return
    fun set(k: String? = null, f: (LogoLayer) -> LogoLayer) = e.edit(k) { q -> q.copy(logo = q.logo?.let(f)) }
    Label(tr("الحركة", "Animation")); Chips(LogoAnim.entries.toList(), l.anim, { it.label() }) { v -> set { it.copy(anim = v) } }
    Knob(tr("الحجم", "Size"), l.size, .08f..0.95f) { v -> set("ls") { it.copy(size = v) } }; Knob(tr("عمودي", "Down"), l.y, .05f.. .95f) { v -> set("ly") { it.copy(y = v) } }; Knob(tr("أفقي", "Across"), l.x, .05f.. .95f) { v -> set("lx") { it.copy(x = v) } }; Knob(tr("الشفافية", "Opacity"), l.alpha, .1f..1f) { v -> set("la") { it.copy(alpha = v) } }
    Knob(tr("يظهر عند", "Appears at"), l.startMs / 1000f, 0f..(p.durationMs / 1000f), { time(it * 1000) }) { v -> set("l0") { it.copy(startMs = (v * 1000).toInt().coerceAtMost(it.endMs - 300)) } }
    Knob(tr("يختفي عند", "Ends at"), l.endMs / 1000f, 0f..(p.durationMs / 1000f), { time(it * 1000) }) { v -> set("l1") { it.copy(endMs = (v * 1000).toInt().coerceAtLeast(it.startMs + 300)) } }
}

@Composable
private fun SoundPanel(e: EditorModel, p: Project, player: PreviewPlayer) {
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(e::setMusic) }; val mu = p.music
    Row(Modifier.fillMaxWidth().clickable { pick.launch(arrayOf("audio/*")) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Text(mu?.name ?: tr("اختر ملفاً صوتياً من هاتفك", "Choose an audio file on your phone"), Modifier.weight(1f)); if (mu != null) IconButton({ e.edit { it.copy(music = null) } }) { Icon(Icons.Rounded.Close, tr("إزالة الموسيقى", "Remove music")) } }
    if (mu == null) return
    fun set(k: String, f: (MusicTrack) -> MusicTrack) = e.edit(k) { q -> q.copy(music = q.music?.let(f)) }
    val pos by player.position.collectAsState(); val gold = MaterialTheme.colorScheme.primary; val grey = MaterialTheme.colorScheme.outline
    // Beats above, cuts below, playhead across: shows at a glance whether the cuts sit on the music.
    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(34.dp)) {
            val t = p.durationMs.toFloat().coerceAtLeast(1f)
            fun line(ms: Float, y0: Float, y1: Float, c: Color, w: Float) = drawLine(c, androidx.compose.ui.geometry.Offset(ms / t * size.width, y0 * size.height), androidx.compose.ui.geometry.Offset(ms / t * size.width, y1 * size.height), w.dp.toPx())
            mu.beats.forEach { line(it.toFloat(), .05f, .45f, gold, 1.5f) }; (1..p.scenes.lastIndex).forEach { line(p.startOf(it).toFloat(), .55f, .95f, grey, 3f) }; line(pos, 0f, 1f, Color.White, 1f)
        }
    }
    Text(if (mu.beats.isEmpty()) tr("لا نقاط مزامنة بعد", "No sync points yet") else if (mu.manual) tr("${mu.beats.size} نقطة وضعتها بيدك", "${mu.beats.size} points placed by you") else tr("${mu.beats.size} نبضة، ${mu.bpm.toInt()} في الدقيقة", "${mu.beats.size} beats, ${mu.bpm.toInt()} BPM"), Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
    Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        Button({ e.beatSync() }, Modifier.weight(1f).testTag("beatSync")) { Text(tr("مزامنة تلقائية", "Auto sync"), maxLines = 1) }
        OutlinedButton({ e.tapBeat(player.position.value) }, Modifier.weight(1f).testTag("tapBeat")) { Text(tr("نقطة هنا", "Point here"), maxLines = 1) }
    }
    if (mu.beats.isNotEmpty()) Row(Modifier.padding(horizontal = 8.dp)) { TextButton({ e.snapToPoints() }) { Text(tr("انقل القصّات إلى النقاط", "Move cuts to the points")) }; TextButton({ e.clearBeats() }) { Text(tr("مسح النقاط", "Clear points")) } }
    Toggle(tr("إعادة التوقيت مع كل موسيقى جديدة", "Re-time when the music changes"), mu.autoSync) { v -> e.edit { q -> q.copy(music = q.music?.copy(autoSync = v)) } }
    Knob(tr("نبض الحركة والضوء", "Camera & light pulse"), mu.pulse, 0f..1f) { v -> set("pulse") { it.copy(pulse = v) } }
    Knob(tr("المستوى", "Volume"), mu.volume, 0f..1.5f) { v -> set("vol") { it.copy(volume = v) } }
    Knob(tr("ابدأ الموسيقى من", "Start the track at"), mu.startMs / 1000f, 0f..180f, { time(it * 1000) }) { v -> e.musicStart((v * 1000).toLong()) }
    Knob(tr("دخول تدريجي", "Fade in"), mu.fadeInMs / 1000f, 0f..4f, { String.format(java.util.Locale.US, "%.1f", it) }) { v -> set("fi") { it.copy(fadeInMs = (v * 1000).toInt()) } }; Knob(tr("خروج تدريجي", "Fade out"), mu.fadeOutMs / 1000f, 0f..5f, { String.format(java.util.Locale.US, "%.1f", it) }) { v -> set("fo") { it.copy(fadeOutMs = (v * 1000).toInt()) } }
}

@Composable
private fun LookPanel(e: EditorModel, p: Project) {
    Toggle(tr("الحفاظ على حقيقة المنتج", "Product Fidelity Mode"), p.fidelity, tr("يمنع أي تغيير مضلل في لون الذهب والأحجار", "Blocks misleading changes to metal and stone colour")) { v -> e.edit { it.copy(fidelity = v) } }
    Chips(LookPreset.entries.toList(), if (p.grade == null) p.look else null, { it.label() }) { l -> e.edit { it.copy(look = l, grade = null) } }
    Label(tr("لون الضوء", "Light colour")); Swatches(listOf("#FFE3B0", "#FFD48A", "#FFFFFF", "#EAF4FF", "#FFD6C6", "#F4E3B0"), p.light) { c -> e.edit { it.copy(light = c) } }
    val g = p.grade ?: p.look.grade()
    fun set(k: String, f: (Grade) -> Grade) = e.edit(k) { it.copy(grade = f(it.grade ?: it.look.grade())) }
    Spacer(Modifier.height(10.dp))
    Knob(tr("الإضاءة", "Exposure"), g.exposure, -1f..1f) { v -> set("ge") { it.copy(exposure = v) } }; Knob(tr("التباين", "Contrast"), g.contrast, -.6f..0.6f) { v -> set("gc") { it.copy(contrast = v) } }; Knob(tr("الظلال", "Shadows"), g.shadows, -.6f..0.6f) { v -> set("gs") { it.copy(shadows = v) } }
    Knob(tr("الإضاءة العالية", "Highlights"), g.highlights, -.6f..0.6f) { v -> set("gh") { it.copy(highlights = v) } }; Knob(tr("الحرارة", "Warmth"), g.temperature, -.4f..0.4f) { v -> set("gt") { it.copy(temperature = v) } }; Knob(tr("التشبع", "Saturation"), g.saturation, -1f..0.6f) { v -> set("ga") { it.copy(saturation = v) } }; Knob(tr("الحدة", "Sharpness"), g.sharpness, 0f..1f) { v -> set("gx") { it.copy(sharpness = v) } }
    Label(tr("خلفية المشروع", "Project background")); Chips(backgrounds, backgrounds.find { it.first == p.bg }, { it.second() }) { b -> e.edit { it.copy(bg = b.first) } }
}

@Composable
private fun FxPanel(e: EditorModel, p: Project, sel: Int) {
    var whole by remember { mutableStateOf(true) }; val s = p.scenes.getOrNull(sel)
    Spacer(Modifier.height(8.dp)); Chips(listOf(true, false), whole, { if (it) tr("كل الريلز", "Whole reel") else tr("المشهد المحدد", "Selected scene") }) { whole = it }
    val map = if (whole) p.fx else s?.fx.orEmpty()
    Fx.entries.sortedByDescending { (map[it] ?: 0f) > 0f }.forEach { f -> Knob(f.label(), map[f] ?: 0f, 0f..1.2f) { v ->
        fun put(x: Map<Fx, Float>) = if (v < .02f) x - f else x + (f to v)
        if (whole) e.edit("fx$f") { it.copy(fx = put(it.fx)) } else e.scene("fx$f") { it.copy(fx = put(it.fx)) } } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportSheet(m: AppModel, e: EditorModel, p: Project, close: () -> Unit) {
    val c = LocalContext.current; val jobs by ExportQueue.jobs.collectAsState(); val s by m.settings.collectAsState()
    var o by remember { mutableStateOf(s?.options() ?: ExportOptions()) }; var begun by remember { mutableStateOf(false) }; var busyNote by remember { mutableStateOf(false) }
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val job = jobs.lastOrNull { it.project.id == p.id && begun } ?: jobs.lastOrNull { it.project.id == p.id && it.state == JobState.RUNNING }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(true)) {
        Column(Modifier.padding(bottom = 24.dp).navigationBarsPadding()) {
            Text(tr("تصدير الريلز", "Export reel"), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.headlineSmall)
            when (job?.state) {
                null -> {
                    Label(tr("الدقة", "Resolution")); Chips(listOf(720, 1080, 1440, 2160), o.shortSide, { if (it == 2160) "4K" else "${it}p" }) { v -> o = o.copy(shortSide = v) }
                    Label(tr("الإطارات في الثانية", "Frames per second")); Chips(listOf(24, 25, 30, 50, 60), o.fps, { "$it" }) { v -> o = o.copy(fps = v) }
                    Toggle("H.265", o.hevc, tr("ملف أصغر، وبعض المنصات تفضّل H.264", "Smaller file; some platforms prefer H.264")) { v -> o = o.copy(hevc = v) }
                    val auto = o.copy(mbps = 0f).videoBitrate(p) / 1e6f
                    Knob(tr("معدل البت", "Bitrate"), if (o.mbps > 0) o.mbps else auto, 3f..80f, { "${it.toInt()} Mb" }) { v -> o = o.copy(mbps = v) }
                    val (w, h) = o.size(p); val ok = remember(o, p.width, p.height) { Exporter.supported(w, h, o.fps, o.hevc) }
                    Text(if (ok) tr("الحجم المتوقع ${o.estimateBytes(p) / 1_000_000 + 1} ميجابايت، $w×$h", "About ${o.estimateBytes(p) / 1_000_000 + 1} MB, $w×$h") else tr("هذا الهاتف لا يدعم هذه الدقة والسرعة معاً", "This phone cannot encode that size at that rate"), Modifier.padding(16.dp), color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                    if (busyNote) Text(tr("يوجد تصدير آخر قيد التنفيذ", "Another export is still running"), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
                    GoldButton(tr("ابدأ التصدير", "Start export"), Modifier.fillMaxWidth().padding(16.dp).testTag("start"), enabled = ok) { if (Build.VERSION.SDK_INT >= 33) notify.launch(Manifest.permission.POST_NOTIFICATIONS); begun = ExportQueue.start(c, listOf(p), o); busyNote = !begun; if (begun) e.learnExport() }
                }
                JobState.WAITING, JobState.RUNNING -> Column(Modifier.padding(16.dp)) {
                    Text("${(job.progress * 100).toInt()}%", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary); LinearProgressIndicator({ job.progress }, Modifier.fillMaxWidth().padding(vertical = 12.dp))
                    Text(tr("يمكنك مغادرة التطبيق، سيستمر التصدير", "You can leave the app; export continues"), color = MaterialTheme.colorScheme.onSurfaceVariant); OutlinedButton({ ExportQueue.cancel() }, Modifier.padding(top = 16.dp)) { Text(tr("إلغاء التصدير", "Cancel export")) }
                }
                JobState.DONE -> Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                    Text(tr("الفيديو في معرض هاتفك، مجلد JewelReels", "The video is in your gallery, folder JewelReels"), Modifier.testTag("done"))
                    GoldButton(tr("مشاركة", "Share"), Modifier.fillMaxWidth(), icon = Icons.Rounded.Share) { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, job.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) }
                    OutlinedButton({ runCatching { c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(job.uri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(tr("تشغيل الفيديو", "Play video")) }
                    TextButton({ begun = false }, Modifier.fillMaxWidth()) { Text(tr("تصدير بإعدادات أخرى", "Export with other settings")) }
                }
                JobState.FAILED, JobState.CANCELLED -> Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    Text(when { job.state == JobState.CANCELLED -> tr("أُلغي التصدير وحُذف الملف غير المكتمل", "Export cancelled; the partial file was deleted")
                        job.failure == Failure.NO_SPACE -> tr("المساحة لا تكفي. حرّر نحو ${job.detail} ميجابايت ثم أعد المحاولة", "Not enough space. Free about ${job.detail} MB and try again")
                        job.failure == Failure.MISSING_MEDIA -> tr("لم يعد الملف «${job.detail}» متاحاً. استبدله في المشهد ثم أعد التصدير", "“${job.detail}” is no longer available. Replace it in its scene, then export again")
                        else -> tr("توقف التصدير: ${job.detail}. جرّب دقة أقل", "Export stopped: ${job.detail}. Try a lower resolution") })
                    GoldButton(tr("إعادة المحاولة", "Try again"), Modifier.fillMaxWidth()) { begun = false }
                }
            }
        }
    }
}
