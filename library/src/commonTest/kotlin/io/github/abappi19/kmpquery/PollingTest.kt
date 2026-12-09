package io.github.abappi19.kmpquery

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

class PollingTest {
    @Test
    fun `an active query refetches every interval`() =
        runTest {
            var calls = 0
            watch(testClient().query(queryKey("a"), { refetchInterval = 10.seconds }) { ++calls })
            runCurrent()
            advanceTimeBy(25_000)
            runCurrent()
            assertEquals(3, calls)
        }

    @Test
    fun `an inactive query is not polled`() =
        runTest {
            var calls = 0
            testClient().query(queryKey("a"), { refetchInterval = 10.seconds }) { ++calls }
            runCurrent()
            advanceTimeBy(25_000)
            runCurrent()
            assertEquals(1, calls)
        }
}
