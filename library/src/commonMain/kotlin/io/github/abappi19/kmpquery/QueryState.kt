package io.github.abappi19.kmpquery

public enum class QueryStatus { Pending, Error, Success }

public enum class FetchStatus { Fetching, Paused, Idle }

/**
 * When a query or mutation runs relative to the network, like TanStack's `networkMode`.
 * The client learns about the network from its `online` flow.
 */
public enum class NetworkMode {
    /** Waits (the query shows `Paused`) while offline, including between retries. */
    Online,

    /** Runs regardless of the network. */
    Always,

    /** Runs the first attempt even offline, then pauses retries while offline. */
    OfflineFirst,
}

/**
 * What a query holds right now, shaped like TanStack Query's result.
 * `data` stays set while refetching, and a failed refetch keeps the last `data` and sets `error`.
 *
 * @property dataUpdatedAt Epoch milliseconds of the last successful fetch or `setQueryData`, 0 when none.
 */
public data class QueryState<out T>(
    val status: QueryStatus = QueryStatus.Pending,
    val fetchStatus: FetchStatus = FetchStatus.Idle,
    val data: T? = null,
    val error: Throwable? = null,
    val dataUpdatedAt: Long = 0,
    /** True while stored data is being read for a query that persists; show a placeholder until it clears. */
    val isRestoring: Boolean = false,
    /** True when [data] comes from `placeholderData`, not from the cache. */
    val isPlaceholderData: Boolean = false,
) {
    val isPending: Boolean get() = status == QueryStatus.Pending
    val isSuccess: Boolean get() = status == QueryStatus.Success
    val isError: Boolean get() = status == QueryStatus.Error

    /** Wanted to fetch but is waiting for the network. */
    val isPaused: Boolean get() = fetchStatus == FetchStatus.Paused
    val isFetching: Boolean get() = fetchStatus == FetchStatus.Fetching

    /** Fetching with no data yet. */
    val isLoading: Boolean get() = isPending && isFetching

    /** Fetching again while showing data. */
    val isRefetching: Boolean get() = isFetching && !isPending
}
