package io.github.abappi19.kmpquery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
 * @param online Whether the device is online, from the app's network monitor. Queries and mutations in `NetworkMode.Online` wait while it is false.
 * @param now Epoch milliseconds, for `dataUpdatedAt` and staleness. Tests pass virtual time.
 */
public class QueryClient
    @OptIn(ExperimentalTime::class)
    public constructor(
        private val defaultOptions: QueryOptions = QueryOptions(),
        private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        private val persistence: Persistence? = null,
        private val online: StateFlow<Boolean> = MutableStateFlow(true),
        private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    ) {
        // Copy-on-write map: thread-safe without a lock. ponytail: no gcTime yet, entries live until close().
        private val entries = MutableStateFlow<Map<QueryKey, QueryEntry>>(emptyMap())

        /** Bumped on every fetchStatus change, so [isFetchingFlow] updates without collecting (and activating) entries. */
        private val fetchActivity = MutableStateFlow(0L)

        private fun entry(key: QueryKey): QueryEntry {
            entries.value[key]?.let { return it }
            val created = QueryEntry(scope, now, online) { fetchActivity.update { it + 1 } }
            var winner = created
            entries.update { m ->
                winner = m[key] ?: created
                if (m.containsKey(key)) m else m + (key to created)
            }
            if (winner === created) collectGarbage(key, created)
            return winner
        }

        /** Refetches [entry] every [interval] while it is active, until it leaves the cache. */
        private fun poll(
            key: QueryKey,
            entry: QueryEntry,
            interval: kotlin.time.Duration,
        ) {
            if (!entry.polling.compareAndSet(false, true)) return
            scope.launch {
                while (entries.value[key] === entry) {
                    delay(interval)
                    if (entry.isActive) entry.fetcher?.invoke()
                }
            }
        }

        /** Drops [entry] once nobody has collected it for its `gcTime`. */
        private fun collectGarbage(
            key: QueryKey,
            entry: QueryEntry,
        ) {
            scope.launch {
                entry.state.subscriptionCount.map { it == 0 }.distinctUntilChanged().collectLatest { idle ->
                    if (idle && entry.gcTime.isFinite()) {
                        delay(entry.gcTime)
                        entries.update { if (it[key] === entry) it - key else it }
                    }
                }
            }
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
            val opts =
                defaultOptions.copy().apply {
                    queryDefaults.value
                        .filter {
                            queryKey.startsWith(
                                it.first,
                            )
                        }.sortedBy { it.first.parts.size }
                        .forEach { (_, d) ->
                            d()
                        }
                    options()
                }
            val entry = entry(queryKey)
            entry.gcTime = opts.gcTime
            opts.initialData?.let { if (entry.state.value.status == QueryStatus.Pending) entry.setData(it()) }
            val query = Query(entry, opts, queryFn)
            entry.fetcher = { if (opts.enabled) query.refetch() }
            entry.staleFetcher = { query.fetchIfNeeded() }
            opts.refetchInterval?.let { poll(queryKey, entry, it) }
            val serializer = opts.serializer
            if (serializer != null && persistence != null) {
                // Wait for the stored copy first, so the fetch sees its age and doesn't race it.
                @Suppress("UNCHECKED_CAST")
                val persister = EntryPersister(persistence, queryKey.storageKey(), serializer as KSerializer<Any?>, now)
                entry.restoreThen(persister) { if (opts.refetchOnMount) query.fetchIfNeeded() }
            } else if (opts.refetchOnMount) {
                query.fetchIfNeeded()
            }
            return query
        }

        /** Marks every entry whose key starts with [queryKey] (all when null) as stale and refetches the active ones. */
        public fun invalidateQueries(queryKey: QueryKey? = null) {
            matching(queryKey).forEach { entry ->
                entry.invalidate()
                if (entry.isActive) entry.fetcher?.invoke()
            }
        }

        /**
         * Refetches the active entries under [queryKey] (all when null), or only the stale ones with [onlyStale].
         * `QueryClientProvider` calls it with `onlyStale` when the app resumes or comes back online.
         */
        public fun refetchQueries(
            queryKey: QueryKey? = null,
            onlyStale: Boolean = false,
        ) {
            matching(queryKey).forEach {
                if (it.isActive) (if (onlyStale) it.staleFetcher else it.fetcher)?.invoke()
            }
        }

        /** Drops the entries under [queryKey] (all when null) from memory and from the persistor, for example on logout. */
        public fun removeQueries(queryKey: QueryKey? = null) {
            val doomed = entries.value.filterKeys { queryKey == null || it.startsWith(queryKey) }
            entries.update { it - doomed.keys }
            fetchActivity.update { it + 1 }
            doomed.values.forEach { e -> e.persister?.let { scope.launch { it.remove() } } }
        }

        private fun matching(queryKey: QueryKey?) =
            entries.value.filterKeys { queryKey == null || it.startsWith(queryKey) }.values

        @Suppress("UNCHECKED_CAST")
        public fun <T> getQueryData(queryKey: QueryKey): T? =
            entries.value[queryKey]
                ?.state
                ?.value
                ?.data as T?

        /** Writes [data] as if it had just been fetched. Wins over any fetch already running, which makes optimistic updates safe. */
        public fun <T> setQueryData(
            queryKey: QueryKey,
            data: T,
        ) {
            val entry = entry(queryKey)
            entry.write(data)
            entry.persister?.let { p -> scope.launch { p.save(data, now()) } }
        }

        private val mutationTracker = MutationTracker(online)
        private val queryDefaults = MutableStateFlow<List<Pair<QueryKey, QueryOptions.() -> Unit>>>(emptyList())
        private val mutationDefaults =
            MutableStateFlow<List<Pair<QueryKey, MutationOptions<Any?, Any?>.() -> Unit>>>(emptyList())

        /** How many mutations are running, only those under [mutationKey] when given. */
        public fun isMutating(mutationKey: QueryKey? = null): Int =
            mutationTracker.pending.value.count { mutationKey == null || it?.startsWith(mutationKey) == true }

        public fun <V, R> mutation(
            options: MutationOptions<V, R>.() -> Unit = {},
            mutationFn: suspend (variables: V) -> R,
        ): Mutation<V, R> = Mutation(scope, mutationOptions(options), mutationTracker, mutationFn)

        /** Applies the matching defaults first, then [options], so the caller's values win. */
        @Suppress("UNCHECKED_CAST")
        private fun <V, R> mutationOptions(options: MutationOptions<V, R>.() -> Unit): MutationOptions<V, R> {
            val key = MutationOptions<V, R>().apply(options).mutationKey
            return MutationOptions<V, R>().apply {
                if (key != null) {
                    mutationDefaults.value
                        .filter {
                            key.startsWith(
                                it.first,
                            )
                        }.sortedBy { it.first.parts.size }
                        .forEach { (_, d) ->
                            (d as MutationOptions<V, R>.() -> Unit)()
                        }
                }
                options()
            }
        }

        /**
         * Fetches when the data is missing or stale and returns it, or throws the error. Fresh data is returned as is.
         * Works for disabled queries too.
         */
        public suspend fun <T> fetchQuery(
            queryKey: QueryKey,
            options: QueryOptions.() -> Unit = {},
            queryFn: suspend () -> T,
        ): T {
            val q =
                query(queryKey, {
                    options()
                    enabled = true
                    refetchOnMount = true
                }, queryFn)
            val s = q.state.first { !it.isFetching && !it.isPending }
            if (s.isError) throw s.error!!
            @Suppress("UNCHECKED_CAST")
            return s.data as T
        }

        /** [fetchQuery] that ignores the result and the error, to warm the cache before a screen needs it. */
        public suspend fun <T> prefetchQuery(
            queryKey: QueryKey,
            options: QueryOptions.() -> Unit = {},
            queryFn: suspend () -> T,
        ) {
            try {
                fetchQuery(queryKey, options, queryFn)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
            }
        }

        /** Cancels fetches running for the entries under [queryKey] (all when null). A cancellable request is aborted; data stays as it is. */
        public fun cancelQueries(queryKey: QueryKey? = null) {
            matching(queryKey).forEach { it.cancel() }
        }

        /** Puts the entries back to no data and refetches the active ones. */
        public fun resetQueries(queryKey: QueryKey? = null) {
            matching(queryKey).forEach {
                it.reset()
                if (it.isActive) it.fetcher?.invoke()
            }
        }

        @Suppress("UNCHECKED_CAST")
        public fun <T> getQueryState(queryKey: QueryKey): QueryState<T>? =
            entries.value[queryKey]?.state?.value as QueryState<T>?

        /** The data of every entry under [queryKey] (all when null). */
        @Suppress("UNCHECKED_CAST")
        public fun <T> getQueriesData(queryKey: QueryKey? = null): List<Pair<QueryKey, T?>> =
            entries.value.filterKeys { queryKey == null || it.startsWith(queryKey) }.map { (k, e) ->
                k to
                    e.state.value.data as T?
            }

        /** Rewrites the data of every existing entry under [queryKey] with [updater]; it doesn't create entries. */
        @Suppress("UNCHECKED_CAST")
        public fun <T> setQueriesData(
            queryKey: QueryKey?,
            updater: (old: T?) -> T,
        ) {
            matching(queryKey).forEach { it.write(updater(it.state.value.data as T?)) }
        }

        /** How many entries are fetching right now, only those under [queryKey] when given. */
        public fun isFetching(queryKey: QueryKey? = null): Int = matching(queryKey).count { it.state.value.isFetching }

        /** [isFetching] as a flow that emits on change, like TanStack's `useIsFetching`. */
        public fun isFetchingFlow(queryKey: QueryKey? = null): Flow<Int> =
            fetchActivity.map { isFetching(queryKey) }.distinctUntilChanged()

        /** [isMutating] as a flow that emits on change, like TanStack's `useIsMutating`. */
        public fun isMutatingFlow(mutationKey: QueryKey? = null): Flow<Int> =
            mutationTracker.pending.map { isMutating(mutationKey) }.distinctUntilChanged()

        /** Defaults for queries whose key starts with [queryKey]; more specific ones are applied later and win, as in TanStack. */
        public fun setQueryDefaults(
            queryKey: QueryKey,
            options: QueryOptions.() -> Unit,
        ) {
            queryDefaults.update { it + (queryKey to options) }
        }

        /** Defaults for mutations whose `mutationKey` starts with [queryKey]. */
        public fun <V, R> setMutationDefaults(
            queryKey: QueryKey,
            options: MutationOptions<V, R>.() -> Unit,
        ) {
            @Suppress("UNCHECKED_CAST")
            mutationDefaults.update { it + (queryKey to (options as MutationOptions<Any?, Any?>.() -> Unit)) }
        }

        /**
         * A query that loads page by page, like TanStack's `useInfiniteQuery`. `data` is [InfiniteData].
         * Call `fetchNextPage()` for more; a refetch reloads every loaded page in order.
         */
        public fun <Page, Param : Any> infiniteQuery(
            queryKey: QueryKey,
            infinite: InfiniteOptions<Page, Param>,
            options: QueryOptions.() -> Unit = {},
            pageFn: suspend (pageParam: Param) -> Page,
        ): InfiniteQuery<Page, Param> {
            lateinit var result: InfiniteQuery<Page, Param>
            val query = query(queryKey, options) { result.fetchAll() }
            result =
                InfiniteQuery(
                    query,
                    scope,
                    infinite,
                    { setQueryData(queryKey, it) },
                    { entry(queryKey).fail(it) },
                    pageFn,
                )
            return result
        }

        public fun close() {
            scope.cancel()
        }
    }
