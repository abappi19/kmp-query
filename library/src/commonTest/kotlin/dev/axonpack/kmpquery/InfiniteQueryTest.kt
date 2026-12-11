package dev.axonpack.kmpquery

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InfiniteQueryTest {
    private val key = queryKey("pages")

    private fun options(start: Int = 1) =
        InfiniteOptions<String, Int>(start, { _, _, last, _ -> if (last < 3) last + 1 else null }).apply {
            getPreviousPageParam = { _, _, first, _ -> if (first > 1) first - 1 else null }
        }

    @Test
    fun `loads the first page then more`() =
        runTest {
            val q = testClient().infiniteQuery(key, options()) { "page$it" }
            runCurrent()
            assertEquals(
                listOf("page1"),
                q.state.value.data
                    ?.pages,
            )
            assertTrue(q.hasNextPage)
            q.fetchNextPage()
            runCurrent()
            q.fetchNextPage()
            runCurrent()
            assertEquals(
                listOf("page1", "page2", "page3"),
                q.state.value.data
                    ?.pages,
            )
            assertEquals(
                listOf(1, 2, 3),
                q.state.value.data
                    ?.pageParams,
            )
            assertFalse(q.hasNextPage)
        }

    @Test
    fun `fetchPreviousPage prepends`() =
        runTest {
            val q = testClient().infiniteQuery(key, options(start = 2)) { "page$it" }
            runCurrent()
            q.fetchPreviousPage()
            runCurrent()
            assertEquals(
                listOf("page1", "page2"),
                q.state.value.data
                    ?.pages,
            )
            assertFalse(q.hasPreviousPage)
        }

    @Test
    fun `maxPages drops pages from the other end`() =
        runTest {
            val opts = options().apply { maxPages = 2 }
            val q = testClient().infiniteQuery(key, opts) { "page$it" }
            runCurrent()
            q.fetchNextPage()
            runCurrent()
            q.fetchNextPage()
            runCurrent()
            assertEquals(
                listOf("page2", "page3"),
                q.state.value.data
                    ?.pages,
            )
        }

    @Test
    fun `refetch reloads every loaded page in order`() =
        runTest {
            var version = 1
            val q = testClient().infiniteQuery(key, options()) { "v$version-page$it" }
            runCurrent()
            q.fetchNextPage()
            runCurrent()
            version = 2
            q.refetch()
            runCurrent()
            assertEquals(
                listOf("v2-page1", "v2-page2"),
                q.state.value.data
                    ?.pages,
            )
        }

    @Test
    fun `a failing page keeps the loaded pages and sets the error`() =
        runTest {
            val q =
                testClient().infiniteQuery(key, options(), { retry = 0 }) { if (it == 2) error("boom") else "page$it" }
            runCurrent()
            q.fetchNextPage()
            runCurrent()
            assertEquals(
                listOf("page1"),
                q.state.value.data
                    ?.pages,
            )
            assertEquals(
                "boom",
                q.state.value.error
                    ?.message,
            )
            assertFalse(q.isFetchingNextPage.value)
        }

    @Test
    fun `a page load waits while offline and runs when back online`() =
        runTest {
            val online = MutableStateFlow(true)
            var calls = 0
            val q =
                QueryClient(QueryOptions(), backgroundScope, null, online) { testScheduler.currentTime }
                    .infiniteQuery(key, options()) {
                        calls++
                        "page$it"
                    }
            runCurrent()
            online.value = false
            q.fetchNextPage()
            runCurrent()
            assertEquals(1, calls)
            assertTrue(q.isFetchingNextPage.value)
            assertTrue(q.state.value.isPaused)
            online.value = true
            runCurrent()
            assertEquals(2, calls)
            assertEquals(
                listOf("page1", "page2"),
                q.state.value.data
                    ?.pages,
            )
            assertFalse(q.isFetchingNextPage.value)
        }

    @Test
    fun `a page that fails once is retried`() =
        runTest {
            var calls = 0
            val q =
                testClient().infiniteQuery(key, options(), { retry = 1 }) {
                    if (it == 2 && ++calls == 1) error("boom")
                    "page$it"
                }
            runCurrent()
            q.fetchNextPage()
            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(2, calls)
            assertEquals(
                listOf("page1", "page2"),
                q.state.value.data
                    ?.pages,
            )
            assertFalse(q.isFetchingNextPage.value)
        }
}
