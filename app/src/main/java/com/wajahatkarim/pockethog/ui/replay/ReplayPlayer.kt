package com.wajahatkarim.pockethog.ui.replay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wajahatkarim.pockethog.data.PostHogRepository
import com.wajahatkarim.pockethog.data.SnapshotSource
import com.wajahatkarim.pockethog.net.bool
import com.wajahatkarim.pockethog.net.long
import com.wajahatkarim.pockethog.net.str
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.UUID

/**
 * Runs PostHog's own replay player in a WebView. The page never sees the API key: it asks for a range of blocks, and
 * this class fetches them and hands over the text.
 */
@Stable
class ReplayPlayer(context: Context, private val repository: PostHogRepository, private val recordingId: String, private val scope: CoroutineScope) {
    enum class Status { LOADING, READY, FAILED }

    var status by mutableStateOf(Status.LOADING)
        private set
    var error by mutableStateOf<Throwable?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var ended by mutableStateOf(false)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var skipInactivity by mutableStateOf(true)
        private set
    var startTs by mutableLongStateOf(0)
        private set
    var endTs by mutableLongStateOf(0)
        private set
    var position by mutableLongStateOf(0)
        private set

    private var sources: List<SnapshotSource> = emptyList()
    private var pageReady = false

    @SuppressLint("SetJavaScriptEnabled")
    val view: WebView = WebView(context).apply {
        setBackgroundColor(Color.TRANSPARENT)
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        webViewClient = object : WebViewClient() {
            // A link inside a recording must not take the player anywhere.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        // The name is the one PostHog's player posts its messages to.
        addJavascriptInterface(PlayerBridge(::onMessage), "ReactNativeWebView")
    }

    fun load() {
        status = Status.LOADING
        error = null
        ended = false
        pageReady = false
        scope.launch {
            guarded {
                val page = async(Dispatchers.IO) { view.context.assets.open("replay/player.html").bufferedReader().readText() }
                sources = repository.snapshotSources(recordingId)
                if (sources.isEmpty()) throw IllegalStateException("This recording has no data yet. If it just ended, give PostHog a few minutes.")
                startTs = sources.first().startTs
                endTs = sources.maxOf { it.endTs }
                position = startTs
                val html = page.await().replace("__NONCE__", UUID.randomUUID().toString().replace("-", ""))
                view.loadDataWithBaseURL(ORIGIN, html, "text/html", "utf-8", null)
            }
        }
    }

    fun toggle() {
        if (ended) {
            ended = false
            playing = true
            seek(startTs)
            command("play")
        } else {
            playing = !playing
            command(if (playing) "play" else "pause")
        }
    }

    fun seek(ts: Long) {
        position = ts.coerceIn(startTs, endTs)
        ended = false
        command("seek") { put("ts", position) }
    }

    fun changeSpeed(value: Float) {
        speed = value
        command("speed") { put("speed", value) }
    }

    fun changeSkipInactivity(on: Boolean) {
        skipInactivity = on
        command("skipInactivity") { put("on", on) }
    }

    fun pause() {
        if (!playing) return
        playing = false
        command("pause")
    }

    fun release() {
        view.removeJavascriptInterface("ReactNativeWebView")
        view.destroy()
    }

    private fun onMessage(message: JsonElement) {
        when (message.str("type")) {
            "loaded" -> if (!pageReady) start()
            "need" -> fetchBlocks(message.long("requestId"), message.long("from").toInt(), message.long("to").toInt())
            "status" -> when (message.str("status")) {
                "readyToPlay" -> status = Status.READY
                "loading" -> if (status != Status.FAILED) status = Status.LOADING
                "error" -> fail(IllegalStateException(message.str("message") ?: "The player stopped"))
            }
            "time" -> {
                position = message.long("ts").coerceIn(startTs, endTs)
                if (message.bool("playing")) playing = true
            }
            "ended" -> {
                position = endTs
                playing = false
                ended = true
            }
        }
    }

    private fun start() {
        pageReady = true
        playing = true
        command("init") {
            put("sessionId", recordingId)
            putJsonArray("sources") {
                sources.forEach { addJsonObject { put("startTs", it.startTs); put("endTs", it.endTs) } }
            }
            put("speed", speed)
            put("skipInactivity", skipInactivity)
        }
        command("prepare") {
            put("targetTs", startTs)
            put("endTs", null as Long?)
            put("play", true)
        }
    }

    /** A personal API key may ask for 21 blocks at a time, fewer than the page asks for. */
    private fun fetchBlocks(requestId: Long, from: Int, to: Int) {
        scope.launch {
            try {
                for (first in from..to step MAX_BLOCKS) {
                    val last = minOf(to, first + MAX_BLOCKS - 1)
                    val text = repository.snapshotBlocks(recordingId, first, last)
                    val parts = withContext(Dispatchers.Default) { split(if (text.endsWith("\n")) text else text + "\n") }
                    parts.forEachIndexed { index, part -> sendBlocks(requestId, part, done = last == to && index == parts.lastIndex) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                fail(failure)
                command("blocksFailed") {
                    put("requestId", requestId)
                    put("message", "Could not load this part")
                }
            }
        }
    }

    private suspend fun sendBlocks(requestId: Long, text: String, done: Boolean) {
        val quoted = withContext(Dispatchers.Default) { JsonPrimitive(text).toString() }
        run("window.__phonePlayer.command({type:'blocks',requestId:$requestId,done:$done,text:$quoted})")
    }

    private fun split(text: String): List<String> {
        val parts = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(text.length, start + PART_CHARS)
            if (end < text.length && text[end - 1].isHighSurrogate()) end--
            parts += text.substring(start, end)
            start = end
        }
        return parts
    }

    private fun command(type: String, fields: JsonObjectBuilder.() -> Unit = {}) {
        if (!pageReady) return
        val json = buildJsonObject {
            put("type", type)
            fields()
        }
        run("window.__phonePlayer.command($json)")
    }

    private fun run(script: String) = view.evaluateJavascript(script, null)

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            fail(failure)
        }
    }

    private fun fail(failure: Throwable) {
        if (status == Status.FAILED) return
        error = failure
        status = Status.FAILED
        playing = false
    }

    private companion object {
        // Never resolves, so the page has no origin it could reach.
        const val ORIGIN = "https://replay-player.invalid/"
        const val MAX_BLOCKS = 21
        const val PART_CHARS = 512 * 1024
    }
}

/** The WebView calls this on its own thread. */
class PlayerBridge(private val onMessage: (JsonElement) -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun postMessage(message: String) {
        val json = runCatching { Json.parseToJsonElement(message) }.getOrNull() ?: return
        main.post { onMessage(json) }
    }
}
