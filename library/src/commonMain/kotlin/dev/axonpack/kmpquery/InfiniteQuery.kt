package dev.axonpack.kmpquery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** The pages loaded so far and the parameter each was fetched with, like TanStack's `InfiniteData`. */
@Serializable
public data class InfiniteData<Page, Param>(
    val pages: List<Page>,
    val pageParams: List<Param>,
)

/** Options for [QueryClient.infiniteQuery]; the callbacks mirror TanStack's, a null param means there is no such page. */
public class InfiniteOptions<Page, Param : Any>(
    public val initialPageParam: Param,
    public val getNextPageParam: (
        lastPage: Page,
        allPages: List<Page>,
        lastParam: Param,
        allParams: List<Param>,
    ) -> Param?,
) {
    public var getPreviousPageParam: (
        (firstPage: Page, allPages: List<Page>, firstParam: Param, allParams: List<Param>) -> Param?
    )? = null

    /** Keep at most this many pages; loading one more drops the one at the other end. */
    public var maxPages: Int? = null
}

/** A query whose data grows page by page. Made by [QueryClient.infiniteQuery]. */
public class InfiniteQuery<Page, Param : Any> internal constructor(
    private val query: Query<InfiniteData<Page, Param>>,
    private val scope: CoroutineScope,
    private val config: InfiniteOptions<Page, Param>,
    private val write: (InfiniteData<Page, Param>) -> Unit,
    private val fail: (Throwable) -> Unit,
    private val pageFn: suspend (Param) -> Page,
) {
    /** The options this handle was made with, client and key defaults applied. */
    public val options: QueryOptions get() = query.options

    public val state: StateFlow<QueryState<InfiniteData<Page, Param>>> = query.state

    private val fetchingNext = MutableStateFlow(false)
    private val fetchingPrevious = MutableStateFlow(false)
    public val isFetchingNextPage: StateFlow<Boolean> = fetchingNext
    public val isFetchingPreviousPage: StateFlow<Boolean> = fetchingPrevious

    public val hasNextPage: Boolean get() = state.value.data?.let { next(it) } != null
    public val hasPreviousPage: Boolean get() = state.value.data?.let { previous(it) } != null

    /** Fetches the first page when there is none or the data is stale. Called on creation unless `refetchOnMount` is off. */
    public fun fetchIfNeeded(): Unit = query.fetchIfNeeded()

    /** Refetches every loaded page, one after another. */
    public fun refetch(): Unit = query.refetch()

    public fun fetchNextPage(): Unit = load(fetchingNext) { d -> next(d)?.let { p -> insert(d, p, atEnd = true) } }

    public fun fetchPreviousPage(): Unit =
        load(fetchingPrevious) { d -> previous(d)?.let { p -> insert(d, p, atEnd = false) } }

    private fun next(d: InfiniteData<Page, Param>): Param? =
        if (d.pages.isEmpty()) {
            null
        } else {
            config.getNextPageParam(
                d.pages.last(),
                d.pages,
                d.pageParams.last(),
                d.pageParams,
            )
        }

    private fun previous(d: InfiniteData<Page, Param>): Param? =
        if (d.pages.isEmpty()) {
            null
        } else {
            config.getPreviousPageParam?.invoke(
                d.pages.first(),
                d.pages,
                d.pageParams.first(),
                d.pageParams,
            )
        }

    private suspend fun insert(
        d: InfiniteData<Page, Param>,
        param: Param,
        atEnd: Boolean,
    ): InfiniteData<Page, Param> {
        val page = pageFn(param)
        var pages = if (atEnd) d.pages + page else listOf(page) + d.pages
        var params = if (atEnd) d.pageParams + param else listOf(param) + d.pageParams
        config.maxPages?.let { max ->
            if (pages.size > max) {
                pages = if (atEnd) pages.takeLast(max) else pages.take(max)
                params = if (atEnd) params.takeLast(max) else params.take(max)
            }
        }
        return InfiniteData(pages, params)
    }

    private fun load(
        flag: MutableStateFlow<Boolean>,
        step: suspend (InfiniteData<Page, Param>) -> InfiniteData<Page, Param>?,
    ) {
        val current = state.value.data
        if (current == null || state.value.isFetching || !flag.compareAndSet(false, true)) return
        scope.launch {
            try {
                step(current)?.let(write)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                fail(e)
            } finally {
                flag.value = false
            }
        }
    }

    /** What the underlying query runs: the first page, or every loaded page again in order. */
    internal suspend fun fetchAll(): InfiniteData<Page, Param> {
        val current = state.value.data
        if (current == null || current.pages.isEmpty()) {
            return InfiniteData(listOf(pageFn(config.initialPageParam)), listOf(config.initialPageParam))
        }
        val pages = mutableListOf<Page>()
        val params = mutableListOf<Param>()
        var param: Param? = current.pageParams.first()
        for (i in current.pages.indices) {
            val p = param ?: break
            pages += pageFn(p)
            params += p
            param = config.getNextPageParam(pages.last(), pages, p, params)
        }
        return InfiniteData(pages, params)
    }
}
