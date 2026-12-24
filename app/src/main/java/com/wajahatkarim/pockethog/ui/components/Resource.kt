package com.wajahatkarim.pockethog.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wajahatkarim.pockethog.data.Fetched
import com.wajahatkarim.pockethog.data.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a screen knows about one piece of data. Old [data] stays on screen while loading or after an [error]. */
data class Resource<T>(
    val data: T? = null,
    val fetchedAt: Long? = null,
    val loading: Boolean = true,
    val error: Throwable? = null,
)

class ResourceViewModel<T>(private val load: (force: Boolean) -> Flow<Fetched<T>>) : ViewModel() {
    private val mutable = MutableStateFlow(Resource<T>())
    val state: StateFlow<Resource<T>> = mutable.asStateFlow()
    private var job: Job? = null

    init {
        refresh(force = false)
    }

    fun refresh(force: Boolean = true) {
        job?.cancel()
        job = viewModelScope.launch {
            mutable.update { it.copy(loading = true, error = null) }
            try {
                load(force).collect { fetched ->
                    mutable.value = Resource(fetched.value, fetched.at, loading = fetched.refreshing)
                }
                mutable.update { it.copy(loading = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutable.update { it.copy(loading = false, error = error) }
            }
        }
    }
}

data class PagedState<T>(
    val items: List<T> = emptyList(),
    val next: String? = null,
    val fetchedAt: Long? = null,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val error: Throwable? = null,
)

class PagedViewModel<T>(private val load: (cursor: String?, force: Boolean) -> Flow<Fetched<Page<T>>>) : ViewModel() {
    private val mutable = MutableStateFlow(PagedState<T>())
    val state: StateFlow<PagedState<T>> = mutable.asStateFlow()
    private var job: Job? = null
    private var forced = false

    init {
        refresh(force = false)
    }

    fun refresh(force: Boolean = true) {
        forced = force
        job?.cancel()
        job = viewModelScope.launch {
            mutable.update { it.copy(loading = true, loadingMore = false, error = null) }
            guarded {
                load(null, force).collect { fetched ->
                    mutable.value = PagedState(fetched.value.items, fetched.value.next, fetched.at, loading = fetched.refreshing)
                }
            }
        }
    }

    fun loadMore() {
        val before = mutable.value
        val cursor = before.next ?: return
        if (before.loading || before.loadingMore) return
        job = viewModelScope.launch {
            mutable.update { it.copy(loadingMore = true, error = null) }
            guarded {
                load(cursor, forced).collect { fetched ->
                    mutable.update { it.copy(items = before.items + fetched.value.items, next = fetched.value.next) }
                }
            }
        }
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
            mutable.update { it.copy(loading = false, loadingMore = false) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            mutable.update { it.copy(loading = false, loadingMore = false, error = error) }
        }
    }
}

@Composable
fun <T> resourceViewModel(key: String, load: (Boolean) -> Flow<Fetched<T>>): ResourceViewModel<T> =
    viewModel(key = "resource:$key") { ResourceViewModel(load) }

@Composable
fun <T> pagedViewModel(key: String, load: (String?, Boolean) -> Flow<Fetched<Page<T>>>): PagedViewModel<T> =
    viewModel(key = "paged:$key") { PagedViewModel(load) }
