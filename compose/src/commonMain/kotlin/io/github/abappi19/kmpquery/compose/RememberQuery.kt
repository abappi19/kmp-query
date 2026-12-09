package io.github.abappi19.kmpquery.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.abappi19.kmpquery.QueryClient
import io.github.abappi19.kmpquery.QueryKey
import io.github.abappi19.kmpquery.QueryOptions
import io.github.abappi19.kmpquery.QueryState

/** What [rememberQuery] returns, like the object TanStack's `useQuery` returns. */
@Stable
public class QueryResult<T>(
    public val state: QueryState<T>,
    public val refetch: () -> Unit,
)

/** [rememberQuery] on the client from [LocalQueryClient]. */
@Composable
public fun <T> rememberQuery(
    queryKey: QueryKey,
    options: QueryOptions.() -> Unit = {},
    queryFn: suspend () -> T,
): QueryResult<T> = LocalQueryClient.current.rememberQuery(queryKey, options, queryFn)

/**
 * Runs the query while this composable is in the composition and recomposes when its state changes.
 * The fetch starts from an effect, not during composition, and collection stops while the lifecycle is stopped.
 * The latest [queryFn] is always the one used. `options` are read on the first composition of each key.
 */
@Composable
public fun <T> QueryClient.rememberQuery(
    queryKey: QueryKey,
    options: QueryOptions.() -> Unit = {},
    queryFn: suspend () -> T,
): QueryResult<T> {
    val latestFn = rememberUpdatedState(queryFn)
    val query =
        remember(this, queryKey) {
            query(queryKey, {
                options()
                refetchOnMount = false
            }) { latestFn.value() }
        }
    LaunchedEffect(query) { query.fetchIfNeeded() }
    val state by query.state.collectAsStateWithLifecycle()
    return remember(state, query) { QueryResult(state, query::refetch) }
}
