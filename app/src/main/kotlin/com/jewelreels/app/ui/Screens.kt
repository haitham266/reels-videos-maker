package com.jewelreels.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.jewelreels.app.data.ProjectRow
import com.jewelreels.app.engine.Stills
import com.jewelreels.core.*
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun Home(m: AppModel, auto: () -> Unit, studio: () -> Unit, go: (String) -> Unit) {
    val s by m.settings.collectAsState(); val rows by m.rows.collectAsState(); val b by m.brand.collectAsState()
    Scaffold(bottomBar = { GoldButton(tr("ريلز جديد بالمخرج الذكي", "New reel with the smart director"), Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).testTag("auto"), icon = Icons.Rounded.AutoAwesome, onClick = auto) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s?.appName?.ifBlank { null } ?: "Jewel Reels Pro", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text(b?.name?.ifBlank { null } ?: tr("أضف هويتك مرة واحدة لتظهر في كل ريلز", "Add your brand once and it appears in every reel"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton({ go("settings") }) { Icon(Icons.Rounded.Settings, tr("الإعدادات", "Settings")) }
                }
            }
            if (rows.isNotEmpty()) item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(rows.take(8), { it.id }) { r -> Column(Modifier.width(124.dp).clickable { go("editor/${r.id}") }) { Cover(r, Modifier.fillMaxWidth().aspectRatio(.5625f)); Text(r.name, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium) } }
                }
            }
            item { Spacer(Modifier.height(6.dp)) }
            item { Entry(Icons.Rounded.ViewCarousel, tr("القوالب", "Templates"), tr("اختر الإخراج ثم ضع صورك", "Choose the direction, then add your photos"), "templates") { go("templates?cat=") } }
            item { Entry(Icons.Rounded.Image, tr("فيديو من صورة واحدة", "Video from one photo"), tr("قوالب صُممت لقطعة واحدة", "Templates made for a single piece")) { go("templates?cat=single") } }
            item { Entry(Icons.Rounded.MovieFilter, tr("الاستوديو", "Studio"), tr("ابدأ بمقاطعك وعدّل كل شيء بنفسك", "Start from your clips and set everything yourself")) { studio() } }
            item { Entry(Icons.Rounded.GridView, tr("كتالوج متحرك", "Moving catalogue"), tr("مجموعة صور تتحول إلى عرض منتجات", "A set of photos becomes a product show")) { go("template/catalog_gallery") } }
            item { Entry(Icons.Rounded.Diamond, tr("الهوية التجارية", "Brand"), tr("الشعار والألوان وبيانات التواصل", "Logo, colours and contact details"), "brand") { go("brand") } }
            item { Entry(Icons.Rounded.VideoLibrary, tr("مشاريعي", "My projects"), if (rows.isEmpty()) tr("لا مشاريع بعد", "Nothing yet") else tr("${rows.size} مشروع محفوظ على هاتفك", "${rows.size} saved on your phone"), "projects") { go("projects?fav=0") } }
            item { Entry(Icons.Rounded.Favorite, tr("المفضلة", "Favourites"), tr("المشاريع التي وضعت عليها علامة", "Projects you marked")) { go("projects?fav=1") } }
        }
    }
}

@Composable
private fun Entry(icon: ImageVector, title: String, note: String, tag: String = "", onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().testTag(tag).clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium); Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
fun Cover(r: ProjectRow, modifier: Modifier) = Box(modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
    if (r.cover.isNotEmpty()) AsyncImage(File(r.cover), r.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Rounded.Diamond, null, Modifier.align(Alignment.Center), tint = MaterialTheme.colorScheme.outline)
}

@Composable
fun Create(m: AppModel, back: () -> Unit, proposals: () -> Unit, editor: (String) -> Unit) {
    val d by m.draft.collectAsState(); val busy by m.busy.collectAsState(); val msg by m.message.collectAsState(); val all by m.templates.all.collectAsState()
    val t = d.templateId?.let { id -> if (id == "studio") AppModel.STUDIO else all.find { it.id == id } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(100)) { if (it.isNotEmpty()) m.addMedia(it) }
    val music = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(m::setMusic) }
    val ready = d.items.isNotEmpty() && d.items.none { it.media == null && !it.failed } && d.items.any { it.media != null }
    val enough = d.items.count { it.media != null } >= (t?.minMedia ?: 1)
    var details by remember { mutableStateOf(false) }
    val open = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
    Page(t?.title() ?: tr("ريلز جديد", "New reel"), back, bottom = {
        Column(Modifier.navigationBarsPadding().padding(16.dp)) {
            msg?.let { Text(it, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (!enough && d.items.isNotEmpty() && ready) Text(tr("هذا القالب يحتاج ${t!!.minMedia} ملفات على الأقل", "This template needs at least ${t!!.minMedia} files"), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall)
            GoldButton(when { busy -> tr("جارٍ الإخراج…", "Directing…"); d.items.isNotEmpty() && !ready -> tr("جارٍ فحص الصور…", "Checking your files…"); t == null -> tr("اصنع 10 اقتراحات", "Make 10 proposals"); else -> tr("أنشئ الريلز", "Create the reel") },
                Modifier.fillMaxWidth().testTag("go"), enabled = ready && enough && !busy) { m.message.value = null; if (t == null) { m.generate(); proposals() } else m.buildOne(editor) }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())) {
            if (d.items.isEmpty()) Column(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = open).padding(vertical = 44.dp).testTag("pick"), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.height(12.dp))
                Text(tr("اختر صور وفيديوهات القطعة", "Choose photos and clips of the piece"), style = MaterialTheme.typography.titleMedium)
                Text(tr("تبقى على هاتفك ولا تُعدَّل الأصول", "They stay on your phone and are never altered"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyRow(contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(d.items, { it.uri }) { x -> Thumb(x) { m.removeItem(x.uri) } }
                    item { Box(Modifier.size(96.dp, 128.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = open), Alignment.Center) { Icon(Icons.Rounded.Add, tr("إضافة", "Add"), tint = MaterialTheme.colorScheme.primary) } }
                }
                val soft = d.items.count { it.soft }; val twin = d.items.count { it.twin }
                if (soft + twin > 0) Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(listOfNotNull(if (soft > 0) tr("$soft غير واضحة", "$soft soft") else null, if (twin > 0) tr("$twin مكررة تقريباً", "$twin near-duplicate") else null).joinToString("، "), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton({ d.items.filter { it.soft || it.twin }.forEach { m.removeItem(it.uri) } }) { Text(tr("استبعدها", "Leave them out")) }
                }
            }
            if (t == null) Field(tr("صف ما تريده (اختياري)", "Describe what you want (optional)"), d.prompt, Modifier.padding(horizontal = 16.dp), 3) { v -> m.draft.value = m.draft.value.copy(prompt = v) }
            Label(tr("المدة", "Length"))
            Chips((if (t != null) listOf(0) else emptyList()) + listOf(8, 10, 15, 20, 30, 45, 60), (d.durationMs ?: 0) / 1000, { if (it == 0) tr("مدة القالب", "Template length") else tr("$it ثانية", "$it s") }) { v -> m.draft.value = d.copy(durationMs = if (v == 0) null else v * 1000) }
            Label(tr("الموسيقى", "Music"))
            Row(Modifier.fillMaxWidth().clickable { music.launch(arrayOf("audio/*")) }.padding(horizontal = 16.dp, vertical = 10.dp).testTag("music"), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
                Text(d.music?.name ?: tr("بدون موسيقى. اضغط لاختيار ملف تملك حق استخدامه", "No music. Tap to choose a file you may use"), Modifier.weight(1f), maxLines = 2)
                if (d.music != null) IconButton({ m.draft.value = d.copy(music = null) }) { Icon(Icons.Rounded.Close, tr("إزالة", "Remove")) }
            }
            if (d.music != null) Toggle(tr("القصّات على الإيقاع", "Cut on the beat"), d.beatSync) { m.draft.value = d.copy(beatSync = it) }
            Row(Modifier.fillMaxWidth().clickable { details = !details }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(tr("العبارة وبيانات المنتج", "Tagline and product details"), style = MaterialTheme.typography.titleMedium); Text(tr("لا يظهر في الريلز إلا ما تكتبه أنت", "Only what you type appears in the reel"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Icon(if (details) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
            }
            if (details) ProductForm(d.product) { p -> m.draft.value = m.draft.value.copy(product = p) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Thumb(x: Item, remove: () -> Unit) = Box(Modifier.size(96.dp, 128.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
    AsyncImage(Uri.parse(x.uri), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    if (x.media == null && !x.failed) CircularProgressIndicator(Modifier.size(26.dp).align(Alignment.Center), strokeWidth = 2.dp)
    if (x.media?.kind == MediaKind.VIDEO) Icon(Icons.Rounded.Videocam, tr("فيديو", "Video"), Modifier.align(Alignment.BottomStart).padding(6.dp).size(18.dp), tint = Color.White)
    val tag = when { x.failed -> tr("لا يُقرأ", "Unreadable"); x.soft -> tr("غير واضحة", "Soft"); x.twin -> tr("مكررة", "Duplicate"); else -> null }
    if (tag != null) Text(tag, Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xB3000000)).padding(4.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
    IconButton(remove, Modifier.align(Alignment.TopEnd).size(36.dp)) { Icon(Icons.Rounded.Close, tr("إزالة", "Remove"), Modifier.background(Color(0x99000000), RoundedCornerShape(50)).padding(3.dp).size(16.dp), tint = Color.White) }
}

@Composable
fun ProductForm(p: ProductInfo, set: (ProductInfo) -> Unit) = Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
    var tone by remember { mutableStateOf("luxury") }
    // key() refreshes the field when a suggestion replaces what was typed.
    var pickN by remember { mutableIntStateOf(0) }
    key(pickN) { Field(tr("العبارة التسويقية", "Tagline"), p.tagline) { set(p.copy(tagline = it)) } }
    Chips(Taglines.tones, tone, { tones.getValue(it)() }, edge = 0) { tone = it }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Taglines.of(tone, Lang.ar)) { x -> SuggestionChip({ set(p.copy(tagline = x)); pickN++ }, { Text(x) }) } }
    Field(tr("اسم القطعة", "Piece name"), p.name) { set(p.copy(name = it)) }
    Field(tr("اسم المجموعة", "Collection"), p.collection) { set(p.copy(collection = it)) }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(tr("العيار", "Karat"), p.karat, Modifier.weight(1f)) { set(p.copy(karat = it)) }; Field(tr("الوزن", "Weight"), p.weight, Modifier.weight(1f)) { set(p.copy(weight = it)) } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(tr("الحجر", "Stone"), p.stone, Modifier.weight(1f)) { set(p.copy(stone = it)) }; Field(tr("رقم المنتج", "Code"), p.code, Modifier.weight(1f)) { set(p.copy(code = it)) } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(tr("السعر", "Price"), p.price, Modifier.weight(1f)) { set(p.copy(price = it)) }; Field(tr("السعر السابق", "Old price"), p.oldPrice, Modifier.weight(1f)) { set(p.copy(oldPrice = it)) } }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Field(tr("العملة", "Currency"), p.currency, Modifier.weight(1f)) { set(p.copy(currency = it)) }; Field(tr("نسبة الخصم", "Discount"), p.discount, Modifier.weight(1f)) { set(p.copy(discount = it)) } }
    Field(tr("نص العرض ومدته", "Offer text and dates"), p.offer) { set(p.copy(offer = it)) }
}

@Composable
fun Proposals(m: AppModel, back: () -> Unit, editor: (String) -> Unit) {
    val list by m.proposals.collectAsState(); val busy by m.busy.collectAsState(); val plan by m.plan.collectAsState(); val msg by m.message.collectAsState()
    var at by remember { mutableIntStateOf(0) }
    val player = rememberPlayer(); val cur = list.getOrNull(at.coerceIn(0, (list.size - 1).coerceAtLeast(0)))
    LaunchedEffect(cur?.project?.id) { if (cur != null) { player.set(cur.project); player.seek(0f); player.play() } }
    Page(tr("الاقتراحات", "Proposals"), back, bottom = {
        Row(Modifier.navigationBarsPadding().padding(16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            OutlinedButton({ player.pause(); at = 0; m.generate() }, Modifier.heightIn(min = 54.dp), enabled = !busy, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Rounded.Casino, null); Spacer(Modifier.width(8.dp)); Text(tr("فاجئني", "Surprise me")) }
            GoldButton(tr("اختر وعدّل", "Choose & edit"), Modifier.weight(1f).testTag("choose"), enabled = cur != null && !busy) { player.pause(); m.choose(cur!!, editor) }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            plan?.let { p -> Text(if (p.understood.isEmpty()) tr("لم أتعرف على تعليمات محددة في وصفك، فاخترت حسب الصور", "No specific instruction was recognised, so the photos decided") else tr("فهمت من وصفك: ", "Understood: ") + p.understood.joinToString("، "), Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (cur == null) Box(Modifier.weight(1f), Alignment.Center) { if (msg != null) Text(msg!!, Modifier.padding(24.dp)) else Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(); Spacer(Modifier.height(14.dp)); Text(tr("جارٍ ترتيب اللقطات والإيقاع", "Arranging shots and rhythm")) } }
            else {
                ReelView(player, cur.project, Modifier.weight(1f).padding(horizontal = 16.dp))
                Text(cur.template.title(), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleLarge)
                Text(cur.template.about(), Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                LazyRow(Modifier.padding(top = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list.size) { i ->
                        Box(Modifier.size(62.dp, 110.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).border(if (i == at) 2.dp else 0.dp, if (i == at) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(8.dp)).clickable { at = i }) {
                            list[i].cover?.let { Image(it.asImageBitmap(), list[i].template.title(), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Text("${i + 1}", Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Templates(m: AppModel, start: String, back: () -> Unit, open: (String) -> Unit) {
    val all by m.templates.all.collectAsState(); val s by m.settings.collectAsState(); val b by m.brand.collectAsState()
    var cat by remember { mutableStateOf(start) }; var menu by remember { mutableStateOf(false) }; var note by remember { mutableStateOf<String?>(null) }
    val imp = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) m.launch { note = runCatching { m.templates.importPack(u) }.fold({ tr("أُضيف $it قالب", "$it templates added") }, { tr("الحزمة غير صالحة: ", "Invalid pack: ") + it.message }) } }
    val exp = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> if (u != null) m.launch { val n = m.templates.exportPack(u); note = tr("صُدّر $n قالب", "$n templates exported") } }
    var q by remember { mutableStateOf("") }; var len by remember { mutableIntStateOf(0) }; var cnt by remember { mutableIntStateOf(0) }
    val used = s?.used.orEmpty()
    val list = all.filter { t -> when (cat) { "" -> true; "fav" -> t.id in s?.favorites.orEmpty(); "used" -> (used[t.id] ?: 0) > 0; else -> cat in t.categories } }
        .filter { t -> when (len) { 1 -> t.durationMs <= 10_000; 2 -> t.durationMs in 10_001..15_000; 3 -> t.durationMs > 15_000; else -> true } }
        .filter { t -> when (cnt) { 1 -> t.minMedia == 1; 2 -> t.minMedia <= 5 && t.maxMedia >= 2; 3 -> t.maxMedia >= 6; else -> true } }
        .filter { t -> val k = PromptParser.normalize(q.trim()); k.isEmpty() || (listOf(t.name, t.nameEn, t.description, t.descriptionEn) + t.categories.mapNotNull { c -> categories.find { it.first == c }?.second?.invoke() }).any { PromptParser.normalize(it).contains(k) } }
        .let { l -> if (cat == "used") l.sortedByDescending { used[it.id] ?: 0 } else l }
    Page(tr("القوالب", "Templates"), back, actions = {
        IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, tr("المزيد", "More")) }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text(tr("استيراد حزمة قوالب", "Import a template pack")) }, { menu = false; imp.launch(arrayOf("application/json", "*/*")) })
            DropdownMenuItem({ Text(tr("تصدير حزمة قوالب", "Export a template pack")) }, { menu = false; exp.launch("jewel-templates.json") })
        }
    }) { pad ->
        Column(Modifier.padding(pad)) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("search"), placeholder = { Text(tr("ابحث: خاتم، هادئ، عروس", "Search: ring, calm, bridal")) }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, trailingIcon = { if (q.isNotEmpty()) IconButton({ q = "" }) { Icon(Icons.Rounded.Close, tr("مسح", "Clear")) } }, singleLine = true, shape = RoundedCornerShape(14.dp))
            Chips(categories, categories.find { it.first == cat }, { it.second() }, Modifier.padding(top = 6.dp)) { cat = it.first }
            Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                Pick(listOf(tr("أي مدة", "Any length"), tr("حتى 10 ث", "Up to 10 s"), tr("11 إلى 15 ث", "11–15 s"), tr("أطول من 15 ث", "Over 15 s")), len) { len = it }
                Pick(listOf(tr("أي عدد", "Any count"), tr("ملف واحد يكفي", "1 file is enough"), tr("2 إلى 5 ملفات", "2–5 files"), tr("6 ملفات فأكثر", "6 or more")), cnt) { cnt = it }
            }
            note?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall) }
            if (list.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { Text(if (cat == "fav") tr("اضغط القلب في أي قالب ليظهر هنا", "Tap the heart on a template to keep it here") else if (cat == "custom") tr("احفظ أي مشروع كقالب من قائمة المحرر", "Save any project as a template from the editor menu") else if (cat == "used") tr("ستظهر هنا القوالب التي تستخدمها أكثر", "The templates you use most will appear here") else tr("لا قوالب تطابق البحث", "No template matches"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            LazyVerticalGrid(GridCells.Adaptive(156.dp), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(list, { it.id }) { t -> Column(Modifier.clickable { open(t.id) }.testTag("t-${t.id}")) { Moving(t, b ?: BrandKit()); Text(t.title(), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1); Text(tr("${t.durationMs / 1000} ثانية، ", "${t.durationMs / 1000} s, ") + (if (t.maxMedia == 1) tr("ملف واحد", "1 file") else tr("${t.minMedia} إلى ${t.maxMedia} ملفاً", "${t.minMedia}–${t.maxMedia} files")), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            }
        }
    }
}

@Composable
private fun Pick(options: List<String>, at: Int, set: (Int) -> Unit) { var open by remember { mutableStateOf(false) }; Box { AssistChip({ open = true }, { Text(options[at]) }, trailingIcon = { Icon(Icons.Rounded.ExpandMore, null) }); DropdownMenu(open, { open = false }) { options.forEachIndexed { i, o -> DropdownMenuItem({ Text(o) }, { set(i); open = false }) } } } }

/** Frames of the template as the engine really renders it. */
@Composable
private fun Moving(t: Template, b: BrandKit) {
    val c = LocalContext.current
    val frames by produceState<List<File>>(emptyList(), t, b) { value = runCatching { Stills.templateFrames(c, t, b) }.getOrDefault(emptyList()) }
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(frames) { while (frames.isNotEmpty()) { delay(620); i++ } }
    Box(Modifier.fillMaxWidth().aspectRatio(.5625f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (frames.isEmpty()) CircularProgressIndicator(Modifier.size(24.dp).align(Alignment.Center), strokeWidth = 2.dp)
        else androidx.compose.animation.Crossfade(i % frames.size, animationSpec = androidx.compose.animation.core.tween(300), label = "f") { AsyncImage(frames[it], t.title(), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
fun TemplateDetail(m: AppModel, id: String, back: () -> Unit, use: (String) -> Unit) {
    val all by m.templates.all.collectAsState(); val b by m.brand.collectAsState(); val s by m.settings.collectAsState()
    val t = all.find { it.id == id } ?: return
    val demo = remember(t, b) { Stills.demoProject(t, b ?: BrandKit()) }
    val player = rememberPlayer(); LaunchedEffect(demo) { player.set(demo); player.play() }
    val fav = t.id in s?.favorites.orEmpty()
    Page(t.title(), back, actions = {
        if (m.templates.isCustom(t)) IconButton({ m.launch { m.templates.remove(t) }; back() }) { Icon(Icons.Rounded.Delete, tr("حذف", "Delete")) }
        IconButton({ m.launch { m.prefs.update { it.copy(favorites = if (fav) it.favorites - t.id else it.favorites + t.id) } } }) { Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, tr("المفضلة", "Favourite"), tint = MaterialTheme.colorScheme.primary) }
    }, bottom = { GoldButton(tr("استخدم القالب", "Use this template"), Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).testTag("use")) { player.pause(); use(t.id) } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            ReelView(player, demo, Modifier.weight(1f).padding(horizontal = 16.dp)); Transport(player, demo.durationMs)
            Text(t.about(), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Projects(m: AppModel, favOnly: Boolean, back: () -> Unit, open: (String) -> Unit) {
    val rows by m.rows.collectAsState(); val list = if (favOnly) rows.filter { it.favorite } else rows
    var del by remember { mutableStateOf<ProjectRow?>(null) }
    Page(if (favOnly) tr("المفضلة", "Favourites") else tr("مشاريعي", "My projects"), back) { pad ->
        if (list.isEmpty()) Box(Modifier.padding(pad).fillMaxSize(), Alignment.Center) { Text(if (favOnly) tr("اضغط القلب على مشروع ليظهر هنا", "Tap the heart on a project to keep it here") else tr("كل ريلز تنشئه يُحفظ هنا تلقائياً", "Every reel you make is saved here"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        LazyColumn(Modifier.padding(pad)) {
            items(list, { it.id }) { r ->
                Row(Modifier.fillMaxWidth().clickable { open(r.id) }.testTag("project").padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(r, Modifier.size(64.dp, 112.dp)); Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) { Text(r.name, style = MaterialTheme.typography.titleMedium); Text(android.text.format.DateUtils.getRelativeTimeSpanString(r.updatedAt).toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    IconButton({ m.launch { m.projects.favorite(r.id, !r.favorite) } }) { Icon(if (r.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, tr("المفضلة", "Favourite"), tint = MaterialTheme.colorScheme.primary) }
                    IconButton({ m.launch { m.projects.duplicate(r.id) } }) { Icon(Icons.Rounded.ContentCopy, tr("نسخ", "Duplicate")) }
                    IconButton({ del = r }) { Icon(Icons.Rounded.Delete, tr("حذف", "Delete")) }
                }
            }
        }
    }
    del?.let { r -> AlertDialog({ del = null }, { TextButton({ m.launch { m.projects.delete(r.id) }; del = null }) { Text(tr("احذف المشروع", "Delete project")) } }, dismissButton = { TextButton({ del = null }) { Text(tr("إبقاء", "Keep")) } }, title = { Text(tr("حذف «${r.name}»؟", "Delete “${r.name}”?")) }, text = { Text(tr("تبقى صورك الأصلية والفيديوهات المصدّرة كما هي.", "Your originals and exported videos stay.")) }) }
}

val brandColors = listOf("#D9B777", "#E8C9A0", "#C98F7A", "#4FA583", "#C9CED6", "#F4EFE7", "#8C1D2F", "#2E4A7D")

@Composable
fun Brand(m: AppModel, back: () -> Unit) {
    val k by m.brand.collectAsState(); val b = k ?: return
    val msg by m.message.collectAsState()
    fun set(f: (BrandKit) -> BrandKit) { m.launch { m.prefs.updateBrand(f) } }
    val logo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) m.launch { val p = m.prefs.importLogo(u); m.prefs.updateBrand { it.copy(logoPath = p) } } }
    val card = remember(b) { Project("brand", "", scenes = listOf(Scene("e", null, 4000, isEnd = true, fx = mapOf(Fx.GOLD_DUST to .35f, Fx.VIGNETTE to .4f))), bg = Background(BgPattern.GRADIENT, "#050505", "#1E1A15"), brandColor = b.color,
        logo = if (b.logoPath.isNotEmpty()) LogoLayer(b.logoPath, 150, 4000, b.logoAnim ?: LogoAnim.GOLD_SHINE) else null,
        texts = listOfNotNull(if (b.logoPath.isEmpty() && b.name.isNotBlank()) TextLayer("n", b.name, 200, 4000, TextStyle.GOLD, b.font, .085f, y = .42f, anim = TextAnim.SCALE) else null, if (b.slogan.isNotBlank()) TextLayer("s", b.slogan, 500, 4000, TextStyle.PEARL, b.font, .04f, y = .60f, anim = TextAnim.FADE) else null, if (b.contact.isNotBlank()) TextLayer("c", b.contact, 800, 4000, TextStyle.GOLD, b.font, .038f, y = .68f) else null)) }
    val player = rememberPlayer(); LaunchedEffect(card) { player.set(card); player.play() }
    Page(tr("الهوية التجارية", "Brand"), back) { pad ->
        Column(Modifier.padding(pad).imePadding().verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
                ReelView(player, card, Modifier.width(150.dp).height(267.dp).clip(RoundedCornerShape(12.dp)))
                Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                    Text(tr("هكذا تنتهي ريلزاتك", "This is how your reels end"), style = MaterialTheme.typography.titleMedium)
                    OutlinedButton({ logo.launch(arrayOf("image/png", "image/svg+xml", "image/webp", "image/jpeg")) }, Modifier.testTag("logo")) { Text(if (b.logoPath.isEmpty()) tr("أضف الشعار", "Add logo") else tr("غيّر الشعار", "Change logo")) }
                    if (b.logoPath.isNotEmpty()) TextButton({ set { it.copy(logoPath = "") } }) { Text(tr("إزالة الشعار", "Remove logo")) }
                    Text(tr("PNG بخلفية شفافة أو SVG", "Transparent PNG or SVG"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    msg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
            Label(tr("حركة الشعار", "Logo animation"))
            Chips(listOf<LogoAnim?>(null) + LogoAnim.entries, b.logoAnim, { it?.label() ?: tr("حسب القالب", "By template") }) { a -> set { it.copy(logoAnim = a) } }
            Label(tr("الخط", "Font")); Chips(FontKey.entries.toList(), b.font, { it.label() }) { f -> set { it.copy(font = f) } }
            Label(tr("لون العلامة", "Brand colour")); Swatches(brandColors, b.color) { c -> set { it.copy(color = c) } }
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                Field(tr("لون مخصص، مثل #D9B777", "Custom colour, e.g. #D9B777"), b.color) { v -> if (Regex("#[0-9A-Fa-f]{6}").matches(v)) set { it.copy(color = v) } }
                Field(tr("اسم المتجر", "Store name"), b.name, Modifier.testTag("brandName")) { v -> set { it.copy(name = v) } }; Field(tr("العبارة الدائمة", "Slogan"), b.slogan) { v -> set { it.copy(slogan = v) } }
                Field(tr("واتساب", "WhatsApp"), b.whatsapp) { v -> set { it.copy(whatsapp = v) } }; Field(tr("الهاتف", "Phone"), b.phone) { v -> set { it.copy(phone = v) } }
                Field(tr("إنستغرام", "Instagram"), b.instagram) { v -> set { it.copy(instagram = v) } }; Field(tr("الموقع", "Website"), b.website) { v -> set { it.copy(website = v) } }
            }
            Toggle(tr("تطبيق الهوية تلقائياً", "Apply automatically"), b.autoApply, tr("نهاية بالشعار ووسيلة التواصل في كل ريلز جديد", "A closing card with logo and contact on every new reel")) { v -> set { it.copy(autoApply = v) } }
            Toggle(tr("علامة مائية صغيرة", "Small watermark"), b.watermark, tr("اختيارية، من شعارك فقط", "Optional, your own logo only")) { v -> set { it.copy(watermark = v) } }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }
}

@Composable
fun SettingsPage(m: AppModel, back: () -> Unit, restart: () -> Unit) {
    val st by m.settings.collectAsState(); val s = st ?: return; val c = LocalContext.current
    var freed by remember { mutableStateOf<Long?>(null) }
    fun set(f: (com.jewelreels.app.data.Settings) -> com.jewelreels.app.data.Settings) { m.launch { m.prefs.update(f) } }
    Page(tr("الإعدادات", "Settings"), back) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            Label(tr("اللغة", "Language")); Chips(listOf(true, false), Lang.ar, { if (it) "العربية" else "English" }) { if (it != Lang.ar) { Lang.set(c, it); restart() } }
            Toggle(tr("الوضع الليلي", "Dark mode"), s.dark) { v -> set { it.copy(dark = v) } }
            Label(tr("لون الواجهة", "Accent colour")); Swatches(brandColors, s.accent) { v -> set { it.copy(accent = v) } }
            Column(Modifier.padding(16.dp)) { Field(tr("اسم التطبيق داخل الواجهة", "App name shown inside"), s.appName) { v -> set { it.copy(appName = v) } } }
            Label(tr("جودة التصدير الافتراضية", "Default export quality")); Chips(listOf(720, 1080, 1440, 2160), s.exportSide, { if (it == 2160) "4K" else "${it}p" }) { v -> set { it.copy(exportSide = v) } }
            Label(tr("الإطارات في الثانية", "Frames per second")); Chips(listOf(24, 25, 30, 50, 60), s.exportFps, { "$it" }) { v -> set { it.copy(exportFps = v) } }
            Toggle(tr("إظهار المنطقة الآمنة", "Show safe zone"), s.safeZones, tr("ما داخل الإطار لا تغطيه أزرار المنصات", "Platform buttons do not cover what is inside")) { v -> set { it.copy(safeZones = v) } }
            Row(Modifier.fillMaxWidth().clickable { freed = m.clearTemp() }.padding(16.dp)) { Column { Text(tr("حذف الملفات المؤقتة", "Delete temporary files"), style = MaterialTheme.typography.bodyLarge); freed?.let { Text(tr("تم تحرير ${it / 1_000_000} ميجابايت", "${it / 1_000_000} MB freed"), style = MaterialTheme.typography.bodySmall) } } }
            Text(tr("هذا التطبيق لا يملك صلاحية الإنترنت، فلا يمكنه إرسال أي ملف. لا إعلانات ولا تتبع ولا حساب.\nالإصدار ", "This app has no internet permission, so it cannot send any file. No ads, tracking or account.\nVersion ") + com.jewelreels.app.BuildConfig.VERSION_NAME, Modifier.padding(16.dp).navigationBarsPadding(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
