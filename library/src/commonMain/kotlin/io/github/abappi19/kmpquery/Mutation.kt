package io.github.abappi19.kmpquery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlin.time.Duration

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
    /** Identifies the mutation for [QueryClient.isMutating] and [QueryClient.setMutationDefaults]. */
    public var mutationKey: QueryKey? = null

    /** Retries after the first failure. Mutations don't retry by default, as in TanStack. */
    public var retry: Int = 0
    public var retryDelay: (attempt: Int) -> Duration = ::defaultRetryDelay

    /** Mutations with the same scope id run one after another, in the order they started. */
    public var scope: String? = null

    /** In `Online` mode a mutation started offline waits (its state stays pending) until the client is online. */
    public var networkMode: NetworkMode = NetworkMode.Online

    /** Runs first. What it returns is passed to the other callbacks as `context`, for example a snapshot to roll back to. */
    public var onMutate: suspend (variables: V) -> Any? = { null }
    public var onSuccess: suspend (data: R, variables: V, context: Any?) -> Unit = { _, _, _ -> }
    public var onError: suspend (error: Throwable, variables: V, context: Any?) -> Unit = { _, _, _ -> }
    public var onSettled: suspend (data: R?, error: Throwable?, variables: V, context: Any?) -> Unit = { _, _, _, _ -> }
}

/** What a client knows about its mutations: which are pending (for `isMutating`) and the lock per scope id. */
internal class MutationTracker(
    val online: StateFlow<Boolean>,
) {
    val pending = MutableStateFlow<List<QueryKey?>>(emptyList())
    private val locks = MutableStateFlow<Map<String, Mutex>>(emptyMap())

    fun lock(id: String): Mutex {
        val created = Mutex()
        locks.update { m -> if (m.containsKey(id)) m else m + (id to created) }
        return locks.value.getValue(id)
    }
}

/** Runs a write (POST, PUT, ...) and reports its state. Made by [QueryClient.mutation]. */
public class Mutation<V, R> internal constructor(
    private val scope: CoroutineScope,
    private val options: MutationOptions<V, R>,
    private val tracker: MutationTracker,
    private val mutationFn: suspend (V) -> R,
) {
    private val _state = MutableStateFlow(MutationState<R>())
    public val state: StateFlow<MutationState<R>> = _state

    /** Fire and forget; read the outcome from [state], the options callbacks or the per-call ones given here. */
    public fun mutate(
        variables: V,
        onSuccess: ((data: R) -> Unit)? = null,
        onError: ((error: Throwable) -> Unit)? = null,
        onSettled: ((data: R?, error: Throwable?) -> Unit)? = null,
    ) {
        scope.launch {
            try {
                val data = mutateAsync(variables)
                onSuccess?.invoke(data)
                onSettled?.invoke(data, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onError?.invoke(e)
                onSettled?.invoke(null, e)
            }
        }
    }

    /** Returns the result and throws the error, after the callbacks have run. */
    public suspend fun mutateAsync(variables: V): R {
        val lock = options.scope?.let { tracker.lock(it) }
        lock?.lock()
        tracker.pending.update { it + options.mutationKey }
        try {
            return run(variables)
        } finally {
            tracker.pending.update { list -> list.toMutableList().also { it.remove(options.mutationKey) } }
            lock?.unlock()
        }
    }

    private suspend fun run(variables: V): R {
        _state.value = MutationState(MutationStatus.Pending)
        var context: Any? = null
        try {
            context = options.onMutate(variables)
            if (options.networkMode == NetworkMode.Online) tracker.online.first { it }
            val data = withRetry { mutationFn(variables) }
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

    private suspend fun <T> withRetry(block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (attempt >= options.retry) throw e
                delay(options.retryDelay(attempt++))
            }
        }
    }

    public fun reset() {
        _state.value = MutationState()
    }
}
