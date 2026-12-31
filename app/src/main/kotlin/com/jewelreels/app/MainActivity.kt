package com.jewelreels.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.jewelreels.app.ui.*
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val m: AppModel by viewModels()
    override fun attachBaseContext(c: Context) = super.attachBaseContext(Lang.wrap(c))
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        enableEdgeToEdge()
        setContent {
            val s by m.settings.collectAsState()
            val set = s ?: return@setContent
            LaunchedEffect(set.dark) {
                val bars = if (set.dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0x66000000)
                enableEdgeToEdge(bars, bars)
            }
            JewelTheme(set.dark, set.accent) {
                Surface(Modifier.semantics { testTagsAsResourceId = true }, color = MaterialTheme.colorScheme.background) {
                    val nav = rememberNavController()
                    val back: () -> Unit = { nav.popBackStack() }
                    fun create(t: String?) { m.newDraft(t); nav.navigate("create") }
                    NavHost(nav, "home", enterTransition = { fadeIn(tween(220)) }, exitTransition = { fadeOut(tween(160)) }) {
                        composable("home") { Home(m, { create(null) }, { create("studio") }, { nav.navigate(it) }) }
                        composable("create") { Create(m, back, { nav.navigate("proposals") }, { id -> nav.navigate("editor/$id") { popUpTo("home") } }) }
                        composable("proposals") { Proposals(m, back) { id -> nav.navigate("editor/$id") { popUpTo("home") } } }
                        composable("templates?cat={cat}") { e -> Templates(m, e.arguments?.getString("cat").orEmpty(), back) { nav.navigate("template/$it") } }
                        composable("template/{id}") { e -> TemplateDetail(m, e.arguments?.getString("id").orEmpty(), back) { create(it) } }
                        composable("projects?fav={fav}") { e -> Projects(m, e.arguments?.getString("fav") == "1", back) { nav.navigate("editor/$it") } }
                        composable("brand") { Brand(m, back) }
                        composable("settings") { SettingsPage(m, back) { recreate() } }
                        composable("editor/{id}") { Editor(m, back) { id -> nav.navigate("editor/$id") { popUpTo("home") } } }
                    }
                }
            }
        }
    }
}
