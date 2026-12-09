package io.github.abappi19.kmpquery

import kotlinx.serialization.KSerializer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** Same names and defaults as TanStack Query. Set client-wide defaults on [QueryClient], override per query. */
public data class QueryOptions(
    /** How long fetched data counts as fresh. A query with fresh data isn't refetched when created. */
    var staleTime: Duration = Duration.ZERO,
    /** Retries after the first failure. */
    var retry: Int = 3,
    /** Decides per failure whether to retry (`failureCount` starts at 0), like TanStack's function form of `retry`. Overrides [retry]. */
    var shouldRetry: ((failureCount: Int, error: Throwable) -> Boolean)? = null,
    /** Wait before retry number `attempt` (0-based). Default doubles from 1 s up to 30 s. */
    var retryDelay: (attempt: Int) -> Duration = ::defaultRetryDelay,
    /** Refetch this often while something collects the query. Set by the first query() for a key. */
    var refetchInterval: Duration? = null,
    /** How long an entry nobody collects stays in the cache before it is dropped. */
    var gcTime: Duration = 5.minutes,
    /** Fetch when the query is created and its data is missing or stale. Compose turns this off and fetches from an effect. */
    var refetchOnMount: Boolean = true,
    /** Keep the previous instance when a refetch returns equal data, so nothing downstream sees a change. */
    var structuralSharing: Boolean = true,
    var networkMode: NetworkMode = NetworkMode.Online,
    /** When false the query never fetches by itself; `refetch()` still works. */
    var enabled: Boolean = true,
    /** Data to start with when the key has none, treated as just fetched (so `staleTime` applies). */
    var initialData: (() -> Any?)? = null,
    /**
     * Data to show while the query is pending, given the data the same `rememberQuery` showed before (for the previous key).
     * It isn't cached. Use [keepPreviousData] to keep the old page on screen while the next one loads.
     */
    var placeholderData: ((previousData: Any?) -> Any?)? = null,
    /** Set (usually with `persist<T>()`) to store this query's data in the client's [Persistence]. */
    var serializer: KSerializer<*>? = null,
)

/** `placeholderData = keepPreviousData` shows the previous key's data until the new key's data arrives. */
public val keepPreviousData: (previousData: Any?) -> Any? = { it }

internal fun defaultRetryDelay(attempt: Int): Duration = minOf(1000L shl minOf(attempt, 5), 30_000L).milliseconds
