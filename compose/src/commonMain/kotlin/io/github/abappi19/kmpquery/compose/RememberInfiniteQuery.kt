package io.github.abappi19.kmpquery.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.github.abappi19.kmpquery.InfiniteOptions
import io.github.abappi19.kmpquery.InfiniteQuery
import io.github.abappi19.kmpquery.QueryClient
import io.github.abappi19.kmpquery.QueryKey
import io.github.abappi19.kmpquery.QueryOptions

/**
 * An infinite query that lives as long as the composition. Read `query.state.collectAsStateWithLifecycle()` for the
 * pages and call `query.fetchNextPage()` for more. The fetch starts from an effect, not during composition.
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
