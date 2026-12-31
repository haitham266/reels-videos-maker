package com.jewelreels.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jewelreels.app.data.ProjectRepo
import com.jewelreels.app.data.Settings
import com.jewelreels.app.data.SettingsRepo
import com.jewelreels.app.data.TemplateRepo
import com.jewelreels.app.engine.Analyzer
import com.jewelreels.app.engine.Audio
import com.jewelreels.app.engine.Stills
import com.jewelreels.app.export.ExportService
import com.jewelreels.core.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class Item(val uri: String, val media: MediaRef? = null, val tone: MetalTone = MetalTone.UNKNOWN, val soft: Boolean = false, val twin: Boolean = false, val failed: Boolean = false)
data class Draft(val items: List<Item> = emptyList(), val music: MusicTrack? = null, val beatSync: Boolean = true, val durationMs: Int? = 15000, val prompt: String = "", val product: ProductInfo = ProductInfo(), val templateId: String? = null)
data class Proposal(val project: Project, val template: Template, val cover: Bitmap? = null)

/** Files are referenced, never changed. If a lasting read grant is impossible a private copy keeps the project openable. */
fun keep(c: Context, uri: Uri): String {
    if (uri.scheme != "content") return uri.toString()
    if (runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess) return uri.toString()
    val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(c.contentResolver.getType(uri)) ?: "bin"
    val f = File(File(c.filesDir, "media").apply { mkdirs() }, "${System.nanoTime()}.$ext")
    c.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
    return Uri.fromFile(f).toString()
}
fun nameOf(c: Context, uri: Uri) = runCatching { c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: uri.lastPathSegment ?: ""

@HiltViewModel
class AppModel @Inject constructor(@ApplicationContext private val c: Context, val prefs: SettingsRepo, val projects: ProjectRepo, val templates: TemplateRepo) : ViewModel() {
    val settings: StateFlow<Settings?> = prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val brand: StateFlow<BrandKit?> = prefs.brand.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val rows = projects.all.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val draft = MutableStateFlow(Draft())
    val proposals = MutableStateFlow<List<Proposal>>(emptyList())
    val plan = MutableStateFlow<EditPlan?>(null)
    val busy = MutableStateFlow(false)
    val message = MutableStateFlow<String?>(null)
    private val gate = Semaphore(2)
    private var round = 0

    init { viewModelScope.launch { templates.load() } }

    fun launch(block: suspend () -> Unit) = viewModelScope.launch { try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { android.util.Log.e("ui", "task", e); message.value = tr("تعذّر إكمال العملية: ", "That didn't work: ") + (e.message ?: e.javaClass.simpleName) } }

    fun newDraft(templateId: String?) = launch { val s = prefs.settings.first(); draft.value = Draft(templateId = templateId, durationMs = if (templateId == null) 15000 else null, product = s.product); proposals.value = emptyList(); plan.value = null }

    fun addMedia(uris: List<Uri>) {
        val known = draft.value.items.map { it.uri }.toSet()
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.IO) { uris.mapNotNull { u -> runCatching { keep(c, u) }.getOrNull() } }.filter { it !in known }
            if (fresh.size < uris.size - known.size && fresh.isEmpty()) return@launch
            draft.update { it.copy(items = it.items + fresh.map { u -> Item(u) }) }
            fresh.forEach { u ->
                launch(Dispatchers.Default) {
                    gate.withPermit {
                        val r = runCatching { Analyzer.analyze(c, Uri.parse(u)) }
                        draft.update { d ->
                            d.copy(items = d.items.map { x ->
                                if (x.uri != u) x else r.getOrNull()?.let { a -> x.copy(media = a.media, tone = a.tone, soft = a.soft, twin = d.items.any { o -> o.uri != u && o.media != null && MediaScorer.isDuplicate(o.media.hash, a.media.hash) }) } ?: x.copy(failed = true)
                            })
                        }
                    }
                }
            }
        }
    }
    fun removeItem(u: String) = draft.update { d -> d.copy(items = d.items.filter { it.uri != u }) }

    fun setMusic(uri: Uri) = launch { val u = withContext(Dispatchers.IO) { keep(c, uri) }; draft.update { it.copy(music = MusicTrack(u, nameOf(c, uri))) } }

    private fun tone(items: List<Item>) = items.map { it.tone }.filter { it != MetalTone.UNKNOWN }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: MetalTone.UNKNOWN

    private fun finish(p: Project, d: Draft, b: BeatInfo?): Project {
        val fast = p.scenes.isNotEmpty() && p.durationMs / p.scenes.size < 1300
        val q = p.copy(music = d.music?.copy(autoSync = d.beatSync, pulse = if (d.beatSync) (if (fast) .8f else .3f) else 0f), createdAt = System.currentTimeMillis())
        return if (b != null) Timeline.syncTo(q, b.beatsMs, b.bpm) else q
    }

    fun generate(count: Int = 10) = launch {
        val d = draft.value; val media = d.items.mapNotNull { it.media }
        if (media.isEmpty()) return@launch
        busy.value = true
        try {
            val all = templates.load(); val b = prefs.brand.first(); val s = prefs.settings.first(); val pl = PromptParser.parse(d.prompt)
            plan.value = pl.takeIf { d.prompt.isNotBlank() }
            prefs.update { it.copy(product = d.product) }
            val seed = (System.currentTimeMillis() % 100000).toInt() + 31 * ++round
            val list = withContext(Dispatchers.Default) {
                val beats = d.music?.takeIf { d.beatSync || pl.beatSync }?.let { m -> Audio.beats(c, m.uri, m.startMs, 60_000).takeIf { it.confidence > .08f } }
                val pool = all.filter { "before_after" !in it.categories }
                val ranked = PromptParser.rankFor(pl, Director.rank(pool, media, tone(d.items), s.taste, seed))
                (0 until count).map { i ->
                    val t = ranked[i % ranked.size]
                    var p = TemplateEngine.build(t, media, b, d.product, projects.newId(), t.title(), 0, seed + i, d.durationMs ?: t.durationMs)
                    if (round > 1 || i >= ranked.size) p = Variator.vary(p, seed + i)
                    Proposal(finish(PromptParser.apply(pl, p), d, beats), t)
                }
            }
            proposals.value = list
            busy.value = false
            list.forEach { x -> val cover = runCatching { Stills.frames(c, x.project, listOf(coverTime(x.project)), 216).first() }.getOrNull(); proposals.update { l -> l.map { if (it.project.id == x.project.id) it.copy(cover = cover) else it } } }
        } finally { busy.value = false }
    }

    /** [templateId] "studio" is a plain cut of the chosen files, ready for manual work. */
    fun buildOne(done: (String) -> Unit) = launch {
        val d = draft.value; val media = d.items.mapNotNull { it.media }
        if (media.isEmpty()) return@launch
        busy.value = true
        try {
            val b = prefs.brand.first(); prefs.update { it.copy(product = d.product) }
            val t = if (d.templateId == "studio") STUDIO else templates.load().first { it.id == d.templateId }
            val p = withContext(Dispatchers.Default) {
                val beats = d.music?.takeIf { d.beatSync }?.let { m -> Audio.beats(c, m.uri, m.startMs, 60_000).takeIf { it.confidence > .08f } }
                finish(TemplateEngine.build(t, media, b, d.product, projects.newId(), t.title(), 0, 1, d.durationMs ?: if (t === STUDIO) media.size * 2500 else t.durationMs, keepOrder = t === STUDIO || "before_after" in t.categories), d, beats)
            }
            store(p, 1); done(p.id)
        } finally { busy.value = false }
    }

    fun choose(p: Proposal, done: (String) -> Unit) = launch { store(p.project, 2); done(p.project.id) }
    private suspend fun store(p: Project, points: Int) { projects.save(p); if (p.templateId != "studio") prefs.learn(p.templateId, points); saveCover(p) }
    private suspend fun saveCover(p: Project) = runCatching { val f = projects.coverFile(p.id); val b = Stills.frames(c, p, listOf(coverTime(p)), 360).first(); withContext(Dispatchers.IO) { f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }; projects.save(p, f.path) }

    fun clearTemp(): Long { var n = 0L; c.cacheDir.walkBottomUp().filter { it.isFile }.forEach { n += it.length(); it.delete() }; return n }

    companion object {
        fun coverTime(p: Project): Float { val i = p.scenes.indexOfFirst { it.media != null }.coerceAtLeast(0); return p.startOf(i) + p.scenes.getOrNull(i)?.durationMs.let { (it ?: 1000) * .8f } }
        val STUDIO = Template(id = "studio", name = "الاستوديو", nameEn = "Studio", maxMedia = 100, scenes = listOf(TemplateScene(Slot.MEDIA, 1f, Motion(MotionType.ZOOM_IN), Transition(TransitionType.DISSOLVE, 500), repeat = true), TemplateScene(Slot.END, .9f, Motion(MotionType.STATIC), Transition(TransitionType.BLACKOUT, 600))),
            texts = listOf(TemplateText("{brand}", onEnd = true, y = .42f, size = .085f), TemplateText("{contact}", onEnd = true, y = .62f, size = .038f, style = TextStyle.PEARL)))
    }
}

@HiltViewModel
class EditorModel @Inject constructor(@ApplicationContext private val c: Context, h: SavedStateHandle, private val repo: ProjectRepo, private val templates: TemplateRepo, private val prefs: SettingsRepo) : ViewModel() {
    private val id: String = h["id"]!!
    val project = MutableStateFlow<Project?>(null)
    val selected = MutableStateFlow(0)
    val canUndo = MutableStateFlow(false); val canRedo = MutableStateFlow(false)
    val note = MutableStateFlow<String?>(null); val working = MutableStateFlow(false)
    val brand = prefs.brand.stateIn(viewModelScope, SharingStarted.Eagerly, BrandKit())
    private val undo = ArrayDeque<Project>(); private val redo = ArrayDeque<Project>()
    private var lastKey: String? = null; private var lastAt = 0L; private var saving: Job? = null

    init { viewModelScope.launch { project.value = repo.load(id); if (project.value == null) note.value = tr("تعذّر فتح المشروع", "Could not open the project") } }

    /** [key] groups the many small steps of one slider drag into a single undo step. */
    fun edit(key: String? = null, f: (Project) -> Project) {
        val old = project.value ?: return; val new = f(old)
        if (new == old) return
        val now = System.currentTimeMillis()
        if (key == null || key != lastKey || now - lastAt > 1200) { undo.addLast(old); if (undo.size > 80) undo.removeFirst(); redo.clear() }
        lastKey = key; lastAt = now
        put(new)
    }
    private fun put(p: Project) {
        project.value = p; selected.update { it.coerceIn(0, (p.scenes.size - 1).coerceAtLeast(0)) }
        canUndo.value = undo.isNotEmpty(); canRedo.value = redo.isNotEmpty()
        saving?.cancel(); saving = viewModelScope.launch { delay(500); repo.save(p) }
    }
    fun undo() { val p = undo.removeLastOrNull() ?: return; project.value?.let { redo.addLast(it) }; lastKey = null; put(p) }
    fun redo() { val p = redo.removeLastOrNull() ?: return; project.value?.let { undo.addLast(it) }; lastKey = null; put(p) }

    fun scene(key: String? = null, f: (Scene) -> Scene) { val i = selected.value; edit(key?.let { "$it$i" }) { p -> val s = p.scenes.getOrNull(i) ?: return@edit p; val n = f(s); val l = p.scenes.toMutableList().also { it[i] = n }; if (n.durationMs != s.durationMs) Timeline.replaceScenes(p, l) else p.copy(scenes = l) } }
    fun move(by: Int) { val i = selected.value; val j = i + by; val p = project.value ?: return; if (j !in p.scenes.indices || p.scenes[j].isEnd || p.scenes[i].isEnd) return; edit { q -> Timeline.replaceScenes(q, q.scenes.toMutableList().also { val s = it.removeAt(i); it.add(j, s) }) }; selected.value = j }
    fun removeScene() { val i = selected.value; edit { p -> if (p.scenes.size < 2) p else Timeline.replaceScenes(p, p.scenes.filterIndexed { n, _ -> n != i }) } }
    fun duplicateScene() { val i = selected.value; edit { p -> val s = p.scenes[i]; Timeline.replaceScenes(p, p.scenes.toMutableList().also { it.add(i + 1, s.copy(id = "s${System.nanoTime()}")) }) } }
    fun splitScene(atMs: Float) {
        edit { p ->
            val a = Timeline.activeAt(p, atMs); val i = if (a.b >= 0 && a.mix > .5f) a.b else a.a; val s = p.scenes[i]; val cut = (atMs - p.startOf(i)).toInt()
            if (cut < 300 || s.durationMs - cut < 300) { note.value = tr("ضع المؤشر داخل المشهد أولاً", "Move the playhead inside a scene first"); return@edit p }
            Timeline.replaceScenes(p, p.scenes.toMutableList().also { it[i] = s.copy(durationMs = cut); it.add(i + 1, s.copy(id = "s${System.nanoTime()}", durationMs = s.durationMs - cut, trimStartMs = s.trimStartMs + (cut * s.speed).toLong(), transition = Transition(TransitionType.CUT, 0))) })
        }
    }
    fun addMedia(uris: List<Uri>, replace: Boolean) = viewModelScope.launch {
        working.value = true
        for (u in uris) {
            val r = withContext(Dispatchers.Default) { runCatching { Analyzer.analyze(c, Uri.parse(keep(c, u))) } }.getOrNull()
            if (r == null) { note.value = tr("تعذّرت قراءة أحد الملفات", "One of the files could not be read"); continue }
            if (replace) scene { it.copy(media = r.media, focus = null, trimStartMs = r.media.bestStartMs) }
            else { edit { p -> val at = p.scenes.indexOfFirst { it.isEnd }.let { if (it < 0) p.scenes.size else it }; Timeline.replaceScenes(p, p.scenes.toMutableList().also { it.add(at, Scene("s${System.nanoTime()}", r.media, 2500, r.media.bestStartMs)) }) } }
        }
        working.value = false
    }
    fun setMusic(uri: Uri) = viewModelScope.launch {
        val u = withContext(Dispatchers.IO) { runCatching { keep(c, uri) }.getOrNull() } ?: run { note.value = tr("تعذّرت قراءة الملف الصوتي", "The audio file could not be read"); return@launch }
        edit { p -> p.copy(music = (p.music ?: MusicTrack(u, pulse = .3f)).copy(uri = u, name = nameOf(c, uri), startMs = 0, bpm = 0f, beats = emptyList(), manual = false)) }
        if (project.value?.music?.autoSync == true) beatSync()
    }
    private var syncing: Job? = null
    /** A new start point shifts every beat, so detected timing is worked out again; hand-made points are kept. */
    fun musicStart(ms: Long) { edit("ms") { q -> q.copy(music = q.music?.copy(startMs = ms)) }; val m = project.value?.music ?: return; if (m.autoSync && !m.manual) { syncing?.cancel(); syncing = viewModelScope.launch { delay(700); beatSync() } } }
    fun beatSync() = viewModelScope.launch {
        val p = project.value ?: return@launch; val m = p.music ?: return@launch
        working.value = true
        val b = withContext(Dispatchers.Default) { runCatching { Audio.beats(c, m.uri, m.startMs, p.durationMs.toLong()) }.getOrNull() }
        working.value = false
        if (b == null || b.bpm == 0f || b.confidence < .08f) { note.value = tr("لم أجد إيقاعاً واضحاً. يمكنك وضع النقاط يدوياً أثناء التشغيل", "No clear beat was found. You can tap the points by hand while it plays"); return@launch }
        edit { q -> if (q.music?.uri == m.uri) Timeline.syncTo(q, b.beatsMs, b.bpm) else q }
        note.value = tr("ضُبطت القصّات على إيقاع ${b.bpm.toInt()} نبضة في الدقيقة", "Cuts aligned to ${b.bpm.toInt()} BPM")
    }
    fun tapBeat(ms: Float) = edit { q -> val m = q.music ?: return@edit q; val old = if (m.manual) m.beats else emptyList(); if (old.any { kotlin.math.abs(it - ms) < 120 }) q else q.copy(music = m.copy(beats = (old + ms.toInt()).sorted(), manual = true, bpm = 0f)) }
    fun clearBeats() = edit { q -> q.copy(music = q.music?.copy(beats = emptyList(), manual = false, bpm = 0f)) }
    fun snapToPoints() { edit { q -> val m = q.music ?: return@edit q; Timeline.syncTo(q, m.beats, m.bpm, m.manual) }; note.value = tr("انتقلت القصّات إلى أقرب النقاط", "Cuts moved to the nearest points") }
    fun variation(done: (String) -> Unit) = viewModelScope.launch { val p = project.value ?: return@launch; val n = repo.newId(); val seed = (System.currentTimeMillis() % 100000).toInt(); val q = Variator.vary(p, seed, n).copy(name = p.name + " · " + (seed % 100)); repo.save(p); repo.save(q); cover(q); done(n) }
    fun saveTemplate(name: String) = viewModelScope.launch { val p = project.value ?: return@launch; runCatching { templates.add(TemplateEngine.fromProject(p, "my_${System.currentTimeMillis()}", name.ifBlank { p.name })) }.onSuccess { note.value = tr("حُفظ في «قوالبي»", "Saved under “Mine”") }.onFailure { note.value = it.message } }
    fun saveCoverImage(ms: Float) = viewModelScope.launch {
        val p = project.value ?: return@launch; working.value = true
        runCatching { val b = Stills.frames(c, p, listOf(ms), minOf(p.width, p.height)).first(); withContext(Dispatchers.IO) { ExportService.saveImage(c, b, "JewelCover_${System.currentTimeMillis()}.jpg") } }
            .onSuccess { note.value = tr("حُفظ الغلاف في معرض الصور", "Cover saved to the gallery") }.onFailure { note.value = tr("تعذّر حفظ الغلاف", "The cover could not be saved") }
        working.value = false
    }
    private suspend fun cover(p: Project) = runCatching { val f = repo.coverFile(p.id); val b = Stills.frames(c, p, listOf(AppModel.coverTime(p)), 360).first(); withContext(Dispatchers.IO) { f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }; repo.save(p, f.path) }
    fun learnExport() = viewModelScope.launch { project.value?.let { if (it.templateId.isNotEmpty()) prefs.learn(it.templateId, 3); repo.save(it); cover(it) } }
    fun useBrandLogo() = viewModelScope.launch { val b = prefs.brand.first(); val p = project.value ?: return@launch; if (b.logoPath.isEmpty()) { note.value = tr("أضف شعارك من «الهوية التجارية» أولاً", "Add your logo under Brand first"); return@launch }; val end = p.scenes.indexOfFirst { it.isEnd }; edit { it.copy(logo = LogoLayer(b.logoPath, if (end >= 0) p.startOf(end) + 150 else (p.durationMs - 2500).coerceAtLeast(0), p.durationMs, b.logoAnim ?: LogoAnim.GOLD_SHINE)) } }
}
