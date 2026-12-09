package dev.axonpack.kmpquery.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.axonpack.kmpquery.Mutation
import dev.axonpack.kmpquery.MutationOptions
import dev.axonpack.kmpquery.QueryClient

/** A mutation that lives as long as the composition. Read `mutation.state.collectAsState()` to show its status. */
@Composable
public fun <V, R> QueryClient.rememberMutation(
    options: MutationOptions<V, R>.() -> Unit = {},
    mutationFn: suspend (variables: V) -> R,
): Mutation<V, R> {
    val latestFn = rememberUpdatedState(mutationFn)
    return remember(this) { mutation(options) { latestFn.value(it) } }
}

/** [rememberMutation] on the client from [LocalQueryClient]. */
@Composable
public fun <V, R> rememberMutation(
    options: MutationOptions<V, R>.() -> Unit = {},
    mutationFn: suspend (variables: V) -> R,
): Mutation<V, R> = LocalQueryClient.current.rememberMutation(options, mutationFn)
