package io.github.abappi19.kmpquery.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.abappi19.kmpquery.QueryKey

/** How many queries under [queryKey] (all when null) are fetching, like TanStack's `useIsFetching`. For a global spinner. */
@Composable
public fun rememberIsFetching(queryKey: QueryKey? = null): Int {
    val client = LocalQueryClient.current
    return remember(client, queryKey) { client.isFetchingFlow(queryKey) }
        .collectAsStateWithLifecycle(client.isFetching(queryKey))
        .value
}

/** How many mutations under [mutationKey] (all when null) are running, like TanStack's `useIsMutating`. */
@Composable
public fun rememberIsMutating(mutationKey: QueryKey? = null): Int {
    val client = LocalQueryClient.current
    return remember(client, mutationKey) { client.isMutatingFlow(mutationKey) }
        .collectAsStateWithLifecycle(client.isMutating(mutationKey))
        .value
}
