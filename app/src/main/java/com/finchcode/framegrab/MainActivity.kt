package com.finchcode.framegrab

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import com.finchcode.framegrab.core.Mode
import com.finchcode.framegrab.ui.AlbumScreen
import com.finchcode.framegrab.ui.EditorScreen
import com.finchcode.framegrab.ui.Fg
import com.finchcode.framegrab.ui.FrameGrabTheme
import com.finchcode.framegrab.ui.HomeScreen
import com.finchcode.framegrab.ui.LicensesScreen
import com.finchcode.framegrab.ui.MotionPickerScreen
import com.finchcode.framegrab.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    private val incoming = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent { FrameGrabTheme { App(incoming) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        val u = when (i?.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
            Intent.ACTION_VIEW -> i.data
            else -> null
        }
        if (u != null) incoming.value = u
    }
}

sealed interface Route {
    data object Home : Route
    data class Editor(val uri: Uri, val mode: Mode, val name: String?) : Route
    data class Album(val id: String) : Route
    data object Settings : Route
    data object Licenses : Route
    data object MotionPicker : Route
}

@Composable
fun App(incoming: MutableState<Uri?>) {
    val stack = remember { mutableStateListOf<Route>(Route.Home) }
    var version by remember { mutableIntStateOf(0) }
    fun push(r: Route) { stack.add(r) }
    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
        version++
    }

    LaunchedEffect(incoming.value) {
        incoming.value?.let {
            stack.add(Route.Editor(it, Mode.MANUAL, null))
            incoming.value = null
        }
    }
    BackHandler(enabled = stack.size > 1) { pop() }

    val baseIndex = stack.indexOfLast { it is Route.Home || it is Route.Editor }.coerceAtLeast(0)
    val base = stack[baseIndex]

    Box(Modifier.fillMaxSize().background(Fg.Bg)) {
        key(base) {
            when (base) {
                is Route.Home -> HomeScreen(
                    version = version,
                    onOpen = { u, m, n -> push(Route.Editor(u, m, n)) },
                    onAlbum = { push(Route.Album(it)) },
                    onSettings = { push(Route.Settings) },
                    onMotionPick = { push(Route.MotionPicker) },
                )
                is Route.Editor -> EditorScreen(
                    uri = base.uri,
                    nameOverride = base.name,
                    initialMode = base.mode,
                    active = baseIndex == stack.lastIndex,
                    onBack = { pop() },
                    onAlbum = { push(Route.Album(it)) },
                    onSettings = { push(Route.Settings) },
                )
                else -> {}
            }
        }
        for (i in baseIndex + 1 until stack.size) {
            val r = stack[i]
            key(r) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Fg.Bg)
                        .clickable(remember { MutableInteractionSource() }, null) {},
                ) {
                    when (r) {
                        is Route.Album -> AlbumScreen(r.id, onBack = { pop() })
                        is Route.Settings -> SettingsScreen(onBack = { pop() }, onLicenses = { push(Route.Licenses) })
                        is Route.Licenses -> LicensesScreen(onBack = { pop() })
                        is Route.MotionPicker -> MotionPickerScreen(
                            onBack = { pop() },
                            onPicked = { u, n -> stack.removeAt(stack.lastIndex); push(Route.Editor(u, Mode.MANUAL, n)) },
                        )
                        else -> {}
                    }
                }
            }
        }
    }
}
