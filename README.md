# KMP Query

[![Maven Central](https://img.shields.io/maven-central/v/io.github.abappi19/kmp-query)](https://central.sonatype.com/search?namespace=io.github.abappi19)

Data fetching and caching for Kotlin Multiplatform, modelled on [TanStack Query](https://tanstack.com/query). The names and defaults match, so its documentation mostly applies.

Targets: Android, iOS, JVM, Linux (core only), wasmJs.

## Install

```kotlin
commonMain.dependencies {
    implementation("io.github.abappi19:kmp-query:2.0.0")
    implementation("io.github.abappi19:kmp-query-compose:2.0.0") // optional, Compose bindings
}
```

## Queries

Create one `QueryClient` and share it.

```kotlin
val client = QueryClient()

val todos = client.query(queryKey("todos")) { api.getTodos() }

todos.state.collect { s ->
    when {
        s.isPending -> showSpinner()          // no data yet
        s.isError -> showError(s.error)       // s.data is the last good value, if any
        else -> show(s.data)
    }
    if (s.isFetching) showRefreshing()        // fetching now, with or without data
}
```

`state` is a `StateFlow<QueryState<T>>`:

| Field | Meaning |
|---|---|
| `status` | `Pending` (no data yet), `Error`, `Success` |
| `fetchStatus` | `Fetching` or `Idle` |
| `data`, `error` | Last good data, last error |
| `dataUpdatedAt` | Epoch milliseconds of the last success |

Calling `client.query` with a key that already has data shows that data at once and refetches it if it's stale. Queries with the same key share data and a single request. A query counts as active while something collects `state`; inactive entries are dropped after `gcTime`, and invalidation refetches only active ones.

### Options

Defaults on `QueryClient(QueryOptions(...))`, overrides per query:

```kotlin
client.query(queryKey("todos", userId), { staleTime = 30.seconds; retry = 1 }) { api.getTodos(userId) }
```

| Option | Default | Meaning |
|---|---|---|
| `staleTime` | 0 | How long data counts as fresh. Fresh data isn't refetched. |
| `retry` | 3 | Retries after the first failure |
| `retryDelay` | 1 s, doubling, max 30 s | Wait before each retry |
| `gcTime` | 5 minutes | How long an entry nobody collects stays cached |
| `refetchOnMount` | true | Fetch when the query is created and its data is missing or stale |
| `initialData` | none | `{ value }` to start with when the key has no data; counts as just fetched |
| `retry` as a function | none | `shouldRetry = { failureCount, error -> ... }` decides per failure and overrides `retry` |
| `refetchInterval` | none | Refetch this often while something collects the query |
| `networkMode` | `Online` | `Online`, `Always` or `OfflineFirst` |
| `structuralSharing` | true | Keep the old instance when a refetch returns equal data (top level `==`) |
| `enabled` | true | When false, only `refetch()` fetches |

### Key builder

Declare the keys once and the IDE suggests them. The property name is the key part, so there are no strings to repeat:

```kotlin
object Keys : KeyGroup() {
    val todos by key()
    val auth by group(::Auth)

    class Auth(prefix: QueryKey) : KeyGroup(prefix) {
        val me by key()                                    // Keys.auth.me       = ["auth", "me"]
        val user by keyWith<String>()                      // Keys.auth.user(id) = ["auth", "user", id]
        fun posts(id: String, page: Int) = keyOf("posts", id, page)
    }
}

client.query(Keys.auth.me) { api.me() }
client.query(Keys.auth.user(userId)) { api.user(userId) }
client.invalidateQueries(Keys.auth.all)                    // everything under "auth"
```

### Keys, invalidation, manual data

```kotlin
client.invalidateQueries(queryKey("todos"))        // every key starting with "todos", refetches them
client.invalidateQueries()                         // everything
client.refetchQueries()                            // active queries; call it on reconnect or foreground
client.removeQueries(queryKey("todos"))            // drop from memory and storage, e.g. on logout
client.setQueryData(queryKey("todos", 1), todo)    // write as if fetched
client.getQueryData<Todo>(queryKey("todos", 1))
todos.refetch()
client.cancelQueries(queryKey("todos"))            // drop the result of a running fetch (the request isn't aborted)
client.resetQueries(queryKey("todos"))             // back to no data, refetch the active ones
client.getQueryState<List<Todo>>(queryKey("todos"))
val list = client.fetchQuery(queryKey("todos")) { api.getTodos() }   // suspends, returns fresh-enough data or throws
client.prefetchQuery(queryKey("todos")) { api.getTodos() }           // same, ignores errors
```

Key parts are compared by value (strings, numbers, data classes), not joined into a string.

## Infinite queries

```kotlin
val feed = client.infiniteQuery(
    Keys.feed,
    InfiniteOptions<FeedPage, Int>(
        initialPageParam = 1,
        getNextPageParam = { lastPage, _, lastParam, _ -> if (lastPage.hasMore) lastParam + 1 else null },
    ),
) { page -> api.feed(page) }

feed.state.value.data?.pages     // InfiniteData(pages, pageParams)
feed.fetchNextPage(); feed.hasNextPage; feed.isFetchingNextPage
feed.fetchPreviousPage()         // when getPreviousPageParam is set
feed.refetch()                   // reloads every loaded page in order
```

`InfiniteOptions(initialPageParam, getNextPageParam)` takes `(lastPage, allPages, lastParam, allParams) -> Param?`; null means no more pages. `maxPages` keeps a window. In Compose use `client.rememberInfiniteQuery(...)`.

## Network mode

Give the client the app's connectivity as a `StateFlow<Boolean>`: `QueryClient(online = networkMonitor.isOnline)`. `NetworkMode.Online` (default) pauses a query, `fetchStatus = Paused`, while offline and resumes when online, including between retries. `Always` ignores the network, and `OfflineFirst` runs the first attempt offline. Mutations wait the same way. `QueryState.isRestoring` is true while a persisted query loads its stored copy.

## Mutations

```kotlin
val addTodo = client.mutation<String, Todo>({
    onSuccess = { _, _ -> client.invalidateQueries(queryKey("todos")) }
}) { title -> api.addTodo(title) }

addTodo.mutate("Buy milk")           // fire and forget
val todo = addTodo.mutateAsync("x")  // suspends, throws on error
addTodo.state                        // StateFlow<MutationState>: isIdle, isPending, isSuccess, isError, data, error
```

Mutation options also take `mutationKey`, `retry`, `retryDelay`, `scope` (same id runs one after another) and `networkMode`; `client.isMutating()`, `client.isFetching()`, `setQueryDefaults` and `setMutationDefaults` apply by key. Callbacks: `onMutate`, `onSuccess`, `onError`, `onSettled`. What `onMutate` returns arrives as `context` in the others, so an optimistic update can roll back:

```kotlin
client.mutation<String, Unit>({
    onMutate = { title ->
        val before = client.getQueryData<List<Todo>>(queryKey("todos"))
        client.setQueryData(queryKey("todos"), before.orEmpty() + Todo(title))
        before
    }
    onError = { _, _, before -> client.setQueryData(queryKey("todos"), before as List<Todo>?) }
    onSettled = { _, _, _, _ -> client.invalidateQueries(queryKey("todos")) }
}) { title -> api.addTodo(title) }
```

`setQueryData` wins over a fetch that is already running, so a late response can't undo the optimistic value.

## Compose

```kotlin
// once, near the root
QueryClientProvider(client) { App() }

@Composable
fun Todos() {
    val todos = rememberQuery(queryKey("todos")) { api.getTodos() }
    when {
        todos.state.isPending -> Spinner()
        else -> List(todos.state.data.orEmpty())
    }
    Button(onClick = todos.refetch) { Text("Reload") }
}
```

`QueryClientProvider` provides the client and refetches stale active queries when the lifecycle resumes. Pass `connectivity = flow` (true while online, from your own network monitor) to refetch on reconnect too; `QueryClientProvider { }` with no client creates one and closes it on leave. The fetch starts from an effect, and collection pauses while the lifecycle is stopped. On desktop the lifecycle needs a window and `Dispatchers.Main` (add `kotlinx-coroutines-swing`), as in any Compose desktop app. `rememberMutation` does the same for mutations. Both also exist as `client.rememberQuery(...)` if you pass the client yourself.

## Persistence

Wrap the storage the app already uses (multiplatform-settings, DataStore, SQLDelight, a file) in `QueryPersistor`, three suspend calls on JSON strings:

```kotlin
class SettingsPersistor(private val settings: SuspendSettings) : QueryPersistor {
    override suspend fun getItem(key: String) = settings.getStringOrNull(key)
    override suspend fun setItem(key: String, value: String) = settings.putString(key, value)
    override suspend fun removeItem(key: String) = settings.remove(key)
}

val client = QueryClient(persistence = Persistence(SettingsPersistor(settings), buster = "v1"))

// Only queries that opt in are stored; the type needs @Serializable.
client.query(queryKey("todos"), { persist<List<Todo>>() }) { api.getTodos() }
```

On start the stored copy is shown at once with its original age, then refetched if it's stale. `buster` drops data saved under another value (change it when a type changes), and `maxAge` (default 24 hours) drops old data. Unreadable data is removed and storage errors never fail a query.

## Sample

`sample/` is a desktop app with a slow, flaky fake API, file persistence, an optimistic mutation and a refetch button. Run it with `./gradlew :sample:run`.

## Testing

`QueryClient(defaultOptions, scope, now)` takes the scope and the clock. In `runTest`, pass `backgroundScope` and `{ testScheduler.currentTime }` to control time.

## Not included

Detecting the network by itself (you pass the `online` flow), `meta`, `throwOnError` and `notifyOnChangeProps` (React error boundaries and rendering), `queryKeyHashFn` (keys compare by value) (`ensureQueryData` is `fetchQuery` with `staleTime = Duration.INFINITE`). `placeholderData` and `select` are plain Kotlin on the state: `state.data ?: placeholder`, `state.data?.let(transform)`. `useQueries` is a list of `rememberQuery` calls, wrapped in `key(id)` when the list changes. Structural sharing compares the top level only.

## Migrating from 1.x

`createQuery`, `CacheMode`, `QueryPersistor`, `QueryManagerConfig` and `rememberCreateQuery` are gone. `CACHE_FIRST` is the default behaviour, `CACHE_ONLY` is `staleTime = Duration.INFINITE`, `NETWORK_ONLY` is `staleTime = 0` (the default). Results are one `state` flow instead of four. The package is now `io.github.abappi19.kmpquery`.

## License

Apache 2.0
