package io.github.abappi19.kmpquery.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import io.github.abappi19.kmpquery.QueryClient
import io.github.abappi19.kmpquery.QueryKey
import io.github.abappi19.kmpquery.QueryOptions
import io.github.abappi19.kmpquery.QueryState

/** What [rememberQuery] returns, like the object TanStack's `useQuery` returns. */
@Stable
public class QueryResult<T>(public val state: QueryState<T>, public val refetch: () -> Unit)

/**
 * Runs the query while this composable is in the composition and recomposes when its state changes.
 * The latest [queryFn] is always the one used. `options` are read on the first composition of each key.
 */
@Composable
public fun <T> QueryClient.rememberQuery(
    queryKey: QueryKey,
    options: QueryOptions.() -> Unit = {},
    queryFn: suspend () -> T,
): QueryResult<T> {
    val latestFn = rememberUpdatedState(queryFn)
    val query = remember(this, queryKey) { query(queryKey, options) { latestFn.value() } }
    val state by query.state.collectAsState()
    return QueryResult(state, query::refetch)
}
