package dev.axonpack.kmpquery.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.axonpack.kmpquery.InfiniteData
import dev.axonpack.kmpquery.InfiniteOptions
import dev.axonpack.kmpquery.InfiniteQuery
import dev.axonpack.kmpquery.QueryClient
import dev.axonpack.kmpquery.QueryKey
import dev.axonpack.kmpquery.QueryOptions
import dev.axonpack.kmpquery.QueryState

/**
 * An infinite query that lives as long as the composition. Read `query.state.collectAsStateWithLifecycle()` for the
 * pages (or [collectState], which also applies `placeholderData`) and call `query.fetchNextPage()` for more. The fetch starts from an effect, not during composition.
 */
@Composable
public fun <Page, Param : Any> QueryClient.rememberInfiniteQuery(
    queryKey: QueryKey,
    infinite: InfiniteOptions<Page, Param>,
    options: QueryOptions.() -> Unit = {},
    pageFn: suspend (pageParam: Param) -> Page,
): InfiniteQuery<Page, Param> {
    val latestFn = rememberUpdatedState(pageFn)
    val query =
        remember(this, queryKey) {
            infiniteQuery(queryKey, infinite, {
                options()
                refetchOnMount = false
            }) { latestFn.value(it) }
        }
    LaunchedEffect(query) { query.fetchIfNeeded() }
    return query
}

/**
 * Collects [InfiniteQuery.state] with the lifecycle. While the state is pending with no data, `placeholderData` gets the
 * data this call showed for the previous key and its result is shown as a successful state with `isPlaceholderData`.
 * It is never written to the cache. Call it at the same place on every composition so the previous data is kept.
 */
@Composable
public fun <Page, Param : Any> InfiniteQuery<Page, Param>.collectState(): State<QueryState<InfiniteData<Page, Param>>> {
    val previous = remember { arrayOfNulls<Any?>(1) }
    val raw by state.collectAsStateWithLifecycle()
    val shown = raw.withPlaceholder(options, previous[0])
    SideEffect { if (shown.data != null) previous[0] = shown.data }
    return rememberUpdatedState(shown)
}
