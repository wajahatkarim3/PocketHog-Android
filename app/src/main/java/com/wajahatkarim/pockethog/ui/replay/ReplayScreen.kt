package com.wajahatkarim.pockethog.ui.replay

import android.content.res.Configuration
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wajahatkarim.pockethog.data.Format
import com.wajahatkarim.pockethog.data.Recording
import com.wajahatkarim.pockethog.data.SessionEvent
import com.wajahatkarim.pockethog.ui.LocalRepository
import com.wajahatkarim.pockethog.ui.components.ErrorMessage
import com.wajahatkarim.pockethog.ui.components.MutedText
import com.wajahatkarim.pockethog.ui.components.Screen
import com.wajahatkarim.pockethog.ui.components.resourceViewModel
import com.wajahatkarim.pockethog.ui.screens.Loaded
import com.wajahatkarim.pockethog.ui.theme.Amber

@Composable
fun ReplayScreen(id: String, onBack: () -> Unit) {
    val repository = LocalRepository.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { ReplayPlayer(context, repository, id, scope) }
    var fullscreen by remember { mutableStateOf(false) }
    val recordingModel = resourceViewModel("recording:$id") { repository.recording(id) }
    val recording by recordingModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(player) { player.load() }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }
    KeepScreenOn(player.playing)
    BackHandler(fullscreen) { fullscreen = false }

    HideSystemBars(fullscreen)

    val stage: @Composable (Modifier) -> Unit = { modifier -> Stage(player, modifier) }
    if (fullscreen) {
        Column(Modifier.fillMaxSize().background(Color.Black).navigationBarsPadding()) {
            stage(Modifier.weight(1f))
            Box(Modifier.background(MaterialTheme.colorScheme.background)) { Controls(player, true) { fullscreen = false } }
        }
        return
    }
    val info = recording.data
    Screen(info?.person ?: "Session replay", onBack, subtitle = info?.let { "${Format.dateTime(it.startTime)} · ${if (it.mobile) "App" else "Web"}" }) { padding ->
        val details: @Composable (Modifier) -> Unit = { modifier ->
            if (info != null) Timeline(info, player, modifier) else Box(modifier.padding(16.dp)) { Loaded(recording) {} }
        }
        if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            Row(Modifier.fillMaxSize().padding(padding)) {
                stage(Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f)) {
                    Controls(player, false) { fullscreen = true }
                    details(Modifier.weight(1f))
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                stage(Modifier.weight(1f))
                Controls(player, false) { fullscreen = true }
                details(Modifier.weight(0.55f))
            }
        }
    }
}

@Composable
private fun KeepScreenOn(on: Boolean) {
    val window = LocalActivity.current?.window
    DisposableEffect(on, window) {
        if (on) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

@Composable
private fun HideSystemBars(hide: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(hide, window) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (hide) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun Stage(player: ReplayPlayer, modifier: Modifier) {
    Box(modifier.fillMaxWidth().background(Color(0xFF151515)), Alignment.Center) {
        AndroidView(
            factory = {
                // Full screen moves the same view to a new place in the tree.
                (player.view.parent as? ViewGroup)?.removeView(player.view)
                player.view
            },
            modifier = Modifier.fillMaxSize().padding(8.dp).semantics { contentDescription = "Session recording" },
        )
        when (player.status) {
            ReplayPlayer.Status.LOADING -> CircularProgressIndicator(color = Color.White)
            ReplayPlayer.Status.FAILED -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), Alignment.Center) {
                player.error?.let { ErrorMessage(it, player::load) }
            }
            ReplayPlayer.Status.READY -> Unit
        }
    }
}

private val speeds = listOf(1f, 2f, 4f, 8f)

@Composable
private fun Controls(player: ReplayPlayer, fullscreen: Boolean, onFullscreen: () -> Unit) {
    val length = (player.endTs - player.startTs).coerceAtLeast(1)
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: ((player.position - player.startTs).toFloat() / length)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Slider(
            value = fraction.coerceIn(0f, 1f),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { player.seek(player.startTs + (it * length).toLong()) }
                dragging = null
            },
            enabled = player.endTs > 0 && player.status != ReplayPlayer.Status.FAILED,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.tertiary, activeTrackColor = MaterialTheme.colorScheme.tertiary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
            modifier = Modifier.semantics { contentDescription = "Position in recording" },
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            FilledIconButton(
                player::toggle, Modifier.size(48.dp), enabled = player.status == ReplayPlayer.Status.READY,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Amber.face, contentColor = Amber.ink),
            ) {
                Icon(
                    if (player.ended) Icons.Rounded.Replay else if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (player.ended) "Play again" else if (player.playing) "Pause" else "Play",
                )
            }
            Text("${Format.clock((fraction * length).toLong())} / ${Format.clock(length)}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
            FilterChip(player.skipInactivity, { player.changeSkipInactivity(!player.skipInactivity) }, { Text("Skip idle") })
            TextButton({ player.changeSpeed(speeds[(speeds.indexOf(player.speed) + 1) % speeds.size]) }, Modifier.semantics { contentDescription = "Speed ${player.speed.toInt()} times" }) {
                Text("${player.speed.toInt()}×")
            }
            IconButton(onFullscreen) { Icon(if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (fullscreen) "Leave full screen" else "Full screen") }
        }
    }
}

@Composable
private fun Timeline(recording: Recording, player: ReplayPlayer, modifier: Modifier) {
    val repository = LocalRepository.current
    val model = resourceViewModel("session-events:${recording.id}") { repository.sessionEvents(recording) }
    val state by model.state.collectAsStateWithLifecycle()
    Box(modifier.fillMaxWidth().padding(top = 8.dp)) {
        Loaded(state) { events ->
            if (events.isEmpty()) MutedText("No events were sent in this session", Modifier.padding(16.dp))
            else EventList(events, player)
        }
    }
}

@Composable
private fun EventList(events: List<SessionEvent>, player: ReplayPlayer) {
    val listState = rememberLazyListState()
    val current by remember(events) { derivedStateOf { events.indexOfLast { it.at.toEpochMilli() <= player.position } } }
    LaunchedEffect(current) { if (current >= 0 && !listState.isScrollInProgress) listState.animateScrollToItem((current - 1).coerceAtLeast(0)) }
    LazyColumn(Modifier.fillMaxSize(), listState) {
        itemsIndexed(events) { index, event ->
            val failed = event.event == "\$exception"
            Row(
                Modifier.fillMaxWidth().clickable { player.seek(event.at.toEpochMilli()) }
                    .background(if (index == current) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Text(Format.clock(event.at.toEpochMilli() - player.startTs), Modifier.width(44.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline))
                Column(Modifier.weight(1f)) {
                    Text(Format.eventName(event.event), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (event.detail.isNotBlank()) Text(event.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
