package io.github.abappi19.kmpquery

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * The cache. Create one per app and share it.
 *
 * @param scope Runs fetches. Tests pass `backgroundScope`; [close] cancels it.
 * @param persistence Where queries that call `persist()` are saved and restored from. None by default.
 * @param now Epoch milliseconds, for `dataUpdatedAt` and staleness. Tests pass virtual time.
 */
public class QueryClient @OptIn(ExperimentalTime::class) public constructor(
    private val defaultOptions: QueryOptions = QueryOptions(),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val persistence: Persistence? = null,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    // Copy-on-write map: thread-safe without a lock. ponytail: no gcTime yet, entries live until close().
    private val entries = MutableStateFlow<Map<QueryKey, QueryEntry>>(emptyMap())

    private fun entry(key: QueryKey): QueryEntry {
        entries.value[key]?.let { return it }
        val created = QueryEntry(scope, now)
        var winner = created
        entries.update { m ->
            winner = m[key] ?: created
            if (m.containsKey(key)) m else m + (key to created)
        }
        return winner
    }

    /**
     * Gets or creates the entry for [queryKey] and fetches when it has no data or the data is stale
     * (the way TanStack's `useQuery` does on mount). Same key means shared data and a single request.
     */
    public fun <T> query(
        queryKey: QueryKey,
        options: QueryOptions.() -> Unit = {},
        queryFn: suspend () -> T,
    ): Query<T> {
        val opts = defaultOptions.copy().apply(options)
        val entry = entry(queryKey)
        val query = Query(entry, opts, queryFn)
        entry.fetcher = { if (opts.enabled) query.refetch() }
        val serializer = opts.serializer
        if (serializer != null && persistence != null) {
            // Wait for the stored copy first, so the fetch sees its age and doesn't race it.
            @Suppress("UNCHECKED_CAST")
            val persister = EntryPersister(persistence, queryKey.storageKey(), serializer as KSerializer<Any?>, now)
            entry.restoreThen(persister) { query.fetchIfNeeded() }
        } else {
            query.fetchIfNeeded()
        }
        return query
    }

    /**
     * Marks every entry whose key starts with [queryKey] (all when null) as stale and refetches the enabled ones.
     * ponytail: refetches every query created so far, TanStack only refetches mounted ones; needs observer counting.
     */
    public fun invalidateQueries(queryKey: QueryKey? = null) {
        entries.value.forEach { (key, entry) ->
            if (queryKey == null || key.startsWith(queryKey)) {
                entry.invalidated = true
                entry.fetcher?.invoke()
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    public fun <T> getQueryData(queryKey: QueryKey): T? = entries.value[queryKey]?.state?.value?.data as T?

    /** Writes [data] as if it had just been fetched. */
    public fun <T> setQueryData(queryKey: QueryKey, data: T) {
        val entry = entry(queryKey)
        entry.setData(data)
        entry.persister?.let { p -> scope.launch { p.save(data, now()) } }
    }

    public fun <V, R> mutation(
        options: MutationOptions<V, R>.() -> Unit = {},
        mutationFn: suspend (variables: V) -> R,
    ): Mutation<V, R> = Mutation(scope, MutationOptions<V, R>().apply(options), mutationFn)

    public fun close() {
        scope.cancel()
    }
}
