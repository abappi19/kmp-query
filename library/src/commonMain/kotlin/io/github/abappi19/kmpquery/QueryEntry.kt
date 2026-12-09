package io.github.abappi19.kmpquery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * The cache slot for one key: shared state plus at most one fetch in flight. Typed loosely, [Query] casts back.
 * Shared fields are flows or claimed with compare-and-set, so any thread can call in.
 */
internal class QueryEntry(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val online: StateFlow<Boolean>,
) {
    val state = MutableStateFlow(QueryState<Any?>())

    /** Bumped by each invalidation; data is stale when it was fetched under an older count. */
    private val invalidations = MutableStateFlow(0)
    private val freshUnder = MutableStateFlow(0)

    /** True once a polling loop runs for this entry. */
    val polling = MutableStateFlow(false)

    var gcTime: Duration = 5.minutes

    /** Latest `queryFn` and options registered for this key, used to refetch. */
    var fetcher: (() -> Unit)? = null

    /** Fetches only when enabled and stale: what mounting a query does. */
    var staleFetcher: (() -> Unit)? = null

    /** Set when the query opted in to persistence. */
    var persister: EntryPersister? = null
    private val restoreJob = MutableStateFlow<Job?>(null)

    /** Active means something collects [state], like TanStack's mounted observers. */
    val isActive: Boolean get() = state.subscriptionCount.value > 0

    /** Counts `setQueryData` calls; a fetch that started before one is discarded so the manual write wins. */
    private val writes = MutableStateFlow(0)

    fun write(data: Any?) {
        writes.update { it + 1 }
        setData(data)
    }

    /** Drops the result of a fetch that is running; the request itself isn't aborted. */
    fun cancel() = writes.update { it + 1 }

    /** Back to no data and no error. The next fetch starts fresh even if an old one is still running. */
    fun reset() {
        cancel()
        state.value = QueryState()
    }

    fun fail(error: Throwable) = state.update { it.copy(status = QueryStatus.Error, error = error) }

    fun invalidate() = invalidations.update { it + 1 }

    fun isStale(staleTime: Duration): Boolean {
        val s = state.value
        return s.status == QueryStatus.Pending ||
            invalidations.value != freshUnder.value ||
            now() - s.dataUpdatedAt >= staleTime.inWholeMilliseconds
    }

    fun setData(
        data: Any?,
        updatedAt: Long = now(),
        epoch: Int = invalidations.value,
    ) {
        freshUnder.value = epoch
        state.update { QueryState(QueryStatus.Success, it.fetchStatus, data, null, updatedAt) }
    }

    /** Loads stored data once, then runs [then]. Data from a fetch or `setQueryData` that landed meanwhile wins. */
    fun restoreThen(
        p: EntryPersister,
        then: () -> Unit,
    ) {
        persister = p
        state.update { it.copy(isRestoring = true) }
        val job =
            restoreJob.value ?: scope
                .launch {
                    p.restore()?.let { (data, at) -> if (state.value.status == QueryStatus.Pending) setData(data, at) }
                    state.update { it.copy(isRestoring = false) }
                }.also { restoreJob.value = it }
        scope.launch {
            job.join()
            then()
        }
    }

    /** Starts a fetch unless one is already running (claimed atomically). An invalidation during the fetch triggers another. */
    fun fetch(
        options: QueryOptions,
        queryFn: suspend () -> Any?,
    ) {
        while (true) {
            val prev = state.value
            if (prev.fetchStatus != FetchStatus.Idle) return
            if (state.compareAndSet(prev, prev.copy(fetchStatus = FetchStatus.Fetching))) break
        }
        val epoch = invalidations.value
        val writesAtStart = writes.value
        scope.launch {
            try {
                val fetched = withRetry(options, queryFn)
                val old = state.value.data
                val data = if (options.structuralSharing && old != null && old == fetched) old else fetched
                if (writes.value != writesAtStart) {
                    state.update { it.copy(fetchStatus = FetchStatus.Idle) }
                    if (invalidations.value != epoch) fetcher?.invoke()
                    return@launch
                }
                setData(data, epoch = epoch)
                state.update { it.copy(fetchStatus = FetchStatus.Idle) }
                persister?.save(data, state.value.dataUpdatedAt)
                if (invalidations.value != epoch) fetcher?.invoke()
            } catch (e: CancellationException) {
                state.update { it.copy(fetchStatus = FetchStatus.Idle) }
                throw e
            } catch (e: Throwable) {
                if (writes.value != writesAtStart) {
                    state.update { it.copy(fetchStatus = FetchStatus.Idle) }
                    return@launch
                }
                state.update { it.copy(status = QueryStatus.Error, fetchStatus = FetchStatus.Idle, error = e) }
            }
        }
    }

    /** Shows `Paused` until the client is online again. */
    private suspend fun awaitOnline() {
        if (online.value) return
        state.update { it.copy(fetchStatus = FetchStatus.Paused) }
        online.first { it }
        state.update { it.copy(fetchStatus = FetchStatus.Fetching) }
    }

    private suspend fun withRetry(
        options: QueryOptions,
        queryFn: suspend () -> Any?,
    ): Any? {
        var attempt = 0
        while (true) {
            try {
                if (options.networkMode == NetworkMode.Online ||
                    (options.networkMode == NetworkMode.OfflineFirst && attempt > 0)
                ) {
                    awaitOnline()
                }
                return queryFn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val again = options.shouldRetry?.invoke(attempt, e) ?: (attempt < options.retry)
                if (!again) throw e
                delay(options.retryDelay(attempt++))
            }
        }
    }
}
