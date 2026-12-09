package io.github.abappi19.kmpquery

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class LifecycleTest {
    @Test
    fun `an entry nobody collects is dropped after gcTime`() =
        runTest {
            val client = testClient()
            client.query(queryKey("a"), { gcTime = 10.seconds }) { "x" }
            runCurrent()
            assertEquals("x", client.getQueryData<String>(queryKey("a")))
            advanceTimeBy(10_001)
            assertNull(client.getQueryData<String>(queryKey("a")))
        }

    @Test
    fun `a collected entry is kept and the timer restarts when collection stops`() =
        runTest {
            val client = testClient()
            val q = client.query(queryKey("a"), { gcTime = 10.seconds }) { "x" }
            val job = watch(q)
            advanceTimeBy(60_000)
            assertEquals("x", client.getQueryData<String>(queryKey("a")))
            job.cancel()
            advanceTimeBy(10_001)
            assertNull(client.getQueryData<String>(queryKey("a")))
        }

    @Test
    fun `inactive entries are marked stale but refetched only when used again`() =
        runTest {
            val client = testClient()
            var calls = 0
            val opts: QueryOptions.() -> Unit = { staleTime = kotlin.time.Duration.INFINITE }
            client.query(queryKey("a"), opts) { ++calls }
            runCurrent()
            client.invalidateQueries(queryKey("a"))
            runCurrent()
            assertEquals(1, calls)
            client.query(queryKey("a"), opts) { ++calls }
            runCurrent()
            assertEquals(2, calls)
        }

    @Test
    fun `invalidating during a fetch refetches once it finishes`() =
        runTest {
            val client = testClient()
            var calls = 0
            watch(
                client.query(queryKey("a")) {
                    delay(100)
                    ++calls
                },
            )
            runCurrent()
            client.invalidateQueries(queryKey("a"))
            advanceTimeBy(101)
            runCurrent()
            assertEquals(1, client.getQueryData<Int>(queryKey("a"))) // first result lands, then it fetches again
            advanceTimeBy(100)
            runCurrent()
            assertEquals(2, client.getQueryData<Int>(queryKey("a")))
        }

    @Test
    fun `refetchQueries refetches active entries and removeQueries drops them`() =
        runTest {
            val client = testClient()
            var calls = 0
            watch(client.query(queryKey("a", 1)) { ++calls })
            runCurrent()
            client.refetchQueries(queryKey("a"))
            runCurrent()
            assertEquals(2, calls)
            client.removeQueries(queryKey("a"))
            assertNull(client.getQueryData<Int>(queryKey("a", 1)))
        }

    @Test
    fun `refetchQueries with onlyStale skips fresh entries`() =
        runTest {
            val client = testClient()
            var fresh = 0
            var stale = 0
            watch(client.query(queryKey("fresh"), { staleTime = kotlin.time.Duration.INFINITE }) { ++fresh })
            watch(client.query(queryKey("stale")) { ++stale })
            runCurrent()
            client.refetchQueries(onlyStale = true)
            runCurrent()
            assertEquals(1, fresh)
            assertEquals(2, stale)
        }

    @Test
    fun `isLoading and isRefetching`() =
        runTest {
            val client = testClient()
            val q =
                client.query(queryKey("a")) {
                    delay(10)
                    1
                }
            assertTrue(q.state.value.isLoading)
            advanceTimeBy(11)
            runCurrent()
            val again =
                client.query(queryKey("a")) {
                    delay(10)
                    2
                }
            assertTrue(again.state.value.isRefetching)
            assertFalse(again.state.value.isLoading)
        }
}
