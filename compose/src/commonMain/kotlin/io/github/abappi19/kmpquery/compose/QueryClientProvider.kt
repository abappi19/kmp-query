package io.github.abappi19.kmpquery.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.abappi19.kmpquery.QueryClient
import kotlinx.coroutines.flow.Flow

/**
 * Provides [client] to [rememberQuery] and [rememberMutation] below it, like TanStack's `QueryClientProvider`,
 * and refetches the stale active queries when the lifecycle resumes (TanStack's refetch on window focus).
 *
 * @param connectivity Emits true while online. The app supplies it, since the network can't be read portably.
 *   When it goes from false to true the stale active queries are refetched (refetch on reconnect).
 */
@Composable
public fun QueryClientProvider(
    client: QueryClient,
    connectivity: Flow<Boolean>? = null,
    content: @Composable () -> Unit,
) {
    LifecycleResumeEffect(client) {
        client.refetchQueries(onlyStale = true)
        onPauseOrDispose {}
    }
    if (connectivity != null) {
        LaunchedEffect(client, connectivity) {
            var wasOnline = true
            connectivity.collect { online ->
                if (online && !wasOnline) client.refetchQueries(onlyStale = true)
                wasOnline = online
            }
        }
    }
    CompositionLocalProvider(LocalQueryClient provides client, content = content)
}

/** [QueryClientProvider] with a client it creates, remembers and closes when it leaves the composition. */
@Composable
public fun QueryClientProvider(
    connectivity: Flow<Boolean>? = null,
    content: @Composable () -> Unit,
) {
    val client = remember { QueryClient() }
    DisposableEffect(client) { onDispose { client.close() } }
    QueryClientProvider(client, connectivity, content)
}
