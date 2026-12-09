package io.github.abappi19.kmpquery

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CancelResetTest {
    @Test
    fun `cancelQueries drops the running fetch and keeps the data`() =
        runTest {
            val client = testClient()
            client.setQueryData(queryKey("a"), "old")
            watch(
                client.query(queryKey("a")) {
                    delay(100)
                    "new"
                },
            )
            runCurrent()
            client.cancelQueries(queryKey("a"))
            advanceTimeBy(101)
            runCurrent()
            assertEquals("old", client.getQueryData<String>(queryKey("a")))
            assertEquals(FetchStatus.Idle, client.getQueryState<String>(queryKey("a"))?.fetchStatus)
        }

    @Test
    fun `cancelQueries cancels the queryFn coroutine and a new fetch can start`() =
        runTest {
            val client = testClient()
            var cancelled = false
            val q =
                client.query(queryKey("a")) {
                    try {
                        delay(100)
                        "first"
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        cancelled = true
                        throw e
                    }
                }
            watch(q)
            runCurrent()
            client.cancelQueries(queryKey("a"))
            runCurrent()
            assertTrue(cancelled)
            q.refetch()
            advanceTimeBy(101)
            runCurrent()
            assertEquals("first", client.getQueryData<String>(queryKey("a")))
        }

    @Test
    fun `resetQueries clears data and refetches the active query`() =
        runTest {
            val client = testClient()
            var n = 0
            watch(
                client.query(queryKey("a")) {
                    delay(10)
                    ++n
                },
            )
            advanceTimeBy(11)
            runCurrent()
            client.resetQueries(queryKey("a"))
            val s = client.getQueryState<Int>(queryKey("a"))!!
            assertNull(s.data)
            assertTrue(s.isPending)
            advanceTimeBy(11)
            runCurrent()
            assertEquals(2, client.getQueryData<Int>(queryKey("a")))
        }

    @Test
    fun `getQueryState is null for an unknown key`() =
        runTest {
            assertNull(testClient().getQueryState<Int>(queryKey("none")))
        }
}
