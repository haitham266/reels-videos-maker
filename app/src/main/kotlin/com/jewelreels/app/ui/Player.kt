package com.jewelreels.app.ui

import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jewelreels.app.engine.PreviewPlayer
import com.jewelreels.core.Project

@Composable
fun rememberPlayer(): PreviewPlayer {
    val c = LocalContext.current.applicationContext
    val p = remember { PreviewPlayer(c) }
    val o = LocalLifecycleOwner.current
    DisposableEffect(o) {
        val l = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) p.pause() }
        o.lifecycle.addObserver(l)
        onDispose { o.lifecycle.removeObserver(l); p.release() }
    }
    return p
}

/** The real reel, drawn by the export engine. [safe] shows where social apps cover the picture. */
@Composable
fun ReelView(player: PreviewPlayer, project: Project, modifier: Modifier = Modifier, safe: Boolean = false) {
    LaunchedEffect(project) { player.set(project) }
    Box(modifier, Alignment.Center) {
        Box(Modifier.aspectRatio(project.aspect).testTag("reel")) {
            AndroidView({ TextureView(it).apply { isOpaque = true; player.attach(this) } }, Modifier.fillMaxSize())
            if (safe && project.aspect < .7f) Canvas(Modifier.fillMaxSize()) {
                val s = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
                drawRect(Color.White.copy(.35f), Offset(size.width * .05f, size.height * .13f), Size(size.width * .81f, size.height * .66f), style = s)
            }
            val err by player.error.collectAsState()
            err?.let { Text(tr("تعذّر عرض المعاينة على هذا الجهاز: ", "Preview failed on this phone: ") + it, Modifier.align(Alignment.Center).padding(16.dp), color = Color.White) }
        }
    }
}

@Composable
fun Transport(player: PreviewPlayer, total: Int, modifier: Modifier = Modifier) {
    val pos by player.position.collectAsState(); val on by player.isPlaying.collectAsState()
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ player.toggle() }, Modifier.size(52.dp).testTag("play")) { Icon(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (on) tr("إيقاف", "Pause") else tr("تشغيل", "Play"), Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary) }
        // Time always runs left to right, like the footage itself.
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
            Slider(pos.coerceIn(0f, total.toFloat()), { player.pause(); player.seek(it) }, Modifier.weight(1f), valueRange = 0f..total.toFloat().coerceAtLeast(1f))
            Text("${time(pos)} / ${time(total.toFloat())}", Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
