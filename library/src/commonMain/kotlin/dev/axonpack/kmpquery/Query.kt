package dev.axonpack.kmpquery

import kotlinx.coroutines.flow.StateFlow

/** A handle on one cache entry, made by [QueryClient.query]. Queries with the same key share state and fetches. */
public class Query<T> internal constructor(
    private val entry: QueryEntry,
    /** The options this handle was made with, client and key defaults applied. */
    public val options: QueryOptions,
    private val queryFn: suspend () -> T,
) {
    @Suppress("UNCHECKED_CAST")
    public val state: StateFlow<QueryState<T>> = entry.state as StateFlow<QueryState<T>>

    /** True when invalidated, empty, or older than `staleTime`. */
    public val isStale: Boolean get() = entry.isStale(options.staleTime)

    /** Fetches now, even when the data is fresh. Does nothing extra if a fetch is already running. */
    public fun refetch(): Unit = entry.fetch(options, queryFn)

    /** Runs [fn] as this entry's fetch, with its retry and network handling; [onDone] runs when the fetch ends or never starts. */
    internal fun fetchWith(
        onDone: () -> Unit,
        fn: suspend () -> T,
    ) = entry.fetch(options, fn, onDone)

    /** Fetches when enabled and the data is missing or stale. Called on creation unless `refetchOnMount` is off. */
    public fun fetchIfNeeded() {
        if (options.enabled && isStale) refetch()
    }
}
