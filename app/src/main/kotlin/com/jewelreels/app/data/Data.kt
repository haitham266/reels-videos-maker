package com.jewelreels.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.jewelreels.app.engine.ExportOptions
import com.jewelreels.core.AppJson
import com.jewelreels.core.BrandKit
import com.jewelreels.core.ProductInfo
import com.jewelreels.core.Project
import com.jewelreels.core.Template
import com.jewelreels.core.TemplateIO
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Entity(tableName = "projects")
data class ProjectRow(@PrimaryKey val id: String, val name: String, val json: String, val createdAt: Long, val updatedAt: Long, val favorite: Boolean = false, val cover: String = "")

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC") fun all(): Flow<List<ProjectRow>>
    @Query("SELECT * FROM projects WHERE id = :id") suspend fun get(id: String): ProjectRow?
    @Upsert suspend fun put(r: ProjectRow)
    @Query("DELETE FROM projects WHERE id = :id") suspend fun delete(id: String)
    @Query("UPDATE projects SET favorite = :on WHERE id = :id") suspend fun favorite(id: String, on: Boolean)
}

@Database(entities = [ProjectRow::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() { abstract fun projects(): ProjectDao }

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides @Singleton fun db(@ApplicationContext c: Context): AppDb = Room.databaseBuilder(c, AppDb::class.java, "jewel.db").build()
    @Provides fun dao(db: AppDb): ProjectDao = db.projects()
}

/** Access for code Hilt does not construct (instrumented tests). */
@dagger.hilt.EntryPoint
@InstallIn(SingletonComponent::class)
interface RepoEntry { fun repo(): ProjectRepo }

@Serializable
data class Settings(
    val appName: String = "", val dark: Boolean = true, val accent: String = "#D9B777", val exportSide: Int = 1080, val exportFps: Int = 30, val hevc: Boolean = false,
    val safeZones: Boolean = true, val favorites: Set<String> = emptySet(), val taste: Map<String, Int> = emptyMap(), val used: Map<String, Int> = emptyMap(), val product: ProductInfo = ProductInfo(),
) { fun options() = ExportOptions(exportSide, exportFps, hevc) }

private val Context.store by preferencesDataStore("settings")

@Singleton
class SettingsRepo @Inject constructor(@ApplicationContext private val c: Context) {
    private val sKey = stringPreferencesKey("settings"); private val bKey = stringPreferencesKey("brand")
    val settings: Flow<Settings> = c.store.data.map { p -> p[sKey]?.let { runCatching { AppJson.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings() }
    val brand: Flow<BrandKit> = c.store.data.map { p -> p[bKey]?.let { runCatching { AppJson.decodeFromString<BrandKit>(it) }.getOrNull() } ?: BrandKit() }
    suspend fun update(f: (Settings) -> Settings) { c.store.edit { p -> p[sKey] = AppJson.encodeToString(f(p[sKey]?.let { runCatching { AppJson.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings())) } }
    suspend fun updateBrand(f: (BrandKit) -> BrandKit) { c.store.edit { p -> p[bKey] = AppJson.encodeToString(f(p[bKey]?.let { runCatching { AppJson.decodeFromString<BrandKit>(it) }.getOrNull() } ?: BrandKit())) } }
    /** Local taste memory: what was opened, exported or thrown away. Never leaves the phone. */
    suspend fun learn(template: String, points: Int) = update { it.copy(used = if (points > 0) it.used + (template to (it.used[template] ?: 0) + 1) else it.used, taste = it.taste + (template to ((it.taste[template] ?: 0) + points).coerceIn(-5, 20))) }

    suspend fun importLogo(uri: Uri): String = withContext(Dispatchers.IO) {
        val name = c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "logo.png"
        val svg = name.endsWith(".svg", true) || c.contentResolver.getType(uri)?.contains("svg") == true
        val dir = File(c.filesDir, "brand").apply { mkdirs() }
        val f = File(dir, "logo-${System.currentTimeMillis()}.${if (svg) "svg" else "png"}")
        c.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        if (com.jewelreels.app.engine.Overlays.logo(f.path, 64) == null) { f.delete(); throw IllegalArgumentException("unreadable logo") }
        f.path // older logo files stay: saved projects still use them
    }
}

@Singleton
class ProjectRepo @Inject constructor(private val dao: ProjectDao, @ApplicationContext private val c: Context) {
    val all: Flow<List<ProjectRow>> = dao.all()
    fun newId(): String = UUID.randomUUID().toString().take(12)
    suspend fun load(id: String): Project? = dao.get(id)?.let { runCatching { AppJson.decodeFromString<Project>(it.json) }.getOrNull() }
    suspend fun save(p: Project, cover: String? = null) {
        val old = dao.get(p.id); val now = System.currentTimeMillis()
        dao.put(ProjectRow(p.id, p.name, AppJson.encodeToString(p.copy(updatedAt = now)), old?.createdAt ?: now, now, old?.favorite ?: false, cover ?: old?.cover ?: ""))
    }
    suspend fun delete(id: String) { dao.get(id)?.cover?.takeIf { it.isNotEmpty() }?.let { File(it).delete() }; dao.delete(id) }
    suspend fun favorite(id: String, on: Boolean) = dao.favorite(id, on)
    suspend fun duplicate(id: String): String? = load(id)?.let { p -> newId().also { n -> save(p.copy(id = n, name = p.name + " 2")) } }
    fun coverFile(id: String) = File(File(c.filesDir, "covers").apply { mkdirs() }, "$id-${System.currentTimeMillis()}.jpg")
}

@Singleton
class TemplateRepo @Inject constructor(@ApplicationContext private val c: Context) {
    private val dir = File(c.filesDir, "templates")
    private val _all = MutableStateFlow<List<Template>>(emptyList())
    val all: StateFlow<List<Template>> = _all
    private var builtin: List<Template> = emptyList()

    suspend fun load(): List<Template> = withContext(Dispatchers.IO) {
        if (builtin.isEmpty()) builtin = c.assets.list("templates")!!.filter { it.endsWith(".json") }.sorted().map { n -> TemplateIO.parse(c.assets.open("templates/$n").bufferedReader().use { it.readText() }) }
        val mine = dir.listFiles().orEmpty().filter { it.extension == "json" }.sortedByDescending { it.lastModified() }.mapNotNull { f -> runCatching { TemplateIO.parse(f.readText()) }.getOrNull()?.takeIf { TemplateIO.problems(it).isEmpty() } }
        (mine + builtin.filter { b -> mine.none { it.id == b.id } }).also { _all.value = it }
    }
    fun isCustom(t: Template) = File(dir, "${t.id}.json").exists()
    suspend fun add(t: Template) = withContext(Dispatchers.IO) {
        TemplateIO.problems(t).let { require(it.isEmpty()) { it.joinToString() } }
        dir.mkdirs(); File(dir, "${t.id}.json").writeText(AppJson.encodeToString(t)); load(); Unit
    }
    suspend fun remove(t: Template) = withContext(Dispatchers.IO) { File(dir, "${t.id}.json").delete(); load(); Unit }
    suspend fun importPack(uri: Uri): Int = withContext(Dispatchers.IO) {
        val list = TemplateIO.importPack(c.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
        dir.mkdirs(); list.forEach { File(dir, "${it.id}.json").writeText(AppJson.encodeToString(it)) }; load(); list.size
    }
    suspend fun exportPack(uri: Uri): Int = withContext(Dispatchers.IO) {
        val mine = _all.value.filter { isCustom(it) }.ifEmpty { _all.value }
        c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(TemplateIO.exportPack("Jewel Reels", mine).toByteArray()) }; mine.size
    }
}
