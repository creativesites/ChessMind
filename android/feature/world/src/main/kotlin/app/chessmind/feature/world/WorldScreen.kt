package app.chessmind.feature.world

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.chessmind.designsystem.CmColors
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.ByteArrayInputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Where the island can send the player in the classic screens. */
sealed interface WorldExit {
    data object Settings : WorldExit
    data object Progress : WorldExit
    data object Classic : WorldExit
    data class Review(val gameId: String) : WorldExit
}

@HiltViewModel
class WorldViewModel @Inject constructor(val api: WorldApi) : ViewModel()

object World {
    /** The oldest WebView whose JavaScript and CSS the page can use. Phones keep theirs up to date through the Play Store. */
    private const val OLDEST_WEBVIEW = 92

    /** The island also needs a WebView that can talk to the app safely (addWebMessageListener). */
    val supported: Boolean get() = runCatching {
        val version = WebView.getCurrentWebViewPackage()?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0
        version >= OLDEST_WEBVIEW && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
    }.getOrDefault(false)
}

/**
 * The island: the whole app as a place to walk around (world/README.md). The page is packaged in the app and never
 * touches the network. It stays loaded while the classic screens are open ([active] false), but asleep.
 */
@Composable
fun WorldScreen(active: Boolean, onExit: (WorldExit) -> Unit, onUnavailable: () -> Unit, viewModel: WorldViewModel = hiltViewModel()) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val awake = active && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    var attempt by rememberSaveable { mutableIntStateOf(0) }
    var ready by remember(attempt) { mutableStateOf(false) }
    var late by remember(attempt) { mutableStateOf(false) }
    var failed by remember(attempt) { mutableStateOf(false) }
    val exit by rememberUpdatedState(onExit)

    if (active) Immersive()
    LaunchedEffect(attempt, awake, ready) {
        if (awake && !ready) { delay(SLOW_START_MS); late = true }
    }
    Box(Modifier.fillMaxSize().background(SKY)) {
        key(attempt) {
            val host = rememberHost(viewModel.api, onReady = { ready = true }, onFailed = { late = true; failed = true }, onExit = { exit(it) }, onCrash = {
                if (attempt < MAX_RESTARTS) attempt++ else onUnavailable()
            })
            val density = LocalDensity.current
            val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            val top = with(density) { insets.getTop(density).toDp().value }
            val bottom = with(density) { insets.getBottom(density).toDp().value }
            LaunchedEffect(host, ready, top, bottom) {
                if (ready) host.tell("insets", buildJsonObject { put("st", top); put("sb", bottom) })
            }
            LaunchedEffect(host, awake) { host.awake(awake) }
            LaunchedEffect(host, ready) { if (ready) host.follow("skills", viewModel.api.skills) }
            LaunchedEffect(host, ready) { if (ready) host.follow("prefs", viewModel.api.settings) }
            AndroidView(factory = { host.web }, modifier = Modifier.fillMaxSize().imePadding())
            val activity = LocalActivity.current
            BackHandler(enabled = active) { host.back { activity?.moveTaskToBack(true) } }
        }
        if (late && !ready) {
            Column(Modifier.align(Alignment.BottomCenter).padding(24.dp).background(CmColors.Ink, RoundedCornerShape(24.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (failed) "The island couldn't start on this phone. It needs 3D graphics in Android System WebView; an update from the Play Store may help."
                    else "The island is taking a long time to load. It may be too much for this phone, or Android System WebView may need an update.",
                    color = CmColors.Text,
                )
                TextButton(onClick = { attempt++ }) { Text("Try again", color = CmColors.Gold) }
                TextButton(onClick = onUnavailable) { Text("Use the classic screens", color = CmColors.Gold) }
            }
        }
    }
}

private const val SLOW_START_MS = 40_000L
private const val MAX_RESTARTS = 2
private val SKY = Color(0xFF8FD3F5)

/** Full screen while the island is up, like any game; a swipe from the edge brings the bars back for a moment. */
@Composable
private fun Immersive() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun rememberHost(api: WorldApi, onReady: () -> Unit, onFailed: () -> Unit, onExit: (WorldExit) -> Unit, onCrash: () -> Unit): WorldHost {
    val context = LocalActivity.current as Context
    val ready by rememberUpdatedState(onReady)
    val failed by rememberUpdatedState(onFailed)
    val exit by rememberUpdatedState(onExit)
    val crash by rememberUpdatedState(onCrash)
    val host = remember { WorldHost(context, api, { ready() }, { failed() }, { exit(it) }, { crash() }) }
    DisposableEffect(host) { onDispose { host.close() } }
    return host
}

/** The page and its line to the app. Used on the main thread only. */
@SuppressLint("SetJavaScriptEnabled")
internal class WorldHost(
    context: Context,
    private val api: WorldApi,
    private val onReady: () -> Unit,
    private val onFailed: () -> Unit,
    private val onExit: (WorldExit) -> Unit,
    private val onCrash: () -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var page: JavaScriptReplyProxy? = null
    private var closed = false
    private var awake: Boolean? = null

    val web: WebView = WebView(context).apply {
        // Without an explicit size the WebView treats its height as "wrap content", and CSS vh units come out as 0.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        overScrollMode = View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = false
            textZoom = 100 // the page lays out its board in pixels
            setSupportZoom(false)
        }
    }

    init {
        val assets = WebViewAssetLoader.AssetsPathHandler(context)
        val loader = WebViewAssetLoader.Builder().addPathHandler("/world/") { path -> assets.handle("www/$path") }.build()
        web.webViewClient = object : WebViewClient() {
            /** Packaged files only: any other address gets an empty answer instead of the network. */
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.url.scheme == "data" || request.url.scheme == "blob") return null
                return loader.shouldInterceptRequest(request.url) ?: WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                Log.w(TAG, "The island's renderer stopped (crashed: ${detail.didCrash()})")
                if (!closed) onCrash()
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) Log.e(TAG, "${m.message()} (${m.sourceId()}:${m.lineNumber()})")
                return true
            }
        }
        // Only the packaged page, in its own frame, can reach the app.
        WebViewCompat.addWebMessageListener(web, "chessmind", setOf(ORIGIN)) { _, message: WebMessageCompat, _: Uri, isMainFrame, reply ->
            if (isMainFrame) { page = reply; message.data?.let(::receive) }
        }
        web.loadUrl("$ORIGIN/world/index.html")
    }

    private fun receive(text: String) {
        val m = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        fun field(key: String) = m[key]?.jsonPrimitive?.content.orEmpty()
        when (field("op")) {
            "ready" -> onReady()
            "failed" -> onFailed()
            "buzz" -> buzz(field("kind"))
            "go" -> when (field("to")) {
                "settings" -> onExit(WorldExit.Settings)
                "progress" -> onExit(WorldExit.Progress)
                "classic" -> onExit(WorldExit.Classic)
                "review" -> onExit(WorldExit.Review(field("game")))
            }
            else -> scope.launch {
                val answer = withContext(Dispatchers.Default) { api.answer(m) { name, d -> scope.launch { tell(name, d) } } }
                if (answer != null) post(answer)
            }
        }
    }

    fun tell(name: String, d: JsonElement) = post(event(name, d))

    suspend fun follow(name: String, changes: Flow<JsonElement>) = changes.collect { tell(name, it) }

    private fun post(m: JsonObject) {
        if (!closed) runCatching { page?.postMessage(m.toString()) }
    }

    /** The page stops drawing, thinking and making sound while it isn't on screen. */
    fun awake(on: Boolean) {
        if (closed || on == awake) return
        awake = on
        if (on) { web.onResume(); web.visibility = View.VISIBLE; web.requestFocus() }
        web.keepScreenOn = on
        tell("sleep", JsonPrimitive(!on))
        if (!on) web.postDelayed({ if (awake == false && !closed) { web.onPause(); web.visibility = View.INVISIBLE } }, SLEEP_AFTER_MS)
    }

    /** The back button: the page closes what's open, or [leave] runs. */
    fun back(leave: () -> Unit) = web.evaluateJavascript("!!(window.island && island.back())") { if (it != "true") leave() }

    private fun buzz(kind: String) {
        val c = when (kind) {
            "move" -> HapticFeedbackConstants.KEYBOARD_TAP
            "take", "check" -> HapticFeedbackConstants.LONG_PRESS
            "hold", "lose" -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            "good", "win" -> if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            else -> HapticFeedbackConstants.CLOCK_TICK
        }
        web.performHapticFeedback(c)
    }

    fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
    }

    private companion object {
        const val TAG = "ChessMindWorld"
        const val ORIGIN = "https://appassets.androidplatform.net"
        /** Long enough for the page to save and fall silent. */
        const val SLEEP_AFTER_MS = 200L
    }
}
