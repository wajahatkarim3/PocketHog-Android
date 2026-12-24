package com.wajahatkarim.pockethog.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wajahatkarim.pockethog.data.Format
import com.wajahatkarim.pockethog.data.SignInExpired
import com.wajahatkarim.pockethog.net.ApiException
import com.wajahatkarim.pockethog.ui.theme.Amber
import kotlinx.coroutines.delay
import java.io.IOException
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    header: @Composable ColumnScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                TopAppBar(
                    title = {
                        Column {
                            Text(title, Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (subtitle != null) {
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    },
                    navigationIcon = {
                        if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    },
                    actions = actions,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
                header()
            }
        },
        content = content,
    )
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = MaterialTheme.shapes.medium
    Surface(modifier.fillMaxWidth(), shape, MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column((if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(padding), content = content)
    }
}

@Composable
fun SectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        if (action != null) {
            Text(
                action,
                Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onAction).padding(horizontal = 12.dp, vertical = 14.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** A row in a list: a leading mark, two lines of text and something on the right. */
@Composable
fun ListRow(
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun IconTile(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.onSurface, background: Color = MaterialTheme.colorScheme.surfaceContainerHigh) {
    Box(Modifier.size(40.dp).background(background, MaterialTheme.shapes.small), Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint)
    }
}

@Composable
fun Tag(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, background: Color = MaterialTheme.colorScheme.surfaceVariant) {
    Text(
        text, Modifier.background(background, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1,
    )
}

@Composable
fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, inset: Dp = 16.dp) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = inset),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(option == selected, { onSelect(option) }, { Text(label(option)) })
        }
    }
}

/** PostHog's raised amber button. Pressing it pushes the face down onto its edge. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val active = enabled && !busy
    val shape = MaterialTheme.shapes.small
    val disabled = MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier.clip(shape).background(if (enabled) Amber.edge else disabled)
            .clickable(interaction, ripple(), enabled = active, role = Role.Button, onClick = onClick),
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier.padding(top = if (pressed) 2.dp else 0.dp, bottom = if (pressed) 1.dp else 3.dp)
                .background(if (enabled) Amber.face else disabled, shape)
                .defaultMinSize(120.dp, 49.dp).padding(horizontal = 20.dp),
            Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), Amber.ink, 2.dp)
            else Text(text, style = MaterialTheme.typography.titleMedium, color = if (enabled) Amber.ink else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Waits for a pause in typing before reporting, so each letter does not become a request. */
@Composable
fun SearchBox(hint: String, onSearch: (String) -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(text) {
        delay(450)
        onSearch(text.trim())
    }
    TextField(
        value = text,
        onValueChange = { text = it },
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        placeholder = { Text(hint) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = { if (text.isNotEmpty()) IconButton({ text = "" }) { Icon(Icons.Rounded.Close, "Clear search") } },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    )
}

// region Loading, empty and error states

@Composable
fun Skeleton(modifier: Modifier, shape: Shape = MaterialTheme.shapes.medium) {
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(
        0.5f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "skeleton alpha",
    )
    Box(modifier.alpha(alpha).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant).semantics { contentDescription = "Loading" })
}

@Composable
fun SkeletonList(rows: Int = 8, height: Dp = 64.dp) {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(10.dp)) {
        repeat(rows) { Skeleton(Modifier.fillMaxWidth().height(height)) }
    }
}

@Composable
fun Message(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(36.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) PrimaryButton(action, onAction, Modifier.padding(top = 8.dp))
    }
}

@Composable
fun ErrorMessage(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val (title, text) = describe(error)
    Message(Icons.Rounded.CloudOff, title, text, modifier, "Try again", onRetry)
}

fun describe(error: Throwable): Pair<String, String> = when {
    error is ApiException && error.status == 401 -> "PostHog rejected your sign-in" to "Your key or access may have been removed. Sign out under More, then connect again."
    error is ApiException && error.missingScope != null -> "PocketHog can't read this" to "It needs the ${error.missingScope} scope. Add it to your API key, or sign in again and allow it."
    error is ApiException && error.status == 403 -> "No access" to (error.detail ?: "Your PostHog user can't open this.")
    error is ApiException && error.status == 404 -> "Not found" to "It may have been deleted in PostHog."
    error is ApiException && error.status == 429 -> "PostHog's rate limit is used up" to (error.retryAfterSeconds?.let { "Try again in ${Format.duration(it.toDouble())}." } ?: "Wait a minute, then try again.")
    error is ApiException && error.status >= 500 -> "PostHog had a problem" to "It answered with status ${error.status}. Try again in a moment."
    error is ApiException -> "PostHog couldn't answer" to (error.detail ?: "It answered with status ${error.status}.")
    error is SignInExpired -> "Your sign-in ended" to "Sign out under More, then sign in again."
    error is IOException -> "Can't reach PostHog" to "Check your connection, then try again."
    else -> "Something went wrong" to (error.message ?: "PocketHog couldn't read PostHog's answer.")
}

// endregion

private val listPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)

/** Pull to refresh around one resource, with every state handled. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ResourceList(
    resource: Resource<T>,
    onRefresh: () -> Unit,
    padding: PaddingValues,
    skeleton: @Composable () -> Unit = { SkeletonList() },
    content: LazyListScope.(T) -> Unit,
) {
    val data = resource.data
    PullToRefreshBox(resource.loading && data != null, onRefresh, Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                data != null -> {
                    staleNotice(resource.error, resource.fetchedAt)
                    content(data)
                    updatedAt(resource.fetchedAt)
                }
                resource.error != null -> item { ErrorMessage(resource.error, onRefresh) }
                else -> item { skeleton() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> PagedList(
    state: PagedState<T>,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    padding: PaddingValues,
    key: (T) -> Any,
    emptyTitle: String,
    emptyText: String,
    row: @Composable (T) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(listState, state.next) {
        if (state.next == null) return@LaunchedEffect
        snapshotFlow { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 6 }
            .collect { nearEnd -> if (nearEnd) onLoadMore() }
    }
    PullToRefreshBox(state.loading && state.items.isNotEmpty(), onRefresh, Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = listPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                state.items.isNotEmpty() -> {
                    staleNotice(state.error, state.fetchedAt)
                    items(state.items.distinctBy(key), key = key) { item -> Panel(padding = 0.dp) { row(item) } }
                    if (state.loadingMore) item { Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) } }
                    if (state.next == null) updatedAt(state.fetchedAt)
                }
                state.error != null -> item { ErrorMessage(state.error, onRefresh) }
                state.loading -> item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { repeat(9) { Skeleton(Modifier.fillMaxWidth().height(68.dp)) } } }
                else -> item { Message(Icons.Rounded.Inbox, emptyTitle, emptyText) }
            }
        }
    }
}

private fun LazyListScope.staleNotice(error: Throwable?, fetchedAt: Long?) {
    if (error == null) return
    item(key = "stale") {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) {
            val (title, text) = describe(error)
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text("$text Showing data from ${Format.ago(fetchedAt?.let(Instant::ofEpochMilli))}.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun LazyListScope.updatedAt(fetchedAt: Long?) {
    if (fetchedAt == null) return
    item(key = "updated") {
        val text = remember(fetchedAt) { "Updated ${Format.ago(Instant.ofEpochMilli(fetchedAt))}" }
        MutedText(text, Modifier.fillMaxWidth().padding(8.dp).semantics { contentDescription = text })
    }
}

@Composable
fun DetailRow(name: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
        Text(name, Modifier.weight(0.42f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium)
    }
}
