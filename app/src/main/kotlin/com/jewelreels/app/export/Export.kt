package com.jewelreels.app.export

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.PowerManager
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jewelreels.app.MainActivity
import com.jewelreels.app.R
import com.jewelreels.app.engine.ExportCancelled
import com.jewelreels.app.engine.ExportOptions
import com.jewelreels.app.engine.Exporter
import com.jewelreels.app.engine.MissingMediaException
import com.jewelreels.app.engine.NoSpaceException
import com.jewelreels.core.Project
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException

enum class JobState { WAITING, RUNNING, DONE, FAILED, CANCELLED }
enum class Failure { NONE, NO_SPACE, MISSING_MEDIA, OTHER }
data class ExportJob(val project: Project, val options: ExportOptions, val state: JobState = JobState.WAITING, val progress: Float = 0f, val uri: Uri? = null, val failure: Failure = Failure.NONE, val detail: String = "")

object ExportQueue {
    private val _jobs = MutableStateFlow<List<ExportJob>>(emptyList())
    val jobs: StateFlow<List<ExportJob>> = _jobs
    @Volatile var cancelled = false; private set

    fun start(ctx: Context, projects: List<Project>, o: ExportOptions): Boolean {
        if (_jobs.value.any { it.state == JobState.RUNNING || it.state == JobState.WAITING }) return false
        cancelled = false
        _jobs.value = projects.map { ExportJob(it, o) }
        ContextCompat.startForegroundService(ctx, Intent(ctx, ExportService::class.java))
        return true
    }
    fun cancel() { cancelled = true }
    internal fun set(i: Int, f: (ExportJob) -> ExportJob) = _jobs.update { l -> l.mapIndexed { n, j -> if (n == i) f(j) else j } }
}

/** Export keeps running with the screen off. One reel at a time: phones have few hardware encoders and heat up. */
class ExportService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    @Volatile private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) { ExportQueue.cancel(); if (worker == null) stopSelf(); return START_NOT_STICKY }
        nm.createNotificationChannel(NotificationChannel("export", getString(R.string.export_channel), NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 35) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        ServiceCompat.startForeground(this, 1, note(0f, 1, 1), type)
        if (worker == null) worker = Thread({ run(); worker = null; ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }, "export").apply { start() }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) { ExportQueue.cancel() }
    override fun onDestroy() { ExportQueue.cancel(); super.onDestroy() }

    private fun run() {
        val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jewel:export")
        lock.acquire(6 * 3600_000L)
        try {
            val n = ExportQueue.jobs.value.size
            for (i in 0 until n) {
                if (ExportQueue.cancelled) { ExportQueue.set(i) { it.copy(state = JobState.CANCELLED) }; continue }
                ExportQueue.set(i) { it.copy(state = JobState.RUNNING) }
                val job = ExportQueue.jobs.value[i]
                val tmp = File(cacheDir, "export").apply { mkdirs() }.let { File(it, "${job.project.id}.mp4") }
                try {
                    var last = -1
                    Exporter.export(this, job.project, job.options, tmp, { ExportQueue.cancelled }) { p ->
                        val pc = (p * 100).toInt()
                        if (pc != last) { last = pc; ExportQueue.set(i) { it.copy(progress = p) }; if (pc % 2 == 0) nm.notify(1, note(p, i + 1, n)) }
                    }
                    val uri = save(this, tmp, fileName(job.project))
                    ExportQueue.set(i) { it.copy(state = JobState.DONE, progress = 1f, uri = uri) }
                } catch (e: Throwable) {
                    val f = when (e) { is NoSpaceException -> Failure.NO_SPACE; is MissingMediaException -> Failure.MISSING_MEDIA; else -> Failure.OTHER }
                    if (e !is ExportCancelled) android.util.Log.e("export", "failed", e)
                    ExportQueue.set(i) { it.copy(state = if (e is ExportCancelled) JobState.CANCELLED else JobState.FAILED, failure = f, detail = (e as? NoSpaceException)?.needMb?.toString() ?: (e as? MissingMediaException)?.media?.name ?: e.message ?: "") }
                } finally { tmp.delete() }
            }
        } finally { if (lock.isHeld) lock.release() }
    }

    private fun note(p: Float, i: Int, n: Int): Notification = NotificationCompat.Builder(this, "export").setSmallIcon(R.drawable.ic_gem)
        .setContentTitle(getString(R.string.exporting) + if (n > 1) " $i/$n" else "").setContentText("${(p * 100).toInt()}%").setProgress(100, (p * 100).toInt(), false).setOngoing(true).setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE))
        .addAction(0, getString(R.string.cancel), PendingIntent.getService(this, 1, Intent(this, ExportService::class.java).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE)).build()

    companion object {
        const val CANCEL = "cancel"
        private fun fileName(p: Project) = "JewelReel_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date()) + "_" + p.id.take(4) + ".mp4"

        /** Copies into Movies/JewelReels; the entry becomes visible only when the whole file is there. */
        fun save(ctx: Context, f: File, name: String): Uri {
            val r = ctx.contentResolver
            val v = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name); put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/JewelReels"); put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = r.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v) ?: throw IOException("gallery")
            try {
                r.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o, 1 shl 20) } }
                r.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                return uri
            } catch (e: Exception) { r.delete(uri, null, null); throw e }
        }

        fun saveImage(ctx: Context, b: android.graphics.Bitmap, name: String): Uri {
            val r = ctx.contentResolver
            val v = ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/JewelReels") }
            val uri = r.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v) ?: throw IOException("gallery")
            r.openOutputStream(uri)!!.use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
            return uri
        }
    }
}
