package io.github.abappi19.kmpquery

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class QueryTest {
    @Test
    fun `starts pending and fetching then succeeds`() =
        runTest {
            val query =
                testClient().query(queryKey("a")) {
                    delay(100)
                    "hello"
                }
            assertEquals(QueryStatus.Pending, query.state.value.status)
            assertTrue(query.state.value.isFetching)

            advanceTimeBy(101)
            runCurrent()
            val s = query.state.value
            assertEquals(QueryStatus.Success, s.status)
            assertEquals(FetchStatus.Idle, s.fetchStatus)
            assertEquals("hello", s.data)
            assertEquals(100, s.dataUpdatedAt)
        }

    @Test
    fun `same key shares data and a single request`() =
        runTest {
            val client = testClient()
            var calls = 0
            val a =
                client.query(queryKey("a")) {
                    calls++
                    delay(10)
                    "x"
                }
            val b =
                client.query(queryKey("a")) {
                    calls++
                    delay(10)
                    "x"
                }
            advanceTimeBy(11)
            runCurrent()
            assertEquals(1, calls)
            assertEquals("x", a.state.value.data)
            assertEquals("x", b.state.value.data)
        }

    @Test
    fun `stale data stays visible while refetching`() =
        runTest {
            val client = testClient()
            var n = 0
            client.query(queryKey("a")) { "v${++n}" }
            runCurrent()
            val second =
                client.query(queryKey("a")) {
                    delay(50)
                    "v${++n}"
                }
            assertEquals("v1", second.state.value.data)
            assertTrue(second.state.value.isFetching)
            advanceTimeBy(51)
            runCurrent()
            assertEquals("v2", second.state.value.data)
        }

    @Test
    fun `fresh data is not refetched until staleTime passes`() =
        runTest {
            val client = testClient()
            var n = 0
            val fn: suspend () -> String = { "v${++n}" }
            val opts: QueryOptions.() -> Unit = { staleTime = 10.seconds }
            client.query(queryKey("a"), opts, fn)
            runCurrent()

            assertFalse(client.query(queryKey("a"), opts, fn).isStale)
            runCurrent()
            assertEquals(1, n)

            advanceTimeBy(10_000)
            val q = client.query(queryKey("a"), opts, fn)
            runCurrent()
            assertEquals(2, n)
            assertEquals("v2", q.state.value.data)
        }

    @Test
    fun `failed refetch keeps the old data and sets the error`() =
        runTest {
            val client = testClient(QueryOptions(retry = 0))
            client.query(queryKey("a")) { "ok" }
            runCurrent()
            val q = client.query<String>(queryKey("a")) { error("boom") }
            runCurrent()
            val s = q.state.value
            assertEquals(QueryStatus.Error, s.status)
            assertEquals("ok", s.data)
            assertEquals("boom", s.error?.message)
        }

    @Test
    fun `retries with doubling delay`() =
        runTest {
            var calls = 0
            val q =
                testClient().query(queryKey("a")) {
                    if (++calls < 3) error("flaky")
                    "ok"
                }
            runCurrent()
            assertEquals(1, calls)
            advanceTimeBy(1_000)
            runCurrent() // first retry after 1 s
            assertEquals(2, calls)
            advanceTimeBy(1_999)
            runCurrent()
            assertEquals(2, calls)
            advanceTimeBy(1)
            runCurrent() // second retry after 2 s more
            assertEquals(3, calls)
            assertEquals("ok", q.state.value.data)
            assertEquals(3_000, currentTime)
        }

    @Test
    fun `gives up after retry attempts`() =
        runTest {
            var calls = 0
            val q =
                testClient().query<String>(queryKey("a"), { retry = 2 }) {
                    calls++
                    error("down")
                }
            advanceTimeBy(10_000)
            runCurrent()
            assertEquals(3, calls)
            assertEquals(QueryStatus.Error, q.state.value.status)
            assertNull(q.state.value.data)
        }

    @Test
    fun `disabled query only fetches on refetch`() =
        runTest {
            var calls = 0
            val q =
                testClient().query(queryKey("a"), { enabled = false }) {
                    calls++
                    "x"
                }
            runCurrent()
            assertEquals(0, calls)
            assertTrue(q.state.value.isPending)
            q.refetch()
            runCurrent()
            assertEquals(1, calls)
            assertEquals("x", q.state.value.data)
        }
}
