package dev.axonpack.kmpquery

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

@Serializable
data class Todo(
    val id: Int,
    val title: String,
)

class MapPersistor(
    var failWrites: Boolean = false,
) : QueryPersistor {
    val map = mutableMapOf<String, String>()

    override suspend fun getItem(key: String) = map[key]

    override suspend fun setItem(
        key: String,
        value: String,
    ) {
        if (failWrites) error("disk full")
        map[key] = value
    }

    override suspend fun removeItem(key: String) {
        map.remove(key)
    }
}

private fun TestScope.client(
    p: MapPersistor,
    buster: String = "",
    maxAge: kotlin.time.Duration = 24.hours,
) = QueryClient(QueryOptions(), backgroundScope, Persistence(p, buster, maxAge)) { testScheduler.currentTime }

private val key = queryKey("todos")
private val persisted: QueryOptions.() -> Unit = { persist<List<Todo>>() }

class PersistTest {
    @Test
    fun `a second handle after the restore does not set isRestoring again`() =
        runTest {
            val c = client(MapPersistor())
            val fresh: QueryOptions.() -> Unit = {
                persist<List<Todo>>()
                staleTime = 1.hours
            }
            c.query(key, fresh) { listOf(Todo(1, "a")) }
            runCurrent()
            val q = c.query(key, fresh) { listOf(Todo(1, "a")) }
            runCurrent()
            assertFalse(q.state.value.isRestoring)
        }

    @Test
    fun `saved data is restored by a new client then refetched`() =
        runTest {
            val store = MapPersistor()
            client(store).query(key, persisted) { listOf(Todo(1, "old")) }
            runCurrent()
            assertEquals(1, store.map.size)

            advanceTimeBy(5_000)
            val q = client(store).query(key, persisted) { listOf(Todo(1, "new")) }
            runCurrent()
            // refetched (staleTime 0) and replaced; before that the stored copy was there, stamped with its own time
            assertEquals(
                "new",
                q.state.value.data
                    ?.first()
                    ?.title,
            )
            assertEquals(5_000, q.state.value.dataUpdatedAt)
        }

    @Test
    fun `restored data keeps its age and fresh data is not refetched`() =
        runTest {
            val store = MapPersistor()
            val opts: QueryOptions.() -> Unit = {
                persist<List<Todo>>()
                staleTime = 1.hours
            }
            client(store).query(key, opts) { listOf(Todo(1, "saved")) }
            runCurrent()
            advanceTimeBy(10_000)

            var calls = 0
            val q =
                client(store).query(key, opts) {
                    calls++
                    listOf(Todo(2, "net"))
                }
            runCurrent()
            assertEquals(0, calls)
            assertEquals(
                Todo(1, "saved"),
                q.state.value.data
                    ?.single(),
            )
            assertEquals(0, q.state.value.dataUpdatedAt)
        }

    @Test
    fun `other buster or too old data is dropped`() =
        runTest {
            val store = MapPersistor()
            client(store, buster = "v1").query(key, persisted) { listOf(Todo(1, "a")) }
            runCurrent()

            val other =
                client(store, buster = "v2").query(key, {
                    persist<List<Todo>>()
                    enabled = false
                }) { listOf<Todo>() }
            runCurrent()
            assertTrue(other.state.value.isPending)
            assertEquals(0, store.map.size)

            client(store, "v1").query(key, persisted) { listOf(Todo(1, "a")) }
            runCurrent()
            advanceTimeBy(11_000)
            val old =
                client(store, "v1", maxAge = 10.seconds).query(key, {
                    persist<List<Todo>>()
                    enabled = false
                }) { listOf<Todo>() }
            runCurrent()
            assertTrue(old.state.value.isPending)
        }

    @Test
    fun `unreadable stored data is ignored and removed`() =
        runTest {
            val store = MapPersistor()
            store.map[key.storageKey()] = "not json"
            val q = client(store).query(key, persisted) { listOf(Todo(1, "net")) }
            runCurrent()
            assertEquals(
                "net",
                q.state.value.data
                    ?.single()
                    ?.title,
            )
        }

    @Test
    fun `a failing write does not fail the query`() =
        runTest {
            val store = MapPersistor(failWrites = true)
            val q = client(store).query(key, persisted) { listOf(Todo(1, "x")) }
            runCurrent()
            assertTrue(q.state.value.isSuccess)
        }

    @Test
    fun `setQueryData is stored`() =
        runTest {
            val store = MapPersistor()
            val c = client(store)
            c.query(key, {
                persist<List<Todo>>()
                enabled = false
            }) { listOf<Todo>() }
            c.setQueryData(key, listOf(Todo(9, "manual")))
            runCurrent()
            assertTrue(
                store.map.values
                    .single()
                    .contains("manual"),
            )
        }

    @Test
    fun `queries that do not opt in are not stored`() =
        runTest {
            val store = MapPersistor()
            client(store).query(key) { listOf(Todo(1, "x")) }
            runCurrent()
            assertEquals(0, store.map.size)
        }

    @Test
    fun `an infinite query is stored and its pages are restored`() =
        runTest {
            val store = MapPersistor()
            val opts: QueryOptions.() -> Unit = {
                persist<InfiniteData<String, Int>>()
                staleTime = 1.hours
            }
            val infinite = InfiniteOptions<String, Int>(1, { _, _, last, _ -> last + 1 })
            val first = client(store).infiniteQuery(key, infinite, opts) { "page$it" }
            runCurrent()
            first.fetchNextPage()
            runCurrent()

            val restored = client(store).infiniteQuery(key, infinite, opts) { "new$it" }
            runCurrent()
            assertEquals(
                listOf("page1", "page2"),
                restored.state.value.data
                    ?.pages,
            )
            assertEquals(
                listOf(1, 2),
                restored.state.value.data
                    ?.pageParams,
            )
        }

    @Test
    fun `storage keys differ for different parts`() {
        assertNotEquals(queryKey("a:b").storageKey(), queryKey("a", "b").storageKey())
        assertNotEquals(queryKey(1).storageKey(), queryKey("1").storageKey())
        assertEquals(queryKey("todos", 1).storageKey(), queryKey("todos", 1).storageKey())
    }
}
