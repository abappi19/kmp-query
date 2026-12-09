package io.github.abappi19.kmpquery

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RetryPredicateTest {
    @Test
    fun `shouldRetry decides per error`() =
        runTest {
            var calls = 0
            val q =
                testClient().query<Int>(queryKey("a"), {
                    shouldRetry = { _, e -> e is IllegalStateException }
                }) {
                    calls++
                    if (calls == 1) error("transient") else throw UnsupportedOperationException("fatal")
                }
            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(2, calls)
            assertEquals(QueryStatus.Error, q.state.value.status)
        }
}
