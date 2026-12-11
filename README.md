<p align="center"><img src="images/banner.svg" alt="KMP Query" width="100%"></p>

<h1 align="center">KMP Query</h1>

<p align="center"><a href="https://central.sonatype.com/artifact/dev.axonpack.kmp-query/kmp-query"><img src="https://img.shields.io/maven-central/v/dev.axonpack.kmp-query/kmp-query" alt="Maven Central"></a></p>

Data fetching and caching for Kotlin Multiplatform, modelled on [TanStack Query](https://tanstack.com/query). Names and defaults match, so the TanStack documentation mostly applies. This page documents everything the library has.

> [!TIP]
> **Example app:** [Kmp-query-example](https://github.com/abappi19/Kmp-query-example) is a full app built on this library: a product feed with paging, optimistic edits, persistence and offline pausing, on Android, iOS, desktop and the web. [Try the live web demo](https://abappi19.github.io/Kmp-query-example/).

- [Install](#install)
- [Quick start](#quick-start)
- [Concepts](#concepts)
- [Queries](#queries)
- [Mutations](#mutations)
- [Infinite queries](#infinite-queries)
- [QueryClient methods](#queryclient-methods)
- [Network mode](#network-mode)
- [Polling, enabled and initial data](#polling-enabled-and-initial-data)
- [Structural sharing](#structural-sharing)
- [Persistence](#persistence)
- [Client-only state](#client-only-state)
- [Compose](#compose)
- [Testing](#testing)
- [Sample app](#sample-app)
- [Building](#building)
- [TanStack Query mapping](#tanstack-query-mapping)
- [Compared with other approaches](#compared-with-other-approaches)
- [Not included](#not-included)
- [Migrating from 2.0.0](#migrating-from-200)
- [Migrating from 1.x](#migrating-from-1x)

## Install

Group `dev.axonpack.kmp-query`, package `dev.axonpack.kmpquery`. Versions up to 2.0.0 were published as `io.github.abappi19:kmp-query`, with the package `io.github.abappi19.kmpquery`.

```kotlin
commonMain.dependencies {
    implementation("dev.axonpack.kmp-query:kmp-query:2.1.1") // x-release-please-version
    implementation("dev.axonpack.kmp-query:kmp-query-compose:2.1.1") // optional, Compose bindings; x-release-please-version
}
```

| Artifact | Targets |
|---|---|
| `kmp-query` | Android (minSdk 24), JVM, iosArm64, iosSimulatorArm64, iosX64, js (browser), wasmJs, linuxX64 |
| `kmp-query-compose` | Android, JVM, iosArm64, iosSimulatorArm64, js (browser), wasmJs |

`kmp-query-compose` depends on `kmp-query` through `api`, so the Compose artifact alone is enough for Compose apps. Built with Kotlin 2.5.0, AGP 9.5.3, Compose Multiplatform 1.13.0, kotlinx.coroutines 1.11.0, kotlinx.serialization 1.13.0, and Gradle 9.6.1, so use Kotlin 2.5 or newer in the app that depends on it.

## Quick start

```kotlin
// 1. One client for the app.
val client = QueryClient()

// 2. Provide it to Compose, once near the root.
@Composable
fun Root() = QueryClientProvider(client) { Todos() }

// 3. Read a query.
@Composable
fun Todos() {
    val todos = rememberQuery(queryKey("todos")) { api.getTodos() }
    when {
        todos.state.isPending -> Text("Loading...")
        todos.state.isError && todos.state.data == null -> Text("Failed: ${todos.state.error?.message}")
        else -> LazyColumn { items(todos.state.data.orEmpty()) { Text(it.title) } }
    }
    Button(onClick = todos.refetch) { Text("Reload") }
}
```

Without Compose, `client.query(...)` returns a `Query<T>` whose `state` is a `StateFlow`.

The snippets below link to the matching files in the [example app](https://github.com/abappi19/Kmp-query-example).

## Concepts

### Query keys

A `QueryKey` is a list of parts. Two keys are equal when their parts are equal, so `queryKey("todos", 1)` is the same entry everywhere. Parts should be strings, numbers, booleans or data classes. A key matches another by prefix: `queryKey("todos")` is a prefix of `queryKey("todos", 1)`. Prefix matching is what `invalidateQueries`, `removeQueries` and the other bulk methods use.

```kotlin
queryKey("todos")
queryKey("todos", userId, Filter(done = true))
queryKey("todos", 1).startsWith(queryKey("todos"))   // true
```

### KeyGroup

Declare the keys once and the IDE suggests them. The property name is the key part, so there are no strings to repeat or misspell. This is the sample app's `queryKeys`:

```kotlin
object queryKeys : KeyGroup() {
    val todos by key()                       // queryKeys.todos = ["todos"]
    val posts by group(::PostKeys)
}

class PostKeys(prefix: QueryKey) : KeyGroup(prefix) {
    val list by key()                        // queryKeys.posts.list      = ["posts", "list"]
    val detail by keyWith<Int>()             // queryKeys.posts.detail(3) = ["posts", "detail", 3]
    val comments by keyWith<Int>()
}

client.query(queryKeys.posts.detail(3)) { api.post(3) }
client.invalidateQueries(queryKeys.posts.all)   // everything under "posts"
```

The prefix comes from the property name (`posts`), not the class, so a group class can live in its own file next to the feature it belongs to.

| Member | Result |
|---|---|
| `all` | The group's prefix, for example `["posts"]` |
| `key()` | A property delegate: prefix plus the property name. `key(vararg extra)` appends fixed extra parts |
| `keyWith<A>()` | A property delegate giving `(A) -> QueryKey`: prefix, property name, argument |
| `group(::PostKeys)` | A child group, usually a top-level class, whose keys start with the prefix plus the property name |
| `keyOf(vararg parts)` | A key from the prefix plus any parts, for keys with several arguments: `fun posts(id: String, page: Int) = keyOf("posts", id, page)` |

### QueryClient

The cache. Create one per app and share it. Constructor parameters, all optional:

| Parameter | Meaning |
|---|---|
| `defaultOptions: QueryOptions` | Defaults for every query |
| `scope: CoroutineScope` | Runs fetches. Default is a `SupervisorJob` on `Dispatchers.Default`; `close()` cancels it |
| `persistence: Persistence?` | Storage for queries that call `persist()`. See [Persistence](#persistence) |
| `online: StateFlow<Boolean>` | Whether the device is online. Default is always online. See [Network mode](#network-mode) |
| `now: () -> Long` | Epoch milliseconds, for `dataUpdatedAt` and staleness |

### QueryState

`query.state` is a `StateFlow<QueryState<T>>`.

| Field | Meaning |
|---|---|
| `status` | `QueryStatus.Pending` (no data yet), `Error`, `Success` |
| `fetchStatus` | `FetchStatus.Fetching`, `Paused` (waiting for the network), `Idle` |
| `data`, `error` | Last good data, last error. A failed refetch keeps `data` and sets `error` |
| `dataUpdatedAt` | Epoch milliseconds of the last success or `setQueryData`, 0 if none |
| `isRestoring` | True while stored data is being read for a persisted query |
| `isPlaceholderData` | True when `data` comes from `placeholderData` (status is then `Success`) |
| `isPending`, `isSuccess`, `isError` | From `status` |
| `isFetching`, `isPaused` | From `fetchStatus` |
| `isLoading` | Pending and fetching (first load) |
| `isRefetching` | Fetching while data is shown |

`status` says whether there is data. `fetchStatus` says whether a request is running. They are independent: a `Success` query can be `Fetching`.

### Options and defaults

`QueryOptions` is set on the client as defaults and overridden per query in the `options` lambda.

| Option | Default | Meaning |
|---|---|---|
| `staleTime` | 0 | How long fetched data counts as fresh. Fresh data isn't refetched. `Duration.INFINITE` never goes stale |
| `gcTime` | 5 minutes | How long an entry nobody collects stays cached |
| `retry` | 3 | Retries after the first failure |
| `shouldRetry` | none | `(failureCount, error) -> Boolean`, decides per failure and overrides `retry`. `failureCount` starts at 0 |
| `retryDelay` | 1 s, doubling, capped at 30 s | `(attempt) -> Duration`, `attempt` is 0-based |
| `refetchOnMount` | true | Fetch when the query is created and its data is missing or stale |
| `refetchInterval` | none | Refetch this often while something collects the query |
| `networkMode` | `Online` | `Online`, `Always`, `OfflineFirst` |
| `structuralSharing` | true | Keep the old instance when a refetch returns equal data |
| `enabled` | true | When false, only `refetch()` fetches |
| `initialData` | none | `() -> Any?`, data to start with when the key has none |
| `placeholderData` | none | `(previousData) -> Any?`, shown by `rememberQuery` and `collectState()` while pending; not cached. `keepPreviousData` keeps the last key's data |
| `serializer` | none | Set through `persist<T>()` to store the data |

```kotlin
val client = QueryClient(QueryOptions(staleTime = 5.seconds, retry = 2))
client.query(queryKey("todos", userId), { staleTime = 30.seconds; retry = 1 }) { api.getTodos(userId) }
```

## Queries

```kotlin
val todos = client.query(queryKey("todos")) { api.getTodos() }

todos.state.collect { s ->
    when {
        s.isPending -> showSpinner()      // no data yet
        s.isError -> showError(s.error)   // s.data is the last good value, if any
        else -> show(s.data)
    }
    if (s.isFetching) showRefreshing()
}
```

`Query<T>` has `state`, `isStale`, `refetch()` and `fetchIfNeeded()` (fetches when enabled and the data is missing or stale).

- Calling `client.query` with a key that already has data shows that data at once and refetches it if it's stale.
- Queries with the same key share data and a single request.
- A query is active while something collects `state`. Inactive entries are dropped after `gcTime`. Invalidation and `refetchQueries` only refetch active entries.
- `setQueryDefaults(key) { ... }` sets options for every query whose key starts with `key`. More specific defaults are applied later and win; the per-query lambda wins over all of them.

## Mutations

```kotlin
val addTodo = client.mutation<String, Todo>({
    onSuccess = { _, _, _ -> client.invalidateQueries(queryKey("todos")) }
}) { title -> api.addTodo(title) }

addTodo.mutate("Buy milk")           // fire and forget
val todo = addTodo.mutateAsync("x")  // suspends, throws on error
addTodo.state                        // StateFlow<MutationState<Todo>>
addTodo.reset()
```

`MutationState` has `status` (`MutationStatus.Idle`, `Pending`, `Error`, `Success`), `data`, `error`, and `isIdle`, `isPending`, `isSuccess`, `isError`.

`MutationOptions`:

| Option | Default | Meaning |
|---|---|---|
| `mutationKey` | none | Identifies the mutation for `isMutating` and `setMutationDefaults` |
| `retry` | 0 | Retries after the first failure |
| `retryDelay` | 1 s, doubling, capped at 30 s | As for queries |
| `scope` | none | Mutations with the same id run one after another |
| `networkMode` | `Online` | Waits while offline, as for queries |
| `onMutate` | returns null | `suspend (variables) -> Any?`. The return value is passed as `context` to the callbacks below |
| `onSuccess` | no-op | `(data, variables, context)` |
| `onError` | no-op | `(error, variables, context)` |
| `onSettled` | no-op | `(data?, error?, variables, context)` |

### Optimistic update with rollback

This is the sample app's Todos screen. `onMutate` writes the expected result and returns the previous value; `onError` puts it back.

```kotlin
val add = rememberMutation<String, Todo>({
    onMutate = { title ->
        val before = client.getQueryData<List<Todo>>(queryKeys.todos)
        client.setQueryData(queryKeys.todos, before.orEmpty() + Todo(id = -1, title = "$title (saving)"))
        before
    }
    onSuccess = { created, _, before ->
        client.setQueryData(queryKeys.todos, (before as List<Todo>?).orEmpty() + created)
    }
    onError = { _, _, before -> client.setQueryData(queryKeys.todos, before as List<Todo>?) }
}) { title -> TodosApi.add(title) }
```

`setQueryData` wins over a fetch that is already running, so a late response can't undo the optimistic value.

When the item shows up in several cached lists, snapshot them all with `getQueriesData`, rewrite them with `setQueriesData`, put the snapshot back on error and refetch once the mutation settles:

```kotlin
val rename = rememberMutation<Rename, Todo>({
    onMutate = { (id, title) ->
        val before = client.getQueriesData<List<Todo>>(queryKeys.todos)   // every list under "todos"
        client.setQueriesData<List<Todo>>(queryKeys.todos) { list ->
            list?.map { if (it.id == id) it.copy(title = title) else it }.orEmpty()
        }
        before
    }
    onError = { _, _, before ->
        (before as List<Pair<QueryKey, List<Todo>?>>).forEach { (key, data) -> client.setQueryData(key, data) }
    }
    onSettled = { _, _, _, _ -> client.invalidateQueries(queryKeys.todos) }
}) { (id, title) -> api.rename(id, title) }
```

The app does this for a product's detail and every cached feed in [ProductMutations.kt](https://github.com/abappi19/Kmp-query-example/blob/main/shared/src/commonMain/kotlin/com/github/abappi19/kmp_query_example/feature/products/domain/ProductMutations.kt) and [PostMutations.kt](https://github.com/abappi19/Kmp-query-example/blob/main/shared/src/commonMain/kotlin/com/github/abappi19/kmp_query_example/feature/posts/domain/PostMutations.kt).

## Infinite queries

```kotlin
val feed = client.infiniteQuery(
    queryKeys.posts.list,
    InfiniteOptions<List<Post>, Int>(initialPageParam = 1) { lastPage, allPages, lastParam, allParams ->
        if (lastPage.size == PAGE_SIZE) lastParam + 1 else null   // null means no more pages
    },
) { page -> api.posts(page) }

feed.state.value.data?.pages     // InfiniteData(pages, pageParams)
feed.fetchNextPage()
feed.hasNextPage                 // Boolean
feed.isFetchingNextPage          // StateFlow<Boolean>
feed.refetch()                   // reloads every loaded page in order
```

| Member | Meaning |
|---|---|
| `InfiniteOptions(initialPageParam, getNextPageParam)` | `getNextPageParam` takes `(lastPage, allPages, lastParam, allParams)` and returns the next param or null |
| `getPreviousPageParam` | Optional, `(firstPage, allPages, firstParam, allParams) -> Param?` |
| `maxPages` | Keep at most this many pages; loading one more drops the one at the other end |
| `fetchNextPage()`, `fetchPreviousPage()` | Load a page |
| `hasNextPage`, `hasPreviousPage` | Whether the param callbacks return a page |
| `isFetchingNextPage`, `isFetchingPreviousPage` | `StateFlow<Boolean>` |
| `fetchIfNeeded()`, `refetch()` | As for queries |

In Compose use `client.rememberInfiniteQuery(...)`.

## QueryClient methods

```kotlin
client.invalidateQueries(queryKey("todos"))   // mark stale, refetch the active ones; no key means all
client.refetchQueries()                       // active queries; refetchQueries(key, onlyStale = true) for stale only
client.removeQueries(queryKey("todos"))       // drop from memory and storage, e.g. on logout
client.cancelQueries(queryKey("todos"))       // cancel a running fetch (aborts a cancellable request); data stays
client.resetQueries(queryKey("todos"))        // back to no data, refetch the active ones

client.setQueryData(queryKey("todos", 1), todo)          // write as if just fetched
client.getQueryData<Todo>(queryKey("todos", 1))          // T?
client.getQueryState<Todo>(queryKey("todos", 1))         // QueryState<T>?
client.getQueriesData<Todo>(queryKey("todos"))           // List<Pair<QueryKey, T?>>
client.setQueriesData<Todo>(queryKey("todos")) { old -> old?.copy(completed = true) } // rewrites existing entries only

val list = client.fetchQuery(queryKey("todos")) { api.getTodos() }  // suspends; fresh data returned as is, error thrown
client.prefetchQuery(queryKey("todos")) { api.getTodos() }          // same, ignores errors

client.isFetching()                           // Int, entries fetching now; also isFetching(key)
client.isMutating()                           // Int, mutations running; also isMutating(mutationKey)
client.isFetchingFlow(key)                    // Flow<Int> of the same count; isMutatingFlow(mutationKey) too

client.setQueryDefaults(queryKey("posts")) { staleTime = 1.minutes }
client.setMutationDefaults<String, Todo>(queryKey("todos")) { retry = 2 }   // matched by mutationKey

client.close()                                // cancels the scope
```

`fetchQuery` works for disabled queries too. `ensureQueryData` is `fetchQuery` with `staleTime = Duration.INFINITE`.

### Prefetch on hover or press

`prefetchQuery` skips the request while the cached data is fresher than the `staleTime` you give it, so calling it on every hover or touch is cheap. Without a `staleTime` (the default is 0) every hover would fetch again. By the time the user clicks, the detail is usually cached:

```kotlin
@Composable
fun PostCard(id: Int, onOpen: () -> Unit) {
    val client = LocalQueryClient.current
    val interactions = remember { MutableInteractionSource() }
    LaunchedEffect(interactions) {
        interactions.interactions
            .filter { it is HoverInteraction.Enter || it is PressInteraction.Press }
            .collect {
                client.prefetchQuery(queryKeys.posts.detail(id), { staleTime = 30.seconds }) { api.post(id) }
            }
    }
    Card(onClick = onOpen, interactionSource = interactions) { Text("Post $id") }
}
```

Offline, a prefetch waits as a paused fetch, so the app skips it while `online` is false. See [PrefetchOnIntent.kt](https://github.com/abappi19/Kmp-query-example/blob/main/shared/src/commonMain/kotlin/com/github/abappi19/kmp_query_example/core/query/PrefetchOnIntent.kt).

## Network mode

Give the client the app's connectivity as a `StateFlow<Boolean>`:

```kotlin
val client = QueryClient(online = networkMonitor.isOnline)
```

| `NetworkMode` | Behaviour |
|---|---|
| `Online` (default) | Waits while offline (`fetchStatus = Paused`) and resumes when online, including between retries. No error is raised |
| `Always` | Ignores the network |
| `OfflineFirst` | Runs the first attempt even offline, then pauses retries while offline |

Mutations wait the same way, and so do the page loads of an infinite query: `fetchNextPage()` leaves `isFetchingNextPage` true and the entry `Paused` until the client is back online. The library doesn't detect the network itself.

To show that to the user, read `isPaused` from the state:

```kotlin
val feed = client.rememberInfiniteQuery(queryKeys.posts.list, infinite) { page -> api.posts(page) }
val state by feed.collectState()
if (state.isPaused) Text("Offline, waiting for the network")
```

## Polling, enabled and initial data

```kotlin
rememberQuery(key, { refetchInterval = 5.seconds }) { ... }   // refetch every 5 s while collected
rememberQuery(key, { enabled = false }) { ... }               // never fetches by itself; refetch() still works
rememberQuery(key, { initialData = { post }; staleTime = 30.seconds }) { ... }
```

`initialData` is used only when the key has no data, and counts as just fetched, so `staleTime` applies to it.

`placeholderData` is for paging and search, where the key changes and the screen would otherwise go blank. It applies in `rememberQuery` and in `collectState()` for infinite queries, is never written to the cache, and gives way to the real data or an error:

```kotlin
var page by remember { mutableStateOf(1) }
val posts = rememberQuery(queryKeys.posts.page(page), { placeholderData = keepPreviousData }) { api.posts(page) }
// posts.state.isPlaceholderData is true while page 2 loads and page 1 is still shown
```

For an infinite query, read the state with `collectState()` instead of `query.state`; it shows the previous key's pages the same way:

```kotlin
val posts = client.rememberInfiniteQuery(queryKeys.posts.list(filter), infinite, { placeholderData = keepPreviousData }) { api.posts(it) }
val state by posts.collectState()
```
 `refetchInterval` is taken from the first `query()` call for a key.

## Structural sharing

With `structuralSharing = true` (default), a refetch that returns data equal (`==`) to the current data keeps the old instance, so nothing downstream sees a change. The comparison is top level only.

## Persistence

Wrap the storage the app already uses (multiplatform-settings, DataStore, SQLDelight, a file) in `QueryPersistor`, three suspend calls on JSON strings. This is the sample's adapter:

```kotlin
class SettingsPersistor(private val settings: Settings = Settings()) : QueryPersistor {
    override suspend fun getItem(key: String): String? = settings.getStringOrNull(key)
    override suspend fun setItem(key: String, value: String) = settings.putString(key, value)
    override suspend fun removeItem(key: String) = settings.remove(key)
}

val client = QueryClient(persistence = Persistence(SettingsPersistor(), buster = "v1"))

// Only queries that opt in are stored. The type needs @Serializable.
client.query(queryKeys.todos, { persist<List<Todo>>() }) { api.getTodos() }
```

`Persistence(persistor, buster = "", maxAge = 24.hours, json = Json)`:

- On start the stored copy is shown at once with its original age, then refetched if stale. `isRestoring` is true until it has loaded.
- `buster`: data saved under another value is dropped. Change it when a stored type changes shape.
- `maxAge`: older data is dropped instead of shown.
- Infinite queries persist too: use `persist<InfiniteData<Page, Param>>()`.
- Unreadable data is removed. Storage errors never fail a query.
- `setQueryData` also saves, and `removeQueries` also deletes from storage.

A persisted query can also set how long its data counts as fresh and how long it stays in memory. The sample keeps its category list this way ([ProductQueries.kt](https://github.com/abappi19/Kmp-query-example/blob/main/shared/src/commonMain/kotlin/com/github/abappi19/kmp_query_example/feature/products/domain/ProductQueries.kt)):

```kotlin
val categories = rememberQuery(queryKeys.products.categories, {
    staleTime = 1.days          // fresh for a day, so a restart shows it without a request
    persist<List<Category>>()
}) { api.categories() }
```

## Client-only state

Data that only exists on the device can live in the cache as a query that never touches the network: it never goes stale, `NetworkMode.Always` keeps it from pausing, and `persist()` saves it. Read it once with `fetchQuery`, which loads it from storage, then write changes with `setQueryData`, which saves them again:

```kotlin
val settingsKey = queryKey("local", "settings")
val localOptions: QueryOptions.() -> Unit = {
    staleTime = Duration.INFINITE
    gcTime = Duration.INFINITE
    networkMode = NetworkMode.Always
    persist<Settings>()
}

suspend fun readSettings(): Settings =
    client.fetchQuery(settingsKey, localOptions) { client.getQueryData<Settings>(settingsKey) ?: Settings() }

suspend fun saveSettings(change: (Settings) -> Settings) =
    client.setQueryData(settingsKey, change(readSettings()))
```

The query function returns what is already cached, so invalidating the key can't wipe it. Wrap a read-modify-write in a `Mutex` if two writes can overlap. The sample uses this to keep edits that its fake API would otherwise forget on the next refetch: [LocalStore.kt](https://github.com/abappi19/Kmp-query-example/blob/main/shared/src/commonMain/kotlin/com/github/abappi19/kmp_query_example/core/query/LocalStore.kt).

## Compose

`kmp-query-compose` package `dev.axonpack.kmpquery.compose`.

| Symbol | Use |
|---|---|
| `QueryClientProvider(client, connectivity = null) { }` | Provides the client below it. Refetches stale active queries when the lifecycle resumes |
| `QueryClientProvider(connectivity = null) { }` | Same, with a client it creates and closes on leaving the composition |
| `LocalQueryClient` | `CompositionLocal` holding the client; throws if none is provided |
| `rememberQuery(key, options) { }` | Returns `QueryResult<T>` (`state: QueryState<T>`, `refetch: () -> Unit`) |
| `rememberMutation(options) { }` | Returns `Mutation<V, R>`; read `mutation.state.collectAsState()` |
| `rememberInfiniteQuery(key, infinite, options) { page -> }` | Returns `InfiniteQuery<Page, Param>` |
| `infiniteQuery.collectState()` | `State<QueryState<InfiniteData<Page, Param>>>` collected with the lifecycle; applies `placeholderData` |
| `rememberIsFetching(key = null)` | Number of queries under `key` fetching now, for a global spinner |
| `rememberIsMutating(mutationKey = null)` | Number of mutations running |

`rememberQuery` and `rememberMutation` also exist as `client.rememberQuery(...)` and `client.rememberMutation(...)` for an explicit client; `rememberInfiniteQuery` is only the extension on `QueryClient`.

```kotlin
QueryClientProvider(client, connectivity = Connectivity.online) { App() }

@Composable
fun Posts() {
    val posts = LocalQueryClient.current.rememberInfiniteQuery(queryKeys.posts.list, infinite) { page -> api.posts(page) }
    val state by posts.state.collectAsStateWithLifecycle()
    ...
    Button(onClick = posts::fetchNextPage, enabled = posts.hasNextPage) { Text("Load more") }
}
```

Behaviour:

- The fetch starts from an effect, not during composition. Collection pauses while the lifecycle is stopped.
- The latest `queryFn` is always the one used. `options` are read on the first composition of each key.
- Refetch on resume: `QueryClientProvider` refetches stale active queries on lifecycle resume (TanStack's refetch on window focus).
- Refetch on reconnect: pass `connectivity`, a `Flow<Boolean>` that is true while online. When it goes from false to true, stale active queries are refetched.
- On desktop the lifecycle needs a window and `Dispatchers.Main` (add `kotlinx-coroutines-swing`), as in any Compose desktop app.

## Testing

`QueryClient(defaultOptions, scope, persistence, online, now)` takes the scope and the clock. In `runTest`, pass `backgroundScope` and `{ testScheduler.currentTime }` to control time:

```kotlin
@Test
fun refetchesWhenStale() = runTest {
    val client = QueryClient(scope = backgroundScope, now = { testScheduler.currentTime })
    ...
}
```

Run the library tests with `./gradlew :library:jvmTest` and `:library:linuxX64Test`; Compose UI tests run on the desktop JVM with `./gradlew :compose:jvmTest`.

## Sample app

The separate [Kmp-query-example](https://github.com/abappi19/Kmp-query-example) repository is a larger app built on this library, with a [live web demo](https://abappi19.github.io/Kmp-query-example/). The `sample/` folder here is the smaller one used to try the library from source.

`sample/` is a separate Gradle build that includes the library through `includeBuild("..")`. It uses [JSONPlaceholder](https://jsonplaceholder.typicode.com) through Ktor. The API accepts writes but doesn't store them. The client uses `staleTime = 5.seconds`, `retry = 2`, `Persistence(SettingsPersistor(), buster = "v1")` and an `online` flow from a switch on the Edge cases screen.

| Screen | Shows |
|---|---|
| Todos | Persisted list, optimistic add and toggle with rollback (toggling an added todo fails with 404 and rolls back), and `setQueriesData` behind "Complete all" |
| Posts | `rememberInfiniteQuery` with Load more and Refetch all pages; tapping a post opens a detail with `initialData` from the list and a comments query; their `staleTime` comes from `setQueryDefaults(queryKeys.posts.all)` |
| Users | `staleTime = Duration.INFINITE` with persistence, and `prefetchQuery` of every user's details |
| Edge cases | Pretend offline (paused fetch), paging with `keepPreviousData`, a failing request with retries, polling every 5 s, a disabled query, a mutation that invalidates the polling query on success, invalidate by key prefix and `refetchQueries(onlyStale)`, `getQueryState`, `getQueriesData` and `fetchQuery` outside composition, and cache controls (`invalidateQueries`, `cancelQueries`, `resetQueries`, `removeQueries`) with `rememberIsFetching` and `rememberIsMutating` counts |

Run it from `sample/`:

```
cd sample
./gradlew :desktopApp:run                          # desktop
./gradlew :webApp:wasmJsBrowserDevelopmentRun      # browser (wasmJs)
./gradlew :androidApp:installDebug                 # Android, with a device or emulator
```

For iOS, open `sample/iosApp/iosApp.xcodeproj` in Xcode and run.

## Building

```
./gradlew spotlessCheck                                  # format check
./gradlew :library:jvmTest :compose:jvmTest              # tests
./gradlew :library:checkLegacyAbi :compose:checkLegacyAbi   # public API check against library/api and compose/api
./gradlew :library:updateLegacyAbi :compose:updateLegacyAbi # regenerate the dump after an intended API change
```

Both modules use `explicitApi()` and Kotlin's ABI validation; `./gradlew check` runs the ABI check. Before opening a pull request, run `./check.sh`. It runs what CI runs, plus the iOS simulator tests on a Mac, the Linux tests on Linux, and the wasm and js compiles. With `CHROME_BIN` set to a Chrome or Chromium binary, it also runs the js and wasm browser tests. Extra Gradle flags pass through (`./check.sh --rerun-tasks`).

CI runs on pull requests only, on Ubuntu: `spotlessCheck`, the JVM and Linux tests and the ABI checks. The iOS code is also compiled when a release is published.

Releases are automated with release-please:

- Title every pull request with a Conventional Commits prefix: `fix: ...` (patch), `feat: ...` (minor), `feat!: ...` (breaking, major). Squash-merge it, so the title is the commit on `main`.
- Each merge to `main` updates an open release PR that bumps `VERSION_NAME` and writes `CHANGELOG.md` from those titles. Edit that PR's changelog if you want better wording.
- Merging the release PR tags the version, creates the GitHub release, and publishes `kmp-query` and `kmp-query-compose` to Maven Central.

## TanStack Query mapping

| TanStack Query | KMP Query |
|---|---|
| `QueryClient` | `QueryClient` |
| `QueryClientProvider` | `QueryClientProvider`, `LocalQueryClient` |
| `useQuery` | `rememberQuery`, `client.query` |
| `useMutation` | `rememberMutation`, `client.mutation` |
| `useInfiniteQuery` | `rememberInfiniteQuery`, `client.infiniteQuery` |
| query key factory | `KeyGroup` |
| `useIsFetching`, `useIsMutating` | `rememberIsFetching()`, `rememberIsMutating()`; `client.isFetchingFlow()`, `client.isMutatingFlow()` outside Compose |
| `setQueryData`, `getQueryData` | same, plus `setQueriesData`, `getQueriesData`, `getQueryState` |
| `invalidateQueries`, `refetchQueries`, `removeQueries`, `cancelQueries`, `resetQueries` | same names |
| `fetchQuery`, `prefetchQuery` | same names |
| `setQueryDefaults`, `setMutationDefaults` | same names |
| `networkMode`, `onlineManager` | `NetworkMode`, the `online` flow on `QueryClient` |
| `refetchOnWindowFocus`, `refetchOnReconnect` | `QueryClientProvider` on lifecycle resume, and its `connectivity` flow |
| `staleTime`, `gcTime`, `retry`, `retryDelay`, `refetchInterval`, `enabled`, `initialData`, `placeholderData`, `structuralSharing` | same option names; `keepPreviousData` too |
| `persistQueryClient`, persisters | `Persistence`, `QueryPersistor`, `persist<T>()` |
| `status`, `fetchStatus`, `isPending`, `isLoading`, `isRefetching` | same names on `QueryState` |

## Compared with other approaches

How KMP Query compares with the common ways KMP apps handle server data today. ✓ built in, ~ partial or partly hand-written, ✗ not provided.

| Feature | KMP Query | Hand-rolled repository and `StateFlow` | Offline-first store library | Database-reactive flows |
|---|:-:|:-:|:-:|:-:|
| Dedupes requests for the same key | ✓ | ✗ | ✓ | ✗ |
| Stale time and background refetch | ✓ | ✗ | ~ | ✗ |
| Refetch on resume and reconnect | ✓ ¹ | ✗ | ~ | ✗ |
| Retry with backoff | ✓ | ✗ | ~ | ✗ |
| Invalidate by key prefix | ✓ | ✗ | ~ | ✗ |
| Optimistic update with rollback | ✓ | ✗ | ~ | ✓ |
| Pagination | ✓ | ✗ | ~ | ~ |
| Compose bindings | ✓ | ~ | ~ | ~ |
| Same code on Android, iOS, desktop and web | ✓ | ✓ | ~ | ~ |
| Offline persistence | ~ ² | ~ | ✓ | ✓ |
| Query by fields, joins | ✗ | ✗ | ✗ | ✓ |
| Little code per endpoint | ✓ | ✗ | ~ | ✗ |

¹ Resume needs `QueryClientProvider`; reconnect needs the `online` flow you pass in.
² You write the `QueryPersistor` adapter for your storage library, and the whole cache entry is stored as one value.

KMP Query manages server state. If the app needs a local database it can query by fields, keep the database as the source of truth and use KMP Query for the network side.

## Not included

- Detecting the network by itself: you pass the `online` flow.
- `meta`, `throwOnError`, `notifyOnChangeProps` (React error boundaries and rendering), `queryKeyHashFn` (keys compare by value).
- `select` is plain Kotlin on the state: `state.data?.let(transform)`.
- `placeholderData` on a plain `client.query` handle.
- `useQueries` is a list of `rememberQuery` calls, wrapped in `key(id)` when the list changes.
- Structural sharing compares the top level only.
- Cancelling stops the fetch coroutine. Requests made with a cancellable client (Ktor, OkHttp, ...) are aborted; blocking calls that ignore cancellation run to the end and their result is dropped.

## Migrating from 2.0.1

The API only grows. The app that depends on kmp-query now needs Kotlin 2.5 or newer; 2.0.1 also worked on Kotlin 2.4.

## Migrating from 2.0.0

2.0.1 changes only where the library lives; the API is the same as 2.0.0.

- Dependency: `io.github.abappi19:kmp-query` → `dev.axonpack.kmp-query:kmp-query`, and `io.github.abappi19:kmp-query-compose` → `dev.axonpack.kmp-query:kmp-query-compose`.
- Imports: `io.github.abappi19.kmpquery` → `dev.axonpack.kmpquery`. A find-and-replace over your sources does it.
- The repository moved from `abappi19/kmp-query` to `axonpack/kmp-query`; old GitHub links redirect.

## Migrating from 1.x

`createQuery`, `CacheMode`, `QueryManagerConfig` and `rememberCreateQuery` are gone, and `QueryPersistor` is now the storage interface described above. `CACHE_FIRST` is the default behaviour, `CACHE_ONLY` is `staleTime = Duration.INFINITE`, `NETWORK_ONLY` is `staleTime = 0` (the default). Results are one `state` flow instead of four. The package is now `dev.axonpack.kmpquery`.

## License

Apache 2.0
