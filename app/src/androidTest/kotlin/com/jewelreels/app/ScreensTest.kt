package com.jewelreels.app

import android.content.Intent
import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Walks through the installed app like a person: every tap goes through the real screen. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    private val d = UiDevice.getInstance(TestData.ins)
    private fun shot(n: String) {
        Thread.sleep(2500)
        val png = android.os.ParcelFileDescriptor.AutoCloseInputStream(TestData.ins.uiAutomation.executeShellCommand("screencap -p")).use { it.readBytes() }
        val b = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size) ?: return
        File(TestData.evidence, "ui-$n.jpg").outputStream().use { Bitmap.createScaledBitmap(b, 540, 540 * b.height / b.width, true).compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }
    private fun tap(tag: String, wait: Long = 20_000) { val o = d.wait(Until.findObject(By.res(tag)), wait); assertNotNull("screen has no '$tag'", o); o.click(); d.waitForIdle(1500) }
    private fun start() { d.wakeUp(); val i = TestData.c.packageManager.getLaunchIntentForPackage(TestData.c.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK); TestData.c.startActivity(i); if (!d.wait(Until.hasObject(By.res("auto")), 60_000)) { shot("99-start-failed"); fail("home did not appear") } }

    @Test fun walk() {
        start(); shot("01-home")
        tap("brand"); shot("02-brand"); d.pressBack()
        tap("templates"); Thread.sleep(25_000); shot("03-templates")
        tap("t-royal_ring_ad"); Thread.sleep(6000); shot("04-template"); tap("use"); assertTrue(d.wait(Until.hasObject(By.res("pick")), 10_000)); shot("05-create")
        start()
        tap("projects"); shot("06-projects")
    }

    @Test fun edit_and_export() {
        // The system photo picker belongs to another app, so the project is seeded; everything after that is taps.
        val media = TestData.photos().take(3).map { com.jewelreels.app.engine.Analyzer.analyze(TestData.c, it).media } + com.jewelreels.app.engine.Analyzer.analyze(TestData.c, TestData.clips()[0]).media
        val t = com.jewelreels.core.TemplateIO.parse(TestData.c.assets.open("templates/" + TestData.c.assets.list("templates")!!.first { "gulf" in it }).bufferedReader().readText())
        val p = com.jewelreels.core.TemplateEngine.build(t, media, com.jewelreels.core.BrandKit(name = "متجري", logoPath = TestData.logo()), com.jewelreels.core.ProductInfo(tagline = "فخامة تُروى بالذهب"), "seed", durationMs = 8000)
        // Same file the app uses; the app process is this process, so Room is opened once through Hilt.
        val db = dagger.hilt.EntryPoints.get(TestData.c.applicationContext, com.jewelreels.app.data.RepoEntry::class.java).repo()
        kotlinx.coroutines.runBlocking { db.save(p) }
        start(); tap("projects"); tap("project"); assertTrue(d.wait(Until.hasObject(By.res("reel")), 20_000)); Thread.sleep(4000); shot("07-editor")
        tap("scene1"); tap("later"); shot("08-reordered")
        val moved = kotlinx.coroutines.runBlocking { kotlinx.coroutines.delay(1500); db.load("seed")!! }
        assertEquals(p.scenes[1].id, moved.scenes[2].id)
        tap("tab-TEXT"); tap("addText"); shot("09-text"); tap("tab-LOOK"); shot("10-look"); tap("tab-FX"); shot("11-fx"); tap("tab-SOUND"); shot("12-sound")
        tap("play"); Thread.sleep(3000); tap("export"); shot("13-export")
    }
}
