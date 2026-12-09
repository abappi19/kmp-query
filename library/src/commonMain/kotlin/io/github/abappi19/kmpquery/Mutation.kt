package io.github.abappi19.kmpquery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

public enum class MutationStatus { Idle, Pending, Error, Success }

public data class MutationState<out R>(
    val status: MutationStatus = MutationStatus.Idle,
    val data: R? = null,
    val error: Throwable? = null,
) {
    val isIdle: Boolean get() = status == MutationStatus.Idle
    val isPending: Boolean get() = status == MutationStatus.Pending
    val isSuccess: Boolean get() = status == MutationStatus.Success
    val isError: Boolean get() = status == MutationStatus.Error
}

public class MutationOptions<V, R> {
    /** Runs first. What it returns is passed to the other callbacks as `context`, for example a snapshot to roll back to. */
    public var onMutate: suspend (variables: V) -> Any? = { null }
    public var onSuccess: suspend (data: R, variables: V, context: Any?) -> Unit = { _, _, _ -> }
    public var onError: suspend (error: Throwable, variables: V, context: Any?) -> Unit = { _, _, _ -> }
    public var onSettled: suspend (data: R?, error: Throwable?, variables: V, context: Any?) -> Unit = { _, _, _, _ -> }
}

/** Runs a write (POST, PUT, ...) and reports its state. Made by [QueryClient.mutation]. */
public class Mutation<V, R> internal constructor(
    private val scope: CoroutineScope,
    private val options: MutationOptions<V, R>,
    private val mutationFn: suspend (V) -> R,
) {
    private val _state = MutableStateFlow(MutationState<R>())
    public val state: StateFlow<MutationState<R>> = _state

    /** Fire and forget; read the outcome from [state] or the callbacks. */
    public fun mutate(variables: V) {
        scope.launch { runCatching { mutateAsync(variables) } }
    }

    /** Returns the result and throws the error, after the callbacks have run. */
    public suspend fun mutateAsync(variables: V): R {
        _state.value = MutationState(MutationStatus.Pending)
        var context: Any? = null
        try {
            context = options.onMutate(variables)
            val data = mutationFn(variables)
            _state.value = MutationState(MutationStatus.Success, data)
            options.onSuccess(data, variables, context)
            options.onSettled(data, null, variables, context)
            return data
        } catch (e: CancellationException) {
            _state.value = MutationState()
            throw e
        } catch (e: Throwable) {
            _state.value = MutationState(MutationStatus.Error, error = e)
            options.onError(e, variables, context)
            options.onSettled(null, e, variables, context)
            throw e
        }
    }

    public fun reset() {
        _state.value = MutationState()
    }
}
