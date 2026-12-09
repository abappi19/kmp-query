package io.github.abappi19.kmpquery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The cache slot for one key: shared state plus at most one fetch in flight. Typed loosely, [Query] casts back. */
internal class QueryEntry(private val scope: CoroutineScope, private val now: () -> Long) {
    val state = MutableStateFlow(QueryState<Any?>())
    var invalidated = false
    /** Latest `queryFn` and options registered for this key, used to refetch on invalidation. */
    var fetcher: (() -> Unit)? = null
    private var job: Job? = null

    fun isStale(staleTime: kotlin.time.Duration): Boolean {
        val s = state.value
        return invalidated || s.status == QueryStatus.Pending || now() - s.dataUpdatedAt >= staleTime.inWholeMilliseconds
    }

    fun setData(data: Any?) {
        invalidated = false
        state.update { QueryState(QueryStatus.Success, it.fetchStatus, data, null, now()) }
    }

    /** Starts a fetch unless one is already running. */
    fun fetch(options: QueryOptions, queryFn: suspend () -> Any?) {
        if (job?.isActive == true) return
        state.update { it.copy(fetchStatus = FetchStatus.Fetching) }
        job = scope.launch {
            try {
                setData(withRetry(options, queryFn))
                state.update { it.copy(fetchStatus = FetchStatus.Idle) }
            } catch (e: CancellationException) {
                state.update { it.copy(fetchStatus = FetchStatus.Idle) }
                throw e
            } catch (e: Throwable) {
                state.update { it.copy(status = QueryStatus.Error, fetchStatus = FetchStatus.Idle, error = e) }
            }
        }
    }

    private suspend fun withRetry(options: QueryOptions, queryFn: suspend () -> Any?): Any? {
        var attempt = 0
        while (true) {
            try {
                return queryFn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (attempt >= options.retry) throw e
                delay(options.retryDelay(attempt++))
            }
        }
    }
}
